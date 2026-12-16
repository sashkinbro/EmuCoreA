package com.sbro.emucorea.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PpssppIniCommentTest {
    @Test fun stripsTrailingCommentsLikePpsspp() {
        assertEquals("Хрест", PpssppCoreOptionLocalization.stripIniComment(" Хрест  # AI translated"))
        assertEquals("Slot #1", PpssppCoreOptionLocalization.stripIniComment("Slot \\#1 # note"))
        assertEquals("", PpssppCoreOptionLocalization.stripIniComment("# only a comment"))
        assertEquals("Plain", PpssppCoreOptionLocalization.stripIniComment("Plain"))
    }

    @Test fun noShippedTranslationKeepsItsCommentTag() {
        val dir = listOf(File("../core/assets/lang"), File("core/assets/lang")).first { it.isDirectory }
        val files = dir.listFiles { f -> f.name.endsWith(".ini") }.orEmpty()
        assertTrue(files.isNotEmpty())
        files.forEach { file ->
            file.readLines().forEach { raw ->
                val line = raw.trim()
                val split = line.indexOf('=')
                if (line.startsWith('#') || line.startsWith('[') || split <= 0) return@forEach
                val value = PpssppCoreOptionLocalization.stripIniComment(line.substring(split + 1))
                assertFalse("${file.name}: $line", value.contains("AI translated"))
            }
        }
    }
}
