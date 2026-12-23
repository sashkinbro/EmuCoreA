package com.sbro.emucorea.ui.home

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.sbro.emucorea.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A folder without games is not a search without results: the library offers to add a folder. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoGamesStateTest {
    @get:Rule val compose = createComposeRule()

    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun aFolderWithoutGamesOffersToAddAnother() {
        var clicks = 0
        compose.setContent { NoGamesState(searching = false, onFolderClick = { clicks++ }) }
        compose.onNodeWithText(app.getString(R.string.home_empty_title)).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.home_no_games_body)).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.home_no_games_choose)).performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun aSearchWithoutResultsSaysSo() {
        compose.setContent { NoGamesState(searching = true, onFolderClick = {}) }
        compose.onNodeWithText(app.getString(R.string.home_empty_search_title)).assertIsDisplayed()
        compose.onAllNodesWithText(app.getString(R.string.home_no_games_choose)).assertCountEquals(0)
    }
}
