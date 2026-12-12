package com.misplit.editor.ui.components

import android.view.HapticFeedbackConstants
import com.misplit.editor.ui.haptics.MiuiHaptics
import com.misplit.editor.ui.haptics.performMiuiHaptic
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.misplit.editor.R
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Miuix SmallTopAppBar using official MiuixTheme.colorScheme for Light & Dark modes.
 */
@Composable
fun EditorTopBar(
    canUndo: Boolean,
    canRedo: Boolean,
    isComparing: Boolean,
    onPickAnotherImage: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCompareChange: (Boolean) -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current

    SmallTopAppBar(
        title = "",
        modifier = modifier,
        color = MiuixTheme.colorScheme.background,
        navigationIcon = {
            Box(modifier = Modifier.padding(start = 8.dp)) {
                IconButton(
                    modifier = Modifier.size(44.dp),
                    onClick = {
                        view.performMiuiHaptic(MiuiHaptics.E3_TAP_LIGHT)
                        onPickAnotherImage()
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mi_gallery),
                        contentDescription = "选图",
                        tint = MiuixTheme.colorScheme.onBackground,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        actions = {
            Row(
                modifier = Modifier.padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    modifier = Modifier.size(44.dp),
                    enabled = canUndo,
                    onClick = {
                        view.performMiuiHaptic(MiuiHaptics.E3_TAP_LIGHT)
                        onUndo()
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mi_undo),
                        contentDescription = "撤销",
                        tint = MiuixTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .size(24.dp)
                            .alpha(if (canUndo) 1f else 0.30f)
                    )
                }

                IconButton(
                    modifier = Modifier.size(44.dp),
                    enabled = canRedo,
                    onClick = {
                        view.performMiuiHaptic(MiuiHaptics.E3_TAP_LIGHT)
                        onRedo()
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mi_undo),
                        contentDescription = "重做",
                        tint = MiuixTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer { scaleX = -1f }
                            .alpha(if (canRedo) 1f else 0.30f)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    view.performMiuiHaptic(MiuiHaptics.E3_TAP_LIGHT)
                                    onCompareChange(true)
                                    tryAwaitRelease()
                                    onCompareChange(false)
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mi_compare),
                        contentDescription = "长按对比原图",
                        tint = if (isComparing) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onBackground,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Light mode: floating pure-white pill with soft shadow (Image 1); Dark mode: #222224
                val isDark = isSystemInDarkTheme()
                TextButton(
                    text = "保存",
                    onClick = {
                        view.performMiuiHaptic(MiuiHaptics.E1_RELEASE, HapticFeedbackConstants.CONTEXT_CLICK)
                        onExport()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        color = com.misplit.editor.ui.theme.MiEditorColors.topSaveBg,
                        textColor = MiuixTheme.colorScheme.onBackground
                    ),
                    cornerRadius = 20.dp,
                    minWidth = 68.dp,
                    minHeight = 38.dp,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .then(
                            if (!isDark) {
                                Modifier.shadow(
                                    elevation = 4.dp,
                                    shape = RoundedCornerShape(20.dp),
                                    ambientColor = Color(0x18000000),
                                    spotColor = Color(0x18000000)
                                )
                            } else {
                                Modifier
                            }
                        )
                )
            }
        }
    )
}
