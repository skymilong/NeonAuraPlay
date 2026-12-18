package com.example.data.local

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.data.model.MediaFileParser
import com.example.data.model.SubtitleCue
import com.example.data.subtitle.SubtitleParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.Charset

/**
 * Zero-permission local video & subtitle importer powered by Android Storage Access Framework (SAF).
 * Never requires READ_EXTERNAL_STORAGE or READ_MEDIA_VIDEO permissions.
 */
object LocalVideoImporter {

    suspend fun importDocumentUris(
        context: Context,
        uris: List<Uri>
    ): List<LocalVideoEntity> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val imported = mutableListOf<LocalVideoEntity>()
        for (uri in uris) {
            runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val meta = querySingleDocumentMeta(context, uri, folderName = "本地导入")
            if (meta != null) imported.add(meta)
        }
        imported
    }

    suspend fun importFolderTree(
        context: Context,
        treeUri: Uri,
        maxDepth: Int = 3,
        maxFiles: Int = 300
    ): List<LocalVideoEntity> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        runCatching {
            resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext emptyList()
        val rootFolderLabel = rootDocId.substringAfterLast(':').substringAfterLast('/').ifBlank { "本地目录" }

        val results = mutableListOf<LocalVideoEntity>()
        val queue = ArrayDeque<Triple<String, String, Int>>()
        queue.add(Triple(rootDocId, rootFolderLabel, 0))

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )

        while (queue.isNotEmpty() && results.size < maxFiles) {
            val (docId, folderName, depth) = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            runCatching {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                    while (cursor.moveToNext() && results.size < maxFiles) {
                        val childId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (depth < maxDepth) {
                                queue.add(Triple(childId, name.ifBlank { folderName }, depth + 1))
                            }
                        } else if (mime.startsWith("video/") || MediaFileParser.isVideoFile(name)) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                            val title = name.substringBeforeLast('.').ifBlank { name.ifBlank { "本地视频" } }
                            results.add(
                                LocalVideoEntity(
                                    contentUri = docUri.toString(),
                                    title = title,
                                    folderName = folderName,
                                    sizeBytes = size,
                                    durationMs = 0L,
                                    addedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
            }
        }
        results
    }

    suspend fun parseSubtitleFromUri(context: Context, uri: Uri): List<SubtitleCue> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext emptyList()
        val text = decodeBytes(bytes)
        val displayName = queryDisplayName(context, uri).orEmpty()
        val ext = displayName.substringAfterLast('.', "").lowercase()
        SubtitleParser.parse(text, ext)
    }

    fun isUriReadable(context: Context, uriString: String): Boolean {
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(Uri.parse(uriString), "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    private fun querySingleDocumentMeta(
        context: Context,
        uri: Uri,
        folderName: String
    ): LocalVideoEntity? {
        var displayName = ""
        var sizeBytes = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameCol = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeCol = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameCol >= 0) displayName = cursor.getString(nameCol).orEmpty()
                    if (sizeCol >= 0 && !cursor.isNull(sizeCol)) sizeBytes = cursor.getLong(sizeCol)
                }
            }
        }
        val title = displayName.substringBeforeLast('.').ifBlank {
            uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.').orEmpty().ifBlank { "本地视频" }
        }
        val durationMs = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally {
                retriever.release()
            }
        }.getOrDefault(0L)

        return LocalVideoEntity(
            contentUri = uri.toString(),
            title = title,
            folderName = folderName,
            sizeBytes = sizeBytes,
            durationMs = durationMs,
            addedAt = System.currentTimeMillis()
        )
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun decodeBytes(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        return if (utf8.contains('\uFFFD')) {
            runCatching { String(bytes, Charset.forName("GB18030")) }.getOrDefault(utf8)
        } else {
            utf8
        }
    }
}
