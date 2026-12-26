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

data class LocalBackupReadResult(
    val rawJson: String,
    val sourceLabel: String,
    val lastModifiedMillis: Long,
    val fileUri: Uri,
)

/**
 * Manages a single auto-updating JSON backup file inside a user-named subfolder
 * (default: `Nepal Babur Khata Backup`) of the selected SAF folder (`ACTION_OPEN_DOCUMENT_TREE`).
 * Uses pure Android DocumentsContract APIs with zero broad storage permissions and zero duplicates.
 */
object LocalFolderBackupManager {

    const val DEFAULT_SUBFOLDER_NAME = "Nepal Babur Khata Backup"
    const val BACKUP_FILE_NAME = "nepal_babur_khata_backup.json"
    private const val BACKUP_MIME_TYPE = "application/json"

    private val writeMutex = Mutex()

    /**
     * Strips filesystem-invalid characters and collapses excess whitespace from a custom folder name.
     */
    fun sanitizeFolderName(raw: String): String {
        return raw
            .replace(Regex("[/\\\\:*?\"<>|\\r\\n\\t]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.')
    }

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
     * Resolves a human-readable folder path label showing the custom backup subfolder.
     */
    fun resolveFolderDisplayName(
        context: Context,
        treeUri: Uri,
        subfolderName: String = DEFAULT_SUBFOLDER_NAME,
    ): String {
        val cleanSub = sanitizeFolderName(subfolderName).ifBlank { DEFAULT_SUBFOLDER_NAME }
        val baseName = resolveSingleDocumentName(context, treeUri)
        return if (baseName.equals(cleanSub, ignoreCase = true)) {
            baseName
        } else {
            "$baseName / $cleanSub"
        }
    }

    private fun resolveSingleDocumentName(context: Context, treeUri: Uri): String {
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
                .ifBlank { "Selected Folder" }
        }.getOrDefault("Selected Folder")
    }

    /**
     * Ensures [subfolderName] exists inside [treeUri], reads any existing `nepal_babur_khata_backup.json`
     * inside it, merges [localEntries] into the existing backup entries (so locally deleted entries remain
     * safely preserved in the backup while added/edited entries are updated), and writes the merged JSON back.
     */
    suspend fun writeMergedBackupJson(
        context: Context,
        treeUri: Uri,
        localEntries: List<com.example.data.model.LedgerEntry>,
        subfolderName: String = DEFAULT_SUBFOLDER_NAME,
    ): Result<Long> = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            runCatching {
                if (!hasWritePermission(context, treeUri)) {
                    throw SecurityException("Folder write permission missing or revoked")
                }

                val cleanSub = sanitizeFolderName(subfolderName).ifBlank { DEFAULT_SUBFOLDER_NAME }
                val targetFolderDocId = getOrCreateBackupSubfolderDocId(context, treeUri, cleanSub)
                val existingUri = findBackupFileUriInFolder(context, treeUri, targetFolderDocId)

                val existingRawJson = existingUri?.let { uri ->
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?.takeIf { it.isNotBlank() }
                }

                val now = System.currentTimeMillis()
                val mergedJson = com.example.data.model.LedgerJsonCodec.mergeAndSerialize(
                    existingBackupRawJson = existingRawJson,
                    localEntries = localEntries,
                    updatedAtMillis = now,
                )

                val targetFileUri = existingUri
                    ?: createBackupFileInFolder(context, treeUri, targetFolderDocId)
                    ?: throw IllegalStateException("Could not create $BACKUP_FILE_NAME in $cleanSub")

                writeBytesTruncated(context, targetFileUri, mergedJson.toByteArray(Charsets.UTF_8))
                now
            }
        }
    }

    /**
     * Permanently removes the specified entry IDs from the given local JSON backup file URI,
     * keeping all other backup entries untouched.
     */
    suspend fun removeEntriesFromLocalFile(
        context: Context,
        fileUri: Uri,
        idsToRemove: Set<String>,
    ): Result<Long> = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            runCatching {
                val existingRawJson = context.contentResolver.openInputStream(fileUri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    ?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("$BACKUP_FILE_NAME could not be read or is empty")

                val now = System.currentTimeMillis()
                val cleanedJson = com.example.data.model.LedgerJsonCodec.removeEntriesAndSerialize(
                    existingBackupRawJson = existingRawJson,
                    idsToRemove = idsToRemove,
                    updatedAtMillis = now,
                )
                writeBytesTruncated(context, fileUri, cleanedJson.toByteArray(Charsets.UTF_8))
                now
            }
        }
    }

    /**
     * Ensures [subfolderName] exists inside [treeUri] (unless [treeUri] itself already has that name),
     * then creates or overwrites the single `nepal_babur_khata_backup.json` file inside it.
     */
    suspend fun writeBackupJson(
        context: Context,
        treeUri: Uri,
        jsonPayload: String,
        subfolderName: String = DEFAULT_SUBFOLDER_NAME,
    ): Result<Long> = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            runCatching {
                if (!hasWritePermission(context, treeUri)) {
                    throw SecurityException("Folder write permission missing or revoked")
                }

                val cleanSub = sanitizeFolderName(subfolderName).ifBlank { DEFAULT_SUBFOLDER_NAME }
                val targetFolderDocId = getOrCreateBackupSubfolderDocId(context, treeUri, cleanSub)
                val targetFileUri = findBackupFileUriInFolder(context, treeUri, targetFolderDocId)
                    ?: createBackupFileInFolder(context, treeUri, targetFolderDocId)
                    ?: throw IllegalStateException("Could not create $BACKUP_FILE_NAME in $cleanSub")

                val bytes = jsonPayload.toByteArray(Charsets.UTF_8)
                writeBytesTruncated(context, targetFileUri, bytes)
                System.currentTimeMillis()
            }
        }
    }

    /**
     * Reads `<subfolderName>/nepal_babur_khata_backup.json` inside [treeUri],
     * falling back to `Nepal Babur Khata Backup` and then the root of [treeUri].
     */
    suspend fun readBackupJson(
        context: Context,
        treeUri: Uri,
        subfolderName: String = DEFAULT_SUBFOLDER_NAME,
    ): Result<LocalBackupReadResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (!hasWritePermission(context, treeUri)) {
                throw SecurityException("Folder permission missing or revoked")
            }

            val cleanSub = sanitizeFolderName(subfolderName).ifBlank { DEFAULT_SUBFOLDER_NAME }
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootName = resolveSingleDocumentName(context, treeUri)
            val isAlreadySubfolder = rootName.equals(cleanSub, ignoreCase = true)

            var foundUri: Uri? = null
            var sourceLabel = "$cleanSub/$BACKUP_FILE_NAME"

            if (isAlreadySubfolder) {
                foundUri = findBackupFileUriInFolder(context, treeUri, rootDocId)
                sourceLabel = "$rootName/$BACKUP_FILE_NAME"
            } else {
                // 1. User's custom subfolder name
                val subDocId = findChildFolderDocId(context, treeUri, rootDocId, cleanSub)
                if (subDocId != null) {
                    foundUri = findBackupFileUriInFolder(context, treeUri, subDocId)
                    if (foundUri != null) {
                        sourceLabel = "$cleanSub/$BACKUP_FILE_NAME"
                    }
                }
                // 2. Default subfolder fallback (if custom name changed)
                if (foundUri == null && !cleanSub.equals(DEFAULT_SUBFOLDER_NAME, ignoreCase = true)) {
                    val defaultDocId = findChildFolderDocId(context, treeUri, rootDocId, DEFAULT_SUBFOLDER_NAME)
                    if (defaultDocId != null) {
                        foundUri = findBackupFileUriInFolder(context, treeUri, defaultDocId)
                        if (foundUri != null) {
                            sourceLabel = "$DEFAULT_SUBFOLDER_NAME/$BACKUP_FILE_NAME"
                        }
                    }
                }
                // 3. Root of saved folder fallback
                if (foundUri == null) {
                    foundUri = findBackupFileUriInFolder(context, treeUri, rootDocId)
                    if (foundUri != null) {
                        sourceLabel = "$rootName/$BACKUP_FILE_NAME"
                    }
                }
            }

            val targetUri = foundUri
                ?: throw IllegalStateException("$BACKUP_FILE_NAME not found in $cleanSub")

            val lastModified = queryLastModified(context, targetUri)
            val text = context.contentResolver.openInputStream(targetUri)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("$BACKUP_FILE_NAME is empty")

            LocalBackupReadResult(
                rawJson = text,
                sourceLabel = sourceLabel,
                lastModifiedMillis = lastModified,
                fileUri = targetUri,
            )
        }
    }

    private fun getOrCreateBackupSubfolderDocId(
        context: Context,
        treeUri: Uri,
        subfolderName: String,
    ): String {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootName = resolveSingleDocumentName(context, treeUri)
        if (rootName.equals(subfolderName, ignoreCase = true)) {
            return rootDocId
        }

        val existingDocId = findChildFolderDocId(context, treeUri, rootDocId, subfolderName)
        if (existingDocId != null) {
            return existingDocId
        }

        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val createdUri = DocumentsContract.createDocument(
            context.contentResolver,
            parentDocUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            subfolderName,
        ) ?: throw IllegalStateException("Could not create subfolder $subfolderName")

        return DocumentsContract.getDocumentId(createdUri)
    }

    private fun findChildFolderDocId(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        targetFolderName: String,
    ): String? {
        return runCatching {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
            var caseInsensitiveMatch: String? = null
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    if (mime != DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val docId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    if (docId.isBlank()) continue
                    if (name == targetFolderName) {
                        return@use docId
                    }
                    if (caseInsensitiveMatch == null && name.equals(targetFolderName, ignoreCase = true)) {
                        caseInsensitiveMatch = docId
                    }
                }
                caseInsensitiveMatch
            }
        }.getOrNull()
    }

    private fun findBackupFileUriInFolder(
        context: Context,
        treeUri: Uri,
        folderDocId: String,
    ): Uri? {
        return runCatching {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
            var caseInsensitiveMatchId: String? = null
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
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

    private fun createBackupFileInFolder(
        context: Context,
        treeUri: Uri,
        folderDocId: String,
    ): Uri? {
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, folderDocId)
        return DocumentsContract.createDocument(
            context.contentResolver,
            parentDocUri,
            BACKUP_MIME_TYPE,
            BACKUP_FILE_NAME,
        )
    }

    private fun queryLastModified(context: Context, docUri: Uri): Long {
        return runCatching {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    private fun writeBytesTruncated(context: Context, docUri: Uri, bytes: ByteArray) {
        val resolver = context.contentResolver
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
