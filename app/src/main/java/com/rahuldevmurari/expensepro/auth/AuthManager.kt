package com.rahuldevmurari.expensepro.auth

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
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

    @Suppress("DEPRECATION")
    private fun getLegacyGoogleSignInClient(context: Context, clientId: String): GoogleSignInClient {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(clientId)
            .requestEmail()
            .build()
        return GoogleSignIn.getClient(context, gso)
    }

    /**
     * Checks for an already-persisted Firebase Auth user session on app startup.
     * Avoids invoking silent Credential Manager auto-select with filterByAuthorizedAccounts=true,
     * which can trigger Google Play Services [16] Account reauth failed cooldowns.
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

        val existingUser = firebaseAuth.currentUser
        if (existingUser != null) {
            StartupSafety.setUserIdentifierSafely(existingUser.uid)
            onAuthSuccess()
            return
        }

        onUnauthenticated()
    }

    /**
     * Returns true ONLY when Credential Manager explicitly reports a plain user dismissal
     * (tapping Back/outside), and NOT a Play Services failure like [16] Account reauth failed
     * or [28444] Developer console misconfiguration.
     */
    private fun isExplicitUserDismissal(e: GetCredentialCancellationException): Boolean {
        val msg = "${e.errorMessage ?: ""} ${e.message ?: ""}".lowercase()
        if (msg.isBlank()) return false
        val playServicesFailureKeywords = listOf(
            "reauth",
            "[16]",
            "16]",
            "status code: 16",
            "28444",
            "28436",
            "developer",
            "failed",
            "cannot find",
            "not set up",
            "misconfigured",
            "error",
            "exception",
            "sha",
            "signature",
            "disabled",
            "timeout"
        )
        if (playServicesFailureKeywords.any { msg.contains(it) }) return false
        return msg.contains("cancelled by the user") ||
            msg.contains("canceled by the user") ||
            msg.contains("user canceled") ||
            msg.contains("user cancelled")
    }

    private suspend fun exchangeCredentialWithFirebase(
        firebaseAuth: FirebaseAuth,
        credential: Credential,
        diagFooter: String
    ): Result<FirebaseUser> {
        if (credential !is CustomCredential || credential.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return Result.failure(
                IllegalStateException(
                    "Unexpected credential type: ${credential.javaClass.simpleName} (${credential.type})$diagFooter"
                )
            )
        }
        val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
        return exchangeIdTokenWithFirebase(firebaseAuth, googleIdTokenCredential.idToken, diagFooter)
    }

    private suspend fun exchangeIdTokenWithFirebase(
        firebaseAuth: FirebaseAuth,
        googleIdToken: String?,
        diagFooter: String
    ): Result<FirebaseUser> {
        if (googleIdToken.isNullOrBlank()) {
            return Result.failure(
                IllegalStateException("Google Sign-In returned an empty ID token.$diagFooter")
            )
        }
        val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
        val authResult = firebaseAuth.signInWithCredential(authCredential).await()
        val signedInUser = authResult.user ?: firebaseAuth.currentUser
        return if (signedInUser != null) {
            Result.success(signedInUser)
        } else {
            Result.failure(
                IllegalStateException("FirebaseAuth.signInWithCredential completed without a signed-in user.$diagFooter")
            )
        }
    }

    /**
     * Resilient 3-tier Google Sign-In handler:
     * 1. Credential Manager with GetGoogleIdOption (filterByAuthorizedAccounts=false, autoSelectEnabled=false)
     * 2. Credential Manager bottom-sheet GetSignInWithGoogleOption fallback
     * 3. Standard GoogleSignInClient Activity Intent fallback using default_web_client_id
     * Always exchanges the resulting idToken with FirebaseAuth and reports clear diagnostics if all flows fail.
     */
    fun onGoogleSignInClicked(
        activity: Activity,
        credentialManager: CredentialManager?,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope,
        onAuthCancelled: (String) -> Unit = {},
        onLaunchLegacySignInIntent: ((Intent, String) -> Unit)? = null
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

        scope.launch {
            val attemptErrors = mutableListOf<String>()

            // Tier 1: Credential Manager GetGoogleIdOption (filterByAuthorizedAccounts=false, autoSelectEnabled=false)
            if (credentialManager != null) {
                try {
                    val googleIdOption = GetGoogleIdOption.Builder()
                        .setFilterByAuthorizedAccounts(false)
                        .setServerClientId(clientId)
                        .setAutoSelectEnabled(false)
                        .build()
                    val googleIdRequest = GetCredentialRequest.Builder()
                        .addCredentialOption(googleIdOption)
                        .build()

                    val result = credentialManager.getCredential(activity, googleIdRequest)
                    val authResult = exchangeCredentialWithFirebase(firebaseAuth, result.credential, diagFooter)
                    val signedInUser = authResult.getOrElse { err ->
                        val detail = "${StartupSafety.formatThrowableDetails(err)}$diagFooter"
                        lastSignInError = detail
                        StartupSafety.recordException(TAG, "Firebase sign-in failed after GetGoogleIdOption", err)
                        onAuthError(detail)
                        return@launch
                    }
                    lastSignInError = null
                    StartupSafety.setUserIdentifierSafely(signedInUser.uid)
                    Log.i(TAG, "Google Sign-In (GetGoogleIdOption) succeeded for ${signedInUser.email}")
                    onAuthSuccess()
                    return@launch
                } catch (e: GetCredentialCancellationException) {
                    val formatted = StartupSafety.formatThrowableDetails(e)
                    Log.w(TAG, "Tier 1 (GetGoogleIdOption) cancelled/failed: $formatted", e)
                    if (isExplicitUserDismissal(e)) {
                        val detail = "Sign-In cancelled by user:\n$formatted$diagFooter"
                        lastSignInError = detail
                        onAuthCancelled(detail)
                        return@launch
                    }
                    attemptErrors.add("1) GetGoogleIdOption: $formatted")
                } catch (e: NoCredentialException) {
                    val formatted = StartupSafety.formatThrowableDetails(e)
                    Log.w(TAG, "Tier 1 (GetGoogleIdOption) NoCredentialException: $formatted", e)
                    attemptErrors.add("1) GetGoogleIdOption: $formatted")
                } catch (e: GetCredentialException) {
                    val formatted = StartupSafety.formatThrowableDetails(e)
                    Log.w(TAG, "Tier 1 (GetGoogleIdOption) GetCredentialException: $formatted", e)
                    attemptErrors.add("1) GetGoogleIdOption: $formatted")
                } catch (e: GoogleIdTokenParsingException) {
                    val formatted = StartupSafety.formatThrowableDetails(e)
                    Log.w(TAG, "Tier 1 (GetGoogleIdOption) token parse failed: $formatted", e)
                    attemptErrors.add("1) GetGoogleIdOption: $formatted")
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    val formatted = StartupSafety.formatThrowableDetails(t)
                    StartupSafety.recordException(TAG, "Tier 1 (GetGoogleIdOption) unexpected failure", t)
                    attemptErrors.add("1) GetGoogleIdOption: $formatted")
                }

                // Tier 2: Credential Manager bottom-sheet GetSignInWithGoogleOption fallback
                try {
                    Log.i(TAG, "Falling back to Tier 2 (GetSignInWithGoogleOption)...")
                    val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
                    val signInButtonRequest = GetCredentialRequest.Builder()
                        .addCredentialOption(signInWithGoogleOption)
                        .build()

                    val result = credentialManager.getCredential(activity, signInButtonRequest)
                    val authResult = exchangeCredentialWithFirebase(firebaseAuth, result.credential, diagFooter)
                    val signedInUser = authResult.getOrElse { err ->
                        val detail = (attemptErrors + "2) GetSignInWithGoogleOption: ${StartupSafety.formatThrowableDetails(err)}")
                            .joinToString("\n") + diagFooter
                        lastSignInError = detail
                        StartupSafety.recordException(TAG, "Firebase sign-in failed after GetSignInWithGoogleOption", err)
                        onAuthError(detail)
                        return@launch
                    }
                    lastSignInError = null
                    StartupSafety.setUserIdentifierSafely(signedInUser.uid)
                    Log.i(TAG, "Google Sign-In (GetSignInWithGoogleOption) succeeded for ${signedInUser.email}")
                    onAuthSuccess()
                    return@launch
                } catch (e: GetCredentialCancellationException) {
                    val formatted = StartupSafety.formatThrowableDetails(e)
                    Log.w(TAG, "Tier 2 (GetSignInWithGoogleOption) cancelled/failed: $formatted", e)
                    if (isExplicitUserDismissal(e)) {
                        val detail = (attemptErrors + "2) GetSignInWithGoogleOption: $formatted")
                            .joinToString("\n") + diagFooter
                        lastSignInError = detail
                        onAuthCancelled(detail)
                        return@launch
                    }
                    attemptErrors.add("2) GetSignInWithGoogleOption: $formatted")
                } catch (e: NoCredentialException) {
                    val formatted = StartupSafety.formatThrowableDetails(e)
                    Log.w(TAG, "Tier 2 (GetSignInWithGoogleOption) NoCredentialException: $formatted", e)
                    attemptErrors.add("2) GetSignInWithGoogleOption: $formatted")
                } catch (e: GetCredentialException) {
                    val formatted = StartupSafety.formatThrowableDetails(e)
                    Log.w(TAG, "Tier 2 (GetSignInWithGoogleOption) GetCredentialException: $formatted", e)
                    attemptErrors.add("2) GetSignInWithGoogleOption: $formatted")
                } catch (e: GoogleIdTokenParsingException) {
                    val formatted = StartupSafety.formatThrowableDetails(e)
                    Log.w(TAG, "Tier 2 (GetSignInWithGoogleOption) token parse failed: $formatted", e)
                    attemptErrors.add("2) GetSignInWithGoogleOption: $formatted")
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    val formatted = StartupSafety.formatThrowableDetails(t)
                    StartupSafety.recordException(TAG, "Tier 2 (GetSignInWithGoogleOption) unexpected failure", t)
                    attemptErrors.add("2) GetSignInWithGoogleOption: $formatted")
                }
            } else {
                attemptErrors.add("1) CredentialManager unavailable on this device.")
            }

            // Tier 3: Standard GoogleSignInClient Activity Intent fallback
            if (onLaunchLegacySignInIntent != null) {
                try {
                    Log.i(TAG, "Falling back to Tier 3 (GoogleSignInClient intent flow)...")
                    val legacyClient = getLegacyGoogleSignInClient(activity, clientId)
                    runCatching { legacyClient.signOut().await() }
                    val priorSummary = attemptErrors.joinToString("\n")
                    onLaunchLegacySignInIntent(legacyClient.signInIntent, priorSummary)
                    return@launch
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    val formatted = StartupSafety.formatThrowableDetails(t)
                    StartupSafety.recordException(TAG, "Tier 3 (GoogleSignInClient) launch failed", t)
                    attemptErrors.add("3) GoogleSignInClient launch: $formatted")
                }
            }

            val fullDetail = buildAllFailedErrorReport(
                attemptErrors = attemptErrors,
                packageName = activity.packageName,
                clientId = clientId
            )
            lastSignInError = fullDetail
            Log.e(TAG, fullDetail)
            onAuthError(fullDetail)
        }
    }

    /**
     * Completes Tier 3 fallback by extracting the Google ID token from GoogleSignInClient's
     * Activity result Intent and exchanging it with FirebaseAuth.
     */
    @Suppress("DEPRECATION")
    fun handleLegacyGoogleSignInResult(
        context: Context,
        resultCode: Int,
        data: Intent?,
        priorCredentialErrors: String?,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope
    ) {
        val firebaseAuth = getAuthOrNull(context)
        val clientId = getClientId(context)
        val diagFooter = "\n[pkg=${context.packageName}, webClientId=$clientId]"

        if (firebaseAuth == null) {
            val detail = "Firebase Auth init error during GoogleSignInClient fallback:\n" +
                (lastAuthInitError ?: StartupSafety.lastInitError ?: "FirebaseAuth unavailable") +
                diagFooter
            lastSignInError = detail
            onAuthError(detail)
            return
        }

        val attemptErrors = mutableListOf<String>()
        if (!priorCredentialErrors.isNullOrBlank()) {
            attemptErrors.add(priorCredentialErrors)
        }

        scope.launch {
            try {
                if (data == null) {
                    val cancelMsg = "3) GoogleSignInClient: Returned no intent data (resultCode=$resultCode)."
                    attemptErrors.add(cancelMsg)
                    val fullDetail = buildAllFailedErrorReport(attemptErrors, context.packageName, clientId)
                    lastSignInError = fullDetail
                    Log.w(TAG, fullDetail)
                    onAuthError(fullDetail)
                    return@launch
                }

                val task = GoogleSignIn.getSignedInAccountFromIntent(data)
                val account = task.getResult(ApiException::class.java)
                val idToken = account?.idToken
                val authResult = exchangeIdTokenWithFirebase(firebaseAuth, idToken, diagFooter)
                val signedInUser = authResult.getOrElse { err ->
                    attemptErrors.add("3) GoogleSignInClient -> FirebaseAuth: ${StartupSafety.formatThrowableDetails(err)}")
                    val fullDetail = buildAllFailedErrorReport(attemptErrors, context.packageName, clientId)
                    lastSignInError = fullDetail
                    StartupSafety.recordException(TAG, "Legacy GoogleSignIn Firebase exchange failed", err)
                    onAuthError(fullDetail)
                    return@launch
                }

                lastSignInError = null
                StartupSafety.setUserIdentifierSafely(signedInUser.uid)
                Log.i(TAG, "Google Sign-In (GoogleSignInClient fallback) succeeded for ${signedInUser.email}")
                onAuthSuccess()
            } catch (e: ApiException) {
                attemptErrors.add("3) GoogleSignInClient: ${StartupSafety.formatThrowableDetails(e)}")
                val fullDetail = buildAllFailedErrorReport(
                    attemptErrors = attemptErrors,
                    packageName = context.packageName,
                    clientId = clientId,
                    apiStatusCode = e.statusCode
                )
                lastSignInError = fullDetail
                StartupSafety.recordException(TAG, "GoogleSignInClient ApiException (code=${e.statusCode})", e)
                onAuthError(fullDetail)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                attemptErrors.add("3) GoogleSignInClient: ${StartupSafety.formatThrowableDetails(t)}")
                val fullDetail = buildAllFailedErrorReport(attemptErrors, context.packageName, clientId)
                lastSignInError = fullDetail
                StartupSafety.recordException(TAG, "GoogleSignInClient fallback failed", t)
                onAuthError(fullDetail)
            }
        }
    }

    private fun buildAllFailedErrorReport(
        attemptErrors: List<String>,
        packageName: String,
        clientId: String,
        apiStatusCode: Int? = null
    ): String {
        val body = attemptErrors.filter { it.isNotBlank() }.joinToString("\n")
        val combinedLower = body.lowercase()
        val hint = when {
            apiStatusCode == 10 || combinedLower.contains("developer_error") || combinedLower.contains("reauth") || combinedLower.contains("[16]") ->
                "\nHint: Ensure the APK's signing SHA-1 fingerprint is registered in Firebase Console for '$packageName' (and matches the keystore used to build this APK)."
            else -> ""
        }
        return "Google Sign-In failed across all flows:\n$body$hint\n[pkg=$packageName, webClientId=$clientId]"
    }

    /**
     * Sign-Out Flow (Firebase Auth + Credential Manager + GoogleSignInClient teardown in NonCancellable context).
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
                    runCatching {
                        credentialManager?.clearCredentialState(ClearCredentialStateRequest())
                    }
                    val clientId = getClientId(context)
                    if (clientId.isNotBlank()) {
                        runCatching {
                            getLegacyGoogleSignInClient(context, clientId).signOut().await()
                        }
                    }
                } catch (t: Throwable) {
                    StartupSafety.recordException(TAG, "Failed to clear credential state during sign-out", t)
                } finally {
                    onSignOutComplete()
                }
            }
        }
    }
}
