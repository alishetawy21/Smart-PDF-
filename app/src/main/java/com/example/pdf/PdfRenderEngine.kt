package com.example.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.example.domain.model.AnnotationKind
import com.example.domain.model.PageAnnotation
import com.example.domain.model.PenType
import com.example.domain.model.ShapeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class PdfPageMeta(
    val pageIndex: Int,
    val widthPts: Int,
    val heightPts: Int
) {
    val aspectRatio: Float get() = if (heightPts > 0) widthPts.toFloat() / heightPts.toFloat() else 0.707f
}

class PdfRenderEngine(private val context: Context) {

    private val renderMutex = Mutex()

    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
    private val cacheSizeKb = max(16 * 1024, maxMemoryKb / 6)

    private val bitmapCache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    suspend fun readDocumentMetadata(filePath: String): List<PdfPageMeta> = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext emptyList()
        renderMutex.withLock {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val count = renderer.pageCount
                        (0 until count).map { idx ->
                            renderer.openPage(idx).use { page ->
                                PdfPageMeta(idx, page.width, page.height)
                            }
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }

    suspend fun renderPage(
        filePath: String,
        pageIndex: Int,
        targetWidthPx: Int,
        darkPaperMode: Boolean = false
    ): Bitmap? = withContext(Dispatchers.IO) {
        val clampedWidth = targetWidthPx.coerceIn(120, 2400)
        // Quantize width to buckets of 120px to avoid thrashing cache during pinch-zoom
        val bucketWidth = ((clampedWidth + 119) / 120) * 120
        val cacheKey = "$filePath#$pageIndex#$bucketWidth"
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        val file = File(filePath)
        if (!file.exists()) return@withContext null

        renderMutex.withLock {
            bitmapCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return@withLock cached
            }
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (pageIndex !in 0 until renderer.pageCount) return@runCatching null
                        renderer.openPage(pageIndex).use { page ->
                            val aspect = if (page.width > 0) page.height.toFloat() / page.width.toFloat() else 1.414f
                            val outHeight = max(1, (bucketWidth * aspect).toInt())
                            val bitmap = Bitmap.createBitmap(bucketWidth, outHeight, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmapCache.put(cacheKey, bitmap)
                            bitmap
                        }
                    }
                }
            }.getOrNull()
        }
    }

    suspend fun renderThumbnailToFile(filePath: String, outFile: File, widthPx: Int = 260): Boolean =
        withContext(Dispatchers.IO) {
            val bmp = renderPage(filePath, 0, widthPx) ?: return@withContext false
            runCatching {
                outFile.parentFile?.mkdirs()
                outFile.outputStream().use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
                }
                true
            }.getOrDefault(false)
        }

    fun clearCacheForDocument(filePath: String) {
        val snapshot = bitmapCache.snapshot()
        snapshot.keys.filter { it.startsWith("$filePath#") }.forEach { bitmapCache.remove(it) }
    }

    suspend fun exportAnnotatedPdf(
        sourceFilePath: String,
        annotationsByPage: Map<Int, List<PageAnnotation>>,
        outputStream: OutputStream
    ): Boolean = withContext(Dispatchers.IO) {
        val file = File(sourceFilePath)
        if (!file.exists()) return@withContext false

        renderMutex.withLock {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val outPdf = PdfDocument()
                        val pageCount = renderer.pageCount
                        for (i in 0 until pageCount) {
                            renderer.openPage(i).use { srcPage ->
                                val width = max(1, srcPage.width)
                                val height = max(1, srcPage.height)
                                val pageInfo = PdfDocument.PageInfo.Builder(width, height, i + 1).create()
                                val outPage = outPdf.startPage(pageInfo)

                                val scale = 2f
                                val renderBmp = Bitmap.createBitmap(
                                    (width * scale).toInt(),
                                    (height * scale).toInt(),
                                    Bitmap.Config.ARGB_8888
                                )
                                renderBmp.eraseColor(Color.WHITE)
                                srcPage.render(renderBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                outPage.canvas.drawBitmap(
                                    renderBmp,
                                    null,
                                    RectF(0f, 0f, width.toFloat(), height.toFloat()),
                                    null
                                )
                                renderBmp.recycle()

                                val pageAnnotations = annotationsByPage[i].orEmpty().sortedBy { it.zOrder }
                                drawAnnotationsOnPdfCanvas(
                                    canvas = outPage.canvas,
                                    pageWidth = width.toFloat(),
                                    pageHeight = height.toFloat(),
                                    annotations = pageAnnotations
                                )
                                outPdf.finishPage(outPage)
                            }
                        }
                        outPdf.writeTo(outputStream)
                        outPdf.close()
                        true
                    }
                }
            }.getOrDefault(false)
        }
    }

    private fun drawAnnotationsOnPdfCanvas(
        canvas: Canvas,
        pageWidth: Float,
        pageHeight: Float,
        annotations: List<PageAnnotation>
    ) {
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        annotations.forEach { ann ->
            val p = ann.payload
            val baseColor = p.colorArgb.toInt()
            val alphaInt = (p.opacity.coerceIn(0.05f, 1f) * 255).toInt()
            val scaleFactor = pageWidth / 400f

            when (ann.kind) {
                AnnotationKind.STROKE -> {
                    val pts = p.points
                    if (pts.isEmpty()) return@forEach
                    strokePaint.color = baseColor
                    strokePaint.alpha = alphaInt
                    strokePaint.strokeWidth = max(1f, p.strokeWidthPx * scaleFactor)
                    strokePaint.strokeCap = if (p.penType == PenType.HIGHLIGHTER) Paint.Cap.SQUARE else Paint.Cap.ROUND
                    val path = Path()
                    val first = pts.first()
                    path.moveTo(first.x * pageWidth, first.y * pageHeight)
                    if (pts.size == 1) {
                        fillPaint.color = baseColor
                        fillPaint.alpha = alphaInt
                        canvas.drawCircle(first.x * pageWidth, first.y * pageHeight, strokePaint.strokeWidth / 2f, fillPaint)
                    } else {
                        for (idx in 1 until pts.size) {
                            val prev = pts[idx - 1]
                            val curr = pts[idx]
                            val midX = ((prev.x + curr.x) * 0.5f) * pageWidth
                            val midY = ((prev.y + curr.y) * 0.5f) * pageHeight
                            path.quadTo(prev.x * pageWidth, prev.y * pageHeight, midX, midY)
                        }
                        val last = pts.last()
                        path.lineTo(last.x * pageWidth, last.y * pageHeight)
                        canvas.drawPath(path, strokePaint)
                    }
                }
                AnnotationKind.SHAPE -> {
                    val sx = p.startX * pageWidth
                    val sy = p.startY * pageHeight
                    val ex = p.endX * pageWidth
                    val ey = p.endY * pageHeight
                    val left = min(sx, ex)
                    val top = min(sy, ey)
                    val right = max(sx, ex)
                    val bottom = max(sy, ey)
                    strokePaint.color = baseColor
                    strokePaint.alpha = alphaInt
                    strokePaint.strokeWidth = max(1f, p.strokeWidthPx * scaleFactor)
                    strokePaint.strokeCap = Paint.Cap.ROUND
                    fillPaint.color = baseColor
                    fillPaint.alpha = (alphaInt * 0.2f).toInt()

                    when (p.shapeType ?: ShapeType.RECTANGLE) {
                        ShapeType.RECTANGLE -> {
                            if (p.filled) canvas.drawRect(left, top, right, bottom, fillPaint)
                            canvas.drawRect(left, top, right, bottom, strokePaint)
                        }
                        ShapeType.ELLIPSE -> {
                            val rect = RectF(left, top, right, bottom)
                            if (p.filled) canvas.drawOval(rect, fillPaint)
                            canvas.drawOval(rect, strokePaint)
                        }
                        ShapeType.LINE -> canvas.drawLine(sx, sy, ex, ey, strokePaint)
                        ShapeType.ARROW -> {
                            canvas.drawLine(sx, sy, ex, ey, strokePaint)
                            val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                            val headLen = 14f * scaleFactor
                            val a1 = angle - Math.PI / 6.0
                            val a2 = angle + Math.PI / 6.0
                            canvas.drawLine(
                                ex, ey,
                                (ex - headLen * cos(a1)).toFloat(),
                                (ey - headLen * sin(a1)).toFloat(),
                                strokePaint
                            )
                            canvas.drawLine(
                                ex, ey,
                                (ex - headLen * cos(a2)).toFloat(),
                                (ey - headLen * sin(a2)).toFloat(),
                                strokePaint
                            )
                        }
                    }
                }
                AnnotationKind.TEXT -> {
                    val tx = p.startX * pageWidth
                    val ty = p.startY * pageHeight
                    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = baseColor
                        textSize = p.fontSizeSp * scaleFactor
                    }
                    val lines = p.text.lines().ifEmpty { listOf("") }
                    val lineHeight = textPaint.fontSpacing
                    val maxLineW = lines.maxOf { textPaint.measureText(it) }
                    val pad = 6f * scaleFactor
                    if (p.hasCardBackground) {
                        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.argb(235, 254, 249, 195)
                        }
                        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.STROKE
                            color = Color.argb(200, 217, 119, 6)
                            strokeWidth = 1f * scaleFactor
                        }
                        val box = RectF(tx, ty, tx + maxLineW + pad * 2, ty + lines.size * lineHeight + pad * 2)
                        canvas.drawRoundRect(box, 6f * scaleFactor, 6f * scaleFactor, bgPaint)
                        canvas.drawRoundRect(box, 6f * scaleFactor, 6f * scaleFactor, borderPaint)
                    }
                    lines.forEachIndexed { idx, line ->
                        canvas.drawText(line, tx + pad, ty + pad + (idx + 0.85f) * lineHeight, textPaint)
                    }
                }
                AnnotationKind.IMAGE -> {
                    val imgFile = File(p.imagePath)
                    if (imgFile.exists()) {
                        val bmp = BitmapFactory.decodeFile(imgFile.absolutePath)
                        if (bmp != null) {
                            val left = p.startX * pageWidth
                            val top = p.startY * pageHeight
                            val right = left + p.widthNorm * pageWidth
                            val bottom = top + p.heightNorm * pageHeight
                            canvas.drawBitmap(bmp, null, RectF(left, top, right, bottom), null)
                            bmp.recycle()
                        }
                    }
                }
            }
        }
    }
}
