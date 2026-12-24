package com.rahuldevmurari.expensepro.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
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
import com.google.firebase.firestore.FieldValue
import com.rahuldevmurari.expensepro.auth.AuthManager
import com.rahuldevmurari.expensepro.data.model.AdminConfig
import com.rahuldevmurari.expensepro.data.model.CreditCardBill
import com.rahuldevmurari.expensepro.data.model.InvestmentItem
import com.rahuldevmurari.expensepro.data.model.LoanEntity
import com.rahuldevmurari.expensepro.data.model.RecurringEntry
import com.rahuldevmurari.expensepro.data.model.SubscriptionEntity
import com.rahuldevmurari.expensepro.data.model.UdhaarEntry
import com.rahuldevmurari.expensepro.data.model.UpcomingEntity
import com.rahuldevmurari.expensepro.data.model.VehicleDocument
import com.rahuldevmurari.expensepro.data.model.WarrantyItem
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
                        NotificationHelper.notifyRecurringPosted(ctx, title, amount, type, recId = recId, ym = currentYm)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("RecurringAlertsWorker", "Recurring check skipped: ${e.message}")
        }

        // 2. Udhaar 7d+ / 15d+ Overdue daily safety-net alert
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

        // 3. Upcoming Bills, Subscriptions & Loans safety-net check
        try {
            val upSnap = userRef.collection("upcoming_payments").get().await()
            for (doc in upSnap.documents) {
                val status = doc.getString("status") ?: "Pending"
                val reminderEnabled = doc.getBoolean("reminderEnabled") ?: true
                if (!reminderEnabled || status.equals("Paid", ignoreCase = true)) continue
                val dueStr = doc.getString("dueDate") ?: continue
                val daysLeft = WarrantyVaultHelper.daysUntilExpiry(dueStr).toInt()
                if (daysLeft == 0 || daysLeft == 1 || daysLeft == 3 || daysLeft == 7) {
                    val itemId = doc.getString("id") ?: doc.id
                    val key = "${ReminderAlarmReceiver.MODULE_UPCOMING}_custom_${itemId}_${dueStr}_$daysLeft"
                    if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                        val title = doc.getString("desc") ?: doc.getString("description") ?: "Upcoming Bill"
                        val amt = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                        val dir = doc.getString("direction") ?: if (status.equals("Expected", ignoreCase = true)) "Incoming" else "Payable"
                        NotificationHelper.notifyUpcomingDue(
                            context = ctx,
                            title = title,
                            amount = amt,
                            daysLeft = daysLeft,
                            itemId = itemId,
                            dueDate = dueStr,
                            sourceModule = "custom",
                            openScreen = "upcoming",
                            isIncoming = dir.equals("Incoming", ignoreCase = true)
                        )
                        NotificationHelper.markSent(ctx, key, todayStr)
                    }
                }
            }

            val subSnap = userRef.collection("subscriptions").get().await()
            for (doc in subSnap.documents) {
                val endStr = doc.getString("endDate") ?: continue
                val daysLeft = WarrantyVaultHelper.daysUntilExpiry(endStr).toInt()
                val reminderEnabled = doc.getBoolean("reminder") ?: true
                if (!reminderEnabled) continue
                if (daysLeft == 0 || daysLeft == 1 || daysLeft == 3 || daysLeft == 7) {
                    val subId = doc.getString("id") ?: doc.id
                    val key = "${ReminderAlarmReceiver.MODULE_SUBSCRIPTION}_${subId}_$daysLeft"
                    if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                        val name = doc.getString("name") ?: "Subscription"
                        val amt = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                        NotificationHelper.notifySubscriptionRenewal(ctx, subId, name, amt, daysLeft, endStr)
                        NotificationHelper.markSent(ctx, key, todayStr)
                    }
                }
            }

            val loanSnap = userRef.collection("loans").get().await()
            for (doc in loanSnap.documents) {
                val reminderEnabled = doc.getBoolean("reminderEnabled") ?: true
                if (!reminderEnabled) continue
                val totalAmt = (doc.get("totalAmount") ?: doc.get("amount") as? Number)?.let { (it as? Number)?.toDouble() } ?: 0.0
                val remPrincipal = (doc.get("remainingPrincipal") as? Number)?.toDouble() ?: totalAmt
                val tenure = (doc.get("tenureMonths") as? Number)?.toInt() ?: 12
                val paidEmis = (doc.get("paidEmis") as? Number)?.toInt() ?: 0
                val closed = (tenure > 0 && paidEmis >= tenure && remPrincipal <= 1.0) || (remPrincipal <= 0.01 && paidEmis > 0)
                if (closed) continue
                val startStr = doc.getString("startDate") ?: ""
                val nextDueStr = doc.getString("nextDueDate").orEmpty().ifBlank {
                    ExpenseWorkScheduler.nextMonthlyOccurrenceIso(startStr).orEmpty()
                }
                if (nextDueStr.isBlank()) continue
                val daysLeft = WarrantyVaultHelper.daysUntilExpiry(nextDueStr).toInt()
                if (daysLeft in ExpenseWorkScheduler.LOAN_REMINDER_OFFSETS_DAYS) {
                    val loanId = doc.getString("id") ?: doc.id
                    val key = "${ReminderAlarmReceiver.MODULE_LOAN}_loan_${loanId}_${nextDueStr}_$daysLeft"
                    if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                        val name = doc.getString("name") ?: "Loan"
                        val bankName = doc.getString("bankName").orEmpty()
                        val emi = ((doc.get("monthlyEmi") ?: doc.get("emi")) as? Number)?.toDouble() ?: 0.0
                        if (emi > 0.0) {
                            NotificationHelper.notifyLoanEmiDue(ctx, loanId, name, emi, daysLeft, nextDueStr, bankName)
                            NotificationHelper.markSent(ctx, key, todayStr)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("RecurringAlertsWorker", "Upcoming/sub/loan check skipped: ${e.message}")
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
                    val markerKey = "${ReminderAlarmReceiver.MODULE_WARRANTY}_${warId}_$daysLeft"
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
                        val key = "${ReminderAlarmReceiver.MODULE_INV_DUE}_${invId}_$dDue"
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
                        val key = "${ReminderAlarmReceiver.MODULE_INV_MAT}_${invId}_$dMat"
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
                    val key = "${ReminderAlarmReceiver.MODULE_CREDIT_CARD}_${billId}_$dLeft"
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
                    val key = "${ReminderAlarmReceiver.MODULE_VEHICLE_DOC}_${docId}_$dLeft"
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

/**
 * Reads ALL active reminders from Firestore/offline cache and reschedules every
 * upcoming AlarmManager trigger cleanly (skipping past dates).
 */
class RescheduleAllRemindersWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        NotificationHelper.ensureChannels(ctx)
        if (!StartupSafety.ensureFirebaseInitialized(ctx)) return Result.success()
        val uid = AuthManager.getCurrentUserSafely(ctx)?.uid ?: return Result.success()
        val db = StartupSafety.getConfiguredFirestore(ctx) ?: return Result.retry()
        val userRef = db.collection("users").document(uid)

        try {
            val snap = userRef.collection("warranty_vault").get().await()
            for (doc in snap.documents) {
                val id = doc.getString("id") ?: doc.id
                val name = doc.getString("productName") ?: continue
                val exp = doc.getString("expiryDate") ?: continue
                val purchaseDate = doc.getString("purchaseDate").orEmpty()
                ExpenseWorkScheduler.scheduleWarrantyReminders(
                    ctx,
                    WarrantyItem(id = id, productName = name, purchaseDate = purchaseDate, expiryDate = exp)
                )
            }
        } catch (_: Exception) {
        }

        try {
            val snap = userRef.collection("investments").get().await()
            for (doc in snap.documents) {
                val id = doc.getString("id") ?: doc.id
                val name = doc.getString("name") ?: continue
                val type = doc.getString("type") ?: "Investment"
                val principal = (doc.get("principalAmount") as? Number)?.toDouble() ?: 0.0
                val startDate = doc.getString("startDate").orEmpty()
                val nextDue = doc.getString("nextDueDate").orEmpty()
                val mat = doc.getString("maturityDate").orEmpty()
                if (nextDue.isNotBlank() || mat.isNotBlank()) {
                    ExpenseWorkScheduler.scheduleInvestmentReminders(
                        ctx,
                        InvestmentItem(
                            id = id,
                            name = name,
                            type = type,
                            principalAmount = principal,
                            startDate = startDate,
                            nextDueDate = nextDue,
                            maturityDate = mat
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }

        try {
            val snap = userRef.collection("credit_card_bills").get().await()
            for (doc in snap.documents) {
                val id = doc.getString("id") ?: doc.id
                val name = doc.getString("cardName") ?: continue
                val last4 = doc.getString("last4Digits").orEmpty()
                val due = doc.getString("dueDate") ?: continue
                val amt = (doc.get("billAmount") as? Number)?.toDouble() ?: 0.0
                ExpenseWorkScheduler.scheduleCreditCardReminders(
                    ctx,
                    CreditCardBill(
                        id = id,
                        cardName = name,
                        last4Digits = last4,
                        dueDate = due,
                        billAmount = amt
                    )
                )
            }
        } catch (_: Exception) {
        }

        try {
            val snap = userRef.collection("vehicle_docs").get().await()
            for (doc in snap.documents) {
                val id = doc.getString("id") ?: doc.id
                val title = doc.getString("title") ?: continue
                val docType = doc.getString("docType") ?: "Document"
                val exp = doc.getString("expiryDate") ?: continue
                ExpenseWorkScheduler.scheduleVehicleDocReminders(
                    ctx,
                    VehicleDocument(id = id, title = title, docType = docType, expiryDate = exp)
                )
            }
        } catch (_: Exception) {
        }

        try {
            val snap = userRef.collection("subscriptions").get().await()
            for (doc in snap.documents) {
                val id = doc.getString("id") ?: doc.id
                val name = doc.getString("name") ?: continue
                val endDate = doc.getString("endDate") ?: continue
                val amt = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                val cycle = ((doc.get("billingCycleMonths") ?: doc.get("cycleMonths")) as? Number)?.toInt() ?: 1
                val label = doc.getString("cycleLabel") ?: "Monthly"
                val start = doc.getString("startDate").orEmpty()
                val reminder = doc.getBoolean("reminder") ?: true
                ExpenseWorkScheduler.scheduleSubscriptionReminders(
                    ctx,
                    SubscriptionEntity(
                        id = id,
                        name = name,
                        amount = amt,
                        cycleMonths = cycle,
                        cycleLabel = label,
                        startDate = start,
                        endDate = endDate,
                        reminder = reminder
                    )
                )
            }
        } catch (_: Exception) {
        }

        try {
            val snap = userRef.collection("upcoming_payments").get().await()
            for (doc in snap.documents) {
                val id = doc.getString("id") ?: doc.id
                val desc = doc.getString("desc") ?: doc.getString("description") ?: continue
                val amt = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                val due = doc.getString("dueDate") ?: continue
                val status = doc.getString("status") ?: "Pending"
                val dir = doc.getString("direction").orEmpty().ifBlank {
                    if (status.equals("Expected", ignoreCase = true)) "Incoming" else "Payable"
                }
                val remEnabled = doc.getBoolean("reminderEnabled") ?: true
                ExpenseWorkScheduler.scheduleUpcomingReminders(
                    ctx,
                    UpcomingEntity(
                        id = id,
                        desc = desc,
                        amount = amt,
                        dueDate = due,
                        status = status,
                        category = doc.getString("category").orEmpty().ifBlank { "Bill" },
                        account = doc.getString("account").orEmpty().ifBlank { "Bank" },
                        frequency = doc.getString("frequency").orEmpty().ifBlank { "One-Time" },
                        direction = dir,
                        notes = doc.getString("notes").orEmpty(),
                        reminderEnabled = remEnabled
                    )
                )
            }
        } catch (_: Exception) {
        }

        try {
            val snap = userRef.collection("recurring_entries").get().await()
            for (doc in snap.documents) {
                val id = doc.getString("id") ?: doc.id
                val title = doc.getString("title") ?: continue
                val amt = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                val type = doc.getString("type") ?: "Expense"
                val cat = doc.getString("category").orEmpty()
                val acc = doc.getString("account") ?: "Bank"
                val day = (doc.get("dayOfMonth") as? Number)?.toInt() ?: 1
                val lastPosted = doc.getString("lastPostedMonth").orEmpty()
                val active = doc.getBoolean("isActive") ?: true
                ExpenseWorkScheduler.scheduleRecurringReminder(
                    ctx,
                    RecurringEntry(
                        id = id,
                        title = title,
                        amount = amt,
                        type = type,
                        category = cat,
                        account = acc,
                        dayOfMonth = day,
                        lastPostedMonth = lastPosted,
                        isActive = active
                    )
                )
            }
        } catch (_: Exception) {
        }

        try {
            val snap = userRef.collection("udhaar_entries").get().await()
            for (doc in snap.documents) {
                val id = doc.getString("id") ?: doc.id
                val person = doc.getString("personName") ?: continue
                val amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                val paid = (doc.get("paidAmount") as? Number)?.toDouble() ?: 0.0
                val rem = ((doc.get("remainingAmount") as? Number)?.toDouble() ?: (amount - paid)).coerceAtLeast(0.0)
                val date = doc.getString("date") ?: continue
                val settled = doc.getBoolean("isSettled") ?: false
                ExpenseWorkScheduler.scheduleUdhaarReminders(
                    ctx,
                    UdhaarEntry(
                        id = id,
                        personName = person,
                        phone = doc.getString("phone").orEmpty(),
                        amount = amount,
                        type = doc.getString("type") ?: "GAVE",
                        note = doc.getString("note").orEmpty(),
                        date = date,
                        isSettled = settled,
                        paidAmount = paid,
                        remainingAmount = rem
                    )
                )
            }
        } catch (_: Exception) {
        }

        try {
            val snap = userRef.collection("loans").get().await()
            for (doc in snap.documents) {
                val id = doc.getString("id") ?: doc.id
                val name = doc.getString("name") ?: continue
                val type = doc.getString("type") ?: "Loan"
                val amt = ((doc.get("totalAmount") ?: doc.get("amount")) as? Number)?.toDouble() ?: 0.0
                val remPrincipal = (doc.get("remainingPrincipal") as? Number)?.toDouble() ?: amt
                val emi = ((doc.get("monthlyEmi") ?: doc.get("emi")) as? Number)?.toDouble() ?: 0.0
                val tenure = (doc.get("tenureMonths") as? Number)?.toInt() ?: 12
                val paidEmis = (doc.get("paidEmis") as? Number)?.toInt() ?: 0
                val start = doc.getString("startDate") ?: ""
                val nextDue = doc.getString("nextDueDate").orEmpty().ifBlank { start }
                if (nextDue.isBlank()) continue
                val dueDay = (doc.get("emiDueDay") as? Number)?.toInt()
                    ?: MoneyAndDateUtils.extractDayOfMonth(nextDue) ?: 1
                ExpenseWorkScheduler.scheduleLoanEmiReminders(
                    ctx,
                    LoanEntity(
                        id = id,
                        name = name,
                        type = type,
                        amount = amt,
                        emi = emi,
                        tenureMonths = tenure,
                        startDate = start.ifBlank { nextDue },
                        bankName = doc.getString("bankName").orEmpty(),
                        loanAccountNumber = doc.getString("loanAccountNumber").orEmpty(),
                        remainingPrincipal = remPrincipal.coerceAtLeast(0.0),
                        interestRatePercent = (doc.get("interestRatePercent") as? Number)?.toDouble() ?: 0.0,
                        paidEmis = paidEmis,
                        emiDueDay = dueDay.coerceIn(1, 31),
                        nextDueDate = nextDue,
                        paymentAccount = doc.getString("paymentAccount").orEmpty().ifBlank { "Bank" },
                        reminderEnabled = doc.getBoolean("reminderEnabled") ?: true,
                        autoAdvanceMonthly = doc.getBoolean("autoAdvanceMonthly") ?: true,
                        notes = doc.getString("notes").orEmpty()
                    )
                )
            }
        } catch (_: Exception) {
        }

        val nowMs = System.currentTimeMillis()
        val isoSdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fun isoTo9Am(iso: String): Long = runCatching {
            val d = isoSdf.parse(iso) ?: return@runCatching 0L
            Calendar.getInstance().apply {
                time = d
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }.getOrDefault(0L)

        // Reschedule pending Refund Watchlist alerts (7, 3, 1, 0 days)
        try {
            val snap = userRef.collection("refund_watchlist").get().await()
            for (doc in snap.documents) {
                val id = doc.getString("id") ?: doc.id
                val status = doc.getString("status") ?: "Pending"
                val enabled = doc.getBoolean("reminderEnabled") ?: true
                val expectedDate = doc.getString("expectedRefundDate").orEmpty()
                if (status != "Pending" || !enabled || expectedDate.isBlank()) continue
                val title = doc.getString("title") ?: "Refund"
                val platform = doc.getString("platformOrMerchant").orEmpty()
                val amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                ExpenseWorkScheduler.scheduleUnifiedUpcomingReminder(
                    context = ctx,
                    sourceModule = "refund_watchlist",
                    itemId = id,
                    title = title,
                    subText = platform,
                    dueDateIso = expectedDate,
                    amount = amount,
                    openScreen = "refund_watchlist",
                    isIncoming = true
                )
            }
        } catch (_: Exception) {
        }

        // Reschedule pending Byaj / Interest Ledger alerts (7, 3, 1, 0 days)
        try {
            val snap = userRef.collection("byaj_ledger").get().await()
            for (doc in snap.documents) {
                val id = doc.getString("id") ?: doc.id
                val enabled = doc.getBoolean("reminderEnabled") ?: false
                val dueDate = doc.getString("dueDate").orEmpty()
                if (!enabled || dueDate.isBlank()) continue
                val person = doc.getString("personName") ?: "Contact"
                val direction = doc.getString("direction") ?: "GIVEN"
                val principal = (doc.get("principalAmount") as? Number)?.toDouble() ?: 0.0
                ExpenseWorkScheduler.scheduleUnifiedUpcomingReminder(
                    context = ctx,
                    sourceModule = "byaj_ledger",
                    itemId = id,
                    title = "Byaj: $person",
                    subText = if (direction == "GIVEN") "Receivable" else "Payable",
                    dueDateIso = dueDate,
                    amount = principal,
                    openScreen = "byaj_ledger",
                    isIncoming = direction == "GIVEN"
                )
            }
        } catch (_: Exception) {
        }

        // Reschedule Sinking Fund upcoming targets (7, 3, 1, 0 days)
        try {
            val snap = userRef.collection("sinking_funds").get().await()
            for (doc in snap.documents) {
                val id = doc.getString("id") ?: doc.id
                val title = doc.getString("title") ?: continue
                val dueDate = doc.getString("nextDueDate").orEmpty()
                if (dueDate.isBlank()) continue
                val targetAmt = (doc.get("targetAmount") as? Number)?.toDouble() ?: 0.0
                val alreadySaved = (doc.get("alreadySaved") as? Number)?.toDouble() ?: 0.0
                val remaining = (targetAmt - alreadySaved).coerceAtLeast(0.0)
                if (remaining <= 0.0) continue
                ExpenseWorkScheduler.scheduleUnifiedUpcomingReminder(
                    context = ctx,
                    sourceModule = "sinking_fund",
                    itemId = id,
                    title = title,
                    subText = doc.getString("category").orEmpty().ifBlank { "Sinking Fund" },
                    dueDateIso = dueDate,
                    amount = remaining,
                    openScreen = "sinking_funds",
                    isIncoming = false
                )
            }
        } catch (_: Exception) {
        }

        // Reschedule pending Medical Claim follow-up alerts
        try {
            val snap = userRef.collection("medical_bills").get().await()
            for (doc in snap.documents) {
                val id = doc.getString("id") ?: doc.id
                val hasClaim = doc.getBoolean("hasInsuranceClaim") ?: false
                val enabled = doc.getBoolean("reminderEnabled") ?: false
                val status = doc.getString("claimStatus") ?: "Draft"
                val followUpDate = doc.getString("followUpDate").orEmpty()
                if (!hasClaim || !enabled || followUpDate.isBlank()) continue
                if (status == "Settled" || status == "Rejected") continue
                val triggerMs = isoTo9Am(followUpDate)
                if (triggerMs <= nowMs) continue
                val member = doc.getString("memberName") ?: "Family"
                val insurer = doc.getString("insurerName").orEmpty()
                val claimId = doc.getString("claimId").orEmpty()
                val amount = (doc.get("claimedAmount") as? Number)?.toDouble()
                    ?.takeIf { it > 0.0 }
                    ?: (doc.get("totalAmount") as? Number)?.toDouble()
                    ?: 0.0
                ExpenseWorkScheduler.scheduleExactAlarm(
                    context = ctx,
                    triggerAtMs = triggerMs,
                    module = "medical_bills",
                    itemId = id,
                    offsetDay = 0,
                    title = "Medical Claim Follow-up: $member",
                    subText = listOfNotNull(insurer.takeIf { it.isNotBlank() }, claimId.takeIf { it.isNotBlank() }, status).joinToString(" • "),
                    targetDate = followUpDate,
                    amount = amount
                )
            }
        } catch (_: Exception) {
        }

        return Result.success()
    }
}

// Kept as safe no-op compatibility workers in case any pre-4.1 enqueued WorkManager job wakes up.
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
        val markerKey = "${ReminderAlarmReceiver.MODULE_WARRANTY}_${warrantyId}_$daysBefore"
        if (!NotificationHelper.hasSentMarker(ctx, markerKey, todayStr)) {
            NotificationHelper.notifyWarrantyExpiry(ctx, warrantyId, productName, daysBefore, expiryDate)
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
                val key = "${ReminderAlarmReceiver.MODULE_INV_DUE}_${itemId}_$daysBefore"
                if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                    NotificationHelper.notifyInvestmentAlert(ctx, itemId, title, daysBefore, targetDate, isMaturity = false)
                    NotificationHelper.markSent(ctx, key, todayStr)
                }
            }
            ExpenseWorkScheduler.KIND_INVESTMENT_MATURITY -> {
                val key = "${ReminderAlarmReceiver.MODULE_INV_MAT}_${itemId}_$daysBefore"
                if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                    NotificationHelper.notifyInvestmentAlert(ctx, itemId, title, daysBefore, targetDate, isMaturity = true)
                    NotificationHelper.markSent(ctx, key, todayStr)
                }
            }
            ExpenseWorkScheduler.KIND_CREDIT_CARD -> {
                val key = "${ReminderAlarmReceiver.MODULE_CREDIT_CARD}_${itemId}_$daysBefore"
                if (!NotificationHelper.hasSentMarker(ctx, key, todayStr)) {
                    NotificationHelper.notifyCreditCardDue(ctx, itemId, title, subText, daysBefore, targetDate, amount)
                    NotificationHelper.markSent(ctx, key, todayStr)
                }
            }
            ExpenseWorkScheduler.KIND_VEHICLE_DOC -> {
                val key = "${ReminderAlarmReceiver.MODULE_VEHICLE_DOC}_${itemId}_$daysBefore"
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
        val uid = user.uid
        val emailLower = user.email?.trim()?.lowercase(Locale.US).orEmpty()
        val db = StartupSafety.getConfiguredFirestore(ctx) ?: return Result.retry()
        val recentCutoffMs = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(14)

        // 1. Incoming Family Invites
        if (emailLower.isNotBlank()) {
            try {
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
            } catch (e: Exception) {
                Log.w("FamilyInviteWorker", "Background invite check skipped: ${e.message}")
            }
        }

        // 2. Recent user payment status updates (approved/rejected/pending)
        try {
            val myRecords = db.collection("payment_records")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            for (doc in myRecords.documents) {
                val payId = doc.getString("paymentId")?.takeIf { it.isNotBlank() } ?: doc.id
                val planName = doc.getString("planName").orEmpty()
                val amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                val status = doc.getString("status").orEmpty()
                val notes = doc.getString("notes").orEmpty()
                val createdAt = (doc.get("createdAt") as? Number)?.toLong()
                    ?: (doc.get("paymentDate") as? Number)?.toLong()
                    ?: 0L
                if (createdAt >= recentCutoffMs && status.isNotBlank()) {
                    NotificationHelper.notifyPaymentStatusUpdate(ctx, payId, planName, amount, status, notes)
                }
            }
        } catch (_: Exception) {
        }

        try {
            val myReqs = db.collection("payment_requests")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            for (doc in myReqs.documents) {
                val reqId = doc.getString("id")?.takeIf { it.isNotBlank() } ?: doc.id
                val planName = doc.getString("requestedPlan").orEmpty()
                val amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                val status = doc.getString("status").orEmpty()
                val adminNote = doc.getString("adminNote").orEmpty()
                val ts = (doc.get("timestamp") as? Number)?.toLong() ?: 0L
                if (ts >= recentCutoffMs && status.isNotBlank()) {
                    NotificationHelper.notifyPaymentStatusUpdate(ctx, reqId, planName, amount, status, adminNote)
                }
            }
        } catch (_: Exception) {
        }

        // 3. Admin-only: new pending payment requests
        if (AdminConfig.isAdminEmail(emailLower)) {
            try {
                val allRecords = db.collection("payment_records")
                    .whereEqualTo("status", "PENDING")
                    .get()
                    .await()
                for (doc in allRecords.documents) {
                    val payId = doc.getString("paymentId")?.takeIf { it.isNotBlank() } ?: doc.id
                    val userName = doc.getString("userName").orEmpty()
                    val planName = doc.getString("planName").orEmpty()
                    val amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                    val createdAt = (doc.get("createdAt") as? Number)?.toLong()
                        ?: (doc.get("paymentDate") as? Number)?.toLong()
                        ?: 0L
                    if (createdAt >= recentCutoffMs) {
                        NotificationHelper.notifyAdminNewPayment(ctx, payId, userName, planName, amount, isLegacyRequest = false)
                    }
                }
            } catch (_: Exception) {
            }

            try {
                val allReqs = db.collection("payment_requests")
                    .whereEqualTo("status", "PENDING")
                    .get()
                    .await()
                for (doc in allReqs.documents) {
                    val reqId = doc.getString("id")?.takeIf { it.isNotBlank() } ?: doc.id
                    val userName = doc.getString("userName").orEmpty()
                    val planName = doc.getString("requestedPlan").orEmpty()
                    val amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                    val ts = (doc.get("timestamp") as? Number)?.toLong() ?: 0L
                    if (ts >= recentCutoffMs) {
                        NotificationHelper.notifyAdminNewPayment(ctx, reqId, userName, planName, amount, isLegacyRequest = true)
                    }
                }
            } catch (_: Exception) {
            }
        }

        return Result.success()
    }
}

object ExpenseWorkScheduler {
    private const val PERIODIC_WORK_NAME = "expensepro_recurring_and_alerts_periodic"
    private const val FAMILY_INVITE_WORK_NAME = "expensepro_family_invite_check_periodic"
    private const val IMMEDIATE_WORK_NAME = "expensepro_recurring_and_alerts_now"
    private const val RESCHEDULE_WORK_NAME = "expensepro_reschedule_all_reminders"
    private const val TEST_ALARM_REQUEST_CODE = 88990011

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
    private val BILL_REMINDER_OFFSETS_DAYS = listOf(7, 3, 1, 0)
    val UPCOMING_REMINDER_OFFSETS_DAYS = listOf(7, 3, 1, 0)
    val LOAN_REMINDER_OFFSETS_DAYS = listOf(10, 7, 3, 1, 0)
    private val SUBSCRIPTION_REMINDER_OFFSETS_DAYS = listOf(7, 3, 1, 0)
    private val UDHAAR_OVERDUE_OFFSETS_DAYS = listOf(7, 15)

    private fun warrantyWorkTag(warrantyId: String): String = "warranty_reminder_$warrantyId"
    private fun investmentWorkTag(id: String): String = "investment_reminder_$id"
    private fun creditCardWorkTag(id: String): String = "credit_card_reminder_$id"
    private fun vehicleDocWorkTag(id: String): String = "vehicle_doc_reminder_$id"

    // --- System Permission & Health Checks (Play-Policy Safe) ---

    fun canScheduleExactAlarms(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val am = (context.applicationContext ?: context)
                    .getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                am?.canScheduleExactAlarms() ?: false
            } else {
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        return try {
            val appCtx = context.applicationContext ?: context
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.isIgnoringBatteryOptimizations(appCtx.packageName) ?: false
            } else {
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun openExactAlarmSettings(context: Context): Boolean {
        return try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            try {
                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    fun openBatteryOptimizationSettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            try {
                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    // --- Core Hybrid Exact AlarmManager Engine ---

    fun deterministicRequestCode(module: String, itemId: String, offsetDay: Int): Int {
        return "$module|$itemId|$offsetDay".hashCode()
    }

    fun deterministicLoanRequestCode(loanId: String, dueDateIso: String, offsetDay: Int): Int {
        return "LOAN_${loanId}_${dueDateIso}_$offsetDay".hashCode()
    }

    fun deterministicUpcomingRequestCode(
        sourceModule: String,
        itemId: String,
        dueDateIso: String,
        offsetDay: Int
    ): Int {
        return "UPCOMING_${sourceModule}_${itemId}_${dueDateIso}_$offsetDay".hashCode()
    }

    private fun buildReminderPendingIntent(
        appCtx: Context,
        module: String,
        itemId: String,
        offsetDay: Int,
        title: String = "",
        subText: String = "",
        targetDate: String = "",
        amount: Double = 0.0,
        sourceModule: String = "custom",
        openScreen: String = "upcoming",
        isIncoming: Boolean = false,
        customRequestCode: Int? = null
    ): PendingIntent {
        val intent = Intent(appCtx, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_FIRE_REMINDER
            putExtra(ReminderAlarmReceiver.EXTRA_MODULE, module)
            putExtra(ReminderAlarmReceiver.EXTRA_ITEM_ID, itemId)
            putExtra(ReminderAlarmReceiver.EXTRA_TITLE, title)
            putExtra(ReminderAlarmReceiver.EXTRA_SUB_TEXT, subText)
            putExtra(ReminderAlarmReceiver.EXTRA_TARGET_DATE, targetDate)
            putExtra(ReminderAlarmReceiver.EXTRA_DAYS_BEFORE, offsetDay)
            putExtra(ReminderAlarmReceiver.EXTRA_AMOUNT, amount)
            putExtra(ReminderAlarmReceiver.EXTRA_SOURCE_MODULE, sourceModule)
            putExtra(ReminderAlarmReceiver.EXTRA_OPEN_SCREEN, openScreen)
            putExtra(ReminderAlarmReceiver.EXTRA_IS_INCOMING, isIncoming)
        }
        val reqCode = customRequestCode ?: deterministicRequestCode(module, itemId, offsetDay)
        return PendingIntent.getBroadcast(
            appCtx,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun scheduleExactAlarm(
        context: Context,
        triggerAtMs: Long,
        module: String,
        itemId: String,
        offsetDay: Int,
        title: String,
        subText: String = "",
        targetDate: String = "",
        amount: Double = 0.0,
        sourceModule: String = "custom",
        openScreen: String = "upcoming",
        isIncoming: Boolean = false,
        customRequestCode: Int? = null
    ) {
        if (triggerAtMs <= System.currentTimeMillis()) return
        val appCtx = context.applicationContext ?: context
        val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildReminderPendingIntent(
            appCtx = appCtx,
            module = module,
            itemId = itemId,
            offsetDay = offsetDay,
            title = title,
            subText = subText,
            targetDate = targetDate,
            amount = amount,
            sourceModule = sourceModule,
            openScreen = openScreen,
            isIncoming = isIncoming,
            customRequestCode = customRequestCode
        )
        setAlarmSafely(am, triggerAtMs, pi)
    }

    fun cancelExactAlarm(
        context: Context,
        module: String,
        itemId: String,
        offsetDay: Int,
        customRequestCode: Int? = null
    ) {
        try {
            val appCtx = context.applicationContext ?: context
            val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = buildReminderPendingIntent(
                appCtx = appCtx,
                module = module,
                itemId = itemId,
                offsetDay = offsetDay,
                customRequestCode = customRequestCode
            )
            am.cancel(pi)
            pi.cancel()
        } catch (_: Throwable) {
        }
    }

    private fun setAlarmSafely(am: AlarmManager, triggerAtMs: Long, pi: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }
        } catch (_: SecurityException) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
                }
            } catch (_: Throwable) {
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Failed setting AlarmManager trigger", t)
        }
    }

    fun scheduleTestAlarm(context: Context, delayMs: Long = 10_000L): Boolean {
        return try {
            val appCtx = context.applicationContext ?: context
            NotificationHelper.ensureChannels(appCtx)
            val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
            val intent = Intent(appCtx, ReminderAlarmReceiver::class.java).apply {
                action = ReminderAlarmReceiver.ACTION_TEST_ALARM
            }
            val pi = PendingIntent.getBroadcast(
                appCtx,
                TEST_ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerAt = System.currentTimeMillis() + delayMs.coerceAtLeast(1_000L)
            setAlarmSafely(am, triggerAt, pi)
            true
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not schedule test alarm", t)
            false
        }
    }

    /**
     * Applies user's Preferred Reminder Time (default 09:00) and defers any non-urgent
     * alarm falling inside Quiet Hours (default 22:00–07:30) to the end of Quiet Hours
     * (or next morning at preferred time if later).
     */
    fun applyPreferredTimeAndQuietHours(
        context: Context,
        cal: Calendar,
        respectPreferredTimeOnlyIfQuiet: Boolean = false
    ): Calendar {
        val settings = NotificationHelper.loadSettings(context)
        val out = (cal.clone() as Calendar).apply {
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (!respectPreferredTimeOnlyIfQuiet) {
                set(Calendar.HOUR_OF_DAY, settings.preferredHour.coerceIn(0, 23))
                set(Calendar.MINUTE, settings.preferredMinute.coerceIn(0, 59))
            }
        }
        if (settings.quietHoursEnabled) {
            val curMin = out.get(Calendar.HOUR_OF_DAY) * 60 + out.get(Calendar.MINUTE)
            val startMin = settings.quietStartHour * 60 + settings.quietStartMinute
            val endMin = settings.quietEndHour * 60 + settings.quietEndMinute
            val isQuiet = if (startMin <= endMin) {
                curMin in startMin until endMin
            } else {
                // Overnight quiet window (e.g. 22:00 -> 07:30)
                curMin >= startMin || curMin < endMin
            }
            if (isQuiet) {
                if (startMin > endMin && curMin >= startMin) {
                    out.add(Calendar.DAY_OF_YEAR, 1)
                }
                val targetHour = settings.preferredHour.coerceIn(0, 23)
                val targetMin = settings.preferredMinute.coerceIn(0, 59)
                val prefMinOfDay = targetHour * 60 + targetMin
                if (prefMinOfDay >= endMin && prefMinOfDay < startMin) {
                    out.set(Calendar.HOUR_OF_DAY, targetHour)
                    out.set(Calendar.MINUTE, targetMin)
                } else {
                    out.set(Calendar.HOUR_OF_DAY, settings.quietEndHour.coerceIn(0, 23))
                    out.set(Calendar.MINUTE, settings.quietEndMinute.coerceIn(0, 59))
                }
            }
        }
        return out
    }

    private fun scheduleDateBeforeOffsets(
        appCtx: Context,
        module: String,
        itemId: String,
        title: String,
        subText: String,
        targetIsoDate: String,
        amount: Double,
        offsetsDays: List<Int>
    ) {
        val targetCal = WarrantyVaultHelper.parseIsoToCalendar(targetIsoDate) ?: return
        NotificationHelper.ensureChannels(appCtx)
        val nowMs = System.currentTimeMillis()

        offsetsDays.forEach { daysBefore ->
            val rawCal = (targetCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -daysBefore)
            }
            val triggerCal = applyPreferredTimeAndQuietHours(appCtx, rawCal)
            if (triggerCal.timeInMillis > nowMs) {
                scheduleExactAlarm(
                    context = appCtx,
                    triggerAtMs = triggerCal.timeInMillis,
                    module = module,
                    itemId = itemId,
                    offsetDay = daysBefore,
                    title = title,
                    subText = subText,
                    targetDate = targetIsoDate,
                    amount = amount
                )
            }
        }
    }

    /**
     * Computes the next upcoming monthly occurrence ISO date ("yyyy-MM-dd") matching
     * the day-of-month of [startDateIso] (e.g., for monthly loan EMIs).
     */
    fun nextMonthlyOccurrenceIso(startDateIso: String): String? {
        val startCal = WarrantyVaultHelper.parseIsoToCalendar(startDateIso) ?: return null
        val targetDay = startCal.get(Calendar.DAY_OF_MONTH)
        val now = Calendar.getInstance()
        val candidate = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            val maxThisMonth = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, targetDay.coerceAtMost(maxThisMonth))
        }
        val todayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (candidate.timeInMillis < todayStart.timeInMillis || candidate.timeInMillis <= now.timeInMillis - TimeUnit.DAYS.toMillis(1)) {
            candidate.add(Calendar.MONTH, 1)
            val maxNextMonth = candidate.getActualMaximum(Calendar.DAY_OF_MONTH)
            candidate.set(Calendar.DAY_OF_MONTH, targetDay.coerceAtMost(maxNextMonth))
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(candidate.time)
    }

    // --- 1. Warranty Vault ---

    fun scheduleWarrantyReminders(context: Context, item: WarrantyItem) {
        try {
            val appCtx = context.applicationContext ?: context
            cancelWarrantyReminders(appCtx, item.id)
            scheduleDateBeforeOffsets(
                appCtx = appCtx,
                module = ReminderAlarmReceiver.MODULE_WARRANTY,
                itemId = item.id,
                title = item.productName,
                subText = "",
                targetIsoDate = item.expiryDate,
                amount = 0.0,
                offsetsDays = WARRANTY_REMINDER_OFFSETS_DAYS
            )
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not schedule warranty reminders", t)
        }
    }

    fun cancelWarrantyReminders(context: Context, warrantyId: String) {
        try {
            val appCtx = context.applicationContext ?: context
            WorkManager.getInstance(appCtx).cancelAllWorkByTag(warrantyWorkTag(warrantyId))
            WARRANTY_REMINDER_OFFSETS_DAYS.forEach { d ->
                cancelExactAlarm(appCtx, ReminderAlarmReceiver.MODULE_WARRANTY, warrantyId, d)
            }
            NotificationHelper.cancelWarrantyReminderNotifications(appCtx, warrantyId)
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not cancel warranty reminders", t)
        }
    }

    // --- 2. Investments (Due + Maturity) ---

    fun scheduleInvestmentReminders(context: Context, item: InvestmentItem) {
        try {
            val appCtx = context.applicationContext ?: context
            cancelInvestmentReminders(appCtx, item.id)
            if (item.nextDueDate.isNotBlank()) {
                scheduleDateBeforeOffsets(
                    appCtx = appCtx,
                    module = ReminderAlarmReceiver.MODULE_INV_DUE,
                    itemId = item.id,
                    title = item.name,
                    subText = item.type,
                    targetIsoDate = item.nextDueDate,
                    amount = item.principalAmount,
                    offsetsDays = INVESTMENT_REMINDER_OFFSETS_DAYS
                )
            }
            if (item.maturityDate.isNotBlank()) {
                scheduleDateBeforeOffsets(
                    appCtx = appCtx,
                    module = ReminderAlarmReceiver.MODULE_INV_MAT,
                    itemId = item.id,
                    title = item.name,
                    subText = item.type,
                    targetIsoDate = item.maturityDate,
                    amount = item.principalAmount,
                    offsetsDays = INVESTMENT_REMINDER_OFFSETS_DAYS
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
            INVESTMENT_REMINDER_OFFSETS_DAYS.forEach { d ->
                cancelExactAlarm(appCtx, ReminderAlarmReceiver.MODULE_INV_DUE, investmentId, d)
                cancelExactAlarm(appCtx, ReminderAlarmReceiver.MODULE_INV_MAT, investmentId, d)
            }
            NotificationHelper.cancelInvestmentNotifications(appCtx, investmentId)
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not cancel investment reminders", t)
        }
    }

    // --- 3. Credit Card Bills ---

    fun scheduleCreditCardReminders(context: Context, bill: CreditCardBill) {
        try {
            val appCtx = context.applicationContext ?: context
            cancelCreditCardReminders(appCtx, bill.id)
            if (bill.dueDate.isNotBlank()) {
                scheduleDateBeforeOffsets(
                    appCtx = appCtx,
                    module = ReminderAlarmReceiver.MODULE_CREDIT_CARD,
                    itemId = bill.id,
                    title = bill.cardName,
                    subText = bill.last4Digits,
                    targetIsoDate = bill.dueDate,
                    amount = bill.billAmount,
                    offsetsDays = CREDIT_CARD_REMINDER_OFFSETS_DAYS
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
            CREDIT_CARD_REMINDER_OFFSETS_DAYS.forEach { d ->
                cancelExactAlarm(appCtx, ReminderAlarmReceiver.MODULE_CREDIT_CARD, billId, d)
            }
            NotificationHelper.cancelCreditCardNotifications(appCtx, billId)
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not cancel credit card reminders", t)
        }
    }

    // --- 4. Vehicle & Documents ---

    fun scheduleVehicleDocReminders(context: Context, doc: VehicleDocument) {
        try {
            val appCtx = context.applicationContext ?: context
            cancelVehicleDocReminders(appCtx, doc.id)
            if (doc.expiryDate.isNotBlank()) {
                scheduleDateBeforeOffsets(
                    appCtx = appCtx,
                    module = ReminderAlarmReceiver.MODULE_VEHICLE_DOC,
                    itemId = doc.id,
                    title = doc.title,
                    subText = doc.docType,
                    targetIsoDate = doc.expiryDate,
                    amount = 0.0,
                    offsetsDays = VEHICLE_DOC_REMINDER_OFFSETS_DAYS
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
            VEHICLE_DOC_REMINDER_OFFSETS_DAYS.forEach { d ->
                cancelExactAlarm(appCtx, ReminderAlarmReceiver.MODULE_VEHICLE_DOC, docId, d)
            }
            NotificationHelper.cancelVehicleDocNotifications(appCtx, docId)
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not cancel vehicle doc reminders", t)
        }
    }

    // --- 5. Subscriptions (7, 3, 1, 0 days before renewal) ---

    fun scheduleSubscriptionReminders(context: Context, sub: SubscriptionEntity) {
        try {
            val appCtx = context.applicationContext ?: context
            cancelSubscriptionReminders(appCtx, sub.id)
            if (sub.reminder && sub.endDate.isNotBlank()) {
                scheduleDateBeforeOffsets(
                    appCtx = appCtx,
                    module = ReminderAlarmReceiver.MODULE_SUBSCRIPTION,
                    itemId = sub.id,
                    title = sub.name,
                    subText = sub.cycleLabel,
                    targetIsoDate = sub.endDate,
                    amount = sub.amount,
                    offsetsDays = SUBSCRIPTION_REMINDER_OFFSETS_DAYS
                )
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not schedule subscription reminders", t)
        }
    }

    fun cancelSubscriptionReminders(context: Context, subId: String) {
        try {
            val appCtx = context.applicationContext ?: context
            SUBSCRIPTION_REMINDER_OFFSETS_DAYS.forEach { d ->
                cancelExactAlarm(appCtx, ReminderAlarmReceiver.MODULE_SUBSCRIPTION, subId, d)
            }
            NotificationHelper.cancelSubscriptionNotifications(appCtx, subId)
        } catch (_: Throwable) {
        }
    }

    // --- 6. Unified Upcoming Payments (7, 3, 1, 0 days before dueDate; skips Paid & deduplicates Loans) ---

    fun scheduleUpcomingReminders(
        context: Context,
        item: UpcomingEntity,
        previousDueDate: String = ""
    ) {
        try {
            val appCtx = context.applicationContext ?: context
            if (previousDueDate.isNotBlank() && previousDueDate != item.dueDate) {
                cancelUpcomingReminders(appCtx, item.id, previousDueDate)
            }
            cancelUpcomingReminders(appCtx, item.id, item.dueDate)
            if (item.status.equals("Paid", ignoreCase = true) || !item.reminderEnabled || item.dueDate.isBlank()) return
            val isIncoming = item.direction.equals("Incoming", ignoreCase = true) ||
                item.status.equals("Expected", ignoreCase = true)
            scheduleUnifiedUpcomingReminder(
                context = appCtx,
                sourceModule = "custom",
                itemId = item.id,
                title = item.desc,
                subText = item.category.takeIf { it.isNotBlank() }.orEmpty(),
                dueDateIso = item.dueDate,
                amount = item.amount,
                openScreen = "upcoming",
                isIncoming = isIncoming
            )
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not schedule upcoming payment reminders", t)
        }
    }

    fun cancelUpcomingReminders(context: Context, itemId: String, dueDate: String = "") {
        try {
            val appCtx = context.applicationContext ?: context
            UPCOMING_REMINDER_OFFSETS_DAYS.forEach { d ->
                cancelExactAlarm(appCtx, ReminderAlarmReceiver.MODULE_UPCOMING, itemId, d)
                if (dueDate.isNotBlank()) {
                    cancelExactAlarm(
                        appCtx,
                        ReminderAlarmReceiver.MODULE_UPCOMING,
                        itemId,
                        d,
                        customRequestCode = deterministicUpcomingRequestCode("custom", itemId, dueDate, d)
                    )
                }
            }
            NotificationHelper.cancelUpcomingNotifications(appCtx, itemId, "custom", dueDate)
        } catch (_: Throwable) {
        }
    }

    fun scheduleUnifiedUpcomingReminder(
        context: Context,
        sourceModule: String,
        itemId: String,
        title: String,
        subText: String = "",
        dueDateIso: String,
        amount: Double,
        openScreen: String = "upcoming",
        isIncoming: Boolean = false,
        offsetsDays: List<Int> = UPCOMING_REMINDER_OFFSETS_DAYS,
        previousDueDate: String = ""
    ) {
        // CRITICAL DEDUPLICATION: Loans use dedicated LOAN_ (10, 7, 3, 1, 0) alarms exclusively.
        if (sourceModule.equals("loans", ignoreCase = true) || sourceModule.equals("loan", ignoreCase = true)) return
        if (itemId.isBlank() || title.isBlank() || dueDateIso.isBlank()) return
        try {
            val appCtx = context.applicationContext ?: context
            if (previousDueDate.isNotBlank() && previousDueDate != dueDateIso) {
                cancelUnifiedUpcomingReminder(appCtx, sourceModule, itemId, previousDueDate)
            }
            cancelUnifiedUpcomingReminder(appCtx, sourceModule, itemId, dueDateIso)

            val targetCal = WarrantyVaultHelper.parseIsoToCalendar(dueDateIso) ?: return
            NotificationHelper.ensureChannels(appCtx)
            val nowMs = System.currentTimeMillis()
            val todayIso = MoneyAndDateUtils.todayIsoString()

            offsetsDays.distinct().forEach { daysBefore ->
                val rawCal = (targetCal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, -daysBefore)
                }
                val triggerCal = applyPreferredTimeAndQuietHours(appCtx, rawCal)
                val markerKey = "${ReminderAlarmReceiver.MODULE_UPCOMING}_${sourceModule}_${itemId}_${dueDateIso}_$daysBefore"
                val triggerAtMs = if (daysBefore == 0 &&
                    dueDateIso == todayIso &&
                    triggerCal.timeInMillis <= nowMs &&
                    !NotificationHelper.hasSentMarker(appCtx, markerKey, todayIso)
                ) {
                    nowMs + 5_000L
                } else {
                    triggerCal.timeInMillis
                }
                if (triggerAtMs > nowMs) {
                    scheduleExactAlarm(
                        context = appCtx,
                        triggerAtMs = triggerAtMs,
                        module = ReminderAlarmReceiver.MODULE_UPCOMING,
                        itemId = itemId,
                        offsetDay = daysBefore,
                        title = title,
                        subText = subText,
                        targetDate = dueDateIso,
                        amount = amount,
                        sourceModule = sourceModule,
                        openScreen = openScreen,
                        isIncoming = isIncoming,
                        customRequestCode = deterministicUpcomingRequestCode(sourceModule, itemId, dueDateIso, daysBefore)
                    )
                }
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not schedule unified upcoming reminder", t)
        }
    }

    fun cancelUnifiedUpcomingReminder(
        context: Context,
        sourceModule: String,
        itemId: String,
        dueDateIso: String = ""
    ) {
        try {
            val appCtx = context.applicationContext ?: context
            UPCOMING_REMINDER_OFFSETS_DAYS.forEach { d ->
                if (dueDateIso.isNotBlank()) {
                    cancelExactAlarm(
                        appCtx,
                        ReminderAlarmReceiver.MODULE_UPCOMING,
                        itemId,
                        d,
                        customRequestCode = deterministicUpcomingRequestCode(sourceModule, itemId, dueDateIso, d)
                    )
                }
            }
            NotificationHelper.cancelUpcomingNotifications(appCtx, itemId, sourceModule, dueDateIso)
        } catch (_: Throwable) {
        }
    }

    // --- 7. Recurring Entries (next dayOfMonth at 9:00 AM) ---

    fun scheduleRecurringReminder(context: Context, entry: RecurringEntry) {
        try {
            val appCtx = context.applicationContext ?: context
            cancelRecurringReminder(appCtx, entry.id, entry.dayOfMonth)
            if (!entry.isActive || entry.amount <= 0.0) return

            val safeDay = entry.dayOfMonth.coerceIn(1, 28)
            val nowMs = System.currentTimeMillis()
            val rawCal = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, safeDay.coerceAtMost(getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            val cal = applyPreferredTimeAndQuietHours(appCtx, rawCal)
            if (cal.timeInMillis <= nowMs) {
                cal.add(Calendar.MONTH, 1)
                cal.set(Calendar.DAY_OF_MONTH, safeDay.coerceAtMost(cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            val targetIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            scheduleExactAlarm(
                context = appCtx,
                triggerAtMs = cal.timeInMillis,
                module = ReminderAlarmReceiver.MODULE_RECURRING,
                itemId = entry.id,
                offsetDay = safeDay,
                title = entry.title,
                subText = entry.type,
                targetDate = targetIso,
                amount = entry.amount
            )
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not schedule recurring reminder", t)
        }
    }

    fun cancelRecurringReminder(context: Context, recId: String, dayOfMonth: Int = -1) {
        try {
            val appCtx = context.applicationContext ?: context
            if (dayOfMonth in 1..31) {
                cancelExactAlarm(appCtx, ReminderAlarmReceiver.MODULE_RECURRING, recId, dayOfMonth)
            } else {
                (1..28).forEach { d ->
                    cancelExactAlarm(appCtx, ReminderAlarmReceiver.MODULE_RECURRING, recId, d)
                }
            }
            NotificationHelper.cancelRecurringNotifications(appCtx, recId, dayOfMonth)
        } catch (_: Throwable) {
        }
    }

    // --- 8. Udhaar Overdue (7 days & 15 days after entry date) ---

    fun scheduleUdhaarReminders(context: Context, entry: UdhaarEntry) {
        try {
            val appCtx = context.applicationContext ?: context
            cancelUdhaarReminders(appCtx, entry.id)
            val remaining = if (entry.remainingAmount > 0.0 || entry.paidAmount > 0.0) {
                entry.remainingAmount
            } else {
                entry.amount
            }
            if (entry.isSettled || remaining <= 0.0 || entry.date.isBlank()) return

            val baseCal = WarrantyVaultHelper.parseIsoToCalendar(entry.date) ?: return
            val nowMs = System.currentTimeMillis()
            UDHAAR_OVERDUE_OFFSETS_DAYS.forEach { afterDays ->
                val rawCal = (baseCal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, afterDays)
                }
                val triggerCal = applyPreferredTimeAndQuietHours(appCtx, rawCal)
                if (triggerCal.timeInMillis > nowMs) {
                    scheduleExactAlarm(
                        context = appCtx,
                        triggerAtMs = triggerCal.timeInMillis,
                        module = ReminderAlarmReceiver.MODULE_UDHAAR,
                        itemId = entry.id,
                        offsetDay = afterDays,
                        title = entry.personName,
                        subText = entry.type,
                        targetDate = entry.date,
                        amount = remaining
                    )
                }
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not schedule Udhaar reminders", t)
        }
    }

    fun cancelUdhaarReminders(context: Context, udhaarId: String) {
        try {
            val appCtx = context.applicationContext ?: context
            UDHAAR_OVERDUE_OFFSETS_DAYS.forEach { d ->
                cancelExactAlarm(appCtx, ReminderAlarmReceiver.MODULE_UDHAAR, udhaarId, d)
            }
            NotificationHelper.cancelUdhaarNotifications(appCtx, udhaarId)
        } catch (_: Throwable) {
        }
    }

    // --- 9. Loan / EMI Due (10, 7, 3, 1, 0 days before exact nextDueDate) ---

    fun scheduleLoanEmiReminders(
        context: Context,
        loan: LoanEntity,
        previousDueDate: String = ""
    ) {
        try {
            val appCtx = context.applicationContext ?: context
            if (previousDueDate.isNotBlank() && previousDueDate != loan.effectiveNextDueDate) {
                cancelLoanEmiReminders(appCtx, loan.id, previousDueDate)
            }
            cancelLoanEmiReminders(appCtx, loan.id, loan.effectiveNextDueDate)
            if (!loan.reminderEnabled || loan.isClosed || loan.emi <= 0.0) return
            val targetIso = loan.nextDueDate.ifBlank {
                nextMonthlyOccurrenceIso(loan.startDate).orEmpty()
            }
            if (targetIso.isBlank()) return

            val targetCal = WarrantyVaultHelper.parseIsoToCalendar(targetIso) ?: return
            NotificationHelper.ensureChannels(appCtx)
            val nowMs = System.currentTimeMillis()
            val todayIso = MoneyAndDateUtils.todayIsoString()

            LOAN_REMINDER_OFFSETS_DAYS.forEach { daysBefore ->
                val rawCal = (targetCal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, -daysBefore)
                }
                val triggerCal = applyPreferredTimeAndQuietHours(appCtx, rawCal)
                val markerKey = "${ReminderAlarmReceiver.MODULE_LOAN}_loan_${loan.id}_${targetIso}_$daysBefore"
                val triggerAtMs = if (daysBefore == 0 &&
                    targetIso == todayIso &&
                    triggerCal.timeInMillis <= nowMs &&
                    !NotificationHelper.hasSentMarker(appCtx, markerKey, todayIso)
                ) {
                    nowMs + 5_000L
                } else {
                    triggerCal.timeInMillis
                }
                if (triggerAtMs > nowMs) {
                    scheduleExactAlarm(
                        context = appCtx,
                        triggerAtMs = triggerAtMs,
                        module = ReminderAlarmReceiver.MODULE_LOAN,
                        itemId = loan.id,
                        offsetDay = daysBefore,
                        title = loan.name,
                        subText = loan.bankName,
                        targetDate = targetIso,
                        amount = loan.emi,
                        sourceModule = "loan",
                        openScreen = "loans",
                        isIncoming = false,
                        customRequestCode = deterministicLoanRequestCode(loan.id, targetIso, daysBefore)
                    )
                }
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not schedule loan EMI reminders", t)
        }
    }

    fun cancelLoanEmiReminders(context: Context, loanId: String, dueDateIso: String = "") {
        try {
            val appCtx = context.applicationContext ?: context
            LOAN_REMINDER_OFFSETS_DAYS.forEach { d ->
                cancelExactAlarm(appCtx, ReminderAlarmReceiver.MODULE_LOAN, loanId, d)
                if (dueDateIso.isNotBlank()) {
                    cancelExactAlarm(
                        appCtx,
                        ReminderAlarmReceiver.MODULE_LOAN,
                        loanId,
                        d,
                        customRequestCode = deterministicLoanRequestCode(loanId, dueDateIso, d)
                    )
                }
            }
            NotificationHelper.cancelLoanNotifications(appCtx, loanId, dueDateIso)
        } catch (_: Throwable) {
        }
    }

    // --- Periodic WorkManager Backup & Reschedule Triggers ---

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

    @Volatile
    private var hasRescheduledThisSession = false

    fun enqueueRescheduleAllRemindersIfNeeded(context: Context) {
        if (hasRescheduledThisSession) return
        hasRescheduledThisSession = true
        enqueueRescheduleAllReminders(context, debounceMs = 1500L, replaceExisting = false)
    }

    fun enqueueRescheduleAllReminders(
        context: Context,
        debounceMs: Long = 0L,
        replaceExisting: Boolean = true
    ) {
        try {
            val appCtx = context.applicationContext ?: context
            val builder = OneTimeWorkRequestBuilder<RescheduleAllRemindersWorker>()
            if (debounceMs > 0L) {
                builder.setInitialDelay(debounceMs, TimeUnit.MILLISECONDS)
            }
            WorkManager.getInstance(appCtx).enqueueUniqueWork(
                RESCHEDULE_WORK_NAME,
                if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                builder.build()
            )
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseWorkScheduler", "Could not enqueue reschedule-all worker", t)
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
