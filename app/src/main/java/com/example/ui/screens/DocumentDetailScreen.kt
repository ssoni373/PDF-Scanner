package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.QrContentType
import com.example.data.model.ScanKind
import com.example.ui.ScannerViewModel
import com.example.ui.components.AnnotationStudioDialog
import com.example.ui.components.AnnotationTool
import com.example.ui.components.MultiLanguageOcrDialog
import com.example.ui.components.PdfReaderDialog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LaserEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OpticalCobalt
import com.example.util.AiCleanupTool
import com.example.util.AiEnhancementUiState
import com.example.util.ImageProcessor
import com.example.util.PageAnnotationLayer
import com.example.util.PdfPageStyle
import com.example.util.PdfPrintManager
import com.example.util.QrCodeGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DocumentDetailScreen(
    scanId: Long,
    viewModel: ScannerViewModel,
    onNavigateBack: () -> Unit,
    onAddPageToScan: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scanItem by viewModel.observeScan(scanId).collectAsStateWithLifecycle(initialValue = null)
    val availableFolders by viewModel.availableFolders.collectAsStateWithLifecycle()
    val availableTags by viewModel.availableTags.collectAsStateWithLifecycle()
    val savedAiState by viewModel.savedPageAiState.collectAsStateWithLifecycle()
    val cleanupLoading by viewModel.savedPageCleanupLoading.collectAsStateWithLifecycle()
    val ocrLoading by viewModel.savedPageOcrLoading.collectAsStateWithLifecycle()
    val aiAssistantLoading by viewModel.aiAssistantLoading.collectAsStateWithLifecycle()
    val aiAssistantResult by viewModel.aiAssistantResult.collectAsStateWithLifecycle()
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showOcrLangDialog by remember { mutableStateOf(false) }
    var showTranslateLangDialog by remember { mutableStateOf(false) }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var showPdfReader by remember { mutableStateOf(false) }
    var annotationToolToOpen by remember { mutableStateOf<AnnotationTool?>(null) }
    var annotationTargetPage by remember { mutableStateOf(0) }
    var annotationBaseBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var newTagInput by remember { mutableStateOf("") }
    var renameText by remember { mutableStateOf("") }
    var generatedQrPreview by remember { mutableStateOf<Bitmap?>(null) }

    val openAnnotationStudio: (Int, AnnotationTool) -> Unit = { pageIdx, tool ->
        val path = scanItem?.pagePaths?.getOrNull(pageIdx)
        if (path != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    ImageProcessor.decodeSampledBitmapFromFile(path)
                }
                if (bmp != null) {
                    annotationBaseBitmap?.recycle()
                    annotationBaseBitmap = bmp
                    annotationTargetPage = pageIdx
                    annotationToolToOpen = tool
                }
            }
        }
    }

    DisposableEffect(scanId) {
        onDispose {
            viewModel.clearSavedPageAiState()
            viewModel.clearAiAssistantResult()
            annotationBaseBitmap?.recycle()
            annotationBaseBitmap = null
        }
    }

    val item = scanItem

    LaunchedEffect(item?.qrRawValue) {
        val raw = item?.qrRawValue.orEmpty()
        if (raw.isNotBlank() && item?.pagePaths.isNullOrEmpty()) {
            generatedQrPreview = QrCodeGenerator.generateQrBitmap(raw, sizePx = 640)
        }
    }

    if (item == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Loading scan…",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { item.pagePaths.size.coerceAtLeast(1) })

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
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to library"
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.kind.label} • ${formatFullDate(item.updatedAt)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = {
                        renameText = item.title
                        showRenameDialog = true
                    },
                    modifier = Modifier.testTag("detail_rename_button")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Rename scan")
                }

                IconButton(
                    onClick = { viewModel.toggleScanLock(item) },
                    modifier = Modifier.testTag("detail_lock_button")
                ) {
                    Icon(
                        imageVector = if (item.isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (item.isLocked) "Unlock from Vault" else "Lock in Vault",
                        tint = if (item.isLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = { viewModel.togglePin(item) },
                    modifier = Modifier.testTag("detail_pin_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = if (item.isPinned) "Unpin" else "Pin",
                        tint = if (item.isPinned) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = { showDeleteDialog = true },
                    modifier = Modifier.testTag("detail_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete scan",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Document Pages Pager OR Rendered QR Code
            if (item.pagePaths.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ObsidianBg,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.8f)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize()
                        ) { pageIndex ->
                            val path = item.pagePaths[pageIndex]
                            AsyncImage(
                                model = File(path),
                                contentDescription = "${item.title} page ${pageIndex + 1}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp)
                            )
                        }

                        if (item.pagePaths.size > 1) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.Black.copy(alpha = 0.72f)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                val from = pagerState.currentPage
                                                val to = from - 1
                                                if (to >= 0) {
                                                    viewModel.reorderSavedScanPage(item, from, to)
                                                    scope.launch { pagerState.animateScrollToPage(to) }
                                                }
                                            },
                                            enabled = pagerState.currentPage > 0,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("detail_reorder_left_button")
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                                contentDescription = "Move page earlier",
                                                tint = if (pagerState.currentPage > 0) Color.White else Color.White.copy(alpha = 0.35f)
                                            )
                                        }
                                        Text(
                                            text = "Page ${pagerState.currentPage + 1} of ${item.pagePaths.size}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp)
                                        )
                                        IconButton(
                                            onClick = {
                                                val from = pagerState.currentPage
                                                val to = from + 1
                                                if (to < item.pagePaths.size) {
                                                    viewModel.reorderSavedScanPage(item, from, to)
                                                    scope.launch { pagerState.animateScrollToPage(to) }
                                                }
                                            },
                                            enabled = pagerState.currentPage < item.pagePaths.lastIndex,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("detail_reorder_right_button")
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = "Move page later",
                                                tint = if (pagerState.currentPage < item.pagePaths.lastIndex) Color.White else Color.White.copy(alpha = 0.35f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Free Core PDF Tools Strip (View, Sign & Comment — Always Free)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, LaserEmerald.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "PDF Reader & Markup Tools",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showPdfReader = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_free_view_button")
                            ) {
                                Icon(Icons.Rounded.ZoomIn, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("View", maxLines = 1)
                            }
                            Button(
                                onClick = { openAnnotationStudio(pagerState.currentPage, AnnotationTool.SIGNATURE) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_free_sign_button")
                            ) {
                                Icon(Icons.Rounded.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sign", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { openAnnotationStudio(pagerState.currentPage, AnnotationTool.NOTE) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_free_comment_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Comment, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Comment", maxLines = 1)
                            }
                        }
                    }
                }

                // Multi-page & AI Auto Enhance action row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            viewModel.runAiAutoEnhanceOnSavedScan(item, pagerState.currentPage)
                        },
                        enabled = savedAiState !is AiEnhancementUiState.Analyzing,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1.15f)
                            .testTag("detail_ai_enhance_button")
                    ) {
                        if (savedAiState is AiEnhancementUiState.Analyzing) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("AI Enhance", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = { onAddPageToScan(item.id) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(0.95f)
                            .testTag("detail_add_page_button")
                    ) {
                        Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Page", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            viewModel.runOcrOnSavedScan(item, pagerState.currentPage)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(0.85f)
                            .testTag("detail_run_ocr_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.TextSnippet, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("OCR", maxLines = 1)
                    }

                    if (item.pagePaths.size > 1) {
                        OutlinedButton(
                            onClick = {
                                viewModel.deletePageFromScan(item, pagerState.currentPage)
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove current page",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // AI Enhancement Feedback Banner (Success or Transparent Error)
                when (val st = savedAiState) {
                    is AiEnhancementUiState.Applied -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.AutoFixHigh, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "AI Enhanced • Quality ${st.plan.qualityScoreBefore} → ${st.plan.qualityScoreAfter}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = st.plan.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    is AiEnhancementUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = st.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    else -> Unit
                }

                // AI Cleanup, Handwriting Removal, Portrait Restore & Multi-Language OCR Strip
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "AI Assistant, Cleanup & Multi-Language OCR",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (cleanupLoading || ocrLoading || aiAssistantLoading) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = false,
                            enabled = !aiAssistantLoading,
                            onClick = {
                                viewModel.runAiSummaryOnSavedScan(item, pagerState.currentPage)
                            },
                            leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(15.dp)) },
                            label = { Text("AI Summarize") },
                            modifier = Modifier.testTag("detail_ai_summarize_chip")
                        )
                        FilterChip(
                            selected = false,
                            enabled = !aiAssistantLoading,
                            onClick = { showTranslateLangDialog = true },
                            leadingIcon = { Icon(Icons.Rounded.Translate, null, modifier = Modifier.size(15.dp)) },
                            label = { Text("AI Translate") },
                            modifier = Modifier.testTag("detail_ai_translate_chip")
                        )
                        FilterChip(
                            selected = false,
                            enabled = !ocrLoading,
                            onClick = { showOcrLangDialog = true },
                            leadingIcon = { Icon(Icons.Rounded.Translate, null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Indian & Global OCR") },
                            modifier = Modifier.testTag("detail_multilang_ocr_chip")
                        )
                        AiCleanupTool.entries.forEach { tool ->
                            FilterChip(
                                selected = false,
                                enabled = !cleanupLoading,
                                onClick = {
                                    viewModel.runAiCleanupOnSavedScan(item, pagerState.currentPage, tool)
                                },
                                leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, null, modifier = Modifier.size(15.dp)) },
                                label = { Text(tool.shortLabel) },
                                modifier = Modifier.testTag("detail_cleanup_${tool.name.lowercase()}")
                            )
                        }
                    }
                }

                // Multi-Format Export Strip (Save JPG, Word, Excel, PPT, Print, Share JPG/JPEG/PNG/TXT)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.saveScanPagesAsJpgToGallery(item, pageIndex = null) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("detail_save_jpg_gallery_button")
                    ) {
                        Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(if (item.pagePaths.size > 1) "Save All JPG" else "Save JPG")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val pdf = viewModel.compileScanToTempPdf(item)
                                if (pdf != null) {
                                    PdfPrintManager.printPdfFile(context, pdf, item.title)
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("detail_print_button")
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Print")
                    }
                    OutlinedButton(
                        onClick = { viewModel.exportSavedScanToWord(item) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("detail_export_word_button")
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Word .docx")
                    }
                    OutlinedButton(
                        onClick = { viewModel.exportSavedScanToExcel(item) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("detail_export_excel_button")
                    ) {
                        Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Excel .xlsx")
                    }
                    OutlinedButton(
                        onClick = { viewModel.exportSavedScanToPowerPoint(item) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("detail_export_ppt_button")
                    ) {
                        Icon(Icons.Rounded.Slideshow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("PPT .pptx")
                    }
                    OutlinedButton(
                        onClick = { viewModel.exportSavedScanPageAsImage(item, pagerState.currentPage, "jpg") },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("detail_export_jpg_button")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Share JPG")
                    }
                    OutlinedButton(
                        onClick = { viewModel.exportSavedScanPageAsImage(item, pagerState.currentPage, "jpeg") },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("detail_export_jpeg_button")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("JPEG")
                    }
                    OutlinedButton(
                        onClick = { viewModel.exportSavedScanPageAsPng(item, pagerState.currentPage) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("detail_export_png_button")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("PNG")
                    }
                    OutlinedButton(
                        onClick = { viewModel.exportSavedScanAsTxt(item) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("detail_export_txt_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.TextSnippet, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("TXT")
                    }
                }
            } else if (generatedQrPreview != null) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = generatedQrPreview!!.asImageBitmap(),
                            contentDescription = "Rendered QR code",
                            modifier = Modifier
                                .size(220.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }
            }

            // QR / Barcode Payload Section
            if (item.qrRawValue.isNotBlank()) {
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.qrFormat.ifBlank { "QR / Barcode Data" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = item.qrType.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = item.qrRawValue,
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                modifier = Modifier.padding(14.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (item.qrType == QrContentType.URL ||
                                item.qrType == QrContentType.UPI ||
                                item.qrType == QrContentType.PHONE ||
                                item.qrType == QrContentType.EMAIL
                            ) {
                                Button(
                                    onClick = {
                                        val uri = when (item.qrType) {
                                            QrContentType.URL, QrContentType.UPI -> Uri.parse(item.qrRawValue)
                                            QrContentType.PHONE -> Uri.parse(
                                                if (item.qrRawValue.startsWith("tel:")) item.qrRawValue
                                                else "tel:${item.qrRawValue}"
                                            )
                                            QrContentType.EMAIL -> Uri.parse(
                                                if (item.qrRawValue.startsWith("mailto:")) item.qrRawValue
                                                else "mailto:${item.qrRawValue}"
                                            )
                                        }
                                        if (uri != null) {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, uri).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (item.qrType == QrContentType.UPI) "Pay UPI" else "Open")
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("ScanCraft QR", item.qrRawValue))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_copy_qr_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy")
                            }
                        }
                    }
                }
            }

            // Folder Assignment Strip
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Text("Folder", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableFolders.forEach { folder ->
                        FilterChip(
                            selected = item.folderName == folder,
                            onClick = { viewModel.moveScanToFolder(item, folder) },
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
                    Icon(Icons.AutoMirrored.Rounded.Label, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Text("Tags", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (availableTags + item.tags).distinct().forEach { tag ->
                        val active = item.tags.any { it.equals(tag, ignoreCase = true) }
                        FilterChip(
                            selected = active,
                            onClick = {
                                val updated = if (active) {
                                    item.tags.filterNot { it.equals(tag, ignoreCase = true) }
                                } else {
                                    item.tags + tag
                                }
                                viewModel.updateSavedScanTags(item, updated)
                            },
                            label = { Text("#$tag") }
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = {
                            newTagInput = ""
                            showAddTagDialog = true
                        },
                        leadingIcon = { Icon(Icons.Rounded.Add, null, modifier = Modifier.size(15.dp)) },
                        label = { Text("Add Tag") },
                        modifier = Modifier.testTag("detail_add_tag_button")
                    )
                }
            }

            // Editable Invoice & GST Details Card + CSV Export
            if (item.kind == ScanKind.RECEIPT || item.invoice.hasAnyField()) {
                var editInvoice by remember(item.id, item.invoice) { mutableStateOf(item.invoice) }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ReceiptLong, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Text("Invoice & GST Details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                            TextButton(onClick = { viewModel.exportInvoicesCsv(listOf(item)) }) {
                                Icon(Icons.Rounded.TableChart, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("CSV")
                            }
                        }
                        OutlinedTextField(
                            value = editInvoice.vendorName,
                            onValueChange = { editInvoice = editInvoice.copy(vendorName = it) },
                            label = { Text("Vendor Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = editInvoice.invoiceNumber,
                                onValueChange = { editInvoice = editInvoice.copy(invoiceNumber = it) },
                                label = { Text("Invoice #") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = editInvoice.invoiceDate,
                                onValueChange = { editInvoice = editInvoice.copy(invoiceDate = it) },
                                label = { Text("Date") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = editInvoice.gstin,
                                onValueChange = { editInvoice = editInvoice.copy(gstin = it.uppercase()) },
                                label = { Text("GSTIN") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                            OutlinedTextField(
                                value = editInvoice.totalAmount,
                                onValueChange = { editInvoice = editInvoice.copy(totalAmount = it) },
                                label = { Text("Total") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (editInvoice != item.invoice) {
                            Button(
                                onClick = { viewModel.updateSavedScanInvoice(item, editInvoice) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Save Invoice Fields")
                            }
                        }
                    }
                }
            }

            // Extracted OCR Text Card
            if (item.extractedText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Extracted Text (OCR)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row {
                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("ScanCraft OCR", item.extractedText))
                                    },
                                    modifier = Modifier.testTag("detail_copy_ocr_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy extracted text")
                                }
                                IconButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, item.extractedText)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share Extracted Text"))
                                    }
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share extracted text")
                                }
                            }
                        }

                        Text(
                            text = item.extractedText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Bottom Export & Share Dock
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
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (item.pagePaths.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            val activePath = item.pagePaths.getOrNull(pagerState.currentPage)
                            if (activePath != null) {
                                viewModel.shareImagePath(activePath, item.title)
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_share_image_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Share Image")
                    }
                }

                Button(
                    onClick = { viewModel.openPdfExportForScan(item) },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("detail_export_pdf_button")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (item.kind == ScanKind.QR_CODE && item.pagePaths.isEmpty()) "Export PDF" else "Compile & Share PDF",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Scan") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Title") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameScan(item, renameText)
                        showRenameDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Scan?") },
            text = { Text("This will permanently remove \"${item.title}\" and its local scanned pages from your device.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteScan(item)
                        onNavigateBack()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showOcrLangDialog) {
        MultiLanguageOcrDialog(
            subtitle = "Choose any of India's 22 scheduled languages or global languages for Page ${pagerState.currentPage + 1}:",
            onSelectLanguage = { lang ->
                showOcrLangDialog = false
                viewModel.runMultiLanguageOcrOnSavedScan(item, pagerState.currentPage, lang)
            },
            onDismiss = { showOcrLangDialog = false }
        )
    }

    if (showTranslateLangDialog) {
        MultiLanguageOcrDialog(
            subtitle = "Translate Page ${pagerState.currentPage + 1} with Gemini AI into any of India's 22 scheduled or global languages:",
            onSelectLanguage = { lang ->
                showTranslateLangDialog = false
                viewModel.runAiTranslateOnSavedScan(item, pagerState.currentPage, lang)
            },
            onDismiss = { showTranslateLangDialog = false }
        )
    }

    aiAssistantResult?.let { (resultTitle, resultBody) ->
        AlertDialog(
            onDismissRequest = { viewModel.clearAiAssistantResult() },
            icon = {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = OpticalCobalt
                )
            },
            title = {
                Text(
                    text = resultTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = resultBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createNewPdfDocument(
                            title = resultTitle.take(48),
                            subtitle = "Generated by PDF Scaner AI from \"${item.title}\"",
                            bodyText = resultBody,
                            pageStyle = PdfPageStyle.CLEAN_WHITE,
                            signaturePath = null,
                            onCreated = {
                                viewModel.clearAiAssistantResult()
                            }
                        )
                    },
                    modifier = Modifier.testTag("ai_result_save_pdf_button")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save as PDF")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText(resultTitle, resultBody))
                            viewModel.clearAiAssistantResult()
                        }
                    ) {
                        Text("Copy")
                    }
                    TextButton(onClick = { viewModel.clearAiAssistantResult() }) {
                        Text("Close")
                    }
                }
            }
        )
    }

    if (showAddTagDialog) {
        AlertDialog(
            onDismissRequest = { showAddTagDialog = false },
            title = { Text("Add Custom Tag") },
            text = {
                OutlinedTextField(
                    value = newTagInput,
                    onValueChange = { newTagInput = it.take(24) },
                    label = { Text("Tag name") },
                    placeholder = { Text("e.g., Passport, Urgent, Tax") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newTagInput.isNotBlank(),
                    onClick = {
                        viewModel.updateSavedScanTags(item, item.tags + newTagInput.trim())
                        showAddTagDialog = false
                    }
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTagDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPdfReader && item.pagePaths.isNotEmpty()) {
        PdfReaderDialog(
            title = item.title,
            pagePaths = item.pagePaths,
            initialPage = pagerState.currentPage,
            onSignPage = { pageIdx ->
                showPdfReader = false
                openAnnotationStudio(pageIdx, AnnotationTool.SIGNATURE)
            },
            onCommentPage = { pageIdx ->
                showPdfReader = false
                openAnnotationStudio(pageIdx, AnnotationTool.NOTE)
            },
            onDismiss = { showPdfReader = false }
        )
    }

    val activeAnnotTool = annotationToolToOpen
    val activeAnnotBitmap = annotationBaseBitmap
    if (activeAnnotTool != null && activeAnnotBitmap != null) {
        AnnotationStudioDialog(
            baseBitmap = activeAnnotBitmap,
            initialLayer = PageAnnotationLayer(),
            initialTool = activeAnnotTool,
            onApply = { layer ->
                annotationToolToOpen = null
                viewModel.applyAnnotationToSavedScanPage(item, annotationTargetPage, layer)
            },
            onDismiss = { annotationToolToOpen = null }
        )
    }
}

private fun formatFullDate(timestampMs: Long): String {
    val sdf = SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault())
    return sdf.format(Date(timestampMs))
}
