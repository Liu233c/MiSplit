package com.misplit.editor.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * Editor-specific colors bridging MiuixTheme.colorScheme with Xiaomi HyperOS Gallery Editor
 * (exact previous dark palette + Image 1 light-mode palette).
 */
object MiEditorColors {
    val amber: Color
        @Composable get() = if (isSystemInDarkTheme()) Color(0xFFFFB700) else Color(0xFFEC9800)

    val toolCardBg: Color
        @Composable get() = if (isSystemInDarkTheme()) Color(0xFF222224) else Color(0xFFECECEE)

    val topSaveBg: Color
        @Composable get() = if (isSystemInDarkTheme()) Color(0xFF222224) else Color(0xFFFFFFFF)

    val chipSelectedBg: Color
        @Composable get() = if (isSystemInDarkTheme()) Color(0xFF262628) else Color(0xFFE6E6E9)

    val exportSheetBg: Color
        @Composable get() = if (isSystemInDarkTheme()) Color(0xFF242424) else MiuixTheme.colorScheme.surface

    val cropScrim: Color
        @Composable get() = if (isSystemInDarkTheme()) Color(0xB8000000) else Color(0x88000000)

    val cropGridLine: Color
        @Composable get() = if (isSystemInDarkTheme()) Color(0x66FFFFFF) else Color(0x66000000)

    // White crop frame in Dark Mode, Black crop frame in Light Mode (matching HyperOS Image 1!)
    val cropBorder: Color
        @Composable get() = if (isSystemInDarkTheme()) Color(0xFFFFFFFF) else Color(0xFF1A1A1A)
}

object MiFolme {
    fun <T> uiSpring() = spring<T>(
        dampingRatio = 0.85f,
        stiffness = 460f
    )

    fun <T> canvasSpring() = spring<T>(
        dampingRatio = 0.86f,
        stiffness = 320f
    )

    fun <T> gentleSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 280f
    )
}

@Composable
fun MiSplitTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) {
        darkColorScheme(
            background = Color(0xFF000000),
            surface = Color(0xFF19191A),
            surfaceContainer = Color(0xFF222224),
            surfaceContainerHigh = Color(0xFF262628)
        )
    } else {
        lightColorScheme()
    }
    MiuixTheme(
        colors = colors,
        content = content
    )
}
