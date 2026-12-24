package com.rahuldevmurari.expensepro.util

import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.round

/**
 * Centralized, API 23+ safe money formatting, decimal input validation,
 * and strict multi-format date parsing / sorting helpers for ExpensePro.
 *
 * Supported date formats:
 * - yyyy-MM-dd (canonical storage format)
 * - dd-MM-yyyy
 * - dd/MM/yyyy
 * - yyyy/MM/dd
 */
object MoneyAndDateUtils {

    data class DateParts(
        val year: Int,
        val month: Int, // 1..12
        val day: Int    // 1..31
    ) {
        val epochDay: Long
            get() = toEpochDay(year, month, day)

        fun toIsoString(): String =
            String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    /**
     * Validates decimal currency/numeric input:
     * - Allows only digits and at most one decimal point '.'
     * - Restricts fractional digits to [maxDecimals] (default 2 for paise)
     * - Allows whole numbers without decimal point (e.g. "500") and decimals (e.g. "500.50", ".50", "500.")
     */
    fun sanitizeDecimalInput(raw: String, maxDecimals: Int = 2): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        var dotSeen = false
        var decimalsAfterDot = 0
        for (ch in raw) {
            when {
                ch.isDigit() -> {
                    if (dotSeen) {
                        if (decimalsAfterDot < maxDecimals) {
                            sb.append(ch)
                            decimalsAfterDot++
                        }
                    } else {
                        sb.append(ch)
                    }
                }
                ch == '.' && maxDecimals > 0 && !dotSeen -> {
                    dotSeen = true
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    /**
     * Formats an existing Double cleanly for pre-filling editable text fields:
     * whole numbers render without ".0" / ".00" (e.g. "500"),
     * decimals render up to 2 decimal places without redundant trailing zero unless 2 decimals exist
     * (e.g. 500.50 -> "500.50", 500.25 -> "500.25", 0.0 -> "").
     */
    fun formatEditableDecimal(value: Double, blankIfZero: Boolean = false): String {
        if (blankIfZero && abs(value) < 0.005) return ""
        val rounded = roundTo2(value)
        return if (hasPaise(rounded)) {
            String.format(Locale.US, "%.2f", rounded)
        } else {
            rounded.toLong().toString()
        }
    }

    /**
     * Rounds a Double to 2 decimal places safely to prevent floating-point noise (e.g. 500.00000001).
     */
    fun roundTo2(amount: Double): Double {
        if (!amount.isFinite()) return 0.0
        val r = round(amount * 100.0) / 100.0
        return if (r == -0.0) 0.0 else r
    }

    /**
     * Returns true if the rounded amount has non-zero paise (fractional part).
     */
    fun hasPaise(amount: Double): Boolean {
        val rounded = roundTo2(abs(amount))
        val paise = round((rounded - floor(rounded)) * 100.0).toInt()
        return paise != 0
    }

    /**
     * Formats a non-negative number with Indian grouping (##,##,##0 or ##,##,##0.00).
     */
    fun formatIndianNumber(absAmount: Double, forceTwoDecimals: Boolean): String {
        val rounded = roundTo2(abs(absAmount))
        val whole = floor(rounded + 1e-9).toLong()
        val paise = round((rounded - whole) * 100.0).toInt().coerceIn(0, 99)

        val wholeStr = formatIndianInteger(whole)
        return if (forceTwoDecimals || paise != 0) {
            String.format(Locale.US, "%s.%02d", wholeStr, paise)
        } else {
            wholeStr
        }
    }

    private fun formatIndianInteger(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.substring(digits.length - 3)
        val remaining = digits.substring(0, digits.length - 3)
        val sb = StringBuilder()
        var i = remaining.length
        while (i > 0) {
            val start = (i - 2).coerceAtLeast(0)
            if (sb.isNotEmpty()) sb.insert(0, ',')
            sb.insert(0, remaining.substring(start, i))
            i = start
        }
        sb.append(',').append(lastThree)
        return sb.toString()
    }

    /**
     * Smart INR display formatting across the app:
     * - Non-zero paise (e.g., 500.50) -> "₹500.50"
     * - Exact whole rupee (e.g., 500.0) -> "₹500"
     * - Negative values -> "-₹500" or "-₹500.50"
     * - Indian comma grouping (₹1,25,450 or ₹1,25,450.50)
     */
    fun formatInrSmart(amount: Double): String {
        val rounded = roundTo2(amount)
        val sign = if (rounded < 0.0) "-" else ""
        return "${sign}₹${formatIndianNumber(abs(rounded), forceTwoDecimals = false)}"
    }

    /**
     * Classic Indian bank-style formatting for Home Net Worth, Account Balance, and Cash Balance:
     * - Always shows 2 decimal places with Indian comma grouping
     * - Positive or zero -> "₹2,022.02 Cr"
     * - Negative -> "₹500.50 Dr" (absolute value, never "-₹500.50")
     */
    fun formatInrBankCrDr(amount: Double): String {
        val rounded = roundTo2(amount)
        val suffix = if (rounded < 0.0) "Dr" else "Cr"
        return "₹${formatIndianNumber(abs(rounded), forceTwoDecimals = true)} $suffix"
    }

    /**
     * Plain numeric string for CSV/Excel numeric columns without currency symbol or commas:
     * - Exact whole number -> "500"
     * - Non-zero paise -> "500.50"
     */
    fun formatPlainSmart(amount: Double): String {
        val rounded = roundTo2(amount)
        return if (hasPaise(rounded)) {
            String.format(Locale.US, "%.2f", rounded)
        } else {
            rounded.toLong().toString()
        }
    }

    /**
     * Plain bank-style string for PDF / CSV balance display using "Rs." when needed.
     */
    fun formatRsBankCrDr(amount: Double): String {
        val rounded = roundTo2(amount)
        val suffix = if (rounded < 0.0) "Dr" else "Cr"
        return "Rs.${formatIndianNumber(abs(rounded), forceTwoDecimals = true)} $suffix"
    }

    /**
     * Parses a date string in yyyy-MM-dd, dd-MM-yyyy, dd/MM/yyyy, or yyyy/MM/dd into [DateParts].
     * Returns null if unparseable or out of valid calendar bounds.
     */
    fun parseDateParts(dateStr: String?): DateParts? {
        if (dateStr.isNullOrBlank()) return null
        val cleaned = dateStr.trim().takeWhile { it != 'T' && it != ' ' }
        val sep = when {
            cleaned.contains('-') -> '-'
            cleaned.contains('/') -> '/'
            else -> return null
        }
        val parts = cleaned.split(sep)
        if (parts.size != 3) return null

        val p0 = parts[0].toIntOrNull() ?: return null
        val p1 = parts[1].toIntOrNull() ?: return null
        val p2 = parts[2].toIntOrNull() ?: return null

        val year: Int
        val month: Int
        val day: Int

        if (parts[0].length == 4 || p0 > 31) {
            // yyyy-MM-dd or yyyy/MM/dd
            year = p0
            month = p1
            day = p2
        } else if (parts[2].length == 4 || p2 > 31) {
            // dd-MM-yyyy or dd/MM/yyyy
            day = p0
            month = p1
            year = p2
        } else {
            return null
        }

        if (year !in 1900..2999 || month !in 1..12 || day !in 1..31) return null
        return DateParts(year = year, month = month, day = day)
    }

    /**
     * Howard Hinnant's exact civil-date-to-epoch-day algorithm (days since 1970-01-01).
     * 100% API 23+ safe with zero timezone or DST drift.
     */
    fun toEpochDay(year: Int, month: Int, day: Int): Long {
        val y = (year - if (month <= 2) 1 else 0).toLong()
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val m = month.toLong()
        val doy = (153 * (m + if (m > 2) -3 else 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    /**
     * Converts a transaction date string to an epoch day key, falling back to [fallbackTimestamp]
     * if the date string is malformed or missing.
     */
    fun parseToEpochDay(dateStr: String?, fallbackTimestamp: Long = 0L): Long {
        parseDateParts(dateStr)?.let { return it.epochDay }
        if (fallbackTimestamp > 0L) {
            val cal = Calendar.getInstance().apply { timeInMillis = fallbackTimestamp }
            return toEpochDay(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
            )
        }
        return Long.MIN_VALUE
    }

    fun matchesYearMonth(
        dateStr: String?,
        year: Int,
        month1Based: Int,
        fallbackTimestamp: Long = 0L
    ): Boolean {
        val parts = parseDateParts(dateStr)
        if (parts != null) {
            return parts.year == year && parts.month == month1Based
        }
        if (fallbackTimestamp > 0L) {
            val cal = Calendar.getInstance().apply { timeInMillis = fallbackTimestamp }
            return cal.get(Calendar.YEAR) == year && (cal.get(Calendar.MONTH) + 1) == month1Based
        }
        return false
    }

    fun extractDayOfMonth(dateStr: String?, fallbackTimestamp: Long = 0L): Int? {
        parseDateParts(dateStr)?.let { return it.day }
        if (fallbackTimestamp > 0L) {
            val cal = Calendar.getInstance().apply { timeInMillis = fallbackTimestamp }
            return cal.get(Calendar.DAY_OF_MONTH)
        }
        return null
    }

    fun isDateInRange(
        dateStr: String?,
        startDateStr: String?,
        endDateStr: String?,
        fallbackTimestamp: Long = 0L
    ): Boolean {
        val txDay = parseToEpochDay(dateStr, fallbackTimestamp)
        if (txDay == Long.MIN_VALUE) return false
        val startDay = if (!startDateStr.isNullOrBlank()) parseDateParts(startDateStr)?.epochDay else null
        val endDay = if (!endDateStr.isNullOrBlank()) parseDateParts(endDateStr)?.epochDay else null
        if (startDay != null && txDay < startDay) return false
        if (endDay != null && txDay > endDay) return false
        return true
    }

    /**
     * Local device calendar today as a civil epoch day (timezone-safe, API 23+).
     */
    fun todayEpochDay(): Long {
        val cal = Calendar.getInstance()
        return toEpochDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /**
     * Local device calendar today formatted canonically as yyyy-MM-dd.
     */
    fun todayIsoString(): String {
        val cal = Calendar.getInstance()
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /**
     * End of local today (23:59:59.999) in epoch milliseconds.
     */
    fun todayEndMillis(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    /**
     * Returns true strictly when [dateStr] parses to a calendar day after local today.
     */
    fun isFutureIsoDate(dateStr: String?): Boolean {
        val parts = parseDateParts(dateStr) ?: return false
        return parts.epochDay > todayEpochDay()
    }

    /**
     * Returns local today's ISO date when [dateStr] is blank or in the future,
     * otherwise returns the trimmed [dateStr].
     */
    fun clampToTodayIso(dateStr: String?): String {
        val cleaned = dateStr?.trim().orEmpty()
        if (cleaned.isEmpty() || isFutureIsoDate(cleaned)) {
            return todayIsoString()
        }
        return cleaned
    }

    /**
     * App UI ordering: newest transaction date on top (DESC),
     * secondary tie-breaker: createdAt/timestamp DESC, then id DESC.
     */
    fun sortTransactionsDescending(list: List<TransactionEntity>): List<TransactionEntity> {
        if (list.size <= 1) return list
        return list.map { it to FormatUtils.cachedEpochDay(it.date, it.timestamp) }
            .sortedWith(
                compareByDescending<Pair<TransactionEntity, Long>> { it.second }
                    .thenByDescending { it.first.timestamp }
                    .thenByDescending { it.first.id }
            )
            .map { it.first }
    }

    /**
     * Bank passbook & export ordering: oldest transaction date first (ASC),
     * secondary tie-breaker: createdAt/timestamp ASC, then id ASC.
     */
    fun sortTransactionsAscending(list: List<TransactionEntity>): List<TransactionEntity> {
        if (list.size <= 1) return list
        return list.map { it to FormatUtils.cachedEpochDay(it.date, it.timestamp) }
            .sortedWith(
                compareBy<Pair<TransactionEntity, Long>> { it.second }
                    .thenBy { it.first.timestamp }
                    .thenBy { it.first.id }
            )
            .map { it.first }
    }

    /**
     * Signed cash-flow impact of a transaction for Running Balance computation:
     * - Income -> +amount
     * - Expense -> -amount
     * - Transfer (internal between own accounts) -> 0.0 net worth impact
     */
    fun signedImpact(tx: TransactionEntity): Double {
        if (tx.isTransferEntry) return 0.0
        return when (tx.type) {
            "Income" -> tx.amount
            "Expense" -> -tx.amount
            else -> 0.0
        }
    }

    /**
     * Computes Opening Balance strictly BEFORE [periodStartEpochDay] across all transactions.
     * Used by PDF Passbook, Excel, and CA/Tax FY reports so backdated entries prior to the
     * selected range are accurately reflected in Opening & Running Balances.
     */
    fun computeOpeningBalance(
        allTransactions: List<TransactionEntity>,
        periodStartEpochDay: Long?
    ): Double {
        if (periodStartEpochDay == null) return 0.0
        var sum = 0.0
        for (tx in allTransactions) {
            val day = FormatUtils.cachedEpochDay(tx.date, tx.timestamp)
            if (day != Long.MIN_VALUE && day < periodStartEpochDay) {
                sum += signedImpact(tx)
            }
        }
        return roundTo2(sum)
    }
}
