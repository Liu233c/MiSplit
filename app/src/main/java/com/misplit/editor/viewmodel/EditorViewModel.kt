package com.misplit.editor.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.misplit.editor.engine.ImageSplitEngine
import com.misplit.editor.model.AspectRatioPreset
import com.misplit.editor.model.EditorState
import com.misplit.editor.model.EditorTab
import com.misplit.editor.model.EditorUiModel
import com.misplit.editor.model.FreeRegion
import com.misplit.editor.model.NormalizedRect
import com.misplit.editor.model.SplitMode
import com.misplit.editor.model.SplitOrientation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

class EditorViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(EditorUiModel())
    val uiState: StateFlow<EditorUiModel> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<EditorState>()
    private val redoStack = ArrayDeque<EditorState>()
    private var pendingGestureBeforeState: EditorState? = null

    private val maxHistory = 50
    private var cachedSourceFile: File? = null
    private val sessionFile: File
        get() = File(getApplication<Application>().filesDir, "active_session.json")

    init {
        // SavedStateHandle survives background process death (task switching),
        // but is cleared when the user closes/swipes away the app -> fresh launch drops old image!
        if (savedStateHandle.get<Boolean>(KEY_HAS_SESSION) == true) {
            restoreLastSessionIfAvailable()
        } else {
            clearPersistedSessionFiles()
        }
    }

    private fun clearPersistedSessionFiles() {
        runCatching {
            ImageSplitEngine.getPersistentSourceFile(getApplication()).delete()
            sessionFile.delete()
        }
    }

    companion object {
        private const val KEY_HAS_SESSION = "has_active_session"
    }

    private fun restoreLastSessionIfAvailable() {
        val file = ImageSplitEngine.getPersistentSourceFile(getApplication())
        if (!file.exists() || file.length() <= 0L) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingImage = true) }
            try {
                val restored = withContext(Dispatchers.IO) {
                    val (bmp, dims) = ImageSplitEngine.loadBitmapFromFile(file, maxSide = 2048)
                    val (state, tab) = readSessionJson()
                    Triple(bmp, dims, state to tab)
                }
                // Only restore if no new incoming intent already loaded an image
                if (_uiState.value.previewBitmap == null) {
                    cachedSourceFile = file
                    _uiState.value = EditorUiModel(
                        sourceUri = Uri.fromFile(file),
                        previewBitmap = restored.first,
                        originalWidth = restored.second.first,
                        originalHeight = restored.second.second,
                        isLoadingImage = false,
                        editorState = restored.third.first,
                        activeTab = restored.third.second
                    )
                } else {
                    restored.first.recycle()
                }
            } catch (_: Throwable) {
                _uiState.update { it.copy(isLoadingImage = false) }
            }
        }
    }

    private fun persistSessionAsync(state: EditorState = _uiState.value.editorState, tab: EditorTab = _uiState.value.activeTab) {
        if (cachedSourceFile == null) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val root = JSONObject().apply {
                    put("tab", tab.name)
                    put("cropL", state.cropRect.left.toDouble())
                    put("cropT", state.cropRect.top.toDouble())
                    put("cropR", state.cropRect.right.toDouble())
                    put("cropB", state.cropRect.bottom.toDouble())
                    put("rot90", state.rotation90Steps)
                    put("fineAngle", state.fineAngle.toDouble())
                    put("mirror", state.mirrorHorizontal)
                    put("ratio", state.aspectRatio.name)
                    put("mode", state.splitMode.name)
                    put("orient", state.splitOrientation.name)
                    put("count", state.splitCount)
                    put("divs", JSONArray(state.splitDividers.map { it.toDouble() }))
                    put("matSize", state.matrixGridSize)
                    put("matCols", JSONArray(state.matrixColDividers.map { it.toDouble() }))
                    put("matRows", JSONArray(state.matrixRowDividers.map { it.toDouble() }))
                    put("activeFreeId", state.activeFreeRegionId)
                    put("nextFreeId", state.nextFreeRegionId)
                    val freeArr = JSONArray()
                    state.freeRegions.forEach { r ->
                        freeArr.put(JSONObject().apply {
                            put("id", r.id)
                            put("l", r.rect.left.toDouble())
                            put("t", r.rect.top.toDouble())
                            put("r", r.rect.right.toDouble())
                            put("b", r.rect.bottom.toDouble())
                        })
                    }
                    put("freeRegions", freeArr)
                }
                sessionFile.writeText(root.toString())
            } catch (_: Throwable) {
            }
        }
    }

    private fun readSessionJson(): Pair<EditorState, EditorTab> {
        if (!sessionFile.exists()) return EditorState() to EditorTab.VERTICAL_SPLIT
        return try {
            val j = JSONObject(sessionFile.readText())
            val crop = NormalizedRect(
                j.optDouble("cropL", 0.0).toFloat(),
                j.optDouble("cropT", 0.0).toFloat(),
                j.optDouble("cropR", 1.0).toFloat(),
                j.optDouble("cropB", 1.0).toFloat()
            ).coerceInBounds()
            val divsArr = j.optJSONArray("divs")
            val divs = if (divsArr != null && divsArr.length() > 0) {
                (0 until divsArr.length()).map { divsArr.getDouble(it).toFloat() }
            } else {
                listOf(0.5f)
            }
            val freeArr = j.optJSONArray("freeRegions")
            val frees = if (freeArr != null && freeArr.length() > 0) {
                (0 until freeArr.length()).map { idx ->
                    val o = freeArr.getJSONObject(idx)
                    FreeRegion(
                        id = o.getInt("id"),
                        rect = NormalizedRect(
                            o.getDouble("l").toFloat(),
                            o.getDouble("t").toFloat(),
                            o.getDouble("r").toFloat(),
                            o.getDouble("b").toFloat()
                        ).coerceInBounds()
                    )
                }
            } else {
                EditorState().freeRegions
            }
            val matSize = j.optInt("matSize", 3).coerceIn(2, 5)
            val matColsArr = j.optJSONArray("matCols")
            val matCols = if (matColsArr != null && matColsArr.length() == matSize - 1) {
                (0 until matColsArr.length()).map { matColsArr.getDouble(it).toFloat() }
            } else {
                EditorState.equalDividers(matSize)
            }
            val matRowsArr = j.optJSONArray("matRows")
            val matRows = if (matRowsArr != null && matRowsArr.length() == matSize - 1) {
                (0 until matRowsArr.length()).map { matRowsArr.getDouble(it).toFloat() }
            } else {
                EditorState.equalDividers(matSize)
            }
            val state = EditorState(
                cropRect = crop,
                rotation90Steps = j.optInt("rot90", 0),
                fineAngle = j.optDouble("fineAngle", 0.0).toFloat(),
                mirrorHorizontal = j.optBoolean("mirror", false),
                aspectRatio = runCatching { AspectRatioPreset.valueOf(j.getString("ratio")) }.getOrDefault(AspectRatioPreset.FREE),
                splitMode = runCatching { SplitMode.valueOf(j.getString("mode")) }.getOrDefault(SplitMode.GRID_SPLIT),
                splitOrientation = runCatching { SplitOrientation.valueOf(j.getString("orient")) }.getOrDefault(SplitOrientation.VERTICAL),
                splitCount = j.optInt("count", 2).coerceIn(EditorState.MIN_SPLIT_COUNT, EditorState.MAX_SPLIT_COUNT),
                splitDividers = divs,
                matrixGridSize = matSize,
                matrixColDividers = matCols,
                matrixRowDividers = matRows,
                freeRegions = frees,
                activeFreeRegionId = j.optInt("activeFreeId", frees.first().id),
                nextFreeRegionId = j.optInt("nextFreeId", (frees.maxOfOrNull { it.id } ?: 1) + 1)
            )
            val tab = runCatching { EditorTab.valueOf(j.getString("tab")) }.getOrDefault(EditorTab.VERTICAL_SPLIT)
            state to tab
        } catch (_: Throwable) {
            EditorState() to EditorTab.VERTICAL_SPLIT
        }
    }

    fun loadImage(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingImage = true,
                    loadError = null,
                    showExportSheet = false
                )
            }
            try {
                val (localFile, preview, origDims) = withContext(Dispatchers.IO) {
                    val file = ImageSplitEngine.copyUriToLocalCache(getApplication(), uri)
                    val (bmp, dims) = ImageSplitEngine.loadBitmapFromFile(file, maxSide = 2048)
                    Triple(file, bmp, dims)
                }
                cachedSourceFile = localFile
                savedStateHandle[KEY_HAS_SESSION] = true
                undoStack.clear()
                redoStack.clear()
                recycleExportedSlices()
                _uiState.value = EditorUiModel(
                    sourceUri = uri,
                    previewBitmap = preview,
                    originalWidth = origDims.first,
                    originalHeight = origDims.second,
                    isLoadingImage = false,
                    editorState = EditorState(),
                    activeTab = EditorTab.VERTICAL_SPLIT,
                    canUndo = false,
                    canRedo = false
                )
                persistSessionAsync(EditorState(), EditorTab.VERTICAL_SPLIT)
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoadingImage = false,
                        loadError = t.message ?: "加载图片失败"
                    )
                }
            }
        }
    }

    fun closeImage() {
        undoStack.clear()
        redoStack.clear()
        recycleExportedSlices()
        _uiState.value = EditorUiModel()
    }

    fun selectTab(tab: EditorTab) {
        val current = _uiState.value.editorState
        when (tab) {
            EditorTab.VERTICAL_SPLIT -> {
                if (current.splitMode != SplitMode.GRID_SPLIT || current.splitOrientation != SplitOrientation.VERTICAL) {
                    commitStateChange {
                        it.copy(splitMode = SplitMode.GRID_SPLIT, splitOrientation = SplitOrientation.VERTICAL)
                    }
                }
            }
            EditorTab.HORIZONTAL_SPLIT -> {
                if (current.splitMode != SplitMode.GRID_SPLIT || current.splitOrientation != SplitOrientation.HORIZONTAL) {
                    commitStateChange {
                        it.copy(splitMode = SplitMode.GRID_SPLIT, splitOrientation = SplitOrientation.HORIZONTAL)
                    }
                }
            }
            EditorTab.MATRIX_GRID -> {
                if (current.splitMode != SplitMode.MATRIX_GRID) {
                    commitStateChange { it.copy(splitMode = SplitMode.MATRIX_GRID) }
                }
            }
            EditorTab.FREE_SELECT -> {
                if (current.splitMode != SplitMode.FREE_REGIONS) {
                    commitStateChange { it.copy(splitMode = SplitMode.FREE_REGIONS) }
                }
            }
            EditorTab.RATIO -> {
                if (current.splitMode == SplitMode.FREE_REGIONS) {
                    commitStateChange { it.copy(splitMode = SplitMode.GRID_SPLIT) }
                }
            }
            EditorTab.ROTATE -> Unit
        }
        _uiState.update { it.copy(activeTab = tab) }
        persistSessionAsync(tab = tab)
    }

    fun setComparingOriginal(comparing: Boolean) {
        _uiState.update { it.copy(isComparingOriginal = comparing) }
    }

    // --- Gesture transaction for smooth Undo ---

    fun beginGesture() {
        if (pendingGestureBeforeState == null) {
            pendingGestureBeforeState = _uiState.value.editorState
        }
    }

    fun endGesture() {
        val before = pendingGestureBeforeState ?: return
        pendingGestureBeforeState = null
        val after = _uiState.value.editorState
        if (before != after) {
            pushUndo(before)
            persistSessionAsync(after)
        }
    }

    private fun pushUndo(snapshot: EditorState) {
        if (undoStack.size >= maxHistory) undoStack.removeFirst()
        undoStack.addLast(snapshot)
        redoStack.clear()
        syncHistoryFlags()
    }

    private fun commitStateChange(transform: (EditorState) -> EditorState) {
        val current = _uiState.value.editorState
        val next = transform(current)
        if (next == current) return
        pushUndo(current)
        _uiState.update { it.copy(editorState = next) }
        persistSessionAsync(next)
    }

    private fun updateStateTransient(transform: (EditorState) -> EditorState) {
        _uiState.update { it.copy(editorState = transform(it.editorState)) }
    }

    private fun syncHistoryFlags() {
        _uiState.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val current = _uiState.value.editorState
        val previous = undoStack.removeLast()
        redoStack.addLast(current)
        _uiState.update {
            it.copy(
                editorState = previous,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val current = _uiState.value.editorState
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        _uiState.update {
            it.copy(
                editorState = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    // --- Crop / Rotate / Mirror / Aspect Ratio ---

    fun rotate90() {
        commitStateChange { state ->
            state.copy(
                rotation90Steps = state.rotation90Steps + 1,
                cropRect = NormalizedRect.FULL,
                aspectRatio = if (state.aspectRatio == AspectRatioPreset.FREE) {
                    AspectRatioPreset.FREE
                } else {
                    state.aspectRatio
                }
            )
        }
    }

    fun toggleMirrorHorizontal() {
        commitStateChange { state ->
            val mirroredCrop = NormalizedRect(
                left = 1f - state.cropRect.right,
                top = state.cropRect.top,
                right = 1f - state.cropRect.left,
                bottom = state.cropRect.bottom
            )
            val mirroredFree = state.freeRegions.map { r ->
                r.copy(
                    rect = NormalizedRect(
                        left = 1f - r.rect.right,
                        top = r.rect.top,
                        right = 1f - r.rect.left,
                        bottom = r.rect.bottom
                    )
                )
            }
            state.copy(
                mirrorHorizontal = !state.mirrorHorizontal,
                cropRect = mirroredCrop,
                freeRegions = mirroredFree
            )
        }
    }

    fun updateFineAngleTransient(angle: Float) {
        val snapped = if (abs(angle) < 0.35f) 0f else angle.coerceIn(-45f, 45f)
        updateStateTransient { it.copy(fineAngle = snapped) }
    }

    fun resetFineAngle() {
        commitStateChange { it.copy(fineAngle = 0f) }
    }

    fun applyAspectRatio(preset: AspectRatioPreset) {
        val ui = _uiState.value
        val bmp = ui.previewBitmap ?: return
        val state = ui.editorState
        val normSteps = ((state.rotation90Steps % 4) + 4) % 4
        val swap = normSteps == 1 || normSteps == 3
        val imgW = (if (swap) bmp.height else bmp.width).toFloat().coerceAtLeast(1f)
        val imgH = (if (swap) bmp.width else bmp.height).toFloat().coerceAtLeast(1f)
        val imgAspect = imgW / imgH

        val targetRatio = when (preset) {
            AspectRatioPreset.FREE -> null
            else -> preset.ratio
        }

        commitStateChange { current ->
            val newRect = when (preset) {
                AspectRatioPreset.FREE -> NormalizedRect.FULL
                else -> fitAspectRectCentered(imgAspect, targetRatio!!, current.cropRect)
            }
            val nextMode = if (current.splitMode == SplitMode.FREE_REGIONS) {
                SplitMode.GRID_SPLIT
            } else {
                current.splitMode
            }
            current.copy(
                splitMode = nextMode,
                aspectRatio = preset,
                cropRect = newRect
            )
        }
    }

    private fun fitAspectRectCentered(
        imgAspect: Float,
        targetRatio: Float,
        current: NormalizedRect
    ): NormalizedRect {
        // In normalized coordinates, (w * imgAspect) / h = targetRatio  =>  w / h = targetRatio / imgAspect
        val normRatio = targetRatio / imgAspect
        val maxW: Float
        val maxH: Float
        if (normRatio >= 1f) {
            maxW = 1f
            maxH = (1f / normRatio).coerceIn(0.08f, 1f)
        } else {
            maxH = 1f
            maxW = normRatio.coerceIn(0.08f, 1f)
        }
        val cx = current.centerX.coerceIn(maxW / 2f, 1f - maxW / 2f)
        val cy = current.centerY.coerceIn(maxH / 2f, 1f - maxH / 2f)
        return NormalizedRect(
            left = cx - maxW / 2f,
            top = cy - maxH / 2f,
            right = cx + maxW / 2f,
            bottom = cy + maxH / 2f
        ).coerceInBounds()
    }

    fun commitCropRect(rect: NormalizedRect) {
        commitStateChange { it.copy(cropRect = rect.coerceInBounds()) }
    }

    fun commitDividers(dividers: List<Float>) {
        commitStateChange { it.copy(splitDividers = dividers) }
    }

    fun setMatrixGridSize(size: Int) {
        val safe = size.coerceIn(2, 5)
        val eq = EditorState.equalDividers(safe)
        commitStateChange { state ->
            state.copy(
                splitMode = SplitMode.MATRIX_GRID,
                matrixGridSize = safe,
                matrixColDividers = eq,
                matrixRowDividers = eq
            )
        }
    }

    fun commitMatrixDividers(cols: List<Float>, rows: List<Float>) {
        commitStateChange { it.copy(matrixColDividers = cols, matrixRowDividers = rows) }
    }

    fun equalizeMatrixDividers() {
        commitStateChange { state ->
            val eq = EditorState.equalDividers(state.matrixGridSize)
            state.copy(matrixColDividers = eq, matrixRowDividers = eq)
        }
        showToast("已恢复均分")
    }

    fun commitFreeRegionRect(regionId: Int, newRect: NormalizedRect) {
        commitStateChange { state ->
            val updated = state.freeRegions.map { r ->
                if (r.id == regionId) r.copy(rect = newRect.coerceInBounds()) else r
            }
            state.copy(freeRegions = updated, activeFreeRegionId = regionId)
        }
    }

    fun resetAll() {
        commitStateChange { EditorState() }
        showToast("已还原全部编辑")
    }

    // --- Split Mode (Horizontal / Vertical + Count + Draggable Dividers) ---

    fun setSplitOrientation(orientation: SplitOrientation) {
        commitStateChange { state ->
            state.copy(
                splitMode = SplitMode.GRID_SPLIT,
                splitOrientation = orientation
            )
        }
    }

    fun setSplitCount(count: Int) {
        val safe = count.coerceIn(EditorState.MIN_SPLIT_COUNT, EditorState.MAX_SPLIT_COUNT)
        commitStateChange { state ->
            state.copy(
                splitMode = SplitMode.GRID_SPLIT,
                splitCount = safe,
                splitDividers = EditorState.equalDividers(safe)
            )
        }
    }

    fun equalizeDividers() {
        commitStateChange { state ->
            state.copy(splitDividers = EditorState.equalDividers(state.splitCount))
        }
        showToast("已恢复均分")
    }

    fun updateDividerTransient(dividerIndex: Int, rawValue: Float) {
        updateStateTransient { state ->
            val divs = state.splitDividers.toMutableList()
            if (dividerIndex !in divs.indices) return@updateStateTransient state
            val minGap = 0.06f
            val minVal = if (dividerIndex == 0) minGap else divs[dividerIndex - 1] + minGap
            val maxVal = if (dividerIndex == divs.lastIndex) 1f - minGap else divs[dividerIndex + 1] - minGap
            if (minVal >= maxVal) return@updateStateTransient state

            // Subtle magnetic snap to equal division position
            val equalPos = (dividerIndex + 1).toFloat() / state.splitCount.toFloat()
            val clamped = rawValue.coerceIn(minVal, maxVal)
            val snapped = if (abs(clamped - equalPos) < 0.014f) equalPos else clamped
            divs[dividerIndex] = snapped
            state.copy(splitDividers = divs)
        }
    }

    // --- Free Selection Mode (Up to 10 regions) ---

    fun addFreeRegion() {
        val current = _uiState.value.editorState
        if (current.freeRegions.size >= EditorState.MAX_FREE_REGIONS) {
            showToast("最多可添加 ${EditorState.MAX_FREE_REGIONS} 个自由选区")
            return
        }
        val count = current.freeRegions.size
        // Stagger new regions cleanly so they don't completely hide existing ones
        val col = count % 3
        val row = (count / 3) % 3
        val boxW = 0.42f
        val boxH = 0.34f
        val left = (0.08f + col * 0.24f).coerceIn(0.04f, 1f - boxW - 0.04f)
        val top = (0.08f + row * 0.26f).coerceIn(0.04f, 1f - boxH - 0.04f)
        val newId = current.nextFreeRegionId
        val newRegion = FreeRegion(
            id = newId,
            rect = NormalizedRect(left, top, left + boxW, top + boxH)
        )
        commitStateChange { state ->
            state.copy(
                splitMode = SplitMode.FREE_REGIONS,
                freeRegions = state.freeRegions + newRegion,
                activeFreeRegionId = newId,
                nextFreeRegionId = newId + 1
            )
        }
    }

    fun duplicateActiveFreeRegion() {
        val current = _uiState.value.editorState
        if (current.freeRegions.size >= EditorState.MAX_FREE_REGIONS) {
            showToast("最多可添加 ${EditorState.MAX_FREE_REGIONS} 个自由选区")
            return
        }
        val active = current.freeRegions.find { it.id == current.activeFreeRegionId }
            ?: current.freeRegions.lastOrNull()
            ?: return
        val offset = 0.05f
        val shifted = NormalizedRect(
            left = (active.rect.left + offset).coerceAtMost(1f - active.rect.width),
            top = (active.rect.top + offset).coerceAtMost(1f - active.rect.height),
            right = (active.rect.left + offset).coerceAtMost(1f - active.rect.width) + active.rect.width,
            bottom = (active.rect.top + offset).coerceAtMost(1f - active.rect.height) + active.rect.height
        ).coerceInBounds()
        val newId = current.nextFreeRegionId
        commitStateChange { state ->
            state.copy(
                freeRegions = state.freeRegions + FreeRegion(newId, shifted),
                activeFreeRegionId = newId,
                nextFreeRegionId = newId + 1
            )
        }
    }

    fun deleteActiveFreeRegion() {
        val current = _uiState.value.editorState
        if (current.freeRegions.size <= 1) {
            showToast("至少保留 1 个选区")
            return
        }
        val remaining = current.freeRegions.filterNot { it.id == current.activeFreeRegionId }
        commitStateChange { state ->
            state.copy(
                freeRegions = remaining,
                activeFreeRegionId = remaining.last().id
            )
        }
    }

    fun selectFreeRegion(regionId: Int) {
        _uiState.update { ui ->
            ui.copy(editorState = ui.editorState.copy(activeFreeRegionId = regionId))
        }
    }

    fun updateFreeRegionRectTransient(regionId: Int, newRect: NormalizedRect) {
        updateStateTransient { state ->
            val updated = state.freeRegions.map { r ->
                if (r.id == regionId) r.copy(rect = newRect.coerceInBounds()) else r
            }
            state.copy(freeRegions = updated, activeFreeRegionId = regionId)
        }
    }

    // --- Export, Save & Share ---

    fun prepareExport() {
        val file = cachedSourceFile ?: return
        val stateSnapshot = _uiState.value.editorState
        viewModelScope.launch {
            recycleExportedSlices()
            _uiState.update {
                it.copy(
                    isExporting = true,
                    exportedSlices = emptyList(),
                    selectedSliceIndices = emptySet(),
                    showExportSheet = true
                )
            }
            try {
                val slices = withContext(Dispatchers.Default) {
                    val (fullBitmap, _) = ImageSplitEngine.loadBitmapFromFile(
                        file,
                        maxSide = 4096
                    )
                    val out = ImageSplitEngine.renderSlices(fullBitmap, stateSnapshot)
                    fullBitmap.recycle()
                    out
                }
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportedSlices = slices,
                        selectedSliceIndices = slices.map { s -> s.index }.toSet()
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        showExportSheet = false,
                        statusToast = "切分失败：${t.message ?: "未知错误"}"
                    )
                }
            }
        }
    }

    fun dismissExportSheet() {
        _uiState.update { it.copy(showExportSheet = false) }
    }

    fun toggleSliceSelection(index: Int) {
        _uiState.update { ui ->
            val next = ui.selectedSliceIndices.toMutableSet()
            if (index in next) next.remove(index) else next.add(index)
            ui.copy(selectedSliceIndices = next)
        }
    }

    fun toggleSelectAllSlices() {
        _uiState.update { ui ->
            val allIndices = ui.exportedSlices.map { it.index }.toSet()
            val next = if (ui.selectedSliceIndices.size == allIndices.size) {
                emptySet()
            } else {
                allIndices
            }
            ui.copy(selectedSliceIndices = next)
        }
    }

    fun saveSelectedSlices() {
        val selected = getSelectedSlices()
        if (selected.isEmpty()) {
            showToast("请先选择至少一张图片")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val count = withContext(Dispatchers.IO) {
                ImageSplitEngine.saveSlicesToGallery(getApplication(), selected)
            }
            _uiState.update {
                it.copy(
                    isExporting = false,
                    statusToast = if (count > 0) "已保存 $count 张图片到相册/MiSplit" else "保存失败"
                )
            }
        }
    }

    fun buildShareIntent(shareAll: Boolean, onIntentReady: (Intent) -> Unit) {
        val target = if (shareAll) _uiState.value.exportedSlices else getSelectedSlices()
        if (target.isEmpty()) {
            showToast("请先选择要分享的图片")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            try {
                val uris = withContext(Dispatchers.IO) {
                    ImageSplitEngine.prepareShareUris(getApplication(), target)
                }
                val intent = if (uris.size == 1) {
                    Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, uris.first())
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                } else {
                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "image/jpeg"
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                _uiState.update { it.copy(isExporting = false) }
                onIntentReady(Intent.createChooser(intent, "分享 ${uris.size} 张切分图片"))
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        statusToast = "分享准备失败：${t.message}"
                    )
                }
            }
        }
    }

    private fun getSelectedSlices() =
        _uiState.value.exportedSlices.filter { it.index in _uiState.value.selectedSliceIndices }

    fun showToast(msg: String) {
        _uiState.update { it.copy(statusToast = msg) }
    }

    fun consumeToast() {
        _uiState.update { it.copy(statusToast = null) }
    }

    private fun recycleExportedSlices() {
        _uiState.value.exportedSlices.forEach { slice ->
            if (!slice.bitmap.isRecycled) slice.bitmap.recycle()
        }
    }

    override fun onCleared() {
        super.onCleared()
        recycleExportedSlices()
        val bmp = _uiState.value.previewBitmap
        if (bmp != null && !bmp.isRecycled) bmp.recycle()
    }
}
