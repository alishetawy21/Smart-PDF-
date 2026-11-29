package com.example.ui.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ActiveTool
import com.example.domain.model.AnnotationKind
import com.example.domain.model.PageAnnotation
import com.example.domain.model.PenPreferencesState
import com.example.domain.model.PenType
import com.example.domain.model.ReadingMode
import com.example.domain.model.ShapeType
import com.example.domain.model.StrokePoint
import com.example.pdf.PdfPageMeta
import com.example.pdf.PdfRenderEngine
import com.example.ui.theme.MedicalPaletteColors
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private data class PageLayoutRect(
    val pageIndex: Int,
    val topUnscaled: Float,
    val widthUnscaled: Float,
    val heightUnscaled: Float
)

@Composable
fun PdfCanvasViewport(
    filePath: String,
    pageMetas: List<PdfPageMeta>,
    annotations: List<PageAnnotation>,
    preferences: PenPreferencesState,
    readingMode: ReadingMode,
    darkPaperMode: Boolean,
    currentPage: Int,
    initialScrollOffsetY: Float,
    initialZoomScale: Float,
    selectedAnnotationIds: Set<String>,
    selectedPageIndex: Int?,
    renderEngine: PdfRenderEngine,
    jumpToPageEvent: Pair<Int, Int>?, // (pageIndex, nonce)
    onViewportChanged: (currentPage: Int, scrollY: Float, zoom: Float) -> Unit,
    onStylusDetected: () -> Unit,
    onCommitStroke: (pageIndex: Int, points: List<StrokePoint>) -> Unit,
    onCommitShape: (pageIndex: Int, sx: Float, sy: Float, ex: Float, ey: Float) -> Unit,
    onRequestTextDialog: (pageIndex: Int, normX: Float, normY: Float, existing: PageAnnotation?) -> Unit,
    onStartEraser: () -> Unit,
    onEraseAt: (pageIndex: Int, normX: Float, normY: Float, pageWidthPx: Float) -> Unit,
    onFinishEraser: () -> Unit,
    onSelectByLasso: (pageIndex: Int, polygon: List<StrokePoint>) -> Unit,
    onMoveSelection: (dxNorm: Float, dyNorm: Float, recordUndo: Boolean) -> Unit,
    onFinishMoveSelection: () -> Unit,
    onRecolorSelection: (Long) -> Unit,
    onDeleteSelection: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val darkPaperFilter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 245f,
                    0f, -1f, 0f, 0f, 248f,
                    0f, 0f, -1f, 0f, 252f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val viewportW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val viewportH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val horizontalMarginPx = with(density) { 16.dp.toPx() }
        val pageGapPx = with(density) { 16.dp.toPx() }
        val basePageWidth = (viewportW - horizontalMarginPx * 2f).coerceAtLeast(200f)

        val effectiveMetas = remember(pageMetas) {
            if (pageMetas.isNotEmpty()) pageMetas else listOf(PdfPageMeta(0, 595, 842))
        }

        // Compute page layout geometry cleanly for either Continuous or Single-Page mode
        val pageLayouts = remember(effectiveMetas, readingMode, currentPage, basePageWidth, pageGapPx) {
            if (readingMode == ReadingMode.SINGLE_PAGE) {
                val safeIdx = currentPage.coerceIn(0, effectiveMetas.lastIndex)
                val meta = effectiveMetas[safeIdx]
                val pageH = basePageWidth / meta.aspectRatio.coerceAtLeast(0.3f)
                listOf(PageLayoutRect(safeIdx, pageGapPx, basePageWidth, pageH))
            } else {
                var y = pageGapPx
                effectiveMetas.map { meta ->
                    val pageH = basePageWidth / meta.aspectRatio.coerceAtLeast(0.3f)
                    val rect = PageLayoutRect(meta.pageIndex, y, basePageWidth, pageH)
                    y += pageH + pageGapPx
                    rect
                }
            }
        }

        val totalUnscaledHeight = remember(pageLayouts, pageGapPx) {
            (pageLayouts.lastOrNull()?.let { it.topUnscaled + it.heightUnscaled + pageGapPx } ?: viewportH)
        }

        var zoomScale by remember { mutableFloatStateOf(initialZoomScale.coerceIn(0.85f, 4.0f)) }
        var panX by remember { mutableFloatStateOf(0f) }
        val scrollYAnim = remember { Animatable(initialScrollOffsetY.coerceAtLeast(0f)) }

        fun maxPanX(zoom: Float): Float {
            val contentW = viewportW * zoom
            return max(0f, (contentW - viewportW) * 0.5f + horizontalMarginPx)
        }

        fun maxScrollY(zoom: Float): Float {
            val scaledH = totalUnscaledHeight * zoom
            return max(0f, scaledH - viewportH)
        }

        // Sync initial jump or page jump requests
        LaunchedEffect(jumpToPageEvent) {
            val targetPage = jumpToPageEvent?.first ?: return@LaunchedEffect
            if (readingMode == ReadingMode.CONTINUOUS) {
                val targetRect = pageLayouts.firstOrNull { it.pageIndex == targetPage }
                if (targetRect != null) {
                    val destY = ((targetRect.topUnscaled - pageGapPx * 0.5f) * zoomScale)
                        .coerceIn(0f, maxScrollY(zoomScale))
                    scrollYAnim.animateTo(destY)
                    onViewportChanged(targetPage, scrollYAnim.value, zoomScale)
                }
            } else {
                scrollYAnim.snapTo(0f)
                panX = 0f
                onViewportChanged(targetPage, 0f, zoomScale)
            }
        }

        // Track current visible page from scrollY
        val visibleCenterPage = remember(scrollYAnim.value, zoomScale, pageLayouts, readingMode) {
            if (readingMode == ReadingMode.SINGLE_PAGE) {
                currentPage.coerceIn(0, effectiveMetas.lastIndex)
            } else {
                val centerContentY = (scrollYAnim.value + viewportH * 0.4f) / zoomScale
                pageLayouts.minByOrNull { rect ->
                    val mid = rect.topUnscaled + rect.heightUnscaled * 0.5f
                    abs(mid - centerContentY)
                }?.pageIndex ?: 0
            }
        }

        LaunchedEffect(visibleCenterPage) {
            if (readingMode == ReadingMode.CONTINUOUS && visibleCenterPage != currentPage) {
                onViewportChanged(visibleCenterPage, scrollYAnim.value, zoomScale)
            }
        }

        // Bitmap cache per page in Compose state
        val pageBitmaps = remember(filePath) { mutableStateMapOf<Int, Bitmap>() }
        val targetRenderWidth = remember(basePageWidth, zoomScale) {
            // Render crisp bitmaps scaled cleanly to zoom
            (basePageWidth * zoomScale.coerceAtMost(2.5f)).roundToInt().coerceIn(360, 2200)
        }

        // Determine visible pages + 1 prefetch page
        val visiblePageIndices = remember(pageLayouts, scrollYAnim.value, zoomScale, viewportH) {
            val viewTopUnscaled = scrollYAnim.value / zoomScale
            val viewBottomUnscaled = (scrollYAnim.value + viewportH) / zoomScale
            val firstIdx = pageLayouts.indexOfFirst { it.topUnscaled + it.heightUnscaled >= viewTopUnscaled }
                .let { if (it < 0) 0 else it }
            val lastIdx = pageLayouts.indexOfLast { it.topUnscaled <= viewBottomUnscaled }
                .let { if (it < 0) pageLayouts.lastIndex else it }
            val start = (firstIdx - 1).coerceAtLeast(0)
            val end = (lastIdx + 1).coerceAtMost(pageLayouts.lastIndex)
            (start..end).map { pageLayouts[it].pageIndex }
        }

        LaunchedEffect(filePath, visiblePageIndices, targetRenderWidth) {
            visiblePageIndices.forEach { pIdx ->
                launch {
                    val bmp = renderEngine.renderPage(filePath, pIdx, targetRenderWidth, darkPaperMode)
                    if (bmp != null) {
                        pageBitmaps[pIdx] = bmp
                    }
                }
            }
        }

        // Live in-progress annotation states
        val liveStrokePoints = remember { mutableStateListOf<StrokePoint>() }
        var liveStrokePageIndex by remember { mutableIntStateOf(-1) }
        var liveShapeStart by remember { mutableStateOf<Offset?>(null) }
        var liveShapeEnd by remember { mutableStateOf<Offset?>(null) }
        var liveShapePageIndex by remember { mutableIntStateOf(-1) }
        val liveLassoPoints = remember { mutableStateListOf<StrokePoint>() }
        var liveLassoPageIndex by remember { mutableIntStateOf(-1) }

        var lastTapTimeMs by remember { mutableStateOf(0L) }
        var lastTapPos by remember { mutableStateOf(Offset.Zero) }
        var showSelectionColorBar by remember { mutableStateOf(false) }

        fun screenToPageCoords(screenPos: Offset): Pair<Int, Offset>? {
            val contentX = (screenPos.x - viewportW * 0.5f - panX) / zoomScale + viewportW * 0.5f
            val contentY = (screenPos.y + scrollYAnim.value) / zoomScale
            val rect = pageLayouts.firstOrNull { r ->
                val left = horizontalMarginPx
                val right = left + r.widthUnscaled
                contentX in left..right && contentY in r.topUnscaled..(r.topUnscaled + r.heightUnscaled)
            } ?: return null
            val normX = ((contentX - horizontalMarginPx) / rect.widthUnscaled).coerceIn(0f, 1f)
            val normY = ((contentY - rect.topUnscaled) / rect.heightUnscaled).coerceIn(0f, 1f)
            return rect.pageIndex to Offset(normX, normY)
        }

        // Load annotation images lazily
        val annotationImageCache = remember { mutableStateMapOf<String, Bitmap>() }
        LaunchedEffect(annotations) {
            annotations.filter { it.kind == AnnotationKind.IMAGE }.forEach { ann ->
                val path = ann.payload.imagePath
                if (path.isNotEmpty() && !annotationImageCache.containsKey(path)) {
                    BitmapFactory.decodeFile(path)?.let { bmp ->
                        annotationImageCache[path] = bmp
                    }
                }
            }
        }

        // Unified Gesture Box (Strict finger vs stylus handling, zero scroll-ink conflicts)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(
                    preferences.activeTool,
                    preferences.stylusOnlyMode,
                    readingMode,
                    pageLayouts,
                    selectedAnnotationIds
                ) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val pointerType = firstDown.type
                        val isStylus = pointerType == PointerType.Stylus
                        val isHardwareEraser = pointerType == PointerType.Eraser
                        if (isStylus || isHardwareEraser) {
                            onStylusDetected()
                        }

                        // Decide interaction mode for this gesture:
                        // 1. Hardware Eraser -> Erase
                        // 2. Stylus -> Active drawing/erasing tool (even if finger is in scroll mode!)
                        // 3. Finger + (Hand tool OR StylusOnlyMode) -> Scroll / Pan / Pinch-Zoom only!
                        // 4. Finger + Annotation tool (when StylusOnlyMode is false) ->
                        //    1 finger draws/interacts, 2 fingers pan/pinch-zoom without stray dots!
                        val effectiveTool = when {
                            isHardwareEraser -> ActiveTool.ERASER
                            isStylus && preferences.activeTool == ActiveTool.HAND -> ActiveTool.PEN
                            !isStylus && (preferences.activeTool == ActiveTool.HAND || preferences.stylusOnlyMode) -> ActiveTool.HAND
                            else -> preferences.activeTool
                        }

                        if (effectiveTool == ActiveTool.HAND) {
                            // Navigation Gesture: 1-finger scroll/pan with inertia + 2-finger pinch zoom + double-tap zoom
                            scope.launch { scrollYAnim.stop() }
                            val velocityTracker = VelocityTracker()
                            velocityTracker.addPosition(firstDown.uptimeMillis, firstDown.position)
                            var totalMoved = 0f
                            var multiTouchUsed = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) break

                                if (pressedCount >= 2) {
                                    multiTouchUsed = true
                                    val zoomChange = event.calculateZoom()
                                    val panDelta = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = true)

                                    val oldZoom = zoomScale
                                    val newZoom = (oldZoom * zoomChange).coerceIn(0.85f, 4.0f)
                                    val zoomFactor = newZoom / oldZoom

                                    // Anchor zoom cleanly around pinch centroid
                                    val newPanX = ((panX - (centroid.x - viewportW * 0.5f)) * zoomFactor +
                                        (centroid.x - viewportW * 0.5f) + panDelta.x)
                                        .coerceIn(-maxPanX(newZoom), maxPanX(newZoom))
                                    val newScrollY = ((scrollYAnim.value + centroid.y) * zoomFactor -
                                        centroid.y - panDelta.y)
                                        .coerceIn(0f, maxScrollY(newZoom))

                                    zoomScale = newZoom
                                    panX = newPanX
                                    scope.launch { scrollYAnim.snapTo(newScrollY) }
                                    event.changes.forEach { it.consume() }
                                } else {
                                    val change = event.changes.first()
                                    val delta = change.position - change.previousPosition
                                    totalMoved += hypot(delta.x, delta.y)
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)

                                    val nextPanX = (panX + delta.x).coerceIn(-maxPanX(zoomScale), maxPanX(zoomScale))
                                    val nextScrollY = (scrollYAnim.value - delta.y).coerceIn(0f, maxScrollY(zoomScale))
                                    panX = nextPanX
                                    scope.launch { scrollYAnim.snapTo(nextScrollY) }
                                    change.consume()
                                }
                            }

                            if (!multiTouchUsed && totalMoved < 16f) {
                                // Check double-tap zoom
                                val now = System.currentTimeMillis()
                                if (now - lastTapTimeMs < 300L && hypot(firstDown.position.x - lastTapPos.x, firstDown.position.y - lastTapPos.y) < 80f) {
                                    val targetZoom = if (zoomScale > 1.35f) 1.0f else 2.1f
                                    val factor = targetZoom / zoomScale
                                    val cx = firstDown.position.x
                                    val cy = firstDown.position.y
                                    val nextPan = if (targetZoom <= 1.05f) 0f else ((panX - (cx - viewportW * 0.5f)) * factor + (cx - viewportW * 0.5f))
                                        .coerceIn(-maxPanX(targetZoom), maxPanX(targetZoom))
                                    val nextScroll = ((scrollYAnim.value + cy) * factor - cy).coerceIn(0f, maxScrollY(targetZoom))
                                    zoomScale = targetZoom
                                    panX = nextPan
                                    scope.launch {
                                        scrollYAnim.animateTo(nextScroll)
                                        onViewportChanged(visibleCenterPage, scrollYAnim.value, zoomScale)
                                    }
                                    lastTapTimeMs = 0L
                                } else {
                                    lastTapTimeMs = now
                                    lastTapPos = firstDown.position
                                }
                            } else if (!multiTouchUsed) {
                                val vel = velocityTracker.calculateVelocity()
                                scope.launch {
                                    scrollYAnim.animateDecay(
                                        initialVelocity = -vel.y,
                                        animationSpec = exponentialDecay(frictionMultiplier = 1.6f)
                                    ) {
                                        // Clamp inside bounds during decay
                                        val clamped = value.coerceIn(0f, maxScrollY(zoomScale))
                                        if (clamped != value) {
                                            scope.launch { scrollYAnim.snapTo(clamped) }
                                        }
                                    }
                                    onViewportChanged(visibleCenterPage, scrollYAnim.value, zoomScale)
                                }
                            } else {
                                onViewportChanged(visibleCenterPage, scrollYAnim.value, zoomScale)
                            }
                        } else {
                            // Annotation Gesture (with automatic 2-finger pan/zoom override without leaving stray marks!)
                            val startHit = screenToPageCoords(firstDown.position)
                            val initialPage = startHit?.first ?: -1
                            val initialNorm = startHit?.second ?: Offset.Zero
                            var canceledToMultiTouch = false
                            var movedSelectionStarted = false
                            var prevNormForMove = initialNorm

                            // Check if tapping inside existing selection to drag-move it
                            val draggingSelection = effectiveTool == ActiveTool.LASSO &&
                                selectedAnnotationIds.isNotEmpty() &&
                                selectedPageIndex == initialPage &&
                                AnnotationEngine.computeSelectionBounds(
                                    annotations.filter { it.id in selectedAnnotationIds }
                                )?.let { b ->
                                    initialNorm.x in (b.left - 0.04f)..(b.right + 0.04f) &&
                                        initialNorm.y in (b.top - 0.04f)..(b.bottom + 0.04f)
                                } == true

                            if (initialPage >= 0 && !draggingSelection) {
                                when (effectiveTool) {
                                    ActiveTool.PEN, ActiveTool.HIGHLIGHTER -> {
                                        liveStrokePageIndex = initialPage
                                        liveStrokePoints.clear()
                                        liveStrokePoints.add(
                                            StrokePoint(
                                                x = initialNorm.x,
                                                y = initialNorm.y,
                                                pressure = firstDown.pressure.coerceIn(0.1f, 1.0f),
                                                timestampMs = firstDown.uptimeMillis
                                            )
                                        )
                                    }
                                    ActiveTool.SHAPES -> {
                                        liveShapePageIndex = initialPage
                                        liveShapeStart = initialNorm
                                        liveShapeEnd = initialNorm
                                    }
                                    ActiveTool.ERASER -> {
                                        onStartEraser()
                                        val rect = pageLayouts.firstOrNull { it.pageIndex == initialPage }
                                        if (rect != null) {
                                            onEraseAt(initialPage, initialNorm.x, initialNorm.y, rect.widthUnscaled * zoomScale)
                                        }
                                    }
                                    ActiveTool.LASSO -> {
                                        onClearSelection()
                                        liveLassoPageIndex = initialPage
                                        liveLassoPoints.clear()
                                        liveLassoPoints.add(StrokePoint(initialNorm.x, initialNorm.y))
                                    }
                                    else -> Unit
                                }
                            }

                            var maxDragDist = 0f
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) break

                                if (pressedCount >= 2) {
                                    // Cancel any live ink immediately so 2-finger zoom/pan leaves ZERO accidental marks
                                    if (!canceledToMultiTouch) {
                                        canceledToMultiTouch = true
                                        liveStrokePoints.clear()
                                        liveStrokePageIndex = -1
                                        liveShapeStart = null
                                        liveShapeEnd = null
                                        liveShapePageIndex = -1
                                        liveLassoPoints.clear()
                                        liveLassoPageIndex = -1
                                    }
                                    val zoomChange = event.calculateZoom()
                                    val panDelta = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = true)
                                    val oldZoom = zoomScale
                                    val newZoom = (oldZoom * zoomChange).coerceIn(0.85f, 4.0f)
                                    val factor = newZoom / oldZoom
                                    panX = ((panX - (centroid.x - viewportW * 0.5f)) * factor +
                                        (centroid.x - viewportW * 0.5f) + panDelta.x)
                                        .coerceIn(-maxPanX(newZoom), maxPanX(newZoom))
                                    val nextScroll = ((scrollYAnim.value + centroid.y) * factor -
                                        centroid.y - panDelta.y).coerceIn(0f, maxScrollY(newZoom))
                                    zoomScale = newZoom
                                    scope.launch { scrollYAnim.snapTo(nextScroll) }
                                    event.changes.forEach { it.consume() }
                                } else if (!canceledToMultiTouch && initialPage >= 0) {
                                    val ch = event.changes.first()
                                    val delta = ch.position - ch.previousPosition
                                    maxDragDist += hypot(delta.x, delta.y)
                                    val hit = screenToPageCoords(ch.position)
                                    val norm = hit?.second ?: run {
                                        // Clamp relative to initialPage rect even if finger grazes margin
                                        val rect = pageLayouts.firstOrNull { it.pageIndex == initialPage }
                                        if (rect != null) {
                                            val cx = (ch.position.x - viewportW * 0.5f - panX) / zoomScale + viewportW * 0.5f
                                            val cy = (ch.position.y + scrollYAnim.value) / zoomScale
                                            Offset(
                                                ((cx - horizontalMarginPx) / rect.widthUnscaled).coerceIn(0f, 1f),
                                                ((cy - rect.topUnscaled) / rect.heightUnscaled).coerceIn(0f, 1f)
                                            )
                                        } else initialNorm
                                    }

                                    if (draggingSelection) {
                                        val dx = norm.x - prevNormForMove.x
                                        val dy = norm.y - prevNormForMove.y
                                        if (abs(dx) > 0.0005f || abs(dy) > 0.0005f) {
                                            onMoveSelection(dx, dy, !movedSelectionStarted)
                                            movedSelectionStarted = true
                                            prevNormForMove = norm
                                        }
                                    } else {
                                        when (effectiveTool) {
                                            ActiveTool.PEN, ActiveTool.HIGHLIGHTER -> {
                                                val last = liveStrokePoints.lastOrNull()
                                                if (last == null || hypot(norm.x - last.x, norm.y - last.y) > 0.0018f) {
                                                    liveStrokePoints.add(
                                                        StrokePoint(
                                                            x = norm.x,
                                                            y = norm.y,
                                                            pressure = ch.pressure.coerceIn(0.1f, 1.0f),
                                                            timestampMs = ch.uptimeMillis
                                                        )
                                                    )
                                                }
                                            }
                                            ActiveTool.SHAPES -> {
                                                liveShapeEnd = norm
                                            }
                                            ActiveTool.ERASER -> {
                                                val rect = pageLayouts.firstOrNull { it.pageIndex == initialPage }
                                                if (rect != null) {
                                                    onEraseAt(initialPage, norm.x, norm.y, rect.widthUnscaled * zoomScale)
                                                }
                                            }
                                            ActiveTool.LASSO -> {
                                                val last = liveLassoPoints.lastOrNull()
                                                if (last == null || hypot(norm.x - last.x, norm.y - last.y) > 0.005f) {
                                                    liveLassoPoints.add(StrokePoint(norm.x, norm.y))
                                                }
                                            }
                                            else -> Unit
                                        }
                                    }
                                    ch.consume()
                                }
                            }

                            if (canceledToMultiTouch) {
                                onViewportChanged(visibleCenterPage, scrollYAnim.value, zoomScale)
                            } else if (initialPage >= 0) {
                                if (draggingSelection) {
                                    if (movedSelectionStarted) onFinishMoveSelection()
                                } else {
                                    when (effectiveTool) {
                                        ActiveTool.PEN, ActiveTool.HIGHLIGHTER -> {
                                            val committed = liveStrokePoints.toList()
                                            liveStrokePoints.clear()
                                            liveStrokePageIndex = -1
                                            if (committed.isNotEmpty()) {
                                                onCommitStroke(initialPage, committed)
                                            }
                                        }
                                        ActiveTool.SHAPES -> {
                                            val s = liveShapeStart
                                            val e = liveShapeEnd
                                            liveShapeStart = null
                                            liveShapeEnd = null
                                            liveShapePageIndex = -1
                                            if (s != null && e != null && hypot(e.x - s.x, e.y - s.y) > 0.015f) {
                                                onCommitShape(initialPage, s.x, s.y, e.x, e.y)
                                            }
                                        }
                                        ActiveTool.ERASER -> {
                                            onFinishEraser()
                                        }
                                        ActiveTool.LASSO -> {
                                            val poly = liveLassoPoints.toList()
                                            liveLassoPoints.clear()
                                            liveLassoPageIndex = -1
                                            if (poly.size >= 3) {
                                                onSelectByLasso(initialPage, poly)
                                            }
                                        }
                                        ActiveTool.TEXT -> {
                                            if (maxDragDist < 28f) {
                                                // Check if tapping an existing text annotation to edit it
                                                val existingText = annotations.firstOrNull { ann ->
                                                    ann.pageIndex == initialPage &&
                                                        ann.kind == AnnotationKind.TEXT &&
                                                        AnnotationEngine.hitTestAnnotation(ann, initialNorm.x, initialNorm.y, 0.04f)
                                                }
                                                onRequestTextDialog(initialPage, initialNorm.x, initialNorm.y, existingText)
                                            }
                                        }
                                        else -> Unit
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            // Render visible PDF pages + vector annotation layers
            pageLayouts.forEach { rect ->
                val screenLeft = (horizontalMarginPx - viewportW * 0.5f) * zoomScale + viewportW * 0.5f + panX
                val screenTop = rect.topUnscaled * zoomScale - scrollYAnim.value
                val screenW = rect.widthUnscaled * zoomScale
                val screenH = rect.heightUnscaled * zoomScale

                if (screenTop + screenH < -200f || screenTop > viewportH + 200f) return@forEach

                val bmp = pageBitmaps[rect.pageIndex]
                val pageAnnotations = remember(annotations, rect.pageIndex) {
                    annotations.filter { it.pageIndex == rect.pageIndex }.sortedBy { it.zOrder }
                }

                Box(
                    modifier = Modifier
                        .offset { IntOffset(screenLeft.roundToInt(), screenTop.roundToInt()) }
                        .size(
                            width = with(density) { screenW.toDp() },
                            height = with(density) { screenH.toDp() }
                        )
                        .shadow(4.dp, RoundedCornerShape(4.dp))
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (darkPaperMode) Color(0xFF141B22) else Color.White)
                ) {
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "PDF Page ${rect.pageIndex + 1}",
                            contentScale = ContentScale.FillBounds,
                            colorFilter = if (darkPaperMode) darkPaperFilter else null,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Rendering page ${rect.pageIndex + 1}…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Inserted image annotations layer
                    pageAnnotations.filter { it.kind == AnnotationKind.IMAGE }.forEach { imgAnn ->
                        val p = imgAnn.payload
                        val imgBmp = annotationImageCache[p.imagePath]
                        if (imgBmp != null) {
                            Image(
                                bitmap = imgBmp.asImageBitmap(),
                                contentDescription = "Inserted study image",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (p.startX * screenW).roundToInt(),
                                            (p.startY * screenH).roundToInt()
                                        )
                                    }
                                    .size(
                                        width = with(density) { (p.widthNorm * screenW).toDp() },
                                        height = with(density) { (p.heightNorm * screenH).toDp() }
                                    )
                            )
                        }
                    }

                    // Vector Strokes, Highlighter, Shapes, Live Drawing, and Lasso Selection Overlay
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        pageAnnotations.forEach { ann ->
                            when (ann.kind) {
                                AnnotationKind.STROKE -> drawStrokeAnnotation(ann)
                                AnnotationKind.SHAPE -> drawShapeAnnotation(ann)
                                else -> Unit
                            }
                        }

                        // Live stroke preview
                        if (liveStrokePageIndex == rect.pageIndex && liveStrokePoints.isNotEmpty()) {
                            val activeCfg = preferences.activePenConfig
                            drawLiveStroke(
                                points = liveStrokePoints,
                                penType = activeCfg.penType,
                                color = Color(activeCfg.colorArgb),
                                strokeWidthPx = activeCfg.strokeWidthPx,
                                opacity = activeCfg.opacity
                            )
                        }

                        // Live shape preview
                        if (liveShapePageIndex == rect.pageIndex && liveShapeStart != null && liveShapeEnd != null) {
                            val sc = preferences.shapeConfig
                            drawShapeGeometry(
                                shapeType = sc.shapeType,
                                sx = liveShapeStart!!.x * size.width,
                                sy = liveShapeStart!!.y * size.height,
                                ex = liveShapeEnd!!.x * size.width,
                                ey = liveShapeEnd!!.y * size.height,
                                color = Color(sc.colorArgb).copy(alpha = sc.opacity),
                                strokeWidth = sc.strokeWidthPx * (size.width / 400f),
                                filled = sc.filled
                            )
                        }

                        // Live lasso polygon
                        if (liveLassoPageIndex == rect.pageIndex && liveLassoPoints.size >= 2) {
                            val path = Path().apply {
                                moveTo(liveLassoPoints.first().x * size.width, liveLassoPoints.first().y * size.height)
                                for (i in 1 until liveLassoPoints.size) {
                                    lineTo(liveLassoPoints[i].x * size.width, liveLassoPoints[i].y * size.height)
                                }
                            }
                            drawPath(
                                path = path,
                                color = Color(0xFF0EA5E9),
                                style = Stroke(
                                    width = 3f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                                )
                            )
                        }

                        // Active lasso selection bounding box
                        if (selectedPageIndex == rect.pageIndex && selectedAnnotationIds.isNotEmpty()) {
                            val selectedAnns = pageAnnotations.filter { it.id in selectedAnnotationIds }
                            AnnotationEngine.computeSelectionBounds(selectedAnns)?.let { box ->
                                val pad = 8f
                                val l = (box.left * size.width - pad).coerceAtLeast(0f)
                                val t = (box.top * size.height - pad).coerceAtLeast(0f)
                                val w = ((box.right - box.left) * size.width + pad * 2f).coerceAtLeast(24f)
                                val h = ((box.bottom - box.top) * size.height + pad * 2f).coerceAtLeast(24f)
                                drawRoundRect(
                                    color = Color(0xFF0EA5E9).copy(alpha = 0.08f),
                                    topLeft = Offset(l, t),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                                drawRoundRect(
                                    color = Color(0xFF0EA5E9),
                                    topLeft = Offset(l, t),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(12f, 12f),
                                    style = Stroke(
                                        width = 3f,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                    )
                                )
                            }
                        }
                    }

                    // Crisp Text Annotations Layer
                    pageAnnotations.filter { it.kind == AnnotationKind.TEXT }.forEach { textAnn ->
                        val p = textAnn.payload
                        val boxX = (p.startX * screenW).roundToInt()
                        val boxY = (p.startY * screenH).roundToInt()
                        val textColor = Color(p.colorArgb)
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(boxX, boxY) }
                                .then(
                                    if (p.hasCardBackground) {
                                        Modifier
                                            .background(Color(0xFFFEF9C3).copy(alpha = 0.94f), RoundedCornerShape(8.dp))
                                            .border(1.dp, Color(0xFFD97706).copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 5.dp)
                                    } else {
                                        Modifier.padding(2.dp)
                                    }
                                )
                        ) {
                            Text(
                                text = p.text,
                                color = textColor,
                                fontSize = (p.fontSizeSp * zoomScale * 0.85f).coerceIn(10f, 32f).sp,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            // Floating Lasso Selection Action Bar
            if (selectedAnnotationIds.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 20.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp,
                    tonalElevation = 4.dp
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        if (showSelectionColorBar) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(bottom = 6.dp)
                            ) {
                                MedicalPaletteColors.take(7).forEach { col ->
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(Color(col))
                                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                            .clickableNoRipple {
                                                onRecolorSelection(col)
                                                showSelectionColorBar = false
                                            }
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${selectedAnnotationIds.size} selected • drag to move",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            IconButton(onClick = { showSelectionColorBar = !showSelectionColorBar }) {
                                Icon(Icons.Default.Palette, contentDescription = "Recolor selection")
                            }
                            IconButton(onClick = {
                                showSelectionColorBar = false
                                onDeleteSelection()
                            }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete selection",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            // Single-Page Navigation Controls
            if (readingMode == ReadingMode.SINGLE_PAGE && effectiveMetas.size > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (selectedAnnotationIds.isNotEmpty()) 88.dp else 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        enabled = currentPage > 0,
                        onClick = {
                            onViewportChanged(currentPage - 1, 0f, zoomScale)
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous page")
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        shadowElevation = 2.dp
                    ) {
                        Text(
                            text = "Page ${currentPage + 1} of ${effectiveMetas.size}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                    FilledTonalIconButton(
                        enabled = currentPage < effectiveMetas.lastIndex,
                        onClick = {
                            onViewportChanged(currentPage + 1, 0f, zoomScale)
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next page")
                    }
                }
            }
        }
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown()
            onClick()
        }
    }

private fun DrawScope.drawStrokeAnnotation(ann: PageAnnotation) {
    val p = ann.payload
    drawLiveStroke(
        points = p.points,
        penType = p.penType ?: PenType.BALLPOINT,
        color = Color(p.colorArgb),
        strokeWidthPx = p.strokeWidthPx,
        opacity = p.opacity
    )
}

private fun DrawScope.drawLiveStroke(
    points: List<StrokePoint>,
    penType: PenType,
    color: Color,
    strokeWidthPx: Float,
    opacity: Float
) {
    if (points.isEmpty()) return
    val scaleFactor = size.width / 400f
    val baseWidth = max(1f, strokeWidthPx * scaleFactor)
    val effectiveAlpha = when (penType) {
        PenType.PENCIL -> (opacity * 0.78f).coerceIn(0.05f, 1f)
        else -> opacity.coerceIn(0.05f, 1f)
    }
    val paintColor = color.copy(alpha = effectiveAlpha)
    val blendMode = if (penType == PenType.HIGHLIGHTER) BlendMode.Multiply else BlendMode.SrcOver

    if (points.size == 1) {
        drawCircle(
            color = paintColor,
            radius = baseWidth * 0.5f,
            center = Offset(points[0].x * size.width, points[0].y * size.height),
            blendMode = blendMode
        )
        return
    }

    if (penType == PenType.FOUNTAIN || penType == PenType.BRUSH) {
        // Variable pressure/velocity segments for calligraphic fountain & expressive brush feel
        val gain = if (penType == PenType.BRUSH) 1.35f else 1.1f
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            val dist = hypot((curr.x - prev.x) * size.width, (curr.y - prev.y) * size.height)
            val velocityFactor = (1.15f - (dist / 45f)).coerceIn(0.55f, 1.25f)
            val pressureFactor = ((prev.pressure + curr.pressure) * 0.5f * 1.4f).coerceIn(0.5f, 1.55f)
            val segWidth = (baseWidth * velocityFactor * pressureFactor * gain).coerceAtLeast(1f)
            drawLine(
                color = paintColor,
                start = Offset(prev.x * size.width, prev.y * size.height),
                end = Offset(curr.x * size.width, curr.y * size.height),
                strokeWidth = segWidth,
                cap = StrokeCap.Round
            )
        }
    } else {
        val path = Path()
        val first = points.first()
        path.moveTo(first.x * size.width, first.y * size.height)
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            val midX = ((prev.x + curr.x) * 0.5f) * size.width
            val midY = ((prev.y + curr.y) * 0.5f) * size.height
            path.quadraticTo(prev.x * size.width, prev.y * size.height, midX, midY)
        }
        val last = points.last()
        path.lineTo(last.x * size.width, last.y * size.height)

        drawPath(
            path = path,
            color = paintColor,
            style = Stroke(
                width = baseWidth,
                cap = if (penType == PenType.HIGHLIGHTER) StrokeCap.Square else StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = if (penType == PenType.PENCIL) {
                    PathEffect.dashPathEffect(floatArrayOf(baseWidth * 1.6f, baseWidth * 0.35f), 0f)
                } else null
            ),
            blendMode = blendMode
        )
    }
}

private fun DrawScope.drawShapeAnnotation(ann: PageAnnotation) {
    val p = ann.payload
    drawShapeGeometry(
        shapeType = p.shapeType ?: ShapeType.RECTANGLE,
        sx = p.startX * size.width,
        sy = p.startY * size.height,
        ex = p.endX * size.width,
        ey = p.endY * size.height,
        color = Color(p.colorArgb).copy(alpha = p.opacity.coerceIn(0.05f, 1f)),
        strokeWidth = max(1f, p.strokeWidthPx * (size.width / 400f)),
        filled = p.filled
    )
}

private fun DrawScope.drawShapeGeometry(
    shapeType: ShapeType,
    sx: Float,
    sy: Float,
    ex: Float,
    ey: Float,
    color: Color,
    strokeWidth: Float,
    filled: Boolean
) {
    val left = min(sx, ex)
    val top = min(sy, ey)
    val w = abs(ex - sx).coerceAtLeast(2f)
    val h = abs(ey - sy).coerceAtLeast(2f)

    when (shapeType) {
        ShapeType.RECTANGLE -> {
            if (filled) {
                drawRect(color = color.copy(alpha = color.alpha * 0.22f), topLeft = Offset(left, top), size = Size(w, h))
            }
            drawRect(color = color, topLeft = Offset(left, top), size = Size(w, h), style = Stroke(width = strokeWidth))
        }
        ShapeType.ELLIPSE -> {
            if (filled) {
                drawOval(color = color.copy(alpha = color.alpha * 0.22f), topLeft = Offset(left, top), size = Size(w, h))
            }
            drawOval(color = color, topLeft = Offset(left, top), size = Size(w, h), style = Stroke(width = strokeWidth))
        }
        ShapeType.LINE -> {
            drawLine(color = color, start = Offset(sx, sy), end = Offset(ex, ey), strokeWidth = strokeWidth, cap = StrokeCap.Round)
        }
        ShapeType.ARROW -> {
            drawLine(color = color, start = Offset(sx, sy), end = Offset(ex, ey), strokeWidth = strokeWidth, cap = StrokeCap.Round)
            val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
            val headLen = max(16f, strokeWidth * 4.5f)
            val a1 = angle - Math.PI / 6.0
            val a2 = angle + Math.PI / 6.0
            drawLine(
                color = color,
                start = Offset(ex, ey),
                end = Offset((ex - headLen * cos(a1)).toFloat(), (ey - headLen * sin(a1)).toFloat()),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = Offset(ex, ey),
                end = Offset((ex - headLen * cos(a2)).toFloat(), (ey - headLen * sin(a2)).toFloat()),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}
