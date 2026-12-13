package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.PdfExportRequest
import com.example.ui.ScannerViewModel
import com.example.ui.theme.LaserEmerald
import com.example.ui.theme.OpticalCobalt
import com.example.ui.theme.ReceiptAmber
import com.example.util.PdfCompileOptions
import com.example.util.PdfPageSize
import com.example.util.PdfPrintManager
import com.example.util.PdfQuality
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfExportSheet(
    request: PdfExportRequest,
    viewModel: ScannerViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var pdfTitle by remember(request) { mutableStateOf(request.title) }
    var pageSize by remember(request) { mutableStateOf(viewModel.defaultPdfPageSize.value) }
    var quality by remember(request) { mutableStateOf(viewModel.defaultPdfQuality.value) }
    var includePageNumbers by remember { mutableStateOf(request.pageCount > 1) }
    var passwordProtectEnabled by remember { mutableStateOf(false) }
    var pdfPassword by remember { mutableStateOf("") }

    var compiledFile by remember { mutableStateOf<File?>(null) }
    var isCompiling by remember { mutableStateOf(true) }

    val saveToCloudOrFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destinationUri ->
        val file = compiledFile
        if (destinationUri != null && file != null) {
            viewModel.saveCompiledPdfToUri(file, destinationUri)
            onDismiss()
        }
    }

    val effectivePassword = if (passwordProtectEnabled) pdfPassword.trim() else ""

    LaunchedEffect(request, pdfTitle, pageSize, quality, includePageNumbers, effectivePassword) {
        isCompiling = true
        if (effectivePassword.isNotEmpty()) {
            delay(280)
        }
        compiledFile = viewModel.compilePdfFile(
            request = request,
            options = PdfCompileOptions(
                title = pdfTitle.ifBlank { request.title },
                pageSize = pageSize,
                quality = quality,
                includePageNumbers = includePageNumbers,
                password = effectivePassword
            )
        )
        isCompiling = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (effectivePassword.isNotEmpty()) Icons.Rounded.Lock else Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (effectivePassword.isNotEmpty()) "Encrypted PDF Export" else "Compile & Share PDF",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        val sizeText = when {
                            isCompiling -> "Compiling ${request.pageCount} ${if (request.pageCount == 1) "page" else "pages"}…"
                            compiledFile != null -> buildString {
                                append("${request.pageCount} ${if (request.pageCount == 1) "page" else "pages"} • ${formatPdfSize(compiledFile!!.length())}")
                                if (effectivePassword.isNotEmpty()) append(" • RC4-128 Locked")
                            }
                            else -> "Unable to compile PDF"
                        }
                        Text(
                            text = sizeText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (!isCompiling && compiledFile != null) LaserEmerald
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isCompiling) {
                    CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                }
            }

            // Filename Input
            OutlinedTextField(
                value = pdfTitle,
                onValueChange = { pdfTitle = it },
                label = { Text("PDF File Name") },
                suffix = { Text(".pdf") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pdf_export_filename_input")
            )

            // Page Size & Compression / Quality Options
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Page Size",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PdfPageSize.entries.forEach { size ->
                        FilterChip(
                            selected = pageSize == size,
                            onClick = { pageSize = size },
                            label = { Text(size.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }

                Text(
                    text = "Quality & Portal Compression",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PdfQuality.entries.forEach { q ->
                        FilterChip(
                            selected = quality == q,
                            onClick = { quality = q },
                            label = { Text(q.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("pdf_quality_${q.name.lowercase()}")
                        )
                    }
                }

                // Password Protection Toggle
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Password-Protect PDF",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Encrypts file so recipients need a password to open",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = passwordProtectEnabled,
                                onCheckedChange = {
                                    passwordProtectEnabled = it
                                    if (!it) pdfPassword = ""
                                },
                                modifier = Modifier.testTag("pdf_password_toggle")
                            )
                        }

                        if (passwordProtectEnabled) {
                            OutlinedTextField(
                                value = pdfPassword,
                                onValueChange = { pdfPassword = it.take(32) },
                                label = { Text("Enter PDF Open Password") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pdf_password_input")
                            )
                        }
                    }
                }

                if (request.pageCount > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Add page numbers (Page 1 of ${request.pageCount})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Switch(
                            checked = includePageNumbers,
                            onCheckedChange = { includePageNumbers = it }
                        )
                    }
                }
            }

            // One-Tap Share Destinations Grid
            Text(
                text = "One-Tap Share & Backup",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val readyFile = compiledFile
            val enabled = !isCompiling && readyFile != null && (!passwordProtectEnabled || pdfPassword.isNotBlank())

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExportDestinationCard(
                    title = "WhatsApp",
                    subtitle = "Direct send",
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    accent = Color(0xFF16A34A),
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_pdf_whatsapp_button"),
                    onClick = {
                        readyFile?.let {
                            viewModel.sharePdfViaWhatsApp(it, pdfTitle.ifBlank { request.title })
                            onDismiss()
                        }
                    }
                )

                ExportDestinationCard(
                    title = "Email",
                    subtitle = "Gmail, Mail",
                    icon = Icons.Rounded.Email,
                    accent = OpticalCobalt,
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_pdf_email_button"),
                    onClick = {
                        readyFile?.let {
                            viewModel.sharePdfViaEmail(it, pdfTitle.ifBlank { request.title }, request.pageCount)
                            onDismiss()
                        }
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExportDestinationCard(
                    title = "Telegram",
                    subtitle = "Fast share",
                    icon = Icons.AutoMirrored.Rounded.Send,
                    accent = Color(0xFF0284C7),
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_pdf_telegram_button"),
                    onClick = {
                        readyFile?.let {
                            viewModel.sharePdfViaTelegram(it, pdfTitle.ifBlank { request.title })
                            onDismiss()
                        }
                    }
                )

                ExportDestinationCard(
                    title = "Google Drive",
                    subtitle = "Cloud backup",
                    icon = Icons.Rounded.CloudUpload,
                    accent = Color(0xFF4F46E5),
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_pdf_cloud_button"),
                    onClick = {
                        readyFile?.let {
                            viewModel.sharePdfToCloud(it, pdfTitle.ifBlank { request.title })
                            onDismiss()
                        }
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExportDestinationCard(
                    title = "Bluetooth / All",
                    subtitle = "Nearby & apps",
                    icon = Icons.Rounded.Bluetooth,
                    accent = Color(0xFF0D9488),
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_pdf_messaging_button"),
                    onClick = {
                        readyFile?.let {
                            viewModel.sharePdfViaMessaging(it, pdfTitle.ifBlank { request.title })
                            onDismiss()
                        }
                    }
                )

                ExportDestinationCard(
                    title = "Save to Files",
                    subtitle = "Save .pdf",
                    icon = Icons.Rounded.SaveAlt,
                    accent = ReceiptAmber,
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_pdf_save_files_button"),
                    onClick = {
                        val safeName = pdfTitle.ifBlank { request.title }
                            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                            .trim()
                            .ifEmpty { "PDF_Scaner_Document" }
                        saveToCloudOrFilesLauncher.launch("$safeName.pdf")
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExportDestinationCard(
                    title = "Dropbox",
                    subtitle = "Cloud sync",
                    icon = Icons.Rounded.CloudUpload,
                    accent = Color(0xFF0061FF),
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_pdf_dropbox_button"),
                    onClick = {
                        readyFile?.let {
                            viewModel.sharePdfToDropbox(it, pdfTitle.ifBlank { request.title })
                            onDismiss()
                        }
                    }
                )

                ExportDestinationCard(
                    title = "OneDrive",
                    subtitle = "Microsoft Cloud",
                    icon = Icons.Rounded.CloudUpload,
                    accent = Color(0xFF0364B8),
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_pdf_onedrive_button"),
                    onClick = {
                        readyFile?.let {
                            viewModel.sharePdfToOneDrive(it, pdfTitle.ifBlank { request.title })
                            onDismiss()
                        }
                    }
                )
            }

            ExportDestinationCard(
                title = "Wireless Print (Wi-Fi / Mopria / AirPrint)",
                subtitle = "Send directly to any nearby wireless printer",
                icon = Icons.Rounded.Print,
                accent = OpticalCobalt,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("export_pdf_print_button"),
                onClick = {
                    readyFile?.let { file ->
                        PdfPrintManager.printPdfFile(
                            context = context,
                            pdfFile = file,
                            jobTitle = pdfTitle.ifBlank { request.title }
                        )
                        onDismiss()
                    }
                }
            )

            if (request.imagePaths.isNotEmpty()) {
                ExportDestinationCard(
                    title = "Save Scanned File as JPG",
                    subtitle = "Saves HD .jpg directly to Pictures/PDF Scaner Gallery",
                    icon = Icons.Rounded.Image,
                    accent = LaserEmerald,
                    enabled = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_save_jpg_gallery_button"),
                    onClick = {
                        viewModel.savePdfExportRequestAsJpgToGallery(
                            request.copy(title = pdfTitle.ifBlank { request.title })
                        )
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
private fun ExportDestinationCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.45f else 0.2f),
        border = BorderStroke(
            1.dp,
            if (enabled) accent.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = if (enabled) 0.14f else 0.06f),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatPdfSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.getDefault(), "%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.getDefault(), "%.2f MB", mb)
}
