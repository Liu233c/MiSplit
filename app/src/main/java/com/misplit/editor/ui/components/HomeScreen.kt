package com.misplit.editor.ui.components

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.misplit.editor.R
import com.misplit.editor.ui.haptics.MiuiHaptics
import com.misplit.editor.ui.haptics.performMiuiHaptic
import com.misplit.editor.ui.theme.MiEditorColors
import com.misplit.editor.ui.theme.MiFolme
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Pure Miuix entry screen for 切图 supporting both Light & Dark HyperOS color schemes.
 */
@Composable
fun HomeScreen(
    onAddImageClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var showConsentDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MiuixTheme.colorScheme.background
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Spacer(Modifier.weight(1f))

                Card(
                    modifier = Modifier.size(96.dp),
                    cornerRadius = 26.dp,
                    colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.primary)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_mi_grid_view),
                            contentDescription = "切图",
                            tint = MiuixTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(46.dp)
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                Text(
                    text = "切图",
                    style = MiuixTheme.textStyles.title2,
                    color = MiuixTheme.colorScheme.onBackground
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = "自由拖拽切分长图·支持多选区与无损导出",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(34.dp))

                TextButton(
                    text = "添加图片",
                    onClick = {
                        view.performMiuiHaptic(MiuiHaptics.E8_MESH_LIGHT, HapticFeedbackConstants.CONTEXT_CLICK)
                        onAddImageClick()
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(12.dp))

                TextButton(
                    text = "权限弹窗",
                    onClick = {
                        view.performMiuiHaptic(MiuiHaptics.E8_MESH_LIGHT)
                        showConsentDialog = true
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(22.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FeatureCard(
                        iconRes = R.drawable.ic_mi_crop,
                        title = "横纵切分",
                        subtitle = "拖动调节大小",
                        modifier = Modifier.weight(1f)
                    )
                    FeatureCard(
                        iconRes = R.drawable.ic_mi_dashboard_customize,
                        title = "自由选区",
                        subtitle = "上限 9 选区",
                        modifier = Modifier.weight(1f)
                    )
                    FeatureCard(
                        iconRes = R.drawable.ic_mi_share,
                        title = "快捷传入",
                        subtitle = "分享 / 打开方式",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.weight(1.2f))

                Text(
                    text = "也可在小米相册中点击「分享」或「用其他应用打开」导入",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
        }

        HomeConsentDialog(
            show = showConsentDialog,
            onDismiss = { showConsentDialog = false }
        )
    }
}

@Composable
private fun HomeConsentDialog(
    show: Boolean,
    onDismiss: () -> Unit
) {
    val view = LocalView.current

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
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(MiEditorColors.exportSheetBg)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(horizontal = 24.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Card(
                        modifier = Modifier.size(44.dp),
                        cornerRadius = 12.dp,
                        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.primary)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_mi_grid_view),
                                contentDescription = "切图",
                                tint = MiuixTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    Text(
                        text = "是否同意性行为",
                        style = MiuixTheme.textStyles.title3,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(26.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TextButton(
                            text = "拒绝",
                            onClick = {
                                view.performMiuiHaptic(MiuiHaptics.E8_MESH_LIGHT)
                                onDismiss()
                            },
                            minHeight = 50.dp,
                            modifier = Modifier.fillMaxWidth()
                        )

                        TextButton(
                            text = "本次运行允许",
                            onClick = {
                                view.performMiuiHaptic(MiuiHaptics.E8_MESH_LIGHT)
                                onDismiss()
                            },
                            minHeight = 50.dp,
                            modifier = Modifier.fillMaxWidth()
                        )

                        TextButton(
                            text = "仅在使用中允许",
                            onClick = {
                                view.performMiuiHaptic(MiuiHaptics.E8_MESH_LIGHT, HapticFeedbackConstants.CONTEXT_CLICK)
                                onDismiss()
                            },
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            minHeight = 50.dp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureCard(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        cornerRadius = 18.dp,
        insideMargin = PaddingValues(vertical = 14.dp, horizontal = 8.dp),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurfaceContainer
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}
