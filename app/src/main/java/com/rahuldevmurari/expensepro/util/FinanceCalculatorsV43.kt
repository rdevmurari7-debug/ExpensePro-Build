package com.rahuldevmurari.expensepro.util

import com.rahuldevmurari.expensepro.data.model.CreditCardBill
import com.rahuldevmurari.expensepro.data.model.InvestmentItem
import com.rahuldevmurari.expensepro.data.model.LoanEntity
import com.rahuldevmurari.expensepro.data.model.RecurringEntry
import com.rahuldevmurari.expensepro.data.model.SubscriptionEntity
import com.rahuldevmurari.expensepro.data.model.UpcomingEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class CashflowEvent(
    val dateIso: String,
    val title: String,
    val source: String, // "Recurring", "EMI", "Subscription", "Investment", "Credit Card", "Upcoming"
    val amount: Double, // positive = inflow, negative = outflow
    val balanceAfter: Double
)

data class CashflowDayPoint(
    val dateIso: String,
    val shortLabel: String,
    val balance: Double,
    val delta: Double
)

data class CashflowForecastResult(
    val startingBalance: Double,
    val closingBalance: Double,
    val lowestBalance: Double,
    val lowestDateIso: String,
    val threshold: Double,
    val dailyPoints: List<CashflowDayPoint>,
    val events: List<CashflowEvent>,
    val belowThresholdDates: List<Pair<String, Double>>,
    val negativeBalanceDates: List<Pair<String, Double>>
)

data class LoanPrepaymentResult(
    val originalMonths: Int,
    val newMonths: Int,
    val monthsSaved: Int,
    val originalTotalInterest: Double,
    val newTotalInterest: Double,
    val interestSaved: Double,
    val newPayoffMonthLabel: String,
    val isPaymentInsufficient: Boolean
)

object FinanceCalculatorsV43 {

    fun calculateCashflowForecast(
        windowDays: Int,
        startingBalance: Double,
        threshold: Double,
        recurringEntries: List<RecurringEntry>,
        loans: List<LoanEntity>,
        subscriptions: List<SubscriptionEntity>,
        investments: List<InvestmentItem>,
        creditCardBills: List<CreditCardBill>,
        upcoming: List<UpcomingEntity>,
        todayCal: Calendar = Calendar.getInstance()
    ): CashflowForecastResult {
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val shortFmt = SimpleDateFormat("d MMM", Locale.getDefault())
        val baseCal = Calendar.getInstance().apply {
            timeInMillis = todayCal.timeInMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val scheduledByDate = mutableMapOf<String, MutableList<Triple<String, String, Double>>>()
        fun addScheduled(dateIso: String, title: String, source: String, signedAmount: Double) {
            if (signedAmount == 0.0) return
            scheduledByDate.getOrPut(dateIso) { mutableListOf() }
                .add(Triple(title, source, signedAmount))
        }

        val startIso = isoFmt.format(baseCal.time)
        val endCal = (baseCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, windowDays) }
        val endIso = isoFmt.format(endCal.time)

        val dateList = mutableListOf<Pair<Calendar, String>>()
        for (i in 0..windowDays) {
            val c = (baseCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, i) }
            dateList.add(c to isoFmt.format(c.time))
        }
        val windowSet = dateList.map { it.second }.toSet()

        // 1. Active Recurring Entries (dayOfMonth 1..28)
        recurringEntries.filter { it.isActive && it.amount > 0.0 }.forEach { rec ->
            val isIncome = rec.type.equals("Income", ignoreCase = true) || rec.type.equals("Credit", ignoreCase = true)
            val signed = if (isIncome) rec.amount else -rec.amount
            dateList.forEach { (c, iso) ->
                val dom = c.get(Calendar.DAY_OF_MONTH)
                val ym = iso.take(7)
                if (dom == rec.dayOfMonth && !(iso == startIso && rec.lastPostedMonth == ym)) {
                    addScheduled(iso, rec.title, "Recurring", signed)
                }
            }
        }

        // 2. Active Loans / EMIs (monthly on startDate day-of-month, clamped to 28)
        loans.filter { it.emi > 0.0 }.forEach { loan ->
            val startParts = MoneyAndDateUtils.parseDateParts(loan.startDate)
            val dueDay = (startParts?.day ?: 5).coerceIn(1, 28)
            dateList.forEach { (c, iso) ->
                if (c.get(Calendar.DAY_OF_MONTH) == dueDay) {
                    addScheduled(iso, "${loan.name} EMI", "EMI", -loan.emi)
                }
            }
        }

        // 3. Subscriptions (next renewal falling in window)
        subscriptions.filter { it.amount > 0.0 }.forEach { sub ->
            val endParts = MoneyAndDateUtils.parseDateParts(sub.endDate)
            val startParts = MoneyAndDateUtils.parseDateParts(sub.startDate)
            val candidateIso = when {
                endParts != null && endParts.toIsoString() in windowSet -> endParts.toIsoString()
                endParts != null && endParts.toIsoString() >= startIso && endParts.toIsoString() <= endIso -> endParts.toIsoString()
                else -> {
                    val day = (startParts?.day ?: 1).coerceIn(1, 28)
                    val matched = dateList.firstOrNull { (c, _) -> c.get(Calendar.DAY_OF_MONTH) == day }?.second
                    matched
                }
            }
            if (candidateIso != null && candidateIso in windowSet) {
                addScheduled(candidateIso, sub.name, "Subscription", -sub.amount)
            }
        }

        // 4. Investments due (SIP / LIC / RD / PPF)
        investments.filter { it.principalAmount > 0.0 && !it.frequency.equals("One-time", ignoreCase = true) }.forEach { inv ->
            val nextDueParts = MoneyAndDateUtils.parseDateParts(inv.nextDueDate)
            if (nextDueParts != null) {
                val iso = nextDueParts.toIsoString()
                if (iso in windowSet) {
                    addScheduled(iso, inv.name, "Investment", -inv.principalAmount)
                }
            } else if (inv.frequency.equals("Monthly", ignoreCase = true)) {
                val dueDay = (MoneyAndDateUtils.parseDateParts(inv.startDate)?.day ?: 5).coerceIn(1, 28)
                dateList.forEach { (c, iso) ->
                    if (c.get(Calendar.DAY_OF_MONTH) == dueDay) {
                        addScheduled(iso, inv.name, "Investment", -inv.principalAmount)
                    }
                }
            }
        }

        // 5. Credit Card Bills due
        creditCardBills.filter { it.billAmount > 0.0 }.forEach { cc ->
            val parts = MoneyAndDateUtils.parseDateParts(cc.dueDate)
            if (parts != null) {
                val iso = parts.toIsoString()
                if (iso in windowSet && cc.lastPaidDate != cc.dueDate) {
                    addScheduled(iso, "${cc.cardName} Bill", "Credit Card", -cc.billAmount)
                }
            }
        }

        // 6. Upcoming Payments (Pending / Expected / In Progress)
        upcoming.filter { it.amount > 0.0 && !it.status.equals("Paid", ignoreCase = true) }.forEach { u ->
            val parts = MoneyAndDateUtils.parseDateParts(u.dueDate)
            if (parts != null) {
                val iso = parts.toIsoString()
                if (iso in windowSet) {
                    val signed = if (u.status.equals("Expected", ignoreCase = true)) u.amount else -u.amount
                    addScheduled(iso, u.desc, "Upcoming", signed)
                }
            }
        }

        var runningBalance = MoneyAndDateUtils.roundTo2(startingBalance)
        var lowestBalance = runningBalance
        var lowestDateIso = startIso
        val dailyPoints = mutableListOf<CashflowDayPoint>()
        val events = mutableListOf<CashflowEvent>()
        val belowDates = mutableListOf<Pair<String, Double>>()
        val negativeDates = mutableListOf<Pair<String, Double>>()

        for ((c, iso) in dateList) {
            val dayEvents = scheduledByDate[iso].orEmpty()
            var dayDelta = 0.0
            for ((title, source, signed) in dayEvents) {
                runningBalance = MoneyAndDateUtils.roundTo2(runningBalance + signed)
                dayDelta = MoneyAndDateUtils.roundTo2(dayDelta + signed)
                events.add(
                    CashflowEvent(
                        dateIso = iso,
                        title = title,
                        source = source,
                        amount = signed,
                        balanceAfter = runningBalance
                    )
                )
            }
            if (runningBalance < lowestBalance) {
                lowestBalance = runningBalance
                lowestDateIso = iso
            }
            if (runningBalance < 0.0) {
                negativeDates.add(iso to runningBalance)
            } else if (runningBalance < threshold) {
                belowDates.add(iso to runningBalance)
            }
            dailyPoints.add(
                CashflowDayPoint(
                    dateIso = iso,
                    shortLabel = shortFmt.format(c.time),
                    balance = runningBalance,
                    delta = dayDelta
                )
            )
        }

        return CashflowForecastResult(
            startingBalance = MoneyAndDateUtils.roundTo2(startingBalance),
            closingBalance = runningBalance,
            lowestBalance = lowestBalance,
            lowestDateIso = lowestDateIso,
            threshold = threshold,
            dailyPoints = dailyPoints,
            events = events,
            belowThresholdDates = belowDates,
            negativeBalanceDates = negativeDates
        )
    }

    fun calculateLoanPrepayment(
        principal: Double,
        annualRatePercent: Double,
        currentEmi: Double,
        extraMonthlyPayment: Double,
        extraEmisPerYear: Int,
        lumpSumPrepayment: Double,
        startCal: Calendar = Calendar.getInstance()
    ): LoanPrepaymentResult {
        if (principal <= 0.0 || currentEmi <= 0.0) {
            return LoanPrepaymentResult(0, 0, 0, 0.0, 0.0, 0.0, "-", false)
        }

        val monthlyRate = (annualRatePercent.coerceAtLeast(0.0) / 100.0) / 12.0
        val maxMonths = 600

        // Guard against infinite loop when EMI doesn't cover month-1 interest
        if (monthlyRate > 0.0 && currentEmi <= principal * monthlyRate) {
            return LoanPrepaymentResult(
                originalMonths = maxMonths,
                newMonths = maxMonths,
                monthsSaved = 0,
                originalTotalInterest = 0.0,
                newTotalInterest = 0.0,
                interestSaved = 0.0,
                newPayoffMonthLabel = "-",
                isPaymentInsufficient = true
            )
        }

        fun simulate(
            startBal: Double,
            baseEmi: Double,
            extraMonthly: Double,
            extraEmisYr: Int
        ): Pair<Int, Double> {
            var balance = startBal.coerceAtLeast(0.0)
            var months = 0
            var totalInterest = 0.0
            while (balance > 0.01 && months < maxMonths) {
                months++
                val interest = if (monthlyRate > 0.0) balance * monthlyRate else 0.0
                var payment = baseEmi + extraMonthly
                if (extraEmisYr > 0) {
                    val interval = (12.0 / extraEmisYr.toDouble()).toInt().coerceAtLeast(1)
                    if (months % interval == 0) {
                        payment += baseEmi
                    }
                }
                if (payment <= interest && monthlyRate > 0.0) {
                    return maxMonths to totalInterest
                }
                val totalDue = balance + interest
                if (payment >= totalDue) {
                    totalInterest += interest
                    balance = 0.0
                } else {
                    totalInterest += interest
                    balance = totalDue - payment
                }
            }
            return months to MoneyAndDateUtils.roundTo2(totalInterest)
        }

        val (origMonths, origInterest) = simulate(
            startBal = principal,
            baseEmi = currentEmi,
            extraMonthly = 0.0,
            extraEmisYr = 0
        )

        val balAfterLump = (principal - lumpSumPrepayment.coerceAtLeast(0.0)).coerceAtLeast(0.0)
        val (newMonths, newInterest) = simulate(
            startBal = balAfterLump,
            baseEmi = currentEmi,
            extraMonthly = extraMonthlyPayment.coerceAtLeast(0.0),
            extraEmisYr = extraEmisPerYear.coerceIn(0, 12)
        )

        val monthsSaved = (origMonths - newMonths).coerceAtLeast(0)
        val interestSaved = MoneyAndDateUtils.roundTo2((origInterest - newInterest).coerceAtLeast(0.0))

        val payoffCal = (startCal.clone() as Calendar).apply {
            add(Calendar.MONTH, newMonths)
        }
        val payoffLabel = if (newMonths == 0) {
            SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(startCal.time)
        } else {
            SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(payoffCal.time)
        }

        return LoanPrepaymentResult(
            originalMonths = origMonths,
            newMonths = newMonths,
            monthsSaved = monthsSaved,
            originalTotalInterest = origInterest,
            newTotalInterest = newInterest,
            interestSaved = interestSaved,
            newPayoffMonthLabel = payoffLabel,
            isPaymentInsufficient = false
        )
    }
}
