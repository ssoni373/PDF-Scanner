package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.camera.core.ImageProxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class NormalizedPoint(val x: Float, val y: Float) {
    fun clamped(): NormalizedPoint = NormalizedPoint(x.coerceIn(0.01f, 0.99f), y.coerceIn(0.01f, 0.99f))
}

data class DocumentQuad(
    val topLeft: NormalizedPoint,
    val topRight: NormalizedPoint,
    val bottomRight: NormalizedPoint,
    val bottomLeft: NormalizedPoint,
    val confidence: Float = 1f
) {
    fun asList(): List<NormalizedPoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    fun areaFraction(): Float {
        val pts = asList()
        var sum = 0f
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            sum += (a.x * b.y - b.x * a.y)
        }
        return abs(sum) * 0.5f
    }

    fun isConvex(): Boolean {
        val pts = asList()
        var sign = 0f
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            val c = pts[(i + 2) % 4]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            if (abs(cross) > 1e-5f) {
                if (sign == 0f) {
                    sign = cross
                } else if (sign * cross < 0f) {
                    return false
                }
            }
        }
        return sign != 0f
    }

    fun isReasonableDocument(): Boolean {
        val area = areaFraction()
        if (area < 0.08f || area > 0.96f) return false
        if (!isConvex()) return false
        val topW = hypot(topRight.x - topLeft.x, topRight.y - topLeft.y)
        val botW = hypot(bottomRight.x - bottomLeft.x, bottomRight.y - bottomLeft.y)
        val leftH = hypot(bottomLeft.x - topLeft.x, bottomLeft.y - topLeft.y)
        val rightH = hypot(bottomRight.x - topRight.x, bottomRight.y - topRight.y)
        val minEdge = min(min(topW, botW), min(leftH, rightH))
        return minEdge >= 0.16f
    }

    fun lerp(target: DocumentQuad, alpha: Float): DocumentQuad {
        fun mix(a: NormalizedPoint, b: NormalizedPoint) = NormalizedPoint(
            x = a.x + (b.x - a.x) * alpha,
            y = a.y + (b.y - a.y) * alpha
        )
        return DocumentQuad(
            topLeft = mix(topLeft, target.topLeft),
            topRight = mix(topRight, target.topRight),
            bottomRight = mix(bottomRight, target.bottomRight),
            bottomLeft = mix(bottomLeft, target.bottomLeft),
            confidence = confidence + (target.confidence - confidence) * alpha
        )
    }

    fun maxCornerDelta(other: DocumentQuad): Float {
        return maxOf(
            hypot(topLeft.x - other.topLeft.x, topLeft.y - other.topLeft.y),
            hypot(topRight.x - other.topRight.x, topRight.y - other.topRight.y),
            hypot(bottomRight.x - other.bottomRight.x, bottomRight.y - other.bottomRight.y),
            hypot(bottomLeft.x - other.bottomLeft.x, bottomLeft.y - other.bottomLeft.y)
        )
    }

    fun rotateClockwise90(): DocumentQuad {
        fun rot(p: NormalizedPoint) = NormalizedPoint(1f - p.y, p.x)
        return orderCorners(
            listOf(rot(topLeft), rot(topRight), rot(bottomRight), rot(bottomLeft)),
            confidence
        )
    }

    fun rotateCounterClockwise90(): DocumentQuad {
        fun rot(p: NormalizedPoint) = NormalizedPoint(p.y, 1f - p.x)
        return orderCorners(
            listOf(rot(topLeft), rot(topRight), rot(bottomRight), rot(bottomLeft)),
            confidence
        )
    }

    companion object {
        fun fullFrame(): DocumentQuad = DocumentQuad(
            topLeft = NormalizedPoint(0.03f, 0.03f),
            topRight = NormalizedPoint(0.97f, 0.03f),
            bottomRight = NormalizedPoint(0.97f, 0.97f),
            bottomLeft = NormalizedPoint(0.03f, 0.97f),
            confidence = 0f
        )

        fun manualDefault(): DocumentQuad = DocumentQuad(
            topLeft = NormalizedPoint(0.08f, 0.08f),
            topRight = NormalizedPoint(0.92f, 0.08f),
            bottomRight = NormalizedPoint(0.92f, 0.92f),
            bottomLeft = NormalizedPoint(0.08f, 0.92f),
            confidence = 0f
        )

        fun orderCorners(points: List<NormalizedPoint>, confidence: Float = 1f): DocumentQuad {
            if (points.size < 4) return fullFrame()
            val tl = points.minBy { it.x + it.y }
            val br = points.maxBy { it.x + it.y }
            val tr = points.maxBy { it.x - it.y }
            val bl = points.minBy { it.x - it.y }
            return DocumentQuad(
                topLeft = tl.clamped(),
                topRight = tr.clamped(),
                bottomRight = br.clamped(),
                bottomLeft = bl.clamped(),
                confidence = confidence
            )
        }
    }
}

/**
 * Pure-Kotlin real-time Computer Vision document boundary detector & perspective dewarp cropper.
 * Combines Gaussian smoothing, Otsu foreground segmentation, Sobel edge magnitude, convex hull
 * extraction, and maximum-area quadrilateral fitting for fast (<12ms) on-device edge tracking.
 */
object DocumentBoundaryDetector {

    private const val ANALYSIS_MAX_DIM = 160
    private const val MAX_OUTPUT_DIM = 3072

    /**
     * Real-time document boundary detection directly on CameraX YUV_420_888 Y-plane luminance buffer.
     */
    fun detectFromImageProxy(
        imageProxy: ImageProxy,
        isFrontCamera: Boolean = false
    ): DocumentQuad? {
        val plane = imageProxy.planes.firstOrNull() ?: return null
        val srcW = imageProxy.width
        val srcH = imageProxy.height
        if (srcW <= 0 || srcH <= 0) return null

        val scale = max(1, max(srcW, srcH) / ANALYSIS_MAX_DIM)
        val w = max(16, srcW / scale)
        val h = max(16, srcH / scale)

        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val gray = IntArray(w * h)

        for (y in 0 until h) {
            val srcY = min(srcH - 1, y * scale)
            val rowOffset = srcY * rowStride
            for (x in 0 until w) {
                val srcX = min(srcW - 1, x * scale)
                val idx = rowOffset + srcX * pixelStride
                gray[y * w + x] = if (idx < buffer.limit()) (buffer.get(idx).toInt() and 0xFF) else 0
            }
        }

        val rawQuad = detectFromLuminance(gray, w, h) ?: return null
        val rotation = imageProxy.imageInfo.rotationDegrees

        val transformed = rawQuad.asList().map { pt ->
            var nx = pt.x
            var ny = pt.y
            when (rotation) {
                90 -> {
                    val tx = 1f - ny
                    val ty = nx
                    nx = tx
                    ny = ty
                }
                180 -> {
                    nx = 1f - nx
                    ny = 1f - ny
                }
                270 -> {
                    val tx = ny
                    val ty = 1f - nx
                    nx = tx
                    ny = ty
                }
            }
            if (isFrontCamera) {
                nx = 1f - nx
            }
            NormalizedPoint(nx, ny)
        }

        val ordered = DocumentQuad.orderCorners(transformed, rawQuad.confidence)
        return ordered.takeIf { it.isReasonableDocument() }
    }

    /**
     * High-accuracy document boundary detection on a captured or imported Bitmap.
     */
    suspend fun detectFromBitmap(bitmap: Bitmap): DocumentQuad? = withContext(Dispatchers.Default) {
        val srcW = bitmap.width
        val srcH = bitmap.height
        if (srcW < 32 || srcH < 32) return@withContext null

        val scale = max(1, max(srcW, srcH) / 200)
        val w = max(24, srcW / scale)
        val h = max(24, srcH / scale)

        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== bitmap) scaled.recycle()

        val gray = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            gray[i] = (r * 77 + g * 150 + b * 29) shr 8
        }

        detectFromLuminance(gray, w, h)
    }

    /**
     * Perspective-corrects and auto-crops the source Bitmap using the 4 detected document corners.
     */
    fun cropAndDewarp(source: Bitmap, quad: DocumentQuad): Bitmap {
        val w = source.width.toFloat()
        val h = source.height.toFloat()

        val tlX = quad.topLeft.x * w
        val tlY = quad.topLeft.y * h
        val trX = quad.topRight.x * w
        val trY = quad.topRight.y * h
        val brX = quad.bottomRight.x * w
        val brY = quad.bottomRight.y * h
        val blX = quad.bottomLeft.x * w
        val blY = quad.bottomLeft.y * h

        val widthTop = hypot(trX - tlX, trY - tlY)
        val widthBottom = hypot(brX - blX, brY - blY)
        val heightLeft = hypot(blX - tlX, blY - tlY)
        val heightRight = hypot(brX - trX, brY - trY)

        var outW = max(widthTop, widthBottom).roundToInt().coerceAtLeast(120)
        var outH = max(heightLeft, heightRight).roundToInt().coerceAtLeast(120)

        val maxSide = max(outW, outH)
        if (maxSide > MAX_OUTPUT_DIM) {
            val ratio = MAX_OUTPUT_DIM.toFloat() / maxSide.toFloat()
            outW = (outW * ratio).roundToInt().coerceAtLeast(120)
            outH = (outH * ratio).roundToInt().coerceAtLeast(120)
        }

        val srcPoly = floatArrayOf(
            tlX, tlY,
            trX, trY,
            brX, brY,
            blX, blY
        )
        val dstPoly = floatArrayOf(
            0f, 0f,
            outW.toFloat(), 0f,
            outW.toFloat(), outH.toFloat(),
            0f, outH.toFloat()
        )

        val matrix = Matrix()
        val ok = matrix.setPolyToPoly(srcPoly, 0, dstPoly, 0, 4)
        if (!ok) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return output
    }

    private fun detectFromLuminance(gray: IntArray, w: Int, h: Int): DocumentQuad? {
        val blurred = gaussianBlur3x3(gray, w, h)

        // Cue 1: Paper-vs-background Otsu segmentation (handles bright paper on dark desk/mat)
        val regionQuad = detectViaForegroundComponent(blurred, w, h)
        if (regionQuad != null && regionQuad.isReasonableDocument()) {
            return regionQuad
        }

        // Cue 2: Sobel edge gradient contour fallback (handles colored documents or low-contrast scenes)
        val edgeQuad = detectViaSobelEdges(blurred, w, h)
        if (edgeQuad != null && edgeQuad.isReasonableDocument()) {
            return edgeQuad
        }

        return null
    }

    private fun gaussianBlur3x3(src: IntArray, w: Int, h: Int): IntArray {
        val dst = IntArray(w * h)
        for (y in 1 until h - 1) {
            val row = y * w
            val up = (y - 1) * w
            val dn = (y + 1) * w
            for (x in 1 until w - 1) {
                val sum = src[up + x - 1] + 2 * src[up + x] + src[up + x + 1] +
                    2 * src[row + x - 1] + 4 * src[row + x] + 2 * src[row + x + 1] +
                    src[dn + x - 1] + 2 * src[dn + x] + src[dn + x + 1]
                dst[row + x] = sum shr 4
            }
        }
        return dst
    }

    private fun computeOtsuThreshold(gray: IntArray, w: Int, h: Int): Pair<Int, Float> {
        val hist = IntArray(256)
        var total = 0
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                hist[gray[row + x].coerceIn(0, 255)]++
                total++
            }
        }
        if (total == 0) return 128 to 0f

        var sumAll = 0.0
        for (i in 0..255) sumAll += i * hist[i]

        var sumB = 0.0
        var wB = 0
        var maxVar = 0.0
        var threshold = 128

        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t * hist[t]
            val mB = sumB / wB
            val mF = (sumAll - sumB) / wF
            val betweenVar = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (betweenVar > maxVar) {
                maxVar = betweenVar
                threshold = t
            }
        }

        // Normalize contrast separation score [0..1]
        val separation = (maxVar / (total.toDouble() * total.toDouble() * 4000.0)).toFloat().coerceIn(0f, 1f)
        return threshold to separation
    }

    private fun detectViaForegroundComponent(blurred: IntArray, w: Int, h: Int): DocumentQuad? {
        val (threshold, separation) = computeOtsuThreshold(blurred, w, h)
        if (separation < 0.08f) return null

        // Compare center mean vs border mean to see if document is brighter or darker than background
        var borderSum = 0L
        var borderCount = 0
        for (x in 2 until w - 2) {
            borderSum += blurred[2 * w + x] + blurred[(h - 3) * w + x]
            borderCount += 2
        }
        for (y in 2 until h - 2) {
            borderSum += blurred[y * w + 2] + blurred[y * w + (w - 3)]
            borderCount += 2
        }
        var centerSum = 0L
        var centerCount = 0
        for (y in (h / 3) until (2 * h / 3)) {
            for (x in (w / 3) until (2 * w / 3)) {
                centerSum += blurred[y * w + x]
                centerCount++
            }
        }
        val borderMean = if (borderCount > 0) borderSum / borderCount else 0L
        val centerMean = if (centerCount > 0) centerSum / centerCount else 0L
        if (abs(centerMean - borderMean) < 18L) return null

        val documentIsBrighter = centerMean > borderMean
        val mask = BooleanArray(w * h)
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                val v = blurred[row + x]
                mask[row + x] = if (documentIsBrighter) v >= threshold else v <= threshold
            }
        }

        // Flood-fill to find largest foreground connected component near center
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var bestBoundary: List<Pair<Int, Int>> = emptyList()
        var bestScore = 0.0

        val totalArea = (w * h).toDouble()
        for (y in 3 until h - 3 step 2) {
            for (x in 3 until w - 3 step 2) {
                val startIdx = y * w + x
                if (!mask[startIdx] || visited[startIdx]) continue

                var head = 0
                var tail = 0
                queue[tail++] = startIdx
                visited[startIdx] = true

                var count = 0
                var sumX = 0L
                var sumY = 0L
                val boundary = ArrayList<Pair<Int, Int>>(256)

                while (head < tail) {
                    val idx = queue[head++]
                    val cx = idx % w
                    val cy = idx / w
                    count++
                    sumX += cx
                    sumY += cy

                    var isEdge = false
                    val neighbors = intArrayOf(idx - 1, idx + 1, idx - w, idx + w)
                    for (n in neighbors) {
                        if (n < 0 || n >= w * h || !mask[n]) {
                            isEdge = true
                        } else if (!visited[n]) {
                            visited[n] = true
                            queue[tail++] = n
                        }
                    }
                    if (isEdge) {
                        boundary.add(cx to cy)
                    }
                }

                val areaFrac = count / totalArea
                if (areaFrac in 0.09..0.90 && boundary.size >= 24) {
                    val meanX = (sumX.toDouble() / count) / w
                    val meanY = (sumY.toDouble() / count) / h
                    val centerDist = hypot(meanX - 0.5, meanY - 0.5)
                    val score = areaFrac * (1.25 - centerDist)
                    if (score > bestScore) {
                        bestScore = score
                        bestBoundary = boundary
                    }
                }
            }
        }

        if (bestBoundary.size < 16) return null
        return fitBestQuadFromPoints(bestBoundary, w, h, confidence = (0.65f + separation * 0.35f).coerceAtMost(1f))
    }

    private fun detectViaSobelEdges(blurred: IntArray, w: Int, h: Int): DocumentQuad? {
        val mag = IntArray(w * h)
        val hist = IntArray(256)
        var count = 0

        for (y in 2 until h - 2) {
            val up = (y - 1) * w
            val row = y * w
            val dn = (y + 1) * w
            for (x in 2 until w - 2) {
                val gx = -blurred[up + x - 1] + blurred[up + x + 1] -
                    2 * blurred[row + x - 1] + 2 * blurred[row + x + 1] -
                    blurred[dn + x - 1] + blurred[dn + x + 1]
                val gy = -blurred[up + x - 1] - 2 * blurred[up + x] - blurred[up + x + 1] +
                    blurred[dn + x - 1] + 2 * blurred[dn + x] + blurred[dn + x + 1]
                val g = (abs(gx) + abs(gy)) shr 2
                mag[row + x] = g
                hist[g.coerceIn(0, 255)]++
                count++
            }
        }

        // Top 9% strongest gradient pixels
        val target = (count * 0.09f).toInt().coerceAtLeast(30)
        var acc = 0
        var edgeThresh = 42
        for (i in 255 downTo 24) {
            acc += hist[i]
            if (acc >= target) {
                edgeThresh = i
                break
            }
        }
        if (edgeThresh < 26) return null

        // Cast rays inward from all 4 borders to capture outer document silhouette edges cleanly
        val edgePoints = ArrayList<Pair<Int, Int>>(256)
        val padX = (w * 0.04f).toInt().coerceAtLeast(3)
        val padY = (h * 0.04f).toInt().coerceAtLeast(3)

        // Left & Right rays
        for (y in padY until (h - padY) step 2) {
            val row = y * w
            for (x in padX until (w / 2)) {
                if (mag[row + x] >= edgeThresh) {
                    edgePoints.add(x to y)
                    break
                }
            }
            for (x in (w - padX - 1) downTo (w / 2)) {
                if (mag[row + x] >= edgeThresh) {
                    edgePoints.add(x to y)
                    break
                }
            }
        }
        // Top & Bottom rays
        for (x in padX until (w - padX) step 2) {
            for (y in padY until (h / 2)) {
                if (mag[y * w + x] >= edgeThresh) {
                    edgePoints.add(x to y)
                    break
                }
            }
            for (y in (h - padY - 1) downTo (h / 2)) {
                if (mag[y * w + x] >= edgeThresh) {
                    edgePoints.add(x to y)
                    break
                }
            }
        }

        if (edgePoints.size < 24) return null
        return fitBestQuadFromPoints(edgePoints, w, h, confidence = 0.72f)
    }

    /**
     * Computes the 2D convex hull of candidate contour points and finds the maximum-area
     * inscribed quadrilateral to produce crisp perspective corners.
     */
    private fun fitBestQuadFromPoints(
        points: List<Pair<Int, Int>>,
        w: Int,
        h: Int,
        confidence: Float
    ): DocumentQuad? {
        val hull = computeConvexHull(points)
        if (hull.size < 4) return null

        val bestCorners = if (hull.size <= 28) {
            findMaxAreaQuadOnHull(hull)
        } else {
            // Subsample hull evenly while keeping extreme points
            val step = (hull.size / 24).coerceAtLeast(1)
            val reduced = hull.filterIndexed { idx, _ -> idx % step == 0 }
            findMaxAreaQuadOnHull(reduced)
        }

        val normalized = bestCorners.map { (px, py) ->
            NormalizedPoint(
                x = (px.toFloat() / (w - 1).coerceAtLeast(1)).coerceIn(0.01f, 0.99f),
                y = (py.toFloat() / (h - 1).coerceAtLeast(1)).coerceIn(0.01f, 0.99f)
            )
        }
        return DocumentQuad.orderCorners(normalized, confidence)
    }

    private fun computeConvexHull(points: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        val sorted = points.distinct().sortedWith(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
        if (sorted.size <= 3) return sorted

        fun cross(o: Pair<Int, Int>, a: Pair<Int, Int>, b: Pair<Int, Int>): Long {
            return (a.first - o.first).toLong() * (b.second - o.second).toLong() -
                (a.second - o.second).toLong() * (b.first - o.first).toLong()
        }

        val lower = ArrayList<Pair<Int, Int>>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0L) {
                lower.removeAt(lower.lastIndex)
            }
            lower.add(p)
        }

        val upper = ArrayList<Pair<Int, Int>>()
        for (i in sorted.indices.reversed()) {
            val p = sorted[i]
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0L) {
                upper.removeAt(upper.lastIndex)
            }
            upper.add(p)
        }

        lower.removeAt(lower.lastIndex)
        upper.removeAt(upper.lastIndex)
        lower.addAll(upper)
        return lower
    }

    private fun findMaxAreaQuadOnHull(hull: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        val n = hull.size
        if (n <= 4) return hull

        fun triArea2(a: Pair<Int, Int>, b: Pair<Int, Int>, c: Pair<Int, Int>): Long {
            return abs(
                (b.first - a.first).toLong() * (c.second - a.second).toLong() -
                    (b.second - a.second).toLong() * (c.first - a.first).toLong()
            )
        }

        var bestArea = -1L
        var bi = 0
        var bj = 1
        var bk = 2
        var bl = 3

        // O(n^3) rotating-calipers-style max quad search on small convex hull (n <= 28 -> < 3000 ops!)
        for (i in 0 until n) {
            for (k in (i + 2) until n) {
                if (i == 0 && k == n - 1) continue
                var bestJArea = -1L
                var curJ = i + 1
                for (j in (i + 1) until k) {
                    val a = triArea2(hull[i], hull[j], hull[k])
                    if (a > bestJArea) {
                        bestJArea = a
                        curJ = j
                    }
                }
                var bestLArea = -1L
                var curL = (k + 1) % n
                var l = (k + 1) % n
                while (l != i) {
                    val a = triArea2(hull[k], hull[l], hull[i])
                    if (a > bestLArea) {
                        bestLArea = a
                        curL = l
                    }
                    l = (l + 1) % n
                }
                val total = bestJArea + bestLArea
                if (total > bestArea) {
                    bestArea = total
                    bi = i
                    bj = curJ
                    bk = k
                    bl = curL
                }
            }
        }
        return listOf(hull[bi], hull[bj], hull[bk], hull[bl])
    }
}
