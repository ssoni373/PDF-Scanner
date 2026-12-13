package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.CropMode
import com.example.data.model.ScanFilter
import com.example.data.model.ScanKind
import com.example.data.model.ScannerMode
import com.example.ui.ScannerViewModel
import com.example.ui.components.AnnotationStudioDialog
import com.example.ui.components.MultiLanguageOcrDialog
import com.example.ui.theme.LaserEmeraldBright
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OpticalCobaltLight
import com.example.util.AiCleanupTool
import com.example.util.AiEnhancementUiState
import com.example.util.DocumentQuad
import com.example.util.NormalizedPoint
import com.example.util.PageAnnotationLayer
import java.io.File
import kotlin.math.hypot

@Composable
fun DocumentEditorScreen(
    viewModel: ScannerViewModel,
    onNavigateBack: () -> Unit,
    onAddPageFromCamera: () -> Unit,
    onSavedToDetail: (Long) -> Unit
) {
    val draft by viewModel.draftScan.collectAsStateWithLifecycle()
    val preferredCropMode by viewModel.preferredCropMode.collectAsStateWithLifecycle()
    val availableFolders by viewModel.availableFolders.collectAsStateWithLifecycle()
    val availableTags by viewModel.availableTags.collectAsStateWithLifecycle()
    var showAnnotationStudio by remember { mutableStateOf(false) }
    var showOcrLanguageDialog by remember { mutableStateOf(false) }
    var customTagInput by remember { mutableStateOf("") }

    val addPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.handleImportedUri(
                uri = uri,
                mode = ScannerMode.DOCUMENT,
                cropMode = preferredCropMode,
                onReadyForEditor = {},
                onAppendedToExisting = {}
            )
        }
    }

    LaunchedEffect(draft) {
        if (draft == null) {
            onNavigateBack()
        }
    }

    val current = draft ?: return
    val activePage = current.activePage

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top App Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = {
                        if (current.isAdjustingCrop) {
                            viewModel.toggleCropAdjustmentMode(false)
                        } else {
                            viewModel.discardDraft()
                            onNavigateBack()
                        }
                    },
                    modifier = Modifier.testTag("editor_discard_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = if (current.isAdjustingCrop) "Exit crop adjuster" else "Discard draft"
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (current.isAdjustingCrop) "Manual Crop" else "Enhance & Compile",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Page ${current.activePageIndex + 1} of ${current.pages.size} • ${current.selectedFilter.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (current.isAdjustingCrop) {
                    IconButton(
                        onClick = { viewModel.applyManualCropAndCloseAdjuster() },
                        modifier = Modifier.testTag("editor_apply_crop_top_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Apply perspective crop",
                            tint = LaserEmeraldBright
                        )
                    }
                } else {
                    IconButton(
                        onClick = { viewModel.commitDraft(openPdfSheetAfterSave = false, onSaved = onSavedToDetail) },
                        enabled = !current.isSaving,
                        modifier = Modifier.testTag("editor_top_save_button")
                    ) {
                        if (current.isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Save document",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Optical Canvas Preview OR Interactive 4-Corner Perspective Crop Editor
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ObsidianBg,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.82f)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    if (current.isAdjustingCrop && current.rawPreviewBitmap != null && activePage != null) {
                        InteractiveQuadCropOverlay(
                            bitmap = current.rawPreviewBitmap,
                            quad = activePage.cropQuad ?: DocumentQuad.fullFrame(),
                            onCornerMoved = { idx, pt -> viewModel.updateActiveDraftCropCorner(idx, pt) },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                        )
                    } else {
                        val bmp = current.previewBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Scanned page preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp)
                            )
                        } else {
                            CircularProgressIndicator(color = OpticalCobaltLight)
                        }

                        // Auto-Crop Status Badge Overlay
                        if (activePage != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.68f),
                                border = BorderStroke(
                                    1.dp,
                                    if (activePage.autoCropEnabled) LaserEmeraldBright.copy(alpha = 0.8f)
                                    else Color.White.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp)
                                    .clip(RoundedCornerShape(50))
                                    .clickable { viewModel.toggleCropAdjustmentMode(true) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Crop,
                                        contentDescription = null,
                                        tint = if (activePage.autoCropEnabled) LaserEmeraldBright else Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = when {
                                            activePage.autoCropEnabled && activePage.cropMode == CropMode.MANUAL ->
                                                "Manual Crop Applied • Tap to Edit"
                                            activePage.autoCropEnabled ->
                                                "Auto-Cropped • Tap for Manual Crop"
                                            else ->
                                                "Full Frame • Tap to Crop"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // First-Class Auto Crop | Manual Crop Segmented Switcher
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isManualActive = current.isAdjustingCrop || activePage?.cropMode == CropMode.MANUAL
                    val isAutoActive = !isManualActive

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isAutoActive) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !current.isDetectingEdges) {
                                viewModel.switchActivePageToAutoCrop()
                            }
                            .testTag("editor_mode_auto_crop")
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 11.dp, horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                tint = if (isAutoActive) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Auto Crop",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isAutoActive) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isManualActive) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                viewModel.switchActivePageToManualCrop()
                            }
                            .testTag("editor_mode_manual_crop")
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 11.dp, horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Crop,
                                contentDescription = null,
                                tint = if (isManualActive) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Manual Crop",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isManualActive) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Crop Controls Bar
            if (current.isAdjustingCrop) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Drag any of the 4 corner handles to align edges precisely, then tap Apply Crop.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.redetectActivePageBoundaries() },
                            enabled = !current.isDetectingEdges,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("crop_redetect_button")
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Auto-Snap")
                        }
                        OutlinedButton(
                            onClick = { viewModel.resetActivePageFullFrame() },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("crop_full_frame_button")
                        ) {
                            Icon(Icons.Rounded.CropFree, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Full")
                        }
                        Button(
                            onClick = { viewModel.applyManualCropAndCloseAdjuster() },
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("crop_apply_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Apply Crop")
                        }
                    }
                }
            } else {
                // Perspective Crop Quick Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.switchActivePageToManualCrop() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_adjust_crop_button")
                    ) {
                        Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit Corners")
                    }

                    OutlinedButton(
                        onClick = { viewModel.toggleActivePageAutoCrop() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_toggle_autocrop_button")
                    ) {
                        Icon(
                            imageVector = if (activePage?.autoCropEnabled == true) Icons.Rounded.CropFree else Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (activePage?.autoCropEnabled == true) "Show Full" else "Re-Crop")
                    }
                }

                // Multi-Page Strip with Reorder Controls
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Pages (${current.pages.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (current.pages.size > 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = {
                                        viewModel.moveDraftPage(current.activePageIndex, current.activePageIndex - 1)
                                    },
                                    enabled = current.activePageIndex > 0,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                        contentDescription = "Move page earlier"
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        viewModel.moveDraftPage(current.activePageIndex, current.activePageIndex + 1)
                                    },
                                    enabled = current.activePageIndex < current.pages.lastIndex,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = "Move page later"
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        current.pages.forEachIndexed { index, page ->
                            val isSelected = index == current.activePageIndex
                            Box(
                                modifier = Modifier
                                    .size(width = 64.dp, height = 82.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { viewModel.selectDraftPage(index) }
                            ) {
                                AsyncImage(
                                    model = File(page.rawPath),
                                    contentDescription = "Page ${index + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = ObsidianBg.copy(alpha = 0.78f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(3.dp)
                                        .size(20.dp)
                                        .clickable { viewModel.removeDraftPage(index) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove page ${index + 1}",
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = ObsidianBg.copy(alpha = 0.78f),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(3.dp)
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .size(width = 68.dp, height = 82.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onAddPageFromCamera)
                                .testTag("editor_add_camera_page")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddAPhoto,
                                    contentDescription = "Add page from camera",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Camera",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .size(width = 68.dp, height = 82.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    addPhotoLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("editor_add_gallery_page")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = "Add page from photos",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Photo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // AI Auto Enhancement Card (Powered by Firebase AI Logic)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = when (current.aiEnhancementState) {
                        is AiEnhancementUiState.Applied -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        is AiEnhancementUiState.Error -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                        else -> MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        1.dp,
                        when (current.aiEnhancementState) {
                            is AiEnhancementUiState.Applied -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            is AiEnhancementUiState.Error -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                            else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "AI Auto Enhancement",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when (val st = current.aiEnhancementState) {
                                            is AiEnhancementUiState.Analyzing -> "Analyzing lighting, shadows & text clarity…"
                                            is AiEnhancementUiState.Applied ->
                                                "Quality ${st.plan.qualityScoreBefore} → ${st.plan.qualityScoreAfter} • ${st.plan.documentType.replace('_', ' ')}"
                                            is AiEnhancementUiState.Error -> st.message
                                            AiEnhancementUiState.Idle -> "Remove shadows, fix tint & sharpen ink with AI"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (current.aiEnhancementState is AiEnhancementUiState.Error) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }

                            when (current.aiEnhancementState) {
                                is AiEnhancementUiState.Analyzing -> {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                is AiEnhancementUiState.Applied -> {
                                    OutlinedButton(
                                        onClick = { viewModel.clearAiEnhancementOnActiveDraft() },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("editor_ai_revert_button")
                                    ) {
                                        Text("Revert")
                                    }
                                }
                                else -> {
                                    Button(
                                        onClick = { viewModel.runAiAutoEnhanceOnActiveDraft() },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("editor_ai_enhance_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoFixHigh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (current.aiEnhancementState is AiEnhancementUiState.Error) "Retry" else "Enhance")
                                    }
                                }
                            }
                        }

                        val appliedState = current.aiEnhancementState as? AiEnhancementUiState.Applied
                        if (appliedState != null) {
                            Text(
                                text = appliedState.plan.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // AI Cleanup Tools, Handwriting Eraser & Old Portrait Restoration
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "AI Cleanup, Handwriting Eraser & Restore",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (current.isRunningAiCleanup) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiCleanupTool.entries.forEach { tool ->
                            FilterChip(
                                selected = false,
                                enabled = !current.isRunningAiCleanup,
                                onClick = { viewModel.runAiCleanupOnActiveDraft(tool) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp))
                                },
                                label = { Text(tool.label) },
                                modifier = Modifier.testTag("editor_cleanup_${tool.name.lowercase()}")
                            )
                        }
                    }
                    if (!current.aiCleanupMessage.isNullOrBlank()) {
                        Text(
                            text = current.aiCleanupMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Optical Enhancement Filters
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Optical Filter",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ScanFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = activePage?.aiPlan == null && current.selectedFilter == filter,
                                onClick = { viewModel.updateDraftFilter(filter) },
                                label = { Text(filter.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("filter_opt_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                // Rotate & On-Device OCR Tools
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.rotateActiveDraftPage(-90f) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_rotate_left")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.RotateLeft,
                            contentDescription = "Rotate left",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Left")
                    }

                    OutlinedButton(
                        onClick = { viewModel.rotateActiveDraftPage(90f) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_rotate_right")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.RotateRight,
                            contentDescription = "Rotate right",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Right")
                    }

                    Button(
                        onClick = { viewModel.runOcrOnActiveDraft() },
                        enabled = !current.isRunningOcr,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("editor_run_ocr")
                    ) {
                        if (current.isRunningOcr) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.TextSnippet,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("OCR / GST")
                    }
                }

                OutlinedButton(
                    onClick = { showOcrLanguageDialog = true },
                    enabled = !current.isRunningOcr,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_multilang_ocr_button")
                ) {
                    Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("AI OCR — All 22 Indian & Global Languages", fontWeight = FontWeight.SemiBold)
                }

                // Sign, Watermark, Markup & Redaction Studio Trigger
                val hasEdits = activePage?.annotations?.hasAnyAnnotation() == true
                OutlinedButton(
                    onClick = { showAnnotationStudio = true },
                    enabled = current.previewBitmap != null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_open_annotations_button")
                ) {
                    Icon(Icons.Rounded.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (hasEdits) "Edit Signature, Watermark, Markup & Redaction (Applied)"
                        else "E-Sign, Watermark, Markup & Redact / Blur",
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // KYC Stamp Customizer (shown when pairing Front + Back ID card)
                if (current.isKycSheet) {
                    var kycStampInput by remember(current.kycStampText) { mutableStateOf(current.kycStampText) }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text("KYC Verification Stamp", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("For KYC verification only", "Self Attested Copy", "For Bank Use Only", "").forEach { preset ->
                                    FilterChip(
                                        selected = current.kycStampText == preset,
                                        onClick = {
                                            kycStampInput = preset
                                            viewModel.updateDraftKycStamp(preset)
                                        },
                                        label = { Text(if (preset.isEmpty()) "No Stamp" else preset) }
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = kycStampInput,
                                    onValueChange = { kycStampInput = it.take(48) },
                                    label = { Text("Custom KYC Stamp") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(onClick = { viewModel.updateDraftKycStamp(kycStampInput) }) {
                                    Text("Apply")
                                }
                            }
                        }
                    }
                }

                // Document Details, Folder & Vault Lock Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = current.title,
                            onValueChange = { viewModel.updateDraftTitle(it) },
                            label = { Text("Document Title") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_title_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(ScanKind.DOCUMENT, ScanKind.RECEIPT, ScanKind.OCR_TEXT).forEach { kind ->
                                FilterChip(
                                    selected = current.kind == kind,
                                    onClick = { viewModel.updateDraftKind(kind) },
                                    label = { Text(kind.label) }
                                )
                            }
                        }

                        // Folder Picker Strip
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Folder, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("Save to Folder", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                availableFolders.forEach { folder ->
                                    FilterChip(
                                        selected = current.folderName == folder,
                                        onClick = { viewModel.updateDraftFolder(folder) },
                                        label = { Text(folder) }
                                    )
                                }
                            }
                        }

                        // Custom Tags Strip
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Label, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("Custom Tags", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                (availableTags + current.tags).distinct().forEach { tag ->
                                    val selected = current.tags.any { it.equals(tag, ignoreCase = true) }
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.toggleDraftTag(tag) },
                                        label = { Text("#$tag") }
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = customTagInput,
                                    onValueChange = { customTagInput = it.take(24) },
                                    label = { Text("Add custom tag") },
                                    placeholder = { Text("e.g., Visa, Urgent") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    enabled = customTagInput.isNotBlank(),
                                    onClick = {
                                        viewModel.addCustomDraftTag(customTagInput)
                                        customTagInput = ""
                                    }
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Tag")
                                }
                            }
                        }

                        // Encrypted Vault Lock Switch
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Column {
                                    Text("Protect in Locked Vault", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                    Text("Encrypts text with AES-256 & restricts to Owner", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(
                                checked = current.isLocked,
                                onCheckedChange = { viewModel.updateDraftLocked(it) },
                                modifier = Modifier.testTag("editor_vault_lock_switch")
                            )
                        }

                        // Structured Invoice & GST OCR Editable Fields
                        if (current.kind == ScanKind.RECEIPT || current.invoice.hasAnyField()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.ReceiptLong, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Text("Invoice & GST OCR Fields", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedTextField(
                                        value = current.invoice.vendorName,
                                        onValueChange = { viewModel.updateDraftInvoice(current.invoice.copy(vendorName = it)) },
                                        label = { Text("Vendor Name") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = current.invoice.invoiceNumber,
                                            onValueChange = { viewModel.updateDraftInvoice(current.invoice.copy(invoiceNumber = it)) },
                                            label = { Text("Invoice #") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = current.invoice.invoiceDate,
                                            onValueChange = { viewModel.updateDraftInvoice(current.invoice.copy(invoiceDate = it)) },
                                            label = { Text("Date") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = current.invoice.gstin,
                                            onValueChange = { viewModel.updateDraftInvoice(current.invoice.copy(gstin = it.uppercase())) },
                                            label = { Text("GSTIN") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1.2f)
                                        )
                                        OutlinedTextField(
                                            value = current.invoice.totalAmount,
                                            onValueChange = { viewModel.updateDraftInvoice(current.invoice.copy(totalAmount = it)) },
                                            label = { Text("Total Amount") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        if (current.extractedText.isNotBlank() || current.kind == ScanKind.OCR_TEXT) {
                            OutlinedTextField(
                                value = current.extractedText,
                                onValueChange = { viewModel.updateDraftExtractedText(it) },
                                label = { Text("Extracted OCR / Handwriting Text") },
                                minLines = 3,
                                maxLines = 8,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_ocr_text_input")
                            )
                        }
                    }
                }
            }
        }

        // Sticky Action Bar: Save JPG + Save Library + Compile PDF
        if (!current.isAdjustingCrop) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.commitDraft(
                                openPdfSheetAfterSave = false,
                                saveAsJpgToGallery = true,
                                onSaved = onSavedToDetail
                            )
                        },
                        enabled = !current.isSaving,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
                        modifier = Modifier
                            .weight(1.05f)
                            .testTag("editor_save_jpg_button")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Save JPG",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            viewModel.commitDraft(
                                openPdfSheetAfterSave = false,
                                saveAsJpgToGallery = false,
                                onSaved = onSavedToDetail
                            )
                        },
                        enabled = !current.isSaving,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
                        modifier = Modifier
                            .weight(0.85f)
                            .testTag("editor_save_document_button")
                    ) {
                        Text(
                            text = "Save (${current.pages.size}p)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = {
                            viewModel.commitDraft(
                                openPdfSheetAfterSave = true,
                                saveAsJpgToGallery = false,
                                onSaved = onSavedToDetail
                            )
                        },
                        enabled = !current.isSaving,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("editor_compile_pdf_button")
                    ) {
                        if (current.isSaving) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Saving…")
                        } else {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "PDF",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAnnotationStudio) {
        val studioBase = current.unannotatedPreviewBitmap ?: current.previewBitmap
        if (studioBase != null) {
            AnnotationStudioDialog(
                baseBitmap = studioBase,
                initialLayer = activePage?.annotations ?: PageAnnotationLayer(),
                onApply = { layer ->
                    showAnnotationStudio = false
                    viewModel.updateActivePageAnnotations(layer)
                },
                onDismiss = { showAnnotationStudio = false }
            )
        }
    }

    if (showOcrLanguageDialog) {
        MultiLanguageOcrDialog(
            subtitle = "Choose any of India's 22 scheduled languages or global languages to extract editable text:",
            onSelectLanguage = { lang ->
                showOcrLanguageDialog = false
                viewModel.runMultiLanguageOcrOnActiveDraft(lang)
            },
            onDismiss = { showOcrLanguageDialog = false }
        )
    }
}

@Composable
private fun InteractiveQuadCropOverlay(
    bitmap: Bitmap,
    quad: DocumentQuad,
    onCornerMoved: (Int, NormalizedPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestQuad by rememberUpdatedState(quad)
    val latestOnCornerMoved by rememberUpdatedState(onCornerMoved)
    var activeHandle by remember { mutableIntStateOf(-1) }

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val boxW = with(density) { maxWidth.toPx() }
        val boxH = with(density) { maxHeight.toPx() }

        val bmpAspect = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
        val boxAspect = boxW / boxH.coerceAtLeast(1f)
        val imgW: Float
        val imgH: Float
        if (bmpAspect > boxAspect) {
            imgW = boxW
            imgH = boxW / bmpAspect
        } else {
            imgH = boxH
            imgW = boxH * bmpAspect
        }
        val offsetX = (boxW - imgW) / 2f
        val offsetY = (boxH - imgH) / 2f

        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Raw page for manual corner adjustment",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(imgW, imgH, offsetX, offsetY) {
                    detectDragGestures(
                        onDragStart = { touch ->
                            val pts = latestQuad.asList().map { p ->
                                Offset(offsetX + p.x * imgW, offsetY + p.y * imgH)
                            }
                            var nearestIdx = -1
                            var nearestDist = Float.MAX_VALUE
                            pts.forEachIndexed { i, pt ->
                                val d = hypot(touch.x - pt.x, touch.y - pt.y)
                                if (d < nearestDist) {
                                    nearestDist = d
                                    nearestIdx = i
                                }
                            }
                            activeHandle = if (nearestDist <= 96f) nearestIdx else -1
                        },
                        onDragEnd = { activeHandle = -1 },
                        onDragCancel = { activeHandle = -1 },
                        onDrag = { change, _ ->
                            val idx = activeHandle
                            if (idx in 0..3) {
                                change.consume()
                                val nx = ((change.position.x - offsetX) / imgW).coerceIn(0.01f, 0.99f)
                                val ny = ((change.position.y - offsetY) / imgH).coerceIn(0.01f, 0.99f)
                                latestOnCornerMoved(idx, NormalizedPoint(nx, ny))
                            }
                        }
                    )
                }
        ) {
            val pts = quad.asList().map { p ->
                Offset(offsetX + p.x * imgW, offsetY + p.y * imgH)
            }
            val polyPath = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                lineTo(pts[1].x, pts[1].y)
                lineTo(pts[2].x, pts[2].y)
                lineTo(pts[3].x, pts[3].y)
                close()
            }
            drawPath(polyPath, LaserEmeraldBright.copy(alpha = 0.20f))

            // Perspective 3x3 rule-of-thirds alignment grid inside the quad
            val gridColor = Color.White.copy(alpha = 0.42f)
            val gridStroke = 1.dp.toPx()
            fun lerpOffset(a: Offset, b: Offset, t: Float) = Offset(
                x = a.x + (b.x - a.x) * t,
                y = a.y + (b.y - a.y) * t
            )
            listOf(1f / 3f, 2f / 3f).forEach { t ->
                drawLine(
                    color = gridColor,
                    start = lerpOffset(pts[0], pts[1], t),
                    end = lerpOffset(pts[3], pts[2], t),
                    strokeWidth = gridStroke
                )
                drawLine(
                    color = gridColor,
                    start = lerpOffset(pts[0], pts[3], t),
                    end = lerpOffset(pts[1], pts[2], t),
                    strokeWidth = gridStroke
                )
            }

            drawPath(
                path = polyPath,
                color = LaserEmeraldBright,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            pts.forEachIndexed { i, pt ->
                val isDragging = i == activeHandle
                drawCircle(
                    color = LaserEmeraldBright.copy(alpha = if (isDragging) 0.52f else 0.30f),
                    radius = if (isDragging) 24.dp.toPx() else 17.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = Color.White,
                    radius = 10.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = if (isDragging) OpticalCobaltLight else LaserEmeraldBright,
                    radius = 5.5.dp.toPx(),
                    center = pt
                )
            }
        }
    }
}
