// EmuCoreA native PPSSPP frontend.
//
// Drives the vendored PPSSPP core directly (Core/GPU/Common), with the same
// graphics and audio backends the standalone PPSSPP app uses, but without the
// libretro wrapper and without PPSSPP's ImGui UI. EmuCoreA's own Compose UI
// talks to this file through JNI.
//
// Responsibilities:
//   * System_* callbacks the core expects from its platform layer
//   * Vulkan graphics context bound to an Android Surface
//   * Core boot (PSP_Init), per-frame emulation loop and presentation
//   * Audio output through PPSSPP's StereoResampler with an AAudio or OpenSL ES backend
//   * Input, save states, shutdown
#include <jni.h>
#include <android/log.h>
#include <android/native_window_jni.h>
#include <dirent.h>
#include <sys/system_properties.h>
#include <aaudio/AAudio.h>
#include <EGL/egl.h>
#include <EGL/eglext.h>

#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <cctype>
#include <condition_variable>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <memory>
#include <mutex>
#include <string>
#include <thread>
#include <unistd.h>
#include <vector>

#include "Common/CPUDetect.h"
#include "Common/Crypto/md5.h"
#include "Common/File/FileUtil.h"
#include "Common/File/AndroidStorage.h"
#include "Common/File/Path.h"
#include "Common/File/VFS/VFS.h"
#include "Common/File/VFS/ZipFileReader.h"
#include "Common/GPU/thin3d.h"
#include "Common/GPU/OpenGL/OpenGLGraphicsContext.h"
#include "Common/GPU/Vulkan/VulkanContext.h"
#include "Common/GPU/Vulkan/VulkanLoader.h"
#include "Common/GPU/Vulkan/VulkanGraphicsContext.h"
#include "Common/Render/Text/draw_text_android.h"
#include "Common/Log.h"
#include "Common/Log/LogManager.h"
#include "Common/Net/HTTPRequest.h"
#include "Common/Net/Resolve.h"
#include "Common/Serialize/Serializer.h"
#include "Common/System/Display.h"
#include "Common/System/System.h"
#include "Common/Thread/ThreadManager.h"
#include "Common/Thread/ThreadUtil.h"
#include "Common/TimeUtil.h"

#include "Core/Config.h"
#include "Core/Core.h"
#include "Core/CoreParameter.h"
#include "Core/CoreTiming.h"
#include "Core/ELF/PBPReader.h"
#include "Core/ELF/ParamSFO.h"
#include "Core/FileSystems/BlockDevices.h"
#include "Core/FileSystems/ISOFileSystem.h"
#include "Core/HLE/PopsBoot.h"
#include "Core/HLE/sceCtrl.h"
#include "Core/HLE/sceDisplay.h"
#include "Core/HLE/sceKernelMemory.h"
#include "Core/HW/StereoResampler.h"
#include "Core/Loaders.h"
#include "Core/MemMap.h"
#include "Core/MIPS/MIPS.h"
#include "Core/SaveState.h"
#include "Core/System.h"
#include "Core/Util/PortManager.h"
#include "Core/Util/PSARUnpack.h"
#include "Core/Util/PkgUnpack.h"
#include "GPU/GPUCommon.h"

#include "Core/FrameTiming.h"
#include "Core/HW/Display.h"
#include "Core/HLE/sceUmd.h"
#include "Core/HLE/sceUtility.h"

#include "android/jni/AndroidAudio.h"
#include "android_adpf.h"
#include "fd_file_loader.h"
#include "native_vulkan_presentation.h"
#include "shader_chain_present.h"
#include "shader_chain.h"

#define LOG_TAG "EmuCoreA-Native"
#ifdef NDEBUG
// Compile frontend diagnostics and their argument evaluation out of release.
#define NLOGI(...) ((void)0)
#define NLOGW(...) ((void)0)
#define NLOGE(...) ((void)0)
#else
#define NLOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define NLOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define NLOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#endif

// Implemented by achievements_bridge.cpp (compiled into the same library).
extern "C" void EmuCoreAAchievementsSetJavaVm(JavaVM *vm);
extern "C" void EmuCoreAAchievementsInitializeJava(JNIEnv *env);
extern "C" void EmuCoreAAchievementsOnFrame();

// PPSSPP's Android networking runtime uses this global from Request.cpp.
extern JavaVM *gJvm;

namespace {

JavaVM *g_vm = nullptr;
// Own the platform services across nativeInit/nativeShutdown, independently
// of PSP guest boots and renderer restarts.
std::atomic<bool> g_networkInitialized{false};
bool g_upnpInitialized = false;
// Serializes RunFrame against surface attach/detach and shutdown, so closing
// the activity or turning the screen off cannot tear the swapchain down while
// a frame is being recorded or presented.
std::mutex g_nativeFrameMutex;
GraphicsContext *g_graphicsContext = nullptr;
StereoResampler g_resampler;
AndroidAudioState *g_audioState = nullptr;
bool g_audioStarted = false;
bool g_audioPaused = false;
bool g_rewinding = false;
bool g_rewindPending = false;
bool g_surfaceFailed = false;
FPSLimit g_requestedFpsLimit = FPSLimit::NORMAL;
bool g_fastForward = false;
// Android output properties (AudioManager's optimal sample rate and frames
// per buffer), published by the frontend before the core initializes.
// Zero means "unknown".
int g_audioDeviceSampleRate = 0;
int g_audioDeviceFramesPerBuffer = 0;
// Explicit output buffer override in frames (0 = automatic). Set from the
// frontend's output-latency setting; automatic mode mirrors PPSSPP's Android
// audio init (device optimal rate with a small fallback buffer).
int g_audioFramesPerBuffer = 0;
// Output backend. AAudio is the frontend's default; OpenSL ES stays as the
// fallback and as an explicit frontend choice.
bool g_useAaudioBackend = true;
AAudioStream *g_aaudioStream = nullptr;
int g_aaudioSampleRate = 0;
int g_aaudioFramesPerBuffer = 0;
// "Minimal output latency": when off (the default) the AAudio stream is opened
// in the normal performance mode with AAudio's own (larger) buffer. Requesting
// the low-latency path unconditionally produced a tiny MMAP buffer that leaves
// no room for frame-time spikes on many devices, which is heard as crackle.
bool g_audioLowLatency = false;
// Set by the AAudio error callback when the stream is disconnected (device
// change, audio server restart). The frame thread rebuilds the output; AAudio
// streams cannot be reused after a disconnect.
std::atomic<bool> g_audioRebuildRequested{false};
#ifndef NDEBUG
int64_t g_audioDiagLastWallUs = 0;
// Debug-only capture of the exact PCM handed to the output, enabled with the
// "audio_capture" config key or debug.emucorea.audio_capture, written to
// <cache>/audio-capture.wav at shutdown. It lets us tell an in-pipeline
// artifact (clicks in the file) from a device-side one (clean file, crackle
// still audible). Never written from the audio callback thread.
std::vector<short> g_audioDumpSamples;
std::string g_audioDumpPath;
int g_audioDumpSampleRate = 48000;
bool g_audioDumpActive = false;
bool g_audioCaptureEnabled = false;
constexpr int kAudioDumpSeconds = 90;
#endif
bool g_booted = false;
bool g_pendingBoot = false;
bool g_renderReady = false;
// Boot requests are queued and executed on the frame thread: that is the only
// thread where the OpenGL context exists, and it also serializes PSP_InitStart
// against a running frame loop.
bool g_bootRequested = false;
std::string g_bootRequestPath;
FileLoader *g_bootRequestLoader = nullptr;
// Cheat .ini requested by the frontend, applied once the disc ID is known.
std::string g_pendingCheatFile;
// Rewind history must be dropped on the frame thread (ring buffer + compressor).
bool g_clearRewindRequested = false;
// Set when the emulated game exits itself; reported to the frontend once.
bool g_corePoweredDown = false;
// Debug-only speed diagnostics independent of the frontend overlay.
#ifndef NDEBUG
int64_t g_diagLastWallUs = 0;
int64_t g_diagLastEmuUs = 0;
int g_diagFrames = 0;
#endif
// Renderer requested by the frontend. 0 = software, 1 = Vulkan,
// 2 = OpenGL ES. Stored before nativeInit so the graphics context is created
// for the right API; g_activeRenderer records what was actually created.
constexpr int kRendererSoftware = 0;
constexpr int kRendererVulkan = 1;
constexpr int kRendererOpenGL = 2;
std::atomic<int> g_requestedRenderer{kRendererVulkan};
std::string g_requestedCustomDriverPath;
// Overlay label of the driver the active Vulkan device uses. Written when the
// graphics context is (re)created; read by nativeGetDriverLabel without the
// frame mutex so the overlay poll never waits on a frame.
std::mutex g_driverLabelMutex;
std::string g_driverLabel;
int g_activeRenderer = kRendererVulkan;
std::string g_bootError;
int g_displayWidth = 1080;
int g_displayHeight = 1920;
float g_displayRefreshRate = 60.0f;
// g_Config has no constructor defaults; without Config::Init()/RestoreDefaults()
// every scalar is zero (iCpuCore = INTERPRETER, bVSync = false, ...), which made
// the core run at interpreter speed. Initialized once in nativeInit().
bool g_configReady = false;

// The currently attached Android window and its size. Kept so an idle renderer
// switch (before a boot or between sessions) can rebuild the graphics context
// and re-attach the same surface without a round trip through Kotlin.
ANativeWindow *g_surfaceWindow = nullptr;
int g_surfaceWidth = 0;
int g_surfaceHeight = 0;

// Native EGL state for the OpenGL ES renderer. PPSSPP's Java app lets
// GLSurfaceView own the EGL context; this frontend creates and owns it itself,
// always on the emulation/frame thread.
ANativeWindow *g_glWindow = nullptr;
EGLDisplay g_eglDisplay = EGL_NO_DISPLAY;
EGLConfig g_eglConfig = nullptr;
EGLContext g_eglContext = EGL_NO_CONTEXT;
EGLSurface g_eglSurface = EGL_NO_SURFACE;
bool g_glInitialized = false;

// PPSSPP's GL backend executes queued GPU commands on a dedicated render
// thread and the CPU thread may block on synchronous readbacks; running both
// on one thread deadlocks. The render thread owns the EGL context from
// creation until shutdown and swaps the window surface per presented frame.
std::thread g_glRenderThread;
// Kernel id of g_glRenderThread while it runs, for the ADPF hint session.
std::atomic<int32_t> g_glRenderTid{0};
std::mutex g_glStateMutex;
std::condition_variable g_glStateCv;
bool g_glInitDone = false;
bool g_glInitOk = false;
// Only the EGL owner reads the thread-local EGL error. Hand the first failed
// presentation to the frame thread, which owns frontend errors and audio.
std::atomic<EGLint> g_glPresentationError{EGL_SUCCESS};

// Digits of the frontend-configurable MAC address / adhoc server IP. The
// frontend (libretro option layout) sends one hex digit per setting; these
// accumulate into the real string settings.
char g_macDigits[12] = {0};
bool g_macDigitsValid = false;
int g_adhocDigits[12] = {0};
bool g_adhocDigitsValid = false;
bool g_adhocUseIpAddress = false;

std::string ToString(JNIEnv *env, jstring value) {
    if (value == nullptr) return {};
    const char *chars = env->GetStringUTFChars(value, nullptr);
    std::string out = chars != nullptr ? chars : "";
    if (chars != nullptr) env->ReleaseStringUTFChars(value, chars);
    return out;
}

bool EqualsIgnoreCase(const std::string &a, const char *b) {
    const size_t len = strlen(b);
    if (a.size() != len) return false;
    for (size_t i = 0; i < len; ++i) {
        if (std::tolower(static_cast<unsigned char>(a[i])) != std::tolower(static_cast<unsigned char>(b[i]))) {
            return false;
        }
    }
    return true;
}

// Accepts the enabled/disabled convention of the option catalogue plus the
// usual true/false, 1/0, on/off spellings.
bool ParseBool(const std::string &value, bool *out) {
    if (EqualsIgnoreCase(value, "enabled") || EqualsIgnoreCase(value, "true") ||
        EqualsIgnoreCase(value, "on") || EqualsIgnoreCase(value, "yes") ||
        EqualsIgnoreCase(value, "1")) {
        *out = true;
        return true;
    }
    if (EqualsIgnoreCase(value, "disabled") || EqualsIgnoreCase(value, "false") ||
        EqualsIgnoreCase(value, "off") || EqualsIgnoreCase(value, "no") ||
        EqualsIgnoreCase(value, "0")) {
        *out = false;
        return true;
    }
    return false;
}

#ifndef NDEBUG
// Debug builds start at LNOTICE so per-framebuffer INFO logs cannot flood
// logcat and spike frame times. The frontend's "log_level" config key and the
// debug.emucorea.log_level system property raise or disable it explicitly.
void ApplyDebugLogLevel(const std::string &value) {
    g_logManager.SetAllLogEnable(true);
    if (EqualsIgnoreCase(value, "verbose")) g_logManager.SetAllLogLevels(LogLevel::LVERBOSE);
    else if (EqualsIgnoreCase(value, "debug")) g_logManager.SetAllLogLevels(LogLevel::LDEBUG);
    else if (EqualsIgnoreCase(value, "info")) g_logManager.SetAllLogLevels(LogLevel::LINFO);
    else if (EqualsIgnoreCase(value, "notice")) g_logManager.SetAllLogLevels(LogLevel::LNOTICE);
    else if (EqualsIgnoreCase(value, "off")) {
        g_logManager.SetAllLogEnable(false);
        g_logManager.SetOutputsEnabled((LogOutput)0);
    }
}
#endif

// Mirrors Config::PostLoadCleanup() (private) for the fields this frontend
// depends on, then restores the shipped defaults. The frontend forwards every
// option afterwards, so the on-disk ppsspp.ini is deliberately never loaded:
// EmuCoreA's own stores are the single source of truth.
void InitializeConfigIfNeeded() {
    if (g_configReady) return;
    g_Config.Init();
    g_Config.RestoreDefaults(RestoreSettingsBits::SETTINGS, false);
    if (g_Config.iTexScalingLevel <= 0) g_Config.iTexScalingLevel = 1;
    g_Config.iAnisotropyLevel = std::clamp(g_Config.iAnisotropyLevel, 0, 4);
    g_Config.iInflightFrames = std::clamp(g_Config.iInflightFrames, 1, 2);
    if (g_Config.bAutoFrameSkip && g_Config.bSkipBufferEffects) g_Config.bSkipBufferEffects = false;
    if (g_Config.sMACAddress.length() != 17) g_Config.sMACAddress = CreateRandMAC();
    g_configReady = true;
    NLOGI("Config defaults restored (cpu=%d vsync=%d inflight=%d lang=%d model=%d)",
          g_Config.iCpuCore, g_Config.bVSync ? 1 : 0, g_Config.iInflightFrames, g_Config.iLanguage,
          g_Config.iPSPModel);
}

void EnsureMacDigits() {
    if (g_macDigitsValid) return;
    g_macDigitsValid = true;
    int out = 0;
    for (char ch : g_Config.sMACAddress) {
        if (ch == ':') continue;
        if (out >= 12) break;
        g_macDigits[out++] = ch;
    }
}

void RebuildMacAddress() {
    std::string mac;
    for (int i = 0; i < 12; ++i) {
        if (i > 0 && i % 2 == 0) mac += ':';
        mac += g_macDigits[i] != '\0' ? g_macDigits[i] : '0';
    }
    g_Config.sMACAddress = mac;
}

void EnsureAdhocDigits() {
    if (g_adhocDigitsValid) return;
    g_adhocDigitsValid = true;
    for (int i = 0; i < 12; ++i) g_adhocDigits[i] = 0;
}

// Mirrors the libretro option reconstruction: 12 decimal digits split into
// four dotted octets, with leading zeros in each octet suppressed.
void RebuildAdhocIp() {
    std::string address;
    bool leadingZero = true;
    for (int i = 0; i < 12; ++i) {
        if (i > 0 && i % 3 == 0) {
            address += '.';
            leadingZero = true;
        }
        const int digit = g_adhocDigits[i];
        if (digit != 0 || i % 3 == 2) leadingZero = false;
        if (!leadingZero) address += static_cast<char>('0' + std::clamp(digit, 0, 9));
    }
    g_Config.sProAdhocServer = address;
}

// ---------------------------------------------------------------------------
// Audio. Mirrors PPSSPP's UI/AudioCommon.cpp path: the emulator pushes mixed
// samples into StereoResampler, the output callback pulls device-rate frames.
// ---------------------------------------------------------------------------
#ifndef NDEBUG
void AudioDumpFinish() {
    if (g_audioDumpSamples.empty() || g_audioDumpPath.empty()) {
        g_audioDumpActive = false;
        g_audioDumpSamples.clear();
        return;
    }
    FILE *file = File::OpenCFile(Path(g_audioDumpPath), "wb");
    if (file != nullptr) {
        const uint32_t dataBytes = static_cast<uint32_t>(g_audioDumpSamples.size() * sizeof(short));
        const uint32_t riffSize = 36 + dataBytes;
        const uint16_t channels = 2;
        const uint16_t bitsPerSample = 16;
        const uint32_t byteRate = static_cast<uint32_t>(g_audioDumpSampleRate) * channels * bitsPerSample / 8;
        const uint16_t blockAlign = channels * bitsPerSample / 8;
        auto writeU16 = [file](uint16_t v) { fputc(v & 0xFF, file); fputc((v >> 8) & 0xFF, file); };
        auto writeU32 = [file](uint32_t v) {
            fputc(v & 0xFF, file); fputc((v >> 8) & 0xFF, file);
            fputc((v >> 16) & 0xFF, file); fputc((v >> 24) & 0xFF, file);
        };
        fwrite("RIFF", 1, 4, file);
        writeU32(riffSize);
        fwrite("WAVEfmt ", 1, 8, file);
        writeU32(16);
        writeU16(1);
        writeU16(channels);
        writeU32(static_cast<uint32_t>(g_audioDumpSampleRate));
        writeU32(byteRate);
        writeU16(blockAlign);
        writeU16(bitsPerSample);
        fwrite("data", 1, 4, file);
        writeU32(dataBytes);
        fwrite(g_audioDumpSamples.data(), sizeof(short), g_audioDumpSamples.size(), file);
        fclose(file);
        NLOGI("Audio capture written: %s (%zu samples @ %d Hz)", g_audioDumpPath.c_str(),
              g_audioDumpSamples.size(), g_audioDumpSampleRate);
    }
    g_audioDumpActive = false;
    g_audioDumpSamples.clear();
}

void AudioDumpAppend(const short *samples, int numFrames, int sampleRate) {
    if (!g_audioCaptureEnabled || g_audioDumpPath.empty() || samples == nullptr || numFrames <= 0) return;
    if (!g_audioDumpActive) {
        if (!g_audioDumpSamples.empty()) return;  // capture already complete
        g_audioDumpActive = true;
        g_audioDumpSampleRate = sampleRate > 0 ? sampleRate : 48000;
        g_audioDumpSamples.reserve(
            static_cast<size_t>(g_audioDumpSampleRate) * 2 * kAudioDumpSeconds);
    }
    const size_t maxSamples = static_cast<size_t>(g_audioDumpSampleRate) * 2 * kAudioDumpSeconds;
    if (g_audioDumpSamples.size() >= maxSamples) {
        // Capture complete. Do not write the file here: this runs on the audio
        // callback thread and a synchronous multi-megabyte write would stall
        // the output. ShutdownCore() writes it on the frame thread.
        g_audioDumpActive = false;
        return;
    }
    const size_t count = std::min(
        static_cast<size_t>(numFrames) * 2, maxSamples - g_audioDumpSamples.size());
    g_audioDumpSamples.insert(g_audioDumpSamples.end(), samples, samples + count);
    if (g_audioDumpSamples.size() >= maxSamples) g_audioDumpActive = false;
}
#endif

void AudioRenderCallback(short *buffer, int numSamples, int sampleRateHz, void *userdata) {
    g_resampler.Mix(buffer, numSamples, false, sampleRateHz);
#ifndef NDEBUG
    AudioDumpAppend(buffer, numSamples, sampleRateHz);
#endif
}

// ---------------------------------------------------------------------------
// AAudio output. The stream pulls straight from StereoResampler on the audio
// callback thread, so no OpenSL buffer queue sits in between.
// ---------------------------------------------------------------------------
aaudio_data_callback_result_t AAudioDataCallback(AAudioStream *stream, void * /*userData*/,
                                                 void *audioData, int32_t numFrames) {
    if (audioData == nullptr || numFrames <= 0) return AAUDIO_CALLBACK_RESULT_CONTINUE;
    const int sampleRate = g_aaudioSampleRate > 0
        ? g_aaudioSampleRate
        : AAudioStream_getSampleRate(stream);
    auto *samples = static_cast<short *>(audioData);
    g_resampler.Mix(samples, static_cast<unsigned int>(numFrames), false, sampleRate);
#ifndef NDEBUG
    AudioDumpAppend(samples, numFrames, sampleRate);
#endif
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}

void AAudioErrorCallback(AAudioStream * /*stream*/, void * /*userData*/, aaudio_result_t error) {
    NLOGE("AAudio stream error: %s", AAudio_convertResultToText(error));
    if (error == AAUDIO_ERROR_DISCONNECTED) {
        // The stream cannot be reused after a disconnect; the frame thread
        // rebuilds the output (headset change, audio server restart, ...).
        g_audioRebuildRequested.store(true);
    }
}

bool StartAAudio() {
    if (g_aaudioStream != nullptr) return true;
    AAudioStreamBuilder *builder = nullptr;
    if (AAudio_createStreamBuilder(&builder) != AAUDIO_OK || builder == nullptr) {
        NLOGE("AAudio: unable to create a stream builder");
        return false;
    }
    const int sampleRate = g_audioDeviceSampleRate > 0 ? g_audioDeviceSampleRate : 48000;
    AAudioStreamBuilder_setDirection(builder, AAUDIO_DIRECTION_OUTPUT);
    AAudioStreamBuilder_setFormat(builder, AAUDIO_FORMAT_PCM_I16);
    AAudioStreamBuilder_setChannelCount(builder, 2);
    AAudioStreamBuilder_setSampleRate(builder, sampleRate);
    // Only opt into the low-latency MMAP path when the user asked for it. Its
    // tiny device buffer has no room for frame-time spikes, which many devices
    // turn into audible crackle. The default (performance mode NONE) uses
    // AAudio's regular buffer instead.
    AAudioStreamBuilder_setPerformanceMode(
        builder, g_audioLowLatency ? AAUDIO_PERFORMANCE_MODE_LOW_LATENCY : AAUDIO_PERFORMANCE_MODE_NONE);
    AAudioStreamBuilder_setSharingMode(builder, AAUDIO_SHARING_MODE_SHARED);
    // An explicit buffer size only sticks if the capacity can hold it.
    if (g_audioFramesPerBuffer > 0) {
        AAudioStreamBuilder_setBufferCapacityInFrames(builder, g_audioFramesPerBuffer);
    }
    AAudioStreamBuilder_setDataCallback(builder, AAudioDataCallback, nullptr);
    AAudioStreamBuilder_setErrorCallback(builder, AAudioErrorCallback, nullptr);

    aaudio_result_t result = AAudioStreamBuilder_openStream(builder, &g_aaudioStream);
    AAudioStreamBuilder_delete(builder);
    if (result != AAUDIO_OK || g_aaudioStream == nullptr) {
        NLOGE("AAudio openStream failed: %s", AAudio_convertResultToText(result));
        g_aaudioStream = nullptr;
        return false;
    }
    g_aaudioSampleRate = AAudioStream_getSampleRate(g_aaudioStream);
    g_aaudioFramesPerBuffer = AAudioStream_getFramesPerBurst(g_aaudioStream);
    // The frontend's output-latency setting maps to the stream buffer size;
    // automatic mode keeps AAudio's own (safer) sizing.
    if (g_audioFramesPerBuffer > 0) {
        const int32_t applied =
            AAudioStream_setBufferSizeInFrames(g_aaudioStream, g_audioFramesPerBuffer);
        if (applied > 0) g_aaudioFramesPerBuffer = applied;
    }
    // Cache the effective callback capacity and reset before any callback can
    // consume the ring; changing its mask while Mix runs corrupts the queue.
    const int32_t bufferFrames = AAudioStream_getBufferSizeInFrames(g_aaudioStream);
    if (bufferFrames > 0) g_aaudioFramesPerBuffer = bufferFrames;
    g_resampler.ResetForOutput();
    result = AAudioStream_requestStart(g_aaudioStream);
    if (result != AAUDIO_OK) {
        NLOGE("AAudio requestStart failed: %s", AAudio_convertResultToText(result));
        AAudioStream_close(g_aaudioStream);
        g_aaudioStream = nullptr;
        g_aaudioSampleRate = 0;
        g_aaudioFramesPerBuffer = 0;
        return false;
    }
    NLOGI("AAudio started: %d Hz, burst %d, buffer %d frames (%s latency mode)", g_aaudioSampleRate,
          AAudioStream_getFramesPerBurst(g_aaudioStream),
          AAudioStream_getBufferSizeInFrames(g_aaudioStream),
          g_audioLowLatency ? "low" : "normal");
    return true;
}

void StopAAudio() {
    if (g_aaudioStream == nullptr) return;
    AAudioStream_requestStop(g_aaudioStream);
    AAudioStream_close(g_aaudioStream);
    g_aaudioStream = nullptr;
    g_aaudioSampleRate = 0;
    g_aaudioFramesPerBuffer = 0;
    NLOGI("AAudio stopped");
}

// Mirrors Java_org_ppsspp_ppsspp_NativeApp_audioInit: prefer the device's
// optimal output rate. The AAudio stream reports the rate it actually opened.
int AudioOutputSampleRate() {
    if (g_aaudioStream != nullptr && g_aaudioSampleRate > 0) return g_aaudioSampleRate;
    if (g_useAaudioBackend) return g_audioDeviceSampleRate > 0 ? g_audioDeviceSampleRate : 48000;
    if (g_audioFramesPerBuffer <= 0 && g_audioDeviceFramesPerBuffer > 512) return 44100;
    return g_audioDeviceSampleRate > 0 ? g_audioDeviceSampleRate : 44100;
}

int AudioOutputFramesPerBuffer() {
    if (g_audioFramesPerBuffer > 0) return g_audioFramesPerBuffer;
    if (g_useAaudioBackend) {
        // The resampler ring must cover one whole callback; AAudio's callback
        // can ask for the entire stream buffer, not just one burst.
        return g_aaudioFramesPerBuffer > 0
            ? g_aaudioFramesPerBuffer
            : (g_audioDeviceFramesPerBuffer > 0 ? g_audioDeviceFramesPerBuffer : 512);
    }
    const int frames = g_audioDeviceFramesPerBuffer > 0 ? g_audioDeviceFramesPerBuffer : 512;
    return frames > 512 ? 512 : frames;
}

void StartAudio() {
    if (g_audioStarted || g_audioPaused || g_rewinding || g_rewindPending ||
        g_surfaceFailed || !g_renderReady || !g_bootError.empty() || !g_booted || g_corePoweredDown) return;
    if (g_useAaudioBackend) {
        if (StartAAudio()) {
            g_audioStarted = true;
            return;
        }
        // Keep the requested backend for the next rebuild, but fall back to
        // OpenSL for this session so the game still has sound.
        NLOGW("AAudio unavailable; falling back to OpenSL ES");
    }
    if (g_audioState == nullptr) {
        const int sampleRate = AudioOutputSampleRate();
        const int frames = AudioOutputFramesPerBuffer();
        g_audioState = AndroidAudio_Init(AudioRenderCallback, frames, sampleRate, true);
        NLOGI("Audio output: %d Hz, %d frames/buffer", sampleRate, frames);
    }
    if (!g_audioStarted && g_audioState != nullptr) {
        g_resampler.ResetForOutput();
        g_audioStarted = AndroidAudio_Resume(g_audioState);
        NLOGI("Audio started: %d", g_audioStarted ? 1 : 0);
    }
}

void StopAudio() {
    if (g_aaudioStream != nullptr) {
        StopAAudio();
        g_audioStarted = false;
    }
    if (g_audioState != nullptr && g_audioStarted) {
        AndroidAudio_Pause(g_audioState);
        g_audioStarted = false;
    }
}

void RebuildAudio() {
    StopAudio();
    if (g_audioState != nullptr) {
        AndroidAudio_Shutdown(g_audioState);
        g_audioState = nullptr;
    }
    StartAudio();
}

}  // namespace

// ---------------------------------------------------------------------------
// RetroAchievements support. The achievements bridge (same shared library)
// reads guest RAM through these helpers and asks the core to hash a game the
// same way PPSSPP's own achievements integration does.
// ---------------------------------------------------------------------------
extern "C" void *EmuCoreANativeMemoryPointer() {
    return reinterpret_cast<void *>(Memory::GetPointerWriteUnchecked(PSP_GetKernelMemoryBase()));
}

extern "C" size_t EmuCoreANativeMemorySize() {
    return static_cast<size_t>(Memory::g_MemorySize);
}

namespace {

std::string FormatMd5Hash(const u8 digest[16]) {
    char hash[33];
    snprintf(hash, sizeof(hash), "%02x%02x%02x%02x%02x%02x%02x%02x%02x%02x%02x%02x%02x%02x%02x%02x",
             digest[0], digest[1], digest[2], digest[3], digest[4], digest[5], digest[6], digest[7],
             digest[8], digest[9], digest[10], digest[11], digest[12], digest[13], digest[14], digest[15]);
    return std::string(hash);
}

bool HashIsoMember(ISOFileSystem *fs, const std::string &member, md5_context *md5) {
    const int handle = fs->OpenFile(member, FILEACCESS_READ);
    if (handle < 0) return false;
    const uint32_t size = static_cast<uint32_t>(fs->SeekFile(handle, 0, FILEMOVE_END));
    fs->SeekFile(handle, 0, FILEMOVE_BEGIN);
    if (size == 0) {
        fs->CloseFile(handle);
        return false;
    }
    auto buffer = std::make_unique<u8[]>(size);
    const bool ok = fs->ReadFile(handle, buffer.get(), size) == size;
    fs->CloseFile(handle);
    if (!ok) return false;
    ppsspp_md5_update(md5, buffer.get(), static_cast<int>(size));
    return true;
}

}  // namespace

JNIEnv *getEnv();

namespace {

constexpr const char *kSafPrefix = "/__emucorea_saf__/";

// Opens an EmuCoreA SAF VFS path by asking the Java PspStorageBridge for a raw
// descriptor, then wrapping it in the same FdFileLoader used for booting. No
// image bytes are copied anywhere: reads go straight through pread64.
FileLoader *ConstructSafFileLoader(const std::string &path) {
    JNIEnv *env = getEnv();
    if (env == nullptr) return nullptr;
    jclass cls = env->FindClass("com/sbro/emucorea/core/PspStorageBridge");
    if (cls == nullptr) {
        env->ExceptionClear();
        return nullptr;
    }
    jmethodID open = env->GetStaticMethodID(cls, "open", "(Ljava/lang/String;)I");
    if (open == nullptr) {
        env->ExceptionClear();
        env->DeleteLocalRef(cls);
        return nullptr;
    }
    jstring jpath = env->NewStringUTF(path.c_str());
    const jint fd = env->CallStaticIntMethod(cls, open, jpath);
    env->DeleteLocalRef(jpath);
    env->DeleteLocalRef(cls);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return nullptr;
    }
    if (fd < 0) return nullptr;
    auto *loader = new FdFileLoader(fd, path);
    close(fd);  // FdFileLoader keeps its own duplicate.
    return loader;
}

}  // namespace

extern "C" bool EmuCoreANativeAchievementHash(const char *path, char *hash) {
    if (path == nullptr || *path == '\0' || hash == nullptr) return false;

    FileLoader *loader = nullptr;
    if (strncmp(path, kSafPrefix, strlen(kSafPrefix)) == 0) {
        loader = ConstructSafFileLoader(path);
    } else {
        loader = ConstructFileLoader(Path(path));
    }
    if (loader == nullptr) return false;
    std::string error;
    IdentifiedFileType fileType;
    loader = ResolveFileLoaderTarget(loader, &fileType, &error);

    std::string digest;
    switch (fileType) {
    case IdentifiedFileType::PSP_ISO:
    case IdentifiedFileType::PSP_ISO_NP: {
        std::shared_ptr<BlockDevice> blockDevice(ConstructBlockDevice(loader, &error));
        if (blockDevice) {
            md5_context md5;
            ppsspp_md5_starts(&md5);
            SequentialHandleAllocator alloc;
            auto fs = std::make_unique<ISOFileSystem>(&alloc, blockDevice);
            if (HashIsoMember(fs.get(), "PSP_GAME/PARAM.SFO", &md5) &&
                HashIsoMember(fs.get(), "PSP_GAME/SYSDIR/EBOOT.BIN", &md5)) {
                u8 out[16];
                ppsspp_md5_finish(&md5, out);
                digest = FormatMd5Hash(out);
            }
        }
        break;
    }
    case IdentifiedFileType::PSP_PBP:
    case IdentifiedFileType::PSP_PBP_DIRECTORY:
    case IdentifiedFileType::PSP_ELF: {
        md5_context md5;
        ppsspp_md5_starts(&md5);
        const size_t fileSize = static_cast<size_t>(std::min((s64)(1024 * 1024 * 64), loader->FileSize()));
        std::vector<u8> buffer(fileSize);
        loader->ReadAt(0, fileSize, buffer.data(), FileLoader::Flags::NONE);
        ppsspp_md5_update(&md5, buffer.data(), static_cast<int>(buffer.size()));
        u8 out[16];
        ppsspp_md5_finish(&md5, out);
        digest = FormatMd5Hash(out);
        break;
    }
    default:
        NLOGW("Unsupported file type for RetroAchievements hashing: %s", path);
        break;
    }

    delete loader;
    if (digest.empty()) return false;
    std::memcpy(hash, digest.c_str(), 32);
    hash[32] = '\0';
    return true;
}

// JNI helpers the core's Android text renderer expects from the platform layer.
JNIEnv *getEnv() {
    if (g_vm == nullptr) return nullptr;
    JNIEnv *env = nullptr;
    if (g_vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) != JNI_OK) {
        if (g_vm->AttachCurrentThread(&env, nullptr) != JNI_OK) return nullptr;
    }
    return env;
}

// The app's class loader, cached from the JVM's main thread in JNI_OnLoad.
// FindClass() cannot see application classes from arbitrary native threads, so
// the class loader has to be used explicitly (PPSSPP's own Android frontend
// does the same).
jobject g_classLoader = nullptr;
jmethodID g_loadClassMethod = nullptr;
// Application context handed to PPSSPP's TextRenderer / TextDrawerAndroid.
jobject g_appContext = nullptr;
std::mutex g_appContextMutex;

// PPSSPP expects a caller-owned local reference, including on native threads.
jobject Android_GetActivity(JNIEnv *env) {
    std::lock_guard<std::mutex> lock(g_appContextMutex);
    return g_appContext != nullptr ? env->NewLocalRef(g_appContext) : nullptr;
}

void CacheClassLoader(JNIEnv *env) {
    if (env == nullptr || g_classLoader != nullptr) return;
    jclass classClass = env->FindClass("java/lang/ClassLoader");
    if (classClass == nullptr) {
        env->ExceptionClear();
        return;
    }
    jmethodID getSystemClassLoader =
        env->GetStaticMethodID(classClass, "getSystemClassLoader", "()Ljava/lang/ClassLoader;");
    if (getSystemClassLoader != nullptr) {
        jobject loader = env->CallStaticObjectMethod(classClass, getSystemClassLoader);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
        } else if (loader != nullptr) {
            g_classLoader = env->NewGlobalRef(loader);
            env->DeleteLocalRef(loader);
        }
    }
    g_loadClassMethod = env->GetMethodID(classClass, "loadClass", "(Ljava/lang/String;)Ljava/lang/Class;");
    if (g_loadClassMethod == nullptr) env->ExceptionClear();
    env->DeleteLocalRef(classClass);
}

// The loader from an application object is guaranteed to see every app class;
// the system loader captured in JNI_OnLoad is not always the same instance.
void CacheClassLoaderFromContext(JNIEnv *env, jobject context) {
    if (env == nullptr || context == nullptr) return;
    jclass contextClass = env->GetObjectClass(context);
    if (contextClass == nullptr) {
        env->ExceptionClear();
        return;
    }
    jmethodID getClassLoader = env->GetMethodID(contextClass, "getClassLoader", "()Ljava/lang/ClassLoader;");
    if (getClassLoader != nullptr) {
        jobject loader = env->CallObjectMethod(context, getClassLoader);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
        } else if (loader != nullptr) {
            if (g_classLoader != nullptr) env->DeleteGlobalRef(g_classLoader);
            g_classLoader = env->NewGlobalRef(loader);
            env->DeleteLocalRef(loader);
            NLOGI("Cached the application class loader");
        }
    } else {
        env->ExceptionClear();
    }
    if (g_loadClassMethod == nullptr) {
        jclass classClass = env->FindClass("java/lang/ClassLoader");
        if (classClass != nullptr) {
            g_loadClassMethod =
                env->GetMethodID(classClass, "loadClass", "(Ljava/lang/String;)Ljava/lang/Class;");
            env->DeleteLocalRef(classClass);
        }
        if (env->ExceptionCheck()) env->ExceptionClear();
    }
    env->DeleteLocalRef(contextClass);
}

jclass findClass(const char *name) {
    JNIEnv *env = getEnv();
    if (env == nullptr) return nullptr;
    if (g_classLoader != nullptr && g_loadClassMethod != nullptr) {
        std::string dotted(name);
        std::replace(dotted.begin(), dotted.end(), '/', '.');
        jstring className = env->NewStringUTF(dotted.c_str());
        jobject cls = env->CallObjectMethod(g_classLoader, g_loadClassMethod, className);
        env->DeleteLocalRef(className);
        if (env->ExceptionCheck()) {
            if (env->ExceptionOccurred()) {
                NLOGW("loadClass(%s) failed", name);
            }
            env->ExceptionClear();
            return nullptr;
        }
        return static_cast<jclass>(cls);
    }
    NLOGW("No application class loader cached; falling back to FindClass(%s)", name);
    return env->FindClass(name);
}

void EmuCoreA_AttachThreadToJNI() {
    JNIEnv *env = nullptr;
    if (g_vm != nullptr && g_vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) == JNI_EDETACHED) {
        g_vm->AttachCurrentThread(&env, nullptr);
    }
}

void EmuCoreA_DetachThreadFromJNI() {
    if (g_vm != nullptr) {
        JNIEnv *env = nullptr;
        if (g_vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) == JNI_OK) {
            g_vm->DetachCurrentThread();
        }
    }
}

// ---------------------------------------------------------------------------
// System callbacks required by the core.
// ---------------------------------------------------------------------------
void System_AudioPushSamples(const int32_t *audio, int numSamples, float volume) {
    if (audio != nullptr) {
        g_resampler.PushSamples(audio, numSamples, volume);
    } else {
        g_resampler.Clear();
    }
}

void System_AudioGetDebugStats(char *buf, size_t bufSize) {
    if (buf != nullptr) {
        g_resampler.GetAudioDebugStats(buf, bufSize);
    } else {
        g_resampler.ResetStatCounters();
    }
}

void System_AudioClear() {
    g_resampler.Clear();
}

#if PPSSPP_PLATFORM(ANDROID)
bool System_AudioRecordingIsAvailable() { return false; }
bool System_AudioRecordingState() { return false; }
#endif

int64_t System_GetPropertyInt(SystemProperty prop) {
    switch (prop) {
    case SYSPROP_AUDIO_SAMPLE_RATE:
        return AudioOutputSampleRate();
    case SYSPROP_AUDIO_FRAMES_PER_BUFFER:
        // StereoResampler sizes its ring so one output callback never
        // underruns; without this it stays at 1680 samples, pads silence on
        // every larger callback and the padding is audible as crackle.
        return AudioOutputFramesPerBuffer();
    case SYSPROP_DEVICE_TYPE:
        return DEVICE_TYPE_MOBILE;
    case SYSPROP_DISPLAY_XRES:
        return g_display.pixel_xres > 0 ? g_display.pixel_xres : g_displayWidth;
    case SYSPROP_DISPLAY_YRES:
        return g_display.pixel_yres > 0 ? g_display.pixel_yres : g_displayHeight;
    case SYSPROP_DISPLAY_DPI:
        return 240;
#if PPSSPP_PLATFORM(ANDROID)
    case SYSPROP_SYSTEMVERSION: {
        char sdk[PROP_VALUE_MAX] = {0};
        if (__system_property_get("ro.build.version.sdk", sdk) != 0) {
            return atoi(sdk);
        }
        return -1;
    }
#endif
    default:
        break;
    }
    return -1;
}

float System_GetPropertyFloat(SystemProperty prop) {
    switch (prop) {
    case SYSPROP_DISPLAY_REFRESH_RATE:
        return g_displayRefreshRate;
    case SYSPROP_DISPLAY_SAFE_INSET_LEFT:
    case SYSPROP_DISPLAY_SAFE_INSET_RIGHT:
    case SYSPROP_DISPLAY_SAFE_INSET_TOP:
    case SYSPROP_DISPLAY_SAFE_INSET_BOTTOM:
        return 0.0f;
    default:
        break;
    }
    return -1;
}

bool System_GetPropertyBool(SystemProperty prop) {
    switch (prop) {
    case SYSPROP_CAN_JIT:
        return true;
    case SYSPROP_SUPPORTS_HTTPS:
        return g_networkInitialized && !g_Config.bDisableHTTPS && net::HTTPSAvailable();
    case SYSPROP_IS_HEADLESS:
    case SYSPROP_ANDROID_SCOPED_STORAGE:
    case SYSPROP_SUPPORTS_PERMISSIONS:
    case SYSPROP_HAS_TEXT_INPUT_DIALOG:
    case SYSPROP_SUPPORTS_SUSTAINED_PERF_MODE:
        return false;
    default:
        return false;
    }
}

std::string System_GetProperty(SystemProperty prop) {
    switch (prop) {
    case SYSPROP_NAME:
        return "EmuCoreA";
    case SYSPROP_BOARDNAME:
        return System_GetProperty(SYSPROP_NAME);
    default:
        return "";
    }
}
std::vector<std::string> System_GetPropertyStringVec(SystemProperty prop) { return {}; }

void System_Notify(SystemNotification notification) {
    switch (notification) {
    default:
        break;
    }
}

bool System_MakeRequest(SystemRequestType type, int requestId, const std::string &param1,
                        const std::string &param2, int64_t param3, int64_t param4) {
    return false;
}

void System_PostUIMessage(UIMessage message, std::string_view param) {}
void System_RunOnMainThread(std::function<void()>) {}
void NativeFrame(GraphicsContext *graphicsContext) {}
void NativeResized() {}
void System_Toast(std::string_view str) {}
void System_LaunchUrl(LaunchUrlType urlType, std::string_view url) {}
PermissionStatus System_GetPermissionStatus(SystemPermission permission) {
    return PERMISSION_STATUS_GRANTED;
}
void System_AskForPermission(SystemPermission permission) {}
std::vector<std::string> System_GetCameraDeviceList() { return {}; }

bool NativeSaveSecret(std::string_view nameOfSecret, std::string_view data) { return false; }
std::string NativeLoadSecret(std::string_view nameOfSecret) { return ""; }

// ---------------------------------------------------------------------------
// Boot / render.
// ---------------------------------------------------------------------------
namespace {

const char *RendererName(int renderer) {
    switch (renderer) {
    case kRendererSoftware: return "Software";
    case kRendererOpenGL: return "OpenGL";
    case kRendererVulkan: return "Vulkan";
    default: return "Unknown";
    }
}

void SetDriverLabel(std::string label) {
    if (label.size() > 28) label.resize(28);
    std::lock_guard<std::mutex> lock(g_driverLabelMutex);
    g_driverLabel = std::move(label);
}

std::string LowerAscii(std::string text) {
    for (char &c : text) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return text;
}

// "malisx2-0.5.1-308fe121c7" -> "MaliSX2 0.5.1" (same rules as EmuCoreX's overlay label).
std::string FriendlyCustomDriverName(const std::string &folder) {
    std::vector<std::string> tokens;
    std::string current;
    for (const char c : folder) {
        if (c == '-' || c == '_' || c == ' ') {
            if (!current.empty()) tokens.push_back(std::move(current));
            current.clear();
        } else {
            current.push_back(c);
        }
    }
    if (!current.empty()) tokens.push_back(std::move(current));

    const auto isVersion = [](const std::string &t) {
        size_t i = (!t.empty() && (t[0] == 'v' || t[0] == 'V')) ? 1 : 0;
        if (i >= t.size() || t[i] < '0' || t[i] > '9') return false;
        bool dot = false;
        for (; i < t.size(); i++) {
            if (t[i] == '.') dot = true;
            else if (t[i] < '0' || t[i] > '9') return false;
        }
        return dot;
    };
    const auto isHash = [](const std::string &t) {
        if (t.size() < 7) return false;
        for (const char c : t) {
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F'))) return false;
        }
        return true;
    };

    std::string version;
    std::vector<std::string> words;
    for (const std::string &token : tokens) {
        if (version.empty() && isVersion(token)) {
            version = (token[0] == 'v' || token[0] == 'V') ? token.substr(1) : token;
            continue;
        }
        if (isHash(token) || !version.empty()) continue;
        if (LowerAscii(token) == "android") continue;
        words.push_back(token);
    }
    // No dotted version ("turnip-axfl3-003-android"): the tail after the name is the version tag.
    if (version.empty() && words.size() > 1) {
        for (size_t i = 1; i < words.size(); i++) {
            if (!version.empty()) version.push_back('-');
            version += words[i];
        }
        words.resize(1);
    }

    std::string name;
    for (const std::string &token : words) {
        std::string word = token;
        const std::string lower = LowerAscii(word);
        if (lower == "malisx2") word = "MaliSX2";
        else if (lower == "panvk") word = "PanVK";
        else if (!word.empty()) word[0] = static_cast<char>(std::toupper(static_cast<unsigned char>(word[0])));
        if (!name.empty()) name.push_back(' ');
        name += word;
    }
    if (name.empty()) name = folder;
    return version.empty() ? name : (name + " " + version);
}

// "...v1.r40p0-01eac0.b025..." -> "r40p0"; empty when no Mali release token is present.
std::string ExtractMaliRelease(const std::string &text) {
    for (size_t i = 0; i + 3 < text.size(); i++) {
        if (text[i] != 'r' || (i > 0 && std::isalnum(static_cast<unsigned char>(text[i - 1])))) continue;
        size_t j = i + 1;
        while (j < text.size() && std::isdigit(static_cast<unsigned char>(text[j]))) j++;
        if (j == i + 1 || j >= text.size() || text[j] != 'p') continue;
        size_t k = j + 1;
        while (k < text.size() && std::isdigit(static_cast<unsigned char>(text[k]))) k++;
        if (k == j + 1) continue;
        return text.substr(i, k - i);
    }
    return {};
}

// "V@0744.0 (...)" -> "V@0744.0"; empty when absent.
std::string ExtractQualcommToken(const std::string &text) {
    const size_t pos = text.find("V@");
    if (pos == std::string::npos) return {};
    size_t end = pos;
    while (end < text.size() && text[end] != ' ' && text[end] != ',' && text[end] != '(' && text[end] != '\n') end++;
    return text.substr(pos, end - pos);
}

// Short system-driver version ("r40p0", "V@0744.0", "512.744"); empty when unknown.
std::string ShortSystemDriverVersion(uint32_t vendorId, const std::string &info, uint32_t driverVersion) {
    std::string result;
    if (vendorId == 0x13B5) result = ExtractMaliRelease(info);
    else if (vendorId == 0x5143) result = ExtractQualcommToken(info);
    if (result.empty() && vendorId == 0x5143) {
        char buf[32];
        snprintf(buf, sizeof(buf), "%u.%u", VK_VERSION_MAJOR(driverVersion), VK_VERSION_MINOR(driverVersion));
        result = buf;
    }
    if (result.empty()) result = info;
    if (result.empty()) {
        char buf[48];
        snprintf(buf, sizeof(buf), "%u.%u.%u", VK_VERSION_MAJOR(driverVersion), VK_VERSION_MINOR(driverVersion),
                 VK_VERSION_PATCH(driverVersion));
        return buf;
    }
    // Generic: first token up to ' ', '-', ',', '('; drop a leading "v1.".
    const size_t cut = result.find_first_of(" -,(\n\r");
    if (cut != std::string::npos) result.resize(cut);
    if (result.size() > 3 && (result[0] == 'v' || result[0] == 'V') && result[1] == '1' && result[2] == '.') {
        result.erase(0, 3);
    }
    if (result.size() > 13) result.resize(13);
    return result;
}

// Overlay "Driver:" text for the device that was just created. A loaded custom
// driver shows its package name; the system driver shows "System <version>".
// Called with the Vulkan instance alive (right after InitAPI).
std::string BuildDriverLabel(VulkanContext *vulkan) {
    if (vulkan == nullptr) return {};
    const VkPhysicalDeviceProperties &props = vulkan->GetPhysicalDeviceProperties().properties;

    std::string driverName;
    std::string driverInfo;
    if (vkGetPhysicalDeviceProperties2 != nullptr && props.apiVersion >= VK_API_VERSION_1_1) {
        bool hasDriverProperties = props.apiVersion >= VK_API_VERSION_1_2;
        if (!hasDriverProperties) {
            for (const VkExtensionProperties &ext : vulkan->GetDeviceExtensionsAvailable()) {
                if (strcmp(ext.extensionName, VK_KHR_DRIVER_PROPERTIES_EXTENSION_NAME) == 0) {
                    hasDriverProperties = true;
                    break;
                }
            }
        }
        if (hasDriverProperties) {
            VkPhysicalDeviceDriverProperties driver{VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_DRIVER_PROPERTIES};
            VkPhysicalDeviceProperties2 props2{VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PROPERTIES_2};
            props2.pNext = &driver;
            vkGetPhysicalDeviceProperties2(vulkan->GetCurrentPhysicalDevice(), &props2);
            driver.driverName[VK_MAX_DRIVER_NAME_SIZE - 1] = '\0';
            driver.driverInfo[VK_MAX_DRIVER_INFO_SIZE - 1] = '\0';
            driverName = driver.driverName;
            driverInfo = driver.driverInfo;
        }
    }
    // What the created device itself reports: proves which driver really runs.
    NLOGI("Vulkan device driver: name='%s' info='%s' version=0x%08x api=%u.%u.%u custom=%d",
          driverName.c_str(), driverInfo.c_str(), props.driverVersion,
          VK_API_VERSION_MAJOR(props.apiVersion), VK_API_VERSION_MINOR(props.apiVersion),
          VK_API_VERSION_PATCH(props.apiVersion), VulkanCustomDriverLibraryLoaded() ? 1 : 0);

    if (VulkanCustomDriverLibraryLoaded()) {
        // ".../drivers/<package>/<library>.so" -> the package folder name.
        std::string folder;
        const size_t slash = g_requestedCustomDriverPath.find_last_of('/');
        if (slash != std::string::npos && slash > 0) {
            const size_t prev = g_requestedCustomDriverPath.find_last_of('/', slash - 1);
            const size_t begin = prev == std::string::npos ? 0 : prev + 1;
            folder = g_requestedCustomDriverPath.substr(begin, slash - begin);
        }
        if (!folder.empty()) return FriendlyCustomDriverName(folder);
        if (!driverName.empty()) return driverName;
    }
    const std::string version = ShortSystemDriverVersion(props.vendorID, driverInfo, props.driverVersion);
    return version.empty() ? std::string("System") : "System " + version;
}

// Creates the graphics context for the renderer stored by nativeSetRenderer.
// Must run before PSP_Init, because BootGame picks the GPU core from it.
bool CreateGraphicsContext() {
    if (g_graphicsContext != nullptr) return true;
    SetDriverLabel({});

    const int requested = g_requestedRenderer.load();
    if (requested == kRendererOpenGL) {
        g_Config.bSoftwareRendering = false;
        g_activeRenderer = kRendererOpenGL;
        // PPSSPP's GL backend renders through its render manager queue; the
        // EGL context is created on the frame thread in InitGLOnFrameThread()
        // once a surface exists. InitAPI is a no-op for this context type.
        g_graphicsContext = new OpenGLGraphicsContext();
        Core_SetGraphicsContext(g_graphicsContext);
        SetGPUBackend(GPUBackend::OPENGL);
        NLOGI("OpenGL ES renderer selected");
        return true;
    }
    if (requested == kRendererSoftware) {
        // PPSSPP's software rasterizer still presents through a GPU context,
        // but all rendering happens on the CPU. Vulkan is the most reliable
        // presentation backend on Android. The internal resolution is forced
        // to 1x exactly like the standalone app does.
        g_activeRenderer = kRendererSoftware;
        g_Config.bSoftwareRendering = true;
        g_Config.iInternalResolution = 1;
        g_graphicsContext = new VulkanGraphicsContext();
        std::string deviceName;
        std::string error;
        if (!g_graphicsContext->InitAPI(nullptr, &deviceName, &error)) {
            NLOGE("Vulkan InitAPI failed for software rendering: %s", error.c_str());
            delete g_graphicsContext;
            g_graphicsContext = nullptr;
            g_Config.bSoftwareRendering = false;
            return false;
        }
        Core_SetGraphicsContext(g_graphicsContext);
        SetGPUBackend(GPUBackend::VULKAN);
        NLOGI("Software renderer selected (presentation via Vulkan)");
        return true;
    }
    g_Config.bSoftwareRendering = false;
    g_activeRenderer = kRendererVulkan;

    g_graphicsContext = new VulkanGraphicsContext();
    std::string deviceName;
    std::string error;
    if (!g_graphicsContext->InitAPI(nullptr, &deviceName, &error)) {
        NLOGE("Vulkan InitAPI failed: %s", error.c_str());
        delete g_graphicsContext;
        g_graphicsContext = nullptr;
        return false;
    }
    Core_SetGraphicsContext(g_graphicsContext);
    SetGPUBackend(GPUBackend::VULKAN);
    SetDriverLabel(BuildDriverLabel(static_cast<VulkanContext *>(g_graphicsContext->GetAPIContext())));
    NLOGI("%s renderer initialized (Vulkan API: %s)", RendererName(g_activeRenderer),
          deviceName.c_str());
    return true;
}

// Creates the EGL display/config/context shared by all sessions. Runs on the
// frame thread, which owns the context from then on.
bool CreateEGLContext() {
    if (g_eglDisplay != EGL_NO_DISPLAY && g_eglContext != EGL_NO_CONTEXT) return true;

    g_eglDisplay = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (g_eglDisplay == EGL_NO_DISPLAY) {
        NLOGE("eglGetDisplay failed");
        return false;
    }
    EGLint major = 0;
    EGLint minor = 0;
    if (!eglInitialize(g_eglDisplay, &major, &minor)) {
        NLOGE("eglInitialize failed: 0x%x", eglGetError());
        g_eglDisplay = EGL_NO_DISPLAY;
        return false;
    }

    const EGLint configAttribs[] = {
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
        EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
        EGL_RED_SIZE, 8,
        EGL_GREEN_SIZE, 8,
        EGL_BLUE_SIZE, 8,
        EGL_ALPHA_SIZE, 8,
        EGL_DEPTH_SIZE, 24,
        EGL_STENCIL_SIZE, 8,
        EGL_NONE
    };
    EGLint numConfigs = 0;
    if (!eglChooseConfig(g_eglDisplay, configAttribs, &g_eglConfig, 1, &numConfigs) || numConfigs == 0) {
        const EGLint fallbackAttribs[] = {
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
            EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
            EGL_NONE
        };
        if (!eglChooseConfig(g_eglDisplay, fallbackAttribs, &g_eglConfig, 1, &numConfigs) ||
            numConfigs == 0) {
            NLOGE("eglChooseConfig failed: 0x%x", eglGetError());
            return false;
        }
    }

    // PPSSPP prefers a GLES3 context but still supports GLES2 devices; try 3
    // first and fall back like the standalone app does.
    const EGLint contextAttribs3[] = { EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE };
    g_eglContext = eglCreateContext(g_eglDisplay, g_eglConfig, EGL_NO_CONTEXT, contextAttribs3);
    if (g_eglContext == EGL_NO_CONTEXT) {
        const EGLint contextAttribs2[] = { EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE };
        g_eglContext = eglCreateContext(g_eglDisplay, g_eglConfig, EGL_NO_CONTEXT, contextAttribs2);
    }
    if (g_eglContext == EGL_NO_CONTEXT) {
        NLOGE("eglCreateContext failed: 0x%x", eglGetError());
        return false;
    }
    NLOGI("EGL %d.%d context created", (int)major, (int)minor);
    return true;
}

// The render thread's whole life: acquire the EGL context, build the draw
// context/render manager, then drain the command queue (which also performs
// the buffer swap) until the emu side asks us to exit.
void GLRenderThreadMain() {
    SetCurrentThreadName("EmuCoreA-GLRender");
    g_glRenderTid.store(static_cast<int32_t>(gettid()), std::memory_order_release);

    if (!eglMakeCurrent(g_eglDisplay, g_eglSurface, g_eglSurface, g_eglContext)) {
        NLOGE("eglMakeCurrent failed on the render thread: 0x%x", eglGetError());
        std::lock_guard<std::mutex> lock(g_glStateMutex);
        g_glInitDone = true;
        g_glInitOk = false;
        g_glStateCv.notify_all();
        return;
    }

    // InitSurface creates the draw context and the render manager, so it must
    // run before ThreadStart (which creates the manager's device objects).
    std::string error;
    if (!g_graphicsContext->InitSurface(WINDOWSYSTEM_ANDROID, nullptr, nullptr, &error)) {
        NLOGE("OpenGL InitSurface failed: %s", error.c_str());
        std::lock_guard<std::mutex> lock(g_glStateMutex);
        g_glInitDone = true;
        g_glInitOk = false;
        g_glStateCv.notify_all();
        eglMakeCurrent(g_eglDisplay, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        return;
    }

    Draw::DrawContext *draw = g_graphicsContext->GetDrawContext();
    auto *renderManager =
        draw != nullptr
            ? reinterpret_cast<GLRenderManager *>(draw->GetNativeObject(Draw::NativeObject::RENDER_MANAGER))
            : nullptr;
    if (renderManager != nullptr) {
        EGLint contextVersion = 0;
        eglQueryContext(g_eglDisplay, g_eglContext, EGL_CONTEXT_CLIENT_VERSION, &contextVersion);
        const bool supportsShaderPresentation = contextVersion >= 3;
        // A self-owned EGL surface swaps here (the Java app lets GLSurfaceView
        // do it). The swap is deliberately not vsynced: the core already paces
        // frames in FrameTiming::PostSubmit, and double throttling halves the
        // frame rate (30 fps instead of 60) on 60 Hz panels.
        renderManager->SetSwapIntervalFunction([](int) {
            if (g_eglDisplay != EGL_NO_DISPLAY) eglSwapInterval(g_eglDisplay, 0);
        });
        renderManager->SetSwapFunction([supportsShaderPresentation]() {
            if (g_glPresentationError.load(std::memory_order_acquire) != EGL_SUCCESS) return;
            if (g_eglDisplay != EGL_NO_DISPLAY && g_eglSurface != EGL_NO_SURFACE) {
                if (supportsShaderPresentation && emucorer::shader_chain::IsEnabled()) {
                    EGLint width = 0, height = 0;
                    if (eglQuerySurface(g_eglDisplay, g_eglSurface, EGL_WIDTH, &width) &&
                        eglQuerySurface(g_eglDisplay, g_eglSurface, EGL_HEIGHT, &height)) {
                        // Commands for this frame have completed on the GL
                        // thread. Filter its actual backbuffer immediately
                        // before swap, including the core's aspect-ratio bars.
                        emucorea::shader_chain_present::Present(
                            0, 0, 0, width, height, width, height, 0, 0, width, height);
                    }
                }
                if (!eglSwapBuffers(g_eglDisplay, g_eglSurface)) {
                    const EGLint error = eglGetError();
                    g_glPresentationError.store(error != EGL_SUCCESS ? error : EGL_BAD_SURFACE,
                                                std::memory_order_release);
                }
            }
        });
    }

    g_graphicsContext->ThreadStart();

    {
        std::lock_guard<std::mutex> lock(g_glStateMutex);
        g_glInitDone = true;
        g_glInitOk = true;
        g_glStateCv.notify_all();
    }

    // Blocks inside until a full frame (with a swap) was processed, or until
    // NotifyEmuThreadExit queues the exit task.
    while (g_graphicsContext->ThreadFrame()) {
    }
    // librashader and its GL objects belong to this still-current EGL context.
    emucorea::shader_chain_present::Destroy();
    g_graphicsContext->ThreadEnd();
    eglMakeCurrent(g_eglDisplay, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    NLOGI("OpenGL render thread finished");
}

// Brings up the OpenGL backend. Runs on the frame thread and blocks until the
// render thread has created the draw context, so the boot path can rely on it.
bool InitGLOnFrameThread() {
    if (g_glInitialized) return true;
    if (g_glWindow == nullptr) return false;
    if (!CreateEGLContext()) return false;

    if (g_eglSurface == EGL_NO_SURFACE) {
        g_eglSurface = eglCreateWindowSurface(g_eglDisplay, g_eglConfig, g_glWindow, nullptr);
        if (g_eglSurface == EGL_NO_SURFACE) {
            NLOGE("eglCreateWindowSurface failed: 0x%x", eglGetError());
            return false;
        }
    }

    {
        std::lock_guard<std::mutex> lock(g_glStateMutex);
        g_glInitDone = false;
        g_glInitOk = false;
    }
    g_glPresentationError.store(EGL_SUCCESS, std::memory_order_release);
    g_glRenderThread = std::thread(GLRenderThreadMain);
    {
        std::unique_lock<std::mutex> lock(g_glStateMutex);
        g_glStateCv.wait(lock, [] { return g_glInitDone; });
    }
    if (!g_glInitOk) {
        if (g_glRenderThread.joinable()) g_glRenderThread.join();
        g_glRenderTid.store(0, std::memory_order_release);
        return false;
    }

    g_glInitialized = true;
    auto *draw = g_graphicsContext->GetDrawContext();
    draw->SetTargetSize(g_display.pixel_xres, g_display.pixel_yres);
    if (gpu != nullptr && g_booted) {
        gpu->DeviceRestore(draw);
        gpu->NotifyDisplayResized();
    }
    NLOGI("OpenGL ES surface ready");
    return true;
}

void ShutdownGLOnFrameThread() {
    if (!g_glInitialized) return;
    // Wakes the render thread out of ThreadFrame() and lets it run ThreadEnd.
    g_graphicsContext->NotifyEmuThreadExit();
    if (g_glRenderThread.joinable()) g_glRenderThread.join();
    g_glRenderTid.store(0, std::memory_order_release);
    g_graphicsContext->ShutdownSurface();
    g_glInitialized = false;
}

// Releases the EGL surface/context/display. Safe to call when GL was never
// brought up.
void DestroyEGL() {
    if (g_eglDisplay == EGL_NO_DISPLAY) return;
    eglMakeCurrent(g_eglDisplay, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    if (g_eglSurface != EGL_NO_SURFACE) {
        eglDestroySurface(g_eglDisplay, g_eglSurface);
        g_eglSurface = EGL_NO_SURFACE;
    }
    if (g_eglContext != EGL_NO_CONTEXT) {
        eglDestroyContext(g_eglDisplay, g_eglContext);
        g_eglContext = EGL_NO_CONTEXT;
    }
    eglTerminate(g_eglDisplay);
    eglReleaseThread();
    g_eglDisplay = EGL_NO_DISPLAY;
    g_eglConfig = nullptr;
}

void DestroyEGLSurface() {
    if (g_eglDisplay == EGL_NO_DISPLAY || g_eglSurface == EGL_NO_SURFACE) return;
    eglMakeCurrent(g_eglDisplay, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    eglDestroySurface(g_eglDisplay, g_eglSurface);
    g_eglSurface = EGL_NO_SURFACE;
}

// Called on the frame thread after the frontend has applied startup options.
// Registration with UPnP disabled is inert. UPnP enabled without WLAN must not
// start router discovery, including when stale options survive nativeShutdown.
void ReconcileUPnPService() {
    if (!g_networkInitialized) return;
    if (g_Config.bEnableUPnP && !g_Config.bEnableWlan) {
        if (g_upnpInitialized) {
            __UPnPShutdown();
            g_upnpInitialized = false;
        }
        return;
    }
    if (!g_upnpInitialized) {
        __UPnPInit(2000);
        g_upnpInitialized = true;
    } else {
        UPnP_Notify();
    }
}

// Takes ownership of preOpenedLoader: on success the core deletes it during
// CPU_Shutdown, on failure it is deleted here so a failed boot cannot leak the
// (possibly pre-opened) loader.
bool BootGame(const std::string &gamePath, FileLoader *preOpenedLoader) {
    if (g_graphicsContext == nullptr) {
        delete preOpenedLoader;
        return false;
    }

    CoreParameter coreParam{};
    coreParam.enableSound = true;
    coreParam.fileToStart = Path(gamePath);
    coreParam.fileLoader = preOpenedLoader;
    if (preOpenedLoader != nullptr && coreParam.fileToStart.empty()) {
        coreParam.fileToStart = preOpenedLoader->GetPath();
    }
    coreParam.startBreak = false;
    coreParam.headLess = false;
    coreParam.loadGameConfigs = false;
    coreParam.updateRecent = false;
    coreParam.graphicsContext = g_graphicsContext;
    coreParam.gpuCore = g_activeRenderer == kRendererOpenGL ? GPUCORE_GLES
                        : g_activeRenderer == kRendererSoftware ? GPUCORE_SOFTWARE
                                                                 : GPUCORE_VULKAN;
    if (g_activeRenderer == kRendererSoftware) {
        coreParam.renderWidth = 480;
        coreParam.renderHeight = 272;
    }
    coreParam.cpuCore = static_cast<CPUCore>(g_Config.iCpuCore);
    coreParam.bUseVertexDecoderJit = true;
    coreParam.fpsLimit = g_requestedFpsLimit;
    coreParam.fastForward = g_fastForward;

    // Output/display size drives the presentation viewport. Without it
    // (zero-initialized CoreParameter) every frame is drawn into a 0x0
    // viewport, which presents as a black screen. Mirrors EmuScreen::bootGame.
    const int displayWidth = g_display.pixel_xres > 0 ? g_display.pixel_xres : g_displayWidth;
    const int displayHeight = g_display.pixel_yres > 0 ? g_display.pixel_yres : g_displayHeight;
    coreParam.pixelWidth = displayWidth;
    coreParam.pixelHeight = displayHeight;
    if (g_activeRenderer == kRendererSoftware) {
        g_Config.iInternalResolution = 1;
        coreParam.renderWidth = 480;
        coreParam.renderHeight = 272;
    } else if (g_Config.iInternalResolution == 0) {
        coreParam.renderWidth = displayWidth;
        coreParam.renderHeight = displayHeight;
    } else {
        coreParam.renderWidth = 480 * g_Config.iInternalResolution;
        coreParam.renderHeight = 272 * g_Config.iInternalResolution;
    }
    NLOGI("Display %dx%d render %dx%d", coreParam.pixelWidth, coreParam.pixelHeight,
          coreParam.renderWidth, coreParam.renderHeight);

    // Asynchronous boot, exactly like the libretro wrapper: the loader thread
    // runs in the background and PSP_InitUpdate is polled from the frame loop
    // once the surface (and with it the draw context) is ready.
    ReconcileUPnPService();
    if (!PSP_InitStart(coreParam)) {
        g_bootError = coreParam.errorString.empty() ? "Unable to start the PSP loader" : coreParam.errorString;
        NLOGE("PSP_InitStart failed: %s", g_bootError.c_str());
        // PSP_InitStart only fails before it adopts the parameter, so the
        // loader is still ours to release.
        delete preOpenedLoader;
        return false;
    }
    g_bootError.clear();
    g_pendingBoot = true;
    NLOGI("Game boot started: %s", coreParam.fileToStart.c_str());
    return true;
}

// The loader initializes GPU resources on its own thread. Keep its draw
// context alive until it has finished before replacing an Android surface.
void FinishBootBeforeSurfaceChange() {
    if (!g_pendingBoot) return;
    // PSP_InitUpdate is what joins the loader thread and moves the boot state
    // past Booting. Polling PollBootState here would wait forever.
    BootState state = BootState::Booting;
    while (state == BootState::Booting) {
        state = PSP_InitUpdate(&g_bootError);
        if (state == BootState::Booting) sleep_ms(5, "surface-wait-loader");
    }
    g_pendingBoot = false;
    if (state == BootState::Complete) {
        g_booted = true;
        coreState = PSP_CoreParameter().startBreak ? CORE_STEPPING_CPU : CORE_RUNNING_CPU;
        UpdateUIState(UISTATE_INGAME);
        System_Notify(SystemNotification::BOOT_DONE);
    } else if (g_bootError.empty()) {
        g_bootError = "The PSP loader failed";
    }
}

void InstallShaderPresentationIfNeeded() {
#if defined(EMUCOREA_HAVE_LIBRASHADER)
    if (g_activeRenderer == kRendererOpenGL || !emucorer::shader_chain::IsEnabled()) return;
    auto *vulkan = static_cast<VulkanContext *>(g_graphicsContext->GetAPIContext());
    if (vulkan == nullptr || vulkan->GetPresentation() != nullptr) return;
    auto *draw = g_graphicsContext->GetDrawContext();
    // LOST_BACKBUFFER stops the render thread and waits for queued GPU work.
    // Rebuild its views once when enabling a preset during a live session.
    draw->HandleEvent(Draw::Event::LOST_BACKBUFFER, vulkan->GetBackbufferWidth(), vulkan->GetBackbufferHeight());
    auto presentation = std::make_unique<NativeVulkanPresentation>(vulkan);
    if (presentation->Create(vulkan)) {
        vulkan->SetPresentation(std::move(presentation));
        NLOGI("Shader chain presentation installed");
    } else {
        NLOGW("Shader chain presentation unavailable; using the direct swapchain path");
    }
    draw->HandleEvent(Draw::Event::GOT_BACKBUFFER, vulkan->GetBackbufferWidth(), vulkan->GetBackbufferHeight());
#endif
}

bool CheckPresentationSurface() {
    if (g_activeRenderer == kRendererOpenGL) {
        if (!g_glInitialized) return true;
        const EGLint error = g_glPresentationError.load(std::memory_order_acquire);
        if (error == EGL_SUCCESS) return true;
        char detail[96];
        snprintf(detail, sizeof(detail), "The OpenGL ES presentation surface was lost (EGL error 0x%x)", error);
        g_bootError = detail;
    } else {
        if (static_cast<VulkanGraphicsContext *>(g_graphicsContext)->IsSurfaceValid()) return true;
        g_bootError = "The Vulkan presentation surface was lost";
    }
    // Keep ownership of the context until normal detach/shutdown releases it.
    // Rendering or recreating views on a retired swapchain can crash drivers.
    g_surfaceFailed = true;
    StopAudio();
    return false;
}

// ADPF (Android performance hint) session for the frame pipeline: the frame
// thread that runs RunFrame (CoreRuntime's loop) and the renderer's submission
// thread (EmuCoreA-GLRender, or PPSSPP's own VulkanRenderMan thread, which the
// software renderer also presents through). Each completed frame reports its
// wall time against the speed-limit target, so a governor that drops clocks
// while the screen is not touched sees the overrun and raises them again.
// The session is closed while paused, without a surface, while unthrottled
// and on shutdown, and recreated by the next completed frame.
// All of this runs with g_nativeFrameMutex held.
constexpr char kVulkanRenderThreadName[] = "VulkanRenderMan";  // VulkanRenderManager::RenderThreadFunc
constexpr int64_t kAdpfRenderLookupIntervalNs = 2'000'000'000;

struct AdpfFrameState {
    bool sessionRequested = false;  // UpdateSessionThreads ran for the signature below
    int32_t emuTid = 0;
    int32_t renderTid = 0;
    int64_t targetNs = 0;
    bool previousFrameCompleted = false;
    int64_t lastFrameNs = 0;
    int64_t lastEmuUs = 0;
    int32_t vulkanRenderTid = 0;
    int64_t lastRenderLookupNs = 0;
#ifndef NDEBUG
    int64_t statsStartNs = 0;
    int statsFrames = 0;
    int64_t statsActualNs = 0;
#endif
};
AdpfFrameState g_adpf;

int64_t MonotonicNs() {
    return std::chrono::duration_cast<std::chrono::nanoseconds>(
        std::chrono::steady_clock::now().time_since_epoch()).count();
}

bool ThreadHasName(int32_t tid, const char *name) {
    char path[64];
    snprintf(path, sizeof(path), "/proc/self/task/%d/comm", static_cast<int>(tid));
    FILE *file = fopen(path, "re");
    if (file == nullptr) return false;
    char comm[32] = {};
    const bool read = fgets(comm, sizeof(comm), file) != nullptr;
    fclose(file);
    if (!read) return false;
    comm[strcspn(comm, "\n")] = '\0';
    return strcmp(comm, name) == 0;
}

// Finds a thread of this process by its kernel name. PPSSPP owns the Vulkan
// render thread, so looking it up here keeps the vendored core untouched.
int32_t FindThreadByName(const char *name) {
    DIR *dir = opendir("/proc/self/task");
    if (dir == nullptr) return 0;
    int32_t found = 0;
    while (dirent *entry = readdir(dir)) {
        const int tid = atoi(entry->d_name);
        if (tid > 0 && ThreadHasName(tid, name)) {
            found = tid;
            break;
        }
    }
    closedir(dir);
    return found;
}

int32_t ResolveAdpfRenderTid(int64_t nowNs) {
    if (g_activeRenderer == kRendererOpenGL) return g_glRenderTid.load(std::memory_order_acquire);
    // The Vulkan render thread restarts with the swapchain, so the cached id
    // is revalidated every couple of seconds and looked up again when gone.
    if (g_adpf.lastRenderLookupNs != 0 && nowNs - g_adpf.lastRenderLookupNs < kAdpfRenderLookupIntervalNs) {
        return g_adpf.vulkanRenderTid;
    }
    g_adpf.lastRenderLookupNs = nowNs;
    if (g_adpf.vulkanRenderTid <= 0 || !ThreadHasName(g_adpf.vulkanRenderTid, kVulkanRenderThreadName)) {
        g_adpf.vulkanRenderTid = FindThreadByName(kVulkanRenderThreadName);
    }
    return g_adpf.vulkanRenderTid;
}

// Closes the session (if any) and forgets the frame chain; the next completed
// frame recreates it.
void AdpfClose() {
    if (g_adpf.sessionRequested) {
        emucorea::adpf::Shutdown();
        NLOGI("ADPF session closed");
    }
    g_adpf = AdpfFrameState{};
}

// The renderer's threads may have been restarted: look them up again and do
// not measure across the gap.
void AdpfRenderThreadsChanged() {
    g_adpf.lastRenderLookupNs = 0;
    g_adpf.previousFrameCompleted = false;
}

void AdpfOnFrameCompleted(bool chained) {
    const int64_t nowNs = MonotonicNs();
    const int64_t emuUs = CoreTiming::GetGlobalTimeUs();
    // 0 while fast-forwarding or with the limiter off: nothing to pace against.
    const int64_t targetNs = emucorea::adpf::TargetFrameNs(__DisplayGetFrameTimingLimit());
    if (targetNs == 0) {
        AdpfClose();
        return;
    }
    const int32_t emuTid = static_cast<int32_t>(gettid());
    const int32_t renderTid = ResolveAdpfRenderTid(nowNs);
    if (!g_adpf.sessionRequested || emuTid != g_adpf.emuTid || renderTid != g_adpf.renderTid ||
        targetNs != g_adpf.targetNs) {
        const int32_t tids[] = {emuTid, renderTid};
        emucorea::adpf::UpdateSessionThreads(tids, 2, targetNs);
        // Kept even when the API is unavailable or the session was refused, so
        // a failing binder call is not retried every frame.
        g_adpf.sessionRequested = true;
        g_adpf.emuTid = emuTid;
        g_adpf.renderTid = renderTid;
        g_adpf.targetNs = targetNs;
        NLOGI("ADPF threads emu=%d render=%d target=%.2f ms session=%d", emuTid, renderTid,
              targetNs / 1e6, emucorea::adpf::HasSession() ? 1 : 0);
    }
    if (chained) {
        const int64_t actualNs =
            emucorea::adpf::NormalizedFrameNs(nowNs - g_adpf.lastFrameNs, emuUs - g_adpf.lastEmuUs);
        if (actualNs > 0) {
            emucorea::adpf::ReportActualDuration(actualNs);
#ifndef NDEBUG
            if (g_adpf.statsStartNs == 0) g_adpf.statsStartNs = nowNs;
            ++g_adpf.statsFrames;
            g_adpf.statsActualNs += actualNs;
            if (nowNs - g_adpf.statsStartNs >= 5'000'000'000LL) {
                NLOGI("ADPF reported %d frames, avg %.2f ms vs target %.2f ms", g_adpf.statsFrames,
                      g_adpf.statsActualNs / 1e6 / g_adpf.statsFrames, targetNs / 1e6);
                g_adpf.statsStartNs = nowNs;
                g_adpf.statsFrames = 0;
                g_adpf.statsActualNs = 0;
            }
#endif
        }
    }
    g_adpf.lastFrameNs = nowNs;
    g_adpf.lastEmuUs = emuUs;
    g_adpf.previousFrameCompleted = true;
}

bool AttachSurface(ANativeWindow *window, int width, int height, bool sameWindow = false) {
    if (g_graphicsContext == nullptr) return false;

    // Size callbacks often repeat the same window. Keep the existing draw
    // context and render threads; recreating InitSurface over them leaks live
    // swapchains and starts a second render manager.
    const bool resizeOnly = g_renderReady && sameWindow && !g_surfaceFailed;
    if (g_renderReady) FinishBootBeforeSurfaceChange();
    AdpfRenderThreadsChanged();
    if (g_renderReady && !resizeOnly) {
        if (gpu != nullptr) gpu->DeviceLost();
        if (g_activeRenderer == kRendererOpenGL) {
            ShutdownGLOnFrameThread();
            DestroyEGL();
        } else {
            g_graphicsContext->ShutdownSurface();
        }
        g_renderReady = false;
    }

    if (!resizeOnly && g_activeRenderer == kRendererOpenGL) {
        // The GL surface is created on the frame thread (the thread that owns
        // the EGL context). Take a reference to the window so it stays valid
        // until the frame loop tears the EGL surface down.
        ANativeWindow_acquire(window);
        if (g_glWindow != nullptr) ANativeWindow_release(g_glWindow);
        g_glWindow = window;
        if (g_glInitialized) {
            // Re-attach without an explicit detach: tear the old window
            // surface down so the frame thread rebuilds it with the new one.
            ShutdownGLOnFrameThread();
            DestroyEGLSurface();
        }
    } else if (!resizeOnly) {
        std::string error;
        if (!g_graphicsContext->InitSurface(WINDOWSYSTEM_ANDROID, window, nullptr, &error)) {
            g_bootError = error.empty() ? "Unable to initialize the rendering surface" : error;
            NLOGE("InitSurface failed: %s", error.c_str());
            return false;
        }
        // InitSurface() already created the swapchain, the draw context, its
        // presets and the backbuffer event. Calling any of those again starts
        // the render threads twice, which terminates the process.
        if (g_graphicsContext->GetDrawContext() == nullptr) return false;
    }

    // Publish the window size so display-dependent code (presentation viewport,
    // DPI heuristics) has real dimensions. PPSSPP's own Android frontend does
    // this from SizeManager; without it the presentation draws into a 0x0
    // viewport and presents black frames.
    if (width > 0 && height > 0) {
        g_display.Recalculate(width, height, 1.0f, 1.0f, 1.0f);
        g_display.display_hz = g_displayRefreshRate;
        PSP_CoreParameter().pixelWidth = width;
        PSP_CoreParameter().pixelHeight = height;
    }

    if (resizeOnly && g_activeRenderer != kRendererOpenGL) {
        g_graphicsContext->Resize();
        if (!CheckPresentationSurface()) return false;
    }
    auto *draw = g_graphicsContext->GetDrawContext();
    if (draw != nullptr) draw->SetTargetSize(g_display.pixel_xres, g_display.pixel_yres);

    // A live game that just got its surface back needs its GPU objects
    // restored against the new draw context (framebuffers, pipelines, and the
    // presentation all cache it).
    if (gpu != nullptr && g_booted && draw != nullptr) {
        if (!resizeOnly) gpu->DeviceRestore(draw);
        gpu->NotifyDisplayResized();
        if (g_Config.iInternalResolution == 0) {
            PSP_CoreParameter().renderWidth = width;
            PSP_CoreParameter().renderHeight = height;
            gpu->NotifyRenderResized(g_Config.GetDisplayLayoutConfig(g_display.GetDeviceOrientation()));
        }
    }

    // The shader-chain presentation is strictly opt-in: with no preset enabled
    // the core must use PPSSPP's untouched real-swapchain path. Installing it
    // unconditionally changed behavior even in pass-through mode. It only
    // exists for Vulkan; the GL backend ignores it.
    InstallShaderPresentationIfNeeded();

    g_renderReady = true;
    if (g_surfaceFailed) {
        g_surfaceFailed = false;
        g_bootError.clear();
    }
    NLOGI("Surface attached %dx%d (%s)", width, height, RendererName(g_activeRenderer));
    return true;
}

// Copies the frontend's CWCheat file into the core's cheat directory under
// the booted game's disc ID and asks the cheat engine to reload it. Called
// with g_nativeFrameMutex held; retries every frame until the disc ID exists.
void ApplyPendingCheatsLocked() {
    if (g_pendingCheatFile.empty() || !g_booted) return;

    const std::string discID = g_paramSFO.GetDiscID();
    if (discID.empty()) return;

    FILE *in = File::OpenCFile(Path(g_pendingCheatFile), "rb");
    if (in == nullptr) {
        NLOGW("Unable to open cheat file: %s", g_pendingCheatFile.c_str());
        g_pendingCheatFile.clear();
        return;
    }
    std::vector<u8> data;
    std::array<u8, 16384> buffer;
    for (;;) {
        const size_t n = fread(buffer.data(), 1, buffer.size(), in);
        data.insert(data.end(), buffer.begin(), buffer.begin() + n);
        if (n < buffer.size()) break;
    }
    fclose(in);

    const Path cheatDirectory = GetSysDirectory(DIRECTORY_CHEATS);
    File::CreateFullPath(cheatDirectory);
    const Path target = cheatDirectory / (discID + ".ini");
    FILE *out = File::OpenCFile(target, "wb");
    if (out == nullptr) {
        NLOGE("Unable to write cheat file: %s", target.c_str());
        g_pendingCheatFile.clear();
        return;
    }
    const size_t written = fwrite(data.data(), 1, data.size(), out);
    fclose(out);
    if (written != data.size()) {
        NLOGE("Short write on cheat file: %s", target.c_str());
        g_pendingCheatFile.clear();
        return;
    }

    g_Config.bEnableCheats = true;
    g_Config.bReloadCheats = true;
    NLOGI("Cheats applied for %s (%zu bytes)", discID.c_str(), data.size());
    g_pendingCheatFile.clear();
}

// Raw restoration can fail after changing guest memory and kernel objects.
// Keep the session stopped until shutdown; a second load cannot repair it safely.
void FailStateRestoration(std::string_view detail) {
    g_bootError = "Unable to restore PSP state. Restart the game";
    if (!detail.empty()) g_bootError += ": " + std::string(detail);
    g_rewindPending = false;
    StopAudio();
    NLOGE("%s", g_bootError.c_str());
}

// A PS1 game's own menu (screen mode, memory cards, reset) opens with the PSP's HOME button, which
// the frontend doesn't have: holding L3 presses it. HOME stays down until L3 is released, so the
// menu opens once per hold; L3 still reaches the game meanwhile.
static constexpr int64_t kPopsMenuHoldUs = 800000;
static std::atomic<int64_t> g_popsMenuL3DownUs{-1};
static std::atomic<bool> g_popsMenuHomeDown{false};

static int64_t MonotonicUs() {
    return std::chrono::duration_cast<std::chrono::microseconds>(
        std::chrono::steady_clock::now().time_since_epoch()).count();
}

static void UpdatePopsMenuHold(bool l3Down) {
    if (l3Down) {
        int64_t idle = -1;
        g_popsMenuL3DownUs.compare_exchange_strong(idle, MonotonicUs());
        return;
    }
    g_popsMenuL3DownUs.store(-1);
    if (g_popsMenuHomeDown.exchange(false)) {
        __CtrlUpdateButtons(0, CTRL_HOME);
    }
}

static void PressPopsMenuHome() {
    const int64_t since = g_popsMenuL3DownUs.load();
    if (since < 0 || g_popsMenuHomeDown.load() || !PopsBootActive() || MonotonicUs() - since < kPopsMenuHoldUs) {
        return;
    }
    g_popsMenuHomeDown.store(true);
    __CtrlUpdateButtons(CTRL_HOME, 0);
}

void RunFrame() {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    // Only back-to-back completed frames are measured for ADPF.
    const bool adpfChained = g_adpf.previousFrameCompleted;
    g_adpf.previousFrameCompleted = false;
    PressPopsMenuHome();
    if (g_graphicsContext == nullptr || !g_renderReady || !g_bootError.empty()) return;
    // A queued GL swap may fail after the preceding frame returned. Consume
    // the error before submitting further emulation work to the dead window.
    if (!CheckPresentationSurface()) return;

    // An AAudio stream that was disconnected (device change, audio server
    // restart) cannot be reused; rebuild the output on this thread.
    if (g_audioRebuildRequested.exchange(false) && g_audioStarted) {
        NLOGW("Rebuilding the audio output after a stream disconnect");
        RebuildAudio();
    }

    // The OpenGL context lives on this thread, so it is created on the first
    // frame after the surface arrives.
    if (g_activeRenderer == kRendererOpenGL && !g_glInitialized) {
        if (!InitGLOnFrameThread()) {
            g_bootError = "Unable to initialize the OpenGL ES rendering surface";
            return;
        }
    }

    if (g_bootRequested) {
        g_bootRequested = false;
        const std::string path = g_bootRequestPath;
        FileLoader *loader = g_bootRequestLoader;
        g_bootRequestLoader = nullptr;
        if (!BootGame(path, loader)) {
            NLOGE("Queued boot failed: %s", path.c_str());
        }
    }

    if (g_pendingBoot) {
        BootState state = PSP_InitUpdate(&g_bootError);
        switch (state) {
        case BootState::Failed:
            NLOGE("PSP_InitUpdate failed: %s", g_bootError.c_str());
            g_pendingBoot = false;
            if (g_bootError.empty()) g_bootError = "The PSP loader failed";
            StopAudio();
            return;
        case BootState::Booting:
            return;
        case BootState::Complete:
            NLOGI("Game boot complete");
            g_pendingBoot = false;
            g_booted = true;
            // EmuScreen does this when the asynchronous boot finishes; without
            // it the core stays in CORE_POWERDOWN and PSP_RunLoopWhileState()
            // returns immediately, which presents a black screen forever.
            coreState = PSP_CoreParameter().startBreak ? CORE_STEPPING_CPU : CORE_RUNNING_CPU;
            // Tells the core it is actually in-game: RetroAchievements gating,
            // savedata, screenshots and the websocket subscribers all check it.
            UpdateUIState(UISTATE_INGAME);
            System_Notify(SystemNotification::BOOT_DONE);
            StartAudio();
            break;
        case BootState::Off:
        default:
            return;
        }
    }

    if (!g_booted || gpu == nullptr || g_audioPaused) return;

    // Apply CPU changes on the emulation thread, as EmuScreen does. Updating
    // only Config leaves the running interpreter/JIT unchanged.
    if (currentMIPS != nullptr) currentMIPS->UpdateCore((CPUCore)g_Config.iCpuCore);
    StartAudio();

    InstallShaderPresentationIfNeeded();

    ApplyPendingCheatsLocked();

    Core_StateProcessed();
    SaveState::Process();
    if (SaveState::PollRestartNeeded()) {
        FailStateRestoration("The core rejected a queued state restoration");
    }
    if (!g_bootError.empty()) return;
    if (g_rewindPending) {
        g_rewindPending = false;
        if (!g_rewinding) {
            if (coreState == CORE_STEPPING_CPU) Core_Resume();
            StartAudio();
        }
    }

    Draw::DrawContext *draw = g_graphicsContext->GetDrawContext();
    if (draw == nullptr) return;
    draw->SetTargetSize(g_display.pixel_xres, g_display.pixel_yres);

    draw->BeginFrame(Draw::DebugFlags::NONE);

    const DeviceOrientation orientation = g_display.GetDeviceOrientation();
    const DisplayLayoutConfig &layout = g_Config.GetDisplayLayoutConfig(orientation);
    __DisplaySetDisplayLayoutConfig(layout);
    const Draw::Viewport viewport{0.0f, 0.0f, (float)g_display.pixel_xres,
                                  (float)g_display.pixel_yres, 0.0f, 1.0f};

    // Decides Immediate/Mailbox/FIFO from g_Config.bVSync/bLowLatencyPresent.
    // The core defers its 60 Hz wait here and flushes it in PostSubmit below.
    g_frameTiming.ComputePresentMode(draw, false);

    PSP_UpdateDebugStats(g_Config.bLogFrameDrops);

    // With buffer effects skipped, the hardware GPU draws directly into the
    // window backbuffer. Bind and clear it before emulation, as EmuScreen does.
    // Software rendering always uploads/copies its display image afterward.
    const bool directToBackbuffer = g_Config.bSkipBufferEffects && g_activeRenderer != kRendererSoftware;
    if (directToBackbuffer) {
        draw->BindFramebufferAsRenderTarget(nullptr,
            {Draw::RPAction::CLEAR, Draw::RPAction::CLEAR, Draw::RPAction::CLEAR}, "BackBuffer");
    }
    gpu->BeginHostFrame(layout);
    PSP_RunLoopWhileState();
    switch (coreState) {
    case CORE_NEXTFRAME:
        // Reached the end of the frame while running at full blast.
        coreState = CORE_RUNNING_CPU;
        break;
    case CORE_POWERDOWN:
        // The game called sceKernelExitGame (or similar). EmuScreen mirrors
        // this by switching back to the menu; do the equivalent at the end of
        // this frame so the loop stops running unpaced over a dead core.
        g_corePoweredDown = true;
        StopAudio();
        break;
    case CORE_RUNTIME_ERROR:
    case CORE_STEPPING_CPU:
    case CORE_STEPPING_GE: {
        const MIPSExceptionInfo &exception = Core_GetExceptionInfo();
        if (coreState == CORE_RUNTIME_ERROR || exception.type != MIPSExceptionType::NONE) {
            // This frontend has no debugger screen to explain a stopped guest.
            // Forward the failure and stop audio instead of presenting forever
            // from an unpaced stepping loop with a frozen emulated clock.
            char detail[256];
            snprintf(detail, sizeof(detail), "PSP runtime error: %s at PC %08x (address %08x)",
                     ExceptionTypeAsString(exception.type), exception.pc, exception.address);
            g_bootError = detail;
            if (!exception.info.empty()) g_bootError += ": " + exception.info;
            NLOGE("%s", g_bootError.c_str());
            StopAudio();
        }
        break;
    }
    default:
        break;
    }

    // Must run before EndHostFrame: it records the post-processing/copy passes
    // while the previous frame's render state is still valid.
    gpu->PrepareCopyDisplayToOutput(layout);
    gpu->EndHostFrame();

    using namespace Draw;
    if (!directToBackbuffer) {
        draw->BindFramebufferAsRenderTarget(nullptr, {RPAction::CLEAR, RPAction::CLEAR, RPAction::CLEAR}, "BackBuffer");
    }
    gpu->CopyDisplayToOutput(layout);
    // CopyDisplayToOutput can leave a custom viewport behind; restore it for
    // the next frame and for the swapchain pass.
    draw->SetViewport(viewport);
    draw->SetScissorRect(0, 0, g_display.pixel_xres, g_display.pixel_yres);
    draw->EndFrame();

    g_frameTiming.PostSubmit();
    draw->Present(g_frameTiming.PresentMode());

    // The dedicated GL render thread executes the queued commands and swaps.

    g_graphicsContext->Poll();
    if (!CheckPresentationSurface()) return;
    if (g_clearRewindRequested) {
        g_clearRewindRequested = false;
        SaveState::ClearRewind();
    }
    EmuCoreAAchievementsOnFrame();

    if (g_corePoweredDown) {
        AdpfClose();
    } else {
        AdpfOnFrameCompleted(adpfChained);
    }

    if (g_corePoweredDown) {
        g_booted = false;
        UpdateUIState(UISTATE_MENU);
        NLOGI("Core powered down by the game");
    }

#ifndef NDEBUG
    // Emulated time vs wall time: 100% means the game runs at full speed even
    // when the content itself is 30 fps (the frontend FPS counter cannot tell).
    // The baseline is only taken while the core is actually inited, so the
    // loader's clock reset cannot produce a garbage first window.
    if (PSP_IsInited()) {
        ++g_diagFrames;
        const int64_t nowWallUs = static_cast<int64_t>(time_now_d() * 1000000.0);
        if (g_diagLastWallUs == 0) {
            g_diagLastWallUs = nowWallUs;
            g_diagLastEmuUs = CoreTiming::GetGlobalTimeUs();
            g_diagFrames = 0;
        } else if (nowWallUs - g_diagLastWallUs >= 2'000'000) {
            const int64_t emuDeltaUs = CoreTiming::GetGlobalTimeUs() - g_diagLastEmuUs;
            const int64_t wallDeltaUs = nowWallUs - g_diagLastWallUs;
            if (emuDeltaUs >= 0 && emuDeltaUs <= wallDeltaUs * 3) {
                NLOGI("diag speed=%.1f%% frames=%d fps=%.1f %s", emuDeltaUs * 100.0 / wallDeltaUs,
                      g_diagFrames, g_diagFrames * 1e6 / wallDeltaUs, RendererName(g_activeRenderer));
            }
            g_diagLastWallUs = nowWallUs;
            g_diagLastEmuUs = CoreTiming::GetGlobalTimeUs();
            g_diagFrames = 0;
        }
        // Audio health: underruns/overruns produce clicks even when the frame
        // loop reports full speed. The stats reset on every call.
        if (g_audioDiagLastWallUs == 0) {
            g_audioDiagLastWallUs = nowWallUs;
        } else if (nowWallUs - g_audioDiagLastWallUs >= 2'000'000) {
            char audioStats[512];
            System_AudioGetDebugStats(audioStats, sizeof(audioStats));
            NLOGI("audio diag\n%s", audioStats);
            if (g_aaudioStream != nullptr) {
                const int32_t xruns = AAudioStream_getXRunCount(g_aaudioStream);
                if (xruns > 0) {
                    NLOGW("AAudio xruns (underruns) since start: %d", xruns);
                }
            }
            g_audioDiagLastWallUs = nowWallUs;
        }
    }
#endif
}

// Runs fn inside a draw frame without advancing the emulation, then presents the frame as RunFrame
// does. Reading a framebuffer back (the PS1 states' screen) asserts on Vulkan outside of one, and
// the save is made between frames. Called with g_nativeFrameMutex held.
bool RunInDrawFrame(const std::function<void()> &fn) {
    if (g_graphicsContext == nullptr || !g_renderReady || gpu == nullptr || !g_booted) return false;
    if (!CheckPresentationSurface()) return false;
    Draw::DrawContext *draw = g_graphicsContext->GetDrawContext();
    if (draw == nullptr) return false;
    draw->SetTargetSize(g_display.pixel_xres, g_display.pixel_yres);
    draw->BeginFrame(Draw::DebugFlags::NONE);

    const DeviceOrientation orientation = g_display.GetDeviceOrientation();
    const DisplayLayoutConfig &layout = g_Config.GetDisplayLayoutConfig(orientation);
    __DisplaySetDisplayLayoutConfig(layout);
    const Draw::Viewport viewport{0.0f, 0.0f, (float)g_display.pixel_xres,
                                  (float)g_display.pixel_yres, 0.0f, 1.0f};
    g_frameTiming.ComputePresentMode(draw, false);

    const bool directToBackbuffer = g_Config.bSkipBufferEffects && g_activeRenderer != kRendererSoftware;
    if (directToBackbuffer) {
        draw->BindFramebufferAsRenderTarget(nullptr,
            {Draw::RPAction::CLEAR, Draw::RPAction::CLEAR, Draw::RPAction::CLEAR}, "BackBuffer");
    }
    gpu->BeginHostFrame(layout);
    SaveState::SetFramebufferReadbackAllowed(true);
    fn();
    SaveState::SetFramebufferReadbackAllowed(false);
    gpu->PrepareCopyDisplayToOutput(layout);
    gpu->EndHostFrame();

    if (!directToBackbuffer) {
        draw->BindFramebufferAsRenderTarget(nullptr,
            {Draw::RPAction::CLEAR, Draw::RPAction::CLEAR, Draw::RPAction::CLEAR}, "BackBuffer");
    }
    gpu->CopyDisplayToOutput(layout);
    draw->SetViewport(viewport);
    draw->SetScissorRect(0, 0, g_display.pixel_xres, g_display.pixel_yres);
    draw->EndFrame();
    g_frameTiming.PostSubmit();
    draw->Present(g_frameTiming.PresentMode());
    g_graphicsContext->Poll();
    return true;
}

bool SaveStateToFile(const std::string &path, std::string *errorOut = nullptr) {
    if (errorOut != nullptr) errorOut->clear();
    std::vector<u8> data;
    CChunkFileReader::Error result = CChunkFileReader::ERROR_BAD_FILE;
    // The PS1 emulator's states save its screen as shown, which reads a framebuffer back.
    bool saved = false;
    if (PopsBootActive()) {
        saved = RunInDrawFrame([&]() { result = SaveState::SaveToRam(data); });
    }
    if (!saved) result = SaveState::SaveToRam(data);
    if (result != CChunkFileReader::ERROR_NONE) {
        NLOGE("SaveToRam failed: %d (path=%s)", (int)result, path.c_str());
        if (errorOut != nullptr) *errorOut = "SaveToRam error " + std::to_string((int)result);
        return false;
    }
    FILE *file = File::OpenCFile(Path(path), "wb");
    if (file == nullptr) {
        NLOGE("Unable to open state file for write: %s", path.c_str());
        if (errorOut != nullptr) *errorOut = "Unable to open " + path + " for write";
        return false;
    }
    const size_t written = fwrite(data.data(), 1, data.size(), file);
    fclose(file);
    if (written != data.size()) {
        NLOGE("Short write on state file: %s (%zu/%zu)", path.c_str(), written, data.size());
        if (errorOut != nullptr) *errorOut = "Short write";
        return false;
    }
    NLOGI("Saved state: %s (%zu bytes)", path.c_str(), written);
    return true;
}

bool LoadStateFromFile(const std::string &path, std::string *errorOut = nullptr) {
    if (errorOut != nullptr) errorOut->clear();
    if (!g_bootError.empty()) {
        if (errorOut != nullptr) *errorOut = g_bootError;
        return false;
    }
    FILE *file = File::OpenCFile(Path(path), "rb");
    if (file == nullptr) {
        NLOGE("Unable to open state file for read: %s", path.c_str());
        if (errorOut != nullptr) *errorOut = "Unable to open " + path + " for read";
        return false;
    }
    std::vector<u8> data;
    std::array<u8, 65536> buffer;
    for (;;) {
        const size_t n = fread(buffer.data(), 1, buffer.size(), file);
        data.insert(data.end(), buffer.begin(), buffer.begin() + n);
        if (n < buffer.size()) break;
    }
    const bool readFailed = ferror(file) != 0;
    fclose(file);
    if (readFailed || data.empty()) {
        if (errorOut != nullptr) *errorOut = readFailed ? "Unable to read state file" : "The state file is empty";
        return false;
    }
    NLOGI("Loading state: %s (%zu bytes)", path.c_str(), data.size());
    std::string error;
    // Loading/rewinding clears the PCM ring. Stop its consumer first instead
    // of adding a mutex to every real-time callback.
    const bool resumeAudio = g_audioStarted;
    StopAudio();
    const bool ok = SaveState::LoadFromRam(data, &error) == CChunkFileReader::ERROR_NONE;
    if (!ok) {
        FailStateRestoration(error);
        if (errorOut != nullptr) *errorOut = g_bootError;
    } else if (resumeAudio) {
        StartAudio();
    }
    return ok;
}

void ShutdownCore() {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    AdpfClose();
    StopAudio();
    if (g_audioState != nullptr) {
        AndroidAudio_Shutdown(g_audioState);
        g_audioState = nullptr;
    }
#ifndef NDEBUG
    // Writes the diagnostic capture here, on the frame thread, never from the
    // audio callback.
    AudioDumpFinish();
#endif
    if (g_bootRequestLoader != nullptr) {
        // A boot request that never reached the frame thread: the loader is
        // still owned here.
        delete g_bootRequestLoader;
        g_bootRequestLoader = nullptr;
    }
    g_bootRequested = false;
    g_bootRequestPath.clear();
    if (g_booted || (PSP_IsInited() && !g_pendingBoot)) {
        PSP_Shutdown(true);
        g_booted = false;
        UpdateUIState(UISTATE_MENU);
    } else if (g_pendingBoot) {
        // A boot request was started but never reached PSP_InitUpdate. Let the
        // loader thread finish so the core takes over (and later frees) the
        // pre-opened FileLoader, then tear the half-booted core down. Without
        // this the SAF descriptor's duplicate would stay open for the life of
        // the process.
        BootState state = BootState::Booting;
        while (state == BootState::Booting) {
            state = PSP_InitUpdate(&g_bootError);
            if (state == BootState::Booting) sleep_ms(5, "emucorea-shutdown-wait");
        }
        g_pendingBoot = false;
        if (state == BootState::Complete) {
            PSP_Shutdown(true);
        }
    }
    // Guest networking threads must have finished before platform services
    // are joined and their downloads are canceled, even after a failed boot.
    if (g_upnpInitialized) {
        __UPnPShutdown();
        g_upnpInitialized = false;
    }
    if (g_networkInitialized) {
        g_DownloadManager.CancelAll();
        net::Shutdown();
        g_networkInitialized = false;
        g_DownloadManager.SetCacheDir(Path());
    }
    if (g_graphicsContext != nullptr) {
        if (g_renderReady) {
            if (gpu != nullptr) gpu->DeviceLost();
            if (g_activeRenderer == kRendererOpenGL) {
                ShutdownGLOnFrameThread();
            } else {
                g_graphicsContext->ShutdownSurface();
            }
            g_renderReady = false;
        }
        g_graphicsContext->ShutdownAPI();
        delete g_graphicsContext;
        g_graphicsContext = nullptr;
    }
    // No Vulkan device any more: the overlay must not keep showing the old driver.
    SetDriverLabel(std::string());
    DestroyEGL();
    if (g_glWindow != nullptr) {
        ANativeWindow_release(g_glWindow);
        g_glWindow = nullptr;
    }
    if (g_surfaceWindow != nullptr) {
        ANativeWindow_release(g_surfaceWindow);
        g_surfaceWindow = nullptr;
    }
    if (g_threadManager.IsInitialized()) {
        g_threadManager.Teardown();
    }
    g_VFS.Clear();
    g_audioPaused = false;
    g_rewinding = false;
    g_rewindPending = false;
    g_surfaceFailed = false;
    g_fastForward = false;
    g_corePoweredDown = false;
    g_surfaceWidth = 0;
    g_surfaceHeight = 0;
}

// Recomputes the CoreParameter render size from iInternalResolution. The
// resolution is captured into CoreParameter at boot and from there into the
// GPU; a mid-session change must push the new size into the live GPU as well.
// Mirrors NativeApp's handling of PPSSPP's own display settings.
void ApplyInternalResolution() {
    if (!PSP_IsInited() || gpu == nullptr) return;
    // The software rasterizer is locked to 1x, exactly like the standalone app.
    if (g_Config.bSoftwareRendering) {
        g_Config.iInternalResolution = 1;
    }
    const int displayWidth = g_display.pixel_xres > 0 ? g_display.pixel_xres : g_displayWidth;
    const int displayHeight = g_display.pixel_yres > 0 ? g_display.pixel_yres : g_displayHeight;
    if (g_Config.iInternalResolution == 0) {
        PSP_CoreParameter().renderWidth = displayWidth;
        PSP_CoreParameter().renderHeight = displayHeight;
    } else {
        const int scale = std::clamp(g_Config.iInternalResolution, 1, 10);
        PSP_CoreParameter().renderWidth = 480 * scale;
        PSP_CoreParameter().renderHeight = 272 * scale;
    }
    const DisplayLayoutConfig &layout = g_Config.GetDisplayLayoutConfig(g_display.GetDeviceOrientation());
    gpu->NotifyRenderResized(layout);
    NLOGI("Render resolution now %dx%d", PSP_CoreParameter().renderWidth, PSP_CoreParameter().renderHeight);
}

void NotifyGpuConfigChanged() {
    if (PSP_IsInited() && gpu != nullptr) {
        gpu->NotifyConfigChanged();
    }
}

void NotifyGpuDisplayResized() {
    if (PSP_IsInited() && gpu != nullptr) {
        gpu->NotifyDisplayResized();
    }
}

// Numeric option helper that only accepts known values.
bool ParseIntInRange(const std::string &value, int low, int high, int *out) {
    char *end = nullptr;
    const long parsed = strtol(value.c_str(), &end, 10);
    if (end == value.c_str() || *end != '\0') return false;
    if (parsed < low || parsed > high) return false;
    *out = static_cast<int>(parsed);
    return true;
}

// Applies one native config key/value. Both the raw libretro option keys
// (ppsspp_*) and the short native keys used internally are accepted; the
// ppsspp keys follow exactly the semantics of the libretro core's
// check_variables() so the UI catalogue and the core cannot diverge.
void ApplyNativeConfig(const std::string &key, const std::string &value) {
#ifndef NDEBUG
    if (key == "log_level") {
        // Re-enable output after a previous explicit "off" selection.
        g_logManager.SetOutputsEnabled(LogOutput::Stdio);
        ApplyDebugLogLevel(value);
        return;
    }
#endif
    bool on = false;
    int number = 0;
    const bool hasBool = ParseBool(value, &on);

    // ----- Native short keys (legacy internal contract) -----
    if (key == "internal_resolution") {
        if (ParseIntInRange(value, 0, 10, &number)) {
            g_Config.iInternalResolution = number;
            if (PSP_IsInited()) ApplyInternalResolution();
        }
        return;
    }
    if (key == "frameskip") {
        if (ParseIntInRange(value, 0, 9, &number)) g_Config.iFrameSkip = number;
        return;
    }
    if (key == "auto_frameskip") {
        if (hasBool) g_Config.bAutoFrameSkip = on;
        return;
    }
    if (key == "frame_duplication") {
        if (hasBool) g_Config.bRenderDuplicateFrames = on;
        return;
    }
    if (key == "texture_filtering") {
        if (ParseIntInRange(value, 1, 4, &number)) g_Config.iTexFiltering = number;
        return;
    }
    if (key == "texture_scaling_level") {
        if (ParseIntInRange(value, 1, 5, &number)) g_Config.iTexScalingLevel = number;
        return;
    }
    if (key == "volume") {
        if (ParseIntInRange(value, 0, 100, &number)) g_Config.iGameVolume = number;
        return;
    }
    if (key == "skip_buffer_effects") {
        if (hasBool) g_Config.bSkipBufferEffects = on;
        return;
    }
    if (key == "fast_memory") {
        if (hasBool) g_Config.bFastMemory = on;
        return;
    }
    if (key == "cpu_core") {
        g_Config.iCpuCore = EqualsIgnoreCase(value, "jit") ? (int)CPUCore::JIT : (int)CPUCore::IR_INTERPRETER;
        return;
    }
    if (key == "crop16x9") {
        if (hasBool) g_Config.bDisplayCropTo16x9 = on;
        return;
    }
    if (key == "ppsspp_display_crop" || key == "display_crop") {
        if (ParseIntInRange(value, 0, 64, &number)) SetDisplayCropDp(number);
        return;
    }
    if (key == "vsync") {
        if (hasBool) g_Config.bVSync = on;
        return;
    }
    if (key == "multi_threading") {
        if (hasBool) g_Config.bRenderMultiThreading = on;
        return;
    }
    if (key == "fast_forward") {
        // Used by the frontend's hold-to-fast-forward control; PPSSPP's frame
        // timing returns an unlimited rate while this is set.
        if (hasBool) {
            g_fastForward = on;
            PSP_CoreParameter().fastForward = on;
        }
        return;
    }
    if (key == "fps_limit") {
        // 0 = unlimited; a positive value clamps the frame rate
        // (the app's "Frame limit / target FPS" setting).
        if (ParseIntInRange(value, 0, 1000, &number)) {
            // The core stores alternative speeds as a percentage of 60 fps.
            g_Config.iAltSpeedPercent1 = number <= 0 ? 0 : (number * 100 + 30) / 60;
            // PPSSPP interprets a custom limit of zero as unlimited. NORMAL
            // would re-enable the limiter when the frontend disables it.
            g_requestedFpsLimit = FPSLimit::CUSTOM1;
            PSP_CoreParameter().fpsLimit = g_requestedFpsLimit;
            NLOGI("FPS limit: %d", number);
        }
        return;
    }
    if (key == "aspect_ratio") {
        // Values come from the app's aspect selector. PPSSPP stores the ratio
        // relative to the PSP's native 480:272 pixel ratio, so 16:9 is 1.0.
        constexpr float kNativeAspect = 480.0f / 272.0f;
        float ratio = 1.0f;
        bool stretch = false;
        if (EqualsIgnoreCase(value, "Stretch")) {
            stretch = true;
        } else if (EqualsIgnoreCase(value, "4:3")) {
            ratio = (4.0f / 3.0f) / kNativeAspect;
        } else if (EqualsIgnoreCase(value, "10:7")) {
            ratio = (10.0f / 7.0f) / kNativeAspect;
        }
        auto applyLayout = [&](DisplayLayoutConfig &layout) {
            layout.bDisplayStretch = stretch;
            layout.fDisplayAspectRatio = ratio;
        };
        applyLayout(g_Config.displayLayoutLandscape);
        applyLayout(g_Config.displayLayoutPortrait);
        if (PSP_IsInited() && gpu != nullptr) {
            gpu->NotifyDisplayResized();
            const DisplayLayoutConfig &layout =
                g_Config.GetDisplayLayoutConfig(g_display.GetDeviceOrientation());
            gpu->NotifyRenderResized(layout);
        }
        NLOGI("Aspect ratio: %s (%.3f, stretch=%d)", value.c_str(), ratio, stretch ? 1 : 0);
        return;
    }
    if (key == "audio_buffer_ms") {
        // 0 selects automatic sizing (the device's optimal rate and buffer,
        // PPSSPP's Android behavior). A positive value is the frontend's
        // output-latency target in milliseconds.
        if (ParseIntInRange(value, 0, 500, &number)) {
            const int frames = number <= 0
                ? 0
                : std::clamp(AudioOutputSampleRate() * number / 1000, 64, 4096);
            if (frames != g_audioFramesPerBuffer) {
                if (frames > 0) {
                    NLOGI("Audio buffer: %d ms (%d frames)", number, frames);
                } else {
                    NLOGI("Audio buffer: automatic (%d frames)", AudioOutputFramesPerBuffer());
                }
                g_audioFramesPerBuffer = frames;
                if (g_audioStarted || g_audioState != nullptr || g_aaudioStream != nullptr) {
                    // Rebuild the output so the new buffer takes effect.
                    RebuildAudio();
                }
            }
        }
        return;
    }
    if (key == "audio_backend") {
        // "aaudio" (default) or "opensl". Switching rebuilds a live output so
        // the change is audible immediately.
        const bool useAaudio = !EqualsIgnoreCase(value, "opensl") &&
            !EqualsIgnoreCase(value, "opensl es") && !EqualsIgnoreCase(value, "opensl_es");
        if (useAaudio != g_useAaudioBackend) {
            g_useAaudioBackend = useAaudio;
            NLOGI("Audio backend: %s", useAaudio ? "AAudio" : "OpenSL ES");
            if (g_audioStarted || g_audioState != nullptr || g_aaudioStream != nullptr) {
                RebuildAudio();
            }
        }
        return;
    }
    if (key == "fast_forward_volume") {
        // PPSSPP's alternate (fast-forward) speed volume. 0..100, matching the
        // frontend's volume scale; -1 means "keep the normal volume".
        if (ParseIntInRange(value, 0, 100, &number)) g_Config.iAltSpeedVolume = number;
        return;
    }
    if (key == "audio_low_latency") {
        // Off by default: the low-latency path uses a tiny device buffer that
        // leaves no room for frame-time spikes. Only enable it on request.
        if (hasBool && on != g_audioLowLatency) {
            g_audioLowLatency = on;
            NLOGI("Audio low-latency mode: %s", on ? "on" : "off");
            if (g_audioStarted || g_audioState != nullptr || g_aaudioStream != nullptr) {
                RebuildAudio();
            }
        }
        return;
    }
    // ----- System -----
    if (key == "ppsspp_cpu_core") {
        if (EqualsIgnoreCase(value, "JIT")) g_Config.iCpuCore = (int)CPUCore::JIT;
        else if (EqualsIgnoreCase(value, "IR JIT")) g_Config.iCpuCore = (int)CPUCore::IR_INTERPRETER;
        else if (EqualsIgnoreCase(value, "Interpreter")) g_Config.iCpuCore = (int)CPUCore::INTERPRETER;
        return;
    }
    if (key == "ppsspp_fast_memory") {
        if (hasBool) g_Config.bFastMemory = on;
        return;
    }
    if (key == "ppsspp_ignore_bad_memory_access") {
        if (hasBool) g_Config.bIgnoreBadMemAccess = on;
        return;
    }
    if (key == "ppsspp_io_timing_method") {
        if (EqualsIgnoreCase(value, "Fast")) g_Config.iIOTimingMethod = IOTIMING_FAST;
        else if (EqualsIgnoreCase(value, "Host")) g_Config.iIOTimingMethod = IOTIMING_HOST;
        else if (EqualsIgnoreCase(value, "Simulate UMD delays")) g_Config.iIOTimingMethod = IOTIMING_REALISTIC;
        else if (EqualsIgnoreCase(value, "Simulate UMD slow reading speed")) g_Config.iIOTimingMethod = IOTIMING_UMDSLOWREALISTIC;
        return;
    }
    if (key == "ppsspp_force_lag_sync") {
        if (hasBool) g_Config.bForceLagSync = on;
        return;
    }
    if (key == "ppsspp_locked_cpu_speed") {
        if (EqualsIgnoreCase(value, "disabled")) {
            g_Config.iLockedCPUSpeed = 0;
        } else {
            // Choices are "222MHz" ... "999MHz"; strip the unit before parsing.
            std::string numeric = value;
            if (numeric.size() > 3 &&
                EqualsIgnoreCase(numeric.substr(numeric.size() - 3), "mhz")) {
                numeric.resize(numeric.size() - 3);
            }
            if (ParseIntInRange(numeric, 1, 1000, &number)) {
                g_Config.iLockedCPUSpeed = number;
                NLOGI("Locked CPU speed: %d MHz", number);
            }
        }
        return;
    }
    if (key == "ppsspp_memstick_inserted") {
        if (hasBool) g_Config.bMemStickInserted = on;
        return;
    }
    if (key == "ppsspp_memstick_size") {
        if (ParseIntInRange(value, 1, 128, &number) && (number & (number - 1)) == 0) {
            g_Config.iMemStickSizeGB = number;
        }
        return;
    }
    if (key == "ppsspp_cache_iso") {
        if (hasBool) g_Config.bCacheFullIsoInRam = on;
        return;
    }
    if (key == "ppsspp_language") {
        if (EqualsIgnoreCase(value, "Automatic")) g_Config.iLanguage = -1;
        else if (EqualsIgnoreCase(value, "English")) g_Config.iLanguage = PSP_SYSTEMPARAM_LANGUAGE_ENGLISH;
        else if (EqualsIgnoreCase(value, "Japanese")) g_Config.iLanguage = PSP_SYSTEMPARAM_LANGUAGE_JAPANESE;
        else if (EqualsIgnoreCase(value, "French")) g_Config.iLanguage = PSP_SYSTEMPARAM_LANGUAGE_FRENCH;
        else if (EqualsIgnoreCase(value, "Spanish")) g_Config.iLanguage = PSP_SYSTEMPARAM_LANGUAGE_SPANISH;
        else if (EqualsIgnoreCase(value, "German")) g_Config.iLanguage = PSP_SYSTEMPARAM_LANGUAGE_GERMAN;
        else if (EqualsIgnoreCase(value, "Italian")) g_Config.iLanguage = PSP_SYSTEMPARAM_LANGUAGE_ITALIAN;
        else if (EqualsIgnoreCase(value, "Dutch")) g_Config.iLanguage = PSP_SYSTEMPARAM_LANGUAGE_DUTCH;
        else if (EqualsIgnoreCase(value, "Portuguese")) g_Config.iLanguage = PSP_SYSTEMPARAM_LANGUAGE_PORTUGUESE;
        else if (EqualsIgnoreCase(value, "Russian")) g_Config.iLanguage = PSP_SYSTEMPARAM_LANGUAGE_RUSSIAN;
        else if (EqualsIgnoreCase(value, "Korean")) g_Config.iLanguage = PSP_SYSTEMPARAM_LANGUAGE_KOREAN;
        else if (EqualsIgnoreCase(value, "Chinese Traditional")) g_Config.iLanguage = PSP_SYSTEMPARAM_LANGUAGE_CHINESE_TRADITIONAL;
        else if (EqualsIgnoreCase(value, "Chinese Simplified")) g_Config.iLanguage = PSP_SYSTEMPARAM_LANGUAGE_CHINESE_SIMPLIFIED;
        return;
    }
    if (key == "ppsspp_psp_model") {
        if (EqualsIgnoreCase(value, "psp_1000")) g_Config.iPSPModel = PSP_MODEL_FAT;
        else if (EqualsIgnoreCase(value, "psp_2000_3000")) g_Config.iPSPModel = PSP_MODEL_SLIM;
        return;
    }

    // ----- Video -----
    if (key == "ppsspp_internal_resolution") {
        if (EqualsIgnoreCase(value, "480x272")) g_Config.iInternalResolution = 1;
        else if (EqualsIgnoreCase(value, "960x544")) g_Config.iInternalResolution = 2;
        else if (EqualsIgnoreCase(value, "1440x816")) g_Config.iInternalResolution = 3;
        else if (EqualsIgnoreCase(value, "1920x1088")) g_Config.iInternalResolution = 4;
        else if (EqualsIgnoreCase(value, "2400x1360")) g_Config.iInternalResolution = 5;
        else if (EqualsIgnoreCase(value, "2880x1632")) g_Config.iInternalResolution = 6;
        else if (EqualsIgnoreCase(value, "3360x1904")) g_Config.iInternalResolution = 7;
        else if (EqualsIgnoreCase(value, "3840x2176")) g_Config.iInternalResolution = 8;
        else if (EqualsIgnoreCase(value, "4320x2448")) g_Config.iInternalResolution = 9;
        else if (EqualsIgnoreCase(value, "4800x2720")) g_Config.iInternalResolution = 10;
        else if (ParseIntInRange(value, 1, 10, &number)) g_Config.iInternalResolution = number;
        if (PSP_IsInited()) ApplyInternalResolution();
        return;
    }
    if (key == "ppsspp_mulitsample_level") {
        const int previous = g_Config.iMultiSampleLevel;
        if (EqualsIgnoreCase(value, "Disabled")) g_Config.iMultiSampleLevel = 0;
        else if (EqualsIgnoreCase(value, "x2")) g_Config.iMultiSampleLevel = 1;
        else if (EqualsIgnoreCase(value, "x4")) g_Config.iMultiSampleLevel = 2;
        else if (EqualsIgnoreCase(value, "x8")) g_Config.iMultiSampleLevel = 3;
        if (previous != g_Config.iMultiSampleLevel && PSP_IsInited() && gpu != nullptr) {
            const DisplayLayoutConfig &layout = g_Config.GetDisplayLayoutConfig(g_display.GetDeviceOrientation());
            gpu->NotifyRenderResized(layout);
        }
        return;
    }
    if (key == "ppsspp_cropto16x9") {
        const bool previous = g_Config.bDisplayCropTo16x9;
        if (hasBool) g_Config.bDisplayCropTo16x9 = on;
        if (previous != g_Config.bDisplayCropTo16x9) NotifyGpuDisplayResized();
        return;
    }
    if (key == "ppsspp_frameskip") {
        if (EqualsIgnoreCase(value, "disabled")) g_Config.iFrameSkip = 0;
        else if (ParseIntInRange(value, 0, 9, &number)) g_Config.iFrameSkip = number;
        return;
    }
    if (key == "ppsspp_auto_frameskip") {
        if (hasBool) g_Config.bAutoFrameSkip = on;
        return;
    }
    if (key == "ppsspp_frame_duplication") {
        if (hasBool) g_Config.bRenderDuplicateFrames = on;
        return;
    }
    if (key == "ppsspp_detect_vsync_swap_interval") {
        // Purely a frontend notification in the libretro port; the native
        // frontend detects refresh changes itself, so accept and ignore.
        return;
    }
    if (key == "ppsspp_inflight_frames") {
        if (EqualsIgnoreCase(value, "No buffer")) g_Config.iInflightFrames = 1;
        else if (EqualsIgnoreCase(value, "Up to 1")) g_Config.iInflightFrames = 2;
        return;
    }
    if (key == "ppsspp_gpu_hardware_transform") {
        if (hasBool) g_Config.bHardwareTransform = on;
        return;
    }
    if (key == "ppsspp_texture_scaling_type") {
        const int previous = g_Config.iTexScalingType;
        if (EqualsIgnoreCase(value, "xbrz")) g_Config.iTexScalingType = 0;
        else if (EqualsIgnoreCase(value, "hybrid")) g_Config.iTexScalingType = 1;
        else if (EqualsIgnoreCase(value, "bicubic")) g_Config.iTexScalingType = 2;
        else if (EqualsIgnoreCase(value, "hybrid_bicubic")) g_Config.iTexScalingType = 3;
        if (previous != g_Config.iTexScalingType) NotifyGpuConfigChanged();
        return;
    }
    if (key == "ppsspp_texture_scaling_level") {
        const int previous = g_Config.iTexScalingLevel;
        if (EqualsIgnoreCase(value, "disabled")) g_Config.iTexScalingLevel = 1;
        else if (EqualsIgnoreCase(value, "2x")) g_Config.iTexScalingLevel = 2;
        else if (EqualsIgnoreCase(value, "3x")) g_Config.iTexScalingLevel = 3;
        else if (EqualsIgnoreCase(value, "4x")) g_Config.iTexScalingLevel = 4;
        else if (EqualsIgnoreCase(value, "5x")) g_Config.iTexScalingLevel = 5;
        else if (ParseIntInRange(value, 1, 5, &number)) g_Config.iTexScalingLevel = number;
        if (previous != g_Config.iTexScalingLevel) NotifyGpuConfigChanged();
        return;
    }
    if (key == "ppsspp_texture_deposterize") {
        if (hasBool) g_Config.bTexDeposterize = on;
        return;
    }
    if (key == "ppsspp_texture_shader") {
        const std::string previous = g_Config.sTextureShaderName;
        if (EqualsIgnoreCase(value, "disabled")) g_Config.sTextureShaderName = "Off";
        else if (EqualsIgnoreCase(value, "2xBRZ")) g_Config.sTextureShaderName = "Tex2xBRZ";
        else if (EqualsIgnoreCase(value, "4xBRZ")) g_Config.sTextureShaderName = "Tex4xBRZ";
        else if (EqualsIgnoreCase(value, "MMPX")) g_Config.sTextureShaderName = "TexMMPX";
        g_Config.bTexHardwareScaling = g_Config.sTextureShaderName != "Off";
        if (previous != g_Config.sTextureShaderName) NotifyGpuConfigChanged();
        return;
    }
    if (key == "ppsspp_texture_anisotropic_filtering") {
        if (EqualsIgnoreCase(value, "disabled")) g_Config.iAnisotropyLevel = 0;
        else if (EqualsIgnoreCase(value, "2x")) g_Config.iAnisotropyLevel = 1;
        else if (EqualsIgnoreCase(value, "4x")) g_Config.iAnisotropyLevel = 2;
        else if (EqualsIgnoreCase(value, "8x")) g_Config.iAnisotropyLevel = 3;
        else if (EqualsIgnoreCase(value, "16x")) g_Config.iAnisotropyLevel = 4;
        return;
    }
    if (key == "ppsspp_texture_filtering") {
        if (EqualsIgnoreCase(value, "Auto")) g_Config.iTexFiltering = TEX_FILTER_AUTO;
        else if (EqualsIgnoreCase(value, "Nearest")) g_Config.iTexFiltering = TEX_FILTER_FORCE_NEAREST;
        else if (EqualsIgnoreCase(value, "Linear")) g_Config.iTexFiltering = TEX_FILTER_FORCE_LINEAR;
        else if (EqualsIgnoreCase(value, "Auto max quality")) g_Config.iTexFiltering = TEX_FILTER_AUTO_MAX_QUALITY;
        return;
    }
    if (key == "ppsspp_smart_2d_texture_filtering") {
        if (hasBool) g_Config.bSmart2DTexFiltering = on;
        return;
    }
    if (key == "ppsspp_texture_replacement") {
        if (hasBool) {
            g_Config.bReplaceTextures = on;
            // Make the toggle effective mid-session; without this the texture
            // replacer keeps its boot-time state until the next launch.
            NotifyGpuConfigChanged();
        }
        return;
    }
    if (key == "ppsspp_texture_dumping") {
        if (hasBool) g_Config.bSaveNewTextures = on;
        return;
    }

    // ----- Input -----
    if (key == "ppsspp_button_preference") {
        if (EqualsIgnoreCase(value, "Cross")) g_Config.iButtonPreference = PSP_SYSTEMPARAM_BUTTON_CROSS;
        else if (EqualsIgnoreCase(value, "Circle")) g_Config.iButtonPreference = PSP_SYSTEMPARAM_BUTTON_CIRCLE;
        return;
    }
    if (key == "ppsspp_analog_is_circular") {
        if (hasBool) g_Config.bAnalogIsCircular = on;
        return;
    }
    if (key == "ppsspp_analog_deadzone") {
        char *end = nullptr;
        const float parsed = strtof(value.c_str(), &end);
        if (end != value.c_str() && *end == '\0') g_Config.fAnalogDeadzone = std::clamp(parsed, 0.0f, 1.0f);
        return;
    }
    if (key == "ppsspp_analog_sensitivity") {
        char *end = nullptr;
        const float parsed = strtof(value.c_str(), &end);
        if (end != value.c_str() && *end == '\0') g_Config.fAnalogSensitivity = std::clamp(parsed, 0.1f, 10.0f);
        return;
    }

    // ----- Hacks -----
    if (key == "ppsspp_skip_buffer_effects") {
        if (hasBool) g_Config.bSkipBufferEffects = on;
        return;
    }
    if (key == "ppsspp_skip_gpu_readbacks") {
        if (hasBool) g_Config.iSkipGPUReadbackMode = on ? 1 : 0;
        return;
    }
    if (key == "ppsspp_lower_resolution_for_effects") {
        if (EqualsIgnoreCase(value, "disabled")) g_Config.iBloomHack = 0;
        else if (EqualsIgnoreCase(value, "Safe")) g_Config.iBloomHack = 1;
        else if (EqualsIgnoreCase(value, "Balanced")) g_Config.iBloomHack = 2;
        else if (EqualsIgnoreCase(value, "Aggressive")) g_Config.iBloomHack = 3;
        return;
    }

    // ----- Network -----
    if (key == "ppsspp_enable_wlan") {
        if (hasBool && g_Config.bEnableWlan != on) {
            g_Config.bEnableWlan = on;
            if (g_upnpInitialized || g_booted) ReconcileUPnPService();
        }
        return;
    }
    if (key == "ppsspp_wlan_channel") {
        if (EqualsIgnoreCase(value, "Auto")) g_Config.iWlanAdhocChannel = PSP_SYSTEMPARAM_ADHOC_CHANNEL_AUTOMATIC;
        else if (ParseIntInRange(value, 1, 11, &number)) g_Config.iWlanAdhocChannel = number;
        return;
    }
    if (key == "ppsspp_enable_builtin_pro_ad_hoc_server") {
        if (hasBool) g_Config.bEnableAdhocServer = on;
        return;
    }
    if (key == "ppsspp_change_pro_ad_hoc_server_address") {
        g_adhocUseIpAddress = EqualsIgnoreCase(value, "IP address");
        if (!g_adhocUseIpAddress) g_Config.sProAdhocServer = value;
        else {
            EnsureAdhocDigits();
            RebuildAdhocIp();
        }
        return;
    }
    if (key == "ppsspp_enable_upnp") {
        if (hasBool && g_Config.bEnableUPnP != on) {
            g_Config.bEnableUPnP = on;
            if (g_upnpInitialized || g_booted) ReconcileUPnPService();
        }
        return;
    }
    if (key == "ppsspp_upnp_use_original_port") {
        if (hasBool) g_Config.bUPnPUseOriginalPort = on;
        return;
    }
    if (key == "ppsspp_port_offset") {
        if (ParseIntInRange(value, 0, 65535, &number)) g_Config.iPortOffset = number;
        return;
    }
    if (key == "ppsspp_minimum_timeout") {
        if (ParseIntInRange(value, 0, 60000, &number)) g_Config.iMinTimeout = number;
        return;
    }
    if (key == "ppsspp_forced_first_connect") {
        if (hasBool) g_Config.bForcedFirstConnect = on;
        return;
    }
    if (key.rfind("ppsspp_change_mac_address", 0) == 0 && key.size() == 27) {
        const int index = atoi(key.substr(25).c_str()) - 1;
        if (index >= 0 && index < 12 && value.size() == 1 && std::isxdigit((unsigned char)value[0])) {
            EnsureMacDigits();
            g_macDigits[index] = static_cast<char>(std::tolower((unsigned char)value[0]));
            RebuildMacAddress();
        }
        return;
    }
    if (key.rfind("ppsspp_pro_ad_hoc_server_address", 0) == 0 && key.size() == 34) {
        const int index = atoi(key.substr(32).c_str()) - 1;
        if (index >= 0 && index < 12 && value.size() == 1 && std::isdigit((unsigned char)value[0])) {
            EnsureAdhocDigits();
            g_adhocDigits[index] = value[0] - '0';
            if (g_adhocUseIpAddress) RebuildAdhocIp();
        }
        return;
    }

    NLOGW("Unknown config key: %s", key.c_str());
}

}  // namespace

// ---------------------------------------------------------------------------
// PSP firmware (updater) import for the XMB mode. Works on an fd the frontend
// opened through SAF; touches no emulator state, so it needs neither nativeInit
// nor a running game.
// ---------------------------------------------------------------------------
namespace {

constexpr size_t kUpdaterHeadBytes = 64 * 1024;
constexpr s64 kUpdaterMaxBytes = 256 * 1024 * 1024;
constexpr const char *kUpdateDir = "/PSP_GAME/SYSDIR/UPDATE";
constexpr const char *kUpdateDataBin = "/PSP_GAME/SYSDIR/UPDATE/DATA.BIN";
constexpr const char *kUpdateSfo = "/PSP_GAME/SYSDIR/UPDATE/PARAM.SFO";

// A game disc image (ISO/CSO/CHD) with an updater, an updater EBOOT.PBP, or a
// bare DATA.BIN / PSAR file, read through an fd the caller keeps owning.
class UpdaterInput {
public:
    UpdaterInput(int fd, const std::string &hint) : loader_(fd, hint) {}
    ~UpdaterInput() {
        pbp_.reset();
        delete disc_;  // before loader_, which the block device reads from
    }

    bool Open() {
        if (!loader_.Exists()) return false;
        u8 magic[4]{};
        if (loader_.ReadAt(0, 1, sizeof(magic), magic) != sizeof(magic)) return false;
        if (!memcmp(magic, "\0PBP", 4)) {
            pbp_ = std::make_unique<PBPReader>(&loader_);
            return pbp_->IsValid() && pbp_->GetSubFileSize(PBP_UNKNOWN_PSAR) >= 0x40;
        }
        if (!memcmp(magic, "PSAR", 4)) {
            bare_ = true;
            return true;
        }
        std::string blockError;
        std::shared_ptr<BlockDevice> device(ConstructBlockDevice(&loader_, &blockError));
        if (!device) return false;
        disc_ = new ISOFileSystem(&hAlloc_, device);
        return disc_->GetFileInfo(kUpdateDir).exists;
    }

    // The updater's PARAM.SFO bytes (disc or PBP); false for a bare archive.
    bool ReadSfo(std::vector<u8> *out) {
        if (pbp_) return pbp_->GetSubFile(PBP_PARAM_SFO, out) && !out->empty();
        if (disc_) return ReadDiscFile(kUpdateSfo, 1024 * 1024, out);
        return false;
    }

    // The first maxBytes of the PSAR archive (all of it if maxBytes is 0).
    bool ReadArchive(size_t maxBytes, std::vector<u8> *out) {
        out->clear();
        if (pbp_) {
            size_t size = pbp_->GetSubFileSize(PBP_UNKNOWN_PSAR);
            if (maxBytes != 0) size = std::min(size, maxBytes);
            if (size > static_cast<size_t>(kUpdaterMaxBytes)) return false;
            out->resize(size);
            return pbp_->ReadSubFile(PBP_UNKNOWN_PSAR, 0, size, out->data());
        }
        if (bare_) {
            s64 size = loader_.FileSize();
            if (maxBytes != 0) size = std::min<s64>(size, static_cast<s64>(maxBytes));
            if (size < 0x40 || size > kUpdaterMaxBytes) return false;
            out->resize(static_cast<size_t>(size));
            return loader_.ReadAt(0, 1, out->size(), out->data()) == out->size();
        }
        if (disc_) return ReadDiscFile(kUpdateDataBin, maxBytes, out);
        return false;
    }

private:
    bool ReadDiscFile(const char *path, size_t maxBytes, std::vector<u8> *out) {
        const PSPFileInfo info = disc_->GetFileInfo(path);
        if (!info.exists || info.size <= 0 || info.size > kUpdaterMaxBytes) return false;
        size_t size = static_cast<size_t>(info.size);
        if (maxBytes != 0) size = std::min(size, maxBytes);
        const int handle = disc_->OpenFile(path, FILEACCESS_READ);
        if (handle < 0) return false;
        out->resize(size);
        const size_t got = disc_->ReadFile(handle, out->data(), static_cast<s64>(size));
        disc_->CloseFile(handle);
        if (got != size) {
            out->clear();
            return false;
        }
        return true;
    }

    FdFileLoader loader_;
    SequentialHandleAllocator hAlloc_;
    ISOFileSystem *disc_ = nullptr;
    std::unique_ptr<PBPReader> pbp_;
    bool bare_ = false;
};

bool HasPsarMagic(const std::vector<u8> &data) {
    return data.size() >= 0x40 && !memcmp(data.data(), "PSAR", 4);
}

// The firmware version the archive declares in its first record. Decrypts one
// block only: the declared length is zeroed so a 64 KiB prefix is not rejected
// as truncated, and the walk stops at the first record the prefix cannot hold.
std::string VersionFromArchiveHead(std::vector<u8> head) {
    if (!HasPsarMagic(head)) return std::string();
    memset(head.data() + 8, 0, 4);
    PSARUnpackOptions options;
    options.listOnly = true;
    PSARUnpackStats stats;
    std::string error;
    UnpackPSAR(head.data(), head.size(), Path(), options, &stats, &error);
    return stats.firmwareVersion;
}

}  // namespace

// ---------------------------------------------------------------------------
// JNI surface for com.sbro.emucorea.core.NativePpsspp.
// ---------------------------------------------------------------------------
extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *) {
    g_vm = vm;
    ::gJvm = vm;
    // Core-spawned loader/IO threads use AndroidJNIThreadContext; without this
    // registration the attach/detach hooks are no-ops and some devices kill
    // the process for JNI calls from unattached threads.
    RegisterAttachDetach(&EmuCoreA_AttachThreadToJNI, &EmuCoreA_DetachThreadFromJNI);
    EmuCoreAAchievementsSetJavaVm(vm);
    JNIEnv *env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) == JNI_OK) {
        // Must happen here: this is the JVM's main thread, where FindClass sees
        // the application's classes.
        CacheClassLoader(env);
        EmuCoreAAchievementsInitializeJava(env);
    }
    NLOGI("emucorea native core loaded");
    return JNI_VERSION_1_6;
}

// The activity PPSSPP's Storage Access Framework bridge (Common/File/AndroidStorage.cpp
// and org.ppsspp.ppsspp.ContentUri) hands to its Java side, so the core can open
// and list content:// documents by URI: a PS1 cue sheet's tracks, a PS1 EBOOT's
// folder. The first call registers the bridge; it has to come from a Java thread,
// whose class loader can see ContentUri. A null activity is ignored rather than
// cleared, so a game running across an activity recreation keeps its reads working.
static std::mutex g_storageActivityMutex;
static jobject g_storageActivity = nullptr;
static bool g_storageCallbacksRegistered = false;

JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSetStorageActivity(JNIEnv *env, jclass, jobject activity) {
    if (activity == nullptr) return;
    std::lock_guard<std::mutex> lock(g_storageActivityMutex);
    if (!g_storageCallbacksRegistered) {
        Android_RegisterStorageCallbacks(env);
        if (env->ExceptionCheck()) {
            env->ExceptionDescribe();
            env->ExceptionClear();
            NLOGE("Storage bridge registration failed: content:// paths stay unavailable to the core");
            return;
        }
        g_storageCallbacksRegistered = true;
    }
    jobject previous = g_storageActivity;
    g_storageActivity = env->NewGlobalRef(activity);
    // AndroidStorage takes a local ref of its own under its lock before every call,
    // so the old global ref can go once the new one is in place.
    Android_StorageSetActivity(g_storageActivity);
    if (previous != nullptr) env->DeleteGlobalRef(previous);
}

// Hands the Android application context to the core so PPGe/PSPSaveDialog text
// can be rendered through the Java TextRenderer (fonts load from the APK's
// assets). Must be called before the first boot.
JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSetAppContext(JNIEnv *env, jclass, jobject context) {
    std::lock_guard<std::mutex> lock(g_appContextMutex);
    if (g_appContext != nullptr) {
        env->DeleteGlobalRef(g_appContext);
        g_appContext = nullptr;
    }
    if (context == nullptr) return;
    g_appContext = env->NewGlobalRef(context);
    CacheClassLoaderFromContext(env, g_appContext);

    jclass textRendererClass = findClass("org/ppsspp/ppsspp/TextRenderer");
    if (textRendererClass != nullptr) {
        jmethodID init = env->GetStaticMethodID(textRendererClass, "init", "(Landroid/content/Context;)V");
        if (init != nullptr) {
            env->CallStaticVoidMethod(textRendererClass, init, g_appContext);
        }
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(textRendererClass);
        NLOGI("TextRenderer initialized");
    } else {
        NLOGW("org.ppsspp.ppsspp.TextRenderer is missing; PSP dialogs will not draw text");
    }
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeInit(JNIEnv *env, jclass, jstring apkPath,
                                                    jstring dataDir, jstring externalDir,
                                                    jstring cacheDir, jint displayWidth,
                                                    jint displayHeight, jfloat refreshRate) {
    g_displayWidth = displayWidth > 0 ? displayWidth : 1080;
    g_displayHeight = displayHeight > 0 ? displayHeight : 1920;
    g_displayRefreshRate = refreshRate > 0.0f ? refreshRate : 60.0f;
    g_bootError.clear();
    g_audioPaused = false;

    // Filter hot-path INFO/DEBUG calls before argument evaluation and the
    // GenericLog/LogLine dispatch, including release builds with no outputs.
    // Keep warnings/errors available when debug output is enabled.
    g_logManager.Init(&g_Config.bEnableLogging, false);
#ifndef NDEBUG
    g_logManager.SetAllLogEnable(true);
    g_logManager.SetAllLogLevels(LogLevel::LWARNING);
    // Debug builds write to logcat, but only important messages by default:
    // per-framebuffer INFO logs can flood logcat and spike frame times.
    // "log_level" raises or disables it explicitly when diagnosing.
    g_logManager.SetOutputsEnabled(LogOutput::Stdio);
    char logLevelProp[PROP_VALUE_MAX] = {0};
    if (__system_property_get("debug.emucorea.log_level", logLevelProp) > 0) {
        ApplyDebugLogLevel(logLevelProp);
    }
#else
    g_logManager.SetAllLogEnable(false);
    g_logManager.SetOutputsEnabled((LogOutput)0);
#endif

    // Must happen before anything reads g_Config (including CreateGraphicsContext
    // and the loader): otherwise every scalar keeps its zero value and the core
    // boots the interpreter with vsync off.
    InitializeConfigIfNeeded();
    if (!g_networkInitialized) {
        net::Init();
        g_networkInitialized = true;
    }

    const std::string apk = ToString(env, apkPath);
    const std::string data = ToString(env, dataDir);
    const std::string external = ToString(env, externalDir);
    const std::string cache = ToString(env, cacheDir);
    g_DownloadManager.SetCacheDir(Path(cache));
#ifndef NDEBUG
    g_audioDumpPath = cache.empty() ? std::string() : cache + "/audio-capture.wav";
    char captureProp[PROP_VALUE_MAX] = {0};
    if (__system_property_get("debug.emucorea.audio_capture", captureProp) > 0 && captureProp[0] == '1') {
        g_audioCaptureEnabled = true;
        NLOGI("Audio capture enabled by debug.emucorea.audio_capture");
    }
#endif

    if (!apk.empty()) {
        g_VFS.Register("", ZipFileReader::Create(Path(apk), "assets/"));
    }
    if (!data.empty()) {
        g_Config.internalDataDirectory = Path(data);
    }
    if (!external.empty()) {
        g_Config.memStickDirectory = Path(external);
    }
    g_Config.nandRootDirectory = GetSysDirectory(DIRECTORY_NAND);
    CreateSysDirectories();
    if (!g_threadManager.IsInitialized()) {
        g_threadManager.Init(cpu_info.num_cores, cpu_info.logical_cpu_count);
    }
    NLOGI("nativeInit apk=%s data=%s external=%s", apk.c_str(), data.c_str(), external.c_str());
    CreateGraphicsContext();
    if (!g_requestedCustomDriverPath.empty() && g_activeRenderer == kRendererVulkan) {
        if (VulkanCustomDriverLibraryLoaded()) NLOGI("Custom Vulkan driver loaded");
        else NLOGE("Custom Vulkan driver did not load; using the system driver");
    }
}

JNIEXPORT jboolean JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeBoot(JNIEnv *env, jclass, jstring gamePath) {
    const std::string game = ToString(env, gamePath);
    if (game.empty()) {
        // PPSSPP's loader requires content to identify (an empty path fails
        // Identify_File before the kernel starts), so an empty boot cannot
        // succeed. Fail cleanly instead of starting a loader that dies.
        NLOGW("Empty game path rejected: the core requires a game image");
        return JNI_FALSE;
    }
    // The core initializes the GPU on the loader thread, so surface and (for
    // OpenGL) draw context must be ready. The actual PSP_InitStart is queued
    // for the frame thread, which owns the GL context.
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    if (!g_renderReady) {
        NLOGE("nativeBoot called before the surface was attached");
        return JNI_FALSE;
    }
    if (g_booted || g_pendingBoot || g_bootRequested) {
        NLOGW("nativeBoot called while a session is already booted or booting");
        return JNI_FALSE;
    }
    g_bootRequestPath = game;
    g_bootRequestLoader = nullptr;
    g_bootRequested = true;
    g_bootError.clear();
    return JNI_TRUE;
}

// Boots a game that the frontend opened through Android's Storage Access
// Framework. The caller keeps ownership of its fd: FdFileLoader duplicates it,
// and the duplicate is closed by the core when the session shuts down. The
// pathHint only names the container (its extension drives Identify_File) and
// must not be used to reopen the file.
JNIEXPORT jboolean JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeBootFd(JNIEnv *env, jclass, jint fd,
                                                      jstring pathHint) {
    if (fd < 0) {
        NLOGW("nativeBootFd called with an invalid descriptor");
        return JNI_FALSE;
    }
    const std::string hint = ToString(env, pathHint);
    auto *loader = new FdFileLoader(fd, hint);
    if (!loader->Exists()) {
        NLOGE("nativeBootFd: descriptor is not a readable regular file");
        delete loader;
        return JNI_FALSE;
    }
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    if (!g_renderReady) {
        NLOGE("nativeBootFd called before the surface was attached");
        delete loader;
        return JNI_FALSE;
    }
    if (g_booted || g_pendingBoot || g_bootRequested) {
        NLOGW("nativeBootFd called while a session is already booted or booting");
        delete loader;
        return JNI_FALSE;
    }
    g_bootRequestPath = hint;
    g_bootRequestLoader = loader;
    g_bootRequested = true;
    g_bootError.clear();
    return JNI_TRUE;
}

// What the core would boot the file behind fd as: "PSP_ISO", "PSX_ISO" (a PS1 disc
// image), "PSP_PS1_PBP" (a PS1 EBOOT) and so on, or "" if it can't tell. Reads only
// the headers Identify_File needs. The caller keeps ownership of fd.
JNIEXPORT jstring JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeIdentifyFd(JNIEnv *env, jclass, jint fd, jstring pathHint) {
    std::string type;
    if (fd >= 0) {
        FdFileLoader loader(fd, ToString(env, pathHint));
        if (loader.Exists()) {
            std::string error;
            const IdentifiedFileType identified = Identify_File(&loader, &error);
            if (identified != IdentifiedFileType::UNKNOWN && identified != IdentifiedFileType::ERROR_IDENTIFYING) {
                type = IdentifiedFileTypeToString(identified);
            }
        }
    }
    return env->NewStringUTF(type.c_str());
}

// Firmware version ("6.60") of the updater behind fd, or "" if there is none.
// Reads the PARAM.SFO and the first 64 KiB of the archive only.
JNIEXPORT jstring JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeReadUpdaterVersionFd(JNIEnv *env, jclass, jint fd,
                                                                    jstring pathHint) {
    std::string version;
    if (fd >= 0) {
        UpdaterInput input(fd, ToString(env, pathHint));
        std::vector<u8> head;
        if (input.Open() && input.ReadArchive(kUpdaterHeadBytes, &head) && HasPsarMagic(head)) {
            std::vector<u8> sfo;
            if (input.ReadSfo(&sfo)) {
                ParamSFOData paramSFO;
                if (paramSFO.ReadSFO(sfo)) {
                    version = VersionFromUpdaterTitle(paramSFO.GetValueString("TITLE"));
                }
            }
            if (version.empty()) version = VersionFromArchiveHead(head);
        }
    }
    return env->NewStringUTF(version.c_str());
}

// Unpacks the updater behind fd into outputDir. Returns "" on success, else a
// short English error. progress (java.util.function.IntConsumer, may be null)
// is called on this thread with 0..100.
JNIEXPORT jstring JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeUnpackUpdaterFd(JNIEnv *env, jclass, jint fd,
                                                               jstring pathHint, jstring outputDir,
                                                               jstring prefixFilter,
                                                               jobject progress) {
    std::string error;
    do {
        if (fd < 0) {
            error = "Invalid file descriptor";
            break;
        }
        const std::string outDir = ToString(env, outputDir);
        if (outDir.empty()) {
            error = "No output directory";
            break;
        }
        std::vector<u8> psar;
        {
            UpdaterInput input(fd, ToString(env, pathHint));
            if (!input.Open()) {
                error = "Not a PSP updater, a game disc with one, or a PSAR file";
                break;
            }
            if (!input.ReadArchive(0, &psar) || !HasPsarMagic(psar)) {
                error = "This file does not contain a firmware update";
                break;
            }
        }

        jmethodID accept = nullptr;
        if (progress != nullptr) {
            jclass cls = env->GetObjectClass(progress);
            accept = env->GetMethodID(cls, "accept", "(I)V");
            env->DeleteLocalRef(cls);
            if (env->ExceptionCheck()) env->ExceptionClear();
        }
        int lastPercent = -1;
        auto report = [&](int percent) {
            if (accept == nullptr || percent == lastPercent) return;
            lastPercent = percent;
            env->CallVoidMethod(progress, accept, static_cast<jint>(percent));
            if (env->ExceptionCheck()) env->ExceptionClear();
        };

        PSARUnpackOptions options;
        options.prefixFilter = ToString(env, prefixFilter);
        options.model = PSPModelGeneration::Any;
        options.progress = [&](float fraction) {
            report(std::clamp(static_cast<int>(fraction * 100.0f), 0, 99));
        };
        PSARUnpackStats stats;
        std::string unpackError;
        if (!UnpackPSAR(psar.data(), psar.size(), Path(outDir), options, &stats, &unpackError)) {
            error = unpackError.empty() ? "Unpacking failed" : unpackError;
            break;
        }
        if (stats.failed > 0) {
            error = "Some firmware files could not be unpacked";
            break;
        }
        if (stats.written == 0) {
            error = "The updater contained no matching files";
            break;
        }
        report(100);
    } while (false);
    if (!error.empty()) NLOGE("nativeUnpackUpdaterFd: %s", error.c_str());
    return env->NewStringUTF(error.c_str());
}

// Installs the firmware in the updater behind fd into nandDir (the core's PSP/NAND), the
// way the core's own InstallFirmware does: unpacked to a staging directory first, swapped in only
// when complete. Every PSP model's files are kept, so changing the emulated model later still finds
// its own. Returns "" on success, else a short English error. progress may be null (0..100).
// Must not run while a game is running: that game has flash0 mounted from nandDir.
// What a PSN .pkg holds, for the library: {isGameUpdate "1"/"0", the disc it patches,
// the package's title, its update title ("Update 1.01") and version}, or an empty array
// if it can't be read. The caller keeps ownership of fd.
JNIEXPORT jobjectArray JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeReadPkgInfoFd(JNIEnv *env, jclass, jint fd, jstring pathHint) {
    std::vector<std::string> fields;
    if (fd >= 0) {
        FdFileLoader loader(fd, ToString(env, pathHint));
        PkgReader reader;
        std::string error;
        if (loader.Exists() && reader.Open(&loader, &error)) {
            const PkgInfo &info = reader.Info();
            fields = {
                info.isGameUpdate ? "1" : "0",
                info.discId.empty() ? info.titleId : info.discId,
                info.title,
                info.pbootTitle,
                info.appVer,
            };
        } else {
            NLOGW("Not a readable PSP package: %s", error.c_str());
        }
    }
    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray result = env->NewObjectArray(static_cast<jsize>(fields.size()), stringClass, nullptr);
    for (size_t i = 0; i < fields.size(); ++i) {
        jstring value = env->NewStringUTF(fields[i].c_str());
        env->SetObjectArrayElement(result, static_cast<jsize>(i), value);
        env->DeleteLocalRef(value);
    }
    env->DeleteLocalRef(stringClass);
    return result;
}

// Installs a PSP game update from a .pkg into gameRoot/<DISC_ID> (the memory stick's
// PSP/GAME), where the core boots its PBOOT.PBP over the disc. Progress is 0..100.
// Returns "" on success, else the error. The caller keeps ownership of fd.
JNIEXPORT jstring JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeInstallPkgFd(JNIEnv *env, jclass, jint fd, jstring pathHint,
                                                          jstring gameRoot, jobject progress) {
    std::string error;
    do {
        const std::string root = ToString(env, gameRoot);
        if (fd < 0 || root.empty()) {
            error = "Invalid arguments";
            break;
        }
        FdFileLoader loader(fd, ToString(env, pathHint));
        PkgReader reader;
        if (!loader.Exists() || !reader.Open(&loader, &error)) {
            if (error.empty()) error = "Not a PSP package";
            break;
        }
        if (!reader.Info().isGameUpdate || reader.Info().discId.empty()) {
            error = "This package isn't a PSP game update";
            break;
        }
        const Path destination = Path(root) / reader.Info().discId;
        if (!File::CreateFullPath(destination)) {
            error = "Cannot create " + destination.ToString();
            break;
        }
        jmethodID accept = nullptr;
        if (progress != nullptr) {
            jclass cls = env->GetObjectClass(progress);
            accept = env->GetMethodID(cls, "accept", "(I)V");
            env->DeleteLocalRef(cls);
            if (env->ExceptionCheck()) env->ExceptionClear();
        }
        int lastPercent = -1;
        const bool ok = InstallPkg(reader, destination, [&](float value) {
            const int percent = static_cast<int>(value * 100.0f);
            if (accept == nullptr || percent == lastPercent) return;
            lastPercent = percent;
            env->CallVoidMethod(progress, accept, static_cast<jint>(percent));
            if (env->ExceptionCheck()) env->ExceptionClear();
        }, &error);
        if (!ok && error.empty()) error = "Install failed";
        if (ok) error.clear();
    } while (false);
    return env->NewStringUTF(error.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeInstallFirmwareFd(JNIEnv *env, jclass, jint fd,
                                                                 jstring pathHint, jstring nandDir,
                                                                 jobject progress) {
    std::string error;
    do {
        if (fd < 0) {
            error = "Invalid file descriptor";
            break;
        }
        const std::string nand = ToString(env, nandDir);
        if (nand.empty()) {
            error = "No NAND directory";
            break;
        }
        std::vector<u8> psar;
        {
            UpdaterInput input(fd, ToString(env, pathHint));
            if (!input.Open()) {
                error = "Not a PSP updater, a game disc with one, or a PSAR file";
                break;
            }
            if (!input.ReadArchive(0, &psar) || !HasPsarMagic(psar)) {
                error = "This file does not contain a firmware update";
                break;
            }
        }
        if (!File::CreateFullPath(Path(nand))) {
            error = "Cannot create " + nand;
            break;
        }

        jmethodID accept = nullptr;
        if (progress != nullptr) {
            jclass cls = env->GetObjectClass(progress);
            accept = env->GetMethodID(cls, "accept", "(I)V");
            env->DeleteLocalRef(cls);
            if (env->ExceptionCheck()) env->ExceptionClear();
        }
        int lastPercent = -1;
        auto report = [&](int percent) {
            if (accept == nullptr || percent == lastPercent) return;
            lastPercent = percent;
            env->CallVoidMethod(progress, accept, static_cast<jint>(percent));
            if (env->ExceptionCheck()) env->ExceptionClear();
        };

        PSARUnpackOptions options;
        options.model = PSPModelGeneration::Any;
        options.progress = [&](float fraction) {
            report(std::clamp(static_cast<int>(fraction * 100.0f), 0, 99));
        };
        PSARUnpackStats stats;
        if (!InstallFirmwareFromPSAR(psar.data(), psar.size(), Path(nand), options, &stats, &error)) {
            if (error.empty()) error = "Installing the firmware failed";
            break;
        }
        NLOGI("Installed firmware %s into %s: %d files", stats.firmwareVersion.c_str(), nand.c_str(),
              stats.written);
        report(100);
    } while (false);
    if (!error.empty()) NLOGE("nativeInstallFirmwareFd: %s", error.c_str());
    return env->NewStringUTF(error.c_str());
}

// What is installed in nandDir: { version ("6.61", "" if none or unknown), kernel module count,
// font count, "1" if the PS1 manager (kd/popsman.prx) is there, "1" if the XMB (VSH) is there }.
JNIEXPORT jobjectArray JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeReadFirmwareInfo(JNIEnv *env, jclass, jstring nandDir) {
    InstalledFirmwareInfo info;
    const Path nand(ToString(env, nandDir));
    bool hasPopsMan = false;
    if (!nand.empty()) {
        ReadInstalledFirmwareInfo(nand, &info, false);
        hasPopsMan = File::Exists(nand / "flash0/kd/popsman.prx");
    }
    const std::string values[] = {
        info.version,
        std::to_string(info.kernelModuleCount),
        std::to_string(info.fontCount),
        hasPopsMan ? "1" : "0",
        info.hasVsh ? "1" : "0",
    };
    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray result = env->NewObjectArray(static_cast<jsize>(std::size(values)), stringClass, nullptr);
    env->DeleteLocalRef(stringClass);
    for (size_t i = 0; i < std::size(values); ++i) {
        jstring value = env->NewStringUTF(values[i].c_str());
        env->SetObjectArrayElement(result, static_cast<jsize>(i), value);
        env->DeleteLocalRef(value);
    }
    return result;
}

// Deletes the firmware in nandDir (flash0, flash1, ipl). Returns "" on success, else the error.
// Must not run while a game is running.
JNIEXPORT jstring JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeEraseFirmware(JNIEnv *env, jclass, jstring nandDir) {
    std::string error;
    const Path nand(ToString(env, nandDir));
    if (nand.empty()) {
        error = "No NAND directory";
    } else if (!EraseInstalledFirmware(nand, &error) && error.empty()) {
        error = "Deleting the firmware failed";
    }
    if (!error.empty()) NLOGE("nativeEraseFirmware: %s", error.c_str());
    return env->NewStringUTF(error.c_str());
}

JNIEXPORT jboolean JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSetSurface(JNIEnv *env, jclass, jobject surface,
                                                          jint width, jint height) {
    if (surface == nullptr) {
        std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
        AdpfClose();
        FinishBootBeforeSurfaceChange();
        StopAudio();
        if (g_renderReady) {
            if (gpu != nullptr) gpu->DeviceLost();
            if (g_activeRenderer == kRendererOpenGL) {
                ShutdownGLOnFrameThread();
                DestroyEGL();
            } else {
                g_graphicsContext->ShutdownSurface();
            }
            g_renderReady = false;
        }
        if (g_glWindow != nullptr) {
            ANativeWindow_release(g_glWindow);
            g_glWindow = nullptr;
        }
        if (g_surfaceWindow != nullptr) {
            ANativeWindow_release(g_surfaceWindow);
            g_surfaceWindow = nullptr;
        }
        g_surfaceWidth = 0;
        g_surfaceHeight = 0;
        return JNI_TRUE;
    }
    ANativeWindow *window = ANativeWindow_fromSurface(env, surface);
    if (window == nullptr) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    const bool sameWindow = g_surfaceWindow == window;
    ANativeWindow_acquire(window);
    if (g_surfaceWindow != nullptr) ANativeWindow_release(g_surfaceWindow);
    g_surfaceWindow = window;
    g_surfaceWidth = width;
    g_surfaceHeight = height;
    const bool ok = AttachSurface(window, width, height, sameWindow);
    ANativeWindow_release(window);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeRunFrame(JNIEnv *, jclass) {
    RunFrame();
    if (!g_bootError.empty()) return 0;
    if (g_corePoweredDown) {
        g_corePoweredDown = false;
        // Sentinel: the game exited itself; -1 is never a valid emulated time.
        return -1;
    }
    return g_booted ? static_cast<jlong>(CoreTiming::GetGlobalTimeUs()) : 0;
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSetPadButtons(JNIEnv *, jclass, jint port, jint buttons) {
    // The PSP exposes a single controller; port 1 is accepted for API
    // compatibility but the core only has CTRL port 0.
    if (port != 0) return;
    // The frontend sends the complete button state in the same active-low
    // bitmap PPSSPP uses for its PSP pads (bit set = released); the standard
    // buttons all live in the low 16 bits. HOME/HOLD/WLAN and the other high
    // bits are not frontend-controlled and must stay untouched.
    constexpr u32 kFrontendPadMask = 0xFFFF;
    const u32 released = static_cast<u32>(buttons) & kFrontendPadMask;
    __CtrlUpdateButtons((~released) & kFrontendPadMask, released);
    UpdatePopsMenuHold(!(released & CTRL_L3));
}

// The frontend packs each axis as an unsigned byte with 0x80 as the center
// (matching PPSSPP's Android pad axis convention). __CtrlSetAnalogXY expects
// -1..1 with +Y up, so Y is negated here.
static float PadAxisToFloat(int value) {
    return (static_cast<float>(value) - 127.5f) / 127.5f;
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSetPadAnalog(JNIEnv *, jclass, jint port, jint lx,
                                                            jint ly, jint rx, jint ry) {
    if (port != 0) return;
    __CtrlSetAnalogXY(CTRL_STICK_LEFT, PadAxisToFloat(lx), -PadAxisToFloat(ly));
    __CtrlSetAnalogXY(CTRL_STICK_RIGHT, PadAxisToFloat(rx), -PadAxisToFloat(ry));
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeShutdown(JNIEnv *, jclass) {
    ShutdownCore();
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSetConfig(JNIEnv *env, jclass, jstring key,
                                                         jstring value) {
    const std::string k = ToString(env, key);
    const std::string v = ToString(env, value);
    if (k.empty()) return;
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    ApplyNativeConfig(k, v);
}

// Android output properties from AudioManager (optimal sample rate and frames
// per buffer). The core uses them for the output stream and lets
// StereoResampler size its ring to the real callback size, like PPSSPP.
JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSetAudioDeviceInfo(JNIEnv *, jclass, jint sampleRate,
                                                                  jint framesPerBuffer) {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    g_audioDeviceSampleRate = sampleRate > 0 ? sampleRate : 0;
    g_audioDeviceFramesPerBuffer = framesPerBuffer > 0 ? framesPerBuffer : 0;
    NLOGI("Audio device info: %d Hz, %d frames/buffer", g_audioDeviceSampleRate,
          g_audioDeviceFramesPerBuffer);
}

// Selects the renderer for the next graphics context. Values follow
// RendererDefaults' core contract: 0 = software, 1 = Vulkan, 2 = OpenGL ES.
// The core is only recreated while idle; during a session the choice is stored
// and applied when the next session creates its context.
JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSetRenderer(JNIEnv *, jclass, jint renderer) {
    const int normalized = renderer == kRendererOpenGL || renderer == kRendererSoftware
                               ? renderer
                               : kRendererVulkan;
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    g_requestedRenderer.store(normalized);
    NLOGI("Renderer requested: %s (%d)", RendererName(normalized), normalized);

    if (g_graphicsContext == nullptr) {
        return;
    }
    if (normalized == g_activeRenderer) return;
    if (g_booted || g_pendingBoot || g_bootRequested) {
        NLOGI("Renderer change stored; it applies when the next session starts");
        return;
    }
    // Idle: rebuild the context now so the choice is honored before PSP_Init.
    // A surface may already be attached (launch options arrive after the
    // SurfaceView is created), so remember that and re-attach afterwards.
    const bool hadSurface = g_renderReady;
    if (g_graphicsContext != nullptr) {
        if (g_renderReady) {
            if (g_activeRenderer == kRendererOpenGL) {
                ShutdownGLOnFrameThread();
                DestroyEGLSurface();
            } else {
                g_graphicsContext->ShutdownSurface();
            }
            g_renderReady = false;
        }
        g_graphicsContext->ShutdownAPI();
        delete g_graphicsContext;
        g_graphicsContext = nullptr;
        Core_SetGraphicsContext(nullptr);
    }
    CreateGraphicsContext();
    if (hadSurface && g_surfaceWindow != nullptr) {
        AttachSurface(g_surfaceWindow, g_surfaceWidth, g_surfaceHeight);
    }
}

// Stores the custom driver path and, while idle, rebuilds the graphics context
// with it. Called with g_nativeFrameMutex held.
static void StoreCustomDriverLocked(const std::string &nextPath, const std::string &nativeDir) {
    VulkanSetNativeLibDir(nativeDir);
    if (nextPath == g_requestedCustomDriverPath) return;
    g_requestedCustomDriverPath = nextPath;
    VulkanSetCustomDriverPath(nextPath);
    if (!g_graphicsContext || g_booted || g_pendingBoot || g_bootRequested || g_activeRenderer == kRendererOpenGL) return;
    const bool hadSurface = g_renderReady;
    if (hadSurface) {
        g_graphicsContext->ShutdownSurface();
        g_renderReady = false;
    }
    g_graphicsContext->ShutdownAPI();
    delete g_graphicsContext;
    g_graphicsContext = nullptr;
    Core_SetGraphicsContext(nullptr);
    CreateGraphicsContext();
    if (!g_requestedCustomDriverPath.empty()) {
        if (VulkanCustomDriverLibraryLoaded()) {
            NLOGI("Custom Vulkan driver loaded");
        } else {
            NLOGE("Custom Vulkan driver did not load; using the system driver");
        }
    }
    if (hadSurface && g_surfaceWindow != nullptr) {
        AttachSurface(g_surfaceWindow, g_surfaceWidth, g_surfaceHeight);
    }
}

// The selected library is stored for the next context while a game is running.
JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSetCustomDriver(JNIEnv *env, jclass, jstring path, jstring nativeLibDir) {
    const std::string nextPath = ToString(env, path);
    const std::string nativeDir = ToString(env, nativeLibDir);
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    StoreCustomDriverLocked(nextPath, nativeDir);
}

// Tears the live Vulkan context down and brings it up again with `path` as the
// custom driver ("" = system driver), the way PPSSPP handles a lost device:
// DeviceLost -> ShutdownSurface -> ShutdownAPI (destroys the instance and
// dlcloses the old libvulkan) -> new context (reloads libvulkan) -> InitSurface
// -> DeviceRestore. Called with g_nativeFrameMutex held, so RunFrame (the only
// thing that advances emulation and records/presents frames) is idle and no
// object of the old driver is alive when the library is unloaded.
// Returns false when no context or no surface could be brought up; the caller
// may call it again, it copes with whatever state a failed attempt left.
static bool RebuildVulkanContextLocked(const std::string &path) {
    if (g_graphicsContext != nullptr) {
        if (g_renderReady) {
            if (gpu != nullptr) gpu->DeviceLost();
            g_graphicsContext->ShutdownSurface();
            g_renderReady = false;
        }
        g_graphicsContext->ShutdownAPI();
        delete g_graphicsContext;
        g_graphicsContext = nullptr;
        Core_SetGraphicsContext(nullptr);
    }
    SetDriverLabel({});
    g_requestedCustomDriverPath = path;
    VulkanSetCustomDriverPath(path);
    // Nothing of the old driver is alive now. A failed InitAPI can leave the
    // library loaded; drop it so the new path is really used.
    VulkanFree();
    if (!CreateGraphicsContext()) {
        VulkanFree();
        return false;
    }
    if (g_surfaceWindow != nullptr) {
        // g_booted: this also runs gpu->DeviceRestore(newDraw).
        return AttachSurface(g_surfaceWindow, g_surfaceWidth, g_surfaceHeight);
    }
    return true;
}

// Swaps the custom Vulkan driver of a running session. Blocking; must not be
// called on the UI thread. Returns 0 applied, 1 fell back to the system
// driver, 2 failed (session left paused), 3 stored for the next context.
JNIEXPORT jint JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeReloadGpuDriver(JNIEnv *env, jclass, jstring path, jstring nativeLibDir) {
    constexpr jint kApplied = 0;
    constexpr jint kFellBack = 1;
    constexpr jint kFailed = 2;
    constexpr jint kStored = 3;
    const std::string nextPath = ToString(env, path);
    const std::string nativeDir = ToString(env, nativeLibDir);
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);

    const bool live = g_booted && g_activeRenderer == kRendererVulkan;
    if (!live) {
        StoreCustomDriverLocked(nextPath, nativeDir);
        return kStored;
    }

    VulkanSetNativeLibDir(nativeDir);
    NLOGI("Reloading the Vulkan driver live: '%s'", nextPath.c_str());
    // The audio callback pulls from the core; keep it quiet while the GPU
    // objects are rebuilt.
    const bool audioWasRunning = g_audioStarted;
    StopAudio();

    jint result = kApplied;
    bool ok = RebuildVulkanContextLocked(nextPath);
    if (ok && !nextPath.empty() && !VulkanCustomDriverLibraryLoaded()) {
        // The loader already dropped to the system driver (the hook falls back
        // silently when the custom library cannot be opened).
        NLOGE("Custom Vulkan driver did not load; the system driver is in use");
        g_requestedCustomDriverPath.clear();
        VulkanSetCustomDriverPath(std::string());
        SetDriverLabel(BuildDriverLabel(static_cast<VulkanContext *>(g_graphicsContext->GetAPIContext())));
        result = kFellBack;
    } else if (!ok && !nextPath.empty()) {
        NLOGE("Vulkan device failed to come up with the custom driver; retrying with the system driver");
        ok = RebuildVulkanContextLocked(std::string());
        result = kFellBack;
    }

    if (!ok) {
        NLOGE("Vulkan driver reload FAILED: no working graphics context; the session stays paused");
        g_surfaceFailed = true;
        if (g_bootError.empty()) g_bootError = "Unable to reload the graphics driver";
        return kFailed;
    }

    if (audioWasRunning) StartAudio();
    NLOGI("Vulkan driver reload done (%s), custom driver loaded: %d",
          result == kApplied ? "applied" : "fell back to the system driver",
          VulkanCustomDriverLibraryLoaded() ? 1 : 0);
    return result;
}

JNIEXPORT jstring JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeGetDriverLabel(JNIEnv *env, jclass) {
    std::string label;
    {
        std::lock_guard<std::mutex> lock(g_driverLabelMutex);
        label = g_driverLabel;
    }
    return env->NewStringUTF(label.c_str());
}

JNIEXPORT jboolean JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeIsCustomDriverLoaded(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    return VulkanCustomDriverLibraryLoaded() ? JNI_TRUE : JNI_FALSE;
}

// Reports the renderer the core actually initialized (0 = software,
// 1 = Vulkan, 2 = OpenGL ES). Used by the frontend overlay, which must not
// claim a backend that failed to come up.
JNIEXPORT jint JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeGetActiveRenderer(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    return g_activeRenderer;
}

// True once PSP_InitUpdate has completed. Save states can only be loaded after
// that; the frontend waits for this before attempting a state load.
JNIEXPORT jboolean JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeIsBooted(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    return g_booted ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeGetRuntimeError(JNIEnv *env, jclass) {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    return env->NewStringUTF(g_bootError.c_str());
}

// Reads PARAM.SFO (asset 0) or ICON0.PNG (asset 1) through the same loader
// stack the emulator boots with, so every container the core understands -
// ISO, CSO, CHD and ZIP-wrapped images - exposes metadata and embedded
// icons without a Kotlin-side decoder. [fd] >= 0 reads through a SAF
// descriptor; the caller keeps ownership of it.
JNIEXPORT jbyteArray JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeReadGameAsset(
    JNIEnv *env, jclass, jstring value, jint fd, jint asset) {
    if (value == nullptr || asset < 0 || asset > 5) return nullptr;
    const std::string path = ToString(env, value);
    std::unique_ptr<FileLoader> base(fd >= 0 ? static_cast<FileLoader *>(new FdFileLoader(fd, path))
                                             : ConstructFileLoader(Path(path)));
    if (!base || !base->Exists()) return nullptr;

    std::string errorString;
    IdentifiedFileType fileType = IdentifiedFileType::UNKNOWN;
    std::unique_ptr<FileLoader> loader(ResolveFileLoaderTarget(base.release(), &fileType, &errorString));
    if (!loader) return nullptr;

    std::vector<u8> data;
    if (fileType == IdentifiedFileType::PSP_PBP) {
        PBPReader pbp(loader.get());
        static constexpr PBPSubFile kPbpAssets[6] = {
            PBP_PARAM_SFO,
            PBP_ICON0_PNG,
            PBP_ICON1_PMF,
            PBP_PIC0_PNG,
            PBP_PIC1_PNG,
            PBP_SND0_AT3,
        };
        pbp.GetSubFile(kPbpAssets[asset], &data);
    } else if (fileType == IdentifiedFileType::PSP_ISO || fileType == IdentifiedFileType::PSP_ISO_NP) {
        std::shared_ptr<BlockDevice> blockDev(ConstructBlockDevice(loader.get(), &errorString));
        if (!blockDev) return nullptr;
        SequentialHandleAllocator handles;
        ISOFileSystem umd(&handles, blockDev);
        static constexpr const char *kIsoAssets[6] = {
            "/PSP_GAME/PARAM.SFO",
            "/PSP_GAME/ICON0.PNG",
            "/PSP_GAME/ICON1.PMF",
            "/PSP_GAME/PIC0.PNG",
            "/PSP_GAME/PIC1.PNG",
            "/PSP_GAME/SND0.AT3",
        };
        const std::string name = kIsoAssets[asset];
        PSPFileInfo info = umd.GetFileInfo(name);
        if (!info.exists || info.size <= 0 || info.size > 16 * 1024 * 1024) return nullptr;
        int handle = umd.OpenFile(name, FILEACCESS_READ);
        if (handle < 0) return nullptr;
        data.resize(static_cast<size_t>(info.size));
        const size_t readSize = umd.ReadFile(handle, data.data(), data.size());
        umd.CloseFile(handle);
        if (readSize != data.size()) return nullptr;
    } else {
        return nullptr;
    }

    if (data.empty() || data.size() > 8 * 1024 * 1024) return nullptr;
    jbyteArray result = env->NewByteArray(static_cast<jsize>(data.size()));
    if (result == nullptr) return nullptr;
    env->SetByteArrayRegion(result, 0, static_cast<jsize>(data.size()),
                            reinterpret_cast<const jbyte *>(data.data()));
    return result;
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSetPaused(JNIEnv *, jclass, jboolean paused) {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    g_audioPaused = paused == JNI_TRUE;
    if (g_audioPaused) {
        AdpfClose();
        StopAudio();
    } else if (g_booted && g_renderReady) {
        StartAudio();
    }
}

#ifndef NDEBUG
JNIEXPORT jobjectArray JNICALL
Java_com_sbro_emucorea_core_NativeCoreDiagnostics_nativeGetNetworkState(JNIEnv *env, jclass) {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    // Configuration, followed by platform lifecycle ownership. PortManager's
    // discovery state is service-thread-owned and cannot be sampled here.
    const std::string values[] = {
        g_Config.sMACAddress, g_Config.sProAdhocServer, std::to_string(g_Config.iPortOffset),
        g_Config.bEnableWlan ? "1" : "0", g_Config.bEnableAdhocServer ? "1" : "0",
        g_Config.bEnableUPnP ? "1" : "0", g_Config.bUPnPUseOriginalPort ? "1" : "0",
        ::gJvm != nullptr ? "1" : "0", g_networkInitialized ? "1" : "0",
        g_upnpInitialized ? "1" : "0",
        System_GetPropertyBool(SYSPROP_SUPPORTS_HTTPS) ? "1" : "0",
    };
    jclass stringClass = env->FindClass("java/lang/String");
    if (stringClass == nullptr) return nullptr;
    jobjectArray result = env->NewObjectArray(11, stringClass, nullptr);
    env->DeleteLocalRef(stringClass);
    if (result == nullptr) return nullptr;
    for (jsize i = 0; i < 11; ++i) {
        jstring value = env->NewStringUTF(values[i].c_str());
        if (value == nullptr) return nullptr;
        env->SetObjectArrayElement(result, i, value);
        env->DeleteLocalRef(value);
        if (env->ExceptionCheck()) return nullptr;
    }
    return result;
}

JNIEXPORT jintArray JNICALL
Java_com_sbro_emucorea_core_NativeCoreDiagnostics_nativeGetRuntimeState(JNIEnv *env, jclass) {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    const jint values[] = {
        g_booted, g_audioStarted, static_cast<jint>(PSP_CoreParameter().cpuCore),
        static_cast<jint>(PSP_CoreParameter().fpsLimit), AltSpeedPercentToFps(g_Config.iAltSpeedPercent1),
        g_Config.bSoftwareRendering, g_Config.bReplaceTextures,
        g_display.pixel_xres, g_display.pixel_yres,
    };
    jintArray result = env->NewIntArray(9);
    if (result != nullptr) env->SetIntArrayRegion(result, 0, 9, values);
    return result;
}
#endif

// Repoints the core at a different data root (the app's "Emulator data
// location"). All PSP directories (SAVEDATA, TEXTURES, CHEATS, NAND, ...) are
// derived from memStickDirectory, so only that has to move. Ignored while a
// session is live; the next nativeInit then uses the new path.
JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeUpdateDataDirectories(JNIEnv *env, jclass, jstring dataDir,
                                                                     jstring externalDir) {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    if (g_booted || g_pendingBoot || g_bootRequested) {
        NLOGI("Data directory change deferred until the next session");
        return;
    }
    const std::string data = ToString(env, dataDir);
    const std::string external = ToString(env, externalDir);
    if (!data.empty()) g_Config.internalDataDirectory = Path(data);
    if (!external.empty()) g_Config.memStickDirectory = Path(external);
    g_Config.nandRootDirectory = GetSysDirectory(DIRECTORY_NAND);
    CreateSysDirectories();
    NLOGI("Data directories updated: memstick=%s", g_Config.memStickDirectory.ToVisualString().c_str());
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSetCheats(JNIEnv *env, jclass, jstring path) {
    const std::string cheatPath = ToString(env, path);
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    if (cheatPath.empty()) {
        g_pendingCheatFile.clear();
        g_Config.bEnableCheats = false;
        g_Config.bReloadCheats = false;
        // Remove the copy the core previously wrote for this game: the user
        // just deleted/disabled the cheats and the "Internal Cheats Support"
        // option must not resurrect them.
        const std::string discID = g_booted ? g_paramSFO.GetDiscID() : std::string();
        if (!discID.empty()) {
            const Path coreCheatFile = GetSysDirectory(DIRECTORY_CHEATS) / (discID + ".ini");
            if (File::Exists(coreCheatFile)) {
                File::Delete(coreCheatFile);
                NLOGI("Removed core cheat file: %s", coreCheatFile.ToVisualString().c_str());
            }
        }
        NLOGI("Cheats disabled");
        return;
    }
    g_pendingCheatFile = cheatPath;
    ApplyPendingCheatsLocked();
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSetShaderPreset(JNIEnv *env, jclass, jstring preset) {
    const std::string presetPath = ToString(env, preset);
    // Publishing a new generation makes the presentation rebuild its
    // librashader chain on the render thread; an empty path disables it and
    // turns the next present into a plain pass-through.
    emucorer::shader_chain::SetPreset(presetPath, !presetPath.empty());
    NLOGI("Shader preset stored: %s (chain %s)", presetPath.c_str(),
          emucorer::shader_chain::IsEnabled() ? "enabled" : "disabled");
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSetRewindEnabled(JNIEnv *, jclass, jboolean enabled) {
    const bool on = enabled == JNI_TRUE;
    g_Config.iRewindSnapshotInterval = on ? 2 : 0;
    if (!on) g_clearRewindRequested = true;
    NLOGI("Rewind %s", on ? "enabled" : "disabled");
}

JNIEXPORT jboolean JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeRewindStep(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    if (!PSP_IsInited() || !g_bootError.empty() || g_Config.iRewindSnapshotInterval <= 0 || !SaveState::CanRewind()) {
        return JNI_FALSE;
    }
    // Rewind() breaks the CPU into stepping mode so the operation can run on
    // the frame thread; each queued step is executed by SaveState::Process()
    // while the core stays stepped.
    SaveState::Rewind([](SaveState::Status status, std::string_view message, std::string_view) {
        if (status == SaveState::Status::FAILURE && SaveState::PollRestartNeeded()) {
            FailStateRestoration(message);
        }
    });
    g_rewinding = true;
    g_rewindPending = true;
    StopAudio();
    return JNI_TRUE;
}

// Called when the rewind control is released. Rewinding leaves the CPU in
// CORE_STEPPING_CPU (that is how PPSSPP pauses for the operation), so the core
// must be explicitly resumed or the game stays frozen forever.
JNIEXPORT void JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeRewindRelease(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    if (PSP_IsInited() && g_bootError.empty() && coreState == CORE_STEPPING_CPU) {
        Core_Resume();
        NLOGI("Rewind released; core resumed");
    }
    g_rewinding = false;
    StartAudio();
}

// PPSSPP's own frame statistics: vps = emulated vblanks per wall second,
// actual_fps = frames actually displayed. The UI's Speed comes from vps, so a
// slow host correctly reports less than 100% while a 30 fps game still does
// not (its emulated clock keeps up).
JNIEXPORT jfloatArray JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeGetDisplayStats(JNIEnv *env, jclass) {
    float vps = 0.0f;
    float flips = 0.0f;
    float actualFps = 0.0f;
    __DisplayGetFPS(&vps, &flips, &actualFps);
    const jfloat values[3] = { vps, flips, actualFps };
    jfloatArray result = env->NewFloatArray(3);
    if (result != nullptr) env->SetFloatArrayRegion(result, 0, 3, values);
    return result;
}

JNIEXPORT jboolean JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSaveState(JNIEnv *env, jclass, jstring path) {
    if (!g_booted) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    return SaveStateToFile(ToString(env, path)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeLoadState(JNIEnv *env, jclass, jstring path) {
    if (!g_booted) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    return LoadStateFromFile(ToString(env, path)) ? JNI_TRUE : JNI_FALSE;
}

// True while the running game lets its disc be changed: only games on several UMDs ever do.
JNIEXPORT jboolean JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeCanChangeDisc(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    return g_booted && PSP_IsInited() && getUMDReplacePermit() ? JNI_TRUE : JNI_FALSE;
}

// Puts another UMD image (a file path or a content:// document) in the drive. Must run on the frame
// thread, between frames. If the image can't be mounted, the disc in the drive stays.
JNIEXPORT jboolean JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeChangeDisc(JNIEnv *env, jclass, jstring path) {
    const std::string disc = ToString(env, path);
    std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
    if (disc.empty() || !g_booted || !PSP_IsInited() || !getUMDReplacePermit() || __UmdGetPath().empty()) {
        return JNI_FALSE;
    }
    __UmdReplace(Path(disc));
    // The core reports only to its log. After a change the drive is empty for the first 200 ms of
    // emulated time, as when a real disc is swapped; after a failure the old disc is still in it.
    const bool changed = __UmdGetPath().empty();
    NLOGI("Disc change: %s", changed ? "done" : "failed, the previous disc stays");
    return changed ? JNI_TRUE : JNI_FALSE;
}

// Debug helpers: perform the operation and return the exact core error string
// (empty on success), so the frontend and tests can report why a state failed.
JNIEXPORT jstring JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeSaveStateDebug(JNIEnv *env, jclass, jstring path) {
    std::string error = "core is not booted";
    if (g_booted) {
        std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
        SaveStateToFile(ToString(env, path), &error);
    }
    return env->NewStringUTF(error.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeLoadStateDebug(JNIEnv *env, jclass, jstring path) {
    std::string error = "core is not booted";
    if (g_booted) {
        std::lock_guard<std::mutex> lock(g_nativeFrameMutex);
        LoadStateFromFile(ToString(env, path), &error);
    }
    return env->NewStringUTF(error.c_str());
}

JNIEXPORT jintArray JNICALL
Java_com_sbro_emucorea_core_NativePpsspp_nativeGetFrameSize(JNIEnv *env, jclass) {
    // The overlay shows the game's internal rendering resolution, not the
    // window/backbuffer size.
    jint values[2] = {static_cast<jint>(PSP_CoreParameter().renderWidth),
                      static_cast<jint>(PSP_CoreParameter().renderHeight)};
    jintArray result = env->NewIntArray(2);
    if (result != nullptr) env->SetIntArrayRegion(result, 0, 2, values);
    return result;
}

}  // extern "C"
