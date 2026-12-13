package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

suspend fun attemptAutoSignIn(
    context: Context,
    onSignedIn: suspend (FirebaseUser) -> Unit
) {
    val activity = context.findActivity() ?: return
    val webClientId = context.getString(R.string.default_web_client_id)
    val credentialManager = CredentialManager.create(context)

    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(webClientId)
        .setAutoSelectEnabled(true)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    try {
        val result = credentialManager.getCredential(activity, request)
        val cred = result.credential
        if (cred is CustomCredential &&
            cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
            val authResult = Firebase.auth
                .signInWithCredential(GoogleAuthProvider.getCredential(googleCred.idToken, null))
                .await()
            authResult.user?.let { onSignedIn(it) }
        }
    } catch (_: NoCredentialException) {
        // No previously authorized Google account; stay on AuthScreen for explicit tap.
    } catch (_: GetCredentialCancellationException) {
        // User dismissed silent sign-in prompt.
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Silent auto sign-in skipped; user remains on AuthScreen.
    }
}

suspend fun onGoogleSignInClicked(
    context: Context,
    onSignedIn: suspend (FirebaseUser) -> Unit,
    onError: (String) -> Unit
) {
    val activity = context.findActivity()
    if (activity == null) {
        onError("Unable to start Google Sign-In from this screen.")
        return
    }
    val webClientId = context.getString(R.string.default_web_client_id)
    val credentialManager = CredentialManager.create(context)

    val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInWithGoogleOption)
        .build()

    try {
        val result = credentialManager.getCredential(activity, request)
        val cred = result.credential
        if (cred is CustomCredential &&
            cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
            val authResult = Firebase.auth
                .signInWithCredential(GoogleAuthProvider.getCredential(googleCred.idToken, null))
                .await()
            val user = authResult.user
            if (user != null) {
                onSignedIn(user)
            } else {
                onError("Sign-in did not return an account. Please try again.")
            }
        } else {
            onError("Unexpected credential received. Please choose a Google account.")
        }
    } catch (_: GetCredentialCancellationException) {
        // User dismissed Google Sign-In prompt.
    } catch (_: NoCredentialException) {
        onError("No Google account found on this device. Add one in Android Settings and try again.")
    } catch (e: GetCredentialException) {
        onError(e.errorMessage?.toString() ?: "Google Sign-In failed. Please try again.")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onError(e.localizedMessage ?: "Sign-in failed. Please try again.")
    }
}

suspend fun signOutUser(context: Context) {
    withContext(NonCancellable) {
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
        Firebase.auth.signOut()
    }
}
