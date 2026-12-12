package com.misplit.editor.ui.components

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import com.misplit.editor.ui.haptics.MiuiHaptics
import com.misplit.editor.ui.haptics.performMiuiHaptic
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.misplit.editor.engine.ImageSplitEngine
import com.misplit.editor.model.AspectRatioPreset
import com.misplit.editor.model.EditorState
import com.misplit.editor.model.FreeRegion
import com.misplit.editor.model.NormalizedRect
import com.misplit.editor.model.SplitMode
import com.misplit.editor.model.SplitOrientation
import com.misplit.editor.ui.theme.MiEditorColors
import com.misplit.editor.ui.theme.MiFolme
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

private sealed class DragTarget {
    data class Divider(val index: Int) : DragTarget()
    data class MatrixColDivider(val index: Int) : DragTarget()
    data class MatrixRowDivider(val index: Int) : DragTarget()
    data class CropHandle(val handle: RectHandle) : DragTarget()
    data class FreeBoxHandle(val regionId: Int, val handle: RectHandle) : DragTarget()
}

private enum class RectHandle {
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT,
    LEFT, TOP, RIGHT, BOTTOM,
    MOVE
}

/**
 * High-performance two-layer interactive canvas:
 *  - Layer 1: Hardware-layered photo Canvas (never redraws during divider/crop/region drags)
 *  - Layer 2: Lightweight vector overlay Canvas using local mutableStateOf read only in draw phase
 *    (zero recomposition of parent UI while dragging -> locked 120fps responsiveness!)
 */
@Composable
fun CropSplitCanvas(
    bitmap: Bitmap,
    originalWidth: Int,
    originalHeight: Int,
    state: EditorState,
    isComparingOriginal: Boolean,
    onCommitCropRect: (NormalizedRect) -> Unit,
    onCommitDividers: (List<Float>) -> Unit,
    onCommitMatrixDividers: (List<Float>, List<Float>) -> Unit,
    onSelectFreeRegion: (Int) -> Unit,
    onCommitFreeRegion: (Int, NormalizedRect) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }

    val animatedRotation90 by animateFloatAsState(
        targetValue = if (isComparingOriginal) 0f else state.rotation90Steps * 90f,
        animationSpec = MiFolme.canvasSpring(),
        label = "rot90Spring"
    )
    val animatedMirrorScaleX by animateFloatAsState(
        targetValue = if (isComparingOriginal || !state.mirrorHorizontal) 1f else -1f,
        animationSpec = MiFolme.canvasSpring(),
        label = "mirrorSpring"
    )
    val overlayAlpha by animateFloatAsState(
        targetValue = if (isComparingOriginal) 0f else 1f,
        animationSpec = MiFolme.uiSpring(),
        label = "overlayAlpha"
    )

    // Local 120Hz drag states (read only inside overlay Canvas draw phase!)
    var activeDrag by remember { mutableStateOf<DragTarget?>(null) }
    var liveCropRect by remember { mutableStateOf(state.cropRect) }
    var liveDividers by remember { mutableStateOf(state.splitDividers) }
    var liveMatrixCols by remember { mutableStateOf(state.matrixColDividers) }
    var liveMatrixRows by remember { mutableStateOf(state.matrixRowDividers) }
    var liveFreeRegions by remember { mutableStateOf(state.freeRegions) }

    // Nonlinear damped-spring animation for divider additions / removals / equalizations
    val dividerAnimProgress = remember { Animatable(1f) }
    var dividerAnimFrom by remember { mutableStateOf(state.splitDividers) }
    var dividerAnimTo by remember { mutableStateOf(state.splitDividers) }

    val matrixAnimProgress = remember { Animatable(1f) }
    var matrixColsFrom by remember { mutableStateOf(state.matrixColDividers) }
    var matrixColsTo by remember { mutableStateOf(state.matrixColDividers) }
    var matrixRowsFrom by remember { mutableStateOf(state.matrixRowDividers) }
    var matrixRowsTo by remember { mutableStateOf(state.matrixRowDividers) }

    LaunchedEffect(state.cropRect) {
        if (activeDrag !is DragTarget.CropHandle) liveCropRect = state.cropRect
    }
    LaunchedEffect(state.splitDividers) {
        if (activeDrag !is DragTarget.Divider) {
            val prev = liveDividers
            val target = state.splitDividers
            liveDividers = target
            if (prev != target && target.isNotEmpty()) {
                val fromMapped = target.mapIndexed { idx, t ->
                    when {
                        idx < prev.size -> prev[idx]
                        prev.isNotEmpty() -> prev.last()
                        else -> if (t < 0.5f) 0f else 1f
                    }
                }
                dividerAnimFrom = fromMapped
                dividerAnimTo = target
                dividerAnimProgress.snapTo(0f)
                dividerAnimProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.76f, stiffness = 340f)
                )
            }
        }
    }
    LaunchedEffect(state.matrixColDividers, state.matrixRowDividers) {
        if (activeDrag !is DragTarget.MatrixColDivider && activeDrag !is DragTarget.MatrixRowDivider) {
            val prevC = liveMatrixCols
            val prevR = liveMatrixRows
            val targetC = state.matrixColDividers
            val targetR = state.matrixRowDividers
            liveMatrixCols = targetC
            liveMatrixRows = targetR
            if ((prevC != targetC || prevR != targetR) && targetC.isNotEmpty() && targetR.isNotEmpty()) {
                matrixColsFrom = targetC.mapIndexed { idx, t ->
                    when {
                        idx < prevC.size -> prevC[idx]
                        prevC.isNotEmpty() -> prevC.last()
                        else -> if (t < 0.5f) 0f else 1f
                    }
                }
                matrixRowsFrom = targetR.mapIndexed { idx, t ->
                    when {
                        idx < prevR.size -> prevR[idx]
                        prevR.isNotEmpty() -> prevR.last()
                        else -> if (t < 0.5f) 0f else 1f
                    }
                }
                matrixColsTo = targetC
                matrixRowsTo = targetR
                matrixAnimProgress.snapTo(0f)
                matrixAnimProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.76f, stiffness = 340f)
                )
            }
        }
    }
    LaunchedEffect(state.freeRegions) {
        if (activeDrag !is DragTarget.FreeBoxHandle) liveFreeRegions = state.freeRegions
    }

    val gridAlpha by animateFloatAsState(
        targetValue = if (activeDrag is DragTarget.CropHandle) 1f else 0f,
        animationSpec = MiFolme.uiSpring(),
        label = "ruleOfThirdsAlpha"
    )

    val latestState by rememberUpdatedState(state)
    val latestComparing by rememberUpdatedState(isComparingOriginal)
    val latestOnCommitCrop by rememberUpdatedState(onCommitCropRect)
    val latestOnCommitDividers by rememberUpdatedState(onCommitDividers)
    val latestOnCommitMatrix by rememberUpdatedState(onCommitMatrixDividers)
    val latestOnSelectFree by rememberUpdatedState(onSelectFreeRegion)
    val latestOnCommitFree by rememberUpdatedState(onCommitFreeRegion)

    val badgeTypeface = remember {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            Typeface.create(Typeface.DEFAULT, 500, false)
        } else {
            Typeface.DEFAULT
        }
    }
    val badgeTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = badgeTypeface
        }
    }
    val badgeDarkTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            textAlign = Paint.Align.CENTER
            typeface = badgeTypeface
        }
    }
    val subTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(230, 255, 255, 255)
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT
        }
    }

    // Shared fitted image rect updated by Layer 1 and read by Layer 2 & touch handlers
    val fittedRectHolder = remember { object { var rect: Rect = Rect.Zero } }

    val normSteps = ((state.rotation90Steps % 4) + 4) % 4
    val isSwapped = !isComparingOriginal && (normSteps == 1 || normSteps == 3)
    val effW = (if (isSwapped) bitmap.height else bitmap.width).toFloat().coerceAtLeast(1f)
    val effH = (if (isSwapped) bitmap.width else bitmap.height).toFloat().coerceAtLeast(1f)
    val effOrigW = if (isSwapped) originalHeight else originalWidth
    val effOrigH = if (isSwapped) originalWidth else originalHeight

    val amberColor = MiEditorColors.amber
    val scrimColor = MiEditorColors.cropScrim
    val gridColor = MiEditorColors.cropGridLine
    val borderColor = MiEditorColors.cropBorder

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        // LAYER 1: Hardware-cached photo layer (never redraws during overlay drag!)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {}
        ) {
            val scaleToFit = min(size.width / effW, size.height / effH)
            val dispW = effW * scaleToFit
            val dispH = effH * scaleToFit
            val imgLeft = (size.width - dispW) / 2f
            val imgTop = (size.height - dispH) / 2f
            val imgRect = Rect(imgLeft, imgTop, imgLeft + dispW, imgTop + dispH)
            fittedRectHolder.rect = imgRect

            val fineAngle = if (isComparingOriginal) 0f else state.fineAngle
            val inscribedScale = ImageSplitEngine.computeInscribedScale(dispW, dispH, fineAngle)
            val drawW = bitmap.width * scaleToFit
            val drawH = bitmap.height * scaleToFit

            clipRect(imgRect.left, imgRect.top, imgRect.right, imgRect.bottom) {
                withTransform({
                    translate(imgRect.center.x, imgRect.center.y)
                    scale(inscribedScale, inscribedScale, Offset.Zero)
                    rotate(animatedRotation90 + fineAngle, Offset.Zero)
                    scale(animatedMirrorScaleX, 1f, Offset.Zero)
                    translate(-drawW / 2f, -drawH / 2f)
                }) {
                    drawImage(
                        image = imageBitmap,
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(
                            drawW.roundToInt().coerceAtLeast(1),
                            drawH.roundToInt().coerceAtLeast(1)
                        )
                    )
                }
            }
        }

        // LAYER 2: Lightweight 120Hz vector overlay + direct touch handling
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { tapOffset ->
                        if (latestComparing) return@detectTapGestures
                        val imgRect = fittedRectHolder.rect
                        if (imgRect.isEmpty) return@detectTapGestures
                        val st = latestState
                        if (st.splitMode == SplitMode.FREE_REGIONS) {
                            val hit = liveFreeRegions.asReversed().firstOrNull { region ->
                                normToCanvasRect(region.rect, imgRect).contains(tapOffset)
                            }
                            if (hit != null) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                latestOnSelectFree(hit.id)
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    val touchSlopPx = 30.dp.toPx()
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            if (latestComparing) return@detectDragGestures
                            val imgRect = fittedRectHolder.rect
                            if (imgRect.isEmpty) return@detectDragGestures
                            val st = latestState
                            val target = hitTestDragTarget(
                                point = startOffset,
                                imgRect = imgRect,
                                splitMode = st.splitMode,
                                splitOrientation = st.splitOrientation,
                                cropRect = liveCropRect,
                                dividers = liveDividers,
                                matrixCols = liveMatrixCols,
                                matrixRows = liveMatrixRows,
                                freeRegions = liveFreeRegions,
                                activeFreeRegionId = st.activeFreeRegionId,
                                slop = touchSlopPx
                            )
                            activeDrag = target
                            if (target != null) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                if (target is DragTarget.FreeBoxHandle) {
                                    latestOnSelectFree(target.regionId)
                                }
                            }
                        },
                        onDragEnd = {
                            val finished = activeDrag
                            activeDrag = null
                            when (finished) {
                                is DragTarget.CropHandle -> latestOnCommitCrop(liveCropRect)
                                is DragTarget.Divider -> latestOnCommitDividers(liveDividers)
                                is DragTarget.MatrixColDivider, is DragTarget.MatrixRowDivider ->
                                    latestOnCommitMatrix(liveMatrixCols, liveMatrixRows)
                                is DragTarget.FreeBoxHandle -> {
                                    val r = liveFreeRegions.find { it.id == finished.regionId }
                                    if (r != null) latestOnCommitFree(r.id, r.rect)
                                }
                                null -> Unit
                            }
                        },
                        onDragCancel = {
                            val finished = activeDrag
                            activeDrag = null
                            when (finished) {
                                is DragTarget.CropHandle -> latestOnCommitCrop(liveCropRect)
                                is DragTarget.Divider -> latestOnCommitDividers(liveDividers)
                                is DragTarget.MatrixColDivider, is DragTarget.MatrixRowDivider ->
                                    latestOnCommitMatrix(liveMatrixCols, liveMatrixRows)
                                is DragTarget.FreeBoxHandle -> {
                                    val r = liveFreeRegions.find { it.id == finished.regionId }
                                    if (r != null) latestOnCommitFree(r.id, r.rect)
                                }
                                null -> Unit
                            }
                        },
                        onDrag = { change, dragAmount ->
                            val target = activeDrag ?: return@detectDragGestures
                            val imgRect = fittedRectHolder.rect
                            if (imgRect.isEmpty) return@detectDragGestures
                            change.consume()

                            val st = latestState
                            val dxNorm = dragAmount.x / imgRect.width
                            val dyNorm = dragAmount.y / imgRect.height

                            when (target) {
                                is DragTarget.Divider -> {
                                    val cropCanvas = normToCanvasRect(liveCropRect, imgRect)
                                    val rawVal = when (st.splitOrientation) {
                                        SplitOrientation.HORIZONTAL ->
                                            (change.position.x - cropCanvas.left) / cropCanvas.width
                                        SplitOrientation.VERTICAL ->
                                            (change.position.y - cropCanvas.top) / cropCanvas.height
                                    }
                                    val divs = liveDividers.toMutableList()
                                    if (target.index in divs.indices) {
                                        val minGap = 0.06f
                                        val minVal = if (target.index == 0) minGap else divs[target.index - 1] + minGap
                                        val maxVal = if (target.index == divs.lastIndex) 1f - minGap else divs[target.index + 1] - minGap
                                        if (minVal < maxVal) {
                                            val equalPos = (target.index + 1).toFloat() / st.splitCount.toFloat()
                                            val clamped = rawVal.coerceIn(minVal, maxVal)
                                            val snapped = if (abs(clamped - equalPos) < 0.012f) equalPos else clamped
                                            if (snapped == equalPos && divs[target.index] != equalPos) {
                                                view.performMiuiHaptic(MiuiHaptics.E11_FLICK_LIGHT)
                                            }
                                            divs[target.index] = snapped
                                            liveDividers = divs
                                        }
                                    }
                                }

                                is DragTarget.MatrixColDivider -> {
                                    val cropCanvas = normToCanvasRect(liveCropRect, imgRect)
                                    val rawVal = (change.position.x - cropCanvas.left) / cropCanvas.width
                                    val cols = liveMatrixCols.toMutableList()
                                    if (target.index in cols.indices) {
                                        val minGap = 0.06f
                                        val minVal = if (target.index == 0) minGap else cols[target.index - 1] + minGap
                                        val maxVal = if (target.index == cols.lastIndex) 1f - minGap else cols[target.index + 1] - minGap
                                        if (minVal < maxVal) {
                                            val eq = (target.index + 1).toFloat() / st.matrixGridSize.toFloat()
                                            val clamped = rawVal.coerceIn(minVal, maxVal)
                                            val snapped = if (abs(clamped - eq) < 0.012f) eq else clamped
                                            if (snapped == eq && cols[target.index] != eq) {
                                                view.performMiuiHaptic(MiuiHaptics.E11_FLICK_LIGHT)
                                            }
                                            cols[target.index] = snapped
                                            liveMatrixCols = cols
                                        }
                                    }
                                }

                                is DragTarget.MatrixRowDivider -> {
                                    val cropCanvas = normToCanvasRect(liveCropRect, imgRect)
                                    val rawVal = (change.position.y - cropCanvas.top) / cropCanvas.height
                                    val rows = liveMatrixRows.toMutableList()
                                    if (target.index in rows.indices) {
                                        val minGap = 0.06f
                                        val minVal = if (target.index == 0) minGap else rows[target.index - 1] + minGap
                                        val maxVal = if (target.index == rows.lastIndex) 1f - minGap else rows[target.index + 1] - minGap
                                        if (minVal < maxVal) {
                                            val eq = (target.index + 1).toFloat() / st.matrixGridSize.toFloat()
                                            val clamped = rawVal.coerceIn(minVal, maxVal)
                                            val snapped = if (abs(clamped - eq) < 0.012f) eq else clamped
                                            if (snapped == eq && rows[target.index] != eq) {
                                                view.performMiuiHaptic(MiuiHaptics.E11_FLICK_LIGHT)
                                            }
                                            rows[target.index] = snapped
                                            liveMatrixRows = rows
                                        }
                                    }
                                }

                                is DragTarget.CropHandle -> {
                                    val imgAspect = imgRect.width / imgRect.height
                                    val lockedRatio = when (st.aspectRatio) {
                                        AspectRatioPreset.FREE -> null
                                        else -> st.aspectRatio.ratio
                                    }
                                    liveCropRect = applyRectDrag(
                                        rect = liveCropRect,
                                        handle = target.handle,
                                        dxNorm = dxNorm,
                                        dyNorm = dyNorm,
                                        imgAspect = imgAspect,
                                        lockedRatio = lockedRatio
                                    )
                                }

                                is DragTarget.FreeBoxHandle -> {
                                    val region = liveFreeRegions.find { it.id == target.regionId }
                                        ?: return@detectDragGestures
                                    val nextRect = applyRectDrag(
                                        rect = region.rect,
                                        handle = target.handle,
                                        dxNorm = dxNorm,
                                        dyNorm = dyNorm,
                                        imgAspect = imgRect.width / imgRect.height,
                                        lockedRatio = null
                                    )
                                    liveFreeRegions = liveFreeRegions.map { r ->
                                        if (r.id == target.regionId) r.copy(rect = nextRect) else r
                                    }
                                }
                            }
                        }
                    )
                }
        ) {
            val scaleToFit = min(size.width / effW, size.height / effH)
            val dispW = effW * scaleToFit
            val dispH = effH * scaleToFit
            val imgLeft = (size.width - dispW) / 2f
            val imgTop = (size.height - dispH) / 2f
            val imgRect = Rect(imgLeft, imgTop, imgLeft + dispW, imgTop + dispH)
            fittedRectHolder.rect = imgRect

            if (overlayAlpha > 0.01f) {
                when (state.splitMode) {
                    SplitMode.GRID_SPLIT -> {
                        val p = dividerAnimProgress.value
                        val displayDividers = if (activeDrag !is DragTarget.Divider && p < 0.999f && dividerAnimFrom.size == dividerAnimTo.size) {
                            dividerAnimFrom.zip(dividerAnimTo) { a, b ->
                                (a + (b - a) * p).coerceIn(0.02f, 0.98f)
                            }
                        } else {
                            liveDividers
                        }
                        drawGridSplitOverlay(
                            imgRect = imgRect,
                            cropRect = liveCropRect,
                            dividers = displayDividers,
                            orientation = state.splitOrientation,
                            effOrigW = effOrigW,
                            effOrigH = effOrigH,
                            alpha = overlayAlpha,
                            gridAlpha = gridAlpha,
                            activeDividerIndex = (activeDrag as? DragTarget.Divider)?.index,
                            amberColor = amberColor,
                            scrimColor = scrimColor,
                            gridColor = gridColor,
                            borderColor = borderColor,
                            badgePaint = badgeTextPaint,
                            subPaint = subTextPaint
                        )
                    }

                    SplitMode.MATRIX_GRID -> {
                        val p = matrixAnimProgress.value
                        val draggingMat = activeDrag is DragTarget.MatrixColDivider || activeDrag is DragTarget.MatrixRowDivider
                        val dispCols = if (!draggingMat && p < 0.999f && matrixColsFrom.size == matrixColsTo.size) {
                            matrixColsFrom.zip(matrixColsTo) { a, b -> (a + (b - a) * p).coerceIn(0.02f, 0.98f) }
                        } else {
                            liveMatrixCols
                        }
                        val dispRows = if (!draggingMat && p < 0.999f && matrixRowsFrom.size == matrixRowsTo.size) {
                            matrixRowsFrom.zip(matrixRowsTo) { a, b -> (a + (b - a) * p).coerceIn(0.02f, 0.98f) }
                        } else {
                            liveMatrixRows
                        }
                        drawMatrixGridOverlay(
                            imgRect = imgRect,
                            cropRect = liveCropRect,
                            colDividers = dispCols,
                            rowDividers = dispRows,
                            alpha = overlayAlpha,
                            activeColIdx = (activeDrag as? DragTarget.MatrixColDivider)?.index,
                            activeRowIdx = (activeDrag as? DragTarget.MatrixRowDivider)?.index,
                            amberColor = amberColor,
                            scrimColor = scrimColor,
                            borderColor = borderColor,
                            badgePaint = badgeTextPaint
                        )
                    }

                    SplitMode.FREE_REGIONS -> drawFreeRegionsOverlay(
                        imgRect = imgRect,
                        regions = liveFreeRegions,
                        activeId = state.activeFreeRegionId,
                        effOrigW = effOrigW,
                        effOrigH = effOrigH,
                        alpha = overlayAlpha,
                        amberColor = amberColor,
                        badgePaint = badgeTextPaint,
                        badgeDarkPaint = badgeDarkTextPaint,
                        subPaint = subTextPaint
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawGridSplitOverlay(
    imgRect: Rect,
    cropRect: NormalizedRect,
    dividers: List<Float>,
    orientation: SplitOrientation,
    effOrigW: Int,
    effOrigH: Int,
    alpha: Float,
    gridAlpha: Float,
    activeDividerIndex: Int?,
    amberColor: Color,
    scrimColor: Color,
    gridColor: Color,
    borderColor: Color,
    badgePaint: Paint,
    subPaint: Paint
) {
    val cropCanvas = normToCanvasRect(cropRect, imgRect)

    val scrimPath = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(imgRect)
        addRect(cropCanvas)
    }
    drawPath(scrimPath, color = scrimColor.copy(alpha = scrimColor.alpha * alpha))

    if (gridAlpha > 0.01f) {
        val gColor = gridColor.copy(alpha = 0.55f * gridAlpha * alpha)
        for (i in 1..2) {
            val x = cropCanvas.left + cropCanvas.width * (i / 3f)
            val y = cropCanvas.top + cropCanvas.height * (i / 3f)
            drawLine(gColor, Offset(x, cropCanvas.top), Offset(x, cropCanvas.bottom), 0.9.dp.toPx())
            drawLine(gColor, Offset(cropCanvas.left, y), Offset(cropCanvas.right, y), 0.9.dp.toPx())
        }
    }

    val cuts = listOf(0f) + dividers.sorted() + listOf(1f)
    badgePaint.textSize = 12.dp.toPx()
    subPaint.textSize = 10.dp.toPx()

    for (i in 0 until cuts.size - 1) {
        val start = cuts[i]
        val end = cuts[i + 1]
        val fraction = end - start
        val sliceRect = when (orientation) {
            SplitOrientation.HORIZONTAL -> Rect(
                left = cropCanvas.left + cropCanvas.width * start,
                top = cropCanvas.top,
                right = cropCanvas.left + cropCanvas.width * end,
                bottom = cropCanvas.bottom
            )
            SplitOrientation.VERTICAL -> Rect(
                left = cropCanvas.left,
                top = cropCanvas.top + cropCanvas.height * start,
                right = cropCanvas.right,
                bottom = cropCanvas.top + cropCanvas.height * end
            )
        }

        val showDetail = activeDividerIndex != null
        val pct = (fraction * 100f).roundToInt()
        val pxW = (cropRect.width * (if (orientation == SplitOrientation.HORIZONTAL) fraction else 1f) * effOrigW).roundToInt()
        val pxH = (cropRect.height * (if (orientation == SplitOrientation.VERTICAL) fraction else 1f) * effOrigH).roundToInt()

        val pillW = if (showDetail) 74.dp.toPx() else 26.dp.toPx()
        val pillH = if (showDetail) 34.dp.toPx() else 22.dp.toPx()
        if (sliceRect.width >= pillW + 4.dp.toPx() && sliceRect.height >= pillH + 4.dp.toPx()) {
            val cx = sliceRect.center.x
            val cy = sliceRect.center.y
            drawRoundRect(
                color = Color(0xAA19191A).copy(alpha = 0.78f * alpha),
                topLeft = Offset(cx - pillW / 2f, cy - pillH / 2f),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
            )
            if (showDetail) {
                drawContext.canvas.nativeCanvas.drawText("#${i + 1} · $pct%", cx, cy - 2.dp.toPx(), badgePaint)
                drawContext.canvas.nativeCanvas.drawText("${pxW}×${pxH}", cx, cy + 11.dp.toPx(), subPaint)
            } else {
                drawContext.canvas.nativeCanvas.drawText("${i + 1}", cx, cy + 4.2.dp.toPx(), badgePaint)
            }
        }
    }

    dividers.forEachIndexed { idx, pos ->
        val isActive = activeDividerIndex == idx
        val lineColor = amberColor.copy(alpha = (if (isActive) 1f else 0.92f) * alpha)
        val lineWidth = if (isActive) 2.6.dp.toPx() else 1.8.dp.toPx()

        when (orientation) {
            SplitOrientation.HORIZONTAL -> {
                val x = cropCanvas.left + cropCanvas.width * pos
                drawLine(Color.Black.copy(alpha = 0.45f * alpha), Offset(x, cropCanvas.top), Offset(x, cropCanvas.bottom), lineWidth + 2.dp.toPx())
                drawLine(lineColor, Offset(x, cropCanvas.top), Offset(x, cropCanvas.bottom), lineWidth)
                val hw = if (isActive) 10.dp.toPx() else 7.dp.toPx()
                val hh = if (isActive) 34.dp.toPx() else 28.dp.toPx()
                drawRoundRect(
                    color = amberColor.copy(alpha = alpha),
                    topLeft = Offset(x - hw / 2f, cropCanvas.center.y - hh / 2f),
                    size = Size(hw, hh),
                    cornerRadius = CornerRadius(hw / 2f, hw / 2f)
                )
            }

            SplitOrientation.VERTICAL -> {
                val y = cropCanvas.top + cropCanvas.height * pos
                drawLine(Color.Black.copy(alpha = 0.45f * alpha), Offset(cropCanvas.left, y), Offset(cropCanvas.right, y), lineWidth + 2.dp.toPx())
                drawLine(lineColor, Offset(cropCanvas.left, y), Offset(cropCanvas.right, y), lineWidth)
                val hw = if (isActive) 34.dp.toPx() else 28.dp.toPx()
                val hh = if (isActive) 10.dp.toPx() else 7.dp.toPx()
                drawRoundRect(
                    color = amberColor.copy(alpha = alpha),
                    topLeft = Offset(cropCanvas.center.x - hw / 2f, y - hh / 2f),
                    size = Size(hw, hh),
                    cornerRadius = CornerRadius(hh / 2f, hh / 2f)
                )
            }
        }
    }

    drawHyperOsCropFrame(
        rect = cropCanvas,
        borderColor = borderColor.copy(alpha = alpha),
        handleColor = borderColor.copy(alpha = alpha),
        isActive = true
    )
}

private fun DrawScope.drawMatrixGridOverlay(
    imgRect: Rect,
    cropRect: NormalizedRect,
    colDividers: List<Float>,
    rowDividers: List<Float>,
    alpha: Float,
    activeColIdx: Int?,
    activeRowIdx: Int?,
    amberColor: Color,
    scrimColor: Color,
    borderColor: Color,
    badgePaint: Paint
) {
    val cropCanvas = normToCanvasRect(cropRect, imgRect)

    val scrimPath = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(imgRect)
        addRect(cropCanvas)
    }
    drawPath(scrimPath, color = scrimColor.copy(alpha = scrimColor.alpha * alpha))

    val colCuts = listOf(0f) + colDividers.sorted() + listOf(1f)
    val rowCuts = listOf(0f) + rowDividers.sorted() + listOf(1f)
    badgePaint.textSize = 11.dp.toPx()

    // Numbered tile badges (1..4, 1..9, 1..16, 1..25)
    var num = 1
    for (r in 0 until rowCuts.size - 1) {
        val top = cropCanvas.top + cropCanvas.height * rowCuts[r]
        val bottom = cropCanvas.top + cropCanvas.height * rowCuts[r + 1]
        for (c in 0 until colCuts.size - 1) {
            val left = cropCanvas.left + cropCanvas.width * colCuts[c]
            val right = cropCanvas.left + cropCanvas.width * colCuts[c + 1]
            val w = right - left
            val h = bottom - top
            val pill = 20.dp.toPx()
            if (w >= pill + 4.dp.toPx() && h >= pill + 4.dp.toPx()) {
                val cx = (left + right) / 2f
                val cy = (top + bottom) / 2f
                drawRoundRect(
                    color = Color(0xAA19191A).copy(alpha = 0.72f * alpha),
                    topLeft = Offset(cx - pill / 2f, cy - pill / 2f),
                    size = Size(pill, pill),
                    cornerRadius = CornerRadius(pill / 2f, pill / 2f)
                )
                drawContext.canvas.nativeCanvas.drawText("$num", cx, cy + 3.8.dp.toPx(), badgePaint)
            }
            num++
        }
    }

    // Vertical column dividers
    colDividers.forEachIndexed { idx, pos ->
        val isActive = activeColIdx == idx
        val lineW = if (isActive) 2.5.dp.toPx() else 1.6.dp.toPx()
        val x = cropCanvas.left + cropCanvas.width * pos
        drawLine(Color.Black.copy(alpha = 0.35f * alpha), Offset(x, cropCanvas.top), Offset(x, cropCanvas.bottom), lineW + 1.5.dp.toPx())
        drawLine(amberColor.copy(alpha = (if (isActive) 1f else 0.9f) * alpha), Offset(x, cropCanvas.top), Offset(x, cropCanvas.bottom), lineW)
    }

    // Horizontal row dividers
    rowDividers.forEachIndexed { idx, pos ->
        val isActive = activeRowIdx == idx
        val lineW = if (isActive) 2.5.dp.toPx() else 1.6.dp.toPx()
        val y = cropCanvas.top + cropCanvas.height * pos
        drawLine(Color.Black.copy(alpha = 0.35f * alpha), Offset(cropCanvas.left, y), Offset(cropCanvas.right, y), lineW + 1.5.dp.toPx())
        drawLine(amberColor.copy(alpha = (if (isActive) 1f else 0.9f) * alpha), Offset(cropCanvas.left, y), Offset(cropCanvas.right, y), lineW)
    }

    drawHyperOsCropFrame(
        rect = cropCanvas,
        borderColor = borderColor.copy(alpha = alpha),
        handleColor = borderColor.copy(alpha = alpha),
        isActive = true
    )
}

private fun DrawScope.drawFreeRegionsOverlay(
    imgRect: Rect,
    regions: List<FreeRegion>,
    activeId: Int,
    effOrigW: Int,
    effOrigH: Int,
    alpha: Float,
    amberColor: Color,
    badgePaint: Paint,
    badgeDarkPaint: Paint,
    subPaint: Paint
) {
    drawRect(
        color = Color(0x66000000).copy(alpha = 0.40f * alpha),
        topLeft = imgRect.topLeft,
        size = imgRect.size
    )

    badgePaint.textSize = 12.dp.toPx()
    badgeDarkPaint.textSize = 12.dp.toPx()
    subPaint.textSize = 10.dp.toPx()

    val ordered = regions.sortedBy { it.id == activeId }
    ordered.forEach { region ->
        val displayIdx = regions.indexOfFirst { it.id == region.id } + 1
        val isActive = region.id == activeId
        val rect = normToCanvasRect(region.rect, imgRect)

        drawRect(
            color = if (isActive) amberColor.copy(alpha = 0.08f * alpha) else Color.White.copy(alpha = 0.05f * alpha),
            topLeft = rect.topLeft,
            size = rect.size
        )

        val borderCol = if (isActive) amberColor.copy(alpha = alpha) else Color.White.copy(alpha = 0.65f * alpha)
        drawHyperOsCropFrame(rect = rect, borderColor = borderCol, handleColor = borderCol, isActive = isActive)

        val pillSize = 22.dp.toPx()
        val bx = (rect.left + 6.dp.toPx()).coerceAtMost(rect.right - pillSize)
        val by = (rect.top + 6.dp.toPx()).coerceAtMost(rect.bottom - pillSize)
        drawRoundRect(
            color = if (isActive) amberColor.copy(alpha = alpha) else Color(0xBB19191A).copy(alpha = alpha),
            topLeft = Offset(bx, by),
            size = Size(pillSize, pillSize),
            cornerRadius = CornerRadius(pillSize / 2f, pillSize / 2f)
        )
        drawContext.canvas.nativeCanvas.drawText(
            "$displayIdx",
            bx + pillSize / 2f,
            by + pillSize / 2f + 4.dp.toPx(),
            if (isActive) badgeDarkPaint else badgePaint
        )

        if (isActive && rect.width > 72.dp.toPx() && rect.height > 44.dp.toPx()) {
            val pxW = (region.rect.width * effOrigW).roundToInt()
            val pxH = (region.rect.height * effOrigH).roundToInt()
            val lw = 64.dp.toPx()
            val lh = 18.dp.toPx()
            val lx = rect.right - lw - 6.dp.toPx()
            val ly = rect.bottom - lh - 6.dp.toPx()
            drawRoundRect(
                color = Color(0xAA000000).copy(alpha = 0.72f * alpha),
                topLeft = Offset(lx, ly),
                size = Size(lw, lh),
                cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx())
            )
            drawContext.canvas.nativeCanvas.drawText("${pxW}×${pxH}", lx + lw / 2f, ly + lh / 2f + 3.5.dp.toPx(), subPaint)
        }
    }
}

private fun DrawScope.drawHyperOsCropFrame(
    rect: Rect,
    borderColor: Color,
    handleColor: Color,
    isActive: Boolean
) {
    drawRect(
        color = borderColor,
        topLeft = rect.topLeft,
        size = rect.size,
        style = Stroke(width = if (isActive) 1.5.dp.toPx() else 1.1.dp.toPx())
    )
    if (!isActive) return

    val arm = min(18.dp.toPx(), min(rect.width, rect.height) * 0.28f)
    val thick = 3.2.dp.toPx()

    drawLine(handleColor, Offset(rect.left, rect.top), Offset(rect.left + arm, rect.top), thick, StrokeCap.Round)
    drawLine(handleColor, Offset(rect.left, rect.top), Offset(rect.left, rect.top + arm), thick, StrokeCap.Round)
    drawLine(handleColor, Offset(rect.right - arm, rect.top), Offset(rect.right, rect.top), thick, StrokeCap.Round)
    drawLine(handleColor, Offset(rect.right, rect.top), Offset(rect.right, rect.top + arm), thick, StrokeCap.Round)
    drawLine(handleColor, Offset(rect.left, rect.bottom - arm), Offset(rect.left, rect.bottom), thick, StrokeCap.Round)
    drawLine(handleColor, Offset(rect.left, rect.bottom), Offset(rect.left + arm, rect.bottom), thick, StrokeCap.Round)
    drawLine(handleColor, Offset(rect.right - arm, rect.bottom), Offset(rect.right, rect.bottom), thick, StrokeCap.Round)
    drawLine(handleColor, Offset(rect.right, rect.bottom - arm), Offset(rect.right, rect.bottom), thick, StrokeCap.Round)

    val barHalf = min(11.dp.toPx(), min(rect.width, rect.height) * 0.15f)
    if (rect.width > 56.dp.toPx()) {
        drawLine(handleColor, Offset(rect.center.x - barHalf, rect.top), Offset(rect.center.x + barHalf, rect.top), thick, StrokeCap.Round)
        drawLine(handleColor, Offset(rect.center.x - barHalf, rect.bottom), Offset(rect.center.x + barHalf, rect.bottom), thick, StrokeCap.Round)
    }
    if (rect.height > 56.dp.toPx()) {
        drawLine(handleColor, Offset(rect.left, rect.center.y - barHalf), Offset(rect.left, rect.center.y + barHalf), thick, StrokeCap.Round)
        drawLine(handleColor, Offset(rect.right, rect.center.y - barHalf), Offset(rect.right, rect.center.y + barHalf), thick, StrokeCap.Round)
    }
}

private fun normToCanvasRect(norm: NormalizedRect, imgRect: Rect): Rect = Rect(
    left = imgRect.left + norm.left * imgRect.width,
    top = imgRect.top + norm.top * imgRect.height,
    right = imgRect.left + norm.right * imgRect.width,
    bottom = imgRect.top + norm.bottom * imgRect.height
)

private fun hitTestDragTarget(
    point: Offset,
    imgRect: Rect,
    splitMode: SplitMode,
    splitOrientation: SplitOrientation,
    cropRect: NormalizedRect,
    dividers: List<Float>,
    matrixCols: List<Float>,
    matrixRows: List<Float>,
    freeRegions: List<FreeRegion>,
    activeFreeRegionId: Int,
    slop: Float
): DragTarget? {
    return when (splitMode) {
        SplitMode.GRID_SPLIT -> {
            val cropCanvas = normToCanvasRect(cropRect, imgRect)
            var bestDivIdx = -1
            var bestDivDist = slop
            dividers.forEachIndexed { idx, pos ->
                when (splitOrientation) {
                    SplitOrientation.HORIZONTAL -> {
                        val x = cropCanvas.left + cropCanvas.width * pos
                        if (point.y in (cropCanvas.top - slop)..(cropCanvas.bottom + slop)) {
                            val d = abs(point.x - x)
                            if (d < bestDivDist) {
                                bestDivDist = d
                                bestDivIdx = idx
                            }
                        }
                    }
                    SplitOrientation.VERTICAL -> {
                        val y = cropCanvas.top + cropCanvas.height * pos
                        if (point.x in (cropCanvas.left - slop)..(cropCanvas.right + slop)) {
                            val d = abs(point.y - y)
                            if (d < bestDivDist) {
                                bestDivDist = d
                                bestDivIdx = idx
                            }
                        }
                    }
                }
            }
            if (bestDivIdx >= 0) return DragTarget.Divider(bestDivIdx)
            hitTestRectHandle(point, cropCanvas, slop)?.let { DragTarget.CropHandle(it) }
        }

        SplitMode.MATRIX_GRID -> {
            val cropCanvas = normToCanvasRect(cropRect, imgRect)
            var bestTarget: DragTarget? = null
            var bestDist = slop * 0.8f
            if (point.y in (cropCanvas.top - slop)..(cropCanvas.bottom + slop)) {
                matrixCols.forEachIndexed { idx, pos ->
                    val x = cropCanvas.left + cropCanvas.width * pos
                    val d = abs(point.x - x)
                    if (d < bestDist) {
                        bestDist = d
                        bestTarget = DragTarget.MatrixColDivider(idx)
                    }
                }
            }
            if (point.x in (cropCanvas.left - slop)..(cropCanvas.right + slop)) {
                matrixRows.forEachIndexed { idx, pos ->
                    val y = cropCanvas.top + cropCanvas.height * pos
                    val d = abs(point.y - y)
                    if (d < bestDist) {
                        bestDist = d
                        bestTarget = DragTarget.MatrixRowDivider(idx)
                    }
                }
            }
            if (bestTarget != null) return bestTarget
            hitTestRectHandle(point, cropCanvas, slop)?.let { DragTarget.CropHandle(it) }
        }

        SplitMode.FREE_REGIONS -> {
            val active = freeRegions.find { it.id == activeFreeRegionId }
            if (active != null) {
                val activeRect = normToCanvasRect(active.rect, imgRect)
                val h = hitTestRectHandle(point, activeRect, slop)
                if (h != null) return DragTarget.FreeBoxHandle(active.id, h)
            }
            val other = freeRegions.asReversed().firstOrNull { r ->
                r.id != activeFreeRegionId && normToCanvasRect(r.rect, imgRect).contains(point)
            }
            other?.let { DragTarget.FreeBoxHandle(it.id, RectHandle.MOVE) }
        }
    }
}

private fun hitTestRectHandle(point: Offset, rect: Rect, slop: Float): RectHandle? {
    fun near(a: Offset) = (point - a).getDistance() <= slop

    if (near(rect.topLeft)) return RectHandle.TOP_LEFT
    if (near(rect.topRight)) return RectHandle.TOP_RIGHT
    if (near(rect.bottomLeft)) return RectHandle.BOTTOM_LEFT
    if (near(rect.bottomRight)) return RectHandle.BOTTOM_RIGHT

    val inY = point.y in (rect.top - slop * 0.5f)..(rect.bottom + slop * 0.5f)
    val inX = point.x in (rect.left - slop * 0.5f)..(rect.right + slop * 0.5f)
    if (inY && abs(point.x - rect.left) <= slop * 0.85f) return RectHandle.LEFT
    if (inY && abs(point.x - rect.right) <= slop * 0.85f) return RectHandle.RIGHT
    if (inX && abs(point.y - rect.top) <= slop * 0.85f) return RectHandle.TOP
    if (inX && abs(point.y - rect.bottom) <= slop * 0.85f) return RectHandle.BOTTOM

    if (rect.contains(point)) return RectHandle.MOVE
    return null
}

private fun applyRectDrag(
    rect: NormalizedRect,
    handle: RectHandle,
    dxNorm: Float,
    dyNorm: Float,
    imgAspect: Float,
    lockedRatio: Float?
): NormalizedRect {
    val minSize = 0.08f
    if (handle == RectHandle.MOVE) {
        val nl = (rect.left + dxNorm).coerceIn(0f, 1f - rect.width)
        val nt = (rect.top + dyNorm).coerceIn(0f, 1f - rect.height)
        return NormalizedRect(nl, nt, nl + rect.width, nt + rect.height)
    }

    var l = rect.left
    var t = rect.top
    var r = rect.right
    var b = rect.bottom

    when (handle) {
        RectHandle.LEFT -> l = (l + dxNorm).coerceIn(0f, r - minSize)
        RectHandle.RIGHT -> r = (r + dxNorm).coerceIn(l + minSize, 1f)
        RectHandle.TOP -> t = (t + dyNorm).coerceIn(0f, b - minSize)
        RectHandle.BOTTOM -> b = (b + dyNorm).coerceIn(t + minSize, 1f)
        RectHandle.TOP_LEFT -> {
            l = (l + dxNorm).coerceIn(0f, r - minSize)
            t = (t + dyNorm).coerceIn(0f, b - minSize)
        }
        RectHandle.TOP_RIGHT -> {
            r = (r + dxNorm).coerceIn(l + minSize, 1f)
            t = (t + dyNorm).coerceIn(0f, b - minSize)
        }
        RectHandle.BOTTOM_LEFT -> {
            l = (l + dxNorm).coerceIn(0f, r - minSize)
            b = (b + dyNorm).coerceIn(t + minSize, 1f)
        }
        RectHandle.BOTTOM_RIGHT -> {
            r = (r + dxNorm).coerceIn(l + minSize, 1f)
            b = (b + dyNorm).coerceIn(t + minSize, 1f)
        }
        RectHandle.MOVE -> Unit
    }

    if (lockedRatio != null && lockedRatio > 0f) {
        val normRatio = lockedRatio / imgAspect
        val anchorRight = handle == RectHandle.LEFT || handle == RectHandle.TOP_LEFT || handle == RectHandle.BOTTOM_LEFT
        val anchorBottom = handle == RectHandle.TOP || handle == RectHandle.TOP_LEFT || handle == RectHandle.TOP_RIGHT

        var w = (r - l).coerceAtLeast(minSize)
        var h = w / normRatio
        if (handle == RectHandle.TOP || handle == RectHandle.BOTTOM) {
            h = (b - t).coerceAtLeast(minSize)
            w = h * normRatio
        }

        val maxW = if (anchorRight) r else 1f - l
        val maxH = if (anchorBottom) b else 1f - t
        if (w > maxW) {
            w = maxW
            h = w / normRatio
        }
        if (h > maxH) {
            h = maxH
            w = h * normRatio
        }
        if (w < minSize) {
            w = minSize
            h = w / normRatio
        }
        if (h < minSize) {
            h = minSize
            w = h * normRatio
        }

        if (anchorRight) l = (r - w).coerceAtLeast(0f) else r = (l + w).coerceAtMost(1f)
        if (anchorBottom) t = (b - h).coerceAtLeast(0f) else b = (t + h).coerceAtMost(1f)
    }

    return NormalizedRect(l, t, r, b).coerceInBounds(minSize)
}
