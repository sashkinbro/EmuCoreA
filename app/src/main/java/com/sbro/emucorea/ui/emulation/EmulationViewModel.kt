
package com.sbro.emucorea.ui.emulation

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sbro.emucorea.EmuCoreAApp
import com.sbro.emucorea.discord.DiscordIntegration
import com.sbro.emucorea.core.AndroidGamePerformance
import com.sbro.emucorea.core.AndroidGamePhase
import com.sbro.emucorea.core.AnalyticsDimensions
import com.sbro.emucorea.core.AppAnalytics
import com.sbro.emucorea.core.AudioDefaults
import com.sbro.emucorea.core.DocumentPathResolver
import com.sbro.emucorea.core.EmulatorBridge
import com.sbro.emucorea.core.RendererDefaults
import com.sbro.emucorea.core.SetupValidator
import com.sbro.emucorea.core.EmulatorStorage
import com.sbro.emucorea.core.DeviceGpuInfoProvider
import com.sbro.emucorea.core.GamepadManager
import com.sbro.emucorea.core.GpuDriverCatalogRepository
import com.sbro.emucorea.core.GpuDriverCompatibility
import com.sbro.emucorea.core.GpuDriverManager
import com.sbro.emucorea.core.GpuDriverRecommendations
import com.sbro.emucorea.core.GpuDriverVendor
import com.sbro.emucorea.core.GpuHardwareProfiles
import com.sbro.emucorea.core.RemoteGpuDriver
import com.sbro.emucorea.core.vendor
import com.sbro.emucorea.ui.settings.recommendationRank
import com.sbro.emucorea.core.KeyboardMouseManager
import com.sbro.emucorea.core.MobileSocNameMapper
import com.sbro.emucorea.core.NativeApp
import com.sbro.emucorea.core.PpssppCoreOptionLocalization
import com.sbro.emucorea.core.RuntimeFailure
import com.sbro.emucorea.core.PpssppCoreOptions
import com.sbro.emucorea.core.PerformanceProfiles
import com.sbro.emucorea.core.PerformancePresets
import com.sbro.emucorea.core.resolveAndroidGamePhase
import com.sbro.emucorea.core.UiTrace
import com.sbro.emucorea.core.normalizeUpscale
import com.sbro.emucorea.data.AppPreferences
import com.sbro.emucorea.data.GameMenuMotionSpec
import com.sbro.emucorea.data.InputRemapRepository
import com.sbro.emucorea.data.SettingsSnapshot
import com.sbro.emucorea.data.AppPreferences.Companion.FPS_OVERLAY_MODE_SIMPLE
import com.sbro.emucorea.data.AppPreferences.Companion.FPS_OVERLAY_MODE_DETAILED
import com.sbro.emucorea.data.CheatBlock
import com.sbro.emucorea.data.InstalledCheatPack
import com.sbro.emucorea.data.KeyboardMouseSettings
import com.sbro.emucorea.data.OverlayControlLayout
import com.sbro.emucorea.data.CheatRepository
import com.sbro.emucorea.data.GameRepository
import com.sbro.emucorea.data.OverlayLayoutSnapshot
import com.sbro.emucorea.data.PerGameInterfaceSettings
import com.sbro.emucorea.data.PerGameSettings
import com.sbro.emucorea.data.PerGameSettingsRepository
import com.sbro.emucorea.data.RemoteCheatPack
import com.sbro.emucorea.data.RemoteContentCatalogRepository
import com.sbro.emucorea.data.PlayTimeRepository
import com.sbro.emucorea.data.PlayTimeSyncCacheRepository
import com.sbro.emucorea.data.PlayerPlayTimeDelta
import com.sbro.emucorea.data.PlayerProfileRepository
import com.sbro.emucorea.data.RetroArchShaderRepository
import com.sbro.emucorea.data.RetroAchievementsRepository
import com.sbro.emucorea.data.SaveStateRepository
import com.sbro.emucorea.data.ShaderPackInstallProgress
import com.sbro.emucorea.data.ShaderPackInstallStage
import com.sbro.emucorea.data.resolveShaderChain
import com.sbro.emucorea.data.TouchControlsLayoutProfile
import com.sbro.emucorea.data.PER_GAME_CUSTOM_TOUCH_CONTROLS_KEY
import com.sbro.emucorea.data.PER_GAME_TOUCH_CONTROLS_LAYOUT_KEY
import com.sbro.emucorea.data.saveTouchControlsLayout
import com.sbro.emucorea.data.toggleStick
import com.sbro.emucorea.data.withCustomTouchControls
import com.sbro.emucorea.data.withKeyboardMouseSettings
import com.sbro.emucorea.data.withTouchControlsLayout
import com.sbro.emucorea.data.TouchControlVisualStyle
import com.sbro.emucorea.data.TouchControlPressEffect
import com.sbro.emucorea.data.CustomTouchControlLibrary
import com.sbro.emucorea.data.GameMenuLayoutStyle
import com.sbro.emucorea.data.GameMenuTabId
import com.sbro.emucorea.data.GameMenuSectionId
import com.sbro.emucorea.data.DefaultGameMenuTabOrder
import com.sbro.emucorea.data.DefaultGameMenuSectionOrder
import com.sbro.emucorea.data.PerformanceOverlayMetrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

private val PER_GAME_GPU_DRIVER_KEYS = setOf(
    "gpuDriverType",
    "customDriverPath",
    "mediatekAngleOpenGl"
)

private val PER_GAME_AUDIO_KEYS = setOf(
    "audioVolume",
    "audioMuted",
    "audioOutputLatencyMs",
    "audioMinimalOutputLatency"
)

private fun buildPerformanceOverlayHeader(application: Application): String {
    val packageInfo = runCatching {
        application.packageManager.getPackageInfo(application.packageName, 0)
    }.getOrNull()
    val appVersion = packageInfo?.versionName?.takeIf(String::isNotBlank) ?: "?"
    val buildNumber = packageInfo?.let(androidx.core.content.pm.PackageInfoCompat::getLongVersionCode)
        ?.toString() ?: "?"
    val coreName = runCatching { NativeApp.getCoreName().orEmpty() }
        .getOrDefault("")
        .ifBlank { "?" }
    val coreVersion = runCatching { NativeApp.getCoreVersion().orEmpty() }
        .getOrDefault("")
    return "EmuCoreA-$appVersion | $buildNumber | $coreName" +
        coreVersion.takeIf(String::isNotBlank)?.let { " $it" }.orEmpty()
}

internal fun replacePerformanceCpuName(text: String, cpuName: String): String {
    if (cpuName.isBlank() || cpuName == "Unknown") return text
    return text.lineSequence().joinToString("\n") { line ->
        if (!line.startsWith("CPU:")) return@joinToString line
        val valuesStart = line.indexOf(" | ")
        if (valuesStart < 0) "CPU:$cpuName" else "CPU:$cpuName${line.substring(valuesStart)}"
    }
}

internal fun replacePerformanceGpuName(text: String, gpuName: String): String {
    if (gpuName.isBlank() || gpuName == "Unknown") return text
    return text.lineSequence().joinToString("\n") { line ->
        if (!line.contains("GPU:")) return@joinToString line
        line.split(" | ").joinToString(" | ") { segment ->
            if (segment.startsWith("GPU:")) "GPU:$gpuName" else segment
        }
    }
}

enum class EmulationTransportMode { None, FastForward, Rewind }

data class EmulationUiState(
    val runtimeFailure: RuntimeFailure? = null,
    val isRunning: Boolean = false,
    val isStarting: Boolean = false,
    val isPaused: Boolean = false,
    val showMenu: Boolean = false,
    val transportMode: EmulationTransportMode = EmulationTransportMode.None,
    val isActionInProgress: Boolean = false,
    val actionLabel: String? = null,
    val controlsVisible: Boolean = true,
    val showFps: Boolean = true,
    val confirmSaveLoadActions: Boolean = true,
    val backButtonExitsGame: Boolean = false,
    val compactControls: Boolean = true,
    val keepScreenOn: Boolean = true,
    val fpsOverlayCorner: Int = AppPreferences.FPS_OVERLAY_CORNER_TOP_RIGHT,
    val fpsOverlayScale: Int = AppPreferences.DEFAULT_FPS_OVERLAY_SCALE,
    val fpsOverlayMetrics: Int = PerformanceOverlayMetrics.DEFAULT,
    val overlayScale: Int = 100,
    val overlayOpacity: Int = AppPreferences.DEFAULT_OVERLAY_OPACITY,
    val touchControlVisualStyle: TouchControlVisualStyle = TouchControlVisualStyle.CLASSIC,
    val touchControlPressEffect: TouchControlPressEffect = TouchControlPressEffect.GROW,
    val customTouchControls: CustomTouchControlLibrary = CustomTouchControlLibrary.Empty,
    val gameMenuLayoutStyle: GameMenuLayoutStyle = GameMenuLayoutStyle.SIDEBAR,
    val gameMenuTabOrder: List<GameMenuTabId> = DefaultGameMenuTabOrder,
    val hiddenGameMenuTabs: Set<GameMenuTabId> = emptySet(),
    val gameMenuSectionOrder: List<GameMenuSectionId> = DefaultGameMenuSectionOrder,
    val hiddenGameMenuSections: Set<GameMenuSectionId> = emptySet(),
    val hideOverlayOnGamepad: Boolean = true,
    val fastControlResponse: Boolean = false,
    val dpadOffset: Pair<Float, Float> = AppPreferences.DEFAULT_DPAD_OFFSET_X to AppPreferences.DEFAULT_DPAD_OFFSET_Y,
    val lstickOffset: Pair<Float, Float> = AppPreferences.DEFAULT_LSTICK_OFFSET_X to AppPreferences.DEFAULT_LSTICK_OFFSET_Y,
    val rstickOffset: Pair<Float, Float> = AppPreferences.DEFAULT_RSTICK_OFFSET_X to AppPreferences.DEFAULT_RSTICK_OFFSET_Y,
    val actionOffset: Pair<Float, Float> = AppPreferences.DEFAULT_ACTION_OFFSET_X to AppPreferences.DEFAULT_ACTION_OFFSET_Y,
    val lbtnOffset: Pair<Float, Float> = AppPreferences.DEFAULT_LBTN_OFFSET_X to AppPreferences.DEFAULT_LBTN_OFFSET_Y,
    val rbtnOffset: Pair<Float, Float> = AppPreferences.DEFAULT_RBTN_OFFSET_X to AppPreferences.DEFAULT_RBTN_OFFSET_Y,
    val centerOffset: Pair<Float, Float> = AppPreferences.DEFAULT_CENTER_OFFSET_X to AppPreferences.DEFAULT_CENTER_OFFSET_Y,
    val stickScale: Int = 100,
    val stickToggleTarget: Int = AppPreferences.DEFAULT_STICK_TOGGLE_TARGET,
    val leftStickSensitivity: Int = 100,
    val rightStickSensitivity: Int = 100,
    val invertLeftStick: Boolean = false,
    val invertRightStick: Boolean = false,
    val invertLeftStickHorizontal: Boolean = false,
    val invertRightStickHorizontal: Boolean = false,
    val racingMode: Boolean = false,
    val stickyButtons: Set<String> = emptySet(),
    val touchscreenRightStick: Boolean = AppPreferences.DEFAULT_TOUCHSCREEN_RIGHT_STICK,
    val touchscreenRightStickSensitivity: Int = AppPreferences.DEFAULT_TOUCHSCREEN_RIGHT_STICK_SENSITIVITY,
    val touchscreenLeftStick: Boolean = AppPreferences.DEFAULT_TOUCHSCREEN_LEFT_STICK,
    val touchscreenLeftStickSensitivity: Int = AppPreferences.DEFAULT_TOUCHSCREEN_LEFT_STICK_SENSITIVITY,
    val touchHaptics: Boolean = false,
    val touchHapticsPreset: Int = AppPreferences.DEFAULT_TOUCH_HAPTICS_PRESET,
    val touchHapticsStrength: Int = AppPreferences.DEFAULT_TOUCH_HAPTICS_STRENGTH,
    val gyroMode: Int = AppPreferences.GYRO_MODE_OFF,
    val gyroSensitivity: Int = AppPreferences.DEFAULT_GYRO_SENSITIVITY,
    val gyroSmoothing: Int = AppPreferences.DEFAULT_GYRO_SMOOTHING,
    val gyroInvertX: Boolean = false,
    val gyroInvertY: Boolean = false,
    val gamepadStickDeadzone: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_DEADZONE,
    val gamepadLeftStickSensitivity: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_SENSITIVITY,
    val gamepadRightStickSensitivity: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_SENSITIVITY,
    val gamepadLeftStickNegativeDeadzone: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_NEGATIVE_DEADZONE,
    val gamepadRightStickNegativeDeadzone: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_NEGATIVE_DEADZONE,
    val gamepadLeftStickAntiDeadzone: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_ANTI_DEADZONE,
    val gamepadRightStickAntiDeadzone: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_ANTI_DEADZONE,
    val gamepadLeftStickCurve: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_CURVE,
    val gamepadRightStickCurve: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_CURVE,
    val gamepadRightStickUpToR2: Boolean = false,
    val gamepadRightStickDownToL2: Boolean = false,
    val gamepadButtonHaptics: Boolean = false,
    val gamepadBindingsByPad: Map<Int, Map<String, Int>> = emptyMap(),
    val stickSurfaceMode: Boolean = false,
    val controlLayouts: Map<String, OverlayControlLayout> = AppPreferences.defaultOverlayControlLayouts(),
    val fps: String = "0.0",
    val fpsOverlayMode: Int = FPS_OVERLAY_MODE_DETAILED,
    val performanceOverlayText: String = "",
    val performanceOverlayHeader: String = "",
    val speedPercent: Float = 100f,
    val speedLevel: EmulationSpeedLevel = EmulationSpeedLevel.Full,
    val toastMessage: String? = null,
    val statusMessage: String? = null,
    val currentSlot: Int = 1,
    val renderer: Int = RendererDefaults.defaultForHardware(),
    val upscale: Float = 1f,
    val aspectRatio: Int = 1,
    val localMultiplayerMode: Int = AppPreferences.LOCAL_MULTIPLAYER_OFF,
    val performancePreset: Int = PerformancePresets.CUSTOM,
    val enableCheats: Boolean = false,
    val cheatsGameKey: String? = null,
    val availableCheats: List<CheatBlock> = emptyList(),
    /** The game is a PS1 game, for which cheats are not supported. */
    val cheatsUnsupportedPs1: Boolean = false,
    // A PS1 game: the touch overlay adds the DualShock's L2/R2/L3/R3.
    val isPs1Game: Boolean = false,
    val frameLimitEnabled: Boolean = true,
    val targetFps: Int = 0,
    val ntscFramerate: Float = AppPreferences.DEFAULT_NTSC_FRAMERATE,
    val palFramerate: Float = AppPreferences.DEFAULT_PAL_FRAMERATE,
    val currentGameTitle: String = "",
    val currentGameSubtitle: String = "",
    val currentGameCoverPath: String? = null,
    val gameSettingsProfileActive: Boolean = false,
    val perGameCoreOptions: Map<String, String> = emptyMap(),
    val currentSlotLastModified: Long = 0L,
    val currentSlotPreviewPath: String? = null,
    val autoSaveEnabled: Boolean = false,
    val autoSaveIntervalMinutes: Int = 1,
    val autoSaveOnExit: Boolean = false,
    val autoLoadOnStart: Boolean = false,
    val autoSaveLastModified: Long = 0L,
    val autoSavePreviewPath: String? = null,
    val isAutoSaveInProgress: Boolean = false,
    val activePlayTimeMs: Long = 0L,
    val audioVolume: Int = AudioDefaults.VOLUME_DEFAULT,
    val audioMuted: Boolean = false
)

private data class EmulationLaunchConfig(
    val performanceProfile: Int,
    val emulatorDataPath: String?,
    val renderer: Int,
    val upscaleMultiplier: Float,
    val gpuDriverType: Int,
    val customDriverPath: String?,
    val gpuHardwareProfile: Int,
    val mediatekAngleOpenGl: Boolean,
    val aspectRatio: Int,
    val localMultiplayerMode: Int,
    val audioVolume: Int,
    val audioFastForwardVolume: Int,
    val audioMuted: Boolean,
    val audioBackend: Int,
    val audioOutputLatencyMs: Int,
    val audioMinimalOutputLatency: Boolean,
    val enableCheats: Boolean,
    val frameLimitEnabled: Boolean,
    val vSyncEnabled: Boolean,
    val targetFps: Int,
    val ntscFramerate: Float,
    val palFramerate: Float,
    val shaderChainEnabled: Boolean,
    val shaderChainPreset: String
)

private data class LiveRuntimeSnapshot(
    val showFps: Boolean,
    val fpsOverlayMode: Int,
    val confirmSaveLoadActions: Boolean,
    val backButtonExitsGame: Boolean,
    val renderer: Int,
    val upscale: Float,
    val aspectRatio: Int,
    val localMultiplayerMode: Int,
    val performancePreset: Int,
    val enableCheats: Boolean,
    val frameLimitEnabled: Boolean,
    val racingMode: Boolean,
    val stickyButtons: Set<String>,
    val touchscreenRightStick: Boolean,
    val touchscreenRightStickSensitivity: Int,
    val touchscreenLeftStick: Boolean,
    val touchscreenLeftStickSensitivity: Int,
    val touchHaptics: Boolean,
    val touchHapticsPreset: Int,
    val touchHapticsStrength: Int,
    val touchControlVisualStyle: TouchControlVisualStyle,
    val touchControlPressEffect: TouchControlPressEffect,
    val gyroMode: Int,
    val gyroSensitivity: Int,
    val gyroSmoothing: Int,
    val gyroInvertX: Boolean,
    val gyroInvertY: Boolean,
    val gamepadRightStickUpToR2: Boolean,
    val gamepadRightStickDownToL2: Boolean,
    val gamepadButtonHaptics: Boolean,
    val gamepadStickDeadzone: Int,
    val gamepadLeftStickSensitivity: Int,
    val gamepadRightStickSensitivity: Int,
    val gamepadLeftStickNegativeDeadzone: Int,
    val gamepadRightStickNegativeDeadzone: Int,
    val gamepadLeftStickAntiDeadzone: Int,
    val gamepadRightStickAntiDeadzone: Int,
    val gamepadLeftStickCurve: Int,
    val gamepadRightStickCurve: Int,
    val gamepadBindingsByPad: Map<Int, Map<String, Int>>,
    val autoSaveOnExit: Boolean,
    val autoLoadOnStart: Boolean,
    val targetFps: Int,
    val ntscFramerate: Float,
    val palFramerate: Float
)

class EmulationViewModel(application: Application) : AndroidViewModel(application) {
    private companion object {
        const val TAG = "EmulationViewModel"
        private const val AUTO_SAVE_SLOT = 0
        private const val SETTINGS_DRAIN_TIMEOUT_MS = 2_000L
        private const val PLAY_TIME_LOCAL_CACHE_INTERVAL_MS = 60_000L
        private const val PLAY_TIME_CLOUD_SYNC_INTERVAL_MS = 10L * 60_000L
        private val SAVE_STATE_FILE_REGEX = Regex("""^(.+?)\.(\d{2})\.rstate$""")
    }


    private val preferences = AppPreferences(application)
    private val cheatRepository = CheatRepository(application)
    private val remoteContentCatalogRepository = RemoteContentCatalogRepository(application)
    private val retroArchShaderRepository = RetroArchShaderRepository(application)
    private val perGameSettingsRepository = PerGameSettingsRepository(application)
    private val gameRepository = GameRepository()
    private val saveStateRepository = SaveStateRepository(application)
    private val playerProfileRepository = PlayerProfileRepository(application)
    private val playTimeSyncCacheRepository = PlayTimeSyncCacheRepository(application)
    private val playTimeSessionTracker = PlayTimeSessionTracker(PlayTimeRepository(application)) { session ->
        playerProfileRepository.recordRecentSession(session)
    }
    private val performanceCpuName = MobileSocNameMapper.currentDeviceName()
    private val performanceGpuName = DeviceGpuInfoProvider.get(application).model?.displayName
        ?: GpuHardwareProfiles.gpuDisplayName()
    private val androidGamePerformance = AndroidGamePerformance(application)
    private val _uiState = MutableStateFlow(
        EmulationUiState(
            runtimeFailure = EmulatorBridge.runtimeFailure.value,
            performanceOverlayHeader = buildPerformanceOverlayHeader(application)
        )
    )
    private val _keyboardMouseOverride = MutableStateFlow<KeyboardMouseSettings?>(null)
    val keyboardMouseOverride: StateFlow<KeyboardMouseSettings?> = _keyboardMouseOverride.asStateFlow()
    // Kept outside EmulationUiState: that data class is near the JVM 255-argument
    // limit. The cheat pack browser is menu-scoped and must outlive the menu, so
    // its downloads and catalog cache are owned here instead of by the composable.
    private val _cheatPackBrowser = MutableStateFlow(CheatPackBrowserState())
    internal val cheatPackBrowser: StateFlow<CheatPackBrowserState> = _cheatPackBrowser.asStateFlow()
    private var cheatPackCatalogJob: Job? = null
    private var cheatPackInstallJob: Job? = null
    // The in-game Shaders tab keeps its own state: effective selection is
    // resolved from the per-game profile plus the app-wide preference, and
    // pack downloads must survive the menu being closed.
    private val _shaderBrowser = MutableStateFlow(ShaderBrowserState())
    internal val shaderBrowser: StateFlow<ShaderBrowserState> = _shaderBrowser.asStateFlow()
    private var shaderBrowserJob: Job? = null
    private var shaderBrowserRefreshGeneration = 0L
    private var shaderPackInstallJob: Job? = null
    private val shaderSelectionMutex = Mutex()
    private val gpuDriverCatalogRepository = GpuDriverCatalogRepository(application)
    private val _gpuDriverBrowser = MutableStateFlow(GpuDriverBrowserState())
    internal val gpuDriverBrowser: StateFlow<GpuDriverBrowserState> = _gpuDriverBrowser.asStateFlow()
    private var gpuDriverRefreshJob: Job? = null
    private var gpuDriverImportJob: Job? = null
    private val gpuDriverDownloadJobs = HashMap<String, Job>()
    private val gpuDriverApplying = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile
    private var rawGpuDriverCatalog: List<RemoteGpuDriver> = emptyList()
    // Derive terminal presentation from authoritative runtime state. Deferred
    // startup/save-load coroutines cannot overwrite a fatal error with Running.
    // Derived on read, without a coroutine in between: a change is visible to the screen at once.
    val uiState: StateFlow<EmulationUiState> = _uiState.mapState { it.withRuntimeFailure(it.runtimeFailure) }
    private val lifecycleMutex = Mutex()
    // The core and disk half of every in-game settings change, in click order. Its own scope, not
    // viewModelScope: a change still queued when the screen goes away must not be lost.
    private val settingsScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settingsWork = SettingsWorkQueue(settingsScope) { error ->
        Log.w(TAG, "Settings change could not be applied or saved", error)
    }

    /**
     * App-wide menu changes published but not yet in the preferences. Main thread only. While
     * above zero the preference collectors ignore what they read: the screen is already newer.
     */
    private var pendingGlobalSettingWrites = 0
    private var pausedForBackground = false
    @Volatile
    private var isShuttingDown = false
    @Volatile
    private var cancelPendingStart = false
    @Volatile
    private var currentGameTitle: String = ""
    @Volatile
    private var currentGamePath: String? = null
    private var pinnedArchiveLaunchPath: String? = null
    @Volatile
    private var currentGameSerial: String = ""
    /** PS1 games run on POPS: the core's CWCheat codes can't reach their memory. */
    private var currentGameIsPs1: Boolean = false
    @Volatile
    private var currentGameRegionLabel: String = ""
    @Volatile
    private var currentGameCoverArtPath: String? = null
    @Volatile
    private var currentGameCrc: String = ""
    @Volatile
    private var currentGameSource: String = ""
    /** Per-game core option overrides resolved at launch, applied after boot. */
    private var pendingPerGameCoreOptions: Map<String, String> = emptyMap()
    private var currentTouchControlsLayoutProfile: TouchControlsLayoutProfile? = null
    private var currentCustomTouchControlsProfile: CustomTouchControlLibrary? = null
    /** App-wide interface values; the running game's overrides are layered on top, never written here. */
    @Volatile
    private var globalInterfaceSettings = PerGameInterfaceSettings()
    /** The running game's sparse interface overrides from the per-game manager; null = follow the app settings. */
    @Volatile
    private var currentInterfaceSettingsProfile: PerGameInterfaceSettings? = null
    private var lastAutoSavePlayTimeMs: Long = 0L
    private var pendingPlayTimeSyncMs: Long = 0L
    private var playTimeSyncJob: Job? = null
    private var currentAnalyticsAudioBackend: Int = AudioDefaults.BACKEND_DEFAULT
    private var savePreviewJob: Job? = null
    private var lastCloudPlayTimeSyncAtMs: Long = 0L
    private var shouldCountCurrentProfileSession = false
    /** Profile play time is only tracked for real game launches, never for autotests or smoke probes. */
    private var shouldTrackCurrentProfilePlayTime = false
    private val playTimeSyncMutex = Mutex()
    init {
        viewModelScope.launch(Dispatchers.IO) { PpssppCoreOptionLocalization.preload(getApplication()) }
        viewModelScope.launch {
            EmulatorBridge.runtimeFailure.collect { failure -> _uiState.update { it.copy(runtimeFailure = failure) } }
        }
        viewModelScope.launch {
            preferences.gameMenuMotion.collect { menuExitMillis = it.sanitized().exit.durationMs.toLong() }
        }
        viewModelScope.launch {
            preferences.migrateOverlayLayoutIfNeeded()
        }
        viewModelScope.launch {
            uiState
                .map { state ->
                    resolveAndroidGamePhase(
                        isStarting = state.isStarting,
                        isRunning = state.isRunning,
                        isPaused = state.isPaused,
                        showMenu = state.showMenu
                    )
                }
                .distinctUntilChanged()
                .collect(androidGamePerformance::update)
        }
    }

    private inline fun applyGlobalRuntimePreferenceUpdate(
        crossinline transform: (EmulationUiState) -> EmulationUiState
    ) {
        val current = _uiState.value
        // A running game session owns its per-game overrides: a late global
        // preference emission must not overwrite them (e.g. upscale 2x set in
        // the in-game menu being reset to the global 1x a moment later).
        if (current.gameSettingsProfileActive || activePerGameKey() != null) return
        // A menu change is on its way to the preferences: the screen already shows the newer value.
        if (pendingGlobalSettingWrites > 0) return
        _uiState.update { transform(it) }
        syncNativePerformanceOverlayState(_uiState.value)
        syncGamepadRuntimeSettings(_uiState.value)
    }

    private fun effectiveInterfaceSettings(): PerGameInterfaceSettings =
        currentInterfaceSettingsProfile?.resolveAgainst(globalInterfaceSettings) ?: globalInterfaceSettings

    private fun applyInterfaceSettings(state: EmulationUiState): EmulationUiState =
        state.withInterfaceSettings(effectiveInterfaceSettings())

    /** Re-applies the effective interface settings to the live state after the global or game values changed. */
    private fun publishInterfaceSettings() {
        val autoSaveWasEnabled = _uiState.value.autoSaveEnabled
        val updated = _uiState.updateAndGet { applyInterfaceSettings(it) }
        if (!autoSaveWasEnabled && updated.autoSaveEnabled) {
            lastAutoSavePlayTimeMs = updated.activePlayTimeMs
        }
        syncNativePerformanceOverlayState(updated)
    }

    private fun applyGlobalInterfacePreferenceUpdate(transform: (PerGameInterfaceSettings) -> PerGameInterfaceSettings) {
        if (pendingGlobalSettingWrites > 0) return
        globalInterfaceSettings = transform(globalInterfaceSettings).sanitized()
        publishInterfaceSettings()
    }

    private fun setInterfaceSettingsProfile(profile: PerGameInterfaceSettings?) {
        currentInterfaceSettingsProfile = profile?.sanitized()?.takeIf { it.providedKeys.isNotEmpty() }
    }

    /**
     * In-game interface edits keep their app-wide meaning, except for a setting the running game
     * overrides in the per-game manager: that edit updates the game's own value, so it sticks
     * instead of being masked by the override. On screen at once, saved behind.
     */
    private fun mutateInterfaceSetting(
        key: String,
        transform: (PerGameInterfaceSettings) -> PerGameInterfaceSettings,
        persistGlobal: suspend () -> Unit
    ) {
        val gameKey = activePerGameKey()
        val profile = currentInterfaceSettingsProfile
        if (gameKey != null && profile != null && key in profile.providedKeys) {
            currentInterfaceSettingsProfile = transform(profile.resolveAgainst(globalInterfaceSettings))
                .copy(providedKeys = profile.providedKeys)
                .sanitized()
            publishInterfaceSettings()
            settingsWork.post { writeInterfaceProfile(gameKey) }
        } else {
            globalInterfaceSettings = transform(globalInterfaceSettings).sanitized()
            publishInterfaceSettings()
            postGlobalWrite(persistGlobal)
        }
        UiTrace.settingsPublished()
    }

    /** Stores the newest interface overrides in the running game's profile. */
    private suspend fun writeInterfaceProfile(gameKey: String) {
        perGameSettingsRepository.transaction {
            if (activePerGameKey() != gameKey) return@transaction
            val overrides = currentInterfaceSettingsProfile ?: return@transaction
            val existing = perGameSettingsRepository.get(gameKey) ?: return@transaction
            perGameSettingsRepository.saveDeferred(
                existing.copy(
                    interfaceSettings = overrides,
                    providedKeys = existing.providedKeys?.plus("interfaceSettings")
                )
            )
        }
    }

    /** Queues an app-wide write; until it is done the preference collectors keep the newer screen value. */
    private fun postGlobalWrite(write: suspend () -> Unit) {
        pendingGlobalSettingWrites++
        settingsWork.post {
            try {
                write()
            } finally {
                pendingGlobalSettingWrites--
            }
        }
    }

    /**
     * One in-game settings change. Main thread only.
     *
     * [transform] runs on the CURRENT state, so the new value is on screen in this frame and a
     * second change made before the first one reached the disk still sees the first. The disk
     * write and then [apply] (the core) run on [settingsWork] in click order. The per-game
     * profile is built from the newest state at write time, never from the snapshot of one
     * click, so two quick changes cannot roll each other back.
     *
     * [persistGlobal] runs instead of the profile write while no game is active. [apply] gets
     * the state this change published. Neither may wait (no `delay`): every later change waits
     * for them.
     */
    private fun mutateRuntimeSettings(
        persistGlobal: suspend () -> Unit = {},
        apply: suspend (EmulationUiState) -> Unit = {},
        transform: (EmulationUiState) -> EmulationUiState
    ): EmulationUiState {
        val gameKey = activePerGameKey()
        val published = _uiState.updateAndGet { current ->
            val next = transform(current)
            if (gameKey != null) next.copy(gameSettingsProfileActive = true) else next
        }
        UiTrace.settingsPublished()
        syncNativePerformanceOverlayState(published)
        if (gameKey == null) {
            postGlobalWrite(persistGlobal)
        } else {
            settingsWork.post { writeRuntimeProfile(gameKey) }
        }
        settingsWork.post {
            apply(published)
            updateCrashContext()
        }
        return published
    }

    /** Writes the running game's profile from the newest state (see [mutateRuntimeSettings]). */
    private suspend fun writeRuntimeProfile(gameKey: String) {
        perGameSettingsRepository.transaction {
            if (activePerGameKey() != gameKey) return@transaction
            val existing = perGameSettingsRepository.get(gameKey)
            perGameSettingsRepository.saveDeferred(buildRuntimeProfile(gameKey, _uiState.value, existing))
        }
    }

    /** Tests only: settings changes go to the profile of [gameKey] as if that game were running. */
    @androidx.annotation.VisibleForTesting
    internal fun attachPerGameKeyForTest(gameKey: String) {
        currentGamePath = gameKey
    }

    /** Tests only: suspends until every settings change made so far reached the core and the disk. */
    @androidx.annotation.VisibleForTesting
    internal suspend fun awaitSettingsWork() = settingsWork.awaitIdle()

    /**
     * Puts the menu's write-behind profile changes on disk once the changes already queued are
     * saved. For the moments when losing the last change would matter: the menu closes, the app
     * goes to the background.
     */
    private fun flushProfileWrites() {
        settingsWork.post { withContext(Dispatchers.IO) { PerGameSettingsRepository.flushPendingWrites() } }
    }

    /**
     * Before the core shuts down: runs the changes still queued, then writes the profiles.
     * Bounded, so a stuck change can never hold up the exit.
     */
    private suspend fun drainSettingsWork() {
        val _ = withTimeoutOrNull(SETTINGS_DRAIN_TIMEOUT_MS) {
            settingsWork.awaitIdle()
            // A renderer change queues its profile write from inside the queue.
            settingsWork.awaitIdle()
        }
        withContext(Dispatchers.IO) { PerGameSettingsRepository.flushPendingWrites() }
    }

    private fun syncNativePerformanceOverlayState(state: EmulationUiState) {
        // The second screen's monitor needs the FPS figures even while the on-screen counter is off.
        val visible = state.showFps || companionPerformanceRequested
        val detailed = state.showFps && state.fpsOverlayMode != FPS_OVERLAY_MODE_SIMPLE
        NativeApp.setPerformanceMetricsEnabled(visible = visible, detailed = detailed)
    }

    private fun syncGamepadRightStickTriggerMapping(state: EmulationUiState) {
        GamepadManager.setRightStickTriggerMapping(
            upToR2 = state.gamepadRightStickUpToR2,
            downToL2 = state.gamepadRightStickDownToL2
        )
    }

    private fun syncGamepadRuntimeSettings(state: EmulationUiState) {
        syncGamepadRightStickTriggerMapping(state)
        GamepadManager.setButtonHapticsEnabled(
            enabled = state.gamepadButtonHaptics,
            strengthPercent = state.touchHapticsStrength,
            preset = state.touchHapticsPreset
        )
    }

    init {
        viewModelScope.launch {
            NativeApp.timeControlMode.collect { mode ->
                val transport = when (mode) {
                    1 -> EmulationTransportMode.FastForward
                    2 -> EmulationTransportMode.Rewind
                    else -> EmulationTransportMode.None
                }
                if (_uiState.value.transportMode != transport) {
                    _uiState.update { it.copy(transportMode = transport) }
                }
            }
        }
        viewModelScope.launch {
            preferences.overlayShow.collect { enabled ->
                applyGlobalInterfacePreferenceUpdate { it.copy(overlayShow = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.showFps.collect { enabled ->
                applyGlobalRuntimePreferenceUpdate { it.copy(showFps = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.overlayLayoutSnapshot.collect { snapshot ->
                applyOverlayLayoutSnapshot(snapshot)
            }
        }
        viewModelScope.launch {
            preferences.touchControlVisualStyle.collect { style ->
                val override = withContext(Dispatchers.IO) {
                    activePerGameKey()
                        ?.let(perGameSettingsRepository::get)
                        ?.touchControlVisualStyle
                }
                _uiState.update { it.copy(touchControlVisualStyle = override ?: style) }
            }
        }
        viewModelScope.launch {
            preferences.touchControlPressEffect.collect { effect ->
                val override = withContext(Dispatchers.IO) {
                    activePerGameKey()
                        ?.let(perGameSettingsRepository::get)
                        ?.touchControlPressEffect
                }
                _uiState.update { it.copy(touchControlPressEffect = override ?: effect) }
            }
        }
        viewModelScope.launch {
            preferences.stickToggleTarget.collect { target ->
                _uiState.update { it.copy(stickToggleTarget = target) }
            }
        }
        viewModelScope.launch {
            preferences.customTouchControls.collect { library ->
                _uiState.update {
                    it.copy(
                        customTouchControls = currentCustomTouchControlsProfile ?: library
                    )
                }
            }
        }
        viewModelScope.launch {
            preferences.gameMenuLayoutStyle.collect { style ->
                _uiState.update { it.copy(gameMenuLayoutStyle = style) }
            }
        }
        viewModelScope.launch {
            preferences.gameMenuTabOrder.collect { order ->
                _uiState.update { it.copy(gameMenuTabOrder = order) }
            }
        }
        viewModelScope.launch {
            preferences.hiddenGameMenuTabs.collect { hidden ->
                _uiState.update { it.copy(hiddenGameMenuTabs = hidden) }
            }
        }
        viewModelScope.launch {
            preferences.gameMenuSectionOrder.collect { order ->
                _uiState.update { it.copy(gameMenuSectionOrder = order) }
            }
        }
        viewModelScope.launch {
            preferences.hiddenGameMenuSections.collect { hidden ->
                _uiState.update { it.copy(hiddenGameMenuSections = hidden) }
            }
        }
        viewModelScope.launch {
            preferences.fpsOverlayMode.collect { mode ->
                applyGlobalRuntimePreferenceUpdate { it.copy(fpsOverlayMode = mode) }
            }
        }
        viewModelScope.launch {
            preferences.fpsOverlayCorner.collect { corner ->
                applyGlobalInterfacePreferenceUpdate { it.copy(fpsOverlayCorner = corner) }
            }
        }
        viewModelScope.launch {
            preferences.fpsOverlayScale.collect { scale ->
                applyGlobalInterfacePreferenceUpdate { it.copy(fpsOverlayScale = scale) }
            }
        }
        viewModelScope.launch {
            preferences.fpsOverlayMetrics.collect { metrics ->
                applyGlobalInterfacePreferenceUpdate { it.copy(fpsOverlayMetrics = metrics) }
            }
        }
        viewModelScope.launch {
            preferences.compactControls.collect { enabled ->
                _uiState.update { it.copy(compactControls = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.gamepadStickDeadzone.collect { value ->
                _uiState.update { it.copy(gamepadStickDeadzone = value) }
            }
        }
        viewModelScope.launch {
            preferences.invertLeftStick.collect { enabled ->
                applyGlobalInterfacePreferenceUpdate { it.copy(invertLeftStick = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.invertRightStick.collect { enabled ->
                applyGlobalInterfacePreferenceUpdate { it.copy(invertRightStick = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.invertLeftStickHorizontal.collect { enabled ->
                applyGlobalInterfacePreferenceUpdate { it.copy(invertLeftStickHorizontal = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.invertRightStickHorizontal.collect { enabled ->
                applyGlobalInterfacePreferenceUpdate { it.copy(invertRightStickHorizontal = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.gamepadLeftStickSensitivity.collect { value ->
                _uiState.update { it.copy(gamepadLeftStickSensitivity = value) }
            }
        }
        viewModelScope.launch {
            preferences.gamepadRightStickSensitivity.collect { value ->
                _uiState.update { it.copy(gamepadRightStickSensitivity = value) }
            }
        }
        viewModelScope.launch {
            preferences.gamepadLeftStickNegativeDeadzone.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(gamepadLeftStickNegativeDeadzone = value) }
            }
        }
        viewModelScope.launch {
            preferences.gamepadRightStickNegativeDeadzone.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(gamepadRightStickNegativeDeadzone = value) }
            }
        }
        viewModelScope.launch {
            preferences.gamepadLeftStickAntiDeadzone.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(gamepadLeftStickAntiDeadzone = value) }
            }
        }
        viewModelScope.launch {
            preferences.gamepadRightStickAntiDeadzone.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(gamepadRightStickAntiDeadzone = value) }
            }
        }
        viewModelScope.launch {
            preferences.gamepadLeftStickCurve.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(gamepadLeftStickCurve = value) }
            }
        }
        viewModelScope.launch {
            preferences.gamepadRightStickCurve.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(gamepadRightStickCurve = value) }
            }
        }
        viewModelScope.launch {
            preferences.gamepadRightStickUpToR2.collect { enabled ->
                applyGlobalRuntimePreferenceUpdate { it.copy(gamepadRightStickUpToR2 = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.gamepadRightStickDownToL2.collect { enabled ->
                applyGlobalRuntimePreferenceUpdate { it.copy(gamepadRightStickDownToL2 = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.gamepadButtonHaptics.collect { enabled ->
                applyGlobalRuntimePreferenceUpdate { it.copy(gamepadButtonHaptics = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.confirmSaveLoadActions.collect { enabled ->
                applyGlobalRuntimePreferenceUpdate { it.copy(confirmSaveLoadActions = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.backButtonExitsGame.collect { enabled ->
                _uiState.update { it.copy(backButtonExitsGame = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.keepScreenOn.collect { enabled ->
                applyGlobalInterfacePreferenceUpdate { it.copy(keepScreenOn = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.performancePreset.collect { preset ->
                applyGlobalRuntimePreferenceUpdate { it.copy(performancePreset = preset) }
            }
        }
        viewModelScope.launch {
            preferences.renderer.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(renderer = value) }
            }
        }
        viewModelScope.launch {
            preferences.upscaleMultiplier.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(upscale = value) }
            }
        }
        viewModelScope.launch {
            preferences.aspectRatio.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(aspectRatio = value) }
            }
        }
        viewModelScope.launch {
            preferences.localMultiplayerMode.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(localMultiplayerMode = value) }
            }
        }
        viewModelScope.launch {
            preferences.enableCheats.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(enableCheats = value) }
            }
        }
        viewModelScope.launch {
            preferences.frameLimitEnabled.collect { enabled ->
                applyGlobalRuntimePreferenceUpdate { it.copy(frameLimitEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.targetFps.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(targetFps = value) }
            }
        }
        viewModelScope.launch {
            preferences.racingMode.collect { enabled ->
                applyGlobalRuntimePreferenceUpdate { it.copy(racingMode = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.stickyButtons.collect { buttons ->
                applyGlobalRuntimePreferenceUpdate { it.copy(stickyButtons = buttons) }
            }
        }
        viewModelScope.launch {
            preferences.touchscreenRightStick.collect { enabled ->
                applyGlobalRuntimePreferenceUpdate { it.copy(touchscreenRightStick = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.touchscreenRightStickSensitivity.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(touchscreenRightStickSensitivity = value) }
            }
        }
        viewModelScope.launch {
            preferences.touchscreenLeftStick.collect { enabled ->
                applyGlobalRuntimePreferenceUpdate { it.copy(touchscreenLeftStick = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.touchscreenLeftStickSensitivity.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(touchscreenLeftStickSensitivity = value) }
            }
        }
        viewModelScope.launch {
            preferences.touchHaptics.collect { enabled ->
                applyGlobalRuntimePreferenceUpdate { it.copy(touchHaptics = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.touchHapticsPreset.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(touchHapticsPreset = value) }
            }
        }
        viewModelScope.launch {
            preferences.touchHapticsStrength.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(touchHapticsStrength = value) }
            }
        }
        viewModelScope.launch { preferences.gyroMode.collect { value -> applyGlobalRuntimePreferenceUpdate { it.copy(gyroMode = value) } } }
        viewModelScope.launch { preferences.gyroSensitivity.collect { value -> applyGlobalRuntimePreferenceUpdate { it.copy(gyroSensitivity = value) } } }
        viewModelScope.launch { preferences.gyroSmoothing.collect { value -> applyGlobalRuntimePreferenceUpdate { it.copy(gyroSmoothing = value) } } }
        viewModelScope.launch { preferences.gyroInvertX.collect { value -> applyGlobalRuntimePreferenceUpdate { it.copy(gyroInvertX = value) } } }
        viewModelScope.launch { preferences.gyroInvertY.collect { value -> applyGlobalRuntimePreferenceUpdate { it.copy(gyroInvertY = value) } } }
        viewModelScope.launch {
            preferences.ntscFramerate.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(ntscFramerate = value) }
            }
        }
        viewModelScope.launch {
            preferences.palFramerate.collect { value ->
                applyGlobalRuntimePreferenceUpdate { it.copy(palFramerate = value) }
            }
        }
        viewModelScope.launch {
            preferences.autoSaveEnabled.collect { enabled ->
                applyGlobalInterfacePreferenceUpdate { it.copy(autoSaveEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.autoSaveIntervalMinutes.collect { value ->
                applyGlobalInterfacePreferenceUpdate { it.copy(autoSaveIntervalMinutes = value.coerceIn(1, 999)) }
            }
        }

        viewModelScope.launch {
            while (isActive) {
                delay(1_000.milliseconds)
                pollNativePerformanceMetrics()
            }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(1_000.milliseconds)
                tickActivePlayTimeAndAutoSave()
            }
        }
        syncNativePerformanceOverlayState(_uiState.value)
    }

    private fun tickActivePlayTimeAndAutoSave() {
        val state = _uiState.value
        if (!state.isRunning || state.isStarting || state.isPaused || state.showMenu || isShuttingDown ||
            EmulatorBridge.runtimeFailure.value != null) {
            return
        }

        val nextPlayTimeMs = state.activePlayTimeMs + 1_000L
        _uiState.update { it.copy(activePlayTimeMs = nextPlayTimeMs) }
        playTimeSessionTracker.onActiveTick(nextPlayTimeMs)
        if (shouldTrackCurrentProfilePlayTime) {
            pendingPlayTimeSyncMs += 1_000L
            if (pendingPlayTimeSyncMs >= PLAY_TIME_LOCAL_CACHE_INTERVAL_MS) {
                schedulePlayTimeSync()
            }
        }

        val intervalMs = state.autoSaveIntervalMinutes.coerceIn(1, 999) * 60_000L
        if (!state.autoSaveEnabled ||
            state.isActionInProgress ||
            state.isAutoSaveInProgress ||
            nextPlayTimeMs - lastAutoSavePlayTimeMs < intervalMs
        ) {
            return
        }

        lastAutoSavePlayTimeMs = nextPlayTimeMs
        performAutoSave()
    }

    private fun schedulePlayTimeSync() {
        if (playTimeSyncJob?.isActive == true) return
        playTimeSyncJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    cachePendingPlayTime()
                    flushCachedPlayTimeIfDue(force = false)
                }
            } finally {
                playTimeSyncJob = null
            }
        }
    }

    private suspend fun cachePendingPlayTime() {
        playTimeSyncMutex.withLock {
            if (!shouldTrackCurrentProfilePlayTime) {
                pendingPlayTimeSyncMs = 0L
                shouldCountCurrentProfileSession = false
                return@withLock
            }
            val durationMs = pendingPlayTimeSyncMs
            if (durationMs <= 0L) return@withLock
            val path = currentGamePath
            val title = currentGameTitle
            val serial = currentGameSerial.takeIf { it.isNotBlank() }
            val coverArtPath = currentGameCoverArtPath
            pendingPlayTimeSyncMs = 0L
            val cached = runCatching {
                playTimeSyncCacheRepository.add(
                    PlayerPlayTimeDelta(
                        gamePath = path,
                        title = title,
                        serial = serial,
                        coverArtPath = coverArtPath,
                        durationMs = durationMs,
                        sessionCount = if (shouldCountCurrentProfileSession) 1L else 0L
                    )
                )
            }.isSuccess
            if (cached) {
                shouldCountCurrentProfileSession = false
            } else {
                pendingPlayTimeSyncMs += durationMs
            }
        }
    }

    private suspend fun flushCachedPlayTimeIfDue(force: Boolean) {
        val nowMs = System.currentTimeMillis()
        val lastSyncAtMs = maxOf(lastCloudPlayTimeSyncAtMs, playTimeSyncCacheRepository.getLastCloudSyncAtMs())
        if (!force && nowMs - lastSyncAtMs < PLAY_TIME_CLOUD_SYNC_INTERVAL_MS) {
            return
        }
        if (!playerProfileRepository.hasSignedInUser()) {
            return
        }
        val entries = playTimeSyncCacheRepository.drain()
        if (entries.isEmpty()) return
        val synced = runCatching {
            playerProfileRepository.recordPlayTimeBatch(entries)
        }.isSuccess
        if (synced) {
            lastCloudPlayTimeSyncAtMs = nowMs
            playTimeSyncCacheRepository.setLastCloudSyncAtMs(nowMs)
        } else {
            playTimeSyncCacheRepository.restore(entries)
        }
    }

    private suspend fun syncPendingPlayTime(forceCloud: Boolean = true) {
        cachePendingPlayTime()
        flushCachedPlayTimeIfDue(force = forceCloud)
    }

    private fun syncCachedPlayTimeInBackground(forceCloud: Boolean = true) {
        val app = getApplication<Application>() as EmuCoreAApp
        app.applicationScope.launch {
            val _ = runCatching { syncPendingPlayTime(forceCloud = forceCloud) }
        }
    }

    private fun performAutoSave() {
        viewModelScope.launch(Dispatchers.IO) {
            saveAutoSaveSlot(allowWhileMenu = false, allowPaused = false, showActionProgress = false)
        }
    }

    private suspend fun saveAutoSaveSlot(
        allowWhileMenu: Boolean,
        allowPaused: Boolean,
        showActionProgress: Boolean
    ): Boolean {
        val path = currentGamePath ?: return false
        val previousModified = saveStateLastModified(path, AUTO_SAVE_SLOT)
        _uiState.update {
            it.copy(
                isAutoSaveInProgress = true,
                isActionInProgress = if (showActionProgress) true else it.isActionInProgress,
                actionLabel = if (showActionProgress) "saving" else it.actionLabel
            )
        }
        val scheduled = lifecycleMutex.withLock {
            val state = _uiState.value
            if (isShuttingDown ||
                !state.isRunning ||
                (!allowPaused && state.isPaused) ||
                (!allowWhileMenu && state.showMenu)
            ) {
                false
            } else {
                try {
                    EmulatorBridge.saveState(AUTO_SAVE_SLOT)
                } catch (_: Exception) {
                    false
                }
            }
        }
        val success = scheduled && waitForSaveStateUpdate(path, AUTO_SAVE_SLOT, previousModified)
        AppAnalytics.logSaveStateAction(action = "save", automatic = true, success = success)
        _uiState.update {
            it.copy(
                isAutoSaveInProgress = false,
                isActionInProgress = if (showActionProgress) false else it.isActionInProgress,
                actionLabel = if (showActionProgress) null else it.actionLabel
            )
        }
        refreshSaveStateMetadata()
        return success
    }

    private var companionPerformanceRequested = false

    internal fun setCompanionPerformanceRequested(requested: Boolean) {
        if (companionPerformanceRequested != requested) {
            companionPerformanceRequested = requested
            syncNativePerformanceOverlayState(_uiState.value)
        }
    }

    private fun pollNativePerformanceMetrics() {
        val state = _uiState.value
        if (!state.isRunning || isShuttingDown || state.isPaused || (!state.showFps && !companionPerformanceRequested)) return
        val raw = NativeApp.getPerformanceMetricsSnapshot().orEmpty()
        if (raw.isBlank()) return

        val parts = raw.split('\n', limit = 3)
        if (parts.size < 3) return
        val fps = parts[0].toFloatOrNull() ?: return
        val speedPercent = parts[1].toFloatOrNull() ?: return
        val overlayText = replacePerformanceGpuName(
            replacePerformanceCpuName(parts[2], performanceCpuName),
            performanceGpuName
        )
        val fpsText = "%.1f".format(fps)
        _uiState.update {
            it.copy(
                performanceOverlayText = overlayText,
                fps = fpsText,
                speedPercent = speedPercent,
                speedLevel = emulationSpeedLevel(speedPercent, it.speedLevel)
            )
        }
    }

    fun startEmulation(
        path: String?,
        slotToLoad: Int? = null,
        bootSmokeProbe: Boolean = false,
        autotestMode: Boolean = false,
        rendererOverride: Int? = null
    ) {
        Log.i(
            TAG,
            "startEmulation requested path=$path bootSmoke=$bootSmokeProbe autotest=$autotestMode"
        )
        if (_uiState.value.isStarting) {
            Log.w(TAG, "startEmulation skipped because another start is in progress")
            return
        }
        val normalizedSlotToLoad = slotToLoad?.let { normalizeSaveSlot(it) }
        val hasPendingStateLoad = !bootSmokeProbe && normalizedSlotToLoad != null
        val analyticsLaunchType = AnalyticsDimensions.launchType(
            bootToBios = false,
            bootSmokeProbe = bootSmokeProbe,
            autotestMode = autotestMode
        )
        var analyticsPerformanceProfile = PerformanceProfiles.SAFE
        cancelPendingStart = false
        pausedForBackground = false
        if (pendingPlayTimeSyncMs > 0L) {
            val _ = runCatching {
                kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                    cachePendingPlayTime()
                }
            }
        }
        currentGamePath = path?.takeIf { it.isNotBlank() }
        refreshKeyboardMouseOverride()
        // Read the per-game touch profile synchronously so the very first rendered frame
        // already uses it; otherwise the global layout flashes while the game is starting.
        val launchProfile = if (!bootSmokeProbe && !autotestMode) {
            currentGamePath?.let(perGameSettingsRepository::get)
        } else {
            null
        }
        currentTouchControlsLayoutProfile = launchProfile?.touchControlsLayout
        currentCustomTouchControlsProfile = launchProfile?.customTouchControls
        setInterfaceSettingsProfile(launchProfile?.interfaceSettings)
        currentGameCoverArtPath = null
        lastAutoSavePlayTimeMs = 0L
        pendingPlayTimeSyncMs = 0L
        shouldCountCurrentProfileSession = false
        shouldTrackCurrentProfilePlayTime = false
        playTimeSessionTracker.finish(_uiState.value.activePlayTimeMs)
        _uiState.value = _uiState.value
            .copy(
                activePlayTimeMs = 0L,
                currentSlotLastModified = 0L,
                currentSlotPreviewPath = null,
                autoSaveLastModified = 0L,
                autoSavePreviewPath = null,
                isAutoSaveInProgress = false
            )
            .withTouchControlsProfile(
                layout = currentTouchControlsLayoutProfile,
                customControls = currentCustomTouchControlsProfile
            )
            .let { applyInterfaceSettings(it) }

        viewModelScope.launch(Dispatchers.IO) {
            var attemptPinnedPath: String? = null
            try {
            _uiState.update {
                it.copy(
                    statusMessage = "status_preparing"
                )
            }

            if (_uiState.value.isRunning || EmulatorBridge.hasValidVm()) {
                performShutdown()
                delay(300.milliseconds)
            }

            var finalLaunchPath: String? = null
            lifecycleMutex.withLock {
                if (isShuttingDown || cancelPendingStart) return@launch

                _uiState.update {
                    it.copy(
                        isStarting = true,
                        statusMessage = "status_starting_core"
                    )
                }

                val config = loadLaunchConfig()
                analyticsPerformanceProfile = config.performanceProfile
                currentAnalyticsAudioBackend = config.audioBackend
                val renderer = rendererOverride ?: config.renderer
                Log.i(
                    TAG,
                    "Launch config loaded renderer=$renderer override=${rendererOverride != null}"
                )

                _uiState.update {
                    it.copy(
                        statusMessage = "status_applying_config",
                        // What the core is about to get: the menu shows it, and profile writes keep it.
                        audioVolume = config.audioVolume,
                        audioMuted = config.audioMuted
                    )
                }
                delay(200.milliseconds)

                EmulatorBridge.applyRuntimeConfig(
                    emulatorDataPath = config.emulatorDataPath,
                    renderer = renderer,
                    upscaleMultiplier = config.upscaleMultiplier,
                    gpuDriverType = config.gpuDriverType,
                    customDriverPath = config.customDriverPath,
                    gpuHardwareProfile = config.gpuHardwareProfile,
                    mediatekAngleOpenGl = config.mediatekAngleOpenGl,
                    aspectRatio = config.aspectRatio,
                    audioVolume = config.audioVolume,
                    audioFastForwardVolume = config.audioFastForwardVolume,
                    audioMuted = config.audioMuted,
                    audioBackend = config.audioBackend,
                    audioOutputLatencyMs = config.audioOutputLatencyMs,
                    audioMinimalOutputLatency = config.audioMinimalOutputLatency,
                    frameLimitEnabled = config.frameLimitEnabled,
                    vSyncEnabled = config.vSyncEnabled,
                    targetFps = config.targetFps,
                    ntscFramerate = config.ntscFramerate,
                    palFramerate = config.palFramerate,
                    shaderChainEnabled = config.shaderChainEnabled,
                    shaderChainPreset = config.shaderChainPreset,
                )

                _uiState.update {
                    it.copy(
                        statusMessage = "status_loading_game"
                    )
                }
                delay(200.milliseconds)

                val launchPath = when {
                    path.isNullOrBlank() -> null
                    path.startsWith("content://") && DocumentPathResolver.getDisplayName(getApplication(), path)
                        .substringAfterLast('.', "").equals("elf", ignoreCase = true) ->
                            DocumentPathResolver.prepareElfLaunchPath(getApplication(), path)
                    else -> DocumentPathResolver.prepareGameLaunchPath(getApplication(), path, pinArchive = true)
                }

                if (launchPath.isNullOrBlank()) {
                    AppAnalytics.logEmulationStartFailed(analyticsLaunchType, "path_unavailable")
                    _uiState.update {
                        it.copy(
                            isStarting = false,
                            statusMessage = null,
                            toastMessage = "launch_path_error"
                        )
                    }
                    delay(2500.milliseconds)
                    _uiState.update { it.copy(toastMessage = null) }
                    return@withLock
                }

                finalLaunchPath = launchPath
                if (launchPath.contains("/cache/archive-games/")) {
                    pinnedArchiveLaunchPath = launchPath
                    attemptPinnedPath = launchPath
                }
                Log.i(TAG, "Prepared launch path=$launchPath originalPath=$path")
                // Button remaps follow the game: its own profile, or the global one.
                val _ = runCatching {
                    InputRemapRepository(getApplication())
                        .activateGame(if (autotestMode) null else activePerGameKey())
                }
                if (autotestMode) {
                    val safePath = path.orEmpty()
                    currentGameTitle = File(safePath).nameWithoutExtension.ifBlank { "Autotest ELF" }
                    currentGameSerial = ""
                    currentGameIsPs1 = false
                    _uiState.update { it.copy(isPs1Game = false) }
                    currentGameRegionLabel = ""
                    currentGameCoverArtPath = null
                    currentGameCrc = ""
                    currentGameSource = "autotest_elf"
                    shouldCountCurrentProfileSession = false
                    shouldTrackCurrentProfilePlayTime = false
                    pendingPerGameCoreOptions = emptyMap()
                    setInterfaceSettingsProfile(null)
                    _uiState.update {
                        it.copy(
                            currentGameTitle = currentGameTitle,
                            currentGameSubtitle = currentGameSubtitle(),
                            currentGameCoverPath = currentGameCoverArtPath,
                            gameSettingsProfileActive = false,
                            perGameCoreOptions = emptyMap(),
                            cheatsGameKey = null,
                            availableCheats = emptyList()
                        )
                    }
                } else {
                    val safePath = path.orEmpty()
                    val existingProfile = currentGamePath?.let(perGameSettingsRepository::get)
                    currentTouchControlsLayoutProfile = existingProfile?.touchControlsLayout
                    currentCustomTouchControlsProfile = existingProfile?.customTouchControls
                    setInterfaceSettingsProfile(existingProfile?.interfaceSettings)
                    val archiveMember = com.sbro.emucorea.core.ArchiveGamePath.parse(safePath)
                    val archiveName = archiveMember?.name ?: if (com.sbro.emucorea.core.ArchiveGamePath.isArchiveName(
                            DocumentPathResolver.getDisplayName(getApplication(), safePath))) {
                        val members = com.sbro.emucorea.core.ArchiveGameReader.list(getApplication(), safePath)
                        val index = com.sbro.emucorea.core.ArchiveGamePath.legacyZipMemberIndex(members.map { it.name })
                        (members.getOrNull(index) ?: members.firstOrNull())?.name
                    } else null
                    val metadata = if (archiveName != null) {
                        val fallback = EmulatorBridge.getGameMetadata(archiveName.substringAfterLast('/'), readDiscMetadata = false)
                        val disc = com.sbro.emucorea.core.PspGameMetadataReader.read(getApplication(), launchPath)
                        fallback.copy(title = disc?.title ?: fallback.title, serial = disc?.serial ?: fallback.serial)
                    } else EmulatorBridge.getGameMetadata(safePath)
                    currentGameTitle = EmulatorBridge.cleanGameDisplayTitle(metadata.title, archiveName ?: safePath)
                    currentGameIsPs1 = archiveName == null && gameRepository.isPs1Path(getApplication(), safePath, metadata.serial)
                    _uiState.update { it.copy(isPs1Game = currentGameIsPs1) }
                    currentGameSerial = (if (currentGameIsPs1) gameRepository.ps1SerialForPath(getApplication(), safePath, metadata.serial) else null)
                        ?: metadata.serial?.takeIf { it.isNotBlank() }
                        ?.let(::formatDiscSerial).orEmpty()
                    currentGameRegionLabel = resolveRegionLabel(currentGameSerial, safePath)
                    currentGameCoverArtPath = gameRepository.findCoverForGame(
                        path = safePath,
                        context = getApplication(),
                        serial = currentGameSerial.takeIf { it.isNotBlank() },
                        title = currentGameTitle
                    ) ?: if (archiveName != null) {
                        com.sbro.emucorea.core.PspGameMetadataReader.extractIcon0(getApplication(), launchPath)
                    } else null
                    shouldTrackCurrentProfilePlayTime = !bootSmokeProbe
                    shouldCountCurrentProfileSession = shouldTrackCurrentProfilePlayTime
                    val sessionPath = currentGamePath ?: safePath
                    if (shouldTrackCurrentProfilePlayTime && sessionPath.isNotBlank()) {
                        playTimeSessionTracker.begin(
                            gamePath = sessionPath,
                            serial = currentGameSerial,
                            title = currentGameTitle,
                            coverArtPath = currentGameCoverArtPath
                        )
                    }
                    currentGameCrc = metadata.serialWithCrc.extractCrc().orEmpty()
                    currentGameSource = when {
                        safePath.startsWith("content://") -> "content_uri"
                        launchPath.startsWith("/") -> "file"
                        else -> "unknown"
                    }
                    pendingPerGameCoreOptions = (
                        existingProfile
                            ?: safePath.takeIf { it.isNotBlank() }?.let(perGameSettingsRepository::get)
                        )?.coreOptions.orEmpty()
                        .filterKeys { !PpssppCoreOptions.isManagedKey(it) }
                    refreshCurrentGameCheats(metadata, config.enableCheats)
                    _uiState.update {
                        it.copy(
                            currentGameTitle = currentGameTitle,
                            currentGameSubtitle = currentGameSubtitle(),
                            currentGameCoverPath = currentGameCoverArtPath,
                            gameSettingsProfileActive = existingProfile != null,
                            perGameCoreOptions = pendingPerGameCoreOptions
                        )
                    }
                    syncCurrentGameProfileMetadata()
                    if (!bootSmokeProbe) {
                        DiscordIntegration.setPlaying(
                            title = currentGameTitle,
                            serial = currentGameSerial.takeIf { it.isNotBlank() }
                        )
                    }
                }
                _uiState.update {
                    it.copy(
                        customTouchControls = currentCustomTouchControlsProfile
                            ?: preferences.customTouchControls.first()
                    )
                }
                updateCrashContext(
                    launchState = "starting",
                    launchPath = path
                )

                _uiState.update {
                    it.copy(
                        isRunning = true,
                        isStarting = false,
                        statusMessage = "status_starting_core"
                    )
                }
                refreshSaveStateMetadata()
                if (!autotestMode && !bootSmokeProbe && !path.isNullOrBlank()) {
                    preferences.markGameLaunched(
                        path = path,
                        title = currentGameTitle.ifBlank {
                            DocumentPathResolver.getDisplayName(getApplication(), path).substringBeforeLast('.')
                        },
                        serial = currentGameSerial.takeIf { it.isNotBlank() }
                    )
                }

                val liveRuntime = loadLiveRuntimeSnapshot()
                val overlaySnapshot = preferences.overlayLayoutSnapshot.first()
                globalInterfaceSettings = preferences.readInterfaceSettings()

                val runtimeState = _uiState.value.copy(
                    showFps = liveRuntime.showFps,
                    fpsOverlayMode = liveRuntime.fpsOverlayMode,
                    confirmSaveLoadActions = liveRuntime.confirmSaveLoadActions,
                    backButtonExitsGame = liveRuntime.backButtonExitsGame,
                    renderer = liveRuntime.renderer,
                    upscale = liveRuntime.upscale,
                    aspectRatio = liveRuntime.aspectRatio,
                    localMultiplayerMode = liveRuntime.localMultiplayerMode,
                    performancePreset = liveRuntime.performancePreset,
                    enableCheats = liveRuntime.enableCheats,
                    frameLimitEnabled = liveRuntime.frameLimitEnabled,
                    racingMode = liveRuntime.racingMode,
                    stickyButtons = liveRuntime.stickyButtons,
                    touchscreenRightStick = liveRuntime.touchscreenRightStick,
                    touchscreenRightStickSensitivity = liveRuntime.touchscreenRightStickSensitivity,
                    touchscreenLeftStick = liveRuntime.touchscreenLeftStick,
                    touchscreenLeftStickSensitivity = liveRuntime.touchscreenLeftStickSensitivity,
                    touchHaptics = liveRuntime.touchHaptics,
                    touchHapticsPreset = liveRuntime.touchHapticsPreset,
                    touchHapticsStrength = liveRuntime.touchHapticsStrength,
                    touchControlVisualStyle = liveRuntime.touchControlVisualStyle,
                    touchControlPressEffect = liveRuntime.touchControlPressEffect,
                    gyroMode = liveRuntime.gyroMode,
                    gyroSensitivity = liveRuntime.gyroSensitivity,
                    gyroSmoothing = liveRuntime.gyroSmoothing,
                    gyroInvertX = liveRuntime.gyroInvertX,
                    gyroInvertY = liveRuntime.gyroInvertY,
                    gamepadRightStickUpToR2 = liveRuntime.gamepadRightStickUpToR2,
                    gamepadRightStickDownToL2 = liveRuntime.gamepadRightStickDownToL2,
                    gamepadButtonHaptics = liveRuntime.gamepadButtonHaptics,
                    gamepadStickDeadzone = liveRuntime.gamepadStickDeadzone,
                    gamepadLeftStickSensitivity = liveRuntime.gamepadLeftStickSensitivity,
                    gamepadRightStickSensitivity = liveRuntime.gamepadRightStickSensitivity,
                    gamepadLeftStickNegativeDeadzone = liveRuntime.gamepadLeftStickNegativeDeadzone,
                    gamepadRightStickNegativeDeadzone = liveRuntime.gamepadRightStickNegativeDeadzone,
                    gamepadLeftStickAntiDeadzone = liveRuntime.gamepadLeftStickAntiDeadzone,
                    gamepadRightStickAntiDeadzone = liveRuntime.gamepadRightStickAntiDeadzone,
                    gamepadLeftStickCurve = liveRuntime.gamepadLeftStickCurve,
                    gamepadRightStickCurve = liveRuntime.gamepadRightStickCurve,
                    gamepadBindingsByPad = liveRuntime.gamepadBindingsByPad,
                    autoSaveOnExit = liveRuntime.autoSaveOnExit,
                    autoLoadOnStart = liveRuntime.autoLoadOnStart,
                    targetFps = liveRuntime.targetFps,
                    ntscFramerate = liveRuntime.ntscFramerate,
                    palFramerate = liveRuntime.palFramerate
                )
                val overlayState = runtimeState.withOverlayLayoutSnapshot(overlaySnapshot)
                _uiState.value = applyInterfaceSettings(
                    currentTouchControlsLayoutProfile?.let { overlayState.withTouchControlsLayout(it) } ?: overlayState
                )
                syncNativePerformanceOverlayState(_uiState.value)
                syncGamepadRuntimeSettings(_uiState.value)
                if (_uiState.value.gameSettingsProfileActive) {
                    val state = _uiState.value
                    GamepadManager.applyPerGameOverrides(
                        bindingsByPad = state.gamepadBindingsByPad,
                        deadzone = state.gamepadStickDeadzone,
                        leftSensitivity = state.gamepadLeftStickSensitivity,
                        rightSensitivity = state.gamepadRightStickSensitivity,
                        leftNegativeDeadzone = state.gamepadLeftStickNegativeDeadzone,
                        rightNegativeDeadzone = state.gamepadRightStickNegativeDeadzone,
                        leftAntiDeadzone = state.gamepadLeftStickAntiDeadzone,
                        rightAntiDeadzone = state.gamepadRightStickAntiDeadzone,
                        leftStickCurve = state.gamepadLeftStickCurve,
                        rightStickCurve = state.gamepadRightStickCurve
                    )
                }
                updateCrashContext(
                    launchState = "starting",
                    launchPath = path
                )
            }

            if (hasPendingStateLoad) {
                viewModelScope.launch(Dispatchers.IO) {
                    var vmReadyWaitFrames = 0
                    while (vmReadyWaitFrames < 60 && isActive) {
                        try {
                            if (EmulatorBridge.hasValidVm()) break
                        } catch (_: Exception) { }
                        delay(250.milliseconds)
                        vmReadyWaitFrames++
                    }
                    if (!isActive) return@launch

                    if (!EmulatorBridge.hasValidVm()) {
                        _uiState.update {
                            it.copy(
                                statusMessage = null,
                                toastMessage = "load_failed"
                            )
                        }
                        delay(2500.milliseconds)
                        if (_uiState.value.toastMessage == "load_failed") {
                            _uiState.update { it.copy(toastMessage = null) }
                        }
                        return@launch
                    }

                    delay(500.milliseconds)
                    val loaded = EmulatorBridge.loadState(normalizedSlotToLoad)
                    AppAnalytics.logSaveStateAction(action = "load", automatic = false, success = loaded)
                    _uiState.update {
                        it.copy(
                            isRunning = true,
                            isPaused = false,
                            statusMessage = if (loaded) "status_running" else null,
                            toastMessage = if (loaded) null else "load_failed"
                        )
                    }
                    refreshSaveStateMetadata()
                    delay(2000.milliseconds)
                    if (_uiState.value.statusMessage == "status_running") {
                        _uiState.update { it.copy(statusMessage = null) }
                    }
                    if (_uiState.value.toastMessage == "load_failed") {
                        delay(500.milliseconds)
                        if (_uiState.value.toastMessage == "load_failed") {
                            _uiState.update { it.copy(toastMessage = null) }
                        }
                    }
                }
            }

            val pathToLaunch = finalLaunchPath ?: return@launch

            if (cancelPendingStart) {
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        isStarting = false,
                        statusMessage = null
                    )
                }
                return@launch
            }

            if (!hasPendingStateLoad) {
                viewModelScope.launch(Dispatchers.IO) {
                    var waitFrames = 0
                    while (waitFrames < 60 && isActive) {
                        if (EmulatorBridge.hasValidVm()) {
                            if (tryAutoLoadOnStart()) {
                                break
                            }
                            _uiState.update { it.copy(statusMessage = "status_running") }
                            delay(2000.milliseconds)
                            if (_uiState.value.statusMessage == "status_running") {
                                _uiState.update { it.copy(statusMessage = null) }
                            }
                            break
                        }
                        delay(250.milliseconds)
                        waitFrames++
                    }
                }
            }

            val started = try {
                EmulatorBridge.startEmulation(
                    pathToLaunch,
                    saveStateIdentityPath = currentGamePath,
                    bootSmokeProbe = bootSmokeProbe,
                    coreOptions = pendingPerGameCoreOptions
                )
            } catch (error: Exception) {
                Log.e(TAG, "EmulatorBridge.startEmulation failed", error)
                false
            }
            Log.i(TAG, "EmulatorBridge.startEmulation returned $started path=$pathToLaunch")
            val analyticsState = _uiState.value
            if (started) {
                AppAnalytics.logEmulationStarted(
                    launchType = analyticsLaunchType,
                    renderer = analyticsState.renderer,
                    audioBackend = currentAnalyticsAudioBackend,
                    upscaleMultiplier = analyticsState.upscale,
                    performanceProfile = analyticsPerformanceProfile,
                    saveStateLoad = hasPendingStateLoad
                )
            } else {
                AppAnalytics.logEmulationStartFailed(analyticsLaunchType, "native_start")
            }
            if (started) {
                RetroAchievementsRepository.get(getApplication()).onGameStarted(pathToLaunch)
                syncCheatsForCurrentGame()
                syncPadAnalogModeForLaunch()
            }
            updateCrashContext(
                launchState = if (started) "running" else "launch_failed",
                launchPath = path
            )

            if (!started && !EmulatorBridge.isVmActive()) {
                com.sbro.emucorea.core.ArchiveGameReader.release(pinnedArchiveLaunchPath)
                pinnedArchiveLaunchPath = null
            }
            if (!started &&
                !_uiState.value.isPaused &&
                !cancelPendingStart &&
                !isShuttingDown
            ) {
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        statusMessage = null,
                        toastMessage = "launch_failed"
                    )
                }
                delay(2500.milliseconds)
                _uiState.update { it.copy(toastMessage = null) }
            }
            } finally {
                if (!EmulatorBridge.isVmActive() && attemptPinnedPath != null) {
                    com.sbro.emucorea.core.ArchiveGameReader.release(attemptPinnedPath)
                    if (pinnedArchiveLaunchPath == attemptPinnedPath) pinnedArchiveLaunchPath = null
                }
            }
        }
    }

    /** Turbo toggle from the quick dock: fast-forward stays on until toggled off or the game stops. */
    fun setFastForwardHeld(held: Boolean) {
        NativeApp.setFastForwardLatched(held)
    }

    fun togglePause() {
        val state = _uiState.value
        if (state.showMenu) {
            closeMenu()
            return
        }

        val isPaused = state.isPaused
        pausedForBackground = false
        _uiState.update {
            it.copy(
                isPaused = !isPaused,
                showMenu = if (isPaused) false else it.showMenu
            )
        }
        DiscordIntegration.setPaused(!isPaused)
        updateCrashContext(launchState = if (!isPaused) "paused" else "running")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (isPaused) {
                    EmulatorBridge.resume()
                } else {
                    EmulatorBridge.pause()
                }
            } catch (_: Exception) { }
        }
    }

    fun toggleMenu() {
        val showMenu = !_uiState.value.showMenu
        if (showMenu) {
            pausedForBackground = false
            // The menu state first, so the panel starts in this frame; the rest follows.
            _uiState.update { it.copy(showMenu = true, isPaused = true) }
            UiTrace.menuVisible(true)
            resumeAfterMenuJob?.cancel()
            EmulatorBridge.resetKeyStatus()
            refreshSaveStateMetadata()
            DiscordIntegration.setPaused(true)
            updateCrashContext(launchState = "paused")
            viewModelScope.launch(Dispatchers.IO) {
                // After a resume that a menu closed a moment ago may still be doing.
                lifecycleMutex.withLock {
                    if (_uiState.value.showMenu) {
                        val _ = runCatching { EmulatorBridge.pause() }
                    }
                }
            }
        } else {
            closeMenu()
        }
    }

    fun swapDisc(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val displayName = DocumentPathResolver.getDisplayName(context, uri.toString())
            val readable = runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                    descriptor.statSize != 0L
                } ?: false
            }.getOrDefault(false)

            if (!SetupValidator.isSupportedDiscImageName(displayName) || !readable) {
                _uiState.update { it.copy(toastMessage = "disc_swap_invalid") }
                delay(2500.milliseconds)
                if (_uiState.value.toastMessage == "disc_swap_invalid") {
                    _uiState.update { it.copy(toastMessage = null) }
                }
                return@launch
            }

            val _ = runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            _uiState.update {
                it.copy(
                    isActionInProgress = true,
                    actionLabel = "swapping_disc"
                )
            }
            val success = lifecycleMutex.withLock {
                if (isShuttingDown || !_uiState.value.isRunning) {
                    false
                } else {
                    EmulatorBridge.changeDisc(uri.toString())
                }
            }

            // VMManager restores the old image when opening the selected image fails.
            // Either way the tray cycle must continue, so close the menu and resume.
            val _ = runCatching { EmulatorBridge.resume() }
            pausedForBackground = false
            _uiState.update {
                it.copy(
                    isPaused = false,
                    showMenu = false,
                    isActionInProgress = false,
                    actionLabel = null,
                    toastMessage = if (success) "disc_swap_success" else "disc_swap_failed"
                )
            }
            DiscordIntegration.setPaused(false)
            updateCrashContext(launchState = "running")
            delay(3000.milliseconds)
            val expectedToast = if (success) "disc_swap_success" else "disc_swap_failed"
            if (_uiState.value.toastMessage == expectedToast) {
                _uiState.update { it.copy(toastMessage = null) }
            }
        }
    }

    /** How long the menu's exit animation runs (Settings -> Game menu animation). */
    @Volatile
    private var menuExitMillis = GameMenuMotionSpec().exit.durationMs.toLong()
    private var resumeAfterMenuJob: Job? = null

    private fun closeMenu() {
        pausedForBackground = false
        _uiState.update { it.copy(showMenu = false, isPaused = false) }
        UiTrace.menuVisible(false)
        DiscordIntegration.setPaused(false)
        updateCrashContext(launchState = "running")
        // The core starts again once the menu has slid away: resuming it and writing the profile inside
        // the exit animation made the close stutter. The state is read as it is then, so a menu opened
        // again or a game sent to the background meanwhile stays paused.
        resumeAfterMenuJob?.cancel()
        resumeAfterMenuJob = viewModelScope.launch {
            delay(menuExitMillis.milliseconds)
            withContext(Dispatchers.IO) {
                lifecycleMutex.withLock {
                    val state = _uiState.value
                    if (!state.showMenu && !state.isPaused && !isShuttingDown) {
                        val _ = runCatching { EmulatorBridge.resume() }
                    }
                }
            }
            flushProfileWrites()
        }
    }

    fun toggleControlsVisibility() {
        val newValue = !_uiState.value.controlsVisible
        mutateInterfaceSetting("overlayShow", { it.copy(overlayShow = newValue) }) {
            preferences.setOverlayShow(newValue)
        }
    }

    fun saveCurrentGameSettingsProfile() {
        settingsWork.post { saveRuntimeProfileNow() }
    }

    fun resetCurrentGameSettingsProfile() {
        // After the changes already queued, so none of them can bring the profile back.
        settingsWork.post { resetCurrentGameProfile() }
    }

    /**
     * Applies a core option while a game session is running.
     *
     * Core options edited in-game belong to the running game, so they are stored
     * in that game's profile instead of the global core-option store. A change
     * made while the core is live without an active game profile still persists globally.
     */
    fun setCoreOption(key: String, value: String) {
        val gameKey = activePerGameKey()
        if (gameKey == null) {
            settingsWork.post { withContext(Dispatchers.IO) { NativeApp.setCoreOption(key, value) } }
            return
        }
        if (!PpssppCoreOptions.isManagedKey(key)) {
            pendingPerGameCoreOptions = pendingPerGameCoreOptions + (key to value)
        }
        val published = pendingPerGameCoreOptions
        _uiState.update { it.copy(gameSettingsProfileActive = true, perGameCoreOptions = published) }
        UiTrace.settingsPublished()
        settingsWork.post {
            perGameSettingsRepository.transaction {
                NativeApp.applyCoreOption(key, value)
                if (activePerGameKey() != gameKey) return@transaction
                val existing = perGameSettingsRepository.get(gameKey)
                val coreOptions = existing?.coreOptions.orEmpty() + (key to value)
                perGameSettingsRepository.saveDeferred(
                    existing?.copy(
                        coreOptions = coreOptions,
                        providedKeys = existing.providedKeys?.plus("coreOptions")
                    ) ?: PerGameSettings(
                        gameKey = gameKey,
                        gameTitle = resolvePerGameTitle(_uiState.value),
                        gameSerial = currentGameSerial.takeIf { it.isNotBlank() },
                        coreOptions = coreOptions,
                        providedKeys = setOf("coreOptions")
                    )
                )
            }
        }
    }

    fun setOverlayScale(value: Int) {
        mutateInterfaceSetting("overlayScale", { it.copy(overlayScale = value.coerceIn(50, 150)) }) {
            preferences.setOverlayScale(value)
        }
    }

    fun setOverlayOpacity(value: Int) {
        val normalized = value.coerceIn(
            AppPreferences.OVERLAY_OPACITY_MIN,
            AppPreferences.OVERLAY_OPACITY_MAX
        )
        mutateInterfaceSetting("overlayOpacity", { it.copy(overlayOpacity = normalized) }) {
            preferences.setOverlayOpacity(value)
        }
    }

    fun setHideOverlayOnGamepad(enabled: Boolean) {
        mutateInterfaceSetting("hideOverlayOnGamepad", { it.copy(hideOverlayOnGamepad = enabled) }) {
            preferences.setHideOverlayOnGamepad(enabled)
        }
    }

    fun setFastControlResponse(enabled: Boolean) {
        mutateInterfaceSetting("fastControlResponse", { it.copy(fastControlResponse = enabled) }) {
            preferences.setFastControlResponse(enabled)
        }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        mutateInterfaceSetting("keepScreenOn", { it.copy(keepScreenOn = enabled) }) {
            preferences.setKeepScreenOn(enabled)
        }
    }

    fun setStickScale(value: Int) {
        val scaledValue = value.coerceIn(
            AppPreferences.OVERLAY_CONTROL_SCALE_MIN,
            AppPreferences.OVERLAY_CONTROL_SCALE_MAX
        )
        mutateTouchControlsLayout { current ->
            val updatedLayouts = current.controlLayouts.toMutableMap()
            listOf("left_stick", "right_stick").forEach { id ->
                val existing = updatedLayouts[id]
                if (existing != null) {
                    updatedLayouts[id] = existing.copy(scale = scaledValue)
                }
            }
            current.copy(
                stickScale = scaledValue,
                controlLayouts = updatedLayouts
            )
        }
    }

    fun setLeftStickSensitivity(value: Int) {
        val normalized = value.coerceIn(50, 200)
        mutateInterfaceSetting("leftStickSensitivity", { it.copy(leftStickSensitivity = normalized) }) {
            preferences.setLeftStickSensitivity(normalized)
        }
    }

    fun setRightStickSensitivity(value: Int) {
        val normalized = value.coerceIn(50, 200)
        mutateInterfaceSetting("rightStickSensitivity", { it.copy(rightStickSensitivity = normalized) }) {
            preferences.setRightStickSensitivity(normalized)
        }
    }

    fun setInvertLeftStick(enabled: Boolean) {
        mutateInterfaceSetting("invertLeftStick", { it.copy(invertLeftStick = enabled) }) {
            preferences.setInvertLeftStick(enabled)
        }
    }

    fun setInvertRightStick(enabled: Boolean) {
        mutateInterfaceSetting("invertRightStick", { it.copy(invertRightStick = enabled) }) {
            preferences.setInvertRightStick(enabled)
        }
    }

    fun setInvertLeftStickHorizontal(enabled: Boolean) {
        mutateInterfaceSetting("invertLeftStickHorizontal", { it.copy(invertLeftStickHorizontal = enabled) }) {
            preferences.setInvertLeftStickHorizontal(enabled)
        }
    }

    fun setInvertRightStickHorizontal(enabled: Boolean) {
        mutateInterfaceSetting("invertRightStickHorizontal", { it.copy(invertRightStickHorizontal = enabled) }) {
            preferences.setInvertRightStickHorizontal(enabled)
        }
    }

    fun setGamepadStickDeadzone(value: Int) {
        viewModelScope.launch {
            val normalized = value.coerceIn(0, 35)
            preferences.setGamepadStickDeadzone(normalized)
            _uiState.update { it.copy(gamepadStickDeadzone = normalized) }
        }
    }

    fun setGamepadLeftStickSensitivity(value: Int) {
        viewModelScope.launch {
            val normalized = value.coerceIn(50, 200)
            preferences.setGamepadLeftStickSensitivity(normalized)
            _uiState.update { it.copy(gamepadLeftStickSensitivity = normalized) }
        }
    }

    fun setGamepadRightStickSensitivity(value: Int) {
        viewModelScope.launch {
            val normalized = value.coerceIn(50, 200)
            preferences.setGamepadRightStickSensitivity(normalized)
            _uiState.update { it.copy(gamepadRightStickSensitivity = normalized) }
        }
    }

    fun setGamepadLeftStickNegativeDeadzone(value: Int) {
        val normalized = value.coerceIn(0, AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX)
        syncGamepadStickTuning(
            mutateRuntimeSettings(
                persistGlobal = { preferences.setGamepadLeftStickNegativeDeadzone(normalized) }
            ) { it.copy(gamepadLeftStickNegativeDeadzone = normalized) }
        )
    }

    fun setGamepadRightStickNegativeDeadzone(value: Int) {
        val normalized = value.coerceIn(0, AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX)
        syncGamepadStickTuning(
            mutateRuntimeSettings(
                persistGlobal = { preferences.setGamepadRightStickNegativeDeadzone(normalized) }
            ) { it.copy(gamepadRightStickNegativeDeadzone = normalized) }
        )
    }

    fun setGamepadLeftStickAntiDeadzone(value: Int) {
        val normalized = value.coerceIn(0, AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX)
        syncGamepadStickTuning(
            mutateRuntimeSettings(
                persistGlobal = { preferences.setGamepadLeftStickAntiDeadzone(normalized) }
            ) { it.copy(gamepadLeftStickAntiDeadzone = normalized) }
        )
    }

    fun setGamepadRightStickAntiDeadzone(value: Int) {
        val normalized = value.coerceIn(0, AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX)
        syncGamepadStickTuning(
            mutateRuntimeSettings(
                persistGlobal = { preferences.setGamepadRightStickAntiDeadzone(normalized) }
            ) { it.copy(gamepadRightStickAntiDeadzone = normalized) }
        )
    }

    fun setGamepadLeftStickCurve(value: Int) {
        val normalized = value.coerceIn(AppPreferences.GAMEPAD_STICK_CURVE_MIN, AppPreferences.GAMEPAD_STICK_CURVE_MAX)
        syncGamepadStickTuning(
            mutateRuntimeSettings(
                persistGlobal = { preferences.setGamepadLeftStickCurve(normalized) }
            ) { it.copy(gamepadLeftStickCurve = normalized) }
        )
    }

    fun setGamepadRightStickCurve(value: Int) {
        val normalized = value.coerceIn(AppPreferences.GAMEPAD_STICK_CURVE_MIN, AppPreferences.GAMEPAD_STICK_CURVE_MAX)
        syncGamepadStickTuning(
            mutateRuntimeSettings(
                persistGlobal = { preferences.setGamepadRightStickCurve(normalized) }
            ) { it.copy(gamepadRightStickCurve = normalized) }
        )
    }

    /**
     * Pushes the per-stick tuning (negative/anti deadzone, response curve) of an active
     * per-game profile to the gamepad pipeline. Without a profile the global DataStore
     * collectors in [GamepadManager] already apply the new values.
     */
    private fun syncGamepadStickTuning(state: EmulationUiState) {
        if (!state.gameSettingsProfileActive) return
        GamepadManager.applyPerGameOverrides(
            bindingsByPad = null,
            deadzone = null,
            leftSensitivity = null,
            rightSensitivity = null,
            leftNegativeDeadzone = state.gamepadLeftStickNegativeDeadzone,
            rightNegativeDeadzone = state.gamepadRightStickNegativeDeadzone,
            leftAntiDeadzone = state.gamepadLeftStickAntiDeadzone,
            rightAntiDeadzone = state.gamepadRightStickAntiDeadzone,
            leftStickCurve = state.gamepadLeftStickCurve,
            rightStickCurve = state.gamepadRightStickCurve
        )
    }

    fun setGamepadRightStickUpToR2(enabled: Boolean) {
        syncGamepadRightStickTriggerMapping(
            mutateRuntimeSettings(
                persistGlobal = { preferences.setGamepadRightStickUpToR2(enabled) }
            ) { it.copy(gamepadRightStickUpToR2 = enabled) }
        )
    }

    fun setGamepadRightStickDownToL2(enabled: Boolean) {
        syncGamepadRightStickTriggerMapping(
            mutateRuntimeSettings(
                persistGlobal = { preferences.setGamepadRightStickDownToL2(enabled) }
            ) { it.copy(gamepadRightStickDownToL2 = enabled) }
        )
    }

    fun setTouchscreenRightStick(enabled: Boolean) {
        mutateRuntimeSettings(
            persistGlobal = { preferences.setTouchscreenRightStick(enabled) }
        ) { it.copy(touchscreenRightStick = enabled) }
    }

    fun setTouchscreenRightStickSensitivity(value: Int) {
        val normalized = value.coerceIn(
            AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MIN,
            AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MAX
        )
        mutateRuntimeSettings(
            persistGlobal = { preferences.setTouchscreenRightStickSensitivity(normalized) }
        ) { it.copy(touchscreenRightStickSensitivity = normalized) }
    }

    fun setTouchscreenLeftStick(enabled: Boolean) {
        mutateRuntimeSettings(
            persistGlobal = { preferences.setTouchscreenLeftStick(enabled) }
        ) { it.copy(touchscreenLeftStick = enabled) }
    }

    fun setTouchscreenLeftStickSensitivity(value: Int) {
        val normalized = value.coerceIn(
            AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MIN,
            AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MAX
        )
        mutateRuntimeSettings(
            persistGlobal = { preferences.setTouchscreenLeftStickSensitivity(normalized) }
        ) { it.copy(touchscreenLeftStickSensitivity = normalized) }
    }

    fun setGamepadBindingsByPad(bindingsByPad: Map<Int, Map<String, Int>>) {
        viewModelScope.launch {
            val newState = _uiState.value.copy(gamepadBindingsByPad = bindingsByPad)
            _uiState.value = newState
            GamepadManager.applyPerGameOverrides(
                bindingsByPad = bindingsByPad,
                deadzone = null,
                leftSensitivity = null,
                rightSensitivity = null
            )
        }
    }

    private fun refreshKeyboardMouseOverride() {
        val override = activePerGameKey()
            ?.let(perGameSettingsRepository::get)
            ?.keyboardMouse
        _keyboardMouseOverride.value = override
        KeyboardMouseManager.setPerGameOverride(override)
    }

    fun setKeyboardMouseSettings(settings: KeyboardMouseSettings?) {
        val gameKey = activePerGameKey() ?: return
        settingsWork.post {
            perGameSettingsRepository.transaction {
                if (activePerGameKey() != gameKey) return@transaction
                val base = perGameSettingsRepository.get(gameKey) ?: PerGameSettings(
                    gameKey = gameKey,
                    gameTitle = resolvePerGameTitle(_uiState.value),
                    gameSerial = currentGameSerial.takeIf { it.isNotBlank() }
                )
                perGameSettingsRepository.saveDeferred(base.withKeyboardMouseSettings(settings))
            }
            refreshKeyboardMouseOverride()
        }
    }

    fun toggleLeftInputMode() {
        // Keep the DualShock: switching to the D-pad only stops stick input,
        // it must not demote the port to a digital pad.
        settingsWork.post { withContext(Dispatchers.IO) { NativeApp.setPadAnalogMode(0, true) } }
        mutateTouchControlsLayout { current ->
            val profile = current.toTouchControlsLayoutProfile()
            current.withTouchControlsLayout(profile.toggleStick(current.stickToggleTarget, current.isPs1Game))
        }
    }

    fun setStickToggleTarget(target: Int) {
        val normalized = AppPreferences.normalizeStickToggleTarget(target)
        _uiState.update { it.copy(stickToggleTarget = normalized) }
        viewModelScope.launch {
            preferences.setStickToggleTarget(normalized)
        }
    }

    fun updateTouchControlOffset(controlId: String, offset: Pair<Float, Float>) {
        mutateTouchControlsLayout { current ->
            val updatedLayouts = current.controlLayouts.toMutableMap()
            val defaults = AppPreferences.defaultOverlayControlLayouts(current.stickScale)
            val control = updatedLayouts[controlId] ?: defaults[controlId] ?: OverlayControlLayout()
            updatedLayouts[controlId] = control.copy(offset = offset)
            current.copy(controlLayouts = updatedLayouts)
        }
    }

    fun updateTouchControlOffsets(offsets: Map<String, Pair<Float, Float>>) {
        if (offsets.isEmpty()) return
        mutateTouchControlsLayout { current ->
            val updatedLayouts = current.controlLayouts.toMutableMap()
            val defaults = AppPreferences.defaultOverlayControlLayouts(current.stickScale)
            offsets.forEach { (controlId, offset) ->
                val control = updatedLayouts[controlId] ?: defaults[controlId] ?: OverlayControlLayout()
                updatedLayouts[controlId] = control.copy(offset = offset)
            }
            current.copy(controlLayouts = updatedLayouts)
        }
    }

    fun updateTouchControlScale(controlId: String, scale: Int) {
        mutateTouchControlsLayout { current ->
            val updatedLayouts = current.controlLayouts.toMutableMap()
            val defaults = AppPreferences.defaultOverlayControlLayouts(current.stickScale)
            val control = updatedLayouts[controlId] ?: defaults[controlId] ?: OverlayControlLayout()
            updatedLayouts[controlId] = control.copy(
                scale = scale.coerceIn(
                    AppPreferences.OVERLAY_CONTROL_SCALE_MIN,
                    AppPreferences.OVERLAY_CONTROL_SCALE_MAX
                )
            )
            current.copy(controlLayouts = updatedLayouts)
        }
    }

    fun updateTouchControlWidthScale(controlId: String, widthScale: Int) {
        mutateTouchControlsLayout { current ->
            val updatedLayouts = current.controlLayouts.toMutableMap()
            val defaults = AppPreferences.defaultOverlayControlLayouts(current.stickScale)
            val control = updatedLayouts[controlId] ?: defaults[controlId] ?: OverlayControlLayout()
            updatedLayouts[controlId] = control.copy(widthScale = widthScale.coerceIn(100, 240))
            current.copy(controlLayouts = updatedLayouts)
        }
    }

    fun updateTouchControlOpacity(controlId: String, opacity: Int) {
        mutateTouchControlsLayout { current ->
            val updatedLayouts = current.controlLayouts.toMutableMap()
            val defaults = AppPreferences.defaultOverlayControlLayouts(current.stickScale)
            val control = updatedLayouts[controlId] ?: defaults[controlId] ?: OverlayControlLayout()
            updatedLayouts[controlId] = control.copy(
                opacity = opacity.coerceIn(
                    AppPreferences.OVERLAY_CONTROL_OPACITY_MIN,
                    AppPreferences.OVERLAY_CONTROL_OPACITY_MAX
                )
            )
            current.copy(controlLayouts = updatedLayouts)
        }
    }

    fun setTouchControlVisible(controlId: String, visible: Boolean) {
        mutateTouchControlsLayout { current ->
            val updatedLayouts = current.controlLayouts.toMutableMap()
            val defaults = AppPreferences.defaultOverlayControlLayouts(current.stickScale)
            val control = updatedLayouts[controlId] ?: defaults[controlId] ?: OverlayControlLayout()
            updatedLayouts[controlId] = control.copy(visible = visible)
            current.copy(controlLayouts = updatedLayouts)
        }
    }

    fun setTouchStickSurfaceMode(controlId: String, enabled: Boolean) {
        if (controlId != "left_stick" && controlId != "right_stick") return
        mutateTouchControlsLayout { current ->
            val updatedLayouts = current.controlLayouts.toMutableMap()
            val defaults = AppPreferences.defaultOverlayControlLayouts(current.stickScale)
            val control = updatedLayouts[controlId] ?: defaults[controlId] ?: OverlayControlLayout()
            updatedLayouts[controlId] = control.copy(surfaceOnly = enabled)
            current.copy(controlLayouts = updatedLayouts)
        }
    }

    /** Replaces the whole layout of the current scope (editor undo/redo and saved layouts). */
    fun restoreTouchControlsLayout(layouts: Map<String, OverlayControlLayout>, library: CustomTouchControlLibrary) {
        mutateTouchControlsLayout { it.copy(controlLayouts = layouts) }
        val sanitized = library.sanitized()
        if (sanitized != _uiState.value.customTouchControls) setCustomTouchControls(sanitized)
    }

    fun resetTouchControlsLayout() {
        settingsWork.post { resetTouchControlsLayoutForCurrentScope() }
    }

    fun setCustomTouchControls(library: CustomTouchControlLibrary) {
        val sanitized = library.sanitized()
        val gameKey = activePerGameKey()
        currentCustomTouchControlsProfile = sanitized.takeIf { gameKey != null }
        _uiState.update {
            it.copy(
                customTouchControls = sanitized,
                gameSettingsProfileActive = it.gameSettingsProfileActive || gameKey != null
            )
        }
        if (gameKey == null) {
            postGlobalWrite { preferences.setCustomTouchControls(sanitized) }
            return
        }
        settingsWork.post {
            perGameSettingsRepository.transaction {
                if (activePerGameKey() != gameKey) return@transaction
                perGameSettingsRepository.saveDeferred(
                    perGameSettingsRepository.get(gameKey).withCustomTouchControls(
                        gameKey = gameKey,
                        gameTitle = resolvePerGameTitle(_uiState.value),
                        gameSerial = currentGameSerial.takeIf { it.isNotBlank() },
                        library = sanitized
                    )
                )
            }
        }
    }

    fun toggleFpsVisibility() {
        val newValue = !_uiState.value.showFps
        mutateRuntimeSettings(
            persistGlobal = { preferences.setShowFps(newValue) }
        ) { it.copy(showFps = newValue) }
    }

    fun setFpsOverlayMode(mode: Int) {
        mutateRuntimeSettings(
            persistGlobal = { preferences.setFpsOverlayMode(mode) }
        ) { it.copy(fpsOverlayMode = mode) }
    }

    fun setFpsOverlayCorner(corner: Int) {
        mutateInterfaceSetting("fpsOverlayCorner", { it.copy(fpsOverlayCorner = corner) }) {
            preferences.setFpsOverlayCorner(corner)
        }
    }

    fun setRenderer(renderer: Int) {
        settingsWork.post {
            // Shown only once the core took it: a renderer that failed to start is not selected.
            if (EmulatorBridge.setRenderer(renderer)) {
                mutateRuntimeSettings(
                    persistGlobal = {
                        preferences.setPerformancePreset(PerformancePresets.CUSTOM)
                        preferences.setRenderer(renderer)
                    }
                ) { markPerformancePresetCustom(it).copy(renderer = renderer) }
            }
        }
    }

    fun setUpscale(upscale: Float) {
        val normalizedUpscale = normalizeUpscale(upscale)
        mutateRuntimeSettings(
            persistGlobal = {
                preferences.setPerformancePreset(PerformancePresets.CUSTOM)
                preferences.setUpscaleMultiplier(normalizedUpscale)
            },
            apply = { EmulatorBridge.setUpscaleMultiplier(normalizedUpscale) }
        ) { markPerformancePresetCustom(it).copy(upscale = normalizedUpscale) }
    }

    fun setAspectRatio(value: Int) {
        mutateRuntimeSettings(
            persistGlobal = { preferences.setAspectRatio(value) },
            apply = { EmulatorBridge.setAspectRatio(value) }
        ) { it.copy(aspectRatio = value) }
    }

    fun setLocalMultiplayerMode(value: Int) {
        val normalized = AppPreferences.LOCAL_MULTIPLAYER_OFF
        mutateRuntimeSettings(
            persistGlobal = { preferences.setLocalMultiplayerMode(normalized) },
            apply = { EmulatorBridge.setLocalMultiplayerMode(normalized) }
        ) { it.copy(localMultiplayerMode = normalized) }
    }

    fun setFpsOverlayScale(scale: Int) {
        mutateInterfaceSetting("fpsOverlayScale", { it.copy(fpsOverlayScale = scale) }) {
            preferences.setFpsOverlayScale(scale)
        }
    }

    fun setFpsOverlayMetrics(metrics: Int) {
        mutateInterfaceSetting("fpsOverlayMetrics", { it.copy(fpsOverlayMetrics = metrics) }) {
            preferences.setFpsOverlayMetrics(metrics)
        }
    }

    fun setEnableCheats(enabled: Boolean) {
        mutateRuntimeSettings(
            persistGlobal = { preferences.setEnableCheats(enabled) },
            apply = {
                EmulatorBridge.setSetting("EmuCoreA", "EnableCheats", "bool", enabled.toString())
                withContext(Dispatchers.IO) { syncCheatsForCurrentGame() }
            }
        ) { it.copy(enableCheats = enabled) }
    }

    fun setCheatEnabled(blockId: String, enabled: Boolean) {
        val gameKey = _uiState.value.cheatsGameKey ?: return
        mutateRuntimeSettings(
            persistGlobal = { preferences.setEnableCheats(true) },
            apply = {
                withContext(Dispatchers.IO) {
                    // Only these IDs are written, so toggles made in the cheat manager
                    // (which share the same state file) are preserved.
                    cheatRepository.setBlockEnabled(gameKey, blockId, enabled)
                    syncCheatsForCurrentGame(gameKey)
                }
                EmulatorBridge.setSetting("EmuCoreA", "EnableCheats", "bool", "true")
            }
        ) { state ->
            state.copy(
                availableCheats = state.availableCheats.map { block ->
                    if (block.id == blockId) block.copy(enabled = enabled) else block
                },
                enableCheats = true
            )
        }
    }

    /** Enables or disables every cheat in a group (category) at once. */
    fun setCheatGroupEnabled(blockIds: Collection<String>, enabled: Boolean) {
        if (blockIds.isEmpty()) return
        val gameKey = _uiState.value.cheatsGameKey ?: return
        val idSet = blockIds.toSet()
        mutateRuntimeSettings(
            persistGlobal = { preferences.setEnableCheats(true) },
            apply = {
                withContext(Dispatchers.IO) {
                    // Only these IDs are written, so toggles made in the cheat manager
                    // (which share the same state file) are preserved.
                    cheatRepository.setBlocksEnabled(gameKey, idSet, enabled)
                    syncCheatsForCurrentGame(gameKey)
                }
                EmulatorBridge.setSetting("EmuCoreA", "EnableCheats", "bool", "true")
            }
        ) { state ->
            state.copy(
                availableCheats = state.availableCheats.map { block ->
                    if (block.id in idSet) block.copy(enabled = enabled) else block
                },
                enableCheats = true
            )
        }
    }

    /**
     * Enables or disables every installed cheat for the running game at once.
     * Disabling keeps the global cheat setting untouched; enabling turns it on
     * so the newly checked blocks actually reach the core.
     */
    fun setAllCheatsEnabled(enabled: Boolean) {
        val current = _uiState.value
        val gameKey = current.cheatsGameKey ?: return
        val blockIds = current.availableCheats.map { it.id }
        if (enabled) {
            setCheatGroupEnabled(blockIds, true)
            return
        }
        if (blockIds.isEmpty()) return
        _uiState.update { state ->
            state.copy(availableCheats = state.availableCheats.map { it.copy(enabled = false) })
        }
        settingsWork.post {
            withContext(Dispatchers.IO) {
                cheatRepository.setBlocksEnabled(gameKey = gameKey, blockIds = blockIds, enabled = false)
                syncCheatsForCurrentGame(gameKey)
            }
        }
    }

    /**
     * Re-reads the installed cheats from storage so changes made in the cheat
     * manager (or a freshly installed pack) are reflected in the in-game menu.
     */
    fun refreshAvailableCheats() {
        viewModelScope.launch(Dispatchers.IO) { refreshCheatsState() }
    }

    private suspend fun refreshCheatsState() {
        if (currentGameIsPs1) return
        val path = currentGamePath
        val metadata = path?.takeIf { it.isNotBlank() }?.let { EmulatorBridge.getGameMetadata(it) }
        val serial = currentGameSerial.takeIf { it.isNotBlank() }
            ?: metadata?.serial?.takeIf { it.isNotBlank() }
            .orEmpty()
        val crc = currentGameCrc.takeIf { it.isNotBlank() }
            ?: metadata?.serialWithCrc.extractCrc()
            .orEmpty()
        val keys = linkedSetOf<String>()
        metadata?.let { keys.addAll(cheatLookupKeys(it)) }
        if (serial.isNotBlank() && crc.isNotBlank()) keys.add("${serial}_$crc")
        if (crc.isNotBlank()) keys.add(crc)
        if (serial.isNotBlank()) keys.add(serial)
        val config = cheatRepository.getGameConfig(
            gameKeys = keys.toList(),
            serial = serial,
            crc = crc.takeIf { it.isNotBlank() }
        ) ?: return
        _uiState.update {
            it.copy(
                cheatsGameKey = config.gameKey,
                availableCheats = config.blocks
            )
        }
    }

    /**
     * Loads (or reuses) the online cheat catalog and selects the packs that match
     * the running game. Called when the Cheats tab is opened; [forceRefresh]
     * bypasses a previous result for the same game.
     */
    fun loadCheatPacks(forceRefresh: Boolean = false) {
        if (currentGameIsPs1) return
        val serial = currentGameSerial.trim()
        val crc = currentGameCrc.trim().uppercase(Locale.US)
        val title = currentGameTitle.trim().takeIf { it.isNotEmpty() }
        val identityKey = "$serial|$crc|${title.orEmpty()}"
        val snapshot = _cheatPackBrowser.value
        if (cheatPackCatalogJob?.isActive == true || cheatPackInstallJob?.isActive == true) return
        val alreadyLoaded = snapshot.identityKey == identityKey &&
            (snapshot.phase == CheatPackBrowserPhase.Content || snapshot.phase == CheatPackBrowserPhase.Empty)
        if (!forceRefresh && alreadyLoaded) return
        if (serial.isEmpty() && crc.isEmpty() && title == null) {
            _cheatPackBrowser.value = CheatPackBrowserState(
                phase = CheatPackBrowserPhase.Empty,
                identityKey = identityKey
            )
            return
        }
        _cheatPackBrowser.value = snapshot.beginCatalogLoad(identityKey, serial, crc)
        val gameKey = resolveCheatPackGameKey(serial, crc)
        cheatPackCatalogJob = viewModelScope.launch(Dispatchers.IO) {
            // "Installed" badges must survive a game/app restart, so read the
            // packs recorded on disk instead of relying on session memory.
            val persistedInstalledIds = gameKey
                ?.let { key ->
                    runCatching { cheatRepository.getInstalledCheatPackIds(key) }
                        .getOrDefault(emptySet())
                }
                .orEmpty()
            val remote = runCatching {
                remoteContentCatalogRepository.loadCheatCatalog(forceRefresh)
            }.getOrNull()
            val entries = remote?.entries.orEmpty()
            val selection = if (entries.isEmpty()) {
                null
            } else {
                runCatching {
                    selectInGameCheatPacks(
                        entries = entries,
                        serial = serial,
                        crc = crc,
                        gameTitle = title.orEmpty()
                    )
                }.getOrNull()
            }
            _cheatPackBrowser.update { current ->
                if (current.identityKey != identityKey) {
                    current
                } else {
                    current.applyCatalogSelection(selection).copy(
                        installedPackIds = current.installedPackIds + persistedInstalledIds
                    )
                }
            }
        }
    }

    /**
     * Downloads and installs a catalog pack for the running game. Existing user
     * cheats are merged, enabled blocks are preserved, and only the newly added
     * blocks start disabled, exactly like the cheat manager.
     */
    fun installCheatPack(pack: RemoteCheatPack) {
        if (cheatPackInstallJob?.isActive == true) return
        val serial = currentGameSerial.trim()
        val crc = currentGameCrc.trim().uppercase(Locale.US)
        val gameKey = resolveCheatPackGameKey(serial, crc)
        if (gameKey == null) {
            _cheatPackBrowser.update { it.failPackInstall(pack.id) }
            return
        }
        _cheatPackBrowser.update { it.startPackInstall(pack.id) }
        cheatPackInstallJob = viewModelScope.launch(Dispatchers.IO) {
            val installedBlocks = runCatching {
                val contents = remoteContentCatalogRepository.downloadCheatText(pack)
                cheatRepository.importCheatFile(
                    gameKey = gameKey,
                    contents = contents,
                    enableAllByDefault = false,
                    mergeWithExisting = true,
                    installedPack = InstalledCheatPack(
                        id = pack.id,
                        title = pack.title,
                        crc = pack.crc,
                        blockCount = pack.blockCount
                    )
                )
            }.getOrDefault(0)
            if (installedBlocks <= 0) {
                _cheatPackBrowser.update { it.failPackInstall(pack.id) }
                return@launch
            }
            finishCheatPackInstall(packId = pack.id)
        }
    }

    /**
     * Installs a user-selected PNACH file for the running game. Mirrors the cheat
     * manager: the file replaces the current one for this game and the newly
     * imported blocks start disabled.
     */
    fun importCheatPackText(contents: String, fallbackName: String?) {
        if (cheatPackInstallJob?.isActive == true) return
        val gameKey = resolveCheatPackGameKey(
            serial = currentGameSerial,
            crc = currentGameCrc,
            fallbackName = fallbackName
        ) ?: "cheat_${System.currentTimeMillis()}"
        _cheatPackBrowser.update { it.startImport() }
        cheatPackInstallJob = viewModelScope.launch(Dispatchers.IO) {
            val importedBlocks = if (contents.isBlank()) {
                0
            } else {
                runCatching {
                    cheatRepository.importCheatFile(
                        gameKey = gameKey,
                        contents = contents,
                        enableAllByDefault = false
                    )
                }.getOrDefault(0)
            }
            if (importedBlocks <= 0) {
                _cheatPackBrowser.update { it.failImport() }
                return@launch
            }
            finishCheatPackInstall(packId = null)
        }
    }

    private suspend fun finishCheatPackInstall(packId: String?) {
        _cheatPackBrowser.update { it.finishInstall(packId) }
        runCatching {
            withContext(Dispatchers.Main.immediate) {
                mutateRuntimeSettings(
                    persistGlobal = { preferences.setEnableCheats(true) },
                    apply = { EmulatorBridge.setSetting("EmuCoreA", "EnableCheats", "bool", "true") }
                ) { it.copy(enableCheats = true) }
            }
        }.onFailure { Log.w(TAG, "Could not enable cheats after installing a pack", it) }
        refreshCheatsState()
        withContext(Dispatchers.IO) { syncCheatsForCurrentGame() }
    }

    /**
     * Loads the preset catalog and re-resolves the effective shader selection.
     * Called when the in-game Shaders tab is opened so a shader changed in the
     * game manager (or the app-wide setting) is shown immediately.
     */
    fun refreshShaderBrowser() {
        if (shaderBrowserJob?.isActive == true || shaderPackInstallJob?.isActive == true) return
        val generation = ++shaderBrowserRefreshGeneration
        _shaderBrowser.update { it.copy(loading = true, message = null) }
        shaderBrowserJob = viewModelScope.launch(Dispatchers.IO) {
            val selection = loadShaderSelection()
            val presets = runCatching { retroArchShaderRepository.listPresets() }.getOrDefault(emptyList())
            val installed = runCatching { retroArchShaderRepository.hasInstalledPack() }.getOrDefault(false)
            _shaderBrowser.update { current ->
                if (current.busy || generation != shaderBrowserRefreshGeneration) {
                    // A pack install started while the scan was running; do not
                    // replace its progress with the pre-install catalog.
                    current.copy(loading = false, selection = selection)
                } else {
                    current.copy(
                        loading = false,
                        presets = presets,
                        installed = installed,
                        selection = selection
                    )
                }
            }
        }
    }

    private suspend fun refreshShaderBrowserSelection() {
        val selection = loadShaderSelection()
        _shaderBrowser.update { it.copy(selection = selection) }
    }

    private suspend fun loadShaderSelection(): ShaderChainSelection {
        val settings = preferences.settingsSnapshot.first()
        val profile = activePerGameKey()?.let(perGameSettingsRepository::get)
        return resolveShaderChainSelection(
            globalEnabled = settings.shaderChainEnabled,
            globalPreset = settings.shaderChainPreset,
            profile = profile
        )
    }

    /** Downloads the official RetroArch Slang shader pack from inside the game. */
    fun downloadOfficialShaderPack() {
        if (shaderPackInstallJob?.isActive == true || _shaderBrowser.value.busy) return
        ++shaderBrowserRefreshGeneration
        _shaderBrowser.update {
            it.copy(
                busy = true,
                progress = ShaderPackInstallProgress(ShaderPackInstallStage.DOWNLOADING),
                message = null
            )
        }
        shaderPackInstallJob = viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                retroArchShaderRepository.downloadOfficialPack { progress ->
                    _shaderBrowser.update { it.copy(progress = progress) }
                }
            }
            finishShaderPackInstall(succeeded = result.isSuccess)
        }
    }

    /** Imports a user-provided shader-pack archive while the game is running. */
    fun importShaderPack(uri: Uri) {
        if (shaderPackInstallJob?.isActive == true || _shaderBrowser.value.busy) return
        ++shaderBrowserRefreshGeneration
        _shaderBrowser.update {
            it.copy(
                busy = true,
                progress = ShaderPackInstallProgress(ShaderPackInstallStage.INSTALLING),
                message = null
            )
        }
        shaderPackInstallJob = viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching { retroArchShaderRepository.importArchive(uri) }
            finishShaderPackInstall(succeeded = result.isSuccess)
        }
    }

    private suspend fun finishShaderPackInstall(succeeded: Boolean) {
        val presets = runCatching { retroArchShaderRepository.listPresets() }.getOrDefault(emptyList())
        val installed = runCatching { retroArchShaderRepository.hasInstalledPack() }.getOrDefault(false)
        val selection = loadShaderSelection()
        _shaderBrowser.update {
            it.copy(
                busy = false,
                loading = false,
                progress = null,
                presets = presets,
                installed = installed,
                selection = selection,
                message = if (succeeded) ShaderPackMessage.Installed else ShaderPackMessage.Failed
            )
        }
    }

    /**
     * Selects a preset for the running game. The write always goes to the
     * per-game profile; the app-wide shader preference stays untouched.
     */
    fun selectShaderPreset(path: String) {
        val preset = path.trim()
        applyShaderChainUpdate(
            if (preset.isEmpty()) {
                ShaderChainUpdate.GameDisabled
            } else {
                ShaderChainUpdate.gameEnabled(preset)
            }
        )
    }

    /** Restores inheritance from the app-wide shader setting for this game. */
    fun useGlobalShaderSettings() {
        applyShaderChainUpdate(ShaderChainUpdate.InheritGlobal)
    }

    /**
     * Enables or disables the shader chain for the running game. Disabling
     * writes a game-only override but keeps the game preset so enabling the
     * switch again restores it; the global preference is never edited.
     */
    fun setInGameShadersEnabled(enabled: Boolean) {
        val selection = _shaderBrowser.value.selection
        if (!enabled) {
            applyShaderChainUpdate(
                ShaderChainUpdate(
                    overrideEnabled = false,
                    preset = selection.gamePreset
                )
            )
            return
        }
        val targetPreset = when {
            selection.usesGameProfile && selection.gamePreset.isNotEmpty() -> selection.gamePreset
            selection.globalPreset.isNotEmpty() -> selection.globalPreset
            selection.gamePreset.isNotEmpty() -> selection.gamePreset
            else -> return
        }
        val inheritGlobal = selection.globalEnabled &&
            selection.globalPreset.isNotEmpty() &&
            !(selection.usesGameProfile && selection.gamePreset.isNotEmpty())
        applyShaderChainUpdate(
            if (inheritGlobal) {
                ShaderChainUpdate.InheritGlobal
            } else {
                ShaderChainUpdate.gameEnabled(targetPreset)
            }
        )
    }

    private fun applyShaderChainUpdate(update: ShaderChainUpdate) {
        viewModelScope.launch(Dispatchers.IO) {
            shaderSelectionMutex.withLock {
                runCatching {
                    val gameKey = activePerGameKey()
                    if (gameKey != null) {
                        // Inheriting the global shader does not need a profile:
                        // do not create one just for returning to the default.
                        val hasProfile = perGameSettingsRepository.get(gameKey) != null
                        if (hasProfile || update.overrideEnabled != null) {
                            saveRuntimeProfileNow(shaderChainUpdate = update)
                        }
                    } else {
                        // BIOS-only sessions have no per-game profile. The
                        // app-wide value is the only scope that can persist.
                        when (update.overrideEnabled) {
                            null -> Unit
                            true -> preferences.setShaderChain(true, update.preset)
                            false -> preferences.setShaderChain(false, "")
                        }
                    }
                    // Keep the app-wide "RetroArch shaders" switch in sync with
                    // a game profile that just enabled shaders. The global
                    // preset is intentionally left untouched: enabling it for
                    // other games would change the app-wide selection. When a
                    // global preset is already chosen but switched off, leave
                    // that deliberate choice alone.
                    if (gameKey != null && update.overrideEnabled == true) {
                        val globalSettings = preferences.settingsSnapshot.first()
                        if (!globalSettings.shaderChainEnabled && globalSettings.shaderChainPreset.isBlank()) {
                            preferences.setShaderChain(enabled = true, preset = "")
                        }
                    }
                    val selection = loadShaderSelection()
                    _shaderBrowser.update { it.copy(selection = selection, message = null) }
                    EmulatorBridge.setSetting(
                        "EmuCoreA/GS",
                        "ShaderChainEnabled",
                        "bool",
                        selection.effectiveEnabled.toString()
                    )
                    EmulatorBridge.setSetting(
                        "EmuCoreA/GS",
                        "ShaderChainPreset",
                        "string",
                        selection.effectivePreset
                    )
                }.onFailure { error ->
                    Log.w(TAG, "Could not apply the in-game shader selection", error)
                }
            }
        }
    }

    // region In-game Drivers tab

    /**
     * Re-reads the installed drivers and the effective selection every time the Drivers tab is
     * opened. The catalog is only fetched while it has not loaded successfully yet; [forceCatalog]
     * refetches it on demand.
     */
    fun refreshGpuDriverBrowser(forceCatalog: Boolean = false) {
        if (gpuDriverRefreshJob?.isActive == true) return
        gpuDriverRefreshJob = viewModelScope.launch(Dispatchers.IO) {
            val installed = runCatching {
                GpuDriverManager(getApplication()).listInstalledDrivers().filter { it.isUsable }
            }.getOrDefault(emptyList())
            val selection = loadGpuDriverSelection()
            _gpuDriverBrowser.update { current ->
                val keepScope = current.scopeInitialized &&
                    (current.scope == GpuDriverScope.Global || selection.canUseGameScope)
                current.copy(
                    installed = installed,
                    canUseGameScope = selection.canUseGameScope,
                    scope = when {
                        keepScope -> current.scope
                        selection.canUseGameScope -> GpuDriverScope.Game
                        else -> GpuDriverScope.Global
                    },
                    scopeInitialized = true,
                    globalPath = selection.globalPath,
                    gameOverride = selection.gameOverride,
                    gamePath = selection.gamePath,
                    catalog = rankGpuDriverCatalog(rawGpuDriverCatalog)
                )
            }
            val state = _gpuDriverBrowser.value
            if ((forceCatalog || !state.catalogLoaded) && !state.catalogLoading) {
                loadGpuDriverCatalog()
            }
        }
    }

    private class GpuDriverSelection(
        val canUseGameScope: Boolean,
        val globalPath: String?,
        val gameOverride: Boolean,
        val gamePath: String?
    )

    private suspend fun loadGpuDriverSelection(): GpuDriverSelection {
        val settings = preferences.settingsSnapshot.first()
        val globalPath = settings.customDriverPath?.takeIf { settings.gpuDriverType == 1 && it.isNotBlank() }
        val gameKey = activePerGameKey()
        val profile = gameKey?.let { key ->
            withContext(Dispatchers.IO) { perGameSettingsRepository.get(key) }
        }
        val owns = profile?.ownsGpuDriver() == true
        return GpuDriverSelection(
            canUseGameScope = gameKey != null,
            globalPath = globalPath,
            gameOverride = owns,
            gamePath = if (owns && profile.gpuDriverType == 1) {
                profile.customDriverPath?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        )
    }

    private fun rankGpuDriverCatalog(drivers: List<RemoteGpuDriver>): List<RemoteGpuDriver> {
        if (drivers.isEmpty()) return drivers
        val gpu = DeviceGpuInfoProvider.get(getApplication())
        val vendor = GpuDriverCompatibility.vendorOfGpu(gpu.model)
            .takeIf { it != GpuDriverVendor.UNKNOWN }
            ?: GpuDriverCompatibility.deviceVendor()
        val profile = GpuDriverRecommendations.profileForGpu(GpuDriverCompatibility.currentDevice().socName, gpu.model)
        return drivers
            .filter { GpuDriverCompatibility.isCatalogDriverCompatible(it, vendor, gpu) }
            .sortedByDescending { it.recommendationRank(profile, vendor) }
    }

    private suspend fun loadGpuDriverCatalog() {
        _gpuDriverBrowser.update { it.copy(catalogLoading = true, catalogFailed = false) }
        runCatching { gpuDriverCatalogRepository.loadCatalog() }
            .onSuccess { drivers ->
                rawGpuDriverCatalog = drivers
                _gpuDriverBrowser.update {
                    it.copy(
                        catalogLoading = false,
                        catalogLoaded = true,
                        catalogFailed = false,
                        catalog = rankGpuDriverCatalog(drivers)
                    )
                }
            }
            .onFailure { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                Log.w(TAG, "Could not load the GPU driver catalog", error)
                _gpuDriverBrowser.update { it.copy(catalogLoading = false, catalogFailed = true) }
            }
    }

    internal fun setGpuDriverScope(scope: GpuDriverScope) {
        _gpuDriverBrowser.update { current ->
            if (scope == GpuDriverScope.Game && !current.canUseGameScope) current else current.copy(scope = scope)
        }
    }

    fun clearGpuDriverMessage() {
        _gpuDriverBrowser.update { it.copy(message = null, messageArg = null) }
    }

    private fun postGpuDriverMessage(message: GpuDriverTabMessage, arg: String? = null) {
        _gpuDriverBrowser.update {
            it.copy(message = message, messageArg = arg, messageNonce = it.messageNonce + 1)
        }
    }

    private suspend fun reloadInstalledGpuDrivers() {
        val installed = withContext(Dispatchers.IO) {
            runCatching { GpuDriverManager(getApplication()).listInstalledDrivers().filter { it.isUsable } }
                .getOrDefault(emptyList())
        }
        _gpuDriverBrowser.update { it.copy(installed = installed) }
    }

    /** Downloads a catalog driver and installs it; it becomes selectable but is not applied. */
    fun downloadGpuDriver(driver: RemoteGpuDriver) {
        if (gpuDriverDownloadJobs[driver.id]?.isActive == true) return
        val job = viewModelScope.launch(Dispatchers.IO) {
            val self = coroutineContext[Job]
            _gpuDriverBrowser.update { it.copy(downloads = it.downloads + (driver.id to 0f)) }
            try {
                val installedName = runCatching {
                    val archive = gpuDriverCatalogRepository.downloadDriver(driver) { progress ->
                        // Blocking copy loop: abort promptly when the view model is cleared.
                        self?.ensureActive()
                        _gpuDriverBrowser.update { it.copy(downloads = it.downloads + (driver.id to progress)) }
                    }
                    try {
                        GpuDriverManager(getApplication()).installFromArchive(archive, driver.vendor)
                    } finally {
                        archive.delete()
                    }
                }
                installedName.exceptionOrNull()?.let { if (it is kotlinx.coroutines.CancellationException) throw it }
                reloadInstalledGpuDrivers()
                installedName
                    .onSuccess { postGpuDriverMessage(GpuDriverTabMessage.Installed, it) }
                    .onFailure {
                        Log.w(TAG, "GPU driver install failed", it)
                        postGpuDriverMessage(GpuDriverTabMessage.InstallFailed, it.message)
                    }
            } finally {
                _gpuDriverBrowser.update { it.copy(downloads = it.downloads - driver.id) }
                gpuDriverDownloadJobs.remove(driver.id)
            }
        }
        gpuDriverDownloadJobs[driver.id] = job
    }

    fun importGpuDriver(uri: Uri) {
        if (gpuDriverImportJob?.isActive == true) return
        _gpuDriverBrowser.update { it.copy(importing = true) }
        gpuDriverImportJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = runCatching { GpuDriverManager(getApplication()).installFromArchive(uri) }
                result.exceptionOrNull()?.let { if (it is kotlinx.coroutines.CancellationException) throw it }
                reloadInstalledGpuDrivers()
                result
                    .onSuccess { postGpuDriverMessage(GpuDriverTabMessage.Installed, it) }
                    .onFailure {
                        Log.w(TAG, "GPU driver import failed", it)
                        postGpuDriverMessage(GpuDriverTabMessage.InstallFailed, it.message)
                    }
            } finally {
                _gpuDriverBrowser.update { it.copy(importing = false) }
            }
        }
    }

    /** Picks [path] (null = system driver) for the selected scope and applies it live. */
    fun selectGpuDriver(path: String?) {
        applyGpuDriverChange(path = path, useGlobalForGame = false)
    }

    /** Drops this game's driver override so it inherits the app-wide driver again. */
    fun useGlobalGpuDriverForGame() {
        applyGpuDriverChange(path = null, useGlobalForGame = true)
    }

    private fun applyGpuDriverChange(path: String?, useGlobalForGame: Boolean) {
        if (!gpuDriverApplying.compareAndSet(false, true)) return
        _gpuDriverBrowser.update {
            it.copy(applying = true, applyingTarget = GpuDriverTarget(if (useGlobalForGame) it.globalPath else path))
        }
        viewModelScope.launch(Dispatchers.IO) {
            var message: GpuDriverTabMessage? = null
            var messageArg: String? = null
            try {
                val before = _gpuDriverBrowser.value
                val gameKey = activePerGameKey()
                val previousEffective = before.effectivePath
                var gameOverride = before.gameOverride
                var gamePath = before.gamePath
                var globalPath = before.globalPath
                if (before.activeScope == GpuDriverScope.Game && gameKey != null) {
                    if (useGlobalForGame) {
                        if (gameOverride) {
                            saveRuntimeProfileNow(gpuDriverUpdate = GpuDriverProfileUpdate.UseGlobal)
                        }
                        gameOverride = false
                        gamePath = null
                    } else {
                        saveRuntimeProfileNow(gpuDriverUpdate = GpuDriverProfileUpdate.Override(path))
                        gameOverride = true
                        gamePath = path
                    }
                } else {
                    if (useGlobalForGame) return@launch
                    preferences.setCustomDriverPath(path)
                    preferences.setGpuDriverType(if (path == null) 0 else 1)
                    globalPath = path
                }
                val newEffective = if (gameOverride && gameKey != null) gamePath else globalPath
                val retryingFailedDriver = newEffective != null && newEffective in before.failedPaths
                var failedPaths = before.failedPaths
                if (newEffective == previousEffective && !retryingFailedDriver) {
                    // The running game already uses this driver: nothing to reload.
                    if (before.activeScope == GpuDriverScope.Global && before.gameOverride) {
                        message = GpuDriverTabMessage.SavedGlobalGameKeeps
                    }
                } else {
                    val status = EmulatorBridge.reloadGpuDriver(newEffective)
                    message = gpuDriverMessageForReloadStatus(status)
                    if (newEffective != null) {
                        failedPaths = when (message) {
                            GpuDriverTabMessage.FellBackToSystem -> failedPaths + newEffective
                            GpuDriverTabMessage.Applied -> failedPaths - newEffective
                            else -> failedPaths
                        }
                    }
                }
                _gpuDriverBrowser.update {
                    it.copy(
                        gameOverride = gameOverride,
                        gamePath = gamePath,
                        globalPath = globalPath,
                        failedPaths = failedPaths
                    )
                }
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                Log.w(TAG, "Could not apply the in-game GPU driver", error)
                message = GpuDriverTabMessage.ApplyFailed
                messageArg = null
            } finally {
                gpuDriverApplying.set(false)
                _gpuDriverBrowser.update { it.copy(applying = false, applyingTarget = null) }
                message?.let { postGpuDriverMessage(it, messageArg) }
            }
        }
    }

    // endregion

    fun toggleFrameLimit() {
        setFrameLimitEnabled(!_uiState.value.frameLimitEnabled)
    }

    fun setFrameLimitEnabled(enabled: Boolean) {
        mutateRuntimeSettings(
            persistGlobal = { preferences.setFrameLimitEnabled(enabled) },
            apply = { EmulatorBridge.setFrameLimitEnabled(enabled) }
        ) { it.copy(frameLimitEnabled = enabled) }
    }

    fun setTargetFps(value: Int) {
        val clamped = if (value <= 0) 0 else value.coerceIn(20, 120)
        mutateRuntimeSettings(
            persistGlobal = { preferences.setTargetFps(clamped) },
            apply = { EmulatorBridge.setTargetFps(clamped, it.ntscFramerate, it.palFramerate) }
        ) { it.copy(targetFps = clamped) }
    }

    fun setAudioVolume(value: Int) {
        val clamped = value.coerceIn(AudioDefaults.VOLUME_MIN, AudioDefaults.VOLUME_MAX)
        mutateRuntimeSettings(
            persistGlobal = { preferences.setAudioVolume(clamped) },
            apply = { EmulatorBridge.setSetting("EmuCoreA/Audio", "Volume", "int", clamped.toString()) }
        ) { it.copy(audioVolume = clamped) }
    }

    fun setAudioMuted(muted: Boolean) {
        mutateRuntimeSettings(
            persistGlobal = { preferences.setAudioMuted(muted) },
            apply = { EmulatorBridge.setSetting("EmuCoreA/Audio", "Mute", "bool", muted.toString()) }
        ) { it.copy(audioMuted = muted) }
    }

    private fun markPerformancePresetCustom(state: EmulationUiState): EmulationUiState {
        return if (state.performancePreset == PerformancePresets.CUSTOM) {
            state
        } else {
            state.copy(performancePreset = PerformancePresets.CUSTOM)
        }
    }

    private fun applyOverlayLayoutSnapshot(snapshot: OverlayLayoutSnapshot) {
        if (pendingGlobalSettingWrites > 0) return
        globalInterfaceSettings = globalInterfaceSettings.withOverlayLayoutSnapshot(snapshot).sanitized()
        _uiState.update { current ->
            val overlayState = current.withOverlayLayoutSnapshot(snapshot)
            applyInterfaceSettings(
                currentTouchControlsLayoutProfile?.let { overlayState.withTouchControlsLayout(it) } ?: overlayState
            )
        }
    }

    private fun EmulationUiState.withOverlayLayoutSnapshot(snapshot: OverlayLayoutSnapshot): EmulationUiState {
        return copy(
            overlayScale = snapshot.overlayScale,
            overlayOpacity = snapshot.overlayOpacity,
            hideOverlayOnGamepad = snapshot.hideOverlayOnGamepad,
            fastControlResponse = snapshot.fastControlResponse,
            dpadOffset = snapshot.dpadOffset,
            lstickOffset = snapshot.lstickOffset,
            rstickOffset = snapshot.rstickOffset,
            actionOffset = snapshot.actionOffset,
            lbtnOffset = snapshot.lbtnOffset,
            rbtnOffset = snapshot.rbtnOffset,
            centerOffset = snapshot.centerOffset,
            stickScale = snapshot.stickScale,
            leftStickSensitivity = snapshot.leftStickSensitivity,
            rightStickSensitivity = snapshot.rightStickSensitivity,
            invertLeftStick = snapshot.invertLeftStick,
            invertRightStick = snapshot.invertRightStick,
            invertLeftStickHorizontal = snapshot.invertLeftStickHorizontal,
            invertRightStickHorizontal = snapshot.invertRightStickHorizontal,
            stickSurfaceMode = snapshot.stickSurfaceMode,
            controlLayouts = snapshot.controlLayouts
        )
    }

    private fun EmulationUiState.toTouchControlsLayoutProfile(): TouchControlsLayoutProfile {
        return TouchControlsLayoutProfile(
            dpadOffset = dpadOffset,
            lstickOffset = lstickOffset,
            rstickOffset = rstickOffset,
            actionOffset = actionOffset,
            lbtnOffset = lbtnOffset,
            rbtnOffset = rbtnOffset,
            centerOffset = centerOffset,
            stickScale = stickScale,
            controlLayouts = controlLayouts
        )
    }

    private fun currentGameSubtitle(): String = buildList {
        currentGameSerial.takeIf { it.isNotBlank() }?.let(::add)
        currentGameRegionLabel.takeIf { it.isNotBlank() }?.let(::add)
        currentGameCrc.takeIf { it.isNotBlank() }?.let(::add)
    }.joinToString("  /  ")

    private fun formatDiscSerial(serial: String): String {
        val compact = serial.uppercase().replace(Regex("[^A-Z0-9]"), "")
        return if (compact.length >= 8) "${compact.take(4)}-${compact.substring(4)}" else serial
    }

    private fun resolveRegionLabel(serial: String, path: String): String {
        return serialRegionLabel(serial) ?: filenameRegionLabel(path).orEmpty()
    }

    private fun serialRegionLabel(serial: String): String? {
        val prefix = serial.uppercase().replace(Regex("[^A-Z0-9]"), "").take(4)
        if (prefix.length < 4) return null
        return when (prefix) {
            "UCUS", "ULUS", "NPUH", "UCJS", "ULJS", "ULJM", "NPJH",
            "UCAS", "ULAS", "NPUG" -> "NTSC"
            "UCES", "ULES", "NPEH", "NPEG" -> "PAL"
            else -> null
        }
    }

    private fun filenameRegionLabel(path: String?): String? {
        if (path.isNullOrBlank()) return null
        val name = if (path.startsWith("content://")) {
            DocumentPathResolver.getDisplayName(getApplication(), path)
        } else {
            File(path).name
        }
        val lower = name.lowercase()
        return when {
            "usa" in lower || "(u)" in lower || "ntsc-u" in lower || "us " in lower -> "NTSC"
            "japan" in lower || "jpn" in lower || "(j)" in lower || "ntsc-j" in lower -> "NTSC"
            "europe" in lower || "eur" in lower || "(e)" in lower || "pal" in lower -> "PAL"
            else -> null
        }
    }

    private fun activePerGameKey(): String? = currentGamePath?.takeIf { it.isNotBlank() }

    private fun resolvePerGameTitle(state: EmulationUiState): String {
        return state.currentGameTitle
            .takeIf { it.isNotBlank() }
            ?: currentGameTitle.takeIf { it.isNotBlank() }
            ?: activePerGameKey()?.let { DocumentPathResolver.getDisplayName(getApplication(), it).substringBeforeLast('.') }
            ?: "Unknown Game"
    }

    /**
     * One change of the on-screen layout: on screen at once, saved behind (the running game's
     * profile, or the app-wide layout without a game). Main thread only.
     */
    private fun mutateTouchControlsLayout(transform: (EmulationUiState) -> EmulationUiState) {
        val gameKey = activePerGameKey()
        val published = _uiState.updateAndGet { current ->
            val next = transform(current)
            if (gameKey != null) next.copy(gameSettingsProfileActive = true) else next
        }
        val layout = published.toTouchControlsLayoutProfile()
        UiTrace.settingsPublished()
        if (gameKey == null) {
            currentTouchControlsLayoutProfile = null
            postGlobalWrite { preferences.saveTouchControlsLayout(layout) }
            return
        }
        currentTouchControlsLayoutProfile = layout
        settingsWork.post {
            perGameSettingsRepository.transaction {
                if (activePerGameKey() != gameKey) return@transaction
                perGameSettingsRepository.saveDeferred(
                    perGameSettingsRepository.get(gameKey).withTouchControlsLayout(
                        gameKey = gameKey,
                        gameTitle = resolvePerGameTitle(_uiState.value),
                        gameSerial = currentGameSerial.takeIf { it.isNotBlank() },
                        layout = layout
                    )
                )
            }
        }
    }

    private suspend fun resetTouchControlsLayoutForCurrentScope() {
        val gameKey = activePerGameKey()
        if (gameKey == null) {
            currentTouchControlsLayoutProfile = null
            currentCustomTouchControlsProfile = null
            preferences.resetControlsLayout()
            val snapshot = preferences.overlayLayoutSnapshot.first()
            val customControls = preferences.customTouchControls.first()
            _uiState.update {
                applyInterfaceSettings(
                    it.withOverlayLayoutSnapshot(snapshot).copy(customTouchControls = customControls)
                )
            }
            return
        }

        // Reset to the built-in defaults for this game; dropping the override would
        // silently inherit the customized global layout.
        val resetLayout = TouchControlsLayoutProfile()
        val existing = perGameSettingsRepository.transaction {
            perGameSettingsRepository.get(gameKey).also { profile ->
                perGameSettingsRepository.saveDeferred(
                    profile.withTouchControlsLayout(
                        gameKey = gameKey,
                        gameTitle = resolvePerGameTitle(_uiState.value),
                        gameSerial = currentGameSerial.takeIf { it.isNotBlank() },
                        layout = resetLayout
                    )
                )
            }
        }

        currentTouchControlsLayoutProfile = resetLayout
        currentCustomTouchControlsProfile = existing?.customTouchControls
        val snapshot = preferences.overlayLayoutSnapshot.first()
        val customControls = existing?.customTouchControls ?: preferences.customTouchControls.first()
        _uiState.update {
            applyInterfaceSettings(
                it.withOverlayLayoutSnapshot(snapshot)
                    .withTouchControlsLayout(resetLayout)
                    .copy(customTouchControls = customControls, gameSettingsProfileActive = true)
            )
        }
    }

    /** The running game's profile as [updatedState] and the stored profile make it. */
    private suspend fun buildRuntimeProfile(
        gameKey: String,
        updatedState: EmulationUiState,
        existingProfile: PerGameSettings?,
        shaderChainUpdate: ShaderChainUpdate? = null,
        gpuDriverUpdate: GpuDriverProfileUpdate? = null
    ): PerGameSettings {
        val touchControlsLayout = existingProfile?.touchControlsLayout ?: currentTouchControlsLayoutProfile
        val customTouchControls = existingProfile?.customTouchControls
            ?: currentCustomTouchControlsProfile
        val runtimeProfile = updatedState.toPerGameSettings(
            gameKey = gameKey,
            gameTitle = resolvePerGameTitle(updatedState),
            gameSerial = currentGameSerial.takeIf { it.isNotBlank() }
        )
        val visualStyleOverride = existingProfile?.touchControlVisualStyle
            ?: runtimeProfile.touchControlVisualStyle
        val pressEffectOverride = existingProfile?.touchControlPressEffect
            ?: runtimeProfile.touchControlPressEffect
        val driverOverrideKeys = when {
            existingProfile == null -> emptySet()
            existingProfile.providedKeys == null -> PER_GAME_GPU_DRIVER_KEYS
            else -> existingProfile.providedKeys.intersect(PER_GAME_GPU_DRIVER_KEYS)
        }
        val visualOverrideKeys = buildSet {
            if (visualStyleOverride != null) add("touchControlVisualStyle")
            if (pressEffectOverride != null) add("touchControlPressEffect")
        }
        val audioOverrideKeys = existingProfile?.let { profile ->
            if (profile.providedKeys == null) {
                PER_GAME_AUDIO_KEYS
            } else {
                profile.providedKeys.intersect(PER_GAME_AUDIO_KEYS)
            }
        }.orEmpty()
        val providedKeys = when {
            runtimeProfile.providedKeys == null -> null
            else -> buildSet<String> {
                addAll(runtimeProfile.providedKeys)
                addAll(visualOverrideKeys)
                addAll(driverOverrideKeys)
                addAll(audioOverrideKeys)
                if (touchControlsLayout != null) add(PER_GAME_TOUCH_CONTROLS_LAYOUT_KEY)
                if (customTouchControls != null) add(PER_GAME_CUSTOM_TOUCH_CONTROLS_KEY)
                if ((existingProfile?.keyboardMouse ?: runtimeProfile.keyboardMouse) != null) {
                    add("keyboardMouse")
                }
                if (existingProfile?.interfaceSettings != null) add("interfaceSettings")
            }
        }
        // Shader fields are absent from EmulationUiState, so an unrelated
        // in-game change preserves the stored selection. A shader action
        // passes its new override explicitly and claims the matching keys.
        val resolvedShaderOverrideEnabled = if (shaderChainUpdate != null) {
            shaderChainUpdate.overrideEnabled
        } else {
            existingProfile?.shaderChainOverrideEnabled
        }
        val resolvedShaderPreset = if (shaderChainUpdate != null) {
            shaderChainUpdate.preset
        } else {
            existingProfile?.shaderChainPreset.orEmpty()
        }
        val finalProvidedKeys = if (shaderChainUpdate != null && providedKeys != null) {
            val shaderKeys = setOf("shaderChainOverrideEnabled", "shaderChainPreset")
            val base = providedKeys - shaderKeys
            if (shaderChainUpdate.overrideEnabled != null) base + shaderKeys else base
        } else {
            providedKeys
        }
        return runtimeProfile.copy(
            keyboardMouse = existingProfile?.keyboardMouse ?: runtimeProfile.keyboardMouse,
            touchControlsLayout = touchControlsLayout,
            customTouchControls = customTouchControls,
            touchControlVisualStyle = visualStyleOverride,
            touchControlPressEffect = pressEffectOverride,
            coreOptions = existingProfile?.coreOptions ?: runtimeProfile.coreOptions,
            interfaceSettings = existingProfile?.interfaceSettings,
            gpuDriverType = existingProfile?.gpuDriverType ?: runtimeProfile.gpuDriverType,
            customDriverPath = existingProfile?.customDriverPath ?: runtimeProfile.customDriverPath,
            mediatekAngleOpenGl = existingProfile?.mediatekAngleOpenGl ?: runtimeProfile.mediatekAngleOpenGl,
            shaderChainOverrideEnabled = resolvedShaderOverrideEnabled,
            shaderChainPreset = resolvedShaderPreset,
            audioOutputLatencyMs = if ("audioOutputLatencyMs" in audioOverrideKeys) {
                existingProfile?.audioOutputLatencyMs ?: runtimeProfile.audioOutputLatencyMs
            } else {
                runtimeProfile.audioOutputLatencyMs
            },
            audioMinimalOutputLatency = if ("audioMinimalOutputLatency" in audioOverrideKeys) {
                existingProfile?.audioMinimalOutputLatency ?: runtimeProfile.audioMinimalOutputLatency
            } else {
                runtimeProfile.audioMinimalOutputLatency
            },
            providedKeys = finalProvidedKeys
        ).withGpuDriverUpdate(gpuDriverUpdate)
    }

    /**
     * Saves the running game's profile at once (not write-behind), built from the newest state.
     * For the paths that must know the write succeeded (shader chain, GPU driver) and the
     * explicit "save profile". Without a game there is nothing to save.
     */
    private suspend fun saveRuntimeProfileNow(
        shaderChainUpdate: ShaderChainUpdate? = null,
        gpuDriverUpdate: GpuDriverProfileUpdate? = null
    ) {
        val gameKey = activePerGameKey() ?: return
        perGameSettingsRepository.transaction {
            perGameSettingsRepository.save(
                buildRuntimeProfile(
                    gameKey = gameKey,
                    updatedState = _uiState.value,
                    existingProfile = perGameSettingsRepository.get(gameKey),
                    shaderChainUpdate = shaderChainUpdate,
                    gpuDriverUpdate = gpuDriverUpdate
                )
            )
        }
        _uiState.update { it.copy(gameSettingsProfileActive = true) }
    }

    private suspend fun syncCurrentGameProfileMetadata() {
        val gameKey = activePerGameKey() ?: return
        perGameSettingsRepository.transaction {
            val profile = perGameSettingsRepository.get(gameKey) ?: return@transaction
            val resolvedTitle = resolvePerGameTitle(_uiState.value)
            val serial = currentGameSerial.takeIf { it.isNotBlank() }
            if (profile.gameTitle != resolvedTitle || profile.gameSerial != serial) {
                perGameSettingsRepository.save(
                    profile.copy(
                        gameTitle = resolvedTitle,
                        gameSerial = serial
                    )
                )
            }
        }
    }

    private suspend fun resetCurrentGameProfile() {
        val gameKey = activePerGameKey() ?: return
        perGameSettingsRepository.transaction { perGameSettingsRepository.delete(gameKey) }
        currentTouchControlsLayoutProfile = null
        currentCustomTouchControlsProfile = null
        setInterfaceSettingsProfile(null)
        publishInterfaceSettings()
        GamepadManager.clearPerGameOverrides()
        refreshKeyboardMouseOverride()
        // Restore the global/core-default value of any option that was overridden
        // only by this game, so the live core matches the reset profile.
        pendingPerGameCoreOptions.keys.forEach { key ->
            NativeApp.getCoreOption(key)?.let { baseValue -> NativeApp.applyCoreOption(key, baseValue) }
        }
        pendingPerGameCoreOptions = emptyMap()
        _uiState.update {
            it.copy(
                gameSettingsProfileActive = false,
                perGameCoreOptions = emptyMap(),
                gamepadBindingsByPad = emptyMap()
            )
        }
        val settings = preferences.settingsSnapshot.first()
        globalInterfaceSettings = preferences.readInterfaceSettings()
        val overlaySnapshot = preferences.overlayLayoutSnapshot.first()
        _uiState.update {
            it.withOverlayLayoutSnapshot(overlaySnapshot).withInterfaceSettings(globalInterfaceSettings).copy(
                touchControlVisualStyle = settings.touchControlVisualStyle,
                touchControlPressEffect = settings.touchControlPressEffect,
                customTouchControls = settings.customTouchControls,
                gameSettingsProfileActive = false,
                perGameCoreOptions = emptyMap(),
                gamepadStickDeadzone = settings.gamepadStickDeadzone,
                gamepadLeftStickSensitivity = settings.gamepadLeftStickSensitivity,
                gamepadRightStickSensitivity = settings.gamepadRightStickSensitivity,
                gamepadLeftStickNegativeDeadzone = settings.gamepadLeftStickNegativeDeadzone,
                gamepadRightStickNegativeDeadzone = settings.gamepadRightStickNegativeDeadzone,
                gamepadLeftStickAntiDeadzone = settings.gamepadLeftStickAntiDeadzone,
                gamepadRightStickAntiDeadzone = settings.gamepadRightStickAntiDeadzone,
                gamepadLeftStickCurve = settings.gamepadLeftStickCurve,
                gamepadRightStickCurve = settings.gamepadRightStickCurve,
                audioVolume = settings.audioVolume,
                audioMuted = settings.audioMuted
            )
        }
        EmulatorBridge.setSetting("EmuCoreA/Audio", "Volume", "int", settings.audioVolume.toString())
        EmulatorBridge.setSetting("EmuCoreA/Audio", "Mute", "bool", settings.audioMuted.toString())
        withContext(Dispatchers.IO) {
            refreshShaderBrowserSelection()
            // Profile reset removes the game shader override, so the live
            // core must immediately fall back to the app-wide selection.
            val shaderSelection = _shaderBrowser.value.selection
            EmulatorBridge.setSetting(
                "EmuCoreA/GS",
                "ShaderChainEnabled",
                "bool",
                shaderSelection.effectiveEnabled.toString()
            )
            EmulatorBridge.setSetting(
                "EmuCoreA/GS",
                "ShaderChainPreset",
                "string",
                shaderSelection.effectivePreset
            )
        }
    }

    private suspend fun loadLaunchConfig(): EmulationLaunchConfig {
        val profile = activePerGameKey()?.let(perGameSettingsRepository::get)
        // PPSSPP uses a directory-backed Memory Stick; no memory-card slots are
        // created or forwarded when launching a PSP title.
        val settings = preferences.settingsSnapshot.first()
        val savedGpuDriverType = settings.gpuDriverType
        val savedCustomDriverPath = settings.customDriverPath
        // Custom driver support is gone with the CPU-rasterizer-only core; a
        // legacy custom path is only honored when the file still exists.
        val resolvedCustomDriverPath = savedCustomDriverPath
            ?.takeIf { savedGpuDriverType == 1 && File(it).isFile }
        val resolvedGpuDriverType = if (savedGpuDriverType == 1 && !resolvedCustomDriverPath.isNullOrBlank()) 1 else 0
        if (savedGpuDriverType == 1 && resolvedGpuDriverType == 1 && resolvedCustomDriverPath != savedCustomDriverPath) {
            preferences.setCustomDriverPath(resolvedCustomDriverPath)
        }
        val mergedConfig = EmulationLaunchConfig(
            performanceProfile = settings.performanceProfile,
            emulatorDataPath = settings.emulatorDataPath,
            renderer = settings.renderer,
            upscaleMultiplier = settings.upscaleMultiplier,
            gpuDriverType = resolvedGpuDriverType,
            customDriverPath = resolvedCustomDriverPath,
            gpuHardwareProfile = settings.gpuHardwareProfile,
            mediatekAngleOpenGl = settings.mediatekAngleOpenGl,
            aspectRatio = settings.aspectRatio,
            localMultiplayerMode = settings.localMultiplayerMode,
            audioVolume = settings.audioVolume,
            audioFastForwardVolume = settings.audioFastForwardVolume,
            audioMuted = settings.audioMuted,
            audioBackend = settings.audioBackend,
            audioOutputLatencyMs = settings.audioOutputLatencyMs,
            audioMinimalOutputLatency = settings.audioMinimalOutputLatency,
            enableCheats = settings.enableCheats,
            frameLimitEnabled = settings.frameLimitEnabled,
            vSyncEnabled = settings.vSyncEnabled,
            targetFps = settings.targetFps,
            ntscFramerate = settings.ntscFramerate,
            palFramerate = settings.palFramerate,
            shaderChainEnabled = settings.shaderChainEnabled,
            shaderChainPreset = settings.shaderChainPreset
        ).applyProfile(profile)
        val mergedDriverPath = mergedConfig.customDriverPath?.takeIf { File(it).isFile }
        return mergedConfig.copy(
            gpuDriverType = if (mergedConfig.gpuDriverType == 1 && !mergedDriverPath.isNullOrBlank()) 1 else 0,
            customDriverPath = mergedDriverPath
        )
    }

    private suspend fun loadLiveRuntimeSnapshot(): LiveRuntimeSnapshot {
        val profile = activePerGameKey()?.let(perGameSettingsRepository::get)
        val settings = preferences.settingsSnapshot.first()
        return LiveRuntimeSnapshot(
            showFps = settings.showFps,
            fpsOverlayMode = settings.fpsOverlayMode,
            confirmSaveLoadActions = settings.confirmSaveLoadActions,
            backButtonExitsGame = settings.backButtonExitsGame,
            renderer = settings.renderer,
            upscale = settings.upscaleMultiplier,
            aspectRatio = settings.aspectRatio,
            localMultiplayerMode = settings.localMultiplayerMode,
            performancePreset = settings.performancePreset,
            enableCheats = settings.enableCheats,
            frameLimitEnabled = settings.frameLimitEnabled,
            racingMode = settings.racingMode,
            stickyButtons = settings.stickyButtons,
            touchscreenRightStick = settings.touchscreenRightStick,
            touchscreenRightStickSensitivity = settings.touchscreenRightStickSensitivity,
            touchscreenLeftStick = settings.touchscreenLeftStick,
            touchscreenLeftStickSensitivity = settings.touchscreenLeftStickSensitivity,
            touchHaptics = settings.touchHaptics,
            touchHapticsPreset = settings.touchHapticsPreset,
            touchHapticsStrength = settings.touchHapticsStrength,
            touchControlVisualStyle = settings.touchControlVisualStyle,
            touchControlPressEffect = settings.touchControlPressEffect,
            gyroMode = settings.gyroMode,
            gyroSensitivity = settings.gyroSensitivity,
            gyroSmoothing = settings.gyroSmoothing,
            gyroInvertX = settings.gyroInvertX,
            gyroInvertY = settings.gyroInvertY,
            gamepadRightStickUpToR2 = settings.gamepadRightStickUpToR2,
            gamepadRightStickDownToL2 = settings.gamepadRightStickDownToL2,
            gamepadButtonHaptics = settings.gamepadButtonHaptics,
            gamepadStickDeadzone = settings.gamepadStickDeadzone,
            gamepadLeftStickSensitivity = settings.gamepadLeftStickSensitivity,
            gamepadRightStickSensitivity = settings.gamepadRightStickSensitivity,
            gamepadLeftStickNegativeDeadzone = settings.gamepadLeftStickNegativeDeadzone,
            gamepadRightStickNegativeDeadzone = settings.gamepadRightStickNegativeDeadzone,
            gamepadLeftStickAntiDeadzone = settings.gamepadLeftStickAntiDeadzone,
            gamepadRightStickAntiDeadzone = settings.gamepadRightStickAntiDeadzone,
            gamepadLeftStickCurve = settings.gamepadLeftStickCurve,
            gamepadRightStickCurve = settings.gamepadRightStickCurve,
            gamepadBindingsByPad = settings.gamepadBindingsByPad,
            autoSaveOnExit = false,
            autoLoadOnStart = false,
            targetFps = settings.targetFps,
            ntscFramerate = settings.ntscFramerate,
            palFramerate = settings.palFramerate
        ).applyProfile(profile)
    }

    private fun EmulationLaunchConfig.applyProfile(profile: PerGameSettings?): EmulationLaunchConfig {
        if (profile == null) return this
        val resolvedShaderChain = profile.resolveShaderChain(
            globalEnabled = shaderChainEnabled,
            globalPreset = shaderChainPreset
        )
        fun <T> pick(key: String, current: T, value: PerGameSettings.() -> T): T {
            val keys = profile.providedKeys
            return if (keys == null || key in keys) profile.value() else current
        }
        return copy(
            renderer = pick("renderer", renderer) { renderer },
            gpuDriverType = pick("gpuDriverType", gpuDriverType) { gpuDriverType },
            customDriverPath = pick("customDriverPath", customDriverPath) { customDriverPath },
            mediatekAngleOpenGl = pick("mediatekAngleOpenGl", mediatekAngleOpenGl) { mediatekAngleOpenGl },
            upscaleMultiplier = pick("upscaleMultiplier", upscaleMultiplier) { upscaleMultiplier },
            aspectRatio = pick("aspectRatio", aspectRatio) { aspectRatio },
            localMultiplayerMode = AppPreferences.LOCAL_MULTIPLAYER_OFF,
            enableCheats = pick("enableCheats", enableCheats) { enableCheats },
            frameLimitEnabled = pick("frameLimitEnabled", frameLimitEnabled) { frameLimitEnabled },
            targetFps = pick("targetFps", targetFps) { targetFps },
            ntscFramerate = pick("ntscFramerate", ntscFramerate) { ntscFramerate },
            palFramerate = pick("palFramerate", palFramerate) { palFramerate },
            shaderChainEnabled = resolvedShaderChain.enabled,
            shaderChainPreset = resolvedShaderChain.preset,
            audioVolume = pick("audioVolume", audioVolume) { audioVolume },
            audioMuted = pick("audioMuted", audioMuted) { audioMuted },
            audioOutputLatencyMs = pick("audioOutputLatencyMs", audioOutputLatencyMs) { audioOutputLatencyMs },
            audioMinimalOutputLatency = pick("audioMinimalOutputLatency", audioMinimalOutputLatency) { audioMinimalOutputLatency }
        )
    }

    private fun LiveRuntimeSnapshot.applyProfile(profile: PerGameSettings?): LiveRuntimeSnapshot {
        if (profile == null) return this
        fun <T> pick(key: String, current: T, value: PerGameSettings.() -> T): T {
            val keys = profile.providedKeys
            return if (keys == null || key in keys) profile.value() else current
        }
        return copy(
            showFps = pick("showFps", showFps) { showFps },
            fpsOverlayMode = pick("fpsOverlayMode", fpsOverlayMode) { fpsOverlayMode },
            racingMode = pick("racingMode", racingMode) { racingMode },
            stickyButtons = pick("stickyButtons", stickyButtons) { stickyButtons },
            touchscreenRightStick = pick("touchscreenRightStick", touchscreenRightStick) { touchscreenRightStick },
            touchscreenRightStickSensitivity = pick(
                "touchscreenRightStickSensitivity",
                touchscreenRightStickSensitivity
            ) { touchscreenRightStickSensitivity },
            touchscreenLeftStick = pick("touchscreenLeftStick", touchscreenLeftStick) { touchscreenLeftStick },
            touchscreenLeftStickSensitivity = pick(
                "touchscreenLeftStickSensitivity",
                touchscreenLeftStickSensitivity
            ) { touchscreenLeftStickSensitivity },
            touchHaptics = pick("touchHaptics", touchHaptics) { touchHaptics },
            touchHapticsPreset = pick("touchHapticsPreset", touchHapticsPreset) { touchHapticsPreset },
            touchHapticsStrength = touchHapticsStrength,
            touchControlVisualStyle = profile.touchControlVisualStyle ?: touchControlVisualStyle,
            touchControlPressEffect = profile.touchControlPressEffect ?: touchControlPressEffect,
            gyroMode = pick("gyroMode", gyroMode) { gyroMode },
            gyroSensitivity = pick("gyroSensitivity", gyroSensitivity) { gyroSensitivity },
            gyroSmoothing = pick("gyroSmoothing", gyroSmoothing) { gyroSmoothing },
            gyroInvertX = pick("gyroInvertX", gyroInvertX) { gyroInvertX },
            gyroInvertY = pick("gyroInvertY", gyroInvertY) { gyroInvertY },
            gamepadRightStickUpToR2 = pick("gamepadRightStickUpToR2", gamepadRightStickUpToR2) { gamepadRightStickUpToR2 },
            gamepadRightStickDownToL2 = pick("gamepadRightStickDownToL2", gamepadRightStickDownToL2) { gamepadRightStickDownToL2 },
            gamepadButtonHaptics = pick("gamepadButtonHaptics", gamepadButtonHaptics) { gamepadButtonHaptics },
            gamepadStickDeadzone = pick("gamepadStickDeadzone", gamepadStickDeadzone) { gamepadStickDeadzone },
            gamepadLeftStickSensitivity = pick("gamepadLeftStickSensitivity", gamepadLeftStickSensitivity) { gamepadLeftStickSensitivity },
            gamepadRightStickSensitivity = pick("gamepadRightStickSensitivity", gamepadRightStickSensitivity) { gamepadRightStickSensitivity },
            gamepadLeftStickNegativeDeadzone = pick("gamepadLeftStickNegativeDeadzone", gamepadLeftStickNegativeDeadzone) { gamepadLeftStickNegativeDeadzone },
            gamepadRightStickNegativeDeadzone = pick("gamepadRightStickNegativeDeadzone", gamepadRightStickNegativeDeadzone) { gamepadRightStickNegativeDeadzone },
            gamepadLeftStickAntiDeadzone = pick("gamepadLeftStickAntiDeadzone", gamepadLeftStickAntiDeadzone) { gamepadLeftStickAntiDeadzone },
            gamepadRightStickAntiDeadzone = pick("gamepadRightStickAntiDeadzone", gamepadRightStickAntiDeadzone) { gamepadRightStickAntiDeadzone },
            gamepadLeftStickCurve = pick("gamepadLeftStickCurve", gamepadLeftStickCurve) { gamepadLeftStickCurve },
            gamepadRightStickCurve = pick("gamepadRightStickCurve", gamepadRightStickCurve) { gamepadRightStickCurve },
            gamepadBindingsByPad = if (profile.providedKeys == null || "gamepadBindingsByPad" in profile.providedKeys) profile.gamepadBindingsByPad else gamepadBindingsByPad,
            autoSaveOnExit = pick("autoSaveOnExit", autoSaveOnExit) { autoSaveOnExit },
            autoLoadOnStart = pick("autoLoadOnStart", autoLoadOnStart) { autoLoadOnStart },
            renderer = pick("renderer", renderer) { renderer },
            upscale = pick("upscaleMultiplier", upscale) { upscaleMultiplier },
            aspectRatio = pick("aspectRatio", aspectRatio) { aspectRatio },
            localMultiplayerMode = AppPreferences.LOCAL_MULTIPLAYER_OFF,
            enableCheats = pick("enableCheats", enableCheats) { enableCheats },
            frameLimitEnabled = pick("frameLimitEnabled", frameLimitEnabled) { frameLimitEnabled },
            targetFps = pick("targetFps", targetFps) { targetFps },
            ntscFramerate = pick("ntscFramerate", ntscFramerate) { ntscFramerate },
            palFramerate = pick("palFramerate", palFramerate) { palFramerate }
        )
    }

    private suspend fun EmulationUiState.toPerGameSettings(
        gameKey: String,
        gameTitle: String,
        gameSerial: String?
    ): PerGameSettings {
        val settings = preferences.settingsSnapshot.first()
        val profile = buildPerGameSettingsProfile(
            gameKey = gameKey,
            gameTitle = gameTitle,
            gameSerial = gameSerial,
            settings = settings
        )
        val providedKeys = computeProvidedKeys(settings, profile)
        return profile.copy(providedKeys = providedKeys)
    }

    private fun EmulationUiState.buildPerGameSettingsProfile(
        gameKey: String,
        gameTitle: String,
        gameSerial: String?,
        settings: SettingsSnapshot
    ): PerGameSettings {
        return PerGameSettings(
            gameKey = gameKey,
            gameTitle = gameTitle,
            gameSerial = gameSerial,
            renderer = renderer,
            upscaleMultiplier = upscale,
            aspectRatio = aspectRatio,
            localMultiplayerMode = localMultiplayerMode,
            showFps = showFps,
            fpsOverlayMode = fpsOverlayMode,
            enableCheats = enableCheats,
            frameLimitEnabled = frameLimitEnabled,
            racingMode = racingMode,
            stickyButtons = stickyButtons,
            touchscreenRightStick = touchscreenRightStick,
            touchscreenRightStickSensitivity = touchscreenRightStickSensitivity,
            touchscreenLeftStick = touchscreenLeftStick,
            touchscreenLeftStickSensitivity = touchscreenLeftStickSensitivity,
            touchHaptics = touchHaptics,
            touchHapticsPreset = touchHapticsPreset,
            touchControlVisualStyle = touchControlVisualStyle.takeIf { it != settings.touchControlVisualStyle },
            touchControlPressEffect = touchControlPressEffect.takeIf { it != settings.touchControlPressEffect },
            gyroMode = gyroMode,
            gyroSensitivity = gyroSensitivity,
            gyroSmoothing = gyroSmoothing,
            gyroInvertX = gyroInvertX,
            gyroInvertY = gyroInvertY,
            gamepadRightStickUpToR2 = gamepadRightStickUpToR2,
            gamepadRightStickDownToL2 = gamepadRightStickDownToL2,
            gamepadButtonHaptics = gamepadButtonHaptics,
            gamepadStickDeadzone = gamepadStickDeadzone,
            gamepadLeftStickSensitivity = gamepadLeftStickSensitivity,
            gamepadRightStickSensitivity = gamepadRightStickSensitivity,
            gamepadLeftStickNegativeDeadzone = gamepadLeftStickNegativeDeadzone,
            gamepadRightStickNegativeDeadzone = gamepadRightStickNegativeDeadzone,
            gamepadLeftStickAntiDeadzone = gamepadLeftStickAntiDeadzone,
            gamepadRightStickAntiDeadzone = gamepadRightStickAntiDeadzone,
            gamepadLeftStickCurve = gamepadLeftStickCurve,
            gamepadRightStickCurve = gamepadRightStickCurve,
            gamepadBindingsByPad = gamepadBindingsByPad,
            autoSaveOnExit = autoSaveOnExit,
            autoLoadOnStart = autoLoadOnStart,
            targetFps = targetFps,
            ntscFramerate = ntscFramerate,
            palFramerate = palFramerate,
            audioVolume = audioVolume,
            audioMuted = audioMuted
        )
    }

    private fun EmulationUiState.computeProvidedKeys(
        settings: SettingsSnapshot,
        profile: PerGameSettings
    ): Set<String> = buildSet {
        if (renderer != settings.renderer) add("renderer")
        if (upscale != settings.upscaleMultiplier) add("upscaleMultiplier")
        if (aspectRatio != settings.aspectRatio) add("aspectRatio")
        if (localMultiplayerMode != settings.localMultiplayerMode) add("localMultiplayerMode")
        if (audioVolume != settings.audioVolume) add("audioVolume")
        if (audioMuted != settings.audioMuted) add("audioMuted")
        if (showFps != settings.showFps) add("showFps")
        if (fpsOverlayMode != settings.fpsOverlayMode) add("fpsOverlayMode")
        if (enableCheats != settings.enableCheats) add("enableCheats")
        if (frameLimitEnabled != settings.frameLimitEnabled) add("frameLimitEnabled")
        if (racingMode != settings.racingMode) add("racingMode")
        if (stickyButtons != settings.stickyButtons) add("stickyButtons")
        if (touchscreenRightStick != settings.touchscreenRightStick) add("touchscreenRightStick")
        if (touchscreenRightStickSensitivity != settings.touchscreenRightStickSensitivity) {
            add("touchscreenRightStickSensitivity")
        }
        if (touchscreenLeftStick != settings.touchscreenLeftStick) add("touchscreenLeftStick")
        if (touchscreenLeftStickSensitivity != settings.touchscreenLeftStickSensitivity) {
            add("touchscreenLeftStickSensitivity")
        }
        if (touchHaptics != settings.touchHaptics) add("touchHaptics")
        if (touchHapticsPreset != settings.touchHapticsPreset) add("touchHapticsPreset")
        if (profile.touchControlVisualStyle != null) add("touchControlVisualStyle")
        if (profile.touchControlPressEffect != null) add("touchControlPressEffect")
        if (gyroMode != settings.gyroMode) add("gyroMode")
        if (gyroSensitivity != settings.gyroSensitivity) add("gyroSensitivity")
        if (gyroSmoothing != settings.gyroSmoothing) add("gyroSmoothing")
        if (gyroInvertX != settings.gyroInvertX) add("gyroInvertX")
        if (gyroInvertY != settings.gyroInvertY) add("gyroInvertY")
        if (gamepadRightStickUpToR2 != settings.gamepadRightStickUpToR2) add("gamepadRightStickUpToR2")
        if (gamepadRightStickDownToL2 != settings.gamepadRightStickDownToL2) add("gamepadRightStickDownToL2")
        if (gamepadButtonHaptics != settings.gamepadButtonHaptics) add("gamepadButtonHaptics")
        if (gamepadStickDeadzone != settings.gamepadStickDeadzone) add("gamepadStickDeadzone")
        if (gamepadLeftStickSensitivity != settings.gamepadLeftStickSensitivity) add("gamepadLeftStickSensitivity")
        if (gamepadRightStickSensitivity != settings.gamepadRightStickSensitivity) add("gamepadRightStickSensitivity")
        if (gamepadLeftStickNegativeDeadzone != settings.gamepadLeftStickNegativeDeadzone) add("gamepadLeftStickNegativeDeadzone")
        if (gamepadRightStickNegativeDeadzone != settings.gamepadRightStickNegativeDeadzone) add("gamepadRightStickNegativeDeadzone")
        if (gamepadLeftStickAntiDeadzone != settings.gamepadLeftStickAntiDeadzone) add("gamepadLeftStickAntiDeadzone")
        if (gamepadRightStickAntiDeadzone != settings.gamepadRightStickAntiDeadzone) add("gamepadRightStickAntiDeadzone")
        if (gamepadLeftStickCurve != settings.gamepadLeftStickCurve) add("gamepadLeftStickCurve")
        if (gamepadRightStickCurve != settings.gamepadRightStickCurve) add("gamepadRightStickCurve")
        if (gamepadBindingsByPad.isNotEmpty()) add("gamepadBindingsByPad")
        if (autoSaveOnExit) add("autoSaveOnExit")
        if (autoLoadOnStart) add("autoLoadOnStart")
        if (targetFps != settings.targetFps) add("targetFps")
        if (ntscFramerate != settings.ntscFramerate) add("ntscFramerate")
        if (palFramerate != settings.palFramerate) add("palFramerate")
    }

    private fun refreshCurrentGameCheats(
        metadata: com.sbro.emucorea.core.GameMetadata,
        cheatsEnabled: Boolean = _uiState.value.enableCheats
    ) {
        if (currentGameIsPs1) {
            // CWCheat codes would write PSP addresses into POPS's memory: never apply any.
            _uiState.update { it.copy(cheatsGameKey = null, availableCheats = emptyList(), cheatsUnsupportedPs1 = true) }
            NativeApp.clearCheats()
            return
        }
        val serial = metadata.serial.orEmpty()
        val crc = metadata.serialWithCrc.extractCrc()
        val config = cheatRepository.getGameConfig(
            gameKeys = cheatLookupKeys(metadata),
            serial = serial,
            crc = crc
        )
        _uiState.update {
            it.copy(
                cheatsGameKey = config?.gameKey,
                availableCheats = config?.blocks.orEmpty(),
                cheatsUnsupportedPs1 = false
            )
        }
        if (config != null && cheatsEnabled) {
            cheatRepository.syncActiveCheats(config.gameKey, serial, crc)
        }
    }

    /**
     * Presents a DualShock on both ports so games see a full analog pad with
     * the extra buttons, matching the standalone app's default.
     */
    private fun syncPadAnalogModeForLaunch() {
        NativeApp.setPadAnalogMode(0, true)
        NativeApp.setPadAnalogMode(1, true)
    }

    private fun syncCheatsForCurrentGame(gameKeyOverride: String? = null) {
        val state = _uiState.value
        val serial = currentGameSerial.takeIf { it.isNotBlank() }
        val crc = currentGameCrc.takeIf { it.isNotBlank() }
        val gameKey = gameKeyOverride
            ?: state.cheatsGameKey
            ?: serial
            ?: crc
            ?: "game"
        cheatRepository.syncActiveCheats(
            gameKey = gameKey,
            serial = serial,
            crc = crc,
            includeCheats = state.enableCheats
        )
        val coreCheatFile = cheatRepository.activeCoreCheatFile(gameKey, serial, crc)
        if (coreCheatFile != null) {
            NativeApp.loadCheats(coreCheatFile.absolutePath)
        } else {
            NativeApp.clearCheats()
        }
    }

    private fun cheatLookupKeys(metadata: com.sbro.emucorea.core.GameMetadata): List<String> {
        val keys = linkedSetOf<String>()
        metadata.serialWithCrc?.trim()?.takeIf { it.isNotBlank() }?.let(keys::add)
        metadata.serialWithCrc.extractSerialAndCrcKey()?.let(keys::add)
        metadata.serialWithCrc.extractCrc()?.let(keys::add)
        metadata.serial?.trim()?.takeIf { it.isNotBlank() }?.let(keys::add)
        metadata.title.trim().takeIf { it.isNotBlank() }?.let(keys::add)
        return keys.toList()
    }

    fun setSlot(slot: Int) {
        _uiState.update { it.copy(currentSlot = normalizeManualSaveSlot(slot)) }
        refreshSaveStateMetadata()
    }

    private fun normalizeSaveSlot(slot: Int): Int = slot.coerceIn(AUTO_SAVE_SLOT, 10)

    private fun normalizeManualSaveSlot(slot: Int): Int = slot.coerceIn(1, 10)

    fun setAutoSaveEnabled(enabled: Boolean) {
        mutateInterfaceSetting("autoSaveEnabled", { it.copy(autoSaveEnabled = enabled) }) {
            preferences.setAutoSaveEnabled(enabled)
        }
    }

    fun setAutoSaveIntervalMinutes(value: Int) {
        mutateInterfaceSetting("autoSaveIntervalMinutes", { it.copy(autoSaveIntervalMinutes = value.coerceIn(1, 999)) }) {
            preferences.setAutoSaveIntervalMinutes(value)
        }
    }

    fun setAutoSaveOnExit(enabled: Boolean) {
        mutateRuntimeSettings { it.copy(autoSaveOnExit = enabled) }
    }

    fun setAutoLoadOnStart(enabled: Boolean) {
        mutateRuntimeSettings { it.copy(autoLoadOnStart = enabled) }
    }

    /** Slot times and pictures. Off the main thread: the path may need the serial from the game image. */
    private fun refreshSaveStateMetadata() {
        savePreviewJob?.cancel()
        val path = currentGamePath
        if (path.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    currentSlotLastModified = 0L,
                    currentSlotPreviewPath = null,
                    autoSaveLastModified = 0L,
                    autoSavePreviewPath = null
                )
            }
            return
        }

        val slot = _uiState.value.currentSlot
        savePreviewJob = viewModelScope.launch(Dispatchers.IO) {
            val currentSlotFile = resolveSaveStateFile(path, slot)?.takeIf { it.exists() }
            val autoSaveFile = resolveSaveStateFile(path, AUTO_SAVE_SLOT)?.takeIf { it.exists() }
            val currentModified = currentSlotFile?.lastModified() ?: 0L
            val autoSaveModified = autoSaveFile?.lastModified() ?: 0L
            ensureActive()
            _uiState.update {
                if (it.currentSlot != slot) it else it.copy(
                    currentSlotLastModified = currentModified,
                    autoSaveLastModified = autoSaveModified
                )
            }
            val currentPreview = currentSlotFile?.let { file ->
                runCatching { saveStateRepository.getPreviewImagePath(file) }.getOrNull()
            }
            ensureActive()
            val autoSavePreview = autoSaveFile?.let { file ->
                runCatching { saveStateRepository.getPreviewImagePath(file) }.getOrNull()
            }
            ensureActive()
            _uiState.update {
                if (it.currentSlot != slot) it else it.copy(
                    currentSlotPreviewPath = currentPreview,
                    autoSavePreviewPath = autoSavePreview
                )
            }
        }
    }

    /** Every manual slot with its time and picture, for the second display's save gallery. */
    internal suspend fun companionSaveSlots(): List<CompanionSaveSlot> = withContext(Dispatchers.IO) {
        val path = currentGamePath ?: return@withContext emptyList()
        (1..10).map { slot ->
            val file = resolveSaveStateFile(path, slot)?.takeIf { it.exists() }
            CompanionSaveSlot(
                slot = slot,
                modified = file?.lastModified() ?: 0L,
                previewPath = file?.let { runCatching { saveStateRepository.getPreviewImagePath(it) }.getOrNull() }
            )
        }
    }

    private fun saveStateLastModified(gamePath: String, slot: Int): Long {
        val file = resolveSaveStateFile(gamePath, slot) ?: return 0L
        return file.takeIf { it.exists() }?.lastModified() ?: 0L
    }

    private suspend fun waitForSaveStateUpdate(gamePath: String, slot: Int, previousModified: Long): Boolean {
        val statePath = runCatching { NativeApp.getCurrentSaveStatePath(slot) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: runCatching { NativeApp.getSaveStatePathForFile(gamePath, slot) }.getOrNull()
            ?: return false
        val fallbackFile = File(statePath)
        repeat(40) {
            val file = resolveSaveStateFile(gamePath, slot) ?: fallbackFile
            val modified = file.takeIf { it.exists() }?.lastModified() ?: 0L
            if (modified > 0L && modified != previousModified) {
                return true
            }
            delay(250.milliseconds)
        }
        return (resolveSaveStateFile(gamePath, slot) ?: fallbackFile).exists()
    }

    private fun resolveSaveStateFile(gamePath: String, slot: Int): File? {
        // The identity path is what the native writer actually uses; fall back
        // to the caller's path and finally to a serial-named scan.
        val identityFile = runCatching { NativeApp.getCurrentSaveStatePath(slot) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
        if (identityFile?.exists() == true) return identityFile
        val nativeFile = runCatching { NativeApp.getSaveStatePathForFile(gamePath, slot) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
        if (nativeFile?.exists() == true) return nativeFile
        return findSaveStateFileForCurrentGame(slot) ?: nativeFile
    }

    private fun findSaveStateFileForCurrentGame(slot: Int): File? {
        val targetSerial = currentGameSerial.normalizeSaveSerialKey() ?: return null
        val matches = EmulatorStorage.saveStatesDir(getApplication(), preferences.getEmulatorDataPathSync())
            .listFiles()
            .orEmpty()
            .mapNotNull { file ->
                if (!file.isFile) return@mapNotNull null
                val parsed = SAVE_STATE_FILE_REGEX.matchEntire(file.name) ?: return@mapNotNull null
                val fileSlot = parsed.groupValues[2].toIntOrNull() ?: return@mapNotNull null
                if (fileSlot != slot) return@mapNotNull null
                val fileSerial = parsed.groupValues[1].normalizeSaveSerialKey() ?: return@mapNotNull null
                if (fileSerial != targetSerial) return@mapNotNull null
                file
            }
        if (matches.isEmpty()) return null
        return matches.maxByOrNull { it.lastModified() }
    }

    fun quickSave() {
        val slot = _uiState.value.currentSlot
        viewModelScope.launch(Dispatchers.IO) {
            val path = currentGamePath
            val previousModified = path?.let { saveStateLastModified(it, slot) } ?: 0L
            _uiState.update {
                it.copy(
                    isActionInProgress = true,
                    actionLabel = "saving"
                )
            }
            val scheduled = lifecycleMutex.withLock {
                if (isShuttingDown) {
                    false
                } else {
                    try {
                        EmulatorBridge.saveState(slot)
                    } catch (_: Exception) { false }
                }
            }
            val success = scheduled && path != null && waitForSaveStateUpdate(path, slot, previousModified)
            AppAnalytics.logSaveStateAction(action = "save", automatic = false, success = success)
            _uiState.update {
                it.copy(
                    isActionInProgress = false,
                    actionLabel = null,
                    toastMessage = if (success) "saved" else "save_failed"
                )
            }
            // Refresh even on failure: whatever is on disk is the truth, and a
            // silent failure used to leave the slot looking empty.
            refreshSaveStateMetadata()
            delay(2000.milliseconds)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    fun quickLoad() {
        val slot = _uiState.value.currentSlot
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    isActionInProgress = true,
                    actionLabel = "loading"
                )
            }
            val success = lifecycleMutex.withLock {
                if (isShuttingDown) {
                    false
                } else {
                    try {
                        EmulatorBridge.loadState(slot)
                    } catch (_: Exception) { false }
                }
            }
            AppAnalytics.logSaveStateAction(action = "load", automatic = false, success = success)
            _uiState.update {
                it.copy(
                    isActionInProgress = false,
                    actionLabel = null,
                    toastMessage = if (success) "loaded" else "load_failed"
                )
            }
            delay(2000.milliseconds)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    fun loadAutoSave() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    isActionInProgress = true,
                    actionLabel = "loading"
                )
            }
            val success = lifecycleMutex.withLock {
                if (isShuttingDown) {
                    false
                } else {
                    try {
                        EmulatorBridge.loadState(AUTO_SAVE_SLOT)
                    } catch (_: Exception) { false }
                }
            }
            AppAnalytics.logSaveStateAction(action = "load", automatic = true, success = success)
            _uiState.update {
                it.copy(
                    isActionInProgress = false,
                    actionLabel = null,
                    toastMessage = if (success) "loaded" else null
                )
            }
            delay(2000.milliseconds)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    private suspend fun tryAutoLoadOnStart(): Boolean {
        val path = currentGamePath ?: return false
        if (!_uiState.value.autoLoadOnStart || saveStateLastModified(path, AUTO_SAVE_SLOT) <= 0L) {
            return false
        }
        _uiState.update {
            it.copy(
                isActionInProgress = true,
                actionLabel = "loading",
                statusMessage = "status_loading_state"
            )
        }
        val success = lifecycleMutex.withLock {
            if (isShuttingDown || !_uiState.value.isRunning) {
                false
            } else {
                try {
                    EmulatorBridge.loadState(AUTO_SAVE_SLOT)
                } catch (_: Exception) {
                    false
                }
            }
        }
        AppAnalytics.logSaveStateAction(action = "load", automatic = true, success = success)
        _uiState.update {
            it.copy(
                isActionInProgress = false,
                actionLabel = null,
                statusMessage = if (success) "status_running" else null,
                toastMessage = if (success) "loaded" else "load_failed"
            )
        }
        refreshSaveStateMetadata()
        delay(2000.milliseconds)
        if (_uiState.value.statusMessage == "status_running") {
            _uiState.update { it.copy(statusMessage = null) }
        }
        if (_uiState.value.toastMessage == "loaded" || _uiState.value.toastMessage == "load_failed") {
            _uiState.update { it.copy(toastMessage = null) }
        }
        return success
    }

    fun stopEmulation(onExit: (() -> Unit)? = null) {
        cancelPendingStart = true
        pausedForBackground = false
        viewModelScope.launch(Dispatchers.IO) {
            if (_uiState.value.shouldAutoSaveOnExit(currentGamePath, EmulatorBridge.runtimeFailure.value)) {
                saveAutoSaveSlot(
                    allowWhileMenu = true,
                    allowPaused = true,
                    showActionProgress = true
                )
            }
            cachePendingPlayTime()
            performShutdown()
            syncCachedPlayTimeInBackground()
            if (onExit != null) {
                withContext(Dispatchers.Main) {
                    onExit.invoke()
                }
            }
        }
    }

    fun onHostBackgrounded() {
        // Process death in the background must not lose the minute since the last heartbeat.
        playTimeSessionTracker.flush(_uiState.value.activePlayTimeMs)
        flushProfileWrites()
        viewModelScope.launch(Dispatchers.IO) {
            lifecycleMutex.withLock {
                val state = _uiState.value
                if (!state.isRunning || state.isStarting || state.isPaused || state.showMenu || isShuttingDown) {
                    return@withLock
                }
                try {
                    EmulatorBridge.pause()
                    pausedForBackground = true
                    _uiState.update { it.copy(isPaused = true) }
                    DiscordIntegration.setPaused(true)
                    updateCrashContext(launchState = "paused")
                } catch (_: Exception) { return@withLock }
                // Outside the lock: it may wait for the network, and coming back to the game takes the same lock.
                syncCachedPlayTimeInBackground(forceCloud = false)
            }
        }
    }

    fun onHostForegrounded() {
        viewModelScope.launch(Dispatchers.IO) {
            lifecycleMutex.withLock {
                val state = _uiState.value
                if (!pausedForBackground ||
                    !state.isRunning ||
                    state.isStarting ||
                    !state.isPaused ||
                    state.showMenu ||
                    isShuttingDown
                ) {
                    return@withLock
                }
                try {
                    EmulatorBridge.resume()
                    pausedForBackground = false
                    _uiState.update { it.copy(isPaused = false) }
                    DiscordIntegration.setPaused(false)
                    updateCrashContext(launchState = "running")
                } catch (_: Exception) { }
            }
        }
    }

    private suspend fun performShutdown() {
        // While the game is still current: a queued change must reach its profile.
        drainSettingsWork()
        lifecycleMutex.withLock {
            if (!_uiState.value.isRunning && !_uiState.value.isStarting &&
                !EmulatorBridge.isVmActive() && EmulatorBridge.runtimeFailure.value == null) return
            if (isShuttingDown) return
            val analyticsState = _uiState.value
            val completedRunningSession = analyticsState.isRunning
            isShuttingDown = true
            pausedForBackground = false
            playTimeSessionTracker.finish(analyticsState.activePlayTimeMs)
            try {
                try {
                    EmulatorBridge.resetKeyStatus()
                } catch (_: Exception) { }
                try {
                    GamepadManager.clearPerGameOverrides()
                } catch (_: Exception) { }
                try {
                    _keyboardMouseOverride.value = null
                    KeyboardMouseManager.setPerGameOverride(null)
                } catch (_: Exception) { }
                try {
                    EmulatorBridge.shutdown()
                    var waitTime = 0
                    while (EmulatorBridge.isVmActive() && waitTime < 2000) {
                        delay(50.milliseconds)
                        waitTime += 50
                    }
                } catch (_: Exception) { }
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        isStarting = false,
                        isPaused = false,
                        showMenu = false,
                        isActionInProgress = false,
                        actionLabel = null,
                        fps = "0",
                        performanceOverlayText = "",
                        speedPercent = 100f,
                        speedLevel = EmulationSpeedLevel.Full,
                        statusMessage = null
                    )
                }
                syncNativePerformanceOverlayState(_uiState.value)
                clearCrashContext()
                RetroAchievementsRepository.get(getApplication()).onGameStopped()
                if (!EmulatorBridge.isVmActive()) {
                    com.sbro.emucorea.core.ArchiveGameReader.release(pinnedArchiveLaunchPath)
                    pinnedArchiveLaunchPath = null
                }
                if (completedRunningSession) {
                    AppAnalytics.logEmulationEnded(
                        activePlayTimeMs = analyticsState.activePlayTimeMs,
                        renderer = analyticsState.renderer,
                        audioBackend = currentAnalyticsAudioBackend
                    )
                }
            } finally {
                isShuttingDown = false
            }
        }
    }

    private fun updateCrashContext(
        launchState: String? = null,
        launchPath: String? = null
    ) {
        val state = _uiState.value
        NativeApp.setCrashContextString("emu_launch_state", launchState ?: when {
            state.isStarting -> "starting"
            state.isPaused -> "paused"
            state.isRunning -> "running"
            else -> "idle"
        })
        NativeApp.setCrashContextString("emu_game_title", currentGameTitle)
        NativeApp.setCrashContextString("emu_game_serial", currentGameSerial)
        NativeApp.setCrashContextString("emu_game_source", currentGameSource)
        NativeApp.setCrashContextString("emu_game_path_hint", launchPath?.let { File(it).name }.orEmpty())
        NativeApp.setCrashContextInt("emu_renderer", state.renderer)
        NativeApp.setCrashContextString("emu_renderer_name", when (state.renderer) {
            12 -> "OpenGL"
            13 -> "Software"
            14 -> "Vulkan"
            else -> "Unknown(${state.renderer})"
        })
        NativeApp.setCrashContextString("emu_upscale", state.upscale.toString())
        NativeApp.setCrashContextInt("emu_aspect_ratio", state.aspectRatio)
        NativeApp.setCrashContextInt("emu_local_multiplayer_mode", state.localMultiplayerMode)
        NativeApp.setCrashContextBool("emu_enable_cheats", state.enableCheats)
        NativeApp.setCrashContextBool("emu_frame_limit_enabled", state.frameLimitEnabled)
        NativeApp.setCrashContextInt("emu_target_fps", state.targetFps)
        NativeApp.setCrashContextString("emu_device_model", Build.MODEL.orEmpty())
        NativeApp.setCrashContextString("emu_soc_model", if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else "")
        NativeApp.setCrashContextBool("emu_running", state.isRunning)
        NativeApp.setCrashContextBool("emu_paused", state.isPaused)
    }

    private fun clearCrashContext() {
        DiscordIntegration.clearGame()
        currentGameTitle = ""
        currentGamePath = null
        currentTouchControlsLayoutProfile = null
        currentCustomTouchControlsProfile = null
        // The game's interface overrides end with it: fall back to the app-wide values.
        setInterfaceSettingsProfile(null)
        currentGameSerial = ""
        currentGameIsPs1 = false
        currentGameCoverArtPath = null
        currentGameCrc = ""
        _uiState.value = applyInterfaceSettings(
            _uiState.value.copy(
                isPs1Game = false,
                currentGameTitle = "",
                currentGameSubtitle = "",
                currentGameCoverPath = null,
                gameSettingsProfileActive = false
            )
        )
        currentGameSource = ""
        NativeApp.setCrashContextString("emu_launch_state", "idle")
        NativeApp.setCrashContextString("emu_game_title", "")
        NativeApp.setCrashContextString("emu_game_serial", "")
        NativeApp.setCrashContextString("emu_game_source", "")
        NativeApp.setCrashContextString("emu_game_path_hint", "")
        NativeApp.setCrashContextBool("emu_running", false)
        NativeApp.setCrashContextBool("emu_paused", false)
    }

    fun onPadInput(padIndex: Int, keyCode: Int, range: Int = 0, pressed: Boolean) {
        try {
            EmulatorBridge.setPadButton(padIndex, keyCode, range, pressed)
        } catch (_: Exception) { }
    }

    override fun onCleared() {
        playTimeSessionTracker.finish(_uiState.value.activePlayTimeMs)
        DiscordIntegration.clearGame()
        androidGamePerformance.update(AndroidGamePhase.Idle)
        NativeApp.setPerformanceMetricsEnabled(visible = false, detailed = false)
        if (_uiState.value.isRunning) {
            EmulatorBridge.resetKeyStatus()
            val _ = runCatching {
                kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                    EmulatorBridge.shutdown()
                }
            }
        }
        // Changes still queued are saved after the screen is gone, then the queue ends.
        settingsScope.launch {
            drainSettingsWork()
            settingsScope.cancel()
        }
    }
}

internal fun EmulationUiState.withTouchControlsLayout(
    profile: TouchControlsLayoutProfile
): EmulationUiState {
    return copy(
        dpadOffset = profile.dpadOffset,
        lstickOffset = profile.lstickOffset,
        rstickOffset = profile.rstickOffset,
        actionOffset = profile.actionOffset,
        lbtnOffset = profile.lbtnOffset,
        rbtnOffset = profile.rbtnOffset,
        centerOffset = profile.centerOffset,
        stickScale = profile.stickScale,
        controlLayouts = profile.controlLayouts
    )
}

// Applies a per-game touch profile before the first frame so the global layout is
// never shown while the game is still starting.
internal fun EmulationUiState.withTouchControlsProfile(
    layout: TouchControlsLayoutProfile?,
    customControls: CustomTouchControlLibrary?
): EmulationUiState {
    val withLayout = layout?.let { withTouchControlsLayout(it) } ?: this
    return customControls?.let { withLayout.copy(customTouchControls = it) } ?: withLayout
}

private fun String?.extractCrc(): String? {
    val raw = this?.trim().orEmpty()
    if (raw.isBlank()) return null
    val parenthesized = raw.substringAfter('(', "").substringBefore(')').trim()
    if (parenthesized.matches(Regex("[0-9A-Fa-f]{8}"))) return parenthesized.uppercase()
    return Regex("([0-9A-Fa-f]{8})(?!.*[0-9A-Fa-f]{8})")
        .find(raw)
        ?.groupValues
        ?.getOrNull(1)
        ?.uppercase()
}

private fun String?.extractSerialAndCrcKey(): String? {
    val raw = this?.trim().orEmpty()
    if (raw.isBlank()) return null
    val crc = raw.extractCrc()
    val serial = raw.substringBefore('(')
        .replace(Regex("_[0-9A-Fa-f]{8}$"), "")
        .trim()
    return if (serial.isNotBlank() && !crc.isNullOrBlank()) "${serial}_$crc" else null
}

private fun String?.normalizeSaveSerialKey(): String? {
    if (this.isNullOrBlank()) return null
    val cleanSerial = trim().uppercase(Locale.ROOT)
    val splitRegex = Regex("([A-Z]{4})[^A-Z0-9]*([0-9]{3})[^A-Z0-9]*([0-9]{2})")
    val compactRegex = Regex("([A-Z]{4})[^A-Z0-9]*([0-9]{5})")
    splitRegex.find(cleanSerial)?.let { match ->
        return "${match.groupValues[1]}-${match.groupValues[2]}${match.groupValues[3]}"
    }
    compactRegex.find(cleanSerial)?.let { match ->
        return "${match.groupValues[1]}-${match.groupValues[2]}"
    }
    return cleanSerial.replace(Regex("[^A-Z0-9_-]"), "").takeIf { it.isNotBlank() }
}
