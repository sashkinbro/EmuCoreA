package com.sbro.emucorea.ui.settings

import android.app.Application
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ApplicationProvider
import com.sbro.emucorea.R
import com.sbro.emucorea.core.LocalTvUiEnvironment
import com.sbro.emucorea.ui.theme.EmuCoreATheme
import java.time.Duration
import com.sbro.emucorea.data.AppPreferences
import com.sbro.emucorea.ui.common.ProPromoVariant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSystemClock

/** The real settings screen: every row of every tab can be shown, and a found option is opened. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
class SettingsScreenRowsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private var tab by mutableStateOf("general")
    private var tv = false
    private lateinit var inputMode: InputModeManager

    /** Lets background work (the settings, the search index) reach the screen, without endless animations. */
    private fun settle(times: Int = 4) = repeat(times) {
        Snapshot.sendApplyNotifications()
        ShadowLooper.idleMainLooper()
        rule.mainClock.advanceTimeBy(200)
        Thread.sleep(30)
    }

    private fun list() = rule.onAllNodes(hasScrollToIndexAction())
        .filter(SemanticsMatcher("scrolls vertically") { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) })
        .onFirst()

    private fun open() {
        rule.mainClock.autoAdvance = false
        // The guard against double taps compares with the time since boot, which starts at zero here.
        ShadowSystemClock.advanceBy(Duration.ofSeconds(5))
        val viewModel = SettingsViewModel(app)
        rule.setContent {
            // Robolectric's activity has no display to ask about, so the screen gets the app's context.
            inputMode = LocalInputModeManager.current
            CompositionLocalProvider(
                LocalContext provides app,
                LocalActivityResultRegistryOwner provides rule.activity,
                LocalTvUiEnvironment provides LocalTvUiEnvironment.current.copy(enabled = tv)
            ) {
                EmuCoreATheme { key(tab) { SettingsScreen(initialTab = tab, onBackClick = {}, viewModel = viewModel) } }
            }
        }
        settle(8)
    }

    @Test
    fun everyRowOfEveryTabIsShown() {
        open()
        val names = listOf(
            "general", "graphics", "dual_screen", "controls", "emulation", "network", "audio",
            "library", "customization", "game_menu", "updates", "pro", "about"
        )
        assertTrue("every tab is listed", names.size == SettingsTab.entries.size)
        for (name in names) {
            tab = name
            settle()
            var shown = 0
            try {
                while (true) {
                    list().performScrollToIndex(shown)
                    rule.mainClock.advanceTimeByFrame()
                    shown += 3
                }
            } catch (_: IllegalArgumentException) {
                // Past the last item.
            }
            assertTrue("$name: $shown items", shown >= 3)
        }
    }

    @Test
    fun aFoundOptionIsOpenedOnItsTab() {
        open()
        val option = app.getString(R.string.settings_gyro_mode)
        rule.onNodeWithContentDescription(app.getString(R.string.settings_search)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        rule.onNode(hasSetTextAction()).performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(option)) }
        settle(8)
        rule.onAllNodes(hasText(option)).filter(hasClickAction()).filter(!hasSetTextAction()).onFirst()
            .performSemanticsAction(SemanticsActions.OnClick)
        settle(8)
        rule.onNode(hasSetTextAction()).assertDoesNotExist()
        assertTrue(rule.onAllNodes(hasText(app.getString(R.string.settings_gyro_aim))).fetchSemanticsNodes().isNotEmpty())
    }

    /** A gamepad opens a result with the focus on it; the option then keeps both the focus and its place. */
    @Test
    @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    fun aGamepadStaysOnTheFoundOption() {
        tv = true
        // On a TV the option is there only with a gyroscope.
        shadowOf(app.getSystemService(SensorManager::class.java)).addSensor(ShadowSensor.newInstance(Sensor.TYPE_GYROSCOPE))
        // The Pro card above the option goes once Google Play, absent here, gives no price: the rows would move up.
        runBlocking { AppPreferences(app).dismissProPromo(ProPromoVariant.CONTROLS.id, 0) { Long.MAX_VALUE } }
        open()
        rule.runOnUiThread { inputMode.requestInputMode(InputMode.Keyboard) }
        val option = app.getString(R.string.settings_gyro_mode)
        rule.onNodeWithContentDescription(app.getString(R.string.settings_search)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        rule.onNode(hasSetTextAction()).performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(option)) }
        settle(8)
        val result = rule.onAllNodes(hasText(option)).filter(hasClickAction()).filter(!hasSetTextAction()).onFirst()
        result.performSemanticsAction(SemanticsActions.RequestFocus)
        settle(2)
        result.performSemanticsAction(SemanticsActions.OnClick)
        fun place() = rule.onAllNodes(hasText(app.getString(R.string.settings_gyro_aim)))
            .fetchSemanticsNodes().single().boundsInRoot
        settle(1)
        val opened = place()
        settle(25)
        // A name does nothing on a TV: the focus is on the chosen value beside it.
        val focused = rule.onNode(isFocused()).assert(isSelected()).fetchSemanticsNode().boundsInRoot
        val name = rule.onAllNodes(hasText(option, substring = true)).onFirst().fetchSemanticsNode().boundsInRoot
        assertTrue("the value of the option: $focused, $name", focused.center.y in name.top..name.bottom)
        assertTrue("the option is on the screen: $opened", opened.height > 0f)
        // The row comes clear of the edges, and the list does not run on to its top.
        val shown = place()
        settle(10)
        assertTrue("the option is still on the screen: $shown", shown.height > 0f)
        assertEquals("the list does not run on", shown, place())
    }
}
