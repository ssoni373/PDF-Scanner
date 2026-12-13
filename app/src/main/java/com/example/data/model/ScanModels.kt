package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

enum class ScanKind(val label: String) {
    DOCUMENT("Document"),
    QR_CODE("QR / Barcode"),
    OCR_TEXT("OCR Text"),
    RECEIPT("Invoice / Bill")
}

enum class ScannerMode(val label: String) {
    DOCUMENT("Document"),
    ID_KYC("ID / KYC"),
    BOOK_SPLIT("Book"),
    QR_BARCODE("QR & Code"),
    OCR_TEXT("OCR / Note")
}

enum class CropMode(val label: String) {
    AUTO("Auto Crop"),
    MANUAL("Manual Crop")
}

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"),
    MAGIC_SCAN("Magic Color"),
    BW_DOC("B&W Ink"),
    GRAYSCALE("Grayscale"),
    WARM_PAPER("Warm Paper")
}

enum class QrContentType(val label: String) {
    URL("Website"),
    WIFI("Wi-Fi"),
    EMAIL("Email"),
    PHONE("Phone"),
    SMS("SMS"),
    UPI("UPI Pay"),
    TEXT("Text")
}

object DefaultFolders {
    val PRESETS = listOf(
        "General",
        "KYC & IDs",
        "Invoices & Bills",
        "Work",
        "Personal"
    )
}

object DefaultTags {
    val PRESETS = listOf(
        "Urgent",
        "Tax",
        "Work",
        "Personal",
        "Signed",
        "KYC",
        "ID Photo",
        "Receipt"
    )
}

@Serializable
data class InvoiceMetadata(
    val vendorName: String = "",
    val invoiceNumber: String = "",
    val invoiceDate: String = "",
    val gstin: String = "",
    val totalAmount: String = ""
) {
    fun hasAnyField(): Boolean =
        vendorName.isNotBlank() ||
            invoiceNumber.isNotBlank() ||
            invoiceDate.isNotBlank() ||
            gstin.isNotBlank() ||
            totalAmount.isNotBlank()
}

@Entity(tableName = "scan_items")
data class ScanDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val kind: String,
    val pagePathsJson: String = "[]",
    val extractedText: String = "",
    val qrRawValue: String = "",
    val qrFormat: String = "",
    val qrType: String = QrContentType.TEXT.name,
    val appliedFilter: String = ScanFilter.MAGIC_SCAN.name,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false,
    val folderName: String = "General",
    val invoiceJson: String = "",
    val isLocked: Boolean = false,
    val tagsJson: String = "[]"
)

data class ScanItem(
    val id: Long,
    val title: String,
    val kind: ScanKind,
    val pagePaths: List<String>,
    val extractedText: String,
    val qrRawValue: String,
    val qrFormat: String,
    val qrType: QrContentType,
    val appliedFilter: ScanFilter,
    val createdAt: Long,
    val updatedAt: Long,
    val isPinned: Boolean,
    val folderName: String = "General",
    val invoice: InvoiceMetadata = InvoiceMetadata(),
    val isLocked: Boolean = false,
    val tags: List<String> = emptyList()
) {
    val thumbnailPath: String? get() = pagePaths.firstOrNull()
    val pageCount: Int get() = pagePaths.size
}

data class DecodedBarcode(
    val rawValue: String,
    val displayValue: String,
    val formatLabel: String,
    val contentType: QrContentType,
    val wifiSsid: String? = null,
    val wifiPassword: String? = null,
    val upiVpa: String? = null,
    val upiName: String? = null,
    val upiAmount: String? = null
) {
    val isRetailBarcode: Boolean
        get() = formatLabel in setOf("EAN-13", "EAN-8", "UPC-A", "UPC-E", "Code 128", "Code 39")
}

@Serializable
data class PagePathList(val paths: List<String> = emptyList())

@Serializable
data class TagList(val tags: List<String> = emptyList())
