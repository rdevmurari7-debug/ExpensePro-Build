package com.rahuldevmurari.expensepro.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.rahuldevmurari.expensepro.MainActivity
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.QuickTemplate
import com.rahuldevmurari.expensepro.util.AppLanguageManager
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils

/**
 * Privacy-safe Home Screen Widget:
 * Shows ONLY "This Month Spend" and "Today's Spend" (strictly NO Net Worth / Account / Cash balance).
 * Provides 4 1-tap actions: + Expense, + Income, and top 2 Quick Expense shortcuts.
 */
class ExpenseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val state = loadWidgetState(context)
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId, state)
        }
    }

    data class WidgetState(
        val monthSpendText: String,
        val todaySpendText: String,
        val quick1Label: String,
        val quick1Id: String,
        val quick1Amount: Double,
        val quick1Note: String,
        val quick2Label: String,
        val quick2Id: String,
        val quick2Amount: Double,
        val quick2Note: String,
        val isSignedOut: Boolean = false
    )

    companion object {
        const val EXTRA_OPEN_ADD_TX = "extra_open_add_tx"
        const val EXTRA_OPEN_QUICK_TYPE = "extra_open_quick_type"
        const val EXTRA_APPLY_TEMPLATE_ID = "extra_apply_template_id"
        const val EXTRA_QUICK_AMOUNT = "extra_quick_amount"
        const val EXTRA_QUICK_NOTE = "extra_quick_note"

        private const val WIDGET_UI_PREFS = "expensepro_widget_display"
        private const val KEY_MONTH_SPEND = "month_spend_display"
        private const val KEY_TODAY_SPEND = "today_spend_display"
        private const val KEY_SIGNED_OUT = "is_signed_out"
        private const val KEY_Q1_LABEL = "q1_label"
        private const val KEY_Q1_ID = "q1_id"
        private const val KEY_Q1_AMT = "q1_amt"
        private const val KEY_Q1_NOTE = "q1_note"
        private const val KEY_Q2_LABEL = "q2_label"
        private const val KEY_Q2_ID = "q2_id"
        private const val KEY_Q2_AMT = "q2_amt"
        private const val KEY_Q2_NOTE = "q2_note"

        private fun formatCurrency(value: Double): String = MoneyAndDateUtils.formatInrSmart(value)

        private fun buildTemplateLabel(title: String, amount: Double): String {
            val shortTitle = title.trim().take(12)
            return "$shortTitle ${formatCurrency(amount)}"
        }

        private fun loadWidgetState(context: Context): WidgetState {
            val p = context.applicationContext.getSharedPreferences(WIDGET_UI_PREFS, Context.MODE_PRIVATE)
            val signedOut = p.getBoolean(KEY_SIGNED_OUT, false)
            return WidgetState(
                monthSpendText = p.getString(KEY_MONTH_SPEND, "₹0") ?: "₹0",
                todaySpendText = p.getString(KEY_TODAY_SPEND, "₹0") ?: "₹0",
                quick1Label = p.getString(KEY_Q1_LABEL, "Chai ₹20") ?: "Chai ₹20",
                quick1Id = p.getString(KEY_Q1_ID, "") ?: "",
                quick1Amount = p.getFloat(KEY_Q1_AMT, 20f).toDouble(),
                quick1Note = p.getString(KEY_Q1_NOTE, "Chai") ?: "Chai",
                quick2Label = p.getString(KEY_Q2_LABEL, "Auto ₹50") ?: "Auto ₹50",
                quick2Id = p.getString(KEY_Q2_ID, "") ?: "",
                quick2Amount = p.getFloat(KEY_Q2_AMT, 50f).toDouble(),
                quick2Note = p.getString(KEY_Q2_NOTE, "Auto") ?: "Auto",
                isSignedOut = signedOut
            )
        }

        fun updateWidgetSpending(
            context: Context,
            monthSpend: Double,
            todaySpend: Double,
            templates: List<QuickTemplate>
        ) {
            val appCtx = context.applicationContext
            val monthText = formatCurrency(monthSpend.coerceAtLeast(0.0))
            val todayText = formatCurrency(todaySpend.coerceAtLeast(0.0))

            val t1 = templates.getOrNull(0)
            val t2 = templates.getOrNull(1)

            val q1Label = if (t1 != null) buildTemplateLabel(t1.title, t1.amount) else "Chai ₹20"
            val q1Id = t1?.id.orEmpty()
            val q1Amt = t1?.amount ?: 20.0
            val q1Note = t1?.title ?: "Chai"

            val q2Label = if (t2 != null) buildTemplateLabel(t2.title, t2.amount) else "Auto ₹50"
            val q2Id = t2?.id.orEmpty()
            val q2Amt = t2?.amount ?: 50.0
            val q2Note = t2?.title ?: "Auto"

            appCtx.getSharedPreferences(WIDGET_UI_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_MONTH_SPEND, monthText)
                .putString(KEY_TODAY_SPEND, todayText)
                .putBoolean(KEY_SIGNED_OUT, false)
                .putString(KEY_Q1_LABEL, q1Label)
                .putString(KEY_Q1_ID, q1Id)
                .putFloat(KEY_Q1_AMT, q1Amt.toFloat())
                .putString(KEY_Q1_NOTE, q1Note)
                .putString(KEY_Q2_LABEL, q2Label)
                .putString(KEY_Q2_ID, q2Id)
                .putFloat(KEY_Q2_AMT, q2Amt.toFloat())
                .putString(KEY_Q2_NOTE, q2Note)
                .apply()

            refreshAllWidgets(appCtx)
        }

        fun updateSpendTotalsOnly(
            context: Context,
            monthSpend: Double,
            todaySpend: Double
        ) {
            val appCtx = context.applicationContext
            appCtx.getSharedPreferences(WIDGET_UI_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_MONTH_SPEND, formatCurrency(monthSpend.coerceAtLeast(0.0)))
                .putString(KEY_TODAY_SPEND, formatCurrency(todaySpend.coerceAtLeast(0.0)))
                .putBoolean(KEY_SIGNED_OUT, false)
                .apply()
            refreshAllWidgets(appCtx)
        }

        fun clearWidgetDisplayOnSignOut(context: Context) {
            val appCtx = context.applicationContext
            val locCtx = runCatching { AppLanguageManager.wrapContext(appCtx) }.getOrDefault(appCtx)
            val signInText = locCtx.getString(R.string.widget_sign_in)
            appCtx.getSharedPreferences(WIDGET_UI_PREFS, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .putBoolean(KEY_SIGNED_OUT, true)
                .putString(KEY_MONTH_SPEND, signInText)
                .putString(KEY_TODAY_SPEND, signInText)
                .apply()
            refreshAllWidgets(appCtx)
        }

        private fun refreshAllWidgets(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, ExpenseWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                val state = loadWidgetState(context)
                for (id in ids) {
                    updateSingleWidget(context, manager, id, state)
                }
            } catch (_: Exception) {
            }
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
            state: WidgetState
        ) {
            val locCtx = runCatching { AppLanguageManager.wrapContext(context) }.getOrDefault(context)
            val views = RemoteViews(context.packageName, R.layout.widget_expense_balance)

            views.setTextViewText(R.id.widget_title, locCtx.getString(R.string.app_name))
            views.setTextViewText(R.id.widget_privacy_badge, locCtx.getString(R.string.widget_privacy_badge))
            views.setTextViewText(R.id.widget_month_spend_label, locCtx.getString(R.string.widget_month_spend))
            views.setTextViewText(R.id.widget_today_spend_label, locCtx.getString(R.string.widget_today_spend))
            views.setTextViewText(R.id.widget_month_spend_value, state.monthSpendText)
            views.setTextViewText(R.id.widget_today_spend_value, state.todaySpendText)
            views.setTextViewText(R.id.widget_add_expense_btn, locCtx.getString(R.string.widget_add_expense))
            views.setTextViewText(R.id.widget_add_income_btn, locCtx.getString(R.string.widget_add_income))
            views.setTextViewText(R.id.widget_quick_1_btn, state.quick1Label)
            views.setTextViewText(R.id.widget_quick_2_btn, state.quick2Label)

            val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            // Root -> open app
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(context, 7001, openAppIntent, pendingFlags)
            )

            // + Expense
            val addExpenseIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_ADD_TX, true)
                putExtra(EXTRA_OPEN_QUICK_TYPE, "Expense")
            }
            views.setOnClickPendingIntent(
                R.id.widget_add_expense_btn,
                PendingIntent.getActivity(context, 7002, addExpenseIntent, pendingFlags)
            )

            // + Income
            val addIncomeIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_ADD_TX, true)
                putExtra(EXTRA_OPEN_QUICK_TYPE, "Income")
            }
            views.setOnClickPendingIntent(
                R.id.widget_add_income_btn,
                PendingIntent.getActivity(context, 7003, addIncomeIntent, pendingFlags)
            )

            // Quick Shortcut 1
            val quick1Intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_ADD_TX, true)
                putExtra(EXTRA_OPEN_QUICK_TYPE, "Expense")
                if (state.quick1Id.isNotBlank()) putExtra(EXTRA_APPLY_TEMPLATE_ID, state.quick1Id)
                putExtra(EXTRA_QUICK_AMOUNT, state.quick1Amount)
                putExtra(EXTRA_QUICK_NOTE, state.quick1Note)
            }
            views.setOnClickPendingIntent(
                R.id.widget_quick_1_btn,
                PendingIntent.getActivity(context, 7004, quick1Intent, pendingFlags)
            )

            // Quick Shortcut 2
            val quick2Intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_ADD_TX, true)
                putExtra(EXTRA_OPEN_QUICK_TYPE, "Expense")
                if (state.quick2Id.isNotBlank()) putExtra(EXTRA_APPLY_TEMPLATE_ID, state.quick2Id)
                putExtra(EXTRA_QUICK_AMOUNT, state.quick2Amount)
                putExtra(EXTRA_QUICK_NOTE, state.quick2Note)
            }
            views.setOnClickPendingIntent(
                R.id.widget_quick_2_btn,
                PendingIntent.getActivity(context, 7005, quick2Intent, pendingFlags)
            )

            manager.updateAppWidget(widgetId, views)
        }
    }
}
