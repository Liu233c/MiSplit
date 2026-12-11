package com.misplit.editor

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.misplit.editor.ui.components.CropSplitCanvas
import com.misplit.editor.ui.components.EditorBottomPanel
import com.misplit.editor.ui.components.EditorTopBar
import com.misplit.editor.ui.components.ExportSheetDialog
import com.misplit.editor.ui.components.HomeScreen
import com.misplit.editor.ui.theme.MiFolme
import com.misplit.editor.ui.theme.MiSplitTheme
import com.misplit.editor.viewmodel.EditorViewModel
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MainActivity : ComponentActivity() {

    private val viewModel: EditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        super.onCreate(savedInstanceState)

        handleIncomingIntent(intent)

        setContent {
            val isDark = isSystemInDarkTheme()
            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }
            MiSplitTheme(darkTheme = isDark) {
                MiSplitApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val imageUri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW, Intent.ACTION_EDIT -> intent.data
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("image/") == true) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_STREAM)
                    }
                } else {
                    null
                }
            }
            else -> null
        }
        if (imageUri != null) {
            viewModel.loadImage(imageUri)
        }
    }
}

@Composable
private fun MiSplitApp(viewModel: EditorViewModel) {
    val context = LocalContext.current
    val ui by viewModel.uiState.collectAsState()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.loadImage(uri)
        }
    }

    val openImagePicker = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    LaunchedEffect(ui.statusToast) {
        val msg = ui.statusToast
        if (msg != null) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.consumeToast()
        }
    }
    LaunchedEffect(ui.loadError) {
        val err = ui.loadError
        if (err != null) {
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background)
    ) {
        val bmp = ui.previewBitmap
        if (bmp == null) {
            HomeScreen(onAddImageClick = openImagePicker)
        } else {
            val state = ui.editorState

            Scaffold(
                containerColor = MiuixTheme.colorScheme.background,
                topBar = {
                    EditorTopBar(
                        canUndo = ui.canUndo,
                        canRedo = ui.canRedo,
                        isComparing = ui.isComparingOriginal,
                        onPickAnotherImage = openImagePicker,
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onCompareChange = viewModel::setComparingOriginal,
                        onExport = viewModel::prepareExport
                    )
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
                    ) {
                        CropSplitCanvas(
                            bitmap = bmp,
                            originalWidth = ui.originalWidth,
                            originalHeight = ui.originalHeight,
                            state = state,
                            isComparingOriginal = ui.isComparingOriginal,
                            onCommitCropRect = viewModel::commitCropRect,
                            onCommitDividers = viewModel::commitDividers,
                            onCommitMatrixDividers = viewModel::commitMatrixDividers,
                            onSelectFreeRegion = viewModel::selectFreeRegion,
                            onCommitFreeRegion = viewModel::commitFreeRegionRect
                        )

                        this@Column.AnimatedVisibility(
                            visible = ui.isComparingOriginal,
                            enter = fadeIn(MiFolme.uiSpring()),
                            exit = fadeOut(MiFolme.uiSpring()),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))
                                    .padding(horizontal = 14.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "原图对比",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    EditorBottomPanel(
                        state = state,
                        activeTab = ui.activeTab,
                        onSelectTab = viewModel::selectTab,
                        onMirror = viewModel::toggleMirrorHorizontal,
                        onRotate90 = viewModel::rotate90,
                        onResetAll = viewModel::resetAll,
                        onSplitCountChange = viewModel::setSplitCount,
                        onEqualizeDividers = viewModel::equalizeDividers,
                        onMatrixGridSizeChange = viewModel::setMatrixGridSize,
                        onEqualizeMatrixDividers = viewModel::equalizeMatrixDividers,
                        onAddFreeRegion = viewModel::addFreeRegion,
                        onDuplicateFreeRegion = viewModel::duplicateActiveFreeRegion,
                        onDeleteFreeRegion = viewModel::deleteActiveFreeRegion,
                        onSelectFreeRegion = viewModel::selectFreeRegion,
                        onFineAngleChange = viewModel::updateFineAngleTransient,
                        onFineAngleDragStart = viewModel::beginGesture,
                        onFineAngleDragEnd = viewModel::endGesture,
                        onAspectRatioSelect = viewModel::applyAspectRatio
                    )
                }
            }
        }

        // Fullscreen loading indicator only when loading a source image (export loading happens inside the sheet!)
        AnimatedVisibility(
            visible = ui.isLoadingImage || (ui.isExporting && !ui.showExportSheet),
            enter = fadeIn(MiFolme.uiSpring()),
            exit = fadeOut(MiFolme.uiSpring())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MiuixTheme.colorScheme.windowDimming),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier.size(88.dp),
                    cornerRadius = 20.dp,
                    insideMargin = PaddingValues(0.dp),
                    colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        InfiniteProgressIndicator(
                            color = MiuixTheme.colorScheme.onSurfaceContainer
                        )
                    }
                }
            }
        }

        // Export sheet opens immediately on tap and shows an in-sheet spinner while slicing
        ExportSheetDialog(
            show = ui.showExportSheet,
            slices = ui.exportedSlices,
            selectedIndices = ui.selectedSliceIndices,
            isBusy = ui.isExporting,
            onToggleSelect = viewModel::toggleSliceSelection,
            onToggleSelectAll = viewModel::toggleSelectAllSlices,
            onSaveSelected = viewModel::saveSelectedSlices,
            onShareSelected = {
                viewModel.buildShareIntent(shareAll = false) { chooser ->
                    context.startActivity(chooser)
                }
            },
            onShareAll = {
                viewModel.buildShareIntent(shareAll = true) { chooser ->
                    context.startActivity(chooser)
                }
            },
            onDismiss = viewModel::dismissExportSheet
        )
    }
}
