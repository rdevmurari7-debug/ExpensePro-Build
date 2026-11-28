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
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.rahuldevmurari.expensepro.util.StartupSafety
import kotlinx.coroutines.CancellationException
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

    @Volatile
    var lastSignInError: String? = null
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
                    if (googleIdToken.isBlank()) {
                        onUnauthenticated()
                        return@launch
                    }
                    val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                    val authResult = firebaseAuth.signInWithCredential(authCredential).await()
                    val signedInUser = authResult.user ?: firebaseAuth.currentUser
                    if (signedInUser != null) {
                        StartupSafety.setUserIdentifierSafely(signedInUser.uid)
                        onAuthSuccess()
                    } else {
                        onUnauthenticated()
                    }
                } else {
                    onUnauthenticated()
                }
            } catch (ce: CancellationException) {
                throw ce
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
        onAuthCancelled: (String) -> Unit = {}
    ) {
        lastSignInError = null

        val firebaseAuth = getAuthOrNull(activity)
        if (firebaseAuth == null) {
            val detail = lastAuthInitError
                ?: StartupSafety.lastInitError
                ?: "FirebaseAuth.getInstance() returned null"
            val fullDetail = "Firebase Auth init error:\n$detail"
            lastSignInError = fullDetail
            Log.e(TAG, "Google Sign-In aborted: $fullDetail")
            onAuthError(fullDetail)
            return
        }

        if (credentialManager == null) {
            val detail = "CredentialManager.create() returned null on this device."
            lastSignInError = detail
            Log.e(TAG, "Google Sign-In aborted: $detail")
            onAuthError(detail)
            return
        }

        val clientId = getClientId(activity)
        if (clientId.isBlank()) {
            val detail = "Missing string resource 'default_web_client_id' for package '${activity.packageName}'. Verify app/google-services.json."
            lastSignInError = detail
            Log.e(TAG, "Google Sign-In aborted: $detail")
            onAuthError(detail)
            return
        }

        val diagFooter = "\n[pkg=${activity.packageName}, webClientId=$clientId]"
        Log.i(TAG, "Starting Google Sign-In for pkg=${activity.packageName}, default_web_client_id=$clientId")

        val request = try {
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
        } catch (t: Throwable) {
            val detail = "Credential request build error:\n${StartupSafety.formatThrowableDetails(t)}$diagFooter"
            lastSignInError = detail
            StartupSafety.recordException(TAG, "Failed to build Google Sign-In request", t)
            onAuthError(detail)
            return
        }

        scope.launch {
            try {
                val result = credentialManager.getCredential(activity, request)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val googleIdToken = googleIdTokenCredential.idToken
                    if (googleIdToken.isBlank()) {
                        val detail = "GoogleIdTokenCredential returned an empty ID token.$diagFooter"
                        lastSignInError = detail
                        Log.e(TAG, detail)
                        onAuthError(detail)
                        return@launch
                    }
                    val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                    val authResult = firebaseAuth.signInWithCredential(authCredential).await()
                    val signedInUser = authResult.user ?: firebaseAuth.currentUser
                    if (signedInUser == null) {
                        val detail = "FirebaseAuth.signInWithCredential completed without a signed-in user.$diagFooter"
                        lastSignInError = detail
                        Log.e(TAG, detail)
                        onAuthError(detail)
                        return@launch
                    }
                    lastSignInError = null
                    StartupSafety.setUserIdentifierSafely(signedInUser.uid)
                    Log.i(TAG, "Google Sign-In successful for user ${signedInUser.email} (uid=${signedInUser.uid})")
                    onAuthSuccess()
                } else {
                    val detail = "Unexpected credential type: ${credential.javaClass.simpleName} (${credential.type})$diagFooter"
                    lastSignInError = detail
                    Log.e(TAG, detail)
                    onAuthError(detail)
                }
            } catch (e: GetCredentialCancellationException) {
                val detail = "Sign-In cancelled / aborted by Google Play Services:\n${StartupSafety.formatThrowableDetails(e)}$diagFooter"
                lastSignInError = detail
                StartupSafety.logBreadcrumb(TAG, detail)
                Log.w(TAG, detail, e)
                onAuthCancelled(detail)
            } catch (e: NoCredentialException) {
                val detail = "No matching Google credential available:\n${StartupSafety.formatThrowableDetails(e)}$diagFooter"
                lastSignInError = detail
                StartupSafety.recordException(TAG, "Google Sign-In NoCredentialException", e)
                onAuthError(detail)
            } catch (e: GetCredentialException) {
                val detail = "${StartupSafety.formatThrowableDetails(e)}$diagFooter"
                lastSignInError = detail
                StartupSafety.recordException(TAG, "Google Sign-In GetCredentialException", e)
                onAuthError(detail)
            } catch (e: GoogleIdTokenParsingException) {
                val detail = "Failed to parse Google ID token:\n${StartupSafety.formatThrowableDetails(e)}$diagFooter"
                lastSignInError = detail
                StartupSafety.recordException(TAG, "Google ID token parsing failed", e)
                onAuthError(detail)
            } catch (ce: CancellationException) {
                Log.w(TAG, "Google Sign-In coroutine cancelled: ${ce.message}", ce)
                throw ce
            } catch (t: Throwable) {
                val detail = "${StartupSafety.formatThrowableDetails(t)}$diagFooter"
                lastSignInError = detail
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
