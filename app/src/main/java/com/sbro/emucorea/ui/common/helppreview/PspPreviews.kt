// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.common.helppreview

import com.sbro.emucorea.R
import com.sbro.emucorea.core.PpssppCoreOptionLocalization
import com.sbro.emucorea.core.PpssppCoreOptions

/*
 * Previews for the PSP core options and the PSP-only app settings. Core options with named choices are
 * labelled with the two choices the picture shows, in the same localized words the option list uses;
 * switches say Off / On.
 */

private val OFF_ON = R.string.help_preview_off to R.string.help_preview_on

/** The localized labels of two choices of a core option, by their stored values. */
internal fun coreChoices(key: String, before: String, after: String) = PreviewLabelText { context ->
    val option = PpssppCoreOptions.option(key)
    if (option == null) {
        before to after
    } else {
        val text = PpssppCoreOptionLocalization.resolve(context, option)
        fun label(value: String) = text.choices.firstOrNull { it.value == value }?.label ?: value
        label(before) to label(after)
    }
}

/** Built-in scene effects for core options, labelled with the option's own choices. */
internal val pspKindPreviews: List<KindPreview> = listOf(
    KindPreview(R.string.settings_help_core_mulitsample_level, HelpPreviewKind.Fxaa,
        labelText = coreChoices("ppsspp_mulitsample_level", "Disabled", "x4")),
    KindPreview(R.string.settings_help_core_frameskip, HelpPreviewKind.FrameSkip,
        labelText = coreChoices("ppsspp_frameskip", "disabled", "4")),
    KindPreview(R.string.settings_help_core_texture_anisotropic_filtering, HelpPreviewKind.Anisotropic,
        labelText = coreChoices("ppsspp_texture_anisotropic_filtering", "disabled", "16x")),
    KindPreview(R.string.settings_help_core_texture_filtering, HelpPreviewKind.TextureFiltering,
        labelText = coreChoices("ppsspp_texture_filtering", "Nearest", "Linear")),
    KindPreview(R.string.settings_frame_limit_desc, HelpPreviewKind.FrameLimiter, OFF_ON)
)

internal val pspPreviews: List<Pair<Int, CustomPreview>> by lazy {
    val side = PreviewLayout.SideBySide
    fun scene(d: PreviewDrawer, labels: PreviewLabelText) = CustomPreview(d, usesScene = true, labelText = labels)
    fun sceneToggle(d: PreviewDrawer) = CustomPreview(d, usesScene = true, labels = OFF_ON)
    fun diagram(d: PreviewDrawer, labels: PreviewLabelText) = CustomPreview(d, layout = side, labelText = labels)
    fun diagramToggle(d: PreviewDrawer) = CustomPreview(d, layout = side, labels = OFF_ON)
    listOf(
        // System.
        R.string.settings_help_core_cpu_core to recompilerPreview(RecUnit.CPU, centered = true)
            .labeled(labels = null, labelText = coreChoices("ppsspp_cpu_core", "Interpreter", "JIT")),
        R.string.settings_help_core_fast_memory to fastmemPreview.labeled(labels = OFF_ON),
        R.string.settings_help_core_ignore_bad_memory_access to sceneToggle(pspBadMemoryDrawer),
        R.string.settings_help_core_io_timing_method to fastCdvd(centered = true)
            .labeled(labelText = coreChoices("ppsspp_io_timing_method", "Simulate UMD delays", "Fast")),
        R.string.settings_help_core_force_lag_sync to diagramToggle(pspLagSyncDrawer),
        R.string.settings_help_core_locked_cpu_speed to scene(pspCpuClockDrawer,
            coreChoices("ppsspp_locked_cpu_speed", "disabled", "333MHz")),
        R.string.settings_help_core_memstick_inserted to diagramToggle(pspMemstickInsertedDrawer),
        R.string.settings_help_core_memstick_size to diagram(pspMemstickSizeDrawer,
            coreChoices("ppsspp_memstick_size", "1", "16")),
        R.string.settings_help_core_cache_iso to diagramToggle(pspCacheIsoDrawer),
        R.string.settings_help_core_language to CustomPreview(pspLanguageDrawer, usesScene = true, layout = side,
            labelText = coreChoices("ppsspp_language", "English", "Japanese")),
        R.string.settings_help_core_psp_model to diagram(pspModelDrawer,
            coreChoices("ppsspp_psp_model", "psp_1000", "psp_2000_3000")),
        // Video.
        R.string.settings_help_core_cropto16x9 to sceneToggle(pspCrop169Drawer),
        R.string.settings_help_core_display_crop to scene(gfxDisplayCrop, coreChoices("ppsspp_display_crop", "0", "4")),
        R.string.settings_help_core_auto_frameskip to sceneToggle(pspAutoFrameskipDrawer),
        R.string.settings_help_core_frame_duplication to sceneToggle(pspFrameDuplicationDrawer),
        R.string.settings_help_core_detect_vsync_swap_interval to sceneToggle(pspDetectSwapDrawer),
        R.string.settings_help_core_inflight_frames to frameQueuePreview(1, 2, "17", "33")
            .labeled(labelText = coreChoices("ppsspp_inflight_frames", "No buffer", "Up to 1")),
        R.string.settings_help_core_skip_buffer_effects to sceneToggle(pspSkipBufferEffectsDrawer),
        R.string.settings_help_core_skip_gpu_readbacks to sceneToggle(gfxDownloadMode),
        R.string.settings_help_core_lower_resolution_for_effects to scene(pspLowerResEffectsDrawer,
            coreChoices("ppsspp_lower_resolution_for_effects", "disabled", "Balanced")),
        R.string.settings_help_core_gpu_hardware_transform to sceneToggle(pspHardwareTransformDrawer),
        R.string.settings_help_core_texture_scaling_type to diagram(pspTextureScaleTypeDrawer,
            coreChoices("ppsspp_texture_scaling_type", "bicubic", "xbrz")),
        R.string.settings_help_core_texture_scaling_level to diagram(pspTextureScaleLevelDrawer,
            coreChoices("ppsspp_texture_scaling_level", "disabled", "4x")),
        R.string.settings_help_core_texture_deposterize to CustomPreview(pspDeposterizeDrawer, labels = OFF_ON),
        R.string.settings_help_core_texture_shader to diagram(pspTextureShaderDrawer,
            coreChoices("ppsspp_texture_shader", "disabled", "4xBRZ")),
        R.string.settings_help_core_smart_2d_texture_filtering to CustomPreview(pspSmart2dDrawer, labels = OFF_ON),
        R.string.settings_help_core_texture_replacement to diagramToggle(pspTextureReplacementDrawer),
        // Input.
        R.string.settings_help_core_button_preference to diagram(pspConfirmButtonDrawer,
            coreChoices("ppsspp_button_preference", "Cross", "Circle")),
        R.string.settings_help_core_analog_is_circular to diagramToggle(pspCircularGateDrawer),
        R.string.settings_help_core_analog_deadzone to diagram(
            DeadzoneDrawer(physical = true, dzBefore = 0f, dzAfter = 0.25f, tagBefore = "0%", tagAfter = "25%"),
            coreChoices("ppsspp_analog_deadzone", "0.0", "0.25")),
        R.string.settings_help_core_analog_sensitivity to diagram(
            SensitivityDrawer(aim = false, physical = true, name = "L", outBefore = 0.42f, outAfter = 0.63f),
            coreChoices("ppsspp_analog_sensitivity", "1.00", "1.50")),
        // Network.
        R.string.settings_help_core_enable_wlan to diagramToggle(pspWlanDrawer),
        R.string.settings_help_core_mac_address to diagram(pspMacDrawer, coreChoices("ppsspp_change_mac_address01", "0", "a")),
        R.string.settings_help_core_wlan_channel to diagram(pspWlanChannelDrawer, coreChoices("ppsspp_wlan_channel", "Auto", "6")),
        R.string.settings_help_core_enable_builtin_pro_ad_hoc_server to diagramToggle(pspBuiltinServerDrawer),
        R.string.settings_help_core_change_pro_ad_hoc_server_address to diagram(pspServerAddressDrawer,
            coreChoices("ppsspp_change_pro_ad_hoc_server_address", "socom.cc", "localhost")),
        R.string.settings_help_core_pro_ad_hoc_server_address to diagram(pspServerIpDrawer,
            coreChoices("ppsspp_pro_ad_hoc_server_address01", "0", "1")),
        R.string.settings_help_core_enable_upnp to diagramToggle(pspUpnpDrawer),
        R.string.settings_help_core_upnp_use_original_port to diagramToggle(pspUpnpOriginalPortDrawer),
        R.string.settings_help_core_port_offset to diagram(pspPortOffsetDrawer, coreChoices("ppsspp_port_offset", "0", "10000")),
        R.string.settings_help_core_minimum_timeout to diagram(pspTimeoutDrawer, coreChoices("ppsspp_minimum_timeout", "0", "1000")),
        R.string.settings_help_core_forced_first_connect to diagramToggle(pspFirstConnectDrawer),
        // App settings.
        R.string.settings_target_fps_desc to CustomPreview(pspTargetFpsDrawer, usesScene = true, labelText = PreviewLabelText {
            it.getString(R.string.settings_fps_value, 30) to it.getString(R.string.settings_aspect_ratio_auto)
        }),
        R.string.settings_rewind_desc to CustomPreview(pspRewindDrawer, usesScene = true, layout = side, labels = OFF_ON),
        R.string.settings_help_firmware to CustomPreview(pspFirmwareDrawer, layout = side, labelText = PreviewLabelText {
            it.getString(R.string.settings_firmware_not_installed) to "6.61"
        }),
        R.string.settings_help_firmware_ps1 to CustomPreview(pspFirmwarePs1Drawer, layout = side,
            labels = R.string.settings_firmware_ps1_discs to R.string.settings_firmware_ps1_full),
        R.string.settings_help_hide_dlc_in_library to diagramToggle(pspHideDlcDrawer),
        R.string.settings_help_gyro_invert_x to CustomPreview(GyroInvertDrawer(vertical = false), layout = side, labels = OFF_ON),
        R.string.settings_help_gyro_invert_y to CustomPreview(GyroInvertDrawer(vertical = true), layout = side, labels = OFF_ON)
    )
}
