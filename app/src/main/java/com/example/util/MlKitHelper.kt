package com.example.util

import android.graphics.Bitmap
import com.example.data.model.DecodedBarcode
import com.example.data.model.QrContentType
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object MlKitHelper {

    fun createBarcodeScanner() = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
    )

    suspend fun recognizeTextFromBitmap(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val result = recognizer.process(image).await()
            result.text.trim()
        } catch (_: Exception) {
            ""
        } finally {
            recognizer.close()
        }
    }

    suspend fun scanBarcodesFromBitmap(bitmap: Bitmap): List<DecodedBarcode> =
        withContext(Dispatchers.Default) {
            val scanner = createBarcodeScanner()
            try {
                val image = InputImage.fromBitmap(bitmap, 0)
                val barcodes = scanner.process(image).await()
                barcodes.mapNotNull { mapBarcode(it) }
            } catch (_: Exception) {
                emptyList()
            } finally {
                scanner.close()
            }
        }

    fun mapBarcode(barcode: Barcode): DecodedBarcode? {
        val raw = barcode.rawValue?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val display = barcode.displayValue?.trim().takeUnless { it.isNullOrEmpty() } ?: raw

        val formatLabel = when (barcode.format) {
            Barcode.FORMAT_QR_CODE -> "QR Code"
            Barcode.FORMAT_EAN_13 -> "EAN-13"
            Barcode.FORMAT_EAN_8 -> "EAN-8"
            Barcode.FORMAT_UPC_A -> "UPC-A"
            Barcode.FORMAT_UPC_E -> "UPC-E"
            Barcode.FORMAT_CODE_128 -> "Code 128"
            Barcode.FORMAT_CODE_39 -> "Code 39"
            Barcode.FORMAT_CODE_93 -> "Code 93"
            Barcode.FORMAT_PDF417 -> "PDF417"
            Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
            Barcode.FORMAT_AZTEC -> "Aztec"
            Barcode.FORMAT_ITF -> "ITF"
            Barcode.FORMAT_CODABAR -> "Codabar"
            else -> "Barcode"
        }

        val isUpi = raw.startsWith("upi://", ignoreCase = true)
        var upiVpa: String? = null
        var upiName: String? = null
        var upiAmount: String? = null
        if (isUpi) {
            runCatching {
                val parsedUri = android.net.Uri.parse(raw)
                upiVpa = parsedUri.getQueryParameter("pa")?.trim()?.takeIf { it.isNotEmpty() }
                upiName = parsedUri.getQueryParameter("pn")?.trim()?.takeIf { it.isNotEmpty() }
                upiAmount = parsedUri.getQueryParameter("am")?.trim()?.takeIf { it.isNotEmpty() }
            }
        }

        val contentType = when {
            isUpi -> QrContentType.UPI
            barcode.valueType == Barcode.TYPE_URL -> QrContentType.URL
            barcode.valueType == Barcode.TYPE_WIFI -> QrContentType.WIFI
            barcode.valueType == Barcode.TYPE_EMAIL -> QrContentType.EMAIL
            barcode.valueType == Barcode.TYPE_PHONE -> QrContentType.PHONE
            barcode.valueType == Barcode.TYPE_SMS -> QrContentType.SMS
            raw.startsWith("http://", ignoreCase = true) ||
                raw.startsWith("https://", ignoreCase = true) -> QrContentType.URL
            raw.startsWith("WIFI:", ignoreCase = true) -> QrContentType.WIFI
            raw.startsWith("mailto:", ignoreCase = true) -> QrContentType.EMAIL
            raw.startsWith("tel:", ignoreCase = true) -> QrContentType.PHONE
            else -> QrContentType.TEXT
        }

        return DecodedBarcode(
            rawValue = raw,
            displayValue = display,
            formatLabel = formatLabel,
            contentType = contentType,
            wifiSsid = barcode.wifi?.ssid,
            wifiPassword = barcode.wifi?.password,
            upiVpa = upiVpa,
            upiName = upiName,
            upiAmount = upiAmount
        )
    }
}
