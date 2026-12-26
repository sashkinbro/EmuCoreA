// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.xmb

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.Log
import com.sbro.emucorea.data.AppPreferences
import com.sbro.emucorea.data.CoverArtRepository
import com.sbro.emucorea.data.CustomGameCoverRepository
import com.sbro.emucorea.data.GameItem
import com.sbro.emucorea.data.ps1.Ps1Serials
import com.sbro.emucorea.data.ps1.isPs1Game
import java.io.File

/**
 * The XMB icon of a PS1 game. A PS1 disc has no ICON0, so, as a real PSP does with
 * a PS1 EBOOT's square icon, the flat cover scan stands in for it: the user's custom
 * cover first, else the PS1 cover for the disc serial. Written as a square PNG, the
 * only format the native XMB decodes. Call off the main thread: it may download.
 */
object XmbPs1Icon {
    private const val TAG = "XmbPs1Icon"
    private const val SIZE = 160

    fun isPs1(game: GameItem): Boolean = game.isPs1Game()

    /** Path of the icon PNG, or null when the game is not PS1 or has no cover. */
    fun iconFor(context: Context, game: GameItem): String? {
        if (!isPs1(game)) return null
        val custom = CustomGameCoverRepository(context).findCustomCoverPath(game.path)
            ?.takeIf { !it.startsWith("content://") && File(it).isFile }
        val ps1Serial = Ps1Serials.normalize(game.serial)
        val source = custom ?: ps1Serial?.let {
            CoverArtRepository(context).downloadCover(
                it, styleOverride = AppPreferences.COVER_ART_STYLE_DEFAULT, ignoreDisabled = true,
            )
        } ?: return null
        val key = custom?.let { "custom_" + Integer.toHexString(it.hashCode()) + "_" + File(it).lastModified() }
            ?: ps1Serial!!
        val target = File(File(context.cacheDir, "xmb_ps1_icons").apply { mkdirs() }, "$key.png")
        if (target.isFile && target.length() > 0) return target.absolutePath
        return runCatching { writeSquareIcon(File(source), target) }
            .onFailure { Log.w(TAG, "Unable to make the XMB icon for ${game.fileName}", it) }
            .getOrNull()
    }

    private fun writeSquareIcon(source: File, target: File): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= SIZE && bounds.outHeight / (sample * 2) >= SIZE) sample *= 2
        val cover = BitmapFactory.decodeFile(source.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val icon = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        try {
            val scale = minOf(SIZE.toFloat() / cover.width, SIZE.toFloat() / cover.height)
            val w = (cover.width * scale).toInt().coerceAtLeast(1)
            val h = (cover.height * scale).toInt().coerceAtLeast(1)
            val left = (SIZE - w) / 2
            val top = (SIZE - h) / 2
            Canvas(icon).drawBitmap(cover, null, Rect(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
            val temp = File(target.parentFile, target.name + ".tmp")
            temp.outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            return target.absolutePath
        } finally {
            cover.recycle()
            icon.recycle()
        }
    }
}
