package com.example.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.example.domain.models.PosCartItem
import com.example.ui.theme.BrandYellow
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.NavyInk
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.ProfitEmerald
import com.example.utils.CurrencyFormatter
import com.example.utils.LocalAppStrings
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.ZoomSuggestionOptions
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat as ZxingFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

private fun isOneDimRetailFormat(format: Int): Boolean = when (format) {
    Barcode.FORMAT_EAN_13,
    Barcode.FORMAT_EAN_8,
    Barcode.FORMAT_UPC_A,
    Barcode.FORMAT_UPC_E,
    Barcode.FORMAT_CODE_128,
    Barcode.FORMAT_CODE_39,
    Barcode.FORMAT_CODE_93,
    Barcode.FORMAT_ITF,
    Barcode.FORMAT_CODABAR -> true
    else -> false
}

private fun cleanRawBarcodeValue(raw: String): String {
    return raw.replace(Regex("[\\u0000-\\u0009\\u000B\\u000C\\u000E-\\u001C\\u001E-\\u001F\\u007F]"), "")
        .trim()
}

private fun sortAndExtractBarcodeCandidates(
    barcodes: List<Barcode>,
    imageWidth: Int,
    imageHeight: Int
): List<String> {
    if (barcodes.isEmpty()) return emptyList()
    val cx = imageWidth / 2f
    val cy = imageHeight / 2f
    return barcodes
        .mapNotNull { b ->
            val value = b.rawValue?.let(::cleanRawBarcodeValue)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val isUrl = value.startsWith("http://", ignoreCase = true) ||
                value.startsWith("https://", ignoreCase = true)
            val is1d = isOneDimRetailFormat(b.format)
            val box = b.boundingBox
            val distSq = if (box != null) {
                val dx = box.centerX() - cx
                val dy = box.centerY() - cy
                dx * dx + dy * dy
            } else {
                Float.MAX_VALUE / 2f
            }
            Triple(value, Pair(if (isUrl) 1 else 0, if (is1d) 0 else 1), distSq)
        }
        .sortedWith(
            compareBy<Triple<String, Pair<Int, Int>, Float>>(
                { it.second.first }, // Non-URL first
                { it.second.second }, // 1D retail barcodes before QR promos
                { it.third } // Closer to center reticle
            )
        )
        .map { it.first }
        .distinct()
}

private class ZxingScratchBuffers {
    private var cropBuf = ByteArray(0)
    private var rotatedBuf = ByteArray(0)

    fun ensureCrop(size: Int): ByteArray {
        if (cropBuf.size != size) cropBuf = ByteArray(size)
        return cropBuf
    }

    fun ensureRotated(size: Int): ByteArray {
        if (rotatedBuf.size != size) rotatedBuf = ByteArray(size)
        return rotatedBuf
    }
}

private fun decodeWithZxingFallback(
    mediaImage: Image,
    reader: MultiFormatReader,
    tryRotated: Boolean,
    buffers: ZxingScratchBuffers
): String? {
    val yPlane = mediaImage.planes.firstOrNull() ?: return null
    val width = mediaImage.width
    val height = mediaImage.height
    if (width < 64 || height < 64) return null

    // Crop central 76% x 58% matching visual reticle so curved/low-contrast labels decode faster
    val cropW = ((width * 0.76f).roundToInt()).coerceIn(64, width)
    val cropH = ((height * 0.58f).roundToInt()).coerceIn(64, height)
    val left = ((width - cropW) / 2).coerceAtLeast(0)
    val top = ((height - cropH) / 2).coerceAtLeast(0)

    val rowStride = yPlane.rowStride
    val pixelStride = yPlane.pixelStride
    val buffer = yPlane.buffer.duplicate()
    buffer.rewind()

    val yCrop = buffers.ensureCrop(cropW * cropH)
    if (pixelStride == 1) {
        for (row in 0 until cropH) {
            buffer.position((top + row) * rowStride + left)
            buffer.get(yCrop, row * cropW, cropW)
        }
    } else {
        for (row in 0 until cropH) {
            val rowBase = (top + row) * rowStride + left * pixelStride
            val outBase = row * cropW
            for (col in 0 until cropW) {
                yCrop[outBase + col] = buffer.get(rowBase + col * pixelStride)
            }
        }
    }

    fun tryDecode(yuv: ByteArray, w: Int, h: Int): String? {
        val source = PlanarYUVLuminanceSource(yuv, w, h, 0, 0, w, h, false)
        val hybrid = runCatching {
            reader.reset()
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))?.text
        }.getOrNull()?.let(::cleanRawBarcodeValue)?.takeIf { it.isNotEmpty() }
        if (hybrid != null) return hybrid

        return runCatching {
            reader.reset()
            reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source)))?.text
        }.getOrNull()?.let(::cleanRawBarcodeValue)?.takeIf { it.isNotEmpty() }
    }

    tryDecode(yCrop, cropW, cropH)?.let { return it }

    if (tryRotated) {
        val rotated = buffers.ensureRotated(cropW * cropH)
        for (y in 0 until cropH) {
            val rowStart = y * cropW
            val targetCol = cropH - 1 - y
            for (x in 0 until cropW) {
                rotated[x * cropH + targetCol] = yCrop[rowStart + x]
            }
        }
        return tryDecode(rotated, cropH, cropW)
    }
    return null
}

@OptIn(ExperimentalGetImage::class, ExperimentalCamera2Interop::class)
@Composable
fun BarcodeScannerDialog(
    onBarcodeScanned: (String) -> Unit,
    onDismiss: () -> Unit,
    continuousScanDefault: Boolean = false,
    allowContinuousToggle: Boolean = false,
    cartItemCount: Int = 0,
    cartTotalFormatted: String? = null,
    cartItems: List<PosCartItem> = emptyList(),
    lastScanFeedback: Pair<Boolean, String>? = null,
    onContinuousModeChanged: (Boolean) -> Unit = {},
    onBarcodesDetected: ((List<String>) -> Unit)? = null
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var torchEnabled by remember { mutableStateOf(false) }
    var continuousMode by remember { mutableStateOf(continuousScanDefault) }
    var manualCode by remember { mutableStateOf("") }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var cameraInitError by remember { mutableStateOf<String?>(null) }
    var reticleFlashActive by remember { mutableStateOf(false) }
    var linearZoom by remember { mutableFloatStateOf(0f) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }

    val scannedSingleFlag = remember { AtomicBoolean(false) }
    val emptyFrameCount = remember { AtomicInteger(0) }
    val recentCodeDispatches = remember { ConcurrentHashMap<String, Long>() }
    val currentContinuousMode by rememberUpdatedState(continuousMode)
    val currentOnBarcodeScanned by rememberUpdatedState(onBarcodeScanned)
    val currentOnBarcodesDetected by rememberUpdatedState(onBarcodesDetected)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        onContinuousModeChanged(continuousMode)
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(reticleFlashActive) {
        if (reticleFlashActive) {
            delay(450L)
            reticleFlashActive = false
        }
    }

    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            delay(900L)
            focusTapOffset = null
        }
    }

    // One initial center AF lock ~450ms after bind; Camera2 CONTINUOUS_PICTURE keeps it razor sharp without hunting
    LaunchedEffect(boundCamera, previewViewRef) {
        val cam = boundCamera ?: return@LaunchedEffect
        val pv = previewViewRef ?: return@LaunchedEffect
        cam.cameraControl.setLinearZoom(linearZoom)
        delay(450L)
        runCatching {
            val width = pv.width.takeIf { it > 0 }?.toFloat() ?: 100f
            val height = pv.height.takeIf { it > 0 }?.toFloat() ?: 100f
            val centerPoint = pv.meteringPointFactory.createPoint(width * 0.5f, height * 0.5f)
            val action = FocusMeteringAction.Builder(
                centerPoint,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
            )
                .setAutoCancelDuration(4, TimeUnit.SECONDS)
                .build()
            cam.cameraControl.startFocusAndMetering(action)
        }
    }

    fun triggerTapFocus(offset: Offset) {
        val cam = boundCamera ?: return
        val pv = previewViewRef ?: return
        focusTapOffset = offset
        runCatching {
            val pt = pv.meteringPointFactory.createPoint(offset.x, offset.y)
            val action = FocusMeteringAction.Builder(
                pt,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
            )
                .setAutoCancelDuration(4, TimeUnit.SECONDS)
                .build()
            cam.cameraControl.startFocusAndMetering(action)
        }
    }

    fun applyZoom(newZoom: Float) {
        val clamped = newZoom.coerceIn(0f, 1f)
        linearZoom = clamped
        runCatching { boundCamera?.cameraControl?.setLinearZoom(clamped) }
    }

    fun cleanRawBarcode(raw: String): String = cleanRawBarcodeValue(raw)

    fun dispatchDetectedCandidates(candidates: List<String>, previewView: PreviewView) {
        val cleanList = candidates.map(::cleanRawBarcodeValue).filter { it.isNotEmpty() }.distinct()
        if (cleanList.isEmpty()) return

        fun invokeCallbacks() {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            reticleFlashActive = true
            val multi = currentOnBarcodesDetected
            if (multi != null) {
                multi(cleanList)
            } else {
                currentOnBarcodeScanned(cleanList.first())
            }
        }

        if (currentContinuousMode) {
            val now = System.currentTimeMillis()
            recentCodeDispatches.entries.removeIf { (_, ts) -> now - ts > 3200L }
            val hasFreshCandidate = cleanList.any { code ->
                val prevTs = recentCodeDispatches[code] ?: 0L
                now - prevTs >= 1400L
            }
            if (hasFreshCandidate) {
                cleanList.forEach { recentCodeDispatches[it] = now }
                previewView.post { invokeCallbacks() }
            }
        } else if (scannedSingleFlag.compareAndSet(false, true)) {
            previewView.post { invokeCallbacks() }
            previewView.postDelayed({
                scannedSingleFlag.set(false)
            }, 1500L)
        }
    }

    fun submitManualCode() {
        val trimmed = cleanRawBarcode(manualCode)
        if (trimmed.isNotEmpty()) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            reticleFlashActive = true
            val multi = currentOnBarcodesDetected
            if (multi != null) {
                multi(listOf(trimmed))
            } else {
                currentOnBarcodeScanned(trimmed)
            }
            manualCode = ""
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top bar with Notch/Status bar inset padding
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xD90D2B5C))
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = BrandYellow
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.scanBarcode,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (allowContinuousToggle) {
                            FilterChip(
                                selected = continuousMode,
                                onClick = {
                                    val next = !continuousMode
                                    continuousMode = next
                                    scannedSingleFlag.set(false)
                                    recentCodeDispatches.clear()
                                    onContinuousModeChanged(next)
                                },
                                label = {
                                    Text(
                                        strings.continuousScanLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BrandYellow,
                                    selectedLabelColor = NavyInk,
                                    containerColor = Color(0x33FFFFFF),
                                    labelColor = Color.White
                                ),
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .testTag("scanner_continuous_toggle")
                            )
                        }
                        if (hasCameraPermission) {
                            IconButton(
                                onClick = {
                                    torchEnabled = !torchEnabled
                                    boundCamera?.cameraControl?.enableTorch(torchEnabled)
                                },
                                modifier = Modifier.testTag("scanner_flash_button")
                            ) {
                                Icon(
                                    imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                    contentDescription = "Flash",
                                    tint = if (torchEnabled) BrandYellow else Color.White
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("scanner_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = strings.close,
                                tint = Color.White
                            )
                        }
                    }
                }

                // Camera Preview or Permission / Error State
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(hasCameraPermission) {
                            if (!hasCameraPermission) return@pointerInput
                            detectTapGestures { offset ->
                                triggerTapFocus(offset)
                            }
                        }
                        .pointerInput(hasCameraPermission) {
                            if (!hasCameraPermission) return@pointerInput
                            detectTransformGestures { _, _, zoomChange, _ ->
                                if (zoomChange != 1f) {
                                    applyZoom(linearZoom + (zoomChange - 1f) * 0.55f)
                                }
                            }
                        }
                ) {
                    if (hasCameraPermission) {
                        val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
                        val zxingBuffers = remember { ZxingScratchBuffers() }
                        val zxingReader = remember {
                            MultiFormatReader().apply {
                                setHints(
                                    mapOf(
                                        DecodeHintType.TRY_HARDER to true,
                                        DecodeHintType.POSSIBLE_FORMATS to listOf(
                                            ZxingFormat.EAN_13,
                                            ZxingFormat.EAN_8,
                                            ZxingFormat.UPC_A,
                                            ZxingFormat.UPC_E,
                                            ZxingFormat.CODE_128,
                                            ZxingFormat.CODE_39,
                                            ZxingFormat.CODE_93,
                                            ZxingFormat.ITF,
                                            ZxingFormat.CODABAR,
                                            ZxingFormat.QR_CODE,
                                            ZxingFormat.DATA_MATRIX
                                        )
                                    )
                                )
                            }
                        }
                        val barcodeScanner = remember {
                            val zoomOptions = ZoomSuggestionOptions.Builder { suggestedRatio ->
                                val cam = boundCamera
                                val pv = previewViewRef
                                if (cam != null && pv != null && linearZoom < 0.05f && suggestedRatio > 1.15f) {
                                    val maxR = cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 3.0f
                                    val target = suggestedRatio.coerceIn(1.0f, minOf(3.0f, maxR))
                                    pv.post {
                                        runCatching { cam.cameraControl.setZoomRatio(target) }
                                    }
                                    true
                                } else {
                                    false
                                }
                            }.setMaxSupportedZoomRatio(3.0f).build()

                            val options = BarcodeScannerOptions.Builder()
                                .setBarcodeFormats(
                                    Barcode.FORMAT_EAN_13,
                                    Barcode.FORMAT_EAN_8,
                                    Barcode.FORMAT_UPC_A,
                                    Barcode.FORMAT_UPC_E,
                                    Barcode.FORMAT_CODE_128,
                                    Barcode.FORMAT_CODE_39,
                                    Barcode.FORMAT_CODE_93,
                                    Barcode.FORMAT_ITF,
                                    Barcode.FORMAT_CODABAR,
                                    Barcode.FORMAT_QR_CODE,
                                    Barcode.FORMAT_DATA_MATRIX,
                                    Barcode.FORMAT_PDF417,
                                    Barcode.FORMAT_AZTEC
                                )
                                .setZoomSuggestionOptions(zoomOptions)
                                .build()
                            BarcodeScanning.getClient(options)
                        }

                        val isDisposed = remember { AtomicBoolean(false) }

                        DisposableEffect(lifecycleOwner) {
                            onDispose {
                                isDisposed.set(true)
                                runCatching { boundCamera?.cameraControl?.enableTorch(false) }
                                runCatching { cameraProviderRef?.unbindAll() }
                                runCatching { barcodeScanner.close() }
                                analysisExecutor.shutdown()
                            }
                        }

                        AndroidView(
                            factory = { ctx ->
                                val previewView = PreviewView(ctx).apply {
                                    implementationMode = PreviewView.ImplementationMode.PERFORMANCE
                                    scaleType = PreviewView.ScaleType.FILL_CENTER
                                }
                                previewViewRef = previewView
                                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                                cameraProviderFuture.addListener({
                                    try {
                                        if (isDisposed.get()) return@addListener
                                        val cameraProvider = cameraProviderFuture.get()
                                        if (isDisposed.get()) return@addListener
                                        cameraProviderRef = cameraProvider

                                        val previewResolutionSelector = ResolutionSelector.Builder()
                                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                                            .setResolutionStrategy(
                                                ResolutionStrategy(
                                                    Size(1920, 1080),
                                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                                                )
                                            )
                                            .build()

                                        val analysisResolutionSelector = ResolutionSelector.Builder()
                                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                                            .setResolutionStrategy(
                                                ResolutionStrategy(
                                                    Size(1280, 720),
                                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                                                )
                                            )
                                            .build()

                                        val previewBuilder = Preview.Builder()
                                            .setResolutionSelector(previewResolutionSelector)
                                        Camera2Interop.Extender(previewBuilder)
                                            .setCaptureRequestOption(
                                                CaptureRequest.CONTROL_AF_MODE,
                                                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                                            )
                                            .setCaptureRequestOption(
                                                CaptureRequest.CONTROL_AE_MODE,
                                                CaptureRequest.CONTROL_AE_MODE_ON
                                            )
                                        val preview = previewBuilder.build().also {
                                            it.surfaceProvider = previewView.surfaceProvider
                                        }

                                        val analyzerBuilder = ImageAnalysis.Builder()
                                            .setResolutionSelector(analysisResolutionSelector)
                                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        Camera2Interop.Extender(analyzerBuilder)
                                            .setCaptureRequestOption(
                                                CaptureRequest.CONTROL_AF_MODE,
                                                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                                            )
                                            .setCaptureRequestOption(
                                                CaptureRequest.CONTROL_AE_MODE,
                                                CaptureRequest.CONTROL_AE_MODE_ON
                                            )
                                        val analyzer = analyzerBuilder.build()

                                        analyzer.setAnalyzer(analysisExecutor) { imageProxy ->
                                            try {
                                                if (isDisposed.get()) return@setAnalyzer
                                                val mediaImage = imageProxy.image
                                                if (mediaImage != null && (currentContinuousMode || !scannedSingleFlag.get())) {
                                                    val inputImage = InputImage.fromMediaImage(
                                                        mediaImage,
                                                        imageProxy.imageInfo.rotationDegrees
                                                    )
                                                    val mlBarcodes = runCatching {
                                                        Tasks.await(
                                                            barcodeScanner.process(inputImage),
                                                            1200,
                                                            TimeUnit.MILLISECONDS
                                                        )
                                                    }.getOrNull().orEmpty()

                                                    val mlCandidates = sortAndExtractBarcodeCandidates(
                                                        mlBarcodes,
                                                        mediaImage.width,
                                                        mediaImage.height
                                                    )
                                                    if (mlCandidates.isNotEmpty()) {
                                                        dispatchDetectedCandidates(mlCandidates, previewView)
                                                    } else if (!isDisposed.get()) {
                                                        val n = emptyFrameCount.incrementAndGet()
                                                        if (n % 2 == 0) {
                                                            val zxingCode = decodeWithZxingFallback(
                                                                mediaImage = mediaImage,
                                                                reader = zxingReader,
                                                                tryRotated = (n % 4 == 0),
                                                                buffers = zxingBuffers
                                                            )
                                                            if (!zxingCode.isNullOrBlank()) {
                                                                dispatchDetectedCandidates(listOf(zxingCode), previewView)
                                                            }
                                                        }
                                                    }
                                                }
                                            } finally {
                                                imageProxy.close()
                                            }
                                        }

                                        cameraProvider.unbindAll()
                                        if (isDisposed.get()) return@addListener
                                        boundCamera = cameraProvider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            analyzer
                                        )
                                        cameraInitError = null
                                    } catch (e: Exception) {
                                        if (!isDisposed.get()) {
                                            cameraInitError = e.message ?: strings.cameraInitErrorMsg
                                        }
                                    }
                                }, ContextCompat.getMainExecutor(ctx))
                                previewView
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Tap-to-focus visual ring
                        focusTapOffset?.let { tap ->
                            val ringHalfPx = with(density) { 28.dp.toPx() }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .offset {
                                        IntOffset(
                                            (tap.x - ringHalfPx).roundToInt(),
                                            (tap.y - ringHalfPx).roundToInt()
                                        )
                                    }
                                    .size(56.dp)
                                    .border(2.dp, BrandYellow, CircleShape)
                            )
                        }

                        // Scan reticle overlay (wider aspect works great for both 1D barcodes & QR codes)
                        Box(
                            modifier = Modifier
                                .size(270.dp, 185.dp)
                                .border(
                                    width = if (reticleFlashActive) 4.dp else 2.5.dp,
                                    color = if (reticleFlashActive) ProfitEmerald else BrandYellow,
                                    shape = RoundedCornerShape(18.dp)
                                )
                        )

                        // Zoom + Hint + Live Feedback Overlay
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val presets = listOf(0f to "1x", 0.35f to "1.5x", 0.65f to "2x")
                                presets.forEach { (presetZoom, label) ->
                                    val selected = kotlin.math.abs(linearZoom - presetZoom) < 0.14f
                                    FilterChip(
                                        selected = selected,
                                        onClick = { applyZoom(presetZoom) },
                                        label = {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BrandYellow,
                                            selectedLabelColor = NavyInk,
                                            containerColor = Color(0x99000000),
                                            labelColor = Color.White
                                        )
                                    )
                                }
                            }

                            if (cameraInitError != null) {
                                Surface(
                                    color = ExpenseCoral.copy(alpha = 0.92f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = strings.cameraInitErrorMsg,
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            } else if (lastScanFeedback != null) {
                                val (isSuccess, msg) = lastScanFeedback
                                Surface(
                                    color = if (isSuccess) ProfitEmerald.copy(alpha = 0.94f) else ExpenseCoral.copy(alpha = 0.94f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("scanner_feedback_banner")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = msg,
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    color = Color(0xAA000000),
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = strings.scanReadyHint,
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                        Text(
                                            text = strings.tapToFocusHint,
                                            color = Color.White.copy(alpha = 0.78f),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(
                                text = strings.cameraPermissionRationale,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                Text(strings.grantPermission)
                            }
                        }
                    }
                }

                // Manual barcode/QR entry fallback + Quick View Cart action
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(12.dp)
                    ) {
                        if (continuousMode && cartItemCount > 0) {
                            if (cartItems.isNotEmpty()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    LazyColumn(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 104.dp)
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        items(
                                            items = cartItems.asReversed(),
                                            key = { it.product.id }
                                        ) { cartLine ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = cartLine.product.name,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "×${cartLine.quantity}  •  ${CurrencyFormatter.formatBdt(cartLine.lineTotal)}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = PrimaryBlue
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Button(
                                onClick = onDismiss,
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("scanner_view_cart_button")
                            ) {
                                Icon(Icons.Default.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                val summarySuffix = if (!cartTotalFormatted.isNullOrBlank()) {
                                    " ($cartItemCount • $cartTotalFormatted)"
                                } else {
                                    " ($cartItemCount)"
                                }
                                Text("${strings.doneAndViewCart}$summarySuffix", fontWeight = FontWeight.Bold)
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = manualCode,
                                onValueChange = { manualCode = it },
                                placeholder = { Text(strings.manualBarcodeHint) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { submitManualCode() }),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("manual_barcode_input")
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { submitManualCode() },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("manual_barcode_submit")
                            ) {
                                Text(strings.confirm)
                            }
                        }
                    }
                }
            }
        }
    }
}
