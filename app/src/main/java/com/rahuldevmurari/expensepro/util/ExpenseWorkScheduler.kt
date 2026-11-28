package com.rahuldevmurari.expensepro.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.rahuldevmurari.expensepro.auth.AuthManager
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class RecurringAndAlertsWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    @android.annotation.SuppressLint("DiscouragedApi")
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        NotificationHelper.ensureChannels(ctx)

        if (!StartupSafety.ensureFirebaseInitialized(ctx)) {
            return Result.success()
        }

        val uid = AuthManager.getCurrentUserSafely(ctx)?.uid ?: return Result.success()
        val db = StartupSafety.getConfiguredFirestore(ctx) ?: return Result.retry()

        val cal = Calendar.getInstance()
        val currentYm = String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        val todayDay = cal.get(Calendar.DAY_OF_MONTH)
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        val hourOfDay = cal.get(Calendar.HOUR_OF_DAY)
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val weekMarker = "${cal.get(Calendar.YEAR)}-W${cal.get(Calendar.WEEK_OF_YEAR)}"

        val userRef = db.collection("users").document(uid)

        // 1. Auto-post due Recurring Entries (prevent duplicates via lastPostedMonth + deterministic ID)
        try {
            val recSnap = userRef.collection("recurring_entries").get().await()
            for (doc in recSnap.documents) {
                val isActive = doc.getBoolean("isActive") ?: true
                val dayOfMonth = (doc.get("dayOfMonth") as? Number)?.toInt() ?: 1
                val lastPostedMonth = doc.getString("lastPostedMonth") ?: ""
                if (isActive && dayOfMonth <= todayDay && lastPostedMonth != currentYm) {
                    val recId = doc.getString("id") ?: doc.id
                    val title = doc.getString("title") ?: "Recurring Entry"
                    val amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                    val type = doc.getString("type") ?: "Expense"
                    val category = doc.getString("category") ?: "🏡 Rent & Maint."
                    val account = doc.getString("account") ?: "Bank"
                    if (amount > 0.0) {
                        val txId = "rec_${recId}_$currentYm"
                        val txPayload = hashMapOf<String, Any>(
                            "id" to txId,
                            "userId" to uid,
                            "amount" to amount,
                            "type" to type,
                            "category" to category,
                            "note" to "$title (Auto-Recurring)",
                            "account" to account,
                            "date" to todayStr,
                            "scope" to "personal",
                            "tags" to "auto-recurring",
                            "location" to "",
                            "remarks" to "Auto-posted on day $dayOfMonth",
                            "timestamp" to System.currentTimeMillis(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        userRef.collection("transactions").document(txId).set(txPayload).await()
                        doc.reference.update(
                            mapOf(
                                "lastPostedMonth" to currentYm,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        NotificationHelper.notifyRecurringPosted(ctx, title, amount, type)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("RecurringAlertsWorker", "Recurring check skipped: ${e.message}")
        }

        // 2. Udhaar 7d+ / 15d+ Overdue daily alert
        try {
            if (!NotificationHelper.hasSentMarker(ctx, "udhaar_overdue", todayStr)) {
                val udSnap = userRef.collection("udhaar_entries").get().await()
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val nowMs = System.currentTimeMillis()
                var count7 = 0
                var count15 = 0
                var pendingSum = 0.0
                for (doc in udSnap.documents) {
                    val settled = doc.getBoolean("isSettled") ?: false
                    if (settled) continue
                    val amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                    val paid = (doc.get("paidAmount") as? Number)?.toDouble() ?: 0.0
                    val rem = ((doc.get("remainingAmount") as? Number)?.toDouble() ?: (amount - paid)).coerceAtLeast(0.0)
                    if (rem <= 0.0) continue
                    val dateStr = doc.getString("date") ?: continue
                    val entryDate = try { sdf.parse(dateStr) } catch (_: Exception) { null } ?: continue
                    val daysOld = TimeUnit.MILLISECONDS.toDays(nowMs - entryDate.time)
                    if (daysOld >= 15L) {
                        count15++
                        pendingSum += rem
                    } else if (daysOld >= 7L) {
                        count7++
                        pendingSum += rem
                    }
                }
                if (count7 > 0 || count15 > 0) {
                    NotificationHelper.notifyUdhaarOverdue(ctx, count7, count15, pendingSum)
                    NotificationHelper.markSent(ctx, "udhaar_overdue", todayStr)
                }
            }
        } catch (e: Exception) {
            Log.w("RecurringAlertsWorker", "Udhaar check skipped: ${e.message}")
        }

        // 3. Upcoming Bills & Subscriptions due in 3, 1, or 0 days
        try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val todayZero = sdf.parse(todayStr)?.time ?: System.currentTimeMillis()

            val upSnap = userRef.collection("upcoming_payments").get().await()
            for (doc in upSnap.documents) {
                val status = doc.getString("status") ?: "Pending"
                if (status.equals("Paid", ignoreCase = true)) continue
                val dueStr = doc.getString("dueDate") ?: continue
                val dueMs = try { sdf.parse(dueStr)?.time } catch (_: Exception) { null } ?: continue
                val daysLeft = TimeUnit.MILLISECONDS.toDays(dueMs - todayZero).toInt()
                if (daysLeft == 0 || daysLeft == 1 || daysLeft == 3) {
                    val key = "up_${doc.id}_$daysLeft"
                    if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                        val title = doc.getString("description") ?: "Upcoming Bill"
                        val amt = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                        NotificationHelper.notifyUpcomingDue(ctx, title, amt, daysLeft)
                        NotificationHelper.markSent(ctx, key, todayStr)
                    }
                }
            }

            val subSnap = userRef.collection("subscriptions").get().await()
            for (doc in subSnap.documents) {
                val endStr = doc.getString("endDate") ?: continue
                val dueMs = try { sdf.parse(endStr)?.time } catch (_: Exception) { null } ?: continue
                val daysLeft = TimeUnit.MILLISECONDS.toDays(dueMs - todayZero).toInt()
                if (daysLeft == 0 || daysLeft == 1 || daysLeft == 3) {
                    val key = "sub_${doc.id}_$daysLeft"
                    if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                        val title = (doc.getString("name") ?: "Subscription") + " Renewal"
                        val amt = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                        NotificationHelper.notifyUpcomingDue(ctx, title, amt, daysLeft)
                        NotificationHelper.markSent(ctx, key, todayStr)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("RecurringAlertsWorker", "Upcoming check skipped: ${e.message}")
        }

        // 4. Daily 9 AM Safe-to-Spend Alert
        try {
            if (hourOfDay in 8..13 && !NotificationHelper.hasSentMarker(ctx, "daily_safe_spend", todayStr)) {
                val userDoc = userRef.get().await()
                val monthlyLimit = (userDoc.get("monthlySpendLimit") as? Number)?.toDouble() ?: 30000.0
                val txSnap = userRef.collection("transactions").get().await()
                var monthExpense = 0.0
                for (doc in txSnap.documents) {
                    val type = doc.getString("type") ?: ""
                    val date = doc.getString("date") ?: ""
                    if (type == "Expense" && date.startsWith(currentYm)) {
                        monthExpense += (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                    }
                }
                val maxDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val remainingDays = (maxDays - todayDay + 1).coerceAtLeast(1)
                val safeDaily = ((monthlyLimit - monthExpense).coerceAtLeast(0.0)) / remainingDays
                NotificationHelper.notifyDailySafeToSpend(ctx, safeDaily, remainingDays)
                NotificationHelper.markSent(ctx, "daily_safe_spend", todayStr)
            }
        } catch (_: Exception) {
        }

        // 5. Daily 9 PM Hisab Reminder
        if (hourOfDay >= 20 && !NotificationHelper.hasSentMarker(ctx, "daily_hisab", todayStr)) {
            NotificationHelper.notifyDailyHisabReminder(ctx)
            NotificationHelper.markSent(ctx, "daily_hisab", todayStr)
        }

        // 6. Weekly Sunday 8 PM Summary
        if (dayOfWeek == Calendar.SUNDAY && hourOfDay >= 19 && !NotificationHelper.hasSentMarker(ctx, "weekly_summary", weekMarker)) {
            try {
                val weekAgoMs = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
                val txSnap = userRef.collection("transactions").get().await()
                var weekExp = 0.0
                var weekInc = 0.0
                for (doc in txSnap.documents) {
                    val ts = (doc.get("timestamp") as? Number)?.toLong() ?: 0L
                    if (ts >= weekAgoMs) {
                        val amt = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                        when (doc.getString("type")) {
                            "Expense" -> weekExp += amt
                            "Income" -> weekInc += amt
                        }
                    }
                }
                NotificationHelper.notifyWeeklySummary(ctx, weekExp, weekInc)
                NotificationHelper.markSent(ctx, "weekly_summary", weekMarker)
            } catch (_: Exception) {
            }
        }

        // 7. Monthly 1st PDF Passbook & Gullak Reminder
        if (todayDay == 1 && !NotificationHelper.hasSentMarker(ctx, "monthly_passbook", currentYm)) {
            val prevCal = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
            val lastMonthName = SimpleDateFormat("MMMM", Locale.getDefault()).format(prevCal.time)
            NotificationHelper.notifyMonthlyPassbookAndGullak(ctx, lastMonthName)
            NotificationHelper.markSent(ctx, "monthly_passbook", currentYm)
        }

        return Result.success()
    }
}

object ExpenseWorkScheduler {
    private const val PERIODIC_WORK_NAME = "expensepro_recurring_and_alerts_periodic"
    private const val IMMEDIATE_WORK_NAME = "expensepro_recurring_and_alerts_now"

    fun scheduleAll(context: Context) {
        try {
            val appCtx = context.applicationContext ?: context
            NotificationHelper.ensureChannels(appCtx)
            val periodicRequest = PeriodicWorkRequestBuilder<RecurringAndAlertsWorker>(
                4, TimeUnit.HOURS
            ).build()

            WorkManager.getInstance(appCtx).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                periodicRequest
            )
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not enqueue periodic work", t)
        }
    }

    fun runCheckNow(context: Context) {
        try {
            val appCtx = context.applicationContext ?: context
            val oneTime = OneTimeWorkRequestBuilder<RecurringAndAlertsWorker>().build()
            WorkManager.getInstance(appCtx).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                oneTime
            )
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not enqueue immediate check", t)
        }
    }

    private fun upiReminderTag(upiId: String): String = "upi_pending_reminder_$upiId"

    /**
     * Schedules 4 reminder-only Android notifications at +3h, +6h, +12h, and +24h
     * for a detected UPI payment until the user manually saves or dismisses it.
     */
    fun scheduleUpiReminders(context: Context, upiId: String) {
        if (upiId.isBlank()) return
        try {
            val appCtx = context.applicationContext ?: context
            NotificationHelper.ensureChannels(appCtx)
            val wm = WorkManager.getInstance(appCtx)
            val tag = upiReminderTag(upiId)
            val scheduleHours = listOf(3L, 6L, 12L, 24L)
            scheduleHours.forEach { hours ->
                val req = OneTimeWorkRequestBuilder<UpiPendingReminderWorker>()
                    .setInitialDelay(hours, TimeUnit.HOURS)
                    .setInputData(
                        workDataOf(
                            UpiPendingReminderWorker.KEY_UPI_ID to upiId,
                            UpiPendingReminderWorker.KEY_HOURS_ELAPSED to hours.toInt()
                        )
                    )
                    .addTag(tag)
                    .build()
                wm.enqueueUniqueWork(
                    "upi_rem_${upiId}_${hours}h",
                    ExistingWorkPolicy.REPLACE,
                    req
                )
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not schedule UPI reminders", t)
        }
    }

    /**
     * Cancels all remaining +3h/+6h/+12h/+24h WorkManager reminders and any active
     * notification immediately once the pending UPI entry is saved or dismissed.
     */
    fun cancelUpiReminders(context: Context, upiId: String) {
        if (upiId.isBlank()) return
        try {
            val appCtx = context.applicationContext ?: context
            WorkManager.getInstance(appCtx).cancelAllWorkByTag(upiReminderTag(upiId))
            NotificationHelper.cancelUpiReminderNotification(appCtx, upiId)
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not cancel UPI reminders", t)
        }
    }
}

class UpiPendingReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val KEY_UPI_ID = "upi_id"
        const val KEY_HOURS_ELAPSED = "hours_elapsed"
    }

    override suspend fun doWork(): Result {
        return try {
            val upiId = inputData.getString(KEY_UPI_ID).orEmpty()
            val hours = inputData.getInt(KEY_HOURS_ELAPSED, 3)
            if (upiId.isBlank()) return Result.success()

            // Verify item is still pending (if user saved or dismissed it, do nothing)
            val pendingItem = PendingUpiStore.findById(applicationContext, upiId)
                ?: return Result.success()

            NotificationHelper.notifyPendingUpiEntry(
                context = applicationContext,
                item = pendingItem,
                hoursElapsed = hours
            )
            Result.success()
        } catch (t: Throwable) {
            StartupSafety.recordException("UpiPendingReminderWorker", "Failed running UPI reminder worker", t)
            Result.success()
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        try {
            val action = intent.action
            if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                ExpenseWorkScheduler.scheduleAll(context.applicationContext ?: context)
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("BootCompletedReceiver", "Failed handling boot broadcast", t)
        }
    }
}
