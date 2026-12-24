package com.rahuldevmurari.expensepro.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Receives exact/inexact AlarmManager broadcasts for all time-based reminders
 * and the 10-second delayed test alarm, firing separate high-priority notifications
 * reliably even when the app process is closed.
 */
class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val appCtx = context.applicationContext ?: context
        try {
            NotificationHelper.ensureChannels(appCtx)
            when (intent.action) {
                ACTION_TEST_ALARM -> {
                    NotificationHelper.notifyDelayedTestNotification(appCtx)
                }

                ACTION_FIRE_REMINDER -> {
                    val module = intent.getStringExtra(EXTRA_MODULE).orEmpty()
                    val itemId = intent.getStringExtra(EXTRA_ITEM_ID).orEmpty()
                    val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
                    val subText = intent.getStringExtra(EXTRA_SUB_TEXT).orEmpty()
                    val targetDate = intent.getStringExtra(EXTRA_TARGET_DATE).orEmpty()
                    val daysBefore = intent.getIntExtra(EXTRA_DAYS_BEFORE, 0)
                    val amount = intent.getDoubleExtra(EXTRA_AMOUNT, 0.0)
                    if (module.isBlank() || itemId.isBlank() || title.isBlank()) return

                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val sourceModule = intent.getStringExtra(EXTRA_SOURCE_MODULE).orEmpty().ifBlank { "custom" }
                    val openScreen = intent.getStringExtra(EXTRA_OPEN_SCREEN).orEmpty().ifBlank { "upcoming" }
                    val isIncoming = intent.getBooleanExtra(EXTRA_IS_INCOMING, false)
                    val markerKey = if (targetDate.isNotBlank()) {
                        "${module}_${sourceModule}_${itemId}_${targetDate}_$daysBefore"
                    } else {
                        "${module}_${itemId}_$daysBefore"
                    }
                    if (NotificationHelper.hasSentMarker(appCtx, markerKey, todayStr)) return

                    when (module) {
                        MODULE_WARRANTY -> NotificationHelper.notifyWarrantyExpiry(
                            context = appCtx,
                            warrantyId = itemId,
                            productName = title,
                            daysBefore = daysBefore,
                            expiryDate = targetDate
                        )

                        MODULE_INV_DUE -> NotificationHelper.notifyInvestmentAlert(
                            context = appCtx,
                            investmentId = itemId,
                            name = title,
                            daysBefore = daysBefore,
                            targetDate = targetDate,
                            isMaturity = false
                        )

                        MODULE_INV_MAT -> NotificationHelper.notifyInvestmentAlert(
                            context = appCtx,
                            investmentId = itemId,
                            name = title,
                            daysBefore = daysBefore,
                            targetDate = targetDate,
                            isMaturity = true
                        )

                        MODULE_CREDIT_CARD -> NotificationHelper.notifyCreditCardDue(
                            context = appCtx,
                            billId = itemId,
                            cardName = title,
                            last4 = subText,
                            daysBefore = daysBefore,
                            dueDate = targetDate,
                            billAmount = amount
                        )

                        MODULE_VEHICLE_DOC -> NotificationHelper.notifyVehicleDocExpiry(
                            context = appCtx,
                            docId = itemId,
                            titleText = title,
                            docType = subText.ifBlank { "Document" },
                            daysBefore = daysBefore,
                            expiryDate = targetDate
                        )

                        MODULE_SUBSCRIPTION -> NotificationHelper.notifySubscriptionRenewal(
                            context = appCtx,
                            subId = itemId,
                            name = title,
                            amount = amount,
                            daysLeft = daysBefore,
                            renewalDate = targetDate
                        )

                        MODULE_UPCOMING -> NotificationHelper.notifyUpcomingDue(
                            context = appCtx,
                            title = title,
                            amount = amount,
                            daysLeft = daysBefore,
                            itemId = itemId,
                            dueDate = targetDate,
                            sourceModule = sourceModule,
                            subInfo = subText,
                            openScreen = openScreen,
                            isIncoming = isIncoming
                        )

                        MODULE_RECURRING -> {
                            NotificationHelper.notifyRecurringReminder(
                                context = appCtx,
                                recId = itemId,
                                title = title,
                                amount = amount,
                                type = subText.ifBlank { "Expense" },
                                dayOfMonth = daysBefore
                            )
                            ExpenseWorkScheduler.runCheckNow(appCtx)
                        }

                        MODULE_UDHAAR -> NotificationHelper.notifyUdhaarSingleOverdue(
                            context = appCtx,
                            udhaarId = itemId,
                            personName = title,
                            remainingAmount = amount,
                            daysOld = daysBefore
                        )

                        MODULE_LOAN -> NotificationHelper.notifyLoanEmiDue(
                            context = appCtx,
                            loanId = itemId,
                            loanName = title,
                            emiAmount = amount,
                            daysLeft = daysBefore,
                            dueDate = targetDate,
                            bankName = subText
                        )

                        else -> {
                            // Unified custom source fallback (e.g., sinking_fund, refund_watchlist, byaj_ledger, medical_bills)
                            NotificationHelper.notifyUpcomingDue(
                                context = appCtx,
                                title = title,
                                amount = amount,
                                daysLeft = daysBefore,
                                itemId = itemId,
                                dueDate = targetDate,
                                sourceModule = sourceModule,
                                subInfo = subText,
                                openScreen = openScreen,
                                isIncoming = isIncoming
                            )
                        }
                    }
                    NotificationHelper.markSent(appCtx, markerKey, todayStr)
                }
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("ReminderAlarmReceiver", "Failed handling alarm broadcast", t)
        }
    }

    companion object {
        const val ACTION_FIRE_REMINDER = "com.rahuldevmurari.expensepro.ACTION_FIRE_REMINDER"
        const val ACTION_TEST_ALARM = "com.rahuldevmurari.expensepro.ACTION_TEST_ALARM"

        const val EXTRA_MODULE = "module"
        const val EXTRA_ITEM_ID = "item_id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_SUB_TEXT = "sub_text"
        const val EXTRA_TARGET_DATE = "target_date"
        const val EXTRA_DAYS_BEFORE = "days_before"
        const val EXTRA_AMOUNT = "amount"
        const val EXTRA_SOURCE_MODULE = "source_module"
        const val EXTRA_OPEN_SCREEN = "open_screen"
        const val EXTRA_IS_INCOMING = "is_incoming"

        const val MODULE_WARRANTY = "war"
        const val MODULE_INV_DUE = "inv_due"
        const val MODULE_INV_MAT = "inv_mat"
        const val MODULE_CREDIT_CARD = "cc"
        const val MODULE_VEHICLE_DOC = "vdoc"
        const val MODULE_SUBSCRIPTION = "sub"
        const val MODULE_UPCOMING = "up"
        const val MODULE_RECURRING = "rec"
        const val MODULE_UDHAAR = "ud"
        const val MODULE_LOAN = "loan"
    }
}
