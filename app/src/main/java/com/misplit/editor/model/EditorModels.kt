package com.misplit.editor.model

import android.graphics.Bitmap
import android.net.Uri
import kotlin.math.abs

/**
 * Normalized rectangle in [0f, 1f] coordinates relative to the transformed image bounds.
 */
data class NormalizedRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val width: Float get() = (right - left).coerceAtLeast(0.01f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.01f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun coerceInBounds(minSize: Float = 0.06f): NormalizedRect {
        val w = width.coerceIn(minSize, 1f)
        val h = height.coerceIn(minSize, 1f)
        val l = left.coerceIn(0f, 1f - w)
        val t = top.coerceIn(0f, 1f - h)
        return NormalizedRect(l, t, l + w, t + h)
    }

    companion object {
        val FULL = NormalizedRect(0f, 0f, 1f, 1f)
    }
}

enum class SplitMode {
    GRID_SPLIT,
    MATRIX_GRID,
    FREE_REGIONS
}

enum class SplitOrientation(val label: String) {
    /** Vertical dividers slicing the image left-to-right (横向排列) */
    HORIZONTAL("横向"),
    /** Horizontal dividers slicing the image top-to-bottom (纵向排列) */
    VERTICAL("纵向")
}

/**
 * Bottom tool card items matching Xiaomi HyperOS Gallery Editor card carousel.
 */
enum class EditorTab(val label: String) {
    VERTICAL_SPLIT("纵向"),
    HORIZONTAL_SPLIT("横向"),
    MATRIX_GRID("宫格"),
    FREE_SELECT("自由选区"),
    RATIO("画幅"),
    ROTATE("旋转")
}

/**
 * Aspect ratio presets matching Xiaomi HyperOS Gallery Editor
 * (自由, 原始, 全屏, 横向全屏, 1:1, 3:4, 4:3, 9:16, 16:9, 2:3, 3:2, 电影).
 */
enum class AspectRatioPreset(val label: String, val ratio: Float?) {
    FREE("自由", null),
    FULLSCREEN("全屏", 9f / 20f),
    LANDSCAPE_FULLSCREEN("横向全屏", 20f / 9f),
    RATIO_1_1("1:1", 1f),
    RATIO_3_4("3:4", 3f / 4f),
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_9_16("9:16", 9f / 16f),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_2_3("2:3", 2f / 3f),
    RATIO_3_2("3:2", 3f / 2f),
    MOVIE("电影", 2.39f)
}

data class FreeRegion(
    val id: Int,
    val rect: NormalizedRect
)

/**
 * Snapshot of all editable state for Undo / Redo history.
 */
data class EditorState(
    val cropRect: NormalizedRect = NormalizedRect.FULL,
    val rotation90Steps: Int = 0,
    val fineAngle: Float = 0f,
    val mirrorHorizontal: Boolean = false,
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.FREE,
    val splitMode: SplitMode = SplitMode.GRID_SPLIT,
    val splitOrientation: SplitOrientation = SplitOrientation.VERTICAL,
    val splitCount: Int = 2,
    val splitDividers: List<Float> = listOf(0.5f),
    /** N for N×N matrix grid: 2 -> 4宫格, 3 -> 9宫格, 4 -> 16宫格, 5 -> 25宫格 */
    val matrixGridSize: Int = 3,
    val matrixColDividers: List<Float> = equalDividers(3),
    val matrixRowDividers: List<Float> = equalDividers(3),
    val freeRegions: List<FreeRegion> = listOf(
        FreeRegion(1, NormalizedRect(0.1f, 0.1f, 0.9f, 0.48f))
    ),
    val activeFreeRegionId: Int = 1,
    val nextFreeRegionId: Int = 2
) {
    val isModified: Boolean
        get() = cropRect != NormalizedRect.FULL ||
            (rotation90Steps % 4) != 0 ||
            abs(fineAngle) > 0.05f ||
            mirrorHorizontal ||
            aspectRatio != AspectRatioPreset.FREE ||
            splitMode != SplitMode.GRID_SPLIT ||
            splitCount != 2 ||
            splitDividers != equalDividers(2)

    companion object {
        const val MAX_FREE_REGIONS = 9
        const val MIN_SPLIT_COUNT = 2
        const val MAX_SPLIT_COUNT = 9

        fun equalDividers(count: Int): List<Float> {
            val safeCount = count.coerceIn(MIN_SPLIT_COUNT, MAX_SPLIT_COUNT)
            return (1 until safeCount).map { it.toFloat() / safeCount.toFloat() }
        }
    }
}

data class SliceOutput(
    val index: Int,
    val bitmap: Bitmap,
    val width: Int,
    val height: Int
)

data class EditorUiModel(
    val sourceUri: Uri? = null,
    val previewBitmap: Bitmap? = null,
    val originalWidth: Int = 0,
    val originalHeight: Int = 0,
    val isLoadingImage: Boolean = false,
    val loadError: String? = null,
    val editorState: EditorState = EditorState(),
    val activeTab: EditorTab = EditorTab.VERTICAL_SPLIT,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isComparingOriginal: Boolean = false,
    val isExporting: Boolean = false,
    val exportedSlices: List<SliceOutput> = emptyList(),
    val selectedSliceIndices: Set<Int> = emptySet(),
    val showExportSheet: Boolean = false,
    val statusToast: String? = null
)
