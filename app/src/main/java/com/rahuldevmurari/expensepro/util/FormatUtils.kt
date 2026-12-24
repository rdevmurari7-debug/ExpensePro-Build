package com.rahuldevmurari.expensepro.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe singleton formatter & bounded epoch-day cache to eliminate per-row
 * SimpleDateFormat / date-string parsing allocations during Compose scrolling and sorting.
 * 100% API 23+ compatible.
 */
object FormatUtils {

    private val isoFormatLocal = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    }

    private val shortMonthFormatLocal = ThreadLocal.withInitial {
        SimpleDateFormat("MMM", Locale.US)
    }

    private val monthYearDefaultLocal = object : ThreadLocal<Pair<String, SimpleDateFormat>>() {
        override fun initialValue(): Pair<String, SimpleDateFormat> {
            val tag = Locale.getDefault().toLanguageTag()
            return tag to SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        }
    }

    private val displayDateDefaultLocal = object : ThreadLocal<Pair<String, SimpleDateFormat>>() {
        override fun initialValue(): Pair<String, SimpleDateFormat> {
            val tag = Locale.getDefault().toLanguageTag()
            return tag to SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        }
    }

    private val epochDayCache = ConcurrentHashMap<String, Long>(256)
    private const val MAX_CACHE_SIZE = 4096

    fun formatIso(date: Date): String = isoFormatLocal.get()!!.format(date)

    fun formatIso(calendar: Calendar): String = isoFormatLocal.get()!!.format(calendar.time)

    fun formatShortMonth(calendar: Calendar): String = shortMonthFormatLocal.get()!!.format(calendar.time)

    fun formatMonthYear(year: Int, monthZeroIndexed: Int): String {
        val currentTag = Locale.getDefault().toLanguageTag()
        var cached = monthYearDefaultLocal.get()
        if (cached == null || cached.first != currentTag) {
            cached = currentTag to SimpleDateFormat("MMMM yyyy", Locale.getDefault())
            monthYearDefaultLocal.set(cached)
        }
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroIndexed)
        }
        return cached.second.format(cal.time)
    }

    fun formatMonthYear(calendar: Calendar): String {
        return formatMonthYear(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH))
    }

    fun formatDisplayDate(timeMillis: Long): String {
        val currentTag = Locale.getDefault().toLanguageTag()
        var cached = displayDateDefaultLocal.get()
        if (cached == null || cached.first != currentTag) {
            cached = currentTag to SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            displayDateDefaultLocal.set(cached)
        }
        return cached.second.format(Date(timeMillis))
    }

    fun formatInr(amount: Double): String = MoneyAndDateUtils.formatInrSmart(amount)

    fun formatInrBankCrDr(amount: Double): String = MoneyAndDateUtils.formatInrBankCrDr(amount)

    /**
     * Fast cached civil epoch-day lookup for transaction date strings.
     * Falls back to [fallbackTimestamp] only when [dateStr] is malformed or blank.
     */
    fun cachedEpochDay(dateStr: String?, fallbackTimestamp: Long = 0L): Long {
        if (!dateStr.isNullOrBlank()) {
            val cached = epochDayCache[dateStr]
            if (cached != null) return cached
            val parsed = MoneyAndDateUtils.parseDateParts(dateStr)?.epochDay
            if (parsed != null) {
                if (epochDayCache.size > MAX_CACHE_SIZE) {
                    epochDayCache.clear()
                }
                epochDayCache[dateStr] = parsed
                return parsed
            }
        }
        return MoneyAndDateUtils.parseToEpochDay(dateStr, fallbackTimestamp)
    }

    fun clearDateCache() {
        epochDayCache.clear()
    }
}
