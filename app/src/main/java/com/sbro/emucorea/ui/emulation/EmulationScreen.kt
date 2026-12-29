// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later


package com.sbro.emucorea.ui.emulation

import com.sbro.emucorea.core.AppMotion
import com.sbro.emucorea.core.MotionKind
import com.sbro.emucorea.core.motionDelay
import com.sbro.emucorea.ui.common.helpAside
import com.sbro.emucorea.ui.common.HelpAside
import com.sbro.emucorea.core.inOwnSize
import com.sbro.emucorea.core.ownSizeDensity
import com.sbro.emucorea.ui.common.steadyBarsPadding
import com.sbro.emucorea.ui.common.tvChosen
import com.sbro.emucorea.ui.common.sliderGroup
import com.sbro.emucorea.ui.common.sliderHelp
import com.sbro.emucorea.ui.common.SliderFocus
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import com.sbro.emucorea.tv.TvBringIntoView
import com.sbro.emucorea.ui.common.tvPane
import com.sbro.emucorea.ui.settings.touchSettingsShown
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import com.sbro.emucorea.ui.common.clickableBackdrop
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.input.InputMode
import com.sbro.emucorea.ui.common.ProvideGamepadFirstFocus
import com.sbro.emucorea.ui.common.FadingLazyRow
import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.graphics.PixelFormat
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import com.sbro.emucorea.ui.common.AppAlertDialog as AlertDialog
import com.sbro.emucorea.ui.common.focusFrame
import com.sbro.emucorea.ui.common.NameAndChoices
import com.sbro.emucorea.ui.common.nameFocus
import com.sbro.emucorea.ui.theme.style.Button
import com.sbro.emucorea.ui.theme.style.CircularProgressIndicator
import com.sbro.emucorea.ui.theme.style.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.sbro.emucorea.ui.common.SyncedSlider
import androidx.compose.material3.SliderDefaults
import com.sbro.emucorea.ui.theme.style.IconButton
import com.sbro.emucorea.ui.theme.style.Surface
import com.sbro.emucorea.ui.theme.style.themePattern
import com.sbro.emucorea.ui.theme.style.Switch
import androidx.compose.material3.Text
import com.sbro.emucorea.ui.theme.style.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sbro.emucorea.MainActivity
import com.sbro.emucorea.R
import com.sbro.emucorea.core.AudioDefaults
import com.sbro.emucorea.core.AndroidTouchHaptics
import com.sbro.emucorea.core.UiSoundManager
import com.sbro.emucorea.core.AndroidGyroscopeInput
import com.sbro.emucorea.core.AndroidTouchHaptics.ButtonPhase
import com.sbro.emucorea.core.EmulatorBridge
import com.sbro.emucorea.core.NativeApp
import com.sbro.emucorea.core.GamepadManager
import com.sbro.emucorea.core.KeyboardMouseManager
import com.sbro.emucorea.core.LocalTvUiEnvironment
import com.sbro.emucorea.core.buildUpscaleOptions
import com.sbro.emucorea.core.upscaleKeyToMultiplier
import com.sbro.emucorea.core.upscaleMultiplierValue
import com.sbro.emucorea.data.AppPreferences
import com.sbro.emucorea.data.CompanionDisplaySettings
import com.sbro.emucorea.data.AppPreferences.Companion.FPS_OVERLAY_MODE_DETAILED
import com.sbro.emucorea.data.AppPreferences.Companion.FPS_OVERLAY_MODE_SIMPLE
import com.sbro.emucorea.data.OverlayControlLayout
import com.sbro.emucorea.data.OverlayLayoutSnapshot
import com.sbro.emucorea.data.PerformanceOverlayMetrics
import com.sbro.emucorea.data.RemoteCheatPack
import com.sbro.emucorea.data.SettingsSnapshot
import com.sbro.emucorea.data.TouchControlVisualStyle
import com.sbro.emucorea.data.TouchControlPressEffect
import com.sbro.emucorea.data.CustomTouchControl
import com.sbro.emucorea.data.CustomTouchControlPressMode
import com.sbro.emucorea.data.GameMenuTabId
import com.sbro.emucorea.data.GameMenuSectionId
import com.sbro.emucorea.data.GameMenuLayoutStyle
import com.sbro.emucorea.data.GameMenuMotionSpec
import com.sbro.emucorea.data.gameMenuSectionsForTab
import com.sbro.emucorea.ui.common.CustomControlVisual
import com.sbro.emucorea.ui.common.actionDrawableRes
import com.sbro.emucorea.ui.common.composeShape
import com.sbro.emucorea.ui.common.EmulationSideArtworkOverlay
import com.sbro.emucorea.ui.common.GameCoverArt
import com.sbro.emucorea.ui.common.ProvideGamepadMenuAction
import com.sbro.emucorea.ui.common.ProvideGamepadShoulderActions
import com.sbro.emucorea.ui.common.ProvideGamepadUiNavigation
import com.sbro.emucorea.ui.common.TitleWithHelp
import com.sbro.emucorea.ui.common.SettingsStyledDialog
import com.sbro.emucorea.ui.common.OverlayDpadDirection
import com.sbro.emucorea.ui.common.VectorAnalogStick
import com.sbro.emucorea.ui.common.VectorDpadCluster
import com.sbro.emucorea.ui.common.VectorOverlayButton
import com.sbro.emucorea.ui.common.buildOverlayCanvasLayout
import com.sbro.emucorea.ui.common.gamepadActionLabel
import com.sbro.emucorea.ui.common.premiumFilterChipColors
import com.sbro.emucorea.ui.common.rememberDebouncedClick
import com.sbro.emucorea.ui.common.tvFocusGroup
import com.sbro.emucorea.ui.settings.ControlsEditorScreen
import com.sbro.emucorea.ui.settings.customGpuDriversSupported
import com.sbro.emucorea.ui.settings.KeyboardMouseSettingsDialog
import com.sbro.emucorea.ui.settings.toControlsEditorState
import com.sbro.emucorea.core.PpssppCoreOptions
import com.sbro.emucorea.core.RendererDefaults
import com.sbro.emucorea.core.TARGET_FPS_CHOICES
import com.sbro.emucorea.core.ppssppCoreOptionHelpRes
import com.sbro.emucorea.core.PpssppCoreOptionLocalization
import com.sbro.emucorea.core.UiTrace
import com.sbro.emucorea.data.AchievementItem
import com.sbro.emucorea.data.RetroAchievementsEvent
import com.sbro.emucorea.data.RetroAchievementsRepository
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import com.sbro.emucorea.ui.theme.neon.LocalNeonTheme
import com.sbro.emucorea.ui.theme.neon.NeonCrtOverlay
import com.sbro.emucorea.ui.theme.neon.neonChipShape
import com.sbro.emucorea.ui.theme.neon.neonShape
import com.sbro.emucorea.ui.theme.neon.neonShapeCorners

private val DISC_SWAP_MIME_TYPES = arrayOf(
    "application/octet-stream",
    "application/x-iso9660-image",
    "application/x-cd-image",
    "application/x-chd",
    "application/gzip"
)

private object PadKey {
    const val UP = 19
    const val RIGHT = 22
    const val DOWN = 20
    const val LEFT = 21
    const val TRIANGLE = 100
    const val CIRCLE = 97
    const val CROSS = 96
    const val SQUARE = 99
    const val SELECT = 109
    const val START = 108
    const val L1 = 102
    const val L2 = 104
    const val R1 = 103
    const val R2 = 105
    const val L3 = 106
    const val R3 = 107
    const val LEFT_STICK_UP = 110
    const val LEFT_STICK_RIGHT = 111
    const val LEFT_STICK_DOWN = 112
    const val LEFT_STICK_LEFT = 113
    const val RIGHT_STICK_UP = 120
    const val RIGHT_STICK_RIGHT = 121
    const val RIGHT_STICK_DOWN = 122
    const val RIGHT_STICK_LEFT = 123
    const val PRESSURE = 124
    const val WALK = com.sbro.emucorea.data.PadKeys.WALK
}

/** How long the edge handle's quick-actions dock stays open without being touched. */
private const val QUICK_DOCK_AUTO_CLOSE_MILLIS = 5_000L

private enum class EmulationMenuTab {
    Session,
    Controls,
    Emulation,
    Cheats,
    Shaders,
    Drivers,
    Graphics,
    Achievements
}

internal data class TouchButtonSpec(
    val id: String,
    val drawableRes: Int? = null,
    val width: Dp,
    val height: Dp,
    val x: Dp,
    val y: Dp,
    val shape: androidx.compose.ui.graphics.Shape,
    val opacity: Float = 1f,
    val customControl: CustomTouchControl? = null,
    val haptics: Boolean = true,
    val onPressChange: ((Boolean) -> Unit)? = null,
    val onClick: (() -> Unit)? = null,
    val tapToHold: Boolean = false
)

private data class TouchButtonLayoutKey(
    val id: String,
    val width: Dp,
    val height: Dp,
    val x: Dp,
    val y: Dp,
    val tapToHold: Boolean
)

private data class LiveSelectionOption(
    val value: Int,
    val label: String? = null,
    val icon: ImageVector? = null,
    val contentDescription: String = label.orEmpty()
)

@Composable
private fun fpsOverlayCornerLiveOptions(): List<LiveSelectionOption> = listOf(
    LiveSelectionOption(AppPreferences.FPS_OVERLAY_CORNER_TOP_LEFT, stringResource(R.string.settings_fps_overlay_corner_top_left)),
    LiveSelectionOption(AppPreferences.FPS_OVERLAY_CORNER_TOP_RIGHT, stringResource(R.string.settings_fps_overlay_corner_top_right)),
    LiveSelectionOption(AppPreferences.FPS_OVERLAY_CORNER_BOTTOM_LEFT, stringResource(R.string.settings_fps_overlay_corner_bottom_left)),
    LiveSelectionOption(AppPreferences.FPS_OVERLAY_CORNER_BOTTOM_RIGHT, stringResource(R.string.settings_fps_overlay_corner_bottom_right))
)

@Composable
private fun fpsOverlayMetricLiveOptions(): List<Pair<Int, String>> = listOf(
    PerformanceOverlayMetrics.VERSION to stringResource(R.string.settings_fps_metric_version),
    PerformanceOverlayMetrics.FPS to stringResource(R.string.settings_fps_metric_fps),
    PerformanceOverlayMetrics.SPEED to stringResource(R.string.settings_fps_metric_speed),
    PerformanceOverlayMetrics.RENDERER to stringResource(R.string.settings_fps_metric_renderer),
    PerformanceOverlayMetrics.FRAME_TIME to stringResource(R.string.settings_fps_metric_frame_time),
    PerformanceOverlayMetrics.RESOLUTION to stringResource(R.string.settings_fps_metric_resolution),
    PerformanceOverlayMetrics.HOST_CPU to stringResource(R.string.settings_fps_metric_host_cpu),
    PerformanceOverlayMetrics.DRIVER to stringResource(R.string.settings_fps_metric_driver),
    PerformanceOverlayMetrics.AUDIO to stringResource(R.string.settings_fps_metric_audio)
)

private fun Int.toOverlayAlignment(): Alignment = when (this) {
    AppPreferences.FPS_OVERLAY_CORNER_TOP_LEFT -> AbsoluteAlignment.TopLeft
    AppPreferences.FPS_OVERLAY_CORNER_BOTTOM_LEFT -> AbsoluteAlignment.BottomLeft
    AppPreferences.FPS_OVERLAY_CORNER_BOTTOM_RIGHT -> AbsoluteAlignment.BottomRight
    else -> AbsoluteAlignment.TopRight
}

private fun Int.isTopOverlayCorner(): Boolean {
    return this == AppPreferences.FPS_OVERLAY_CORNER_TOP_LEFT ||
        this == AppPreferences.FPS_OVERLAY_CORNER_TOP_RIGHT
}

private fun Int.isBottomOverlayCorner(): Boolean {
    return this == AppPreferences.FPS_OVERLAY_CORNER_BOTTOM_LEFT ||
        this == AppPreferences.FPS_OVERLAY_CORNER_BOTTOM_RIGHT
}

private fun Int.isRightOverlayCorner(): Boolean {
    return this == AppPreferences.FPS_OVERLAY_CORNER_TOP_RIGHT ||
        this == AppPreferences.FPS_OVERLAY_CORNER_BOTTOM_RIGHT
}

@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
fun EmulationScreen(
    gamePath: String? = null,
    bootSmokeProbe: Boolean = false,
    saveSlot: Int? = null,
    autotestMode: Boolean = false,
    rendererOverride: Int? = null,
    restoredAfterProcessDeath: Boolean = false,
    launchedFromXmb: Boolean = false,
    onExit: (activePlayTimeMs: Long) -> Unit,
    /** Called just before exiting when the user asks for the firmware settings. */
    onRequestFirmwareSettings: () -> Unit = {},
    viewModel: EmulationViewModel = viewModel()
) {
    // Reading liveState here would recompose the whole screen every second of play.
    val liveState = viewModel.uiState.collectAsState()
    val uiState by liveState.rememberCalmState()
    if (UiTrace.ENABLED) SideEffect { UiTrace.rootRecomposed() }
    val cheatPackBrowserState = viewModel.cheatPackBrowser.collectAsState()
    val shaderBrowserState = viewModel.shaderBrowser.collectAsState()
    val driverBrowserState = viewModel.gpuDriverBrowser.collectAsState()

    val presentationSurfaceGeneration by EmulatorBridge.presentationSurfaceGeneration.collectAsState()
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val mainActivity = activity as? MainActivity
    val orientationToken = remember { "emulation_${System.identityHashCode(Any())}" }
    val originalRequestedOrientation = remember(activity) {
        activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    val restoreHostUi = remember(activity, mainActivity, orientationToken, originalRequestedOrientation) {
        {
            if (mainActivity != null) {
                // Deferred so returning to the XMB does not flash through portrait/auto.
                mainActivity.clearOrientationOverrideDeferred(orientationToken)
            } else {
                activity?.requestedOrientation = originalRequestedOrientation
            }
            activity?.window?.let { window ->
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.navigationBars())
                controller.hide(WindowInsetsCompat.Type.statusBars())
            }
            Unit
        }
    }
    val currentOnExit by rememberUpdatedState(onExit)
    val lifecycleOwner = LocalLifecycleOwner.current
    val preferences = remember(context) { AppPreferences(context) }
    val globalDefaults by preferences.settingsSnapshot.collectAsState(initial = SettingsSnapshot())
    val overlayDefaults by preferences.overlayLayoutSnapshot.collectAsState(initial = OverlayLayoutSnapshot())
    val gamepadBindingsByPad by preferences.gamepadBindingsByPad.collectAsState(initial = emptyMap())
    val floatingQuickActionsEnabled by preferences.floatingQuickActionsEnabled.collectAsState(initial = false)
    val persistedFloatingQuickSavePosition by preferences.floatingQuickSavePosition.collectAsState(
        initial = AppPreferences.DEFAULT_FLOATING_QUICK_SAVE_POSITION_X to
            AppPreferences.DEFAULT_FLOATING_QUICK_SAVE_POSITION_Y
    )
    val persistedFloatingQuickLoadPosition by preferences.floatingQuickLoadPosition.collectAsState(
        initial = AppPreferences.DEFAULT_FLOATING_QUICK_LOAD_POSITION_X to
            AppPreferences.DEFAULT_FLOATING_QUICK_LOAD_POSITION_Y
    )
    val orientationLockPreference by preferences.orientationLock.collectAsState(initial = null)
    val emulationAllowsBothOrientations by preferences.emulationAllowsBothOrientations.collectAsState(
        initial = null
    )
    val effectiveGamepadBindingsByPad = if (uiState.gameSettingsProfileActive) {
        com.sbro.emucorea.data.GamepadBindingRules.merge(gamepadBindingsByPad, uiState.gamepadBindingsByPad)
    } else {
        gamepadBindingsByPad
    }
    val gamepadActions = remember { GamepadManager.mappableButtonActions() }
    val scope = rememberCoroutineScope()
    val achievementsRepository = remember(context) { RetroAchievementsRepository.get(context) }
    var achievementUnlockBanner by remember { mutableStateOf<RetroAchievementsEvent?>(null) }
    LaunchedEffect(Unit) { achievementsRepository.ensureInitialized() }
    // Achievements are earned only while the game moves on. When it stops, one more look takes what is left.
    val gameMovesOn = uiState.isRunning && !uiState.isPaused
    LaunchedEffect(gameMovesOn) {
        do {
            withContext(Dispatchers.IO) {
                // Shown from here: what was polled is gone from the core, even if the game is paused meanwhile.
                runCatching { achievementsRepository.pollEvents() }.getOrDefault(emptyList())
                    .lastOrNull { it.isAchievementUnlock || it.type == "game_loaded" }
                    ?.let { achievementUnlockBanner = it }
            }
            delay(800L)
        } while (gameMovesOn)
    }
    LaunchedEffect(achievementUnlockBanner) {
        if (achievementUnlockBanner != null) {
            delay(5_000L)
            achievementUnlockBanner = null
        }
    }
    val swapDiscPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(viewModel::swapDisc)
    }
    val rootCutoutPadding = WindowInsets.displayCutout.asPaddingValues()
    // The option only insets the emulated picture; touch controls and app overlays
    // always keep clear of the cutout, exactly like the rest of the UI.
    val gameCutoutPadding = if (globalDefaults.respectDisplayCutout) {
        rootCutoutPadding
    } else {
        PaddingValues(0.dp)
    }
    val rootNavPadding = steadyBarsPadding(WindowInsets.navigationBars)
    val overlayLeftSafeInset = maxOf(
        rootCutoutPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
        rootNavPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
    )
    val overlayRightSafeInset = maxOf(
        rootCutoutPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
        rootNavPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
    )
    val overlayHorizontalSafeInset = maxOf(overlayLeftSafeInset, overlayRightSafeInset)
    val overlayTopSafeInset = maxOf(
        rootCutoutPadding.calculateTopPadding(),
        rootNavPadding.calculateTopPadding()
    )
    val overlayBottomSafeInset = maxOf(
        rootCutoutPadding.calculateBottomPadding(),
        rootNavPadding.calculateBottomPadding()
    )

    LocalConfiguration.current
    val view = LocalView.current
    UnbufferedGameInput(enabled = uiState.fastControlResponse)
    var showExitDialog by remember { mutableStateOf(false) }
    var exitDispatched by remember { mutableStateOf(false) }
    var showQuickSaveDialog by remember { mutableStateOf(false) }
    var showQuickLoadDialog by remember { mutableStateOf(false) }
    var floatingQuickSavePosition by remember { mutableStateOf<Offset?>(null) }
    var floatingQuickLoadPosition by remember { mutableStateOf<Offset?>(null) }
    var showAutoSaveLoadDialog by remember { mutableStateOf(false) }
    var showControlsEditor by remember { mutableStateOf(false) }
    var showGamepadMappingDialog by remember { mutableStateOf(false) }
    var showKeyboardMouseSettingsDialog by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    // The game was running when the guide was asked for: it stops first and goes on afterwards.
    var guidePauses by remember { mutableStateOf(false) }
    var pendingGamepadActionId by remember { mutableStateOf<String?>(null) }
    var pendingGamepadPadIndex by rememberSaveable { mutableIntStateOf(0) }
    var selectedGamepadPadIndex by rememberSaveable { mutableIntStateOf(0) }
    var showOverlayShortcut by remember { mutableStateOf(false) }
    var resumeAfterEditor by remember { mutableStateOf(false) }
    var lastTapTimestamp by remember { mutableLongStateOf(0L) }
    var lastTapX by remember { mutableFloatStateOf(0f) }
    var lastTapY by remember { mutableFloatStateOf(0f) }
    val connectedGamepadCount by GamepadManager.connectedGamepadCountState.collectAsState()
    val gamepadConnected = connectedGamepadCount > 0
    val keyboardMouseConnection by KeyboardMouseManager.connection.collectAsState()
    val keyboardMouseOverride by viewModel.keyboardMouseOverride.collectAsState()
    val globalKeyboardMouseSettings by KeyboardMouseManager.globalSettings.collectAsState()
    val keyboardConnected = keyboardMouseConnection.keyboardConnected
    val mouseConnected = keyboardMouseConnection.mouseConnected
    val touchPadIndex = GamepadManager.resolveTouchPadIndex()
    val overlayPadIndex = touchPadIndex ?: 0
    val currentOverlayPadIndex by rememberUpdatedState(overlayPadIndex)
    val gyroStickSent = remember { PadKeyEmitCache() }
    val gyroController = remember(context) {
        AndroidGyroscopeInput(context) { emittedMode, x, y ->
            val targetRightStick = emittedMode == AppPreferences.GYRO_MODE_AIM
            updateAnalogStick(
                x = x,
                y = y,
                upKey = if (targetRightStick) PadKey.RIGHT_STICK_UP else PadKey.LEFT_STICK_UP,
                rightKey = if (targetRightStick) PadKey.RIGHT_STICK_RIGHT else PadKey.LEFT_STICK_RIGHT,
                downKey = if (targetRightStick) PadKey.RIGHT_STICK_DOWN else PadKey.LEFT_STICK_DOWN,
                leftKey = if (targetRightStick) PadKey.RIGHT_STICK_LEFT else PadKey.LEFT_STICK_LEFT,
                sent = gyroStickSent,
                onPadInput = { key, range, pressed -> viewModel.onPadInput(currentOverlayPadIndex, key, range, pressed) }
            )
        }
    }
    DisposableEffect(
        lifecycleOwner,
        uiState.isRunning,
        uiState.gyroMode,
        uiState.gyroSensitivity,
        uiState.gyroSmoothing,
        uiState.gyroInvertX,
        uiState.gyroInvertY
    ) {
        fun startGyro() {
            if (uiState.isRunning && uiState.gyroMode != AppPreferences.GYRO_MODE_OFF) {
                gyroController.start(
                    mode = uiState.gyroMode,
                    sensitivityPercent = uiState.gyroSensitivity,
                    smoothingPercent = uiState.gyroSmoothing,
                    invertX = uiState.gyroInvertX,
                    invertY = uiState.gyroInvertY
                )
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> startGyro()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> gyroController.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) startGyro()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            gyroController.stop()
        }
    }
    var showGamepadIndicator by remember { mutableStateOf(gamepadConnected) }

    val tvUiEnabled = LocalTvUiEnvironment.current.enabled
    val secondDisplaySession = remember(gamePath) { SecondaryDisplaySession() }
    val companionSettings by preferences.companionDisplaySettings.collectAsState(initial = CompanionDisplaySettings())
    val companionDisplay = rememberSecondaryDisplay()
    // While the second display shows the touch gamepad, the main overlay steps aside unless kept.
    val companionGamepadTakesOver = secondDisplaySession.gamepadShown && !companionSettings.keepMainOverlay
    val shouldShowOverlay = !tvUiEnabled && uiState.controlsVisible && !companionGamepadTakesOver && (
        touchPadIndex != null || !gamepadConnected || !uiState.hideOverlayOnGamepad
    )
    val swapScreens: (() -> Unit)? = companionDisplay?.let { display ->
        {
            secondDisplaySession.requestedDisplayId =
                if (secondDisplaySession.requestedDisplayId == display.displayId) null else display.displayId
        }
    }
    // "Start games on the second display": move the game over once, when its surface first exists.
    var movedToSecondDisplay by remember(gamePath) { mutableStateOf(false) }
    LaunchedEffect(companionDisplay?.displayId, uiState.isRunning, companionSettings.startOnSecondDisplay, secondDisplaySession.gameplaySurface) {
        val display = companionDisplay ?: return@LaunchedEffect
        if (!movedToSecondDisplay && companionSettings.startOnSecondDisplay && uiState.isRunning &&
            secondDisplaySession.gameplaySurface != null
        ) {
            movedToSecondDisplay = true
            secondDisplaySession.requestedDisplayId = display.displayId
        }
    }
    val toggleMenuClick = rememberDebouncedClick(onClick = { viewModel.toggleMenu() })
    val toggleControlsClick = rememberDebouncedClick(onClick = { viewModel.toggleControlsVisibility() })
    val togglePauseClick = rememberDebouncedClick(onClick = { viewModel.togglePause() })
    val requestQuickSaveClick = rememberDebouncedClick(onClick = {
        if (uiState.confirmSaveLoadActions) {
            showQuickSaveDialog = true
        } else {
            viewModel.quickSave()
        }
    })
    val requestQuickLoadClick = rememberDebouncedClick(onClick = {
        if (uiState.confirmSaveLoadActions) {
            showQuickLoadDialog = true
        } else {
            viewModel.quickLoad()
        }
    })
    val requestAutoSaveLoadClick = rememberDebouncedClick(onClick = { showAutoSaveLoadDialog = true })
    val confirmQuickSaveClick = rememberDebouncedClick(onClick = {
        showQuickSaveDialog = false
        viewModel.quickSave()
    })
    val confirmQuickLoadClick = rememberDebouncedClick(onClick = {
        showQuickLoadDialog = false
        viewModel.quickLoad()
    })
    val confirmAutoSaveLoadClick = rememberDebouncedClick(onClick = {
        showAutoSaveLoadDialog = false
        viewModel.loadAutoSave()
    })
    val dismissQuickSaveClick = rememberDebouncedClick(onClick = { showQuickSaveDialog = false })
    val dismissQuickLoadClick = rememberDebouncedClick(onClick = { showQuickLoadDialog = false })
    val dismissAutoSaveLoadClick = rememberDebouncedClick(onClick = { showAutoSaveLoadDialog = false })
    // A retained emulation destination can be reused for another game. Reset
    // the one-shot exit gate when presenting a fresh confirmation dialog.
    val requestExitClick = rememberDebouncedClick(onClick = {
        if (uiState.isRunning) exitDispatched = false
        showExitDialog = true
    })
    val confirmExitClick = rememberDebouncedClick(onClick = {
        if (exitDispatched) return@rememberDebouncedClick
        exitDispatched = true
        showExitDialog = false
        val completedActivePlayTimeMs = liveState.value.activePlayTimeMs
        viewModel.stopEmulation(onExit = {
            completeEmulationExit(
                activePlayTimeMs = completedActivePlayTimeMs,
                restoreHostUi = restoreHostUi,
                navigateFromEmulation = currentOnExit
            )
        })
    })
    val dismissExitClick = rememberDebouncedClick(onClick = { showExitDialog = false })
    val dismissGamepadMappingDialog: () -> Unit = { showGamepadMappingDialog = false }
    val openGuide: () -> Unit = {
        if (uiState.showMenu || uiState.isPaused) showGuide = true
        else if (uiState.isRunning && !guidePauses) {
            guidePauses = true
            viewModel.togglePause()
        }
    }
    val closeGuide: () -> Unit = {
        showGuide = false
        if (guidePauses) {
            guidePauses = false
            if (uiState.isPaused && !uiState.showMenu) viewModel.togglePause()
        }
    }
    LaunchedEffect(guidePauses, uiState.isPaused) {
        if (!guidePauses || showGuide) return@LaunchedEffect
        if (uiState.isPaused) showGuide = true
        else {
            // Achievements in Hardcore mode may forbid a pause for a while.
            kotlinx.coroutines.delay(1500)
            guidePauses = false
        }
    }
    val dismissGamepadMappingDialogClick = rememberDebouncedClick(onClick = dismissGamepadMappingDialog)
    val sessionRestoredUnavailableMessage = stringResource(R.string.emulation_session_restored_unavailable)
    val gamepadUiActive = uiState.showMenu ||
        showControlsEditor ||
        showExitDialog ||
        showQuickSaveDialog ||
        showQuickLoadDialog ||
        showAutoSaveLoadDialog ||
        showGamepadMappingDialog ||
        showKeyboardMouseSettingsDialog ||
        showGuide ||
        pendingGamepadActionId != null

    BackHandler(enabled = true) {
        when (resolveEmulationBackAction(uiState.backButtonExitsGame)) {
            EmulationBackAction.OpenGameMenu -> toggleMenuClick()
            EmulationBackAction.RequestExit -> requestExitClick()
        }
    }

    ProvideGamepadMenuAction(onMenu = toggleMenuClick)
    ProvideGamepadUiNavigation(
        enabled = gamepadUiActive,
        onBack = {
            when {
                pendingGamepadActionId != null -> {
                    pendingGamepadActionId = null
                    true
                }
                showGamepadMappingDialog -> {
                    dismissGamepadMappingDialog()
                    true
                }
                showKeyboardMouseSettingsDialog -> {
                    showKeyboardMouseSettingsDialog = false
                    true
                }
                showQuickLoadDialog -> {
                    showQuickLoadDialog = false
                    true
                }
                showAutoSaveLoadDialog -> {
                    showAutoSaveLoadDialog = false
                    true
                }
                showQuickSaveDialog -> {
                    showQuickSaveDialog = false
                    true
                }
                showExitDialog -> {
                    showExitDialog = false
                    true
                }
                showControlsEditor -> {
                    showControlsEditor = false
                    true
                }
                uiState.showMenu -> {
                    toggleMenuClick()
                    true
                }
                else -> false
            }
        }
    )

    LaunchedEffect(restoredAfterProcessDeath) {
        if (!restoredAfterProcessDeath) return@LaunchedEffect
        Toast.makeText(
            context,
            sessionRestoredUnavailableMessage,
            Toast.LENGTH_LONG
        ).show()
        if (!exitDispatched) {
            exitDispatched = true
            completeEmulationExit(
                activePlayTimeMs = 0L,
                restoreHostUi = restoreHostUi,
                navigateFromEmulation = currentOnExit
            )
        }
    }

    val emulationOrientation: Int? = when {
        orientationLockPreference == null || emulationAllowsBothOrientations == null -> null
        tvUiEnabled -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        orientationLockPreference == AppPreferences.ORIENTATION_LOCK_PORTRAIT ->
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        orientationLockPreference == AppPreferences.ORIENTATION_LOCK_LANDSCAPE ->
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        emulationAllowsBothOrientations == true -> ActivityInfo.SCREEN_ORIENTATION_SENSOR
        else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    if (emulationOrientation != null) {
        DisposableEffect(activity, mainActivity, orientationToken, originalRequestedOrientation, emulationOrientation) {
            if (mainActivity != null) {
                mainActivity.setOrientationOverride(orientationToken, emulationOrientation)
            } else {
                activity?.requestedOrientation = emulationOrientation
            }
            activity?.window?.let { window ->
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
            onDispose {
                restoreHostUi()
            }
        }
    }

    DisposableEffect(lifecycleOwner, context, showControlsEditor, uiState.showMenu) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START,
                Lifecycle.Event.ON_RESUME -> {
                    if (!showControlsEditor && !uiState.showMenu) {
                        viewModel.onHostForegrounded()
                    }
                }

                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    val activity = context as? android.app.Activity
                    if (showControlsEditor || activity?.isChangingConfigurations == true) {
                        return@LifecycleEventObserver
                    }
                    viewModel.onHostBackgrounded()
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(
        gamePath,
        bootSmokeProbe,
        autotestMode,
        rendererOverride,
        restoredAfterProcessDeath
    ) {
        if (restoredAfterProcessDeath) return@LaunchedEffect
        viewModel.startEmulation(
            path = gamePath,
            slotToLoad = saveSlot,
            bootSmokeProbe = bootSmokeProbe,
            autotestMode = autotestMode,
            rendererOverride = rendererOverride
        )
    }

    LaunchedEffect(gamepadConnected, keyboardConnected, mouseConnected, uiState.showMenu) {
        val anyConnected = gamepadConnected || keyboardConnected || mouseConnected
        if (!anyConnected || uiState.showMenu) {
            if (showGamepadIndicator) {
                delay(700.milliseconds)
                val stillDisconnected =
                    !(gamepadConnected || keyboardConnected || mouseConnected) &&
                        !uiState.showMenu
                if (stillDisconnected) showGamepadIndicator = false
            }
            return@LaunchedEffect
        }
        showGamepadIndicator = true
        delay(5000.milliseconds)
        showGamepadIndicator = false
    }

    LaunchedEffect(showOverlayShortcut, uiState.showMenu) {
        if (uiState.showMenu) {
            showOverlayShortcut = false
        } else if (showOverlayShortcut) {
            delay(2200.milliseconds)
            showOverlayShortcut = false
        }
    }

    LaunchedEffect(showControlsEditor) {
        if (showControlsEditor && !uiState.isPaused) {
            resumeAfterEditor = true
            viewModel.togglePause()
        } else if (!showControlsEditor && resumeAfterEditor && uiState.isPaused) {
            resumeAfterEditor = false
            viewModel.togglePause()
        }
    }

    DisposableEffect(pendingGamepadActionId) {
        val actionId = pendingGamepadActionId
        if (actionId != null) {
            GamepadManager.startBindingCapture(pendingGamepadPadIndex) { keyCode ->
                scope.launch {
                    if (uiState.gameSettingsProfileActive) {
                        val currentBindings = uiState.gamepadBindingsByPad.toMutableMap()
                        val padBindings = currentBindings[pendingGamepadPadIndex].orEmpty().toMutableMap()
                        currentBindings[pendingGamepadPadIndex] =
                            com.sbro.emucorea.data.GamepadBindingRules.assign(padBindings, actionId, keyCode)
                        viewModel.setGamepadBindingsByPad(currentBindings)
                    } else {
                        preferences.setGamepadBinding(pendingGamepadPadIndex, actionId, keyCode)
                    }
                }
                pendingGamepadActionId = null
            }
        }
        onDispose {
            GamepadManager.cancelBindingCapture()
        }
    }

    // Stick feel and gamepad hotkeys live in their own preferences (the settings snapshot is full).
    val controlPreferences = remember(context) { AppPreferences(context) }
    val floatingLeftStick by controlPreferences.touchStickFloatingLeft.collectAsState(initial = false)
    val floatingRightStick by controlPreferences.touchStickFloatingRight.collectAsState(initial = false)
    val touchStickDeadzone by controlPreferences.touchStickDeadzone.collectAsState(initial = AppPreferences.DEFAULT_TOUCH_STICK_DEADZONE)
    val touchStickResponse by controlPreferences.touchStickResponse.collectAsState(initial = AppPreferences.TOUCH_STICK_RESPONSE_LINEAR)
    val touchStickSnap8 by controlPreferences.touchStickSnap8.collectAsState(initial = false)
    // A game's own feel (Game manager → Controls) wins over the app settings.
    val gameControlFeel by com.sbro.emucorea.data.InputRemapRepository.activeFeel.collectAsState()
    val touchStickFeel = remember(gameControlFeel, floatingLeftStick, floatingRightStick, touchStickDeadzone, touchStickResponse, touchStickSnap8) {
        gameControlFeel?.let { TouchStickFeel(it.floatingLeft, it.floatingRight, it.deadzonePercent, it.response, it.snap8) }
            ?: TouchStickFeel(floatingLeftStick, floatingRightStick, touchStickDeadzone, touchStickResponse, touchStickSnap8)
    }
    SideEffect { TouchStickFeel.current = touchStickFeel }
    // Here, not in the overlay: the overlay goes away for the menu and the controls editor, and would
    // load the skin again, first showing the ordinary controls, each time it comes back.
    val controlSkin = com.sbro.emucorea.ui.common.rememberAppliedControlSkin()
    val hotkeysEnabled by controlPreferences.gamepadHotkeysEnabled.collectAsState(initial = false)
    val hotkeys by controlPreferences.gamepadHotkeys.collectAsState(initial = AppPreferences.DEFAULT_HOTKEYS)
    LaunchedEffect(hotkeysEnabled, hotkeys) { GamepadManager.setHotkeys(hotkeysEnabled, hotkeys) }
    DisposableEffect(Unit) { onDispose { GamepadManager.setHotkeys(false, emptyMap()) } }

    val currentOpenGuide by rememberUpdatedState(openGuide)
    LaunchedEffect(uiState.confirmSaveLoadActions) {
        GamepadManager.gamepadShortcutActions.collect { action ->
            when (action.actionId) {
                GamepadManager.ACTION_QUICK_SAVE -> {
                    if (uiState.confirmSaveLoadActions) {
                        showQuickSaveDialog = true
                    } else {
                        viewModel.quickSave()
                    }
                }
                GamepadManager.ACTION_QUICK_LOAD -> {
                    if (uiState.confirmSaveLoadActions) {
                        showQuickLoadDialog = true
                    } else {
                        viewModel.quickLoad()
                    }
                }
                GamepadManager.ACTION_PAUSE -> viewModel.togglePause()
                GamepadManager.ACTION_OPEN_MENU -> viewModel.toggleMenu()
                GamepadManager.ACTION_OPEN_GUIDE -> currentOpenGuide()
            }
        }
    }

    LaunchedEffect(gamepadUiActive) {
        GamepadManager.setEmulationInputEnabled(!gamepadUiActive)
    }

    DisposableEffect(touchPadIndex, shouldShowOverlay, uiState.showMenu, showControlsEditor) {
        val activeTouchPadIndex = touchPadIndex?.takeIf {
            shouldShowOverlay && !uiState.showMenu && !showControlsEditor
        }
        onDispose {
            activeTouchPadIndex?.let(EmulatorBridge::resetPadState)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            GamepadManager.setEmulationInputEnabled(false)
            viewModel.stopEmulation()
        }
    }

    DisposableEffect(uiState.keepScreenOn) {
        val previousValue = view.keepScreenOn
        view.keepScreenOn = uiState.keepScreenOn
        onDispose {
            view.keepScreenOn = previousValue
        }
    }

    val nativeDisplayDrawRect by produceState<FloatArray?>(
        initialValue = null,
        key1 = uiState.isRunning
    ) {
        if (!uiState.isRunning) return@produceState
        while (true) {
            val next = runCatching { NativeApp.getDisplayDrawRect() }
                .getOrNull()
                ?.takeIf { it.size >= 4 && it[2] > it[0] && it[3] > it[1] }
            val current = value
            // Only publish actual changes: a fresh array every poll would
            // recompose the whole screen several times per second, which makes
            // the side artwork visibly jitter over the emulated image.
            if (next == null) {
                if (current != null) value = null
            } else if (current == null || !current.contentEquals(next)) {
                value = next
            }
            delay(100.milliseconds)
        }
    }

    val surfaceViewHolder = remember { arrayOfNulls<SurfaceView>(1) }

    // The SurfaceView surface can be torn down by an activity transition or a
    // fast orientation change and never come back, which leaves a running game
    // on a black screen. Rebind the last known Surface when possible; otherwise
    // reset the view so the platform creates a fresh Surface, and recreate the
    // host view as a last resort.
    LaunchedEffect(uiState.isRunning, presentationSurfaceGeneration) {
        if (!uiState.isRunning) return@LaunchedEffect
        var missingSinceNanos = 0L
        while (true) {
            delay(1000)
            val resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!resumed || EmulatorBridge.isPresentationSurfaceAttached()) {
                missingSinceNanos = 0L
                continue
            }
            val now = System.nanoTime()
            if (missingSinceNanos == 0L) missingSinceNanos = now
            if (now - missingSinceNanos < 2_000_000_000L) continue
            missingSinceNanos = 0L
            if (EmulatorBridge.rebindPresentationSurface()) continue
            val surfaceView = surfaceViewHolder[0]
            if (surfaceView != null && surfaceView.isAttachedToWindow &&
                surfaceView.width > 0 && surfaceView.height > 0
            ) {
                android.util.Log.i("EmulationScreen", "Presentation surface missing; resetting SurfaceView")
                surfaceView.visibility = android.view.View.INVISIBLE
                surfaceView.post { surfaceView.visibility = android.view.View.VISIBLE }
            } else {
                EmulatorBridge.requestPresentationSurfaceRebuild()
            }
        }
    }

    val quickDockTapGuard = remember { QuickDockTapGuard() }
    Box(modifier = Modifier.fillMaxSize().closeQuickDockOnOutsideTap(quickDockTapGuard)) {
        // Game surface
        val surfaceGeneration = presentationSurfaceGeneration
        key(surfaceGeneration) {
            GameplaySurface(
                session = secondDisplaySession,
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        surfaceViewHolder[0] = this
                        isClickable = false
                        isFocusable = false
                        isFocusableInTouchMode = false
                        setZOrderOnTop(false)
                        setZOrderMediaOverlay(false)
                        holder.setFormat(PixelFormat.OPAQUE)
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                try { EmulatorBridge.onSurfaceCreated(surfaceGeneration) } catch (_: Exception) { }
                            }

                            override fun surfaceChanged(
                                holder: SurfaceHolder,
                                format: Int,
                                width: Int,
                                height: Int
                            ) {
                                try {
                                    EmulatorBridge.onSurfaceChanged(
                                        holder.surface,
                                        width,
                                        height,
                                        surfaceGeneration
                                    )
                                } catch (_: Exception) { }
                            }

                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                try { EmulatorBridge.onSurfaceDestroyed(surfaceGeneration) } catch (_: Exception) { }
                            }
                        })
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(gameCutoutPadding)
                    .pointerInteropFilter { event ->
                        if (!showControlsEditor && !uiState.showMenu && event.actionMasked == MotionEvent.ACTION_DOWN) {
                            val timestamp = event.eventTime
                            val dx = event.x - lastTapX
                            val dy = event.y - lastTapY
                            val distanceSquared = (dx * dx) + (dy * dy)
                            val isDoubleTap = timestamp - lastTapTimestamp in 40L..300L && distanceSquared <= 14400f
                            if (isDoubleTap) {
                                showOverlayShortcut = true
                                lastTapTimestamp = 0L
                            } else {
                                lastTapTimestamp = timestamp
                                lastTapX = event.x
                                lastTapY = event.y
                            }
                        }
                        false
                    }
            )
        }

        val companionStickSent = remember { PadKeyEmitCache() }
        RecomposeScope {
        // Without a second screen nothing here may follow the values that change every second.
        val shownThere = if (companionDisplay != null) liveState.value else uiState
        SecondDisplayHost(
            session = secondDisplaySession,
            active = uiState.isRunning,
            game = CompanionGame(
                title = uiState.currentGameTitle.ifBlank { uiState.currentGameSubtitle },
                artwork = uiState.currentGameCoverPath,
                paused = uiState.isPaused,
                timePlayed = stringResource(R.string.emulation_play_time_badge, formatPlayTime(shownThere.activePlayTimeMs)),
                // The figure is formatted for the device locale, so "59,9" is as common as "59.9".
                fps = shownThere.fps.takeIf { it.replace(',', '.').toFloatOrNull()?.let { value -> value > 0f } == true },
                speedPercent = shownThere.speedPercent.toInt(),
                slot = uiState.currentSlot
            ),
            actions = CompanionActions(
                pause = togglePauseClick,
                openMenu = toggleMenuClick,
                exit = requestExitClick,
                save = requestQuickSaveClick,
                load = requestQuickLoadClick,
                toggleControls = toggleControlsClick,
                controlsVisible = uiState.controlsVisible,
                changeSlot = viewModel::setSlot,
                toggleSound = { viewModel.setAudioMuted(!uiState.audioMuted) },
                audioMuted = uiState.audioMuted,
                toggleSpeed = viewModel::toggleFrameLimit,
                speedLimited = uiState.frameLimitEnabled,
                swapScreens = swapScreens
            ),
            onPerformanceRequested = viewModel::setCompanionPerformanceRequested,
            input = CompanionInput(
                rightStick = { x, y ->
                    updateAnalogStick(
                        x = x, y = y,
                        upKey = PadKey.RIGHT_STICK_UP, rightKey = PadKey.RIGHT_STICK_RIGHT,
                        downKey = PadKey.RIGHT_STICK_DOWN, leftKey = PadKey.RIGHT_STICK_LEFT,
                        sent = companionStickSent,
                        onPadInput = { key, range, pressed -> viewModel.onPadInput(currentOverlayPadIndex, key, range, pressed) }
                    )
                },
                padKey = { key, pressed -> viewModel.onPadInput(currentOverlayPadIndex, key, 0, pressed) },
                loadSlots = viewModel::companionSaveSlots,
                selectSlot = viewModel::setSlot,
                save = viewModel::quickSave,
                load = viewModel::quickLoad,
                slotsRevision = uiState.currentSlotLastModified
            ),
            gamepad = {
                if (controlSkin.loaded) CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr,
                    LocalDensity provides ownSizeDensity(),
                    com.sbro.emucorea.ui.common.LocalControlSkin provides controlSkin.bitmaps,
                    LocalTouchStickFeel provides touchStickFeel
                ) {
                    SecondDisplayTouchZone(
                        modifier = Modifier.fillMaxSize(),
                        padIndex = currentOverlayPadIndex,
                        uiState = uiState,
                        scaleFactor = uiState.overlayScale / 100f,
                        onToggleLeftInputMode = viewModel::toggleLeftInputMode,
                        onPadInput = viewModel::onPadInput,
                        showPlayerLabel = false
                    )
                }
            }
        )
        }

        // SurfaceView can retain the previous game's final buffer across a fast restart.
        // Keep it covered until the new renderer publishes its first authoritative draw rect.
        if (nativeDisplayDrawRect == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            )
        }

        EmulationSideArtworkOverlay(
            artwork = globalDefaults.emulationSideArtwork,
            revision = globalDefaults.emulationSideArtworkRevision,
            aspectRatioMode = uiState.aspectRatio,
            nativeDrawRect = nativeDisplayDrawRect,
            modifier = Modifier.fillMaxSize(),
            dimPercent = globalDefaults.emulationSideArtworkDim
        )

        // The menu is removed from composition while it is closed. Keep its
        // saveable state (selected tab and per-tab scroll positions) so opening
        // it again resumes exactly where the player left it.
        val gameMenuStateHolder = rememberSaveableStateHolder()

        if (!showControlsEditor) {
        // Top systemic gamepad overlay.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, start = overlayHorizontalSafeInset, end = overlayHorizontalSafeInset),
            contentAlignment = Alignment.TopCenter
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Connected input indicators
                AnimatedVisibility(
                    visible = (gamepadConnected || keyboardConnected || mouseConnected) &&
                        !uiState.showMenu &&
                        showGamepadIndicator,
                    enter = fadeIn(tween(300)),
                    exit = fadeOut(tween(300))
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (gamepadConnected) {
                            ConnectedInputBadge(
                                icon = Icons.Rounded.Gamepad,
                                contentDescription = stringResource(R.string.gamepad_connected),
                                active = true
                            )
                        }
                        if (keyboardConnected) {
                            ConnectedInputBadge(
                                icon = Icons.Rounded.Keyboard,
                                contentDescription =
                                    stringResource(R.string.settings_keyboard_connected),
                                active = true
                            )
                        }
                        if (mouseConnected) {
                            ConnectedInputBadge(
                                icon = Icons.Rounded.Mouse,
                                contentDescription =
                                    stringResource(R.string.settings_mouse_connected),
                                active = true
                            )
                        }
                    }
                }

            }
        }

        // The native core owns performance statistics when its OSD is enabled.
        // Toast notifications
        AnimatedVisibility(
            visible = showOverlayShortcut && !uiState.showMenu && !showControlsEditor,
            enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.88f, animationSpec = tween(180)),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.88f, animationSpec = tween(160)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = overlayTopSafeInset + 12.dp)
        ) {
            Surface(
                onClick = {
                    showOverlayShortcut = false
                    toggleMenuClick()
                },
                shape = neonShape(18.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = stringResource(R.string.emulation_settings),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        RecomposeScope {
        val toastMessage = liveState.value.toastMessage?.takeUnless { message ->
            launchedFromXmb && (message == "saved" || message == "loaded")
        }
        AnimatedVisibility(
            visible = toastMessage != null,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.85f, animationSpec = tween(150)),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.85f, animationSpec = tween(150)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 48.dp, start = overlayHorizontalSafeInset, end = overlayHorizontalSafeInset)
                .zIndex(40f)
        ) {
            val message = when (toastMessage) {
                "saved" -> stringResource(R.string.emulation_saved)
                "save_failed" -> stringResource(R.string.emulation_save_failed)
                "loaded" -> stringResource(R.string.emulation_loaded)
                "load_failed" -> stringResource(R.string.emulation_load_failed)
                "launch_failed" -> stringResource(R.string.emulation_launch_failed)
                "launch_path_error" -> stringResource(R.string.emulation_launch_path_error)
                "disc_swap_success" -> stringResource(R.string.emulation_swap_disc_success)
                "disc_swap_failed" -> stringResource(R.string.emulation_swap_disc_failed)
                "disc_swap_invalid" -> stringResource(R.string.emulation_swap_disc_invalid)
                else -> ""
            }
            Box(
                modifier = Modifier
                    .clip(neonShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                            )
                        )
                    )
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
        }

        // RetroAchievements banner: session notification and achievement unlocks
        achievementUnlockBanner?.let { banner ->
            val isGameLoaded = banner.type == "game_loaded"
            val accent = if (isGameLoaded) Color(0xFF7DDFA8) else Color(0xFFFFD35A)
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { height -> -height },
                exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { height -> -height },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(
                        top = overlayTopSafeInset + 18.dp,
                        start = overlayHorizontalSafeInset + 12.dp,
                        end = overlayHorizontalSafeInset
                    )
                    .zIndex(41f)
            ) {
                Surface(
                    onClick = { achievementUnlockBanner = null },
                    shape = neonShape(18.dp),
                    color = Color(0xF214151A),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    shadowElevation = 12.dp,
                    modifier = Modifier.widthIn(min = 300.dp, max = 430.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(neonShape(14.dp))
                                .background(accent.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (banner.badgeUrl.isNotBlank()) {
                                AsyncImage(
                                    model = banner.badgeUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(neonShape(14.dp))
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isGameLoaded) {
                                        "RetroAchievements"
                                    } else {
                                        stringResource(R.string.achievements_title)
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = accent,
                                    maxLines = 1
                                )
                                if (!isGameLoaded && banner.points > 0) {
                                    RaBadge(
                                        text = stringResource(R.string.achievements_points_badge, banner.points),
                                        containerColor = accent.copy(alpha = 0.18f),
                                        contentColor = accent
                                    )
                                }
                            }
                            Text(
                                text = if (isGameLoaded) {
                                    stringResource(R.string.achievements_game_loaded, banner.title)
                                } else {
                                    banner.title
                                },
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (banner.description.isNotBlank()) {
                                Text(
                                    text = banner.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Cover the picture and intercept taps while the core is restoring a state.
        AnimatedVisibility(
            visible = (uiState.isActionInProgress && uiState.actionLabel?.startsWith("loading") == true) || uiState.statusMessage == "status_loading_state",
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (!launchedFromXmb) {
                    Column(
                        modifier = Modifier
                            .clip(neonShape(24.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                            .padding(horizontal = 32.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 4.dp
                        )
                        Text(
                            text = stringResource(R.string.emulation_status_loading_state),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !launchedFromXmb &&
                uiState.statusMessage != null &&
                !uiState.isActionInProgress &&
                uiState.statusMessage != "status_loading_state",
            enter = fadeIn(tween(250)) + scaleIn(initialScale = 0.9f, animationSpec = tween(250)),
            exit = fadeOut(tween(200)) + scaleOut(targetScale = 0.9f, animationSpec = tween(200)),
            modifier = Modifier
                .align(Alignment.Center)
        ) {
            val statusText = when (uiState.statusMessage) {
                "status_preparing" -> stringResource(R.string.emulation_status_preparing)
                "status_loading_game" -> stringResource(R.string.emulation_status_loading_game)
                "status_starting_core" -> stringResource(R.string.emulation_status_starting_core)
                "status_waiting_vm" -> stringResource(R.string.emulation_status_waiting_vm)
                "status_running" -> stringResource(R.string.emulation_status_running)
                "status_applying_config" -> stringResource(R.string.emulation_status_applying_config)
                "status_saving" -> stringResource(R.string.emulation_status_saving)
                "status_loading_state" -> stringResource(R.string.emulation_status_loading_state)
                else -> ""
            }
            val isRunningStatus = uiState.statusMessage == "status_running"
            Box(
                modifier = Modifier
                    .clip(neonShape(18.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = if (isRunningStatus) listOf(
                                Color(0xFF50D9A0).copy(alpha = 0.85f),
                                Color(0xFF3ABB88).copy(alpha = 0.85f)
                            ) else listOf(
                                Color.Black.copy(alpha = 0.7f),
                                Color.Black.copy(alpha = 0.55f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = if (isRunningStatus) Color(0xFF50D9A0).copy(alpha = 0.4f)
                                else Color.White.copy(alpha = 0.12f),
                        shape = neonShape(18.dp)
                    )
                    .padding(horizontal = 28.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!isRunningStatus) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White.copy(alpha = 0.85f),
                            strokeWidth = 2.dp
                        )
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp
                        ),
                        color = Color.White
                    )
                }
            }
        }

        val hasPerformanceText by remember { derivedStateOf { liveState.value.performanceOverlayText.isNotBlank() } }
        val showPerformanceHud = uiState.showFps &&
            !uiState.showMenu &&
            !showControlsEditor &&
            (uiState.fpsOverlayMode == FPS_OVERLAY_MODE_SIMPLE || hasPerformanceText)
        AnimatedVisibility(
            visible = showPerformanceHud,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(uiState.fpsOverlayCorner.toOverlayAlignment())
                .absolutePadding(
                    left = if (uiState.fpsOverlayCorner.isRightOverlayCorner()) 0.dp else overlayHorizontalSafeInset + 12.dp,
                    top = if (uiState.fpsOverlayCorner.isTopOverlayCorner()) overlayTopSafeInset + 12.dp else 0.dp,
                    right = if (uiState.fpsOverlayCorner.isRightOverlayCorner()) overlayHorizontalSafeInset + 12.dp else 0.dp,
                    bottom = if (uiState.fpsOverlayCorner.isBottomOverlayCorner()) overlayBottomSafeInset + 12.dp else 0.dp
                )
                .zIndex(30f)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, LocalDensity provides ownSizeDensity()) {
            if (uiState.fpsOverlayMode == FPS_OVERLAY_MODE_SIMPLE) {
                SimpleFpsCounter(
                    fps = liveState.value.fps,
                    speedLevel = liveState.value.speedLevel,
                    fontScale = uiState.fpsOverlayScale / 100f
                )
            } else {
                SystemPerformanceHud(
                    speedLevel = liveState.value.speedLevel,
                    text = liveState.value.performanceOverlayText,
                    fixedHeaderLine = liveState.value.performanceOverlayHeader,
                    isRightCorner = uiState.fpsOverlayCorner.isRightOverlayCorner(),
                    fontScale = uiState.fpsOverlayScale / 100f,
                    metricsMask = uiState.fpsOverlayMetrics
                )
            }
            }
        }

        AnimatedVisibility(
            visible = uiState.transportMode != EmulationTransportMode.None &&
                !uiState.showMenu &&
                !showControlsEditor,
            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.94f, animationSpec = tween(120)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = overlayTopSafeInset + 14.dp)
                .zIndex(32f)
        ) {
            TransportStatusOverlay(uiState.transportMode)
        }

        // Idle dimming is shared by the on-screen controls and the game-menu edge handle, so it is
        // hoisted out of the overlay block; touching either one wakes both.
        val globalAutoDimSeconds by controlPreferences.overlayAutoDimSeconds.collectAsState(initial = AppPreferences.DEFAULT_OVERLAY_AUTO_DIM_SECONDS)
        val globalDimOpacity by controlPreferences.overlayDimOpacity.collectAsState(initial = AppPreferences.DEFAULT_OVERLAY_DIM_OPACITY)
        val autoDimSeconds = gameControlFeel?.autoDimSeconds ?: globalAutoDimSeconds
        val dimOpacity = gameControlFeel?.dimOpacity ?: globalDimOpacity
        // Every pointer event on the overlay stamps a time here. It is never read in composition and costs
        // no state write and no coroutine per pointer move (OverlayAutoDim).
        val autoDim = remember { OverlayAutoDim() }
        // Read only inside draw lambdas: dimming and waking redraw the controls without recomposing the screen.
        val dimFactor = remember { Animatable(1f) }
        val currentDimOpacity by rememberUpdatedState(dimOpacity)
        LaunchedEffect(autoDimSeconds) {
            autoDim.run(autoDimSeconds, dimFactor) { currentDimOpacity }
        }
        val dimFactorState = dimFactor.asState()
        val handleDimFactor: () -> Float = remember(shouldShowOverlay) {
            if (shouldShowOverlay) { { dimFactorState.value } } else { { 1f } }
        }
        val gameMenuEdgeHandleOn by controlPreferences.gameMenuEdgeHandle.collectAsState(initial = true)
        // The handle is for a finger: on a TV without a touchscreen it would only cover the game.
        val gameMenuEdgeHandle = gameMenuEdgeHandleOn && touchSettingsShown()
        val gameMenuHandleStyle by controlPreferences.gameMenuHandleStyle.collectAsState(initial = AppPreferences.GAME_MENU_HANDLE_STYLE_PILL)
        val gameMenuHandleSize by controlPreferences.gameMenuHandleSize.collectAsState(initial = AppPreferences.DEFAULT_GAME_MENU_HANDLE_SIZE)
        val gameMenuHandleOpacity by controlPreferences.gameMenuHandleOpacity.collectAsState(initial = AppPreferences.DEFAULT_GAME_MENU_HANDLE_OPACITY)
        val gameMenuHandleLeft by controlPreferences.gameMenuHandleLeft.collectAsState(initial = false)
        val gameMenuHandlePosition by controlPreferences.gameMenuHandlePosition.collectAsState(initial = AppPreferences.DEFAULT_GAME_MENU_HANDLE_POSITION)
        val gameMenuHandleGestures by controlPreferences.gameMenuHandleGestures.collectAsState(initial = AppPreferences.GAME_MENU_HANDLE_GESTURES_TAP_DOCK)
        val gameMenuHandleSkin = rememberGameMenuHandleSkin(controlPreferences.gameMenuHandleSkin.collectAsState(initial = null).value)
        var quickDockOpen by remember { mutableStateOf(false) }
        SideEffect {
            quickDockTapGuard.open = quickDockOpen
            quickDockTapGuard.onClose = { quickDockOpen = false }
        }
        var quickDockTouchNanos by remember { mutableLongStateOf(0L) }
        // The dock closes by itself a few seconds after the last touch, and whenever the menu opens.
        // While the game is paused it stays, so the Resume button is right where the player left it.
        LaunchedEffect(quickDockOpen, quickDockTouchNanos, uiState.isPaused) {
            if (quickDockOpen && !uiState.isPaused) {
                kotlinx.coroutines.delay(QUICK_DOCK_AUTO_CLOSE_MILLIS)
                quickDockOpen = false
            }
        }
        LaunchedEffect(uiState.showMenu, showControlsEditor, gameMenuEdgeHandle) {
            if (uiState.showMenu || showControlsEditor || !gameMenuEdgeHandle) quickDockOpen = false
        }
        val handleOpen: (HandleTarget) -> Unit = { target ->
            when (target) {
                HandleTarget.MENU -> {
                    quickDockOpen = false
                    toggleMenuClick()
                }
                HandleTarget.DOCK -> {
                    quickDockTouchNanos = System.nanoTime()
                    quickDockOpen = !quickDockOpen
                }
            }
        }
        val screenshotSaved = stringResource(R.string.game_screenshot_saved)
        val screenshotFailed = stringResource(R.string.game_screenshot_failed)
        val quickDockConfig by controlPreferences.quickDockActions.collectAsState(initial = com.sbro.emucorea.data.QuickDockConfig.DEFAULT)
        val takeScreenshot: () -> Unit = {
            val surface = secondDisplaySession.gameplaySurface
            val title = uiState.currentGameTitle
            scope.launch {
                // Let the dock fade first; PixelCopy only reads the game surface, but a short
                // pause keeps the feedback after the panel is gone.
                motionDelay(MotionKind.GAME_MENU, 160)
                val saved = surface != null && captureGameScreenshot(context, surface, title)
                Toast.makeText(context, if (saved) screenshotSaved else screenshotFailed, Toast.LENGTH_SHORT).show()
            }
        }
        val quickDockActions = com.sbro.emucorea.data.QuickDockConfig.visible(
            quickDockConfig,
            menuReachableOtherwise = gameMenuHandleGestures != AppPreferences.GAME_MENU_HANDLE_GESTURES_DOCK_ONLY
        ).filter { it != com.sbro.emucorea.data.QuickDockActionId.SWAP_SCREENS || swapScreens != null }.map { id ->
            val paused = uiState.isPaused
            QuickDockAction(
                icon = quickDockIcon(id, paused),
                label = quickDockLabel(id, paused),
                enabled = when (id) {
                    com.sbro.emucorea.data.QuickDockActionId.SCREENSHOT,
                    com.sbro.emucorea.data.QuickDockActionId.GUIDE -> uiState.isRunning
                    else -> true
                },
                active = when (id) {
                    com.sbro.emucorea.data.QuickDockActionId.TURBO -> uiState.transportMode == EmulationTransportMode.FastForward
                    com.sbro.emucorea.data.QuickDockActionId.PAUSE -> paused
                    com.sbro.emucorea.data.QuickDockActionId.CONTROLS -> !uiState.controlsVisible
                    com.sbro.emucorea.data.QuickDockActionId.SWAP_SCREENS -> secondDisplaySession.requestedDisplayId != null
                    else -> false
                },
                onClick = {
                    when (id) {
                        com.sbro.emucorea.data.QuickDockActionId.SAVE -> { quickDockOpen = false; requestQuickSaveClick() }
                        com.sbro.emucorea.data.QuickDockActionId.LOAD -> { quickDockOpen = false; requestQuickLoadClick() }
                        com.sbro.emucorea.data.QuickDockActionId.TURBO ->
                            viewModel.setFastForwardHeld(uiState.transportMode != EmulationTransportMode.FastForward)
                        com.sbro.emucorea.data.QuickDockActionId.SCREENSHOT -> { quickDockOpen = false; takeScreenshot() }
                        com.sbro.emucorea.data.QuickDockActionId.PAUSE -> togglePauseClick()
                        com.sbro.emucorea.data.QuickDockActionId.CONTROLS -> toggleControlsClick()
                        com.sbro.emucorea.data.QuickDockActionId.MENU -> handleOpen(HandleTarget.MENU)
                        com.sbro.emucorea.data.QuickDockActionId.SWAP_SCREENS -> { quickDockOpen = false; swapScreens?.invoke() }
                        com.sbro.emucorea.data.QuickDockActionId.GUIDE -> { quickDockOpen = false; openGuide() }
                    }
                }
            )
        }
        AnimatedVisibility(
            visible = gameMenuEdgeHandle && !uiState.showMenu && !showControlsEditor,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
            // Above the performance stats (30), so the quick dock is never drawn under them; below toasts and the menu.
            modifier = Modifier.fillMaxSize().zIndex(31f)
        ) {
            // The box fills the screen: a fade with a layer would render all of it offscreen over the game.
            Box(Modifier.fillMaxSize().then(fadeWithoutLayer(
                enterMillis = AppMotion.millis(MotionKind.GAME_MENU, 220),
                exitMillis = AppMotion.millis(MotionKind.GAME_MENU, 140)
            ))) {
            GameMenuEdgeHandleHost(
                look = GameMenuHandleLook(
                    style = gameMenuHandleStyle,
                    sizePercent = gameMenuHandleSize,
                    opacityPercent = gameMenuHandleOpacity,
                    left = gameMenuHandleLeft,
                    skin = gameMenuHandleSkin
                ),
                position = gameMenuHandlePosition,
                dimFactor = handleDimFactor,
                contentDescription = stringResource(R.string.game_menu_edge_handle_open),
                onInteraction = autoDim::touch,
                onPositionCommit = { fraction -> scope.launch { controlPreferences.setGameMenuHandlePosition(fraction) } },
                onOpen = { handleOpen(gameMenuHandlePullTarget(gameMenuHandleGestures)) },
                onTap = { handleOpen(gameMenuHandleTapTarget(gameMenuHandleGestures)) },
                dockVisible = quickDockOpen,
                tapGuard = quickDockTapGuard,
                dock = {
                    GameQuickDock(
                        actions = quickDockActions,
                        onInteraction = {
                            quickDockTouchNanos = System.nanoTime()
                            autoDim.touch()
                        }
                    )
                }
            )
            }
        }

        // On-screen controls
        if (shouldShowOverlay && !uiState.showMenu && !showControlsEditor && controlSkin.loaded) {
            val scaleFactor = uiState.overlayScale / 100f
            val overlayOpacity = uiState.overlayOpacity / 100f
            // Applied by each control in its own small layer (LocalOverlayAlpha) instead of one
            // screen-sized offscreen layer over the game.
            val overlayAlpha: () -> Float = remember(overlayOpacity) { { overlayOpacity * dimFactorState.value } }
            // Observes touches on the overlay without consuming them, to wake it from idle dimming.
            // Single player and local multiplayer alike.
            val overlayActivity = Modifier.pointerInput(autoDimSeconds) {
                if (autoDimSeconds <= 0) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        autoDim.touch()
                    }
                }
            }
            // A gamepad is a physical control surface, so its layout must not mirror with
            // the app's RTL locale. The touch hit boxes use absolute screen coordinates;
            // keeping the visual overlay LTR guarantees that visible and logical buttons
            // stay aligned in Arabic, Persian, and every other RTL language.
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Ltr,
                // Their layout has its own scale and must not move when the interface gets larger.
                LocalDensity provides ownSizeDensity(),
                com.sbro.emucorea.ui.common.LocalControlSkin provides controlSkin.bitmaps,
                LocalTouchStickFeel provides touchStickFeel,
                com.sbro.emucorea.ui.common.LocalOverlayAlpha provides overlayAlpha
            ) {
                OnScreenControls(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(20f)
                        .then(overlayActivity),
                    scaleFactor = scaleFactor,
                    stickScaleFactor = uiState.stickScale / 100f,
                    leftStickSensitivity = uiState.leftStickSensitivity / 100f,
                    rightStickSensitivity = uiState.rightStickSensitivity / 100f,
                    invertLeftStick = uiState.invertLeftStick,
                    invertRightStick = uiState.invertRightStick,
                    invertLeftStickHorizontal = uiState.invertLeftStickHorizontal,
                    invertRightStickHorizontal = uiState.invertRightStickHorizontal,
                    rightStickUpToR2 = uiState.gamepadRightStickUpToR2,
                    rightStickDownToL2 = uiState.gamepadRightStickDownToL2,
                    touchscreenRightStick = uiState.touchscreenRightStick,
                    touchscreenRightStickSensitivity = uiState.touchscreenRightStickSensitivity / 100f,
                    touchscreenLeftStick = uiState.touchscreenLeftStick,
                    touchscreenLeftStickSensitivity = uiState.touchscreenLeftStickSensitivity / 100f,
                    touchHaptics = uiState.touchHaptics,
                    touchHapticsPreset = uiState.touchHapticsPreset,
                    touchHapticsStrength = uiState.touchHapticsStrength,
                    visualStyle = uiState.touchControlVisualStyle,
                    pressEffect = uiState.touchControlPressEffect,
                    customControls = uiState.customTouchControls.controls,
                    extendedControls = uiState.isPs1Game,
                    dpadOffset = uiState.dpadOffset,
                    lstickOffset = uiState.lstickOffset,
                    rstickOffset = uiState.rstickOffset,
                    actionOffset = uiState.actionOffset,
                    lbtnOffset = uiState.lbtnOffset,
                    rbtnOffset = uiState.rbtnOffset,
                    centerOffset = uiState.centerOffset,
                    controlLayouts = uiState.controlLayouts,
                    racingMode = uiState.racingMode,
                    stickyButtons = uiState.stickyButtons,
                    stickToggleTarget = uiState.stickToggleTarget,
                    onToggleLeftInputMode = viewModel::toggleLeftInputMode,
                    onPadInput = { keyCode, range, pressed ->
                        viewModel.onPadInput(overlayPadIndex, keyCode, range, pressed)
                    },
                    // Controls always avoid the camera cutout and system bars,
                    // independently of the game image cutout option.
                    safeInsets = PaddingValues(
                        start = overlayLeftSafeInset.inOwnSize(),
                        top = overlayTopSafeInset.inOwnSize(),
                        end = overlayRightSafeInset.inOwnSize(),
                        bottom = overlayBottomSafeInset.inOwnSize()
                    )
                    )
            }
        }
        }

        if (floatingQuickActionsEnabled && !uiState.showMenu && !showControlsEditor) {
            FloatingQuickActionsLayer(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(26f),
                savePosition = floatingQuickSavePosition
                    ?: Offset(
                        persistedFloatingQuickSavePosition.first,
                        persistedFloatingQuickSavePosition.second
                    ),
                loadPosition = floatingQuickLoadPosition
                    ?: Offset(
                        persistedFloatingQuickLoadPosition.first,
                        persistedFloatingQuickLoadPosition.second
                    ),
                saveEnabled = true,
                loadEnabled = true,
                saveInProgress = uiState.actionLabel == "saving",
                loadInProgress = uiState.actionLabel == "loading",
                onSavePositionChange = { floatingQuickSavePosition = it },
                onLoadPositionChange = { floatingQuickLoadPosition = it },
                onSavePositionCommit = {
                    floatingQuickSavePosition?.let { position ->
                        scope.launch {
                            preferences.setFloatingQuickSavePosition(position.x, position.y)
                        }
                    }
                },
                onLoadPositionCommit = {
                    floatingQuickLoadPosition?.let { position ->
                        scope.launch {
                            preferences.setFloatingQuickLoadPosition(position.x, position.y)
                        }
                    }
                },
                onSave = requestQuickSaveClick,
                onLoad = requestQuickLoadClick
            )
        }

        if (showControlsEditor) {
            CompositionLocalProvider(com.sbro.emucorea.ui.common.LocalControlSkin provides controlSkin.bitmaps) {
            ControlsEditorScreen(
                state = uiState.toControlsEditorState(),
                onBackClick = { showControlsEditor = false },
                manageActivityOrientation = false,
                overlayLeftSafeInset = overlayLeftSafeInset,
                overlayRightSafeInset = overlayRightSafeInset,
                overlayTopSafeInset = overlayTopSafeInset,
                overlayBottomSafeInset = overlayBottomSafeInset,
                onUpdateControlOffset = viewModel::updateTouchControlOffset,
                onUpdateControlOffsets = viewModel::updateTouchControlOffsets,
                onUpdateControlScale = viewModel::updateTouchControlScale,
                onUpdateControlWidthScale = viewModel::updateTouchControlWidthScale,
                onUpdateControlOpacity = viewModel::updateTouchControlOpacity,
                onSetControlVisible = viewModel::setTouchControlVisible,
                onSetStickSurfaceMode = viewModel::setTouchStickSurfaceMode,
                onResetLayout = viewModel::resetTouchControlsLayout,
                onCustomControlsChange = viewModel::setCustomTouchControls,
                onRestoreLayout = viewModel::restoreTouchControlsLayout
            )
            }
        }

        // Game menu open/close sound (no-op unless enabled in Settings -> Customization).
        val gameMenuVisible = uiState.showMenu && !showControlsEditor
        LaunchedEffect(gameMenuVisible) {
            UiSoundManager.setGameMenuOpen(gameMenuVisible)
        }

        // Sidebar Menu
        // How the menu opens and closes: Settings -> Game menu, or an animation from the Store.
        val gameMenuMotion by controlPreferences.gameMenuMotion.collectAsState(initial = GameMenuMotionSpec())
        AnimatedVisibility(
            visible = uiState.showMenu && !showControlsEditor,
            enter = gameMenuMotion.enterTransition(gameMenuSideIsRight(), includeFade = false),
            exit = gameMenuMotion.exitTransition(gameMenuSideIsRight(), includeFade = false),
            modifier = Modifier.fillMaxHeight()
        ) {
            val menuFade = gameMenuFade(gameMenuMotion)
            gameMenuStateHolder.SaveableStateProvider("emulation_game_menu") {
            Box(
                modifier = Modifier.fillMaxSize().then(menuFade)
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickableBackdrop(toggleMenuClick)
                )

                EmulationSidebarMenu(
                    secondDisplaySession = secondDisplaySession,
                    uiState = uiState,
                    playTimeMs = { liveState.value.activePlayTimeMs },
                    gamepadConnected = gamepadConnected,
                    globalDefaults = globalDefaults,
                    overlayDefaults = overlayDefaults,
                    onClose = toggleMenuClick,
                    onPauseToggle = togglePauseClick,
                    onSwapDisc = { swapDiscPicker.launch(DISC_SWAP_MIME_TYPES) },
                    onOpenGuide = openGuide,
                    onQuickSave = requestQuickSaveClick,
                    onQuickLoad = requestQuickLoadClick,
                    onLoadAutoSave = requestAutoSaveLoadClick,
                    onSetAutoSaveEnabled = { viewModel.setAutoSaveEnabled(it) },
                    onSetAutoSaveIntervalMinutes = { viewModel.setAutoSaveIntervalMinutes(it) },
                    onSetAutoSaveOnExit = { viewModel.setAutoSaveOnExit(it) },
                    onSetAutoLoadOnStart = { viewModel.setAutoLoadOnStart(it) },
                    onSaveGameSettingsProfile = { viewModel.saveCurrentGameSettingsProfile() },
                    onResetGameSettingsProfile = { viewModel.resetCurrentGameSettingsProfile() },
                    onSetCoreOption = { key, value -> viewModel.setCoreOption(key, value) },
                    onNextSlot = { viewModel.setSlot(uiState.currentSlot + 1) },
                    onPrevSlot = { viewModel.setSlot(uiState.currentSlot - 1) },
                    onToggleFps = { viewModel.toggleFpsVisibility() },
                    onSetFrameLimit = { viewModel.toggleFrameLimit() },
                    onSetTargetFps = { viewModel.setTargetFps(it) },
                    onSetFpsOverlayMode = { viewModel.setFpsOverlayMode(it) },
                    onSetFpsOverlayCorner = { viewModel.setFpsOverlayCorner(it) },
                    onSetFpsOverlayScale = { viewModel.setFpsOverlayScale(it) },
                    onSetFpsOverlayMetrics = { viewModel.setFpsOverlayMetrics(it) },
                    onSetOverlayScale = { viewModel.setOverlayScale(it) },
                    onSetOverlayOpacity = { viewModel.setOverlayOpacity(it) },
                    onSetHideOverlayOnGamepad = { viewModel.setHideOverlayOnGamepad(it) },
                    onSetFastControlResponse = { viewModel.setFastControlResponse(it) },
                    onSetKeepScreenOn = { viewModel.setKeepScreenOn(it) },
                    onSetStickScale = { viewModel.setStickScale(it) },
                    onSetLeftStickSensitivity = { viewModel.setLeftStickSensitivity(it) },
                    onSetRightStickSensitivity = { viewModel.setRightStickSensitivity(it) },
                    onSetInvertLeftStick = { viewModel.setInvertLeftStick(it) },
                    onSetInvertRightStick = { viewModel.setInvertRightStick(it) },
                    onSetInvertLeftStickHorizontal = { viewModel.setInvertLeftStickHorizontal(it) },
                    onSetInvertRightStickHorizontal = { viewModel.setInvertRightStickHorizontal(it) },
                    onSetGamepadStickDeadzone = { viewModel.setGamepadStickDeadzone(it) },
                    onSetGamepadLeftStickSensitivity = { viewModel.setGamepadLeftStickSensitivity(it) },
                    onSetGamepadRightStickSensitivity = { viewModel.setGamepadRightStickSensitivity(it) },
                    onSetGamepadLeftStickNegativeDeadzone = { viewModel.setGamepadLeftStickNegativeDeadzone(it) },
                    onSetGamepadRightStickNegativeDeadzone = { viewModel.setGamepadRightStickNegativeDeadzone(it) },
                    onSetGamepadLeftStickAntiDeadzone = { viewModel.setGamepadLeftStickAntiDeadzone(it) },
                    onSetGamepadRightStickAntiDeadzone = { viewModel.setGamepadRightStickAntiDeadzone(it) },
                    onSetGamepadLeftStickCurve = { viewModel.setGamepadLeftStickCurve(it) },
                    onSetGamepadRightStickCurve = { viewModel.setGamepadRightStickCurve(it) },
                    onSetTouchscreenRightStick = { viewModel.setTouchscreenRightStick(it) },
                    onSetTouchscreenRightStickSensitivity = { viewModel.setTouchscreenRightStickSensitivity(it) },
                    onSetTouchscreenLeftStick = { viewModel.setTouchscreenLeftStick(it) },
                    onSetTouchscreenLeftStickSensitivity = { viewModel.setTouchscreenLeftStickSensitivity(it) },
                    onToggleControls = toggleControlsClick,
                    onOpenControlsEditor = { showControlsEditor = true },
                    onOpenGamepadMapping = { showGamepadMappingDialog = true },
                    onOpenKeyboardMouseSettings = { showKeyboardMouseSettingsDialog = true },
                    onSetRenderer = { viewModel.setRenderer(it) },
                    onSetUpscale = { viewModel.setUpscale(it) },
                    onSetAspectRatio = { viewModel.setAspectRatio(it) },
                    onSetEnableCheats = { viewModel.setEnableCheats(it) },
                    onToggleCheat = { id, enabled -> viewModel.setCheatEnabled(id, enabled) },
                    onSetCheatGroupEnabled = { ids, enabled -> viewModel.setCheatGroupEnabled(ids, enabled) },
                    onSetAllCheatsEnabled = { enabled -> viewModel.setAllCheatsEnabled(enabled) },
                    onRefreshCheats = { viewModel.refreshAvailableCheats() },
                    cheatPackBrowserState = cheatPackBrowserState,
                    onLoadCheatPacks = { forceRefresh -> viewModel.loadCheatPacks(forceRefresh) },
                    onInstallCheatPack = { pack -> viewModel.installCheatPack(pack) },
                    onImportCheatPack = { contents, fallbackName ->
                        viewModel.importCheatPackText(contents, fallbackName)
                    },
                    shaderBrowserState = shaderBrowserState,
                    onRefreshShaders = { viewModel.refreshShaderBrowser() },
                    onDownloadShaderPack = { viewModel.downloadOfficialShaderPack() },
                    onImportShaderPack = { viewModel.importShaderPack(it) },
                    onSelectShaderPreset = { viewModel.selectShaderPreset(it) },
                    onUseGlobalShader = { viewModel.useGlobalShaderSettings() },
                    onSetInGameShadersEnabled = { viewModel.setInGameShadersEnabled(it) },
                    driverBrowserState = driverBrowserState,
                    onRefreshDrivers = { viewModel.refreshGpuDriverBrowser() },
                    onSetDriverScope = { viewModel.setGpuDriverScope(it) },
                    onSelectDriver = { viewModel.selectGpuDriver(it) },
                    onUseGlobalDriver = { viewModel.useGlobalGpuDriverForGame() },
                    onDownloadDriver = { viewModel.downloadGpuDriver(it) },
                    onImportDriver = { viewModel.importGpuDriver(it) },
                    onRefreshDriverCatalog = { viewModel.refreshGpuDriverBrowser(forceCatalog = true) },
                    onDriverMessageShown = { viewModel.clearGpuDriverMessage() },
                    onSetAudioVolume = { viewModel.setAudioVolume(it) },
                    onSetAudioMuted = { viewModel.setAudioMuted(it) },
                    onExit = requestExitClick,
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth()
                )
                if (LocalNeonTheme.current) {
                    NeonCrtOverlay()
                }
            }
            }
        }
    }

    uiState.runtimeFailure?.let { failure ->
        RuntimeFailureDialog(
            failure,
            onExit = confirmExitClick,
            onOpenFirmwareSettings = {
                onRequestFirmwareSettings()
                confirmExitClick()
            }
        )
    }

    if (showExitDialog && uiState.runtimeFailure == null) {
        AlertDialog(
            onDismissRequest = dismissExitClick,
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.emulation_exit_confirm),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.emulation_exit_confirm_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = confirmExitClick) {
                    Text(
                        text = stringResource(R.string.yes),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = dismissExitClick) {
                    Text(stringResource(R.string.no))
                }
            }
        )
    }

    if (showQuickSaveDialog && uiState.runtimeFailure == null) {
        AlertDialog(
            onDismissRequest = dismissQuickSaveClick,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = neonShape(24.dp),
            title = {
                Text(
                    stringResource(R.string.emulation_quick_save_confirm_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    stringResource(R.string.emulation_quick_save_confirm_desc, uiState.currentSlot),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = confirmQuickSaveClick) {
                    Text(stringResource(R.string.emulation_quick_save))
                }
            },
            dismissButton = {
                TextButton(onClick = dismissQuickSaveClick) {
                    Text(stringResource(R.string.no))
                }
            }
        )
    }

    if (showQuickLoadDialog && uiState.runtimeFailure == null) {
        AlertDialog(
            onDismissRequest = dismissQuickLoadClick,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = neonShape(24.dp),
            title = {
                Text(
                    stringResource(R.string.emulation_quick_load_confirm_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    stringResource(R.string.emulation_quick_load_confirm_desc, uiState.currentSlot),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = confirmQuickLoadClick) {
                    Text(stringResource(R.string.save_manager_load_action))
                }
            },
            dismissButton = {
                TextButton(onClick = dismissQuickLoadClick) {
                    Text(stringResource(R.string.no))
                }
            }
        )
    }

    if (showAutoSaveLoadDialog && uiState.runtimeFailure == null) {
        AlertDialog(
            onDismissRequest = dismissAutoSaveLoadClick,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = neonShape(24.dp),
            title = {
                Text(
                    stringResource(R.string.emulation_quick_load_confirm_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    stringResource(R.string.emulation_quick_load_confirm_desc, 0),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = confirmAutoSaveLoadClick) {
                    Text(stringResource(R.string.save_manager_load_action))
                }
            },
            dismissButton = {
                TextButton(onClick = dismissAutoSaveLoadClick) {
                    Text(stringResource(R.string.no))
                }
            }
        )
    }

    if (showGuide && uiState.runtimeFailure == null) {
        GuideReader(
            gameKey = remember { viewModel.guideKey(gamePath) },
            gameTitle = uiState.currentGameTitle,
            onClose = closeGuide
        )
    }

    if (showGamepadMappingDialog && uiState.runtimeFailure == null) {
        val connectedControllerName = GamepadManager.connectedControllerName(selectedGamepadPadIndex)
        val selectedBindings = effectiveGamepadBindingsByPad[selectedGamepadPadIndex].orEmpty()
        SettingsStyledDialog(
            title = stringResource(R.string.settings_gamepad_mapping_title),
            eyebrow = stringResource(R.string.app_name),
            icon = Icons.Rounded.Gamepad,
            onDismissRequest = dismissGamepadMappingDialog,
            edgeToEdgeContent = true
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0, 1).forEach { padIndex ->
                    FilterChip(
                        shape = neonChipShape(),
                        selected = selectedGamepadPadIndex == padIndex,
                        onClick = { selectedGamepadPadIndex = padIndex },
                        colors = premiumFilterChipColors(),
                        label = { Text(gamepadPlayerLabel(padIndex)) }
                    )
                }
            }
            Text(
                text = connectedControllerName?.let {
                    stringResource(
                        R.string.settings_gamepad_mapping_player_connected,
                        gamepadPlayerLabel(selectedGamepadPadIndex),
                        it
                    )
                } ?: stringResource(
                    R.string.settings_gamepad_mapping_player_disconnected,
                    gamepadPlayerLabel(selectedGamepadPadIndex)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                gamepadActions.forEach { action ->
                    val isMappedBinding = selectedBindings.containsKey(action.id)
                    val isCustomBinding = if (uiState.gameSettingsProfileActive) {
                        uiState.gamepadBindingsByPad[selectedGamepadPadIndex]
                            .orEmpty().containsKey(action.id)
                    } else isMappedBinding
                    EmulationGamepadBindingRow(
                        title = gamepadActionLabel(action.id),
                        value = GamepadManager.bindingLabel(selectedGamepadPadIndex, action.id, selectedBindings)
                            ?: stringResource(R.string.settings_not_set),
                        autoLabel = if (isMappedBinding || action.defaultKeyCodes.isEmpty()) {
                            null
                        } else {
                            stringResource(R.string.settings_gamepad_mapping_auto_format)
                        },
                        onBindClick = {
                            pendingGamepadPadIndex = selectedGamepadPadIndex
                            pendingGamepadActionId = action.id
                        },
                        onClearClick = if (isCustomBinding) {
                            {
                                scope.launch {
                                    if (uiState.gameSettingsProfileActive) {
                                        val currentBindings = uiState.gamepadBindingsByPad.toMutableMap()
                                        val padBindings = currentBindings[selectedGamepadPadIndex].orEmpty().toMutableMap()
                                        padBindings.remove(action.id)
                                        if (padBindings.isEmpty()) {
                                            currentBindings.remove(selectedGamepadPadIndex)
                                        } else {
                                            currentBindings[selectedGamepadPadIndex] = padBindings
                                        }
                                        viewModel.setGamepadBindingsByPad(currentBindings)
                                    } else {
                                        preferences.clearGamepadBinding(selectedGamepadPadIndex, action.id)
                                    }
                                }
                            }
                        } else {
                            null
                        }
                    )
                }
            }
            EmulationGamepadBindingRow(
                title = stringResource(R.string.settings_gamepad_mapping_reset_title),
                value = stringResource(R.string.settings_gamepad_mapping_reset_desc),
                autoLabel = null,
                icon = Icons.Rounded.SettingsSuggest,
                valueColor = MaterialTheme.colorScheme.onSurfaceVariant,
                onBindClick = {
                    scope.launch {
                        if (uiState.gameSettingsProfileActive) {
                            val currentBindings = uiState.gamepadBindingsByPad.toMutableMap()
                            currentBindings.remove(selectedGamepadPadIndex)
                            viewModel.setGamepadBindingsByPad(currentBindings)
                        } else {
                            preferences.resetGamepadBindingsForPad(selectedGamepadPadIndex)
                        }
                    }
                },
                onClearClick = null
            )
            Button(
                onClick = dismissGamepadMappingDialogClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = neonShape(18.dp)
            ) {
                Text(
                    text = stringResource(R.string.close),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
        }
    }

    if (showKeyboardMouseSettingsDialog) {
        KeyboardMouseSettingsDialog(
            settings = keyboardMouseOverride ?: globalKeyboardMouseSettings,
            onSettingsChange = viewModel::setKeyboardMouseSettings,
            onUseGlobal = if (keyboardMouseOverride != null) {
                { viewModel.setKeyboardMouseSettings(null) }
            } else {
                null
            },
            onDismiss = { showKeyboardMouseSettingsDialog = false }
        )
    }

    if (pendingGamepadActionId != null && uiState.runtimeFailure == null) {
        AlertDialog(
            onDismissRequest = { pendingGamepadActionId = null },
            title = { Text(stringResource(R.string.settings_gamepad_mapping_listening_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.settings_gamepad_mapping_listening_player_desc,
                        gamepadPlayerLabel(pendingGamepadPadIndex),
                        gamepadActionLabel(pendingGamepadActionId.orEmpty())
                    )
                )
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pendingGamepadActionId = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

private fun GameMenuTabId.toEmulationMenuTab(): EmulationMenuTab = when (this) {
    GameMenuTabId.SESSION -> EmulationMenuTab.Session
    GameMenuTabId.CONTROLS -> EmulationMenuTab.Controls
    GameMenuTabId.EMULATION -> EmulationMenuTab.Emulation
    GameMenuTabId.CHEATS -> EmulationMenuTab.Cheats
    GameMenuTabId.SHADERS -> EmulationMenuTab.Shaders
    GameMenuTabId.DRIVERS -> EmulationMenuTab.Drivers
    GameMenuTabId.GRAPHICS -> EmulationMenuTab.Graphics
    GameMenuTabId.ACHIEVEMENTS -> EmulationMenuTab.Achievements
}

@Composable
private fun SecondDisplayTouchZone(
    modifier: Modifier,
    padIndex: Int,
    uiState: EmulationUiState,
    scaleFactor: Float,
    onToggleLeftInputMode: () -> Unit,
    onPadInput: (Int, Int, Int, Boolean) -> Unit,
    showPlayerLabel: Boolean = true
) {
    Box(modifier = modifier) {
        OnScreenControls(
            modifier = Modifier.fillMaxSize(),
            scaleFactor = scaleFactor,
            stickScaleFactor = uiState.stickScale / 100f,
            leftStickSensitivity = uiState.leftStickSensitivity / 100f,
            rightStickSensitivity = uiState.rightStickSensitivity / 100f,
            invertLeftStick = uiState.invertLeftStick,
            invertRightStick = uiState.invertRightStick,
            invertLeftStickHorizontal = uiState.invertLeftStickHorizontal,
            invertRightStickHorizontal = uiState.invertRightStickHorizontal,
            rightStickUpToR2 = uiState.gamepadRightStickUpToR2,
            rightStickDownToL2 = uiState.gamepadRightStickDownToL2,
            touchscreenRightStick = uiState.touchscreenRightStick,
            touchscreenRightStickSensitivity = uiState.touchscreenRightStickSensitivity / 100f,
            touchscreenLeftStick = uiState.touchscreenLeftStick,
            touchscreenLeftStickSensitivity = uiState.touchscreenLeftStickSensitivity / 100f,
            touchHaptics = uiState.touchHaptics,
            touchHapticsPreset = uiState.touchHapticsPreset,
            touchHapticsStrength = uiState.touchHapticsStrength,
            visualStyle = uiState.touchControlVisualStyle,
            pressEffect = uiState.touchControlPressEffect,
            customControls = uiState.customTouchControls.controls,
            extendedControls = uiState.isPs1Game,
            dpadOffset = uiState.dpadOffset,
            lstickOffset = uiState.lstickOffset,
            rstickOffset = uiState.rstickOffset,
            actionOffset = uiState.actionOffset,
            lbtnOffset = uiState.lbtnOffset,
            rbtnOffset = uiState.rbtnOffset,
            centerOffset = uiState.centerOffset,
            controlLayouts = uiState.controlLayouts,
            racingMode = uiState.racingMode,
            stickyButtons = uiState.stickyButtons,
            stickToggleTarget = uiState.stickToggleTarget,
            onToggleLeftInputMode = onToggleLeftInputMode,
            onPadInput = { key, range, pressed -> onPadInput(padIndex, key, range, pressed) },
            respectSystemInsets = false
        )
        if (showPlayerLabel) Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .zIndex(30f),
            shape = neonShape(999.dp),
            color = Color.Black.copy(alpha = 0.56f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f))
        ) {
            Text(
                text = stringResource(
                    if (padIndex == 0) R.string.settings_gamepad_player_1
                    else R.string.settings_gamepad_player_2
                ),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
        }
    }
}

@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
private fun OnScreenControls(
    modifier: Modifier = Modifier,
    scaleFactor: Float,
    stickScaleFactor: Float = 1.0f,
    leftStickSensitivity: Float = 1.0f,
    rightStickSensitivity: Float = 1.0f,
    invertLeftStick: Boolean = false,
    invertRightStick: Boolean = false,
    invertLeftStickHorizontal: Boolean = false,
    invertRightStickHorizontal: Boolean = false,
    rightStickUpToR2: Boolean = false,
    rightStickDownToL2: Boolean = false,
    touchscreenRightStick: Boolean = AppPreferences.DEFAULT_TOUCHSCREEN_RIGHT_STICK,
    touchscreenRightStickSensitivity: Float = 1.0f,
    touchscreenLeftStick: Boolean = AppPreferences.DEFAULT_TOUCHSCREEN_LEFT_STICK,
    touchscreenLeftStickSensitivity: Float = 1.0f,
    touchHaptics: Boolean = false,
    touchHapticsPreset: Int = AppPreferences.DEFAULT_TOUCH_HAPTICS_PRESET,
    touchHapticsStrength: Int = AppPreferences.DEFAULT_TOUCH_HAPTICS_STRENGTH,
    visualStyle: TouchControlVisualStyle = TouchControlVisualStyle.CLASSIC,
    pressEffect: TouchControlPressEffect = TouchControlPressEffect.GROW,
    customControls: List<CustomTouchControl> = emptyList(),
    extendedControls: Boolean = false,
    dpadOffset: Pair<Float, Float>,
    lstickOffset: Pair<Float, Float>,
    rstickOffset: Pair<Float, Float>,
    actionOffset: Pair<Float, Float>,
    lbtnOffset: Pair<Float, Float>,
    rbtnOffset: Pair<Float, Float>,
    centerOffset: Pair<Float, Float>,
    controlLayouts: Map<String, OverlayControlLayout>,
    racingMode: Boolean,
    stickyButtons: Set<String> = emptySet(),
    stickToggleTarget: Int = AppPreferences.DEFAULT_STICK_TOGGLE_TARGET,
    onToggleLeftInputMode: () -> Unit,
    onPadInput: (Int, Int, Boolean) -> Unit,
    respectSystemInsets: Boolean = true,
    safeInsets: PaddingValues? = null
) {
    val density = LocalDensity.current
    val safeDrawingPadding = safeInsets ?: WindowInsets.safeDrawing.asPaddingValues()
    val safeLeft = if (respectSystemInsets) {
        safeDrawingPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
    } else 0.dp
    val safeRight = if (respectSystemInsets) {
        safeDrawingPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
    } else 0.dp
    val safeTop = if (respectSystemInsets) safeDrawingPadding.calculateTopPadding() else 0.dp
    val safeBottom = if (respectSystemInsets) safeDrawingPadding.calculateBottomPadding() else 0.dp
    val context = LocalContext.current
    val hapticView = LocalView.current
    val currentOnPadInput by rememberUpdatedState(onPadInput)
    var touchL2Pressed by remember { mutableStateOf(false) }
    var touchR2Pressed by remember { mutableStateOf(false) }
    val buttonPressOwners = remember { TouchButtonPressOwners() }

    fun performTouchHaptic(phase: ButtonPhase) {
        if (touchHaptics) {
            AndroidTouchHaptics.playButton(
                context = context,
                view = hapticView,
                strengthPercent = touchHapticsStrength,
                preset = touchHapticsPreset,
                phase = phase
            )
        }
    }

    fun dispatchTouchAnalogDirection(key: Int, pressed: Boolean) {
        val range = if (pressed) 255 else 0
        currentOnPadInput(key, range, pressed)
    }

    fun dispatchTouchL2() {
        if (rightStickDownToL2) {
            currentOnPadInput(PadKey.L2, 0, false)
            dispatchTouchAnalogDirection(PadKey.RIGHT_STICK_DOWN, touchL2Pressed)
        } else {
            currentOnPadInput(PadKey.RIGHT_STICK_DOWN, 0, false)
            dispatchTouchAnalogDirection(PadKey.L2, touchL2Pressed)
        }
    }

    fun dispatchTouchR2() {
        if (rightStickUpToR2) {
            currentOnPadInput(PadKey.R2, 0, false)
            dispatchTouchAnalogDirection(PadKey.RIGHT_STICK_UP, touchR2Pressed)
        } else {
            currentOnPadInput(PadKey.RIGHT_STICK_UP, 0, false)
            dispatchTouchAnalogDirection(PadKey.R2, touchR2Pressed)
        }
    }

    LaunchedEffect(rightStickUpToR2) {
        currentOnPadInput(PadKey.R2, 0, false)
        currentOnPadInput(PadKey.RIGHT_STICK_UP, 0, false)
        dispatchTouchR2()
    }

    LaunchedEffect(rightStickDownToL2) {
        currentOnPadInput(PadKey.L2, 0, false)
        currentOnPadInput(PadKey.RIGHT_STICK_DOWN, 0, false)
        dispatchTouchL2()
    }

    fun buttonPressHandler(id: String): ((Boolean) -> Unit)? {
        val actionId = when (id) {
            "up" -> "dpad_up"
            "down" -> "dpad_down"
            "left" -> "dpad_left"
            "right" -> "dpad_right"
            else -> id
        }
        val dispatch: ((Boolean) -> Unit)? = when (actionId) {
            "l2" -> { pressed ->
                touchL2Pressed = pressed
                dispatchTouchL2()
            }
            "l1" -> { pressed -> onPadInput(PadKey.L1, 0, pressed) }
            "r2" -> { pressed ->
                touchR2Pressed = pressed
                dispatchTouchR2()
            }
            "r1" -> { pressed -> onPadInput(PadKey.R1, 0, pressed) }
            "dpad_up" -> { pressed -> onPadInput(PadKey.UP, 0, pressed) }
            "dpad_down" -> { pressed -> onPadInput(PadKey.DOWN, 0, pressed) }
            "dpad_left" -> { pressed -> onPadInput(PadKey.LEFT, 0, pressed) }
            "dpad_right" -> { pressed -> onPadInput(PadKey.RIGHT, 0, pressed) }
            "triangle" -> { pressed -> onPadInput(PadKey.TRIANGLE, 0, pressed) }
            "cross" -> { pressed -> onPadInput(PadKey.CROSS, 0, pressed) }
            "square" -> { pressed -> onPadInput(PadKey.SQUARE, 0, pressed) }
            "circle" -> { pressed -> onPadInput(PadKey.CIRCLE, 0, pressed) }
            "select" -> { pressed -> onPadInput(PadKey.SELECT, 0, pressed) }
            "start" -> { pressed -> onPadInput(PadKey.START, 0, pressed) }
            "fast_forward" -> { pressed -> onPadInput(126, 0, pressed) }
            "walk" -> { pressed -> onPadInput(PadKey.WALK, 0, pressed) }
        "open_guide" -> { pressed -> if (pressed) GamepadManager.triggerShortcutAction(0, GamepadManager.ACTION_OPEN_GUIDE) }
            "rewind" -> { pressed -> onPadInput(127, 0, pressed) }
            "pressure" -> { pressed -> onPadInput(PadKey.PRESSURE, 0, pressed) }
            "l3" -> { pressed -> onPadInput(PadKey.L3, 0, pressed) }
            "r3" -> { pressed -> onPadInput(PadKey.R3, 0, pressed) }
            else -> null
        }
        return dispatch?.let { buttonPressOwners.handler(actionId, it) }
    }

    fun isRacingTapToHoldButton(id: String): Boolean = id in setOf(
        "l2", "l1", "r2", "r1",
        "triangle", "cross", "square", "circle"
    )

    BoxWithConstraints(modifier = modifier) {
        val layout = buildOverlayCanvasLayout(
            canvasWidth = maxWidth,
            canvasHeight = maxHeight,
            density = density,
            scaleFactor = scaleFactor,
            stickScaleFactor = stickScaleFactor,
            dpadOffset = dpadOffset,
            lstickOffset = lstickOffset,
            rstickOffset = rstickOffset,
            actionOffset = actionOffset,
            lbtnOffset = lbtnOffset,
            rbtnOffset = rbtnOffset,
            centerOffset = centerOffset,
            controlLayouts = controlLayouts,
            safeLeftInset = safeLeft,
            safeRightInset = safeRight,
            safeTopInset = safeTop,
            safeBottomInset = safeBottom,
            stickToggleTarget = stickToggleTarget,
            extendedControls = extendedControls
        )
        var extraDpadDirections by remember { mutableStateOf(emptySet<OverlayDpadDirection>()) }
        val currentExtraDpadDirections by rememberUpdatedState(extraDpadDirections)
        var toggleDpadDirections by remember { mutableStateOf(emptySet<OverlayDpadDirection>()) }
        val currentToggleDpadDirections by rememberUpdatedState(toggleDpadDirections)

        fun dpadKeyFor(direction: OverlayDpadDirection): Int = when (direction) {
            OverlayDpadDirection.Up -> PadKey.UP
            OverlayDpadDirection.Down -> PadKey.DOWN
            OverlayDpadDirection.Left -> PadKey.LEFT
            OverlayDpadDirection.Right -> PadKey.RIGHT
        }

        fun updateExtraDpadDirections(next: Set<OverlayDpadDirection>) {
            val released = extraDpadDirections - next
            val pressed = next - extraDpadDirections
            released.forEach { direction -> currentOnPadInput(dpadKeyFor(direction), 0, false) }
            if (pressed.isNotEmpty()) {
                performTouchHaptic(ButtonPhase.PRESS)
            } else if (released.isNotEmpty()) {
                performTouchHaptic(ButtonPhase.RELEASE)
            }
            pressed.forEach { direction -> currentOnPadInput(dpadKeyFor(direction), 0, true) }
            extraDpadDirections = next
        }

        fun updateToggleDpadDirections(next: Set<OverlayDpadDirection>) {
            val released = toggleDpadDirections - next
            val pressed = next - toggleDpadDirections
            released.forEach { direction -> currentOnPadInput(dpadKeyFor(direction), 0, false) }
            if (pressed.isNotEmpty()) {
                performTouchHaptic(ButtonPhase.PRESS)
            } else if (released.isNotEmpty()) {
                performTouchHaptic(ButtonPhase.RELEASE)
            }
            pressed.forEach { direction -> currentOnPadInput(dpadKeyFor(direction), 0, true) }
            toggleDpadDirections = next
        }

        DisposableEffect(Unit) {
            onDispose {
                currentExtraDpadDirections.forEach { direction ->
                    currentOnPadInput(dpadKeyFor(direction), 0, false)
                }
                currentToggleDpadDirections.forEach { direction ->
                    currentOnPadInput(dpadKeyFor(direction), 0, false)
                }
            }
        }

        fun runtimeSpecs(specs: List<com.sbro.emucorea.ui.common.OverlayCanvasButtonSpec>): List<TouchButtonSpec> {
            return specs.filter { it.visible }.map { spec ->
                TouchButtonSpec(
                    id = spec.id,
                    drawableRes = spec.drawableRes,
                    width = spec.width,
                    height = spec.height,
                    x = spec.x,
                    y = spec.y,
                    shape = spec.shape,
                    opacity = spec.opacity / 100f,
                    onPressChange = buttonPressHandler(spec.id),
                    onClick = if (spec.id == "left_input_toggle") onToggleLeftInputMode else null,
                    tapToHold = (racingMode && isRacingTapToHoldButton(spec.id)) ||
                        spec.id in stickyButtons
                )
            }
        }

        fun stickIsSurfaceOnly(stick: com.sbro.emucorea.ui.common.OverlayCanvasStickSpec): Boolean {
            return controlLayouts[stick.id]?.surfaceOnly == true
        }

        fun stickPanelWidth(stick: com.sbro.emucorea.ui.common.OverlayCanvasStickSpec): Dp {
            return if (stickIsSurfaceOnly(stick)) stick.size * (stick.widthScale / 100f) else stick.size
        }

        fun stickPanelX(stick: com.sbro.emucorea.ui.common.OverlayCanvasStickSpec): Dp {
            val width = stickPanelWidth(stick)
            return if (stickIsSurfaceOnly(stick)) stick.x - ((width - stick.size) / 2f) else stick.x
        }

        val rightStickTriggerVisualY = (
            (if (rightStickDownToL2 && touchL2Pressed) 1f else 0f) -
                (if (rightStickUpToR2 && touchR2Pressed) 1f else 0f)
            ).coerceIn(-1f, 1f)

        val allButtonSpecs = runtimeSpecs(
            layout.leftShoulders +
                layout.rightShoulders +
                layout.dpadButtons +
                layout.actionButtons +
                layout.centerButtons
        ) + customControls
            .asSequence()
            .filter(CustomTouchControl::enabled)
            .mapNotNull(CustomTouchControl::sanitized)
            .map { control ->
                val width = control.widthDp.dp
                val height = control.heightDp.dp
                val travelX = (maxWidth - safeLeft - safeRight - width).coerceAtLeast(0.dp)
                val travelY = (maxHeight - safeTop - safeBottom - height).coerceAtLeast(0.dp)
                val pressHandlers = listOfNotNull(
                    buttonPressHandler(control.actionId),
                    control.secondaryActionId?.let(::buttonPressHandler)
                )
                TouchButtonSpec(
                    id = "custom:${control.id}",
                    width = width,
                    height = height,
                    x = safeLeft + travelX * control.positionX,
                    y = safeTop + travelY * control.positionY,
                    shape = control.composeShape(),
                    customControl = control,
                    haptics = control.haptics,
                    onPressChange = if (pressHandlers.isNotEmpty()) {
                        { pressed -> pressHandlers.forEach { handler -> handler(pressed) } }
                    } else {
                        null
                    },
                    tapToHold = control.pressMode == CustomTouchControlPressMode.TOGGLE
                )
            }
            .toList()
        if (allButtonSpecs.isNotEmpty() || touchscreenRightStick || touchscreenLeftStick) {
            TouchButtonGroup(
                specs = allButtonSpecs,
                inputWidth = maxWidth,
                inputHeight = maxHeight,
                touchscreenRightStick = touchscreenRightStick,
                touchscreenRightStickSensitivity = touchscreenRightStickSensitivity,
                touchscreenLeftStick = touchscreenLeftStick,
                touchscreenLeftStickSensitivity = touchscreenLeftStickSensitivity,
                invertRightStick = invertRightStick,
                invertRightStickHorizontal = invertRightStickHorizontal,
                invertLeftStick = invertLeftStick,
                invertLeftStickHorizontal = invertLeftStickHorizontal,
                onPadInput = onPadInput,
                visualStyle = visualStyle,
                pressEffect = pressEffect,
                onTouchHaptic = ::performTouchHaptic
            )
        }

        layout.dpadCluster?.takeIf { it.visible }?.let { cluster ->
            val surface = cluster.surface
            VectorDpadCluster(
                size = cluster.size,
                alpha = cluster.opacity / 100f,
                visualStyle = visualStyle,
                pressEffect = pressEffect,
                directionOffsets = cluster.directionOffsets,
                surface = surface,
                onDirectionsChange = ::updateExtraDpadDirections,
                modifier = Modifier.offset {
                    IntOffset(
                        (cluster.x + surface.offset.x).roundToPx(),
                        (cluster.y + surface.offset.y).roundToPx()
                    )
                }
            )
        }

        layout.toggleDpad?.takeIf { it.visible }?.let { cluster ->
            val surface = cluster.surface
            VectorDpadCluster(
                size = cluster.size,
                alpha = cluster.opacity / 100f,
                visualStyle = visualStyle,
                pressEffect = pressEffect,
                surface = surface,
                onDirectionsChange = ::updateToggleDpadDirections,
                modifier = Modifier.offset {
                    IntOffset(
                        (cluster.x + surface.offset.x).roundToPx(),
                        (cluster.y + surface.offset.y).roundToPx()
                    )
                }
            )
        }

        layout.leftStick?.takeIf { it.visible }?.let { stick ->
            val panelWidth = stickPanelWidth(stick)
            val leftStickSent = remember { PadKeyEmitCache() }
            VectorAnalogStick(
                deadZone = LocalTouchStickFeel.current.deadzone,
                floating = LocalTouchStickFeel.current.floatingLeft,
                analogSize = stick.size,
                analogWidth = panelWidth,
                analogHeight = stick.size,
                alpha = stick.opacity / 100f,
                surfaceOnly = stickIsSurfaceOnly(stick),
                visualStyle = visualStyle,
                pressEffect = pressEffect,
                onValueChange = { x, y ->
                    updateAnalogStick(
                        x = if (invertLeftStickHorizontal) -x else x,
                        y = if (invertLeftStick) -y else y,
                        sensitivity = leftStickSensitivity,
                        upKey = PadKey.LEFT_STICK_UP,
                        rightKey = PadKey.LEFT_STICK_RIGHT,
                        downKey = PadKey.LEFT_STICK_DOWN,
                        leftKey = PadKey.LEFT_STICK_LEFT,
                        sent = leftStickSent,
                        onPadInput = onPadInput
                    )
                },
                modifier = Modifier.offset {
                    IntOffset(stickPanelX(stick).roundToPx(), stick.y.roundToPx())
                }
            )
        }

        layout.rightStick?.takeIf { it.visible }?.let { stick ->
            val panelWidth = stickPanelWidth(stick)
            val rightStickSent = remember { PadKeyEmitCache() }
            VectorAnalogStick(
                deadZone = LocalTouchStickFeel.current.deadzone,
                floating = LocalTouchStickFeel.current.floatingRight,
                analogSize = stick.size,
                analogWidth = panelWidth,
                analogHeight = stick.size,
                alpha = stick.opacity / 100f,
                surfaceOnly = stickIsSurfaceOnly(stick),
                visualStyle = visualStyle,
                pressEffect = pressEffect,
                visualY = rightStickTriggerVisualY,
                onValueChange = { x, y ->
                    updateRightAnalogStick(
                        x = if (invertRightStickHorizontal) -x else x,
                        y = if (invertRightStick) -y else y,
                        sensitivity = rightStickSensitivity,
                        sent = rightStickSent,
                        onPadInput = onPadInput
                    )
                },
                modifier = Modifier.offset {
                    IntOffset(stickPanelX(stick).roundToPx(), stick.y.roundToPx())
                }
            )
        }

    }
}

@Composable
internal fun TouchButtonGroup(
    specs: List<TouchButtonSpec>,
    inputWidth: Dp,
    inputHeight: Dp,
    touchscreenRightStick: Boolean,
    touchscreenRightStickSensitivity: Float,
    touchscreenLeftStick: Boolean = false,
    touchscreenLeftStickSensitivity: Float = 1f,
    invertRightStick: Boolean,
    invertRightStickHorizontal: Boolean,
    invertLeftStick: Boolean = false,
    invertLeftStickHorizontal: Boolean = false,
    onPadInput: (Int, Int, Boolean) -> Unit,
    visualStyle: TouchControlVisualStyle,
    pressEffect: TouchControlPressEffect,
    onTouchHaptic: (ButtonPhase) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var pressedTargets by remember { mutableStateOf(emptySet<String>()) }
    val specById = specs.associateBy { it.id }
    val currentSpecById by rememberUpdatedState(specById)
    val currentOnPadInput by rememberUpdatedState(onPadInput)
    val currentOnTouchHaptic by rememberUpdatedState(onTouchHaptic)
    val currentTouchscreenRightStickSensitivity by rememberUpdatedState(touchscreenRightStickSensitivity)
    val currentTouchscreenLeftStickSensitivity by rememberUpdatedState(touchscreenLeftStickSensitivity)
    val currentInvertRightStick by rememberUpdatedState(invertRightStick)
    val currentInvertRightStickHorizontal by rememberUpdatedState(invertRightStickHorizontal)
    val currentInvertLeftStick by rememberUpdatedState(invertLeftStick)
    val currentInvertLeftStickHorizontal by rememberUpdatedState(invertLeftStickHorizontal)
    val leftGestureSent = remember { PadKeyEmitCache() }
    val rightGestureSent = remember { PadKeyEmitCache() }
    // One independent pointer per gesture stick so both can be dragged at the same time.
    var leftGesturePointerId by remember { mutableStateOf<Long?>(null) }
    var rightGesturePointerId by remember { mutableStateOf<Long?>(null) }
    var leftGestureOrigin by remember { mutableStateOf(Offset.Zero) }
    var rightGestureOrigin by remember { mutableStateOf(Offset.Zero) }
    val gestureRadiusPx = with(density) { 96.dp.toPx() }
    val layoutKey = specs.map { spec ->
        TouchButtonLayoutKey(
            id = spec.id,
            width = spec.width,
            height = spec.height,
            x = spec.x,
            y = spec.y,
            tapToHold = spec.tapToHold
        )
    }
    val bounds = remember(layoutKey, density) {
        with(density) {
            val rects = specs.associate { spec ->
                spec.id to Rect(
                    left = spec.x.toPx(),
                    top = spec.y.toPx(),
                    right = spec.x.toPx() + spec.width.toPx(),
                    bottom = spec.y.toPx() + spec.height.toPx()
                )
            }
            Triple(rects, Unit, Unit)
        }
    }
    val rects = bounds.first
    val groupRect = remember(inputWidth, inputHeight, density) {
        with(density) {
            Rect(
                left = 0f,
                top = 0f,
                right = inputWidth.toPx(),
                bottom = inputHeight.toPx()
            )
        }
    }
    val groupWidth = inputWidth
    val groupHeight = inputHeight

    val buttonInput = remember(layoutKey, density) {
        val pressHandlers = mutableMapOf<String, (Boolean) -> Unit>()
        TouchButtonInput(
            hitTargets = TouchButtonHitIndex(rects)::targetsAt,
            isTapToHold = { id ->
                specById[id]?.let { it.tapToHold && it.onPressChange != null } == true
            },
            onPressChange = { id, pressed ->
                if (pressed) {
                    currentSpecById[id]?.onPressChange?.let { handler ->
                        pressHandlers[id] = handler
                        handler(true)
                    }
                } else {
                    // Release the same action that received the press, even after a layout edit.
                    pressHandlers.remove(id)?.invoke(false)
                }
            },
            onClick = { id -> currentSpecById[id]?.onClick?.invoke() },
            onHaptic = { ids, pressed ->
                if (ids.any { currentSpecById[it]?.haptics == true }) {
                    currentOnTouchHaptic(if (pressed) ButtonPhase.PRESS else ButtonPhase.RELEASE)
                }
            }
        )
    }

    fun releaseTouchscreenStick(target: TouchscreenStickGestureTarget) {
        when (target) {
            TouchscreenStickGestureTarget.LEFT -> {
                updateLeftAnalogStick(
                    x = 0f,
                    y = 0f,
                    sensitivity = currentTouchscreenLeftStickSensitivity,
                    sent = leftGestureSent,
                    onPadInput = currentOnPadInput
                )
                leftGesturePointerId = null
            }
            TouchscreenStickGestureTarget.RIGHT -> {
                updateRightAnalogStick(
                    x = 0f,
                    y = 0f,
                    sensitivity = currentTouchscreenRightStickSensitivity,
                    sent = rightGestureSent,
                    onPadInput = currentOnPadInput
                )
                rightGesturePointerId = null
            }
            TouchscreenStickGestureTarget.NONE -> Unit
        }
    }

    fun releaseTouchscreenGestures() {
        releaseTouchscreenStick(TouchscreenStickGestureTarget.LEFT)
        releaseTouchscreenStick(TouchscreenStickGestureTarget.RIGHT)
    }

    DisposableEffect(buttonInput, touchscreenRightStick, touchscreenLeftStick) {
        onDispose {
            buttonInput.clear()
            pressedTargets = emptySet()
            releaseTouchscreenGestures()
        }
    }

    Box(
        modifier = modifier
            .offset {
                IntOffset(groupRect.left.roundToInt(), groupRect.top.roundToInt())
            }
            .size(groupWidth, groupHeight)
            .pointerInput(buttonInput, inputWidth, inputHeight, touchscreenRightStick, touchscreenLeftStick) {
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { change ->
                                val pointerId = change.id.value
                                val x = change.position.x + groupRect.left
                                val y = change.position.y + groupRect.top

                                when {
                                    change.pressed && !change.previousPressed -> {
                                        if (buttonInput.down(pointerId, x, y)) {
                                            change.consume()
                                        } else if (!change.isConsumed) {
                                            val target = resolveTouchscreenStickGestureTarget(
                                                leftEnabled = touchscreenLeftStick,
                                                rightEnabled = touchscreenRightStick,
                                                startX = change.position.x,
                                                widthPx = groupRect.width
                                            )
                                            val targetFree = when (target) {
                                                TouchscreenStickGestureTarget.LEFT -> leftGesturePointerId == null
                                                TouchscreenStickGestureTarget.RIGHT -> rightGesturePointerId == null
                                                TouchscreenStickGestureTarget.NONE -> false
                                            }
                                            if (targetFree) {
                                                when (target) {
                                                    TouchscreenStickGestureTarget.LEFT -> {
                                                        leftGesturePointerId = pointerId
                                                        leftGestureOrigin = change.position
                                                    }
                                                    TouchscreenStickGestureTarget.RIGHT -> {
                                                        rightGesturePointerId = pointerId
                                                        rightGestureOrigin = change.position
                                                    }
                                                    TouchscreenStickGestureTarget.NONE -> Unit
                                                }
                                                change.consume()
                                            }
                                        }
                                    }

                                    change.pressed -> {
                                        if (buttonInput.move(pointerId, x, y)) {
                                            change.consume()
                                        } else if (pointerId == leftGesturePointerId) {
                                            val value = calculateRightStickGestureValue(
                                                deltaX = change.position.x - leftGestureOrigin.x,
                                                deltaY = change.position.y - leftGestureOrigin.y,
                                                radiusPx = gestureRadiusPx
                                            )
                                            updateLeftAnalogStick(
                                                x = if (currentInvertLeftStickHorizontal) -value.x else value.x,
                                                y = if (currentInvertLeftStick) -value.y else value.y,
                                                sensitivity = currentTouchscreenLeftStickSensitivity,
                                                sent = leftGestureSent,
                                                onPadInput = currentOnPadInput
                                            )
                                            change.consume()
                                        } else if (pointerId == rightGesturePointerId) {
                                            val value = calculateRightStickGestureValue(
                                                deltaX = change.position.x - rightGestureOrigin.x,
                                                deltaY = change.position.y - rightGestureOrigin.y,
                                                radiusPx = gestureRadiusPx
                                            )
                                            updateRightAnalogStick(
                                                x = if (currentInvertRightStickHorizontal) -value.x else value.x,
                                                y = if (currentInvertRightStick) -value.y else value.y,
                                                sensitivity = currentTouchscreenRightStickSensitivity,
                                                sent = rightGestureSent,
                                                onPadInput = currentOnPadInput
                                            )
                                            change.consume()
                                        }
                                    }

                                    change.previousPressed -> {
                                        if (buttonInput.up(pointerId, x, y)) {
                                            change.consume()
                                        } else if (pointerId == leftGesturePointerId) {
                                            releaseTouchscreenStick(TouchscreenStickGestureTarget.LEFT)
                                            change.consume()
                                        } else if (pointerId == rightGesturePointerId) {
                                            releaseTouchscreenStick(TouchscreenStickGestureTarget.RIGHT)
                                            change.consume()
                                        }
                                    }
                                }
                            }
                            pressedTargets = buttonInput.pressedTargets
                        }
                    }
                } finally {
                    buttonInput.cancelPointers()
                    pressedTargets = buttonInput.pressedTargets
                    releaseTouchscreenGestures()
                }
            }
    ) {
        specs.forEach { spec ->
            val controlModifier = Modifier.offset {
                    IntOffset(
                        (spec.x.roundToPx() - groupRect.left.roundToInt()),
                        (spec.y.roundToPx() - groupRect.top.roundToInt())
                    )
                }
            // Each button follows only its own pressed state: a press recomposes that button, not
            // the group with every other button in it.
            val pressed = remember(spec.id) { derivedStateOf { spec.id in pressedTargets } }
            TouchButtonVisual(
                spec = spec,
                pressed = pressed,
                visualStyle = visualStyle,
                pressEffect = pressEffect,
                modifier = controlModifier
            )
        }
    }
}

@Composable
private fun TouchButtonVisual(
    spec: TouchButtonSpec,
    pressed: State<Boolean>,
    visualStyle: TouchControlVisualStyle,
    pressEffect: TouchControlPressEffect,
    modifier: Modifier
) {
    val vectorDrawable = spec.customControl
        ?.takeIf { it.usesVectorStyle }
        ?.let { actionDrawableRes(it.actionId) }
    if (spec.customControl != null && vectorDrawable == null) {
        CustomControlVisual(
            control = spec.customControl,
            pressed = pressed.value,
            modifier = modifier.size(spec.width, spec.height)
        )
    } else {
        VectorOverlayButton(
            drawableRes = vectorDrawable ?: requireNotNull(spec.drawableRes),
            width = spec.width,
            height = spec.height,
            shape = spec.shape,
            alpha = spec.opacity,
            pressed = pressed.value,
            visualStyle = visualStyle,
            pressEffect = pressEffect,
            modifier = modifier
        )
    }
}

private fun updateAnalogStick(
    x: Float, y: Float,
    sensitivity: Float = 1f,
    upKey: Int, rightKey: Int, downKey: Int, leftKey: Int,
    sent: PadKeyEmitCache,
    onPadInput: (Int, Int, Boolean) -> Unit
) {
    val feel = TouchStickFeel.current
    val (shapedX, shapedY) = if (feel.isIdentity) x to y else feel.shape(x, y)
    val scaledX = (shapedX * sensitivity.coerceIn(0.5f, 2f)).coerceIn(-1f, 1f)
    val scaledY = (shapedY * sensitivity.coerceIn(0.5f, 2f)).coerceIn(-1f, 1f)
    val right = (scaledX.coerceAtLeast(0f) * 255f).roundToInt()
    val left = ((-scaledX).coerceAtLeast(0f) * 255f).roundToInt()
    val down = (scaledY.coerceAtLeast(0f) * 255f).roundToInt()
    val up = ((-scaledY).coerceAtLeast(0f) * 255f).roundToInt()
    val centre = sent.returnsToCentre(up == 0 && right == 0 && down == 0 && left == 0)
    sent.emit(upKey, up, onPadInput, force = centre)
    sent.emit(rightKey, right, onPadInput, force = centre)
    sent.emit(downKey, down, onPadInput, force = centre)
    sent.emit(leftKey, left, onPadInput, force = centre)
}

internal fun updateRightAnalogStick(
    x: Float,
    y: Float,
    sensitivity: Float = 1f,
    sent: PadKeyEmitCache,
    onPadInput: (Int, Int, Boolean) -> Unit
) {
    updateAnalogStick(
        x = x,
        y = y,
        sensitivity = sensitivity,
        upKey = PadKey.RIGHT_STICK_UP,
        rightKey = PadKey.RIGHT_STICK_RIGHT,
        downKey = PadKey.RIGHT_STICK_DOWN,
        leftKey = PadKey.RIGHT_STICK_LEFT,
        sent = sent,
        onPadInput = onPadInput
    )
}

internal fun updateLeftAnalogStick(
    x: Float,
    y: Float,
    sensitivity: Float = 1f,
    sent: PadKeyEmitCache,
    onPadInput: (Int, Int, Boolean) -> Unit
) {
    updateAnalogStick(
        x = x,
        y = y,
        sensitivity = sensitivity,
        upKey = PadKey.LEFT_STICK_UP,
        rightKey = PadKey.LEFT_STICK_RIGHT,
        downKey = PadKey.LEFT_STICK_DOWN,
        leftKey = PadKey.LEFT_STICK_LEFT,
        sent = sent,
        onPadInput = onPadInput
    )
}

private fun formatSaveTimestamp(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(timestamp))
}

private fun formatPlayTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

@Composable
private fun EmulationSidebarMenu(
    secondDisplaySession: SecondaryDisplaySession,
    uiState: EmulationUiState,
    playTimeMs: () -> Long,
    gamepadConnected: Boolean,
    globalDefaults: SettingsSnapshot,
    overlayDefaults: OverlayLayoutSnapshot,
    onClose: () -> Unit,
    onPauseToggle: () -> Unit,
    onSwapDisc: () -> Unit,
    onOpenGuide: () -> Unit,
    onQuickSave: () -> Unit,
    onQuickLoad: () -> Unit,
    onLoadAutoSave: () -> Unit,
    onSetAutoSaveEnabled: (Boolean) -> Unit,
    onSetAutoSaveIntervalMinutes: (Int) -> Unit,
    onSetAutoSaveOnExit: (Boolean) -> Unit,
    onSetAutoLoadOnStart: (Boolean) -> Unit,
    onSaveGameSettingsProfile: () -> Unit,
    onResetGameSettingsProfile: () -> Unit,
    onSetCoreOption: (String, String) -> Unit,
    onNextSlot: () -> Unit,
    onPrevSlot: () -> Unit,
    onToggleFps: () -> Unit,
    onSetFrameLimit: () -> Unit,
    onSetTargetFps: (Int) -> Unit,
    onSetFpsOverlayMode: (Int) -> Unit,
    onSetFpsOverlayCorner: (Int) -> Unit,
    onSetFpsOverlayScale: (Int) -> Unit,
    onSetFpsOverlayMetrics: (Int) -> Unit,
    onSetOverlayScale: (Int) -> Unit,
    onSetOverlayOpacity: (Int) -> Unit,
    onSetHideOverlayOnGamepad: (Boolean) -> Unit,
    onSetFastControlResponse: (Boolean) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSetStickScale: (Int) -> Unit,
    onSetLeftStickSensitivity: (Int) -> Unit,
    onSetRightStickSensitivity: (Int) -> Unit,
    onSetInvertLeftStick: (Boolean) -> Unit,
    onSetInvertRightStick: (Boolean) -> Unit,
    onSetInvertLeftStickHorizontal: (Boolean) -> Unit,
    onSetInvertRightStickHorizontal: (Boolean) -> Unit,
    onSetGamepadStickDeadzone: (Int) -> Unit,
    onSetGamepadLeftStickSensitivity: (Int) -> Unit,
    onSetGamepadRightStickSensitivity: (Int) -> Unit,
    onSetGamepadLeftStickNegativeDeadzone: (Int) -> Unit,
    onSetGamepadRightStickNegativeDeadzone: (Int) -> Unit,
    onSetGamepadLeftStickAntiDeadzone: (Int) -> Unit,
    onSetGamepadRightStickAntiDeadzone: (Int) -> Unit,
    onSetGamepadLeftStickCurve: (Int) -> Unit,
    onSetGamepadRightStickCurve: (Int) -> Unit,
    onSetTouchscreenRightStick: (Boolean) -> Unit,
    onSetTouchscreenRightStickSensitivity: (Int) -> Unit,
    onSetTouchscreenLeftStick: (Boolean) -> Unit,
    onSetTouchscreenLeftStickSensitivity: (Int) -> Unit,
    onToggleControls: () -> Unit,
    onOpenControlsEditor: () -> Unit,
    onOpenGamepadMapping: () -> Unit,
    onOpenKeyboardMouseSettings: () -> Unit,
    onSetRenderer: (Int) -> Unit,
    onSetUpscale: (Float) -> Unit,
    onSetAspectRatio: (Int) -> Unit,
    onSetEnableCheats: (Boolean) -> Unit,
    onToggleCheat: (String, Boolean) -> Unit,
    onSetCheatGroupEnabled: (List<String>, Boolean) -> Unit,
    onSetAllCheatsEnabled: (Boolean) -> Unit,
    onRefreshCheats: () -> Unit,
    cheatPackBrowserState: State<CheatPackBrowserState>,
    onLoadCheatPacks: (Boolean) -> Unit,
    onInstallCheatPack: (RemoteCheatPack) -> Unit,
    onImportCheatPack: (String, String?) -> Unit,
    shaderBrowserState: State<ShaderBrowserState>,
    onRefreshShaders: () -> Unit,
    onDownloadShaderPack: () -> Unit,
    onImportShaderPack: (android.net.Uri) -> Unit,
    onSelectShaderPreset: (String) -> Unit,
    onUseGlobalShader: () -> Unit,
    onSetInGameShadersEnabled: (Boolean) -> Unit,
    driverBrowserState: State<GpuDriverBrowserState>,
    onRefreshDrivers: () -> Unit,
    onSetDriverScope: (GpuDriverScope) -> Unit,
    onSelectDriver: (String?) -> Unit,
    onUseGlobalDriver: () -> Unit,
    onDownloadDriver: (com.sbro.emucorea.core.RemoteGpuDriver) -> Unit,
    onImportDriver: (android.net.Uri) -> Unit,
    onRefreshDriverCatalog: () -> Unit,
    onDriverMessageShown: () -> Unit,
    onSetAudioVolume: (Int) -> Unit,
    onSetAudioMuted: (Boolean) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (UiTrace.ENABLED) SideEffect { UiTrace.menuRecomposed() }
    val gameHeader = rememberEmulationMenuGameHeader(uiState)
    val touchSettings = touchSettingsShown()
    val sectionTitleColor = MaterialTheme.colorScheme.primary
    val sectionSpacing = 16.dp
    val sectionLabelInset = 4.dp
    val sectionLabelTopPadding = 8.dp
    val navPadding = steadyBarsPadding(WindowInsets.navigationBars)
    val animatedRightInset by animateDpAsState(
        targetValue = navPadding.calculateEndPadding(LocalLayoutDirection.current),
        animationSpec = tween(durationMillis = 220),
        label = "emulation_menu_right_inset"
    )
    val animatedBottomInset by animateDpAsState(
        targetValue = navPadding.calculateBottomPadding(),
        animationSpec = tween(durationMillis = 220),
        label = "emulation_menu_bottom_inset"
    )
    val drawerBottomPadding = when {
        !uiState.controlsVisible -> 0.dp
        uiState.compactControls -> 28.dp
        else -> 36.dp
    }
    var selectedMenuTabName by rememberSaveable { mutableStateOf(EmulationMenuTab.Session.name) }
    val selectedMenuTab = remember(selectedMenuTabName) { EmulationMenuTab.valueOf(selectedMenuTabName) }
    val firstMenuFocusRequester = remember { FocusRequester() }
    val railFocusRequesters = remember {
        EmulationMenuTab.entries.associateWith { FocusRequester() }
    }
    // What does not fit while a state is saved or loaded waits for it without going grey: only the pressed button
    // shows that something happens.
    val whenIdle: (() -> Unit) -> () -> Unit = { action -> { if (!uiState.isActionInProgress) action() } }
    var autoSaveIntervalText by remember(uiState.autoSaveIntervalMinutes) {
        mutableStateOf(uiState.autoSaveIntervalMinutes.toString())
    }
    val sessionScrollState = rememberScrollState()
    val controlsScrollState = rememberScrollState()
    val emulationScrollState = rememberScrollState()
    val cheatsScrollState = rememberScrollState()
    val shadersScrollState = rememberScrollState()
    val driversScrollState = rememberScrollState()
    val graphicsScrollState = rememberScrollState()
    val achievementsScrollState = rememberScrollState()
    val selectedTabScrollState = when (selectedMenuTab) {
        EmulationMenuTab.Session -> sessionScrollState
        EmulationMenuTab.Controls -> controlsScrollState
        EmulationMenuTab.Emulation -> emulationScrollState
        EmulationMenuTab.Cheats -> cheatsScrollState
        EmulationMenuTab.Shaders -> shadersScrollState
        EmulationMenuTab.Drivers -> driversScrollState
        EmulationMenuTab.Graphics -> graphicsScrollState
        EmulationMenuTab.Achievements -> achievementsScrollState
    }
    val inputModeManager = LocalInputModeManager.current
    LaunchedEffect(Unit) {
        // The press that opened the menu went to the emulator, so Android may still be in touch mode.
        if (GamepadManager.isGamepadConnected()) inputModeManager.requestInputMode(InputMode.Keyboard)
    }
    LaunchedEffect(selectedMenuTab) {
        railFocusRequesters[selectedMenuTab]?.requestFocus()
    }
    ProvideGamepadFirstFocus(railFocusRequesters.getValue(selectedMenuTab))
    // Cheats can be toggled or installed from the cheat manager; re-read the
    // installed list every time the tab is opened so both stay in sync. The
    // pack catalog is fetched at the same time (cached by the repository).
    LaunchedEffect(selectedMenuTab) {
        if (selectedMenuTab == EmulationMenuTab.Cheats) {
            onRefreshCheats()
            onLoadCheatPacks(false)
        }
    }
    // The app-wide shader or the game manager can change the selected preset
    // while the game is running, so re-resolve the effective selection whenever
    // the Shaders tab is opened.
    LaunchedEffect(selectedMenuTab) {
        if (selectedMenuTab == EmulationMenuTab.Shaders) {
            onRefreshShaders()
        }
    }
    // Installed drivers and the effective selection can change outside the menu (the driver
    // manager, a game profile edit), so re-read them whenever the Drivers tab is opened. The
    // catalog is only fetched until it has loaded once.
    LaunchedEffect(selectedMenuTab) {
        if (selectedMenuTab == EmulationMenuTab.Drivers) {
            onRefreshDrivers()
        }
    }
    RecomposeScope { DriverMessageEffect(state = driverBrowserState.value, onMessageShown = onDriverMessageShown) }
    val importDriverClick = rememberDriverImportLauncher(onImportDriver)
    val customDriversSupported = customGpuDriversSupported()
    val menuTabs = remember(uiState.gameMenuTabOrder, uiState.hiddenGameMenuTabs, customDriversSupported) {
        uiState.gameMenuTabOrder
            .filterNot(uiState.hiddenGameMenuTabs::contains)
            .filter { it != GameMenuTabId.DRIVERS || customDriversSupported }
            .map(GameMenuTabId::toEmulationMenuTab)
            .ifEmpty { listOf(EmulationMenuTab.Session) }
    }
    LaunchedEffect(menuTabs, selectedMenuTab) {
        if (selectedMenuTab !in menuTabs) {
            selectedMenuTabName = menuTabs.first().name
        }
    }
    fun selectRelativeMenuTab(offset: Int) {
        val currentIndex = menuTabs.indexOf(selectedMenuTab).coerceAtLeast(0)
        selectedMenuTabName = menuTabs[(currentIndex + offset + menuTabs.size) % menuTabs.size].name
    }
    ProvideGamepadShoulderActions(
        onPrevious = { selectRelativeMenuTab(-1) },
        onNext = { selectRelativeMenuTab(1) }
    )

    // The game header card leads every tab; the lazy Drivers tab reuses it as its first item.
    val menuHeader: @Composable () -> Unit = {
                val menuTitle = gameHeader.title.ifBlank { stringResource(R.string.emulation_sidebar_title) }
                Surface(
                    shape = neonShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)
                                    )
                                )
                            )
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GameCoverArt(
                                coverPath = gameHeader.coverPath,
                                fallbackTitle = menuTitle,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .width(72.dp)
                                    .aspectRatio(com.sbro.emucorea.ui.common.GameCoverAspectRatio),
                                placeholderShape = RectangleShape
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = menuTitle,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = gameHeader.subtitle.ifBlank { stringResource(R.string.emulation_menu_subtitle) },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            DeviceHealthBadges(Modifier.weight(1f))
                            Surface(
                                shape = neonShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                            ) {
                                RecomposeScope {
                                    Text(
                                        text = stringResource(
                                            R.string.emulation_play_time_badge,
                                            formatPlayTime(playTimeMs())
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
    }
    val menuContent: @Composable ColumnScope.() -> Unit = {
                menuHeader()

                var coreOptionsVersion by remember { mutableIntStateOf(0) }
                val onCoreOptionChange: (String, String) -> Unit = { key, value ->
                    onSetCoreOption(key, value)
                    coreOptionsVersion++
                }

                when (selectedMenuTab) {
                    EmulationMenuTab.Session -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                MenuButton(
                                    modifier = Modifier.focusRequester(firstMenuFocusRequester),
                                    icon = if (uiState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    text = stringResource(if (uiState.isPaused) R.string.emulation_resume else R.string.emulation_pause),
                                    onClick = whenIdle(onPauseToggle),
                                    containerColor = if (!uiState.isPaused) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.46f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    }
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                MenuButton(
                                    icon = Icons.AutoMirrored.Rounded.ExitToApp,
                                    text = stringResource(R.string.emulation_exit),
                                    onClick = whenIdle(onExit),
                                    isDestructive = true,
                                    showProgress = uiState.actionLabel == "exiting",
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
                                )
                            }
                        }

                        if (uiState.canSwapDisc) {
                            MenuButton(
                                icon = Icons.Rounded.Album,
                                text = stringResource(R.string.emulation_swap_disc),
                                onClick = whenIdle(onSwapDisc),
                                showProgress = uiState.actionLabel == "swapping_disc",
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
                            )
                        }

                        MenuButton(
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            text = stringResource(R.string.guide_open),
                            onClick = onOpenGuide,
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
                        )

                        val visibleSessionSections = gameMenuSectionsForTab(
                            GameMenuTabId.SESSION,
                            uiState.gameMenuSectionOrder
                        )
                            .filterNot(uiState.hiddenGameMenuSections::contains)
                        visibleSessionSections.forEachIndexed { index, section ->
                        val includeFollowingAutoSave = section == GameMenuSectionId.SAVE_STATES &&
                            visibleSessionSections.getOrNull(index + 1) == GameMenuSectionId.AUTO_SAVE
                        val mergedIntoPreviousSaveStates = section == GameMenuSectionId.AUTO_SAVE &&
                            visibleSessionSections.getOrNull(index - 1) == GameMenuSectionId.SAVE_STATES
                        if (!mergedIntoPreviousSaveStates &&
                            (section == GameMenuSectionId.SAVE_STATES || section == GameMenuSectionId.AUTO_SAVE)
                        ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = neonShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (section == GameMenuSectionId.SAVE_STATES) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.detail_save_states),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = onPrevSlot,
                                        enabled = uiState.currentSlot > 1,
                                        colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(
                                            contentColor = MaterialTheme.colorScheme.primary
                                        )
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null)
                                    }
                                    Text(
                                        text = "${uiState.currentSlot}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                    IconButton(
                                        onClick = onNextSlot,
                                        enabled = uiState.currentSlot < 10,
                                        colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(
                                            contentColor = MaterialTheme.colorScheme.primary
                                        )
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                                    }
                                }

                                SaveSlotPreview(
                                    slot = uiState.currentSlot,
                                    previewPath = uiState.currentSlotPreviewPath,
                                    lastModified = uiState.currentSlotLastModified,
                                    isSaving = uiState.actionLabel == "saving",
                                    gameTitle = uiState.currentGameTitle
                                )

                                }

                                if (includeFollowingAutoSave) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                }

                                if (section == GameMenuSectionId.AUTO_SAVE || includeFollowingAutoSave) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SaveSlotThumbnail(
                                        previewPath = uiState.autoSavePreviewPath,
                                        lastModified = uiState.autoSaveLastModified,
                                        contentDescription = stringResource(R.string.emulation_auto_save_title),
                                        modifier = Modifier
                                            .width(74.dp)
                                            .aspectRatio(16f / 9f)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        TitleWithHelp(
                                            text = stringResource(R.string.emulation_auto_save_title),
                                            helpText = stringResource(R.string.emulation_help_auto_save),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (uiState.autoSaveLastModified > 0L) {
                                                formatSaveTimestamp(uiState.autoSaveLastModified)
                                            } else {
                                                stringResource(R.string.emulation_auto_save_empty)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Switch(
                                        checked = uiState.autoSaveEnabled,
                                        onCheckedChange = onSetAutoSaveEnabled
                                    )
                                }

                                AnimatedVisibility(visible = uiState.autoSaveEnabled) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        TitleWithHelp(
                                            text = stringResource(R.string.emulation_auto_save_interval_label),
                                            helpText = stringResource(R.string.emulation_help_auto_save_interval),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedTextField(
                                            value = autoSaveIntervalText,
                                            onValueChange = { raw ->
                                                val filtered = raw.filter(Char::isDigit).take(3)
                                                autoSaveIntervalText = filtered
                                                filtered.toIntOrNull()?.takeIf { it >= 1 }?.let { minutes ->
                                                    onSetAutoSaveIntervalMinutes(minutes)
                                                }
                                            },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            shape = neonShape(16.dp),
                                            textStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            modifier = Modifier
                                                .width(108.dp)
                                                .height(48.dp),
                                            suffix = {
                                                Text(stringResource(R.string.emulation_auto_save_interval_suffix))
                                            }
                                        )
                                    }
                                }
                                }
                            }
                        }

                        }

                        if ((section == GameMenuSectionId.AUTO_SAVE && !mergedIntoPreviousSaveStates) ||
                            includeFollowingAutoSave
                        ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = neonShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SaveSlotThumbnail(
                                    previewPath = uiState.autoSavePreviewPath,
                                    lastModified = uiState.autoSaveLastModified,
                                    contentDescription = stringResource(R.string.emulation_auto_save_restore_title),
                                    modifier = Modifier
                                        .width(64.dp)
                                        .aspectRatio(16f / 9f)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.emulation_auto_save_restore_title),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (uiState.autoSaveLastModified > 0L) {
                                            formatSaveTimestamp(uiState.autoSaveLastModified)
                                        } else {
                                            stringResource(R.string.emulation_auto_save_empty)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                CompactIconActionButton(
                                    icon = Icons.Rounded.Restore,
                                    contentDescription = stringResource(R.string.emulation_quick_load_desc),
                                    onClick = onLoadAutoSave,
                                    enabled = uiState.autoSaveLastModified > 0L,
                                    showProgress = uiState.actionLabel == "loading_auto"
                                )
                            }
                        }

                        }

                        if (section == GameMenuSectionId.QUICK_ACTIONS) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                QuickIconActionButton(
                                    icon = Icons.Rounded.Save,
                                    contentDescription = stringResource(R.string.emulation_quick_save_desc),
                                    onClick = onQuickSave,
                                    enabled = true,
                                    showProgress = uiState.actionLabel == "saving",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                                    label = stringResource(R.string.emulation_quick_save)
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                QuickIconActionButton(
                                    icon = Icons.Rounded.Restore,
                                    contentDescription = stringResource(R.string.emulation_quick_load_desc),
                                    onClick = onQuickLoad,
                                    enabled = true,
                                    showProgress = uiState.actionLabel == "loading",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                                    label = stringResource(R.string.emulation_quick_load)
                                )
                            }
                        }

                        }

                        if (section == GameMenuSectionId.AUTOMATION) {
                        SettingsToggle(
                            title = stringResource(R.string.emulation_auto_save_on_exit),
                            checked = uiState.autoSaveOnExit,
                            onCheckedChange = onSetAutoSaveOnExit,
                            helpText = stringResource(R.string.emulation_auto_save_on_exit_desc)
                        )

                        SettingsToggle(
                            title = stringResource(R.string.emulation_auto_load_on_start),
                            checked = uiState.autoLoadOnStart,
                            onCheckedChange = onSetAutoLoadOnStart,
                            helpText = stringResource(R.string.emulation_auto_load_on_start_desc)
                        )

                        }

                        if (section == GameMenuSectionId.GAME_PROFILE) {
                        SidebarSectionTitle(
                            text = stringResource(R.string.game_settings_overlay_section).uppercase(),
                            color = sectionTitleColor,
                            topPadding = sectionLabelTopPadding,
                            horizontalInset = sectionLabelInset
                        )

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = neonShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        if (uiState.gameSettingsProfileActive) {
                                            R.string.game_settings_overlay_profile_active
                                        } else {
                                            R.string.game_settings_overlay_profile_inactive
                                        }
                                    ),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.game_settings_overlay_profile_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                MenuButton(
                                    icon = Icons.Rounded.Save,
                                    text = stringResource(R.string.game_settings_overlay_save),
                                    onClick = whenIdle(onSaveGameSettingsProfile),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                MenuButton(
                                    icon = Icons.Rounded.Restore,
                                    text = stringResource(R.string.game_settings_overlay_reset),
                                    onClick = whenIdle(onResetGameSettingsProfile),
                                    enabled = uiState.gameSettingsProfileActive,
                                    unavailable = !uiState.gameSettingsProfileActive,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                )
                            }
                        }

                        }
                            }

                    }

                    EmulationMenuTab.Controls -> {
                        gameMenuSectionsForTab(GameMenuTabId.CONTROLS, uiState.gameMenuSectionOrder)
                            .filterNot(uiState.hiddenGameMenuSections::contains)
                            .forEach { section ->
                                when (section) {
                                    GameMenuSectionId.CONTROLS_GENERAL -> {
                        SidebarSectionTitle(
                            text = stringResource(R.string.settings_controls_tab).uppercase(),
                            color = sectionTitleColor,
                            topPadding = sectionLabelTopPadding,
                            horizontalInset = sectionLabelInset
                        )

                        if (touchSettings) {
                        MenuButton(
                            icon = Icons.Rounded.TouchApp,
                            text = stringResource(R.string.settings_edit_controls),
                            onClick = onOpenControlsEditor,
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                        )

                        MenuButton(
                            icon = if (uiState.controlsVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            text = stringResource(if (uiState.controlsVisible) R.string.emulation_hide_controls else R.string.emulation_show_controls),
                            onClick = onToggleControls,
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
                        )

                        SettingsToggle(
                            title = stringResource(R.string.settings_gamepad_hide_overlay),
                            checked = uiState.hideOverlayOnGamepad,
                            onCheckedChange = onSetHideOverlayOnGamepad,
                            helpText = stringResource(R.string.settings_help_hide_overlay_on_gamepad),
                            onResetToDefault = { onSetHideOverlayOnGamepad(overlayDefaults.hideOverlayOnGamepad) }
                        )
                        }

                        SettingsToggle(
                            title = stringResource(R.string.settings_fast_control_response),
                            checked = uiState.fastControlResponse,
                            onCheckedChange = onSetFastControlResponse,
                            helpText = stringResource(R.string.settings_help_fast_control_response),
                            onResetToDefault = { onSetFastControlResponse(overlayDefaults.fastControlResponse) }
                        )

                        SettingsToggle(
                            title = stringResource(R.string.settings_keep_screen_on),
                            checked = uiState.keepScreenOn,
                            onCheckedChange = onSetKeepScreenOn,
                            helpText = stringResource(R.string.settings_help_keep_screen_on),
                            onResetToDefault = { onSetKeepScreenOn(globalDefaults.keepScreenOn) }
                        )

                        CoreOptionRows(
                            options = PpssppCoreOptions.gameMenuControlsOptions(),
                            version = coreOptionsVersion,
                            perGameOverrides = uiState.perGameCoreOptions,
                            onValueChange = onCoreOptionChange
                        )

                                    }

                                    GameMenuSectionId.CONTROLS_TOUCH -> {

                        if (touchSettings) {
                        OverlaySubsectionLabel(text = stringResource(R.string.settings_touch_controls_section))

                        LiveSliderRow(
                            title = stringResource(R.string.settings_overlay_scale),
                            valueLabelForValue = { "$it%" },
                            value = uiState.overlayScale.toFloat(),
                            range = 50f..150f,
                            steps = 99,
                            onValueChange = { onSetOverlayScale(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_overlay_scale),
                            onResetToDefault = { onSetOverlayScale(overlayDefaults.overlayScale) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.settings_overlay_opacity),
                            valueLabelForValue = { "$it%" },
                            value = uiState.overlayOpacity.toFloat(),
                            range = AppPreferences.OVERLAY_OPACITY_MIN.toFloat()..
                                AppPreferences.OVERLAY_OPACITY_MAX.toFloat(),
                            steps = AppPreferences.OVERLAY_OPACITY_MAX -
                                AppPreferences.OVERLAY_OPACITY_MIN - 1,
                            onValueChange = { onSetOverlayOpacity(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_overlay_opacity),
                            onResetToDefault = { onSetOverlayOpacity(overlayDefaults.overlayOpacity) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.emulation_stick_scale),
                            valueLabelForValue = { "$it%" },
                            value = uiState.stickScale.toFloat(),
                            range = AppPreferences.OVERLAY_CONTROL_SCALE_MIN.toFloat()..
                                AppPreferences.OVERLAY_CONTROL_SCALE_MAX.toFloat(),
                            steps = AppPreferences.OVERLAY_CONTROL_SCALE_MAX -
                                AppPreferences.OVERLAY_CONTROL_SCALE_MIN - 1,
                            onValueChange = { onSetStickScale(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_stick_scale),
                            onResetToDefault = { onSetStickScale(overlayDefaults.stickScale) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.settings_left_stick_sensitivity),
                            valueLabelForValue = { "$it%" },
                            value = uiState.leftStickSensitivity.toFloat(),
                            range = 50f..200f,
                            steps = 149,
                            onValueChange = { onSetLeftStickSensitivity(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_left_stick_sensitivity),
                            onResetToDefault = { onSetLeftStickSensitivity(AppPreferences.DEFAULT_STICK_SENSITIVITY) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.settings_right_stick_sensitivity),
                            valueLabelForValue = { "$it%" },
                            value = uiState.rightStickSensitivity.toFloat(),
                            range = 50f..200f,
                            steps = 149,
                            onValueChange = { onSetRightStickSensitivity(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_right_stick_sensitivity),
                            onResetToDefault = { onSetRightStickSensitivity(AppPreferences.DEFAULT_STICK_SENSITIVITY) }
                        )
                        }

                        SettingsToggle(
                            title = stringResource(R.string.settings_invert_left_stick),
                            checked = uiState.invertLeftStick,
                            onCheckedChange = onSetInvertLeftStick,
                            helpText = stringResource(R.string.settings_help_invert_left_stick),
                            onResetToDefault = { onSetInvertLeftStick(false) }
                        )

                        SettingsToggle(
                            title = stringResource(R.string.settings_invert_left_stick_horizontal),
                            checked = uiState.invertLeftStickHorizontal,
                            onCheckedChange = onSetInvertLeftStickHorizontal,
                            helpText = stringResource(R.string.settings_help_invert_left_stick_horizontal),
                            onResetToDefault = { onSetInvertLeftStickHorizontal(false) }
                        )

                        SettingsToggle(
                            title = stringResource(R.string.settings_invert_right_stick),
                            checked = uiState.invertRightStick,
                            onCheckedChange = onSetInvertRightStick,
                            helpText = stringResource(R.string.settings_help_invert_right_stick),
                            onResetToDefault = { onSetInvertRightStick(false) }
                        )

                        SettingsToggle(
                            title = stringResource(R.string.settings_invert_right_stick_horizontal),
                            checked = uiState.invertRightStickHorizontal,
                            onCheckedChange = onSetInvertRightStickHorizontal,
                            helpText = stringResource(R.string.settings_help_invert_right_stick_horizontal),
                            onResetToDefault = { onSetInvertRightStickHorizontal(false) }
                        )

                                    }

                                    GameMenuSectionId.CONTROLS_GAMEPAD -> {

                        OverlaySubsectionLabel(text = stringResource(R.string.settings_gamepad_controls_section))

                        if (!gamepadConnected) {
                            Text(
                                text = stringResource(R.string.settings_gamepad_controls_disconnected_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        LiveSliderRow(
                            title = stringResource(R.string.settings_gamepad_stick_deadzone),
                            valueLabelForValue = { "$it%" },
                            value = uiState.gamepadStickDeadzone.toFloat(),
                            range = 0f..35f,
                            steps = 34,
                            enabled = gamepadConnected,
                            onValueChange = { onSetGamepadStickDeadzone(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_gamepad_stick_deadzone),
                            onResetToDefault = { onSetGamepadStickDeadzone(AppPreferences.DEFAULT_GAMEPAD_STICK_DEADZONE) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.settings_gamepad_left_stick_sensitivity),
                            valueLabelForValue = { "$it%" },
                            value = uiState.gamepadLeftStickSensitivity.toFloat(),
                            range = 50f..200f,
                            steps = 149,
                            enabled = gamepadConnected,
                            onValueChange = { onSetGamepadLeftStickSensitivity(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_gamepad_left_stick_sensitivity),
                            onResetToDefault = { onSetGamepadLeftStickSensitivity(AppPreferences.DEFAULT_GAMEPAD_STICK_SENSITIVITY) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.settings_gamepad_right_stick_sensitivity),
                            valueLabelForValue = { "$it%" },
                            value = uiState.gamepadRightStickSensitivity.toFloat(),
                            range = 50f..200f,
                            steps = 149,
                            enabled = gamepadConnected,
                            onValueChange = { onSetGamepadRightStickSensitivity(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_gamepad_right_stick_sensitivity),
                            onResetToDefault = { onSetGamepadRightStickSensitivity(AppPreferences.DEFAULT_GAMEPAD_STICK_SENSITIVITY) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.settings_gamepad_left_stick_negative_deadzone),
                            valueLabelForValue = { "$it%" },
                            value = uiState.gamepadLeftStickNegativeDeadzone.toFloat(),
                            range = 0f..AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX.toFloat(),
                            steps = AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX - 1,
                            enabled = gamepadConnected,
                            onValueChange = { onSetGamepadLeftStickNegativeDeadzone(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_gamepad_stick_negative_deadzone),
                            onResetToDefault = { onSetGamepadLeftStickNegativeDeadzone(globalDefaults.gamepadLeftStickNegativeDeadzone) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.settings_gamepad_right_stick_negative_deadzone),
                            valueLabelForValue = { "$it%" },
                            value = uiState.gamepadRightStickNegativeDeadzone.toFloat(),
                            range = 0f..AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX.toFloat(),
                            steps = AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX - 1,
                            enabled = gamepadConnected,
                            onValueChange = { onSetGamepadRightStickNegativeDeadzone(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_gamepad_stick_negative_deadzone),
                            onResetToDefault = { onSetGamepadRightStickNegativeDeadzone(globalDefaults.gamepadRightStickNegativeDeadzone) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.settings_gamepad_left_stick_anti_deadzone),
                            valueLabelForValue = { "$it%" },
                            value = uiState.gamepadLeftStickAntiDeadzone.toFloat(),
                            range = 0f..AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX.toFloat(),
                            steps = AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX - 1,
                            enabled = gamepadConnected,
                            onValueChange = { onSetGamepadLeftStickAntiDeadzone(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_gamepad_stick_anti_deadzone),
                            onResetToDefault = { onSetGamepadLeftStickAntiDeadzone(globalDefaults.gamepadLeftStickAntiDeadzone) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.settings_gamepad_right_stick_anti_deadzone),
                            valueLabelForValue = { "$it%" },
                            value = uiState.gamepadRightStickAntiDeadzone.toFloat(),
                            range = 0f..AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX.toFloat(),
                            steps = AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX - 1,
                            enabled = gamepadConnected,
                            onValueChange = { onSetGamepadRightStickAntiDeadzone(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_gamepad_stick_anti_deadzone),
                            onResetToDefault = { onSetGamepadRightStickAntiDeadzone(globalDefaults.gamepadRightStickAntiDeadzone) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.settings_gamepad_left_stick_curve),
                            valueLabelForValue = { "$it%" },
                            value = uiState.gamepadLeftStickCurve.toFloat(),
                            range = AppPreferences.GAMEPAD_STICK_CURVE_MIN.toFloat()..AppPreferences.GAMEPAD_STICK_CURVE_MAX.toFloat(),
                            steps = AppPreferences.GAMEPAD_STICK_CURVE_MAX - AppPreferences.GAMEPAD_STICK_CURVE_MIN - 1,
                            enabled = gamepadConnected,
                            onValueChange = { onSetGamepadLeftStickCurve(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_gamepad_stick_curve),
                            onResetToDefault = { onSetGamepadLeftStickCurve(globalDefaults.gamepadLeftStickCurve) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.settings_gamepad_right_stick_curve),
                            valueLabelForValue = { "$it%" },
                            value = uiState.gamepadRightStickCurve.toFloat(),
                            range = AppPreferences.GAMEPAD_STICK_CURVE_MIN.toFloat()..AppPreferences.GAMEPAD_STICK_CURVE_MAX.toFloat(),
                            steps = AppPreferences.GAMEPAD_STICK_CURVE_MAX - AppPreferences.GAMEPAD_STICK_CURVE_MIN - 1,
                            enabled = gamepadConnected,
                            onValueChange = { onSetGamepadRightStickCurve(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_gamepad_stick_curve),
                            onResetToDefault = { onSetGamepadRightStickCurve(globalDefaults.gamepadRightStickCurve) }
                        )

                        if (touchSettings) {
                        SettingsToggle(
                            title = stringResource(R.string.settings_touchscreen_left_stick),
                            checked = uiState.touchscreenLeftStick,
                            onCheckedChange = onSetTouchscreenLeftStick,
                            helpText = stringResource(R.string.settings_help_touchscreen_left_stick),
                            onResetToDefault = { onSetTouchscreenLeftStick(globalDefaults.touchscreenLeftStick) }
                        )

                        if (uiState.touchscreenLeftStick) {
                            LiveSliderRow(
                                title = stringResource(R.string.settings_touchscreen_left_stick_sensitivity),
                                valueLabelForValue = { "$it%" },
                                value = uiState.touchscreenLeftStickSensitivity.toFloat(),
                                range = AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MIN.toFloat()..
                                    AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MAX.toFloat(),
                                steps = AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MAX -
                                    AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MIN - 1,
                                onValueChange = { onSetTouchscreenLeftStickSensitivity(it.toInt()) },
                                helpText = stringResource(R.string.settings_help_touchscreen_left_stick_sensitivity),
                                onResetToDefault = {
                                    onSetTouchscreenLeftStickSensitivity(
                                        globalDefaults.touchscreenLeftStickSensitivity
                                    )
                                }
                            )
                        }

                        SettingsToggle(
                            title = stringResource(R.string.settings_touchscreen_right_stick),
                            checked = uiState.touchscreenRightStick,
                            onCheckedChange = onSetTouchscreenRightStick,
                            helpText = stringResource(R.string.settings_help_touchscreen_right_stick),
                            onResetToDefault = { onSetTouchscreenRightStick(globalDefaults.touchscreenRightStick) }
                        )

                        if (uiState.touchscreenRightStick) {
                            LiveSliderRow(
                                title = stringResource(R.string.settings_touchscreen_right_stick_sensitivity),
                                valueLabelForValue = { "$it%" },
                                value = uiState.touchscreenRightStickSensitivity.toFloat(),
                                range = AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MIN.toFloat()..
                                    AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MAX.toFloat(),
                                steps = AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MAX -
                                    AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MIN - 1,
                                onValueChange = { onSetTouchscreenRightStickSensitivity(it.toInt()) },
                                helpText = stringResource(R.string.settings_help_touchscreen_right_stick_sensitivity),
                                onResetToDefault = {
                                    onSetTouchscreenRightStickSensitivity(
                                        globalDefaults.touchscreenRightStickSensitivity
                                    )
                                }
                            )
                        }
                        }

                        MenuButton(
                            icon = Icons.Rounded.Gamepad,
                            text = stringResource(R.string.settings_gamepad_mapping_title),
                            onClick = onOpenGamepadMapping,
                            enabled = gamepadConnected,
                            unavailable = !gamepadConnected,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f)
                        )

                        MenuButton(
                            icon = Icons.Rounded.Keyboard,
                            text = stringResource(R.string.settings_keyboard_mouse_section),
                            onClick = onOpenKeyboardMouseSettings,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f)
                        )

                                    }

                                    else -> Unit
                                }
                            }
                    }

                    EmulationMenuTab.Emulation -> {
                        gameMenuSectionsForTab(GameMenuTabId.EMULATION, uiState.gameMenuSectionOrder)
                            .filterNot(uiState.hiddenGameMenuSections::contains)
                            .forEach { section ->
                                when (section) {
                                    GameMenuSectionId.EMULATION_PERFORMANCE -> {
                        SidebarSectionTitle(
                            text = stringResource(R.string.settings_emulation_tab).uppercase(),
                            color = sectionTitleColor,
                            topPadding = sectionLabelTopPadding,
                            horizontalInset = sectionLabelInset
                        )

                        SettingsToggle(
                            title = stringResource(R.string.emulation_performance_stats),
                            checked = uiState.showFps,
                            onCheckedChange = { onToggleFps() },
                            helpText = stringResource(R.string.settings_help_show_fps),
                            onResetToDefault = {
                                if (uiState.showFps != globalDefaults.showFps) {
                                    onToggleFps()
                                }
                            }
                        )

                        SettingsToggle(
                            title = stringResource(R.string.settings_frame_limit),
                            checked = uiState.frameLimitEnabled,
                            onCheckedChange = { onSetFrameLimit() },
                            helpText = stringResource(R.string.settings_frame_limit_desc),
                            onResetToDefault = {
                                if (uiState.frameLimitEnabled != globalDefaults.frameLimitEnabled) {
                                    onSetFrameLimit()
                                }
                            }
                        )

                        LiveSelectionRow(
                            title = stringResource(R.string.settings_target_fps),
                            options = TARGET_FPS_CHOICES.map { fps ->
                                LiveSelectionOption(
                                    fps,
                                    if (fps == 0) {
                                        stringResource(R.string.settings_aspect_ratio_auto)
                                    } else {
                                        stringResource(R.string.settings_fps_value, fps)
                                    }
                                )
                            },
                            currentValue = uiState.targetFps,
                            onValueChange = onSetTargetFps,
                            allowWrap = false,
                            horizontalScrolling = true,
                            helpText = stringResource(R.string.settings_target_fps_desc),
                            onResetToDefault = { onSetTargetFps(globalDefaults.targetFps) }
                        )

                        LiveSelectionRow(
                            title = stringResource(R.string.settings_fps_overlay_mode),
                            options = listOf(
                                LiveSelectionOption(FPS_OVERLAY_MODE_SIMPLE, stringResource(R.string.settings_fps_overlay_mode_simple)),
                                LiveSelectionOption(FPS_OVERLAY_MODE_DETAILED, stringResource(R.string.settings_fps_overlay_mode_detailed))
                            ),
                            currentValue = uiState.fpsOverlayMode,
                            onValueChange = onSetFpsOverlayMode,
                            helpText = stringResource(R.string.settings_help_fps_overlay_mode),
                            onResetToDefault = { onSetFpsOverlayMode(globalDefaults.fpsOverlayMode) }
                        )

                        LiveSelectionRow(
                            title = stringResource(R.string.settings_fps_overlay_position),
                            options = fpsOverlayCornerLiveOptions(),
                            currentValue = uiState.fpsOverlayCorner,
                            onValueChange = onSetFpsOverlayCorner,
                            allowWrap = false,
                            horizontalScrolling = true,
                            helpText = stringResource(R.string.settings_help_fps_overlay_position),
                            onResetToDefault = { onSetFpsOverlayCorner(globalDefaults.fpsOverlayCorner) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.settings_fps_overlay_scale),
                            valueLabelResId = R.string.settings_fps_overlay_scale_value,
                            valueLabelForValue = { scale -> "$scale%" },
                            value = uiState.fpsOverlayScale.toFloat(),
                            range = AppPreferences.MIN_FPS_OVERLAY_SCALE.toFloat()..AppPreferences.MAX_FPS_OVERLAY_SCALE.toFloat(),
                            steps = 24,
                            onValueChange = { onSetFpsOverlayScale(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_fps_overlay_scale),
                            onResetToDefault = { onSetFpsOverlayScale(globalDefaults.fpsOverlayScale) }
                        )

                        if (uiState.fpsOverlayMode == FPS_OVERLAY_MODE_DETAILED) {
                            LiveBitmaskChoiceRow(
                                title = stringResource(R.string.settings_fps_overlay_metrics),
                                options = fpsOverlayMetricLiveOptions(),
                                selectedMask = uiState.fpsOverlayMetrics,
                                onToggle = { metric -> onSetFpsOverlayMetrics(uiState.fpsOverlayMetrics xor metric) },
                                helpText = stringResource(R.string.settings_help_fps_overlay_metrics),
                                onResetToDefault = { onSetFpsOverlayMetrics(globalDefaults.fpsOverlayMetrics) }
                            )
                        }

                                    }

                                    GameMenuSectionId.EMULATION_CPU,
                                    GameMenuSectionId.EMULATION_AUDIO -> {

                        if (section == GameMenuSectionId.EMULATION_CPU) {
                            SidebarSectionTitle(
                                text = stringResource(R.string.settings_emulation_tab).uppercase(),
                                color = sectionTitleColor,
                                topPadding = sectionLabelTopPadding,
                                horizontalInset = sectionLabelInset
                            )
                            CoreOptionRows(
                                options = PpssppCoreOptions.gameMenuEmulationOptions(),
                                version = coreOptionsVersion,
                                perGameOverrides = uiState.perGameCoreOptions,
                                onValueChange = onCoreOptionChange
                            )
                        }

                        if (section == GameMenuSectionId.EMULATION_AUDIO) {
                        SidebarSectionTitle(
                            text = stringResource(R.string.settings_audio_tab).uppercase(),
                            color = sectionTitleColor,
                            topPadding = sectionLabelTopPadding,
                            horizontalInset = sectionLabelInset
                        )

                        SettingsToggle(
                            title = stringResource(R.string.settings_audio_mute),
                            checked = uiState.audioMuted,
                            onCheckedChange = onSetAudioMuted,
                            helpText = stringResource(R.string.settings_help_audio_mute),
                            onResetToDefault = { onSetAudioMuted(globalDefaults.audioMuted) }
                        )

                        LiveSliderRow(
                            title = stringResource(R.string.settings_audio_volume),
                            valueLabelForValue = { "$it%" },
                            value = uiState.audioVolume.toFloat(),
                            range = AudioDefaults.VOLUME_MIN.toFloat()..AudioDefaults.VOLUME_MAX.toFloat(),
                            steps = 0,
                            onValueChange = { onSetAudioVolume(it.toInt()) },
                            helpText = stringResource(R.string.settings_help_audio_volume),
                            onResetToDefault = { onSetAudioVolume(globalDefaults.audioVolume) }
                        )
                        }

                                    }

                                    else -> Unit
                                }
                            }
                    }

                    EmulationMenuTab.Cheats -> {
                        gameMenuSectionsForTab(GameMenuTabId.CHEATS, uiState.gameMenuSectionOrder)
                            .filterNot(uiState.hiddenGameMenuSections::contains)
                            .forEach { section ->
                                when (section) {
                                    GameMenuSectionId.EMULATION_CHEATS -> {
                        SidebarSectionTitle(
                            text = stringResource(R.string.emulation_cheats_title).uppercase(),
                            color = sectionTitleColor,
                            topPadding = sectionLabelTopPadding,
                            horizontalInset = sectionLabelInset
                        )

                        SettingsToggle(
                            title = stringResource(R.string.settings_enable_cheats),
                            checked = uiState.enableCheats,
                            onCheckedChange = onSetEnableCheats,
                            helpText = stringResource(R.string.settings_help_cheats),
                            onResetToDefault = { onSetEnableCheats(globalDefaults.enableCheats) }
                        )

                        if (uiState.cheatsUnsupportedPs1) {
                            Text(
                                text = stringResource(R.string.cheats_ps1_unsupported),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        } else {
                            RecomposeScope {
                            EmulationCheatPacksSection(
                                state = cheatPackBrowserState.value,
                                hasInstalledCheats = uiState.availableCheats.isNotEmpty(),
                                onLoad = onLoadCheatPacks,
                                onInstallPack = onInstallCheatPack,
                                onImportText = onImportCheatPack
                            )
                            }

                            EmulationCheatsSection(
                                blocks = uiState.availableCheats,
                                onCheatToggle = onToggleCheat,
                                onGroupToggle = onSetCheatGroupEnabled,
                                onSetAllEnabled = onSetAllCheatsEnabled
                            )
                        }
                                    }

                                    else -> Unit
                                }
                            }
                    }

                    EmulationMenuTab.Shaders -> {
                        gameMenuSectionsForTab(GameMenuTabId.SHADERS, uiState.gameMenuSectionOrder)
                            .filterNot(uiState.hiddenGameMenuSections::contains)
                            .forEach { section ->
                                when (section) {
                                    GameMenuSectionId.SHADERS_LIBRARY -> {
                                        SidebarSectionTitle(
                                            text = stringResource(R.string.emulation_shaders_tab).uppercase(),
                                            color = sectionTitleColor,
                                            topPadding = sectionLabelTopPadding,
                                            horizontalInset = sectionLabelInset
                                        )

                                        RecomposeScope {
                                        EmulationShadersSection(
                                            state = shaderBrowserState.value,
                                            onDownloadPack = onDownloadShaderPack,
                                            onImportPack = onImportShaderPack,
                                            onSelectPreset = onSelectShaderPreset,
                                            onUseGlobal = onUseGlobalShader,
                                            onSetEnabled = onSetInGameShadersEnabled
                                        )
                                        }
                                    }

                                    else -> Unit
                                }
                            }
                    }

                    // Rendered as a lazy list by GameMenuLayoutHost (driversLazyContent).
                    EmulationMenuTab.Drivers -> Unit

                    EmulationMenuTab.Graphics -> {
                        rememberSecondaryDisplay()?.let {
                            SecondaryDisplaySettingsRows(it, session = secondDisplaySession)
                        }
                        gameMenuSectionsForTab(GameMenuTabId.GRAPHICS, uiState.gameMenuSectionOrder)
                            .filterNot(uiState.hiddenGameMenuSections::contains)
                            .forEach { section ->
                                when (section) {
                                    GameMenuSectionId.GRAPHICS_DISPLAY -> {
                        SidebarSectionTitle(
                            text = stringResource(R.string.settings_graphics_tab).uppercase(),
                            color = sectionTitleColor,
                            topPadding = sectionLabelTopPadding,
                            horizontalInset = sectionLabelInset
                        )

                        LiveSelectionRow(
                            title = stringResource(R.string.settings_renderer),
                            options = listOf(
                                LiveSelectionOption(12, stringResource(R.string.settings_renderer_opengl)),
                                LiveSelectionOption(14, stringResource(R.string.settings_renderer_vulkan)),
                                LiveSelectionOption(13, stringResource(R.string.settings_renderer_software))
                            ),
                            currentValue = uiState.renderer,
                            onValueChange = onSetRenderer,
                            allowWrap = false,
                            helpText = stringResource(R.string.settings_help_renderer),
                            onResetToDefault = { onSetRenderer(globalDefaults.renderer) }
                        )
                        // Internal resolution belongs to the app-level per-game
                        // upscale setting (uiState.upscale). Binding this row to
                        // the raw core option (ppsspp_internal_resolution)
                        // persisted changes to the global core-option store, so
                        // they leaked into every game and never appeared in the
                        // game manager.
                        LiveSelectionRow(
                            title = stringResource(R.string.settings_upscale),
                            options = buildUpscaleOptions(
                                stringResource(R.string.settings_upscale_native),
                                EmulatorBridge.getMaxUpscaleMultiplier(uiState.renderer)
                            ).map { (value, label) -> LiveSelectionOption(value, label) },
                            currentValue = upscaleMultiplierValue(uiState.upscale),
                            onValueChange = { onSetUpscale(upscaleKeyToMultiplier(it)) },
                            allowWrap = false,
                            horizontalScrolling = true,
                            helpText = stringResource(R.string.settings_help_upscale),
                            onResetToDefault = { onSetUpscale(globalDefaults.upscaleMultiplier) }
                        )

                        LiveSelectionRow(
                            title = stringResource(R.string.settings_aspect_ratio).replace(":", ""),
                            options = listOf(
                                LiveSelectionOption(1, stringResource(R.string.emulation_aspect_auto)),
                                LiveSelectionOption(2, "4:3"),
                                LiveSelectionOption(3, "16:9"),
                                LiveSelectionOption(4, stringResource(R.string.settings_aspect_ratio_107)),
                                LiveSelectionOption(
                                    value = 0,
                                    icon = Icons.Rounded.Fullscreen,
                                    contentDescription = stringResource(R.string.emulation_aspect_stretch)
                                )
                            ),
                            currentValue = uiState.aspectRatio,
                            onValueChange = onSetAspectRatio,
                            allowWrap = false,
                            horizontalScrolling = true,
                            helpText = stringResource(R.string.settings_help_aspect_ratio),
                            onResetToDefault = { onSetAspectRatio(globalDefaults.aspectRatio) }
                        )

                        CoreOptionRows(
                            options = PpssppCoreOptions.gameMenuGraphicsOptions(
                                RendererDefaults.normalizeAndroidRenderer(uiState.renderer)
                            ),
                            version = coreOptionsVersion,
                            perGameOverrides = uiState.perGameCoreOptions,
                            onValueChange = onCoreOptionChange
                        )

                                    }

                                    else -> Unit
                                }
                            }
                    }

                    EmulationMenuTab.Achievements -> {
                        InGameAchievementsTab()
                    }

                }
    }

    // The catalog can hold hundreds of drivers: composing them all in the scrolling Column made
    // the menu hitch every time the tab opened. The tab is a lazy list instead.
    val driversListState = rememberLazyListState()
    val driversLazyContent: LazyListScope.() -> Unit = {
        item(key = "menu:header", contentType = "menu-header") { menuHeader() }
        gameMenuSectionsForTab(GameMenuTabId.DRIVERS, uiState.gameMenuSectionOrder)
            .filterNot(uiState.hiddenGameMenuSections::contains)
            .forEach { section ->
                when (section) {
                    GameMenuSectionId.DRIVERS_LIBRARY -> {
                        item(key = "drivers:title", contentType = "drivers-title") {
                            SidebarSectionTitle(
                                text = stringResource(R.string.settings_gpu_driver_manager_title).uppercase(),
                                color = sectionTitleColor,
                                topPadding = sectionLabelTopPadding,
                                horizontalInset = sectionLabelInset
                            )
                        }
                        emulationDriversItems(
                            state = driverBrowserState.value,
                            onScopeChange = onSetDriverScope,
                            onSelect = onSelectDriver,
                            onUseGlobal = onUseGlobalDriver,
                            onDownload = onDownloadDriver,
                            onImportClick = importDriverClick,
                            onRefreshCatalog = onRefreshDriverCatalog
                        )
                    }

                    else -> Unit
                }
            }
    }

    GameMenuLayoutHost(
        style = uiState.gameMenuLayoutStyle,
        modifier = modifier,
        menuTabs = menuTabs,
        selectedMenuTab = selectedMenuTab,
        selectedTabScrollState = selectedTabScrollState,
        railFocusRequesters = railFocusRequesters,
        contentBottomPadding = drawerBottomPadding + animatedBottomInset,
        rightInset = animatedRightInset,
        sectionSpacing = sectionSpacing,
        onSelectTab = { selectedMenuTabName = it.name },
        onClose = onClose,
        lazyContent = if (selectedMenuTab == EmulationMenuTab.Drivers) driversLazyContent else null,
        lazyListState = driversListState,
        content = menuContent
    )
}

@Composable
private fun GameMenuLayoutHost(
    style: GameMenuLayoutStyle,
    modifier: Modifier,
    menuTabs: List<EmulationMenuTab>,
    selectedMenuTab: EmulationMenuTab,
    selectedTabScrollState: ScrollState,
    railFocusRequesters: Map<EmulationMenuTab, FocusRequester>,
    contentBottomPadding: Dp,
    rightInset: Dp,
    sectionSpacing: Dp,
    onSelectTab: (EmulationMenuTab) -> Unit,
    onClose: () -> Unit,
    lazyContent: (LazyListScope.() -> Unit)? = null,
    lazyListState: LazyListState? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    // Tablets get a wider top and bottom margin: with 16dp the panel lined up with the game's
    // letterbox bars and looked like it ran into the screen edge.
    val menuVerticalMargin = if (LocalConfiguration.current.screenHeightDp >= 600) 28.dp else 16.dp
    val safeModifier = modifier
        .padding(WindowInsets.displayCutout.asPaddingValues())
        .padding(steadyBarsPadding(WindowInsets.statusBars))

    when (style) {
        GameMenuLayoutStyle.SIDEBAR -> {
            Row(
                modifier = safeModifier.padding(end = 16.dp + rightInset, top = menuVerticalMargin, bottom = menuVerticalMargin),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.Top
            ) {
                GameMenuContentSurface(
                    modifier = Modifier
                        .fillMaxHeight()
                        .widthIn(min = 300.dp, max = 420.dp),
                    shape = neonShape(28.dp),
                    scrollState = selectedTabScrollState,
                    bottomPadding = contentBottomPadding,
                    sectionSpacing = sectionSpacing,
                    lazyContent = lazyContent,
                    lazyListState = lazyListState,
                    content = content
                )
                Spacer(modifier = Modifier.width(12.dp))
                // From a sofa an icon alone does not tell what a tab holds.
                val named = LocalTvUiEnvironment.current.enabled
                GameMenuVerticalNavigation(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(if (named) TV_RAIL_WIDTH else 74.dp),
                    menuTabs = menuTabs,
                    selectedMenuTab = selectedMenuTab,
                    railFocusRequesters = railFocusRequesters,
                    showLabels = named,
                    inPanel = false,
                    onSelectTab = onSelectTab,
                    onClose = onClose
                )
            }
        }

        GameMenuLayoutStyle.DASHBOARD -> {
            Box(
                modifier = safeModifier
                    .fillMaxSize()
                    .padding(end = rightInset, top = menuVerticalMargin, bottom = menuVerticalMargin),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .fillMaxHeight()
                        .themePattern(neonShape(24.dp)),
                    shape = neonShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    shadowElevation = 12.dp
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        GameMenuVerticalNavigation(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(196.dp),
                            menuTabs = menuTabs,
                            selectedMenuTab = selectedMenuTab,
                            railFocusRequesters = railFocusRequesters,
                            showLabels = true,
                            onSelectTab = onSelectTab,
                            onClose = onClose
                        )
                        GameMenuContentColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            scrollState = selectedTabScrollState,
                            bottomPadding = 18.dp,
                            sectionSpacing = sectionSpacing,
                            lazyContent = lazyContent,
                            lazyListState = lazyListState,
                            content = content
                        )
                    }
                }
            }
        }

        GameMenuLayoutStyle.COMMAND_CENTER -> {
            Box(
                modifier = safeModifier
                    .fillMaxSize()
                    .padding(end = rightInset, top = menuVerticalMargin, bottom = menuVerticalMargin),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.96f)
                        .fillMaxHeight()
                        .themePattern(neonShapeCorners(topStart = 30.dp, topEnd = 30.dp, bottomStart = 18.dp, bottomEnd = 18.dp)),
                    shape = neonShapeCorners(topStart = 30.dp, topEnd = 30.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)),
                    shadowElevation = 14.dp
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        GameMenuHorizontalNavigation(
                            menuTabs = menuTabs,
                            selectedMenuTab = selectedMenuTab,
                            railFocusRequesters = railFocusRequesters,
                            iconOnly = false,
                            onSelectTab = onSelectTab,
                            onClose = onClose
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        GameMenuContentColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            scrollState = selectedTabScrollState,
                            bottomPadding = 18.dp,
                            sectionSpacing = sectionSpacing,
                            lazyContent = lazyContent,
                            lazyListState = lazyListState,
                            content = content
                        )
                    }
                }
            }
        }

        GameMenuLayoutStyle.COMPACT -> {
            Box(
                modifier = safeModifier
                    .fillMaxSize()
                    .padding(end = 12.dp + rightInset, top = menuVerticalMargin, bottom = menuVerticalMargin),
                contentAlignment = Alignment.CenterEnd
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxHeight()
                        .widthIn(min = 300.dp, max = 352.dp)
                        .themePattern(neonShape(18.dp)),
                    shape = neonShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                    shadowElevation = 10.dp
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        GameMenuHorizontalNavigation(
                            menuTabs = menuTabs,
                            selectedMenuTab = selectedMenuTab,
                            railFocusRequesters = railFocusRequesters,
                            iconOnly = true,
                            pinClose = true,
                            onSelectTab = onSelectTab,
                            onClose = onClose
                        )
                        GameMenuContentColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            scrollState = selectedTabScrollState,
                            bottomPadding = contentBottomPadding,
                            sectionSpacing = 10.dp,
                            horizontalPadding = 12.dp,
                            verticalPadding = 12.dp,
                            lazyContent = lazyContent,
                            lazyListState = lazyListState,
                            content = content
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GameMenuContentSurface(
    modifier: Modifier,
    shape: Shape,
    scrollState: ScrollState,
    bottomPadding: Dp,
    sectionSpacing: Dp,
    lazyContent: (LazyListScope.() -> Unit)? = null,
    lazyListState: LazyListState? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.themePattern(shape),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
    ) {
        GameMenuContentColumn(
            scrollState = scrollState,
            bottomPadding = bottomPadding,
            sectionSpacing = sectionSpacing,
            lazyContent = lazyContent,
            lazyListState = lazyListState,
            content = content
        )
    }
}

@Composable
private fun GameMenuContentColumn(
    modifier: Modifier = Modifier,
    scrollState: ScrollState,
    bottomPadding: Dp,
    sectionSpacing: Dp,
    horizontalPadding: Dp = 18.dp,
    verticalPadding: Dp = 18.dp,
    lazyContent: (LazyListScope.() -> Unit)? = null,
    lazyListState: LazyListState? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tv = LocalTvUiEnvironment.current.enabled
    val scrolling = if (tv) TvBringIntoView else LocalBringIntoViewSpec.current
    CompositionLocalProvider(LocalBringIntoViewSpec provides scrolling) {
        if (lazyContent != null && lazyListState != null) {
            LazyColumn(
                modifier = modifier.fillMaxSize().tvPane(lazyListState),
                state = lazyListState,
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = verticalPadding,
                    bottom = verticalPadding + bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(sectionSpacing),
                content = lazyContent
            )
        } else Column(
            modifier = modifier
                .fillMaxSize()
                .tvPane(scrollState)
                .verticalScroll(scrollState)
                .padding(horizontal = horizontalPadding, vertical = verticalPadding)
                .padding(bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(sectionSpacing),
        content = content
    ) }
}

@Composable
private fun GameMenuVerticalNavigation(
    modifier: Modifier,
    menuTabs: List<EmulationMenuTab>,
    selectedMenuTab: EmulationMenuTab,
    railFocusRequesters: Map<EmulationMenuTab, FocusRequester>,
    showLabels: Boolean,
    inPanel: Boolean = showLabels,
    onSelectTab: (EmulationMenuTab) -> Unit,
    onClose: () -> Unit
) {
    val railShape = if (inPanel) neonShapeCorners(topStart = 24.dp, bottomStart = 24.dp) else neonShape(24.dp)
    Surface(
        // Inside the dashboard panel (with labels) the panel's own pattern already covers the rail.
        modifier = if (inPanel) modifier else modifier.themePattern(railShape),
        shape = railShape,
        color = if (inPanel) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f))
    ) {
        val railScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .tvFocusGroup(side = true)
                .verticalScroll(railScrollState)
                .padding(vertical = 16.dp, horizontal = if (showLabels) 12.dp else 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (LocalTvUiEnvironment.current.enabled) 5.dp else 10.dp)
        ) {
            menuTabs.forEach { tab ->
                if (showLabels) {
                    GameMenuNavigationTile(
                        modifier = Modifier.focusRequester(railFocusRequesters.getValue(tab)).tvChosen(selectedMenuTab == tab),
                        tab = tab,
                        selected = selectedMenuTab == tab,
                        iconOnly = false,
                        onClick = { onSelectTab(tab) }
                    )
                } else {
                    EmulationMenuRailButton(
                        modifier = Modifier.focusRequester(railFocusRequesters.getValue(tab)).tvChosen(selectedMenuTab == tab),
                        icon = gameMenuTabIcon(tab),
                        contentDescription = gameMenuTabLabel(tab),
                        selected = selectedMenuTab == tab,
                        onClick = { onSelectTab(tab) }
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            if (showLabels) {
                GameMenuNavigationTile(
                    icon = Icons.AutoMirrored.Rounded.ExitToApp,
                    label = stringResource(R.string.emulation_close_menu),
                    selected = false,
                    destructive = true,
                    iconOnly = false,
                    onClick = onClose
                )
            } else {
                EmulationMenuRailButton(
                    icon = Icons.AutoMirrored.Rounded.ExitToApp,
                    contentDescription = stringResource(R.string.emulation_close_menu),
                    selected = false,
                    onClick = onClose,
                    isDestructive = true
                )
            }
        }
    }
}

@Composable
private fun GameMenuHorizontalNavigation(
    menuTabs: List<EmulationMenuTab>,
    selectedMenuTab: EmulationMenuTab,
    railFocusRequesters: Map<EmulationMenuTab, FocusRequester>,
    iconOnly: Boolean,
    pinClose: Boolean = false,
    onSelectTab: (EmulationMenuTab) -> Unit,
    onClose: () -> Unit
) {
    if (pinClose) {
        val tv = LocalTvUiEnvironment.current.enabled
        Row(
            modifier = Modifier.fillMaxWidth().tvFocusGroup(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FadingLazyRow(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(menuTabs, key = { it.name }) { tab ->
                    GameMenuNavigationTile(
                        modifier = Modifier.focusRequester(railFocusRequesters.getValue(tab)).tvChosen(selectedMenuTab == tab),
                        tab = tab,
                        selected = selectedMenuTab == tab,
                        // From a sofa an icon alone does not tell which tab is open.
                        iconOnly = iconOnly && !(tv && selectedMenuTab == tab),
                        fillWidth = false,
                        onClick = { onSelectTab(tab) }
                    )
                }
            }
            GameMenuNavigationTile(
                modifier = Modifier.padding(end = 12.dp),
                icon = Icons.AutoMirrored.Rounded.ExitToApp,
                label = stringResource(R.string.emulation_close_menu),
                selected = false,
                destructive = true,
                iconOnly = iconOnly,
                fillWidth = false,
                onClick = onClose
            )
        }
        return
    }

    FadingLazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusGroup(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(menuTabs, key = { it.name }) { tab ->
            GameMenuNavigationTile(
                modifier = Modifier.focusRequester(railFocusRequesters.getValue(tab)).tvChosen(selectedMenuTab == tab),
                tab = tab,
                selected = selectedMenuTab == tab,
                iconOnly = iconOnly,
                fillWidth = false,
                onClick = { onSelectTab(tab) }
            )
        }
        item(key = "close") {
            GameMenuNavigationTile(
                icon = Icons.AutoMirrored.Rounded.ExitToApp,
                label = stringResource(R.string.emulation_close_menu),
                selected = false,
                destructive = true,
                iconOnly = iconOnly,
                fillWidth = false,
                onClick = onClose
            )
        }
    }
}

@Composable
private fun GameMenuNavigationTile(
    modifier: Modifier = Modifier,
    tab: EmulationMenuTab? = null,
    icon: ImageVector? = null,
    label: String? = null,
    selected: Boolean,
    destructive: Boolean = false,
    iconOnly: Boolean,
    fillWidth: Boolean = !iconOnly,
    onClick: () -> Unit
) {
    val resolvedIcon = icon ?: tab?.let(::gameMenuTabIcon) ?: Icons.Rounded.Menu
    val resolvedLabel = label ?: tab?.let { gameMenuTabLabel(it) }.orEmpty()
    val shape = neonShape(if (iconOnly) 14.dp else 16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .focusFrame(shape)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        shape = shape,
        color = when {
            destructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
            selected -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.26f)
        },
        border = BorderStroke(
            1.dp,
            when {
                destructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.24f)
                selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (iconOnly) 13.dp else 14.dp,
                vertical = when {
                    iconOnly -> 12.dp
                    // All the tabs fit the height of a TV, in the languages with tall letters too.
                    LocalTvUiEnvironment.current.enabled -> 9.dp
                    else -> 13.dp
                }
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = resolvedIcon,
                contentDescription = resolvedLabel,
                tint = when {
                    destructive -> MaterialTheme.colorScheme.error
                    selected -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(21.dp)
            )
            if (!iconOnly) {
                Text(
                    text = resolvedLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = when {
                        destructive -> MaterialTheme.colorScheme.error
                        selected -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun gameMenuTabIcon(tab: EmulationMenuTab): ImageVector = when (tab) {
    EmulationMenuTab.Session -> Icons.Rounded.Menu
    EmulationMenuTab.Controls -> Icons.Rounded.Gamepad
    EmulationMenuTab.Emulation -> Icons.Rounded.SettingsSuggest
    EmulationMenuTab.Cheats -> Icons.Rounded.Star
    EmulationMenuTab.Shaders -> Icons.Rounded.Gradient
    EmulationMenuTab.Drivers -> Icons.Rounded.Memory
    EmulationMenuTab.Graphics -> Icons.Rounded.Fullscreen
    EmulationMenuTab.Achievements -> Icons.Rounded.EmojiEvents
}

@Composable
private fun gameMenuTabLabel(tab: EmulationMenuTab): String = when (tab) {
    EmulationMenuTab.Session -> stringResource(R.string.emulation_session_tab)
    EmulationMenuTab.Controls -> stringResource(R.string.settings_controls_tab)
    EmulationMenuTab.Emulation -> stringResource(R.string.settings_emulation_tab)
    EmulationMenuTab.Cheats -> stringResource(R.string.emulation_cheats_title)
    EmulationMenuTab.Shaders -> stringResource(R.string.emulation_shaders_tab)
    EmulationMenuTab.Drivers -> stringResource(R.string.emulation_drivers_tab)
    EmulationMenuTab.Graphics -> stringResource(R.string.settings_graphics_tab)
    EmulationMenuTab.Achievements -> stringResource(R.string.achievements_title)
}

@Composable
private fun EmulationMenuRailButton(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
    isDestructive: Boolean = false
) {
    val shape = neonShape(18.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val iconScale by animateFloatAsState(
        targetValue = if (selected && !isDestructive) 1.08f else 1f,
        animationSpec = tween(durationMillis = 220),
        label = "emulation_menu_rail_icon_scale"
    )
    val border = BorderStroke(
        1.dp,
        when {
            isDestructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.22f)
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f)
        }
    )
    Surface(
        modifier = modifier
            .focusFrame(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    UiSoundManager.onUiInteraction()
                    onClick()
                }
            ),
        shape = shape,
        color = when {
            isDestructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
            selected -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
        },
        border = border
    ) {
        Box(
            modifier = Modifier
                .size(52.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = when {
                    isDestructive -> MaterialTheme.colorScheme.error
                    selected -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer(
                        scaleX = iconScale,
                        scaleY = iconScale
                    )
            )
        }
    }
}

@Composable
private fun EmulationGamepadBindingRow(
    title: String,
    value: String,
    autoLabel: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.Gamepad,
    valueColor: Color? = null,
    onBindClick: () -> Unit,
    onClearClick: (() -> Unit)?
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = neonShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
        onClick = onBindClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(neonShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = valueColor ?: MaterialTheme.colorScheme.primary
                    )
                    autoLabel?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            onClearClick?.let {
                TextButton(onClick = it) {
                    Text(stringResource(R.string.settings_gamepad_mapping_clear))
                }
            }
        }
    }
}

@Composable
private fun gamepadPlayerLabel(padIndex: Int): String {
    return stringResource(
        if (padIndex == 0) R.string.settings_gamepad_player_1 else R.string.settings_gamepad_player_2
    )
}

@Composable
private fun ConnectedInputBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean
) {
    val accent = Color(0xFF50D9A0)
    Box(
        modifier = Modifier
            .clip(neonShape(12.dp))
            .background(accent.copy(alpha = if (active) 0.20f else 0.10f))
            .padding(horizontal = 9.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) accent else accent.copy(alpha = 0.45f),
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun SettingsToggle(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
    helpText: String? = null,
    onResetToDefault: (() -> Unit)? = null
) {
    val aside = remember { HelpAside() }
    val interactionSource = remember { MutableInteractionSource() }
    val context = LocalContext.current
    val resetToast = stringResource(R.string.settings_reset_to_default_toast)
    val shape = neonShape(16.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .helpAside(aside, helpText != null)
            .focusFrame(shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = { onCheckedChange(!checked) },
                onLongClick = if (enabled) onResetToDefault?.let {
                    {
                        it()
                        Toast.makeText(context, resetToast, Toast.LENGTH_SHORT).show()
                    }
                } else null
            ),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TitleWithHelp(
                    text = title,
                    helpText = helpText,
                    focusRequester = aside.button,
                    returnFocusRequester = aside.row,
                    onResetToDefault = onResetToDefault.takeIf { enabled },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.weight(1f),
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = UNAVAILABLE_CONTENT_ALPHA)
                    }
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                modifier = Modifier.scale(0.85f),
                colors = androidx.compose.material3.SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.primary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                )
            )
        }
    }
}

@Composable
private fun SidebarSectionTitle(
    text: String,
    color: Color,
    topPadding: Dp,
    horizontalInset: Dp
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp
        ),
        color = color,
        modifier = Modifier.padding(top = topPadding, start = horizontalInset, end = horizontalInset)
    )
}

@Composable
private fun LiveSelectionRow(
    title: String,
    options: List<LiveSelectionOption>,
    currentValue: Int,
    onValueChange: (Int) -> Unit,
    allowWrap: Boolean = true,
    horizontalScrolling: Boolean = false,
    helpText: String? = null,
    onResetToDefault: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val context = LocalContext.current
    val resetToast = stringResource(R.string.settings_reset_to_default_toast)
    NameAndChoices(10.dp) {
        Row(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .nameFocus(helpText)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {},
                    onLongClick = onResetToDefault?.let {
                        {
                            it()
                            Toast.makeText(context, resetToast, Toast.LENGTH_SHORT).show()
                        }
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TitleWithHelp(
                text = title,
                helpText = helpText,
                onResetToDefault = onResetToDefault,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }
        if (allowWrap) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { option ->
                    LiveSelectionChip(
                        option = option,
                        selected = option.value == currentValue,
                        onClick = { onValueChange(option.value) }
                    )
                }
            }
        } else if (horizontalScrolling) {
            FadingLazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalViewportBleed(18.dp),
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(options, key = { it.value }) { option ->
                    LiveSelectionChip(
                        option = option,
                        selected = option.value == currentValue,
                        onClick = { onValueChange(option.value) }
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { option ->
                    val selected = option.value == currentValue
                    Surface(
                        modifier = Modifier.weight(1f).tvChosen(selected),
                        onClick = { onValueChange(option.value) },
                        shape = neonShape(12.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (option.icon != null) {
                                Icon(
                                    imageVector = option.icon,
                                    contentDescription = option.contentDescription,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text(
                                    text = option.label.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InGameAchievementsTab() {
    val context = LocalContext.current
    val repository = remember(context) { RetroAchievementsRepository.get(context) }
    var state by remember { mutableStateOf(repository.state()) }
    var items by remember { mutableStateOf(repository.achievements()) }

    LaunchedEffect(Unit) {
        repository.ensureInitialized()
        while (true) {
            val newState = withContext(Dispatchers.IO) { repository.state() }
            val newItems = withContext(Dispatchers.IO) { repository.achievements() }
            state = newState
            items = newItems
            delay(1_000L)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when {
            !state.available -> RaNoticeCard(stringResource(R.string.achievements_unavailable))

            !state.enabled -> RaNoticeCard(stringResource(R.string.achievements_disabled))

            !state.loggedIn -> RaNoticeCard(stringResource(R.string.achievements_not_signed_in))

            state.loading -> Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    text = stringResource(R.string.achievements_loading),
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            state.unsupportedImage -> RaNoticeCard(stringResource(R.string.achievements_unsupported_image))

            state.imageReadError -> RaNoticeCard(stringResource(R.string.achievements_game_unavailable), isError = true)

            state.lastError != null -> RaNoticeCard(
                stringResource(R.string.achievements_error, state.lastError.orEmpty()), isError = true
            )

            !state.gameLoaded && state.game == null -> RaNoticeCard(stringResource(R.string.achievements_no_game))

            else -> {
                val game = state.game
                val summary = state.summary
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = neonShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = game?.title.orEmpty(),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (state.richPresence.isNotBlank()) {
                            Text(
                                text = state.richPresence,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RaMetricCard(
                                modifier = Modifier.weight(1f),
                                value = "${summary.unlocked}/${summary.total}",
                                label = stringResource(R.string.achievements_title)
                            )
                            RaMetricCard(
                                modifier = Modifier.weight(1f),
                                value = "${summary.pointsUnlocked}/${summary.points}",
                                label = stringResource(R.string.achievements_points_label)
                            )
                        }
                        if (summary.total > 0) {
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { summary.progressFraction },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (summary.completed) {
                            Text(
                                text = stringResource(R.string.achievements_mastered),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                state.lastError?.let { error ->
                    RaNoticeCard(stringResource(R.string.achievements_error, error), isError = true)
                }
                val visibleItems = items.filterNot { it.isWarning }
                if (visibleItems.isEmpty()) {
                    RaNoticeCard(stringResource(R.string.achievements_none))
                } else {
                    visibleItems
                        .sortedWith(compareByDescending<AchievementItem> { it.unlocked }.thenBy { it.id })
                        .forEach { item -> RaAchievementCard(item) }
                }
            }
        }
    }
}

@Composable
private fun RaBadge(text: String, containerColor: Color, contentColor: Color) {
    Surface(shape = neonShape(8.dp), color = containerColor) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = contentColor
        )
    }
}

@Composable
private fun RaNoticeCard(text: String, isError: Boolean = false) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = neonShape(18.dp),
        color = if (isError) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
        }
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) MaterialTheme.colorScheme.onErrorContainer
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RaMetricCard(modifier: Modifier = Modifier, value: String, label: String) {
    Surface(
        modifier = modifier,
        shape = neonShape(15.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RaAchievementCard(item: AchievementItem) {
    val borderColor = if (item.unlocked) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = neonShape(17.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val badge = if (item.unlocked) {
                item.badgeUrl.takeIf { it.isNotBlank() } ?: item.badgeLockedUrl
            } else {
                item.badgeLockedUrl.takeIf { it.isNotBlank() } ?: item.badgeUrl
            }
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(neonShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center
            ) {
                if (badge.isNotBlank()) {
                    AsyncImage(
                        model = badge,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(neonShape(12.dp))
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = if (item.unlocked) 1f else 0.4f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (item.unlocked) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.description.isNotBlank()) {
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!item.unlocked && item.progressText.isNotBlank()) {
                    Text(
                        text = item.progressText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RaBadge(
                        text = stringResource(R.string.achievements_points_badge, item.points),
                        containerColor = if (item.unlocked) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        },
                        contentColor = if (item.unlocked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        }
                    )
                    RaBadge(
                        text = stringResource(
                            if (item.unlocked) R.string.achievements_unlocked_header
                            else R.string.achievements_locked_header
                        ),
                        containerColor = if (item.unlocked) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        },
                        contentColor = if (item.unlocked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        }
                    )
                }
            }
        }
    }
}

@Suppress("UNUSED_EXPRESSION")
@Composable
private fun CoreOptionRows(
    options: List<PpssppCoreOptions.Option>,
    version: Int,
    perGameOverrides: Map<String, String>,
    onValueChange: (String, String) -> Unit
) {
    // Global values live in the core, so a change of one is only seen through the version.
    version
    com.sbro.emucorea.ui.settings.CoreNetworkSettingsNote(options)
    val networkMacValues = remember(perGameOverrides, version) {
        com.sbro.emucorea.core.CoreOptionStore.networkMacValues(perGameOverrides)
    }
    options.forEach { option ->
        key(option.key) {
            CoreOptionRow(
                option = option,
                current = networkMacValues[option.key]
                    ?: perGameOverrides[option.key]
                    ?: NativeApp.getCoreOption(option.key)
                    ?: option.defaultValue,
                onValueChange = onValueChange
            )
        }
    }
}

@Composable
private fun CoreOptionRow(
    option: PpssppCoreOptions.Option,
    current: String,
    onValueChange: (String, String) -> Unit
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val localized = remember(option, locale) { PpssppCoreOptionLocalization.resolve(context, option) }
    val help = ppssppCoreOptionHelpRes(option.key)?.let { stringResource(it) }
    if (option.isBooleanToggle) {
        SettingsToggle(
            title = localized.label,
            checked = option.isEnabled(current),
            onCheckedChange = { enabled -> onValueChange(option.key, option.valueForEnabled(enabled)) },
            helpText = help,
            onResetToDefault = { onValueChange(option.key, option.defaultValue) }
        )
    } else {
        val choices = remember(localized) {
            localized.choices.mapIndexed { index, choice -> LiveSelectionOption(index, choice.label) }
        }
        // Equal-width chips clip long labels; fall back to a horizontally
        // scrollable row whenever the labels cannot fit their share of the row.
        val labelsOverflow = localized.choices.any { it.label.length > 30 / option.choices.size }
        LiveSelectionRow(
            title = localized.label,
            options = choices,
            currentValue = option.choices.indexOfFirst { it.value == current }.coerceAtLeast(0),
            onValueChange = { index ->
                option.choices.getOrNull(index)?.let { onValueChange(option.key, it.value) }
            },
            allowWrap = false,
            horizontalScrolling = option.choices.size > 4 || labelsOverflow,
            helpText = help,
            onResetToDefault = { onValueChange(option.key, option.defaultValue) }
        )
    }
}

@Composable
private fun LiveSelectionChip(
    option: LiveSelectionOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = option.icon
    val label = option.label?.takeIf { it.isNotEmpty() }
    FilterChip(
        shape = neonChipShape(),
        modifier = modifier,
        selected = selected,
        onClick = onClick,
        colors = premiumFilterChipColors(),
        // Icon-only options (for example "Stretch to full screen") must not
        // render an empty label slot: Material reserves its padding and the
        // chip ends up as a big half-empty button.
        leadingIcon = if (label != null && icon != null) {
            {
                Icon(
                    imageVector = icon,
                    contentDescription = option.contentDescription,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            null
        },
        label = when {
            label != null -> {
                {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip
                    )
                }
            }
            icon != null -> {
                {
                    Icon(
                        imageVector = icon,
                        contentDescription = option.contentDescription,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            else -> {
                { Text(text = "", style = MaterialTheme.typography.labelSmall) }
            }
        }
    )
}

@Composable
private fun TransportStatusOverlay(mode: EmulationTransportMode) {
    if (mode == EmulationTransportMode.None) return
    val fastForward = mode == EmulationTransportMode.FastForward
    Surface(
        shape = neonShape(8.dp),
        color = Color(0xDD10131A),
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (fastForward) ">>" else "<<",
                color = Color.White,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.sp
                )
            )
            Text(
                text = stringResource(
                    if (fastForward) {
                        R.string.emulation_transport_fast_forward
                    } else {
                        R.string.emulation_transport_rewind
                    }
                ),
                color = Color.White.copy(alpha = 0.9f),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.sp
                )
            )
        }
    }
}

@Composable
private fun SimpleFpsCounter(
    fps: String,
    speedLevel: EmulationSpeedLevel,
    fontScale: Float
) {
    val safeScale = fontScale.coerceIn(0.75f, 2f)
    Box(
        modifier = Modifier
            .clip(neonShape(999.dp))
            .background(Color.Black.copy(alpha = 0.42f))
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.08f),
                shape = neonShape(999.dp)
            )
            .padding(horizontal = 10.dp * safeScale, vertical = 5.dp * safeScale)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.emulation_hud_fps_label),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp * safeScale,
                    lineHeight = 14.sp * safeScale,
                    letterSpacing = 0.2.sp
                ),
                color = Color.White.copy(alpha = 0.72f)
            )
            Text(
                text = fps,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp * safeScale,
                    lineHeight = 18.sp * safeScale
                ),
                color = when (speedLevel) {
                    EmulationSpeedLevel.Low -> Color(0xFFFF5A5A)
                    EmulationSpeedLevel.Reduced -> Color(0xFFFFB85C)
                    else -> Color(0xFF50D9A0)
                }
            )
        }
    }
}

@Composable
private fun SystemPerformanceHud(
    speedLevel: EmulationSpeedLevel,
    text: String,
    fixedHeaderLine: String,
    isRightCorner: Boolean = false,
    fontScale: Float,
    metricsMask: Int
) {
    val safeScale = fontScale.coerceIn(0.75f, 2f)
    val lines = remember(text, metricsMask, fixedHeaderLine) {
        buildPerformanceOverlayLayout(text, metricsMask, fixedHeaderLine)
    }
    val mainLines = lines.mainLines
    val bottomLines = lines.bottomLines
    val textAlign = if (isRightCorner) TextAlign.End else TextAlign.Start
    Column(
        modifier = Modifier
            .widthIn(min = 190.dp, max = 330.dp * safeScale.coerceAtMost(1.75f))
            .padding(horizontal = 6.dp * safeScale, vertical = 4.dp * safeScale),
        verticalArrangement = Arrangement.spacedBy(1.dp * safeScale)
    ) {
        mainLines.forEach { line ->
            Text(
                text = remember(line, speedLevel) { buildPerformanceAnnotatedText(line, speedLevel) },
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp * safeScale,
                    lineHeight = 13.sp * safeScale,
                    letterSpacing = 0.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 1f),
                        offset = Offset(0f, 0f),
                        blurRadius = 6f * safeScale
                    )
                ),
                color = Color.White.copy(alpha = 0.97f),
                textAlign = textAlign,
                softWrap = true
            )
        }
        if (bottomLines.isNotEmpty()) {
            if (mainLines.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp * safeScale))
            }
            bottomLines.forEach { line ->
                Text(
                    text = remember(line, speedLevel) { buildPerformanceAnnotatedText(line, speedLevel) },
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        fontSize = 8.5.sp * safeScale,
                        lineHeight = 11.sp * safeScale,
                        letterSpacing = 0.sp,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 1f),
                            offset = Offset(0f, 0f),
                            blurRadius = 5f * safeScale
                        )
                    ),
                    color = Color.White.copy(alpha = 0.97f),
                    textAlign = textAlign,
                    softWrap = true
                )
            }
        }
    }
}

internal fun buildPerformanceAnnotatedText(text: String, speedLevel: EmulationSpeedLevel): AnnotatedString {
    val speedColor = when (speedLevel) {
        EmulationSpeedLevel.Low -> Color(0xFFFF5A5A)
        EmulationSpeedLevel.Reduced -> Color(0xFFFFC04D)
        EmulationSpeedLevel.Full -> Color(0xFF7CFF7C)
        EmulationSpeedLevel.Fast -> Color(0xFF9BE870)
        EmulationSpeedLevel.Turbo -> Color(0xFF59D2FF)
    }
    return buildAnnotatedString {
        append(text)
        addRepeatedStyle(
            text,
            listOf(
                "EmuCoreA", "FPS:", "VPS:", "Speed:", "Target:",
                "Frame:", "Res:", "CPU:", "GPU:",
                "Audio:", "GPU Core:", "JIT:", "CD-ROM:", "VRAM:", "Driver:"
            ),
            SpanStyle(color = Color(0xFF9DD7FF))
        )
        addRepeatedStyle(
            text,
            listOf("Vulkan", "OpenGL", "Software", "Null"),
            SpanStyle(color = Color(0xFF9DD7FF))
        )
        addLineValueStyle(text, "Speed:", speedColor)
        addLineValueStyle(text, "FPS:", Color(0xFFB9F7CF), stopAt = "|")
        addLineValueStyle(text, "VPS:", Color(0xFFB9F7CF), stopAt = "|")
        addLineValueStyle(text, "Target:", Color(0xFFB9F7CF), stopAt = "|")
    }
}

private fun AnnotatedString.Builder.addRepeatedStyle(
    text: String,
    tokens: List<String>,
    style: SpanStyle
) {
    tokens.forEach { token ->
        var start = text.indexOf(token)
        while (start >= 0) {
            addStyle(style, start, start + token.length)
            start = text.indexOf(token, startIndex = start + token.length)
        }
    }
}

private fun AnnotatedString.Builder.addLineValueStyle(
    text: String,
    label: String,
    color: Color,
    stopAt: String? = null
) {
    val labelStart = text.indexOf(label)
    if (labelStart < 0) return
    val valueStart = labelStart + label.length
    val lineEnd = text.indexOf('\n', startIndex = valueStart).let { if (it == -1) text.length else it }
    val valueEnd = stopAt
        ?.let { separator -> text.indexOf(separator, startIndex = valueStart).takeIf { it in 0..<lineEnd } }
        ?: lineEnd
    if (valueStart < valueEnd)
        addStyle(SpanStyle(color = color), valueStart, valueEnd)
}

@Composable
private fun LiveBitmaskChoiceRow(
    title: String,
    options: List<Pair<Int, String>>,
    selectedMask: Int,
    onToggle: (Int) -> Unit,
    helpText: String? = null,
    onResetToDefault: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val context = LocalContext.current
    val resetToast = stringResource(R.string.settings_reset_to_default_toast)
    NameAndChoices(10.dp) {
        Row(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .nameFocus(helpText)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {},
                    onLongClick = onResetToDefault?.let {
                        {
                            it()
                            Toast.makeText(context, resetToast, Toast.LENGTH_SHORT).show()
                        }
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TitleWithHelp(
                text = title,
                helpText = helpText,
                onResetToDefault = onResetToDefault,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }
        FadingLazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalViewportBleed(18.dp),
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(options) { (metric, label) ->
                FilterChip(
                    shape = neonChipShape(),
                    selected = PerformanceOverlayMetrics.isEnabled(selectedMask, metric),
                    onClick = { onToggle(metric) },
                    colors = premiumFilterChipColors(),
                    label = { Text(text = label) }
                )
            }
        }
    }
}

private fun Modifier.horizontalViewportBleed(inset: Dp): Modifier = layout { measurable, constraints ->
    val insetPx = inset.roundToPx()
    val expandedMaxWidth = if (constraints.hasBoundedWidth) {
        constraints.maxWidth + (insetPx * 2)
    } else {
        constraints.maxWidth
    }
    val placeable = measurable.measure(constraints.copy(maxWidth = expandedMaxWidth))
    layout(constraints.maxWidth, placeable.height) {
        placeable.placeRelative(-insetPx, 0)
    }
}

@Composable
private fun OverlaySubsectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 4.dp)
    )
}

@Composable
private fun LiveSliderRow(
    title: String,
    @androidx.annotation.StringRes valueLabelResId: Int? = null,
    valueLabelForValue: (Int) -> String,
    valueLabelForFloat: ((Float) -> String)? = null,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit,
    helpText: String? = null,
    onResetToDefault: (() -> Unit)? = null
) {
    var sliderValue by remember { mutableFloatStateOf(value) }
    val sliderFocus = remember { SliderFocus() }
    val interactionSource = remember { MutableInteractionSource() }
    val context = LocalContext.current
    val resetToast = stringResource(R.string.settings_reset_to_default_toast)

    LaunchedEffect(value) {
        sliderValue = value
    }

    val displayValue = sliderValue.roundToInt()
    // Long-pressing the row or the slider itself restores the default value, so the
    // reset gesture also works on the controls users actually drag.
    val resetModifier = if (enabled && onResetToDefault != null) {
        Modifier.nameFocus(helpText).combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {},
            onLongClick = {
                onResetToDefault.invoke()
                Toast.makeText(context, resetToast, Toast.LENGTH_SHORT).show()
            }
        )
    } else {
        Modifier
    }

    Column(Modifier.sliderGroup(sliderFocus), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(resetModifier),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TitleWithHelp(
                    text = title,
                    helpText = helpText,
                    onResetToDefault = onResetToDefault.takeIf { enabled },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = UNAVAILABLE_CONTENT_ALPHA)
                    },
                    modifier = Modifier.weight(1f).sliderHelp(sliderFocus, enabled)
                )
            }
            Text(
                text = valueLabelResId?.let { stringResource(it, displayValue) }
                    ?: valueLabelForFloat?.invoke(sliderValue)
                    ?: valueLabelForValue(displayValue),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = if (enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)
                }
            )
        }
        // The title above is the stop for a gamepad; here the focus belongs to the slider.
        Box(modifier = Modifier.focusProperties { canFocus = false }.then(resetModifier)) {
            SyncedSlider(
                value = sliderValue,
                onValueChange = { sliderValue = it },
                onValueChangeFinished = {
                    if (enabled) {
                        onValueChange(sliderValue)
                    }
                },
                valueRange = range,
                steps = steps,
                enabled = enabled,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                )
            )
        }
    }
}

/** Text and icons of a row that cannot be used now, such as gamepad options without a gamepad. */
private const val UNAVAILABLE_CONTENT_ALPHA = 0.48f

@Composable
private fun MenuButton(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    isDestructive: Boolean = false,
    gradientColors: List<Color>? = null,
    enabled: Boolean = true,
    /** Drawn faded. Not the same as disabled: buttons are also disabled for the moment of a save, and must not flicker. */
    unavailable: Boolean = false,
    showProgress: Boolean = false,
    containerColor: Color? = null,
    border: BorderStroke? = null
) {
    val shape = neonShape(16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .focusFrame(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = shape,
        color = when {
            gradientColors != null -> Color.Transparent
            containerColor != null -> containerColor
            isDestructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = if (gradientColors == null) border ?: BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)) else null
    ) {
        Row(
            modifier = Modifier
                .then(
                    if (gradientColors != null) {
                        Modifier.background(
                            Brush.horizontalGradient(gradientColors.map { it.copy(alpha = 0.22f) }),
                            neonShape(16.dp)
                        ).border(1.dp, gradientColors.first().copy(alpha = 0.3f), neonShape(16.dp))
                    } else Modifier
                )
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    unavailable -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = UNAVAILABLE_CONTENT_ALPHA)
                    gradientColors != null -> gradientColors.first()
                    isDestructive -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = when {
                        unavailable -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = UNAVAILABLE_CONTENT_ALPHA)
                        isDestructive -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
            }
            if (showProgress) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun SaveSlotPreview(
    slot: Int,
    previewPath: String?,
    lastModified: Long,
    isSaving: Boolean,
    gameTitle: String,
    modifier: Modifier = Modifier
) {
    val shape = neonShape(14.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f),
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                    )
                )
            )
    ) {
        if (previewPath != null) {
            key(previewPath, lastModified) {
                GameCoverArt(
                    coverPath = previewPath,
                    fallbackTitle = gameTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    showTitleWhileLoading = false,
                    shimmerWhileLoading = false,
                    decodeWidth = 720,
                    decodeHeight = 405
                )
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Save,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.26f),
                    modifier = Modifier.size(42.dp)
                )
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
            shape = neonShape(999.dp),
            color = Color.Black.copy(alpha = 0.58f)
        ) {
            Text(
                text = stringResource(R.string.detail_slot, slot),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                    )
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = if (lastModified > 0L) {
                    stringResource(
                        R.string.emulation_save_slot_saved_at,
                        formatSaveTimestamp(lastModified)
                    )
                } else {
                    stringResource(R.string.emulation_save_slot_empty)
                },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.94f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isSaving) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun SaveSlotThumbnail(
    previewPath: String?,
    lastModified: Long,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(neonShape(10.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)),
        contentAlignment = Alignment.Center
    ) {
        if (previewPath != null) {
            key(previewPath, lastModified) {
                GameCoverArt(
                    coverPath = previewPath,
                    fallbackTitle = contentDescription,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    showTitleWhileLoading = false,
                    shimmerWhileLoading = false,
                    decodeWidth = 240,
                    decodeHeight = 135
                )
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.Save,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(
                    alpha = if (lastModified > 0L) 0.8f else 0.35f
                ),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun QuickIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean,
    showProgress: Boolean,
    containerColor: Color,
    label: String
) {
    val shape = neonShape(18.dp)
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .focusFrame(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            if (showProgress) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                if (LocalTvUiEnvironment.current.enabled) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private const val FLOATING_QUICK_ACTION_SIZE_DP = 54

/** The tabs of the game menu with their names, on a TV. */
private val TV_RAIL_WIDTH = 196.dp

@Composable
private fun FloatingQuickActionsLayer(
    savePosition: Offset,
    loadPosition: Offset,
    saveEnabled: Boolean,
    loadEnabled: Boolean,
    saveInProgress: Boolean,
    loadInProgress: Boolean,
    onSavePositionChange: (Offset) -> Unit,
    onLoadPositionChange: (Offset) -> Unit,
    onSavePositionCommit: () -> Unit,
    onLoadPositionCommit: () -> Unit,
    onSave: () -> Unit,
    onLoad: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val sizePx = with(density) { FLOATING_QUICK_ACTION_SIZE_DP.dp.toPx() }

        FloatingQuickActionButton(
            icon = Icons.Rounded.Save,
            contentDescription = stringResource(R.string.emulation_quick_save_desc),
            position = savePosition,
            widthPx = widthPx,
            heightPx = heightPx,
            sizePx = sizePx,
            enabled = saveEnabled,
            showProgress = saveInProgress,
            onDrag = { dragAmount ->
                onSavePositionChange(
                    clampFloatingQuickActionPosition(
                        savePosition + Offset(dragAmount.x / widthPx, dragAmount.y / heightPx)
                    )
                )
            },
            onDragEnd = onSavePositionCommit,
            onClick = onSave
        )
        FloatingQuickActionButton(
            icon = Icons.Rounded.Restore,
            contentDescription = stringResource(R.string.emulation_quick_load_desc),
            position = loadPosition,
            widthPx = widthPx,
            heightPx = heightPx,
            sizePx = sizePx,
            enabled = loadEnabled,
            showProgress = loadInProgress,
            onDrag = { dragAmount ->
                onLoadPositionChange(
                    clampFloatingQuickActionPosition(
                        loadPosition + Offset(dragAmount.x / widthPx, dragAmount.y / heightPx)
                    )
                )
            },
            onDragEnd = onLoadPositionCommit,
            onClick = onLoad
        )
    }
}

@Composable
private fun FloatingQuickActionButton(
    icon: ImageVector,
    contentDescription: String,
    position: Offset,
    widthPx: Float,
    heightPx: Float,
    sizePx: Float,
    enabled: Boolean,
    showProgress: Boolean,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onClick: () -> Unit
) {
    val currentPosition by rememberUpdatedState(position)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnClick by rememberUpdatedState(onClick)
    val shape = neonShape(18.dp)
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier
            .absoluteOffset {
                IntOffset(
                    x = (currentPosition.x * widthPx - sizePx / 2f).roundToInt(),
                    y = (currentPosition.y * heightPx - sizePx / 2f).roundToInt()
                )
            }
            .size(FLOATING_QUICK_ACTION_SIZE_DP.dp)
            .focusFrame(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null
            ) {
                currentOnClick()
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { currentOnDragEnd() },
                    onDragCancel = { currentOnDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentOnDrag(dragAmount)
                    }
                )
            },
        shape = shape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        shadowElevation = 6.dp
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (showProgress) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

private fun clampFloatingQuickActionPosition(position: Offset): Offset {
    return Offset(
        position.x.coerceIn(
            AppPreferences.FLOATING_QUICK_ACTION_MIN,
            AppPreferences.FLOATING_QUICK_ACTION_MAX
        ),
        position.y.coerceIn(
            AppPreferences.FLOATING_QUICK_ACTION_MIN,
            AppPreferences.FLOATING_QUICK_ACTION_MAX
        )
    )
}

@Composable
private fun CompactIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean,
    showProgress: Boolean
) {
    val shape = neonShape(16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier
            .size(52.dp)
            .focusFrame(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = shape,
        color = if (enabled) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (showProgress) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    },
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
