// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.core

import java.util.Locale

/** File candidates accepted by Core/Loaders.cpp; Archive contents are checked before launch. */
object PspGameFormats {
    /**
     * PS1 disc descriptions: a cue sheet, CloneCD's .ccd and Alcohol's .mds. Their
     * track files sit next to them, so they only boot from a folder (by URI, through
     * the core's storage bridge), never from inside an archive. The tracks (.bin,
     * .img, .sub) are not listed: the sheet stands for the whole disc.
     */
    val ps1DiscSheetExtensions = setOf("cue", "ccd", "mds")

    /** A PSN game update package: listed with the DLC and installed, never booted. */
    const val UPDATE_PACKAGE_EXTENSION = "pkg"

    val extensions = setOf("iso", "cso", "chd", "pbp", "elf", "prx", "plf", "zip", "rar", "7z") +
        ps1DiscSheetExtensions + UPDATE_PACKAGE_EXTENSION

    /** Shown to the user as PS1 formats: disc sheets, CHD discs and PS1 EBOOTs (.pbp). */
    val ps1DisplayExtensions = ps1DiscSheetExtensions + setOf("chd", "pbp")

    /** Shown to the user as PSP formats. */
    val pspDisplayExtensions = extensions - ps1DiscSheetExtensions - UPDATE_PACKAGE_EXTENSION

    fun isUpdatePackageName(name: String): Boolean =
        name.substringAfterLast('.', "").equals(UPDATE_PACKAGE_EXTENSION, ignoreCase = true)

    fun isPs1DiscSheetName(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase(Locale.ROOT) in ps1DiscSheetExtensions

    fun isSupportedName(name: String): Boolean {
        val fileName = name.substringAfterLast('/').lowercase(Locale.ROOT)
        return fileName.substringAfterLast('.', "") in extensions ||
            fileName == "eboot.bin" || fileName == "boot.bin"
    }
}
