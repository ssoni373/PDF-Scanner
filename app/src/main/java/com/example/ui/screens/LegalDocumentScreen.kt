package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.LaserEmerald
import com.example.ui.theme.OpticalCobalt
import com.example.ui.theme.ReceiptAmber

enum class LegalDocumentType(val title: String) {
    PRIVACY_POLICY("Privacy Policy"),
    TERMS_OF_SERVICE("Terms of Service")
}

private data class LegalSection(
    val title: String,
    val icon: ImageVector,
    val accentColor: Color,
    val paragraphs: List<String>
)

private const val LEGAL_EFFECTIVE_DATE = "December 12, 2026"

private fun buildPrivacyPolicySections(): List<LegalSection> = listOf(
    LegalSection(
        title = "1. Information We Collect",
        icon = Icons.Rounded.PersonOutline,
        accentColor = OpticalCobalt,
        paragraphs = listOf(
            "Guest Mode (No Account Required): You can scan, crop, convert, sign, and organize PDFs completely offline on your device without creating an account. In Guest Mode, we do not collect your name, email address, or personal profile.",
            "Google Sign-In & Cloud Sync: If you choose to sign in with Google, we receive your basic Google profile information (display name, email address, profile photo URL, and unique user identifier) strictly to authenticate your account and sync your scan metadata and preferences across your devices.",
            "Document Content: Scanned images, generated PDFs, e-signatures, annotations, folders, tags, and OCR text remain under your control on your device, and synced scan records are stored privately under your authenticated account."
        )
    ),
    LegalSection(
        title = "2. Permissions & Device Access",
        icon = Icons.Rounded.Security,
        accentColor = LaserEmerald,
        paragraphs = listOf(
            "Camera Permission: Used exclusively when you open the document, ID/KYC, book-split, OCR, or QR/barcode scanner. The camera is never accessed in the background.",
            "Zero Broad Storage Permissions: PDF Scaner uses the Android Photo Picker and system file picker so you only grant access to the specific photos or PDFs you select.",
            "Biometric & PIN Lock: Optional fingerprint, face unlock, or PIN protection is processed locally through Android's native biometric and keystore APIs. Your biometric credentials never leave your device.",
            "Network Access: Used solely for optional Google Sign-In, private Cloud Sync, and AI tools that you explicitly trigger."
        )
    ),
    LegalSection(
        title = "3. On-Device Processing & Cloud AI Features",
        icon = Icons.Rounded.AutoAwesome,
        accentColor = Color(0xFF7C3AED),
        paragraphs = listOf(
            "On-Device First: Auto edge detection, perspective cropping, optical filters, PDF merging/splitting/compression, Word/Excel/PPT/JPG conversions, QR generation, and standard OCR execute locally on your phone.",
            "User-Initiated AI Tools: When you explicitly tap AI Auto-Enhancement, AI Cleanup (shadow, stain, crease, finger, or handwriting removal), Portrait Restoration, Multi-Language Indian & Global AI OCR, AI Document Writer, AI Summarize, or AI Translate, the selected page image or text is securely transmitted over encrypted HTTPS to cloud AI services solely to generate your requested output.",
            "No Ad Profiling: Your scans, documents, and extracted text are never sold, rented, or shared with third-party advertising networks or data brokers."
        )
    ),
    LegalSection(
        title = "4. Data Security & Encrypted Vault",
        icon = Icons.Rounded.Lock,
        accentColor = OpticalCobalt,
        paragraphs = listOf(
            "Local Protection: Locked vault documents use AES-256 encryption for sensitive text and can be protected behind your custom PIN or device biometrics.",
            "Cloud Isolation: Cloud-synced records are protected by Firebase Authentication, per-user Firestore access rules, and App Check verification so only your signed-in account can read or modify your cloud data."
        )
    ),
    LegalSection(
        title = "5. Sharing, Retention & Your Controls",
        icon = Icons.Rounded.DeleteOutline,
        accentColor = ReceiptAmber,
        paragraphs = listOf(
            "Your Sharing Choices: Documents are only shared externally when you explicitly tap Share, Print, Save to Files, or Export (PDF, DOCX, XLSX, PPTX, JPG, PNG, TXT, CSV).",
            "Full Deletion Control: You can delete any individual scan, page, or saved signature at any time, or use 'Clear All' in Settings to permanently erase all local scans from your device. Signing out immediately disconnects Cloud Sync on the device.",
            "Account & Cloud Data Deletion Requests: To request permanent deletion of your cloud-synced account records, email ssoni373@gmail.com from your signed-in email address."
        )
    ),
    LegalSection(
        title = "6. Children's Privacy, Updates & Contact",
        icon = Icons.Rounded.Info,
        accentColor = LaserEmerald,
        paragraphs = listOf(
            "PDF Scaner is a general productivity tool and is not directed to children under 13 years of age. We do not knowingly collect personal data from children.",
            "We may update this Privacy Policy periodically to reflect new features or legal requirements. Any updates will be published directly in this section with a revised effective date.",
            "Contact: For privacy questions or data deletion requests, email ssoni373@gmail.com."
        )
    )
)

private fun buildTermsOfServiceSections(): List<LegalSection> = listOf(
    LegalSection(
        title = "1. Acceptance of Terms",
        icon = Icons.Rounded.Gavel,
        accentColor = OpticalCobalt,
        paragraphs = listOf(
            "By installing, accessing, or using PDF Scaner, you agree to be bound by these Terms of Service and our Privacy Policy. If you do not agree with these terms, please discontinue use of the application."
        )
    ),
    LegalSection(
        title = "2. Description of Service",
        icon = Icons.Rounded.Description,
        accentColor = LaserEmerald,
        paragraphs = listOf(
            "PDF Scaner provides mobile document scanning, perspective correction, PDF creation, editing, merging, splitting, compression, file format conversion (PDF, Word, Excel, PowerPoint, JPG/JPEG, PNG), e-signature creation, annotations, QR/barcode tools, multi-language OCR across 22 Indian and global languages, optional AI document tools, and optional Cloud Sync.",
            "We continuously improve the app and may update, modify, or enhance features to maintain reliability, security, and compatibility."
        )
    ),
    LegalSection(
        title = "3. Your Content & Intellectual Property",
        icon = Icons.Rounded.VerifiedUser,
        accentColor = Color(0xFF7C3AED),
        paragraphs = listOf(
            "You retain 100% ownership and all intellectual property rights to every document, receipt, image, signature, and PDF you scan, import, or create using PDF Scaner.",
            "You grant PDF Scaner only the limited technical permission necessary to process, render, convert, or sync your content solely to deliver the features you choose to use."
        )
    ),
    LegalSection(
        title = "4. Acceptable Use",
        icon = Icons.Rounded.Security,
        accentColor = ReceiptAmber,
        paragraphs = listOf(
            "You agree to use PDF Scaner strictly for lawful personal, educational, or business purposes.",
            "You must not use the app to forge official identification, tamper with government, financial, or legal records, violate third-party copyrights or privacy rights, or attempt to disrupt or reverse-engineer the app's cloud security infrastructure."
        )
    ),
    LegalSection(
        title = "5. E-Signatures, OCR & AI Disclaimers",
        icon = Icons.Rounded.Draw,
        accentColor = OpticalCobalt,
        paragraphs = listOf(
            "Electronic Signatures: E-signature placement and watermark tools are provided for everyday document signing and workflow convenience. You are responsible for confirming whether a specific legal, banking, or government filing requires a regulated digital certificate.",
            "AI & OCR Accuracy: Automated OCR extraction, AI summaries, AI translations, document writing, and image cleanups are assistive tools. Always review extracted text, numbers, GST/invoice fields, and cleaned scans before relying on them for official or financial decisions."
        )
    ),
    LegalSection(
        title = "6. Local Backups & Limitation of Liability",
        icon = Icons.Rounded.CloudDone,
        accentColor = LaserEmerald,
        paragraphs = listOf(
            "Device Storage Responsibility: In Guest Mode, all documents are stored exclusively on your device. Uninstalling the app, clearing app storage, or losing your device may result in permanent loss of unexported local files. We recommend exporting important PDFs or enabling Cloud Sync.",
            "Service Warranty: To the maximum extent permitted by applicable law, PDF Scaner is provided on an 'as is' and 'as available' basis without warranties of uninterrupted availability, and we are not liable for indirect, incidental, or consequential damages resulting from data loss or third-party service interruptions."
        )
    ),
    LegalSection(
        title = "7. Changes to Terms & Contact",
        icon = Icons.Rounded.Info,
        accentColor = ReceiptAmber,
        paragraphs = listOf(
            "We may revise these Terms of Service from time to time. The updated version will always be accessible inside Settings and on the Sign-In screen with an updated effective date. Continued use of PDF Scaner after updates constitutes acceptance of the revised terms.",
            "Contact: For questions regarding these terms, email ssoni373@gmail.com."
        )
    )
)

private fun buildShareableLegalText(
    appName: String,
    type: LegalDocumentType,
    sections: List<LegalSection>
): String = buildString {
    appendLine("$appName — ${type.title}")
    appendLine("Effective Date: $LEGAL_EFFECTIVE_DATE")
    appendLine()
    sections.forEach { section ->
        appendLine(section.title)
        section.paragraphs.forEach { paragraph ->
            appendLine("• $paragraph")
        }
        appendLine()
    }
}

@Composable
fun LegalDocumentDialog(
    initialDocument: LegalDocumentType,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        LegalDocumentScreen(
            initialDocument = initialDocument,
            onNavigateBack = onDismiss
        )
    }
}

@Composable
fun LegalDocumentScreen(
    initialDocument: LegalDocumentType = LegalDocumentType.PRIVACY_POLICY,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val appName = stringResource(R.string.app_name)
    var activeDocument by remember(initialDocument) { mutableStateOf(initialDocument) }

    val sections = remember(activeDocument) {
        when (activeDocument) {
            LegalDocumentType.PRIVACY_POLICY -> buildPrivacyPolicySections()
            LegalDocumentType.TERMS_OF_SERVICE -> buildTermsOfServiceSections()
        }
    }

    val accentColor = if (activeDocument == LegalDocumentType.PRIVACY_POLICY) {
        LaserEmerald
    } else {
        OpticalCobalt
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Sticky Top App Bar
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
                    modifier = Modifier.testTag("legal_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeDocument.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$appName • Effective $LEGAL_EFFECTIVE_DATE",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = {
                        val text = buildShareableLegalText(appName, activeDocument, sections)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "$appName — ${activeDocument.title}")
                            putExtra(Intent.EXTRA_TEXT, text)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(shareIntent, "Share ${activeDocument.title}")
                            )
                        }
                    },
                    modifier = Modifier.testTag("legal_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share ${activeDocument.title}"
                    )
                }
            }
        }

        // Scrollable Content
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 14.dp,
                bottom = 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Document Switcher Pill (Privacy Policy | Terms of Service)
            item(key = "legal_switcher") {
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
                        LegalDocumentType.entries.forEach { docType ->
                            val selected = activeDocument == docType
                            val pillIcon = if (docType == LegalDocumentType.PRIVACY_POLICY) {
                                Icons.Rounded.Policy
                            } else {
                                Icons.Rounded.Gavel
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) accentColor else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { activeDocument = docType }
                                    .testTag("legal_tab_${docType.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = pillIcon,
                                        contentDescription = null,
                                        tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = docType.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Hero Summary Banner
            item(key = "legal_hero") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        accentColor.copy(alpha = 0.14f),
                                        accentColor.copy(alpha = 0.03f)
                                    )
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = accentColor.copy(alpha = 0.18f),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (activeDocument == LegalDocumentType.PRIVACY_POLICY) {
                                                Icons.Rounded.VerifiedUser
                                            } else {
                                                Icons.Rounded.Gavel
                                            },
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = if (activeDocument == LegalDocumentType.PRIVACY_POLICY) {
                                            "Your Documents Stay Yours"
                                        } else {
                                            "Clear, Fair Usage Terms"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Last updated $LEGAL_EFFECTIVE_DATE • Version 3.0",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Text(
                                text = if (activeDocument == LegalDocumentType.PRIVACY_POLICY) {
                                    "$appName is built with an on-device-first architecture. Scan, edit, sign, and convert PDFs privately with zero ad tracking and full control over cloud sync and deletion."
                                } else {
                                    "These terms explain your rights, document ownership, acceptable use, and helpful disclaimers for using $appName's scanning, conversion, signing, and AI productivity tools."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val badges = if (activeDocument == LegalDocumentType.PRIVACY_POLICY) {
                                    listOf("Zero Ad Tracking", "AES-256 Vault", "On-Device First")
                                } else {
                                    listOf("100% Your Content", "All Tools Unlocked", "Transparent Rules")
                                }
                                badges.forEach { badge ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = accentColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = accentColor,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section Cards
            itemsIndexed(sections, key = { idx, sec -> "${activeDocument.name}_${idx}_${sec.title}" }) { _, section ->
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = section.accentColor.copy(alpha = 0.14f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = section.icon,
                                        contentDescription = null,
                                        tint = section.accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = section.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        section.paragraphs.forEach { paragraph ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 7.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(section.accentColor.copy(alpha = 0.75f))
                                )
                                Text(
                                    text = paragraph,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Bottom safe spacing
            item(key = "legal_footer") {
                Spacer(
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .height(8.dp)
                )
            }
        }
    }
}
