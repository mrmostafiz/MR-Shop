package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Downsamples and JPEG/PNG-compresses user-picked product/receipt/shop images into app-private storage
 * or compact data URLs for cross-device sync, and generates cached ZXing QR bitmaps.
 */
object ImageCompressionHelper {

    private const val AVATAR_MAX_DATA_URL_CHARS = 14_000
    private const val LOGO_MAX_DATA_URL_CHARS = 22_000
    private val avatarCache = object : LruCache<String, ImageBitmap>(64) {}
    private val logoBitmapCache = object : LruCache<String, Bitmap>(8) {}
    private val qrBitmapCache = object : LruCache<String, Bitmap>(24) {}

    internal fun dataUrlCacheKey(dataUrl: String): String =
        "${dataUrl.length}:${dataUrl.hashCode()}:${dataUrl.takeLast(16)}"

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
            val decoded = decodeSampledBitmap(context, sourceUri, targetMaxSide = 256)
            try {
                encodeBitmapToCompactAvatarDataUrl(decoded)
            } finally {
                decoded.recycle()
            }
        }
    }

    suspend fun compressUriToLogoDataUrl(
        context: Context,
        sourceUri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val decoded = decodeSampledBitmap(context, sourceUri, targetMaxSide = 320)
            try {
                val sizes = listOf(220, 160, 128)
                var lastDataUrl = ""
                for (maxDim in sizes) {
                    val scaled = scaleDownIfNeeded(decoded, maxDim)
                    try {
                        // Try crisp PNG first (preserves transparent shop logos)
                        val pngOut = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
                        val pngUrl = "data:image/png;base64,${Base64.encodeToString(pngOut.toByteArray(), Base64.NO_WRAP)}"
                        if (pngUrl.length <= LOGO_MAX_DATA_URL_CHARS) {
                            return@runCatching pngUrl
                        }
                        lastDataUrl = pngUrl

                        // Composite onto white for compact JPEG fallback
                        val whiteBg = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
                        try {
                            val c = android.graphics.Canvas(whiteBg)
                            c.drawColor(AndroidColor.WHITE)
                            c.drawBitmap(scaled, 0f, 0f, null)
                            for (quality in listOf(84, 70, 56, 42)) {
                                val jpgOut = ByteArrayOutputStream()
                                whiteBg.compress(Bitmap.CompressFormat.JPEG, quality, jpgOut)
                                val jpgUrl = "data:image/jpeg;base64,${Base64.encodeToString(jpgOut.toByteArray(), Base64.NO_WRAP)}"
                                lastDataUrl = jpgUrl
                                if (jpgUrl.length <= LOGO_MAX_DATA_URL_CHARS) {
                                    return@runCatching jpgUrl
                                }
                            }
                        } finally {
                            whiteBg.recycle()
                        }
                    } finally {
                        if (scaled !== decoded) scaled.recycle()
                    }
                }
                lastDataUrl
            } finally {
                decoded.recycle()
            }
        }
    }

    private fun decodeSampledBitmap(context: Context, sourceUri: Uri, targetMaxSide: Int): Bitmap {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOpts)
        } ?: throw IllegalStateException("Unable to read selected image")

        var sampleSize = 1
        val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        if (maxSide > targetMaxSide) {
            while ((maxSide / sampleSize) > targetMaxSide * 2) {
                sampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return resolver.openInputStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: throw IllegalStateException("Failed to decode image")
    }

    suspend fun compressBitmapToAvatarDataUrl(bitmap: Bitmap): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                encodeBitmapToCompactAvatarDataUrl(bitmap)
            }
        }

    fun decodeAvatarBitmapCached(photoData: String): ImageBitmap? {
        if (photoData.isBlank()) return null
        val cacheKey = dataUrlCacheKey(photoData)
        avatarCache.get(cacheKey)?.let { return it }

        val bmp = decodeBitmapFromDataUrl(photoData) ?: return null
        val imageBmp = bmp.asImageBitmap()
        avatarCache.put(cacheKey, imageBmp)
        return imageBmp
    }

    fun decodeBitmapFromDataUrl(dataUrl: String): Bitmap? {
        if (!dataUrl.startsWith("data:image/")) return null
        val rawBase64 = dataUrl.substringAfter("base64,", "").ifBlank { return null }
        val bytes = runCatching { Base64.decode(rawBase64, Base64.DEFAULT) }.getOrNull() ?: return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    fun loadBitmapFromUriOrDataUrl(context: Context, source: String): Bitmap? {
        if (source.isBlank()) return null
        if (source.startsWith("data:image/")) {
            val cacheKey = dataUrlCacheKey(source)
            logoBitmapCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return cached
            }
            val decoded = decodeBitmapFromDataUrl(source) ?: return null
            logoBitmapCache.put(cacheKey, decoded)
            return decoded
        }
        return runCatching {
            val uri = Uri.parse(source)
            if (uri.scheme == "file" && uri.path != null) {
                BitmapFactory.decodeFile(uri.path)
            } else {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }
        }.getOrNull()
    }

    fun generateQrBitmap(content: String, sizePx: Int = 256): Bitmap? {
        val clean = content.trim()
        if (clean.isEmpty()) return null
        val cacheKey = "${sizePx}::$clean"
        qrBitmapCache.get(cacheKey)?.let { return it }
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(clean, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val w = matrix.width
            val h = matrix.height
            val pixels = IntArray(w * h)
            val dark = AndroidColor.parseColor("#0D2B5C")
            val white = AndroidColor.WHITE
            for (y in 0 until h) {
                val rowOffset = y * w
                for (x in 0 until w) {
                    pixels[rowOffset + x] = if (matrix.get(x, y)) dark else white
                }
            }
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.setPixels(pixels, 0, w, 0, 0, w, h)
            qrBitmapCache.put(cacheKey, bmp)
            bmp
        }.getOrNull()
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
