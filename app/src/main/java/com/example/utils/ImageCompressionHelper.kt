package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Downsamples and JPEG-compresses user-picked product/receipt/shop images into app-private storage,
 * and encodes Tally Khata customer avatars as compact JPEG data URLs (<= 14 KB) for cross-device sync.
 */
object ImageCompressionHelper {

    private const val AVATAR_MAX_DATA_URL_CHARS = 14_000
    private val avatarCache = object : LruCache<Int, ImageBitmap>(64) {}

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

    suspend fun compressUriToAvatarDataUrl(
        context: Context,
        sourceUri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            } ?: throw IllegalStateException("Unable to read selected image")

            var sampleSize = 1
            val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            if (maxSide > 256) {
                while ((maxSide / sampleSize) > 384) {
                    sampleSize *= 2
                }
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: throw IllegalStateException("Failed to decode image")

            try {
                encodeBitmapToCompactAvatarDataUrl(decoded)
            } finally {
                decoded.recycle()
            }
        }
    }

    suspend fun compressBitmapToAvatarDataUrl(bitmap: Bitmap): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                encodeBitmapToCompactAvatarDataUrl(bitmap)
            }
        }

    fun decodeAvatarBitmapCached(photoData: String): ImageBitmap? {
        if (photoData.isBlank()) return null
        val cacheKey = photoData.hashCode()
        avatarCache.get(cacheKey)?.let { return it }

        val rawBase64 = photoData.substringAfter("base64,", "").ifBlank { return null }
        val bytes = runCatching { Base64.decode(rawBase64, Base64.DEFAULT) }.getOrNull() ?: return null
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val imageBmp = bmp.asImageBitmap()
        avatarCache.put(cacheKey, imageBmp)
        return imageBmp
    }

    private fun encodeBitmapToCompactAvatarDataUrl(source: Bitmap): String {
        val side = minOf(source.width, source.height).coerceAtLeast(1)
        val x = ((source.width - side) / 2).coerceAtLeast(0)
        val y = ((source.height - side) / 2).coerceAtLeast(0)
        val cropped = if (source.width != source.height) {
            Bitmap.createBitmap(source, x, y, side, side)
        } else {
            source
        }

        val targetSizes = listOf(
            192 to listOf(74, 58, 42, 30),
            144 to listOf(56, 40, 28)
        )

        var lastEncoded = ""
        try {
            for ((dim, qualities) in targetSizes) {
                val scaled = if (cropped.width != dim || cropped.height != dim) {
                    Bitmap.createScaledBitmap(cropped, dim, dim, true)
                } else {
                    cropped
                }
                try {
                    for (quality in qualities) {
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        val dataUrl = "data:image/jpeg;base64,$b64"
                        lastEncoded = dataUrl
                        if (dataUrl.length <= AVATAR_MAX_DATA_URL_CHARS) {
                            return dataUrl
                        }
                    }
                } finally {
                    if (scaled !== cropped && scaled !== source) scaled.recycle()
                }
            }
        } finally {
            if (cropped !== source) cropped.recycle()
        }
        return lastEncoded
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
