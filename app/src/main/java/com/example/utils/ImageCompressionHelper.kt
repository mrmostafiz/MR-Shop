package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Downsamples and JPEG-compresses user-picked product/receipt/shop images into app-private storage
 * so low-end devices never hold multi-megabyte bitmaps or break Drive/backup size limits.
 */
object ImageCompressionHelper {

    suspend fun compressAndStoreImage(
        context: Context,
        sourceUri: Uri,
        subDir: String = "media",
        maxDimensionPx: Int = 720,
        jpegQuality: Int = 78
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            } ?: throw IllegalStateException("Unable to read selected image")

            var sampleSize = 1
            val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            if (maxSide > maxDimensionPx) {
                while ((maxSide / sampleSize) > maxDimensionPx * 2) {
                    sampleSize *= 2
                }
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = resolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: throw IllegalStateException("Failed to decode image")

            val scaled = scaleDownIfNeeded(decoded, maxDimensionPx)
            val targetDir = File(context.filesDir, subDir).apply { mkdirs() }
            val outFile = File(targetDir, "img_${UUID.randomUUID()}.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, fos)
                fos.flush()
            }
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()

            Uri.fromFile(outFile).toString()
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / w.toFloat(), maxDim.toFloat() / h.toFloat())
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
