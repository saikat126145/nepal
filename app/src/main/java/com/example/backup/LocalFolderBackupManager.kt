package com.example.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.FileOutputStream

/**
 * Manages a single auto-updating JSON backup file inside a user-selected SAF folder
 * (`ACTION_OPEN_DOCUMENT_TREE`). Uses pure Android DocumentsContract APIs with zero
 * broad storage permissions and zero duplicate timestamped files.
 */
object LocalFolderBackupManager {

    const val BACKUP_FILE_NAME = "nepal_babur_khata_backup.json"
    private const val BACKUP_MIME_TYPE = "application/json"

    private val writeMutex = Mutex()

    /**
     * Takes persistent read/write access on the selected folder tree URI.
     */
    fun persistFolderPermission(context: Context, treeUri: Uri): Boolean {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        return runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
            true
        }.getOrElse {
            hasWritePermission(context, treeUri)
        }
    }

    /**
     * Checks whether this app still holds persisted write permission for [treeUri].
     */
    fun hasWritePermission(context: Context, treeUri: Uri): Boolean {
        return runCatching {
            context.contentResolver.persistedUriPermissions.any { perm ->
                perm.uri == treeUri && perm.isWritePermission
            }
        }.getOrDefault(false)
    }

    /**
     * Resolves a human-readable folder name for display in Settings.
     */
    fun resolveFolderDisplayName(context: Context, treeUri: Uri): String {
        val queried = runCatching {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull()

        if (!queried.isNullOrBlank()) return queried

        return runCatching {
            DocumentsContract.getTreeDocumentId(treeUri)
                .substringAfterLast(':')
                .substringAfterLast('/')
                .ifBlank { "Backup Folder" }
        }.getOrDefault("Backup Folder")
    }

    /**
     * Creates (on first write) or overwrites the single `nepal_babur_khata_backup.json` file
     * inside [treeUri]. Protected by a Mutex so rapid ledger edits never create duplicates.
     */
    suspend fun writeBackupJson(
        context: Context,
        treeUri: Uri,
        jsonPayload: String,
    ): Result<Long> = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            runCatching {
                val resolver = context.contentResolver
                if (!hasWritePermission(context, treeUri)) {
                    throw SecurityException("Folder write permission missing or revoked")
                }

                val targetUri = findExistingBackupFileUri(context, treeUri)
                    ?: createBackupFile(context, treeUri)
                    ?: throw IllegalStateException("Could not create $BACKUP_FILE_NAME in selected folder")

                val bytes = jsonPayload.toByteArray(Charsets.UTF_8)
                writeBytesTruncated(context, targetUri, bytes)
                System.currentTimeMillis()
            }
        }
    }

    /**
     * Reads the single `nepal_babur_khata_backup.json` file directly from [treeUri], if present.
     */
    suspend fun readBackupJson(context: Context, treeUri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val targetUri = findExistingBackupFileUri(context, treeUri)
                    ?: throw IllegalStateException("$BACKUP_FILE_NAME not found in selected folder")
                context.contentResolver.openInputStream(targetUri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                } ?: throw IllegalStateException("Could not read $BACKUP_FILE_NAME")
            }
        }

    /**
     * Returns the document URI of `nepal_babur_khata_backup.json` inside [treeUri], if it exists.
     */
    fun findExistingBackupFileUri(context: Context, treeUri: Uri): Uri? {
        return runCatching {
            val resolver = context.contentResolver
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
            var caseInsensitiveMatchId: String? = null
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val docId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    if (docId.isBlank()) continue
                    if (name == BACKUP_FILE_NAME) {
                        return@use DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    }
                    if (caseInsensitiveMatchId == null && name.equals(BACKUP_FILE_NAME, ignoreCase = true)) {
                        caseInsensitiveMatchId = docId
                    }
                }
                caseInsensitiveMatchId?.let { DocumentsContract.buildDocumentUriUsingTree(treeUri, it) }
            }
        }.getOrNull()
    }

    private fun createBackupFile(context: Context, treeUri: Uri): Uri? {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        return DocumentsContract.createDocument(
            context.contentResolver,
            parentDocUri,
            BACKUP_MIME_TYPE,
            BACKUP_FILE_NAME,
        )
    }

    private fun writeBytesTruncated(context: Context, docUri: Uri, bytes: ByteArray) {
        val resolver = context.contentResolver
        // Try ParcelFileDescriptor with truncate mode first so shorter JSON overwrites cleanly.
        val wroteViaPfd = runCatching {
            val pfd = resolver.openFileDescriptor(docUri, "wt")
                ?: resolver.openFileDescriptor(docUri, "rwt")
                ?: error("Null ParcelFileDescriptor")
            pfd.use { descriptor ->
                FileOutputStream(descriptor.fileDescriptor).use { out ->
                    runCatching {
                        out.channel.truncate(0L)
                        out.channel.position(0L)
                    }
                    out.write(bytes)
                    out.flush()
                }
            }
        }.isSuccess

        if (wroteViaPfd) return

        // Fallback for virtual/cloud SAF providers that only expose streams.
        val stream = runCatching { resolver.openOutputStream(docUri, "wt") }.getOrNull()
            ?: runCatching { resolver.openOutputStream(docUri, "rwt") }.getOrNull()
            ?: resolver.openOutputStream(docUri, "w")
            ?: throw IllegalStateException("Unable to open output stream for $BACKUP_FILE_NAME")

        stream.use { out ->
            out.write(bytes)
            out.flush()
        }
    }
}
