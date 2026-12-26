// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.core

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.File
import java.util.function.IntConsumer

/**
 * The PSP firmware the emulator itself uses, in the core's `PSP/NAND`
 * (flash0/flash1). The core installs one on its own when a game whose disc
 * carries an updater boots; this is the manual side: status, install from an
 * updater the user picks, and removal.
 *
 * Separate from the XMB mode's resources (XmbFirmwareInstaller), which only
 * keep the interface assets.
 */
object PspFirmware {
    private const val TAG = "PspFirmware"

    /** What PS1 games the installed firmware's POPS can run (Core/HLE/PopsBoot.cpp). */
    enum class Ps1Support {
        /** 6.00 to 6.61: PS1 Classics EBOOTs and disc images. */
        Full,
        /** 3.95 to 5.55: disc images and converted EBOOTs only. */
        DiscImagesOnly,
        None,
    }

    data class Status(
        val version: String,
        val kernelModules: Int,
        val fonts: Int,
        val hasPs1Manager: Boolean,
        val hasXmb: Boolean,
    ) {
        /** Anything usable is there: a firmware's kernel modules or at least its fonts. */
        val installed: Boolean get() = kernelModules > 0 || fonts > 0

        val ps1Support: Ps1Support
            get() {
                if (!hasPs1Manager) return Ps1Support.None
                val number = versionToInt(version)
                return when {
                    number in 600..661 -> Ps1Support.Full
                    number in 395..555 -> Ps1Support.DiscImagesOnly
                    else -> Ps1Support.None
                }
            }

        companion object {
            val NONE = Status("", 0, 0, hasPs1Manager = false, hasXmb = false)
        }
    }

    fun nandDirectory(context: Context): File = File(NativeApp.dataRoot(context), "PSP/NAND")

    /** A game is running and has flash0 mounted, so the NAND must not change now. */
    fun isLocked(): Boolean = NativeApp.hasOwnedVm()

    /** Blocking file reads; call off the main thread. */
    fun status(context: Context): Status {
        if (!NativePpsspp.ensureLoaded()) return Status.NONE
        val values = runCatching { NativePpsspp.nativeReadFirmwareInfo(nandDirectory(context).absolutePath) }
            .onFailure { Log.w(TAG, "cannot read the installed firmware", it) }
            .getOrNull() ?: return Status.NONE
        return Status(
            version = values.getOrNull(0).orEmpty(),
            kernelModules = values.getOrNull(1)?.toIntOrNull() ?: 0,
            fonts = values.getOrNull(2)?.toIntOrNull() ?: 0,
            hasPs1Manager = values.getOrNull(3) == "1",
            hasXmb = values.getOrNull(4) == "1",
        )
    }

    /**
     * Installs the firmware in the updater at [uri] (an updater EBOOT.PBP, a
     * game disc with one, or a DATA.BIN). Blocking; call off the main thread.
     * Returns null on success, otherwise the core's error.
     */
    fun install(context: Context, uri: Uri, onProgress: (Int) -> Unit): String? {
        if (isLocked()) return "A game is running"
        if (!NativePpsspp.ensureLoaded()) return "The native core is unavailable"
        val hint = runCatching { DocumentPathResolver.getDisplayName(context, uri.toString()) }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: DocumentPathResolver.getFallbackDisplayName(uri.toString())
        return runCatching {
            val descriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: error("cannot open $uri")
            descriptor.use {
                NativePpsspp.nativeInstallFirmwareFd(
                    it.fd,
                    hint,
                    nandDirectory(context).absolutePath,
                    IntConsumer { percent -> onProgress(percent.coerceIn(0, 100)) },
                )
            }
        }.fold(
            onSuccess = { error -> error.takeIf { it.isNotEmpty() } },
            onFailure = { error ->
                Log.e(TAG, "firmware install from $hint failed", error)
                error.message ?: error.javaClass.simpleName
            },
        )
    }

    /** Deletes the installed firmware. Blocking. Returns null on success, otherwise the error. */
    fun erase(context: Context): String? {
        if (isLocked()) return "A game is running"
        if (!NativePpsspp.ensureLoaded()) return "The native core is unavailable"
        return NativePpsspp.nativeEraseFirmware(nandDirectory(context).absolutePath).takeIf { it.isNotEmpty() }
    }

    /** "6.61" -> 661, the core's FirmwareVersionToInt: a one-digit minor part is tens. 0 if not a version. */
    internal fun versionToInt(version: String): Int {
        val parts = version.trim().split('.')
        if (parts.size != 2) return 0
        val major = parts[0].toIntOrNull() ?: return 0
        val minorText = parts[1].takeIf { it.isNotEmpty() && it.length <= 2 && it.all(Char::isDigit) } ?: return 0
        val minor = if (minorText.length == 1) minorText.toInt() * 10 else minorText.toInt()
        return major * 100 + minor
    }
}
