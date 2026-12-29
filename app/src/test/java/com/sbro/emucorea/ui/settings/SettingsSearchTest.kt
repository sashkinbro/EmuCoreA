package com.sbro.emucorea.ui.settings

import android.app.Application
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.sbro.emucorea.R
import com.sbro.emucorea.core.PpssppCoreOptionLocalization
import com.sbro.emucorea.core.PpssppCoreOptions
import com.sbro.emucorea.data.AppPreferences
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The settings search finds every option, and a result leads to the option's own row. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsSearchTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val viewModel by lazy { SettingsViewModel(app) }
    private val defaults = SettingsUiState(isLoaded = true)

    private fun env(ui: SettingsUiState = defaults) = settingsTestEnv(app, viewModel, ui)
    private fun index(env: SettingsTabEnv = env()) = SettingsSearchIndex.build(app, env, SettingsTab.entries)
    private fun List<SettingsSearchHit>.titles() = map { it.entry.title }

    /**
     * An option added to a tab without search words would be on screen and missing from the search
     * (which is how the old hand-kept list went stale). Reads the sources: each name a row shows
     * must be among the words the row is found by.
     */
    @Test
    fun everyRowIsFoundByTheNamesItShows() {
        val named = Regex("""\b(?:title|label)\s*=\s*stringResource\(\s*R\.string\.(\w+)\s*\)""")
        val resource = Regex("""R\.string\.(\w+)""")
        var rows = 0
        for (file in listOf("SettingsTabs.kt", "CustomizationTabs.kt")) {
            for ((header, body) in rowsOf(File("src/main/java/com/sbro/emucorea/ui/settings/$file").readText())) {
                rows++
                val declared = resource.findAll(header).map { it.groupValues[1] }.toSet()
                for (name in named.findAll(body).map { it.groupValues[1] }) {
                    assertTrue("$file: row(${header.trim().take(60)}) shows R.string.$name; add it to searchAs(...)", name in declared)
                }
            }
        }
        assertTrue("read the rows ($rows)", rows > 90)
    }

    /** The same for the panels a tab shows as one item; their words are at the panel's block. */
    @Test
    fun everyPanelIsFoundByTheNamesItShows() {
        val folder = "src/main/java/com/sbro/emucorea/ui"
        val declared = Regex("""R\.string\.(\w+)""")
            .findAll(
                listOf("SettingsTabs.kt", "CustomizationTabs.kt").joinToString { file ->
                    Regex("""searchAs\([^)]*\)""").findAll(File("$folder/settings/$file").readText()).joinToString { it.value }
                }
            )
            .map { it.groupValues[1] }.toSet()
        val named = Regex("""(?<!Section\()\b(?:title|label)\s*=\s*stringResource\(\s*R\.string\.(\w+)\s*\)""")
        for ((file, function) in listOf(
            "settings/SettingsScreen.kt" to "ProSettingsTab",
            "settings/FirmwareSettings.kt" to "FirmwareSettingsSection",
            "settings/InputRemapSettings.kt" to "ControlsRemapSettingsSection",
            "settings/InputRemapSettings.kt" to "ControlFeelEditor",
            "settings/GameMenuHandleSettings.kt" to "GameMenuEdgeHandleToggle",
            "settings/KeyboardMouseSettings.kt" to "KeyboardMouseSettingsContent",
            "emulation/SecondDisplay.kt" to "SecondaryDisplaySettingsRows"
        )) {
            val source = File("$folder/$file").readText()
            val params = source.indexOf('(', source.indexOf("fun $function("))
            val open = source.indexOf('{', closing(source, params))
            val names = named.findAll(source.substring(open, closing(source, open))).map { it.groupValues[1] }.toList()
            assertTrue("$function shows names", names.isNotEmpty())
            assertEquals("$function shows names the search does not know", emptyList<String>(), names.filter { it !in declared && it !in PANEL_ONLY })
        }
    }

    /** The arguments and the content of each `row(...) { ... }` call. */
    private fun rowsOf(source: String): List<Pair<String, String>> =
        Regex("""(?<![\w.])row\(""").findAll(source).map { call ->
            val args = closing(source, call.range.last)
            val open = source.indexOf('{', args)
            source.substring(call.range.last + 1, args) to source.substring(open + 1, closing(source, open))
        }.toList()

    private fun closing(source: String, open: Int): Int {
        val (up, down) = if (source[open] == '(') '(' to ')' else '{' to '}'
        var depth = 0
        for (i in open until source.length) {
            if (source[i] == up) depth++
            if (source[i] == down && --depth == 0) return i
        }
        error("unclosed $up")
    }

    @Test
    fun findsEverythingTheOldListDid() {
        val index = index()
        val missed = OLD_ENTRIES.filter { (tab, title) ->
            val name = app.getString(title)
            index.find(name).take(4).none { it.entry.tab == tab && (it.entry.title == name || it.snippet == name) }
        }
        assertEquals(emptyList<String>(), missed.map { (tab, title) -> "$tab: ${app.resources.getResourceEntryName(title)}" })
    }

    @Test
    fun everyOptionComesFirstForItsOwnName() {
        val index = index()
        for (entry in index.entries) {
            val first = index.find(entry.title).first().entry.title
            assertEquals(foldSearchText(entry.title), foldSearchText(first))
        }
    }

    @Test
    fun findsAnOptionByWhatItCanBeSetTo() {
        val hit = index().find("vulkan").first()
        assertEquals(app.getString(R.string.settings_renderer), hit.entry.title)
        assertEquals(app.getString(R.string.settings_renderer_vulkan), hit.snippet)
    }

    /** The core's options are named by its own catalog, not by the app's strings. */
    @Test
    fun findsEveryCoreOptionByItsLocalizedAndEnglishName() {
        for (language in listOf("en", "uk", "ja")) {
            RuntimeEnvironment.setQualifiers(language)
            val index = index()
            val english = app.createConfigurationContext(
                Configuration(app.resources.configuration).apply { setLocale(Locale.ENGLISH) }
            )
            val options = PpssppCoreOptions.graphicsOptions() + PpssppCoreOptions.emulationOptions() +
                PpssppCoreOptions.controlsOptions() + PpssppCoreOptions.networkOptions()
            for (option in options) for (context in listOf(app, english)) {
                val name = PpssppCoreOptionLocalization.resolve(context, option).label
                val keys = index.find(name).map { it.entry.key?.substringAfter(':') }
                assertTrue("$language: ${option.key} by \"$name\"", option.key in keys)
            }
        }
    }

    @Test
    fun forgivesSpacesAndOneTypingMistake() {
        val index = index()
        assertTrue(app.getString(R.string.settings_touch_haptics) in index.find(misspelled(R.string.settings_touch_haptics)).titles())
        assertTrue(app.getString(R.string.settings_aspect_ratio) in index.find(app.getString(R.string.settings_aspect_ratio).replace(" ", "")).titles())
        assertTrue(index.find("qqqqxxxx").isEmpty())
        assertTrue(index.find("  .").isEmpty())
    }

    /** The name with the last letter but one of its longest word left out. */
    private fun misspelled(title: Int): String {
        val word = app.getString(title).split(' ').maxBy { it.length }
        return word.removeRange(word.length - 2, word.length - 1)
    }

    @Test
    fun eachWayToFindAnEntryWorksByItself() {
        fun entry(title: String, english: String = title, words: List<String> = emptyList()) =
            SettingsSearchEntry(1, SettingsTab.entries.first(), "key", title, "Path", english, words)
        fun SettingsSearchEntry.finds(text: String) = match(SettingsSearchQuery(text))

        val byEnglish = entry("Широкий екран", "Widescreen").finds("widescreen")
        assertEquals("Widescreen", byEnglish?.snippet)
        assertEquals(emptyList<IntRange>(), byEnglish?.marks)

        for (query in listOf("fast mem", "v sync", "vsync", "widescreen")) {
            assertTrue(query, listOf("Fastmem", "V-Sync", "Wide-Screen").any { entry(it).finds(query) != null })
        }
        assertEquals("two letters are not enough to join", null, entry("V-Sync").finds("vs"))

        // One letter wrong, missing, too many, or two that changed places; not two mistakes.
        for (query in listOf("widwscreen", "widscreen", "widdescreen", "wiedscreen")) {
            assertTrue(query, entry("Widescreen").matchLoosely(SettingsSearchQuery(query)) != null)
        }
        assertEquals(null, entry("Widescreen").matchLoosely(SettingsSearchQuery("wwdwscreen")))
    }

    @Test
    fun ukrainianSearchTakesUkrainianAndEnglish() {
        RuntimeEnvironment.setQualifiers("uk")
        val index = index()
        val renderer = app.getString(R.string.settings_renderer)
        assertTrue(renderer.any { it in 'а'..'я' })
        assertEquals(renderer, index.find(renderer.uppercase()).first().entry.title)
        assertTrue(app.getString(R.string.settings_aspect_ratio) in index.find("aspect ratio").titles())
    }

    @Test
    fun marksExactlyWhatMatched() {
        val hit = index().find("stick dead").first { it.entry.title == app.getString(R.string.settings_gamepad_stick_deadzone) }
        assertEquals(listOf("stick", "dead"), hit.marks.map { hit.entry.title.substring(it).lowercase() })
        for (query in listOf("a", "е", "гра", "vu", "10")) for (found in index().find(query)) {
            for (mark in found.marks) assertTrue(mark.first >= 0 && mark.last < found.entry.title.length)
        }
        for (text in listOf("Їжак ґ é ß İ", "मोड बदलें", "وضع PS2", "ＰＳ２モード")) {
            assertEquals(text, text.length, foldSearchText(text).length)
        }
    }

    /** The outline counts the same items the list gets, so the scroll lands on the row itself. */
    @Test
    fun aResultScrollsToItsOwnRow() {
        val modes = listOf(defaults, defaults.copy(gyroMode = AppPreferences.GYRO_MODE_AIM))
        for (ui in modes) for (tab in SettingsTab.entries) {
            val env = env(ui)
            val list = RecordingScope().also { SettingsListBuilder(it, env).tab(tab) }.keys
            val outline = outlineSettings(env, tab)
            assertEquals("$tab", list, outline.filter { it.shown }.map { it.key })
            for (item in outline.filter { it.shown }) {
                val target = settingsJumpTarget(outline, item.key)!!
                assertEquals(item.key, target.value)
                assertEquals(item.key, list[target.index])
            }
        }
    }

    @Test
    fun anOptionThatIsOffLeadsToTheOneThatTurnsItOn() {
        val name = app.getString(R.string.settings_gyro_sensitivity)
        val env = env()
        val hit = index(env).find(name).first()
        assertEquals(name, hit.entry.title)
        val outline = outlineSettings(env, hit.entry.tab)
        assertFalse(outline.first { it.key == hit.entry.key }.shown)
        val target = settingsJumpTarget(outline, hit.entry.key!!)
        assertNotNull(target)
        assertEquals("touch-controls:gyro-mode", target!!.value)
    }

    private companion object {
        /** Not options of the settings: one is on a game's own screen, one labels a preview. */
        val PANEL_ONLY = setOf("settings_keyboard_mouse_use_global", "game_menu_store_item")

        /**
         * What the hand-kept list offered before the search read the tabs, without the one
         * name no tab ever showed.
         */
        val OLD_ENTRIES = listOf(
            SettingsTab.General to R.string.settings_language,
            SettingsTab.General to R.string.settings_tv_interface,
            SettingsTab.General to R.string.settings_theme,
            SettingsTab.General to R.string.settings_theme_manager,
            SettingsTab.Customization to R.string.settings_customization_background,
            SettingsTab.Customization to R.string.settings_customization_grid_size,
            SettingsTab.Customization to R.string.settings_customization_font,
            SettingsTab.Customization to R.string.settings_customization_font_size,
            SettingsTab.Customization to R.string.settings_customization_music_section,
            SettingsTab.Customization to R.string.settings_customization_click_sound_section,
            SettingsTab.Customization to R.string.settings_customization_menu_sound_section,
            SettingsTab.Customization to R.string.settings_customization_touch_controls_style,
            SettingsTab.Customization to R.string.settings_customization_drawer_style,
            SettingsTab.Customization to R.string.settings_customization_touch_press_effect,
            SettingsTab.GameMenu to R.string.game_menu_edge_handle,
            SettingsTab.GameMenu to R.string.settings_game_menu_tabs_section,
            SettingsTab.GameMenu to R.string.settings_game_menu_layout_section,
            SettingsTab.General to R.string.settings_keep_screen_on,
            SettingsTab.General to R.string.settings_emulation_both_orientations,
            SettingsTab.General to R.string.settings_respect_display_cutout,
            SettingsTab.General to R.string.settings_orientation_lock,
            SettingsTab.General to R.string.settings_back_button_exits_game,
            SettingsTab.General to R.string.settings_confirm_save_load_actions,
            SettingsTab.General to R.string.settings_floating_quick_actions,
            SettingsTab.General to R.string.settings_show_recent_games,
            SettingsTab.General to R.string.settings_hide_dlc_in_library,
            SettingsTab.General to R.string.settings_show_home_search,
            SettingsTab.General to R.string.settings_prefer_english_game_titles,
            SettingsTab.Audio to R.string.settings_audio_volume,
            SettingsTab.Audio to R.string.settings_audio_mute,
            SettingsTab.Audio to R.string.settings_audio_output_latency,
            SettingsTab.Audio to R.string.settings_audio_minimal_latency,
            SettingsTab.Controls to R.string.settings_overlay_scale,
            SettingsTab.Controls to R.string.settings_overlay_opacity,
            SettingsTab.Controls to R.string.settings_touchscreen_right_stick,
            SettingsTab.Controls to R.string.settings_touchscreen_right_stick_sensitivity,
            SettingsTab.Controls to R.string.settings_racing_mode,
            SettingsTab.Controls to R.string.settings_left_stick_sensitivity,
            SettingsTab.Controls to R.string.settings_right_stick_sensitivity,
            SettingsTab.Controls to R.string.settings_invert_left_stick,
            SettingsTab.Controls to R.string.settings_invert_left_stick_horizontal,
            SettingsTab.Controls to R.string.settings_invert_right_stick,
            SettingsTab.Controls to R.string.settings_invert_right_stick_horizontal,
            SettingsTab.Controls to R.string.settings_gamepad_mode,
            SettingsTab.Controls to R.string.settings_gamepad_external_player_one,
            SettingsTab.Controls to R.string.settings_gamepad_assignment_title,
            SettingsTab.Controls to R.string.settings_gamepad_hide_overlay,
            SettingsTab.Controls to R.string.settings_fast_control_response,
            SettingsTab.Controls to R.string.settings_touch_haptics,
            SettingsTab.Controls to R.string.settings_touch_haptics_preset,
            SettingsTab.Controls to R.string.settings_touch_haptics_strength,
            SettingsTab.Controls to R.string.settings_touch_haptics_test,
            SettingsTab.Controls to R.string.settings_gyro_mode,
            SettingsTab.Controls to R.string.settings_gyro_sensitivity,
            SettingsTab.Controls to R.string.settings_gyro_smoothing,
            SettingsTab.Controls to R.string.settings_gamepad_stick_deadzone,
            SettingsTab.Controls to R.string.settings_gamepad_left_stick_sensitivity,
            SettingsTab.Controls to R.string.settings_gamepad_right_stick_sensitivity,
            SettingsTab.Controls to R.string.settings_gamepad_left_stick_negative_deadzone,
            SettingsTab.Controls to R.string.settings_gamepad_right_stick_negative_deadzone,
            SettingsTab.Controls to R.string.settings_gamepad_left_stick_anti_deadzone,
            SettingsTab.Controls to R.string.settings_gamepad_right_stick_anti_deadzone,
            SettingsTab.Controls to R.string.settings_gamepad_left_stick_curve,
            SettingsTab.Controls to R.string.settings_gamepad_right_stick_curve,
            SettingsTab.Controls to R.string.controls_remap_title,
            SettingsTab.Controls to R.string.controls_floating_left_stick,
            SettingsTab.Controls to R.string.controls_floating_right_stick,
            SettingsTab.Controls to R.string.controls_touch_stick_deadzone,
            SettingsTab.Controls to R.string.controls_touch_stick_response,
            SettingsTab.Controls to R.string.controls_touch_stick_snap8,
            SettingsTab.Controls to R.string.controls_overlay_auto_dim,
            SettingsTab.Controls to R.string.controls_hotkeys,
            SettingsTab.Controls to R.string.settings_keyboard_input,
            SettingsTab.Controls to R.string.settings_mouse_input,
            SettingsTab.Controls to R.string.settings_keyboard_mapping_title,
            SettingsTab.Controls to R.string.settings_mouse_mapping_title,
            SettingsTab.Controls to R.string.settings_mouse_aim_mode,
            SettingsTab.Controls to R.string.settings_mouse_sensitivity,
            SettingsTab.Controls to R.string.settings_mouse_capture,
            SettingsTab.Library to R.string.settings_game_path,
            SettingsTab.Library to R.string.emulator_data_location_title,
            SettingsTab.Library to R.string.settings_cover_art_style,
            SettingsTab.Library to R.string.settings_cover_download_url,
            SettingsTab.Library to R.string.settings_clear_cover_cache,
            SettingsTab.Library to R.string.settings_reset_custom_covers,
            SettingsTab.Library to R.string.settings_backup_export_title,
            SettingsTab.Library to R.string.settings_backup_restore_title,
            SettingsTab.Library to R.string.drive_title,
            SettingsTab.Pro to R.string.settings_theme_pro,
            SettingsTab.Graphics to R.string.settings_renderer,
            SettingsTab.Graphics to R.string.settings_upscale,
            SettingsTab.Graphics to R.string.settings_aspect_ratio,
            SettingsTab.Graphics to R.string.settings_retroarch_shaders,
            SettingsTab.Graphics to R.string.settings_shader_preset,
            SettingsTab.Emulation to R.string.settings_firmware_title,
            SettingsTab.Emulation to R.string.settings_firmware_install,
            SettingsTab.Emulation to R.string.settings_show_fps,
            SettingsTab.Emulation to R.string.settings_fps_overlay_mode,
            SettingsTab.Emulation to R.string.settings_fps_overlay_position,
            SettingsTab.Emulation to R.string.settings_fps_overlay_scale,
            SettingsTab.Emulation to R.string.settings_fps_overlay_metrics,
            SettingsTab.DualScreen to R.string.settings_dual_screen_tab,
            SettingsTab.DualScreen to R.string.settings_companion_display_mode,
            SettingsTab.DualScreen to R.string.settings_companion_show_performance,
            SettingsTab.Updates to R.string.settings_updates_tab
        )
    }
}
