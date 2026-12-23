package com.sbro.emucorea.ui.settings

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sbro.emucorea.core.AppUpdateRelease
import com.sbro.emucorea.core.PpssppCoreOptions
import com.sbro.emucorea.core.RendererDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every settings tab is a lazy list keyed per row. Two items with one key crash
 * the list, and only when that tab opens with the options that put both rows on screen. Each
 * tab is built here with every switch of the settings state flipped in turn, plus the update states
 * that add rows, and every key must be unique.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsTabKeysTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val viewModel by lazy { SettingsViewModel(app) }

    /** The keys one tab puts in the list. */
    private fun keys(tab: SettingsTab, ui: SettingsUiState): List<Any> {
        val env = settingsTestEnv(app, viewModel, ui)
        val scope = RecordingScope()
        SettingsListBuilder(scope, env).tab(tab)
        return scope.keys
    }

    private fun assertUnique(what: String, keys: List<Any>) {
        val repeated = keys.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        assertTrue("$what: keys used twice: $repeated", repeated.isEmpty())
    }

    /**
     * Every switch of the state: its own Boolean fields and those of the groups it holds
     * (gyro, ...). Each is flipped in place on a state only this test uses, then back.
     */
    private fun switches(state: SettingsUiState): List<Pair<String, () -> Unit>> {
        fun flipsOf(owner: Any, prefix: String) = owner.javaClass.declaredFields
            .filter { it.type == java.lang.Boolean.TYPE && !java.lang.reflect.Modifier.isStatic(it.modifiers) }
            .map { field ->
                field.isAccessible = true
                "$prefix${field.name}" to { field.setBoolean(owner, !field.getBoolean(owner)) }
            }
        val groups = SettingsUiState::class.java.declaredFields
            .filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type.name.startsWith("com.sbro.") && !it.type.isEnum }
            .mapNotNull { field -> field.isAccessible = true; field.get(state)?.let { field.name to it } }
        return flipsOf(state, "") + groups.flatMap { (name, group) -> flipsOf(group, "$name.") }
    }

    @Test
    fun everyTabHasUniqueKeysWhateverSwitchIsOn() {
        val state = SettingsUiState(isLoaded = true)
        val switches = switches(state)
        assertTrue("found the settings switches (${switches.size})", switches.size > 40)
        for (tab in SettingsTab.entries) {
            assertUnique("$tab default", keys(tab, state))
            for ((name, flip) in switches) {
                flip()
                try {
                    assertUnique("$tab with $name flipped", keys(tab, state))
                } finally {
                    flip()
                }
            }
        }
    }

    /** The core's own options: each has a row, on the tab of its category. */
    @Test
    fun everyCoreOptionHasItsRow() {
        val ui = SettingsUiState(isLoaded = true, renderer = RendererDefaults.VULKAN)
        for ((tab, options) in listOf(
            SettingsTab.Graphics to PpssppCoreOptions.graphicsOptions(),
            SettingsTab.Emulation to PpssppCoreOptions.emulationOptions(),
            SettingsTab.Controls to PpssppCoreOptions.controlsOptions(),
            SettingsTab.Network to PpssppCoreOptions.networkOptions()
        )) {
            val keys = keys(tab, ui).map { it.toString().substringAfter(':') }
            assertTrue("$tab has core options", options.isNotEmpty())
            for (option in options) assertTrue("$tab: ${option.key}", option.key in keys)
        }
    }

    @Test
    fun updatesTabListsEveryReleaseEvenWithRepeatedTags() {
        val release = AppUpdateRelease(
            tagName = "v1", name = "v1", body = "", publishedAt = "", htmlUrl = "",
            apkAssetName = null, apkDownloadUrl = null, apkSizeBytes = null
        )
        val ui = SettingsUiState(isLoaded = true).let {
            it.copy(appUpdate = it.appUpdate.copy(releaseHistory = listOf(release, release, release.copy(tagName = "v2"))))
        }
        val keys = keys(SettingsTab.Updates, ui)
        assertUnique("updates", keys)
        assertEquals(3, keys.count { it.toString().contains(":release:") })
    }
}
