package com.rahuldevmurari.expensepro.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class PendingUpiReminder(
    val id: String,
    val amount: Double,
    val payee: String,
    val sourceApp: String,
    val timestamp: Long,
    val rawSnippet: String = ""
) {
    fun toDateString(): String {
        return try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestamp))
        } catch (_: Throwable) {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        }
    }

    fun toPrefilledNote(): String {
        val cleanPayee = payee.trim()
        val cleanApp = sourceApp.trim()
        return when {
            cleanPayee.isNotBlank() && cleanApp.isNotBlank() -> "$cleanPayee ($cleanApp)"
            cleanPayee.isNotBlank() -> cleanPayee
            cleanApp.isNotBlank() -> "UPI via $cleanApp"
            else -> "UPI Payment"
        }
    }
}

/**
 * Local-only queue for detected UPI debit notifications awaiting manual confirmation.
 * NEVER writes to Firestore or the main expense ledger automatically.
 */
object PendingUpiStore {
    private const val PREFS_NAME = "expensepro_pending_upi_queue_prefs"
    private const val KEY_ITEMS_JSON = "pending_upi_items_json"
    private const val DEDUP_WINDOW_MS = 2L * 60L * 1000L // 2 minutes
    private const val MAX_QUEUE_SIZE = 30

    private val lock = Any()
    private val _pendingItems = MutableStateFlow<List<PendingUpiReminder>>(emptyList())
    val pendingItems: StateFlow<List<PendingUpiReminder>> = _pendingItems.asStateFlow()

    fun refresh(context: Context): List<PendingUpiReminder> {
        synchronized(lock) {
            val loaded = readFromPrefs(context.applicationContext)
            _pendingItems.value = loaded
            return loaded
        }
    }

    fun findById(context: Context, id: String): PendingUpiReminder? {
        if (id.isBlank()) return null
        return refresh(context).firstOrNull { it.id == id }
    }

    /**
     * Adds a detected UPI debit to the local pending queue unless an identical-amount
     * payment was already captured within the last 2 minutes.
     * Returns the stored [PendingUpiReminder], or null if deduplicated/invalid.
     */
    fun addIfNotDuplicate(
        context: Context,
        amount: Double,
        payee: String,
        sourceApp: String,
        timestamp: Long = System.currentTimeMillis(),
        rawSnippet: String = ""
    ): PendingUpiReminder? {
        if (amount <= 0.0) return null
        val appCtx = context.applicationContext
        synchronized(lock) {
            val current = readFromPrefs(appCtx).toMutableList()
            val isDuplicate = current.any { existing ->
                abs(existing.amount - amount) < 0.01 &&
                    abs(timestamp - existing.timestamp) <= DEDUP_WINDOW_MS
            }
            if (isDuplicate) {
                _pendingItems.value = current
                return null
            }

            val item = PendingUpiReminder(
                id = "upi_${timestamp}_${(1000..9999).random()}",
                amount = amount,
                payee = payee.trim().take(80),
                sourceApp = sourceApp.trim().take(40),
                timestamp = timestamp,
                rawSnippet = rawSnippet.trim().take(160)
            )
            current.add(0, item)
            val trimmed = if (current.size > MAX_QUEUE_SIZE) current.take(MAX_QUEUE_SIZE) else current
            writeToPrefs(appCtx, trimmed)
            _pendingItems.value = trimmed
            return item
        }
    }

    fun remove(context: Context, id: String) {
        if (id.isBlank()) return
        val appCtx = context.applicationContext
        synchronized(lock) {
            val updated = readFromPrefs(appCtx).filterNot { it.id == id }
            writeToPrefs(appCtx, updated)
            _pendingItems.value = updated
        }
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        return try {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val componentName = ComponentName(context, UpiNotificationListenerService::class.java)
            val expectedFull = componentName.flattenToString()
            val expectedShort = componentName.flattenToShortString()
            flat.split(":").any { entry ->
                val trimmed = entry.trim()
                trimmed.equals(expectedFull, ignoreCase = true) ||
                    trimmed.equals(expectedShort, ignoreCase = true) ||
                    (trimmed.contains(context.packageName, ignoreCase = true) &&
                        trimmed.contains("UpiNotificationListenerService", ignoreCase = true))
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("PendingUpiStore", "Failed checking notification listener status", t)
            false
        }
    }

    fun openNotificationListenerSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (t: Throwable) {
            StartupSafety.recordException("PendingUpiStore", "Failed opening notification listener settings", t)
        }
    }

    private fun readFromPrefs(appCtx: Context): List<PendingUpiReminder> {
        return try {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_ITEMS_JSON, null) ?: return emptyList()
            val arr = JSONArray(raw)
            val result = ArrayList<PendingUpiReminder>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val amount = obj.optDouble("amount", 0.0)
                if (id.isBlank() || amount <= 0.0) continue
                result.add(
                    PendingUpiReminder(
                        id = id,
                        amount = amount,
                        payee = obj.optString("payee", ""),
                        sourceApp = obj.optString("sourceApp", "UPI"),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                        rawSnippet = obj.optString("rawSnippet", "")
                    )
                )
            }
            result.sortedByDescending { it.timestamp }
        } catch (t: Throwable) {
            StartupSafety.recordException("PendingUpiStore", "Failed reading pending UPI queue", t)
            emptyList()
        }
    }

    private fun writeToPrefs(appCtx: Context, items: List<PendingUpiReminder>) {
        try {
            val arr = JSONArray()
            items.forEach { item ->
                val obj = JSONObject().apply {
                    put("id", item.id)
                    put("amount", item.amount)
                    put("payee", item.payee)
                    put("sourceApp", item.sourceApp)
                    put("timestamp", item.timestamp)
                    put("rawSnippet", item.rawSnippet)
                }
                arr.put(obj)
            }
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_ITEMS_JSON, arr.toString()).commit()
        } catch (t: Throwable) {
            StartupSafety.recordException("PendingUpiStore", "Failed writing pending UPI queue", t)
        }
    }
}
