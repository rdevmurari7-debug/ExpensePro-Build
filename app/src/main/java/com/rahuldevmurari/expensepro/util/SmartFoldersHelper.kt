package com.rahuldevmurari.expensepro.util

import com.rahuldevmurari.expensepro.data.model.InvestmentItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.pow

data class InvestmentProjection(
    val totalInvested: Double,
    val currentValue: Double,
    val currentProfit: Double,
    val profitPercent: Double,
    val maturityProjectedValue: Double,
    val isManualValueUsed: Boolean
)

enum class ExpiryBadgeStatus {
    SAFE,
    EXPIRING_SOON,
    EXPIRED
}

object SmartFoldersHelper {
    // Investment Types
    const val INV_TYPE_SIP = "SIP / Mutual Fund"
    const val INV_TYPE_FD = "FD"
    const val INV_TYPE_RD = "RD"
    const val INV_TYPE_LIC = "LIC / Insurance"
    const val INV_TYPE_PPF = "PPF"

    val allInvestmentTypes = listOf(
        INV_TYPE_SIP,
        INV_TYPE_FD,
        INV_TYPE_RD,
        INV_TYPE_LIC,
        INV_TYPE_PPF
    )

    // Investment Frequencies
    const val FREQ_ONE_TIME = "One-time"
    const val FREQ_MONTHLY = "Monthly"
    const val FREQ_QUARTERLY = "Quarterly"
    const val FREQ_HALF_YEARLY = "Half-Yearly"
    const val FREQ_YEARLY = "Yearly"

    val allFrequencies = listOf(
        FREQ_ONE_TIME,
        FREQ_MONTHLY,
        FREQ_QUARTERLY,
        FREQ_HALF_YEARLY,
        FREQ_YEARLY
    )

    // Vehicle & Document Types
    const val DOC_TYPE_INSURANCE = "Insurance"
    const val DOC_TYPE_PUC = "PUC"
    const val DOC_TYPE_SERVICE = "Service Due"
    const val DOC_TYPE_RC = "RC"
    const val DOC_TYPE_DL = "Driving License"

    val allVehicleDocTypes = listOf(
        DOC_TYPE_INSURANCE,
        DOC_TYPE_PUC,
        DOC_TYPE_SERVICE,
        DOC_TYPE_RC,
        DOC_TYPE_DL
    )

    private fun isoFormat(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        isLenient = false
    }

    fun defaultExpectedReturn(type: String): Double = when (type) {
        INV_TYPE_SIP -> 12.0
        INV_TYPE_FD -> 7.25
        INV_TYPE_RD -> 6.8
        INV_TYPE_LIC -> 6.0
        INV_TYPE_PPF -> 7.1
        else -> 8.0
    }

    fun defaultFrequencyForType(type: String): String = when (type) {
        INV_TYPE_FD -> FREQ_ONE_TIME
        INV_TYPE_SIP, INV_TYPE_RD -> FREQ_MONTHLY
        INV_TYPE_LIC, INV_TYPE_PPF -> FREQ_YEARLY
        else -> FREQ_MONTHLY
    }

    fun monthsPerPeriod(frequency: String): Int = when (frequency) {
        FREQ_ONE_TIME -> 0
        FREQ_MONTHLY -> 1
        FREQ_QUARTERLY -> 3
        FREQ_HALF_YEARLY -> 6
        FREQ_YEARLY -> 12
        else -> 1
    }

    fun addMonthsToIso(isoDate: String, monthsToAdd: Int): String {
        val cal = WarrantyVaultHelper.parseIsoToCalendar(isoDate) ?: Calendar.getInstance()
        cal.add(Calendar.MONTH, monthsToAdd)
        return isoFormat().format(cal.time)
    }

    fun advanceDateToFutureByMonths(currentIso: String, stepMonths: Int): String {
        if (stepMonths <= 0) return currentIso
        val todayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val cal = WarrantyVaultHelper.parseIsoToCalendar(currentIso) ?: (todayCal.clone() as Calendar)
        cal.add(Calendar.MONTH, stepMonths)
        // Ensure we advance at least once, and if still far in the past, step forward until >= today
        var safety = 0
        while (cal.timeInMillis < todayCal.timeInMillis && safety < 60) {
            cal.add(Calendar.MONTH, stepMonths)
            safety++
        }
        return isoFormat().format(cal.time)
    }

    fun getExpiryBadgeStatus(isoDate: String, soonWindowDays: Long = 30L): ExpiryBadgeStatus {
        val days = WarrantyVaultHelper.daysUntilExpiry(isoDate)
        return when {
            days < 0L -> ExpiryBadgeStatus.EXPIRED
            days <= soonWindowDays -> ExpiryBadgeStatus.EXPIRING_SOON
            else -> ExpiryBadgeStatus.SAFE
        }
    }

    fun defaultRenewMonthsForDocType(docType: String): Int = when (docType) {
        DOC_TYPE_PUC, DOC_TYPE_SERVICE -> 6
        DOC_TYPE_INSURANCE -> 12
        DOC_TYPE_RC, DOC_TYPE_DL -> 60
        else -> 12
    }

    /**
     * Offline Assumed Profit Calculator:
     * - FD / One-time: Quarterly compound interest A = P * (1 + r/4)^(4*t)
     * - SIP / RD / LIC / PPF periodic installments: Future Value of Annuity Due
     * - When manualCurrentValue is set (>0), uses actual manual current value & actual profit!
     */
    fun calculateInvestmentProjection(item: InvestmentItem): InvestmentProjection {
        val principal = item.principalAmount.coerceAtLeast(0.0)
        val rateDecimal = (item.expectedReturnPercent.coerceIn(0.0, 100.0)) / 100.0

        val startCal = WarrantyVaultHelper.parseIsoToCalendar(item.startDate)
            ?: Calendar.getInstance()
        val maturityCal = WarrantyVaultHelper.parseIsoToCalendar(item.maturityDate)
            ?: (startCal.clone() as Calendar).apply { add(Calendar.YEAR, 1) }
        val todayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val totalDays = max(1L, (maturityCal.timeInMillis - startCal.timeInMillis) / 86_400_000L)
        val elapsedDays = ((todayCal.timeInMillis - startCal.timeInMillis) / 86_400_000L).coerceIn(0L, totalDays)
        val totalYears = totalDays / 365.25
        val elapsedYears = elapsedDays / 365.25

        val monthsStep = monthsPerPeriod(item.frequency)
        val isOneTime = item.frequency == FREQ_ONE_TIME || (item.type == INV_TYPE_FD && monthsStep == 0)

        val totalInvested: Double
        val assumedCurrentVal: Double
        val maturityProjectedVal: Double

        if (isOneTime) {
            totalInvested = principal
            // Standard Indian FD quarterly compounding
            assumedCurrentVal = if (rateDecimal > 0.0 && elapsedYears > 0.0) {
                principal * (1.0 + rateDecimal / 4.0).pow(4.0 * elapsedYears)
            } else {
                principal
            }
            maturityProjectedVal = if (rateDecimal > 0.0 && totalYears > 0.0) {
                principal * (1.0 + rateDecimal / 4.0).pow(4.0 * totalYears)
            } else {
                principal
            }
        } else {
            val periodsPerYear = 12.0 / monthsStep.coerceAtLeast(1)
            val totalPeriods = max(1, ((totalDays / 30.4375) / monthsStep.coerceAtLeast(1)).toInt().coerceAtLeast(1))
            val elapsedPeriods = if (todayCal.timeInMillis < startCal.timeInMillis) {
                0
            } else {
                (((elapsedDays / 30.4375) / monthsStep.coerceAtLeast(1)).toInt() + 1).coerceIn(1, totalPeriods)
            }
            totalInvested = principal * elapsedPeriods
            val rPerPeriod = rateDecimal / periodsPerYear

            assumedCurrentVal = futureValueAnnuityDue(principal, rPerPeriod, elapsedPeriods)
            maturityProjectedVal = futureValueAnnuityDue(principal, rPerPeriod, totalPeriods)
        }

        val manual = item.manualCurrentValue
        val useManual = manual != null && manual > 0.0
        val effectiveCurrentValue = if (useManual) manual!! else assumedCurrentVal
        val profit = effectiveCurrentValue - totalInvested
        val profitPct = if (totalInvested > 0.0) (profit / totalInvested) * 100.0 else 0.0

        return InvestmentProjection(
            totalInvested = totalInvested,
            currentValue = effectiveCurrentValue,
            currentProfit = profit,
            profitPercent = profitPct,
            maturityProjectedValue = maturityProjectedVal,
            isManualValueUsed = useManual
        )
    }

    private fun futureValueAnnuityDue(installment: Double, periodicRate: Double, periods: Int): Double {
        if (periods <= 0 || installment <= 0.0) return 0.0
        if (periodicRate <= 0.0) return installment * periods
        val growth = (1.0 + periodicRate).pow(periods.toDouble())
        return installment * ((growth - 1.0) / periodicRate) * (1.0 + periodicRate)
    }
}
