// Android Dynamic Performance Framework (APerformanceHint) session for the
// emulated frame pipeline. Ported from EmuCoreX's runtime/android_adpf.cpp.
//
// Without input, Android's touch boost ends and some governors (MediaTek in
// particular) lower CPU clocks until the emulator misses its frame budget and
// FPS only recovers while the screen is touched. A hint session tells the
// scheduler which threads produce a frame and how long each frame took against
// its target, so clocks follow the actual workload instead of touch input.
#pragma once

#include <algorithm>
#include <cstddef>
#include <cstdint>
#include <vector>

namespace emucorea::adpf {

constexpr int64_t kMinTargetNs = 4'000'000;    // 250 Hz
constexpr int64_t kMaxTargetNs = 50'000'000;   // 20 Hz
constexpr int64_t kMinActualNs = 1'000'000;    // 1 ms
constexpr int64_t kMaxActualNs = 100'000'000;  // 100 ms
// Wall time of one sixtieth of a second of emulated PSP time at 100% speed.
constexpr int64_t kBaseFrameNs = 16'666'667;
// A gap this long is a pause, surface loss or boot stall, not a frame.
constexpr int64_t kMaxFrameGapNs = 1'000'000'000;
// More emulated time than this in one frame is a state load or a rewind jump.
constexpr int64_t kMaxEmulatedFrameUs = 500'000;

/**
 * Target time for one sixtieth of a second of emulated time. [speedLimitFps] is
 * the core's frame timing limit (60 at normal speed, the custom limit
 * otherwise, 0 when unthrottled); 0 means no session should run.
 */
inline int64_t TargetFrameNs(int speedLimitFps) {
  if (speedLimitFps <= 0) return 0;
  const int64_t ns = static_cast<int64_t>(1'000'000'000.0 / static_cast<double>(speedLimitFps));
  return std::clamp<int64_t>(ns, kMinTargetNs, kMaxTargetNs);
}

/**
 * Wall time of one host frame (including the throttle sleep, like EmuCoreX),
 * scaled to one sixtieth of a second of emulated time. A PSP frame ends on a
 * display flip, so a 30 fps game covers two vblanks per frame; normalizing by
 * the emulated time keeps it on target instead of reporting a 2x overrun.
 * A frame that keeps up reports the target, a late frame reports more, and the
 * scheduler raises clocks before the guest slows down. Returns 0 when the
 * sample is not a valid frame.
 */
inline int64_t NormalizedFrameNs(int64_t wallNs, int64_t emulatedUs) {
  if (wallNs <= 0 || wallNs > kMaxFrameGapNs) return 0;
  if (emulatedUs <= 0 || emulatedUs > kMaxEmulatedFrameUs) return 0;
  const double scaled = static_cast<double>(wallNs) * static_cast<double>(kBaseFrameNs) /
                        (static_cast<double>(emulatedUs) * 1000.0);
  return static_cast<int64_t>(scaled);
}

/** Positive, sorted and unique thread ids. */
inline std::vector<int32_t> NormalizeThreads(const int32_t *tids, size_t count) {
  std::vector<int32_t> result;
  if (tids == nullptr) return result;
  for (size_t i = 0; i < count; ++i)
    if (tids[i] > 0) result.push_back(tids[i]);
  std::sort(result.begin(), result.end());
  result.erase(std::unique(result.begin(), result.end()), result.end());
  return result;
}

// Session control. All calls are no-ops when the API is unavailable (before
// Android 13, or a vendor build without hint support) and never throw.

/** Creates the session, or moves it to new threads / a new target. */
void UpdateSessionThreads(const int32_t *tids, size_t count, int64_t targetNs);
/** Non-blocking; drops the sample while the session is being changed. */
void ReportActualDuration(int64_t actualNs);
void Shutdown();
bool HasSession();

}  // namespace emucorea::adpf
