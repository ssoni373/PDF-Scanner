package com.example.data.remote

import com.example.data.model.CropMode
import com.example.data.model.QrContentType
import com.example.data.model.ScanFilter
import com.example.data.model.ScanItem
import com.example.data.model.ScanKind
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in")

    private fun userDocRef(userId: String) = db.collection("users").document(userId)

    private fun scanDocRef(userId: String, localScanId: Long) =
        userDocRef(userId).collection("scans").document("scan_$localScanId")

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val activeUid = requireUserId()
            require(activeUid == uid) { "Authenticated user mismatch" }

            val displayName = (user.displayName?.trim()?.takeIf { it.isNotEmpty() }
                ?: user.email?.substringBefore("@")?.takeIf { it.isNotEmpty() }
                ?: "PDF Scaner User").take(100)
            val email = user.email?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
            val photoUrl = user.photoUrl?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.take(500)

            val docRef = userDocRef(uid)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "displayName" to displayName,
                    "email" to email,
                    "photoUrl" to photoUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            } else {
                val data = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "photoUrl" to photoUrl,
                    "defaultCropMode" to CropMode.AUTO.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(data).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> {
        return userDocRef(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) {
                    null
                } else {
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }
    }

    suspend fun updateDefaultCropMode(userId: String, mode: CropMode): Result<Unit> {
        val path = "users/$userId"
        return try {
            val activeUid = requireUserId()
            require(activeUid == userId) { "Authenticated user mismatch" }
            val docRef = userDocRef(userId)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                docRef.update(
                    mapOf(
                        "defaultCropMode" to mode.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val user = auth.currentUser
                val displayName = (user?.displayName?.trim()?.takeIf { it.isNotEmpty() }
                    ?: user?.email?.substringBefore("@")?.takeIf { it.isNotEmpty() }
                    ?: "PDF Scaner User").take(100)
                val data = mapOf<String, Any?>(
                    "userId" to userId,
                    "displayName" to displayName,
                    "email" to user?.email?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                    "photoUrl" to user?.photoUrl?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                    "defaultCropMode" to mode.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(data).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeCloudScans(userId: String): Flow<List<CloudScanRecord>> {
        return userDocRef(userId)
            .collection("scans")
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        CloudScanRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }
    }

    suspend fun upsertCloudScan(
        userId: String,
        localScanId: Long,
        title: String,
        kind: ScanKind,
        pageCount: Int,
        extractedText: String,
        qrRawValue: String,
        qrFormat: String,
        qrType: QrContentType,
        appliedFilter: ScanFilter,
        cropMode: CropMode,
        pinned: Boolean
    ): Result<Unit> {
        val safeLocalId = localScanId.coerceAtLeast(0L)
        val path = "users/$userId/scans/scan_$safeLocalId"
        return try {
            val activeUid = requireUserId()
            require(activeUid == userId) { "Authenticated user mismatch" }

            val safeTitle = title.trim().ifEmpty { "Scanned Document" }.take(120)
            val safePages = pageCount.coerceIn(0, 200)
            val safeOcr = extractedText.takeIf { it.isNotEmpty() }?.take(15000)
            val safeQrRaw = qrRawValue.takeIf { it.isNotEmpty() }?.take(4000)
            val safeQrFormat = qrFormat.takeIf { it.isNotEmpty() }?.take(60)

            val safeQrType = if (qrType == QrContentType.UPI) QrContentType.URL.name else qrType.name
            val docRef = scanDocRef(userId, safeLocalId)
            val exists = docRef.get().await().exists()

            if (exists) {
                val updates = mapOf<String, Any?>(
                    "localScanId" to safeLocalId,
                    "title" to safeTitle,
                    "kind" to kind.name,
                    "pageCount" to safePages,
                    "extractedText" to safeOcr,
                    "qrRawValue" to safeQrRaw,
                    "qrFormat" to safeQrFormat,
                    "qrType" to safeQrType,
                    "appliedFilter" to appliedFilter.name,
                    "cropMode" to cropMode.name,
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            } else {
                val data = mapOf<String, Any?>(
                    "userId" to userId,
                    "localScanId" to safeLocalId,
                    "title" to safeTitle,
                    "kind" to kind.name,
                    "pageCount" to safePages,
                    "extractedText" to safeOcr,
                    "qrRawValue" to safeQrRaw,
                    "qrFormat" to safeQrFormat,
                    "qrType" to safeQrType,
                    "appliedFilter" to appliedFilter.name,
                    "cropMode" to cropMode.name,
                    "pinned" to pinned,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(data).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertCloudScanFromItem(
        userId: String,
        item: ScanItem,
        cropMode: CropMode
    ): Result<Unit> = upsertCloudScan(
        userId = userId,
        localScanId = item.id,
        title = item.title,
        kind = item.kind,
        pageCount = item.pageCount,
        extractedText = item.extractedText,
        qrRawValue = item.qrRawValue,
        qrFormat = item.qrFormat,
        qrType = item.qrType,
        appliedFilter = item.appliedFilter,
        cropMode = cropMode,
        pinned = item.isPinned
    )

    suspend fun deleteCloudScan(userId: String, localScanId: Long): Result<Unit> {
        val safeLocalId = localScanId.coerceAtLeast(0L)
        val path = "users/$userId/scans/scan_$safeLocalId"
        return try {
            val activeUid = requireUserId()
            require(activeUid == userId) { "Authenticated user mismatch" }
            scanDocRef(userId, safeLocalId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearUserCloudScans(userId: String): Result<Unit> {
        val path = "users/$userId/scans"
        return try {
            val activeUid = requireUserId()
            require(activeUid == userId) { "Authenticated user mismatch" }
            val snapshot = userDocRef(userId).collection("scans").get().await()
            if (!snapshot.isEmpty) {
                val batch = db.batch()
                snapshot.documents.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
