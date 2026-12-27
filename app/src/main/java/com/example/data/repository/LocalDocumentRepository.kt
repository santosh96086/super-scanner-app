package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.AnnotationEntity
import com.example.data.local.AppDatabase
import com.example.data.local.BookmarkEntity
import com.example.data.local.FolderEntity
import com.example.data.local.LocalDocumentEntity
import com.example.data.model.DocCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class LocalDocumentRepository(
    private val context: Context,
    private val database: AppDatabase
) {
    private val docDao = database.documentDao()
    private val folderDao = database.folderDao()
    private val bookmarkDao = database.bookmarkDao()
    private val annotationDao = database.annotationDao()

    val docsDir: File get() = File(context.filesDir, "documents").apply { mkdirs() }
    val scansDir: File get() = File(context.filesDir, "scans").apply { mkdirs() }
    val exportsDir: File get() = File(context.filesDir, "exports").apply { mkdirs() }

    fun observeDocuments(uid: String): Flow<List<LocalDocumentEntity>> = docDao.observeAll(uid)
    fun observeRecent(uid: String): Flow<List<LocalDocumentEntity>> = docDao.observeRecent(uid)
    fun observeFolders(uid: String): Flow<List<FolderEntity>> = folderDao.observeFolders(uid)
    fun observeBookmarks(docId: Long): Flow<List<BookmarkEntity>> = bookmarkDao.observeForDocument(docId)
    fun observeAnnotations(docId: Long): Flow<List<AnnotationEntity>> = annotationDao.observeForDocument(docId)

    suspend fun getDocumentById(uid: String, id: Long): LocalDocumentEntity? =
        docDao.getById(uid, id)

    suspend fun createFolder(uid: String, name: String): Long =
        folderDao.insert(FolderEntity(ownerUid = uid, name = name.trim().take(60)))

    suspend fun deleteFolder(uid: String, folderId: Long) = folderDao.delete(uid, folderId)

    suspend fun registerFile(
        uid: String,
        file: File,
        title: String = file.nameWithoutExtension,
        category: DocCategory = DocCategory.fromExtension(file.extension),
        pageCount: Int = 1,
        folderName: String = "Root",
        isDownload: Boolean = false,
        ocrText: String = "",
        driveFileId: String? = null
    ): LocalDocumentEntity {
        val entity = LocalDocumentEntity(
            ownerUid = uid,
            title = title.ifBlank { "Untitled" },
            filePath = file.absolutePath,
            category = category.key,
            extension = file.extension.lowercase().ifBlank { "pdf" },
            sizeBytes = file.length(),
            pageCount = pageCount.coerceAtLeast(1),
            folderName = folderName,
            isDownload = isDownload,
            ocrText = ocrText,
            driveFileId = driveFileId
        )
        val id = docDao.insert(entity)
        return entity.copy(id = id)
    }

    suspend fun importFromUri(
        uid: String,
        uri: Uri,
        folderName: String = "Root",
        isDownload: Boolean = true
    ): Result<LocalDocumentEntity> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            var displayName = "imported_${System.currentTimeMillis()}"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = c.getString(idx) ?: displayName
                }
            }
            val mime = resolver.getType(uri).orEmpty()
            val ext = displayName.substringAfterLast('.', "").lowercase().ifBlank {
                when {
                    mime.contains("pdf") -> "pdf"
                    mime.contains("word") || mime.contains("document") -> "docx"
                    mime.contains("sheet") || mime.contains("excel") -> "xlsx"
                    mime.contains("csv") -> "csv"
                    mime.contains("presentation") || mime.contains("powerpoint") -> "pptx"
                    mime.contains("png") -> "png"
                    mime.contains("image") -> "jpg"
                    else -> "pdf"
                }
            }
            val safeBase = displayName.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9_\\- ]"), "_").take(80)
            val destFile = File(docsDir, "${safeBase}_${System.currentTimeMillis()}.$ext")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output -> input.copyTo(output) }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected file"))

            val entity = registerFile(
                uid = uid,
                file = destFile,
                title = safeBase.ifBlank { "Imported Document" },
                category = DocCategory.fromExtension(ext),
                pageCount = if (ext == "pdf") countPdfPagesSafe(destFile) else 1,
                folderName = folderName,
                isDownload = isDownload
            )
            Result.success(entity)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun countPdfPagesSafe(file: File): Int = try {
        android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            android.graphics.pdf.PdfRenderer(pfd).use { it.pageCount }
        }
    } catch (_: Exception) {
        1
    }

    suspend fun copyDocument(uid: String, doc: LocalDocumentEntity): LocalDocumentEntity? =
        withContext(Dispatchers.IO) {
            val src = File(doc.filePath)
            if (!src.exists()) return@withContext null
            val dest = File(docsDir, "${doc.title}_copy_${System.currentTimeMillis()}.${doc.extension}")
            src.copyTo(dest, overwrite = true)
            registerFile(
                uid = uid,
                file = dest,
                title = "${doc.title} (Copy)",
                category = DocCategory.fromKey(doc.category),
                pageCount = doc.pageCount,
                folderName = doc.folderName
            )
        }

    suspend fun renameDocument(uid: String, docId: Long, newTitle: String) {
        if (newTitle.isNotBlank()) docDao.rename(uid, docId, newTitle.trim().take(120))
    }

    suspend fun deleteDocument(uid: String, doc: LocalDocumentEntity) = withContext(Dispatchers.IO) {
        try { File(doc.filePath).delete() } catch (_: Exception) {}
        docDao.deleteById(uid, doc.id)
    }

    suspend fun toggleStar(uid: String, doc: LocalDocumentEntity) =
        docDao.setStarred(uid, doc.id, !doc.starred)

    suspend fun moveDocument(uid: String, docId: Long, targetFolder: String) =
        docDao.moveToFolder(uid, docId, targetFolder)

    suspend fun markOpened(uid: String, docId: Long) = docDao.markOpened(uid, docId)

    suspend fun updateOcrText(uid: String, docId: Long, text: String) =
        docDao.updateOcrText(uid, docId, text)

    suspend fun updateDocumentFile(doc: LocalDocumentEntity, newSize: Long, newPages: Int) {
        docDao.update(
            doc.copy(
                sizeBytes = newSize,
                pageCount = newPages.coerceAtLeast(1),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun addBookmark(docId: Long, pageIndex: Int, label: String) {
        bookmarkDao.insert(BookmarkEntity(documentId = docId, pageIndex = pageIndex, label = label))
    }

    suspend fun removeBookmark(id: Long) = bookmarkDao.delete(id)

    suspend fun addAnnotation(
        docId: Long,
        pageIndex: Int,
        type: String,
        content: String,
        xFraction: Float = 0.1f,
        yFraction: Float = 0.2f,
        colorHex: String = "#FACC15"
    ) {
        annotationDao.insert(
            AnnotationEntity(
                documentId = docId,
                pageIndex = pageIndex,
                type = type,
                content = content,
                xFraction = xFraction,
                yFraction = yFraction,
                colorHex = colorHex
            )
        )
    }

    suspend fun removeAnnotation(id: Long) = annotationDao.delete(id)
}
