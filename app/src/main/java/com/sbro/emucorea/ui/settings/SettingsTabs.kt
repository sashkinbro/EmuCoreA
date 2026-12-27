// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.settings

import android.app.Activity
import android.content.Context
import android.view.Display
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StayPrimaryPortrait
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sbro.emucorea.R
import com.sbro.emucorea.core.AndroidGyroscopeInput
import com.sbro.emucorea.core.AudioDefaults
import com.sbro.emucorea.core.DocumentPathResolver
import com.sbro.emucorea.core.EmulatorBridge
import com.sbro.emucorea.core.GamepadManager
import com.sbro.emucorea.core.NativeApp
import com.sbro.emucorea.core.PpssppCoreOptions
import com.sbro.emucorea.core.RendererDefaults
import com.sbro.emucorea.core.TARGET_FPS_CHOICES
import com.sbro.emucorea.core.TvInterfaceMode
import com.sbro.emucorea.core.TvUiPolicy
import com.sbro.emucorea.core.buildUpscaleOptions
import com.sbro.emucorea.core.upscaleKeyToMultiplier
import com.sbro.emucorea.core.upscaleMultiplierKey
import com.sbro.emucorea.data.AppPreferences
import com.sbro.emucorea.data.AppPreferences.Companion.FPS_OVERLAY_MODE_DETAILED
import com.sbro.emucorea.data.AppPreferences.Companion.FPS_OVERLAY_MODE_SIMPLE
import com.sbro.emucorea.data.CustomThemeConfig
import com.sbro.emucorea.data.OverlayLayoutSnapshot
import com.sbro.emucorea.data.SettingsSnapshot
import com.sbro.emucorea.data.UiSoundKind
import com.sbro.emucorea.data.theme.ThemePackageRepository
import com.sbro.emucorea.ui.common.FadingLazyRow
import com.sbro.emucorea.core.LocalTvUiEnvironment
import com.sbro.emucorea.ui.common.ProPromoCard
import com.sbro.emucorea.ui.common.ProPromoVariant
import com.sbro.emucorea.ui.common.gamepadActionLabel
import com.sbro.emucorea.ui.common.premiumFilterChipColors
import com.sbro.emucorea.ui.common.tvFocusGroup
import com.sbro.emucorea.ui.emulation.SecondaryDisplaySettingsRows
import com.sbro.emucorea.ui.store.StoreEntryButton
import com.sbro.emucorea.ui.theme.ScreenHorizontalPadding
import com.sbro.emucorea.ui.theme.ThemeMode
import com.sbro.emucorea.ui.theme.neon.neonChipShape
import com.sbro.emucorea.ui.theme.style.FilterChip
import kotlin.math.roundToInt

/**
 * What the rows of a lazy settings tab work with: the same names the tab code always used.
 *
 * State is read through getters, inside a row, so only the rows on screen that read a value
 * compose again when it changes. Callbacks are stable forwarders to the screen's latest ones
 * ([SettingsTabCallbacks]): handing a row a callback never makes it compose again.
 */
@Stable
internal class SettingsTabEnv(
    val viewModel: SettingsViewModel,
    val context: Context,
    val callbacks: SettingsTabCallbacks,
    private val state: State<SettingsUiState>,
    private val secondaryDisplayState: State<Display?>,
    private val gamepadDeviceAssignmentsState: State<Map<Int, String>>,
    private val ignoredGamepadDevicesState: State<Set<String>>,
    private val floatingQuickActionsEnabledState: State<Boolean>,
    private val orientationLockState: State<Int>,
    private val emulationAllowsBothOrientationsState: State<Boolean>,
    private val touchscreenLeftStickState: State<Boolean>,
    private val touchscreenLeftStickSensitivityState: State<Int>,
    private val selectedGamepadPadIndexState: MutableIntState,
    private val customGpuDriversSupportedState: State<Boolean>,
    override val absentRows: Set<String>
) : RowsAbsent {
    val uiState: SettingsUiState get() = state.value
    val secondaryDisplay: Display? get() = secondaryDisplayState.value
    val gamepadDeviceAssignments: Map<Int, String> get() = gamepadDeviceAssignmentsState.value
    val ignoredGamepadDevices: Set<String> get() = ignoredGamepadDevicesState.value
    val floatingQuickActionsEnabled: Boolean get() = floatingQuickActionsEnabledState.value
    val orientationLock: Int get() = orientationLockState.value
    val emulationAllowsBothOrientations: Boolean get() = emulationAllowsBothOrientationsState.value
    val touchscreenLeftStick: Boolean get() = touchscreenLeftStickState.value
    val touchscreenLeftStickSensitivity: Int get() = touchscreenLeftStickSensitivityState.value
    var selectedGamepadPadIndex: Int
        get() = selectedGamepadPadIndexState.intValue
        set(value) { selectedGamepadPadIndexState.intValue = value }

    val customGpuDriversSupported: Boolean get() = customGpuDriversSupportedState.value
    val notSetLabel: String
        @Composable get() = stringResource(R.string.settings_not_set)

    /** Goes up with every core option changed here: the core keeps their values, not [uiState]. */
    var coreOptionsVersion by mutableIntStateOf(0)

    val gamepadActions: List<GamepadManager.MappableButtonAction> = GamepadManager.mappableButtonActions()
    val defaults = SettingsSnapshot()
    val overlayDefaults = OverlayLayoutSnapshot()

    // The screen's callbacks, under the names the tab code uses.
    val launchGamePicker get() = callbacks.launchGamePicker
    val openEmulatorDataLocationDialog get() = callbacks.openEmulatorDataLocationDialog
    val launchHomeBackgroundPicker get() = callbacks.launchHomeBackgroundPicker
    val launchSideArtworkPicker get() = callbacks.launchSideArtworkPicker
    val launchCustomFontPicker get() = callbacks.launchCustomFontPicker
    val launchCustomSoundPicker get() = callbacks.launchCustomSoundPicker
    val launchShaderPackPicker get() = callbacks.launchShaderPackPicker
    val onOpenCoverUrlEditor get() = callbacks.onOpenCoverUrlEditor
    val onClearCoverCache get() = callbacks.onClearCoverCache
    val onResetCustomCovers get() = callbacks.onResetCustomCovers
    val launchSettingsBackupExport get() = callbacks.launchSettingsBackupExport
    val launchSettingsBackupImport get() = callbacks.launchSettingsBackupImport
    val launchCloudBackup get() = callbacks.launchCloudBackup
    val openLanguageSheet get() = callbacks.openLanguageSheet
    val onRequestGamepadBinding get() = callbacks.onRequestGamepadBinding
    val onOpenGamepadAssignment get() = callbacks.onOpenGamepadAssignment
    val onOpenProTab get() = callbacks.onOpenProTab
    val onOpenGpuDriverManager get() = callbacks.onOpenGpuDriverManager
    val onOpenControlsLayoutEditor get() = callbacks.onOpenControlsLayoutEditor
    val onOpenFileManager get() = callbacks.onOpenFileManager
    val onOpenThemeManager get() = callbacks.onOpenThemeManager
    val onOpenTouchControlCreator get() = callbacks.onOpenTouchControlCreator
}

/**
 * The settings screen's callbacks as stable forwarders. The screen hands over its latest
 * callbacks after every composition ([update]); a forwarder calls the latest one, so a row that
 * keeps a forwarder never needs to compose again for a new callback. A screen callback that is
 * absent (null) stays null here, so rows that hide an entry without it still do.
 */
internal class SettingsTabCallbacks {
    class Latest(
        val launchGamePicker: () -> Unit = {},
        val openEmulatorDataLocationDialog: () -> Unit = {},
        val launchHomeBackgroundPicker: () -> Unit = {},
        val launchSideArtworkPicker: () -> Unit = {},
        val launchCustomFontPicker: () -> Unit = {},
        val launchCustomSoundPicker: (UiSoundKind) -> Unit = {},
        val launchShaderPackPicker: () -> Unit = {},
        val onOpenCoverUrlEditor: () -> Unit = {},
        val onClearCoverCache: () -> Unit = {},
        val onResetCustomCovers: () -> Unit = {},
        val launchSettingsBackupExport: () -> Unit = {},
        val launchSettingsBackupImport: () -> Unit = {},
        val launchCloudBackup: () -> Unit = {},
        val openLanguageSheet: () -> Unit = {},
        val onRequestGamepadBinding: (Int, String) -> Unit = { _, _ -> },
        val onOpenGamepadAssignment: () -> Unit = {},
        val onOpenProTab: () -> Unit = {},
        val onOpenGpuDriverManager: (() -> Unit)? = null,
        val onOpenControlsLayoutEditor: (() -> Unit)? = null,
        val onOpenFileManager: (() -> Unit)? = null,
        val onOpenThemeManager: (() -> Unit)? = null,
        val onOpenTouchControlCreator: (() -> Unit)? = null,
    )

    private var latest = Latest()

    /** Called by the screen on every composition with its current callbacks. */
    fun update(callbacks: Latest) {
        latest = callbacks
    }

    private fun forward(present: Boolean, call: () -> Unit): (() -> Unit)? = if (present) call else null

    val launchGamePicker: () -> Unit = { latest.launchGamePicker() }
    val openEmulatorDataLocationDialog: () -> Unit = { latest.openEmulatorDataLocationDialog() }
    val launchHomeBackgroundPicker: () -> Unit = { latest.launchHomeBackgroundPicker() }
    val launchSideArtworkPicker: () -> Unit = { latest.launchSideArtworkPicker() }
    val launchCustomFontPicker: () -> Unit = { latest.launchCustomFontPicker() }
    val launchCustomSoundPicker: (UiSoundKind) -> Unit = { latest.launchCustomSoundPicker(it) }
    val launchShaderPackPicker: () -> Unit = { latest.launchShaderPackPicker() }
    val onOpenCoverUrlEditor: () -> Unit = { latest.onOpenCoverUrlEditor() }
    val onClearCoverCache: () -> Unit = { latest.onClearCoverCache() }
    val onResetCustomCovers: () -> Unit = { latest.onResetCustomCovers() }
    val launchSettingsBackupExport: () -> Unit = { latest.launchSettingsBackupExport() }
    val launchSettingsBackupImport: () -> Unit = { latest.launchSettingsBackupImport() }
    val launchCloudBackup: () -> Unit = { latest.launchCloudBackup() }
    val openLanguageSheet: () -> Unit = { latest.openLanguageSheet() }
    val onRequestGamepadBinding: (Int, String) -> Unit = { pad, action -> latest.onRequestGamepadBinding(pad, action) }
    val onOpenGamepadAssignment: () -> Unit = { latest.onOpenGamepadAssignment() }
    val onOpenProTab: () -> Unit = { latest.onOpenProTab() }

    private val gpuDriverManager: () -> Unit = { latest.onOpenGpuDriverManager?.invoke() }
    private val controlsLayoutEditor: () -> Unit = { latest.onOpenControlsLayoutEditor?.invoke() }
    private val fileManager: () -> Unit = { latest.onOpenFileManager?.invoke() }
    private val themeManager: () -> Unit = { latest.onOpenThemeManager?.invoke() }
    private val touchControlCreator: () -> Unit = { latest.onOpenTouchControlCreator?.invoke() }

    val onOpenGpuDriverManager get() = forward(latest.onOpenGpuDriverManager != null, gpuDriverManager)
    val onOpenControlsLayoutEditor get() = forward(latest.onOpenControlsLayoutEditor != null, controlsLayoutEditor)
    val onOpenFileManager get() = forward(latest.onOpenFileManager != null, fileManager)
    val onOpenThemeManager get() = forward(latest.onOpenThemeManager != null, themeManager)
    val onOpenTouchControlCreator get() = forward(latest.onOpenTouchControlCreator != null, touchControlCreator)
}

/** The env of the settings screen: remembered once, its values collected here, never read here. */
@Composable
internal fun rememberSettingsTabEnv(
    viewModel: SettingsViewModel,
    uiState: State<SettingsUiState>,
    secondaryDisplay: Display?,
    callbacks: SettingsTabCallbacks.Latest
): SettingsTabEnv {
    val context = LocalContext.current
    val tabCallbacks = remember { SettingsTabCallbacks() }
    // Plain fields, not snapshot state: a new callback must not compose any row again.
    tabCallbacks.update(callbacks)
    val display = rememberUpdatedState(secondaryDisplay)
    val gamepadDeviceAssignments = GamepadManager.gamepadDeviceAssignmentsState.collectAsState()
    val ignoredGamepadDevices = GamepadManager.ignoredGamepadDevicesState.collectAsState()
    val floatingQuickActionsEnabled = viewModel.floatingQuickActionsEnabled.collectAsState()
    val orientationLock = viewModel.orientationLock.collectAsState()
    val emulationAllowsBothOrientations = viewModel.emulationAllowsBothOrientations.collectAsState()
    // Kept outside SettingsUiState: that data class already sits at the JVM argument limit.
    val settingsPreferences = remember(context) { AppPreferences(context) }
    val touchscreenLeftStick = settingsPreferences.touchscreenLeftStick.collectAsState(
        initial = AppPreferences.DEFAULT_TOUCHSCREEN_LEFT_STICK
    )
    val touchscreenLeftStickSensitivity = settingsPreferences.touchscreenLeftStickSensitivity.collectAsState(
        initial = AppPreferences.DEFAULT_TOUCHSCREEN_LEFT_STICK_SENSITIVITY
    )
    val selectedGamepadPadIndex = rememberSaveable { mutableIntStateOf(0) }
    val gpuDriversSupported = rememberCustomGpuDriversSupported()
    val tv = LocalTvUiEnvironment.current
    return remember(viewModel, context, tv) {
        SettingsTabEnv(
            viewModel = viewModel,
            context = context,
            callbacks = tabCallbacks,
            state = uiState,
            secondaryDisplayState = display,
            gamepadDeviceAssignmentsState = gamepadDeviceAssignments,
            ignoredGamepadDevicesState = ignoredGamepadDevices,
            floatingQuickActionsEnabledState = floatingQuickActionsEnabled,
            orientationLockState = orientationLock,
            emulationAllowsBothOrientationsState = emulationAllowsBothOrientations,
            touchscreenLeftStickState = touchscreenLeftStick,
            touchscreenLeftStickSensitivityState = touchscreenLeftStickSensitivity,
            selectedGamepadPadIndexState = selectedGamepadPadIndex,
            customGpuDriversSupportedState = gpuDriversSupported,
            absentRows = if (tv.enabled) {
                tvAbsentRows(tv.launchedFromTv, hasTouchscreen(), context.hasGyroscope())
            } else {
                emptySet()
            }
        )
    }
}

internal fun SettingsListBuilder<SettingsTabEnv>.tab(tab: SettingsTab) {
    when (tab) {
        SettingsTab.General -> generalTab()
        SettingsTab.Customization -> customizationTab()
        SettingsTab.GameMenu -> gameMenuTab()
        SettingsTab.Graphics -> graphicsTab()
        SettingsTab.Audio -> audioTab()
        SettingsTab.Controls -> controlsTab()
        SettingsTab.Library -> libraryTab()
        SettingsTab.Emulation -> emulationTab()
        SettingsTab.DualScreen -> dualScreenTab()
        SettingsTab.Updates -> updatesTab()
        SettingsTab.Network -> networkTab()
        SettingsTab.Pro -> proTab()
        SettingsTab.About -> aboutTab()
    }
}

private fun SettingsListBuilder<SettingsTabEnv>.generalTab() {
    section("general-tab", R.string.settings_general_tab) {
        with(env) {
            row("language", searchAs(R.string.settings_language, R.string.help_app_language)) {
                SettingsItem(
                    icon = Icons.Rounded.Language,
                    label = stringResource(R.string.settings_language),
                    value = languageLabel(uiState.languageTag),
                    onClick = openLanguageSheet,
                    helpText = stringResource(R.string.help_app_language)
                )
            }
            row(
                "tv-interface",
                searchAs(
                    R.string.settings_tv_interface, R.string.settings_tv_interface_auto,
                    R.string.settings_tv_interface_standard, R.string.settings_tv_interface_tv,
                    R.string.settings_help_tv_interface
                )
            ) {
                ChoiceSection(
                    title = stringResource(R.string.settings_tv_interface),
                    options = listOf(
                        TvInterfaceMode.AUTO.preferenceValue to stringResource(R.string.settings_tv_interface_auto),
                        TvInterfaceMode.STANDARD.preferenceValue to stringResource(R.string.settings_tv_interface_standard),
                        TvInterfaceMode.TV.preferenceValue to stringResource(R.string.settings_tv_interface_tv)
                    ),
                    selectedValue = uiState.tvInterfaceMode.preferenceValue,
                    onSelect = { value ->
                        viewModel.setTvInterfaceMode(TvInterfaceMode.fromPreference(value))
                    },
                    helpText = stringResource(R.string.settings_help_tv_interface),
                    onResetToDefault = { viewModel.setTvInterfaceMode(TvInterfaceMode.AUTO) }
                )
            }
            row("tv-interface-detected-tv") {
                val systemTelevision = remember(context) {
                    TvUiPolicy.isSystemTelevision(context)
                }
                SettingsInlineNote(
                    stringResource(
                        if (systemTelevision) {
                            R.string.settings_tv_interface_detected_tv
                        } else {
                            R.string.settings_tv_interface_detected_standard
                        }
                    )
                )
            }
            row(
                "orientation-lock",
                searchAs(
                    R.string.settings_orientation_lock, R.string.settings_orientation_lock_auto,
                    R.string.settings_orientation_lock_portrait,
                    R.string.settings_orientation_lock_landscape, R.string.settings_help_orientation_lock
                )
            ) {
                ChoiceSection(
                    title = stringResource(R.string.settings_orientation_lock),
                    options = listOf(
                        AppPreferences.ORIENTATION_LOCK_AUTO to
                            stringResource(R.string.settings_orientation_lock_auto),
                        AppPreferences.ORIENTATION_LOCK_PORTRAIT to
                            stringResource(R.string.settings_orientation_lock_portrait),
                        AppPreferences.ORIENTATION_LOCK_LANDSCAPE to
                            stringResource(R.string.settings_orientation_lock_landscape)
                    ),
                    selectedValue = orientationLock,
                    onSelect = viewModel::setOrientationLock,
                    helpText = stringResource(R.string.settings_help_orientation_lock),
                    onResetToDefault = {
                        viewModel.setOrientationLock(AppPreferences.ORIENTATION_LOCK_AUTO)
                    }
                )
            }
            row(
                "ThemeSelector",
                searchAs(
                    R.string.settings_theme, R.string.help_app_theme, R.string.settings_theme_dark,
                    R.string.settings_theme_light, R.string.settings_theme_neon,
                    R.string.settings_theme_pro, R.string.settings_theme_system
                )
            ) {
                val installedThemePackages by remember {
                    ThemePackageRepository.getInstance(context)
                }.installed.collectAsState()
                val themePackageId by viewModel.themePackageId.collectAsState(initial = null)
                ThemeSelector(
                    selected = uiState.themeMode,
                    isProUnlocked = uiState.isProUnlocked,
                    customThemeLibrary = uiState.customThemeLibrary,
                    themePackages = installedThemePackages,
                    activeThemePackageId = themePackageId,
                    onSelected = viewModel::setThemeMode,
                    onThemePackageSelected = { pkg ->
                        if (pkg.spec.requiresPro && !uiState.isProUnlocked) {
                            (context as? Activity)?.let { viewModel.purchasePro(it, source = "theme_package") }
                        } else {
                            viewModel.applyThemePackage(pkg.id, pkg.spec.requiresPro)
                        }
                    },
                    onCustomThemeSelected = { themeId ->
                        viewModel.saveCustomThemeLibrary(
                            uiState.customThemeLibrary.copy(activeThemeId = themeId),
                            activate = true
                        )
                    },
                    onProLockedSelected = {
                        (context as? Activity)?.let(viewModel::purchasePro)
                    }
                )
            }
            row(
                "StoreEntryButton",
                searchAs(R.string.store_get_more, R.string.settings_theme),
                searchAs(
                    R.string.settings_live_theme_background, R.string.settings_live_theme_background_desc,
                    R.string.settings_live_theme_background_help
                )
            ) {
                StoreEntryButton(tab = "themes")
                LiveThemeBackgroundsToggle()
            }
            row(
                "theme-manager",
                searchAs(
                    R.string.settings_theme_manager, R.string.theme_manager_default_name,
                    R.string.settings_theme_manager_locked, R.string.settings_theme_manager_desc
                )
            ) {
                SettingsItem(
                    icon = Icons.Rounded.Palette,
                    label = stringResource(R.string.settings_theme_manager),
                    value = if (uiState.isProUnlocked) {
                        if (uiState.customTheme.name == CustomThemeConfig.DEFAULT_NAME) {
                            stringResource(R.string.theme_manager_default_name)
                        } else {
                            uiState.customTheme.name
                        }
                    } else {
                        stringResource(R.string.settings_theme_manager_locked)
                    },
                    onClick = { onOpenThemeManager?.invoke() },
                    helpText = stringResource(R.string.settings_theme_manager_desc),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )
                )
            }
            row(
                "keep-screen-on",
                searchAs(
                    R.string.settings_keep_screen_on, R.string.settings_keep_screen_on_desc,
                    R.string.settings_help_keep_screen_on
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.StayPrimaryPortrait,
                    title = stringResource(R.string.settings_keep_screen_on),
                    subtitle = stringResource(R.string.settings_keep_screen_on_desc),
                    checked = uiState.keepScreenOn,
                    onCheckedChange = viewModel::setKeepScreenOn,
                    helpText = stringResource(R.string.settings_help_keep_screen_on),
                    onResetToDefault = { viewModel.setKeepScreenOn(defaults.keepScreenOn) }
                )
            }
            row(
                "emulation-both-orientations",
                searchAs(
                    R.string.settings_emulation_both_orientations,
                    R.string.settings_emulation_both_orientations_desc,
                    R.string.settings_help_emulation_both_orientations
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.ScreenRotation,
                    title = stringResource(R.string.settings_emulation_both_orientations),
                    subtitle = stringResource(R.string.settings_emulation_both_orientations_desc),
                    checked = emulationAllowsBothOrientations,
                    onCheckedChange = viewModel::setEmulationAllowsBothOrientations,
                    helpText = stringResource(R.string.settings_help_emulation_both_orientations),
                    onResetToDefault = { viewModel.setEmulationAllowsBothOrientations(false) }
                )
            }
            row(
                "respect-display-cutout",
                searchAs(
                    R.string.settings_respect_display_cutout, R.string.settings_respect_display_cutout_desc,
                    R.string.settings_help_respect_display_cutout
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.PhoneAndroid,
                    title = stringResource(R.string.settings_respect_display_cutout),
                    subtitle = stringResource(R.string.settings_respect_display_cutout_desc),
                    checked = uiState.respectDisplayCutout,
                    onCheckedChange = viewModel::setRespectDisplayCutout,
                    helpText = stringResource(R.string.settings_help_respect_display_cutout),
                    onResetToDefault = { viewModel.setRespectDisplayCutout(defaults.respectDisplayCutout) }
                )
            }
            row(
                "back-button-exits-game",
                searchAs(
                    R.string.settings_back_button_exits_game, R.string.settings_back_button_exits_game_desc,
                    R.string.settings_help_back_button_exits_game
                )
            ) {
                ToggleItem(
                    icon = Icons.AutoMirrored.Rounded.ExitToApp,
                    title = stringResource(R.string.settings_back_button_exits_game),
                    subtitle = stringResource(R.string.settings_back_button_exits_game_desc),
                    checked = uiState.backButtonExitsGame,
                    onCheckedChange = viewModel::setBackButtonExitsGame,
                    helpText = stringResource(R.string.settings_help_back_button_exits_game),
                    onResetToDefault = { viewModel.setBackButtonExitsGame(defaults.backButtonExitsGame) }
                )
            }
            row(
                "confirm-save-load-actions",
                searchAs(
                    R.string.settings_confirm_save_load_actions,
                    R.string.settings_confirm_save_load_actions_desc,
                    R.string.settings_help_confirm_save_load_actions
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Save,
                    title = stringResource(R.string.settings_confirm_save_load_actions),
                    subtitle = stringResource(R.string.settings_confirm_save_load_actions_desc),
                    checked = uiState.confirmSaveLoadActions,
                    onCheckedChange = viewModel::setConfirmSaveLoadActions,
                    helpText = stringResource(R.string.settings_help_confirm_save_load_actions),
                    onResetToDefault = { viewModel.setConfirmSaveLoadActions(defaults.confirmSaveLoadActions) }
                )
            }
            row(
                "floating-quick-actions",
                searchAs(
                    R.string.settings_floating_quick_actions, R.string.settings_floating_quick_actions_desc,
                    R.string.settings_help_floating_quick_actions
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Save,
                    title = stringResource(R.string.settings_floating_quick_actions),
                    subtitle = stringResource(R.string.settings_floating_quick_actions_desc),
                    checked = floatingQuickActionsEnabled,
                    onCheckedChange = viewModel::setFloatingQuickActionsEnabled,
                    helpText = stringResource(R.string.settings_help_floating_quick_actions),
                    onResetToDefault = { viewModel.setFloatingQuickActionsEnabled(false) }
                )
            }
            row(
                "show-recent-games",
                searchAs(
                    R.string.settings_show_recent_games, R.string.settings_show_recent_games_desc,
                    R.string.settings_help_recent_games
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Visibility,
                    title = stringResource(R.string.settings_show_recent_games),
                    subtitle = stringResource(R.string.settings_show_recent_games_desc),
                    checked = uiState.showRecentGames,
                    onCheckedChange = viewModel::setShowRecentGames,
                    helpText = stringResource(R.string.settings_help_recent_games),
                    onResetToDefault = { viewModel.setShowRecentGames(defaults.showRecentGames) }
                )
            }
            row(
                "hide-dlc-in-library",
                searchAs(
                    R.string.settings_hide_dlc_in_library, R.string.settings_hide_dlc_in_library_desc,
                    R.string.settings_help_hide_dlc_in_library
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Extension,
                    title = stringResource(R.string.settings_hide_dlc_in_library),
                    subtitle = stringResource(R.string.settings_hide_dlc_in_library_desc),
                    checked = uiState.hideDlcInLibrary,
                    onCheckedChange = viewModel::setHideDlcInLibrary,
                    helpText = stringResource(R.string.settings_help_hide_dlc_in_library),
                    onResetToDefault = { viewModel.setHideDlcInLibrary(true) }
                )
            }
            row(
                "show-home-search",
                searchAs(
                    R.string.settings_show_home_search, R.string.settings_show_home_search_desc,
                    R.string.settings_help_home_search
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Search,
                    title = stringResource(R.string.settings_show_home_search),
                    subtitle = stringResource(R.string.settings_show_home_search_desc),
                    checked = uiState.showHomeSearch,
                    onCheckedChange = viewModel::setShowHomeSearch,
                    helpText = stringResource(R.string.settings_help_home_search),
                    onResetToDefault = { viewModel.setShowHomeSearch(defaults.showHomeSearch) }
                )
            }
            row(
                "prefer-english-game-titles",
                searchAs(
                    R.string.settings_prefer_english_game_titles,
                    R.string.settings_prefer_english_game_titles_desc,
                    R.string.settings_help_prefer_english_game_titles
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Language,
                    title = stringResource(R.string.settings_prefer_english_game_titles),
                    subtitle = stringResource(R.string.settings_prefer_english_game_titles_desc),
                    checked = uiState.preferEnglishGameTitles,
                    onCheckedChange = viewModel::setPreferEnglishGameTitles,
                    helpText = stringResource(R.string.settings_help_prefer_english_game_titles),
                    onResetToDefault = { viewModel.setPreferEnglishGameTitles(defaults.preferEnglishGameTitles) }
                )
            }
        }
    }
}

private fun SettingsListBuilder<SettingsTabEnv>.customizationTab() {
    block("ProPromoCard") {
        ProPromoCard(
            variant = ProPromoVariant.THEMES,
            modifier = Modifier.padding(horizontal = ScreenHorizontalPadding),
            onLearnMore = onOpenProTab
        )
    }
    block(
        "CustomizationSettingsTab",
        searchAs(
            R.string.settings_customization_preview, R.string.settings_customization_preview_caption
        ),
        searchAs(
            R.string.settings_customization_grid_size, R.string.settings_customization_grid_size_help
        ),
        searchAs(
            R.string.settings_customization_background, R.string.settings_customization_background_section,
            R.string.settings_customization_background_presets,
            R.string.settings_customization_background_help,
            R.string.settings_customization_background_image,
            R.string.settings_customization_background_gif,
            R.string.settings_customization_background_video,
            R.string.settings_customization_background_preset_olympus,
            R.string.settings_customization_background_preset_neon_racing,
            R.string.settings_customization_background_preset_tropical_ruins,
            R.string.settings_customization_background_preset_colossus_valley,
            R.string.settings_customization_background_preset_stealth_jungle,
            R.string.settings_customization_background_preset_gothic_city,
            R.string.settings_customization_background_preset_west_coast,
            R.string.settings_customization_background_preset_samurai_night,
            R.string.settings_customization_background_preset_crystal_pilgrimage
        ),
        searchAs(
            R.string.settings_customization_background_dim, R.string.help_app_background_dim,
            R.string.help_app_side_artwork_dim
        ),
        searchAs(
            R.string.settings_customization_remove_background,
            R.string.settings_customization_remove_background_desc
        ),
        searchAs(
            R.string.settings_customization_side_artwork,
            R.string.settings_customization_side_artwork_section,
            R.string.settings_customization_side_artwork_help,
            R.string.settings_customization_side_artwork_olympus,
            R.string.settings_customization_side_artwork_night_racing,
            R.string.settings_customization_side_artwork_jungle,
            R.string.settings_customization_side_artwork_colossus,
            R.string.settings_customization_side_artwork_gothic,
            R.string.settings_customization_side_artwork_stealth,
            R.string.settings_customization_side_artwork_samurai,
            R.string.settings_customization_side_artwork_west_coast,
            R.string.settings_customization_side_artwork_crystal,
            R.string.settings_customization_side_artwork_custom
        ),
        searchAs(
            R.string.settings_customization_side_artwork_import,
            R.string.settings_customization_side_artwork_import_desc
        ),
        searchAs(
            R.string.settings_customization_side_artwork_remove,
            R.string.settings_customization_side_artwork_remove_desc
        ),
        searchAs(
            R.string.settings_customization_drawer_section, R.string.shell_library, R.string.shell_psp_mode,
            R.string.shell_catalog_search, R.string.hub_title, R.string.shell_launch_game,
            R.string.shell_game_settings_manager, R.string.shell_data_transfer,
            R.string.settings_reset_all_action, R.string.psp_memstick_title, R.string.shell_texture_manager,
            R.string.shell_cheat_manager, R.string.shell_achievements, R.string.profile_title,
            R.string.nav_play_time, R.string.shell_save_states, R.string.shell_app_settings,
            R.string.shell_supported_formats, R.string.feedback_title, R.string.discord_title,
            R.string.settings_customization_drawer_summary
        ),
        searchAs(R.string.settings_customization_drawer_style),
        searchAs(
            R.string.settings_customization_touch_controls_style,
            R.string.settings_customization_touch_controls_section,
            R.string.settings_customization_touch_controls_help,
            R.string.settings_customization_touch_style_classic,
            R.string.settings_customization_touch_style_glass,
            R.string.settings_customization_touch_style_neon,
            R.string.settings_customization_touch_style_arcade,
            R.string.settings_customization_touch_style_minimal
        ),
        searchAs(
            R.string.settings_customization_touch_press_effect,
            R.string.settings_customization_touch_press_effect_help,
            R.string.settings_customization_touch_press_effect_grow,
            R.string.settings_customization_touch_press_effect_shrink,
            R.string.settings_customization_touch_press_effect_spring,
            R.string.settings_customization_touch_press_effect_glow
        ),
        searchAs(
            R.string.touch_control_creator_settings_entry, R.string.touch_control_creator_settings_desc
        ),
        searchAs(
            R.string.settings_customization_font, R.string.settings_customization_text_section,
            R.string.settings_customization_font_help, R.string.settings_customization_font_system,
            R.string.settings_customization_font_custom
        ),
        searchAs(
            R.string.settings_customization_import_font, R.string.settings_customization_import_font_help,
            R.string.settings_customization_import_font_desc
        ),
        searchAs(
            R.string.settings_customization_remove_font, R.string.settings_customization_remove_font_desc
        ),
        searchAs(
            R.string.settings_customization_font_size, R.string.settings_customization_font_size_help
        ),
        searchAs(
            R.string.settings_customization_interface_scale, R.string.settings_customization_interface_scale_help
        ),
        searchAs(
            R.string.settings_customization_music_section, R.string.settings_customization_music_desc,
            R.string.settings_customization_music_help, R.string.settings_customization_sound_file,
            R.string.settings_customization_sound_volume, R.string.ui_sound_preset_custom,
            R.string.settings_customization_sound_use_default
        ),
        searchAs(
            R.string.settings_customization_click_sound_section,
            R.string.settings_customization_click_sound_desc,
            R.string.settings_customization_click_sound_help, R.string.settings_customization_sound_file,
            R.string.settings_customization_sound_volume, R.string.ui_sound_preset_custom,
            R.string.settings_customization_sound_use_default
        ),
        searchAs(
            R.string.settings_customization_menu_sound_section,
            R.string.settings_customization_menu_sound_desc,
            R.string.settings_customization_menu_sound_help, R.string.settings_customization_sound_file,
            R.string.settings_customization_sound_volume, R.string.ui_sound_preset_custom,
            R.string.settings_customization_sound_use_default
        ),
        searchAs(R.string.settings_customization_reset, R.string.settings_customization_reset_desc)
    ) {
        CustomizationSettingsTab(
            uiState = uiState,
            onPickBackground = launchHomeBackgroundPicker,
            onPickSideArtwork = launchSideArtworkPicker,
            onPickCustomFont = launchCustomFontPicker,
            onPickCustomSound = launchCustomSoundPicker,
            onOpenTouchControlCreator = onOpenTouchControlCreator,
            viewModel = viewModel
        )
    }
}

private fun SettingsListBuilder<SettingsTabEnv>.gameMenuTab() {
    block(
        "GameMenuSettingsTab",
        searchAs(
            R.string.settings_game_menu_preview_section, R.string.settings_game_menu_content_summary
        ),
        searchAs(R.string.game_menu_motion, R.string.game_menu_motion_help),
        searchAs(
            R.string.game_menu_edge_handle, R.string.game_menu_edge_handle_desc,
            R.string.game_menu_edge_handle_help
        ),
        searchAs(
            R.string.game_menu_handle_style, R.string.game_menu_handle_style_pill,
            R.string.game_menu_handle_style_glass, R.string.game_menu_handle_style_neon,
            R.string.game_menu_handle_style_tab, R.string.game_menu_handle_style_dots
        ),
        searchAs(
            R.string.game_menu_handle_gestures, R.string.game_menu_handle_gestures_tap_dock,
            R.string.game_menu_handle_gestures_pull_dock, R.string.game_menu_handle_gestures_menu_only,
            R.string.game_menu_handle_gestures_dock_only, R.string.game_menu_handle_gestures_help
        ),
        searchAs(R.string.game_dock_actions_title, R.string.game_dock_actions_desc),
        searchAs(
            R.string.game_menu_handle_side, R.string.game_menu_handle_side_right,
            R.string.game_menu_handle_side_left, R.string.help_input_handle_side
        ),
        searchAs(R.string.game_menu_handle_size, R.string.help_input_handle_size),
        searchAs(R.string.game_menu_handle_opacity, R.string.help_input_handle_opacity),
        searchAs(
            R.string.settings_game_menu_tabs_section, R.string.emulation_session_tab,
            R.string.settings_controls_tab, R.string.settings_emulation_tab,
            R.string.emulation_cheats_title, R.string.emulation_shaders_tab, R.string.emulation_drivers_tab,
            R.string.settings_graphics_tab, R.string.achievements_title
        ),
        searchAs(
            R.string.settings_game_menu_layout_section, R.string.settings_game_menu_section_save_states,
            R.string.settings_game_menu_section_auto_save,
            R.string.settings_game_menu_section_quick_actions,
            R.string.settings_game_menu_section_automation,
            R.string.settings_game_menu_section_game_profile,
            R.string.settings_game_menu_section_debug_tools,
            R.string.settings_game_menu_section_controls_general,
            R.string.settings_game_menu_section_shaders, R.string.settings_game_menu_section_drivers,
            R.string.settings_game_menu_section_graphics_display, R.string.settings_touch_controls_section,
            R.string.settings_gamepad_controls_section, R.string.emulation_performance_stats,
            R.string.settings_speed_hacks, R.string.settings_core_cpu, R.string.settings_enable_cheats,
            R.string.settings_rendering_section, R.string.emulation_screen_tab
        ),
        searchAs(R.string.settings_game_menu_reset, R.string.settings_game_menu_full_reset_desc)
    ) {
        GameMenuSettingsTab(uiState = uiState, viewModel = viewModel)
    }
}

private fun SettingsListBuilder<SettingsTabEnv>.audioTab() {
    section("audio-control", R.string.settings_audio_control) {
        with(env) {
            row(
                "audio-mute",
                searchAs(
                    R.string.settings_audio_mute, R.string.settings_audio_mute_desc,
                    R.string.settings_help_audio_mute
                )
            ) {
                ToggleItem(
                    icon = Icons.AutoMirrored.Rounded.VolumeOff,
                    title = stringResource(R.string.settings_audio_mute),
                    subtitle = stringResource(R.string.settings_audio_mute_desc),
                    checked = uiState.audioMuted,
                    onCheckedChange = viewModel::setAudioMuted,
                    helpText = stringResource(R.string.settings_help_audio_mute),
                    onResetToDefault = { viewModel.setAudioMuted(defaults.audioMuted) }
                )
            }
            row("audio-volume", searchAs(R.string.settings_audio_volume, R.string.settings_help_audio_volume)) {
                SliderItem(
                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                    title = stringResource(R.string.settings_audio_volume),
                    subtitle = "${uiState.audioVolume}%",
                    value = uiState.audioVolume.toFloat(),
                    range = AudioDefaults.VOLUME_MIN.toFloat()..AudioDefaults.VOLUME_MAX.toFloat(),
                    steps = 0,
                    onValueChange = { viewModel.setAudioVolume(it.roundToInt()) },
                    valueLabel = { "${it.roundToInt()}%" },
                    helpText = stringResource(R.string.settings_help_audio_volume),
                    onResetToDefault = { viewModel.setAudioVolume(defaults.audioVolume) }
                )
            }
        }
    }
    section("audio-output", R.string.settings_audio_output) {
        with(env) {
            row("audio-output-latency", searchAs(R.string.settings_audio_output_latency, R.string.settings_help_audio_output_latency)) {
                SliderItem(
                    icon = Icons.Rounded.GraphicEq,
                    title = stringResource(R.string.settings_audio_output_latency),
                    subtitle = "${uiState.audioOutputLatencyMs} ms",
                    value = uiState.audioOutputLatencyMs.toFloat(),
                    range = AudioDefaults.OUTPUT_LATENCY_MS_MIN.toFloat()..
                        AudioDefaults.OUTPUT_LATENCY_MS_MAX.toFloat(),
                    steps = 0,
                    onValueChange = { viewModel.setAudioOutputLatencyMs(it.roundToInt()) },
                    valueLabel = { "${it.roundToInt()} ms" },
                    helpText = stringResource(R.string.settings_help_audio_output_latency),
                    onResetToDefault = {
                        viewModel.setAudioOutputLatencyMs(defaults.audioOutputLatencyMs)
                    }
                )
            }
            row(
                "audio-minimal-latency",
                searchAs(
                    R.string.settings_audio_minimal_latency, R.string.settings_audio_minimal_latency_desc,
                    R.string.settings_help_audio_minimal_latency
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Speed,
                    title = stringResource(R.string.settings_audio_minimal_latency),
                    subtitle = stringResource(R.string.settings_audio_minimal_latency_desc),
                    checked = uiState.audioMinimalOutputLatency,
                    onCheckedChange = viewModel::setAudioMinimalOutputLatency,
                    helpText = stringResource(R.string.settings_help_audio_minimal_latency),
                    onResetToDefault = {
                        viewModel.setAudioMinimalOutputLatency(defaults.audioMinimalOutputLatency)
                    }
                )
            }
        }
    }
}

private fun SettingsListBuilder<SettingsTabEnv>.controlsTab() {
    block("ProPromoCard") {
        ProPromoCard(
            variant = ProPromoVariant.CONTROLS,
            modifier = Modifier.padding(horizontal = ScreenHorizontalPadding),
            onLearnMore = onOpenProTab
        )
    }
    val touch = "edit-global-controls" !in env.absentRows
    section("touch-controls", if (touch) R.string.settings_touch_controls else R.string.settings_controls_tab) {
        with(env) {
            row(
                "edit-global-controls",
                searchAs(
                    R.string.settings_edit_global_controls, R.string.settings_edit_global_controls_desc,
                    R.string.settings_edit_controls_action
                )
            ) {
                ActionItem(
                    icon = Icons.Rounded.Tune,
                    title = stringResource(R.string.settings_edit_global_controls),
                    subtitle = stringResource(R.string.settings_edit_global_controls_desc),
                    actionIcon = Icons.Rounded.Gamepad,
                    actionLabel = stringResource(R.string.settings_edit_controls_action),
                    onClick = { onOpenControlsLayoutEditor?.invoke() },
                    enabled = onOpenControlsLayoutEditor != null
                )
            }
            row(
                "StickToggleTargetPicker",
                searchAs(
                    R.string.settings_stick_toggle_target, R.string.settings_stick_toggle_target_desc,
                    R.string.settings_stick_toggle_target_left, R.string.settings_stick_toggle_target_right,
                    R.string.settings_help_stick_toggle_target
                )
            ) {
                StickToggleTargetPicker(
                    selected = uiState.stickToggleTarget,
                    onSelect = viewModel::setStickToggleTarget,
                    helpText = stringResource(R.string.settings_help_stick_toggle_target)
                )
            }
            row("overlay-scale", searchAs(R.string.settings_overlay_scale, R.string.settings_help_overlay_scale)) {
                SliderItem(
                    icon = Icons.Rounded.TouchApp,
                    title = stringResource(R.string.settings_overlay_scale),
                    subtitle = "${uiState.overlayScale}%",
                    value = uiState.overlayScale.toFloat(),
                    range = 50f..150f,
                    steps = 9,
                    onValueChange = { viewModel.setOverlayScale(it.toInt()) },
                    helpText = stringResource(R.string.settings_help_overlay_scale),
                    onResetToDefault = { viewModel.setOverlayScale(overlayDefaults.overlayScale) }
                )
            }
            row("overlay-opacity", searchAs(R.string.settings_overlay_opacity, R.string.settings_help_overlay_opacity)) {
                SliderItem(
                    icon = Icons.Rounded.Visibility,
                    title = stringResource(R.string.settings_overlay_opacity),
                    subtitle = "${uiState.overlayOpacity}%",
                    value = uiState.overlayOpacity.toFloat(),
                    range = AppPreferences.OVERLAY_OPACITY_MIN.toFloat()..
                        AppPreferences.OVERLAY_OPACITY_MAX.toFloat(),
                    steps = AppPreferences.OVERLAY_OPACITY_MAX -
                        AppPreferences.OVERLAY_OPACITY_MIN - 1,
                    onValueChange = { viewModel.setOverlayOpacity(it.toInt()) },
                    helpText = stringResource(R.string.settings_help_overlay_opacity),
                    onResetToDefault = { viewModel.setOverlayOpacity(overlayDefaults.overlayOpacity) }
                )
            }
            row(
                "touchscreen-left-stick",
                searchAs(
                    R.string.settings_touchscreen_left_stick, R.string.settings_touchscreen_left_stick_desc,
                    R.string.settings_help_touchscreen_left_stick
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.TouchApp,
                    title = stringResource(R.string.settings_touchscreen_left_stick),
                    subtitle = stringResource(R.string.settings_touchscreen_left_stick_desc),
                    checked = touchscreenLeftStick,
                    onCheckedChange = viewModel::setTouchscreenLeftStick,
                    helpText = stringResource(R.string.settings_help_touchscreen_left_stick),
                    onResetToDefault = {
                        viewModel.setTouchscreenLeftStick(
                            AppPreferences.DEFAULT_TOUCHSCREEN_LEFT_STICK
                        )
                    }
                )
            }
            shownIf(touchscreenLeftStick, by = "touchscreen-left-stick") {
                row(
                    "touchscreen-left-stick-sensitivity",
                    searchAs(
                        R.string.settings_touchscreen_left_stick_sensitivity,
                        R.string.settings_help_touchscreen_left_stick_sensitivity
                    )
                ) {
                    SliderItem(
                        icon = Icons.Rounded.TouchApp,
                        title = stringResource(R.string.settings_touchscreen_left_stick_sensitivity),
                        subtitle = "${touchscreenLeftStickSensitivity}%",
                        value = touchscreenLeftStickSensitivity.toFloat(),
                        range = AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MIN.toFloat()..
                            AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MAX.toFloat(),
                        steps = AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MAX -
                            AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MIN - 1,
                        onValueChange = {
                            viewModel.setTouchscreenLeftStickSensitivity(it.roundToInt())
                        },
                        helpText = stringResource(
                            R.string.settings_help_touchscreen_left_stick_sensitivity
                        ),
                        onResetToDefault = {
                            viewModel.setTouchscreenLeftStickSensitivity(
                                AppPreferences.DEFAULT_TOUCHSCREEN_LEFT_STICK_SENSITIVITY
                            )
                        }
                    )
                }
            }
            row(
                "touchscreen-right-stick",
                searchAs(
                    R.string.settings_touchscreen_right_stick,
                    R.string.settings_touchscreen_right_stick_desc,
                    R.string.settings_help_touchscreen_right_stick
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.TouchApp,
                    title = stringResource(R.string.settings_touchscreen_right_stick),
                    subtitle = stringResource(R.string.settings_touchscreen_right_stick_desc),
                    checked = uiState.touchscreenRightStick,
                    onCheckedChange = viewModel::setTouchscreenRightStick,
                    helpText = stringResource(R.string.settings_help_touchscreen_right_stick),
                    onResetToDefault = {
                        viewModel.setTouchscreenRightStick(
                            AppPreferences.DEFAULT_TOUCHSCREEN_RIGHT_STICK
                        )
                    }
                )
            }
            shownIf(uiState.touchscreenRightStick, by = "touchscreen-right-stick") {
                row(
                    "touchscreen-right-stick-sensitivity",
                    searchAs(
                        R.string.settings_touchscreen_right_stick_sensitivity,
                        R.string.settings_help_touchscreen_right_stick_sensitivity
                    )
                ) {
                    SliderItem(
                        icon = Icons.Rounded.TouchApp,
                        title = stringResource(R.string.settings_touchscreen_right_stick_sensitivity),
                        subtitle = "${uiState.touchscreenRightStickSensitivity}%",
                        value = uiState.touchscreenRightStickSensitivity.toFloat(),
                        range = AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MIN.toFloat()..
                            AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MAX.toFloat(),
                        steps = AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MAX -
                            AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MIN - 1,
                        onValueChange = {
                            viewModel.setTouchscreenRightStickSensitivity(it.roundToInt())
                        },
                        helpText = stringResource(
                            R.string.settings_help_touchscreen_right_stick_sensitivity
                        ),
                        onResetToDefault = {
                            viewModel.setTouchscreenRightStickSensitivity(
                                AppPreferences.DEFAULT_TOUCHSCREEN_RIGHT_STICK_SENSITIVITY
                            )
                        }
                    )
                }
            }
            row(
                "racing-mode",
                searchAs(
                    R.string.settings_racing_mode, R.string.settings_racing_mode_desc,
                    R.string.settings_help_racing_mode
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.TouchApp,
                    title = stringResource(R.string.settings_racing_mode),
                    subtitle = stringResource(R.string.settings_racing_mode_desc),
                    checked = uiState.racingMode,
                    onCheckedChange = viewModel::setRacingMode,
                    helpText = stringResource(R.string.settings_help_racing_mode),
                    onResetToDefault = { viewModel.setRacingMode(defaults.racingMode) }
                )
            }
            row(
                "StickyButtonsSelector",
                searchAs(
                    R.string.settings_sticky_buttons, R.string.settings_sticky_buttons_desc,
                    R.string.settings_help_sticky_buttons
                )
            ) {
                StickyButtonsSelector(
                    selected = uiState.stickyButtons,
                    onSelectionChange = viewModel::setStickyButtons,
                    helpText = stringResource(R.string.settings_help_sticky_buttons),
                    onResetToDefault = { viewModel.setStickyButtons(defaults.stickyButtons) }
                )
            }
            row(
                "touch-haptics",
                searchAs(
                    R.string.settings_touch_haptics, R.string.settings_touch_haptics_desc,
                    R.string.settings_help_touch_haptics
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Vibration,
                    title = stringResource(R.string.settings_touch_haptics),
                    subtitle = stringResource(R.string.settings_touch_haptics_desc),
                    checked = uiState.touchHaptics,
                    onCheckedChange = viewModel::setTouchHaptics,
                    helpText = stringResource(R.string.settings_help_touch_haptics),
                    onResetToDefault = { viewModel.setTouchHaptics(defaults.touchHaptics) }
                )
            }
            shownIf(uiState.touchHaptics, by = "touch-haptics") {
                row(
                    "touch-haptics-preset",
                    searchAs(
                        R.string.settings_touch_haptics_preset, R.string.settings_help_touch_haptics_preset,
                        R.string.settings_touch_haptics_preset_soft,
                        R.string.settings_touch_haptics_preset_balanced,
                        R.string.settings_touch_haptics_preset_crisp,
                        R.string.settings_touch_haptics_preset_strong
                    )
                ) {
                    ChoiceSection(
                        title = stringResource(R.string.settings_touch_haptics_preset),
                        options = touchHapticsPresetOptions(),
                        selectedValue = uiState.touchHapticsPreset,
                        onSelect = viewModel::setTouchHapticsPreset,
                        helpText = stringResource(R.string.settings_help_touch_haptics_preset),
                        onResetToDefault = { viewModel.setTouchHapticsPreset(defaults.touchHapticsPreset) }
                    )
                }
                row("touch-haptics-preset-desc") {
                    SettingsInlineNote(text = stringResource(R.string.settings_touch_haptics_preset_desc))
                }
                row(
                    "touch-haptics-strength",
                    searchAs(
                        R.string.settings_touch_haptics_strength,
                        R.string.settings_help_touch_haptics_strength
                    )
                ) {
                    SliderItem(
                        icon = Icons.Rounded.Vibration,
                        title = stringResource(R.string.settings_touch_haptics_strength),
                        subtitle = "${uiState.touchHapticsStrength}%",
                        valueLabel = { "${it.roundToInt()}%" },
                        value = uiState.touchHapticsStrength.toFloat(),
                        range = 10f..100f,
                        steps = 8,
                        onValueChange = { viewModel.setTouchHapticsStrength(it.roundToInt()) },
                        helpText = stringResource(R.string.settings_help_touch_haptics_strength),
                        onResetToDefault = { viewModel.setTouchHapticsStrength(defaults.touchHapticsStrength) }
                    )
                }
                row(
                    "touch-haptics-test",
                    searchAs(
                        R.string.settings_touch_haptics_test, R.string.settings_touch_haptics_test_desc,
                        R.string.settings_action_test, R.string.settings_help_touch_haptics_test
                    )
                ) {
                    ActionItem(
                        icon = Icons.Rounded.Vibration,
                        title = stringResource(R.string.settings_touch_haptics_test),
                        subtitle = stringResource(R.string.settings_touch_haptics_test_desc),
                        actionIcon = Icons.Rounded.PlayArrow,
                        actionLabel = stringResource(R.string.settings_action_test),
                        onClick = {
                            viewModel.testTouchHaptics(
                                strengthPercent = uiState.touchHapticsStrength,
                                preset = uiState.touchHapticsPreset
                            )
                        },
                        helpText = stringResource(R.string.settings_help_touch_haptics_test)
                    )
                }
            }
            row(
                "gyro-mode",
                searchAs(
                    R.string.settings_gyro_mode, R.string.settings_help_gyro_mode,
                    R.string.settings_gyro_off, R.string.settings_gyro_aim, R.string.settings_gyro_steering
                )
            ) {
                ChoiceSection(
                    title = stringResource(R.string.settings_gyro_mode),
                    options = gyroModeOptions(),
                    selectedValue = uiState.gyroMode,
                    onSelect = viewModel::setGyroMode,
                    helpText = stringResource(R.string.settings_help_gyro_mode),
                    onResetToDefault = { viewModel.setGyroMode(defaults.gyroMode) }
                )
            }
            shownIf(
                uiState.gyroMode != AppPreferences.GYRO_MODE_OFF &&
                    !AndroidGyroscopeInput.isModeAvailable(context, uiState.gyroMode),
                by = "gyro-mode"
            ) {
                row("gyro-unavailable") {
                    SettingsInlineNote(text = stringResource(R.string.settings_gyro_unavailable))
                }
            }
            shownIf(uiState.gyroMode != AppPreferences.GYRO_MODE_OFF, by = "gyro-mode") {
                row("gyro-sensitivity", searchAs(R.string.settings_gyro_sensitivity, R.string.settings_help_gyro_sensitivity)) {
                    SliderItem(
                        icon = Icons.Rounded.ScreenRotation,
                        title = stringResource(R.string.settings_gyro_sensitivity),
                        subtitle = "${uiState.gyroSensitivity}%",
                        valueLabel = { "${it.roundToInt()}%" },
                        value = uiState.gyroSensitivity.toFloat(),
                        range = 25f..300f,
                        steps = 10,
                        onValueChange = { viewModel.setGyroSensitivity(it.roundToInt()) },
                        helpText = stringResource(R.string.settings_help_gyro_sensitivity),
                        onResetToDefault = { viewModel.setGyroSensitivity(defaults.gyroSensitivity) }
                    )
                }
                row("gyro-smoothing", searchAs(R.string.settings_gyro_smoothing, R.string.settings_help_gyro_smoothing)) {
                    SliderItem(
                        icon = Icons.Rounded.Tune,
                        title = stringResource(R.string.settings_gyro_smoothing),
                        subtitle = "${uiState.gyroSmoothing}%",
                        valueLabel = { "${it.roundToInt()}%" },
                        value = uiState.gyroSmoothing.toFloat(),
                        range = 0f..90f,
                        steps = 8,
                        onValueChange = { viewModel.setGyroSmoothing(it.roundToInt()) },
                        helpText = stringResource(R.string.settings_help_gyro_smoothing),
                        onResetToDefault = { viewModel.setGyroSmoothing(defaults.gyroSmoothing) }
                    )
                }
                row(
                    "gyro-invert-x",
                    searchAs(
                        R.string.settings_gyro_invert_x, R.string.settings_gyro_invert_x_desc,
                        R.string.settings_help_gyro_invert_x
                    )
                ) {
                    ToggleItem(
                        icon = Icons.Rounded.SwapHoriz,
                        title = stringResource(R.string.settings_gyro_invert_x),
                        subtitle = stringResource(R.string.settings_gyro_invert_x_desc),
                        checked = uiState.gyroInvertX,
                        onCheckedChange = viewModel::setGyroInvertX,
                        helpText = stringResource(R.string.settings_help_gyro_invert_x),
                        onResetToDefault = { viewModel.setGyroInvertX(defaults.gyroInvertX) }
                    )
                }
                shownIf(uiState.gyroMode == AppPreferences.GYRO_MODE_AIM, by = "gyro-mode") {
                    row(
                        "gyro-invert-y",
                        searchAs(
                            R.string.settings_gyro_invert_y, R.string.settings_gyro_invert_y_desc,
                            R.string.settings_help_gyro_invert_y
                        )
                    ) {
                        ToggleItem(
                            icon = Icons.Rounded.SwapVert,
                            title = stringResource(R.string.settings_gyro_invert_y),
                            subtitle = stringResource(R.string.settings_gyro_invert_y_desc),
                            checked = uiState.gyroInvertY,
                            onCheckedChange = viewModel::setGyroInvertY,
                            helpText = stringResource(R.string.settings_help_gyro_invert_y),
                            onResetToDefault = { viewModel.setGyroInvertY(defaults.gyroInvertY) }
                        )
                    }
                }
            }
            row(
                "left-stick-sensitivity",
                searchAs(
                    R.string.settings_left_stick_sensitivity, R.string.settings_help_left_stick_sensitivity
                )
            ) {
                SliderItem(
                    icon = Icons.Rounded.Gamepad,
                    title = stringResource(R.string.settings_left_stick_sensitivity),
                    subtitle = "${uiState.leftStickSensitivity}%",
                    value = uiState.leftStickSensitivity.toFloat(),
                    range = 50f..200f,
                    steps = 14,
                    onValueChange = { viewModel.setLeftStickSensitivity(it.toInt()) },
                    helpText = stringResource(R.string.settings_help_left_stick_sensitivity),
                    onResetToDefault = { viewModel.setLeftStickSensitivity(overlayDefaults.leftStickSensitivity) }
                )
            }
            row(
                "right-stick-sensitivity",
                searchAs(
                    R.string.settings_right_stick_sensitivity,
                    R.string.settings_help_right_stick_sensitivity
                )
            ) {
                SliderItem(
                    icon = Icons.Rounded.Gamepad,
                    title = stringResource(R.string.settings_right_stick_sensitivity),
                    subtitle = "${uiState.rightStickSensitivity}%",
                    value = uiState.rightStickSensitivity.toFloat(),
                    range = 50f..200f,
                    steps = 14,
                    onValueChange = { viewModel.setRightStickSensitivity(it.toInt()) },
                    helpText = stringResource(R.string.settings_help_right_stick_sensitivity),
                    onResetToDefault = { viewModel.setRightStickSensitivity(overlayDefaults.rightStickSensitivity) }
                )
            }
            row(
                "invert-left-stick",
                searchAs(
                    R.string.settings_invert_left_stick, R.string.settings_invert_left_stick_desc,
                    R.string.settings_help_invert_left_stick
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Gamepad,
                    title = stringResource(R.string.settings_invert_left_stick),
                    subtitle = stringResource(R.string.settings_invert_left_stick_desc),
                    checked = uiState.invertLeftStick,
                    onCheckedChange = viewModel::setInvertLeftStick,
                    helpText = stringResource(R.string.settings_help_invert_left_stick),
                    onResetToDefault = { viewModel.setInvertLeftStick(false) }
                )
            }
            row(
                "invert-left-stick-horizontal",
                searchAs(
                    R.string.settings_invert_left_stick_horizontal,
                    R.string.settings_invert_left_stick_horizontal_desc,
                    R.string.settings_help_invert_left_stick_horizontal
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Gamepad,
                    title = stringResource(R.string.settings_invert_left_stick_horizontal),
                    subtitle = stringResource(R.string.settings_invert_left_stick_horizontal_desc),
                    checked = uiState.invertLeftStickHorizontal,
                    onCheckedChange = viewModel::setInvertLeftStickHorizontal,
                    helpText = stringResource(R.string.settings_help_invert_left_stick_horizontal),
                    onResetToDefault = { viewModel.setInvertLeftStickHorizontal(false) }
                )
            }
            row(
                "invert-right-stick",
                searchAs(
                    R.string.settings_invert_right_stick, R.string.settings_invert_right_stick_desc,
                    R.string.settings_help_invert_right_stick
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Gamepad,
                    title = stringResource(R.string.settings_invert_right_stick),
                    subtitle = stringResource(R.string.settings_invert_right_stick_desc),
                    checked = uiState.invertRightStick,
                    onCheckedChange = viewModel::setInvertRightStick,
                    helpText = stringResource(R.string.settings_help_invert_right_stick),
                    onResetToDefault = { viewModel.setInvertRightStick(false) }
                )
            }
            row(
                "invert-right-stick-horizontal",
                searchAs(
                    R.string.settings_invert_right_stick_horizontal,
                    R.string.settings_invert_right_stick_horizontal_desc,
                    R.string.settings_help_invert_right_stick_horizontal
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Gamepad,
                    title = stringResource(R.string.settings_invert_right_stick_horizontal),
                    subtitle = stringResource(R.string.settings_invert_right_stick_horizontal_desc),
                    checked = uiState.invertRightStickHorizontal,
                    onCheckedChange = viewModel::setInvertRightStickHorizontal,
                    helpText = stringResource(R.string.settings_help_invert_right_stick_horizontal),
                    onResetToDefault = { viewModel.setInvertRightStickHorizontal(false) }
                )
            }
        }
    }
    section("gamepad-section", R.string.settings_gamepad_section) {
        with(env) {
            row(
                "gamepad-mode",
                searchAs(
                    R.string.settings_gamepad_mode, R.string.settings_gamepad_mode_replace_touch,
                    R.string.settings_gamepad_mode_touch_plus_gamepad, R.string.settings_help_gamepad_mode
                )
            ) {
                ChoiceSection(
                    title = stringResource(R.string.settings_gamepad_mode),
                    options = listOf(
                        1 to stringResource(R.string.settings_gamepad_mode_replace_touch),
                        0 to stringResource(R.string.settings_gamepad_mode_touch_plus_gamepad)
                    ),
                    selectedValue = if (uiState.enableAutoGamepad) 1 else 0,
                    onSelect = { viewModel.setEnableAutoGamepad(it == 1) },
                    helpText = stringResource(R.string.settings_help_gamepad_mode),
                    onResetToDefault = { viewModel.setEnableAutoGamepad(defaults.enableAutoGamepad) }
                )
            }
            row("gamepad-mode-desc") {
                SettingsInlineNote(text = stringResource(R.string.settings_gamepad_mode_desc))
            }
            row(
                "gamepad-external-player-one",
                searchAs(
                    R.string.settings_gamepad_external_player_one,
                    R.string.settings_gamepad_external_player_one_desc,
                    R.string.settings_help_gamepad_external_player_one
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.SwapHoriz,
                    title = stringResource(R.string.settings_gamepad_external_player_one),
                    subtitle = stringResource(R.string.settings_gamepad_external_player_one_desc),
                    checked = uiState.preferExternalGamepadPlayerOne,
                    onCheckedChange = viewModel::setPreferExternalGamepadPlayerOne,
                    helpText = stringResource(R.string.settings_help_gamepad_external_player_one),
                    onResetToDefault = {
                        viewModel.setPreferExternalGamepadPlayerOne(
                            defaults.preferExternalGamepadPlayerOne
                        )
                    }
                )
            }
            row(
                "gamepad-assignment-title",
                searchAs(
                    R.string.settings_gamepad_assignment_title, R.string.settings_gamepad_assignment_auto,
                    R.string.settings_gamepad_assignment_custom, R.string.settings_help_gamepad_assignment
                )
            ) {
                SettingsItem(
                    icon = Icons.Rounded.Gamepad,
                    label = stringResource(R.string.settings_gamepad_assignment_title),
                    value = if (
                        gamepadDeviceAssignments.isEmpty() &&
                        ignoredGamepadDevices.isEmpty()
                    ) {
                        stringResource(R.string.settings_gamepad_assignment_auto)
                    } else {
                        stringResource(R.string.settings_gamepad_assignment_custom)
                    },
                    onClick = onOpenGamepadAssignment,
                    helpText = stringResource(R.string.settings_help_gamepad_assignment)
                )
            }
            row(
                "gamepad-hide-overlay",
                searchAs(
                    R.string.settings_gamepad_hide_overlay, R.string.settings_gamepad_hide_overlay_desc,
                    R.string.settings_help_hide_overlay_on_gamepad
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Visibility,
                    title = stringResource(R.string.settings_gamepad_hide_overlay),
                    subtitle = stringResource(R.string.settings_gamepad_hide_overlay_desc),
                    checked = uiState.hideOverlayOnGamepad,
                    onCheckedChange = viewModel::setHideOverlayOnGamepad,
                    helpText = stringResource(R.string.settings_help_hide_overlay_on_gamepad),
                    onResetToDefault = { viewModel.setHideOverlayOnGamepad(overlayDefaults.hideOverlayOnGamepad) }
                )
            }
            row(
                "fast-control-response",
                searchAs(
                    R.string.settings_fast_control_response, R.string.settings_fast_control_response_desc,
                    R.string.settings_help_fast_control_response
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Bolt,
                    title = stringResource(R.string.settings_fast_control_response),
                    subtitle = stringResource(R.string.settings_fast_control_response_desc),
                    checked = uiState.fastControlResponse,
                    onCheckedChange = viewModel::setFastControlResponse,
                    helpText = stringResource(R.string.settings_help_fast_control_response),
                    onResetToDefault = { viewModel.setFastControlResponse(overlayDefaults.fastControlResponse) }
                )
            }
            row(
                "gamepad-button-haptics",
                searchAs(
                    R.string.settings_gamepad_button_haptics, R.string.settings_gamepad_button_haptics_desc,
                    R.string.settings_help_gamepad_button_haptics
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Vibration,
                    title = stringResource(R.string.settings_gamepad_button_haptics),
                    subtitle = stringResource(R.string.settings_gamepad_button_haptics_desc),
                    checked = uiState.gamepadButtonHaptics,
                    onCheckedChange = viewModel::setGamepadButtonHaptics,
                    helpText = stringResource(R.string.settings_help_gamepad_button_haptics),
                    onResetToDefault = { viewModel.setGamepadButtonHaptics(defaults.gamepadButtonHaptics) }
                )
            }
            row(
                "gamepad-stick-deadzone",
                searchAs(
                    R.string.settings_gamepad_stick_deadzone, R.string.settings_help_gamepad_stick_deadzone
                )
            ) {
                SliderItem(
                    icon = Icons.Rounded.Tune,
                    title = stringResource(R.string.settings_gamepad_stick_deadzone),
                    subtitle = "${uiState.gamepadStickDeadzone}%",
                    value = uiState.gamepadStickDeadzone.toFloat(),
                    range = 0f..35f,
                    steps = 6,
                    onValueChange = { viewModel.setGamepadStickDeadzone(it.toInt()) },
                    helpText = stringResource(R.string.settings_help_gamepad_stick_deadzone),
                    onResetToDefault = { viewModel.setGamepadStickDeadzone(defaults.gamepadStickDeadzone) }
                )
            }
            row(
                "gamepad-left-stick-sensitivity",
                searchAs(
                    R.string.settings_gamepad_left_stick_sensitivity,
                    R.string.settings_help_gamepad_left_stick_sensitivity
                )
            ) {
                SliderItem(
                    icon = Icons.Rounded.Gamepad,
                    title = stringResource(R.string.settings_gamepad_left_stick_sensitivity),
                    subtitle = "${uiState.gamepadLeftStickSensitivity}%",
                    value = uiState.gamepadLeftStickSensitivity.toFloat(),
                    range = 50f..200f,
                    steps = 14,
                    onValueChange = { viewModel.setGamepadLeftStickSensitivity(it.toInt()) },
                    helpText = stringResource(R.string.settings_help_gamepad_left_stick_sensitivity),
                    onResetToDefault = { viewModel.setGamepadLeftStickSensitivity(defaults.gamepadLeftStickSensitivity) }
                )
            }
            row(
                "gamepad-right-stick-sensitivity",
                searchAs(
                    R.string.settings_gamepad_right_stick_sensitivity,
                    R.string.settings_help_gamepad_right_stick_sensitivity
                )
            ) {
                SliderItem(
                    icon = Icons.Rounded.Gamepad,
                    title = stringResource(R.string.settings_gamepad_right_stick_sensitivity),
                    subtitle = "${uiState.gamepadRightStickSensitivity}%",
                    value = uiState.gamepadRightStickSensitivity.toFloat(),
                    range = 50f..200f,
                    steps = 14,
                    onValueChange = { viewModel.setGamepadRightStickSensitivity(it.toInt()) },
                    helpText = stringResource(R.string.settings_help_gamepad_right_stick_sensitivity),
                    onResetToDefault = { viewModel.setGamepadRightStickSensitivity(defaults.gamepadRightStickSensitivity) }
                )
            }
            row("gamepad-left-stick-negative-deadzone", searchAs(R.string.settings_gamepad_left_stick_negative_deadzone)) {
                SliderItem(
                    icon = Icons.Rounded.Tune,
                    title = stringResource(R.string.settings_gamepad_left_stick_negative_deadzone),
                    subtitle = "${uiState.gamepadLeftStickNegativeDeadzone}%",
                    value = uiState.gamepadLeftStickNegativeDeadzone.toFloat(),
                    range = 0f..AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX.toFloat(),
                    steps = AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX - 1,
                    onValueChange = { viewModel.setGamepadLeftStickNegativeDeadzone(it.toInt()) },
                    helpText = stringResource(R.string.settings_help_gamepad_stick_negative_deadzone),
                    onResetToDefault = { viewModel.setGamepadLeftStickNegativeDeadzone(defaults.gamepadLeftStickNegativeDeadzone) }
                )
            }
            row("gamepad-right-stick-negative-deadzone", searchAs(R.string.settings_gamepad_right_stick_negative_deadzone)) {
                SliderItem(
                    icon = Icons.Rounded.Tune,
                    title = stringResource(R.string.settings_gamepad_right_stick_negative_deadzone),
                    subtitle = "${uiState.gamepadRightStickNegativeDeadzone}%",
                    value = uiState.gamepadRightStickNegativeDeadzone.toFloat(),
                    range = 0f..AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX.toFloat(),
                    steps = AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX - 1,
                    onValueChange = { viewModel.setGamepadRightStickNegativeDeadzone(it.toInt()) },
                    helpText = stringResource(R.string.settings_help_gamepad_stick_negative_deadzone),
                    onResetToDefault = { viewModel.setGamepadRightStickNegativeDeadzone(defaults.gamepadRightStickNegativeDeadzone) }
                )
            }
            row("gamepad-left-stick-anti-deadzone", searchAs(R.string.settings_gamepad_left_stick_anti_deadzone)) {
                SliderItem(
                    icon = Icons.Rounded.Tune,
                    title = stringResource(R.string.settings_gamepad_left_stick_anti_deadzone),
                    subtitle = "${uiState.gamepadLeftStickAntiDeadzone}%",
                    value = uiState.gamepadLeftStickAntiDeadzone.toFloat(),
                    range = 0f..AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX.toFloat(),
                    steps = AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX - 1,
                    onValueChange = { viewModel.setGamepadLeftStickAntiDeadzone(it.toInt()) },
                    helpText = stringResource(R.string.settings_help_gamepad_stick_anti_deadzone),
                    onResetToDefault = { viewModel.setGamepadLeftStickAntiDeadzone(defaults.gamepadLeftStickAntiDeadzone) }
                )
            }
            row("gamepad-right-stick-anti-deadzone", searchAs(R.string.settings_gamepad_right_stick_anti_deadzone)) {
                SliderItem(
                    icon = Icons.Rounded.Tune,
                    title = stringResource(R.string.settings_gamepad_right_stick_anti_deadzone),
                    subtitle = "${uiState.gamepadRightStickAntiDeadzone}%",
                    value = uiState.gamepadRightStickAntiDeadzone.toFloat(),
                    range = 0f..AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX.toFloat(),
                    steps = AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX - 1,
                    onValueChange = { viewModel.setGamepadRightStickAntiDeadzone(it.toInt()) },
                    helpText = stringResource(R.string.settings_help_gamepad_stick_anti_deadzone),
                    onResetToDefault = { viewModel.setGamepadRightStickAntiDeadzone(defaults.gamepadRightStickAntiDeadzone) }
                )
            }
            row("gamepad-left-stick-curve", searchAs(R.string.settings_gamepad_left_stick_curve)) {
                SliderItem(
                    icon = Icons.Rounded.Gamepad,
                    title = stringResource(R.string.settings_gamepad_left_stick_curve),
                    subtitle = "${uiState.gamepadLeftStickCurve}%",
                    value = uiState.gamepadLeftStickCurve.toFloat(),
                    range = AppPreferences.GAMEPAD_STICK_CURVE_MIN.toFloat()..AppPreferences.GAMEPAD_STICK_CURVE_MAX.toFloat(),
                    steps = AppPreferences.GAMEPAD_STICK_CURVE_MAX - AppPreferences.GAMEPAD_STICK_CURVE_MIN - 1,
                    onValueChange = { viewModel.setGamepadLeftStickCurve(it.toInt()) },
                    helpText = stringResource(R.string.settings_help_gamepad_stick_curve),
                    onResetToDefault = { viewModel.setGamepadLeftStickCurve(defaults.gamepadLeftStickCurve) }
                )
            }
            row("gamepad-right-stick-curve", searchAs(R.string.settings_gamepad_right_stick_curve)) {
                SliderItem(
                    icon = Icons.Rounded.Gamepad,
                    title = stringResource(R.string.settings_gamepad_right_stick_curve),
                    subtitle = "${uiState.gamepadRightStickCurve}%",
                    value = uiState.gamepadRightStickCurve.toFloat(),
                    range = AppPreferences.GAMEPAD_STICK_CURVE_MIN.toFloat()..AppPreferences.GAMEPAD_STICK_CURVE_MAX.toFloat(),
                    steps = AppPreferences.GAMEPAD_STICK_CURVE_MAX - AppPreferences.GAMEPAD_STICK_CURVE_MIN - 1,
                    onValueChange = { viewModel.setGamepadRightStickCurve(it.toInt()) },
                    helpText = stringResource(R.string.settings_help_gamepad_stick_curve),
                    onResetToDefault = { viewModel.setGamepadRightStickCurve(defaults.gamepadRightStickCurve) }
                )
            }
        }
    }
    section("gamepad-mapping-title", R.string.settings_gamepad_mapping_title) {
        with(env) {
            row("gamepad-player") {
                FadingLazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .tvFocusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 4.dp)
                ) {
                    items(listOf(0)) { padIndex ->
                        val interactionSource = remember { MutableInteractionSource() }
                        FilterChip(
                            shape = neonChipShape(),
                            selected = selectedGamepadPadIndex == padIndex,
                            onClick = { selectedGamepadPadIndex = padIndex },
                            interactionSource = interactionSource,
                            colors = premiumFilterChipColors(),
                            label = { Text(gamepadPlayerLabel(padIndex)) }
                        )
                    }
                }
            }
            row("gamepad-mapping-player-connected") {
                val connectedControllerName = GamepadManager.connectedControllerName(selectedGamepadPadIndex)
                SettingsInlineNote(
                    text = connectedControllerName?.let {
                        stringResource(
                            R.string.settings_gamepad_mapping_player_connected,
                            gamepadPlayerLabel(selectedGamepadPadIndex),
                            it
                        )
                    } ?: stringResource(
                        R.string.settings_gamepad_mapping_player_disconnected,
                        gamepadPlayerLabel(selectedGamepadPadIndex)
                    )
                )
            }
            row(
                "gamepad-bindings",
                searchAs(
                    R.string.settings_gamepad_mapping_title, R.string.settings_gamepad_action_cross,
                    R.string.settings_gamepad_action_circle, R.string.settings_gamepad_action_square,
                    R.string.settings_gamepad_action_triangle, R.string.settings_gamepad_action_l1,
                    R.string.settings_gamepad_action_r1, R.string.settings_gamepad_action_select,
                    R.string.settings_gamepad_action_start,
                    R.string.settings_gamepad_action_left_input_toggle, R.string.controls_action_walk,
                    R.string.settings_gamepad_action_dpad_up, R.string.settings_gamepad_action_dpad_down,
                    R.string.settings_gamepad_action_dpad_left, R.string.settings_gamepad_action_dpad_right,
                    R.string.settings_gamepad_action_left_stick_up,
                    R.string.settings_gamepad_action_left_stick_down,
                    R.string.settings_gamepad_action_left_stick_left,
                    R.string.settings_gamepad_action_left_stick_right,
                    R.string.settings_gamepad_action_right_stick_up,
                    R.string.settings_gamepad_action_right_stick_down,
                    R.string.settings_gamepad_action_right_stick_left,
                    R.string.settings_gamepad_action_right_stick_right
                )
            ) {
                val selectedBindings = uiState.gamepadBindingsByPad[selectedGamepadPadIndex].orEmpty()
                for (action in gamepadActions) {
                    val isCustomBinding = selectedBindings.containsKey(action.id)
                    GamepadBindingRow(
                        title = gamepadActionLabel(action.id),
                        value = GamepadManager.bindingLabel(selectedGamepadPadIndex, action.id, selectedBindings)
                            ?: stringResource(R.string.settings_not_set),
                        autoLabel = if (isCustomBinding || action.defaultKeyCodes.isEmpty()) null else {
                            stringResource(R.string.settings_gamepad_mapping_auto_format)
                        },
                        onBindClick = { onRequestGamepadBinding(selectedGamepadPadIndex, action.id) },
                        onClearClick = if (isCustomBinding) {
                            { viewModel.clearGamepadBinding(selectedGamepadPadIndex, action.id) }
                        } else {
                            null
                        }
                    )
                }
            }
            row(
                "gamepad-mapping-reset-title",
                searchAs(
                    R.string.settings_gamepad_mapping_reset_title,
                    R.string.settings_gamepad_mapping_reset_desc
                )
            ) {
                SettingsItem(
                    icon = Icons.Rounded.SettingsSuggest,
                    label = stringResource(R.string.settings_gamepad_mapping_reset_title),
                    value = stringResource(R.string.settings_gamepad_mapping_reset_desc),
                    onClick = { viewModel.resetGamepadBindingsForPad(selectedGamepadPadIndex) }
                )
            }
        }
    }
    block(
        "ControlsRemapSettingsSection",
        searchAs(
            R.string.controls_remap_title, R.string.controls_remap_section, R.string.controls_remap_desc,
            R.string.controls_remap_help
        ),
        searchAs(
            R.string.controls_hotkeys, R.string.controls_hotkeys_desc, R.string.controls_hotkeys_help
        ),
        searchAs(R.string.controls_hotkeys_configure, R.string.controls_hotkeys_configure_desc),
        searchAs(
            R.string.controls_floating_left_stick, R.string.controls_floating_stick_desc,
            R.string.help_input_floating_left_stick
        ),
        searchAs(
            R.string.controls_floating_right_stick, R.string.controls_floating_stick_desc,
            R.string.help_input_floating_right_stick
        ),
        searchAs(R.string.controls_touch_stick_deadzone, R.string.controls_touch_stick_deadzone_help),
        searchAs(
            R.string.controls_touch_stick_response, R.string.controls_touch_stick_response_linear,
            R.string.controls_touch_stick_response_precise, R.string.controls_touch_stick_response_fast,
            R.string.controls_touch_stick_response_help
        ),
        searchAs(
            R.string.controls_touch_stick_snap8, R.string.controls_touch_stick_snap8_desc,
            R.string.help_input_touch_stick_snap8
        ),
        searchAs(R.string.controls_overlay_auto_dim, R.string.controls_overlay_auto_dim_help),
        searchAs(R.string.controls_overlay_dim_opacity, R.string.help_input_overlay_dim_opacity)
    ) {
        ControlsRemapSettingsSection()
    }
    block(
        "GlobalKeyboardMouseSettingsSection",
        searchAs(
            R.string.settings_keyboard_input, R.string.settings_keyboard_mouse_section,
            R.string.settings_keyboard_input_desc, R.string.help_input_keyboard_input
        ),
        searchAs(R.string.settings_keyboard_target_player, R.string.help_input_keyboard_player),
        searchAs(R.string.settings_keyboard_mapping_title, R.string.settings_keyboard_mapping_desc),
        searchAs(
            R.string.settings_mouse_input, R.string.settings_mouse_input_desc,
            R.string.help_input_mouse_input
        ),
        searchAs(R.string.settings_mouse_target_player, R.string.help_input_mouse_player),
        searchAs(R.string.settings_mouse_mapping_title, R.string.settings_mouse_mapping_desc),
        searchAs(
            R.string.settings_mouse_capture, R.string.settings_mouse_capture_desc,
            R.string.help_input_mouse_capture
        ),
        searchAs(
            R.string.settings_mouse_left_handed, R.string.settings_mouse_left_handed_desc,
            R.string.help_input_mouse_left_handed
        ),
        searchAs(R.string.settings_mouse_wheel, R.string.help_input_mouse_wheel),
        searchAs(R.string.settings_mouse_wheel_pulse, R.string.help_input_mouse_wheel_pulse),
        searchAs(
            R.string.settings_mouse_aim_mode, R.string.settings_mouse_aim_mode_desc,
            R.string.settings_mouse_aim_left_stick, R.string.settings_mouse_aim_right_stick
        ),
        searchAs(R.string.settings_mouse_sensitivity, R.string.help_input_mouse_sensitivity),
        searchAs(
            R.string.settings_mouse_vertical_sensitivity, R.string.help_input_mouse_vertical_sensitivity
        ),
        searchAs(R.string.settings_mouse_smoothing, R.string.help_input_mouse_smoothing),
        searchAs(R.string.settings_mouse_deadzone, R.string.help_input_mouse_deadzone),
        searchAs(
            R.string.settings_mouse_invert_x, R.string.settings_mouse_invert_x_desc,
            R.string.help_input_mouse_invert_x
        ),
        searchAs(
            R.string.settings_mouse_invert_y, R.string.settings_mouse_invert_y_desc,
            R.string.help_input_mouse_invert_y
        ),
        searchAs(
            R.string.settings_keyboard_mouse_mapping_reset_title,
            R.string.settings_keyboard_mouse_mapping_reset_desc
        )
    ) {
        GlobalKeyboardMouseSettingsSection()
    }
    section("core-input", R.string.settings_core_input) {
        with(env) {
            coreOptionRows(PpssppCoreOptions.controlsOptions())
        }
    }
}

private fun SettingsListBuilder<SettingsTabEnv>.libraryTab() {
    section("paths", R.string.settings_paths) {
        with(env) {
            row("game-path", searchAs(R.string.settings_game_path, R.string.settings_help_game_path)) {
                val gameDisplayName = if (uiState.gamePaths.isEmpty()) {
                    notSetLabel
                } else {
                    stringResource(R.string.settings_game_folders_count, uiState.gamePaths.size)
                }
                SettingsItem(
                    icon = Icons.Rounded.FolderOpen,
                    label = stringResource(R.string.settings_game_path),
                    value = gameDisplayName,
                    onClick = launchGamePicker,
                    helpText = stringResource(R.string.settings_help_game_path)
                )
            }
            if (uiState.gamePaths.isNotEmpty()) {
                row("game-folders-remove") {
                    uiState.gamePaths.forEach { path ->
                        SettingsItem(
                            icon = Icons.Rounded.DeleteOutline,
                            label = DocumentPathResolver.getFallbackDisplayName(path),
                            value = stringResource(R.string.game_folders_remove),
                            onClick = { viewModel.removeGamePath(path) }
                        )
                    }
                }
            }
            row(
                "emulator-data-location-title",
                searchAs(R.string.emulator_data_location_title, R.string.emulator_data_location_description)
            ) {
                val uiState = uiState
                val emulatorDataDisplayName = when {
                    uiState.emulatorDataPath.isNullOrBlank() -> stringResource(
                        R.string.emulator_data_location_internal
                    )
                    uiState.sdCardDataPath != null && uiState.emulatorDataPath == uiState.sdCardDataPath -> {
                        stringResource(R.string.emulator_data_location_sd_card)
                    }
                    else -> DocumentPathResolver.getFallbackDisplayName(uiState.emulatorDataPath)
                }
                SettingsItem(
                    icon = Icons.Rounded.SaveAs,
                    label = stringResource(R.string.emulator_data_location_title),
                    value = emulatorDataDisplayName,
                    onClick = openEmulatorDataLocationDialog,
                    helpText = stringResource(R.string.emulator_data_location_description)
                )
            }
            row("file-manager", searchAs(R.string.files_title, R.string.files_desc, R.string.files_help)) {
                SettingsItem(
                    icon = Icons.Rounded.FolderCopy,
                    label = stringResource(R.string.files_title),
                    value = stringResource(R.string.files_desc),
                    onClick = { onOpenFileManager?.invoke() },
                    helpText = stringResource(R.string.files_help)
                )
            }
        }
    }
    section("covers-tab", R.string.settings_covers_tab) {
        with(env) {
            row(
                "cover-art-style",
                searchAs(
                    R.string.settings_cover_art_style, R.string.settings_cover_art_style_3d,
                    R.string.settings_cover_art_style_off, R.string.settings_cover_art_style_flat,
                    R.string.settings_help_cover_art_style
                )
            ) {
                ChoiceSection(
                    title = stringResource(R.string.settings_cover_art_style),
                    options = listOf(
                        AppPreferences.COVER_ART_STYLE_3D to stringResource(R.string.settings_cover_art_style_3d),
                        AppPreferences.COVER_ART_STYLE_DISABLED to stringResource(R.string.settings_cover_art_style_off),
                        AppPreferences.COVER_ART_STYLE_DEFAULT to stringResource(R.string.settings_cover_art_style_flat)
                    ),
                    selectedValue = uiState.coverArtStyle,
                    onSelect = viewModel::setCoverArtStyle,
                    helpText = stringResource(R.string.settings_help_cover_art_style),
                      onResetToDefault = { viewModel.setCoverArtStyle(AppPreferences.COVER_ART_STYLE_3D) }
                )
            }
            row("cover-download-url", searchAs(R.string.settings_cover_download_url)) {
                val builtInCoverSourceLabel = stringResource(R.string.settings_cover_download_url_builtin)
                val coverDownloadDisabledLabel = stringResource(R.string.settings_cover_download_url_disabled)
                val customCoverSourceLabel = stringResource(R.string.settings_cover_download_url_custom)
                val coverUrlDisplay = if (!uiState.coverDownloadBaseUrl.isNullOrBlank()) {
                    customCoverSourceLabel
                } else if (uiState.coverArtStyle == AppPreferences.COVER_ART_STYLE_DISABLED) {
                    coverDownloadDisabledLabel
                } else {
                    builtInCoverSourceLabel
                }
                SettingsItem(
                    icon = Icons.Rounded.Link,
                    label = stringResource(R.string.settings_cover_download_url),
                    value = coverUrlDisplay,
                    onClick = onOpenCoverUrlEditor
                )
            }
            row("clear-cover-cache", searchAs(R.string.settings_clear_cover_cache, R.string.settings_clear_cover_cache_desc)) {
                SettingsItem(
                    icon = Icons.Rounded.DeleteOutline,
                    label = stringResource(R.string.settings_clear_cover_cache),
                    value = stringResource(R.string.settings_clear_cover_cache_desc),
                    onClick = onClearCoverCache
                )
            }
            row("reset-custom-covers", searchAs(R.string.settings_reset_custom_covers, R.string.settings_reset_custom_covers_desc)) {
                SettingsItem(
                    icon = Icons.Rounded.Restore,
                    label = stringResource(R.string.settings_reset_custom_covers),
                    value = stringResource(R.string.settings_reset_custom_covers_desc),
                    onClick = onResetCustomCovers
                )
            }
        }
    }
    section("backup-section-title", R.string.settings_backup_section_title) {
        with(env) {
            row("backup-export-title", searchAs(R.string.settings_backup_export_title, R.string.settings_backup_export_desc)) {
                SettingsItem(
                    icon = Icons.Rounded.Save,
                    label = stringResource(R.string.settings_backup_export_title),
                    value = stringResource(R.string.settings_backup_export_desc),
                    onClick = launchSettingsBackupExport
                )
            }
            row("backup-restore-title", searchAs(R.string.settings_backup_restore_title, R.string.settings_backup_restore_desc)) {
                SettingsItem(
                    icon = Icons.Rounded.FolderOpen,
                    label = stringResource(R.string.settings_backup_restore_title),
                    value = stringResource(R.string.settings_backup_restore_desc),
                    onClick = launchSettingsBackupImport
                )
            }
            row("drive-title", searchAs(R.string.drive_title, R.string.drive_private)) {
                SettingsItem(
                    icon = Icons.Rounded.CloudSync,
                    label = stringResource(R.string.drive_title),
                    value = stringResource(R.string.drive_private),
                    onClick = launchCloudBackup
                )
            }
        }
    }
}

private fun SettingsListBuilder<SettingsTabEnv>.graphicsTab() {
    section("graphics-tab", R.string.settings_graphics_tab) {
        with(env) {
            row(
                "renderer",
                searchAs(
                    R.string.settings_renderer, R.string.settings_renderer_opengl,
                    R.string.settings_renderer_vulkan, R.string.settings_renderer_software,
                    R.string.settings_help_renderer
                )
            ) {
                ChoiceSection(
                    title = stringResource(R.string.settings_renderer),
                    options = listOf(
                        12 to stringResource(R.string.settings_renderer_opengl),
                        14 to stringResource(R.string.settings_renderer_vulkan),
                        13 to stringResource(R.string.settings_renderer_software)
                    ),
                    selectedValue = RendererDefaults.normalizeAndroidRenderer(uiState.renderer),
                    onSelect = viewModel::setRenderer,
                    helpText = stringResource(R.string.settings_help_renderer),
                    onResetToDefault = { viewModel.setRenderer(defaults.renderer) }
                )
            }
            if (customGpuDriversSupported) {
                row("gpu-driver-manager-title", searchAs(R.string.settings_gpu_driver_manager_title, R.string.settings_gpu_driver_system)) {
                    val driverState by viewModel.driverUiState.collectAsState()
                    val activeDriverName = driverState.customDriverPath
                        ?.takeIf { driverState.gpuDriverType == 1 }
                        ?.let { java.io.File(it).parentFile?.name ?: java.io.File(it).name }
                    SettingsItem(
                        icon = Icons.Rounded.Tune,
                        label = stringResource(R.string.settings_gpu_driver_manager_title),
                        value = activeDriverName ?: stringResource(R.string.settings_gpu_driver_system),
                        onClick = { onOpenGpuDriverManager?.invoke() },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    )
                }
            }
            row(
                "aspect-ratio",
                searchAs(
                    R.string.settings_aspect_ratio, R.string.settings_aspect_ratio_auto,
                    R.string.settings_aspect_ratio_43, R.string.settings_aspect_ratio_169,
                    R.string.settings_aspect_ratio_107, R.string.emulation_aspect_stretch,
                    R.string.settings_help_aspect_ratio
                )
            ) {
                ChoiceSection(
                    title = stringResource(R.string.settings_aspect_ratio),
                    options = listOf(
                        1 to stringResource(R.string.settings_aspect_ratio_auto),
                        2 to stringResource(R.string.settings_aspect_ratio_43),
                        3 to stringResource(R.string.settings_aspect_ratio_169),
                        4 to stringResource(R.string.settings_aspect_ratio_107),
                        0 to stringResource(R.string.emulation_aspect_stretch)
                    ),
                    selectedValue = uiState.aspectRatio,
                    onSelect = viewModel::setAspectRatio,
                    helpText = stringResource(R.string.settings_help_aspect_ratio),
                    onResetToDefault = { viewModel.setAspectRatio(defaults.aspectRatio) }
                )
            }
            row(
                "upscale",
                searchAs(
                    R.string.settings_upscale, R.string.settings_upscale_native,
                    R.string.settings_help_upscale
                )
            ) {
                // Internal resolution is the app-level "Image Quality"
                // setting. Exposing the raw core option here (1x, 2x, ...)
                // duplicated the setting under a different name than the
                // in-game menu / game manager, and persisted a global
                // core-option override that shadowed per-game values.
                ChoiceSection(
                    title = stringResource(R.string.settings_upscale),
                    options = buildUpscaleOptions(
                        stringResource(R.string.settings_upscale_native),
                        EmulatorBridge.getMaxUpscaleMultiplier(uiState.renderer)
                    ),
                    selectedValue = upscaleMultiplierKey(uiState.upscaleMultiplier),
                    onSelect = { key ->
                        viewModel.setUpscaleMultiplier(upscaleKeyToMultiplier(key))
                    },
                    helpText = stringResource(R.string.settings_help_upscale),
                    onResetToDefault = {
                        viewModel.setUpscaleMultiplier(defaults.upscaleMultiplier)
                    }
                )
            }
            row(
                "retroarch-shaders",
                searchAs(
                    R.string.settings_retroarch_shaders, R.string.settings_retroarch_shaders_desc,
                    R.string.settings_help_retroarch_shaders
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.AutoFixHigh,
                    title = stringResource(R.string.settings_retroarch_shaders),
                    subtitle = stringResource(R.string.settings_retroarch_shaders_desc),
                    checked = uiState.shaderChainEnabled,
                    onCheckedChange = viewModel::setShaderChainEnabled,
                    helpText = stringResource(R.string.settings_help_retroarch_shaders),
                    onResetToDefault = { viewModel.setShaderChainEnabled(false) }
                )
            }
            row("shader-preset", searchAs(R.string.settings_shader_preset, R.string.settings_help_shader_preset)) {
                ShaderPresetSelector(
                    title = stringResource(R.string.settings_shader_preset),
                    presets = uiState.shaderPresets,
                    selectedPath = uiState.shaderChainPreset,
                    onSelect = viewModel::setShaderChainPreset,
                    onRemove = viewModel::removeShaderPresets,
                    helpText = stringResource(R.string.settings_help_shader_preset)
                )
            }
            row(
                "ShaderPackDownloadItem",
                searchAs(
                    R.string.settings_shader_pack_download, R.string.settings_shader_pack_download_desc,
                    R.string.settings_shader_pack_installed
                )
            ) {
                ShaderPackDownloadItem(
                    installed = uiState.isShaderPackInstalled,
                    busy = uiState.isShaderPackBusy,
                    progress = uiState.shaderPackProgress,
                    onClick = viewModel::downloadOfficialShaderPack
                )
            }
            row("shader-pack-import", searchAs(R.string.settings_shader_pack_import, R.string.settings_shader_pack_import_desc)) {
                SettingsItem(
                    icon = Icons.Rounded.FolderOpen,
                    label = stringResource(R.string.settings_shader_pack_import),
                    value = stringResource(R.string.settings_shader_pack_import_desc),
                    onClick = launchShaderPackPicker
                )
            }
            coreOptionRows(PpssppCoreOptions.graphicsOptions(RendererDefaults.normalizeAndroidRenderer(uiState.renderer)))
        }
    }
}

private fun SettingsListBuilder<SettingsTabEnv>.emulationTab() {
    section("emulation-performance-stats", R.string.emulation_performance_stats) {
        with(env) {
            row(
                "show-fps",
                searchAs(
                    R.string.settings_show_fps, R.string.settings_show_fps_desc,
                    R.string.settings_help_show_fps
                )
            ) {
                ToggleItem(
                    icon = Icons.Rounded.Speed,
                    title = stringResource(R.string.settings_show_fps),
                    subtitle = stringResource(R.string.settings_show_fps_desc),
                    checked = uiState.showFps,
                    onCheckedChange = viewModel::setShowFps,
                    helpText = stringResource(R.string.settings_help_show_fps),
                    onResetToDefault = { viewModel.setShowFps(defaults.showFps) }
                )
            }
            row("frame-limit", searchAs(R.string.settings_frame_limit, R.string.settings_frame_limit_desc)) {
                ToggleItem(
                    icon = Icons.Rounded.FastForward,
                    title = stringResource(R.string.settings_frame_limit),
                    subtitle = stringResource(R.string.settings_frame_limit_desc),
                    checked = uiState.frameLimitEnabled,
                    onCheckedChange = viewModel::setFrameLimitEnabled,
                    helpText = stringResource(R.string.settings_frame_limit_desc),
                    onResetToDefault = { viewModel.setFrameLimitEnabled(defaults.frameLimitEnabled) }
                )
            }
            row("rewind", searchAs(R.string.settings_rewind, R.string.settings_rewind_desc)) {
                ToggleItem(
                    icon = Icons.Rounded.Restore,
                    title = stringResource(R.string.settings_rewind),
                    subtitle = stringResource(R.string.settings_rewind_desc),
                    checked = uiState.rewindEnabled,
                    onCheckedChange = viewModel::setRewindEnabled,
                    helpText = stringResource(R.string.settings_rewind_desc),
                    onResetToDefault = { viewModel.setRewindEnabled(defaults.rewindEnabled) }
                )
            }
            row(
                "target-fps",
                searchAs(
                    R.string.settings_target_fps, R.string.settings_aspect_ratio_auto,
                    R.string.settings_target_fps_desc
                )
            ) {
                ChoiceSection(
                    title = stringResource(R.string.settings_target_fps),
                    options = TARGET_FPS_CHOICES.map { fps ->
                        fps to if (fps == 0) {
                            stringResource(R.string.settings_aspect_ratio_auto)
                        } else {
                            stringResource(R.string.settings_fps_value, fps)
                        }
                    },
                    selectedValue = uiState.targetFps,
                    onSelect = viewModel::setTargetFps,
                    helpText = stringResource(R.string.settings_target_fps_desc),
                    onResetToDefault = { viewModel.setTargetFps(defaults.targetFps) }
                )
            }
            row(
                "fps-overlay-mode",
                searchAs(
                    R.string.settings_fps_overlay_mode, R.string.settings_fps_overlay_mode_simple,
                    R.string.settings_fps_overlay_mode_detailed, R.string.settings_help_fps_overlay_mode
                )
            ) {
                ChoiceSection(
                    title = stringResource(R.string.settings_fps_overlay_mode),
                    options = listOf(
                        FPS_OVERLAY_MODE_SIMPLE to stringResource(R.string.settings_fps_overlay_mode_simple),
                        FPS_OVERLAY_MODE_DETAILED to stringResource(R.string.settings_fps_overlay_mode_detailed)
                    ),
                    selectedValue = uiState.fpsOverlayMode,
                    onSelect = viewModel::setFpsOverlayMode,
                    helpText = stringResource(R.string.settings_help_fps_overlay_mode),
                    onResetToDefault = { viewModel.setFpsOverlayMode(defaults.fpsOverlayMode) }
                )
            }
            row(
                "fps-overlay-position",
                searchAs(
                    R.string.settings_fps_overlay_position, R.string.settings_help_fps_overlay_position,
                    R.string.settings_fps_overlay_corner_top_left,
                    R.string.settings_fps_overlay_corner_top_right,
                    R.string.settings_fps_overlay_corner_bottom_left,
                    R.string.settings_fps_overlay_corner_bottom_right
                )
            ) {
                ChoiceSection(
                    title = stringResource(R.string.settings_fps_overlay_position),
                    options = fpsOverlayCornerOptions(),
                    selectedValue = uiState.fpsOverlayCorner,
                    onSelect = viewModel::setFpsOverlayCorner,
                    helpText = stringResource(R.string.settings_help_fps_overlay_position),
                    onResetToDefault = { viewModel.setFpsOverlayCorner(defaults.fpsOverlayCorner) }
                )
            }
            row("fps-overlay-scale", searchAs(R.string.settings_fps_overlay_scale, R.string.settings_help_fps_overlay_scale)) {
                SliderItem(
                    icon = Icons.Rounded.FormatSize,
                    title = stringResource(R.string.settings_fps_overlay_scale),
                    subtitle = stringResource(R.string.settings_fps_overlay_scale_value, uiState.fpsOverlayScale),
                    value = uiState.fpsOverlayScale.toFloat(),
                    range = AppPreferences.MIN_FPS_OVERLAY_SCALE.toFloat()..AppPreferences.MAX_FPS_OVERLAY_SCALE.toFloat(),
                    steps = 24,
                    onValueChange = { viewModel.setFpsOverlayScale(it.toInt()) },
                    valueLabel = { "${it.toInt()}%" },
                    helpText = stringResource(R.string.settings_help_fps_overlay_scale),
                    onResetToDefault = { viewModel.setFpsOverlayScale(defaults.fpsOverlayScale) }
                )
            }
            shownIf(uiState.fpsOverlayMode == FPS_OVERLAY_MODE_DETAILED, by = "fps-overlay-mode") {
                row(
                    "fps-overlay-metrics",
                    searchAs(
                        R.string.settings_fps_overlay_metrics, R.string.settings_help_fps_overlay_metrics,
                        R.string.settings_fps_metric_version, R.string.settings_fps_metric_fps,
                        R.string.settings_fps_metric_speed, R.string.settings_fps_metric_renderer,
                        R.string.settings_fps_metric_frame_time, R.string.settings_fps_metric_resolution,
                        R.string.settings_fps_metric_host_cpu, R.string.settings_fps_metric_driver,
                        R.string.settings_fps_metric_audio
                    )
                ) {
                    BitmaskChoiceSection(
                        title = stringResource(R.string.settings_fps_overlay_metrics),
                        options = fpsOverlayMetricOptions(),
                        selectedMask = uiState.fpsOverlayMetrics,
                        onToggle = { metric ->
                            viewModel.setFpsOverlayMetrics(uiState.fpsOverlayMetrics xor metric)
                        },
                        helpText = stringResource(R.string.settings_help_fps_overlay_metrics),
                        onResetToDefault = { viewModel.setFpsOverlayMetrics(defaults.fpsOverlayMetrics) }
                    )
                }
            }
        }
    }
    block(
        "FirmwareSettingsSection",
        searchAs(
            R.string.settings_firmware_installed, R.string.settings_firmware_title,
            R.string.settings_help_firmware, R.string.settings_firmware_fonts_only
        ),
        searchAs(
            R.string.settings_firmware_ps1, R.string.settings_firmware_ps1_full,
            R.string.settings_firmware_ps1_discs, R.string.settings_help_firmware_ps1
        ),
        searchAs(R.string.settings_firmware_install, R.string.settings_firmware_install_desc),
        searchAs(R.string.settings_firmware_erase, R.string.settings_firmware_erase_desc)
    ) {
        FirmwareSettingsSection()
    }
    section("core-cpu", R.string.settings_core_cpu) {
        with(env) {
            coreOptionRows(PpssppCoreOptions.emulationOptions())
        }
    }
}

private fun SettingsListBuilder<SettingsTabEnv>.networkTab() {
    section("network-tab", R.string.settings_network_tab) {
        with(env) {
            coreOptionRows(PpssppCoreOptions.networkOptions())
        }
    }
}

private fun SettingsListBuilder<SettingsTabEnv>.dualScreenTab() {
    block(
        "SecondaryDisplay",
        searchAs(
            R.string.settings_dual_screen_gameplay, R.string.settings_dual_screen_tab,
            R.string.help_dual_show_game
        ),
        searchAs(R.string.dual_start_on_second, R.string.help_dual_start_on_second),
        searchAs(
            R.string.settings_companion_display_mode, R.string.settings_companion_display_mode_desc,
            R.string.help_dual_mode
        ),
        searchAs(
            R.string.settings_companion_show_performance, R.string.settings_companion_show_performance_desc
        ),
        searchAs(R.string.dual_keep_main_overlay, R.string.help_dual_keep_main_overlay),
        searchAs(R.string.dual_dim_after, R.string.dual_dim_never, R.string.help_dual_dim_after),
        searchAs(R.string.dual_touchpad_sensitivity, R.string.help_dual_touchpad_sensitivity)
    ) {
        val secondaryDisplay = secondaryDisplay
        if (secondaryDisplay != null) {
            SettingsSection(title = stringResource(R.string.settings_dual_screen_tab)) {
                SecondaryDisplaySettingsRows(secondaryDisplay, Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

private fun SettingsListBuilder<SettingsTabEnv>.proTab() {
    block(
        "ProSettingsTab",
        searchAs(
            R.string.settings_pro_title, R.string.settings_pro_included_title, R.string.settings_theme_pro
        ),
        searchAs(
            R.string.settings_pro_feature_crimson_title, R.string.settings_pro_feature_crimson_desc
        ),
        searchAs(
            R.string.settings_pro_feature_theme_manager_title,
            R.string.settings_pro_feature_theme_manager_desc
        ),
        searchAs(
            R.string.settings_pro_feature_controls_manager_title,
            R.string.settings_pro_feature_controls_manager_desc
        ),
        searchAs(R.string.settings_pro_feature_icon_title, R.string.settings_pro_feature_icon_desc),
        searchAs(
            R.string.settings_pro_feature_profile_title, R.string.settings_pro_feature_profile_desc
        ),
        searchAs(R.string.settings_pro_feature_stats_title, R.string.settings_pro_feature_stats_desc),
        searchAs(R.string.settings_pro_feature_card_title, R.string.settings_pro_feature_card_desc),
        searchAs(
            R.string.settings_pro_feature_support_title, R.string.settings_pro_feature_support_desc
        )
    ) {
        ProSettingsTab(
            uiState = uiState,
            onPurchase = { (context as? Activity)?.let { viewModel.purchasePro(it, source = "settings") } },
            onPurchaseTier = { tier ->
                (context as? Activity)?.let { activity ->
                    viewModel.purchasePro(activity, tier, "settings")
                }
            },
            onRestore = viewModel::restoreProPurchases,
            onApplyCrimson = { viewModel.setThemeMode(ThemeMode.PRO) }
        )
    }
}

private fun SettingsListBuilder<SettingsTabEnv>.aboutTab() {
    section("about", R.string.settings_about) {
        with(env) {
            row("version", searchAs(R.string.settings_version)) {
                SettingsItem(
                    icon = Icons.Rounded.Info,
                    label = stringResource(R.string.settings_version),
                    value = uiState.appVersion,
                    onClick = { }
                )
            }
            row("emulator-core", searchAs(R.string.settings_emulator_core)) {
                SettingsItem(
                    icon = Icons.Rounded.Memory,
                    label = stringResource(R.string.settings_emulator_core),
                      value = listOf(uiState.coreName, uiState.coreVersion)
                          .filter(String::isNotBlank).joinToString(" "),
                    onClick = { }
                )
            }
            row("about-app", searchAs(R.string.settings_about_app, R.string.settings_about_app_desc)) {
                AboutNote(
                    title = stringResource(R.string.settings_about_app),
                    body = stringResource(R.string.settings_about_app_desc)
                )
            }
            row("about-studio", searchAs(R.string.settings_about_studio, R.string.settings_about_studio_desc)) {
                AboutNote(
                    title = stringResource(R.string.settings_about_studio),
                    body = stringResource(R.string.settings_about_studio_desc)
                )
            }
            row(
                "about-website",
                searchAs(
                    R.string.settings_about_website, R.string.settings_about_website_desc,
                    R.string.settings_about_website_link, R.string.settings_about_website_url
                )
            ) {
                AboutNote(
                    title = stringResource(R.string.settings_about_website),
                    body = stringResource(R.string.settings_about_website_desc),
                    linkLabel = stringResource(R.string.settings_about_website_link),
                    linkUrl = stringResource(R.string.settings_about_website_url)
                )
            }
            row(
                "about-app-source",
                searchAs(
                    R.string.settings_about_app_source, R.string.settings_about_app_source_desc,
                    R.string.settings_about_app_source_link, R.string.settings_about_app_source_url
                )
            ) {
                AboutNote(
                    title = stringResource(R.string.settings_about_app_source),
                    body = stringResource(R.string.settings_about_app_source_desc),
                    linkLabel = stringResource(R.string.settings_about_app_source_link),
                    linkUrl = stringResource(R.string.settings_about_app_source_url)
                )
            }
            row(
                "about-core-source",
                searchAs(
                    R.string.settings_about_core_source, R.string.settings_about_core_source_desc,
                    R.string.settings_about_core_source_link, R.string.settings_about_core_source_url
                )
            ) {
                AboutNote(
                    title = stringResource(R.string.settings_about_core_source),
                    body = stringResource(R.string.settings_about_core_source_desc),
                    linkLabel = stringResource(R.string.settings_about_core_source_link),
                    linkUrl = stringResource(R.string.settings_about_core_source_url)
                )
            }
            row(
                "about-support-project",
                searchAs(
                    R.string.settings_about_support_project, R.string.settings_about_support_project_desc,
                    R.string.settings_about_support_project_link,
                    R.string.settings_about_support_project_url
                )
            ) {
                AboutNote(
                    title = stringResource(R.string.settings_about_support_project),
                    body = stringResource(R.string.settings_about_support_project_desc),
                    linkLabel = stringResource(R.string.settings_about_support_project_link),
                    linkUrl = stringResource(R.string.settings_about_support_project_url)
                )
            }
            row(
                "about-more-apps",
                searchAs(
                    R.string.settings_about_more_apps, R.string.settings_about_more_apps_desc,
                    R.string.settings_about_more_apps_link, R.string.settings_about_more_apps_url
                )
            ) {
                AboutNote(
                    title = stringResource(R.string.settings_about_more_apps),
                    body = stringResource(R.string.settings_about_more_apps_desc),
                    linkLabel = stringResource(R.string.settings_about_more_apps_link),
                    linkUrl = stringResource(R.string.settings_about_more_apps_url)
                )
            }
        }
    }
}

/** Every option of the PPSSPP core as a row of its own, found by its localized name. */
private fun SectionRows<SettingsTabEnv>.coreOptionRows(options: List<PpssppCoreOptions.Option>) {
    if (options.any { it.category == "network" }) {
        row("network-restart-lan-note") { CoreNetworkSettingsNote(options) }
    }
    for (option in options) {
        row(option.key, searchAs(option)) {
            CoreOptionSettingsRow(
                option = option,
                version = coreOptionsVersion,
                onValueChange = { key, value ->
                    NativeApp.setCoreOption(key, value)
                    coreOptionsVersion++
                }
            )
        }
    }
}
