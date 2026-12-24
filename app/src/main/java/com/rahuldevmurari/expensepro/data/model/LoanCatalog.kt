package com.rahuldevmurari.expensepro.data.model

import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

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

    /**
     * Recalculates remaining EMI or tenure after an actual part-prepayment.
     * Mode: "Reduce Tenure" (keeps EMI same, shortens tenure) or "Reduce EMI" (keeps remaining tenure, lowers EMI).
     * Returns Triple(newRemainingPrincipal, newEmi, newTotalTenureMonths).
     */
    fun recalculateAfterPrepayment(
        loan: LoanEntity,
        prepaymentAmount: Double,
        mode: String
    ): Triple<Double, Double, Int> {
        val newPrincipal = MoneyAndDateUtils.roundTo2(max(0.0, loan.effectiveRemainingPrincipal - max(0.0, prepaymentAmount)))
        if (newPrincipal <= 0.01) {
            return Triple(0.0, loan.emi, loan.paidEmis.coerceAtLeast(1))
        }
        val monthlyRate = max(0.0, loan.interestRatePercent) / 12.0 / 100.0
        val currentRemainingMonths = loan.remainingTenureMonths.coerceAtLeast(1)

        if (mode.equals("Reduce EMI", ignoreCase = true)) {
            val newEmi = if (monthlyRate > 0.0) {
                val factor = (1.0 + monthlyRate).pow(currentRemainingMonths.toDouble())
                MoneyAndDateUtils.roundTo2((newPrincipal * monthlyRate * factor) / (factor - 1.0))
            } else {
                MoneyAndDateUtils.roundTo2(newPrincipal / currentRemainingMonths)
            }
            return Triple(newPrincipal, newEmi, loan.tenureMonths.coerceAtLeast(loan.paidEmis + currentRemainingMonths))
        }

        // Default: Reduce Tenure
        val keepEmi = loan.emi.coerceAtLeast(1.0)
        val newRemainingMonths = if (monthlyRate > 0.0) {
            val monthlyInterest = newPrincipal * monthlyRate
            if (keepEmi <= monthlyInterest) {
                currentRemainingMonths
            } else {
                val n = -ln(1.0 - (monthlyInterest / keepEmi)) / ln(1.0 + monthlyRate)
                ceil(n).toInt().coerceAtLeast(1)
            }
        } else {
            ceil(newPrincipal / keepEmi).toInt().coerceAtLeast(1)
        }
        val newTotalTenure = (loan.paidEmis + newRemainingMonths).coerceAtLeast(1)
        return Triple(newPrincipal, keepEmi, newTotalTenure)
    }

    /**
     * Generates a full month-by-month amortization schedule (Paid history + Upcoming reducing-balance forecast).
     */
    fun computeAmortizationSchedule(loan: LoanEntity, maxMonths: Int = 360): List<LoanAmortizationRow> {
        val rows = mutableListOf<LoanAmortizationRow>()
        val sortedHistory = loan.history.sortedBy { it.date }
        val sortedRates = loan.rateHistory.sortedBy { it.effectiveDate }

        var runningBalance = loan.amount.coerceAtLeast(loan.effectiveRemainingPrincipal)
        var monthIdx = 1

        // 1. Real recorded history rows (Paid EMIs & Prepayments)
        sortedHistory.forEach { h ->
            val opening = MoneyAndDateUtils.roundTo2(runningBalance)
            val closing = MoneyAndDateUtils.roundTo2(max(0.0, opening - h.principalPortion))
            rows += LoanAmortizationRow(
                monthNumber = monthIdx++,
                monthLabel = h.date.ifBlank { "Paid" },
                openingBalance = opening,
                emiOrPayment = h.amount,
                principal = h.principalPortion,
                interest = h.interestPortion,
                closingBalance = closing,
                ratePercent = effectiveRateOnDate(loan, sortedRates, h.date),
                isPaid = true,
                isPrepayment = h.type.equals("PREPAY", ignoreCase = true)
            )
            runningBalance = closing
        }

        // If user has paidEmis recorded without detailed history, anchor upcoming from effectiveRemainingPrincipal
        runningBalance = loan.effectiveRemainingPrincipal
        if (loan.isClosed || runningBalance <= 0.01) return rows

        // 2. Projected upcoming schedule using current remaining balance & effective rate changes
        var dueIso = loan.effectiveNextDueDate.ifBlank { MoneyAndDateUtils.todayIsoString() }
        val emiVal = loan.emi.coerceAtLeast(0.0)
        if (emiVal <= 0.0) return rows

        var count = 0
        while (runningBalance > 0.01 && count < maxMonths) {
            val ratePct = effectiveRateOnDate(loan, sortedRates, dueIso)
            val (interestPart, principalPart) = computeReducingBalanceSplit(runningBalance, ratePct, emiVal)
            if (principalPart <= 0.005 && interestPart >= emiVal) {
                // Guard against infinite loop if EMI <= monthly interest
                val opening = MoneyAndDateUtils.roundTo2(runningBalance)
                rows += LoanAmortizationRow(
                    monthNumber = monthIdx++,
                    monthLabel = dueIso,
                    openingBalance = opening,
                    emiOrPayment = emiVal,
                    principal = 0.0,
                    interest = interestPart,
                    closingBalance = opening,
                    ratePercent = ratePct,
                    isPaid = false,
                    isPrepayment = false
                )
                break
            }
            val opening = MoneyAndDateUtils.roundTo2(runningBalance)
            val actualPayment = MoneyAndDateUtils.roundTo2(principalPart + interestPart)
            val closing = MoneyAndDateUtils.roundTo2(max(0.0, opening - principalPart))
            rows += LoanAmortizationRow(
                monthNumber = monthIdx++,
                monthLabel = dueIso,
                openingBalance = opening,
                emiOrPayment = actualPayment,
                principal = principalPart,
                interest = interestPart,
                closingBalance = closing,
                ratePercent = ratePct,
                isPaid = false,
                isPrepayment = false
            )
            runningBalance = closing
            dueIso = advanceLoanDateByOneMonth(dueIso, loan.emiDueDay)
            count++
        }
        return rows
    }

    private fun effectiveRateOnDate(
        loan: LoanEntity,
        sortedRates: List<LoanRateChangeEntry>,
        isoDate: String
    ): Double {
        if (sortedRates.isEmpty() || isoDate.isBlank()) return loan.interestRatePercent
        var active = sortedRates.first().oldRate.takeIf { it > 0.0 } ?: loan.interestRatePercent
        for (rc in sortedRates) {
            if (rc.effectiveDate.isNotBlank() && rc.effectiveDate <= isoDate) {
                active = rc.newRate
            }
        }
        return active
    }
}

data class LoanAmortizationRow(
    val monthNumber: Int,
    val monthLabel: String,
    val openingBalance: Double,
    val emiOrPayment: Double,
    val principal: Double,
    val interest: Double,
    val closingBalance: Double,
    val ratePercent: Double,
    val isPaid: Boolean,
    val isPrepayment: Boolean
)

data class TripMemberSummary(
    val name: String,
    val paid: Double,
    val share: Double,
    val net: Double // positive = should receive, negative = owes
)

data class TripSettlementTransfer(
    val from: String,
    val to: String,
    val amount: Double
)

object TripSplitCalculator {

    /**
     * Computes member Paid / Share / Net summary and minimum-transfer settlement plan.
     */
    fun computeSettlement(
        members: List<String>,
        expenses: List<TransactionEntity>
    ): Pair<List<TripMemberSummary>, List<TripSettlementTransfer>> {
        val cleanMembers = members.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanMembers.isEmpty()) return emptyList<TripMemberSummary>() to emptyList()

        val paidMap = linkedMapOf<String, Double>()
        val shareMap = linkedMapOf<String, Double>()
        cleanMembers.forEach {
            paidMap[it] = 0.0
            shareMap[it] = 0.0
        }

        expenses.filter { it.type.equals("Expense", ignoreCase = true) && !it.isInternalTransfer && it.amount > 0.0 }.forEach { tx ->
            val payer = tx.paidByMember.trim().takeIf { it in paidMap } ?: cleanMembers.first()
            paidMap[payer] = (paidMap[payer] ?: 0.0) + tx.amount

            if (tx.splitMode.equals("EXACT", ignoreCase = true) && !tx.exactMemberShares.isNullOrEmpty()) {
                tx.exactMemberShares.forEach { (m, amt) ->
                    val name = m.trim()
                    if (name in shareMap && amt > 0.0) {
                        shareMap[name] = (shareMap[name] ?: 0.0) + amt
                    }
                }
            } else {
                val participants = tx.splitBetweenMembers
                    ?.map { it.trim() }
                    ?.filter { it in shareMap }
                    ?.takeIf { it.isNotEmpty() }
                    ?: cleanMembers
                val each = tx.amount / participants.size
                participants.forEach { p ->
                    shareMap[p] = (shareMap[p] ?: 0.0) + each
                }
            }
        }

        val summaries = cleanMembers.map { name ->
            val paid = MoneyAndDateUtils.roundTo2(paidMap[name] ?: 0.0)
            val share = MoneyAndDateUtils.roundTo2(shareMap[name] ?: 0.0)
            TripMemberSummary(
                name = name,
                paid = paid,
                share = share,
                net = MoneyAndDateUtils.roundTo2(paid - share)
            )
        }

        // Greedy minimum-transfer algorithm
        val debtors = summaries.filter { it.net < -0.01 }.map { it.name to (-it.net) }.toMutableList()
        val creditors = summaries.filter { it.net > 0.01 }.map { it.name to it.net }.toMutableList()
        val transfers = mutableListOf<TripSettlementTransfer>()

        var di = 0
        var ci = 0
        while (di < debtors.size && ci < creditors.size) {
            val (dName, dAmt) = debtors[di]
            val (cName, cAmt) = creditors[ci]
            val settled = MoneyAndDateUtils.roundTo2(min(dAmt, cAmt))
            if (settled > 0.01) {
                transfers += TripSettlementTransfer(from = dName, to = cName, amount = settled)
            }
            val remD = MoneyAndDateUtils.roundTo2(dAmt - settled)
            val remC = MoneyAndDateUtils.roundTo2(cAmt - settled)
            if (remD <= 0.01) di++ else debtors[di] = dName to remD
            if (remC <= 0.01) ci++ else creditors[ci] = cName to remC
        }

        return summaries to transfers
    }

    /**
     * Computes pairwise net settlement transfers for Family shared transactions in a month.
     */
    fun computeFamilySettlement(
        memberSpendMap: Map<String, Double>
    ): List<TripSettlementTransfer> {
        val entries = memberSpendMap.entries.filter { it.key.isNotBlank() }
        if (entries.size < 2) return emptyList()
        val avg = entries.sumOf { it.value } / entries.size
        val debtors = entries.map { it.key to MoneyAndDateUtils.roundTo2(avg - it.value) }.filter { it.second > 0.01 }.toMutableList()
        val creditors = entries.map { it.key to MoneyAndDateUtils.roundTo2(it.value - avg) }.filter { it.second > 0.01 }.toMutableList()
        val out = mutableListOf<TripSettlementTransfer>()
        var di = 0
        var ci = 0
        while (di < debtors.size && ci < creditors.size) {
            val (dName, dAmt) = debtors[di]
            val (cName, cAmt) = creditors[ci]
            val amt = MoneyAndDateUtils.roundTo2(min(dAmt, cAmt))
            if (amt > 0.01) out += TripSettlementTransfer(dName, cName, amt)
            val remD = MoneyAndDateUtils.roundTo2(dAmt - amt)
            val remC = MoneyAndDateUtils.roundTo2(cAmt - amt)
            if (remD <= 0.01) di++ else debtors[di] = dName to remD
            if (remC <= 0.01) ci++ else creditors[ci] = cName to remC
        }
        return out
    }
}
