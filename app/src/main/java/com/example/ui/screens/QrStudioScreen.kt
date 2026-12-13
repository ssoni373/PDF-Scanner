package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CropMode
import com.example.data.model.QrContentType
import com.example.data.model.ScanKind
import com.example.ui.ScannerViewModel
import com.example.ui.theme.LaserEmerald
import com.example.util.QrCodeGenerator
import java.util.Locale

private data class QrPaletteOption(val name: String, val composeColor: Color, val androidInt: Int)

private val QrPalettes = listOf(
    QrPaletteOption("Obsidian", Color(0xFF0F172A), AndroidColor.parseColor("#0F172A")),
    QrPaletteOption("Cobalt", Color(0xFF1D4ED8), AndroidColor.parseColor("#1D4ED8")),
    QrPaletteOption("Emerald", Color(0xFF059669), AndroidColor.parseColor("#059669")),
    QrPaletteOption("Crimson", Color(0xFF9F1239), AndroidColor.parseColor("#9F1239"))
)

@Composable
fun QrStudioScreen(
    viewModel: ScannerViewModel,
    contentPadding: PaddingValues,
    onSignOut: () -> Unit
) {
    val allScans by viewModel.allScans.collectAsStateWithLifecycle()
    val cloudScans by viewModel.cloudScans.collectAsStateWithLifecycle()
    val preferredCropMode by viewModel.preferredCropMode.collectAsStateWithLifecycle()
    val storageBytes by viewModel.storageBytes.collectAsStateWithLifecycle()
    val account = viewModel.accountSummary

    var selectedType by remember { mutableStateOf(QrContentType.URL) }
    var primaryInput by remember { mutableStateOf("") }
    var wifiPassword by remember { mutableStateOf("") }
    var selectedPalette by remember { mutableStateOf(QrPalettes.first()) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }

    val formattedPayload = remember(selectedType, primaryInput, wifiPassword) {
        val trimmed = primaryInput.trim()
        if (trimmed.isEmpty()) "" else when (selectedType) {
            QrContentType.URL -> if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
            QrContentType.WIFI -> "WIFI:T:WPA;S:$trimmed;P:${wifiPassword.trim()};;"
            QrContentType.PHONE -> "tel:$trimmed"
            QrContentType.EMAIL -> "mailto:$trimmed"
            QrContentType.SMS -> "smsto:$trimmed"
            QrContentType.UPI -> if (trimmed.startsWith("upi://", ignoreCase = true)) trimmed
            else "upi://pay?pa=$trimmed&pn=${wifiPassword.trim().ifEmpty { "Merchant" }}&cu=INR"
            QrContentType.TEXT -> trimmed
        }
    }

    LaunchedEffect(formattedPayload, selectedPalette) {
        qrBitmap = if (formattedPayload.isNotBlank()) {
            QrCodeGenerator.generateQrBitmap(
                content = formattedPayload,
                sizePx = 900,
                foregroundColor = selectedPalette.androidInt
            )
        } else {
            null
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
                    bottom = contentPadding.calculateBottomPadding() + 24.dp
                ),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column {
                Text(
                    text = stringResource(R.string.qr_studio_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.qr_studio_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // QR Generator Workbench Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Content Type Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            QrContentType.URL,
                            QrContentType.UPI,
                            QrContentType.TEXT,
                            QrContentType.WIFI,
                            QrContentType.PHONE,
                            QrContentType.EMAIL
                        ).forEach { type ->
                            FilterChip(
                                selected = selectedType == type,
                                onClick = {
                                    selectedType = type
                                    primaryInput = ""
                                    wifiPassword = ""
                                },
                                label = { Text(type.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("qr_type_${type.name.lowercase()}")
                            )
                        }
                    }

                    val inputLabel = when (selectedType) {
                        QrContentType.URL -> "Website URL (e.g. example.com)"
                        QrContentType.UPI -> "UPI ID / VPA (e.g. shop@upi)"
                        QrContentType.WIFI -> "Wi-Fi Network Name (SSID)"
                        QrContentType.PHONE -> "Phone Number"
                        QrContentType.EMAIL -> "Email Address"
                        QrContentType.SMS -> "Phone Number"
                        QrContentType.TEXT -> "Text or Note"
                    }

                    OutlinedTextField(
                        value = primaryInput,
                        onValueChange = { primaryInput = it },
                        label = { Text(inputLabel) },
                        singleLine = selectedType != QrContentType.TEXT,
                        maxLines = if (selectedType == QrContentType.TEXT) 4 else 1,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("qr_generator_input")
                    )

                    if (selectedType == QrContentType.WIFI || selectedType == QrContentType.UPI) {
                        OutlinedTextField(
                            value = wifiPassword,
                            onValueChange = { wifiPassword = it },
                            label = { Text(if (selectedType == QrContentType.UPI) "Payee Name (Optional)" else "Wi-Fi Password") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("qr_wifi_password_input")
                        )
                    }

                    // Ink Color Swatches
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Code Ink",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            QrPalettes.forEach { palette ->
                                val isSelected = palette == selectedPalette
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape
                                        )
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(palette.composeColor)
                                        .clickable { selectedPalette = palette }
                                )
                            }
                        }
                    }

                    // Live QR Preview Box
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (qrBitmap != null) Color.White else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(236.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (qrBitmap != null) {
                                Image(
                                    bitmap = qrBitmap!!.asImageBitmap(),
                                    contentDescription = "Generated QR code preview",
                                    modifier = Modifier
                                        .size(204.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCode2,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Text(
                                        text = "Type above to generate a live QR code",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                qrBitmap?.let { bmp ->
                                    viewModel.saveGeneratedQrToLibrary(
                                        title = "${selectedType.label}: ${primaryInput.trim().take(24)}",
                                        payload = formattedPayload,
                                        qrBitmap = bmp
                                    )
                                }
                            },
                            enabled = qrBitmap != null,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("qr_save_library_button")
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save")
                        }

                        Button(
                            onClick = {
                                qrBitmap?.let { bmp ->
                                    viewModel.shareBitmapPng(
                                        bitmap = bmp,
                                        fileName = "PDF_Scaner_QR_${System.currentTimeMillis() % 10000}.png"
                                    )
                                }
                            },
                            enabled = qrBitmap != null,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("qr_share_png_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share PNG")
                        }
                    }
                }
            }

            // Local Vault Summary Card
            val docCount = allScans.count { it.kind == ScanKind.DOCUMENT || it.kind == ScanKind.RECEIPT }
            val qrCount = allScans.count { it.kind == ScanKind.QR_CODE }
            val ocrCount = allScans.count { it.kind == ScanKind.OCR_TEXT }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "On-Device Vault",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "All scans stay private on your device • ${formatBytes(storageBytes)} used",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VaultStatPill("Documents", docCount.toString(), Modifier.weight(1f))
                        VaultStatPill("QR & Codes", qrCount.toString(), Modifier.weight(1f))
                        VaultStatPill("OCR Notes", ocrCount.toString(), Modifier.weight(1f))
                    }

                    if (allScans.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { showClearDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clear_vault_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Clear Scan History", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Account, Cloud Sync & Default Crop Mode Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = LaserEmerald
                        )
                        Column {
                            Text(
                                text = account.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (account.isGuest) {
                                    "Guest Mode • Local encrypted storage"
                                } else {
                                    buildString {
                                        if (!account.email.isNullOrBlank()) {
                                            append(account.email)
                                            append(" • ")
                                        }
                                        append("${cloudScans.size} synced")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Default Scanner Crop Mode",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CropMode.entries.forEach { mode ->
                                val isSelected = preferredCropMode == mode
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.setPreferredCropMode(mode) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (mode == CropMode.AUTO) Icons.Rounded.AutoFixHigh else Icons.Rounded.Crop,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(mode.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("studio_crop_${mode.name.lowercase()}")
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            tint = if (account.isGuest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (account.isGuest) "Sign In with Google" else stringResource(R.string.action_sign_out),
                            color = if (account.isGuest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear All Scans?") },
            text = { Text("This deletes all ${allScans.size} saved documents, QR scans, and images stored on this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        viewModel.clearAllHistory()
                    }
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun VaultStatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.getDefault(), "%.2f MB", mb)
}
