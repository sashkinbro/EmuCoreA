package com.sbro.emucorea.core

import org.junit.Assert.*
import org.junit.Test

class PspGameFormatsTest {
    @Test fun acceptsCoreExecutableAndDiscNamesRegardlessOfCase() {
        for (name in listOf("game.ISO", "game.cso", "game.CHD", "EBOOT.PBP", "cube.ELF", "cube.prx", "cube.plf", "game.ZIP", "game.7z", "game.RAR", "BOOT.BIN", "EBOOT.BIN", "game.cue", "game.CCD", "game.mds")) {
            assertTrue(name, PspGameFormats.isSupportedName(name))
        }
    }

    @Test fun rejectsTrackFilesArchivesAndUnrelatedFiles() {
        for (name in listOf("track.bin", "track.img", "track.sub", "game.zso", "save.ppst", "frame.ppdmp", "game.iso.png", "")) {
            assertFalse(name, PspGameFormats.isSupportedName(name))
        }
    }

    @Test fun updatePackagesAreListedButNeverBootedFromArchives() {
        assertTrue(PspGameFormats.isSupportedName("Update.PKG"))
        assertTrue(PspGameFormats.isUpdatePackageName("Update.PKG"))
        assertFalse(ArchiveGamePath.isPlayableMember("update.pkg"))
        assertFalse("pkg" in PspGameFormats.pspDisplayExtensions)
    }

    @Test fun ps1DiscSheetsAreNotPlayableInsideArchives() {
        assertTrue(PspGameFormats.isPs1DiscSheetName("Tekken 3 (USA).CUE"))
        assertFalse(PspGameFormats.isPs1DiscSheetName("game.iso"))
        assertFalse(ArchiveGamePath.isPlayableMember("Tekken 3 (USA).cue"))
        assertFalse(ArchiveGamePath.isPlayableMember("disc/game.ccd"))
        assertTrue(ArchiveGamePath.isPlayableMember("game.iso"))
    }
}
