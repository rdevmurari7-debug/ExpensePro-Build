package com.rahuldevmurari.expensepro.auth

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.rahuldevmurari.expensepro.util.StartupSafety
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object AuthManager {

    private const val TAG = "AuthManager"

    fun getAuthOrNull(context: Context? = null): FirebaseAuth? {
        return try {
            if (context != null) {
                StartupSafety.ensureFirebaseInitialized(context)
            }
            FirebaseAuth.getInstance()
        } catch (t: Throwable) {
            StartupSafety.recordException(TAG, "FirebaseAuth unavailable; returning null safely", t)
            null
        }
    }

    val auth: FirebaseAuth? get() = getAuthOrNull()

    val currentUser: FirebaseUser?
        get() = try {
            getAuthOrNull()?.currentUser
        } catch (t: Throwable) {
            StartupSafety.recordException(TAG, "Unable to read Firebase currentUser", t)
            null
        }

    fun getCurrentUserSafely(context: Context): FirebaseUser? {
        return try {
            getAuthOrNull(context)?.currentUser
        } catch (t: Throwable) {
            StartupSafety.recordException(TAG, "Unable to read Firebase currentUser with context", t)
            null
        }
    }

    @SuppressLint("DiscouragedApi")
    fun getClientId(context: Context): String {
        return try {
            val resId = context.resources.getIdentifier(
                "default_web_client_id",
                "string",
                context.packageName
            )
            if (resId != 0) context.getString(resId).trim() else ""
        } catch (t: Throwable) {
            StartupSafety.recordException(TAG, "Failed to resolve default_web_client_id resource", t)
            ""
        }
    }

    /**
     * Silent Auto-Sign-In on App Startup via Credential Manager.
     */
    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager?,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit,
        scope: CoroutineScope
    ) {
        val firebaseAuth = getAuthOrNull(context)
        if (firebaseAuth == null) {
            StartupSafety.logBreadcrumb(TAG, "Skipping auto-sign-in because FirebaseAuth is unavailable.")
            onUnauthenticated()
            return
        }

        if (firebaseAuth.currentUser != null) {
            StartupSafety.setUserIdentifierSafely(firebaseAuth.currentUser?.uid)
            onAuthSuccess()
            return
        }

        if (credentialManager == null) {
            StartupSafety.logBreadcrumb(TAG, "Skipping auto-sign-in because CredentialManager is unavailable.")
            onUnauthenticated()
            return
        }

        val clientId = getClientId(context)
        if (clientId.isBlank()) {
            Log.w(TAG, "default_web_client_id not found; skipping silent auto-sign-in.")
            onUnauthenticated()
            return
        }

        val request = try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build()

            GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
        } catch (t: Throwable) {
            StartupSafety.recordException(TAG, "Failed to build silent auto-sign-in credential request", t)
            onUnauthenticated()
            return
        }

        scope.launch {
            try {
                val result = credentialManager.getCredential(context, request)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                    firebaseAuth.signInWithCredential(authCredential).await()
                    StartupSafety.setUserIdentifierSafely(firebaseAuth.currentUser?.uid)
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } catch (t: Throwable) {
                Log.d(TAG, "Silent auto-sign-in skipped or no credential found: ${t.message}")
                onUnauthenticated()
            }
        }
    }

    /**
     * Mandatory Google Sign-In Button Handler via Jetpack Credential Manager.
     */
    fun onGoogleSignInClicked(
        activity: Activity,
        credentialManager: CredentialManager?,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope,
        onAuthCancelled: () -> Unit = {}
    ) {
        val firebaseAuth = getAuthOrNull(activity)
        if (firebaseAuth == null) {
            onAuthError("Firebase Authentication is temporarily unavailable. Please restart the app and check your connection.")
            return
        }

        if (credentialManager == null) {
            onAuthError("Google Sign-In services are unavailable on this device.")
            return
        }

        val clientId = getClientId(activity)
        if (clientId.isBlank()) {
            onAuthError("Google Sign-In configuration missing (default_web_client_id). Please verify app/google-services.json.")
            return
        }

        val request = try {
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
        } catch (t: Throwable) {
            StartupSafety.recordException(TAG, "Failed to build Google Sign-In request", t)
            onAuthError(t.localizedMessage ?: "Unable to start Google Sign-In.")
            return
        }

        scope.launch {
            try {
                val result = credentialManager.getCredential(activity, request)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                    firebaseAuth.signInWithCredential(authCredential).await()
                    StartupSafety.setUserIdentifierSafely(firebaseAuth.currentUser?.uid)
                    Log.i(TAG, "Google Sign-In successful for user ${firebaseAuth.currentUser?.email}")
                    onAuthSuccess()
                } else {
                    onAuthError("Unexpected credential format received")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (t: Throwable) {
                StartupSafety.recordException(TAG, "Google Sign-In failed", t)
                onAuthError(t.localizedMessage ?: "Google Sign-In failed. Please check internet connection and try again.")
            }
        }
    }

    /**
     * Sign-Out Flow (Firebase Auth + Credential Manager state teardown in NonCancellable context).
     */
    fun signOut(
        context: Context,
        credentialManager: CredentialManager?,
        onSignOutComplete: () -> Unit,
        scope: CoroutineScope,
        onBeforeSignOut: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    onBeforeSignOut()
                    getAuthOrNull(context)?.signOut()
                    StartupSafety.setUserIdentifierSafely(null)
                    credentialManager?.clearCredentialState(ClearCredentialStateRequest())
                } catch (t: Throwable) {
                    StartupSafety.recordException(TAG, "Failed to clear credential state during sign-out", t)
                } finally {
                    onSignOutComplete()
                }
            }
        }
    }
}
