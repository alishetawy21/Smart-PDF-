package com.example.ui.reader

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ActiveTool
import com.example.domain.model.PageAnnotation
import com.example.domain.model.ReadingMode
import com.example.domain.model.SearchHitSource

private data class PendingTextEdit(
    val pageIndex: Int,
    val normX: Float,
    val normY: Float,
    val existing: PageAnnotation?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showAnnotationSettings by remember { mutableStateOf(false) }
    var showPagesAndBookmarksSheet by remember { mutableStateOf(false) }
    var showAddStudyNoteDialog by remember { mutableStateOf(false) }
    var pendingTextEdit by remember { mutableStateOf<PendingTextEdit?>(null) }
    var jumpToPageEvent by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var jumpNonce by remember { mutableIntStateOf(0) }

    // Flush reading position & annotations when lifecycle pauses/stops or screen exits
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.flushReadingStateNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.flushReadingStateNow()
        }
    }

    BackHandler {
        when {
            uiState.isFullscreen -> viewModel.toggleFullscreen()
            uiState.isSearchOpen -> viewModel.toggleSearchOpen(false)
            uiState.selectedAnnotationIds.isNotEmpty() -> viewModel.clearSelection()
            else -> {
                viewModel.flushReadingStateNow()
                onBack()
            }
        }
    }

    // Zero-permission Android Photo Picker for image insertion
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.insertImageAnnotation(uiState.currentPage, uri)
        } else if (uiState.preferences.activeTool == ActiveTool.IMAGE) {
            viewModel.selectTool(ActiveTool.HAND)
        }
    }

    // SAF CreateDocument for exporting annotated PDF
    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.openOutputStream(uri)?.let { out ->
                viewModel.exportAnnotatedPdf(out)
            }
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AnimatedVisibility(visible = !uiState.isFullscreen) {
                Box {
                    ReaderTwoRowToolbar(
                        documentTitle = uiState.document?.title ?: "ClinNote",
                        currentPage = uiState.currentPage,
                        pageCount = uiState.pageCount,
                        canUndo = uiState.canUndo,
                        canRedo = uiState.canRedo,
                        isBookmarked = uiState.isCurrentPageBookmarked,
                        isSearchOpen = uiState.isSearchOpen,
                        preferences = uiState.preferences,
                        onBack = {
                            viewModel.flushReadingStateNow()
                            onBack()
                        },
                        onTitleClick = { showPagesAndBookmarksSheet = true },
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onToggleSearch = { viewModel.toggleSearchOpen() },
                        onToggleBookmark = viewModel::toggleBookmarkCurrentPage,
                        onOpenMoreOptions = { showMoreMenu = true },
                        onSelectTool = { tool ->
                            if (tool == ActiveTool.IMAGE) {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            } else {
                                viewModel.selectTool(tool)
                            }
                        },
                        onOpenAnnotationSettings = { showAnnotationSettings = true }
                    )

                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 48.dp, end = 8.dp)
                    ) {
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (uiState.readingMode == ReadingMode.CONTINUOUS) {
                                            "Switch to Single-Page View"
                                        } else {
                                            "Switch to Continuous Scroll"
                                        }
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (uiState.readingMode == ReadingMode.CONTINUOUS) {
                                            Icons.Default.ViewCarousel
                                        } else {
                                            Icons.Default.ViewAgenda
                                        },
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    val next = if (uiState.readingMode == ReadingMode.CONTINUOUS) {
                                        ReadingMode.SINGLE_PAGE
                                    } else {
                                        ReadingMode.CONTINUOUS
                                    }
                                    viewModel.setReadingMode(next)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Pages & Bookmarks") },
                                leadingIcon = { Icon(Icons.Default.GridView, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    showPagesAndBookmarksSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Add Clinical Study Note") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    showAddStudyNoteDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (uiState.document?.isRevision == true) {
                                            "Remove from Revision List"
                                        } else {
                                            "Mark for Revision"
                                        }
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.School, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.toggleRevisionFlag()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (uiState.darkPaperMode) "Standard Paper Mode" else "Dark Paper Reading"
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.DarkMode, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.toggleDarkPaperMode()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Fullscreen Focus Mode") },
                                leadingIcon = { Icon(Icons.Default.Fullscreen, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.toggleFullscreen()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Export Annotated PDF") },
                                leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    val title = uiState.document?.title ?: "ClinNote"
                                    exportPdfLauncher.launch("${title}_annotated.pdf")
                                }
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.document == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Unable to load PDF document.")
                    }
                }
                else -> {
                    PdfCanvasViewport(
                        filePath = uiState.document!!.filePath,
                        pageMetas = uiState.pageMetas,
                        annotations = uiState.annotations,
                        preferences = uiState.preferences,
                        readingMode = uiState.readingMode,
                        darkPaperMode = uiState.darkPaperMode,
                        currentPage = uiState.currentPage,
                        initialScrollOffsetY = uiState.scrollOffsetY,
                        initialZoomScale = uiState.zoomScale,
                        selectedAnnotationIds = uiState.selectedAnnotationIds,
                        selectedPageIndex = uiState.selectedPageIndex,
                        renderEngine = viewModel.renderEngine,
                        jumpToPageEvent = jumpToPageEvent,
                        onViewportChanged = { page, scrollY, zoom ->
                            viewModel.updateViewportState(page, scrollY, zoom)
                        },
                        onStylusDetected = viewModel::autoEnableStylusModeOnStylusDetect,
                        onCommitStroke = viewModel::commitStroke,
                        onCommitShape = viewModel::commitShape,
                        onRequestTextDialog = { page, nx, ny, existing ->
                            pendingTextEdit = PendingTextEdit(page, nx, ny, existing)
                        },
                        onStartEraser = viewModel::startEraserGesture,
                        onEraseAt = viewModel::eraseAt,
                        onFinishEraser = viewModel::finishEraserGesture,
                        onSelectByLasso = viewModel::selectByLasso,
                        onMoveSelection = viewModel::moveSelectedAnnotations,
                        onFinishMoveSelection = viewModel::finishSelectionMove,
                        onRecolorSelection = viewModel::recolorSelectedAnnotations,
                        onDeleteSelection = viewModel::deleteSelectedAnnotations,
                        onClearSelection = viewModel::clearSelection
                    )
                }
            }

            // Search Overlay Panel
            AnimatedVisibility(
                visible = uiState.isSearchOpen && !uiState.isFullscreen,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 6.dp,
                    tonalElevation = 4.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = viewModel::updateSearchQuery,
                                placeholder = { Text("Search PDF text, notes, bookmarks…") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reader_search_input")
                            )
                            IconButton(onClick = { viewModel.toggleSearchOpen(false) }) {
                                Icon(Icons.Default.Close, contentDescription = "Close search")
                            }
                        }

                        if (uiState.isSearching) {
                            Text(
                                text = "Searching…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        } else if (uiState.searchQuery.isNotBlank()) {
                            if (uiState.searchHits.isEmpty()) {
                                Text(
                                    text = "No matches found.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp)
                                        .padding(top = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(uiState.searchHits) { hit ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    jumpNonce++
                                                    jumpToPageEvent = hit.pageIndex to jumpNonce
                                                    viewModel.toggleSearchOpen(false)
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.primaryContainer,
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = "P.${hit.pageIndex + 1}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                Spacer(Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = hit.snippet,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = when (hit.source) {
                                                            SearchHitSource.PDF_TEXT -> "PDF Text"
                                                            SearchHitSource.ANNOTATION_NOTE -> "Annotation Note"
                                                            SearchHitSource.BOOKMARK -> "Bookmark"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Fullscreen Exit Pill
            if (uiState.isFullscreen) {
                FilledTonalButton(
                    onClick = viewModel::toggleFullscreen,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Default.FullscreenExit, contentDescription = "Exit fullscreen", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Show Tools")
                }
            }
        }
    }

    // Pen & Annotation Settings Sheet
    if (showAnnotationSettings) {
        AnnotationSettingsSheet(
            preferences = uiState.preferences,
            onDismiss = { showAnnotationSettings = false },
            onSelectPenType = viewModel::selectPenType,
            onUpdatePenColor = viewModel::updateActivePenColor,
            onUpdatePenWidth = viewModel::updateActivePenWidth,
            onUpdatePenOpacity = viewModel::updateActivePenOpacity,
            onApplyPreset = viewModel::applyPenPreset,
            onUpdateEraser = viewModel::updateEraserConfig,
            onUpdateShape = viewModel::updateShapeConfig,
            onUpdateText = viewModel::updateTextConfig,
            onSetStylusOnlyMode = viewModel::setStylusOnlyMode
        )
    }

    // Page Thumbnails & Bookmarks Sheet
    if (showPagesAndBookmarksSheet && uiState.document != null) {
        PagesAndBookmarksSheet(
            filePath = uiState.document!!.filePath,
            pageCount = uiState.pageCount,
            currentPage = uiState.currentPage,
            bookmarks = uiState.bookmarks,
            renderEngine = viewModel.renderEngine,
            onJumpToPage = { page ->
                showPagesAndBookmarksSheet = false
                jumpNonce++
                jumpToPageEvent = page to jumpNonce
            },
            onDismiss = { showPagesAndBookmarksSheet = false }
        )
    }

    // Text Annotation Dialog
    pendingTextEdit?.let { edit ->
        var textValue by remember(edit) { mutableStateOf(edit.existing?.payload?.text ?: "") }
        AlertDialog(
            onDismissRequest = { pendingTextEdit = null },
            title = { Text(if (edit.existing == null) "Add Text Note" else "Edit Text Note") },
            text = {
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { textValue = it },
                    label = { Text("Clinical annotation") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.upsertTextAnnotation(
                        existingId = edit.existing?.id,
                        pageIndex = edit.pageIndex,
                        normX = edit.normX,
                        normY = edit.normY,
                        text = textValue
                    )
                    pendingTextEdit = null
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (edit.existing != null) {
                        TextButton(onClick = {
                            viewModel.upsertTextAnnotation(
                                existingId = edit.existing.id,
                                pageIndex = edit.pageIndex,
                                normX = edit.normX,
                                normY = edit.normY,
                                text = ""
                            )
                            pendingTextEdit = null
                        }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = { pendingTextEdit = null }) { Text("Cancel") }
                }
            }
        )
    }

    // Clinical Study Note Dialog linked to current document & page
    if (showAddStudyNoteDialog) {
        var noteTitle by remember { mutableStateOf("") }
        var noteSubject by remember { mutableStateOf("Clinical") }
        var noteBody by remember { mutableStateOf("") }
        var markRevision by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddStudyNoteDialog = false },
            title = { Text("Clinical Study Note (Page ${uiState.currentPage + 1})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("Title / Topic") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteSubject,
                        onValueChange = { noteSubject = it },
                        label = { Text("Medical Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteBody,
                        onValueChange = { noteBody = it },
                        label = { Text("High-yield clinical pearl") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Add to Revision Queue", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = markRevision, onCheckedChange = { markRevision = it })
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = noteBody.isNotBlank() || noteTitle.isNotBlank(),
                    onClick = {
                        viewModel.saveStudyNoteForPage(noteTitle, noteBody, noteSubject, markRevision)
                        showAddStudyNoteDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddStudyNoteDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PagesAndBookmarksSheet(
    filePath: String,
    pageCount: Int,
    currentPage: Int,
    bookmarks: List<com.example.data.local.BookmarkEntity>,
    renderEngine: com.example.pdf.PdfRenderEngine,
    onJumpToPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 560.dp)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Thumbnails ($pageCount)") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Bookmarks (${bookmarks.size})") })
            }

            if (selectedTab == 0) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 110.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items((0 until pageCount).toList()) { pageIdx ->
                        var thumb by remember(filePath, pageIdx) { mutableStateOf<Bitmap?>(null) }
                        LaunchedEffect(filePath, pageIdx) {
                            thumb = renderEngine.renderPage(filePath, pageIdx, 220)
                        }
                        val isCurrent = pageIdx == currentPage
                        val isBookmarked = bookmarks.any { it.pageIndex == pageIdx }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onJumpToPage(pageIdx) }
                                .padding(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.72f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(
                                        width = if (isCurrent) 2.5.dp else 1.dp,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                            ) {
                                thumb?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Page ${pageIdx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                if (isBookmarked) {
                                    Icon(
                                        imageVector = Icons.Default.Bookmark,
                                        contentDescription = "Bookmarked",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(18.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Page ${pageIdx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                if (bookmarks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Tap the bookmark icon in the top bar to mark high-yield pages.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(bookmarks) { bm ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onJumpToPage(bm.pageIndex) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Bookmark,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bm.label, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Page ${bm.pageIndex + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
