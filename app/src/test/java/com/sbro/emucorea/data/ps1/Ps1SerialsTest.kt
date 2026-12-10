package com.sbro.emucorea.data.ps1

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Ps1SerialsTest {
    @Test fun tellsPs1SerialsFromPspOnes() {
        assertTrue(Ps1Serials.isPs1Serial("SLUS-01212"))
        assertTrue(Ps1Serials.isPs1Serial("SCES03575"))
        assertTrue(Ps1Serials.isPs1Serial("slps_012.34"))
        assertFalse(Ps1Serials.isPs1Serial("ULUS-10064"))
        assertFalse(Ps1Serials.isPs1Serial("NPUH-10001"))
        assertFalse(Ps1Serials.isPs1Serial(null))
    }

    @Test fun normalizesToTheCoverRepositoryForm() {
        assertEquals("SLUS-01212", Ps1Serials.normalize("slus_012.12"))
        assertNull(Ps1Serials.normalize("ULES-00151"))
    }

    @Test fun readsSerialsAndRegionsFromNames() {
        assertEquals("SLUS-00402", Ps1Serials.fromName("Tekken 3 [SLUS-00402].cue"))
        assertNull(Ps1Serials.fromName("Metal Slug X (USA).cue"))
        assertEquals('U', Ps1Serials.regionHintForName("Metal Slug X (USA).cue"))
        assertEquals('E', Ps1Serials.regionHintForName("Rayman (Europe).cue"))
        assertEquals('J', Ps1Serials.region("SLPM-86456"))
    }
}
