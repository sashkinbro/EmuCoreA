package com.sbro.emucorea.ui.onboarding

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sbro.emucorea.data.AppPreferences
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** The first setup needs a folder that opens, not games in it: many people have none there yet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnboardingGameFolderTest {
    @get:Rule val folder = TemporaryFolder()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val preferences = AppPreferences(app)
    private val viewModel by lazy { OnboardingViewModel(app) }

    @After
    fun forgetFolders() = runBlocking {
        preferences.gamePaths.first().forEach { preferences.removeGamePath(it) }
        preferences.setOnboardingCompleted(false)
    }

    private fun waitFor(what: String, condition: (OnboardingUiState) -> Boolean): OnboardingUiState {
        repeat(300) {
            ShadowLooper.idleMainLooper()
            viewModel.uiState.value.let { if (condition(it)) return it }
            Thread.sleep(10)
        }
        throw AssertionError("$what: ${viewModel.uiState.value}")
    }

    private fun choose(path: File) = runBlocking { preferences.addGamePath(path.absolutePath) }

    @Test
    fun anEmptyFolderLetsTheUserGoOn() {
        choose(folder.root)
        val state = waitFor("searched") { it.gamePaths.isNotEmpty() }
        assertFalse(state.hasGames)
        assertTrue(state.canContinue)

        var finished = false
        viewModel.completeOnboarding { finished = true }
        waitFor("finished") { finished }
        assertTrue(runBlocking { preferences.onboardingCompleted.first() })
    }

    @Test
    fun aFolderWithAGameIsReady() {
        folder.newFile("game.iso").writeBytes(ByteArray(16))
        choose(folder.root)
        val state = waitFor("searched") { it.gamePaths.isNotEmpty() }
        assertTrue(state.hasGames)
        assertTrue(state.canContinue)
    }

    @Test
    fun withoutAFolderThatOpensTheSetupWaits() {
        ShadowLooper.idleMainLooper()
        assertFalse(viewModel.uiState.value.canContinue)
        choose(File(folder.root, "missing"))
        assertFalse(waitFor("chosen") { it.gamePaths.isNotEmpty() }.canContinue)

        choose(folder.root)
        assertTrue(waitFor("second folder") { it.gamePaths.size == 2 }.canContinue)
        runBlocking { preferences.removeGamePath(folder.root.absolutePath) }
        assertFalse(waitFor("removed") { it.gamePaths.size == 1 }.canContinue)
    }
}
