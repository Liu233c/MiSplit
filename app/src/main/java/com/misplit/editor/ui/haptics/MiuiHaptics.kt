package com.misplit.editor.ui.haptics

import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Xiaomi MIUI / HyperOS extended haptic constants verified on-device via HapticLab.
 * Falls back cleanly to standard Android HapticFeedbackConstants on non-Xiaomi devices.
 */
object MiuiHaptics {
    const val E1_RELEASE = 0x10000000      // 顶部保存、刻度尺 0° 原点
    const val E3_TAP_LIGHT = 0x10000002    // 顶部常规按钮、刻度尺普通刻度
    const val E6_MESH_HEAVY = 0x10000005   // 镜像、旋转90°、还原、功能区上方控件
    const val E8_MESH_LIGHT = 0x10000007   // 首页按钮、保存/导出界面四个按钮
    const val E10_POPUP_LIGHT = 0x1000000B // 切分结果选择图片
    const val E11_FLICK_LIGHT = 0x1000000D // 底部功能卡片、分割条到达均分位置
}

fun View.performMiuiHaptic(
    miuiConstant: Int,
    fallback: Int = HapticFeedbackConstants.CLOCK_TICK
) {
    if (!performHapticFeedback(miuiConstant)) {
        performHapticFeedback(fallback)
    }
}
