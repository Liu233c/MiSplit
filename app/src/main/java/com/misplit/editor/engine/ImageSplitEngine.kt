package com.misplit.editor.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.misplit.editor.model.EditorState
import com.misplit.editor.model.NormalizedRect
import com.misplit.editor.model.SliceOutput
import com.misplit.editor.model.SplitMode
import com.misplit.editor.model.SplitOrientation
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

object ImageSplitEngine {

    /**
     * Computes the minimum scale needed when rotating a rectangle of (w x h) by [angleDeg]
     * so that the rotated image still completely fills the original rectangle with zero black corners.
     * Matches Xiaomi Gallery Editor's auto-zoom behavior on fine rotation!
     */
    fun computeInscribedScale(width: Float, height: Float, angleDeg: Float): Float {
        if (width <= 0f || height <= 0f) return 1f
        val rad = Math.toRadians(abs(angleDeg).toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val scaleX = c + (height / width) * s
        val scaleY = c + (width / height) * s
        return max(scaleX, scaleY).coerceAtLeast(1f)
    }

    /**
     * Copies an incoming content/file URI once into persistent app filesDir so preview decoding,
     * EXIF reading, full-res export, and background restoration survive MIUI/HyperOS cache cleanup.
     */
    fun getPersistentSourceFile(context: Context): File =
        File(context.filesDir, "active_source_image.tmp")

    fun copyUriToLocalCache(context: Context, uri: Uri): File {
        val target = getPersistentSourceFile(context)
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: (if (uri.scheme == "file" && uri.path != null) File(uri.path!!).inputStream() else null)
            ?: error("无法读取图片")

        inputStream.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output, bufferSize = 32 * 1024)
            }
        }
        if (!target.exists() || target.length() <= 0L) {
            error("图片内容为空")
        }
        return target
    }

    /**
     * Loads a bitmap from a local [file], applying EXIF orientation and optional downsampling to [maxSide].
     */
    fun loadBitmapFromFile(
        file: File,
        maxSide: Int
    ): Pair<Bitmap, Pair<Int, Int>> {
        val path = file.absolutePath
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, boundsOpts)

        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) error("无法解析图片尺寸，可能是不支持的格式")

        var sampleSize = 1
        val longest = max(rawW, rawH)
        while (longest / sampleSize > maxSide) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(path, decodeOpts)
            ?: error("解码图片失败")

        val exifOrientation = try {
            ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Throwable) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val oriented = applyExifOrientation(decoded, exifOrientation)
        val swapped = exifOrientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            exifOrientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            exifOrientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            exifOrientation == ExifInterface.ORIENTATION_TRANSVERSE
        val origDims = if (swapped) rawH to rawW else rawW to rawH
        return oriented to origDims
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        val result = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (result != bitmap) bitmap.recycle()
        return result
    }

    /**
     * Produces the transformed full-resolution bitmap (mirror -> 90° steps -> fine angle with inscribed scale),
     * then slices it according to [state] into high-resolution [SliceOutput] bitmaps.
     */
    fun renderSlices(sourceBitmap: Bitmap, state: EditorState): List<SliceOutput> {
        val transformed = renderTransformedBitmap(sourceBitmap, state)
        val tw = transformed.width
        val th = transformed.height

        val sliceRects: List<NormalizedRect> = when (state.splitMode) {
            SplitMode.GRID_SPLIT -> computeGridSliceRects(state)
            SplitMode.MATRIX_GRID -> computeMatrixSliceRects(state)
            SplitMode.FREE_REGIONS -> state.freeRegions.map { it.rect }
        }

        val outputs = sliceRects.mapIndexed { idx, norm ->
            val left = (norm.left * tw).roundToInt().coerceIn(0, tw - 1)
            val top = (norm.top * th).roundToInt().coerceIn(0, th - 1)
            val right = (norm.right * tw).roundToInt().coerceIn(left + 1, tw)
            val bottom = (norm.bottom * th).roundToInt().coerceIn(top + 1, th)
            val w = (right - left).coerceAtLeast(1)
            val h = (bottom - top).coerceAtLeast(1)
            val sliceBmp = Bitmap.createBitmap(transformed, left, top, w, h)
            SliceOutput(
                index = idx + 1,
                bitmap = sliceBmp,
                width = w,
                height = h
            )
        }

        if (transformed != sourceBitmap) {
            transformed.recycle()
        }
        return outputs
    }

    private fun renderTransformedBitmap(source: Bitmap, state: EditorState): Bitmap {
        val normSteps = ((state.rotation90Steps % 4) + 4) % 4
        val swapDims = normSteps == 1 || normSteps == 3
        val outW = if (swapDims) source.height else source.width
        val outH = if (swapDims) source.width else source.height

        if (normSteps == 0 && !state.mirrorHorizontal && abs(state.fineAngle) < 0.01f) {
            return source
        }

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val matrix = Matrix()
        matrix.postTranslate(-source.width / 2f, -source.height / 2f)
        if (state.mirrorHorizontal) {
            matrix.postScale(-1f, 1f)
        }
        val totalAngle = normSteps * 90f + state.fineAngle
        matrix.postRotate(totalAngle)
        val autoScale = computeInscribedScale(outW.toFloat(), outH.toFloat(), state.fineAngle)
        matrix.postScale(autoScale, autoScale)
        matrix.postTranslate(outW / 2f, outH / 2f)

        canvas.drawBitmap(source, matrix, paint)
        return out
    }

    fun computeMatrixSliceRects(state: EditorState): List<NormalizedRect> {
        val crop = state.cropRect
        val colCuts = listOf(0f) + state.matrixColDividers.sorted() + listOf(1f)
        val rowCuts = listOf(0f) + state.matrixRowDividers.sorted() + listOf(1f)
        val result = ArrayList<NormalizedRect>((colCuts.size - 1) * (rowCuts.size - 1))
        for (r in 0 until rowCuts.size - 1) {
            val top = crop.top + crop.height * rowCuts[r]
            val bottom = crop.top + crop.height * rowCuts[r + 1]
            for (c in 0 until colCuts.size - 1) {
                val left = crop.left + crop.width * colCuts[c]
                val right = crop.left + crop.width * colCuts[c + 1]
                result.add(NormalizedRect(left, top, right, bottom))
            }
        }
        return result
    }

    fun computeGridSliceRects(state: EditorState): List<NormalizedRect> {
        val crop = state.cropRect
        val cuts = (listOf(0f) + state.splitDividers.sorted() + listOf(1f))
        return (0 until cuts.size - 1).map { i ->
            val start = cuts[i]
            val end = cuts[i + 1]
            when (state.splitOrientation) {
                SplitOrientation.HORIZONTAL -> NormalizedRect(
                    left = crop.left + crop.width * start,
                    top = crop.top,
                    right = crop.left + crop.width * end,
                    bottom = crop.bottom
                )
                SplitOrientation.VERTICAL -> NormalizedRect(
                    left = crop.left,
                    top = crop.top + crop.height * start,
                    right = crop.right,
                    bottom = crop.top + crop.height * end
                )
            }
        }
    }

    /**
     * Saves selected slices to MediaStore under Pictures/MiSplit so they immediately appear in Xiaomi Gallery.
     */
    fun saveSlicesToGallery(context: Context, slices: List<SliceOutput>): Int {
        val resolver = context.contentResolver
        val timestamp = System.currentTimeMillis()
        var savedCount = 0

        for (slice in slices) {
            val fileName = "MiSplit_${timestamp}_${slice.index}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MiSplit")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: continue
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    slice.bitmap.compress(Bitmap.CompressFormat.JPEG, 96, out)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                savedCount++
            } catch (_: Throwable) {
                resolver.delete(uri, null, null)
            }
        }
        return savedCount
    }

    /**
     * Writes selected slices into cache and returns FileProvider content URIs ready for ACTION_SEND / ACTION_SEND_MULTIPLE.
     */
    fun prepareShareUris(context: Context, slices: List<SliceOutput>): ArrayList<Uri> {
        val dir = File(context.cacheDir, "shared_slices").apply {
            if (exists()) {
                listFiles()?.forEach { it.delete() }
            } else {
                mkdirs()
            }
        }
        val timestamp = System.currentTimeMillis()
        val uris = ArrayList<Uri>()
        val authority = "${context.packageName}.fileprovider"

        for (slice in slices) {
            val file = File(dir, "MiSplit_${timestamp}_${slice.index}.jpg")
            FileOutputStream(file).use { out ->
                slice.bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            uris.add(FileProvider.getUriForFile(context, authority, file))
        }
        return uris
    }
}
