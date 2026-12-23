package com.sbro.emucorea.ui.home

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sbro.emucorea.data.AppPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** The empty library says to copy games into the folder, so it has to notice them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EmptyLibraryRescanTest {
    @get:Rule val folder = TemporaryFolder()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val preferences = AppPreferences(app)

    @After
    fun forgetFolders() = runBlocking {
        preferences.gamePaths.first().forEach { preferences.removeGamePath(it) }
    }

    @Test
    fun gamesCopiedIntoAnEmptyFolderAppearOnReturn() {
        runBlocking { preferences.addGamePath(folder.root.absolutePath) }
        val viewModel = HomeViewModel(app)
        fun waitFor(what: String, condition: (HomeUiState) -> Boolean) {
            repeat(500) {
                ShadowLooper.idleMainLooper()
                if (condition(viewModel.uiState.value)) return
                Thread.sleep(10)
            }
            throw AssertionError("$what: ${viewModel.uiState.value}")
        }
        waitFor("empty library") { it.gameFolderSet && !it.isLoading && !it.isBootstrapping }
        assertEquals(0, viewModel.uiState.value.games.size)

        folder.newFile("game.iso").writeBytes(ByteArray(4096))
        viewModel.rescanEmptyLibrary()
        waitFor("the copied game") { it.games.size == 1 }
    }
}
