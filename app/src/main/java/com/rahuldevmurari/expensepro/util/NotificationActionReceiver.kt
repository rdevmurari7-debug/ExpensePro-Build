package com.rahuldevmurari.expensepro.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.rahuldevmurari.expensepro.auth.AuthManager
import com.rahuldevmurari.expensepro.widget.ExpenseWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Handles inline notification action buttons ("Snooze" and "Mark Paid")
 * safely with FLAG_IMMUTABLE PendingIntents and goAsync() for Firestore updates.
 */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val appCtx = context.applicationContext ?: context
        val action = intent.action ?: return
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        val module = intent.getStringExtra(EXTRA_MODULE).orEmpty()
        val sourceModule = intent.getStringExtra(EXTRA_SOURCE_MODULE).orEmpty().ifBlank { "custom" }
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val subText = intent.getStringExtra(EXTRA_SUB_TEXT).orEmpty()
        val dueDate = intent.getStringExtra(EXTRA_DUE_DATE).orEmpty()
        val amount = intent.getDoubleExtra(EXTRA_AMOUNT, 0.0)
        val openScreen = intent.getStringExtra(EXTRA_OPEN_SCREEN).orEmpty().ifBlank { "upcoming" }
        val isIncoming = intent.getBooleanExtra(EXTRA_IS_INCOMING, false)

        if (notifId != -1) {
            runCatching { NotificationManagerCompat.from(appCtx).cancel(notifId) }
        }

        when (action) {
            ACTION_SNOOZE -> {
                handleSnooze(
                    appCtx = appCtx,
                    module = module,
                    sourceModule = sourceModule,
                    itemId = itemId,
                    title = title,
                    subText = subText,
                    dueDate = dueDate,
                    amount = amount,
                    openScreen = openScreen,
                    isIncoming = isIncoming
                )
            }

            ACTION_MARK_PAID -> {
                if (itemId.isBlank()) return
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        handleMarkPaid(
                            appCtx = appCtx,
                            module = module,
                            sourceModule = sourceModule,
                            itemId = itemId,
                            title = title,
                            dueDate = dueDate,
                            amount = amount
                        )
                    } catch (t: Throwable) {
                        StartupSafety.recordException("NotificationActionReceiver", "Mark Paid failed", t)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private fun handleSnooze(
        appCtx: Context,
        module: String,
        sourceModule: String,
        itemId: String,
        title: String,
        subText: String,
        dueDate: String,
        amount: Double,
        openScreen: String,
        isIncoming: Boolean
    ) {
        if (itemId.isBlank() || title.isBlank()) return
        val snoozeCal = Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 1)
        }
        val adjustedMs = ExpenseWorkScheduler.applyPreferredTimeAndQuietHours(
            appCtx,
            snoozeCal,
            respectPreferredTimeOnlyIfQuiet = true
        ).timeInMillis
        val reqCode = ("SNOOZE_${module}_${sourceModule}_${itemId}_$dueDate").hashCode()
        ExpenseWorkScheduler.scheduleExactAlarm(
            context = appCtx,
            triggerAtMs = adjustedMs,
            module = module.ifBlank { ReminderAlarmReceiver.MODULE_UPCOMING },
            itemId = itemId,
            offsetDay = 0,
            title = title,
            subText = subText,
            targetDate = dueDate,
            amount = amount,
            sourceModule = sourceModule,
            openScreen = openScreen,
            isIncoming = isIncoming,
            customRequestCode = reqCode
        )
        Handler(Looper.getMainLooper()).post {
            runCatching { Toast.makeText(appCtx, "Reminder snoozed", Toast.LENGTH_SHORT).show() }
        }
    }

    private suspend fun handleMarkPaid(
        appCtx: Context,
        module: String,
        sourceModule: String,
        itemId: String,
        title: String,
        dueDate: String,
        amount: Double
    ) {
        if (!StartupSafety.ensureFirebaseInitialized(appCtx)) return
        val uid = AuthManager.getCurrentUserSafely(appCtx)?.uid ?: return
        val db: FirebaseFirestore = StartupSafety.getConfiguredFirestore(appCtx) ?: return
        val userRef = db.collection("users").document(uid)
        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val currentYm = todayIso.take(7)

        when {
            module == ReminderAlarmReceiver.MODULE_LOAN -> {
                val loanRef = userRef.collection("loans").document(itemId)
                val snap = loanRef.get().await()
                if (!snap.exists()) return
                val emi = ((snap.get("monthlyEmi") ?: snap.get("emi")) as? Number)?.toDouble() ?: amount
                val totalAmt = ((snap.get("totalAmount") ?: snap.get("amount")) as? Number)?.toDouble() ?: 0.0
                val remPrincipal = (snap.get("remainingPrincipal") as? Number)?.toDouble() ?: totalAmt
                val rate = (snap.get("interestRatePercent") as? Number)?.toDouble() ?: 0.0
                val paidEmis = (snap.get("paidEmis") as? Number)?.toInt() ?: 0
                val account = snap.getString("paymentAccount").orEmpty().ifBlank { "Bank" }
                val loanName = snap.getString("name").orEmpty().ifBlank { title }
                val currentDue = snap.getString("nextDueDate").orEmpty().ifBlank { dueDate }
                val dueDay = (snap.get("emiDueDay") as? Number)?.toInt() ?: 1

                val monthlyInterest = if (rate > 0.0) remPrincipal * (rate / 12.0 / 100.0) else 0.0
                val principalComponent = (emi - monthlyInterest).coerceAtLeast(0.0)
                val newRemaining = (remPrincipal - principalComponent).coerceAtLeast(0.0)

                val nextCal = (WarrantyVaultHelper.parseIsoToCalendar(currentDue) ?: Calendar.getInstance()).apply {
                    add(Calendar.MONTH, 1)
                    set(Calendar.DAY_OF_MONTH, dueDay.coerceIn(1, getActualMaximum(Calendar.DAY_OF_MONTH)))
                }
                val nextDueIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(nextCal.time)

                val txId = "tx_emi_${itemId}_${System.currentTimeMillis()}"
                val txData = hashMapOf<String, Any>(
                    "id" to txId,
                    "userId" to uid,
                    "amount" to emi,
                    "type" to "Expense",
                    "category" to "🏦 EMI & Loans",
                    "note" to "$loanName EMI (Paid from notification)",
                    "account" to account,
                    "date" to todayIso,
                    "scope" to "personal",
                    "tags" to "emi,loan",
                    "timestamp" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (emi > 0.0) {
                    userRef.collection("transactions").document(txId).set(txData).await()
                }
                loanRef.update(
                    mapOf(
                        "paidEmis" to (paidEmis + 1),
                        "remainingPrincipal" to newRemaining,
                        "nextDueDate" to nextDueIso,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                ExpenseWorkScheduler.cancelLoanEmiReminders(appCtx, itemId, currentDue)
                NotificationHelper.cancelLoanNotifications(appCtx, itemId, currentDue)
                refreshWidgetSpend(appCtx, uid, db, todayIso, currentYm)
            }

            module == ReminderAlarmReceiver.MODULE_UPCOMING && sourceModule == "custom" -> {
                val upRef = userRef.collection("upcoming_payments").document(itemId)
                val snap = upRef.get().await()
                if (!snap.exists()) return
                val billAmt = (snap.get("amount") as? Number)?.toDouble() ?: amount
                val desc = snap.getString("desc") ?: snap.getString("description") ?: title
                val account = snap.getString("account").orEmpty().ifBlank { "Bank" }
                val category = snap.getString("category").orEmpty().ifBlank { "Bill" }
                val curDue = snap.getString("dueDate").orEmpty().ifBlank { dueDate }

                val txId = "tx_up_${itemId}_${System.currentTimeMillis()}"
                val txData = hashMapOf<String, Any>(
                    "id" to txId,
                    "userId" to uid,
                    "amount" to billAmt,
                    "type" to "Expense",
                    "category" to category,
                    "note" to "$desc (Paid from notification)",
                    "account" to account,
                    "date" to todayIso,
                    "scope" to "personal",
                    "tags" to "upcoming",
                    "timestamp" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (billAmt > 0.0) {
                    userRef.collection("transactions").document(txId).set(txData).await()
                }
                upRef.update(
                    mapOf(
                        "status" to "Paid",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                ExpenseWorkScheduler.cancelUpcomingReminders(appCtx, itemId, curDue)
                NotificationHelper.cancelUpcomingNotifications(appCtx, itemId, "custom", curDue)
                refreshWidgetSpend(appCtx, uid, db, todayIso, currentYm)
            }
        }
    }

    private suspend fun refreshWidgetSpend(
        appCtx: Context,
        uid: String,
        db: FirebaseFirestore,
        todayIso: String,
        currentYm: String
    ) {
        try {
            val snap = db.collection("users").document(uid).collection("transactions").get().await()
            var monthSpend = 0.0
            var todaySpend = 0.0
            for (doc in snap.documents) {
                val type = doc.getString("type") ?: ""
                if (type != "Expense") continue
                val date = doc.getString("date") ?: ""
                val amt = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                if (date.startsWith(currentYm)) monthSpend += amt
                if (date == todayIso) todaySpend += amt
            }
            ExpenseWidgetProvider.updateSpendTotalsOnly(appCtx, monthSpend, todaySpend)
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val ACTION_SNOOZE = "com.rahuldevmurari.expensepro.ACTION_NOTIF_SNOOZE"
        const val ACTION_MARK_PAID = "com.rahuldevmurari.expensepro.ACTION_NOTIF_MARK_PAID"

        const val EXTRA_NOTIFICATION_ID = "notif_id"
        const val EXTRA_MODULE = "module"
        const val EXTRA_SOURCE_MODULE = "source_module"
        const val EXTRA_ITEM_ID = "item_id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_SUB_TEXT = "sub_text"
        const val EXTRA_DUE_DATE = "due_date"
        const val EXTRA_AMOUNT = "amount"
        const val EXTRA_OPEN_SCREEN = "open_screen"
        const val EXTRA_IS_INCOMING = "is_incoming"
    }
}
