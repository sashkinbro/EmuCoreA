// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.core

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.sbro.emucorea.data.GameItem
import com.sbro.emucorea.data.GameRepository
import java.io.File
import java.util.Locale
import java.util.function.IntConsumer

/**
 * DLC and game updates live on the emulated memory stick, in PSP/GAME/<GAME_ID>: the core
 * finds DLC files and an update's PBOOT.PBP there, never in the library folder. This moves
 * them there from what the library lists:
 * - a PSN game update (.pkg), unpacked by the core;
 * - a DLC folder (PARAM.PBP and its .EDAT files, no game images), copied whole. A folder
 *   named by the game ID alone (ULUS10336) goes to PSP/GAME; a longer name
 *   (ULUS10336DLC00) marks DLC the game reads as savedata, which goes to PSP/SAVEDATA.
 * Installing again overwrites the same folder, so it never duplicates anything.
 */
object PspDlc {
    private const val TAG = "PspDlc"
    private const val MAX_FOLDER_BYTES = 2L * 1024 * 1024 * 1024
    private val GAME_ID = Regex("^[A-Z]{4}\\d{5}$")
    private val SAVEDATA_DLC_FOLDER = Regex("^[A-Z]{4}\\d{5}[A-Z0-9_-]+$")
    private const val PARAM_SFO = "PARAM.SFO"
    private const val MAX_SFO_BYTES = 64 * 1024
    private val GAME_IMAGE_EXTENSIONS = setOf("iso", "cso", "chd", "zip", "7z", "rar", "cue", "ccd", "mds", "pkg", "elf", "prx")

    enum class Kind { UPDATE_PKG, FOLDER }

    enum class Problem { ARCHIVE, NOT_A_FOLDER, NOT_AN_UPDATE, NO_GAME_ID }

    /**
     * [gameId] names the installed folder under PSP/[area] ("GAME", or "SAVEDATA" for DLC a
     * game reads as savedata).
     */
    data class Plan(val kind: Kind, val gameId: String, val source: String, val area: String = "GAME") {
        /** "GAME/ULUS10336", shown to the user under PSP/. */
        val location: String get() = "$area/$gameId"
    }

    /** A plan to install the entry, or the reason it can't be. */
    data class Check(val plan: Plan?, val problem: Problem?)

    data class PkgInfo(val isGameUpdate: Boolean, val discId: String, val title: String, val updateTitle: String, val version: String)

    fun isPkgName(name: String): Boolean = PspGameFormats.isUpdatePackageName(name)

    /** The memory stick's PSP/GAME. */
    fun gameRoot(context: Context): File = File(NativeApp.dataRoot(context), "PSP/GAME")

    fun installedFolder(context: Context, plan: Plan): File =
        File(NativeApp.dataRoot(context), "PSP/${plan.area}/${plan.gameId}")

    fun readPkg(context: Context, path: String): PkgInfo? {
        val fields = withDescriptor(context, path) { fd, hint -> NativePpsspp.nativeReadPkgInfoFd(fd, hint) } ?: return null
        if (fields.size < 5 || fields[1].isBlank()) return null
        return PkgInfo(fields[0] == "1", fields[1].uppercase(Locale.ROOT), fields[2], fields[3], fields[4])
    }

    /**
     * DLC some games read as savedata: PARAM.SFO in a folder named by the game ID and a suffix
     * (UCES00015MP_QUARRY_KOTH). The library lists it, since it has no PBP to list.
     */
    fun isSavedataDlcEntry(fileName: String, folderName: String?): Boolean =
        fileName.equals(PARAM_SFO, ignoreCase = true) &&
            folderName != null && SAVEDATA_DLC_FOLDER.matches(folderName.uppercase(Locale.ROOT))

    /** "FIRED UP - König des Steinbruchs", from a savedata DLC's PARAM.SFO. */
    fun savedataDlcTitle(context: Context, path: String): String? = runCatching {
        val bytes = openStream(context, path)?.use { input ->
            val buffer = ByteArray(MAX_SFO_BYTES)
            var size = 0
            while (size < buffer.size) {
                val count = input.read(buffer, size, buffer.size - size)
                if (count < 0) break
                size += count
            }
            buffer.copyOf(size)
        } ?: return null
        val fields = PspGameMetadataReader.parseSfo(bytes, setOf("TITLE", "SAVEDATA_TITLE"))
        listOfNotNull(fields["TITLE"], fields["SAVEDATA_TITLE"])
            .filter(String::isNotBlank).distinct().joinToString(" - ").ifBlank { null }
    }.getOrNull()

    private fun openStream(context: Context, path: String): java.io.InputStream? =
        if (path.startsWith("content://")) context.contentResolver.openInputStream(Uri.parse(path))
        else File(path).takeIf(File::isFile)?.inputStream()

    fun check(context: Context, game: GameItem): Check {
        if (ArchiveGamePath.parse(game.path) != null || ArchiveGamePath.isArchiveName(game.fileName)) {
            return Check(null, Problem.ARCHIVE)
        }
        if (isPkgName(game.fileName)) {
            val info = readPkg(context, game.path) ?: return Check(null, Problem.NOT_AN_UPDATE)
            if (!info.isGameUpdate) return Check(null, Problem.NOT_AN_UPDATE)
            return Check(Plan(Kind.UPDATE_PKG, info.discId, game.path), null)
        }
        if (!game.fileName.endsWith(".pbp", ignoreCase = true) && !game.fileName.equals(PARAM_SFO, ignoreCase = true)) {
            return Check(null, Problem.NOT_A_FOLDER)
        }
        val folder = sourceFolder(context, game.path) ?: return Check(null, Problem.NOT_A_FOLDER)
        if (!folder.isDlcOnly()) return Check(null, Problem.NOT_A_FOLDER)
        val folderName = folder.name.uppercase(Locale.ROOT)
        if (SAVEDATA_DLC_FOLDER.matches(folderName)) {
            return Check(Plan(Kind.FOLDER, folder.name, game.path, area = "SAVEDATA"), null)
        }
        val gameId = folderName.takeIf(GAME_ID::matches)
            ?: game.serial?.uppercase(Locale.ROOT)?.replace(Regex("[^A-Z0-9]"), "")?.takeIf(GAME_ID::matches)
            ?: return Check(null, Problem.NO_GAME_ID)
        return Check(Plan(Kind.FOLDER, gameId, game.path), null)
    }

    /** Whether what [plan] installs is already on the memory stick. */
    fun isInstalled(context: Context, plan: Plan): Boolean {
        val target = installedFolder(context, plan)
        return when (plan.kind) {
            Kind.UPDATE_PKG -> File(target, "PBOOT.PBP").isFile
            Kind.FOLDER -> {
                val folder = sourceFolder(context, plan.source) ?: return false
                folder.files().all { (relative, size) -> File(target, relative).let { it.isFile && it.length() == size } }
            }
        }
    }

    /** Installs; null on success, else the error. Off the main thread. */
    fun install(context: Context, plan: Plan, onProgress: (Int) -> Unit): String? = runCatching {
        val root = gameRoot(context).apply { mkdirs() }
        when (plan.kind) {
            Kind.UPDATE_PKG -> (withDescriptor(context, plan.source) { fd, hint ->
                NativePpsspp.nativeInstallPkgFd(fd, hint, root.absolutePath, IntConsumer { onProgress(it) })
            } ?: "The update could not be opened").ifEmpty { null }
            Kind.FOLDER -> {
                val folder = sourceFolder(context, plan.source) ?: return@runCatching "The DLC folder is not reachable"
                val target = installedFolder(context, plan).apply { mkdirs() }
                val files = folder.files()
                val total = files.sumOf { it.second }.coerceAtLeast(1L)
                var copied = 0L
                for ((relative, _) in files) {
                    val out = File(target, relative)
                    out.parentFile?.mkdirs()
                    folder.open(relative).use { input ->
                        out.outputStream().use { output ->
                            val buffer = ByteArray(256 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                                copied += count
                                onProgress((copied * 100 / total).toInt())
                            }
                        }
                    }
                }
                null
            }
        }
    }.getOrElse {
        Log.e(TAG, "Install failed", it)
        it.message ?: it.javaClass.simpleName
    }

    /**
     * Removes what [plan] installed: a DLC folder's files, or an update's PBOOT.PBP and the
     * folder when nothing else is left in it. Other DLC of the same game stays.
     */
    fun remove(context: Context, plan: Plan): Boolean = runCatching {
        val target = installedFolder(context, plan)
        when (plan.kind) {
            Kind.UPDATE_PKG -> File(target, "PBOOT.PBP").delete()
            Kind.FOLDER -> sourceFolder(context, plan.source)?.files()?.forEach { (relative, _) ->
                File(target, relative).delete()
            }
        }
        target.walkBottomUp().filter { it.isDirectory && it.list().isNullOrEmpty() }.forEach { it.delete() }
        true
    }.getOrDefault(false)

    private fun <T> withDescriptor(context: Context, path: String, block: (Int, String) -> T): T? = runCatching {
        if (path.startsWith("content://")) {
            context.contentResolver.openFileDescriptor(Uri.parse(path), "r")?.use { pfd ->
                block(pfd.fd, DocumentPathResolver.getDisplayName(context, path))
            }
        } else {
            android.os.ParcelFileDescriptor.open(File(path), android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                block(pfd.fd, File(path).name)
            }
        }
    }.onFailure { Log.w(TAG, "Unable to open $path", it) }.getOrNull()

    /** The folder holding a DLC's PBP, local or a document tree one. */
    private interface SourceFolder {
        val name: String
        /** Every file, as (path relative to the folder, size). */
        fun files(): List<Pair<String, Long>>
        fun open(relative: String): java.io.InputStream
    }

    private fun SourceFolder.isDlcOnly(): Boolean {
        val files = files()
        if (files.isEmpty() || files.sumOf { it.second } > MAX_FOLDER_BYTES) return false
        return files.none { (relative, _) ->
            val name = relative.substringAfterLast('/')
            name.equals("EBOOT.PBP", ignoreCase = true) ||
                name.substringAfterLast('.', "").lowercase(Locale.ROOT) in GAME_IMAGE_EXTENSIONS
        }
    }

    private fun sourceFolder(context: Context, path: String): SourceFolder? {
        if (!path.startsWith("content://")) {
            val dir = File(path).parentFile?.takeIf(File::isDirectory) ?: return null
            return object : SourceFolder {
                override val name = dir.name
                override fun files() = dir.walkTopDown().filter(File::isFile)
                    .map { it.relativeTo(dir).path.replace('\\', '/') to it.length() }.toList()
                override fun open(relative: String) = File(dir, relative).inputStream()
            }
        }
        val dir = GameRepository().findDocumentParent(context, Uri.parse(path)) ?: return null
        return object : SourceFolder {
            override val name = dir.name.orEmpty()
            private val listing by lazy {
                val out = LinkedHashMap<String, DocumentFile>()
                fun walk(folder: DocumentFile, prefix: String, depth: Int) {
                    if (depth > 4) return
                    for (child in folder.listFiles()) {
                        val childName = child.name ?: continue
                        if (child.isDirectory) walk(child, "$prefix$childName/", depth + 1)
                        else out["$prefix$childName"] = child
                    }
                }
                walk(dir, "", 0)
                out
            }
            override fun files() = listing.map { (relative, doc) -> relative to doc.length() }
            override fun open(relative: String) = context.contentResolver.openInputStream(listing.getValue(relative).uri)
                ?: error("Cannot open $relative")
        }
    }
}
