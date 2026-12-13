package com.example.data.remote

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.serialization.Serializable

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE
}

@Serializable
data class FirestoreErrorInfo(
    val error: String,
    val operationType: String,
    val path: String?,
    val userId: String?,
    val email: String?,
    val emailVerified: Boolean?,
    val isAnonymous: Boolean?,
    val providerIds: List<String>
)

fun handleFirestoreError(
    exception: Exception,
    operationType: OperationType,
    path: String?
): FirestoreErrorInfo {
    val user = runCatching { Firebase.auth.currentUser }.getOrNull()
    return FirestoreErrorInfo(
        error = exception.message ?: exception.javaClass.simpleName,
        operationType = operationType.name.lowercase(),
        path = path,
        userId = user?.uid,
        email = user?.email,
        emailVerified = user?.isEmailVerified,
        isAnonymous = user?.isAnonymous,
        providerIds = user?.providerData?.map { it.providerId } ?: emptyList()
    )
}
