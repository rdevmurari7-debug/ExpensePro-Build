package com.rahuldevmurari.expensepro.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Automatically reschedules WorkManager backup jobs and ALL exact AlarmManager
 * reminders after device reboot, app update, timezone change, or manual time change.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        try {
            val action = intent.action ?: return
            if (action == Intent.ACTION_BOOT_COMPLETED ||
                action == Intent.ACTION_MY_PACKAGE_REPLACED ||
                action == Intent.ACTION_TIMEZONE_CHANGED ||
                action == Intent.ACTION_TIME_CHANGED
            ) {
                val appCtx = context.applicationContext ?: context
                ExpenseWorkScheduler.scheduleAll(appCtx)
                ExpenseWorkScheduler.enqueueRescheduleAllReminders(appCtx)
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("BootReceiver", "Failed handling boot/update/time broadcast", t)
        }
    }
}
