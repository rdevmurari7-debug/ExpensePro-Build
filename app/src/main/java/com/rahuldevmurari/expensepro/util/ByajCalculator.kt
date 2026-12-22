package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.rahuldevmurari.expensepro.data.model.ByajEntry
import com.rahuldevmurari.expensepro.data.model.ByajPayment
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.pow

data class ByajCalculationResult(
    val originalPrincipal: Double,
    val remainingPrincipal: Double,
    val totalAccruedInterest: Double,
    val totalInterestPaid: Double,
    val totalPrincipalPaid: Double,
    val pendingInterest: Double,
    val totalDueToday: Double,
    val totalDaysElapsed: Long,
    val basisFormula: String,
    val normalizedPayments: List<ByajPayment>
)

object ByajCalculator {

    private val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun parseMs(iso: String): Long? = try {
        isoFormat.parse(iso.take(10))?.time
    } catch (_: Exception) {
        null
    }

    private fun daysBetween(startIso: String, endIso: String): Long {
        val s = parseMs(startIso) ?: return 0L
        val e = parseMs(endIso) ?: return 0L
        return TimeUnit.MILLISECONDS.toDays((e - s).coerceAtLeast(0L))
    }

    private fun annualRateFraction(entry: ByajEntry): Double {
        return if (entry.rateBasis.equals("Per Month", ignoreCase = true)) {
            (entry.rate / 100.0) * 12.0
        } else {
            entry.rate / 100.0
        }
    }

    private fun periodDaysForCompounding(freq: String, rateBasis: String): Double = when (freq) {
        "Monthly" -> if (rateBasis.equals("Per Month", ignoreCase = true)) 30.0 else 365.0 / 12.0
        "Quarterly" -> if (rateBasis.equals("Per Month", ignoreCase = true)) 90.0 else 365.0 / 4.0
        "Half-Yearly" -> if (rateBasis.equals("Per Month", ignoreCase = true)) 180.0 else 365.0 / 2.0
        else -> if (rateBasis.equals("Per Month", ignoreCase = true)) 360.0 else 365.0
    }

    private fun computeInterestForSpan(
        principal: Double,
        entry: ByajEntry,
        days: Long
    ): Double {
        if (principal <= 0.0 || days <= 0L || entry.rate <= 0.0) return 0.0
        val isPerMonth = entry.rateBasis.equals("Per Month", ignoreCase = true)
        val isCompound = entry.interestType.equals("Compound", ignoreCase = true)
        return if (!isCompound) {
            if (isPerMonth) {
                principal * (entry.rate / 100.0) * (days / 30.0)
            } else {
                principal * (entry.rate / 100.0) * (days / 365.0)
            }
        } else {
            val periodDays = periodDaysForCompounding(entry.compoundingFrequency, entry.rateBasis)
            val annualR = annualRateFraction(entry)
            val periodsPerYear = when (entry.compoundingFrequency) {
                "Monthly" -> 12.0
                "Quarterly" -> 4.0
                "Half-Yearly" -> 2.0
                else -> 1.0
            }
            val periodRate = if (isPerMonth && entry.compoundingFrequency == "Monthly") {
                entry.rate / 100.0
            } else {
                annualR / periodsPerYear
            }
            val n = days / periodDays
            principal * ((1.0 + periodRate).pow(n) - 1.0)
        }
    }

    fun buildBasisFormula(entry: ByajEntry): String {
        val basis = if (entry.rateBasis.equals("Per Month", ignoreCase = true)) {
            "${MoneyAndDateUtils.formatPlainSmart(entry.rate)}%/month (Actual/30)"
        } else {
            "${MoneyAndDateUtils.formatPlainSmart(entry.rate)}%/year (Actual/365)"
        }
        return if (entry.interestType.equals("Compound", ignoreCase = true)) {
            "Compound (${entry.compoundingFrequency}) • $basis"
        } else {
            "Simple • $basis"
        }
    }

    /**
     * Calculates chronological balance & accrued interest up to `asOfDateIso` (default today).
     */
    fun calculate(
        entry: ByajEntry,
        asOfDateIso: String = WarrantyVaultHelper.todayIsoDate()
    ): ByajCalculationResult {
        var remainingPrincipal = entry.principalAmount.coerceAtLeast(0.0)
        var pendingInterest = 0.0
        var totalAccrued = 0.0
        var totalIntPaid = 0.0
        var totalPrinPaid = 0.0
        var cursorDate = entry.startDate.ifBlank { asOfDateIso }

        val sortedPayments = entry.payments.sortedBy { it.date }
        val normalized = mutableListOf<ByajPayment>()

        sortedPayments.forEach { p ->
            val pDate = p.date.ifBlank { asOfDateIso }
            val spanDays = daysBetween(cursorDate, pDate)
            if (spanDays > 0L) {
                val accrued = computeInterestForSpan(remainingPrincipal, entry, spanDays)
                totalAccrued += accrued
                pendingInterest += accrued
                cursorDate = pDate
            }

            val intPart: Double
            val prinPart: Double
            when (p.allocationMode) {
                "Principal Only" -> {
                    intPart = 0.0
                    prinPart = p.totalAmount.coerceAtMost(remainingPrincipal)
                }
                "Custom Split" -> {
                    intPart = p.interestPortion.coerceAtLeast(0.0)
                    prinPart = p.principalPortion.coerceAtLeast(0.0).coerceAtMost(remainingPrincipal)
                }
                else -> {
                    // Interest First (default)
                    intPart = p.totalAmount.coerceAtMost(pendingInterest)
                    prinPart = (p.totalAmount - intPart).coerceAtLeast(0.0).coerceAtMost(remainingPrincipal)
                }
            }
            pendingInterest = (pendingInterest - intPart).coerceAtLeast(0.0)
            remainingPrincipal = (remainingPrincipal - prinPart).coerceAtLeast(0.0)
            totalIntPaid += intPart
            totalPrinPaid += prinPart
            normalized.add(
                p.copy(
                    interestPortion = MoneyAndDateUtils.roundTo2(intPart),
                    principalPortion = MoneyAndDateUtils.roundTo2(prinPart)
                )
            )
        }

        val tailDays = daysBetween(cursorDate, asOfDateIso)
        if (tailDays > 0L && remainingPrincipal > 0.0) {
            val accrued = computeInterestForSpan(remainingPrincipal, entry, tailDays)
            totalAccrued += accrued
            pendingInterest += accrued
        }

        return ByajCalculationResult(
            originalPrincipal = MoneyAndDateUtils.roundTo2(entry.principalAmount),
            remainingPrincipal = MoneyAndDateUtils.roundTo2(remainingPrincipal),
            totalAccruedInterest = MoneyAndDateUtils.roundTo2(totalAccrued),
            totalInterestPaid = MoneyAndDateUtils.roundTo2(totalIntPaid),
            totalPrincipalPaid = MoneyAndDateUtils.roundTo2(totalPrinPaid),
            pendingInterest = MoneyAndDateUtils.roundTo2(pendingInterest),
            totalDueToday = MoneyAndDateUtils.roundTo2(remainingPrincipal + pendingInterest),
            totalDaysElapsed = daysBetween(entry.startDate.ifBlank { asOfDateIso }, asOfDateIso),
            basisFormula = buildBasisFormula(entry),
            normalizedPayments = normalized
        )
    }

    fun buildWhatsAppStatement(entry: ByajEntry, result: ByajCalculationResult, todayIso: String): String {
        val dirLabel = if (entry.direction == "GIVEN") "Receivable (Lena Hai)" else "Payable (Dena Hai)"
        return buildString {
            appendLine("*Byaj / Interest Statement — ${entry.personName}*")
            appendLine("As of: ${WarrantyVaultHelper.formatDisplayDate(todayIso)}")
            appendLine("Type: $dirLabel")
            appendLine("Basis: ${result.basisFormula}")
            appendLine("Original Principal: ${MoneyAndDateUtils.formatInrSmart(result.originalPrincipal)}")
            appendLine("Start Date: ${WarrantyVaultHelper.formatDisplayDate(entry.startDate)} (${result.totalDaysElapsed} days)")
            appendLine("Accrued Interest: ${MoneyAndDateUtils.formatInrSmart(result.totalAccruedInterest)}")
            appendLine("Interest Paid: ${MoneyAndDateUtils.formatInrSmart(result.totalInterestPaid)}")
            appendLine("Pending Interest: ${MoneyAndDateUtils.formatInrSmart(result.pendingInterest)}")
            appendLine("Remaining Principal: ${MoneyAndDateUtils.formatInrSmart(result.remainingPrincipal)}")
            appendLine("*Total Due Today: ${MoneyAndDateUtils.formatInrSmart(result.totalDueToday)}*")
            if (result.normalizedPayments.isNotEmpty()) {
                appendLine()
                appendLine("Payments:")
                result.normalizedPayments.forEach { p ->
                    appendLine("• ${p.date}: ${MoneyAndDateUtils.formatInrSmart(p.totalAmount)} (Int: ${MoneyAndDateUtils.formatInrSmart(p.interestPortion)}, Prin: ${MoneyAndDateUtils.formatInrSmart(p.principalPortion)})")
                }
            }
            appendLine()
            appendLine("Tracked with ExpensePro")
        }
    }

    fun exportStatementPdf(
        context: Context,
        entry: ByajEntry,
        result: ByajCalculationResult,
        asOfDateIso: String = WarrantyVaultHelper.todayIsoDate()
    ): Result<SavedExportResult> = runCatching {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 48f

        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 10f
        }
        val bodyBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 10f
        }

        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 86f, headerBg)
        canvas.drawText("EXPENSEPRO • BYAJ / INTEREST STATEMENT", 32f, 36f, titlePaint)
        canvas.drawText("Person: ${entry.personName}  |  Generated: ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())}", 32f, 58f, subPaint)
        canvas.drawText(result.basisFormula, 32f, 74f, subPaint)

        y = 114f
        val dir = if (entry.direction == "GIVEN") "Given (Lena Hai)" else "Taken (Dena Hai)"
        val rows = listOf(
            "Direction" to dir,
            "Start Date" to "${entry.startDate} (${result.totalDaysElapsed} days elapsed as of $asOfDateIso)",
            "Original Principal" to MoneyAndDateUtils.formatInrSmart(result.originalPrincipal),
            "Principal Paid" to MoneyAndDateUtils.formatInrSmart(result.totalPrincipalPaid),
            "Remaining Principal" to MoneyAndDateUtils.formatInrSmart(result.remainingPrincipal),
            "Total Accrued Interest" to MoneyAndDateUtils.formatInrSmart(result.totalAccruedInterest),
            "Interest Paid" to MoneyAndDateUtils.formatInrSmart(result.totalInterestPaid),
            "Pending Interest" to MoneyAndDateUtils.formatInrSmart(result.pendingInterest),
            "TOTAL DUE TODAY" to MoneyAndDateUtils.formatInrSmart(result.totalDueToday)
        )
        rows.forEach { (k, v) ->
            canvas.drawText(k, 36f, y, bodyBold)
            canvas.drawText(v, 220f, y, if (k == "TOTAL DUE TODAY") bodyBold else body)
            y += 20f
        }

        y += 14f
        canvas.drawText("CHRONOLOGICAL PAYMENT HISTORY (${result.normalizedPayments.size})", 36f, y, bodyBold)
        y += 18f
        canvas.drawText("DATE", 36f, y, bodyBold)
        canvas.drawText("TOTAL", 120f, y, bodyBold)
        canvas.drawText("INTEREST", 210f, y, bodyBold)
        canvas.drawText("PRINCIPAL", 300f, y, bodyBold)
        canvas.drawText("MODE / NOTE", 390f, y, bodyBold)
        y += 16f

        if (result.normalizedPayments.isEmpty()) {
            canvas.drawText("No partial payments recorded.", 36f, y, body)
        } else {
            result.normalizedPayments.forEach { p ->
                if (y > pageHeight - 60f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = 48f
                }
                canvas.drawText(p.date, 36f, y, body)
                canvas.drawText(MoneyAndDateUtils.formatInrSmart(p.totalAmount), 120f, y, body)
                canvas.drawText(MoneyAndDateUtils.formatInrSmart(p.interestPortion), 210f, y, body)
                canvas.drawText(MoneyAndDateUtils.formatInrSmart(p.principalPortion), 300f, y, body)
                canvas.drawText("${p.allocationMode}${if (p.note.isNotBlank()) " - ${p.note}" else ""}".take(28), 390f, y, body)
                y += 16f
            }
        }

        doc.finishPage(page)
        val safeName = entry.personName.replace(Regex("[^a-zA-Z0-9]+"), "_").take(24).ifBlank { "Byaj" }
        val fileName = "ExpensePro_Byaj_${safeName}_$asOfDateIso.pdf"
        val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val tempFile = File(cacheDir, fileName)
        FileOutputStream(tempFile).use { doc.writeTo(it) }
        doc.close()
        ExportStorageHelper.saveToDedicatedFolder(context, tempFile, fileName, "application/pdf")
    }
}
