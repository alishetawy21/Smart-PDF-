package com.example.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.BookmarkEntity
import com.example.data.local.ClinNoteRepository
import com.example.data.local.DocumentEntity
import com.example.data.local.FolderEntity
import com.example.data.local.PenPreferencesRepository
import com.example.data.local.StudyNoteEntity
import com.example.domain.model.NotebookTemplate
import com.example.domain.model.PageAnnotation
import com.example.domain.model.PenPreferencesState
import com.example.domain.model.ReadingMode
import com.example.domain.model.SortOrder
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class LibraryUiState(
    val folders: List<FolderEntity> = emptyList(),
    val documents: List<DocumentEntity> = emptyList(),
    val recentDocuments: List<DocumentEntity> = emptyList(),
    val allBookmarks: List<BookmarkEntity> = emptyList(),
    val allStudyNotes: List<StudyNoteEntity> = emptyList(),
    val matchingTextAnnotations: List<PageAnnotation> = emptyList(),
    val searchQuery: String = "",
    val selectedFolderId: String? = null,
    val sortOrder: SortOrder = SortOrder.RECENTLY_OPENED,
    val preferences: PenPreferencesState = PenPreferencesState(),
    val statusMessage: String? = null,
    val isImporting: Boolean = false
) {
    val filteredDocuments: List<DocumentEntity>
        get() {
            val base = documents.filter { doc ->
                val folderMatch = selectedFolderId == null || doc.folderId == selectedFolderId
                val queryMatch = searchQuery.isBlank() ||
                    doc.title.contains(searchQuery, ignoreCase = true)
                folderMatch && queryMatch
            }
            return when (sortOrder) {
                SortOrder.RECENTLY_OPENED -> base.sortedByDescending { it.lastOpenedAt }
                SortOrder.NAME_ASC -> base.sortedBy { it.title.lowercase() }
                SortOrder.DATE_ADDED -> base.sortedByDescending { it.createdAt }
            }
        }
}

class LibraryViewModel(
    private val repository: ClinNoteRepository,
    private val penPreferencesRepository: PenPreferencesRepository
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")
    private val selectedFolderFlow = MutableStateFlow<String?>(null)
    private val sortOrderFlow = MutableStateFlow(SortOrder.RECENTLY_OPENED)
    private val matchingAnnotationsFlow = MutableStateFlow<List<PageAnnotation>>(emptyList())
    private val statusMessageFlow = MutableStateFlow<String?>(null)
    private val isImportingFlow = MutableStateFlow(false)

    val uiState: StateFlow<LibraryUiState> = combine(
        combine(
            repository.foldersFlow,
            repository.documentsFlow,
            repository.allBookmarksFlow,
            repository.allStudyNotesFlow,
            penPreferencesRepository.preferencesFlow
        ) { folders, docs, bookmarks, notes, prefs ->
            FiveTuple(folders, docs, bookmarks, notes, prefs)
        },
        combine(
            searchQueryFlow,
            selectedFolderFlow,
            sortOrderFlow,
            matchingAnnotationsFlow,
            statusMessageFlow,
            isImportingFlow
        ) { arr ->
            SixTuple(
                arr[0] as String,
                arr[1] as String?,
                arr[2] as SortOrder,
                @Suppress("UNCHECKED_CAST") (arr[3] as List<PageAnnotation>),
                arr[4] as String?,
                arr[5] as Boolean
            )
        }
    ) { data, filters ->
        LibraryUiState(
            folders = data.a,
            documents = data.b,
            recentDocuments = data.b.sortedByDescending { it.lastOpenedAt }.take(5),
            allBookmarks = data.c,
            allStudyNotes = data.d,
            preferences = data.e,
            searchQuery = filters.a,
            selectedFolderId = filters.b,
            sortOrder = filters.c,
            matchingTextAnnotations = filters.d,
            statusMessage = filters.e,
            isImporting = filters.f
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }
    }

    fun thumbnailFile(docId: String): File = repository.thumbnailFileFor(docId)

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
        viewModelScope.launch {
            matchingAnnotationsFlow.value = repository.searchTextAnnotations(query)
        }
    }

    fun selectFolder(folderId: String?) {
        selectedFolderFlow.value = folderId
    }

    fun setSortOrder(order: SortOrder) {
        sortOrderFlow.value = order
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }

    fun importPdf(uri: Uri, onImported: (DocumentEntity) -> Unit = {}) {
        viewModelScope.launch {
            isImportingFlow.value = true
            val imported = repository.importPdfFromUri(uri, selectedFolderFlow.value)
            isImportingFlow.value = false
            if (imported != null) {
                statusMessageFlow.value = "Imported \"${imported.title}\""
                onImported(imported)
            } else {
                statusMessageFlow.value = "Unable to open PDF file"
            }
        }
    }

    fun createNotebook(
        title: String,
        template: NotebookTemplate,
        pageCount: Int,
        folderId: String?,
        onCreated: (DocumentEntity) -> Unit
    ) {
        viewModelScope.launch {
            val doc = repository.createNotebookPdf(title, template, pageCount, folderId)
            statusMessageFlow.value = "Created \"${doc.title}\""
            onCreated(doc)
        }
    }

    fun renameDocument(docId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameDocument(docId, newTitle)
        }
    }

    fun moveDocumentToFolder(docId: String, folderId: String?) {
        viewModelScope.launch {
            repository.moveDocumentToFolder(docId, folderId)
        }
    }

    fun toggleRevision(doc: DocumentEntity) {
        viewModelScope.launch {
            repository.setDocumentRevision(doc.id, !doc.isRevision)
        }
    }

    fun toggleImportant(doc: DocumentEntity) {
        viewModelScope.launch {
            repository.setDocumentImportant(doc.id, !doc.isImportant)
        }
    }

    fun deleteDocument(doc: DocumentEntity) {
        viewModelScope.launch {
            repository.deleteDocument(doc)
            if (uiState.value.preferences.lastOpenedDocumentId == doc.id) {
                penPreferencesRepository.setLastOpenedDocumentId(null)
            }
            statusMessageFlow.value = "Deleted \"${doc.title}\""
        }
    }

    fun createFolder(name: String, subjectTag: String, colorArgb: Long) {
        viewModelScope.launch {
            repository.createFolder(name, subjectTag, colorArgb)
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            if (selectedFolderFlow.value == folderId) selectedFolderFlow.value = null
            repository.deleteFolder(folderId)
        }
    }

    fun saveStudyNote(
        id: String? = null,
        documentId: String? = null,
        pageIndex: Int? = null,
        subject: String,
        title: String,
        content: String,
        isRevision: Boolean
    ) {
        viewModelScope.launch {
            repository.saveStudyNote(id, documentId, pageIndex, subject, title, content, isRevision)
            statusMessageFlow.value = "Study note saved"
        }
    }

    fun deleteStudyNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteStudyNote(noteId)
        }
    }

    fun deleteBookmark(bookmarkId: String) {
        viewModelScope.launch {
            repository.deleteBookmarkById(bookmarkId)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { penPreferencesRepository.setThemeMode(mode) }
    }

    fun setDefaultReadingMode(mode: ReadingMode) {
        viewModelScope.launch { penPreferencesRepository.setDefaultReadingMode(mode) }
    }

    fun setStylusOnlyMode(enabled: Boolean) {
        viewModelScope.launch { penPreferencesRepository.setStylusOnlyMode(enabled) }
    }

    fun setRestoreLastDocument(enabled: Boolean) {
        viewModelScope.launch { penPreferencesRepository.setRestoreLastDocument(enabled) }
    }

    private data class FiveTuple<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
    private data class SixTuple<A, B, C, D, E, F>(val a: A, val b: B, val c: C, val d: D, val e: E, val f: F)

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LibraryViewModel(
                        repository = container.repository,
                        penPreferencesRepository = container.penPreferencesRepository
                    ) as T
                }
            }
    }
}
