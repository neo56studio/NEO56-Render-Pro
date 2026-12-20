package com.neo56.renderpro.engine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.io.File

object MediaSaver {

    /** Simpan file ke koleksi publik (Movies/Music/Downloads) folder NEO56. Return Uri. */
    fun saveToPublic(context: Context, src: File, displayName: String, mime: String, kind: String): Uri {
        val resolver = context.contentResolver
        val collection: Uri
        val relativePath: String
        when {
            kind == "video" -> {
                collection = if (Build.VERSION.SDK_INT >= 29)
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                relativePath = Environment.DIRECTORY_MOVIES + "/NEO56"
            }
            kind == "audio" -> {
                collection = if (Build.VERSION.SDK_INT >= 29)
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                relativePath = Environment.DIRECTORY_MUSIC + "/NEO56"
            }
            else -> {
                collection = if (Build.VERSION.SDK_INT >= 29)
                    MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                else MediaStore.Files.getContentUri("external")
                relativePath = Environment.DIRECTORY_DOWNLOADS + "/NEO56"
            }
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Gagal membuat file di penyimpanan publik")
        resolver.openOutputStream(uri)?.use { out ->
            src.inputStream().use { it.copyTo(out) }
        } ?: throw IllegalStateException("Gagal menulis file hasil")
        if (Build.VERSION.SDK_INT >= 29) {
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }

    /** Salin file ke folder SAF pilihan pengguna. Return Uri dokumen. */
    fun saveToTree(context: Context, src: File, displayName: String, mime: String, treeUri: Uri): Uri {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val uri = DocumentsContract.createDocument(context.contentResolver, parent, mime, displayName)
            ?: throw IllegalStateException("Gagal membuat file di folder pilihan")
        context.contentResolver.openOutputStream(uri)?.use { out ->
            src.inputStream().use { it.copyTo(out) }
        } ?: throw IllegalStateException("Gagal menulis file hasil")
        return uri
    }
}
