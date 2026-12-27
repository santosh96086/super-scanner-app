package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM local_documents WHERE ownerUid = :uid ORDER BY updatedAt DESC")
    fun observeAll(uid: String): Flow<List<LocalDocumentEntity>>

    @Query("SELECT * FROM local_documents WHERE ownerUid = :uid ORDER BY lastOpenedAt DESC LIMIT 20")
    fun observeRecent(uid: String): Flow<List<LocalDocumentEntity>>

    @Query("SELECT * FROM local_documents WHERE ownerUid = :uid AND id = :id LIMIT 1")
    suspend fun getById(uid: String, id: Long): LocalDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(doc: LocalDocumentEntity): Long

    @Update
    suspend fun update(doc: LocalDocumentEntity)

    @Query("DELETE FROM local_documents WHERE ownerUid = :uid AND id = :id")
    suspend fun deleteById(uid: String, id: Long)

    @Query("UPDATE local_documents SET starred = :starred, updatedAt = :now WHERE ownerUid = :uid AND id = :id")
    suspend fun setStarred(uid: String, id: Long, starred: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE local_documents SET lastOpenedAt = :now WHERE ownerUid = :uid AND id = :id")
    suspend fun markOpened(uid: String, id: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE local_documents SET folderName = :folder, updatedAt = :now WHERE ownerUid = :uid AND id = :id")
    suspend fun moveToFolder(uid: String, id: Long, folder: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE local_documents SET title = :title, updatedAt = :now WHERE ownerUid = :uid AND id = :id")
    suspend fun rename(uid: String, id: Long, title: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE local_documents SET ocrText = :ocr, updatedAt = :now WHERE ownerUid = :uid AND id = :id")
    suspend fun updateOcrText(uid: String, id: Long, ocr: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM local_documents WHERE ownerUid = :uid")
    suspend fun clearForUser(uid: String)
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM local_folders WHERE ownerUid = :uid ORDER BY name ASC")
    fun observeFolders(uid: String): Flow<List<FolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: FolderEntity): Long

    @Query("DELETE FROM local_folders WHERE ownerUid = :uid AND id = :id")
    suspend fun delete(uid: String, id: Long)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM pdf_bookmarks WHERE documentId = :docId ORDER BY pageIndex ASC")
    fun observeForDocument(docId: Long): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM pdf_bookmarks WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM pdf_annotations WHERE documentId = :docId ORDER BY pageIndex ASC, createdAt ASC")
    fun observeForDocument(docId: Long): Flow<List<AnnotationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(annotation: AnnotationEntity): Long

    @Query("DELETE FROM pdf_annotations WHERE id = :id")
    suspend fun delete(id: Long)
}
