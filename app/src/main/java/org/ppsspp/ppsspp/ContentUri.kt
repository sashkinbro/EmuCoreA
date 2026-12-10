// SPDX-FileCopyrightText: 2026 SBRO
// SPDX-License-Identifier: GPL-2.0-or-later

package org.ppsspp.ppsspp

import android.app.Activity
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.util.Log
import androidx.annotation.Keep
import java.io.FileNotFoundException
import java.util.Locale

/**
 * The Storage Access Framework callbacks PPSSPP's Common/File/AndroidStorage.cpp
 * calls, so the core can open and list content:// documents itself (a PS1 cue
 * sheet's tracks, a PS1 EBOOT's folder). A Kotlin port of PPSSPP's
 * android/src/org/ppsspp/ppsspp/ContentUri.java: same names, signatures and
 * result formats.
 *
 * Only uses the persisted read/write grants the app already holds for the
 * folders the user picked. The Activity argument is required by the native
 * signatures; the application context is what is actually used.
 */
@Keep
object ContentUri {
    private const val TAG = "ContentUri"

    // Matches StorageError in AndroidStorage.h.
    private const val STORAGE_ERROR_SUCCESS = 0
    private const val STORAGE_ERROR_UNKNOWN = -1
    private const val STORAGE_ERROR_NOT_FOUND = -2
    private const val STORAGE_ERROR_DISK_FULL = -3

    private val FILE_INFO_PROJECTION = arrayOf(
        DocumentsContract.Document.COLUMN_DISPLAY_NAME, // 0
        DocumentsContract.Document.COLUMN_SIZE, // 1
        DocumentsContract.Document.COLUMN_FLAGS, // 2
        DocumentsContract.Document.COLUMN_MIME_TYPE, // 3
        DocumentsContract.Document.COLUMN_LAST_MODIFIED, // 4
    )

    private fun context(activity: Activity?): Context? = activity?.applicationContext

    private fun errorFromException(e: Exception): Int {
        if (e is FileNotFoundException) return STORAGE_ERROR_NOT_FOUND
        val message = e.message.orEmpty()
        return if ("ENOSPC" in message || "No space left" in message) STORAGE_ERROR_DISK_FULL else STORAGE_ERROR_UNKNOWN
    }

    /** "F|size|name|lastModified" or "D|0|name|lastModified"; null for virtual/partial or filtered out. */
    private fun cursorToString(c: Cursor, prefixLowercase: String?): String? {
        val flags = c.getInt(2)
        if (flags and (DocumentsContract.Document.FLAG_PARTIAL or DocumentsContract.Document.FLAG_VIRTUAL_DOCUMENT) != 0) {
            return null
        }
        val name = c.getString(0) ?: return null
        if (!prefixLowercase.isNullOrEmpty() && !name.regionMatches(0, prefixLowercase, 0, prefixLowercase.length, ignoreCase = true)) {
            return null
        }
        val isDirectory = DocumentsContract.Document.MIME_TYPE_DIR == c.getString(3)
        val size = if (isDirectory) 0L else c.getLong(1)
        return (if (isDirectory) "D|" else "F|") + size + "|" + name + "|" + c.getLong(4)
    }

    /** A document URI the provider accepts as a parent, for a tree URI or a tree document URI. */
    private fun documentUri(context: Context, uriString: String): Uri {
        val uri = Uri.parse(uriString)
        return if (DocumentsContract.isDocumentUri(context, uri)) uri
        else DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri))
    }

    @Keep
    @JvmStatic
    fun openContentUri(activity: Activity?, uriString: String, mode: String): Int {
        val context = context(activity) ?: return STORAGE_ERROR_UNKNOWN
        return try {
            context.contentResolver.openFileDescriptor(Uri.parse(uriString), mode)?.detachFd()
                ?: STORAGE_ERROR_UNKNOWN
        } catch (_: FileNotFoundException) {
            STORAGE_ERROR_NOT_FOUND
        } catch (_: IllegalArgumentException) {
            STORAGE_ERROR_NOT_FOUND
        } catch (e: Exception) {
            Log.e(TAG, "openContentUri: $e")
            errorFromException(e)
        }
    }

    @Keep
    @JvmStatic
    fun listContentUriDir(activity: Activity?, uriString: String, prefix: String?): Array<String> {
        val context = context(activity) ?: return arrayOf("X")
        return try {
            val uri = Uri.parse(uriString)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(uri, DocumentsContract.getDocumentId(uri))
            val prefixLowercase = prefix?.lowercase(Locale.ROOT)
            val listing = ArrayList<String>()
            context.contentResolver.query(children, FILE_INFO_PROJECTION, null, null, null)?.use { c ->
                while (c.moveToNext()) cursorToString(c, prefixLowercase)?.let(listing::add)
            } ?: return arrayOf("X")
            listing.toTypedArray()
        } catch (_: IllegalArgumentException) {
            arrayOf("X")
        } catch (e: Exception) {
            Log.e(TAG, "listContentUriDir: $e")
            arrayOf("X")
        }
    }

    @Keep
    @JvmStatic
    fun contentUriGetFileInfo(activity: Activity?, fileName: String): String? {
        val context = context(activity) ?: return null
        return try {
            context.contentResolver.query(Uri.parse(fileName), FILE_INFO_PROJECTION, null, null, null)?.use { c ->
                if (c.moveToFirst()) cursorToString(c, null) else null
            }
        } catch (e: Exception) {
            Log.w(TAG, "contentUriGetFileInfo: $e")
            null
        }
    }

    @Keep
    @JvmStatic
    fun contentUriFileExists(activity: Activity?, fileUri: String): Boolean {
        val context = context(activity) ?: return false
        return try {
            context.contentResolver.query(
                Uri.parse(fileUri), arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null,
            )?.use { it.count > 0 } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun createDocument(activity: Activity?, parentUriString: String, mimeType: String, name: String): Int {
        val context = context(activity) ?: return STORAGE_ERROR_UNKNOWN
        return try {
            val created = DocumentsContract.createDocument(
                context.contentResolver, documentUri(context, parentUriString), mimeType, name,
            )
            if (created != null) STORAGE_ERROR_SUCCESS else STORAGE_ERROR_UNKNOWN
        } catch (e: Exception) {
            Log.e(TAG, "createDocument: $e")
            errorFromException(e)
        }
    }

    @Keep
    @JvmStatic
    fun contentUriCreateDirectory(activity: Activity?, rootTreeUri: String, dirName: String): Int =
        createDocument(activity, rootTreeUri, DocumentsContract.Document.MIME_TYPE_DIR, dirName)

    @Keep
    @JvmStatic
    fun contentUriCreateFile(activity: Activity?, rootTreeUri: String, fileName: String): Int =
        createDocument(activity, rootTreeUri, "application/octet-stream", fileName)

    @Keep
    @JvmStatic
    fun contentUriRemoveFile(activity: Activity?, fileName: String): Int {
        val context = context(activity) ?: return STORAGE_ERROR_UNKNOWN
        return try {
            if (DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(fileName))) STORAGE_ERROR_SUCCESS
            else STORAGE_ERROR_UNKNOWN
        } catch (e: Exception) {
            Log.e(TAG, "contentUriRemoveFile: $e")
            errorFromException(e)
        }
    }

    @Keep
    @JvmStatic
    fun contentUriCopyFile(activity: Activity?, srcFileUri: String, dstParentDirUri: String): Int {
        val context = context(activity) ?: return STORAGE_ERROR_UNKNOWN
        return try {
            val copied = DocumentsContract.copyDocument(
                context.contentResolver, Uri.parse(srcFileUri), documentUri(context, dstParentDirUri),
            )
            if (copied != null) STORAGE_ERROR_SUCCESS else STORAGE_ERROR_UNKNOWN
        } catch (e: Exception) {
            Log.e(TAG, "contentUriCopyFile: $e")
            errorFromException(e)
        }
    }

    @Keep
    @JvmStatic
    fun contentUriMoveFile(activity: Activity?, srcFileUri: String, srcParentDirUri: String, dstParentDirUri: String): Int {
        val context = context(activity) ?: return STORAGE_ERROR_UNKNOWN
        return try {
            val moved = DocumentsContract.moveDocument(
                context.contentResolver,
                Uri.parse(srcFileUri),
                documentUri(context, srcParentDirUri),
                documentUri(context, dstParentDirUri),
            )
            if (moved != null) STORAGE_ERROR_SUCCESS else STORAGE_ERROR_UNKNOWN
        } catch (e: Exception) {
            Log.e(TAG, "contentUriMoveFile: $e")
            errorFromException(e)
        }
    }

    @Keep
    @JvmStatic
    fun contentUriRenameFileTo(activity: Activity?, fileUri: String, newName: String): Int {
        val context = context(activity) ?: return STORAGE_ERROR_UNKNOWN
        return try {
            val renamed = DocumentsContract.renameDocument(context.contentResolver, Uri.parse(fileUri), newName)
            if (renamed != null) STORAGE_ERROR_SUCCESS else STORAGE_ERROR_UNKNOWN
        } catch (e: Exception) {
            Log.e(TAG, "contentUriRenameFileTo: $e")
            errorFromException(e)
        }
    }

    /** Free space isn't asked of a SAF provider here: -1 means unknown to the core. */
    @Keep
    @JvmStatic
    fun contentUriGetFreeStorageSpace(activity: Activity?, uriString: String): Long = -1L

    /** Not needed by anything the frontend boots; -1 means unknown to the core. */
    @Keep
    @JvmStatic
    fun computeRecursiveDirectorySize(activity: Activity?, uriString: String): Long = -1L

    @Keep
    @JvmStatic
    fun isExternalStoragePreservedLegacy(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Environment.isExternalStorageLegacy()
}
