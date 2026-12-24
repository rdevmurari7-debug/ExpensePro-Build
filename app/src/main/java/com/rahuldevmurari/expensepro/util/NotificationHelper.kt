package com.rahuldevmurari.expensepro.util

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rahuldevmurari.expensepro.MainActivity
import com.rahuldevmurari.expensepro.R
import java.util.Locale

data class NotificationSettings(
    val masterEnabled: Boolean = true,
    val udhaarOverdue: Boolean = true,
    val recurringAlerts: Boolean = true,
    val budgetAlerts: Boolean = true,
    val upcomingBills: Boolean = true,
    val lowBalance: Boolean = true,
    val highExpense: Boolean = true,
    val gullakMilestones: Boolean = true,
    val dailyReminders: Boolean = true,
    val weeklyMonthlySummary: Boolean = true,
    val smsFamilyAlerts: Boolean = true,
    val mileageAlerts: Boolean = true,
    val highExpenseLimit: Double = 5000.0,
    val lowCashLimit: Double = 500.0,
    val lowBankLimit: Double = 2000.0,
    val preferredHour: Int = 9,
    val preferredMinute: Int = 0,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 22,
    val quietStartMinute: Int = 0,
    val quietEndHour: Int = 7,
    val quietEndMinute: Int = 30
)

object NotificationHelper {
    const val CHANNEL_REMINDERS = "expensepro_reminders"
    const val CHANNEL_FAMILY = "expensepro_family"
    const val CHANNEL_FAMILY_INVITES = CHANNEL_FAMILY
    const val CHANNEL_ADMIN_PAYMENTS = "expensepro_admin_payments"
    const val CHANNEL_INSTANT = "instant_alerts"
    const val CHANNEL_SUMMARY = "summary_milestones"

    private const val GROUP_REMINDERS = "com.rahuldevmurari.expensepro.GROUP_REMINDERS"
    private const val GROUP_FAMILY = "com.rahuldevmurari.expensepro.GROUP_FAMILY"
    private const val GROUP_PAYMENTS = "com.rahuldevmurari.expensepro.GROUP_PAYMENTS"

    private const val SUMMARY_ID_REMINDERS = 9101
    private const val SUMMARY_ID_FAMILY = 9102
    private const val SUMMARY_ID_PAYMENTS = 9103
    private const val GROUP_SUMMARY_THRESHOLD = 3

    const val EXTRA_OPEN_SCREEN = "extra_open_screen"
    const val EXTRA_WARRANTY_ID = "extra_warranty_id"
    const val EXTRA_INVITE_ID = "extra_invite_id"
    const val EXTRA_INVITE_CODE = "extra_invite_code"
    const val NOTIFICATION_ID_APP_UPDATE = 5501
    private const val NOTIFICATION_ID_TEST_INSTANT = 9999
    private const val NOTIFICATION_ID_TEST_DELAYED = 9998
    private const val PREFS_NAME = "expensepro_notif_prefs"

    private fun fmtInr(amount: Double): String = MoneyAndDateUtils.formatInrSmart(amount)

    private fun localizedContext(context: Context): Context {
        val base = context.applicationContext ?: context
        return try {
            AppLanguageManager.wrapContext(base)
        } catch (_: Throwable) {
            base
        }
    }

    /**
     * Generates a deterministic, positive notification ID >= 20_000 so individual
     * reminders, invites, and payment events never overwrite each other or collide
     * with fixed summary/system notification IDs.
     */
    fun stableNotificationId(key: String): Int {
        val positive = key.hashCode() and 0x7FFFFFFF
        return 20_000 + (positive % 1_000_000_000)
    }

    fun loadSettings(context: Context): NotificationSettings {
        return try {
            val p = (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            NotificationSettings(
                masterEnabled = p.getBoolean("master_enabled", true),
                udhaarOverdue = p.getBoolean("udhaar_overdue", true),
                recurringAlerts = p.getBoolean("recurring_alerts", true),
                budgetAlerts = p.getBoolean("budget_alerts", true),
                upcomingBills = p.getBoolean("upcoming_bills", true),
                lowBalance = p.getBoolean("low_balance", true),
                highExpense = p.getBoolean("high_expense", true),
                gullakMilestones = p.getBoolean("gullak_milestones", true),
                dailyReminders = p.getBoolean("daily_reminders", true),
                weeklyMonthlySummary = p.getBoolean("weekly_monthly_summary", true),
                smsFamilyAlerts = p.getBoolean("sms_family_alerts", true),
                mileageAlerts = p.getBoolean("mileage_alerts", true),
                highExpenseLimit = p.getFloat("high_expense_limit", 5000f).toDouble(),
                lowCashLimit = p.getFloat("low_cash_limit", 500f).toDouble(),
                lowBankLimit = p.getFloat("low_bank_limit", 2000f).toDouble(),
                preferredHour = p.getInt("preferred_hour", 9).coerceIn(0, 23),
                preferredMinute = p.getInt("preferred_minute", 0).coerceIn(0, 59),
                quietHoursEnabled = p.getBoolean("quiet_hours_enabled", true),
                quietStartHour = p.getInt("quiet_start_hour", 22).coerceIn(0, 23),
                quietStartMinute = p.getInt("quiet_start_minute", 0).coerceIn(0, 59),
                quietEndHour = p.getInt("quiet_end_hour", 7).coerceIn(0, 23),
                quietEndMinute = p.getInt("quiet_end_minute", 30).coerceIn(0, 59)
            )
        } catch (t: Throwable) {
            StartupSafety.recordException("NotificationHelper", "Failed to load notification settings; using defaults", t)
            NotificationSettings()
        }
    }

    fun saveSettings(context: Context, settings: NotificationSettings) {
        try {
            (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean("master_enabled", settings.masterEnabled)
                .putBoolean("udhaar_overdue", settings.udhaarOverdue)
                .putBoolean("recurring_alerts", settings.recurringAlerts)
                .putBoolean("budget_alerts", settings.budgetAlerts)
                .putBoolean("upcoming_bills", settings.upcomingBills)
                .putBoolean("low_balance", settings.lowBalance)
                .putBoolean("high_expense", settings.highExpense)
                .putBoolean("gullak_milestones", settings.gullakMilestones)
                .putBoolean("daily_reminders", settings.dailyReminders)
                .putBoolean("weekly_monthly_summary", settings.weeklyMonthlySummary)
                .putBoolean("sms_family_alerts", settings.smsFamilyAlerts)
                .putBoolean("mileage_alerts", settings.mileageAlerts)
                .putFloat("high_expense_limit", settings.highExpenseLimit.coerceAtLeast(100.0).toFloat())
                .putFloat("low_cash_limit", settings.lowCashLimit.coerceAtLeast(0.0).toFloat())
                .putFloat("low_bank_limit", settings.lowBankLimit.coerceAtLeast(0.0).toFloat())
                .putInt("preferred_hour", settings.preferredHour.coerceIn(0, 23))
                .putInt("preferred_minute", settings.preferredMinute.coerceIn(0, 59))
                .putBoolean("quiet_hours_enabled", settings.quietHoursEnabled)
                .putInt("quiet_start_hour", settings.quietStartHour.coerceIn(0, 23))
                .putInt("quiet_start_minute", settings.quietStartMinute.coerceIn(0, 59))
                .putInt("quiet_end_hour", settings.quietEndHour.coerceIn(0, 23))
                .putInt("quiet_end_minute", settings.quietEndMinute.coerceIn(0, 59))
                .apply()
        } catch (t: Throwable) {
            StartupSafety.recordException("NotificationHelper", "Failed to save notification settings", t)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                NotificationManagerCompat.from(context).areNotificationsEnabled()
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("NotificationHelper", "Failed to check notification permission", t)
            false
        }
    }

    /**
     * Creates separate high-priority NotificationChannels on Android 8.0+ (API 26+).
     * Safely skipped on Android 6.0 / 7.0 (API 23-25).
     */
    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val appCtx = context.applicationContext ?: context
                val locCtx = localizedContext(appCtx)
                val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return

                val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val audioAttrs = AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .build()

                val remindersChannel = NotificationChannel(
                    CHANNEL_REMINDERS,
                    locCtx.getString(R.string.notif_channel_reminders_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = locCtx.getString(R.string.notif_channel_reminders_desc)
                    enableVibration(true)
                    setSound(soundUri, audioAttrs)
                }

                val familyChannel = NotificationChannel(
                    CHANNEL_FAMILY,
                    locCtx.getString(R.string.notif_channel_family_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = locCtx.getString(R.string.notif_channel_family_desc)
                    enableVibration(true)
                    setSound(soundUri, audioAttrs)
                }

                val adminPaymentsChannel = NotificationChannel(
                    CHANNEL_ADMIN_PAYMENTS,
                    locCtx.getString(R.string.notif_channel_admin_payments_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = locCtx.getString(R.string.notif_channel_admin_payments_desc)
                    enableVibration(true)
                    setSound(soundUri, audioAttrs)
                }

                val instantChannel = NotificationChannel(
                    CHANNEL_INSTANT,
                    locCtx.getString(R.string.notif_channel_instant_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = locCtx.getString(R.string.notif_channel_instant_desc)
                    enableVibration(true)
                    setSound(soundUri, audioAttrs)
                }

                val summaryChannel = NotificationChannel(
                    CHANNEL_SUMMARY,
                    locCtx.getString(R.string.notif_channel_summary_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = locCtx.getString(R.string.notif_channel_summary_desc)
                }

                nm.createNotificationChannel(remindersChannel)
                nm.createNotificationChannel(familyChannel)
                nm.createNotificationChannel(adminPaymentsChannel)
                nm.createNotificationChannel(instantChannel)
                nm.createNotificationChannel(summaryChannel)
            } catch (t: Throwable) {
                StartupSafety.recordException("NotificationHelper", "Failed to create notification channels", t)
            }
        }
    }

    private fun defaultGroupForChannel(channelId: String): String? = when (channelId) {
        CHANNEL_REMINDERS -> GROUP_REMINDERS
        CHANNEL_FAMILY -> GROUP_FAMILY
        CHANNEL_ADMIN_PAYMENTS -> GROUP_PAYMENTS
        else -> null
    }

    private fun summaryIdForGroup(groupKey: String): Int? = when (groupKey) {
        GROUP_REMINDERS -> SUMMARY_ID_REMINDERS
        GROUP_FAMILY -> SUMMARY_ID_FAMILY
        GROUP_PAYMENTS -> SUMMARY_ID_PAYMENTS
        else -> null
    }

    private fun defaultScreenForGroup(groupKey: String): String = when (groupKey) {
        GROUP_FAMILY -> "partner"
        GROUP_PAYMENTS -> "notifications"
        else -> "notifications"
    }

    /**
     * Posts a group summary ONLY when 3 or more active notifications exist in the group;
     * cancels the summary notification if count drops below 3.
     */
    private fun updateGroupSummary(appCtx: Context, groupKey: String, channelId: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val summaryId = summaryIdForGroup(groupKey) ?: return
        try {
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val children = nm.activeNotifications.orEmpty().filter { sbn ->
                sbn.groupKey != null &&
                    sbn.notification.group == groupKey &&
                    (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 &&
                    sbn.id != summaryId
            }

            if (children.size < GROUP_SUMMARY_THRESHOLD) {
                nm.cancel(summaryId)
                return
            }

            val locCtx = localizedContext(appCtx)
            val title = when (groupKey) {
                GROUP_FAMILY -> locCtx.getString(R.string.notif_group_summary_family, children.size)
                GROUP_PAYMENTS -> locCtx.getString(R.string.notif_group_summary_payments, children.size)
                else -> locCtx.getString(R.string.notif_group_summary_reminders, children.size)
            }
            val body = locCtx.getString(R.string.notif_group_summary_body)

            val inboxStyle = NotificationCompat.InboxStyle().setSummaryText(title)
            children.take(5).forEach { sbn ->
                val childTitle = sbn.notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                if (childTitle.isNotBlank()) inboxStyle.addLine(childTitle)
            }

            val tapIntent = Intent(appCtx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_SCREEN, defaultScreenForGroup(groupKey))
            }
            val pi = PendingIntent.getActivity(
                appCtx,
                summaryId,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val summary = NotificationCompat.Builder(appCtx, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(inboxStyle)
                .setGroup(groupKey)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .build()

            NotificationManagerCompat.from(appCtx).notify(summaryId, summary)
        } catch (_: Throwable) {
        }
    }

    fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        openScreen: String = "home",
        bypassMasterCheck: Boolean = false,
        extraWarrantyId: String? = null,
        extraInviteId: String? = null,
        extraInviteCode: String? = null,
        groupKey: String? = defaultGroupForChannel(channelId),
        enableGrouping: Boolean = true,
        actions: List<NotificationCompat.Action> = emptyList()
    ): Boolean {
        val appCtx = context.applicationContext ?: context
        val settings = loadSettings(appCtx)
        if (!bypassMasterCheck && !settings.masterEnabled) return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    appCtx,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
        }

        ensureChannels(appCtx)

        val tapIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SCREEN, openScreen)
            if (!extraWarrantyId.isNullOrBlank()) {
                putExtra(EXTRA_WARRANTY_ID, extraWarrantyId)
            }
            if (!extraInviteId.isNullOrBlank()) {
                putExtra(EXTRA_INVITE_ID, extraInviteId)
            }
            if (!extraInviteCode.isNullOrBlank()) {
                putExtra(EXTRA_INVITE_CODE, extraInviteCode)
            }
        }

        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getActivity(appCtx, notificationId, tapIntent, pendingFlags)

        val builder = NotificationCompat.Builder(appCtx, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        actions.take(2).forEach { act -> builder.addAction(act) }

        val effectiveGroup = if (enableGrouping) groupKey else null
        if (!effectiveGroup.isNullOrBlank()) {
            builder.setGroup(effectiveGroup)
            builder.setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
        }

        // Android 6.0 - 7.1 (API 23-25) compatibility: explicitly set priority & sound/vibration defaults
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setPriority(NotificationCompat.PRIORITY_HIGH)
            builder.setDefaults(NotificationCompat.DEFAULT_ALL)
        } else {
            builder.setPriority(
                if (channelId == CHANNEL_SUMMARY) NotificationCompat.PRIORITY_DEFAULT
                else NotificationCompat.PRIORITY_HIGH
            )
        }

        return try {
            NotificationManagerCompat.from(appCtx).notify(notificationId, builder.build())
            if (!effectiveGroup.isNullOrBlank()) {
                updateGroupSummary(appCtx, effectiveGroup, channelId)
            }
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun cancelWithGroupRefresh(context: Context, notificationIds: List<Int>, channelId: String) {
        try {
            val appCtx = context.applicationContext ?: context
            val mgr = NotificationManagerCompat.from(appCtx)
            notificationIds.forEach { mgr.cancel(it) }
            defaultGroupForChannel(channelId)?.let { updateGroupSummary(appCtx, it, channelId) }
        } catch (_: Exception) {
        }
    }

    // --- Instant Alerts ---

    fun notifyRecurringPosted(
        context: Context,
        title: String,
        amount: Double,
        type: String,
        recId: String = "",
        ym: String = ""
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.recurringAlerts) return
        val label = if (type == "Income") "Credit" else "Debit"
        val idKey = if (recId.isNotBlank()) "rec_posted_${recId}_${ym.ifBlank { "now" }}" else "rec_posted_${title}_${ym.ifBlank { System.currentTimeMillis() / 60000 }}"
        showNotification(
            context = context,
            channelId = CHANNEL_INSTANT,
            notificationId = stableNotificationId(idKey),
            title = "Auto-Entry Added ($label)",
            body = "Auto-Entry Added: ${fmtInr(amount)} for $title",
            openScreen = "recurring"
        )
    }

    fun notifyRecurringReminder(
        context: Context,
        recId: String,
        title: String,
        amount: Double,
        type: String,
        dayOfMonth: Int
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.recurringAlerts) return
        val locCtx = localizedContext(context)
        val nTitle = locCtx.getString(R.string.rec_notif_title, title)
        val nBody = locCtx.getString(R.string.rec_notif_body, title, type, fmtInr(amount), dayOfMonth)
        showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = stableNotificationId("rec_rem_${recId}_$dayOfMonth"),
            title = nTitle,
            body = nBody,
            openScreen = "recurring"
        )
    }

    fun notifyVariableRecurringPrompt(
        context: Context,
        recId: String,
        title: String,
        estimatedAmount: Double,
        type: String,
        account: String,
        ym: String
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.recurringAlerts) return
        val estText = if (estimatedAmount > 0.0) " (est. ${fmtInr(estimatedAmount)})" else ""
        showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = stableNotificationId("rec_var_${recId}_$ym"),
            title = "Confirm Amount: $title",
            body = "Tap to enter exact $type amount for $ym$estText • $account",
            openScreen = "recurring"
        )
    }

    private fun buildActionPendingIntent(
        context: Context,
        action: String,
        requestCode: Int,
        notificationId: Int,
        module: String,
        sourceModule: String,
        itemId: String,
        title: String,
        subText: String,
        dueDate: String,
        amount: Double,
        openScreen: String,
        isIncoming: Boolean
    ): PendingIntent {
        val appCtx = context.applicationContext ?: context
        val intent = Intent(appCtx, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(NotificationActionReceiver.EXTRA_MODULE, module)
            putExtra(NotificationActionReceiver.EXTRA_SOURCE_MODULE, sourceModule)
            putExtra(NotificationActionReceiver.EXTRA_ITEM_ID, itemId)
            putExtra(NotificationActionReceiver.EXTRA_TITLE, title)
            putExtra(NotificationActionReceiver.EXTRA_SUB_TEXT, subText)
            putExtra(NotificationActionReceiver.EXTRA_DUE_DATE, dueDate)
            putExtra(NotificationActionReceiver.EXTRA_AMOUNT, amount)
            putExtra(NotificationActionReceiver.EXTRA_OPEN_SCREEN, openScreen)
            putExtra(NotificationActionReceiver.EXTRA_IS_INCOMING, isIncoming)
        }
        return PendingIntent.getBroadcast(
            appCtx,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun cancelRecurringNotifications(context: Context, recId: String, dayOfMonth: Int = -1) {
        val ids = if (dayOfMonth in 1..31) {
            listOf(stableNotificationId("rec_rem_${recId}_$dayOfMonth"))
        } else {
            (1..28).map { stableNotificationId("rec_rem_${recId}_$it") }
        }
        cancelWithGroupRefresh(context, ids, CHANNEL_REMINDERS)
    }

    fun notifyUdhaarPartialPayment(
        context: Context,
        personName: String,
        paidNow: Double,
        remaining: Double,
        isSettled: Boolean
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.udhaarOverdue) return
        val msg = if (isSettled) {
            "Hisab with $personName is now fully settled (${fmtInr(paidNow)} recorded)!"
        } else {
            "Part payment of ${fmtInr(paidNow)} recorded for $personName. Remaining: ${fmtInr(remaining)}."
        }
        showNotification(
            context = context,
            channelId = CHANNEL_INSTANT,
            notificationId = stableNotificationId("ud_part_${personName}_${System.currentTimeMillis() / 1000}"),
            title = if (isSettled) "Udhaar Settled ✅" else "Udhaar Part Payment",
            body = msg,
            openScreen = "udhaar"
        )
    }

    fun notifyUdhaarSingleOverdue(
        context: Context,
        udhaarId: String,
        personName: String,
        remainingAmount: Double,
        daysOld: Int
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.udhaarOverdue) return
        val locCtx = localizedContext(context)
        val nTitle = locCtx.getString(R.string.udhaar_notif_single_title, personName, daysOld)
        val nBody = locCtx.getString(R.string.udhaar_notif_single_body, personName, fmtInr(remainingAmount))
        showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = stableNotificationId("ud_${udhaarId}_$daysOld"),
            title = nTitle,
            body = nBody,
            openScreen = "udhaar"
        )
    }

    fun cancelUdhaarNotifications(context: Context, udhaarId: String) {
        val ids = listOf(7, 15).map { stableNotificationId("ud_${udhaarId}_$it") }
        cancelWithGroupRefresh(context, ids, CHANNEL_REMINDERS)
    }

    fun notifyGroupSplitAdded(context: Context, totalAmount: Double, personCount: Int, note: String) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.udhaarOverdue) return
        showNotification(
            context = context,
            channelId = CHANNEL_INSTANT,
            notificationId = stableNotificationId("split_${System.currentTimeMillis() / 1000}"),
            title = "Group Bill Split Added",
            body = "${fmtInr(totalAmount)} split across $personCount people (${note.ifBlank { "Group Split" }}) added to Udhaar.",
            openScreen = "udhaar"
        )
    }

    fun notifyMileageUpdate(
        context: Context,
        vehicleName: String,
        mileageKmPerUnit: Double?,
        unit: String,
        monthlyFuelTotal: Double
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.mileageAlerts) return
        val mileagePart = if (mileageKmPerUnit != null && mileageKmPerUnit > 0.0) {
            "Avg Mileage: ${String.format(Locale.US, "%.1f", mileageKmPerUnit)} km/$unit"
        } else {
            "Fuel log saved for $vehicleName"
        }
        showNotification(
            context = context,
            channelId = CHANNEL_SUMMARY,
            notificationId = stableNotificationId("fuel_$vehicleName"),
            title = "$vehicleName Mileage Update ⛽",
            body = "$mileagePart | Monthly Fuel: ${fmtInr(monthlyFuelTotal)}",
            openScreen = "fuel_mileage"
        )
    }

    fun notifyBudgetAlert(context: Context, category: String, spent: Double, limit: Double, percent: Int) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.budgetAlerts) return
        val title = if (percent >= 100) "Budget Exceeded: $category ⚠️" else "Budget $percent% Used: $category"
        showNotification(
            context = context,
            channelId = CHANNEL_INSTANT,
            notificationId = stableNotificationId("budget_${category}_$percent"),
            title = title,
            body = "Spent ${fmtInr(spent)} of ${fmtInr(limit)} monthly limit.",
            openScreen = "budgets"
        )
    }

    fun notifyBudgetThreshold(
        context: Context,
        category: String,
        spent: Double,
        limit: Double,
        thresholdPct: Int,
        yearMonth: String
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.budgetAlerts) return
        val normalizedCat = category.trim().lowercase(Locale.US)
        val markerKey = "budget_thr_${normalizedCat}_${yearMonth}_$thresholdPct"
        if (hasSentMarker(context, markerKey, "1")) return
        val locCtx = localizedContext(context)
        val pctActual = if (limit > 0.0) ((spent / limit) * 100).toInt() else thresholdPct
        val title = if (thresholdPct >= 100) {
            locCtx.getString(R.string.budget_alert_100_title, category)
        } else {
            locCtx.getString(R.string.budget_alert_80_title, category, pctActual)
        }
        val body = locCtx.getString(R.string.budget_alert_body, fmtInr(spent), fmtInr(limit), yearMonth)
        val detId = stableNotificationId("${category}_${yearMonth}_$thresholdPct")
        val shown = showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = detId,
            title = title,
            body = body,
            openScreen = "budgets"
        )
        if (shown) {
            markSent(context, markerKey, "1")
        }
    }

    fun notifyHighExpense(
        context: Context,
        amount: Double,
        category: String,
        note: String,
        txId: String = ""
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.highExpense) return
        if (amount < s.highExpenseLimit) return
        val idKey = if (txId.isNotBlank()) "high_$txId" else "high_${amount}_${category}_${System.currentTimeMillis() / 1000}"
        showNotification(
            context = context,
            channelId = CHANNEL_INSTANT,
            notificationId = stableNotificationId(idKey),
            title = "High Expense Alert (${fmtInr(amount)})",
            body = "${note.ifBlank { category }} crossed your ${fmtInr(s.highExpenseLimit)} threshold.",
            openScreen = "finance"
        )
    }

    fun notifyLowBalance(context: Context, accountName: String, balance: Double) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.lowBalance) return
        val threshold = if (accountName.equals("Cash", ignoreCase = true)) s.lowCashLimit else s.lowBankLimit
        if (balance >= threshold) return
        showNotification(
            context = context,
            channelId = CHANNEL_INSTANT,
            notificationId = if (accountName.equals("Cash", ignoreCase = true)) 4201 else 4202,
            title = "Low $accountName Balance Alert",
            body = "Your $accountName balance is ${fmtInr(balance)} (below ${fmtInr(threshold)}).",
            openScreen = "accounts"
        )
    }

    fun notifyGullakMilestone(context: Context, goalTitle: String, percent: Int, saved: Double, target: Double) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.gullakMilestones) return
        val emoji = when {
            percent >= 100 -> "🎉"
            percent >= 75 -> "🔥"
            else -> "🎯"
        }
        showNotification(
            context = context,
            channelId = CHANNEL_SUMMARY,
            notificationId = stableNotificationId("gullak_${goalTitle}_$percent"),
            title = "Gullak $percent% Reached! $emoji",
            body = "$goalTitle: ${fmtInr(saved)} saved out of ${fmtInr(target)}. Keep going!",
            openScreen = "goals"
        )
    }

    fun notifyUdhaarOverdue(context: Context, overdue7Count: Int, overdue15Count: Int, totalPending: Double) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.udhaarOverdue) return
        val summary = buildString {
            if (overdue15Count > 0) append("$overdue15Count overdue 15d+")
            if (overdue15Count > 0 && overdue7Count > 0) append(" & ")
            if (overdue7Count > 0) append("$overdue7Count pending 7d+")
        }
        if (summary.isBlank()) return
        showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = 5101,
            title = "Udhaar Overdue Reminder",
            body = "$summary (Total ${fmtInr(totalPending)}). Tap to send WhatsApp / UPI QR reminder.",
            openScreen = "udhaar"
        )
    }

    fun notifyUpcomingDue(
        context: Context,
        title: String,
        amount: Double,
        daysLeft: Int,
        itemId: String = "",
        dueDate: String = "",
        sourceModule: String = "custom",
        subInfo: String = "",
        openScreen: String = "upcoming",
        isIncoming: Boolean = false
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.upcomingBills) return
        val locCtx = localizedContext(context)
        val nTitle = when {
            isIncoming && daysLeft == 0 -> "Incoming Today: $title"
            isIncoming && daysLeft == 1 -> "Incoming Tomorrow: $title"
            isIncoming -> "Incoming in $daysLeft Days: $title"
            daysLeft == 0 -> locCtx.getString(R.string.up_notif_title_today, title)
            daysLeft == 1 -> locCtx.getString(R.string.up_notif_title_tomorrow, title)
            else -> locCtx.getString(R.string.up_notif_title_days, title, daysLeft)
        }
        val displayDate = if (dueDate.isNotBlank()) WarrantyVaultHelper.formatDisplayDate(dueDate) else when (daysLeft) {
            0 -> "Today"
            1 -> "Tomorrow"
            else -> "in $daysLeft days"
        }
        val baseBody = if (isIncoming) {
            "Expected ${fmtInr(amount)} from $title on $displayDate"
        } else {
            locCtx.getString(R.string.up_notif_body, title, fmtInr(amount), displayDate)
        }
        val nBody = if (subInfo.isNotBlank()) "$baseBody ($subInfo)" else baseBody
        val notifId = if (itemId.isNotBlank() && dueDate.isNotBlank()) {
            ("UPCOMING_${sourceModule}_${itemId}_${dueDate}_$daysLeft").hashCode()
        } else {
            val idKey = if (itemId.isNotBlank()) "up_${itemId}_$daysLeft" else "up_${title}_$daysLeft"
            stableNotificationId(idKey)
        }
        val actions = if (itemId.isNotBlank()) {
            val list = mutableListOf<NotificationCompat.Action>()
            val snoozePi = buildActionPendingIntent(
                context = context,
                action = NotificationActionReceiver.ACTION_SNOOZE,
                requestCode = ("ACT_SNZ_UP_${sourceModule}_${itemId}_$dueDate").hashCode(),
                notificationId = notifId,
                module = ReminderAlarmReceiver.MODULE_UPCOMING,
                sourceModule = sourceModule,
                itemId = itemId,
                title = title,
                subText = subInfo,
                dueDate = dueDate,
                amount = amount,
                openScreen = openScreen,
                isIncoming = isIncoming
            )
            list.add(NotificationCompat.Action(0, "Snooze", snoozePi))
            if (!isIncoming && sourceModule == "custom") {
                val paidPi = buildActionPendingIntent(
                    context = context,
                    action = NotificationActionReceiver.ACTION_MARK_PAID,
                    requestCode = ("ACT_PAID_UP_${sourceModule}_${itemId}_$dueDate").hashCode(),
                    notificationId = notifId,
                    module = ReminderAlarmReceiver.MODULE_UPCOMING,
                    sourceModule = sourceModule,
                    itemId = itemId,
                    title = title,
                    subText = subInfo,
                    dueDate = dueDate,
                    amount = amount,
                    openScreen = openScreen,
                    isIncoming = false
                )
                list.add(NotificationCompat.Action(0, "Mark Paid", paidPi))
            }
            list
        } else {
            emptyList()
        }
        showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = notifId,
            title = nTitle,
            body = nBody,
            openScreen = openScreen.ifBlank { "upcoming" },
            actions = actions
        )
    }

    fun cancelUpcomingNotifications(
        context: Context,
        itemId: String,
        sourceModule: String = "custom",
        dueDate: String = ""
    ) {
        val offsets = listOf(7, 3, 1, 0)
        val ids = buildList {
            offsets.forEach { d ->
                add(stableNotificationId("up_${itemId}_$d"))
                if (dueDate.isNotBlank()) {
                    add(("UPCOMING_${sourceModule}_${itemId}_${dueDate}_$d").hashCode())
                }
            }
        }
        cancelWithGroupRefresh(context, ids, CHANNEL_REMINDERS)
    }

    fun notifySubscriptionRenewal(
        context: Context,
        subId: String,
        name: String,
        amount: Double,
        daysLeft: Int,
        renewalDate: String
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.upcomingBills) return
        val locCtx = localizedContext(context)
        val displayDate = if (renewalDate.isNotBlank()) WarrantyVaultHelper.formatDisplayDate(renewalDate) else when (daysLeft) {
            0 -> "Today"
            1 -> "Tomorrow"
            else -> "in $daysLeft days"
        }
        val nTitle = when (daysLeft) {
            0 -> locCtx.getString(R.string.sub_notif_title_today, name)
            1 -> locCtx.getString(R.string.sub_notif_title_tomorrow, name)
            else -> locCtx.getString(R.string.sub_notif_title_days, name, daysLeft)
        }
        val nBody = locCtx.getString(R.string.sub_notif_body, name, fmtInr(amount), displayDate)
        showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = stableNotificationId("sub_${subId}_$daysLeft"),
            title = nTitle,
            body = nBody,
            openScreen = "subscriptions"
        )
    }

    fun cancelSubscriptionNotifications(context: Context, subId: String) {
        val ids = listOf(7, 3, 1, 0).map { stableNotificationId("sub_${subId}_$it") }
        cancelWithGroupRefresh(context, ids, CHANNEL_REMINDERS)
    }

    fun notifyLoanEmiDue(
        context: Context,
        loanId: String,
        loanName: String,
        emiAmount: Double,
        daysLeft: Int,
        dueDate: String,
        bankName: String = ""
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.upcomingBills) return
        val locCtx = localizedContext(context)
        val displayDate = if (dueDate.isNotBlank()) WarrantyVaultHelper.formatDisplayDate(dueDate) else when (daysLeft) {
            0 -> "Today"
            1 -> "Tomorrow"
            else -> "in $daysLeft days"
        }
        val nTitle = when (daysLeft) {
            0 -> locCtx.getString(R.string.loan_notif_title_today, loanName)
            1 -> locCtx.getString(R.string.loan_notif_title_tomorrow, loanName)
            else -> locCtx.getString(R.string.loan_notif_title_days, loanName, daysLeft)
        }
        val baseBody = when (daysLeft) {
            0 -> "$loanName EMI ${fmtInr(emiAmount)} due today ($displayDate)"
            1 -> "$loanName EMI ${fmtInr(emiAmount)} due tomorrow ($displayDate)"
            else -> "$loanName EMI ${fmtInr(emiAmount)} due in $daysLeft days ($displayDate)"
        }
        val nBody = if (bankName.isNotBlank()) "$baseBody • $bankName" else baseBody
        val notifId = if (dueDate.isNotBlank()) {
            ("LOAN_${loanId}_${dueDate}_$daysLeft").hashCode()
        } else {
            stableNotificationId("loan_${loanId}_$daysLeft")
        }
        val loanActions = listOf(
            NotificationCompat.Action(
                0,
                "Snooze",
                buildActionPendingIntent(
                    context = context,
                    action = NotificationActionReceiver.ACTION_SNOOZE,
                    requestCode = ("ACT_SNZ_LOAN_${loanId}_$dueDate").hashCode(),
                    notificationId = notifId,
                    module = ReminderAlarmReceiver.MODULE_LOAN,
                    sourceModule = "loan",
                    itemId = loanId,
                    title = loanName,
                    subText = bankName,
                    dueDate = dueDate,
                    amount = emiAmount,
                    openScreen = "loans",
                    isIncoming = false
                )
            ),
            NotificationCompat.Action(
                0,
                "Mark Paid",
                buildActionPendingIntent(
                    context = context,
                    action = NotificationActionReceiver.ACTION_MARK_PAID,
                    requestCode = ("ACT_PAID_LOAN_${loanId}_$dueDate").hashCode(),
                    notificationId = notifId,
                    module = ReminderAlarmReceiver.MODULE_LOAN,
                    sourceModule = "loan",
                    itemId = loanId,
                    title = loanName,
                    subText = bankName,
                    dueDate = dueDate,
                    amount = emiAmount,
                    openScreen = "loans",
                    isIncoming = false
                )
            )
        )
        showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = notifId,
            title = nTitle,
            body = nBody,
            openScreen = "loans",
            actions = loanActions
        )
    }

    fun cancelLoanNotifications(context: Context, loanId: String, dueDate: String = "") {
        val offsets = listOf(10, 7, 3, 1, 0)
        val ids = buildList {
            offsets.forEach { d ->
                add(stableNotificationId("loan_${loanId}_$d"))
                if (dueDate.isNotBlank()) {
                    add(("LOAN_${loanId}_${dueDate}_$d").hashCode())
                }
            }
        }
        cancelWithGroupRefresh(context, ids, CHANNEL_REMINDERS)
    }

    fun notifyDailyHisabReminder(context: Context) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.dailyReminders) return
        showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = 5201,
            title = "Daily Hisab Reminder 📝",
            body = "Don't forget to log today's cash & UPI expenses in ExpensePro!",
            openScreen = "home"
        )
    }

    fun notifyDailySafeToSpend(context: Context, safeDaily: Double, remainingDays: Int) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.dailyReminders) return
        showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = 5202,
            title = "Today's Safe-to-Spend: ${fmtInr(safeDaily)}",
            body = "Stay within ${fmtInr(safeDaily)}/day for the next $remainingDays days to hit your monthly budget.",
            openScreen = "home"
        )
    }

    fun notifyWeeklySummary(context: Context, weeklySpent: Double, weeklyIncome: Double) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.weeklyMonthlySummary) return
        showNotification(
            context = context,
            channelId = CHANNEL_SUMMARY,
            notificationId = 5301,
            title = "Weekly Expense Summary 📊",
            body = "This week: Spent ${fmtInr(weeklySpent)} | Income ${fmtInr(weeklyIncome)}. Tap to view analytics.",
            openScreen = "finance"
        )
    }

    fun notifyMonthlyPassbookAndGullak(context: Context, lastMonthName: String) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.weeklyMonthlySummary) return
        showNotification(
            context = context,
            channelId = CHANNEL_SUMMARY,
            notificationId = 5302,
            title = "$lastMonthName Passbook & Gullak Check",
            body = "Export your $lastMonthName PDF Passbook & add this month's savings to your Gullak!",
            openScreen = "finance"
        )
    }

    /**
     * Cancels any active "Update Available" notification from the status bar
     * when the app launches or once the latest version is already installed.
     */
    fun clearUpdateNotifications(context: Context) {
        try {
            val appCtx = context.applicationContext ?: context
            NotificationManagerCompat.from(appCtx).cancel(NOTIFICATION_ID_APP_UPDATE)
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                nm.activeNotifications?.forEach { sbn ->
                    val title = sbn.notification?.extras?.getCharSequence("android.title")?.toString().orEmpty()
                    val text = sbn.notification?.extras?.getCharSequence("android.text")?.toString().orEmpty()
                    val combined = "$title $text".lowercase(Locale.US)
                    if (sbn.id == NOTIFICATION_ID_APP_UPDATE ||
                        combined.contains("update available") ||
                        combined.contains("app update")
                    ) {
                        nm.cancel(sbn.tag, sbn.id)
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    // --- Family & Partner Alerts (High-Priority Separate Channel) ---

    fun notifyFamilyTransaction(
        context: Context,
        addedBy: String,
        amount: Double,
        category: String,
        note: String,
        txId: String = ""
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled || !s.smsFamilyAlerts) return
        val idKey = if (txId.isNotBlank()) "fam_tx_$txId" else "fam_${addedBy}_${amount}_${System.currentTimeMillis() / 1000}"
        showNotification(
            context = context,
            channelId = CHANNEL_FAMILY,
            notificationId = stableNotificationId(idKey),
            title = "Family Room Update 👨‍👩‍👧‍👦",
            body = "$addedBy added ${fmtInr(amount)} for ${note.ifBlank { category }}.",
            openScreen = "partner"
        )
    }

    fun notifyFamilyInvite(
        context: Context,
        fromName: String,
        groupName: String,
        inviteCode: String,
        inviteId: String
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled) return
        val markerKey = "fam_inv_notified_$inviteId"
        if (hasSentMarker(context, markerKey, "1")) return
        val locCtx = localizedContext(context)
        val safeName = fromName.ifBlank { "Family Member" }
        val safeGroup = groupName.ifBlank { "Family Group" }
        val title = locCtx.getString(R.string.family_notif_invite_title, safeName)
        val body = locCtx.getString(R.string.family_notif_invite_body, safeName, safeGroup, inviteCode)
        val shown = showNotification(
            context = context,
            channelId = CHANNEL_FAMILY,
            notificationId = stableNotificationId("fam_inv_$inviteId"),
            title = title,
            body = body,
            openScreen = "partner",
            extraInviteId = inviteId,
            extraInviteCode = inviteCode
        )
        if (shown) {
            markSent(context, markerKey, "1")
        }
    }

    // --- Admin & Payment Updates (High-Priority Separate Channel) ---

    fun notifyAdminNewPayment(
        context: Context,
        paymentId: String,
        userName: String,
        planName: String,
        amount: Double,
        isLegacyRequest: Boolean = false
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled) return
        val prefix = if (isLegacyRequest) "admin_req" else "admin_pay"
        val markerKey = "${prefix}_notified_$paymentId"
        if (hasSentMarker(context, markerKey, "1")) return
        val locCtx = localizedContext(context)
        val safeUser = userName.ifBlank { "User" }
        val safePlan = planName.ifBlank { "Plan" }
        val title = locCtx.getString(R.string.admin_notif_new_payment_title, safePlan)
        val body = locCtx.getString(R.string.admin_notif_new_payment_body, safeUser, fmtInr(amount), safePlan)
        val shown = showNotification(
            context = context,
            channelId = CHANNEL_ADMIN_PAYMENTS,
            notificationId = stableNotificationId("${prefix}_$paymentId"),
            title = title,
            body = body,
            openScreen = "admin_desk"
        )
        if (shown) {
            markSent(context, markerKey, "1")
        }
    }

    fun notifyPaymentStatusUpdate(
        context: Context,
        paymentId: String,
        planName: String,
        amount: Double,
        status: String,
        adminNote: String = ""
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled) return
        val normalized = status.trim().uppercase(Locale.US)
        if (normalized.isBlank()) return
        val markerKey = "user_pay_status_${paymentId}_$normalized"
        if (hasSentMarker(context, markerKey, "1")) return

        val locCtx = localizedContext(context)
        val safePlan = planName.ifBlank { "Plan" }
        val formattedAmt = fmtInr(amount)
        val isApproved = normalized == "VERIFIED" || normalized == "APPROVED" || normalized == "PAID" || normalized == "ACTIVE"
        val isRejected = normalized == "REJECTED" || normalized == "DECLINED"

        val title = when {
            isApproved -> locCtx.getString(R.string.pay_notif_status_verified_title, safePlan)
            isRejected -> locCtx.getString(R.string.pay_notif_status_rejected_title, safePlan)
            else -> locCtx.getString(R.string.pay_notif_status_pending_title, safePlan)
        }
        val extraNote = if (adminNote.isNotBlank()) " ($adminNote)" else ""
        val body = when {
            isApproved -> locCtx.getString(R.string.pay_notif_status_body_verified, safePlan, formattedAmt)
            isRejected -> locCtx.getString(R.string.pay_notif_status_body_rejected, safePlan, formattedAmt, extraNote)
            else -> locCtx.getString(R.string.pay_notif_status_body_pending, safePlan, formattedAmt)
        }

        val shown = showNotification(
            context = context,
            channelId = CHANNEL_ADMIN_PAYMENTS,
            notificationId = stableNotificationId("pay_stat_${paymentId}_$normalized"),
            title = title,
            body = body,
            openScreen = "notifications"
        )
        if (shown) {
            markSent(context, markerKey, "1")
        }
    }

    // --- Smart Folder Reminders ---

    fun notifyWarrantyExpiry(
        context: Context,
        warrantyId: String,
        productName: String,
        daysBefore: Int,
        expiryDate: String
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled) return
        val locCtx = localizedContext(context)
        val displayDate = WarrantyVaultHelper.formatDisplayDate(expiryDate)
        val title = when (daysBefore) {
            0 -> locCtx.getString(R.string.warranty_notif_title_today, productName)
            1 -> locCtx.getString(R.string.warranty_notif_title_tomorrow, productName)
            else -> locCtx.getString(R.string.warranty_notif_title_days, productName, daysBefore)
        }
        val body = when (daysBefore) {
            0 -> locCtx.getString(R.string.warranty_notif_body_today, productName, displayDate)
            1 -> locCtx.getString(R.string.warranty_notif_body_tomorrow, productName, displayDate)
            else -> locCtx.getString(R.string.warranty_notif_body_days, productName, daysBefore, displayDate)
        }
        showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = stableNotificationId("war_${warrantyId}_$daysBefore"),
            title = title,
            body = body,
            openScreen = "warranty_vault",
            extraWarrantyId = warrantyId
        )
    }

    fun cancelWarrantyReminderNotifications(context: Context, warrantyId: String) {
        val ids = listOf(15, 7, 1, 0).map { stableNotificationId("war_${warrantyId}_$it") }
        cancelWithGroupRefresh(context, ids, CHANNEL_REMINDERS)
    }

    fun notifyInvestmentAlert(
        context: Context,
        investmentId: String,
        name: String,
        daysBefore: Int,
        targetDate: String,
        isMaturity: Boolean
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled) return
        val locCtx = localizedContext(context)
        val displayDate = WarrantyVaultHelper.formatDisplayDate(targetDate)
        val title = if (isMaturity) {
            when (daysBefore) {
                0 -> locCtx.getString(R.string.inv_notif_mat_title_today, name)
                1 -> locCtx.getString(R.string.inv_notif_mat_title_tomorrow, name)
                else -> locCtx.getString(R.string.inv_notif_mat_title_days, name, daysBefore)
            }
        } else {
            when (daysBefore) {
                0 -> locCtx.getString(R.string.inv_notif_due_title_today, name)
                1 -> locCtx.getString(R.string.inv_notif_due_title_tomorrow, name)
                else -> locCtx.getString(R.string.inv_notif_due_title_days, name, daysBefore)
            }
        }
        val body = if (isMaturity) {
            locCtx.getString(R.string.inv_notif_mat_body, name, displayDate)
        } else {
            locCtx.getString(R.string.inv_notif_due_body, name, displayDate)
        }
        val kindTag = if (isMaturity) "mat" else "due"
        showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = stableNotificationId("inv_${investmentId}_${kindTag}_$daysBefore"),
            title = title,
            body = body,
            openScreen = "investments"
        )
    }

    fun cancelInvestmentNotifications(context: Context, investmentId: String) {
        val ids = mutableListOf<Int>()
        listOf(15, 7, 3, 1, 0).forEach { d ->
            ids.add(stableNotificationId("inv_${investmentId}_due_$d"))
            ids.add(stableNotificationId("inv_${investmentId}_mat_$d"))
        }
        cancelWithGroupRefresh(context, ids, CHANNEL_REMINDERS)
    }

    fun notifyCreditCardDue(
        context: Context,
        billId: String,
        cardName: String,
        last4: String,
        daysBefore: Int,
        dueDate: String,
        billAmount: Double
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled) return
        val locCtx = localizedContext(context)
        val cardLabel = if (last4.isNotBlank()) "$cardName (••$last4)" else cardName
        val displayDate = WarrantyVaultHelper.formatDisplayDate(dueDate)
        val title = when (daysBefore) {
            0 -> locCtx.getString(R.string.cc_notif_title_today, cardLabel)
            1 -> locCtx.getString(R.string.cc_notif_title_tomorrow, cardLabel)
            else -> locCtx.getString(R.string.cc_notif_title_days, cardLabel, daysBefore)
        }
        val body = if (billAmount > 0.0) {
            locCtx.getString(R.string.cc_notif_body_amount, cardLabel, fmtInr(billAmount), displayDate)
        } else {
            locCtx.getString(R.string.cc_notif_body_no_amount, cardLabel, displayDate)
        }
        showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = stableNotificationId("cc_${billId}_$daysBefore"),
            title = title,
            body = body,
            openScreen = "credit_card_bills"
        )
    }

    fun cancelCreditCardNotifications(context: Context, billId: String) {
        val ids = listOf(7, 3, 1, 0).map { stableNotificationId("cc_${billId}_$it") }
        cancelWithGroupRefresh(context, ids, CHANNEL_REMINDERS)
    }

    fun notifyVehicleDocExpiry(
        context: Context,
        docId: String,
        titleText: String,
        docType: String,
        daysBefore: Int,
        expiryDate: String
    ) {
        val s = loadSettings(context)
        if (!s.masterEnabled) return
        val locCtx = localizedContext(context)
        val label = "$titleText ($docType)"
        val displayDate = WarrantyVaultHelper.formatDisplayDate(expiryDate)
        val title = when (daysBefore) {
            0 -> locCtx.getString(R.string.vdoc_notif_title_today, label)
            1 -> locCtx.getString(R.string.vdoc_notif_title_tomorrow, label)
            else -> locCtx.getString(R.string.vdoc_notif_title_days, label, daysBefore)
        }
        val body = when (daysBefore) {
            0 -> locCtx.getString(R.string.vdoc_notif_body_today, label, displayDate)
            1 -> locCtx.getString(R.string.vdoc_notif_body_tomorrow, label, displayDate)
            else -> locCtx.getString(R.string.vdoc_notif_body_days, label, daysBefore, displayDate)
        }
        showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = stableNotificationId("vdoc_${docId}_$daysBefore"),
            title = title,
            body = body,
            openScreen = "vehicle_docs"
        )
    }

    fun cancelVehicleDocNotifications(context: Context, docId: String) {
        val ids = listOf(15, 7, 3, 1, 0).map { stableNotificationId("vdoc_${docId}_$it") }
        cancelWithGroupRefresh(context, ids, CHANNEL_REMINDERS)
    }

    // --- Test Notifications ---

    fun sendTestNotification(context: Context): Boolean {
        val locCtx = localizedContext(context)
        return showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = NOTIFICATION_ID_TEST_INSTANT,
            title = locCtx.getString(R.string.notif_test_instant_title),
            body = locCtx.getString(R.string.notif_test_instant_body),
            openScreen = "notifications",
            bypassMasterCheck = true,
            enableGrouping = false
        )
    }

    fun notifyDelayedTestNotification(context: Context): Boolean {
        val locCtx = localizedContext(context)
        return showNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = NOTIFICATION_ID_TEST_DELAYED,
            title = locCtx.getString(R.string.notif_test_delayed_title),
            body = locCtx.getString(R.string.notif_test_delayed_body),
            openScreen = "notifications",
            bypassMasterCheck = true,
            enableGrouping = false
        )
    }

    // Deduplication helpers for alarms, WorkManager & cloud event listeners
    fun hasSentMarker(context: Context, key: String, markerValue: String): Boolean {
        val p = (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return p.getString("sent_$key", "") == markerValue
    }

    fun markSent(context: Context, key: String, markerValue: String) {
        (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("sent_$key", markerValue)
            .apply()
    }
}
