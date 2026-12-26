// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.data.ps1

import java.util.Locale

/** PS1 disc serials (SLUS-01212, SCES-00344, ...), as opposed to PSP ones (ULUS, UCES, NPUH, ...). */
object Ps1Serials {
    private val PREFIXES = setOf(
        "SLUS", "SCUS", "SLES", "SCES", "SLED", "SCED", "SLPS", "SCPS", "SLPM", "SCPM",
        "SLKA", "SCKA", "SLAJ", "SCAJ", "SIPS", "PBPX", "PAPX", "PCPX", "ESPM", "CPCS",
    )
    private val FULL = Regex("""\b([A-Z]{4})[-_. ]?(\d{3})[-_. ]?(\d{2})\b""")
    private val COMPACT = Regex("""\b([A-Z]{4})[-_. ]?(\d{5})\b""")

    private fun compact(serial: String?): String =
        serial.orEmpty().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")

    fun isPs1Serial(serial: String?): Boolean {
        val value = compact(serial)
        return value.length >= 9 && value.take(4) in PREFIXES && value.drop(4).all(Char::isDigit)
    }

    /** "SLUS-01212", the form the PS1 cover repositories use; null if not a PS1 serial. */
    fun normalize(serial: String?): String? {
        if (!isPs1Serial(serial)) return null
        val value = compact(serial)
        return "${value.take(4)}-${value.drop(4)}"
    }

    /** A PS1 serial written in a file name: "Tekken 3 [SLUS-00402].cue". */
    fun fromName(name: String): String? {
        val upper = name.uppercase(Locale.ROOT)
        val match = FULL.find(upper)?.let { it.groupValues[1] + it.groupValues[2] + it.groupValues[3] }
            ?: COMPACT.find(upper)?.let { it.groupValues[1] + it.groupValues[2] }
        return normalize(match)
    }

    /** 'U', 'E' or 'J' from the serial prefix, '?' if unknown. */
    fun region(serial: String): Char {
        val value = compact(serial)
        return when {
            value.startsWith("SLUS") || value.startsWith("SCUS") || value.startsWith("PBPX") -> 'U'
            value.startsWith("SLES") || value.startsWith("SCES") || value.startsWith("SLED") -> 'E'
            value.startsWith("SLPS") || value.startsWith("SCPS") || value.startsWith("SLPM") ||
                value.startsWith("SCPM") || value.startsWith("SIPS") -> 'J'
            else -> '?'
        }
    }

    /** Region from Redump-style name tags: "(USA)", "(Europe)", "(Japan)". */
    fun regionHintForName(name: String): Char? {
        val lower = name.lowercase(Locale.ROOT)
        return when {
            "(usa" in lower || "(us)" in lower -> 'U'
            "(europe" in lower || "(eur" in lower || "(uk)" in lower -> 'E'
            "(japan" in lower || "(jpn" in lower -> 'J'
            else -> null
        }
    }
}
