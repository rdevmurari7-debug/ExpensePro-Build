package com.rahuldevmurari.expensepro.util

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.rahuldevmurari.expensepro.BuildConfig

/**
 * Centralized defensive startup helper so Firebase, Crashlytics, Auth, and
 * startup resource failures never crash the app on launch.
 * All caught exceptions are safely logged to both Logcat and Crashlytics,
 * preserving the real underlying exception type/code/message for diagnostics.
 */
object StartupSafety {

    private const val TAG = "ExpenseProStartup"

    @Volatile
    var isFirebaseReady: Boolean = false
        private set

    @Volatile
    var startupWarning: String? = null
        private set

    @Volatile
    var lastInitError: String? = null
        private set

    @Volatile
    private var configuredFirestore: FirebaseFirestore? = null

    @SuppressLint("DiscouragedApi")
    @Synchronized
    fun ensureFirebaseInitialized(context: Context): Boolean {
        if (isFirebaseReady) {
            return true
        }
        val appContext = context.applicationContext ?: context
        return try {
            val existingApps = runCatching { FirebaseApp.getApps(appContext) }.getOrDefault(emptyList())
            var app: FirebaseApp? = if (existingApps.isNotEmpty()) {
                runCatching { FirebaseApp.getInstance() }.getOrNull() ?: existingApps.first()
            } else {
                FirebaseApp.initializeApp(appContext)
            }

            if (app == null) {
                val resourceOptions = runCatching { FirebaseOptions.fromResource(appContext) }.getOrNull()
                if (resourceOptions != null) {
                    app = runCatching { FirebaseApp.initializeApp(appContext, resourceOptions) }.getOrNull()
                }
            }

            if (app == null) {
                val manualOptions = buildOptionsFromResources(appContext)
                if (manualOptions != null) {
                    app = runCatching { FirebaseApp.initializeApp(appContext, manualOptions) }.getOrNull()
                }
            }

            if (app != null) {
                isFirebaseReady = true
                startupWarning = null
                lastInitError = null
                getConfiguredFirestore(appContext)
                enableCrashlyticsSafely()
                true
            } else {
                val options = runCatching { FirebaseOptions.fromResource(appContext) }.getOrNull()
                val res = appContext.resources
                val pkg = appContext.packageName
                val hasAppId = res.getIdentifier("google_app_id", "string", pkg) != 0
                val hasApiKey = res.getIdentifier("google_api_key", "string", pkg) != 0
                val hasProjectId = res.getIdentifier("project_id", "string", pkg) != 0
                val hasWebClientId = res.getIdentifier("default_web_client_id", "string", pkg) != 0
                val detail = "FirebaseApp.initializeApp returned null " +
                    "(pkg=$pkg, appId=${BuildConfig.APPLICATION_ID}, optionsLoaded=${options != null}, " +
                    "google_app_id=$hasAppId, google_api_key=$hasApiKey, project_id=$hasProjectId, default_web_client_id=$hasWebClientId)"
                isFirebaseReady = false
                lastInitError = detail
                startupWarning = detail
                Log.e(TAG, detail)
                false
            }
        } catch (t: Throwable) {
            val detail = "FirebaseApp init failed: ${formatThrowableDetails(t)}"
            isFirebaseReady = false
            lastInitError = detail
            startupWarning = detail
            Log.e(TAG, detail, t)
            false
        }
    }

    /**
     * Initializes and caches the Firestore instance with PersistentCacheSettings
     * (CACHE_SIZE_UNLIMITED) at startup so every screen loads cached data instantly
     * without waiting for the network.
     */
    @SuppressLint("DiscouragedApi")
    @Synchronized
    fun getConfiguredFirestore(context: Context): FirebaseFirestore? {
        configuredFirestore?.let { return it }
        val appContext = context.applicationContext ?: context
        if (!isFirebaseReady && !ensureFirebaseInitialized(appContext)) {
            return null
        }
        return try {
            val dbIdRes = appContext.resources.getIdentifier(
                "firestore_database_id",
                "string",
                appContext.packageName
            )
            val dbId = if (dbIdRes != 0) appContext.getString(dbIdRes).trim() else ""
            val instance = if (dbId.isNotBlank()) {
                try {
                    FirebaseFirestore.getInstance(dbId)
                } catch (namedError: Throwable) {
                    recordException(
                        TAG,
                        "Named Firestore DB '$dbId' init failed; falling back to default Firestore instance",
                        namedError
                    )
                    FirebaseFirestore.getInstance()
                }
            } else {
                FirebaseFirestore.getInstance()
            }

            try {
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                            .build()
                    )
                    .build()
                instance.firestoreSettings = settings
            } catch (_: Throwable) {
                // Settings already applied for this Firestore instance in this process
            }
            configuredFirestore = instance
            instance
        } catch (t: Throwable) {
            recordException(TAG, "Failed to configure offline-first FirebaseFirestore", t)
            null
        }
    }

    @SuppressLint("DiscouragedApi")
    private fun buildOptionsFromResources(context: Context): FirebaseOptions? {
        return try {
            fun getStr(name: String): String {
                val id = context.resources.getIdentifier(name, "string", context.packageName)
                return if (id != 0) context.getString(id).trim() else ""
            }
            val appId = getStr("google_app_id")
            val apiKey = getStr("google_api_key")
            val projectId = getStr("project_id")
            if (appId.isBlank() || apiKey.isBlank()) {
                return null
            }
            val builder = FirebaseOptions.Builder()
                .setApplicationId(appId)
                .setApiKey(apiKey)
            if (projectId.isNotBlank()) builder.setProjectId(projectId)
            val senderId = getStr("gcm_defaultSenderId")
            if (senderId.isNotBlank()) builder.setGcmSenderId(senderId)
            val storageBucket = getStr("google_storage_bucket")
            if (storageBucket.isNotBlank()) builder.setStorageBucket(storageBucket)
            builder.build()
        } catch (t: Throwable) {
            Log.w(TAG, "Manual FirebaseOptions build skipped: ${t.message}")
            null
        }
    }

    /**
     * Formats the exact underlying exception class, status/error code (ApiException,
     * FirebaseAuthException, GetCredentialException, etc.), message, and root cause.
     */
    fun formatThrowableDetails(throwable: Throwable): String {
        val parts = mutableListOf<String>()
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 4) {
            val formatted = when (current) {
                is FirebaseAuthException -> {
                    "FirebaseAuthException [${current.errorCode}]: ${current.message ?: "No message"}"
                }
                is ApiException -> {
                    val statusName = runCatching {
                        CommonStatusCodes.getStatusCodeString(current.statusCode)
                    }.getOrDefault("UNKNOWN")
                    "ApiException [code=${current.statusCode} $statusName]: ${current.statusMessage ?: current.message ?: "No message"}"
                }
                is GetCredentialException -> {
                    "${current.javaClass.simpleName} [type=${current.type}]: ${current.errorMessage ?: current.message ?: "No message"}"
                }
                is FirebaseException -> {
                    "${current.javaClass.simpleName}: ${current.message ?: "No message"}"
                }
                else -> {
                    "${current.javaClass.simpleName}: ${current.message ?: current.toString()}"
                }
            }
            if (parts.none { it == formatted }) {
                parts.add(if (depth == 0) formatted else "Caused by $formatted")
            }
            current = current.cause
            depth++
        }
        return parts.joinToString("\n")
    }

    private fun enableCrashlyticsSafely() {
        try {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.setCrashlyticsCollectionEnabled(true)
            crashlytics.log("ExpensePro startup initialized cleanly")
        } catch (t: Throwable) {
            Log.w(TAG, "Crashlytics setup skipped: ${t.message}", t)
        }
    }

    fun recordException(tag: String, message: String, throwable: Throwable) {
        Log.e(tag, "$message -> ${formatThrowableDetails(throwable)}", throwable)
        if (!isFirebaseReady) return
        try {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.log("[$tag] $message: ${formatThrowableDetails(throwable)}")
            crashlytics.recordException(throwable)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to report exception to Crashlytics: ${t.message}")
        }
    }

    fun logBreadcrumb(tag: String, message: String) {
        Log.w(tag, message)
        if (!isFirebaseReady) return
        try {
            FirebaseCrashlytics.getInstance().log("[$tag] $message")
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to log breadcrumb to Crashlytics: ${t.message}")
        }
    }

    fun setUserIdentifierSafely(uid: String?) {
        if (!isFirebaseReady) return
        try {
            FirebaseCrashlytics.getInstance().setUserId(uid.orEmpty())
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to set Crashlytics userId: ${t.message}")
        }
    }

    inline fun <T> runSafely(tag: String, actionName: String, fallback: T, block: () -> T): T {
        return try {
            block()
        } catch (t: Throwable) {
            recordException(tag, "Safe fallback triggered during $actionName", t)
            fallback
        }
    }
}
