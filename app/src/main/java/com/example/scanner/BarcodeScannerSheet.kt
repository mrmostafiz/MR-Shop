package com.example.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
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
import com.example.ui.theme.BrandYellow
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.NavyInk
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.ProfitEmerald
import com.example.utils.LocalAppStrings
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

@OptIn(ExperimentalGetImage::class)
@Composable
fun BarcodeScannerDialog(
    onBarcodeScanned: (String) -> Unit,
    onDismiss: () -> Unit,
    continuousScanDefault: Boolean = false,
    allowContinuousToggle: Boolean = false,
    cartItemCount: Int = 0,
    cartTotalFormatted: String? = null,
    lastScanFeedback: Pair<Boolean, String>? = null,
    onContinuousModeChanged: (Boolean) -> Unit = {}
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
    val lastDetectedRef = remember { AtomicReference("" to 0L) }
    val currentContinuousMode by rememberUpdatedState(continuousMode)
    val currentOnBarcodeScanned by rememberUpdatedState(onBarcodeScanned)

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

    // Continuous center autofocus pulse so close-up 1D barcodes stay razor-sharp
    LaunchedEffect(boundCamera, previewViewRef) {
        val cam = boundCamera ?: return@LaunchedEffect
        val pv = previewViewRef ?: return@LaunchedEffect
        cam.cameraControl.setLinearZoom(linearZoom)
        while (true) {
            runCatching {
                val width = pv.width.takeIf { it > 0 }?.toFloat() ?: 100f
                val height = pv.height.takeIf { it > 0 }?.toFloat() ?: 100f
                val centerPoint = pv.meteringPointFactory.createPoint(width * 0.5f, height * 0.5f)
                val action = FocusMeteringAction.Builder(
                    centerPoint,
                    FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                )
                    .setAutoCancelDuration(2, TimeUnit.SECONDS)
                    .build()
                cam.cameraControl.startFocusAndMetering(action)
            }
            delay(2500L)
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
                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                .build()
            cam.cameraControl.startFocusAndMetering(action)
        }
    }

    fun applyZoom(newZoom: Float) {
        val clamped = newZoom.coerceIn(0f, 1f)
        linearZoom = clamped
        runCatching { boundCamera?.cameraControl?.setLinearZoom(clamped) }
    }

    fun cleanRawBarcode(raw: String): String {
        return raw.replace(Regex("[\\u0000-\\u0009\\u000B\\u000C\\u000E-\\u001C\\u001E-\\u001F\\u007F]"), "")
            .trim()
    }

    fun submitManualCode() {
        val trimmed = cleanRawBarcode(manualCode)
        if (trimmed.isNotEmpty()) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            reticleFlashActive = true
            currentOnBarcodeScanned(trimmed)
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
                        val barcodeScanner = remember {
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
                                .build()
                            BarcodeScanning.getClient(options)
                        }

                        DisposableEffect(lifecycleOwner) {
                            onDispose {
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
                                        val cameraProvider = cameraProviderFuture.get()
                                        cameraProviderRef = cameraProvider

                                        val hdResolutionSelector = ResolutionSelector.Builder()
                                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                                            .setResolutionStrategy(
                                                ResolutionStrategy(
                                                    Size(1280, 720),
                                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                                )
                                            )
                                            .build()

                                        val preview = Preview.Builder()
                                            .setResolutionSelector(hdResolutionSelector)
                                            .build()
                                            .also {
                                                it.surfaceProvider = previewView.surfaceProvider
                                            }
                                        val analyzer = ImageAnalysis.Builder()
                                            .setResolutionSelector(hdResolutionSelector)
                                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                            .build()
                                        analyzer.setAnalyzer(analysisExecutor) { imageProxy ->
                                            val mediaImage = imageProxy.image
                                            if (mediaImage != null && (currentContinuousMode || !scannedSingleFlag.get())) {
                                                val inputImage = InputImage.fromMediaImage(
                                                    mediaImage,
                                                    imageProxy.imageInfo.rotationDegrees
                                                )
                                                barcodeScanner.process(inputImage)
                                                    .addOnSuccessListener { barcodes ->
                                                        val value = barcodes
                                                            .asSequence()
                                                            .mapNotNull { it.rawValue }
                                                            .map { cleanRawBarcode(it) }
                                                            .firstOrNull { it.isNotEmpty() }
                                                        if (!value.isNullOrBlank()) {
                                                            if (currentContinuousMode) {
                                                                val now = System.currentTimeMillis()
                                                                val (prevCode, prevAt) = lastDetectedRef.get()
                                                                val sameWithinCooldown =
                                                                    prevCode == value && (now - prevAt) < 1400L
                                                                if (!sameWithinCooldown &&
                                                                    lastDetectedRef.compareAndSet(prevCode to prevAt, value to now)
                                                                ) {
                                                                    previewView.post {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                        reticleFlashActive = true
                                                                        currentOnBarcodeScanned(value)
                                                                    }
                                                                }
                                                            } else if (scannedSingleFlag.compareAndSet(false, true)) {
                                                                previewView.post {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    reticleFlashActive = true
                                                                    currentOnBarcodeScanned(value)
                                                                }
                                                                // Allow retry if dialog stays open (e.g. validation warning)
                                                                previewView.postDelayed({
                                                                    scannedSingleFlag.set(false)
                                                                }, 1500L)
                                                            }
                                                        }
                                                    }
                                                    .addOnCompleteListener {
                                                        imageProxy.close()
                                                    }
                                            } else {
                                                imageProxy.close()
                                            }
                                        }

                                        cameraProvider.unbindAll()
                                        boundCamera = cameraProvider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            analyzer
                                        )
                                        cameraInitError = null
                                    } catch (e: Exception) {
                                        cameraInitError = e.message ?: strings.cameraInitErrorMsg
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
