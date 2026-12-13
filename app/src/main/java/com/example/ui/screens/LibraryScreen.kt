package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PhotoCameraFront
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.CropMode
import com.example.data.model.ScanItem
import com.example.data.model.ScanKind
import com.example.data.model.ScannerMode
import com.example.ui.AccountSummary
import com.example.ui.ScannerViewModel
import com.example.ui.SecuritySettingsState
import com.example.ui.components.CreatePdfStudioDialog
import com.example.ui.components.IdPhotoMakerDialog
import com.example.ui.components.SignatureStudioDialog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LaserEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OpticalCobalt
import com.example.ui.theme.OpticalCobaltLight
import com.example.ui.theme.ReceiptAmber
import com.example.util.AppRole
import com.example.util.PdfPrintManager
import com.example.util.SecurityVault
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryScreen(
    viewModel: ScannerViewModel,
    contentPadding: PaddingValues,
    onLaunchScanner: (ScannerMode) -> Unit,
    onOpenEditor: () -> Unit,
    onOpenDetail: (Long) -> Unit,
    onOpenSettings: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scans by viewModel.filteredScans.collectAsStateWithLifecycle()
    val allScans by viewModel.allScans.collectAsStateWithLifecycle()
    val cloudScans by viewModel.cloudScans.collectAsStateWithLifecycle()
    val preferredCropMode by viewModel.preferredCropMode.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedKind by viewModel.selectedKindFilter.collectAsStateWithLifecycle()
    val selectedFolder by viewModel.selectedFolderFilter.collectAsStateWithLifecycle()
    val selectedTag by viewModel.selectedTagFilter.collectAsStateWithLifecycle()
    val availableFolders by viewModel.availableFolders.collectAsStateWithLifecycle()
    val availableTags by viewModel.availableTags.collectAsStateWithLifecycle()
    val securitySettings by viewModel.securitySettings.collectAsStateWithLifecycle()
    val autoSaveJpgEnabled by viewModel.autoSaveJpgEnabled.collectAsStateWithLifecycle()
    val aiAutoEnhanceOnCapture by viewModel.aiAutoEnhanceOnCapture.collectAsStateWithLifecycle()
    val isOpeningExternalPdf by viewModel.isOpeningExternalPdf.collectAsStateWithLifecycle()
    val isCreatingPdf by viewModel.isCreatingPdf.collectAsStateWithLifecycle()
    val account = viewModel.accountSummary

    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedScanIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showIdPhotoMaker by remember { mutableStateOf(false) }
    var showCreatePdfDialog by remember { mutableStateOf(false) }
    var showSignatureStudio by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var lockedItemPendingUnlock by remember { mutableStateOf<ScanItem?>(null) }
    var unlockPinInput by remember { mutableStateOf("") }
    var unlockError by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.handleImportedUri(
                uri = uri,
                mode = ScannerMode.DOCUMENT,
                cropMode = preferredCropMode,
                onReadyForEditor = onOpenEditor,
                onAppendedToExisting = {}
            )
        }
    }

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.openExternalPdfForViewing(uri, onOpened = onOpenDetail)
        }
    }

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
                bottom = contentPadding.calculateBottomPadding() + if (multiSelectMode) 96.dp else 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Studio Header with Signed-In Account Pill
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (account.isGuest) Icons.Rounded.PersonOutline else Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = if (account.isGuest) ReceiptAmber else LaserEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (account.isGuest) {
                                    "Guest • ${preferredCropMode.label} • ${securitySettings.activeRole.label}"
                                } else {
                                    "${preferredCropMode.label} • ${cloudScans.size} synced • ${securitySettings.activeRole.label}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            tonalElevation = 1.dp,
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("library_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = stringResource(R.string.settings_title),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { showAccountDialog = true }
                                .testTag("library_account_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 5.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                UserAvatarCircle(account = account, sizeDp = 32)
                                Text(
                                    text = account.displayName.substringBefore(" ").take(10),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Hero Studio Banner
            item(key = "hero_banner") {
                HeroStudioCard(
                    cropMode = preferredCropMode,
                    onSelectCropMode = { viewModel.setPreferredCropMode(it) },
                    onScanNow = { onLaunchScanner(ScannerMode.DOCUMENT) }
                )
            }

            // Open PDF Banner Card
            item(key = "open_pdf_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, LaserEmerald.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = !isOpeningExternalPdf) {
                            openPdfLauncher.launch(arrayOf("application/pdf"))
                        }
                        .testTag("library_open_pdf_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = LaserEmerald.copy(alpha = 0.14f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isOpeningExternalPdf) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PictureAsPdf,
                                        contentDescription = null,
                                        tint = LaserEmerald,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isOpeningExternalPdf) "Opening PDF…" else "Open PDF from Device",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "View, Sign, Comment, AI Summarize & Convert any PDF",
                                style = MaterialTheme.typography.labelSmall,
                                color = LaserEmerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Make New PDF & Create Signature Primary Studio Strip
            item(key = "make_pdf_and_signature") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showCreatePdfDialog = true }
                            .testTag("library_make_new_pdf_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.NoteAdd,
                                        contentDescription = "Make New PDF",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Make New PDF",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = "Templates, AI & Photos",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, ReceiptAmber.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showSignatureStudio = true }
                            .testTag("library_create_signature_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = ReceiptAmber.copy(alpha = 0.16f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Draw,
                                        contentDescription = "Create Signature",
                                        tint = ReceiptAmber,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Create Signature",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = "Draw, Type & Save PNG",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ReceiptAmber,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Quick Actions Row (Scan, ID/KYC, Book, QR/UPI, OCR, Import)
            item(key = "quick_actions") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionTile(
                            title = if (preferredCropMode == CropMode.AUTO) "Auto Scan" else "Manual",
                            icon = if (preferredCropMode == CropMode.AUTO) Icons.Rounded.DocumentScanner else Icons.Rounded.Crop,
                            accentColor = OpticalCobalt,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_document"),
                            onClick = { onLaunchScanner(ScannerMode.DOCUMENT) }
                        )
                        QuickActionTile(
                            title = "ID / KYC",
                            icon = Icons.Rounded.Badge,
                            accentColor = Color(0xFFDC2626),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_id_kyc"),
                            onClick = { onLaunchScanner(ScannerMode.ID_KYC) }
                        )
                        QuickActionTile(
                            title = "Book Split",
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            accentColor = Color(0xFF7C3AED),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_book"),
                            onClick = { onLaunchScanner(ScannerMode.BOOK_SPLIT) }
                        )
                        QuickActionTile(
                            title = "QR & Code",
                            icon = Icons.Rounded.QrCodeScanner,
                            accentColor = LaserEmerald,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_qr"),
                            onClick = { onLaunchScanner(ScannerMode.QR_BARCODE) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionTile(
                            title = "OCR / Bill",
                            icon = Icons.AutoMirrored.Rounded.TextSnippet,
                            accentColor = Color(0xFF4F46E5),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_ocr"),
                            onClick = { onLaunchScanner(ScannerMode.OCR_TEXT) }
                        )
                        QuickActionTile(
                            title = "Import",
                            icon = Icons.Rounded.PhotoLibrary,
                            accentColor = ReceiptAmber,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_import"),
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                        QuickActionTile(
                            title = "Bills CSV",
                            icon = Icons.Rounded.TableChart,
                            accentColor = Color(0xFF0D9488),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_invoices_csv"),
                            onClick = { viewModel.exportInvoicesCsv() }
                        )
                        QuickActionTile(
                            title = "Stock CSV",
                            icon = Icons.Rounded.QrCode2,
                            accentColor = Color(0xFFEA580C),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_barcodes_csv"),
                            onClick = { viewModel.exportBarcodesCsv() }
                        )
                    }

                    // Passport / Visa ID Photo Maker & AI Portrait Restoration Shortcuts
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, OpticalCobalt.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { showIdPhotoMaker = true }
                                .testTag("quick_action_id_photo_maker")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = OpticalCobalt.copy(alpha = 0.14f),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.PhotoCameraFront,
                                            contentDescription = "ID Photo Maker",
                                            tint = OpticalCobalt,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "ID Photo Maker",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "Passport & Visa",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, LaserEmerald.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("quick_action_ai_cleanup_photo")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = LaserEmerald.copy(alpha = 0.14f),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoFixHigh,
                                            contentDescription = "AI Cleanup & Restore",
                                            tint = LaserEmerald,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "AI Restore",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "Old photo & clean",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Search & Filter Bar
            item(key = "search_and_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.updateSearchQuery(it) },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search_placeholder),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search"
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedKind == null,
                            onClick = { viewModel.selectKindFilter(null) },
                            label = { Text("All (${allScans.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("filter_all")
                        )
                        ScanKind.entries.forEach { kind ->
                            FilterChip(
                                selected = selectedKind == kind,
                                onClick = {
                                    viewModel.selectKindFilter(if (selectedKind == kind) null else kind)
                                },
                                label = { Text(kind.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("filter_${kind.name.lowercase()}")
                            )
                        }
                    }

                    // Folder Organization Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = selectedFolder == null,
                            onClick = { viewModel.selectFolderFilter(null) },
                            leadingIcon = { Icon(Icons.Rounded.Folder, null, modifier = Modifier.size(15.dp)) },
                            label = { Text("All Folders") }
                        )
                        availableFolders.forEach { folder ->
                            FilterChip(
                                selected = selectedFolder == folder,
                                onClick = {
                                    viewModel.selectFolderFilter(if (selectedFolder == folder) null else folder)
                                },
                                label = { Text(folder) }
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = {
                                newFolderName = ""
                                showNewFolderDialog = true
                            },
                            leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null, modifier = Modifier.size(15.dp)) },
                            label = { Text("New Folder") },
                            modifier = Modifier.testTag("new_folder_button")
                        )
                    }

                    // Tag Filter Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = selectedTag == null,
                            onClick = { viewModel.selectTagFilter(null) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, null, modifier = Modifier.size(15.dp)) },
                            label = { Text("All Tags") }
                        )
                        availableTags.forEach { tag ->
                            FilterChip(
                                selected = selectedTag == tag,
                                onClick = {
                                    viewModel.selectTagFilter(if (selectedTag == tag) null else tag)
                                },
                                label = { Text("#$tag") }
                            )
                        }
                    }
                }
            }

            // Library Section Header + Multi-Select Merge PDF Trigger
            item(key = "section_title") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (multiSelectMode) {
                            "${selectedScanIds.size} selected for PDF"
                        } else if (selectedKind == null) {
                            "Recent Scans"
                        } else {
                            "${selectedKind?.label}s"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (scans.size >= 2 || multiSelectMode) {
                        TextButton(
                            onClick = {
                                multiSelectMode = !multiSelectMode
                                if (!multiSelectMode) selectedScanIds = emptySet()
                            },
                            modifier = Modifier.testTag("library_merge_pdf_toggle")
                        ) {
                            Icon(
                                imageVector = if (multiSelectMode) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.MergeType,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (multiSelectMode) "Cancel" else "Merge PDF")
                        }
                    } else if (scans.isNotEmpty()) {
                        Text(
                            text = "${scans.size} item",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Scan List or Empty State
            if (scans.isEmpty()) {
                item(key = "empty_state") {
                    EmptyVaultCard(
                        isFiltered = searchQuery.isNotBlank() || selectedKind != null || selectedFolder != null || selectedTag != null,
                        onClearFilters = {
                            viewModel.updateSearchQuery("")
                            viewModel.selectKindFilter(null)
                            viewModel.selectFolderFilter(null)
                            viewModel.selectTagFilter(null)
                        },
                        onStartScan = { onLaunchScanner(ScannerMode.DOCUMENT) }
                    )
                }
            } else {
                items(items = scans, key = { it.id }) { item ->
                    val isSelected = item.id in selectedScanIds
                    ScanListItemCard(
                        item = item,
                        multiSelectMode = multiSelectMode,
                        isSelected = isSelected,
                        onClick = {
                            if (multiSelectMode) {
                                selectedScanIds = if (isSelected) {
                                    selectedScanIds - item.id
                                } else {
                                    selectedScanIds + item.id
                                }
                            } else if (item.isLocked && (securitySettings.hasPin || securitySettings.activeRole == AppRole.STAFF)) {
                                lockedItemPendingUnlock = item
                                unlockPinInput = ""
                                unlockError = null
                            } else {
                                onOpenDetail(item.id)
                            }
                        },
                        onExportPdf = { viewModel.openPdfExportForScan(item) },
                        onSaveJpg = { viewModel.saveScanPagesAsJpgToGallery(item) },
                        onCopyValue = { value ->
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("ScanCraft", value))
                        },
                        onTogglePin = { viewModel.togglePin(item) },
                        onDelete = { viewModel.deleteScan(item) }
                    )
                }
            }
        }

        // Floating Multi-Document PDF Compilation Bar
        AnimatedVisibility(
            visible = multiSelectMode && selectedScanIds.isNotEmpty(),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = 18.dp,
                    end = 18.dp,
                    bottom = contentPadding.calculateBottomPadding() + 14.dp
                )
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable {
                        viewModel.openPdfExportForMultipleScans(selectedScanIds)
                        multiSelectMode = false
                        selectedScanIds = emptySet()
                    }
                    .testTag("compile_selected_pdf_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Compile ${selectedScanIds.size} Scans into 1 PDF",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showIdPhotoMaker) {
        IdPhotoMakerDialog(
            onSaveToLibrary = { bmp, title ->
                viewModel.saveIdPhotoToLibrary(bmp, title)
            },
            onSaveJpgToGallery = { bmp, title ->
                viewModel.saveBitmapAsJpgToGallery(bmp, title)
            },
            onPrintPhoto = { bmp, title ->
                scope.launch {
                    val pdf = viewModel.compileBitmapToTempPdf(bmp, title)
                    if (pdf != null) {
                        PdfPrintManager.printPdfFile(context, pdf, title)
                    }
                }
            },
            onDismiss = { showIdPhotoMaker = false }
        )
    }

    if (showCreatePdfDialog) {
        CreatePdfStudioDialog(
            isCreating = isCreatingPdf,
            onCreateDocument = { title, subtitle, bodyText, pageStyle, signaturePath ->
                viewModel.createNewPdfDocument(
                    title = title,
                    subtitle = subtitle,
                    bodyText = bodyText,
                    pageStyle = pageStyle,
                    signaturePath = signaturePath,
                    onCreated = { createdId ->
                        showCreatePdfDialog = false
                        onOpenDetail(createdId)
                    }
                )
            },
            onCreateFromPhotos = { uris ->
                viewModel.createPdfFromPhotos(
                    imageUris = uris,
                    onCreated = { createdId ->
                        showCreatePdfDialog = false
                        onOpenDetail(createdId)
                    }
                )
            },
            onDismiss = { showCreatePdfDialog = false }
        )
    }

    if (showSignatureStudio) {
        SignatureStudioDialog(
            onDismiss = { showSignatureStudio = false }
        )
    }

    if (showAccountDialog) {
        AccountProfileDialog(
            account = account,
            cloudScanCount = cloudScans.size,
            preferredCropMode = preferredCropMode,
            securitySettings = securitySettings,
            autoSaveJpgEnabled = autoSaveJpgEnabled,
            aiAutoEnhanceOnCapture = aiAutoEnhanceOnCapture,
            onSelectCropMode = { viewModel.setPreferredCropMode(it) },
            onToggleAutoSaveJpg = { viewModel.setAutoSaveJpgEnabled(it) },
            onToggleAiAutoEnhance = { viewModel.setAiAutoEnhanceOnCapture(it) },
            onConfigurePin = { viewModel.configurePin(it) },
            onRemovePin = { viewModel.removePin() },
            onToggleAppLock = { viewModel.setAppLockEnabled(it) },
            onToggleBiometric = { viewModel.setBiometricEnabled(it) },
            onSelectRole = { viewModel.setActiveRole(it) },
            onDismiss = { showAccountDialog = false },
            onSignOut = {
                showAccountDialog = false
                onSignOut()
            }
        )
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Create Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it.take(28) },
                    label = { Text("Folder name") },
                    placeholder = { Text("e.g., GST 2026, Clients") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newFolderName.isNotBlank(),
                    onClick = {
                        viewModel.createCustomFolder(newFolderName)
                        showNewFolderDialog = false
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    val pendingLocked = lockedItemPendingUnlock
    if (pendingLocked != null) {
        AlertDialog(
            onDismissRequest = { lockedItemPendingUnlock = null },
            icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Locked Customer Record") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (securitySettings.activeRole == AppRole.STAFF && !securitySettings.hasPin) {
                            "Staff / Billing role cannot open locked customer vault records. Switch to Owner in Account Settings or set an Owner PIN."
                        } else {
                            "Verify Owner PIN or Biometrics to open \"${pendingLocked.title}\"."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (securitySettings.hasPin) {
                        OutlinedTextField(
                            value = unlockPinInput,
                            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) unlockPinInput = it },
                            label = { Text("Owner PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (SecurityVault.canUseNativeBiometric() && securitySettings.biometricEnabled) {
                            OutlinedButton(
                                onClick = {
                                    SecurityVault.promptBiometricUnlock(
                                        context = context,
                                        title = "Unlock Record",
                                        subtitle = pendingLocked.title,
                                        onSuccess = {
                                            lockedItemPendingUnlock = null
                                            onOpenDetail(pendingLocked.id)
                                        },
                                        onError = { unlockError = it }
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Fingerprint, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Unlock with Biometrics")
                            }
                        }
                    }
                    unlockError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
            confirmButton = {
                if (securitySettings.hasPin) {
                    Button(
                        enabled = unlockPinInput.length >= 4,
                        onClick = {
                            if (SecurityVault.verifyPin(context, unlockPinInput)) {
                                lockedItemPendingUnlock = null
                                onOpenDetail(pendingLocked.id)
                            } else {
                                unlockError = "Incorrect PIN"
                            }
                        }
                    ) {
                        Text("Unlock")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { lockedItemPendingUnlock = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun UserAvatarCircle(account: AccountSummary, sizeDp: Int) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(sizeDp.dp)
    ) {
        if (!account.photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = account.photoUrl,
                contentDescription = "${account.displayName} avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = account.displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "U",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun AccountProfileDialog(
    account: AccountSummary,
    cloudScanCount: Int,
    preferredCropMode: CropMode,
    securitySettings: SecuritySettingsState,
    autoSaveJpgEnabled: Boolean,
    aiAutoEnhanceOnCapture: Boolean,
    onSelectCropMode: (CropMode) -> Unit,
    onToggleAutoSaveJpg: (Boolean) -> Unit,
    onToggleAiAutoEnhance: (Boolean) -> Unit,
    onConfigurePin: (String) -> Unit,
    onRemovePin: () -> Unit,
    onToggleAppLock: (Boolean) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSelectRole: (AppRole) -> Unit,
    onDismiss: () -> Unit,
    onSignOut: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var showPinEditor by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                UserAvatarCircle(account = account, sizeDp = 42)
                Column {
                    Text(
                        text = account.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!account.email.isNullOrBlank()) {
                        Text(
                            text = account.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (account.isGuest) Icons.Rounded.PersonOutline else Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = if (account.isGuest) ReceiptAmber else LaserEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (account.isGuest) {
                                "Guest Mode • Scans stay private on this device"
                            } else {
                                "Cloud Sync Active • $cloudScanCount ${if (cloudScanCount == 1) "record" else "records"} synced"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Role-Based Access & App Lock Section
                Surface(
                    shape = RoundedCornerShape(14.dp),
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
                            Icon(Icons.Rounded.Security, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text("Role & App Lock Vault", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AppRole.entries.forEach { role ->
                                FilterChip(
                                    selected = securitySettings.activeRole == role,
                                    onClick = { onSelectRole(role) },
                                    label = { Text(role.label) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (securitySettings.hasPin) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Require PIN on launch", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = securitySettings.appLockEnabled, onCheckedChange = onToggleAppLock)
                            }
                            if (SecurityVault.canUseNativeBiometric()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Biometric Fingerprint / Face", style = MaterialTheme.typography.bodySmall)
                                    Switch(checked = securitySettings.biometricEnabled, onCheckedChange = onToggleBiometric)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { showPinEditor = !showPinEditor }) { Text("Change PIN") }
                                TextButton(onClick = onRemovePin) { Text("Remove PIN", color = MaterialTheme.colorScheme.error) }
                            }
                        } else {
                            OutlinedButton(
                                onClick = { showPinEditor = !showPinEditor },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Set 4–6 Digit App Lock PIN")
                            }
                        }
                        if (showPinEditor) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = pinInput,
                                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinInput = it },
                                    label = { Text("New PIN") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    enabled = pinInput.length in 4..6,
                                    onClick = {
                                        onConfigurePin(pinInput)
                                        pinInput = ""
                                        showPinEditor = false
                                    }
                                ) {
                                    Text("Save")
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Default Crop Mode",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CropMode.entries.forEach { mode ->
                            val selected = preferredCropMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCropMode(mode) },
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
                                    .testTag("account_crop_${mode.name.lowercase()}")
                            )
                        }
                    }
                }

                // AI Auto Enhancement & Auto-Save JPG Preferences
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text("AI Auto Enhancement", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text("Run AI lighting & text polish on capture", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = aiAutoEnhanceOnCapture,
                                onCheckedChange = onToggleAiAutoEnhance,
                                modifier = Modifier.testTag("settings_ai_auto_enhance_switch")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-Save Scans as JPG", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text("Save HD .jpg copy to Pictures/PDF Scaner", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = autoSaveJpgEnabled,
                                onCheckedChange = onToggleAutoSaveJpg,
                                modifier = Modifier.testTag("settings_auto_save_jpg_switch")
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        tint = if (account.isGuest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (account.isGuest) "Sign In with Google for Cloud Sync" else stringResource(R.string.action_sign_out),
                        color = if (account.isGuest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

@Composable
private fun HeroStudioCard(
    cropMode: CropMode,
    onSelectCropMode: (CropMode) -> Unit,
    onScanNow: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(188.dp)
            .testTag("hero_studio_card")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.img_scanner_hero_1797087491963),
                contentDescription = "Optical document and QR scanner studio artwork",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to ObsidianBg.copy(alpha = 0.95f),
                            0.62f to ObsidianBg.copy(alpha = 0.76f),
                            1.0f to Color.Transparent
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.fillMaxWidth(0.75f)) {
                    Text(
                        text = stringResource(R.string.hero_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Choose Auto Crop or Manual Crop, compile multi-page PDFs & sync",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.80f),
                        maxLines = 2
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onScanNow,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OpticalCobaltLight,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("hero_scan_cta")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DocumentScanner,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Scan PDF",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    // Quick Auto / Manual Crop pill right on Home Banner
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Black.copy(alpha = 0.56f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                    ) {
                        Row(modifier = Modifier.padding(3.dp)) {
                            CropMode.entries.forEach { mode ->
                                val selected = cropMode == mode
                                Surface(
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (selected) Color.White else Color.Transparent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(11.dp))
                                        .clickable { onSelectCropMode(mode) }
                                        .testTag("hero_crop_${mode.name.lowercase()}")
                                ) {
                                    Text(
                                        text = if (mode == CropMode.AUTO) "Auto" else "Manual",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) ObsidianBg else Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {}
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.12f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ScanListItemCard(
    item: ScanItem,
    multiSelectMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onExportPdf: () -> Unit,
    onSaveJpg: () -> Unit,
    onCopyValue: (String) -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val badgeColor = when (item.kind) {
        ScanKind.DOCUMENT -> OpticalCobalt
        ScanKind.QR_CODE -> LaserEmerald
        ScanKind.OCR_TEXT -> Color(0xFF4F46E5)
        ScanKind.RECEIPT -> ReceiptAmber
    }

    val kindIcon = when (item.kind) {
        ScanKind.DOCUMENT -> Icons.Rounded.Description
        ScanKind.QR_CODE -> Icons.Rounded.QrCode2
        ScanKind.OCR_TEXT -> Icons.AutoMirrored.Rounded.TextSnippet
        ScanKind.RECEIPT -> Icons.AutoMirrored.Rounded.ReceiptLong
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isSelected || item.isPinned) 1.5.dp else 1.dp,
            color = when {
                isSelected -> MaterialTheme.colorScheme.primary
                item.isPinned -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("scan_card_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (multiSelectMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "Selected" else "Not selected",
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(badgeColor.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                val thumb = item.thumbnailPath
                if (thumb != null && File(thumb).exists()) {
                    AsyncImage(
                        model = File(thumb),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = kindIcon,
                        contentDescription = item.kind.label,
                        tint = badgeColor,
                        modifier = Modifier.size(30.dp)
                    )
                }

                if (item.pageCount > 1) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ObsidianBg.copy(alpha = 0.82f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = "${item.pageCount}p",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (item.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val snippet = when {
                    item.qrRawValue.isNotBlank() -> item.qrRawValue
                    item.extractedText.isNotBlank() -> item.extractedText.replace("\n", " ")
                    item.pageCount > 0 -> "${item.pageCount} ${if (item.pageCount == 1) "page" else "pages"} • ${item.appliedFilter.label}"
                    else -> item.kind.label
                }
                Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = if (item.kind == ScanKind.QR_CODE) JetBrainsMonoFontFamily else null,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (item.isLocked) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Locked vault record",
                            tint = ReceiptAmber,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = if (item.qrFormat.isNotBlank()) item.qrFormat else item.kind.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (item.folderName != "General") {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = item.folderName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (item.tags.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = "#${item.tags.first()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = formatShortTimestamp(item.updatedAt),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!multiSelectMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.kind == ScanKind.QR_CODE && item.qrRawValue.isNotBlank()) {
                        IconButton(onClick = { onCopyValue(item.qrRawValue) }) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy QR value",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        IconButton(onClick = onExportPdf) {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = "Compile & Share PDF",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (item.isPinned) "Unpin" else "Pin to top") },
                                leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onTogglePin()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Compile & Share PDF") },
                                leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onExportPdf()
                                }
                            )
                            if (item.pagePaths.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Save as JPG (Gallery)") },
                                    leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onSaveJpg()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyVaultCard(
    isFiltered: Boolean,
    onClearFilters: () -> Unit,
    onStartScan: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isFiltered) Icons.Rounded.Search else Icons.Rounded.DocumentScanner,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Text(
                text = if (isFiltered) "No matching scans" else stringResource(R.string.empty_library_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (isFiltered) {
                    "Try clearing your search or category filter."
                } else {
                    stringResource(R.string.empty_library_subtitle)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = if (isFiltered) onClearFilters else onStartScan,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("empty_state_action_button")
            ) {
                Text(if (isFiltered) "Reset Filters" else "Scan Your First Document")
            }
        }
    }
}

private fun formatShortTimestamp(timestampMs: Long): String {
    val sdf = SimpleDateFormat("MMM d • HH:mm", Locale.getDefault())
    return sdf.format(Date(timestampMs))
}
