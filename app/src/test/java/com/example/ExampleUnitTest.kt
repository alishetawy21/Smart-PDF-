package com.example

import com.example.domain.model.AnnotationKind
import com.example.domain.model.AnnotationPayload
import com.example.domain.model.PageAnnotation
import com.example.domain.model.PenConfig
import com.example.domain.model.PenPreferencesState
import com.example.domain.model.PenType
import com.example.domain.model.StrokePoint
import com.example.pdf.MedicalPdfSeeder
import com.example.pdf.PdfTextExtractor
import com.example.ui.reader.AnnotationEngine
import com.example.ui.reader.AnnotationHistoryManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempFile

class ExampleUnitTest {

    @Test
    fun `pixel eraser splits stroke into two surviving segments`() {
        val stroke = PageAnnotation(
            id = "s1",
            documentId = "d1",
            pageIndex = 0,
            kind = AnnotationKind.STROKE,
            zOrder = 1L,
            payload = AnnotationPayload(
                penType = PenType.BALLPOINT,
                points = listOf(
                    StrokePoint(0.10f, 0.50f),
                    StrokePoint(0.30f, 0.50f),
                    StrokePoint(0.50f, 0.50f),
                    StrokePoint(0.70f, 0.50f),
                    StrokePoint(0.90f, 0.50f)
                )
            )
        )

        val split = AnnotationEngine.splitStrokeByPixelEraser(
            annotation = stroke,
            eraserX = 0.50f,
            eraserY = 0.50f,
            radiusNorm = 0.08f
        )

        assertNotNull(split)
        assertEquals(2, split!!.size)
        assertTrue(split[0].payload.points.all { it.x < 0.43f })
        assertTrue(split[1].payload.points.all { it.x > 0.57f })
    }

    @Test
    fun `lasso selection finds enclosed annotations and translates them`() {
        val inside = PageAnnotation(
            id = "in",
            documentId = "d1",
            pageIndex = 0,
            kind = AnnotationKind.STROKE,
            zOrder = 1L,
            payload = AnnotationPayload(
                points = listOf(StrokePoint(0.30f, 0.30f), StrokePoint(0.35f, 0.35f))
            )
        )
        val outside = PageAnnotation(
            id = "out",
            documentId = "d1",
            pageIndex = 0,
            kind = AnnotationKind.STROKE,
            zOrder = 2L,
            payload = AnnotationPayload(
                points = listOf(StrokePoint(0.80f, 0.80f), StrokePoint(0.85f, 0.85f))
            )
        )
        val lasso = listOf(
            StrokePoint(0.20f, 0.20f),
            StrokePoint(0.50f, 0.20f),
            StrokePoint(0.50f, 0.50f),
            StrokePoint(0.20f, 0.50f)
        )

        val selected = AnnotationEngine.findAnnotationsInsideLasso(listOf(inside, outside), lasso)
        assertEquals(setOf("in"), selected)

        val moved = AnnotationEngine.translateAnnotation(inside, dxNorm = 0.10f, dyNorm = -0.05f)
        assertEquals(0.40f, moved.payload.points[0].x, 0.0001f)
        assertEquals(0.25f, moved.payload.points[0].y, 0.0001f)
    }

    @Test
    fun `undo and redo history restores exact annotation states`() {
        val history = AnnotationHistoryManager()
        val s1 = PageAnnotation(
            id = "a1",
            documentId = "d1",
            pageIndex = 0,
            kind = AnnotationKind.TEXT,
            zOrder = 1L,
            payload = AnnotationPayload(text = "STEMI")
        )
        val state0 = emptyList<PageAnnotation>()
        history.pushUndoSnapshot(state0)
        val state1 = listOf(s1)

        assertTrue(history.canUndo)
        assertFalse(history.canRedo)

        val undone = history.undo(state1)!!
        assertTrue(undone.isEmpty())
        assertTrue(history.canRedo)

        val redone = history.redo(undone)!!
        assertEquals(1, redone.size)
        assertEquals("STEMI", redone.first().payload.text)
    }

    @Test
    fun `independent pen configs retain separate color width and opacity`() {
        val penA = PenConfig(PenType.BALLPOINT, colorArgb = 0xFF000000, strokeWidthPx = 2.0f, opacity = 1.0f)
        val penB = PenConfig(PenType.FOUNTAIN, colorArgb = 0xFF1E3A8A, strokeWidthPx = 3.5f, opacity = 1.0f)
        val hl = PenConfig(PenType.HIGHLIGHTER, colorArgb = 0xFFFACC15, strokeWidthPx = 8.0f, opacity = 0.35f)

        val state = PenPreferencesState(
            penConfigs = mapOf(
                PenType.BALLPOINT to penA,
                PenType.FOUNTAIN to penB,
                PenType.HIGHLIGHTER to hl
            )
        )

        assertEquals(0xFF000000, state.penConfigs[PenType.BALLPOINT]?.colorArgb)
        assertEquals(2.0f, state.penConfigs[PenType.BALLPOINT]?.strokeWidthPx ?: 0f, 0.01f)
        assertEquals(0xFF1E3A8A, state.penConfigs[PenType.FOUNTAIN]?.colorArgb)
        assertEquals(3.5f, state.penConfigs[PenType.FOUNTAIN]?.strokeWidthPx ?: 0f, 0.01f)
        assertEquals(0.35f, state.penConfigs[PenType.HIGHLIGHTER]?.opacity ?: 0f, 0.01f)
    }

    @Test
    fun `seeded medical pdf is searchable across pages`() = runTest {
        val tempPdf: File = createTempFile(prefix = "clinnote_test", suffix = ".pdf").toFile()
        try {
            val spec = MedicalPdfSeeder.starterSpecs().first()
            MedicalPdfSeeder.writeSpecPdf(spec, tempPdf)
            assertTrue(tempPdf.length() > 500L)

            val hits = PdfTextExtractor.searchPdf(tempPdf.absolutePath, "Sgarbossa")
            assertTrue(hits.isNotEmpty())
            assertEquals(1, hits.first().pageIndex)
        } finally {
            tempPdf.delete()
        }
    }
}
