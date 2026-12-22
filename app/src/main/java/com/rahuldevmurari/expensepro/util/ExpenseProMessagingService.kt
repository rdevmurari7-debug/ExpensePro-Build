package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.util.Locale

/**
 * Handles instant closed-app & backgrounded FCM push data messages for:
 * - FAMILY_INVITE -> `expensepro_family` channel opening PartnerFamilyScreen
 * - PAYMENT_PENDING -> `expensepro_admin_payments` channel opening AdminDeskScreen
 * - PAYMENT_STATUS -> `expensepro_admin_payments` channel opening My Plan / notifications
 *
 * Uses NotificationHelper deterministic deduplication markers so FCM pushes and
 * FamilyInviteCheckWorker never post duplicate alerts for the same invite/payment.
 */
class ExpenseProMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.i(TAG, "Refreshed FCM token received")
        cacheAndUploadToken(applicationContext, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        if (data.isEmpty()) return

        val type = data["type"]?.trim()?.uppercase(Locale.US).orEmpty()
        Log.i(TAG, "FCM data message received: type=$type")

        try {
            NotificationHelper.ensureChannels(applicationContext)
            when (type) {
                TYPE_FAMILY_INVITE -> {
                    val inviteId = data["inviteId"].orEmpty().ifBlank { "inv_${System.currentTimeMillis()}" }
                    val inviteCode = data["inviteCode"].orEmpty()
                    val fromName = data["fromName"].orEmpty()
                    val groupName = data["groupName"].orEmpty()
                    NotificationHelper.notifyFamilyInvite(
                        context = applicationContext,
                        fromName = fromName,
                        groupName = groupName,
                        inviteCode = inviteCode,
                        inviteId = inviteId
                    )
                }

                TYPE_PAYMENT_PENDING -> {
                    val paymentId = data["paymentId"].orEmpty().ifBlank { "pay_${System.currentTimeMillis()}" }
                    val userName = data["userName"].orEmpty()
                    val planName = data["planName"].orEmpty()
                    val amount = data["amount"]?.toDoubleOrNull() ?: 0.0
                    NotificationHelper.notifyAdminNewPayment(
                        context = applicationContext,
                        paymentId = paymentId,
                        userName = userName,
                        planName = planName,
                        amount = amount,
                        isLegacyRequest = false
                    )
                }

                TYPE_PAYMENT_STATUS -> {
                    val paymentId = data["paymentId"].orEmpty().ifBlank { "pay_${System.currentTimeMillis()}" }
                    val planName = data["planName"].orEmpty()
                    val amount = data["amount"]?.toDoubleOrNull() ?: 0.0
                    val status = data["status"].orEmpty()
                    val adminNote = data["adminNote"].orEmpty()
                    NotificationHelper.notifyPaymentStatusUpdate(
                        context = applicationContext,
                        paymentId = paymentId,
                        planName = planName,
                        amount = amount,
                        status = status,
                        adminNote = adminNote
                    )
                }
            }
        } catch (t: Throwable) {
            StartupSafety.recordException(TAG, "Error handling FCM message", t)
        }
    }

    companion object {
        private const val TAG = "ExpenseProFCM"
        private const val PREFS_FCM = "expensepro_fcm_prefs"
        private const val KEY_LAST_TOKEN = "last_token"

        const val TYPE_FAMILY_INVITE = "FAMILY_INVITE"
        const val TYPE_PAYMENT_PENDING = "PAYMENT_PENDING"
        const val TYPE_PAYMENT_STATUS = "PAYMENT_STATUS"

        fun syncTokenForSignedInUser(context: Context) {
            val appCtx = context.applicationContext ?: context
            try {
                FirebaseMessaging.getInstance().token
                    .addOnSuccessListener { token ->
                        if (!token.isNullOrBlank()) {
                            cacheAndUploadToken(appCtx, token)
                        }
                    }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "Unable to fetch FCM token: ${e.message}")
                    }
            } catch (t: Throwable) {
                StartupSafety.recordException(TAG, "FCM token sync failed", t)
            }
        }

        fun cacheAndUploadToken(context: Context, token: String) {
            val clean = token.trim()
            if (clean.isBlank()) return
            val appCtx = context.applicationContext ?: context
            appCtx.getSharedPreferences(PREFS_FCM, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_TOKEN, clean)
                .apply()

            try {
                StartupSafety.ensureFirebaseInitialized(appCtx)
                val user = FirebaseAuth.getInstance().currentUser ?: return
                val safeDocId = clean.take(180).replace('/', '_')
                val payload = hashMapOf<String, Any>(
                    "token" to clean,
                    "platform" to "android",
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "userEmail" to user.email?.trim()?.lowercase(Locale.US).orEmpty()
                )
                FirebaseFirestore.getInstance()
                    .collection("users").document(user.uid)
                    .collection("fcmTokens").document(safeDocId)
                    .set(payload, SetOptions.merge())
                    .addOnFailureListener { e ->
                        Log.w(TAG, "Failed uploading FCM token: ${e.message}")
                    }
            } catch (t: Throwable) {
                StartupSafety.recordException(TAG, "Failed storing FCM token in Firestore", t)
            }
        }

        fun deleteCachedTokenFromCloud(context: Context) {
            val appCtx = context.applicationContext ?: context
            val prefs = appCtx.getSharedPreferences(PREFS_FCM, Context.MODE_PRIVATE)
            val savedToken = prefs.getString(KEY_LAST_TOKEN, null)
            prefs.edit().remove(KEY_LAST_TOKEN).apply()
            if (savedToken.isNullOrBlank()) return
            try {
                val user = FirebaseAuth.getInstance().currentUser ?: return
                val safeDocId = savedToken.take(180).replace('/', '_')
                FirebaseFirestore.getInstance()
                    .collection("users").document(user.uid)
                    .collection("fcmTokens").document(safeDocId)
                    .delete()
            } catch (_: Throwable) {
            }
        }
    }
}
