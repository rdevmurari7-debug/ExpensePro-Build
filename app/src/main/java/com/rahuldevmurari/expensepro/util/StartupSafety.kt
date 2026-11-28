package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Centralized defensive startup helper so Firebase, Crashlytics, Auth, and
 * startup resource failures never crash the app on launch.
 * All caught exceptions are safely logged to both Logcat and Crashlytics.
 */
object StartupSafety {

    private const val TAG = "ExpenseProStartup"

    @Volatile
    var isFirebaseReady: Boolean = false
        private set

    @Volatile
    var startupWarning: String? = null
        private set

    @Synchronized
    fun ensureFirebaseInitialized(context: Context): Boolean {
        if (isFirebaseReady) {
            return true
        }
        val appContext = context.applicationContext ?: context
        return try {
            val existingApps = runCatching { FirebaseApp.getApps(appContext) }.getOrDefault(emptyList())
            val app = if (existingApps.isNotEmpty()) {
                runCatching { FirebaseApp.getInstance() }.getOrNull() ?: existingApps.first()
            } else {
                FirebaseApp.initializeApp(appContext)
            }

            if (app != null) {
                isFirebaseReady = true
                startupWarning = null
                enableCrashlyticsSafely()
                true
            } else {
                isFirebaseReady = false
                startupWarning = "Cloud services are temporarily unavailable. Please try again shortly."
                Log.w(TAG, "FirebaseApp.initializeApp returned null; continuing with safe fallback.")
                false
            }
        } catch (t: Throwable) {
            isFirebaseReady = false
            startupWarning = "Cloud services could not be initialized on startup."
            Log.e(TAG, "Failed to initialize FirebaseApp during startup", t)
            false
        }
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
        Log.e(tag, message, throwable)
        if (!isFirebaseReady) return
        try {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.log("[$tag] $message")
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
