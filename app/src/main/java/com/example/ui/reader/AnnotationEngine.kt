package com.example.ui.reader

import com.example.domain.model.AnnotationKind
import com.example.domain.model.PageAnnotation
import com.example.domain.model.ShapeType
import com.example.domain.model.StrokePoint
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin geometry engine for stroke hit-testing, pixel eraser segment splitting,
 * lasso selection, transforms, and undo/redo history.
 */
object AnnotationEngine {

    fun distancePointToSegment(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float
    ): Float {
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 1e-10f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = ax + t * dx
        val projY = ay + t * dy
        return hypot(px - projX, py - projY)
    }

    fun hitTestAnnotation(
        annotation: PageAnnotation,
        normX: Float,
        normY: Float,
        radiusNorm: Float
    ): Boolean {
        val p = annotation.payload
        return when (annotation.kind) {
            AnnotationKind.STROKE -> {
                val pts = p.points
                if (pts.isEmpty()) return false
                if (pts.size == 1) {
                    return hypot(normX - pts[0].x, normY - pts[0].y) <= radiusNorm
                }
                for (i in 0 until pts.size - 1) {
                    val dist = distancePointToSegment(
                        normX, normY,
                        pts[i].x, pts[i].y,
                        pts[i + 1].x, pts[i + 1].y
                    )
                    if (dist <= radiusNorm) return true
                }
                false
            }
            AnnotationKind.SHAPE -> {
                val left = min(p.startX, p.endX)
                val right = max(p.startX, p.endX)
                val top = min(p.startY, p.endY)
                val bottom = max(p.startY, p.endY)
                when (p.shapeType ?: ShapeType.RECTANGLE) {
                    ShapeType.LINE, ShapeType.ARROW -> {
                        distancePointToSegment(normX, normY, p.startX, p.startY, p.endX, p.endY) <= radiusNorm
                    }
                    ShapeType.RECTANGLE, ShapeType.ELLIPSE -> {
                        if (p.filled) {
                            normX in (left - radiusNorm)..(right + radiusNorm) &&
                                normY in (top - radiusNorm)..(bottom + radiusNorm)
                        } else {
                            val nearLeft = abs(normX - left) <= radiusNorm && normY in (top - radiusNorm)..(bottom + radiusNorm)
                            val nearRight = abs(normX - right) <= radiusNorm && normY in (top - radiusNorm)..(bottom + radiusNorm)
                            val nearTop = abs(normY - top) <= radiusNorm && normX in (left - radiusNorm)..(right + radiusNorm)
                            val nearBottom = abs(normY - bottom) <= radiusNorm && normX in (left - radiusNorm)..(right + radiusNorm)
                            nearLeft || nearRight || nearTop || nearBottom
                        }
                    }
                }
            }
            AnnotationKind.TEXT -> {
                normX in (p.startX - 0.02f)..(p.startX + 0.24f) &&
                    normY in (p.startY - 0.02f)..(p.startY + 0.08f)
            }
            AnnotationKind.IMAGE -> {
                normX in p.startX..(p.startX + p.widthNorm) &&
                    normY in p.startY..(p.startY + p.heightNorm)
            }
        }
    }

    /**
     * Splits a stroke by removing any vertices/segments touched by the pixel eraser circle.
     * Returns null if untouched, empty list if completely erased, or 1+ sub-strokes if split.
     */
    fun splitStrokeByPixelEraser(
        annotation: PageAnnotation,
        eraserX: Float,
        eraserY: Float,
        radiusNorm: Float
    ): List<PageAnnotation>? {
        if (annotation.kind != AnnotationKind.STROKE) return null
        val pts = annotation.payload.points
        if (pts.isEmpty()) return emptyList()

        // Quick check whether the eraser touches any segment
        var touched = false
        val survivingSegments = mutableListOf<MutableList<StrokePoint>>()
        var currentSegment = mutableListOf<StrokePoint>()

        if (pts.size == 1) {
            val dist = hypot(eraserX - pts[0].x, eraserY - pts[0].y)
            return if (dist <= radiusNorm) emptyList() else null
        }

        // Subdivide long segments slightly so pixel eraser feels continuous and accurate
        val densePoints = subdividePoints(pts, maxStepNorm = max(0.004f, radiusNorm * 0.45f))

        for (pt in densePoints) {
            val inside = hypot(eraserX - pt.x, eraserY - pt.y) <= radiusNorm
            if (inside) {
                touched = true
                if (currentSegment.size >= 2) {
                    survivingSegments.add(currentSegment)
                }
                currentSegment = mutableListOf()
            } else {
                currentSegment.add(pt)
            }
        }
        if (currentSegment.size >= 2) {
            survivingSegments.add(currentSegment)
        }

        if (!touched) return null
        if (survivingSegments.isEmpty()) return emptyList()

        val now = System.currentTimeMillis()
        return survivingSegments.mapIndexed { idx, seg ->
            annotation.copy(
                id = if (idx == 0) annotation.id else UUID.randomUUID().toString(),
                zOrder = annotation.zOrder + idx,
                payload = annotation.payload.copy(points = seg),
                updatedAt = now
            )
        }
    }

    private fun subdividePoints(pts: List<StrokePoint>, maxStepNorm: Float): List<StrokePoint> {
        val out = ArrayList<StrokePoint>(pts.size * 2)
        out.add(pts.first())
        for (i in 1 until pts.size) {
            val a = pts[i - 1]
            val b = pts[i]
            val dist = hypot(b.x - a.x, b.y - a.y)
            if (dist > maxStepNorm) {
                val steps = (dist / maxStepNorm).toInt().coerceAtMost(24)
                for (s in 1 until steps) {
                    val t = s.toFloat() / steps.toFloat()
                    out.add(
                        StrokePoint(
                            x = a.x + (b.x - a.x) * t,
                            y = a.y + (b.y - a.y) * t,
                            pressure = a.pressure + (b.pressure - a.pressure) * t,
                            timestampMs = a.timestampMs
                        )
                    )
                }
            }
            out.add(b)
        }
        return out
    }

    fun isPointInPolygon(x: Float, y: Float, polygon: List<StrokePoint>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.size - 1
        for (i in polygon.indices) {
            val xi = polygon[i].x
            val yi = polygon[i].y
            val xj = polygon[j].x
            val yj = polygon[j].y
            val intersect = ((yi > y) != (yj > y)) &&
                (x < (xj - xi) * (y - yi) / ((yj - yi).let { if (abs(it) < 1e-7f) 1e-7f else it }) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    fun findAnnotationsInsideLasso(
        annotations: List<PageAnnotation>,
        lassoPolygon: List<StrokePoint>
    ): Set<String> {
        if (lassoPolygon.size < 3) return emptySet()
        return annotations.mapNotNull { ann ->
            val p = ann.payload
            val hit = when (ann.kind) {
                AnnotationKind.STROKE -> p.points.any { pt -> isPointInPolygon(pt.x, pt.y, lassoPolygon) }
                AnnotationKind.SHAPE -> {
                    val cx = (p.startX + p.endX) * 0.5f
                    val cy = (p.startY + p.endY) * 0.5f
                    isPointInPolygon(cx, cy, lassoPolygon) ||
                        isPointInPolygon(p.startX, p.startY, lassoPolygon) ||
                        isPointInPolygon(p.endX, p.endY, lassoPolygon)
                }
                AnnotationKind.TEXT -> isPointInPolygon(p.startX + 0.04f, p.startY + 0.02f, lassoPolygon)
                AnnotationKind.IMAGE -> {
                    val cx = p.startX + p.widthNorm * 0.5f
                    val cy = p.startY + p.heightNorm * 0.5f
                    isPointInPolygon(cx, cy, lassoPolygon)
                }
            }
            if (hit) ann.id else null
        }.toSet()
    }

    fun translateAnnotation(ann: PageAnnotation, dxNorm: Float, dyNorm: Float): PageAnnotation {
        val p = ann.payload
        val newPayload = when (ann.kind) {
            AnnotationKind.STROKE -> p.copy(
                points = p.points.map {
                    it.copy(
                        x = (it.x + dxNorm).coerceIn(0f, 1f),
                        y = (it.y + dyNorm).coerceIn(0f, 1f)
                    )
                }
            )
            AnnotationKind.SHAPE -> p.copy(
                startX = (p.startX + dxNorm).coerceIn(0f, 1f),
                startY = (p.startY + dyNorm).coerceIn(0f, 1f),
                endX = (p.endX + dxNorm).coerceIn(0f, 1f),
                endY = (p.endY + dyNorm).coerceIn(0f, 1f)
            )
            AnnotationKind.TEXT, AnnotationKind.IMAGE -> p.copy(
                startX = (p.startX + dxNorm).coerceIn(0f, 0.95f),
                startY = (p.startY + dyNorm).coerceIn(0f, 0.95f)
            )
        }
        return ann.copy(payload = newPayload, updatedAt = System.currentTimeMillis())
    }

    fun recolorAnnotation(ann: PageAnnotation, colorArgb: Long): PageAnnotation {
        return ann.copy(
            payload = ann.payload.copy(colorArgb = colorArgb),
            updatedAt = System.currentTimeMillis()
        )
    }

    fun computeSelectionBounds(annotations: List<PageAnnotation>): BoundingBoxNorm? {
        if (annotations.isEmpty()) return null
        var minX = 1f
        var minY = 1f
        var maxX = 0f
        var maxY = 0f
        annotations.forEach { ann ->
            val p = ann.payload
            when (ann.kind) {
                AnnotationKind.STROKE -> p.points.forEach { pt ->
                    minX = min(minX, pt.x)
                    minY = min(minY, pt.y)
                    maxX = max(maxX, pt.x)
                    maxY = max(maxY, pt.y)
                }
                AnnotationKind.SHAPE -> {
                    minX = min(minX, min(p.startX, p.endX))
                    minY = min(minY, min(p.startY, p.endY))
                    maxX = max(maxX, max(p.startX, p.endX))
                    maxY = max(maxY, max(p.startY, p.endY))
                }
                AnnotationKind.TEXT -> {
                    minX = min(minX, p.startX)
                    minY = min(minY, p.startY)
                    maxX = max(maxX, (p.startX + 0.22f).coerceAtMost(1f))
                    maxY = max(maxY, (p.startY + 0.07f).coerceAtMost(1f))
                }
                AnnotationKind.IMAGE -> {
                    minX = min(minX, p.startX)
                    minY = min(minY, p.startY)
                    maxX = max(maxX, (p.startX + p.widthNorm).coerceAtMost(1f))
                    maxY = max(maxY, (p.startY + p.heightNorm).coerceAtMost(1f))
                }
            }
        }
        return if (maxX >= minX && maxY >= minY) BoundingBoxNorm(minX, minY, maxX, maxY) else null
    }
}

data class BoundingBoxNorm(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/**
 * Snapshot-based Undo/Redo stack capped at 60 states so memory remains bounded
 * while supporting strokes, pixel eraser splits, lasso moves, shapes, text, and images.
 */
class AnnotationHistoryManager(private val maxSteps: Int = 60) {
    private val undoStack = ArrayDeque<List<PageAnnotation>>()
    private val redoStack = ArrayDeque<List<PageAnnotation>>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun pushUndoSnapshot(previousState: List<PageAnnotation>) {
        if (undoStack.size >= maxSteps) {
            undoStack.removeFirst()
        }
        undoStack.addLast(previousState)
        redoStack.clear()
    }

    fun undo(currentState: List<PageAnnotation>): List<PageAnnotation>? {
        if (undoStack.isEmpty()) return null
        val prev = undoStack.removeLast()
        redoStack.addLast(currentState)
        return prev
    }

    fun redo(currentState: List<PageAnnotation>): List<PageAnnotation>? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        undoStack.addLast(currentState)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
