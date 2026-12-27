package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "local_documents")
data class LocalDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ownerUid: String,
    val title: String,
    val filePath: String,
    val category: String,
    val extension: String,
    val sizeBytes: Long,
    val pageCount: Int = 1,
    val folderName: String = "Root",
    val starred: Boolean = false,
    val isDownload: Boolean = false,
    val ocrText: String = "",
    val driveFileId: String? = null,
    val firestoreDocId: String? = null,
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ownerUid: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pdf_bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val pageIndex: Int,
    val label: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pdf_annotations")
data class AnnotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val pageIndex: Int,
    val type: String, // HIGHLIGHT, UNDERLINE, STRIKETHROUGH, NOTE, TEXT
    val content: String,
    val xFraction: Float,
    val yFraction: Float,
    val colorHex: String = "#FACC15",
    val createdAt: Long = System.currentTimeMillis()
)
