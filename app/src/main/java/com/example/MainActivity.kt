package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.domain.model.ThemeMode
import com.example.ui.library.LibraryScreen
import com.example.ui.library.LibraryViewModel
import com.example.ui.library.SettingsScreen
import com.example.ui.library.StudyHubScreen
import com.example.ui.reader.ReaderScreen
import com.example.ui.reader.ReaderViewModel
import com.example.ui.theme.ClinNoteTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object ClinNoteRoutes {
    const val LIBRARY = "library"
    const val STUDY_HUB = "study_hub"
    const val SETTINGS = "settings"
    const val READER = "reader/{documentId}?page={page}"

    fun readerRoute(documentId: String, page: Int? = null): String =
        if (page != null) "reader/$documentId?page=$page" else "reader/$documentId"
}

class MainActivity : ComponentActivity() {

    private var externalPdfDocId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ClinNoteApplication).container

        handleIncomingIntent(intent, container)

        setContent {
            val prefs by container.penPreferencesRepository.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = com.example.domain.model.PenPreferencesState())

            val darkTheme = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            ClinNoteTheme(darkTheme = darkTheme) {
                ClinNoteAppRoot(
                    container = container,
                    externalPdfDocId = externalPdfDocId,
                    onConsumedExternalPdf = { externalPdfDocId = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val container = (application as ClinNoteApplication).container
        handleIncomingIntent(intent, container)
    }

    private fun handleIncomingIntent(intent: Intent?, container: AppContainer) {
        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            val uri = intent.data ?: return
            lifecycleScope.launch {
                val imported = container.repository.importPdfFromUri(uri)
                if (imported != null) {
                    externalPdfDocId = imported.id
                }
            }
        }
    }
}

@Composable
private fun ClinNoteAppRoot(
    container: AppContainer,
    externalPdfDocId: String?,
    onConsumedExternalPdf: () -> Unit
) {
    val navController = rememberNavController()
    val libraryViewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(container))
    val libraryUiState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var didRestoreLastDoc by rememberSaveable { mutableStateOf(false) }

    // Open externally shared/viewed PDF directly
    LaunchedEffect(externalPdfDocId) {
        if (externalPdfDocId != null) {
            navController.navigate(ClinNoteRoutes.readerRoute(externalPdfDocId))
            onConsumedExternalPdf()
        }
    }

    // Restore last opened document cleanly on cold start if enabled
    LaunchedEffect(libraryUiState.documents) {
        if (!didRestoreLastDoc && externalPdfDocId == null && libraryUiState.documents.isNotEmpty()) {
            didRestoreLastDoc = true
            val prefs = container.penPreferencesRepository.preferencesFlow.first()
            val lastId = prefs.lastOpenedDocumentId
            if (prefs.restoreLastDocument && lastId != null && libraryUiState.documents.any { it.id == lastId }) {
                navController.navigate(ClinNoteRoutes.readerRoute(lastId))
            }
        }
    }

    LaunchedEffect(libraryUiState.statusMessage) {
        val msg = libraryUiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        libraryViewModel.clearStatusMessage()
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isInReader = currentRoute?.startsWith("reader/") == true

    val topDestinations = listOf(
        Triple(ClinNoteRoutes.LIBRARY, stringResource(R.string.nav_library), Icons.Filled.FolderCopy to Icons.Outlined.FolderCopy),
        Triple(ClinNoteRoutes.STUDY_HUB, stringResource(R.string.nav_study_hub), Icons.Filled.School to Icons.Outlined.School),
        Triple(ClinNoteRoutes.SETTINGS, stringResource(R.string.nav_settings), Icons.Filled.Settings to Icons.Outlined.Settings)
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { if (!isInReader) SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isInReader && !useNavigationRail) {
                    NavigationBar {
                        topDestinations.forEach { (route, label, icons) ->
                            val selected = currentRoute == route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(route) {
                                        popUpTo(ClinNoteRoutes.LIBRARY) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (!isInReader) Modifier.padding(innerPadding) else Modifier)
            ) {
                if (!isInReader && useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.statusBarsPadding()
                    ) {
                        topDestinations.forEach { (route, label, icons) ->
                            val selected = currentRoute == route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(route) {
                                        popUpTo(ClinNoteRoutes.LIBRARY) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ClinNoteRoutes.LIBRARY,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ClinNoteRoutes.LIBRARY) {
                        LibraryScreen(
                            uiState = libraryUiState,
                            thumbnailFileProvider = libraryViewModel::thumbnailFile,
                            onSearchQueryChange = libraryViewModel::setSearchQuery,
                            onSelectFolder = libraryViewModel::selectFolder,
                            onSetSortOrder = libraryViewModel::setSortOrder,
                            onOpenDocument = { docId, page ->
                                navController.navigate(ClinNoteRoutes.readerRoute(docId, page))
                            },
                            onImportPdfUri = { uri ->
                                libraryViewModel.importPdf(uri) { doc ->
                                    navController.navigate(ClinNoteRoutes.readerRoute(doc.id))
                                }
                            },
                            onCreateNotebook = { title, template, pages, folderId ->
                                libraryViewModel.createNotebook(title, template, pages, folderId) { doc ->
                                    navController.navigate(ClinNoteRoutes.readerRoute(doc.id))
                                }
                            },
                            onRenameDocument = libraryViewModel::renameDocument,
                            onMoveDocument = libraryViewModel::moveDocumentToFolder,
                            onToggleRevision = libraryViewModel::toggleRevision,
                            onDeleteDocument = libraryViewModel::deleteDocument,
                            onCreateFolder = libraryViewModel::createFolder
                        )
                    }

                    composable(ClinNoteRoutes.STUDY_HUB) {
                        StudyHubScreen(
                            uiState = libraryUiState,
                            onOpenDocument = { docId, page ->
                                navController.navigate(ClinNoteRoutes.readerRoute(docId, page))
                            },
                            onSaveStudyNote = libraryViewModel::saveStudyNote,
                            onDeleteStudyNote = libraryViewModel::deleteStudyNote,
                            onDeleteBookmark = libraryViewModel::deleteBookmark,
                            onToggleDocumentRevision = libraryViewModel::toggleRevision
                        )
                    }

                    composable(ClinNoteRoutes.SETTINGS) {
                        SettingsScreen(
                            uiState = libraryUiState,
                            onSetThemeMode = libraryViewModel::setThemeMode,
                            onSetDefaultReadingMode = libraryViewModel::setDefaultReadingMode,
                            onSetStylusOnlyMode = libraryViewModel::setStylusOnlyMode,
                            onSetRestoreLastDocument = libraryViewModel::setRestoreLastDocument
                        )
                    }

                    composable(
                        route = ClinNoteRoutes.READER,
                        arguments = listOf(
                            navArgument("documentId") { type = NavType.StringType },
                            navArgument("page") {
                                type = NavType.IntType
                                defaultValue = -1
                            }
                        )
                    ) { backStackEntry ->
                        val docId = backStackEntry.arguments?.getString("documentId") ?: return@composable
                        val pageArg = backStackEntry.arguments?.getInt("page")?.takeIf { it >= 0 }
                        val readerVm: ReaderViewModel = viewModel(
                            key = "reader_${docId}_${pageArg ?: -1}",
                            factory = ReaderViewModel.factory(container, docId, pageArg)
                        )
                        ReaderScreen(
                            viewModel = readerVm,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    navController.navigate(ClinNoteRoutes.LIBRARY) {
                                        popUpTo(ClinNoteRoutes.LIBRARY) { inclusive = true }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
