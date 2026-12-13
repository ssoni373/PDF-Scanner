package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.ui.theme.LaserEmerald
import com.example.ui.theme.OpticalCobalt
import com.example.util.PageAnnotationEngine
import com.example.util.PdfExporter
import com.example.util.SignatureFontStyle
import com.example.util.StrokePoint
import kotlinx.coroutines.launch
import java.io.File

private enum class SignatureCreatorTab(val label: String) {
    DRAW("Draw"),
    TYPE("Type"),
    UPLOAD("Upload")
}

private data class InkSwatch(val label: String, val argb: Int, val composeColor: Color)

private val SIGNATURE_INK_SWATCHES = listOf(
    InkSwatch("Ink Black", AndroidColor.parseColor("#0F172A"), Color(0xFF0F172A)),
    InkSwatch("Royal Blue", AndroidColor.parseColor("#1D4ED8"), Color(0xFF1D4ED8)),
    InkSwatch("Navy", AndroidColor.parseColor("#1E3A8A"), Color(0xFF1E3A8A)),
    InkSwatch("Crimson", AndroidColor.parseColor("#B91C1C"), Color(0xFFB91C1C))
)

@Composable
fun SignatureStudioDialog(
    onSignatureCreated: ((File) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(SignatureCreatorTab.DRAW) }
    var selectedInkIndex by remember { mutableIntStateOf(0) }
    val activeInk = SIGNATURE_INK_SWATCHES[selectedInkIndex]

    // Draw tab state
    var completedStrokes by remember { mutableStateOf<List<List<StrokePoint>>>(emptyList()) }
    var activeStroke by remember { mutableStateOf<List<StrokePoint>>(emptyList()) }
    var penWidthPx by remember { mutableFloatStateOf(9f) }

    // Type tab state
    var typedName by remember { mutableStateOf("") }
    var selectedFontStyle by remember { mutableStateOf(SignatureFontStyle.CLASSIC_ITALIC) }
    var addFlourish by remember { mutableStateOf(true) }

    // Vault & status state
    var savedSignatures by remember { mutableStateOf(PageAnnotationEngine.listSavedSignatures(context)) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val signaturePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = PageAnnotationEngine.importSignatureFromUri(context, uri)
                if (imported != null) {
                    savedSignatures = PageAnnotationEngine.listSavedSignatures(context)
                    statusMessage = "Photo signature cleaned & saved to your vault!"
                    onSignatureCreated?.invoke(imported)
                } else {
                    statusMessage = "Unable to process selected signature photo."
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.statusBars)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("signature_studio_close_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close Signature Studio")
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Create Signature",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Draw, Type, or Upload Transparent PNG",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LaserEmerald
                                )
                            }
                        }

                        TabRow(selectedTabIndex = selectedTab.ordinal) {
                            SignatureCreatorTab.entries.forEach { tab ->
                                Tab(
                                    selected = selectedTab == tab,
                                    onClick = { selectedTab = tab },
                                    text = { Text(tab.label, fontWeight = FontWeight.SemiBold) },
                                    icon = {
                                        Icon(
                                            imageVector = when (tab) {
                                                SignatureCreatorTab.DRAW -> Icons.Rounded.Draw
                                                SignatureCreatorTab.TYPE -> Icons.Rounded.TextFields
                                                SignatureCreatorTab.UPLOAD -> Icons.Rounded.PhotoLibrary
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("signature_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 720.dp)
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    statusMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LaserEmerald.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, LaserEmerald.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }

                    when (selectedTab) {
                        SignatureCreatorTab.DRAW -> {
                            // Signature Drawing Canvas
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White,
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .pointerInput(Unit) {
                                                detectDragGestures(
                                                    onDragStart = { offset ->
                                                        val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                        val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                        activeStroke = listOf(StrokePoint(nx, ny))
                                                    },
                                                    onDrag = { change, _ ->
                                                        change.consume()
                                                        val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                        val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                        activeStroke = activeStroke + StrokePoint(nx, ny)
                                                    },
                                                    onDragEnd = {
                                                        if (activeStroke.size >= 2) {
                                                            completedStrokes = completedStrokes + listOf(activeStroke)
                                                        }
                                                        activeStroke = emptyList()
                                                    },
                                                    onDragCancel = {
                                                        activeStroke = emptyList()
                                                    }
                                                )
                                            }
                                            .testTag("signature_draw_canvas")
                                    ) {
                                        // Subtle guide baseline
                                        val guideY = size.height * 0.74f
                                        drawLine(
                                            color = Color(0xFFCBD5E1),
                                            start = Offset(size.width * 0.08f, guideY),
                                            end = Offset(size.width * 0.92f, guideY),
                                            strokeWidth = 2f
                                        )

                                        val allStrokes = if (activeStroke.size >= 2) {
                                            completedStrokes + listOf(activeStroke)
                                        } else {
                                            completedStrokes
                                        }
                                        val strokeSpec = Stroke(
                                            width = penWidthPx,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                        allStrokes.forEach { pts ->
                                            if (pts.size >= 2) {
                                                val p = Path().apply {
                                                    moveTo(pts.first().x * size.width, pts.first().y * size.height)
                                                    for (i in 1 until pts.size) {
                                                        lineTo(pts[i].x * size.width, pts[i].y * size.height)
                                                    }
                                                }
                                                drawPath(path = p, color = activeInk.composeColor, style = strokeSpec)
                                            }
                                        }
                                    }

                                    if (completedStrokes.isEmpty() && activeStroke.isEmpty()) {
                                        Text(
                                            text = "Draw your signature with your finger",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color(0xFF94A3B8),
                                            modifier = Modifier.align(Alignment.Center)
                                        )
                                    }
                                }
                            }

                            // Ink Color Swatches
                            InkColorPickerRow(
                                selectedIndex = selectedInkIndex,
                                onSelect = { selectedInkIndex = it }
                            )

                            // Pen Thickness Slider
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Pen Thickness",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${penWidthPx.toInt()} px",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Slider(
                                    value = penWidthPx,
                                    onValueChange = { penWidthPx = it },
                                    valueRange = 4f..16f
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (completedStrokes.isNotEmpty()) {
                                            completedStrokes = completedStrokes.dropLast(1)
                                        }
                                    },
                                    enabled = completedStrokes.isNotEmpty(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(0.8f)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Undo, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Undo")
                                }
                                OutlinedButton(
                                    onClick = { completedStrokes = emptyList() },
                                    enabled = completedStrokes.isNotEmpty(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(0.8f)
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Clear")
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val saved = PageAnnotationEngine.saveSignatureFromStrokes(
                                                context = context,
                                                strokes = completedStrokes,
                                                inkColorArgb = activeInk.argb,
                                                strokeWidthPx = penWidthPx
                                            )
                                            if (saved != null) {
                                                completedStrokes = emptyList()
                                                savedSignatures = PageAnnotationEngine.listSavedSignatures(context)
                                                statusMessage = "Hand-drawn signature saved! Ready to use on any PDF."
                                                onSignatureCreated?.invoke(saved)
                                            }
                                        }
                                    },
                                    enabled = completedStrokes.isNotEmpty(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .testTag("signature_save_drawn_button")
                                ) {
                                    Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Save Signature", maxLines = 1)
                                }
                            }
                        }

                        SignatureCreatorTab.TYPE -> {
                            OutlinedTextField(
                                value = typedName,
                                onValueChange = { typedName = it.take(34) },
                                label = { Text("Type Your Full Name or Initials") },
                                placeholder = { Text("e.g., Rahul Sharma") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("signature_type_input")
                            )

                            // Live Preview Card
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White,
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(145.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val previewText = typedName.trim().ifEmpty { "Your Signature" }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = previewText,
                                            color = if (typedName.isBlank()) Color(0xFF94A3B8) else activeInk.composeColor,
                                            fontSize = 34.sp,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            fontFamily = when (selectedFontStyle) {
                                                SignatureFontStyle.CLASSIC_ITALIC,
                                                SignatureFontStyle.EXECUTIVE_SERIF -> FontFamily.Serif
                                                SignatureFontStyle.MODERN_SCRIPT -> FontFamily.SansSerif
                                                SignatureFontStyle.BOLD_MONO -> FontFamily.Monospace
                                            },
                                            fontStyle = if (selectedFontStyle == SignatureFontStyle.BOLD_MONO) {
                                                FontStyle.Normal
                                            } else {
                                                FontStyle.Italic
                                            },
                                            fontWeight = when (selectedFontStyle) {
                                                SignatureFontStyle.CLASSIC_ITALIC,
                                                SignatureFontStyle.BOLD_MONO -> FontWeight.Bold
                                                else -> FontWeight.Medium
                                            }
                                        )
                                        if (addFlourish && typedName.isNotBlank()) {
                                            Spacer(Modifier.height(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .width(170.dp)
                                                    .height(2.5.dp)
                                                    .clip(CircleShape)
                                                    .background(activeInk.composeColor.copy(alpha = 0.85f))
                                            )
                                        }
                                    }
                                }
                            }

                            // Style Selector Chips
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SignatureFontStyle.entries.forEach { style ->
                                    FilterChip(
                                        selected = selectedFontStyle == style,
                                        onClick = { selectedFontStyle = style },
                                        label = { Text(style.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                            }

                            InkColorPickerRow(
                                selectedIndex = selectedInkIndex,
                                onSelect = { selectedInkIndex = it }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Add Underline Flourish",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Switch(checked = addFlourish, onCheckedChange = { addFlourish = it })
                            }

                            Button(
                                onClick = {
                                    scope.launch {
                                        val saved = PageAnnotationEngine.saveTypedSignature(
                                            context = context,
                                            rawName = typedName,
                                            style = selectedFontStyle,
                                            inkColorArgb = activeInk.argb,
                                            addFlourish = addFlourish
                                        )
                                        if (saved != null) {
                                            savedSignatures = PageAnnotationEngine.listSavedSignatures(context)
                                            statusMessage = "Typed signature saved to your vault!"
                                            onSignatureCreated?.invoke(saved)
                                        }
                                    }
                                },
                                enabled = typedName.isNotBlank(),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(vertical = 14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("signature_save_typed_button")
                            ) {
                                Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Save Typed Signature", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        SignatureCreatorTab.UPLOAD -> {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, OpticalCobalt.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoLibrary,
                                        contentDescription = null,
                                        tint = OpticalCobalt,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Text(
                                        text = "Import Signature from Photo",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Sign on plain white paper, take a photo, and select it here. PDF Scaner automatically removes the paper background to create a clean transparent PNG.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Button(
                                        onClick = {
                                            signaturePhotoPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.testTag("signature_upload_photo_button")
                                    ) {
                                        Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Choose Signature Photo")
                                    }
                                }
                            }
                        }
                    }

                    // Saved Signatures Vault
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Saved Signatures Vault (${savedSignatures.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (savedSignatures.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No saved signatures yet. Create one above to reuse on any PDF or new document.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        } else {
                            savedSignatures.forEach { file ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color.White,
                                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(58.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable(enabled = onSignatureCreated != null) {
                                                    onSignatureCreated?.invoke(file)
                                                }
                                        ) {
                                            AsyncImage(
                                                model = file,
                                                contentDescription = "Saved E-Signature",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(6.dp)
                                            )
                                        }

                                        if (onSignatureCreated != null) {
                                            OutlinedButton(
                                                onClick = { onSignatureCreated(file) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text("Use")
                                            }
                                        }

                                        IconButton(
                                            onClick = {
                                                PdfExporter.shareFile(
                                                    context = context,
                                                    file = file,
                                                    mimeType = "image/png",
                                                    chooserTitle = "Share Transparent Signature PNG"
                                                )
                                            }
                                        ) {
                                            Icon(
                                                Icons.Rounded.Share,
                                                contentDescription = "Share signature PNG",
                                                tint = OpticalCobalt
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                PageAnnotationEngine.deleteSignature(file)
                                                savedSignatures = PageAnnotationEngine.listSavedSignatures(context)
                                            }
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete signature",
                                                tint = MaterialTheme.colorScheme.error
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
    }
}

@Composable
private fun InkColorPickerRow(
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Ink Color",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SIGNATURE_INK_SWATCHES.forEachIndexed { idx, swatch ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { onSelect(idx) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(swatch.composeColor)
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) OpticalCobalt else Color.LightGray,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = swatch.label,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
