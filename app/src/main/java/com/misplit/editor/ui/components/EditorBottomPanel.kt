package com.misplit.editor.ui.components

import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.misplit.editor.R
import com.misplit.editor.model.AspectRatioPreset
import com.misplit.editor.model.EditorState
import com.misplit.editor.model.EditorTab
import com.misplit.editor.ui.theme.MiEditorColors
import com.misplit.editor.ui.theme.MiFolme
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

private val OuterRingShape = RoundedCornerShape(20.dp)
private val InnerCardShape = RoundedCornerShape(15.dp)
private val StepperPillShape = RoundedCornerShape(18.dp)

/**
 * 120fps-optimized Xiaomi HyperOS Gallery Editor bottom panel:
 *  - Uses pre-remembered horizontalScroll Rows (zero LazyRow subcomposition/measure jank!)
 *  - Tight card spacing where the 3.2dp golden-amber selection border sits dead-center between adjacent cards
 *  - Official extracted Xiaomi vector icons + uniform stripe rotation ruler
 */
@Composable
fun EditorBottomPanel(
    state: EditorState,
    activeTab: EditorTab,
    onSelectTab: (EditorTab) -> Unit,
    onMirror: () -> Unit,
    onRotate90: () -> Unit,
    onResetAll: () -> Unit,
    onSplitCountChange: (Int) -> Unit,
    onEqualizeDividers: () -> Unit,
    onMatrixGridSizeChange: (Int) -> Unit,
    onEqualizeMatrixDividers: () -> Unit,
    onAddFreeRegion: () -> Unit,
    onDuplicateFreeRegion: () -> Unit,
    onDeleteFreeRegion: () -> Unit,
    onSelectFreeRegion: (Int) -> Unit,
    onFineAngleChange: (Float) -> Unit,
    onFineAngleDragStart: () -> Unit,
    onFineAngleDragEnd: () -> Unit,
    onAspectRatioSelect: (AspectRatioPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val cardsScrollState = rememberScrollState()
    val ratioScrollState = rememberScrollState()
    val freeScrollState = rememberScrollState()
    var isDraggingRotation by remember { mutableStateOf(false) }

    val panelBg = MiuixTheme.colorScheme.background
    val onBg = MiuixTheme.colorScheme.onBackground
    val chipBg = MiEditorColors.chipSelectedBg
    val editorAmber = MiEditorColors.amber

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(panelBg)
            .navigationBarsPadding()
            .padding(top = 4.dp, bottom = 12.dp)
    ) {
        // Row 1: Mirror (left) | 还原 (center) | Rotate 90° (right)
        // While dragging the rotation stripe ruler, smoothly displays the HyperOS degree pill centered above the ruler
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 14.dp)
        ) {
            if (isDraggingRotation && activeTab == EditorTab.ROTATE) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(58.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(chipBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${state.fineAngle.roundToInt()}",
                        style = MiuixTheme.textStyles.headline2,
                        color = onBg
                    )
                }
            } else {
                IconButton(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(44.dp),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onMirror()
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mi_mirror),
                        contentDescription = "镜像",
                        tint = if (state.mirrorHorizontal) editorAmber else onBg,
                        modifier = Modifier.size(26.dp)
                    )
                }

                this@Column.AnimatedVisibility(
                    visible = state.isModified,
                    enter = fadeIn(MiFolme.uiSpring()),
                    exit = fadeOut(MiFolme.uiSpring()),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        text = "还原",
                        style = MiuixTheme.textStyles.body1,
                        fontWeight = FontWeight.Medium,
                        color = editorAmber,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onResetAll()
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                IconButton(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(44.dp),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onRotate90()
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mi_rotate90),
                        contentDescription = "旋转90度",
                        tint = onBg,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // Row 2: Smooth 120fps AnimatedContent transition using pre-remembered scroll states
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    (fadeIn(tween(150)) + slideInVertically(tween(150)) { it / 6 })
                        .togetherWith(fadeOut(tween(100)))
                },
                label = "contextStripAnim"
            ) { tab ->
                when (tab) {
                EditorTab.VERTICAL_SPLIT, EditorTab.HORIZONTAL_SPLIT -> {
                    val isUneven = state.splitDividers != EditorState.equalDividers(state.splitCount)
                    val canDec = state.splitCount > EditorState.MIN_SPLIT_COUNT
                    val canInc = state.splitCount < EditorState.MAX_SPLIT_COUNT

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(StepperPillShape)
                                .background(chipBg)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                modifier = Modifier.size(32.dp),
                                enabled = canDec,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSplitCountChange(state.splitCount - 1)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = "减少份数",
                                    tint = onBg,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .alpha(if (canDec) 1f else 0.3f)
                                )
                            }

                            Text(
                                text = "${state.splitCount} 份",
                                style = MiuixTheme.textStyles.body2,
                                fontWeight = FontWeight.Medium,
                                color = onBg,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            )

                            IconButton(
                                modifier = Modifier.size(32.dp),
                                enabled = canInc,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSplitCountChange(state.splitCount + 1)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "增加份数",
                                    tint = onBg,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .alpha(if (canInc) 1f else 0.3f)
                                )
                            }
                        }

                        if (isUneven) {
                            OptionChip(
                                label = "恢复均分",
                                selected = true,
                                accentText = true,
                                chipHeight = 36.dp,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onEqualizeDividers()
                                }
                            )
                        }
                    }
                }

                EditorTab.MATRIX_GRID -> {
                    val eq = EditorState.equalDividers(state.matrixGridSize)
                    val isUneven = state.matrixColDividers != eq || state.matrixRowDividers != eq
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(2 to "4宫格", 3 to "9宫格", 4 to "16宫格", 5 to "25宫格").forEach { (n, title) ->
                            OptionChip(
                                label = title,
                                selected = state.matrixGridSize == n,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onMatrixGridSizeChange(n)
                                }
                            )
                        }
                        if (isUneven) {
                            OptionChip(
                                label = "均分",
                                selected = true,
                                accentText = true,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onEqualizeMatrixDividers()
                                }
                            )
                        }
                    }
                }

                EditorTab.FREE_SELECT -> {
                    val canAdd = state.freeRegions.size < EditorState.MAX_FREE_REGIONS
                    val canDelete = state.freeRegions.size > 1
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(freeScrollState)
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OptionChip(
                            label = "+ 添加(${state.freeRegions.size}/${EditorState.MAX_FREE_REGIONS})",
                            selected = false,
                            accentText = canAdd,
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onAddFreeRegion()
                            }
                        )
                        state.freeRegions.forEachIndexed { idx, region ->
                            OptionChip(
                                label = "选区 ${idx + 1}",
                                selected = region.id == state.activeFreeRegionId,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSelectFreeRegion(region.id)
                                }
                            )
                        }
                        OptionChip(
                            label = "复制",
                            selected = false,
                            onClick = {
                                if (canAdd) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onDuplicateFreeRegion()
                                }
                            }
                        )
                        if (canDelete) {
                            OptionChip(
                                label = "删除",
                                selected = false,
                                dangerText = true,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onDeleteFreeRegion()
                                }
                            )
                        }
                    }
                }

                EditorTab.RATIO -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(ratioScrollState)
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AspectRatioPreset.entries.forEach { preset ->
                            OptionChip(
                                label = preset.label,
                                selected = state.aspectRatio == preset,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onAspectRatioSelect(preset)
                                }
                            )
                        }
                    }
                }

                EditorTab.ROTATE -> {
                    XiaomiStripeRuler(
                        angle = state.fineAngle,
                        showOriginDot = isDraggingRotation,
                        onAngleChange = onFineAngleChange,
                        onDragStart = {
                            isDraggingRotation = true
                            onFineAngleDragStart()
                        },
                        onDragEnd = {
                            isDraggingRotation = false
                            onFineAngleDragEnd()
                        }
                    )
                }
            }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Row 3: Exact symmetric spacing (3.0dp inner gap + 2.8dp amber ring + 3.0dp outer gap to neighbor card)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(cardsScrollState)
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy((-2.8).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditorTab.entries.forEach { tab ->
                val isSelected = tab == activeTab
                val liveNumber: String? = if (tab == EditorTab.ROTATE) {
                    val deg = state.fineAngle.roundToInt()
                    if (deg != 0) "$deg" else null
                } else {
                    null
                }
                @DrawableRes
                val iconRes: Int = when (tab) {
                    EditorTab.VERTICAL_SPLIT -> R.drawable.ic_mi_vert
                    EditorTab.HORIZONTAL_SPLIT -> R.drawable.ic_mi_horiz
                    EditorTab.MATRIX_GRID -> R.drawable.ic_mi_grid
                    EditorTab.FREE_SELECT -> R.drawable.ic_mi_free
                    EditorTab.RATIO -> R.drawable.ic_mi_ratio
                    EditorTab.ROTATE -> R.drawable.ic_mi_rotate
                }
                HyperOsToolCard(
                    label = tab.label,
                    iconRes = iconRes,
                    liveNumber = liveNumber,
                    selected = isSelected,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSelectTab(tab)
                    }
                )
            }
        }
    }
}

@Composable
private fun XiaomiStripeRuler(
    angle: Float,
    showOriginDot: Boolean,
    onAngleChange: (Float) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit
) {
    val view = LocalView.current
    var isDragging by remember { mutableStateOf(false) }
    var rawAngle by remember { mutableFloatStateOf(angle) }
    var lastHapticTick by remember { mutableIntStateOf(angle.roundToInt()) }

    val latestAngle by rememberUpdatedState(angle)
    val latestOnAngleChange by rememberUpdatedState(onAngleChange)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)

    // Keep rawAngle synced from external changes (e.g. Reset/Undo) only when not dragging
    androidx.compose.runtime.LaunchedEffect(angle) {
        if (!isDragging) {
            rawAngle = angle
            lastHapticTick = angle.roundToInt()
        }
    }

    val tickBaseColor = MiuixTheme.colorScheme.onBackground
    val panelFadeColor = MiuixTheme.colorScheme.background
    val needleColor = MiEditorColors.amber

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        isDragging = true
                        rawAngle = latestAngle
                        lastHapticTick = latestAngle.roundToInt()
                        latestOnDragStart()
                    },
                    onDragEnd = {
                        isDragging = false
                        latestOnDragEnd()
                    },
                    onDragCancel = {
                        isDragging = false
                        latestOnDragEnd()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        // Exact 1:1 match with visual pxPerDegree (size.width / 34f) so stripes stay glued to fingertip!
                        val pxPerDegree = (size.width / 34f).coerceAtLeast(1f)
                        val next = (rawAngle - dragAmount / pxPerDegree).coerceIn(-45f, 45f)
                        rawAngle = next
                        val rounded = next.roundToInt()
                        if (rounded != lastHapticTick) {
                            lastHapticTick = rounded
                            view.performHapticFeedback(
                                if (rounded == 0) HapticFeedbackConstants.CONTEXT_CLICK
                                else HapticFeedbackConstants.CLOCK_TICK
                            )
                        }
                        latestOnAngleChange(next)
                    }
                )
            }
    ) {
        val displayAngle = if (isDragging) rawAngle else angle
        val centerX = size.width / 2f
        val centerY = size.height / 2f + 3.dp.toPx()
        val pxPerDegree = size.width / 34f
        val tickHalfH = 7.dp.toPx()
        val tickWidth = 1.6.dp.toPx()

        for (deg in -45..45) {
            val x = centerX + (deg - displayAngle) * pxPerDegree
            if (x < -4f || x > size.width + 4f) continue

            val distRatio = (abs(x - centerX) / (size.width * 0.49f)).coerceIn(0f, 1f)
            val edgeAlpha = (1f - distRatio * distRatio * 0.92f).coerceIn(0.06f, 0.78f)

            // Small circular origin dot above the 0° tick — shown only while dragging
            if (deg == 0 && showOriginDot) {
                drawCircle(
                    color = tickBaseColor.copy(alpha = (edgeAlpha * 1.15f).coerceAtMost(0.9f)),
                    radius = 2.dp.toPx(),
                    center = Offset(x, centerY - tickHalfH - 6.dp.toPx())
                )
            }

            if (abs(x - centerX) < 3.dp.toPx()) continue

            drawLine(
                color = tickBaseColor.copy(alpha = edgeAlpha),
                start = Offset(x, centerY - tickHalfH),
                end = Offset(x, centerY + tickHalfH),
                strokeWidth = tickWidth,
                cap = StrokeCap.Round
            )
        }

        val needleHalfH = 13.dp.toPx()
        drawLine(
            color = needleColor,
            start = Offset(centerX, centerY - needleHalfH),
            end = Offset(centerX, centerY + needleHalfH),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round
        )

        drawRect(
            brush = Brush.horizontalGradient(
                0.0f to panelFadeColor,
                0.08f to Color.Transparent,
                0.92f to Color.Transparent,
                1.0f to panelFadeColor
            )
        )
    }
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    accentText: Boolean = false,
    dangerText: Boolean = false,
    chipHeight: androidx.compose.ui.unit.Dp = 32.dp,
    onClick: () -> Unit
) {
    val textColor = when {
        dangerText -> MiuixTheme.colorScheme.error
        accentText -> MiuixTheme.colorScheme.primary
        selected -> MiuixTheme.colorScheme.onBackground
        else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Box(
        modifier = Modifier
            .height(chipHeight)
            .clip(RoundedCornerShape(chipHeight / 2))
            .background(if (selected) MiEditorColors.chipSelectedBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.body2,
            color = textColor,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
        )
    }
}

/**
 * Mathematically symmetric Xiaomi HyperOS tool card matching the reference screenshot:
 * Inner card = 80x68dp (15dp radius), outer box adds 5.8dp padding around it with 2.8dp amber border (20dp radius).
 * Combined with Row spacedBy(-2.8.dp):
 *   inner black gap = 5.8 - 2.8 = 3.0dp
 *   amber border    = 2.8dp
 *   outer black gap = 5.8 - 2.8 = 3.0dp (to adjacent dark card!)
 */
@Composable
private fun HyperOsToolCard(
    label: String,
    @DrawableRes iconRes: Int,
    liveNumber: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cardBg = MiEditorColors.toolCardBg
    val cardFg = MiuixTheme.colorScheme.onBackground
    val cardFgSecondary = MiuixTheme.colorScheme.onSurfaceVariantSummary

    Box(
        modifier = Modifier
            .width(91.6.dp)
            .height(79.6.dp)
            .then(
                if (selected) {
                    Modifier.border(
                        width = 2.8.dp,
                        color = MiEditorColors.amber,
                        shape = OuterRingShape
                    )
                } else {
                    Modifier
                }
            )
            .padding(5.8.dp)
            .clip(InnerCardShape)
            .background(cardBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Fixed 26dp top slot so switching between Icon and liveNumber NEVER shifts the label below!
            Box(
                modifier = Modifier.height(26.dp),
                contentAlignment = Alignment.Center
            ) {
                if (liveNumber != null) {
                    Text(
                        text = liveNumber,
                        style = MiuixTheme.textStyles.headline1,
                        color = cardFg
                    )
                } else {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = label,
                        tint = cardFg,
                        modifier = Modifier.size(25.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MiuixTheme.textStyles.footnote1,
                color = if (selected) cardFg else cardFgSecondary
            )
        }
    }
}
