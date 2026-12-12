package com.misplit.editor.ui.components

import android.view.HapticFeedbackConstants
import com.misplit.editor.ui.haptics.MiuiHaptics
import com.misplit.editor.ui.haptics.performMiuiHaptic
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.misplit.editor.R
import com.misplit.editor.model.SliceOutput
import com.misplit.editor.ui.theme.MiEditorColors
import com.misplit.editor.ui.theme.MiFolme
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SheetTopShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/**
 * Flush-bottom Miuix-styled bottom sheet sliding up from the bottom edge:
 * - True-centered header title (never shifts when 全选/取消全选 toggles)
 * - Native Miuix Button corner radius (no oversized custom pill)
 * - All 3 action buttons have icons: 保存(N), 分享已选, 全部发送
 */
@Composable
fun ExportSheetDialog(
    show: Boolean,
    slices: List<SliceOutput>,
    selectedIndices: Set<Int>,
    isBusy: Boolean,
    onToggleSelect: (Int) -> Unit,
    onToggleSelectAll: () -> Unit,
    onSaveSelected: () -> Unit,
    onShareSelected: () -> Unit,
    onShareAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    val allSelected = slices.isNotEmpty() && selectedIndices.size == slices.size

    if (show) {
        BackHandler(onBack = onDismiss)
    }

    AnimatedVisibility(
        visible = show,
        enter = fadeIn(MiFolme.uiSpring()),
        exit = fadeOut(MiFolme.uiSpring())
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.windowDimming)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            AnimatedVisibility(
                visible = show,
                enter = slideInVertically(MiFolme.uiSpring()) { it },
                exit = slideOutVertically(MiFolme.uiSpring()) { it }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SheetTopShape)
                        .background(MiEditorColors.exportSheetBg)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    // HyperOS drag handle
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.outline)
                    )

                    Spacer(Modifier.height(10.dp))

                    // True-centered Box header so toggling 全选/取消全选 never shifts the title
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                    ) {
                        val defaultBtnColors = ButtonDefaults.textButtonColors()
                        if (slices.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(defaultBtnColors.color)
                                    .clickable {
                                        view.performMiuiHaptic(MiuiHaptics.E8_MESH_LIGHT)
                                        onToggleSelectAll()
                                    }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (allSelected) "取消全选" else "全选",
                                    style = MiuixTheme.textStyles.footnote1,
                                    fontWeight = FontWeight.Medium,
                                    color = defaultBtnColors.textColor
                                )
                            }
                        }

                        Text(
                            text = if (slices.isEmpty()) "切分结果" else "切分结果 (${slices.size} 张)",
                            style = MiuixTheme.textStyles.title4,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.align(Alignment.Center)
                        )

                        IconButton(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(40.dp),
                            onClick = onDismiss
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_mi_close),
                                contentDescription = "关闭",
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Text(
                        text = if (slices.isEmpty() && isBusy) {
                            "正在生成切分图片…"
                        } else {
                            "已选 ${selectedIndices.size}/${slices.size} 张 · 点击缩略图可勾选指定图片"
                        },
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 2.dp, bottom = 10.dp)
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(330.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (slices.isEmpty() && isBusy) {
                            InfiniteProgressIndicator(
                                color = MiuixTheme.colorScheme.onSurface
                            )
                        } else {
                            val cols = if (slices.size <= 4) 2 else 3
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(cols),
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(slices, key = { it.index }) { slice ->
                                    val isSelected = slice.index in selectedIndices
                                    SlicePreviewCard(
                                        slice = slice,
                                        selected = isSelected,
                                        onClick = {
                                            view.performMiuiHaptic(MiuiHaptics.E10_POPUP_LIGHT)
                                            onToggleSelect(slice.index)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Three clean text-only Miuix TextButtons — Save on the far right
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TextButton(
                            text = "分享已选",
                            onClick = {
                                view.performMiuiHaptic(MiuiHaptics.E8_MESH_LIGHT)
                                onShareSelected()
                            },
                            enabled = selectedIndices.isNotEmpty() && !isBusy,
                            minHeight = 46.dp,
                            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        )

                        TextButton(
                            text = "全部发送",
                            onClick = {
                                view.performMiuiHaptic(MiuiHaptics.E8_MESH_LIGHT)
                                onShareAll()
                            },
                            enabled = slices.isNotEmpty() && !isBusy,
                            minHeight = 46.dp,
                            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        )

                        TextButton(
                            text = "保存(${selectedIndices.size})",
                            onClick = {
                                view.performMiuiHaptic(MiuiHaptics.E8_MESH_LIGHT, HapticFeedbackConstants.CONTEXT_CLICK)
                                onSaveSelected()
                            },
                            enabled = selectedIndices.isNotEmpty() && !isBusy,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            minHeight = 46.dp,
                            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1.05f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SlicePreviewCard(
    slice: SliceOutput,
    selected: Boolean,
    onClick: () -> Unit
) {
    val img = remember(slice.bitmap) { slice.bitmap.asImageBitmap() }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .then(
                if (selected) {
                    Modifier.border(
                        width = 2.dp,
                        color = MiuixTheme.colorScheme.primary,
                        shape = RoundedCornerShape(16.dp)
                    )
                } else {
                    Modifier
                }
            ),
        cornerRadius = 16.dp,
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainerHigh),
        onClick = onClick
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                bitmap = img,
                contentDescription = "切分图 ${slice.index}",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xBB000000))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "#${slice.index}",
                    style = MiuixTheme.textStyles.footnote2,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Checkbox(
                    state = if (selected) ToggleableState.On else ToggleableState.Off,
                    onClick = onClick
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xAA000000))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "${slice.width}×${slice.height}",
                    style = MiuixTheme.textStyles.footnote2,
                    color = Color(0xE6FFFFFF)
                )
            }
        }
    }
}
