package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.model.CropMode
import com.example.data.model.QrContentType
import com.example.data.model.ScanFilter
import com.example.data.model.ScanKind
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val defaultCropMode: String = CropMode.AUTO.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedCropMode(): CropMode =
        runCatching { CropMode.valueOf(defaultCropMode) }.getOrDefault(CropMode.AUTO)
}

@Keep
@IgnoreExtraProperties
data class CloudScanRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val localScanId: Long = 0L,
    val title: String = "",
    val kind: String = ScanKind.DOCUMENT.name,
    val pageCount: Int = 0,
    val extractedText: String? = null,
    val qrRawValue: String? = null,
    val qrFormat: String? = null,
    val qrType: String = QrContentType.TEXT.name,
    val appliedFilter: String = ScanFilter.MAGIC_SCAN.name,
    val cropMode: String = CropMode.AUTO.name,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
