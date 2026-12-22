package com.sbro.emucorea.ui.emulation

import android.app.Application
import android.os.Looper
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The menu's own state changes in the frame of the tap; what the core does about it comes after. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class GameMenuOpenCloseTest {
    private lateinit var vm: EmulationViewModel

    @Before fun setUp() {
        val app: Application = RuntimeEnvironment.getApplication()
        if (FirebaseApp.getApps(app).isEmpty()) {
            FirebaseApp.initializeApp(app, FirebaseOptions.Builder()
                .setApplicationId("1:1:android:1").setProjectId("emucorea-test").setApiKey("test-key").build())
        }
        vm = EmulationViewModel(app)
        settle()
    }

    @Test fun theMenuOpensInTheSameFrame() {
        assertFalse(vm.uiState.value.showMenu)
        vm.toggleMenu()
        assertTrue(vm.uiState.value.showMenu)
        assertTrue(vm.uiState.value.isPaused)
    }

    @Test fun theMenuClosesInTheSameFrame() {
        vm.toggleMenu()
        vm.toggleMenu()
        assertFalse(vm.uiState.value.showMenu)
        assertFalse(vm.uiState.value.isPaused)
    }

    @Test fun aMenuOpenedAgainDuringTheExitAnimationStaysOpenAndPaused() {
        vm.toggleMenu()
        vm.toggleMenu()
        vm.toggleMenu()
        settle()
        assertTrue(vm.uiState.value.showMenu)
        assertTrue(vm.uiState.value.isPaused)
    }

    private fun settle() {
        repeat(20) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }
}
