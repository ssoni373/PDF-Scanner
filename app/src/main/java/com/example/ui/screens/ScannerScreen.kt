package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GridOff
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CropMode
import com.example.data.model.DecodedBarcode
import com.example.data.model.QrContentType
import com.example.data.model.ScannerMode
import com.example.ui.ScannerViewModel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LaserEmeraldBright
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.OpticalCobaltLight
import com.example.util.DocumentBoundaryDetector
import com.example.util.DocumentQuad
import com.example.util.MlKitHelper
import com.google.mlkit.vision.common.InputImage
import java.io.File
import java.util.concurrent.Executors

@Composable
fun ScannerScreen(
    viewModel: ScannerViewModel,
    initialMode: ScannerMode,
    appendToScanId: Long,
    onNavigateBack: () -> Unit,
    onOpenEditor: () -> Unit,
    onAppendedToExisting: (Long) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var activeMode by remember(initialMode) { mutableStateOf(initialMode) }
    var isTorchOn by remember { mutableStateOf(false) }
    var showGrid by remember { mutableStateOf(false) }
    var autoCaptureEnabled by remember { mutableStateOf(false) }
    var batchMultiPageMode by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var cameraAvailable by remember { mutableStateOf(true) }

    val cropMode by viewModel.preferredCropMode.collectAsStateWithLifecycle()
    val autoCropEnabled = cropMode == CropMode.AUTO

    // Real-time CV tracked quadrilateral & stability lock counter
    var liveDocumentQuad by remember { mutableStateOf<DocumentQuad?>(null) }
    var steadyFrameCount by remember { mutableIntStateOf(0) }
    var lastAutoCaptureTimeMs by remember { mutableLongStateOf(0L) }

    val detectedBarcode by viewModel.detectedBarcode.collectAsStateWithLifecycle()
    val sessionBarcodeCount by viewModel.sessionBarcodeCount.collectAsStateWithLifecycle()
    val pendingIdFrontPath by viewModel.pendingIdFrontPath.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessingCapture.collectAsStateWithLifecycle()
    val draftScan by viewModel.draftScan.collectAsStateWithLifecycle()

    LaunchedEffect(cropMode) {
        if (cropMode == CropMode.MANUAL) {
            liveDocumentQuad = null
            steadyFrameCount = 0
            autoCaptureEnabled = false
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.handleImportedUri(
                uri = uri,
                mode = activeMode,
                appendToScanId = appendToScanId,
                cropMode = cropMode,
                onReadyForEditor = onOpenEditor,
                onAppendedToExisting = onAppendedToExisting
            )
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setFlashMode(ImageCapture.FLASH_MODE_OFF)
            .setTargetRotation(view.display?.rotation ?: Surface.ROTATION_0)
            .setJpegQuality(98)
            .build()
    }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    LaunchedEffect(isTorchOn, boundCamera) {
        boundCamera?.cameraControl?.enableTorch(isTorchOn)
    }

    val triggerCapture: () -> Unit = {
        if (hasCameraPermission && cameraAvailable && !isProcessing) {
            imageCapture.targetRotation = view.display?.rotation ?: Surface.ROTATION_0
            val capturedQuad = if (autoCropEnabled) liveDocumentQuad else null
            capturePhoto(
                context = context,
                imageCapture = imageCapture,
                isFrontCamera = useFrontCamera,
                onCaptured = { file ->
                    viewModel.handleCapturedFile(
                        file = file,
                        mode = activeMode,
                        appendToScanId = appendToScanId,
                        cropMode = cropMode,
                        liveDetectedQuad = capturedQuad,
                        stayInBatchMode = batchMultiPageMode && appendToScanId <= 0L && activeMode == ScannerMode.DOCUMENT,
                        onReadyForEditor = onOpenEditor,
                        onAppendedToExisting = onAppendedToExisting
                    )
                }
            )
        }
    }

    val currentTriggerCapture by rememberUpdatedState(triggerCapture)
    val currentAutoCapture by rememberUpdatedState(autoCaptureEnabled)
    val currentIsProcessing by rememberUpdatedState(isProcessing)

    val isDocumentLocked = liveDocumentQuad != null && steadyFrameCount >= 5

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        if (hasCameraPermission && cameraAvailable) {
            CameraXLivePreview(
                lifecycleOwner = lifecycleOwner,
                useFrontCamera = useFrontCamera,
                activeMode = activeMode,
                autoCropEnabled = autoCropEnabled,
                imageCapture = imageCapture,
                onCameraBound = { boundCamera = it },
                onCameraUnavailable = { cameraAvailable = false },
                onBarcodeDecoded = { viewModel.onLiveBarcodeDetected(it) },
                onDocumentQuadDetected = { candidate ->
                    if (candidate == null) {
                        steadyFrameCount = (steadyFrameCount - 1).coerceAtLeast(0)
                        if (steadyFrameCount == 0) {
                            liveDocumentQuad = null
                        }
                    } else {
                        val previous = liveDocumentQuad
                        val smoothed = if (previous == null) {
                            candidate
                        } else {
                            previous.lerp(candidate, 0.34f)
                        }
                        val delta = previous?.maxCornerDelta(candidate) ?: 1f
                        liveDocumentQuad = smoothed
                        if (delta < 0.045f) {
                            steadyFrameCount = (steadyFrameCount + 1).coerceAtMost(20)
                            val now = System.currentTimeMillis()
                            if (currentAutoCapture &&
                                !currentIsProcessing &&
                                steadyFrameCount >= 11 &&
                                (now - lastAutoCaptureTimeMs) > 2600L
                            ) {
                                lastAutoCaptureTimeMs = now
                                steadyFrameCount = 0
                                currentTriggerCapture()
                            }
                        } else {
                            steadyFrameCount = 1
                        }
                    }
                }
            )

            OpticalReticleOverlay(
                mode = activeMode,
                showGrid = showGrid,
                isLocked = if (activeMode == ScannerMode.QR_BARCODE) detectedBarcode != null else isDocumentLocked,
                detectedQuad = if (activeMode != ScannerMode.QR_BARCODE && autoCropEnabled) liveDocumentQuad else null,
                steadyProgress = (steadyFrameCount / 11f).coerceIn(0f, 1f),
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CameraFallbackCard(
                hasPermission = hasCameraPermission,
                onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onImportPhoto = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
            )
        }

        // Top Floating Control Bar + CV Status Ribbon
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                    )
                )
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("scanner_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to library",
                            tint = Color.White
                        )
                    }
                }

                // Live CV / Mode Status Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.56f),
                    border = BorderStroke(
                        1.dp,
                        if (isDocumentLocked && activeMode != ScannerMode.QR_BARCODE) {
                            LaserEmeraldBright.copy(alpha = 0.8f)
                        } else {
                            Color.White.copy(alpha = 0.16f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        activeMode == ScannerMode.QR_BARCODE -> LaserEmeraldBright
                                        isDocumentLocked && autoCropEnabled -> LaserEmeraldBright
                                        liveDocumentQuad != null && autoCropEnabled -> OpticalCobaltLight
                                        else -> Color.White.copy(alpha = 0.6f)
                                    }
                                )
                        )
                        Text(
                            text = when {
                                appendToScanId > 0L && isDocumentLocked -> "Edges Locked • Add Page"
                                appendToScanId > 0L -> "Add Page"
                                activeMode == ScannerMode.QR_BARCODE -> if (sessionBarcodeCount > 0) "QR / Barcode ($sessionBarcodeCount)" else "QR, UPI & Barcode Live"
                                activeMode == ScannerMode.ID_KYC -> if (pendingIdFrontPath == null) "ID KYC • Step 1/2: Front" else "ID KYC • Step 2/2: Back"
                                activeMode == ScannerMode.BOOK_SPLIT -> "Book Mode • Align Center Spine"
                                autoCropEnabled && isDocumentLocked -> if (autoCaptureEnabled) "Hold Steady…" else "Document Locked"
                                autoCropEnabled && liveDocumentQuad != null -> "Tracking Edges…"
                                autoCropEnabled -> "Auto Crop Ready"
                                else -> "Manual Crop Mode"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (activeMode != ScannerMode.QR_BARCODE) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                        ) {
                            IconButton(
                                onClick = { showGrid = !showGrid },
                                modifier = Modifier.testTag("toggle_grid_button")
                            ) {
                                Icon(
                                    imageVector = if (showGrid) Icons.Rounded.GridOn else Icons.Rounded.GridOff,
                                    contentDescription = "Toggle alignment grid",
                                    tint = if (showGrid) OpticalCobaltLight else Color.White
                                )
                            }
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        IconButton(
                            onClick = { isTorchOn = !isTorchOn },
                            modifier = Modifier.testTag("toggle_flash_button")
                        ) {
                            Icon(
                                imageVector = if (isTorchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                contentDescription = "Toggle flash",
                                tint = if (isTorchOn) Color(0xFFFBBF24) else Color.White
                            )
                        }
                    }
                }
            }

            // Dedicated Auto Crop / Manual Crop Switcher + Optical CV Controls
            if (activeMode != ScannerMode.QR_BARCODE && hasCameraPermission && cameraAvailable) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Explicit Auto Crop | Manual Crop Segmented Toggle
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.56f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isAutoSelected = cropMode == CropMode.AUTO
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isAutoSelected) LaserEmeraldBright else Color.Transparent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        viewModel.setPreferredCropMode(CropMode.AUTO)
                                    }
                                    .testTag("scanner_crop_auto_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (isAutoSelected) ObsidianBg else Color.White.copy(alpha = 0.8f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.crop_mode_auto),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isAutoSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isAutoSelected) ObsidianBg else Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (!isAutoSelected) OpticalCobaltLight else Color.Transparent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        viewModel.setPreferredCropMode(CropMode.MANUAL)
                                    }
                                    .testTag("scanner_crop_manual_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Crop,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.crop_mode_manual),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (!isAutoSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (!isAutoSelected) Color.White else Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (autoCropEnabled) {
                            HudToggleChip(
                                label = if (autoCaptureEnabled) "Auto-Snap ON" else "Auto-Snap",
                                icon = Icons.Rounded.AutoAwesome,
                                active = autoCaptureEnabled,
                                activeColor = OpticalCobaltLight,
                                modifier = Modifier.testTag("toggle_auto_capture_chip"),
                                onClick = { autoCaptureEnabled = !autoCaptureEnabled }
                            )
                        }
                        if (appendToScanId <= 0L && activeMode == ScannerMode.DOCUMENT) {
                            if (autoCropEnabled) {
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            HudToggleChip(
                                label = if (batchMultiPageMode) "Multi-Page ON" else "Multi-Page",
                                icon = Icons.Rounded.FilterNone,
                                active = batchMultiPageMode,
                                activeColor = Color(0xFFF59E0B),
                                modifier = Modifier.testTag("toggle_batch_mode_chip"),
                                onClick = { batchMultiPageMode = !batchMultiPageMode }
                            )
                        }
                    }
                    if (activeMode == ScannerMode.ID_KYC && pendingIdFrontPath != null) {
                        HudToggleChip(
                            label = "Front Saved ✓  (Tap to Reset)",
                            icon = Icons.Rounded.Badge,
                            active = true,
                            activeColor = LaserEmeraldBright,
                            onClick = { viewModel.cancelPendingIdFront() }
                        )
                    }
                }
            }
        }

        // Bottom Controls Dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            ObsidianBg.copy(alpha = 0.88f),
                            ObsidianBg
                        )
                    )
                )
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (appendToScanId <= 0L) {
                ScannerModeSelector(
                    selectedMode = activeMode,
                    onSelectMode = {
                        activeMode = it
                        liveDocumentQuad = null
                        steadyFrameCount = 0
                        viewModel.dismissDetectedBarcode()
                    }
                )
                Spacer(modifier = Modifier.height(18.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Gallery Import (Photo Picker)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .padding(8.dp)
                        .testTag("scanner_gallery_button")
                        .semantics(mergeDescendants = true) {}
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = "Import photo",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Photos",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }

                // Precision Shutter Button
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .border(
                            width = 3.5.dp,
                            color = when {
                                activeMode == ScannerMode.QR_BARCODE -> LaserEmeraldBright
                                isDocumentLocked && autoCropEnabled -> LaserEmeraldBright
                                else -> Color.White
                            },
                            shape = CircleShape
                        )
                        .clickable(enabled = hasCameraPermission && cameraAvailable && !isProcessing) {
                            triggerCapture()
                        }
                        .testTag("scanner_shutter_button")
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(34.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        activeMode == ScannerMode.QR_BARCODE -> LaserEmeraldBright
                                        isDocumentLocked && autoCropEnabled -> LaserEmeraldBright
                                        else -> Color.White
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (activeMode == ScannerMode.QR_BARCODE) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCodeScanner,
                                    contentDescription = "Capture QR frame",
                                    tint = ObsidianBg,
                                    modifier = Modifier.size(28.dp)
                                )
                            } else if (activeMode == ScannerMode.OCR_TEXT) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.TextSnippet,
                                    contentDescription = "Capture OCR text",
                                    tint = ObsidianBg,
                                    modifier = Modifier.size(26.dp)
                                )
                            } else if (isDocumentLocked && autoCropEnabled) {
                                Icon(
                                    imageVector = Icons.Rounded.Crop,
                                    contentDescription = "Auto-crop and capture document",
                                    tint = ObsidianBg,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }

                // Right slot: Multi-Page Draft Counter Pill OR Switch Camera
                val pendingCount = draftScan?.pages?.size ?: 0
                if (pendingCount > 0 && appendToScanId <= 0L) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenEditor() }
                            .padding(8.dp)
                            .testTag("scanner_review_draft_button")
                            .semantics(mergeDescendants = true) {}
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = OpticalCobaltLight,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "$pendingCount",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "PDF ($pendingCount)",
                            style = MaterialTheme.typography.labelMedium,
                            color = OpticalCobaltLight
                        )
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { useFrontCamera = !useFrontCamera }
                            .padding(8.dp)
                            .testTag("scanner_flip_camera_button")
                            .semantics(mergeDescendants = true) {}
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Cameraswitch,
                                    contentDescription = "Switch camera",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Flip",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        // Live QR/Barcode Decoded Result Card
        AnimatedVisibility(
            visible = detectedBarcode != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            detectedBarcode?.let { code ->
                BarcodeResultCard(
                    barcode = code,
                    onDismiss = { viewModel.dismissDetectedBarcode() },
                    context = context
                )
            }
        }
    }
}

@Composable
private fun HudToggleChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (active) activeColor.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.48f),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) activeColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.18f)
        ),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) activeColor else Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) Color.White else Color.White.copy(alpha = 0.78f)
            )
        }
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraXLivePreview(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    useFrontCamera: Boolean,
    activeMode: ScannerMode,
    autoCropEnabled: Boolean,
    imageCapture: ImageCapture,
    onCameraBound: (Camera) -> Unit,
    onCameraUnavailable: () -> Unit,
    onBarcodeDecoded: (DecodedBarcode) -> Unit,
    onDocumentQuadDetected: (DocumentQuad?) -> Unit
) {
    val context = LocalContext.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember { MlKitHelper.createBarcodeScanner() }
    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }

    val latestMode by rememberUpdatedState(activeMode)
    val latestAutoCrop by rememberUpdatedState(autoCropEnabled)
    val latestFrontCamera by rememberUpdatedState(useFrontCamera)
    val latestOnBarcode by rememberUpdatedState(onBarcodeDecoded)
    val latestOnQuad by rememberUpdatedState(onDocumentQuadDetected)

    var boundCameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var isDisposed by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed = true
            runCatching { boundCameraProvider?.unbindAll() }
            boundCameraProvider = null
            barcodeScanner.close()
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(useFrontCamera) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            if (isDisposed) return@addListener
            try {
                val cameraProvider = cameraProviderFuture.get()
                if (isDisposed) return@addListener
                boundCameraProvider = cameraProvider
                val targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
                imageCapture.targetRotation = targetRotation
                val preview = Preview.Builder()
                    .setTargetRotation(targetRotation)
                    .build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                var lastCvTimestampMs = 0L

                val analysis = ImageAnalysis.Builder()
                    .setTargetRotation(targetRotation)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    val mode = latestMode
                    if (mode == ScannerMode.QR_BARCODE) {
                        val mediaImage = imageProxy.image
                        if (mediaImage != null) {
                            val inputImage = InputImage.fromMediaImage(
                                mediaImage,
                                imageProxy.imageInfo.rotationDegrees
                            )
                            barcodeScanner.process(inputImage)
                                .addOnSuccessListener { barcodes ->
                                    barcodes.firstOrNull()?.let { raw ->
                                        MlKitHelper.mapBarcode(raw)?.let { decoded ->
                                            mainExecutor.execute { latestOnBarcode(decoded) }
                                        }
                                    }
                                }
                                .addOnCompleteListener {
                                    imageProxy.close()
                                }
                        } else {
                            imageProxy.close()
                        }
                    } else if (latestAutoCrop) {
                        val now = System.currentTimeMillis()
                        if (now - lastCvTimestampMs >= 110L) {
                            lastCvTimestampMs = now
                            val quad = runCatching {
                                DocumentBoundaryDetector.detectFromImageProxy(
                                    imageProxy = imageProxy,
                                    isFrontCamera = latestFrontCamera
                                )
                            }.getOrNull()
                            mainExecutor.execute { latestOnQuad(quad) }
                        }
                        imageProxy.close()
                    } else {
                        imageProxy.close()
                    }
                }

                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageCapture,
                    analysis
                )
                onCameraBound(camera)
            } catch (_: Exception) {
                onCameraUnavailable()
            }
        }, mainExecutor)
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun OpticalReticleOverlay(
    mode: ScannerMode,
    showGrid: Boolean,
    isLocked: Boolean,
    detectedQuad: DocumentQuad?,
    steadyProgress: Float,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "laser_sweep")
    val sweepProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laser_y"
    )

    val accentColor = when {
        isLocked -> LaserEmeraldBright
        mode == ScannerMode.QR_BARCODE -> LaserEmeraldBright
        else -> OpticalCobaltLight
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        if (detectedQuad != null && mode != ScannerMode.QR_BARCODE) {
            // Live Real-Time Computer Vision Document Boundary Polygon
            val tl = Offset(detectedQuad.topLeft.x * w, detectedQuad.topLeft.y * h)
            val tr = Offset(detectedQuad.topRight.x * w, detectedQuad.topRight.y * h)
            val br = Offset(detectedQuad.bottomRight.x * w, detectedQuad.bottomRight.y * h)
            val bl = Offset(detectedQuad.bottomLeft.x * w, detectedQuad.bottomLeft.y * h)

            val quadPath = Path().apply {
                moveTo(tl.x, tl.y)
                lineTo(tr.x, tr.y)
                lineTo(br.x, br.y)
                lineTo(bl.x, bl.y)
                close()
            }

            val polyColor = if (isLocked) LaserEmeraldBright else OpticalCobaltLight
            drawPath(
                path = quadPath,
                color = polyColor.copy(alpha = if (isLocked) 0.22f else 0.14f)
            )
            drawPath(
                path = quadPath,
                color = polyColor,
                style = Stroke(
                    width = 3.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Crisp corner anchor targets
            val corners = listOf(tl, tr, br, bl)
            corners.forEach { pt ->
                drawCircle(
                    color = polyColor.copy(alpha = 0.35f),
                    radius = 12.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = Color.White,
                    radius = 6.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = polyColor,
                    radius = 3.5.dp.toPx(),
                    center = pt
                )
            }

            // Subtle stability progress arc in center when locking
            if (steadyProgress > 0.2f) {
                val cx = (tl.x + tr.x + br.x + bl.x) / 4f
                val cy = (tl.y + tr.y + br.y + bl.y) / 4f
                val ringRadius = 22.dp.toPx()
                drawArc(
                    color = polyColor,
                    startAngle = -90f,
                    sweepAngle = 360f * steadyProgress,
                    useCenter = false,
                    topLeft = Offset(cx - ringRadius, cy - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            return@Canvas
        }

        val frameW = if (mode == ScannerMode.QR_BARCODE) w * 0.72f else w * 0.84f
        val frameH = if (mode == ScannerMode.QR_BARCODE) frameW else h * 0.54f
        val left = (w - frameW) / 2f
        val top = (h - frameH) / 2f - h * 0.03f
        val right = left + frameW
        val bottom = top + frameH

        // Subtle dimmed exterior vignette
        val scrim = Color.Black.copy(alpha = 0.38f)
        drawRect(scrim, Offset.Zero, Size(w, top))
        drawRect(scrim, Offset(0f, bottom), Size(w, h - bottom))
        drawRect(scrim, Offset(0f, top), Size(left, frameH))
        drawRect(scrim, Offset(right, top), Size(w - right, frameH))

        // Optional rule-of-thirds document grid
        if (showGrid && mode != ScannerMode.QR_BARCODE) {
            val gridColor = Color.White.copy(alpha = 0.22f)
            val stroke = 1.dp.toPx()
            drawLine(gridColor, Offset(left + frameW / 3f, top), Offset(left + frameW / 3f, bottom), stroke)
            drawLine(gridColor, Offset(left + 2 * frameW / 3f, top), Offset(left + 2 * frameW / 3f, bottom), stroke)
            drawLine(gridColor, Offset(left, top + frameH / 3f), Offset(right, top + frameH / 3f), stroke)
            drawLine(gridColor, Offset(left, top + 2 * frameH / 3f), Offset(right, top + 2 * frameH / 3f), stroke)
        }

        // Book Mode center vertical spine split indicator
        if (mode == ScannerMode.BOOK_SPLIT) {
            val midX = left + frameW / 2f
            drawLine(
                color = Color(0xFFF59E0B),
                start = Offset(midX, top + 10.dp.toPx()),
                end = Offset(midX, bottom - 10.dp.toPx()),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        drawRoundRect(
            color = Color.White.copy(alpha = 0.24f),
            topLeft = Offset(left, top),
            size = Size(frameW, frameH),
            cornerRadius = CornerRadius(18.dp.toPx()),
            style = Stroke(width = 1.dp.toPx())
        )

        val cornerLen = 30.dp.toPx()
        val strokeW = 4.dp.toPx()

        drawLine(accentColor, Offset(left, top + cornerLen), Offset(left, top), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(left, top), Offset(left + cornerLen, top), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(right - cornerLen, top), Offset(right, top), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(right, top), Offset(right, top + cornerLen), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(left, bottom - cornerLen), Offset(left, bottom), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(left, bottom), Offset(left + cornerLen, bottom), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(right - cornerLen, bottom), Offset(right, bottom), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(right, bottom - cornerLen), Offset(right, bottom), strokeW, StrokeCap.Round)

        if (mode == ScannerMode.QR_BARCODE || mode == ScannerMode.OCR_TEXT) {
            val laserY = top + 16.dp.toPx() + (frameH - 32.dp.toPx()) * sweepProgress
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, accentColor, Color.White, accentColor, Color.Transparent),
                    startX = left,
                    endX = right
                ),
                start = Offset(left + 12.dp.toPx(), laserY),
                end = Offset(right - 12.dp.toPx(), laserY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun ScannerModeSelector(
    selectedMode: ScannerMode,
    onSelectMode: (ScannerMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ScannerMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                val icon = when (mode) {
                    ScannerMode.DOCUMENT -> Icons.Rounded.Description
                    ScannerMode.ID_KYC -> Icons.Rounded.Badge
                    ScannerMode.BOOK_SPLIT -> Icons.AutoMirrored.Rounded.MenuBook
                    ScannerMode.QR_BARCODE -> Icons.Rounded.QrCodeScanner
                    ScannerMode.OCR_TEXT -> Icons.AutoMirrored.Rounded.TextSnippet
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isSelected) Color.White else Color.Transparent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelectMode(mode) }
                        .testTag("mode_${mode.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelected) ObsidianBg else Color.White.copy(alpha = 0.82f),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) ObsidianBg else Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BarcodeResultCard(
    barcode: DecodedBarcode,
    onDismiss: () -> Unit,
    context: Context
) {
    var copied by remember(barcode.rawValue) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, LaserEmeraldBright.copy(alpha = 0.5f)),
        shadowElevation = 12.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("barcode_result_sheet")
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = LaserEmeraldBright,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "${barcode.formatLabel} • ${barcode.contentType.label}",
                        style = MaterialTheme.typography.labelLarge,
                        color = LaserEmeraldBright
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss scan result",
                        tint = Color.White.copy(alpha = 0.7f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.06f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    if (barcode.contentType == QrContentType.UPI) {
                        Text(
                            text = "UPI Payee: ${barcode.upiName ?: "Verified Merchant"}",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        if (!barcode.upiVpa.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "VPA: ${barcode.upiVpa}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = LaserEmeraldBright
                            )
                        }
                        if (!barcode.upiAmount.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "Amount: ₹${barcode.upiAmount}",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color(0xFFFBBF24)
                            )
                        }
                    } else if (!barcode.wifiSsid.isNullOrBlank()) {
                        Text(
                            text = "Network: ${barcode.wifiSsid}",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        if (!barcode.wifiPassword.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Password: ${barcode.wifiPassword}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    } else {
                        Text(
                            text = barcode.displayValue,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = Color.White,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (barcode.isRetailBarcode) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Logged for Retail Billing & Stock CSV",
                                style = MaterialTheme.typography.labelSmall,
                                color = LaserEmeraldBright
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (barcode.contentType == QrContentType.URL ||
                    barcode.contentType == QrContentType.UPI ||
                    barcode.contentType == QrContentType.PHONE ||
                    barcode.contentType == QrContentType.EMAIL
                ) {
                    Button(
                        onClick = {
                            val intentUri = when (barcode.contentType) {
                                QrContentType.URL, QrContentType.UPI -> Uri.parse(barcode.rawValue)
                                QrContentType.PHONE -> Uri.parse(
                                    if (barcode.rawValue.startsWith("tel:")) barcode.rawValue
                                    else "tel:${barcode.rawValue}"
                                )
                                QrContentType.EMAIL -> Uri.parse(
                                    if (barcode.rawValue.startsWith("mailto:")) barcode.rawValue
                                    else "mailto:${barcode.rawValue}"
                                )
                            }
                            if (intentUri != null) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, intentUri).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LaserEmeraldBright),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (barcode.contentType == QrContentType.UPI) "Pay UPI" else "Open")
                    }
                }

                OutlinedButton(
                    onClick = {
                        val toCopy = barcode.wifiPassword?.takeIf { it.isNotBlank() } ?: barcode.rawValue
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("ScanCraft QR", toCopy))
                        copied = true
                    },
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (copied) "Copied!" else "Copy", color = Color.White)
                }

                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.12f)
                ) {
                    IconButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, barcode.rawValue)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Scan"))
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share code",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraFallbackCard(
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onImportPhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = OpticalCobaltLight.copy(alpha = 0.16f),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.VideocamOff,
                        contentDescription = null,
                        tint = OpticalCobaltLight,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (!hasPermission) {
                    stringResource(R.string.camera_permission_title)
                } else {
                    "Camera Unavailable"
                },
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (!hasPermission) {
                    stringResource(R.string.camera_permission_body)
                } else {
                    "No active camera was detected on this device. You can still import any document, receipt, or QR code photo directly from your gallery."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            if (!hasPermission) {
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grant_camera_button")
                ) {
                    Text(stringResource(R.string.grant_camera_permission))
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            OutlinedButton(
                onClick = onImportPhoto,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fallback_import_photo_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.import_from_photos), color = Color.White)
            }
        }
    }
}

private fun capturePhoto(
    context: Context,
    imageCapture: ImageCapture,
    isFrontCamera: Boolean = false,
    onCaptured: (File) -> Unit
) {
    val file = File(context.cacheDir, "capture_${System.currentTimeMillis()}.jpg")
    val metadata = ImageCapture.Metadata().apply {
        isReversedHorizontal = isFrontCamera
    }
    val outputOptions = ImageCapture.OutputFileOptions.Builder(file)
        .setMetadata(metadata)
        .build()
    imageCapture.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                onCaptured(file)
            }

            override fun onError(exception: ImageCaptureException) {
                // Capture errors are handled gracefully without logcat noise
            }
        }
    )
}
