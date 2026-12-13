package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.ui.theme.ObsidianBg
import com.example.util.ImageProcessor
import com.example.util.PdfExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.roundToInt

enum class IdPhotoPreset(
    val label: String,
    val subtitle: String,
    val widthPx: Int,
    val heightPx: Int,
    val sheetCols: Int,
    val sheetRows: Int
) {
    US_PASSPORT(
        label = "US Passport",
        subtitle = "2×2 in (51×51 mm)",
        widthPx = 600,
        heightPx = 600,
        sheetCols = 2,
        sheetRows = 2
    ),
    INDIA_EU_VISA(
        label = "India / UK / EU",
        subtitle = "35×45 mm",
        widthPx = 413,
        heightPx = 531,
        sheetCols = 3,
        sheetRows = 2
    ),
    PAN_STAMP(
        label = "PAN / Stamp",
        subtitle = "25×35 mm",
        widthPx = 354,
        heightPx = 496,
        sheetCols = 4,
        sheetRows = 2
    )
}

enum class IdBackgroundOption(val label: String, val argb: Int?) {
    ORIGINAL("Original", null),
    PURE_WHITE("White", Color.WHITE),
    PASSPORT_BLUE("Light Blue", Color.rgb(219, 234, 254)),
    STUDIO_GRAY("Off-White", Color.rgb(241, 245, 249))
}

/**
 * Pure on-device studio processor for Passport & Visa ID photos:
 * - Standard aspect center/headroom portrait crop
 * - Border-seeded studio background replacement (keeps subject face/hair/clothing intact)
 * - Printable 4×6 in (1800×1200 @ 300 DPI) multi-photo sheet with cut guides
 */
object IdPhotoProcessor {

    fun generateIdPhoto(
        source: Bitmap,
        preset: IdPhotoPreset,
        background: IdBackgroundOption,
        bgTolerance: Float,
        verticalShift: Float,
        buildPrintSheet: Boolean
    ): Bitmap {
        val cropped = cropToAspect(source, preset.widthPx, preset.heightPx, verticalShift)
        val processedSingle = if (background.argb != null) {
            val replaced = replaceStudioBackground(cropped, background.argb, bgTolerance)
            if (replaced !== cropped) cropped.recycle()
            replaced
        } else {
            cropped
        }

        if (!buildPrintSheet) return processedSingle

        val sheet = compose4x6PrintSheet(processedSingle, preset)
        processedSingle.recycle()
        return sheet
    }

    private fun cropToAspect(src: Bitmap, outW: Int, outH: Int, verticalShift: Float): Bitmap {
        val targetAspect = outW.toFloat() / outH.toFloat()
        val srcW = src.width.toFloat()
        val srcH = src.height.toFloat()
        val srcAspect = srcW / srcH.coerceAtLeast(1f)

        val cropW: Float
        val cropH: Float
        if (srcAspect > targetAspect) {
            cropH = srcH
            cropW = cropH * targetAspect
        } else {
            cropW = srcW
            cropH = cropW / targetAspect
        }

        val left = ((srcW - cropW) / 2f).coerceAtLeast(0f)
        // Bias slightly upward so head & shoulders are framed naturally, adjustable via verticalShift
        val maxTop = (srcH - cropH).coerceAtLeast(0f)
        val top = (maxTop * (0.28f + verticalShift * 0.45f)).coerceIn(0f, maxTop)

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val srcRect = Rect(
            left.roundToInt(),
            top.roundToInt(),
            (left + cropW).roundToInt().coerceAtMost(src.width),
            (top + cropH).roundToInt().coerceAtMost(src.height)
        )
        canvas.drawBitmap(src, srcRect, RectF(0f, 0f, outW.toFloat(), outH.toFloat()), paint)
        return out
    }

    private fun replaceStudioBackground(src: Bitmap, replacementColor: Int, toleranceNormalized: Float): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)

        // Sample average backdrop tone along top, top-left, and top-right borders
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var cnt = 0L
        val bandY = (h * 0.12f).toInt().coerceAtLeast(4)
        for (x in 0 until w step 3) {
            val c = px[x]
            sumR += (c ushr 16) and 0xFF
            sumG += (c ushr 8) and 0xFF
            sumB += c and 0xFF
            cnt++
        }
        for (y in 0 until bandY step 3) {
            val cL = px[y * w]
            val cR = px[y * w + (w - 1)]
            sumR += ((cL ushr 16) and 0xFF) + ((cR ushr 16) and 0xFF)
            sumG += ((cL ushr 8) and 0xFF) + ((cR ushr 8) and 0xFF)
            sumB += (cL and 0xFF) + (cR and 0xFF)
            cnt += 2
        }
        val seedR = (sumR / cnt.coerceAtLeast(1L)).toInt()
        val seedG = (sumG / cnt.coerceAtLeast(1L)).toInt()
        val seedB = (sumB / cnt.coerceAtLeast(1L)).toInt()

        val threshold = (42 + toleranceNormalized * 105f).toInt()
        val softEdge = threshold + 28
        val visited = BooleanArray(w * h)
        val isBg = BooleanArray(w * h)
        val queue = ArrayDeque<Int>(w * 4)

        fun colorDistToSeed(c: Int): Int {
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            return abs(r - seedR) + abs(g - seedG) + abs(b - seedB)
        }

        // Seed BFS from outer left, right, and top perimeter so interior subject regions stay protected
        for (x in 0 until w) {
            val idx = x
            if (colorDistToSeed(px[idx]) <= threshold + 25) {
                visited[idx] = true
                queue.add(idx)
            }
        }
        for (y in 0 until (h * 0.85f).toInt()) {
            val leftIdx = y * w
            if (!visited[leftIdx] && colorDistToSeed(px[leftIdx]) <= threshold + 25) {
                visited[leftIdx] = true
                queue.add(leftIdx)
            }
            val rightIdx = y * w + (w - 1)
            if (!visited[rightIdx] && colorDistToSeed(px[rightIdx]) <= threshold + 25) {
                visited[rightIdx] = true
                queue.add(rightIdx)
            }
        }

        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            isBg[idx] = true
            val x = idx % w
            val y = idx / w
            val curC = px[idx]
            val cr = (curC ushr 16) and 0xFF
            val cg = (curC ushr 8) and 0xFF
            val cb = curC and 0xFF

            fun tryEnqueue(nx: Int, ny: Int) {
                if (nx < 0 || nx >= w || ny < 0 || ny >= h) return
                val nIdx = ny * w + nx
                if (visited[nIdx]) return
                val nc = px[nIdx]
                val nr = (nc ushr 16) and 0xFF
                val ng = (nc ushr 8) and 0xFF
                val nb = nc and 0xFF
                val localDiff = abs(nr - cr) + abs(ng - cg) + abs(nb - cb)
                val seedDiff = abs(nr - seedR) + abs(ng - seedG) + abs(nb - seedB)
                if (seedDiff <= threshold || (seedDiff <= softEdge && localDiff <= 28)) {
                    visited[nIdx] = true
                    queue.add(nIdx)
                }
            }

            tryEnqueue(x - 1, y)
            tryEnqueue(x + 1, y)
            tryEnqueue(x, y - 1)
            tryEnqueue(x, y + 1)
        }

        val repR = (replacementColor ushr 16) and 0xFF
        val repG = (replacementColor ushr 8) and 0xFF
        val repB = replacementColor and 0xFF

        // Feather 1px boundary between subject & replaced backdrop for smooth hair edges
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val idx = row + x
                if (isBg[idx]) {
                    px[idx] = replacementColor
                } else if (x in 1 until (w - 1) && y in 1 until (h - 1)) {
                    var bgNeighbors = 0
                    if (isBg[idx - 1]) bgNeighbors++
                    if (isBg[idx + 1]) bgNeighbors++
                    if (isBg[idx - w]) bgNeighbors++
                    if (isBg[idx + w]) bgNeighbors++
                    if (bgNeighbors >= 2) {
                        val c = px[idx]
                        val r = ((c ushr 16) and 0xFF)
                        val g = ((c ushr 8) and 0xFF)
                        val b = (c and 0xFF)
                        val blend = 0.45f
                        val nr = (r * (1f - blend) + repR * blend).toInt()
                        val ng = (g * (1f - blend) + repG * blend).toInt()
                        val nb = (b * (1f - blend) + repB * blend).toInt()
                        px[idx] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
                    }
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun compose4x6PrintSheet(singlePhoto: Bitmap, preset: IdPhotoPreset): Bitmap {
        // 4×6 inch landscape @ 300 DPI = 1800 × 1200 px
        val sheetW = 1800
        val sheetH = 1200
        val out = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val cols = preset.sheetCols
        val rows = preset.sheetRows
        val marginX = 72f
        val marginY = 64f
        val gap = 28f

        val maxTileW = (sheetW - marginX * 2f - gap * (cols - 1)) / cols
        val maxTileH = (sheetH - marginY * 2f - gap * (rows - 1) - 44f) / rows
        val scale = minOf(maxTileW / singlePhoto.width.toFloat(), maxTileH / singlePhoto.height.toFloat())
        val tileW = singlePhoto.width * scale
        val tileH = singlePhoto.height * scale

        val gridW = tileW * cols + gap * (cols - 1)
        val gridH = tileH * rows + gap * (rows - 1)
        val startX = (sheetW - gridW) / 2f
        val startY = (sheetH - 44f - gridH) / 2f

        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val cutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            style = Paint.Style.STROKE
            strokeWidth = 2f
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val left = startX + c * (tileW + gap)
                val top = startY + r * (tileH + gap)
                val rect = RectF(left, top, left + tileW, top + tileH)
                canvas.drawBitmap(singlePhoto, null, rect, bmpPaint)
                canvas.drawRect(rect, cutPaint)
            }
        }

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "PDF Scaner • ${preset.label} (${preset.subtitle}) • 4×6 in Print Sheet (${cols * rows} photos)",
            sheetW / 2f,
            sheetH - 24f,
            labelPaint
        )
        return out
    }
}

@Composable
fun IdPhotoMakerDialog(
    onSaveToLibrary: (Bitmap, String) -> Unit,
    onSaveJpgToGallery: (Bitmap, String) -> Unit,
    onPrintPhoto: (Bitmap, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRendering by remember { mutableStateOf(false) }

    var selectedPreset by remember { mutableStateOf(IdPhotoPreset.US_PASSPORT) }
    var selectedBg by remember { mutableStateOf(IdBackgroundOption.PURE_WHITE) }
    var bgTolerance by remember { mutableFloatStateOf(0.45f) }
    var verticalShift by remember { mutableFloatStateOf(0f) }
    var buildPrintSheet by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            scope.launch {
                val bmp = ImageProcessor.decodeSampledBitmapFromUri(context, uri)
                if (bmp != null) {
                    sourceBitmap = bmp
                }
            }
        }
    }

    fun launchCameraCapture() {
        val dir = File(context.cacheDir, "id_photos").apply { if (!exists()) mkdirs() }
        val file = File(dir, "id_cam_${System.currentTimeMillis()}.jpg")
        val uri = PdfExporter.getShareUri(context, file)
        pendingCameraUri = uri
        takePictureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCameraCapture()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = ImageProcessor.decodeSampledBitmapFromUri(context, uri)
                if (bmp != null) {
                    sourceBitmap = bmp
                }
            }
        }
    }

    LaunchedEffect(sourceBitmap, selectedPreset, selectedBg, bgTolerance, verticalShift, buildPrintSheet) {
        val src = sourceBitmap ?: return@LaunchedEffect
        isRendering = true
        val generated = withContext(Dispatchers.Default) {
            IdPhotoProcessor.generateIdPhoto(
                source = src,
                preset = selectedPreset,
                background = selectedBg,
                bgTolerance = bgTolerance,
                verticalShift = verticalShift,
                buildPrintSheet = buildPrintSheet
            )
        }
        previewBitmap = generated
        isRendering = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Header
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Badge,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "Passport & Visa ID Photo Maker",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${selectedPreset.label} • ${selectedPreset.subtitle}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("id_photo_close_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close ID Photo Maker")
                        }
                    }
                }

                // Scrollable Studio Workspace
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Photo Preview Stage
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = ObsidianBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(if (buildPrintSheet) 1.45f else 0.95f)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            val bmp = previewBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Generated ID photo preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(14.dp)
                                )
                                if (isRendering) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(14.dp)
                                            .size(22.dp)
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Badge,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Text(
                                        text = "Take a Portrait or Pick a Photo",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = androidx.compose.ui.graphics.Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Automatically crops to official Passport / Visa dimensions with studio background replacement & 4×6 print sheet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.72f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    // Camera + Gallery Source Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) launchCameraCapture()
                                else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("id_photo_camera_button")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Camera")
                        }

                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("id_photo_gallery_button")
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pick Photo")
                        }
                    }

                    // Official Size Presets
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Official Size Preset",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IdPhotoPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = selectedPreset == preset,
                                    onClick = { selectedPreset = preset },
                                    label = { Text("${preset.label} (${preset.subtitle})") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.testTag("id_preset_${preset.name.lowercase()}")
                                )
                            }
                        }
                    }

                    // Studio Background Replacement
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Studio Background Color",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IdBackgroundOption.entries.forEach { bg ->
                                FilterChip(
                                    selected = selectedBg == bg,
                                    onClick = { selectedBg = bg },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (bg.argb != null) androidx.compose.ui.graphics.Color(bg.argb)
                                                    else MaterialTheme.colorScheme.surfaceVariant
                                                )
                                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                        )
                                    },
                                    label = { Text(bg.label) },
                                    modifier = Modifier.testTag("id_bg_${bg.name.lowercase()}")
                                )
                            }
                        }
                    }

                    // Sliders for Background Tolerance & Head Framing
                    if (sourceBitmap != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (selectedBg != IdBackgroundOption.ORIGINAL) {
                                    Text(
                                        text = "Background Cutout Strength (${(bgTolerance * 100).roundToInt()}%)",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Slider(
                                        value = bgTolerance,
                                        onValueChange = { bgTolerance = it },
                                        valueRange = 0.1f..0.95f
                                    )
                                }
                                Text(
                                    text = "Vertical Head Position",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Slider(
                                    value = verticalShift,
                                    onValueChange = { verticalShift = it },
                                    valueRange = -0.6f..0.6f
                                )
                            }
                        }
                    }

                    // 4x6 Printable Multi-Photo Sheet Toggle
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.GridView, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text(
                                        text = "4×6 in Printable Sheet (${selectedPreset.sheetCols * selectedPreset.sheetRows} photos)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Arranges copies with dashed cut guides ready for wireless printing",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = buildPrintSheet,
                                onCheckedChange = { buildPrintSheet = it },
                                modifier = Modifier.testTag("id_photo_sheet_toggle")
                            )
                        }
                    }
                }

                // Bottom Save & Print Actions
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val ready = previewBitmap
                    val outputTitle = if (buildPrintSheet) {
                        "${selectedPreset.label.replace(' ', '_')}_4x6_Sheet"
                    } else {
                        "${selectedPreset.label.replace(' ', '_')}_ID_Photo"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (ready != null) {
                                    onSaveJpgToGallery(ready, outputTitle)
                                    onDismiss()
                                }
                            },
                            enabled = ready != null && !isRendering,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("id_photo_save_jpg_button")
                        ) {
                            Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save JPG", maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                if (ready != null) {
                                    onPrintPhoto(ready, outputTitle)
                                }
                            },
                            enabled = ready != null && !isRendering,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("id_photo_print_button")
                        ) {
                            Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Print", maxLines = 1)
                        }

                        Button(
                            onClick = {
                                if (ready != null) {
                                    onSaveToLibrary(ready, outputTitle)
                                    onDismiss()
                                }
                            },
                            enabled = ready != null && !isRendering,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("id_photo_save_library_button")
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
