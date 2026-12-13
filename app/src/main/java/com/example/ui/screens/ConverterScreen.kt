package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.ConverterUiState
import com.example.ui.ScannerViewModel
import com.example.ui.theme.LaserEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OpticalCobalt
import com.example.ui.theme.ReceiptAmber
import com.example.util.ConversionResult
import com.example.util.ConversionTool
import com.example.util.PdfPageSize
import com.example.util.PdfQuality
import android.net.Uri
import java.io.File
import java.util.Locale

@Composable
fun ConverterScreen(
    viewModel: ScannerViewModel,
    contentPadding: PaddingValues
) {
    val state by viewModel.converterState.collectAsStateWithLifecycle()
    var pendingTool by remember { mutableStateOf<ConversionTool?>(null) }
    var selectedPdfPageSize by remember { mutableStateOf(PdfPageSize.A4) }
    var selectedCompressQuality by remember { mutableStateOf(PdfQuality.PORTAL_SMALL) }
    var pendingSaveFile by remember { mutableStateOf<Pair<File, String>?>(null) }
    var pendingSplitPdfUri by remember { mutableStateOf<Uri?>(null) }
    var splitPageRangeInput by remember { mutableStateOf("1-2") }

    val pickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val tool = pendingTool
        if (uri != null && tool != null) {
            when (tool) {
                ConversionTool.PDF_TO_WORD -> viewModel.convertPdfToWord(uri)
                ConversionTool.PDF_TO_EXCEL -> viewModel.convertPdfToExcel(uri)
                ConversionTool.PDF_TO_PPT -> viewModel.convertPdfToPowerPoint(uri)
                ConversionTool.PDF_TO_JPG,
                ConversionTool.PDF_TO_JPEG -> viewModel.convertPdfToImages(uri, tool)
                ConversionTool.COMPRESS_PDF -> viewModel.compressPdf(uri, selectedCompressQuality)
                ConversionTool.SPLIT_PDF -> {
                    pendingSplitPdfUri = uri
                    splitPageRangeInput = "1-2"
                }
                else -> Unit
            }
        }
    }

    val pickMultiplePdfsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.mergePdfs(uris)
        }
    }

    val pickWordLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.convertWordToPdf(uri)
        }
    }

    val pickMultipleImagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25)
    ) { uris ->
        val tool = pendingTool ?: ConversionTool.JPG_TO_PDF
        if (uris.isNotEmpty()) {
            viewModel.convertImagesToPdf(
                imageUris = uris,
                tool = tool,
                pageSize = selectedPdfPageSize
            )
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val fileInfo = pendingSaveFile
        if (destUri != null && fileInfo != null) {
            viewModel.saveConvertedFileToUri(fileInfo.first, destUri, fileInfo.second)
        }
    }

    val saveWordLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ConversionTool.PDF_TO_WORD.outputMimeType)
    ) { destUri ->
        val fileInfo = pendingSaveFile
        if (destUri != null && fileInfo != null) {
            viewModel.saveConvertedFileToUri(fileInfo.first, destUri, fileInfo.second)
        }
    }

    val saveExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ConversionTool.PDF_TO_EXCEL.outputMimeType)
    ) { destUri ->
        val fileInfo = pendingSaveFile
        if (destUri != null && fileInfo != null) {
            viewModel.saveConvertedFileToUri(fileInfo.first, destUri, fileInfo.second)
        }
    }

    val savePptLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ConversionTool.PDF_TO_PPT.outputMimeType)
    ) { destUri ->
        val fileInfo = pendingSaveFile
        if (destUri != null && fileInfo != null) {
            viewModel.saveConvertedFileToUri(fileInfo.first, destUri, fileInfo.second)
        }
    }

    val saveImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/jpeg")
    ) { destUri ->
        val fileInfo = pendingSaveFile
        if (destUri != null && fileInfo != null) {
            viewModel.saveConvertedFileToUri(fileInfo.first, destUri, fileInfo.second)
        }
    }

    val saveZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { destUri ->
        val fileInfo = pendingSaveFile
        if (destUri != null && fileInfo != null) {
            viewModel.saveConvertedFileToUri(fileInfo.first, destUri, fileInfo.second)
        }
    }

    val launchTool: (ConversionTool) -> Unit = { tool ->
        pendingTool = tool
        when (tool) {
            ConversionTool.PDF_TO_WORD,
            ConversionTool.PDF_TO_EXCEL,
            ConversionTool.PDF_TO_PPT,
            ConversionTool.PDF_TO_JPG,
            ConversionTool.PDF_TO_JPEG,
            ConversionTool.COMPRESS_PDF,
            ConversionTool.SPLIT_PDF -> {
                pickPdfLauncher.launch(arrayOf("application/pdf"))
            }
            ConversionTool.MERGE_PDF -> {
                pickMultiplePdfsLauncher.launch(arrayOf("application/pdf"))
            }
            ConversionTool.WORD_TO_PDF -> {
                pickWordLauncher.launch(
                    arrayOf(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/msword",
                        "text/plain"
                    )
                )
            }
            ConversionTool.JPG_TO_PDF,
            ConversionTool.JPEG_TO_PDF -> {
                pickMultipleImagesLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 18.dp,
                    end = 18.dp,
                    top = contentPadding.calculateTopPadding() + 14.dp,
                    bottom = contentPadding.calculateBottomPadding() + 28.dp
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header + High-HD Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.converter_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.converter_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = LaserEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, LaserEmerald.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hd,
                            contentDescription = null,
                            tint = LaserEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "HD Quality",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = LaserEmerald
                        )
                    }
                }
            }

            // Active Conversion Progress / Result / Error Panel
            when (val current = state) {
                is ConverterUiState.Idle -> Unit
                is ConverterUiState.Converting -> {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("converter_progress_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = current.tool.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = current.status,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                is ConverterUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${current.tool.title} failed",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = current.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            IconButton(onClick = { viewModel.clearConversionState() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss error")
                            }
                        }
                    }
                }
                is ConverterUiState.Success -> {
                    ConversionResultCard(
                        result = current.result,
                        onDismiss = { viewModel.clearConversionState() },
                        onShare = { shareZip ->
                            viewModel.shareConversionResult(current.result, shareZip = shareZip)
                        },
                        onSavePrimary = {
                            val res = current.result
                            when {
                                res.outputFiles.size > 1 && res.zipArchive != null -> {
                                    pendingSaveFile = res.zipArchive to "ZIP Archive"
                                    saveZipLauncher.launch(res.zipArchive.name)
                                }
                                res.outputFiles.isNotEmpty() -> {
                                    val file = res.outputFiles.first()
                                    pendingSaveFile = file to res.tool.title
                                    when (res.mimeType) {
                                        "application/pdf" -> savePdfLauncher.launch("${res.title}.pdf")
                                        ConversionTool.PDF_TO_WORD.outputMimeType -> saveWordLauncher.launch("${res.title}.docx")
                                        ConversionTool.PDF_TO_EXCEL.outputMimeType -> saveExcelLauncher.launch("${res.title}.xlsx")
                                        ConversionTool.PDF_TO_PPT.outputMimeType -> savePptLauncher.launch("${res.title}.pptx")
                                        else -> saveImageLauncher.launch("${res.title}.${res.tool.outputExtension}")
                                    }
                                }
                            }
                        },
                        onSaveSingleImage = { imageFile ->
                            pendingSaveFile = imageFile to imageFile.name
                            saveImageLauncher.launch(imageFile.name)
                        },
                        onImportToLibrary = {
                            viewModel.importConvertedImagesToLibrary(current.result)
                        }
                    )
                }
            }

            // PDF Output Page Size Selector (for JPG/JPEG to PDF)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "PDF Size:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PdfPageSize.entries.forEach { size ->
                    FilterChip(
                        selected = selectedPdfPageSize == size,
                        onClick = { selectedPdfPageSize = size },
                        label = { Text(size.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("converter_page_size_${size.name.lowercase()}")
                    )
                }
            }

            // Section 1: PDF <-> Office Documents (Word, Excel, PowerPoint)
            Text(
                text = "PDF & Office Documents",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ConversionToolCard(
                    tool = ConversionTool.PDF_TO_WORD,
                    icon = Icons.Rounded.Description,
                    accent = OpticalCobalt,
                    enabled = state !is ConverterUiState.Converting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_pdf_to_word"),
                    onClick = { launchTool(ConversionTool.PDF_TO_WORD) }
                )
                ConversionToolCard(
                    tool = ConversionTool.WORD_TO_PDF,
                    icon = Icons.Rounded.PictureAsPdf,
                    accent = Color(0xFFDC2626),
                    enabled = state !is ConverterUiState.Converting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_word_to_pdf"),
                    onClick = { launchTool(ConversionTool.WORD_TO_PDF) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ConversionToolCard(
                    tool = ConversionTool.PDF_TO_EXCEL,
                    icon = Icons.Rounded.TableChart,
                    accent = Color(0xFF15803D),
                    enabled = state !is ConverterUiState.Converting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_pdf_to_excel"),
                    onClick = { launchTool(ConversionTool.PDF_TO_EXCEL) }
                )
                ConversionToolCard(
                    tool = ConversionTool.PDF_TO_PPT,
                    icon = Icons.Rounded.Slideshow,
                    accent = Color(0xFFD97706),
                    enabled = state !is ConverterUiState.Converting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_pdf_to_ppt"),
                    onClick = { launchTool(ConversionTool.PDF_TO_PPT) }
                )
            }

            // Section 2: PDF to Image Tools (JPG & JPEG)
            Text(
                text = "PDF to High-HD Images",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ConversionToolCard(
                    tool = ConversionTool.PDF_TO_JPG,
                    icon = Icons.Rounded.Image,
                    accent = LaserEmerald,
                    enabled = state !is ConverterUiState.Converting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_pdf_to_jpg"),
                    onClick = { launchTool(ConversionTool.PDF_TO_JPG) }
                )
                ConversionToolCard(
                    tool = ConversionTool.PDF_TO_JPEG,
                    icon = Icons.Rounded.PhotoLibrary,
                    accent = Color(0xFF0D9488),
                    enabled = state !is ConverterUiState.Converting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_pdf_to_jpeg"),
                    onClick = { launchTool(ConversionTool.PDF_TO_JPEG) }
                )
            }

            // Section 3: Image to PDF Tools (JPG & JPEG)
            Text(
                text = "Images to Print-Ready PDF",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ConversionToolCard(
                    tool = ConversionTool.JPG_TO_PDF,
                    icon = Icons.Rounded.PictureAsPdf,
                    accent = ReceiptAmber,
                    enabled = state !is ConverterUiState.Converting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_jpg_to_pdf"),
                    onClick = { launchTool(ConversionTool.JPG_TO_PDF) }
                )
                ConversionToolCard(
                    tool = ConversionTool.JPEG_TO_PDF,
                    icon = Icons.Rounded.PictureAsPdf,
                    accent = Color(0xFF7C3AED),
                    enabled = state !is ConverterUiState.Converting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_jpeg_to_pdf"),
                    onClick = { launchTool(ConversionTool.JPEG_TO_PDF) }
                )
            }

            // Section 4: PDF Toolkit (Compress, Merge, Split)
            Text(
                text = "PDF Toolkit — Compress, Merge & Split",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Compress Target:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                listOf(PdfQuality.PORTAL_SMALL, PdfQuality.COMPACT, PdfQuality.BALANCED).forEach { q ->
                    FilterChip(
                        selected = selectedCompressQuality == q,
                        onClick = { selectedCompressQuality = q },
                        label = { Text(q.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ConversionToolCard(
                    tool = ConversionTool.COMPRESS_PDF,
                    icon = Icons.Rounded.Compress,
                    accent = Color(0xFFEA580C),
                    enabled = state !is ConverterUiState.Converting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_compress_pdf"),
                    onClick = { launchTool(ConversionTool.COMPRESS_PDF) }
                )
                ConversionToolCard(
                    tool = ConversionTool.MERGE_PDF,
                    icon = Icons.AutoMirrored.Rounded.MergeType,
                    accent = OpticalCobalt,
                    enabled = state !is ConverterUiState.Converting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_merge_pdf"),
                    onClick = { launchTool(ConversionTool.MERGE_PDF) }
                )
            }

            ConversionToolCard(
                tool = ConversionTool.SPLIT_PDF,
                icon = Icons.AutoMirrored.Rounded.CallSplit,
                accent = Color(0xFF0891B2),
                enabled = state !is ConverterUiState.Converting,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tool_split_pdf"),
                onClick = { launchTool(ConversionTool.SPLIT_PDF) }
            )
        }
    }

    val splitUri = pendingSplitPdfUri
    if (splitUri != null) {
        AlertDialog(
            onDismissRequest = { pendingSplitPdfUri = null },
            title = { Text("Split PDF — Extract Pages") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter page numbers or ranges to extract into a new PDF (e.g., 1-3, 5).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = splitPageRangeInput,
                        onValueChange = { splitPageRangeInput = it },
                        label = { Text("Pages") },
                        placeholder = { Text("1-2, 4") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = splitPageRangeInput.isNotBlank(),
                    onClick = {
                        pendingSplitPdfUri = null
                        viewModel.splitPdf(splitUri, splitPageRangeInput)
                    }
                ) {
                    Text("Extract")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSplitPdfUri = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ConversionToolCard(
    tool: ConversionTool,
    icon: ImageVector,
    accent: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.14f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = tool.title,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = tool.badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tool.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ConversionResultCard(
    result: ConversionResult,
    onDismiss: () -> Unit,
    onShare: (Boolean) -> Unit,
    onSavePrimary: () -> Unit,
    onSaveSingleImage: (File) -> Unit,
    onImportToLibrary: () -> Unit
) {
    val totalSizeBytes = remember(result) {
        result.outputFiles.sumOf { it.length() }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, LaserEmerald.copy(alpha = 0.55f)),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("converter_result_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = LaserEmerald,
                        modifier = Modifier.size(26.dp)
                    )
                    Column {
                        Text(
                            text = "${result.tool.title} Ready",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${result.summary} • ${formatFileSize(totalSizeBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close conversion result")
                }
            }

            // Thumbnail Gallery for PDF -> JPG / JPEG outputs
            if (result.mimeType == "image/jpeg" && result.outputFiles.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    result.outputFiles.forEachIndexed { idx, file ->
                        Box(
                            modifier = Modifier
                                .size(width = 86.dp, height = 112.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianBg)
                                .clickable { onSaveSingleImage(file) }
                        ) {
                            AsyncImage(
                                model = file,
                                contentDescription = "Converted page ${idx + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = ObsidianBg.copy(alpha = 0.82f),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(4.dp)
                            ) {
                                Text(
                                    text = "P${idx + 1} .${result.tool.outputExtension}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            } else if (result.extractedPreviewText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = result.extractedPreviewText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Primary Action Row: Share + Save to Files
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onShare(false) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("converter_share_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (result.outputFiles.size > 1) "Share All" else "Share")
                }

                OutlinedButton(
                    onClick = onSavePrimary,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("converter_save_files_button")
                ) {
                    Icon(
                        imageVector = if (result.outputFiles.size > 1 && result.zipArchive != null) {
                            Icons.Rounded.FolderZip
                        } else {
                            Icons.Rounded.SaveAlt
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (result.outputFiles.size > 1 && result.zipArchive != null) "Save ZIP" else "Save File")
                }
            }

            // Secondary Convenience Actions for Multi-Page Image Exports
            if (result.mimeType == "image/jpeg") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onImportToLibrary,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("converter_import_library_button")
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save to Library")
                    }
                    if (result.zipArchive != null) {
                        OutlinedButton(
                            onClick = { onShare(true) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share ZIP")
                        }
                    }
                }
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.getDefault(), "%.2f MB", mb)
}
