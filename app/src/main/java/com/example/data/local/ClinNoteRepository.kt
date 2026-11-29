package com.example.data.local

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.model.NotebookTemplate
import com.example.domain.model.PageAnnotation
import com.example.domain.model.ReadingMode
import com.example.pdf.MedicalPdfSeeder
import com.example.pdf.PdfRenderEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ClinNoteRepository(
    private val context: Context,
    private val dao: ClinNoteDao,
    private val renderEngine: PdfRenderEngine
) {
    private val seedMutex = Mutex()
    private val pdfDir: File get() = File(context.filesDir, "pdfs").apply { mkdirs() }
    private val thumbDir: File get() = File(context.filesDir, "thumbnails").apply { mkdirs() }
    private val imageDir: File get() = File(context.filesDir, "annotation_images").apply { mkdirs() }

    val foldersFlow: Flow<List<FolderEntity>> = dao.observeFolders()
    val documentsFlow: Flow<List<DocumentEntity>> = dao.observeAllDocuments()
    val allBookmarksFlow: Flow<List<BookmarkEntity>> = dao.observeAllBookmarks()
    val allStudyNotesFlow: Flow<List<StudyNoteEntity>> = dao.observeAllStudyNotes()

    fun observeDocument(docId: String): Flow<DocumentEntity?> = dao.observeDocument(docId)

    fun observeAnnotations(docId: String): Flow<List<PageAnnotation>> =
        dao.observeDocumentAnnotations(docId).map { list ->
            list.mapNotNull { AnnotationJsonCodec.fromEntity(it) }
        }

    fun observeBookmarksForDocument(docId: String): Flow<List<BookmarkEntity>> =
        dao.observeBookmarksForDocument(docId)

    fun observeStudyNotesForDocument(docId: String): Flow<List<StudyNoteEntity>> =
        dao.observeStudyNotesForDocument(docId)

    suspend fun getAnnotationsOnce(docId: String): List<PageAnnotation> =
        dao.getDocumentAnnotations(docId).mapNotNull { AnnotationJsonCodec.fromEntity(it) }

    suspend fun getDocumentById(docId: String): DocumentEntity? = dao.getDocumentById(docId)

    fun thumbnailFileFor(docId: String): File = File(thumbDir, "$docId.png")

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        seedMutex.withLock {
            if (dao.getFolderCount() == 0) {
                val starterFolders = listOf(
                    FolderEntity("folder_cardiology", "Cardiology", "CV & ECG", 0xFF0C5A78),
                    FolderEntity("folder_pharmacology", "Pharmacology", "Rx & Renal", 0xFF0F766E),
                    FolderEntity("folder_neuro", "Neuroanatomy", "CNS & Stroke", 0xFF7C3AED),
                    FolderEntity("folder_rotations", "Clinical Rotations", "Ward Notes", 0xFFD97706)
                )
                dao.insertFoldersIgnore(starterFolders)
            }
            if (dao.getDocumentCount() == 0) {
                val now = System.currentTimeMillis()
                MedicalPdfSeeder.starterSpecs().forEachIndexed { idx, spec ->
                    val outFile = File(pdfDir, spec.fileName)
                    if (!outFile.exists()) {
                        MedicalPdfSeeder.writeSpecPdf(spec, outFile)
                    }
                    val meta = renderEngine.readDocumentMetadata(outFile.absolutePath)
                    val doc = DocumentEntity(
                        id = spec.id,
                        title = spec.title,
                        filePath = outFile.absolutePath,
                        folderId = spec.folderId,
                        pageCount = meta.size.coerceAtLeast(spec.pages.size),
                        currentPage = 0,
                        isRevision = idx == 0,
                        isImportant = idx == 0,
                        fileSizeBytes = outFile.length(),
                        lastOpenedAt = now - idx * 60_000L,
                        createdAt = now - idx * 60_000L,
                        updatedAt = now - idx * 60_000L
                    )
                    dao.upsertDocument(doc)
                    renderEngine.renderThumbnailToFile(outFile.absolutePath, thumbnailFileFor(doc.id))
                }
                // Starter clinical study note
                dao.upsertStudyNote(
                    StudyNoteEntity(
                        id = "seed_note_stemi",
                        documentId = "seed_cardio_ecg",
                        pageIndex = 1,
                        subject = "Cardiology",
                        title = "STEMI Localization Quick Pearl",
                        content = "Always obtain V4R in inferior STEMI before giving nitroglycerin; preload dependence can cause severe hypotension.",
                        isRevision = true,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        }
    }

    suspend fun importPdfFromUri(uri: Uri, folderId: String? = null): DocumentEntity? =
        withContext(Dispatchers.IO) {
            runCatching {
                val docId = "doc_${UUID.randomUUID()}"
                val displayName = resolveDisplayName(uri) ?: "Imported Medical PDF"
                val cleanTitle = displayName.removeSuffix(".pdf").removeSuffix(".PDF").ifBlank { "Imported PDF" }
                val destFile = File(pdfDir, "$docId.pdf")

                context.contentResolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { output -> input.copyTo(output) }
                } ?: return@withContext null

                val meta = renderEngine.readDocumentMetadata(destFile.absolutePath)
                if (meta.isEmpty()) {
                    destFile.delete()
                    return@withContext null
                }

                val now = System.currentTimeMillis()
                val doc = DocumentEntity(
                    id = docId,
                    title = cleanTitle,
                    filePath = destFile.absolutePath,
                    originalUri = uri.toString(),
                    folderId = folderId,
                    pageCount = meta.size,
                    fileSizeBytes = destFile.length(),
                    lastOpenedAt = now,
                    createdAt = now,
                    updatedAt = now
                )
                dao.upsertDocument(doc)
                renderEngine.renderThumbnailToFile(destFile.absolutePath, thumbnailFileFor(docId))
                doc
            }.getOrNull()
        }

    suspend fun createNotebookPdf(
        title: String,
        template: NotebookTemplate,
        pageCount: Int,
        folderId: String?
    ): DocumentEntity = withContext(Dispatchers.IO) {
        val docId = "nb_${UUID.randomUUID()}"
        val cleanTitle = title.trim().ifBlank { "Clinical Study Notebook" }
        val destFile = File(pdfDir, "$docId.pdf")
        MedicalPdfSeeder.writeNotebookPdf(cleanTitle, template, pageCount.coerceIn(1, 30), destFile)
        val now = System.currentTimeMillis()
        val doc = DocumentEntity(
            id = docId,
            title = cleanTitle,
            filePath = destFile.absolutePath,
            folderId = folderId,
            pageCount = pageCount.coerceIn(1, 30),
            fileSizeBytes = destFile.length(),
            lastOpenedAt = now,
            createdAt = now,
            updatedAt = now
        )
        dao.upsertDocument(doc)
        renderEngine.renderThumbnailToFile(destFile.absolutePath, thumbnailFileFor(docId))
        doc
    }

    suspend fun copyImageToPrivateStorage(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val destFile = File(imageDir, "img_${UUID.randomUUID()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext null
            destFile.absolutePath
        }.getOrNull()
    }

    suspend fun saveAnnotation(annotation: PageAnnotation) {
        dao.upsertAnnotation(AnnotationJsonCodec.toEntity(annotation))
    }

    suspend fun saveAnnotations(annotations: List<PageAnnotation>) {
        if (annotations.isEmpty()) return
        dao.upsertAnnotations(annotations.map { AnnotationJsonCodec.toEntity(it) })
    }

    suspend fun replaceAllDocumentAnnotations(docId: String, annotations: List<PageAnnotation>) {
        dao.replaceDocumentAnnotations(docId, annotations.map { AnnotationJsonCodec.toEntity(it) })
    }

    suspend fun deleteAnnotationsByIds(ids: List<String>) {
        if (ids.isEmpty()) return
        dao.deleteAnnotationsByIds(ids)
    }

    suspend fun updateReadingState(
        docId: String,
        currentPage: Int,
        scrollOffsetY: Float,
        zoomScale: Float,
        readingMode: ReadingMode
    ) {
        dao.updateReadingState(
            docId = docId,
            currentPage = currentPage,
            scrollOffsetY = scrollOffsetY,
            zoomScale = zoomScale,
            readingMode = readingMode.name
        )
    }

    suspend fun renameDocument(docId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isNotEmpty()) {
            dao.renameDocument(docId, clean)
        }
    }

    suspend fun moveDocumentToFolder(docId: String, folderId: String?) {
        dao.moveDocumentToFolder(docId, folderId)
    }

    suspend fun setDocumentRevision(docId: String, isRevision: Boolean) {
        dao.setDocumentRevision(docId, isRevision)
    }

    suspend fun setDocumentImportant(docId: String, isImportant: Boolean) {
        dao.setDocumentImportant(docId, isImportant)
    }

    suspend fun deleteDocument(doc: DocumentEntity) = withContext(Dispatchers.IO) {
        dao.deleteDocument(doc.id)
        renderEngine.clearCacheForDocument(doc.filePath)
        File(doc.filePath).delete()
        thumbnailFileFor(doc.id).delete()
    }

    suspend fun createFolder(name: String, subjectTag: String, colorArgb: Long) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        dao.upsertFolder(
            FolderEntity(
                id = "folder_${UUID.randomUUID()}",
                name = clean,
                subjectTag = subjectTag.trim().ifBlank { clean },
                colorArgb = colorArgb
            )
        )
    }

    suspend fun deleteFolder(folderId: String) {
        dao.deleteFolder(folderId)
    }

    suspend fun toggleBookmark(docId: String, pageIndex: Int, defaultLabel: String = "Page ${pageIndex + 1}"): Boolean {
        val existing = dao.getBookmark(docId, pageIndex)
        return if (existing != null) {
            dao.deleteBookmark(docId, pageIndex)
            false
        } else {
            dao.upsertBookmark(
                BookmarkEntity(
                    id = UUID.randomUUID().toString(),
                    documentId = docId,
                    pageIndex = pageIndex,
                    label = defaultLabel,
                    isImportant = true
                )
            )
            true
        }
    }

    suspend fun upsertBookmarkLabel(docId: String, pageIndex: Int, label: String, isImportant: Boolean) {
        val existing = dao.getBookmark(docId, pageIndex)
        dao.upsertBookmark(
            BookmarkEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                documentId = docId,
                pageIndex = pageIndex,
                label = label.trim().ifBlank { "Page ${pageIndex + 1}" },
                isImportant = isImportant
            )
        )
    }

    suspend fun deleteBookmarkById(bookmarkId: String) {
        dao.deleteBookmarkById(bookmarkId)
    }

    suspend fun saveStudyNote(
        id: String? = null,
        documentId: String? = null,
        pageIndex: Int? = null,
        subject: String,
        title: String,
        content: String,
        isRevision: Boolean
    ) {
        val now = System.currentTimeMillis()
        dao.upsertStudyNote(
            StudyNoteEntity(
                id = id ?: UUID.randomUUID().toString(),
                documentId = documentId,
                pageIndex = pageIndex,
                subject = subject.trim().ifBlank { "Clinical" },
                title = title.trim().ifBlank { "Clinical Note" },
                content = content.trim(),
                isRevision = isRevision,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun deleteStudyNote(noteId: String) {
        dao.deleteStudyNote(noteId)
    }

    suspend fun searchTextAnnotations(query: String): List<PageAnnotation> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return dao.getAllTextAnnotations()
            .mapNotNull { AnnotationJsonCodec.fromEntity(it) }
            .filter { it.payload.text.contains(q, ignoreCase = true) }
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (col >= 0) cursor.getString(col) else null
            } else null
        }
    }.getOrNull()
}
