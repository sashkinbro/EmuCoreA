// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.data

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

data class RemoteTexturePart(
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String
)

data class RemoteTexturePack(
    val id: String,
    val name: String,
    val gameTitle: String,
    val serials: List<String>,
    val version: String,
    val authors: List<String>,
    val credits: String,
    val description: String,
    val downloadUrl: String,
    val sourceUrl: String,
    val license: String,
    val sizeBytes: Long,
    val sha256: String,
    val fileCount: Int,
    val previewUrls: List<String>,
    val parts: List<RemoteTexturePart> = emptyList()
)

data class RemoteCheatPack(
    val id: String,
    val title: String,
    val serials: List<String>,
    val crc: String,
    val authors: List<String>,
    val description: String,
    val downloadUrl: String,
    val sourceUrl: String,
    val sourceName: String,
    val license: String,
    val blockCount: Int,
    val sha256: String = ""
)

data class RemoteCatalogResult<T>(
    val entries: List<T>,
    val fromCache: Boolean,
    val error: Throwable? = null,
    val cacheHit: Boolean = false
)

class RemoteContentCatalogRepository(context: Context) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }
    private val cacheDir = File(appContext.filesDir, "remote-content").apply { mkdirs() }

    fun loadTextureCatalog(forceRefresh: Boolean = false): RemoteCatalogResult<RemoteTexturePack> = loadCatalog(
        urls = TEXTURE_CATALOG_URLS,
        cacheFile = File(cacheDir, "textures-v1.json"),
        parser = ::parseTextureCatalog,
        forceRefresh = forceRefresh
    )

    fun loadCheatCatalog(forceRefresh: Boolean = false): RemoteCatalogResult<RemoteCheatPack> = loadCatalog(
        urls = CHEAT_CATALOG_URLS,
        cacheFile = File(cacheDir, "cheats-v1.json"),
        parser = ::parseCheatCatalog,
        forceRefresh = forceRefresh
    )

    fun downloadCheatText(pack: RemoteCheatPack): String {
        require(pack.downloadUrl.isHttpsUrl()) { "Cheat download must use HTTPS" }
        var lastError: Throwable? = null
        // Same file through GitHub raw, github.com/raw and jsDelivr, so one blocked host does not break installs.
        githubFileMirrors(pack.downloadUrl).forEach { url ->
            val text = runCatching {
                val bytes = fetchBytes(url, MAX_CHEAT_BYTES)
                if (pack.sha256.isNotEmpty()) {
                    val actual = MessageDigest.getInstance("SHA-256").digest(bytes)
                        .joinToString("") { byte -> "%02x".format(byte) }
                    require(actual == pack.sha256) { "Cheat pack failed its integrity check" }
                }
                bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").also { text ->
                    require(
                        text.lineSequence().any { line ->
                            val trimmed = line.trim()
                            if (trimmed.isEmpty() || trimmed.startsWith("//") || trimmed.startsWith("#")) {
                                return@any false
                            }
                            val candidate = trimmed.substringBefore("//").substringBefore("#").trim()
                            if (candidate.isEmpty()) {
                                return@any false
                            }
                            candidate.startsWith("patch=", ignoreCase = true) ||
                                candidate.startsWith("dpatch=", ignoreCase = true) ||
                                RAW_CHEAT_CODE_REGEX.matchEntire(candidate) != null ||
                                LIBRETRO_CHEAT_CODE_REGEX.containsMatchIn(candidate)
                        }
                    ) { "Downloaded file does not contain supported cheat codes" }
                }
            }.onFailure { lastError = it }.getOrNull()
            if (text != null) return text
        }
        throw lastError ?: IOException("Cheat download failed")
    }

    private fun <T> loadCatalog(
        urls: List<String>,
        cacheFile: File,
        parser: (String) -> List<T>,
        forceRefresh: Boolean
    ): RemoteCatalogResult<T> {
        if (!forceRefresh && cacheFile.isFile) {
            val cacheAge = (System.currentTimeMillis() - cacheFile.lastModified()).coerceAtLeast(0L)
            if (cacheAge <= CATALOG_CACHE_TTL_MS) {
                runCatching { parser(cacheFile.readText()) }
                    .getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { entries ->
                        // A fresh cache is the normal fast path, not an offline fallback warning.
                        return RemoteCatalogResult(entries, fromCache = false, cacheHit = true)
                    }
            }
        }
        var lastError: Throwable? = null
        urls.forEach { url ->
            val result = runCatching {
                val raw = fetchBytes(url, MAX_CATALOG_BYTES).toString(Charsets.UTF_8)
                val parsed = parser(raw)
                require(parsed.isNotEmpty()) { "Remote catalog is empty" }
                writeAtomically(cacheFile, raw)
                parsed
            }
            result.getOrNull()?.let { return RemoteCatalogResult(it, fromCache = false) }
            lastError = result.exceptionOrNull()
        }
        if (cacheFile.exists()) {
            runCatching { parser(cacheFile.readText()) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?.let { return RemoteCatalogResult(it, fromCache = true, error = lastError, cacheHit = true) }
        }
        return RemoteCatalogResult(emptyList(), fromCache = false, error = lastError)
    }

    private fun parseTextureCatalog(raw: String): List<RemoteTexturePack> {
        val root = json.parseToJsonElement(raw).jsonObject
        require(root.int("schemaVersion") == 1) { "Unsupported texture catalog version" }
        return root.array("entries").mapNotNull { element ->
            val item = element.jsonObject
            runCatching {
                RemoteTexturePack(
                    id = item.requiredString("id"),
                    name = item.requiredString("name"),
                    gameTitle = item.requiredString("gameTitle"),
                    serials = item.stringList("serials").mapNotNull(::normalizeSerial).distinct(),
                    version = item.requiredString("version"),
                    authors = item.stringList("authors").filter(String::isNotBlank),
                    credits = item.string("credits"),
                    description = item.string("description"),
                    downloadUrl = item.requiredString("downloadUrl").requireHttps(),
                    sourceUrl = item.requiredString("sourceUrl").requireHttps(),
                    license = item.string("license"),
                    sizeBytes = item.long("sizeBytes"),
                    sha256 = item.requiredString("sha256").uppercase(Locale.US),
                    fileCount = item.int("fileCount"),
                    previewUrls = item.stringList("previewUrls").filter(String::isHttpsUrl),
                    parts = item.array("parts").map { partElement ->
                        val part = partElement.jsonObject
                        RemoteTexturePart(
                            downloadUrl = part.requiredString("downloadUrl").requireHttps(),
                            sizeBytes = part.long("sizeBytes"),
                            sha256 = part.requiredString("sha256").uppercase(Locale.US)
                        )
                    }
                ).also { pack ->
                    require(pack.serials.isNotEmpty())
                    require(pack.authors.isNotEmpty())
                    require(pack.sizeBytes in 1..MAX_TEXTURE_ARCHIVE_BYTES)
                    require(pack.sha256.matches(Regex("[0-9A-F]{64}")))
                    require(pack.fileCount > 0)
                    require(pack.parts.isEmpty() || pack.parts.sumOf(RemoteTexturePart::sizeBytes) == pack.sizeBytes)
                    pack.parts.forEach { part ->
                        require(part.sizeBytes in 1..MAX_TEXTURE_PART_BYTES)
                        require(part.sha256.matches(Regex("[0-9A-F]{64}")))
                    }
                }
            }.getOrNull()
        }.distinctBy(RemoteTexturePack::id)
    }

    private fun parseCheatCatalog(raw: String): List<RemoteCheatPack> {
        val root = json.parseToJsonElement(raw).jsonObject
        require(root.int("schemaVersion") == 1) { "Unsupported cheat catalog version" }
        return root.array("entries").mapNotNull { element ->
            val item = element.jsonObject
            runCatching {
                RemoteCheatPack(
                    id = item.requiredString("id"),
                    title = item.requiredString("title"),
                    serials = item.stringList("serials").mapNotNull(::normalizeSerial).distinct(),
                    crc = item.string("crc").uppercase(Locale.US),
                    authors = item.stringList("authors").filter(String::isNotBlank),
                    description = item.string("description"),
                    downloadUrl = item.requiredString("downloadUrl").requireHttps(),
                    sourceUrl = item.requiredString("sourceUrl").requireHttps(),
                    sourceName = item.requiredString("sourceName"),
                    license = item.string("license"),
                    blockCount = item.int("blockCount"),
                    sha256 = item.string("sha256").trim().lowercase(Locale.US)
                ).also { pack ->
                    require(pack.crc.isEmpty() || pack.crc.matches(Regex("[0-9A-F]{8}")))
                    require(pack.authors.isNotEmpty())
                    require(pack.blockCount > 0)
                    require(pack.sha256.isEmpty() || pack.sha256.matches(Regex("[0-9a-f]{64}")))
                }
            }.getOrNull()
        }.distinctBy(RemoteCheatPack::id)
    }

    private fun fetchBytes(url: String, maxBytes: Long): ByteArray {
        require(url.isHttpsUrl()) { "Only HTTPS downloads are allowed" }
        val connection = openConnection(url)
        return try {
            val contentLength = connection.contentLengthLong
            if (contentLength > maxBytes) throw IOException("Response is too large")
            connection.inputStream.buffered().use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) throw IOException("Response is too large")
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 45_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("Accept", "application/json, application/octet-stream, text/plain, */*")
        connection.setRequestProperty("User-Agent", "EmuCoreA-Android")
        connection.connect()
        if (connection.responseCode !in 200..299) {
            val code = connection.responseCode
            connection.disconnect()
            throw IOException("HTTP $code")
        }
        return connection
    }

    private fun writeAtomically(target: File, contents: String) {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeText(contents)
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
    }

    private companion object {
        const val MAX_CATALOG_BYTES = 8L * 1024L * 1024L
        const val MAX_CHEAT_BYTES = 2L * 1024L * 1024L
        // Matches TexturePackRepository.MAX_ARCHIVE_BYTES so a catalog pack that
    // downloads successfully can always be installed.
    const val MAX_TEXTURE_ARCHIVE_BYTES = 12L * 1024L * 1024L * 1024L
        const val MAX_TEXTURE_PART_BYTES = 2L * 1024L * 1024L * 1024L
        const val CATALOG_CACHE_TTL_MS = 6L * 60L * 60L * 1000L

        val RAW_CHEAT_CODE_REGEX = Regex("[0-9A-Fa-f]{8}[\\s:+-]+[0-9A-Fa-f]{1,8}")
        val LIBRETRO_CHEAT_CODE_REGEX = Regex("^cheat\\d+_code\\s*=", RegexOption.IGNORE_CASE)

        val TEXTURE_CATALOG_URLS = listOf(
            "https://raw.githubusercontent.com/sashkinbro/EmuCoreA-Textures/main/textures.json",
            "https://github.com/sashkinbro/EmuCoreA-Textures/raw/main/textures.json",
            "https://cdn.jsdelivr.net/gh/sashkinbro/EmuCoreA-Textures@main/textures.json"
        )
        val CHEAT_CATALOG_URLS = listOf(
            "https://raw.githubusercontent.com/sashkinbro/EmuCoreA-Cheat/main/cheats.json",
            "https://github.com/sashkinbro/EmuCoreA-Cheat/raw/main/cheats.json",
            "https://cdn.jsdelivr.net/gh/sashkinbro/EmuCoreA-Cheat@main/cheats.json"
        )
    }
}

private fun JsonObject.array(name: String): JsonArray = get(name)?.jsonArray ?: JsonArray(emptyList())
private fun JsonObject.string(name: String): String = get(name)?.jsonPrimitive?.content.orEmpty()
private fun JsonObject.requiredString(name: String): String = string(name).trim().also { require(it.isNotEmpty()) }
private fun JsonObject.int(name: String): Int = get(name)?.jsonPrimitive?.content?.toIntOrNull() ?: 0
private fun JsonObject.long(name: String): Long = get(name)?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
private fun JsonObject.stringList(name: String): List<String> =
    get(name)?.jsonArray?.mapNotNull { it.jsonPrimitive.content.trim().takeIf(String::isNotEmpty) }.orEmpty()

private fun String.requireHttps(): String = trim().also { require(it.isHttpsUrl()) }
private fun String.isHttpsUrl(): Boolean = startsWith("https://", ignoreCase = true)

private fun normalizeSerial(value: String): String? {
    val compact = value.trim().uppercase(Locale.US).replace(Regex("[-_ ]"), "")
    if (!compact.matches(Regex("[A-Z]{4}[0-9]{5}"))) return null
    return "${compact.take(4)}-${compact.drop(4)}"
}

/**
 * Mirrors for a file in a GitHub repository: the raw URL itself, github.com/raw and jsDelivr.
 * Other URLs (release assets, external hosts) have no mirror and are returned as they are.
 */
internal fun githubFileMirrors(url: String): List<String> {
    val prefix = "https://raw.githubusercontent.com/"
    if (!url.startsWith(prefix)) return listOf(url)
    val segments = url.removePrefix(prefix).split('/', limit = 4)
    if (segments.size < 4 || segments.any(String::isEmpty)) return listOf(url)
    val (owner, repo, ref, path) = segments
    return listOf(
        url,
        "https://github.com/$owner/$repo/raw/$ref/$path",
        "https://cdn.jsdelivr.net/gh/$owner/$repo@$ref/$path"
    )
}
