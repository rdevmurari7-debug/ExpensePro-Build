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
import java.text.NumberFormat
import java.util.Locale

class ExpenseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val prefs = context.applicationContext.getSharedPreferences(WIDGET_UI_PREFS, Context.MODE_PRIVATE)
        val accText = prefs.getString(KEY_ACC_DISPLAY, "₹0") ?: "₹0"
        val cashText = prefs.getString(KEY_CASH_DISPLAY, "₹0") ?: "₹0"
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId, accText, cashText)
        }
    }

    companion object {
        const val EXTRA_OPEN_ADD_TX = "extra_open_add_tx"
        private const val WIDGET_UI_PREFS = "expensepro_widget_display"
        private const val KEY_ACC_DISPLAY = "acc_display"
        private const val KEY_CASH_DISPLAY = "cash_display"

        private fun formatCurrency(value: Double): String {
            val nf = NumberFormat.getNumberInstance(Locale("en", "IN"))
            nf.maximumFractionDigits = 0
            return if (value < 0) "-₹${nf.format(-value)}" else "₹${nf.format(value)}"
        }

        fun updateWidgetBalances(context: Context, accountBalance: Double, cashBalance: Double) {
            val appCtx = context.applicationContext
            val accText = formatCurrency(accountBalance)
            val cashText = formatCurrency(cashBalance)

            appCtx.getSharedPreferences(WIDGET_UI_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ACC_DISPLAY, accText)
                .putString(KEY_CASH_DISPLAY, cashText)
                .apply()

            refreshAllWidgets(appCtx, accText, cashText)
        }

        fun clearWidgetDisplayOnSignOut(context: Context) {
            val appCtx = context.applicationContext
            appCtx.getSharedPreferences(WIDGET_UI_PREFS, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
            refreshAllWidgets(appCtx, "Sign in", "Sign in")
        }

        private fun refreshAllWidgets(context: Context, accText: String, cashText: String) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, ExpenseWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                for (id in ids) {
                    updateSingleWidget(context, manager, id, accText, cashText)
                }
            } catch (_: Exception) {
            }
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
            accText: String,
            cashText: String
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_expense_balance)
            views.setTextViewText(R.id.widget_account_balance, accText)
            views.setTextViewText(R.id.widget_cash_balance, cashText)

            val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openAppPending = PendingIntent.getActivity(context, 7001, openAppIntent, pendingFlags)
            views.setOnClickPendingIntent(R.id.widget_root, openAppPending)

            val addTxIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_ADD_TX, true)
            }
            val addTxPending = PendingIntent.getActivity(context, 7002, addTxIntent, pendingFlags)
            views.setOnClickPendingIntent(R.id.widget_add_expense_btn, addTxPending)

            manager.updateAppWidget(widgetId, views)
        }
    }
}
