package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AnnotationJsonCodec
import com.example.data.local.ClinNoteDatabase
import com.example.data.local.DocumentEntity
import com.example.data.local.PenPreferencesRepository
import com.example.domain.model.ActiveTool
import com.example.domain.model.AnnotationKind
import com.example.domain.model.AnnotationPayload
import com.example.domain.model.PageAnnotation
import com.example.domain.model.PenConfig
import com.example.domain.model.PenPreferencesState
import com.example.domain.model.PenType
import com.example.domain.model.StrokePoint
import com.example.ui.reader.ReaderTwoRowToolbar
import com.example.ui.theme.ClinNoteTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app name is Smart PDF`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Smart PDF", appName)
    }

    @Test
    fun `room database persists documents and annotations across reopen`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_clinnote_persist.db"
        context.deleteDatabase(dbName)

        val db1 = Room.databaseBuilder(context, ClinNoteDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val dao1 = db1.clinNoteDao()

        val doc = DocumentEntity(
            id = "doc_persist_1",
            title = "Cardio ECG",
            filePath = "/tmp/cardio.pdf",
            pageCount = 4,
            currentPage = 2
        )
        dao1.upsertDocument(doc)

        val stroke = PageAnnotation(
            id = "ann_1",
            documentId = "doc_persist_1",
            pageIndex = 2,
            kind = AnnotationKind.STROKE,
            zOrder = 1L,
            payload = AnnotationPayload(
                penType = PenType.FOUNTAIN,
                points = listOf(StrokePoint(0.2f, 0.3f), StrokePoint(0.4f, 0.5f)),
                colorArgb = 0xFF1E3A8A,
                strokeWidthPx = 3.5f,
                opacity = 1.0f
            )
        )
        dao1.upsertAnnotation(AnnotationJsonCodec.toEntity(stroke))
        db1.close()

        // Reopen database simulating app restart
        val db2 = Room.databaseBuilder(context, ClinNoteDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val dao2 = db2.clinNoteDao()

        val restoredDoc = dao2.getDocumentById("doc_persist_1")
        val restoredAnns = dao2.getDocumentAnnotations("doc_persist_1").mapNotNull { AnnotationJsonCodec.fromEntity(it) }
        db2.close()
        context.deleteDatabase(dbName)

        assertEquals("Cardio ECG", restoredDoc?.title)
        assertEquals(2, restoredDoc?.currentPage)
        assertEquals(1, restoredAnns.size)
        assertEquals(PenType.FOUNTAIN, restoredAnns.first().payload.penType)
        assertEquals(3.5f, restoredAnns.first().payload.strokeWidthPx, 0.01f)
    }

    @Test
    fun `pen preferences persist independent pen settings across repository restart`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo1 = PenPreferencesRepository(context)
        repo1.updatePenConfig(PenType.BALLPOINT, PenConfig(PenType.BALLPOINT, 0xFF0F172A, 2.0f, 1.0f))
        repo1.updatePenConfig(PenType.FOUNTAIN, PenConfig(PenType.FOUNTAIN, 0xFF1E3A8A, 3.5f, 1.0f))
        repo1.updatePenConfig(PenType.HIGHLIGHTER, PenConfig(PenType.HIGHLIGHTER, 0xFFFACC15, 8.0f, 0.35f))
        repo1.selectDrawingPen(PenType.FOUNTAIN)

        val repo2 = PenPreferencesRepository(context)
        val restored = repo2.preferencesFlow.first()

        assertEquals(ActiveTool.PEN, restored.activeTool)
        assertEquals(PenType.FOUNTAIN, restored.selectedDrawingPen)
        assertEquals(2.0f, restored.penConfigs[PenType.BALLPOINT]?.strokeWidthPx ?: 0f, 0.01f)
        assertEquals(3.5f, restored.penConfigs[PenType.FOUNTAIN]?.strokeWidthPx ?: 0f, 0.01f)
        assertEquals(0.35f, restored.penConfigs[PenType.HIGHLIGHTER]?.opacity ?: 0f, 0.01f)
        assertTrue(restored.recentColors.contains(0xFFFACC15))
    }

    @Test
    fun `two row toolbar renders all row one and row two controls`() {
        composeRule.setContent {
            ClinNoteTheme {
                ReaderTwoRowToolbar(
                    documentTitle = "Cardiovascular Physiology",
                    currentPage = 0,
                    pageCount = 4,
                    canUndo = true,
                    canRedo = false,
                    isBookmarked = true,
                    isSearchOpen = false,
                    preferences = PenPreferencesState(),
                    onBack = {},
                    onTitleClick = {},
                    onUndo = {},
                    onRedo = {},
                    onToggleSearch = {},
                    onToggleBookmark = {},
                    onOpenMoreOptions = {},
                    onSelectTool = {},
                    onOpenAnnotationSettings = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Row 1
        composeRule.onNodeWithTag("reader_back_button").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_undo_button").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_redo_button").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_search_button").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_bookmark_button").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_more_button").assertIsDisplayed()

        // Row 2
        composeRule.onNodeWithTag("tool_pen").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_highlighter").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_eraser").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_lasso").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_text").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_shapes").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_image").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_hand").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_settings").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "sw600dp-land")
    fun `two row toolbar renders cleanly on tablet landscape without overflow`() {
        composeRule.setContent {
            ClinNoteTheme {
                ReaderTwoRowToolbar(
                    documentTitle = "Renal & Electrolyte Pharmacology",
                    currentPage = 1,
                    pageCount = 3,
                    canUndo = true,
                    canRedo = true,
                    isBookmarked = false,
                    isSearchOpen = false,
                    preferences = PenPreferencesState(),
                    onBack = {},
                    onTitleClick = {},
                    onUndo = {},
                    onRedo = {},
                    onToggleSearch = {},
                    onToggleBookmark = {},
                    onOpenMoreOptions = {},
                    onSelectTool = {},
                    onOpenAnnotationSettings = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_pen").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_hand").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_settings").assertIsDisplayed()
    }
}
