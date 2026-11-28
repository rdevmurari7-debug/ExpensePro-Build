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
import androidx.credentials.exceptions.GetCredentialException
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

    @Volatile
    var lastAuthInitError: String? = null
        private set

    fun getAuthOrNull(context: Context? = null): FirebaseAuth? {
        return try {
            if (context != null) {
                StartupSafety.ensureFirebaseInitialized(context)
            }
            val instance = FirebaseAuth.getInstance()
            lastAuthInitError = null
            instance
        } catch (t: Throwable) {
            val detail = StartupSafety.formatThrowableDetails(t)
            lastAuthInitError = detail
            StartupSafety.recordException(TAG, "FirebaseAuth.getInstance() failed", t)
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
            StartupSafety.logBreadcrumb(
                TAG,
                "Skipping auto-sign-in: ${lastAuthInitError ?: StartupSafety.lastInitError ?: "FirebaseAuth unavailable"}"
            )
            onUnauthenticated()
            return
        }

        if (firebaseAuth.currentUser != null) {
            StartupSafety.setUserIdentifierSafely(firebaseAuth.currentUser?.uid)
            onAuthSuccess()
            return
        }

        if (credentialManager == null) {
            StartupSafety.logBreadcrumb(TAG, "Skipping auto-sign-in because CredentialManager is null.")
            onUnauthenticated()
            return
        }

        val clientId = getClientId(context)
        if (clientId.isBlank()) {
            Log.w(TAG, "default_web_client_id not found for package ${context.packageName}; skipping silent auto-sign-in.")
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
                Log.w(TAG, "Silent auto-sign-in skipped/failed: ${StartupSafety.formatThrowableDetails(t)}", t)
                onUnauthenticated()
            }
        }
    }

    /**
     * Mandatory Google Sign-In Button Handler via Jetpack Credential Manager.
     * Always surfaces and logs the exact underlying exception type, error/status code, and message.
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
            val detail = lastAuthInitError
                ?: StartupSafety.lastInitError
                ?: "FirebaseAuth.getInstance() returned null"
            Log.e(TAG, "Google Sign-In aborted: $detail")
            onAuthError("Firebase Auth init error:\n$detail")
            return
        }

        if (credentialManager == null) {
            val detail = "CredentialManager.create() returned null on this device."
            Log.e(TAG, "Google Sign-In aborted: $detail")
            onAuthError(detail)
            return
        }

        val clientId = getClientId(activity)
        if (clientId.isBlank()) {
            val detail = "Missing string resource 'default_web_client_id' for package '${activity.packageName}'. Verify app/google-services.json."
            Log.e(TAG, "Google Sign-In aborted: $detail")
            onAuthError(detail)
            return
        }

        val request = try {
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
        } catch (t: Throwable) {
            val detail = StartupSafety.formatThrowableDetails(t)
            StartupSafety.recordException(TAG, "Failed to build Google Sign-In request", t)
            onAuthError("Credential request build error:\n$detail")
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
                    val detail = "Unexpected credential type: ${credential.javaClass.simpleName} (${credential.type})"
                    Log.e(TAG, detail)
                    onAuthError(detail)
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(TAG, "Google Sign-In cancelled [${e.type}]: ${e.errorMessage ?: e.message}", e)
                onAuthCancelled()
            } catch (e: GetCredentialException) {
                val detail = StartupSafety.formatThrowableDetails(e)
                StartupSafety.recordException(TAG, "Google Sign-In GetCredentialException", e)
                onAuthError(detail)
            } catch (t: Throwable) {
                val detail = StartupSafety.formatThrowableDetails(t)
                StartupSafety.recordException(TAG, "Google Sign-In / Firebase Auth failed", t)
                onAuthError(detail)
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
