package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.CropMode
import com.example.data.model.ScanFilter
import com.example.ui.AccountSummary
import com.example.ui.ScannerViewModel
import com.example.ui.components.MultiLanguageOcrDialog
import com.example.ui.theme.LaserEmerald
import com.example.ui.theme.OpticalCobalt
import com.example.ui.theme.ReceiptAmber
import com.example.util.AppRole
import com.example.util.AppThemeMode
import com.example.util.PdfPageSize
import com.example.util.PdfQuality
import com.example.util.SecurityVault
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: ScannerViewModel,
    contentPadding: PaddingValues,
    themeMode: AppThemeMode,
    onThemeModeChanged: (AppThemeMode) -> Unit,
    onOpenPrivacyPolicy: () -> Unit = {},
    onOpenTermsOfService: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val account = viewModel.accountSummary
    val allScans by viewModel.allScans.collectAsStateWithLifecycle()
    val cloudScans by viewModel.cloudScans.collectAsStateWithLifecycle()
    val preferredCropMode by viewModel.preferredCropMode.collectAsStateWithLifecycle()
    val defaultScanFilter by viewModel.defaultScanFilter.collectAsStateWithLifecycle()
    val aiAutoEnhanceOnCapture by viewModel.aiAutoEnhanceOnCapture.collectAsStateWithLifecycle()
    val autoSaveJpgEnabled by viewModel.autoSaveJpgEnabled.collectAsStateWithLifecycle()
    val defaultPdfPageSize by viewModel.defaultPdfPageSize.collectAsStateWithLifecycle()
    val defaultPdfQuality by viewModel.defaultPdfQuality.collectAsStateWithLifecycle()
    val defaultOcrLanguage by viewModel.defaultOcrLanguage.collectAsStateWithLifecycle()
    val securitySettings by viewModel.securitySettings.collectAsStateWithLifecycle()
    val storageBytes by viewModel.storageBytes.collectAsStateWithLifecycle()

    var showOcrLanguageDialog by remember { mutableStateOf(false) }
    var showPinEditor by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var showClearHistoryDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = contentPadding.calculateTopPadding() + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item(key = "settings_header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.settings_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. Account & Cloud Sync Card
            item(key = "settings_account") {
                SettingsSectionCard(
                    title = "Account & Cloud Sync",
                    icon = if (account.isGuest) Icons.Rounded.PersonOutline else Icons.Rounded.CloudDone,
                    accentColor = if (account.isGuest) ReceiptAmber else LaserEmerald
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SettingsAccountAvatar(account = account)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = account.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = account.email ?: "Signed in with Google",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = (if (account.isGuest) ReceiptAmber else LaserEmerald).copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = if (account.isGuest) {
                                        "On-device only • ${allScans.size} local scans"
                                    } else {
                                        "Cloud Sync active • ${cloudScans.size} synced"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (account.isGuest) ReceiptAmber else LaserEmerald,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (account.isGuest) "Sign In with Google for Cloud Sync" else "Sign Out"
                        )
                    }
                }
            }

            // 2. Appearance & Theme Card
            item(key = "settings_appearance") {
                SettingsSectionCard(
                    title = "Appearance",
                    icon = Icons.Rounded.Palette,
                    accentColor = OpticalCobalt
                ) {
                    Text(
                        text = "App Theme",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Switch between system default, crisp studio light, or low-glare dark mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            val selected = themeMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { onThemeModeChanged(mode) },
                                label = { Text(mode.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OpticalCobalt,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_theme_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // 3. Scanning & AI Capture Defaults
            item(key = "settings_scanning") {
                SettingsSectionCard(
                    title = "Scanning & AI Capture",
                    icon = Icons.Rounded.DocumentScanner,
                    accentColor = OpticalCobalt
                ) {
                    // Default Crop Mode
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Crop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Default Crop Mode",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CropMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferredCropMode == mode,
                                onClick = { viewModel.setPreferredCropMode(mode) },
                                label = { Text(mode.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OpticalCobalt,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_crop_${mode.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    // Default Optical Filter
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ColorLens,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Default Optical Filter",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ScanFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = defaultScanFilter == filter,
                                onClick = { viewModel.setDefaultScanFilter(filter) },
                                label = { Text(filter.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OpticalCobalt,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.testTag("settings_filter_${filter.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    // AI Auto Enhance on Capture
                    SettingsSwitchRow(
                        icon = Icons.Rounded.AutoFixHigh,
                        iconTint = OpticalCobalt,
                        title = "AI Auto Enhancement on Capture",
                        subtitle = "Automatically sharpen lighting, contrast, and text clarity on new scans.",
                        checked = aiAutoEnhanceOnCapture,
                        onCheckedChange = { viewModel.setAiAutoEnhanceOnCapture(it) },
                        testTag = "settings_ai_enhance_switch"
                    )

                    Spacer(Modifier.height(10.dp))

                    // Auto-Save Scans as JPG to Gallery
                    SettingsSwitchRow(
                        icon = Icons.Rounded.PhotoLibrary,
                        iconTint = LaserEmerald,
                        title = "Auto-Save Scans as JPG",
                        subtitle = "Save high-quality JPG copies directly into your device Gallery.",
                        checked = autoSaveJpgEnabled,
                        onCheckedChange = { viewModel.setAutoSaveJpgEnabled(it) },
                        testTag = "settings_auto_jpg_switch"
                    )
                }
            }

            // 4. PDF Export & Multi-Language OCR Preferences
            item(key = "settings_pdf_ocr") {
                SettingsSectionCard(
                    title = "PDF Export & OCR Language",
                    icon = Icons.Rounded.PictureAsPdf,
                    accentColor = Color(0xFFDC2626)
                ) {
                    Text(
                        text = "Default PDF Page Size",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PdfPageSize.entries.forEach { size ->
                            FilterChip(
                                selected = defaultPdfPageSize == size,
                                onClick = { viewModel.setDefaultPdfPageSize(size) },
                                label = { Text(size.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OpticalCobalt,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_pdf_size_${size.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = "Default PDF Quality",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PdfQuality.entries.forEach { quality ->
                            FilterChip(
                                selected = defaultPdfQuality == quality,
                                onClick = { viewModel.setDefaultPdfQuality(quality) },
                                label = { Text(quality.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OpticalCobalt,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.testTag("settings_pdf_quality_${quality.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    // Default OCR Language Row (All 22 Indian + Global Languages)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showOcrLanguageDialog = true }
                            .testTag("settings_ocr_language_row")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = null,
                                tint = OpticalCobalt,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Default OCR Language",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = defaultOcrLanguage.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OpticalCobalt,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Choose OCR language",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 5. Security, Roles & App Lock
            item(key = "settings_security") {
                SettingsSectionCard(
                    title = "Security, Roles & App Lock",
                    icon = Icons.Rounded.Security,
                    accentColor = Color(0xFF7C3AED)
                ) {
                    Text(
                        text = "Active Workspace Role",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = securitySettings.activeRole.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppRole.entries.forEach { role ->
                            FilterChip(
                                selected = securitySettings.activeRole == role,
                                onClick = { viewModel.setActiveRole(role) },
                                label = { Text(role.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF7C3AED),
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_role_${role.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Color(0xFF7C3AED),
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = if (securitySettings.hasPin) "Vault & App PIN Active" else "Set App & Vault PIN",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (securitySettings.hasPin) {
                                        "Protects locked KYC documents and app launch."
                                    } else {
                                        "Create a 4–6 digit PIN to lock sensitive scans."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                pinInput = ""
                                showPinEditor = !showPinEditor
                            },
                            modifier = Modifier.testTag("settings_edit_pin_button")
                        ) {
                            Text(if (securitySettings.hasPin) "Change" else "Set PIN")
                        }
                    }

                    if (showPinEditor) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinInput = it },
                            label = { Text("Enter 4–6 digit PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_pin_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.configurePin(pinInput)
                                    pinInput = ""
                                    showPinEditor = false
                                },
                                enabled = pinInput.length in 4..6,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_save_pin_button")
                            ) {
                                Text("Save PIN")
                            }
                            if (securitySettings.hasPin) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.removePin()
                                        pinInput = ""
                                        showPinEditor = false
                                    },
                                    modifier = Modifier.testTag("settings_remove_pin_button")
                                ) {
                                    Text("Remove")
                                }
                            }
                        }
                    }

                    if (securitySettings.hasPin) {
                        Spacer(Modifier.height(10.dp))
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Lock,
                            iconTint = Color(0xFF7C3AED),
                            title = "Require PIN on App Launch",
                            subtitle = "Ask for PIN or biometrics whenever PDF Scaner opens.",
                            checked = securitySettings.appLockEnabled,
                            onCheckedChange = { viewModel.setAppLockEnabled(it) },
                            testTag = "settings_app_lock_switch"
                        )
                    }

                    if (SecurityVault.canUseNativeBiometric()) {
                        Spacer(Modifier.height(10.dp))
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Fingerprint,
                            iconTint = LaserEmerald,
                            title = "Fingerprint / Face Unlock",
                            subtitle = "Use device biometrics to unlock the app and locked KYC scans.",
                            checked = securitySettings.biometricEnabled,
                            onCheckedChange = { viewModel.setBiometricEnabled(it) },
                            testTag = "settings_biometric_switch"
                        )
                    }
                }
            }

            // 6. Storage, Data & About
            item(key = "settings_storage_about") {
                SettingsSectionCard(
                    title = "Storage & About",
                    icon = Icons.Rounded.Storage,
                    accentColor = ReceiptAmber
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "On-Device Scan Storage",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${allScans.size} documents • ${formatSettingsBytes(storageBytes)} used locally",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (allScans.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { showClearHistoryDialog = true },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                modifier = Modifier.testTag("settings_clear_history_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Clear All")
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "${stringResource(R.string.app_name)} • Version 3.0",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "HD Document Scanner, AI Cleanup, 22 Indian & Global OCR Languages, PDF Converter & Encrypted Vault.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 7. Legal & Privacy (Privacy Policy & Terms of Service)
            item(key = "settings_legal") {
                SettingsSectionCard(
                    title = stringResource(R.string.legal_section_title),
                    icon = Icons.Rounded.Policy,
                    accentColor = LaserEmerald
                ) {
                    SettingsNavigationRow(
                        icon = Icons.Rounded.Policy,
                        iconTint = LaserEmerald,
                        title = stringResource(R.string.privacy_policy_title),
                        subtitle = stringResource(R.string.privacy_policy_subtitle),
                        testTag = "settings_privacy_policy_row",
                        onClick = onOpenPrivacyPolicy
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsNavigationRow(
                        icon = Icons.Rounded.Gavel,
                        iconTint = OpticalCobalt,
                        title = stringResource(R.string.terms_of_service_title),
                        subtitle = stringResource(R.string.terms_of_service_subtitle),
                        testTag = "settings_terms_of_service_row",
                        onClick = onOpenTermsOfService
                    )
                }
            }
        }
    }

    if (showOcrLanguageDialog) {
        MultiLanguageOcrDialog(
            subtitle = "Choose your preferred OCR recognition language (all 22 Indian languages + global languages supported).",
            onSelectLanguage = { selected ->
                viewModel.setDefaultOcrLanguage(selected)
                showOcrLanguageDialog = false
            },
            onDismiss = { showOcrLanguageDialog = false }
        )
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = { Text("Clear all local scans?") },
            text = {
                Text("This permanently deletes all ${allScans.size} scanned documents and cached pages stored on this device.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllHistory()
                        showClearHistoryDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("settings_confirm_clear_history")
                ) {
                    Text("Delete All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsNavigationRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsAccountAvatar(account: AccountSummary) {
    if (!account.photoUrl.isNullOrBlank()) {
        AsyncImage(
            model = account.photoUrl,
            contentDescription = account.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
        )
    } else {
        Surface(
            shape = CircleShape,
            color = (if (account.isGuest) ReceiptAmber else OpticalCobalt).copy(alpha = 0.16f),
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = account.displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "P",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (account.isGuest) ReceiptAmber else OpticalCobalt
                )
            }
        }
    }
}

private fun formatSettingsBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.getDefault(), "%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.getDefault(), "%.1f MB", mb)
}
