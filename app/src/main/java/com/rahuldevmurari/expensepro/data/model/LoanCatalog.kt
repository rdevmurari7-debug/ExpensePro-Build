package com.rahuldevmurari.expensepro.data.model

import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Indian market loan catalog, lender presets, account helpers, and EMI schedule math.
 */
object LoanCatalog {

    const val CUSTOM_LOAN_TYPE = "Custom Loan Type"

    val INDIAN_LOAN_TYPES: List<String> = listOf(
        "Home Loan",
        "Solar / Rooftop Solar Loan",
        "Car / Four-Wheeler Loan",
        "Bike / Two-Wheeler Loan",
        "Electric Vehicle (EV) Loan",
        "Personal Loan",
        "Gold Loan",
        "Education Loan",
        "Business Loan",
        "MSME / Mudra Loan",
        "Loan Against Property (LAP)",
        "Loan Against FD / Shares / Mutual Funds",
        "Home Improvement / Renovation Loan",
        "Agriculture / KCC Loan",
        "Consumer Durable / Gadget / Mobile EMI",
        "Furniture / Appliance No-Cost EMI",
        "Equipment / Machinery Loan",
        "Medical / Health Loan",
        "Travel / Wedding Loan",
        "Credit Card EMI",
        "Cooperative / Society Loan",
        "Family / Private Loan",
        CUSTOM_LOAN_TYPE
    )

    val INDIAN_LENDERS: List<String> = listOf(
        "SBI",
        "HDFC Bank",
        "ICICI Bank",
        "Axis Bank",
        "Bank of Baroda",
        "PNB",
        "Kotak Mahindra Bank",
        "Canara Bank",
        "Union Bank of India",
        "Bank of India",
        "Indian Bank",
        "IndusInd Bank",
        "IDFC FIRST Bank",
        "Yes Bank",
        "Federal Bank",
        "Bajaj Finserv",
        "Tata Capital",
        "HDFC Credila",
        "Muthoot Finance",
        "Manappuram Finance",
        "Hero FinCorp",
        "TVS Credit",
        "HDB Financial Services",
        "L&T Finance",
        "Mahindra Finance",
        "Sundaram Finance",
        "Cholamandalam",
        "LIC Housing Finance",
        "PNB Housing Finance",
        "Shriram Finance",
        "Aditya Birla Capital",
        "Local Bank / Cooperative",
        "Family / Private Lender"
    )

    val PAYMENT_ACCOUNTS: List<String> = listOf(
        "Bank",
        "Cash",
        "UPI / Wallet",
        "Credit Card"
    )

    val UPCOMING_CATEGORIES: List<String> = listOf(
        "Bill",
        "Rent",
        "Utilities",
        "Society / Maint.",
        "Insurance",
        "Tax",
        "School Fees",
        "Salary / Payout",
        "Recharge / Internet",
        "Other"
    )

    val UPCOMING_FREQUENCIES: List<String> = listOf(
        "One-Time",
        "Monthly",
        "Yearly"
    )

    /**
     * Masks an alphanumeric loan account/reference number cleanly, showing only last 4 chars.
     * Example: "SBIN0009123456" -> "••••3456"
     */
    fun maskLoanAccountNumber(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        return if (clean.length <= 4) {
            "••••$clean"
        } else {
            "••••${clean.takeLast(4)}"
        }
    }

    /**
     * Computes reducing-balance split for a single EMI payment.
     * If annualRatePercent <= 0, applies flat principal reduction equal to EMI.
     * Returns Pair(interestComponent, principalComponent), both rounded to 2 decimals.
     */
    fun computeReducingBalanceSplit(
        remainingPrincipal: Double,
        annualRatePercent: Double,
        emiAmount: Double
    ): Pair<Double, Double> {
        val principal = max(0.0, remainingPrincipal)
        val emi = max(0.0, emiAmount)
        if (principal <= 0.0 || emi <= 0.0) return 0.0 to 0.0

        val interestPortion = if (annualRatePercent > 0.0) {
            val monthlyRate = annualRatePercent / 12.0 / 100.0
            MoneyAndDateUtils.roundTo2(min(emi, principal * monthlyRate))
        } else {
            0.0
        }
        val principalPortion = MoneyAndDateUtils.roundTo2(min(principal, max(0.0, emi - interestPortion)))
        return interestPortion to principalPortion
    }

    /**
     * Advances a loan due date ISO string strictly by 1 calendar month while preserving [dueDay]
     * (clamped to the target month's last valid day, e.g. 28/29/30/31).
     */
    fun advanceLoanDateByOneMonth(currentDueIso: String, dueDay: Int): String {
        val parts = MoneyAndDateUtils.parseDateParts(currentDueIso)
        val safeDueDay = dueDay.coerceIn(1, 31)
        val cal = Calendar.getInstance()
        if (parts != null) {
            cal.set(Calendar.YEAR, parts.year)
            cal.set(Calendar.MONTH, parts.month - 1)
            cal.set(Calendar.DAY_OF_MONTH, 1)
        } else {
            cal.set(Calendar.DAY_OF_MONTH, 1)
        }
        cal.add(Calendar.MONTH, 1)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, min(safeDueDay, maxDay))
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    /**
     * Computes next upcoming ISO date matching [dayOfMonth] relative to local today.
     * If [alreadyPostedThisMonth] is true, jumps to next month.
     */
    fun nextRecurringDueDateIso(dayOfMonth: Int, alreadyPostedThisMonth: Boolean): String {
        val todayCal = Calendar.getInstance()
        val safeDay = dayOfMonth.coerceIn(1, 28)
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val maxThisMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, min(safeDay, maxThisMonth))
        if (alreadyPostedThisMonth || cal.get(Calendar.DAY_OF_MONTH) < todayCal.get(Calendar.DAY_OF_MONTH)) {
            if (alreadyPostedThisMonth) {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, 1)
                cal.set(Calendar.DAY_OF_MONTH, min(safeDay, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            // If not posted yet and dayOfMonth < today, keep this month so it clearly shows Overdue.
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    /**
     * Advances a custom upcoming bill date by its frequency ("Monthly" or "Yearly").
     */
    fun advanceDateByFrequency(isoDate: String, frequency: String): String {
        val parts = MoneyAndDateUtils.parseDateParts(isoDate)
        val cal = Calendar.getInstance()
        val originalDay = parts?.day ?: cal.get(Calendar.DAY_OF_MONTH)
        if (parts != null) {
            cal.set(Calendar.YEAR, parts.year)
            cal.set(Calendar.MONTH, parts.month - 1)
            cal.set(Calendar.DAY_OF_MONTH, 1)
        } else {
            cal.set(Calendar.DAY_OF_MONTH, 1)
        }
        when {
            frequency.equals("Monthly", ignoreCase = true) -> cal.add(Calendar.MONTH, 1)
            frequency.equals("Yearly", ignoreCase = true) -> cal.add(Calendar.YEAR, 1)
            else -> return isoDate
        }
        cal.set(Calendar.DAY_OF_MONTH, min(originalDay, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
}
