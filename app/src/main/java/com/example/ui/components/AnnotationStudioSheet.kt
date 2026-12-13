package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianMuted
import com.example.ui.theme.ObsidianOnSurface
import com.example.ui.theme.ObsidianSurface
import com.example.util.MarkupStroke
import com.example.util.PageAnnotationEngine
import com.example.util.PageAnnotationLayer
import com.example.util.RedactionBox
import com.example.util.SignaturePlacement
import com.example.util.StickyNote
import com.example.util.StrokePoint
import com.example.util.WatermarkConfig
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.max
import kotlin.math.min

enum class AnnotationTool(val label: String) {
    SIGNATURE("Sign"),
    NOTE("Comment"),
    HIGHLIGHT("Highlight"),
    PEN("Pen"),
    WATERMARK("Watermark"),
    REDACT("Redact / Blur")
}

@Composable
fun AnnotationStudioDialog(
    baseBitmap: Bitmap,
    initialLayer: PageAnnotationLayer,
    initialTool: AnnotationTool = AnnotationTool.SIGNATURE,
    onApply: (PageAnnotationLayer) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTool by remember(initialTool) { mutableStateOf(initialTool) }
    var strokes by remember { mutableStateOf(initialLayer.strokes) }
    var redactions by remember { mutableStateOf(initialLayer.redactions) }
    var stickyNotes by remember { mutableStateOf(initialLayer.stickyNotes) }
    var signature by remember { mutableStateOf(initialLayer.signature) }
    var watermark by remember { mutableStateOf(initialLayer.watermark) }

    // Active tool options
    var penColor by remember { mutableStateOf(Color(0xFF1D4ED8)) }
    var highlightColor by remember { mutableStateOf(Color(0xFFFACC15)) }
    var useBlurInsteadOfBlack by remember { mutableStateOf(false) }

    // Live drawing states
    val activeStrokePoints = remember { mutableStateListOf<StrokePoint>() }
    var activeRedactStart by remember { mutableStateOf<StrokePoint?>(null) }
    var activeRedactEnd by remember { mutableStateOf<StrokePoint?>(null) }

    // Dialog states
    var showSignaturePad by remember { mutableStateOf(false) }
    var showWatermarkEditor by remember { mutableStateOf(false) }
    var pendingNotePoint by remember { mutableStateOf<StrokePoint?>(null) }
    var pendingNoteText by remember { mutableStateOf("") }
    var savedSignatures by remember { mutableStateOf(PageAnnotationEngine.listSavedSignatures(context)) }

    val sigPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val file = PageAnnotationEngine.importSignatureFromUri(context, uri)
                if (file != null) {
                    savedSignatures = PageAnnotationEngine.listSavedSignatures(context)
                    signature = SignaturePlacement(filePath = file.absolutePath)
                }
            }
        }
    }

    val sigPreviewBitmap = remember(signature?.filePath) {
        signature?.filePath?.let { path ->
            if (File(path).exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
        }
    }

    val imgAspect = remember(baseBitmap) {
        (baseBitmap.width.toFloat() / baseBitmap.height.toFloat().coerceAtLeast(1f)).coerceIn(0.45f, 1.8f)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = ObsidianBg
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianSurface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("annotation_close_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = Color.White)
                        }
                        Column {
                            Text(
                                text = "Sign, Markup & Redact",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = when (activeTool) {
                                    AnnotationTool.SIGNATURE -> "Draw, upload or drag E-Signature"
                                    AnnotationTool.WATERMARK -> "Add diagonal or center security stamp"
                                    AnnotationTool.PEN -> "Draw notes directly on the page"
                                    AnnotationTool.HIGHLIGHT -> "Highlight important lines"
                                    AnnotationTool.REDACT -> if (useBlurInsteadOfBlack) "Drag to mosaic blur sensitive info" else "Drag to black-out sensitive info"
                                    AnnotationTool.NOTE -> "Tap anywhere on the page to place a note"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ObsidianMuted
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = {
                                when {
                                    strokes.isNotEmpty() && (activeTool == AnnotationTool.PEN || activeTool == AnnotationTool.HIGHLIGHT) ->
                                        strokes = strokes.dropLast(1)
                                    redactions.isNotEmpty() && activeTool == AnnotationTool.REDACT ->
                                        redactions = redactions.dropLast(1)
                                    stickyNotes.isNotEmpty() && activeTool == AnnotationTool.NOTE ->
                                        stickyNotes = stickyNotes.dropLast(1)
                                    strokes.isNotEmpty() -> strokes = strokes.dropLast(1)
                                    redactions.isNotEmpty() -> redactions = redactions.dropLast(1)
                                    stickyNotes.isNotEmpty() -> stickyNotes = stickyNotes.dropLast(1)
                                    signature != null -> signature = null
                                    watermark.isEnabled -> watermark = WatermarkConfig()
                                }
                            },
                            modifier = Modifier.testTag("annotation_undo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", tint = ObsidianOnSurface)
                        }
                        Button(
                            onClick = {
                                onApply(
                                    PageAnnotationLayer(
                                        strokes = strokes,
                                        redactions = redactions,
                                        stickyNotes = stickyNotes,
                                        signature = signature,
                                        watermark = watermark
                                    )
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("annotation_apply_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Apply")
                        }
                    }
                }

                // Main Interactive Document Canvas
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
                    Box(
                        modifier = Modifier
                            .aspectRatio(imgAspect)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(activeTool, penColor, highlightColor, useBlurInsteadOfBlack, signature) {
                                if (activeTool == AnnotationTool.NOTE) {
                                    detectTapGestures { offset ->
                                        if (canvasSize.width > 0 && canvasSize.height > 0) {
                                            pendingNotePoint = StrokePoint(
                                                (offset.x / canvasSize.width).coerceIn(0.08f, 0.92f),
                                                (offset.y / canvasSize.height).coerceIn(0.08f, 0.92f)
                                            )
                                            pendingNoteText = ""
                                        }
                                    }
                                } else {
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectDragGestures
                                            val nx = (start.x / canvasSize.width).coerceIn(0f, 1f)
                                            val ny = (start.y / canvasSize.height).coerceIn(0f, 1f)
                                            when (activeTool) {
                                                AnnotationTool.PEN, AnnotationTool.HIGHLIGHT -> {
                                                    activeStrokePoints.clear()
                                                    activeStrokePoints.add(StrokePoint(nx, ny))
                                                }
                                                AnnotationTool.REDACT -> {
                                                    activeRedactStart = StrokePoint(nx, ny)
                                                    activeRedactEnd = StrokePoint(nx, ny)
                                                }
                                                AnnotationTool.SIGNATURE -> {
                                                    signature?.let { cur ->
                                                        signature = cur.copy(
                                                            centerX = nx.coerceIn(0.08f, 0.92f),
                                                            centerY = ny.coerceIn(0.08f, 0.92f)
                                                        )
                                                    }
                                                }
                                                else -> Unit
                                            }
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectDragGestures
                                            val nx = (change.position.x / canvasSize.width).coerceIn(0f, 1f)
                                            val ny = (change.position.y / canvasSize.height).coerceIn(0f, 1f)
                                            when (activeTool) {
                                                AnnotationTool.PEN, AnnotationTool.HIGHLIGHT -> {
                                                    activeStrokePoints.add(StrokePoint(nx, ny))
                                                }
                                                AnnotationTool.REDACT -> {
                                                    activeRedactEnd = StrokePoint(nx, ny)
                                                }
                                                AnnotationTool.SIGNATURE -> {
                                                    signature?.let { cur ->
                                                        signature = cur.copy(
                                                            centerX = nx.coerceIn(0.08f, 0.92f),
                                                            centerY = ny.coerceIn(0.08f, 0.92f)
                                                        )
                                                    }
                                                }
                                                else -> Unit
                                            }
                                        },
                                        onDragEnd = {
                                            when (activeTool) {
                                                AnnotationTool.PEN, AnnotationTool.HIGHLIGHT -> {
                                                    if (activeStrokePoints.size >= 2) {
                                                        val isHl = activeTool == AnnotationTool.HIGHLIGHT
                                                        strokes = strokes + MarkupStroke(
                                                            points = activeStrokePoints.toList(),
                                                            colorArgb = (if (isHl) highlightColor else penColor).toArgb(),
                                                            widthFraction = if (isHl) 0.036f else 0.008f,
                                                            isHighlighter = isHl
                                                        )
                                                    }
                                                    activeStrokePoints.clear()
                                                }
                                                AnnotationTool.REDACT -> {
                                                    val s = activeRedactStart
                                                    val e = activeRedactEnd
                                                    if (s != null && e != null) {
                                                        val l = min(s.x, e.x)
                                                        val r = max(s.x, e.x)
                                                        val t = min(s.y, e.y)
                                                        val b = max(s.y, e.y)
                                                        if (r - l > 0.02f && b - t > 0.015f) {
                                                            redactions = redactions + RedactionBox(
                                                                left = l,
                                                                top = t,
                                                                right = r,
                                                                bottom = b,
                                                                isBlur = useBlurInsteadOfBlack
                                                            )
                                                        }
                                                    }
                                                    activeRedactStart = null
                                                    activeRedactEnd = null
                                                }
                                                else -> Unit
                                            }
                                        }
                                    )
                                }
                            }
                    ) {
                        Image(
                            bitmap = baseBitmap.asImageBitmap(),
                            contentDescription = "Annotated page preview",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Live Vector Preview Layer
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height

                            // Redactions
                            redactions.forEach { box ->
                                val l = box.left * w
                                val t = box.top * h
                                val bw = (box.right - box.left) * w
                                val bh = (box.bottom - box.top) * h
                                drawRect(
                                    color = if (box.isBlur) Color(0xCC94A3B8) else Color.Black,
                                    topLeft = Offset(l, t),
                                    size = Size(bw, bh)
                                )
                                if (box.isBlur) {
                                    drawRect(
                                        color = Color.White.copy(alpha = 0.7f),
                                        topLeft = Offset(l, t),
                                        size = Size(bw, bh),
                                        style = Stroke(width = 2f)
                                    )
                                }
                            }

                            // Active drag redaction box
                            val rs = activeRedactStart
                            val re = activeRedactEnd
                            if (rs != null && re != null) {
                                val l = min(rs.x, re.x) * w
                                val t = min(rs.y, re.y) * h
                                val bw = (max(rs.x, re.x) - min(rs.x, re.x)) * w
                                val bh = (max(rs.y, re.y) - min(rs.y, re.y)) * h
                                drawRect(
                                    color = if (useBlurInsteadOfBlack) Color(0x9938BDF8) else Color(0xAA000000),
                                    topLeft = Offset(l, t),
                                    size = Size(bw, bh)
                                )
                            }

                            // Committed strokes
                            strokes.forEach { stroke ->
                                if (stroke.points.size >= 2) {
                                    val path = Path().apply {
                                        moveTo(stroke.points.first().x * w, stroke.points.first().y * h)
                                        for (i in 1 until stroke.points.size) {
                                            lineTo(stroke.points[i].x * w, stroke.points[i].y * h)
                                        }
                                    }
                                    val baseColor = Color(stroke.colorArgb)
                                    drawPath(
                                        path = path,
                                        color = if (stroke.isHighlighter) baseColor.copy(alpha = 0.42f) else baseColor,
                                        style = Stroke(
                                            width = (stroke.widthFraction * min(w, h)).coerceAtLeast(3f),
                                            cap = if (stroke.isHighlighter) StrokeCap.Square else StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                            }

                            // Active freehand stroke
                            if (activeStrokePoints.size >= 2) {
                                val isHl = activeTool == AnnotationTool.HIGHLIGHT
                                val path = Path().apply {
                                    moveTo(activeStrokePoints.first().x * w, activeStrokePoints.first().y * h)
                                    for (i in 1 until activeStrokePoints.size) {
                                        lineTo(activeStrokePoints[i].x * w, activeStrokePoints[i].y * h)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = if (isHl) highlightColor.copy(alpha = 0.42f) else penColor,
                                    style = Stroke(
                                        width = ((if (isHl) 0.036f else 0.008f) * min(w, h)).coerceAtLeast(3f),
                                        cap = if (isHl) StrokeCap.Square else StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }

                            // Sticky note badges preview
                            stickyNotes.forEach { note ->
                                val nw = (w * 0.28f).coerceIn(72f, 190f)
                                val nh = nw * 0.46f
                                val nl = (note.x * w - nw / 2f).coerceIn(8f, (w - nw - 8f).coerceAtLeast(8f))
                                val nt = (note.y * h - nh / 2f).coerceIn(8f, (h - nh - 8f).coerceAtLeast(8f))
                                drawRect(
                                    color = Color(0xFFFEF08A),
                                    topLeft = Offset(nl, nt),
                                    size = Size(nw, nh)
                                )
                                drawRect(
                                    color = Color(0xFFCA8A04),
                                    topLeft = Offset(nl, nt),
                                    size = Size(nw, nh),
                                    style = Stroke(width = 2.5f)
                                )
                            }
                        }

                        // Watermark live preview badge
                        if (watermark.isEnabled) {
                            Surface(
                                color = Color(0x33DC2626),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.5.dp, Color(0x99DC2626)),
                                modifier = Modifier.align(Alignment.Center)
                            ) {
                                Text(
                                    text = watermark.text.uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xCCDC2626),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }

                        // Signature live draggable preview
                        val curSig = signature
                        if (curSig != null && sigPreviewBitmap != null && canvasSize.width > 0) {
                            val sigFrac = curSig.widthFraction.coerceIn(0.14f, 0.72f)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(
                                        start = ((curSig.centerX - sigFrac / 2f).coerceIn(0.02f, 0.75f) * canvasSize.width / LocalContext.current.resources.displayMetrics.density).dp,
                                        top = ((curSig.centerY - 0.08f).coerceIn(0.02f, 0.82f) * canvasSize.height / LocalContext.current.resources.displayMetrics.density).dp
                                    )
                                    .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                    .padding(4.dp)
                            ) {
                                Image(
                                    bitmap = sigPreviewBitmap,
                                    contentDescription = "Placed signature",
                                    modifier = Modifier.width((sigFrac * canvasSize.width / LocalContext.current.resources.displayMetrics.density).dp)
                                )
                            }
                        }
                    }
                }

                // Contextual Tool Options Strip
                Surface(
                    color = ObsidianSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (activeTool) {
                            AnnotationTool.SIGNATURE -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = { showSignaturePad = true },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("draw_signature_button")
                                    ) {
                                        Icon(Icons.Rounded.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Draw Signature")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            sigPhotoPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Upload")
                                    }
                                    if (signature != null) {
                                        IconButton(onClick = { signature = null }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove signature", tint = Color(0xFFF87171))
                                        }
                                    }
                                }
                                if (savedSignatures.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        savedSignatures.take(6).forEach { file ->
                                            val thumb = remember(file.absolutePath) {
                                                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                                            }
                                            if (thumb != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = Color.White,
                                                    border = BorderStroke(
                                                        width = if (signature?.filePath == file.absolutePath) 2.dp else 1.dp,
                                                        color = if (signature?.filePath == file.absolutePath) MaterialTheme.colorScheme.primary else ObsidianMuted
                                                    ),
                                                    modifier = Modifier
                                                        .height(42.dp)
                                                        .clickable {
                                                            signature = SignaturePlacement(filePath = file.absolutePath)
                                                        }
                                                ) {
                                                    Image(
                                                        bitmap = thumb,
                                                        contentDescription = "Saved signature",
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                signature?.let { curSig ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Size", color = ObsidianOnSurface, style = MaterialTheme.typography.labelSmall)
                                        Spacer(Modifier.width(8.dp))
                                        Slider(
                                            value = curSig.widthFraction,
                                            onValueChange = { signature = curSig.copy(widthFraction = it) },
                                            valueRange = 0.16f..0.68f,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            AnnotationTool.WATERMARK -> {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val presets = listOf(
                                        "CONFIDENTIAL",
                                        "For KYC verification only",
                                        "COPY",
                                        "PAID",
                                        "ORIGINAL"
                                    )
                                    presets.forEach { preset ->
                                        FilterChip(
                                            selected = watermark.text.equals(preset, ignoreCase = true),
                                            onClick = {
                                                watermark = watermark.copy(text = preset)
                                            },
                                            label = { Text(preset) }
                                        )
                                    }
                                    OutlinedButton(onClick = { showWatermarkEditor = true }) {
                                        Text("Custom…")
                                    }
                                    if (watermark.isEnabled) {
                                        TextButton(onClick = { watermark = WatermarkConfig() }) {
                                            Text("Remove", color = Color(0xFFF87171))
                                        }
                                    }
                                }
                            }

                            AnnotationTool.PEN -> {
                                ColorPickerStrip(
                                    colors = listOf(Color(0xFF0F172A), Color(0xFF1D4ED8), Color(0xFFDC2626), Color(0xFF15803D)),
                                    selected = penColor,
                                    onSelect = { penColor = it }
                                )
                            }

                            AnnotationTool.HIGHLIGHT -> {
                                ColorPickerStrip(
                                    colors = listOf(Color(0xFFFACC15), Color(0xFF4ADE80), Color(0xFF38BDF8), Color(0xFFF472B6)),
                                    selected = highlightColor,
                                    onSelect = { highlightColor = it }
                                )
                            }

                            AnnotationTool.REDACT -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = !useBlurInsteadOfBlack,
                                        onClick = { useBlurInsteadOfBlack = false },
                                        label = { Text("Solid Blackout") }
                                    )
                                    FilterChip(
                                        selected = useBlurInsteadOfBlack,
                                        onClick = { useBlurInsteadOfBlack = true },
                                        label = { Text("Mosaic Blur") },
                                        leadingIcon = { Icon(Icons.Rounded.BlurOn, null, modifier = Modifier.size(16.dp)) }
                                    )
                                }
                            }

                            AnnotationTool.NOTE -> {
                                Text(
                                    text = if (stickyNotes.isEmpty()) {
                                        "Tap anywhere on the page above to pin a sticky comment."
                                    } else {
                                        "${stickyNotes.size} sticky ${if (stickyNotes.size == 1) "note" else "notes"} pinned • Tap page to add another"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ObsidianOnSurface
                                )
                            }
                        }

                        // Bottom Tool Selector Tabs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AnnotationTool.entries.forEach { tool ->
                                val selected = activeTool == tool
                                FilterChip(
                                    selected = selected,
                                    onClick = { activeTool = tool },
                                    label = {
                                        Text(
                                            text = tool.label,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = when (tool) {
                                                AnnotationTool.SIGNATURE -> Icons.Rounded.Draw
                                                AnnotationTool.WATERMARK -> Icons.Rounded.Verified
                                                AnnotationTool.PEN -> Icons.Rounded.Edit
                                                AnnotationTool.HIGHLIGHT -> Icons.Rounded.Highlight
                                                AnnotationTool.REDACT -> Icons.Rounded.BlurOn
                                                AnnotationTool.NOTE -> Icons.AutoMirrored.Rounded.StickyNote2
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("annotation_tool_${tool.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Draw E-Signature Pad Dialog
    if (showSignaturePad) {
        SignaturePadDialog(
            onSave = { drawnStrokes, inkColor ->
                showSignaturePad = false
                scope.launch {
                    val file = PageAnnotationEngine.saveSignatureFromStrokes(context, drawnStrokes, inkColor)
                    if (file != null) {
                        savedSignatures = PageAnnotationEngine.listSavedSignatures(context)
                        signature = SignaturePlacement(filePath = file.absolutePath)
                    }
                }
            },
            onDismiss = { showSignaturePad = false }
        )
    }

    // Custom Watermark Dialog
    if (showWatermarkEditor) {
        var customText by remember { mutableStateOf(watermark.text) }
        var isTiled by remember { mutableStateOf(watermark.tiled) }
        AlertDialog(
            onDismissRequest = { showWatermarkEditor = false },
            title = { Text("Custom Watermark") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { customText = it.take(48) },
                        label = { Text("Watermark text") },
                        placeholder = { Text("e.g., For KYC verification only") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Repeat across page (Tiled)")
                        Switch(checked = isTiled, onCheckedChange = { isTiled = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    watermark = watermark.copy(text = customText.trim(), tiled = isTiled)
                    showWatermarkEditor = false
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWatermarkEditor = false }) { Text("Cancel") }
            }
        )
    }

    // Add Sticky Note Dialog
    val notePt = pendingNotePoint
    if (notePt != null) {
        AlertDialog(
            onDismissRequest = { pendingNotePoint = null },
            title = { Text("Add Sticky Note") },
            text = {
                OutlinedTextField(
                    value = pendingNoteText,
                    onValueChange = { pendingNoteText = it.take(90) },
                    label = { Text("Comment") },
                    placeholder = { Text("Verified by accounts…") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = pendingNoteText.isNotBlank(),
                    onClick = {
                        stickyNotes = stickyNotes + StickyNote(
                            id = "n_${System.currentTimeMillis()}",
                            x = notePt.x,
                            y = notePt.y,
                            text = pendingNoteText.trim()
                        )
                        pendingNotePoint = null
                    }
                ) {
                    Text("Pin Note")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingNotePoint = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ColorPickerStrip(
    colors: List<Color>,
    selected: Color,
    onSelect: (Color) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Ink:", color = ObsidianOnSurface, style = MaterialTheme.typography.labelMedium)
        colors.forEach { c ->
            val isSel = c == selected
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(c)
                    .border(
                        width = if (isSel) 3.dp else 1.dp,
                        color = if (isSel) Color.White else ObsidianMuted,
                        shape = CircleShape
                    )
                    .clickable { onSelect(c) }
            )
        }
    }
}

@Composable
private fun SignaturePadDialog(
    onSave: (List<List<StrokePoint>>, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    val committedStrokes = remember { mutableStateListOf<List<StrokePoint>>() }
    val currentStroke = remember { mutableStateListOf<StrokePoint>() }
    var inkColor by remember { mutableIntStateOf(0xFF0F172A.toInt()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Draw Your E-Signature") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .border(1.5.dp, Color(0xFFCBD5E1), RoundedCornerShape(14.dp))
                        .onSizeChanged { padSize = it }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    if (padSize.width > 0 && padSize.height > 0) {
                                        currentStroke.clear()
                                        currentStroke.add(
                                            StrokePoint(
                                                (offset.x / padSize.width).coerceIn(0f, 1f),
                                                (offset.y / padSize.height).coerceIn(0f, 1f)
                                            )
                                        )
                                    }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    if (padSize.width > 0 && padSize.height > 0) {
                                        currentStroke.add(
                                            StrokePoint(
                                                (change.position.x / padSize.width).coerceIn(0f, 1f),
                                                (change.position.y / padSize.height).coerceIn(0f, 1f)
                                            )
                                        )
                                    }
                                },
                                onDragEnd = {
                                    if (currentStroke.size >= 2) {
                                        committedStrokes.add(currentStroke.toList())
                                    }
                                    currentStroke.clear()
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        drawLine(
                            color = Color(0xFFE2E8F0),
                            start = Offset(24f, h * 0.78f),
                            end = Offset(w - 24f, h * 0.78f),
                            strokeWidth = 2f
                        )
                        val all = committedStrokes + listOf(currentStroke.toList())
                        all.forEach { pts ->
                            if (pts.size >= 2) {
                                val path = Path().apply {
                                    moveTo(pts.first().x * w, pts.first().y * h)
                                    for (i in 1 until pts.size) {
                                        lineTo(pts[i].x * w, pts[i].y * h)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = Color(inkColor),
                                    style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                    }
                    if (committedStrokes.isEmpty() && currentStroke.isEmpty()) {
                        Text(
                            text = "Sign inside this box",
                            color = Color(0xFF94A3B8),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(0xFF0F172A.toInt(), 0xFF1D4ED8.toInt(), 0xFF1E3A8A.toInt()).forEach { col ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(col))
                                    .border(if (inkColor == col) 2.5.dp else 1.dp, Color.Gray, CircleShape)
                                    .clickable { inkColor = col }
                            )
                        }
                    }
                    TextButton(onClick = {
                        committedStrokes.clear()
                        currentStroke.clear()
                    }) {
                        Text("Clear")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = committedStrokes.isNotEmpty(),
                onClick = { onSave(committedStrokes.toList(), inkColor) }
            ) {
                Text("Save & Place")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
