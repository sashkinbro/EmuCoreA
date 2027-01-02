// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The PSP mode has no side menu, so it must not be on while the screen only says that there are no games. */
class HomeShelfShownTest {
    private val ready = HomeUiState(
        isBootstrapping = false, isLoading = false, gameFolderSet = true, libraryViewMode = HomeLibraryViewMode.SHELF
    )

    @Test fun onlyWithGames() {
        assertTrue(ready.showsShelf)
        assertFalse(ready.copy(gameFolderSet = false).showsShelf)
        assertFalse(ready.copy(libraryViewMode = HomeLibraryViewMode.GRID).showsShelf)
    }

    @Test fun whileTheLibraryIsReadItStaysAsItWas() {
        assertTrue(ready.copy(gameFolderSet = false, isLoading = true).showsShelf)
        assertTrue(ready.copy(gameFolderSet = false, isBootstrapping = true).showsShelf)
    }
}
