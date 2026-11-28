package com.rahuldevmurari.expensepro

import android.app.Application
import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.rahuldevmurari.expensepro.util.AppLanguageManager
import com.rahuldevmurari.expensepro.util.StartupSafety

class ExpenseProApplication : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLanguageManager.wrapContext(base))
    }

    override fun onCreate() {
        super.onCreate()
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Direct FirebaseApp.initializeApp(this) failed; falling back to StartupSafety", t)
        }

        try {
            if (StartupSafety.ensureFirebaseInitialized(this)) {
                StartupSafety.getConfiguredFirestore(this)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Unexpected error during Application.onCreate Firebase/Firestore init", t)
        }

        try {
            val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try {
                    StartupSafety.recordException(
                        TAG,
                        "Uncaught exception on thread ${thread.name}",
                        throwable
                    )
                } catch (_: Throwable) {
                    // Never mask the original uncaught exception
                }
                defaultHandler?.uncaughtException(thread, throwable)
            }
        } catch (t: Throwable) {
            StartupSafety.recordException(TAG, "Failed to install uncaught exception logger", t)
        }
    }

    companion object {
        private const val TAG = "ExpenseProApplication"
    }
}
