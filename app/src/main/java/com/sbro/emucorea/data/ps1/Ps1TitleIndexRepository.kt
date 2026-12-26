// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.data.ps1

import android.content.Context
import java.util.Locale
import kotlinx.serialization.json.Json

/**
 * Offline PS1 serial -> English title index (catalog/ps1_titles.json, generated from the
 * Redump/No-Intro PlayStation metadata in libretro-database; shared with EmuCoreR).
 * Lets the library recover a disc serial from a conventionally named dump, so the PS1
 * cover can be fetched for it.
 */
class Ps1TitleIndexRepository(context: Context) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    fun titleForSerial(serial: String?): String? {
        val key = compactSerial(serial) ?: return null
        return loadIndex()[key]
    }

    /** Best-effort reverse lookup from a title; [regionHint] is 'U', 'E' or 'J'. */
    fun serialForTitle(title: String?, regionHint: Char? = null): String? {
        val key = normalizeTitle(title) ?: return null
        val candidates = loadReverseIndex()[key].orEmpty()
        if (candidates.isEmpty()) return null
        if (regionHint != null) {
            candidates.firstOrNull { Ps1Serials.region(it) == regionHint }?.let { return it }
        }
        return candidates.first()
    }

    private fun loadReverseIndex(): Map<String, List<String>> {
        cachedReverseIndex?.let { return it }
        synchronized(cacheLock) {
            cachedReverseIndex?.let { return it }
            val reverse = LinkedHashMap<String, MutableList<String>>()
            loadIndex().forEach { (serial, title) ->
                val key = normalizeTitle(title) ?: return@forEach
                reverse.getOrPut(key) { mutableListOf() }.add(serial)
            }
            // Prefer NTSC-U, then Europe, then Japan, then anything else.
            val ordered = reverse.mapValues { (_, serials) ->
                serials.sortedBy { serial ->
                    REGION_PRIORITY.indexOf(Ps1Serials.region(serial)).let { if (it < 0) REGION_PRIORITY.size else it }
                }
            }
            cachedReverseIndex = ordered
            return ordered
        }
    }

    private fun loadIndex(): Map<String, String> {
        cachedIndex?.let { return it }
        synchronized(cacheLock) {
            cachedIndex?.let { return it }
            val parsed = runCatching {
                appContext.assets.open(ASSET_PATH).bufferedReader().use { reader ->
                    json.decodeFromString<Map<String, String>>(reader.readText())
                }
            }.getOrDefault(emptyMap())
            cachedIndex = parsed
            return parsed
        }
    }

    private fun compactSerial(serial: String?): String? =
        serial?.uppercase(Locale.ROOT)?.replace(Regex("[^A-Z0-9]"), "")?.takeIf { it.length >= 6 }

    private companion object {
        private const val ASSET_PATH = "catalog/ps1_titles.json"
        private val cacheLock = Any()
        private val REGION_PRIORITY = listOf('U', 'E', 'J')

        @Volatile
        private var cachedIndex: Map<String, String>? = null

        @Volatile
        private var cachedReverseIndex: Map<String, List<String>>? = null

        fun normalizeTitle(title: String?): String? {
            val normalized = title
                ?.lowercase(Locale.ROOT)
                ?.replace(Regex("""\[[^]]*]|\([^)]*\)"""), " ")
                ?.replace(Regex("""\b(disc|disk|cd|dvd)\s*\d+\b"""), " ")
                ?.replace(Regex("""\b(usa|us|europe|eur|japan|jpn|asia|korea|world|rev\s*[a-z0-9]+|beta|demo|proto)\b"""), " ")
                ?.replace(Regex("""[^a-z0-9]+"""), " ")
                ?.replace(Regex("""\s+"""), " ")
                ?.trim()
                .orEmpty()
            return normalized.takeIf { it.length >= 3 }
        }
    }
}
