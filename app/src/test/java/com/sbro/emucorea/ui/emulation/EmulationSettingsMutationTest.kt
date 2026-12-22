package com.sbro.emucorea.ui.emulation

import android.app.Application
import android.os.Looper
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.sbro.emucorea.data.AppPreferences
import com.sbro.emucorea.data.PerGameSettings
import com.sbro.emucorea.data.PerGameSettingsRepository
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A menu change is on screen at once, and two quick changes never roll each other back, neither
 * on screen nor in the saved profile.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class EmulationSettingsMutationTest {
    private lateinit var app: Application
    private lateinit var vm: EmulationViewModel
    private val gameKey = "TEST-GAME-KEY"
    private val saved get() = PerGameSettingsRepository(app).get(gameKey)

    @Before fun setUp() {
        app = RuntimeEnvironment.getApplication()
        if (FirebaseApp.getApps(app).isEmpty()) {
            FirebaseApp.initializeApp(app, FirebaseOptions.Builder()
                .setApplicationId("1:1:android:1").setProjectId("emucorea-test").setApiKey("test-key").build())
        }
        PerGameSettingsRepository(app).deleteAll()
        vm = EmulationViewModel(app)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @After fun tearDown() {
        // Nothing of this test may still be writing when the next one starts.
        awaitSettingsWork()
        PerGameSettingsRepository(app).deleteAll()
    }

    @OptIn(DelicateCoroutinesApi::class)
    private fun awaitSettingsWork() {
        val done = GlobalScope.async(Dispatchers.Default) { vm.awaitSettingsWork() }
        val deadline = System.currentTimeMillis() + 10_000
        while (!done.isCompleted && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        assertTrue("settings work did not finish", done.isCompleted)
    }

    @Test fun aChangeIsShownBeforeAnythingIsSaved() {
        vm.attachPerGameKeyForTest(gameKey)

        vm.setTargetFps(45)

        assertEquals(45, vm.uiState.value.targetFps)
        assertTrue(vm.uiState.value.gameSettingsProfileActive)
        awaitSettingsWork()
        assertEquals(45, saved?.targetFps)
    }

    @Test fun twoQuickChangesBothSurvive() {
        vm.attachPerGameKeyForTest(gameKey)
        val limit = !vm.uiState.value.frameLimitEnabled

        vm.setFrameLimitEnabled(limit)
        vm.setAudioVolume(37)

        awaitSettingsWork()
        assertEquals(limit, vm.uiState.value.frameLimitEnabled)
        assertEquals(37, vm.uiState.value.audioVolume)
        assertEquals(limit, saved?.frameLimitEnabled)
        assertEquals(37, saved?.audioVolume)
    }

    @Test fun manyQuickChangesEndOnTheLastValue() {
        vm.attachPerGameKeyForTest(gameKey)
        val start = vm.uiState.value.showFps

        repeat(11) { vm.toggleFpsVisibility() }

        awaitSettingsWork()
        assertEquals(!start, vm.uiState.value.showFps)
        assertEquals(!start, saved?.showFps)
    }

    @Test fun layoutCoreOptionAndRuntimeChangesDoNotDropEachOther() {
        vm.attachPerGameKeyForTest(gameKey)

        vm.updateTouchControlOffset("cross", 12f to 34f)
        vm.setCoreOption("test_option", "on")
        vm.setTargetFps(50)

        assertEquals(12f to 34f, vm.uiState.value.controlLayouts["cross"]?.offset)
        assertEquals(mapOf("test_option" to "on"), vm.uiState.value.perGameCoreOptions)
        awaitSettingsWork()
        assertEquals(12f to 34f, saved?.touchControlsLayout?.controlLayouts?.get("cross")?.offset)
        assertEquals("on", saved?.coreOptions?.get("test_option"))
        assertEquals(50, saved?.targetFps)
    }

    @Test fun aCoreOptionIsKeptWhenItsProfileAlreadyExists() {
        PerGameSettingsRepository(app).save(
            PerGameSettings(gameKey = gameKey, gameTitle = "Test", targetFps = 40, providedKeys = setOf("targetFps"))
        )
        vm.attachPerGameKeyForTest(gameKey)

        vm.setCoreOption("test_option", "on")

        awaitSettingsWork()
        PerGameSettingsRepository.flushPendingWrites()
        assertEquals("on", saved?.coreOptions?.get("test_option"))
        assertTrue("coreOptions" in saved?.providedKeys.orEmpty())
    }

    @Test fun anInterfaceChangeWithoutAGameOverrideStaysAppWide() {
        vm.attachPerGameKeyForTest(gameKey)

        vm.setOverlayOpacity(45)

        assertEquals(45, vm.uiState.value.overlayOpacity)
        awaitSettingsWork()
        assertEquals(45, runBlocking { AppPreferences(app).overlayLayoutSnapshot.first() }.overlayOpacity)
        assertNull(saved)
    }

    @Test fun withoutAGameTheGlobalSettingIsWritten() {
        vm.setTargetFps(55)

        assertEquals(55, vm.uiState.value.targetFps)
        assertFalse(vm.uiState.value.gameSettingsProfileActive)
        awaitSettingsWork()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(55, runBlocking { AppPreferences(app).targetFps.first() })
        assertEquals(55, vm.uiState.value.targetFps)
    }

    @Test fun soundChangedInAGameThatHasAProfileIsKept() {
        PerGameSettingsRepository(app).save(
            PerGameSettings(gameKey = gameKey, gameTitle = "Test", audioVolume = 80, audioMuted = true,
                providedKeys = setOf("audioVolume", "audioMuted"))
        )
        vm.attachPerGameKeyForTest(gameKey)

        vm.setAudioVolume(20)
        vm.setAudioMuted(false)

        awaitSettingsWork()
        PerGameSettingsRepository.flushPendingWrites()
        assertEquals(20, saved?.audioVolume)
        assertEquals(false, saved?.audioMuted)
        assertTrue(saved?.providedKeys.orEmpty().containsAll(setOf("audioVolume", "audioMuted")))
    }

    @Test fun resetAfterQuickChangesLeavesNoProfile() {
        vm.attachPerGameKeyForTest(gameKey)

        vm.setTargetFps(45)
        vm.resetCurrentGameSettingsProfile()

        awaitSettingsWork()
        Thread.sleep(PerGameSettingsRepository.DEFERRED_WRITE_DELAY_MS * 2)
        assertNull(saved)
        assertFalse(vm.uiState.value.gameSettingsProfileActive)
    }
}
