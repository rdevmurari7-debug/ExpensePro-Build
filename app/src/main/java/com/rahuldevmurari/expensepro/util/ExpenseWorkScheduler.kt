package com.rahuldevmurari.expensepro.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.rahuldevmurari.expensepro.auth.AuthManager
import com.rahuldevmurari.expensepro.data.model.CreditCardBill
import com.rahuldevmurari.expensepro.data.model.InvestmentItem
import com.rahuldevmurari.expensepro.data.model.VehicleDocument
import com.rahuldevmurari.expensepro.data.model.WarrantyItem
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

        // 8. Bill & Warranty Vault safety-net check (15d, 7d, 1d, and expiry date)
        try {
            val warrantySnap = userRef.collection("warranty_vault").get().await()
            val reminderDays = setOf(15, 7, 1, 0)
            for (doc in warrantySnap.documents) {
                val warId = doc.getString("id") ?: doc.id
                val prodName = doc.getString("productName") ?: continue
                val expDate = doc.getString("expiryDate") ?: continue
                val daysLeft = WarrantyVaultHelper.daysUntilExpiry(expDate).toInt()
                if (daysLeft in reminderDays) {
                    val markerKey = "war_${warId}_$daysLeft"
                    if (!NotificationHelper.hasSentMarker(ctx, markerKey, todayStr)) {
                        NotificationHelper.notifyWarrantyExpiry(ctx, warId, prodName, daysLeft, expDate)
                        NotificationHelper.markSent(ctx, markerKey, todayStr)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("RecurringAlertsWorker", "Warranty check skipped: ${e.message}")
        }

        // 9. Investments due & maturity safety-net check (15d, 7d, 3d, 1d, 0d)
        try {
            val invSnap = userRef.collection("investments").get().await()
            val invDays = setOf(15, 7, 3, 1, 0)
            for (doc in invSnap.documents) {
                val invId = doc.getString("id") ?: doc.id
                val name = doc.getString("name") ?: continue
                val nextDue = doc.getString("nextDueDate") ?: ""
                if (nextDue.isNotBlank()) {
                    val dDue = WarrantyVaultHelper.daysUntilExpiry(nextDue).toInt()
                    if (dDue in invDays) {
                        val key = "inv_${invId}_due_$dDue"
                        if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                            NotificationHelper.notifyInvestmentAlert(ctx, invId, name, dDue, nextDue, isMaturity = false)
                            NotificationHelper.markSent(ctx, key, todayStr)
                        }
                    }
                }
                val maturity = doc.getString("maturityDate") ?: ""
                if (maturity.isNotBlank()) {
                    val dMat = WarrantyVaultHelper.daysUntilExpiry(maturity).toInt()
                    if (dMat in invDays) {
                        val key = "inv_${invId}_mat_$dMat"
                        if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                            NotificationHelper.notifyInvestmentAlert(ctx, invId, name, dMat, maturity, isMaturity = true)
                            NotificationHelper.markSent(ctx, key, todayStr)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("RecurringAlertsWorker", "Investments check skipped: ${e.message}")
        }

        // 10. Credit Card Bills safety-net check (7d, 3d, 1d, 0d)
        try {
            val ccSnap = userRef.collection("credit_card_bills").get().await()
            val ccDays = setOf(7, 3, 1, 0)
            for (doc in ccSnap.documents) {
                val billId = doc.getString("id") ?: doc.id
                val cardName = doc.getString("cardName") ?: continue
                val last4 = doc.getString("last4Digits") ?: ""
                val dueDate = doc.getString("dueDate") ?: continue
                val billAmount = (doc.get("billAmount") as? Number)?.toDouble() ?: 0.0
                val dLeft = WarrantyVaultHelper.daysUntilExpiry(dueDate).toInt()
                if (dLeft in ccDays) {
                    val key = "cc_${billId}_$dLeft"
                    if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                        NotificationHelper.notifyCreditCardDue(ctx, billId, cardName, last4, dLeft, dueDate, billAmount)
                        NotificationHelper.markSent(ctx, key, todayStr)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("RecurringAlertsWorker", "Credit card bills check skipped: ${e.message}")
        }

        // 11. Vehicle & Document Expiry safety-net check (15d, 7d, 3d, 1d, 0d)
        try {
            val vSnap = userRef.collection("vehicle_docs").get().await()
            val vDays = setOf(15, 7, 3, 1, 0)
            for (doc in vSnap.documents) {
                val docId = doc.getString("id") ?: doc.id
                val title = doc.getString("title") ?: continue
                val docType = doc.getString("docType") ?: "Document"
                val expDate = doc.getString("expiryDate") ?: continue
                val dLeft = WarrantyVaultHelper.daysUntilExpiry(expDate).toInt()
                if (dLeft in vDays) {
                    val key = "vdoc_${docId}_$dLeft"
                    if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                        NotificationHelper.notifyVehicleDocExpiry(ctx, docId, title, docType, dLeft, expDate)
                        NotificationHelper.markSent(ctx, key, todayStr)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("RecurringAlertsWorker", "Vehicle docs check skipped: ${e.message}")
        }

        return Result.success()
    }
}

class WarrantyExpiryReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val warrantyId = inputData.getString(ExpenseWorkScheduler.KEY_WARRANTY_ID) ?: return Result.success()
        val productName = inputData.getString(ExpenseWorkScheduler.KEY_PRODUCT_NAME) ?: return Result.success()
        val daysBefore = inputData.getInt(ExpenseWorkScheduler.KEY_DAYS_BEFORE, 0)
        val expiryDate = inputData.getString(ExpenseWorkScheduler.KEY_EXPIRY_DATE) ?: ""

        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val markerKey = "war_${warrantyId}_$daysBefore"
        if (!NotificationHelper.hasSentMarker(ctx, markerKey, todayStr)) {
            NotificationHelper.notifyWarrantyExpiry(
                context = ctx,
                warrantyId = warrantyId,
                productName = productName,
                daysBefore = daysBefore,
                expiryDate = expiryDate
            )
            NotificationHelper.markSent(ctx, markerKey, todayStr)
        }
        return Result.success()
    }
}

class SmartFolderReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val kind = inputData.getString(ExpenseWorkScheduler.KEY_SF_KIND) ?: return Result.success()
        val itemId = inputData.getString(ExpenseWorkScheduler.KEY_SF_ITEM_ID) ?: return Result.success()
        val title = inputData.getString(ExpenseWorkScheduler.KEY_SF_TITLE) ?: return Result.success()
        val subText = inputData.getString(ExpenseWorkScheduler.KEY_SF_SUBTEXT) ?: ""
        val targetDate = inputData.getString(ExpenseWorkScheduler.KEY_SF_DATE) ?: ""
        val daysBefore = inputData.getInt(ExpenseWorkScheduler.KEY_SF_DAYS_BEFORE, 0)
        val amount = inputData.getDouble(ExpenseWorkScheduler.KEY_SF_AMOUNT, 0.0)

        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        when (kind) {
            ExpenseWorkScheduler.KIND_INVESTMENT_DUE -> {
                val key = "inv_${itemId}_due_$daysBefore"
                if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                    NotificationHelper.notifyInvestmentAlert(ctx, itemId, title, daysBefore, targetDate, isMaturity = false)
                    NotificationHelper.markSent(ctx, key, todayStr)
                }
            }
            ExpenseWorkScheduler.KIND_INVESTMENT_MATURITY -> {
                val key = "inv_${itemId}_mat_$daysBefore"
                if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                    NotificationHelper.notifyInvestmentAlert(ctx, itemId, title, daysBefore, targetDate, isMaturity = true)
                    NotificationHelper.markSent(ctx, key, todayStr)
                }
            }
            ExpenseWorkScheduler.KIND_CREDIT_CARD -> {
                val key = "cc_${itemId}_$daysBefore"
                if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                    NotificationHelper.notifyCreditCardDue(ctx, itemId, title, subText, daysBefore, targetDate, amount)
                    NotificationHelper.markSent(ctx, key, todayStr)
                }
            }
            ExpenseWorkScheduler.KIND_VEHICLE_DOC -> {
                val key = "vdoc_${itemId}_$daysBefore"
                if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                    NotificationHelper.notifyVehicleDocExpiry(ctx, itemId, title, subText.ifBlank { "Document" }, daysBefore, targetDate)
                    NotificationHelper.markSent(ctx, key, todayStr)
                }
            }
        }
        return Result.success()
    }
}

class FamilyInviteCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        NotificationHelper.ensureChannels(ctx)
        if (!StartupSafety.ensureFirebaseInitialized(ctx)) return Result.success()
        val user = AuthManager.getCurrentUserSafely(ctx) ?: return Result.success()
        val emailLower = user.email?.trim()?.lowercase(Locale.US).orEmpty()
        if (emailLower.isBlank()) return Result.success()
        val db = StartupSafety.getConfiguredFirestore(ctx) ?: return Result.retry()

        return try {
            val snap = db.collection("family_invites")
                .whereEqualTo("toEmail", emailLower)
                .whereEqualTo("status", "PENDING")
                .get()
                .await()
            for (doc in snap.documents) {
                val inviteId = doc.getString("inviteId")?.takeIf { it.isNotBlank() } ?: doc.id
                val fromName = doc.getString("fromName")?.takeIf { it.isNotBlank() } ?: "Family Member"
                val groupName = doc.getString("groupName")?.takeIf { it.isNotBlank() } ?: "Family Group"
                val inviteCode = doc.getString("inviteCode").orEmpty()
                NotificationHelper.notifyFamilyInvite(
                    context = ctx,
                    fromName = fromName,
                    groupName = groupName,
                    inviteCode = inviteCode,
                    inviteId = inviteId
                )
            }
            Result.success()
        } catch (e: Exception) {
            Log.w("FamilyInviteWorker", "Background invite check skipped: ${e.message}")
            Result.success()
        }
    }
}

object ExpenseWorkScheduler {
    private const val PERIODIC_WORK_NAME = "expensepro_recurring_and_alerts_periodic"
    private const val FAMILY_INVITE_WORK_NAME = "expensepro_family_invite_check_periodic"
    private const val IMMEDIATE_WORK_NAME = "expensepro_recurring_and_alerts_now"

    const val KEY_WARRANTY_ID = "warranty_id"
    const val KEY_PRODUCT_NAME = "warranty_product_name"
    const val KEY_DAYS_BEFORE = "warranty_days_before"
    const val KEY_EXPIRY_DATE = "warranty_expiry_date"

    const val KEY_SF_KIND = "sf_kind"
    const val KEY_SF_ITEM_ID = "sf_item_id"
    const val KEY_SF_TITLE = "sf_title"
    const val KEY_SF_SUBTEXT = "sf_subtext"
    const val KEY_SF_DATE = "sf_date"
    const val KEY_SF_DAYS_BEFORE = "sf_days_before"
    const val KEY_SF_AMOUNT = "sf_amount"

    const val KIND_INVESTMENT_DUE = "investment_due"
    const val KIND_INVESTMENT_MATURITY = "investment_maturity"
    const val KIND_CREDIT_CARD = "credit_card"
    const val KIND_VEHICLE_DOC = "vehicle_doc"

    private val WARRANTY_REMINDER_OFFSETS_DAYS = listOf(15, 7, 1, 0)
    private val INVESTMENT_REMINDER_OFFSETS_DAYS = listOf(15, 7, 3, 1, 0)
    private val CREDIT_CARD_REMINDER_OFFSETS_DAYS = listOf(7, 3, 1, 0)
    private val VEHICLE_DOC_REMINDER_OFFSETS_DAYS = listOf(15, 7, 3, 1, 0)

    private fun warrantyWorkTag(warrantyId: String): String = "warranty_reminder_$warrantyId"
    private fun investmentWorkTag(id: String): String = "investment_reminder_$id"
    private fun creditCardWorkTag(id: String): String = "credit_card_reminder_$id"
    private fun vehicleDocWorkTag(id: String): String = "vehicle_doc_reminder_$id"

    fun scheduleWarrantyReminders(context: Context, item: WarrantyItem) {
        try {
            val appCtx = context.applicationContext ?: context
            cancelWarrantyReminders(appCtx, item.id)

            val expiryCal = WarrantyVaultHelper.parseIsoToCalendar(item.expiryDate) ?: return
            NotificationHelper.ensureChannels(appCtx)
            val nowMs = System.currentTimeMillis()
            val workManager = WorkManager.getInstance(appCtx)
            val tag = warrantyWorkTag(item.id)

            WARRANTY_REMINDER_OFFSETS_DAYS.forEach { daysBefore ->
                val triggerCal = (expiryCal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, -daysBefore)
                    set(Calendar.HOUR_OF_DAY, 9)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val delayMs = triggerCal.timeInMillis - nowMs
                if (delayMs > 0L) {
                    val data = workDataOf(
                        KEY_WARRANTY_ID to item.id,
                        KEY_PRODUCT_NAME to item.productName,
                        KEY_DAYS_BEFORE to daysBefore,
                        KEY_EXPIRY_DATE to item.expiryDate
                    )
                    val request = OneTimeWorkRequestBuilder<WarrantyExpiryReminderWorker>()
                        .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                        .setInputData(data)
                        .addTag(tag)
                        .build()
                    workManager.enqueueUniqueWork(
                        "warranty_rem_${item.id}_${daysBefore}d",
                        ExistingWorkPolicy.REPLACE,
                        request
                    )
                }
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not schedule warranty reminders", t)
        }
    }

    fun cancelWarrantyReminders(context: Context, warrantyId: String) {
        try {
            val appCtx = context.applicationContext ?: context
            WorkManager.getInstance(appCtx).cancelAllWorkByTag(warrantyWorkTag(warrantyId))
            NotificationHelper.cancelWarrantyReminderNotifications(appCtx, warrantyId)
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not cancel warranty reminders", t)
        }
    }

    private fun enqueueDateOffsets(
        appCtx: Context,
        kind: String,
        itemId: String,
        title: String,
        subText: String,
        targetIsoDate: String,
        amount: Double,
        offsetsDays: List<Int>,
        workTag: String,
        uniquePrefix: String
    ) {
        val targetCal = WarrantyVaultHelper.parseIsoToCalendar(targetIsoDate) ?: return
        NotificationHelper.ensureChannels(appCtx)
        val nowMs = System.currentTimeMillis()
        val wm = WorkManager.getInstance(appCtx)

        offsetsDays.forEach { daysBefore ->
            val triggerCal = (targetCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -daysBefore)
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val delayMs = triggerCal.timeInMillis - nowMs
            if (delayMs > 0L) {
                val data = workDataOf(
                    KEY_SF_KIND to kind,
                    KEY_SF_ITEM_ID to itemId,
                    KEY_SF_TITLE to title,
                    KEY_SF_SUBTEXT to subText,
                    KEY_SF_DATE to targetIsoDate,
                    KEY_SF_DAYS_BEFORE to daysBefore,
                    KEY_SF_AMOUNT to amount
                )
                val req = OneTimeWorkRequestBuilder<SmartFolderReminderWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .setInputData(data)
                    .addTag(workTag)
                    .build()
                wm.enqueueUniqueWork(
                    "${uniquePrefix}_${itemId}_${daysBefore}d",
                    ExistingWorkPolicy.REPLACE,
                    req
                )
            }
        }
    }

    fun scheduleInvestmentReminders(context: Context, item: InvestmentItem) {
        try {
            val appCtx = context.applicationContext ?: context
            cancelInvestmentReminders(appCtx, item.id)
            val tag = investmentWorkTag(item.id)
            if (item.nextDueDate.isNotBlank()) {
                enqueueDateOffsets(
                    appCtx = appCtx,
                    kind = KIND_INVESTMENT_DUE,
                    itemId = item.id,
                    title = item.name,
                    subText = item.type,
                    targetIsoDate = item.nextDueDate,
                    amount = item.principalAmount,
                    offsetsDays = INVESTMENT_REMINDER_OFFSETS_DAYS,
                    workTag = tag,
                    uniquePrefix = "inv_due"
                )
            }
            if (item.maturityDate.isNotBlank()) {
                enqueueDateOffsets(
                    appCtx = appCtx,
                    kind = KIND_INVESTMENT_MATURITY,
                    itemId = item.id,
                    title = item.name,
                    subText = item.type,
                    targetIsoDate = item.maturityDate,
                    amount = item.principalAmount,
                    offsetsDays = INVESTMENT_REMINDER_OFFSETS_DAYS,
                    workTag = tag,
                    uniquePrefix = "inv_mat"
                )
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not schedule investment reminders", t)
        }
    }

    fun cancelInvestmentReminders(context: Context, investmentId: String) {
        try {
            val appCtx = context.applicationContext ?: context
            WorkManager.getInstance(appCtx).cancelAllWorkByTag(investmentWorkTag(investmentId))
            NotificationHelper.cancelInvestmentNotifications(appCtx, investmentId)
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not cancel investment reminders", t)
        }
    }

    fun scheduleCreditCardReminders(context: Context, bill: CreditCardBill) {
        try {
            val appCtx = context.applicationContext ?: context
            cancelCreditCardReminders(appCtx, bill.id)
            if (bill.dueDate.isNotBlank()) {
                enqueueDateOffsets(
                    appCtx = appCtx,
                    kind = KIND_CREDIT_CARD,
                    itemId = bill.id,
                    title = bill.cardName,
                    subText = bill.last4Digits,
                    targetIsoDate = bill.dueDate,
                    amount = bill.billAmount,
                    offsetsDays = CREDIT_CARD_REMINDER_OFFSETS_DAYS,
                    workTag = creditCardWorkTag(bill.id),
                    uniquePrefix = "cc_due"
                )
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not schedule credit card reminders", t)
        }
    }

    fun cancelCreditCardReminders(context: Context, billId: String) {
        try {
            val appCtx = context.applicationContext ?: context
            WorkManager.getInstance(appCtx).cancelAllWorkByTag(creditCardWorkTag(billId))
            NotificationHelper.cancelCreditCardNotifications(appCtx, billId)
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not cancel credit card reminders", t)
        }
    }

    fun scheduleVehicleDocReminders(context: Context, doc: VehicleDocument) {
        try {
            val appCtx = context.applicationContext ?: context
            cancelVehicleDocReminders(appCtx, doc.id)
            if (doc.expiryDate.isNotBlank()) {
                enqueueDateOffsets(
                    appCtx = appCtx,
                    kind = KIND_VEHICLE_DOC,
                    itemId = doc.id,
                    title = doc.title,
                    subText = doc.docType,
                    targetIsoDate = doc.expiryDate,
                    amount = 0.0,
                    offsetsDays = VEHICLE_DOC_REMINDER_OFFSETS_DAYS,
                    workTag = vehicleDocWorkTag(doc.id),
                    uniquePrefix = "vdoc_exp"
                )
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not schedule vehicle doc reminders", t)
        }
    }

    fun cancelVehicleDocReminders(context: Context, docId: String) {
        try {
            val appCtx = context.applicationContext ?: context
            WorkManager.getInstance(appCtx).cancelAllWorkByTag(vehicleDocWorkTag(docId))
            NotificationHelper.cancelVehicleDocNotifications(appCtx, docId)
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not cancel vehicle doc reminders", t)
        }
    }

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

            val familyInviteConstraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val familyInviteRequest = PeriodicWorkRequestBuilder<FamilyInviteCheckWorker>(
                15, TimeUnit.MINUTES
            )
                .setConstraints(familyInviteConstraints)
                .build()
            WorkManager.getInstance(appCtx).enqueueUniquePeriodicWork(
                FAMILY_INVITE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                familyInviteRequest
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
