package com.example.data.repository

import android.content.Context
import com.example.data.local.ScanDao
import com.example.data.model.InvoiceMetadata
import com.example.data.model.PagePathList
import com.example.data.model.QrContentType
import com.example.data.model.ScanDocumentEntity
import com.example.data.model.ScanFilter
import com.example.data.model.ScanItem
import com.example.data.model.ScanKind
import com.example.data.model.TagList
import com.example.util.SecurityVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class ScanRepository(
    private val scanDao: ScanDao,
    private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }

    val allScans: Flow<List<ScanItem>> = scanDao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }

    fun observeScan(id: Long): Flow<ScanItem?> = scanDao.observeById(id).map { it?.toDomain() }

    suspend fun getScan(id: Long): ScanItem? = scanDao.getById(id)?.toDomain()

    suspend fun saveNewScan(
        title: String,
        kind: ScanKind,
        pagePaths: List<String> = emptyList(),
        extractedText: String = "",
        qrRawValue: String = "",
        qrFormat: String = "",
        qrType: QrContentType = QrContentType.TEXT,
        appliedFilter: ScanFilter = ScanFilter.MAGIC_SCAN,
        folderName: String = "General",
        invoice: InvoiceMetadata = InvoiceMetadata(),
        isLocked: Boolean = false,
        tags: List<String> = emptyList()
    ): Long {
        val now = System.currentTimeMillis()
        val storedText = if (isLocked && extractedText.isNotBlank()) {
            SecurityVault.encryptLocalText(extractedText)
        } else {
            extractedText
        }
        val invoiceSerialized = if (invoice.hasAnyField()) json.encodeToString(invoice) else ""
        val storedInvoice = if (isLocked && invoiceSerialized.isNotBlank()) {
            SecurityVault.encryptLocalText(invoiceSerialized)
        } else {
            invoiceSerialized
        }
        val cleanTags = tags.map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct()

        val entity = ScanDocumentEntity(
            title = title.trim().ifEmpty { defaultTitleFor(kind) },
            kind = kind.name,
            pagePathsJson = json.encodeToString(PagePathList(pagePaths)),
            extractedText = storedText,
            qrRawValue = qrRawValue,
            qrFormat = qrFormat,
            qrType = qrType.name,
            appliedFilter = appliedFilter.name,
            createdAt = now,
            updatedAt = now,
            isPinned = false,
            folderName = folderName.trim().ifEmpty { "General" },
            invoiceJson = storedInvoice,
            isLocked = isLocked,
            tagsJson = json.encodeToString(TagList(cleanTags))
        )
        return scanDao.insert(entity)
    }

    suspend fun updateScan(item: ScanItem) {
        val storedText = if (item.isLocked && item.extractedText.isNotBlank()) {
            SecurityVault.encryptLocalText(item.extractedText)
        } else {
            item.extractedText
        }
        val invoiceSerialized = if (item.invoice.hasAnyField()) json.encodeToString(item.invoice) else ""
        val storedInvoice = if (item.isLocked && invoiceSerialized.isNotBlank()) {
            SecurityVault.encryptLocalText(invoiceSerialized)
        } else {
            invoiceSerialized
        }

        val cleanTags = item.tags.map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct()
        val entity = ScanDocumentEntity(
            id = item.id,
            title = item.title.trim().ifEmpty { defaultTitleFor(item.kind) },
            kind = item.kind.name,
            pagePathsJson = json.encodeToString(PagePathList(item.pagePaths)),
            extractedText = storedText,
            qrRawValue = item.qrRawValue,
            qrFormat = item.qrFormat,
            qrType = item.qrType.name,
            appliedFilter = item.appliedFilter.name,
            createdAt = item.createdAt,
            updatedAt = System.currentTimeMillis(),
            isPinned = item.isPinned,
            folderName = item.folderName.trim().ifEmpty { "General" },
            invoiceJson = storedInvoice,
            isLocked = item.isLocked,
            tagsJson = json.encodeToString(TagList(cleanTags))
        )
        scanDao.update(entity)
    }

    suspend fun togglePin(item: ScanItem) {
        updateScan(item.copy(isPinned = !item.isPinned))
    }

    suspend fun deleteScan(item: ScanItem) {
        withContext(Dispatchers.IO) {
            item.pagePaths.forEach { path ->
                runCatching { File(path).delete() }
            }
            scanDao.deleteById(item.id)
        }
    }

    suspend fun clearAllScans() {
        withContext(Dispatchers.IO) {
            val scansDir = File(context.filesDir, "scans")
            if (scansDir.exists()) {
                scansDir.listFiles()?.forEach { it.delete() }
            }
            scanDao.deleteAll()
        }
    }

    suspend fun getLocalStorageBytes(): Long = withContext(Dispatchers.IO) {
        val scansDir = File(context.filesDir, "scans")
        if (!scansDir.exists()) return@withContext 0L
        scansDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun defaultTitleFor(kind: ScanKind): String = when (kind) {
        ScanKind.DOCUMENT -> "Scanned Document"
        ScanKind.QR_CODE -> "QR Scan"
        ScanKind.OCR_TEXT -> "Extracted Text"
        ScanKind.RECEIPT -> "Invoice Scan"
    }

    private fun ScanDocumentEntity.toDomain(): ScanItem {
        val paths = runCatching {
            json.decodeFromString<PagePathList>(pagePathsJson).paths
        }.getOrDefault(emptyList())
        val decryptedText = SecurityVault.decryptLocalText(extractedText)
        val decryptedInvoiceJson = SecurityVault.decryptLocalText(invoiceJson)
        val parsedInvoice = if (decryptedInvoiceJson.isNotBlank()) {
            runCatching { json.decodeFromString<InvoiceMetadata>(decryptedInvoiceJson) }
                .getOrDefault(InvoiceMetadata())
        } else {
            InvoiceMetadata()
        }

        val parsedTags = runCatching {
            json.decodeFromString<TagList>(tagsJson).tags
        }.getOrDefault(emptyList())

        return ScanItem(
            id = id,
            title = title,
            kind = runCatching { ScanKind.valueOf(kind) }.getOrDefault(ScanKind.DOCUMENT),
            pagePaths = paths,
            extractedText = decryptedText,
            qrRawValue = qrRawValue,
            qrFormat = qrFormat,
            qrType = runCatching { QrContentType.valueOf(qrType) }.getOrDefault(QrContentType.TEXT),
            appliedFilter = runCatching { ScanFilter.valueOf(appliedFilter) }.getOrDefault(ScanFilter.MAGIC_SCAN),
            createdAt = createdAt,
            updatedAt = updatedAt,
            isPinned = isPinned,
            folderName = folderName.ifBlank { "General" },
            invoice = parsedInvoice,
            isLocked = isLocked,
            tags = parsedTags
        )
    }
}
