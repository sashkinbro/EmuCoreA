package com.sbro.emucorea.core

import android.content.Context
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class CoreOptionBackupTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test fun backupRoundTripsOptionsButNeverTheNetworkIdentity() {
        CoreOptionStore.initialize(context)
        CoreOptionStore.set("ppsspp_fast_memory", "disabled")
        val mac = networkMacKeys.first()
        val localMac = CoreOptionStore.value(mac)
        val exported = CoreOptionStore.exportJson(context)
        assertEquals("disabled", exported.getString("ppsspp_fast_memory"))
        networkMacKeys.forEach { assertFalse(it, exported.has(it)) }

        CoreOptionStore.set("ppsspp_fast_memory", "enabled")
        CoreOptionStore.set("ppsspp_cpu_core", "Interpreter")
        // A backup from another device: its MAC and a key this build does not know are ignored.
        val incoming = JSONObject(exported.toString()).put(mac, "ff").put("not_a_core_option", "x")
        CoreOptionStore.importJson(context, incoming)

        assertEquals("disabled", CoreOptionStore.value("ppsspp_fast_memory"))
        // Options absent from the backup go back to their defaults (a full restore, not a merge).
        assertNull(CoreOptionStore.persistedEntries()["ppsspp_cpu_core"])
        assertNull(CoreOptionStore.persistedEntries()["not_a_core_option"])
        assertEquals(localMac, CoreOptionStore.value(mac))
    }
}
