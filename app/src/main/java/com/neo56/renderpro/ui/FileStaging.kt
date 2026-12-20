package com.neo56.renderpro.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.File

data class PickedFile(val uri: Uri, val name: String, val isVideo: Boolean = false)

object FileStaging {
    fun displayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) return c.getString(0) ?: "file" }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "file"
    }

    fun mimeOf(context: Context, uri: Uri): String =
        context.contentResolver.getType(uri) ?: ""

    /** Salin file SAF ke cache internal agar FFmpeg bisa membacanya via path. */
    fun copyToStaging(context: Context, picked: PickedFile, subdir: String): File {
        val dir = File(context.cacheDir, "staging/$subdir").apply { mkdirs() }
        val safe = picked.name.replace(Regex("[^A-Za-z0-9._-]+"), "_")
        val out = File(dir, safe)
        if (out.exists() && out.length() > 0) return out
        context.contentResolver.openInputStream(picked.uri)?.use { input ->
            out.outputStream().use { input.copyTo(it) }
        } ?: throw IllegalStateException("Tidak bisa membaca ${picked.name}")
        return out
    }

    /** Daftar file audio di folder SAF (satu level). */
    fun listAudioInTree(context: Context, treeUri: Uri): List<PickedFile> {
        val audioExt = setOf("mp3", "wav", "aac", "m4a", "ogg", "flac", "opus")
        val result = mutableListOf<PickedFile>()
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootId)
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            ),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val docId = c.getString(0); val name = c.getString(1) ?: continue
                val mime = c.getString(2) ?: ""
                val ext = name.substringAfterLast('.', "").lowercase()
                if (mime.startsWith("audio/") || ext in audioExt) {
                    val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    result.add(PickedFile(uri, name))
                }
            }
        }
        return result.sortedBy { it.name.lowercase() }
    }

    fun loadPreview(context: Context, picked: PickedFile): Bitmap? {
        return try {
            if (picked.isVideo) {
                val r = MediaMetadataRetriever()
                r.setDataSource(context, picked.uri)
                val bmp = r.getFrameAtTime(1_000_000)
                r.release()
                bmp
            } else {
                context.contentResolver.openInputStream(picked.uri)?.use { input ->
                    val bytes = input.readBytes()
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                }
            }
        } catch (e: Exception) {
            null
        }
    }
}
