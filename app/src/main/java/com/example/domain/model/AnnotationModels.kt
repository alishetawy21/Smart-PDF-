package com.example.domain.model

import com.squareup.moshi.JsonClass
import java.util.UUID

enum class PenType(val displayName: String, val defaultWidth: Float, val defaultColor: Long, val defaultOpacity: Float) {
    BALLPOINT("Ballpoint", 2.0f, 0xFF0F172A, 1.0f),
    FOUNTAIN("Fountain", 3.5f, 0xFF1E3A8A, 1.0f),
    PENCIL("Pencil", 2.5f, 0xFF475569, 0.85f),
    HIGHLIGHTER("Highlighter", 12.0f, 0xFFFACC15, 0.35f),
    BRUSH("Brush", 5.0f, 0xFFDC2626, 1.0f);

    companion object {
        fun drawingPens(): List<PenType> = listOf(BALLPOINT, FOUNTAIN, PENCIL, BRUSH)
    }
}

enum class EraserMode(val displayName: String) {
    STROKE("Stroke Eraser"),
    PIXEL("Pixel Eraser")
}

enum class ShapeType(val displayName: String) {
    RECTANGLE("Rectangle"),
    ELLIPSE("Circle / Ellipse"),
    LINE("Line"),
    ARROW("Arrow")
}

enum class ActiveTool {
    PEN,
    HIGHLIGHTER,
    ERASER,
    LASSO,
    TEXT,
    SHAPES,
    IMAGE,
    HAND
}

enum class ReadingMode {
    CONTINUOUS,
    SINGLE_PAGE
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class SortOrder(val label: String) {
    RECENTLY_OPENED("Recently Opened"),
    NAME_ASC("Name (A–Z)"),
    DATE_ADDED("Date Added")
}

enum class NotebookTemplate(val displayName: String) {
    BLANK("Blank Clinical Sheet"),
    RULED("Ruled Study Notes"),
    GRID("Grid / ECG Graph"),
    CORNELL("Cornell Medical Notes")
}

@JsonClass(generateAdapter = true)
data class PenConfig(
    val penType: PenType,
    val colorArgb: Long = penType.defaultColor,
    val strokeWidthPx: Float = penType.defaultWidth,
    val opacity: Float = penType.defaultOpacity
)

@JsonClass(generateAdapter = true)
data class EraserConfig(
    val mode: EraserMode = EraserMode.STROKE,
    val sizePx: Float = 24f
)

@JsonClass(generateAdapter = true)
data class ShapeConfig(
    val shapeType: ShapeType = ShapeType.RECTANGLE,
    val colorArgb: Long = 0xFF0C5A78,
    val strokeWidthPx: Float = 2.5f,
    val opacity: Float = 1.0f,
    val filled: Boolean = false
)

@JsonClass(generateAdapter = true)
data class TextConfig(
    val colorArgb: Long = 0xFF0F172A,
    val fontSizeSp: Float = 14f,
    val hasCardBackground: Boolean = true
)

@JsonClass(generateAdapter = true)
data class PenPreferencesState(
    val activeTool: ActiveTool = ActiveTool.HAND,
    val selectedDrawingPen: PenType = PenType.BALLPOINT,
    val penConfigs: Map<PenType, PenConfig> = defaultPenConfigs(),
    val eraserConfig: EraserConfig = EraserConfig(),
    val shapeConfig: ShapeConfig = ShapeConfig(),
    val textConfig: TextConfig = TextConfig(),
    val recentColors: List<Long> = listOf(0xFF0F172A, 0xFF1E3A8A, 0xFFDC2626, 0xFFFACC15, 0xFF0D9488),
    val stylusOnlyMode: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultReadingMode: ReadingMode = ReadingMode.CONTINUOUS,
    val restoreLastDocument: Boolean = true,
    val lastOpenedDocumentId: String? = null
) {
    val activePenConfig: PenConfig
        get() = if (activeTool == ActiveTool.HIGHLIGHTER) {
            penConfigs[PenType.HIGHLIGHTER] ?: PenConfig(PenType.HIGHLIGHTER)
        } else {
            penConfigs[selectedDrawingPen] ?: PenConfig(selectedDrawingPen)
        }

    companion object {
        fun defaultPenConfigs(): Map<PenType, PenConfig> = PenType.entries.associateWith { PenConfig(it) }
    }
}

@JsonClass(generateAdapter = true)
data class StrokePoint(
    val x: Float, // Normalized [0..1] relative to page width
    val y: Float, // Normalized [0..1] relative to page height
    val pressure: Float = 0.5f,
    val timestampMs: Long = 0L
)

enum class AnnotationKind {
    STROKE,
    SHAPE,
    TEXT,
    IMAGE
}

@JsonClass(generateAdapter = true)
data class AnnotationPayload(
    // Stroke fields
    val penType: PenType? = null,
    val points: List<StrokePoint> = emptyList(),
    // Shared style fields
    val colorArgb: Long = 0xFF0F172A,
    val strokeWidthPx: Float = 2.0f,
    val opacity: Float = 1.0f,
    // Shape fields (normalized [0..1])
    val shapeType: ShapeType? = null,
    val startX: Float = 0f,
    val startY: Float = 0f,
    val endX: Float = 0f,
    val endY: Float = 0f,
    val filled: Boolean = false,
    // Text fields (normalized [0..1])
    val text: String = "",
    val fontSizeSp: Float = 14f,
    val hasCardBackground: Boolean = true,
    // Image fields (normalized [0..1])
    val imagePath: String = "",
    val widthNorm: Float = 0.35f,
    val heightNorm: Float = 0.25f
)

data class PageAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val documentId: String,
    val pageIndex: Int,
    val kind: AnnotationKind,
    val zOrder: Long,
    val payload: AnnotationPayload,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class PdfSearchHit(
    val pageIndex: Int,
    val snippet: String,
    val source: SearchHitSource
)

enum class SearchHitSource {
    PDF_TEXT,
    ANNOTATION_NOTE,
    BOOKMARK
}
