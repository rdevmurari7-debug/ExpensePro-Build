package com.rahuldevmurari.expensepro.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

enum class SavingPlanInterval(
    val key: String,
    val minDays: Int,
    val cycleDays: Double
) {
    DAILY("DAILY", 1, 1.0),
    WEEKLY("WEEKLY", 7, 7.0),
    HALF_MONTHLY("HALF_MONTHLY", 15, 15.0),
    MONTHLY("MONTHLY", 30, 30.4375),
    QUARTERLY("QUARTERLY", 90, 91.3125),
    HALF_YEARLY("HALF_YEARLY", 180, 182.625),
    YEARLY("YEARLY", 365, 365.25);

    companion object {
        fun fromKey(key: String?): SavingPlanInterval? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
        }
    }
}

data class SavingPlanOption(
    val interval: SavingPlanInterval,
    val isEnabled: Boolean,
    val amountPerCycle: Double,
    val cyclesCount: Int
)

data class SavingPlanCalculation(
    val remainingAmount: Double,
    val remainingDays: Int,
    val targetDateValid: Boolean,
    val options: List<SavingPlanOption>
)

/**
 * Pure calculator for Gullak target saving plans across all 7 intervals:
 * Daily, Weekly (7d), Half-Month (15d), Monthly, Quarterly (3m), Half-Yearly (6m), Yearly (12m).
 */
object GullakSavingPlanCalculator {
    private const val ONE_DAY_MS = 86_400_000L

    fun defaultTargetDateString(monthsAhead: Int = 6): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.MONTH, monthsAhead)
        return formatTargetDate(cal.timeInMillis)
    }

    fun formatTargetDate(timeMillis: Long): String {
        return SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(timeMillis))
    }

    /**
     * Parses target deadline strings in common formats:
     * - "dd MMM yyyy" (e.g. "31 Dec 2026")
     * - "yyyy-MM-dd" (e.g. "2026-12-31")
     * - "dd/MM/yyyy" or "dd-MM-yyyy"
     * - "MMM yyyy" / "MMMM yyyy" (e.g. "Dec 2026" -> last day of that month)
     */
    fun parseTargetDateMillis(deadline: String): Long? {
        val clean = deadline.trim()
        if (clean.isBlank()) return null

        val exactFormats = listOf(
            "dd MMM yyyy",
            "d MMM yyyy",
            "yyyy-MM-dd",
            "dd/MM/yyyy",
            "dd-MM-yyyy",
            "MMM dd, yyyy",
            "MMMM dd, yyyy"
        )
        for (pattern in exactFormats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val parsed = sdf.parse(clean)
                if (parsed != null) {
                    return startOfDayMillis(parsed.time)
                }
            } catch (_: Throwable) {
                // Try next format
            }
        }

        val monthYearFormats = listOf("MMM yyyy", "MMMM yyyy", "MM/yyyy", "yyyy-MM")
        for (pattern in monthYearFormats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val parsed = sdf.parse(clean)
                if (parsed != null) {
                    val cal = Calendar.getInstance().apply {
                        time = parsed
                        set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                    }
                    return startOfDayMillis(cal.timeInMillis)
                }
            } catch (_: Throwable) {
                // Try next format
            }
        }

        return null
    }

    fun calculate(
        targetAmount: Double,
        savedAmount: Double,
        deadline: String,
        nowMillis: Long = System.currentTimeMillis()
    ): SavingPlanCalculation {
        val remaining = (targetAmount - savedAmount).coerceAtLeast(0.0)
        val targetMillis = parseTargetDateMillis(deadline)
        val todayMillis = startOfDayMillis(nowMillis)
        val remainingDays = if (targetMillis != null) {
            ((targetMillis - todayMillis) / ONE_DAY_MS).toInt()
        } else {
            -1
        }
        val targetValid = targetMillis != null && remainingDays >= 1

        val options = SavingPlanInterval.entries.map { interval ->
            val enabled = targetValid && remainingDays >= interval.minDays && remaining > 0.0
            if (enabled) {
                val exactCycles = (remainingDays.toDouble() / interval.cycleDays).coerceAtLeast(1.0)
                val installment = ceil(remaining / exactCycles).coerceAtMost(remaining)
                val displayCycles = exactCycles.toInt().coerceAtLeast(1)
                SavingPlanOption(
                    interval = interval,
                    isEnabled = true,
                    amountPerCycle = installment,
                    cyclesCount = displayCycles
                )
            } else {
                SavingPlanOption(
                    interval = interval,
                    isEnabled = false,
                    amountPerCycle = 0.0,
                    cyclesCount = 0
                )
            }
        }

        return SavingPlanCalculation(
            remainingAmount = remaining,
            remainingDays = remainingDays.coerceAtLeast(0),
            targetDateValid = targetValid,
            options = options
        )
    }

    private fun startOfDayMillis(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
