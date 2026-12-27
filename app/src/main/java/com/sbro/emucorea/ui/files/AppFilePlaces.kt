// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.files

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Texture
import androidx.compose.ui.graphics.vector.ImageVector
import com.sbro.emucorea.R
import com.sbro.emucorea.core.EmulatorStorage
import com.sbro.emucorea.data.AppPreferences
import com.sbro.emucorea.data.files.AppFileStore
import java.io.File

/** A folder of the app that the file manager calls by what it is for. */
internal class AppFilePlace(
    val folder: File,
    @param:StringRes val title: Int,
    val icon: ImageVector,
    /** Written by the app itself: the user can look and copy, nothing more. */
    val service: Boolean = false
)

/** The app's own folders that the file manager opens. */
internal class AppFilePlaces(
    /** What the first page shows after the places: the rest of this folder. New files on that page go here. */
    val root: File,
    val places: List<AppFilePlace>,
    /** More folders that have to stay where they are. */
    fixed: List<File> = emptyList()
) {
    val store = AppFileStore(
        roots = listOf(root) + places.map { it.folder },
        fixed = places.map { it.folder } + fixed,
        readOnly = places.filter { it.service }.map { it.folder }
    )

    fun placeOf(folder: File): AppFilePlace? = places.find { it.folder == folder }

    companion object {
        fun of(context: Context): AppFilePlaces {
            val data = EmulatorStorage.runtimeDirectories(context, AppPreferences(context).getEmulatorDataPathSync())
            val root = data.memoryCards.parentFile!!
            val psp = File(root, "PSP")
            // Settings, lists and caches that the app and the core write themselves.
            val service = listOf("app-state", "inis", "cache", "resources").map { File(root, it) }.filter(File::isDirectory)
            return AppFilePlaces(
                root,
                listOf(
                    AppFilePlace(File(psp, "SAVEDATA"), R.string.files_place_saves, Icons.Rounded.Save),
                    AppFilePlace(data.saveStates, R.string.files_place_states, Icons.Rounded.History),
                    AppFilePlace(data.textures, R.string.files_place_textures, Icons.Rounded.Texture),
                    AppFilePlace(File(psp, "GAME"), R.string.files_place_addons, Icons.Rounded.Extension),
                    AppFilePlace(data.cheats, R.string.files_place_cheats, Icons.Rounded.Code),
                    AppFilePlace(data.patches, R.string.files_place_patches, Icons.Rounded.Build),
                    AppFilePlace(data.logs, R.string.files_place_logs, Icons.Rounded.Description)
                ) + service.map { AppFilePlace(it, R.string.files_place_service, Icons.Rounded.Lock, service = true) },
                fixed = listOf(data.memoryCards)
            )
        }
    }
}
