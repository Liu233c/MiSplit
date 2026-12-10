package com.misplit.editor

import com.misplit.editor.engine.ImageSplitEngine
import com.misplit.editor.model.EditorState
import com.misplit.editor.model.NormalizedRect
import com.misplit.editor.model.SplitOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageSplitMathTest {

    @Test
    fun inscribedScale_zeroAngle_isOne() {
        val s = ImageSplitEngine.computeInscribedScale(1080f, 1920f, 0f)
        assertEquals(1f, s, 0.0001f)
    }

    @Test
    fun inscribedScale_square45Degrees_isSqrt2() {
        val s = ImageSplitEngine.computeInscribedScale(1000f, 1000f, 45f)
        assertEquals(1.4142f, s, 0.001f)
    }

    @Test
    fun computeGridSliceRects_verticalUnevenSplit_coversCropExactly() {
        val state = EditorState(
            cropRect = NormalizedRect(0.1f, 0.2f, 0.9f, 0.8f),
            splitOrientation = SplitOrientation.VERTICAL,
            splitCount = 3,
            splitDividers = listOf(0.25f, 0.75f)
        )
        val rects = ImageSplitEngine.computeGridSliceRects(state)
        assertEquals(3, rects.size)
        assertEquals(0.2f, rects[0].top, 0.0001f)
        assertEquals(0.35f, rects[0].bottom, 0.0001f) // 0.2 + 0.6 * 0.25
        assertEquals(0.35f, rects[1].top, 0.0001f)
        assertEquals(0.65f, rects[1].bottom, 0.0001f) // 0.2 + 0.6 * 0.75
        assertEquals(0.65f, rects[2].top, 0.0001f)
        assertEquals(0.8f, rects[2].bottom, 0.0001f)
    }

    @Test
    fun computeGridSliceRects_horizontalSplit_coversCropExactly() {
        val state = EditorState(
            cropRect = NormalizedRect(0f, 0f, 1f, 1f),
            splitOrientation = SplitOrientation.HORIZONTAL,
            splitCount = 2,
            splitDividers = listOf(0.4f)
        )
        val rects = ImageSplitEngine.computeGridSliceRects(state)
        assertEquals(2, rects.size)
        assertEquals(0f, rects[0].left, 0.0001f)
        assertEquals(0.4f, rects[0].right, 0.0001f)
        assertEquals(0.4f, rects[1].left, 0.0001f)
        assertEquals(1f, rects[1].right, 0.0001f)
    }

    @Test
    fun equalDividers_producesSortedUnitIntervals() {
        val divs = EditorState.equalDividers(4)
        assertEquals(3, divs.size)
        assertEquals(0.25f, divs[0], 0.0001f)
        assertEquals(0.50f, divs[1], 0.0001f)
        assertEquals(0.75f, divs[2], 0.0001f)
        assertTrue(divs.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun computeMatrixSliceRects_nineGrid_producesNineOrderedTiles() {
        val state = EditorState(
            cropRect = NormalizedRect(0f, 0f, 1f, 1f),
            matrixGridSize = 3,
            matrixColDividers = EditorState.equalDividers(3),
            matrixRowDividers = EditorState.equalDividers(3)
        )
        val rects = ImageSplitEngine.computeMatrixSliceRects(state)
        assertEquals(9, rects.size)
        assertEquals(0f, rects.first().left, 0.0001f)
        assertEquals(0f, rects.first().top, 0.0001f)
        assertEquals(1f, rects.last().right, 0.0001f)
        assertEquals(1f, rects.last().bottom, 0.0001f)
    }
}
