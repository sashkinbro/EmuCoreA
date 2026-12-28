// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later
package com.sbro.emucorea.core

import android.content.Context
import androidx.annotation.StringRes
import com.sbro.emucorea.R

/**
 * Localized text for the PSP core options, from the app's own string resources.
 *
 * The option model keeps its keys and stored values; only what the settings show comes from here.
 * Technical choices (Dynarec (JIT), Nearest, xBRZ, 2x, …) stay as the core names them.
 */
object PpssppCoreOptionLocalization {
    data class Text(
        val label: String,
        val choices: List<PpssppCoreOptions.Choice>,
    )

    private const val MAC_DIGIT_PREFIX = "ppsspp_change_mac_address"
    private const val SERVER_DIGIT_PREFIX = "ppsspp_pro_ad_hoc_server_address"

    private val labels: Map<String, Int> = mapOf(
        "ppsspp_backend" to R.string.settings_fps_metric_renderer,
        "ppsspp_internal_resolution" to R.string.settings_upscale,
        "ppsspp_cpu_core" to R.string.core_opt_cpu_core,
        "ppsspp_fast_memory" to R.string.core_opt_fast_memory,
        "ppsspp_ignore_bad_memory_access" to R.string.core_opt_ignore_bad_memory,
        "ppsspp_io_timing_method" to R.string.core_opt_io_timing,
        "ppsspp_force_lag_sync" to R.string.core_opt_real_clock_sync,
        "ppsspp_locked_cpu_speed" to R.string.core_opt_locked_cpu_speed,
        "ppsspp_memstick_inserted" to R.string.core_opt_memstick_inserted,
        "ppsspp_memstick_size" to R.string.core_opt_memstick_size,
        "ppsspp_cache_iso" to R.string.core_opt_cache_iso,
        "ppsspp_language" to R.string.core_opt_game_language,
        "ppsspp_psp_model" to R.string.core_opt_psp_model,
        "ppsspp_software_rendering" to R.string.core_opt_software_rendering,
        "ppsspp_mulitsample_level" to R.string.core_opt_msaa,
        "ppsspp_cropto16x9" to R.string.core_opt_crop_16x9,
        "ppsspp_display_crop" to R.string.core_opt_display_crop,
        "ppsspp_frameskip" to R.string.core_opt_frameskip,
        "ppsspp_auto_frameskip" to R.string.core_opt_auto_frameskip,
        "ppsspp_frame_duplication" to R.string.core_opt_frame_duplication,
        "ppsspp_detect_vsync_swap_interval" to R.string.core_opt_detect_frame_rate,
        "ppsspp_inflight_frames" to R.string.core_opt_inflight_frames,
        "ppsspp_button_preference" to R.string.core_opt_confirm_button,
        "ppsspp_analog_is_circular" to R.string.core_opt_analog_gate,
        "ppsspp_analog_deadzone" to R.string.core_opt_analog_deadzone,
        "ppsspp_analog_sensitivity" to R.string.core_opt_analog_scale,
        "ppsspp_skip_buffer_effects" to R.string.core_opt_skip_buffer_effects,
        "ppsspp_skip_gpu_readbacks" to R.string.core_opt_skip_gpu_readbacks,
        "ppsspp_lower_resolution_for_effects" to R.string.core_opt_lower_effect_resolution,
        "ppsspp_gpu_hardware_transform" to R.string.core_opt_hardware_transform,
        "ppsspp_texture_scaling_type" to R.string.core_opt_texture_upscale_type,
        "ppsspp_texture_scaling_level" to R.string.core_opt_texture_upscale_level,
        "ppsspp_texture_deposterize" to R.string.core_opt_texture_deposterize,
        "ppsspp_texture_shader" to R.string.core_opt_texture_shader,
        "ppsspp_texture_anisotropic_filtering" to R.string.core_opt_anisotropic_filtering,
        "ppsspp_texture_filtering" to R.string.core_opt_texture_filtering,
        "ppsspp_smart_2d_texture_filtering" to R.string.core_opt_smart_2d_filtering,
        "ppsspp_texture_replacement" to R.string.core_opt_texture_replacement,
        "ppsspp_enable_wlan" to R.string.core_opt_networking,
        "ppsspp_wlan_channel" to R.string.core_opt_wlan_channel,
        "ppsspp_enable_builtin_pro_ad_hoc_server" to R.string.core_opt_builtin_server,
        "ppsspp_change_pro_ad_hoc_server_address" to R.string.core_opt_server_address,
        "ppsspp_enable_upnp" to R.string.core_opt_upnp,
        "ppsspp_upnp_use_original_port" to R.string.core_opt_upnp_original_port,
        "ppsspp_port_offset" to R.string.core_opt_port_offset,
        "ppsspp_minimum_timeout" to R.string.core_opt_minimum_timeout,
        "ppsspp_forced_first_connect" to R.string.core_opt_forced_first_connect,
    )

    private val choices: Map<String, Int> = mapOf(
        "enabled" to R.string.help_preview_on,
        "disabled" to R.string.settings_cover_art_style_off,
        "Disabled" to R.string.settings_cover_art_style_off,
        "Off" to R.string.settings_cover_art_style_off,
        "Auto" to R.string.settings_aspect_ratio_auto,
        "Automatic" to R.string.settings_aspect_ratio_auto,
        "Cross" to R.string.settings_gamepad_action_cross,
        "Circle" to R.string.settings_gamepad_action_circle,
        "IP address" to R.string.core_opt_choice_ip_address,
        "English" to R.string.settings_language_english,
        "Japanese" to R.string.settings_language_japanese,
        "French" to R.string.settings_language_french,
        "Spanish" to R.string.settings_language_spanish,
        "German" to R.string.settings_language_german,
        "Italian" to R.string.settings_language_italian,
        "Dutch" to R.string.core_opt_choice_dutch,
        "Portuguese" to R.string.settings_language_portuguese,
        "Russian" to R.string.settings_language_russian,
        "Korean" to R.string.settings_language_korean,
        "Chinese Traditional" to R.string.settings_language_traditional_chinese,
        "Chinese Simplified" to R.string.core_opt_choice_chinese_simplified,
    )

    /** All visible text of an option in the language of [context]; the raw values stay as they are. */
    fun resolve(context: Context, option: PpssppCoreOptions.Option): Text = Text(
        label = label(context, option),
        choices = option.choices.map { choice ->
            choices[choice.label]?.let { choice.copy(label = context.getString(it)) } ?: choice
        },
    )

    private fun label(context: Context, option: PpssppCoreOptions.Option): String = when {
        option.key.startsWith(MAC_DIGIT_PREFIX) ->
            digitLabel(context, option, MAC_DIGIT_PREFIX, R.string.core_opt_mac_digit)
        option.key.startsWith(SERVER_DIGIT_PREFIX) ->
            digitLabel(context, option, SERVER_DIGIT_PREFIX, R.string.core_opt_server_ip_digit)
        else -> labels[option.key]?.let { context.getString(it) } ?: option.label
    }

    /** "MAC address, digit 3: --:x-:--…": the number is in the key, the picture of the address in the label. */
    private fun digitLabel(
        context: Context,
        option: PpssppCoreOptions.Option,
        prefix: String,
        @StringRes text: Int,
    ): String = context.getString(
        text,
        option.key.removePrefix(prefix).toIntOrNull() ?: 0,
        option.label.substringAfter(": "),
    )
}
