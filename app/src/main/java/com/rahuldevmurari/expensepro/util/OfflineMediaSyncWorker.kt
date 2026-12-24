package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Background WorkManager uploader for compressed attachments (Warranty bills & Vehicle docs)
 * plus immediate upload helper for Admin Payment QR image.
 */
class OfflineMediaSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val module = inputData.getString(KEY_MODULE) ?: return Result.failure()
        val itemId = inputData.getString(KEY_ITEM_ID) ?: return Result.failure()
        val filePath = inputData.getString(KEY_FILE_PATH) ?: return Result.failure()
        val mimeType = inputData.getString(KEY_MIME_TYPE) ?: "image/jpeg"

        val localFile = File(filePath)
        if (!localFile.exists() || localFile.length() <= 0L) {
            return Result.success()
        }

        val user = FirebaseAuth.getInstance().currentUser ?: return Result.retry()
        return try {
            val storageRef = FirebaseStorage.getInstance().reference
                .child("users/${user.uid}/attachments/$module/${localFile.name}")
            val metadata = StorageMetadata.Builder()
                .setContentType(mimeType)
                .build()

            storageRef.putFile(Uri.fromFile(localFile), metadata).await()
            val downloadUrl = storageRef.downloadUrl.await().toString()

            val db = StartupSafety.getConfiguredFirestore(applicationContext)
            if (db != null) {
                val collectionName = when (module) {
                    MODULE_WARRANTY -> "warranty_items"
                    MODULE_VEHICLE_DOCS -> "vehicle_docs"
                    MODULE_SUBSCRIPTION_LOGOS -> "subscriptions"
                    MODULE_RECEIPTS -> "transactions"
                    MODULE_UTILITY_METERS -> "utility_meters"
                    MODULE_REFUNDS -> "refund_watchlist"
                    MODULE_MEDICAL -> "medical_bills"
                    MODULE_LOANS -> "loans"
                    MODULE_INVESTMENTS -> "investments"
                    MODULE_VEHICLE_MAINTENANCE -> "vehicle_maintenance"
                    else -> null
                }
                if (collectionName != null) {
                    val fields = when (module) {
                        MODULE_SUBSCRIPTION_LOGOS -> mapOf("cloudUrl" to downloadUrl, "customLogoCloudUrl" to downloadUrl)
                        MODULE_RECEIPTS -> mapOf("receiptCloudUrl" to downloadUrl, "cloudUrl" to downloadUrl)
                        MODULE_LOANS -> mapOf("nocCloudUrl" to downloadUrl, "cloudUrl" to downloadUrl)
                        else -> mapOf("cloudUrl" to downloadUrl)
                    }
                    db.collection("users").document(user.uid)
                        .collection(collectionName).document(itemId)
                        .set(fields, SetOptions.merge())
                        .await()
                }
            }
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Media upload failed for $module/$itemId: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "OfflineMediaSyncWorker"
        const val MODULE_WARRANTY = "warranty"
        const val MODULE_VEHICLE_DOCS = "vehicle_docs"
        const val MODULE_SUBSCRIPTION_LOGOS = "subscription_logos"
        const val MODULE_RECEIPTS = "receipts"
        const val MODULE_UTILITY_METERS = "utility_meters"
        const val MODULE_REFUNDS = "refunds"
        const val MODULE_MEDICAL = "medical"
        const val MODULE_LOANS = "loans"
        const val MODULE_INVESTMENTS = "investments"
        const val MODULE_VEHICLE_MAINTENANCE = "vehicle_maintenance"
        const val MODULE_ADMIN_QR = "admin_qr"

        private const val KEY_MODULE = "module"
        private const val KEY_ITEM_ID = "item_id"
        private const val KEY_FILE_PATH = "file_path"
        private const val KEY_MIME_TYPE = "mime_type"

        fun enqueueMediaUpload(
            context: Context,
            module: String,
            itemId: String,
            localFile: File,
            mimeType: String
        ) {
            try {
                val appCtx = context.applicationContext ?: context
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val input = Data.Builder()
                    .putString(KEY_MODULE, module)
                    .putString(KEY_ITEM_ID, itemId)
                    .putString(KEY_FILE_PATH, localFile.absolutePath)
                    .putString(KEY_MIME_TYPE, mimeType)
                    .build()
                val request = OneTimeWorkRequestBuilder<OfflineMediaSyncWorker>()
                    .setConstraints(constraints)
                    .setInputData(input)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(appCtx).enqueueUniqueWork(
                    "media_sync_${module}_$itemId",
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to enqueue media upload: ${e.message}")
            }
        }

        suspend fun uploadAdminQrImmediate(context: Context, localFile: File): kotlin.Result<String> {
            return try {
                if (!localFile.exists() || localFile.length() <= 0L) {
                    return kotlin.Result.failure(IllegalArgumentException("QR file missing"))
                }
                val storageRef = FirebaseStorage.getInstance().reference
                    .child("app_config/admin_qr.jpg")
                val metadata = StorageMetadata.Builder()
                    .setContentType("image/jpeg")
                    .build()
                storageRef.putFile(Uri.fromFile(localFile), metadata).await()
                val url = storageRef.downloadUrl.await().toString()
                kotlin.Result.success(url)
            } catch (e: Exception) {
                kotlin.Result.failure(e)
            }
        }
    }
}
