package com.sbro.emucorea.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DlcMetadataTest {

    @Test
    fun `detects dlc by param sfo category`() {
        assertTrue(GameRepository.isDlcMetadata(category = "AC", title = "Any Game"))
        assertTrue(GameRepository.isDlcMetadata(category = "ac", title = "Any Game"))
        assertFalse(GameRepository.isDlcMetadata(category = "UG", title = "Any Game"))
        assertFalse(GameRepository.isDlcMetadata(category = "DG", title = "Any Game"))
    }

    @Test
    fun `param pbp is dlc whatever its category`() {
        // Real PSP DLC (Dissidia 012 music pack, Ape Quest) is category MG with BOOTABLE 0.
        assertTrue(GameRepository.isDlcMetadata("MG", "DISSIDIA 012 Music Pack", "PARAM.PBP"))
        assertTrue(GameRepository.isDlcMetadata("MG", "Any", "ULES01505/param.pbp"))
        assertFalse(GameRepository.isDlcMetadata("MG", "Any Game", "EBOOT.PBP"))
    }

    @Test
    fun `savedata dlc is a param sfo in a game id folder with a suffix`() {
        assertTrue(com.sbro.emucorea.core.PspDlc.isSavedataDlcEntry("PARAM.SFO", "UCES00015MP_QUARRY_KOTH"))
        assertFalse(com.sbro.emucorea.core.PspDlc.isSavedataDlcEntry("PARAM.SFO", "ULES01505"))
        assertFalse(com.sbro.emucorea.core.PspDlc.isSavedataDlcEntry("PARAM.SFO", "PSP_GAME"))
        assertFalse(com.sbro.emucorea.core.PspDlc.isSavedataDlcEntry("ICON0.PNG", "UCES00015MP_QUARRY_KOTH"))
    }

    @Test
    fun `detects dlc by localized downloadable content titles`() {
        assertTrue(GameRepository.isDlcMetadata(null, "Some Game downloadable content"))
        assertTrue(GameRepository.isDlcMetadata(null, "Some Game загружаемый контент"))
        assertTrue(GameRepository.isDlcMetadata(null, "Some Game 追加コンテンツ"))
        assertTrue(GameRepository.isDlcMetadata(null, "Some Game 追加データ"))
        assertTrue(GameRepository.isDlcMetadata(null, "Some Game アップデート"))
        assertTrue(GameRepository.isDlcMetadata(null, "Some Game 다운로드 콘텐츠"))
        assertTrue(GameRepository.isDlcMetadata(null, "Some Game 추가 콘텐츠"))
        assertTrue(GameRepository.isDlcMetadata(null, "Some Game update ver. 1.01"))
    }

    @Test
    fun `detects add-on packaging titles without matching ordinary words`() {
        assertTrue(GameRepository.isDlcMetadata(null, "Wipeout Pure Add-On Pack"))
        assertTrue(GameRepository.isDlcMetadata(null, "Wipeout Pure addon content"))
        assertTrue(GameRepository.isDlcMetadata(null, "Ridge Racer - Add-Ons"))
        assertFalse(GameRepository.isDlcMetadata(null, "Addone Chronicles"))
        assertFalse(GameRepository.isDlcMetadata(null, "The Update Show"))
    }

    @Test
    fun `detects dlc by standalone filename marker`() {
        assertTrue(GameRepository.isDlcMetadata(null, "Burnout Legends", "Burnout Legends DLC.cso"))
        assertTrue(GameRepository.isDlcMetadata(null, "Wipeout Pure", "Wipeout Pure [DLC].cso"))
        assertTrue(GameRepository.isDlcMetadata(null, "Wipeout Pure", "Wipeout Pure (DLC Pack).cso"))
        assertTrue(GameRepository.isDlcMetadata(null, "Ridge Racer", "ridge racer - dlc - us.pbp"))
        assertTrue(GameRepository.isDlcMetadata(null, null, "DLC.cso"))
    }

    @Test
    fun `does not match dlc inside ordinary words or clean game names`() {
        assertFalse(GameRepository.isDlcMetadata(null, "Padlock Crisis"))
        assertFalse(GameRepository.isDlcMetadata(null, "Metal Gear Solid", "Metal Gear Solid.cso"))
        assertFalse(GameRepository.isDlcMetadata(null, "Daxter", "Daxter.cso"))
        assertFalse(GameRepository.isDlcMetadata(null, null, null))
    }

    @Test
    fun `title alone still triggers detection`() {
        assertTrue(GameRepository.isDlcMetadata(null, "Patapon DLC Pack", "patapon.cso"))
    }
}
