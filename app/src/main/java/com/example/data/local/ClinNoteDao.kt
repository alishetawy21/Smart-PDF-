package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ClinNoteDao {

    // Folders
    @Query("SELECT * FROM folders ORDER BY createdAt ASC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT COUNT(*) FROM folders")
    suspend fun getFolderCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: FolderEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFoldersIgnore(folders: List<FolderEntity>)

    @Query("DELETE FROM folders WHERE id = :folderId")
    suspend fun deleteFolder(folderId: String)

    // Documents
    @Query("SELECT * FROM documents ORDER BY lastOpenedAt DESC")
    fun observeAllDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :docId")
    fun observeDocument(docId: String): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE id = :docId")
    suspend fun getDocumentById(docId: String): DocumentEntity?

    @Query("SELECT COUNT(*) FROM documents")
    suspend fun getDocumentCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(document: DocumentEntity)

    @Query("UPDATE documents SET title = :title, updatedAt = :updatedAt WHERE id = :docId")
    suspend fun renameDocument(docId: String, title: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE documents SET folderId = :folderId, updatedAt = :updatedAt WHERE id = :docId")
    suspend fun moveDocumentToFolder(docId: String, folderId: String?, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE documents SET isRevision = :isRevision, updatedAt = :updatedAt WHERE id = :docId")
    suspend fun setDocumentRevision(docId: String, isRevision: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE documents SET isImportant = :isImportant, updatedAt = :updatedAt WHERE id = :docId")
    suspend fun setDocumentImportant(docId: String, isImportant: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query(
        """
        UPDATE documents
        SET currentPage = :currentPage,
            scrollOffsetY = :scrollOffsetY,
            zoomScale = :zoomScale,
            readingMode = :readingMode,
            lastOpenedAt = :lastOpenedAt,
            updatedAt = :lastOpenedAt
        WHERE id = :docId
        """
    )
    suspend fun updateReadingState(
        docId: String,
        currentPage: Int,
        scrollOffsetY: Float,
        zoomScale: Float,
        readingMode: String,
        lastOpenedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM documents WHERE id = :docId")
    suspend fun deleteDocument(docId: String)

    // Annotations
    @Query("SELECT * FROM annotations WHERE documentId = :docId ORDER BY pageIndex ASC, zOrder ASC")
    fun observeDocumentAnnotations(docId: String): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations WHERE documentId = :docId ORDER BY pageIndex ASC, zOrder ASC")
    suspend fun getDocumentAnnotations(docId: String): List<AnnotationEntity>

    @Query("SELECT * FROM annotations WHERE kind = 'TEXT'")
    suspend fun getAllTextAnnotations(): List<AnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnnotation(annotation: AnnotationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnnotations(annotations: List<AnnotationEntity>)

    @Query("DELETE FROM annotations WHERE id = :annotationId")
    suspend fun deleteAnnotationById(annotationId: String)

    @Query("DELETE FROM annotations WHERE id IN (:ids)")
    suspend fun deleteAnnotationsByIds(ids: List<String>)

    @Query("DELETE FROM annotations WHERE documentId = :docId")
    suspend fun deleteAllAnnotationsForDocument(docId: String)

    @Transaction
    suspend fun replaceDocumentAnnotations(docId: String, annotations: List<AnnotationEntity>) {
        deleteAllAnnotationsForDocument(docId)
        if (annotations.isNotEmpty()) {
            upsertAnnotations(annotations)
        }
    }

    // Bookmarks
    @Query("SELECT * FROM bookmarks WHERE documentId = :docId ORDER BY pageIndex ASC")
    fun observeBookmarksForDocument(docId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAllBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE documentId = :docId AND pageIndex = :pageIndex LIMIT 1")
    suspend fun getBookmark(docId: String, pageIndex: Int): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE documentId = :docId AND pageIndex = :pageIndex")
    suspend fun deleteBookmark(docId: String, pageIndex: Int)

    @Query("DELETE FROM bookmarks WHERE id = :bookmarkId")
    suspend fun deleteBookmarkById(bookmarkId: String)

    // Study Notes
    @Query("SELECT * FROM study_notes ORDER BY updatedAt DESC")
    fun observeAllStudyNotes(): Flow<List<StudyNoteEntity>>

    @Query("SELECT * FROM study_notes WHERE documentId = :docId ORDER BY updatedAt DESC")
    fun observeStudyNotesForDocument(docId: String): Flow<List<StudyNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudyNote(note: StudyNoteEntity)

    @Query("DELETE FROM study_notes WHERE id = :noteId")
    suspend fun deleteStudyNote(noteId: String)
}
