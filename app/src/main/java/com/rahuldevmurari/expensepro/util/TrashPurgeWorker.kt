package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.storage.FirebaseStorage
import com.rahuldevmurari.expensepro.auth.AuthManager
import com.rahuldevmurari.expensepro.data.repository.SOFT_DELETE_COLLECTION_MAP
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/**
 * Daily background WorkManager task that permanently purges soft-deleted items
 * older than 30 days (`now - deletedAt > 30 days`) and cleans up their Firebase Storage attachments.
 */
class TrashPurgeWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!StartupSafety.ensureFirebaseInitialized(ctx)) return Result.success()
        val uid = AuthManager.getCurrentUserSafely(ctx)?.uid ?: return Result.success()
        val db = StartupSafety.getConfiguredFirestore(ctx) ?: return Result.retry()

        val cutoffMs = System.currentTimeMillis() - THIRTY_DAYS_MS
        val userRef = db.collection("users").document(uid)
        val storageRoot = try {
            FirebaseStorage.getInstance().reference
        } catch (_: Throwable) {
            null
        }

        var purgedCount = 0
        val storageModuleMap = mapOf(
            "transactions" to ("receiptLocalFileName" to "receipts"),
            "loans" to ("nocLocalFileName" to "loans"),
            "warranty_vault" to ("localImageFileName" to "warranty"),
            "investments" to ("localFileName" to "investments"),
            "vehicle_docs" to ("localFileName" to "vehicle_docs"),
            "utility_meters" to ("localImageFileName" to "utility_meters"),
            "refund_watchlist" to ("localImageFileName" to "refund_watchlist"),
            "medical_bills" to ("localFileName" to "medical_bills")
        )

        for (colName in SOFT_DELETE_COLLECTION_MAP.values.distinct()) {
            try {
                val snap = userRef.collection(colName)
                    .whereLessThan("deletedAt", cutoffMs)
                    .get()
                    .await()
                for (doc in snap.documents) {
                    val deletedAt = (doc.get("deletedAt") as? Number)?.toLong() ?: continue
                    if (deletedAt <= 0L || deletedAt >= cutoffMs) continue

                    // Best-effort Storage attachment cleanup
                    storageModuleMap[colName]?.let { (fieldName, storageModule) ->
                        val fileName = doc.getString(fieldName).orEmpty().trim()
                        if (fileName.isNotBlank() && storageRoot != null) {
                            try {
                                storageRoot.child("users/$uid/attachments/$storageModule/$fileName")
                                    .delete()
                                    .await()
                            } catch (_: Throwable) {
                                // Ignore missing file / already deleted
                            }
                        }
                    }

                    doc.reference.delete().await()
                    purgedCount++
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Trash purge warning on $colName: ${t.message}")
            }
        }
        Log.i(TAG, "TrashPurgeWorker completed. Purged $purgedCount expired items.")
        return Result.success()
    }

    companion object {
        private const val TAG = "TrashPurgeWorker"
        private const val WORK_NAME = "expensepro_daily_trash_purge"
        const val THIRTY_DAYS_MS = 30L * 24L * 60L * 60L * 1000L

        fun scheduleDaily(context: Context) {
            try {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val req = PeriodicWorkRequestBuilder<TrashPurgeWorker>(24, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, req)
            } catch (t: Throwable) {
                Log.w(TAG, "Failed scheduling TrashPurgeWorker: ${t.message}")
            }
        }
    }
}
