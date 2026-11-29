package com.example.ui.reader

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.BookmarkEntity
import com.example.data.local.ClinNoteRepository
import com.example.data.local.DocumentEntity
import com.example.data.local.PenPreferencesRepository
import com.example.data.local.StudyNoteEntity
import com.example.domain.model.ActiveTool
import com.example.domain.model.AnnotationKind
import com.example.domain.model.AnnotationPayload
import com.example.domain.model.EraserConfig
import com.example.domain.model.EraserMode
import com.example.domain.model.PageAnnotation
import com.example.domain.model.PdfSearchHit
import com.example.domain.model.PenConfig
import com.example.domain.model.PenPreferencesState
import com.example.domain.model.PenType
import com.example.domain.model.ReadingMode
import com.example.domain.model.SearchHitSource
import com.example.domain.model.ShapeConfig
import com.example.domain.model.ShapeType
import com.example.domain.model.StrokePoint
import com.example.domain.model.TextConfig
import com.example.pdf.PdfPageMeta
import com.example.pdf.PdfRenderEngine
import com.example.pdf.PdfTextExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.UUID

data class ReaderUiState(
    val document: DocumentEntity? = null,
    val pageMetas: List<PdfPageMeta> = emptyList(),
    val annotations: List<PageAnnotation> = emptyList(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val studyNotes: List<StudyNoteEntity> = emptyList(),
    val preferences: PenPreferencesState = PenPreferencesState(),
    val currentPage: Int = 0,
    val scrollOffsetY: Float = 0f,
    val zoomScale: Float = 1f,
    val readingMode: ReadingMode = ReadingMode.CONTINUOUS,
    val darkPaperMode: Boolean = false,
    val isFullscreen: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val selectedAnnotationIds: Set<String> = emptySet(),
    val selectedPageIndex: Int? = null,
    val isSearchOpen: Boolean = false,
    val searchQuery: String = "",
    val searchHits: List<PdfSearchHit> = emptyList(),
    val isSearching: Boolean = false,
    val isLoading: Boolean = true,
    val lastSavedTimestampMs: Long = 0L,
    val statusMessage: String? = null
) {
    val pageCount: Int get() = pageMetas.size.coerceAtLeast(document?.pageCount ?: 1)
    val isCurrentPageBookmarked: Boolean get() = bookmarks.any { it.pageIndex == currentPage }

    fun annotationsForPage(pageIndex: Int): List<PageAnnotation> =
        annotations.filter { it.pageIndex == pageIndex }.sortedBy { it.zOrder }
}

class ReaderViewModel(
    private val documentId: String,
    initialPageOverride: Int?,
    private val repository: ClinNoteRepository,
    private val penPreferencesRepository: PenPreferencesRepository,
    val renderEngine: PdfRenderEngine,
    private val applicationScope: CoroutineScope
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val history = AnnotationHistoryManager()
    private var eraserSnapshotPushed = false
    private var readingStateSaveJob: Job? = null
    private var searchJob: Job? = null
    private var hasInitializedViewport = false

    init {
        viewModelScope.launch {
            val doc = repository.getDocumentById(documentId)
            if (doc != null) {
                penPreferencesRepository.setLastOpenedDocumentId(doc.id)
                val metas = renderEngine.readDocumentMetadata(doc.filePath)
                val initialAnnotations = repository.getAnnotationsOnce(doc.id)
                val startPage = (initialPageOverride ?: doc.currentPage)
                    .coerceIn(0, (metas.size - 1).coerceAtLeast(0))
                val initialMode = runCatching { ReadingMode.valueOf(doc.readingMode) }
                    .getOrDefault(ReadingMode.CONTINUOUS)

                _uiState.update {
                    it.copy(
                        document = doc,
                        pageMetas = metas,
                        annotations = initialAnnotations,
                        currentPage = startPage,
                        scrollOffsetY = if (initialPageOverride != null) 0f else doc.scrollOffsetY,
                        zoomScale = doc.zoomScale.coerceIn(0.75f, 4.0f),
                        readingMode = initialMode,
                        isLoading = false
                    )
                }
                hasInitializedViewport = true
            } else {
                _uiState.update { it.copy(isLoading = false, statusMessage = "Document not found") }
            }
        }

        viewModelScope.launch {
            combine(
                repository.observeDocument(documentId),
                repository.observeBookmarksForDocument(documentId),
                repository.observeStudyNotesForDocument(documentId),
                penPreferencesRepository.preferencesFlow
            ) { doc, bookmarks, notes, prefs ->
                Quad(doc, bookmarks, notes, prefs)
            }.collect { (doc, bookmarks, notes, prefs) ->
                _uiState.update { state ->
                    state.copy(
                        document = doc ?: state.document,
                        bookmarks = bookmarks,
                        studyNotes = notes,
                        preferences = prefs
                    )
                }
            }
        }
    }

    // --- Two-Row Toolbar & Pen Studio Actions ---

    fun selectTool(tool: ActiveTool) {
        viewModelScope.launch {
            penPreferencesRepository.setActiveTool(tool)
            if (tool != ActiveTool.LASSO) {
                _uiState.update { it.copy(selectedAnnotationIds = emptySet(), selectedPageIndex = null) }
            }
        }
    }

    fun selectPenType(penType: PenType) {
        viewModelScope.launch {
            penPreferencesRepository.selectDrawingPen(penType)
        }
    }

    fun updateActivePenColor(colorArgb: Long) {
        val prefs = _uiState.value.preferences
        val penType = if (prefs.activeTool == ActiveTool.HIGHLIGHTER) PenType.HIGHLIGHTER else prefs.selectedDrawingPen
        val currentCfg = prefs.penConfigs[penType] ?: PenConfig(penType)
        viewModelScope.launch {
            penPreferencesRepository.updatePenConfig(penType, currentCfg.copy(colorArgb = colorArgb))
        }
    }

    fun updateActivePenWidth(widthPx: Float) {
        val prefs = _uiState.value.preferences
        val penType = if (prefs.activeTool == ActiveTool.HIGHLIGHTER) PenType.HIGHLIGHTER else prefs.selectedDrawingPen
        val currentCfg = prefs.penConfigs[penType] ?: PenConfig(penType)
        viewModelScope.launch {
            penPreferencesRepository.updatePenConfig(penType, currentCfg.copy(strokeWidthPx = widthPx))
        }
    }

    fun updateActivePenOpacity(opacity: Float) {
        val prefs = _uiState.value.preferences
        val penType = if (prefs.activeTool == ActiveTool.HIGHLIGHTER) PenType.HIGHLIGHTER else prefs.selectedDrawingPen
        val currentCfg = prefs.penConfigs[penType] ?: PenConfig(penType)
        viewModelScope.launch {
            penPreferencesRepository.updatePenConfig(
                penType,
                currentCfg.copy(opacity = opacity.coerceIn(0.05f, 1.0f))
            )
        }
    }

    fun applyPenPreset(penType: PenType, colorArgb: Long, widthPx: Float, opacity: Float) {
        viewModelScope.launch {
            penPreferencesRepository.updatePenConfig(
                penType,
                PenConfig(penType, colorArgb, widthPx, opacity)
            )
            penPreferencesRepository.selectDrawingPen(penType)
        }
    }

    fun updateEraserConfig(mode: EraserMode? = null, sizePx: Float? = null) {
        val current = _uiState.value.preferences.eraserConfig
        viewModelScope.launch {
            penPreferencesRepository.updateEraserConfig(
                current.copy(
                    mode = mode ?: current.mode,
                    sizePx = sizePx ?: current.sizePx
                )
            )
        }
    }

    fun updateShapeConfig(
        shapeType: ShapeType? = null,
        colorArgb: Long? = null,
        strokeWidthPx: Float? = null,
        opacity: Float? = null,
        filled: Boolean? = null
    ) {
        val current = _uiState.value.preferences.shapeConfig
        viewModelScope.launch {
            penPreferencesRepository.updateShapeConfig(
                current.copy(
                    shapeType = shapeType ?: current.shapeType,
                    colorArgb = colorArgb ?: current.colorArgb,
                    strokeWidthPx = strokeWidthPx ?: current.strokeWidthPx,
                    opacity = opacity ?: current.opacity,
                    filled = filled ?: current.filled
                )
            )
        }
    }

    fun updateTextConfig(
        colorArgb: Long? = null,
        fontSizeSp: Float? = null,
        hasCardBackground: Boolean? = null
    ) {
        val current = _uiState.value.preferences.textConfig
        viewModelScope.launch {
            penPreferencesRepository.updateTextConfig(
                current.copy(
                    colorArgb = colorArgb ?: current.colorArgb,
                    fontSizeSp = fontSizeSp ?: current.fontSizeSp,
                    hasCardBackground = hasCardBackground ?: current.hasCardBackground
                )
            )
        }
    }

    fun setStylusOnlyMode(enabled: Boolean) {
        viewModelScope.launch {
            penPreferencesRepository.setStylusOnlyMode(enabled)
        }
    }

    fun autoEnableStylusModeOnStylusDetect() {
        if (!_uiState.value.preferences.stylusOnlyMode) {
            setStylusOnlyMode(true)
            _uiState.update { it.copy(statusMessage = "Stylus detected: Palm rejection enabled (finger scrolls)") }
        }
    }

    // --- Annotation Creation, Editing, Erasing, Lasso, Undo/Redo ---

    fun commitStroke(pageIndex: Int, points: List<StrokePoint>) {
        if (points.isEmpty()) return
        val state = _uiState.value
        val activeCfg = state.preferences.activePenConfig
        val nextZ = (state.annotations.maxOfOrNull { it.zOrder } ?: 0L) + 1L
        val annotation = PageAnnotation(
            id = UUID.randomUUID().toString(),
            documentId = documentId,
            pageIndex = pageIndex,
            kind = AnnotationKind.STROKE,
            zOrder = nextZ,
            payload = AnnotationPayload(
                penType = activeCfg.penType,
                points = points,
                colorArgb = activeCfg.colorArgb,
                strokeWidthPx = activeCfg.strokeWidthPx,
                opacity = activeCfg.opacity
            )
        )
        mutateAnnotations(pushUndo = true) { current ->
            current + annotation
        }
        persistIncrementalUpsert(listOf(annotation))
    }

    fun commitShape(pageIndex: Int, startX: Float, startY: Float, endX: Float, endY: Float) {
        val cfg = _uiState.value.preferences.shapeConfig
        val nextZ = (_uiState.value.annotations.maxOfOrNull { it.zOrder } ?: 0L) + 1L
        val annotation = PageAnnotation(
            id = UUID.randomUUID().toString(),
            documentId = documentId,
            pageIndex = pageIndex,
            kind = AnnotationKind.SHAPE,
            zOrder = nextZ,
            payload = AnnotationPayload(
                shapeType = cfg.shapeType,
                startX = startX.coerceIn(0f, 1f),
                startY = startY.coerceIn(0f, 1f),
                endX = endX.coerceIn(0f, 1f),
                endY = endY.coerceIn(0f, 1f),
                colorArgb = cfg.colorArgb,
                strokeWidthPx = cfg.strokeWidthPx,
                opacity = cfg.opacity,
                filled = cfg.filled
            )
        )
        mutateAnnotations(pushUndo = true) { it + annotation }
        persistIncrementalUpsert(listOf(annotation))
    }

    fun upsertTextAnnotation(
        existingId: String?,
        pageIndex: Int,
        normX: Float,
        normY: Float,
        text: String
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            if (existingId != null) {
                mutateAnnotations(pushUndo = true) { list -> list.filterNot { it.id == existingId } }
                persistFullDocumentAnnotations()
            }
            return
        }
        val state = _uiState.value
        val existing = existingId?.let { id -> state.annotations.firstOrNull { it.id == id } }
        val cfg = state.preferences.textConfig
        val nextZ = (state.annotations.maxOfOrNull { it.zOrder } ?: 0L) + 1L
        val updated = existing?.copy(
            payload = existing.payload.copy(
                startX = normX.coerceIn(0f, 0.92f),
                startY = normY.coerceIn(0f, 0.94f),
                text = trimmed
            ),
            updatedAt = System.currentTimeMillis()
        ) ?: PageAnnotation(
            id = UUID.randomUUID().toString(),
            documentId = documentId,
            pageIndex = pageIndex,
            kind = AnnotationKind.TEXT,
            zOrder = nextZ,
            payload = AnnotationPayload(
                startX = normX.coerceIn(0f, 0.92f),
                startY = normY.coerceIn(0f, 0.94f),
                text = trimmed,
                colorArgb = cfg.colorArgb,
                fontSizeSp = cfg.fontSizeSp,
                hasCardBackground = cfg.hasCardBackground
            )
        )
        mutateAnnotations(pushUndo = true) { list ->
            if (existing != null) list.map { if (it.id == existing.id) updated else it }
            else list + updated
        }
        persistIncrementalUpsert(listOf(updated))
    }

    fun insertImageAnnotation(pageIndex: Int, uri: Uri, normX: Float = 0.25f, normY: Float = 0.25f) {
        viewModelScope.launch {
            val savedPath = repository.copyImageToPrivateStorage(uri)
            if (savedPath == null) {
                _uiState.update { it.copy(statusMessage = "Failed to insert image") }
                return@launch
            }
            val nextZ = (_uiState.value.annotations.maxOfOrNull { it.zOrder } ?: 0L) + 1L
            val ann = PageAnnotation(
                id = UUID.randomUUID().toString(),
                documentId = documentId,
                pageIndex = pageIndex,
                kind = AnnotationKind.IMAGE,
                zOrder = nextZ,
                payload = AnnotationPayload(
                    imagePath = savedPath,
                    startX = normX.coerceIn(0.05f, 0.65f),
                    startY = normY.coerceIn(0.05f, 0.70f),
                    widthNorm = 0.34f,
                    heightNorm = 0.24f
                )
            )
            mutateAnnotations(pushUndo = true) { it + ann }
            persistIncrementalUpsert(listOf(ann))
            selectTool(ActiveTool.LASSO)
            _uiState.update {
                it.copy(
                    selectedAnnotationIds = setOf(ann.id),
                    selectedPageIndex = pageIndex,
                    statusMessage = "Image inserted — drag to move"
                )
            }
        }
    }

    fun startEraserGesture() {
        eraserSnapshotPushed = false
    }

    fun eraseAt(pageIndex: Int, normX: Float, normY: Float, pageWidthPx: Float) {
        val state = _uiState.value
        val cfg = state.preferences.eraserConfig
        val radiusNorm = (cfg.sizePx / pageWidthPx.coerceAtLeast(300f)).coerceIn(0.012f, 0.14f)
        val pageAnnotations = state.annotations.filter { it.pageIndex == pageIndex }
        if (pageAnnotations.isEmpty()) return

        var changed = false
        val updatedList = mutableListOf<PageAnnotation>()

        state.annotations.forEach { ann ->
            if (ann.pageIndex != pageIndex) {
                updatedList.add(ann)
                return@forEach
            }
            when (cfg.mode) {
                EraserMode.STROKE -> {
                    if (AnnotationEngine.hitTestAnnotation(ann, normX, normY, radiusNorm)) {
                        changed = true
                    } else {
                        updatedList.add(ann)
                    }
                }
                EraserMode.PIXEL -> {
                    if (ann.kind == AnnotationKind.STROKE) {
                        val splitResult = AnnotationEngine.splitStrokeByPixelEraser(ann, normX, normY, radiusNorm)
                        if (splitResult != null) {
                            changed = true
                            updatedList.addAll(splitResult)
                        } else {
                            updatedList.add(ann)
                        }
                    } else if (AnnotationEngine.hitTestAnnotation(ann, normX, normY, radiusNorm)) {
                        changed = true
                    } else {
                        updatedList.add(ann)
                    }
                }
            }
        }

        if (changed) {
            if (!eraserSnapshotPushed) {
                history.pushUndoSnapshot(state.annotations)
                eraserSnapshotPushed = true
            }
            _uiState.update {
                it.copy(
                    annotations = updatedList,
                    canUndo = history.canUndo,
                    canRedo = history.canRedo
                )
            }
        }
    }

    fun finishEraserGesture() {
        if (eraserSnapshotPushed) {
            eraserSnapshotPushed = false
            persistFullDocumentAnnotations()
        }
    }

    fun selectByLasso(pageIndex: Int, lassoPolygon: List<StrokePoint>) {
        val pageAnnotations = _uiState.value.annotations.filter { it.pageIndex == pageIndex }
        val ids = AnnotationEngine.findAnnotationsInsideLasso(pageAnnotations, lassoPolygon)
        _uiState.update {
            it.copy(
                selectedAnnotationIds = ids,
                selectedPageIndex = if (ids.isNotEmpty()) pageIndex else null
            )
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedAnnotationIds = emptySet(), selectedPageIndex = null) }
    }

    fun moveSelectedAnnotations(dxNorm: Float, dyNorm: Float, recordUndo: Boolean) {
        val selected = _uiState.value.selectedAnnotationIds
        if (selected.isEmpty()) return
        mutateAnnotations(pushUndo = recordUndo) { list ->
            list.map { ann ->
                if (ann.id in selected) AnnotationEngine.translateAnnotation(ann, dxNorm, dyNorm) else ann
            }
        }
    }

    fun finishSelectionMove() {
        if (_uiState.value.selectedAnnotationIds.isNotEmpty()) {
            persistFullDocumentAnnotations()
        }
    }

    fun recolorSelectedAnnotations(colorArgb: Long) {
        val selected = _uiState.value.selectedAnnotationIds
        if (selected.isEmpty()) return
        mutateAnnotations(pushUndo = true) { list ->
            list.map { ann ->
                if (ann.id in selected) AnnotationEngine.recolorAnnotation(ann, colorArgb) else ann
            }
        }
        persistFullDocumentAnnotations()
    }

    fun deleteSelectedAnnotations() {
        val selected = _uiState.value.selectedAnnotationIds
        if (selected.isEmpty()) return
        mutateAnnotations(pushUndo = true) { list ->
            list.filterNot { it.id in selected }
        }
        _uiState.update { it.copy(selectedAnnotationIds = emptySet(), selectedPageIndex = null) }
        persistFullDocumentAnnotations()
    }

    fun undo() {
        val prev = history.undo(_uiState.value.annotations) ?: return
        _uiState.update {
            it.copy(
                annotations = prev,
                selectedAnnotationIds = emptySet(),
                canUndo = history.canUndo,
                canRedo = history.canRedo
            )
        }
        persistFullDocumentAnnotations()
    }

    fun redo() {
        val next = history.redo(_uiState.value.annotations) ?: return
        _uiState.update {
            it.copy(
                annotations = next,
                selectedAnnotationIds = emptySet(),
                canUndo = history.canUndo,
                canRedo = history.canRedo
            )
        }
        persistFullDocumentAnnotations()
    }

    private fun mutateAnnotations(pushUndo: Boolean, transform: (List<PageAnnotation>) -> List<PageAnnotation>) {
        _uiState.update { state ->
            if (pushUndo) history.pushUndoSnapshot(state.annotations)
            val next = transform(state.annotations)
            state.copy(
                annotations = next,
                canUndo = history.canUndo,
                canRedo = history.canRedo
            )
        }
    }

    private fun persistIncrementalUpsert(items: List<PageAnnotation>) {
        applicationScope.launch {
            withContext(NonCancellable) {
                repository.saveAnnotations(items)
                _uiState.update { it.copy(lastSavedTimestampMs = System.currentTimeMillis()) }
            }
        }
    }

    private fun persistFullDocumentAnnotations() {
        val snapshot = _uiState.value.annotations
        applicationScope.launch {
            withContext(NonCancellable) {
                repository.replaceAllDocumentAnnotations(documentId, snapshot)
                _uiState.update { it.copy(lastSavedTimestampMs = System.currentTimeMillis()) }
            }
        }
    }

    // --- Navigation, Reading Position, Search, Bookmarks, Study Notes, Export ---

    fun updateViewportState(currentPage: Int? = null, scrollOffsetY: Float? = null, zoomScale: Float? = null) {
        if (!hasInitializedViewport) return
        _uiState.update { state ->
            val maxPage = (state.pageCount - 1).coerceAtLeast(0)
            state.copy(
                currentPage = (currentPage ?: state.currentPage).coerceIn(0, maxPage),
                scrollOffsetY = scrollOffsetY ?: state.scrollOffsetY,
                zoomScale = (zoomScale ?: state.zoomScale).coerceIn(0.75f, 4.0f)
            )
        }
        scheduleReadingStateSave()
    }

    fun setReadingMode(mode: ReadingMode) {
        _uiState.update { it.copy(readingMode = mode) }
        scheduleReadingStateSave()
    }

    fun toggleDarkPaperMode() {
        _uiState.update { it.copy(darkPaperMode = !it.darkPaperMode) }
    }

    fun toggleFullscreen() {
        _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
    }

    fun toggleBookmarkCurrentPage() {
        val page = _uiState.value.currentPage
        viewModelScope.launch {
            val added = repository.toggleBookmark(documentId, page)
            _uiState.update {
                it.copy(statusMessage = if (added) "Bookmarked page ${page + 1}" else "Removed bookmark")
            }
        }
    }

    fun toggleSearchOpen(open: Boolean? = null) {
        _uiState.update {
            val next = open ?: !it.isSearchOpen
            it.copy(
                isSearchOpen = next,
                searchQuery = if (!next) "" else it.searchQuery,
                searchHits = if (!next) emptyList() else it.searchHits
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(searchHits = emptyList(), isSearching = false) }
            return
        }
        val docPath = _uiState.value.document?.filePath ?: return
        searchJob = viewModelScope.launch {
            delay(220)
            _uiState.update { it.copy(isSearching = true) }
            val pdfHits = PdfTextExtractor.searchPdf(docPath, query)
            val noteHits = _uiState.value.annotations
                .filter { it.kind == AnnotationKind.TEXT && it.payload.text.contains(query, ignoreCase = true) }
                .map { PdfSearchHit(it.pageIndex, "Note: ${it.payload.text}", SearchHitSource.ANNOTATION_NOTE) }
            val bookmarkHits = _uiState.value.bookmarks
                .filter { it.label.contains(query, ignoreCase = true) }
                .map { PdfSearchHit(it.pageIndex, "Bookmark: ${it.label}", SearchHitSource.BOOKMARK) }
            _uiState.update {
                it.copy(searchHits = noteHits + bookmarkHits + pdfHits, isSearching = false)
            }
        }
    }

    fun toggleRevisionFlag() {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            repository.setDocumentRevision(doc.id, !doc.isRevision)
            _uiState.update {
                it.copy(statusMessage = if (!doc.isRevision) "Added to Revision List" else "Removed from Revision List")
            }
        }
    }

    fun saveStudyNoteForPage(title: String, content: String, subject: String, isRevision: Boolean) {
        val page = _uiState.value.currentPage
        viewModelScope.launch {
            repository.saveStudyNote(
                documentId = documentId,
                pageIndex = page,
                subject = subject,
                title = title,
                content = content,
                isRevision = isRevision
            )
            _uiState.update { it.copy(statusMessage = "Clinical study note saved") }
        }
    }

    fun exportAnnotatedPdf(outputStream: OutputStream) {
        val path = _uiState.value.document?.filePath ?: return
        val grouped = _uiState.value.annotations.groupBy { it.pageIndex }
        viewModelScope.launch {
            val ok = renderEngine.exportAnnotatedPdf(path, grouped, outputStream)
            runCatching { outputStream.close() }
            _uiState.update {
                it.copy(statusMessage = if (ok) "Annotated PDF exported successfully" else "Export failed")
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun scheduleReadingStateSave() {
        readingStateSaveJob?.cancel()
        readingStateSaveJob = viewModelScope.launch {
            delay(400)
            flushReadingStateNow()
        }
    }

    fun flushReadingStateNow() {
        val state = _uiState.value
        if (!hasInitializedViewport || state.document == null) return
        applicationScope.launch {
            withContext(NonCancellable) {
                repository.updateReadingState(
                    docId = documentId,
                    currentPage = state.currentPage,
                    scrollOffsetY = state.scrollOffsetY,
                    zoomScale = state.zoomScale,
                    readingMode = state.readingMode
                )
            }
        }
    }

    override fun onCleared() {
        flushReadingStateNow()
        super.onCleared()
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    companion object {
        fun factory(
            container: AppContainer,
            documentId: String,
            initialPage: Int?
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ReaderViewModel(
                    documentId = documentId,
                    initialPageOverride = initialPage,
                    repository = container.repository,
                    penPreferencesRepository = container.penPreferencesRepository,
                    renderEngine = container.renderEngine,
                    applicationScope = container.applicationScope
                ) as T
            }
        }
    }
}
