package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.rahuldevmurari.expensepro.data.model.InvestmentItem
import com.rahuldevmurari.expensepro.data.model.MedicalBillItem
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.Locale

data class TaxInvestmentBucket(
    val label: String,
    val count: Int,
    val totalAmount: Double
)

data class CaCategoryRow(
    val category: String,
    val entryCount: Int,
    val expenseTotal: Double,
    val incomeTotal: Double
)

data class MedicalTaxSummary(
    val count: Int = 0,
    val totalSpend: Double = 0.0,
    val totalPending: Double = 0.0,
    val totalSettled: Double = 0.0,
    val netOutOfPocket: Double = 0.0
)

data class CaTaxSummary(
    val fyLabel: String,
    val startYear: Int,
    val startDateIso: String,
    val endDateIso: String,
    val totalIncome: Double,
    val totalExpense: Double,
    val netSavings: Double,
    val totalTaxInvestments: Double,
    val taxInvestmentBuckets: List<TaxInvestmentBucket>,
    val categoryRows: List<CaCategoryRow>,
    val openingBalance: Double = 0.0,
    val closingBalance: Double = 0.0,
    val fyTransactions: List<TransactionEntity> = emptyList(),
    val medicalSummary: MedicalTaxSummary = MedicalTaxSummary(),
    val personalExpense: Double = 0.0,
    val familyExpense: Double = 0.0,
    val businessExpense: Double = 0.0
)

/**
 * Indian Financial Year (01 April – 31 March) CA / Tax Report calculator and PDF/Excel exporter.
 * Transactions are strictly sorted in date-ascending order before computing Opening, Running, and Closing Balances.
 */
object CaTaxReportExporter {

    fun currentFinancialYearStart(): Int {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) // 0-indexed (3 = April)
        return if (month >= Calendar.APRIL) year else year - 1
    }

    fun availableFinancialYears(): List<Pair<String, Int>> {
        val currentStart = currentFinancialYearStart()
        return (0..3).map { offset ->
            val sy = currentStart - offset
            val eyShort = (sy + 1) % 100
            val label = String.format(Locale.US, "FY %d-%02d", sy, eyShort)
            label to sy
        }
    }

    fun computeSummary(
        startYear: Int,
        transactions: List<TransactionEntity>,
        investments: List<InvestmentItem>,
        medicalBills: List<MedicalBillItem> = emptyList()
    ): CaTaxSummary {
        val startDate = String.format(Locale.US, "%04d-04-01", startYear)
        val endDate = String.format(Locale.US, "%04d-03-31", startYear + 1)
        val fyLabel = String.format(Locale.US, "FY %d-%02d", startYear, (startYear + 1) % 100)

        val fyTxs = MoneyAndDateUtils.sortTransactionsAscending(
            transactions.filter { tx ->
                MoneyAndDateUtils.isDateInRange(tx.date, startDate, endDate, tx.timestamp)
            }
        )

        val fyStartEpochDay = MoneyAndDateUtils.toEpochDay(startYear, 4, 1)
        val openingBalance = MoneyAndDateUtils.computeOpeningBalance(transactions, fyStartEpochDay)

        val totalIncome = MoneyAndDateUtils.roundTo2(fyTxs.filter { !it.isTransferEntry && it.type.equals("Income", ignoreCase = true) }.sumOf { it.amount })
        val totalExpense = MoneyAndDateUtils.roundTo2(fyTxs.filter { !it.isTransferEntry && it.type.equals("Expense", ignoreCase = true) }.sumOf { it.amount })
        val netSavings = MoneyAndDateUtils.roundTo2(totalIncome - totalExpense)
        val closingBalance = MoneyAndDateUtils.roundTo2(openingBalance + netSavings)
        val personalExp = MoneyAndDateUtils.roundTo2(fyTxs.filter { !it.isTransferEntry && it.type.equals("Expense", ignoreCase = true) && it.canonicalScope == "personal" }.sumOf { it.amount })
        val familyExp = MoneyAndDateUtils.roundTo2(fyTxs.filter { !it.isTransferEntry && it.type.equals("Expense", ignoreCase = true) && it.canonicalScope == "family" }.sumOf { it.amount })
        val businessExp = MoneyAndDateUtils.roundTo2(fyTxs.filter { !it.isTransferEntry && it.type.equals("Expense", ignoreCase = true) && it.canonicalScope == "business" }.sumOf { it.amount })

        val catCounts = mutableMapOf<String, Int>()
        val catExpense = mutableMapOf<String, Double>()
        val catIncome = mutableMapOf<String, Double>()
        fyTxs.forEach { tx ->
            if (tx.isTransferEntry) return@forEach
            val splits = tx.categorySplits
            if (tx.type.equals("Expense", ignoreCase = true) && !splits.isNullOrEmpty()) {
                splits.forEach { sp ->
                    val k = sp.category.ifBlank { "Uncategorized" }
                    catCounts[k] = (catCounts[k] ?: 0) + 1
                    catExpense[k] = (catExpense[k] ?: 0.0) + sp.amount
                }
            } else {
                val k = tx.category.ifBlank { "Uncategorized" }
                catCounts[k] = (catCounts[k] ?: 0) + 1
                if (tx.type.equals("Expense", ignoreCase = true)) {
                    catExpense[k] = (catExpense[k] ?: 0.0) + tx.amount
                } else if (tx.type.equals("Income", ignoreCase = true)) {
                    catIncome[k] = (catIncome[k] ?: 0.0) + tx.amount
                }
            }
        }
        val categoryRows = (catCounts.keys + catExpense.keys + catIncome.keys).distinct().map { cat ->
            CaCategoryRow(
                category = cat,
                entryCount = catCounts[cat] ?: 0,
                expenseTotal = MoneyAndDateUtils.roundTo2(catExpense[cat] ?: 0.0),
                incomeTotal = MoneyAndDateUtils.roundTo2(catIncome[cat] ?: 0.0)
            )
        }.sortedByDescending { it.expenseTotal + it.incomeTotal }

        // Group tax-saving & investment buckets (80C / 80D / Investments)
        val sec80cInv = investments.filter {
            it.type.contains("PPF", ignoreCase = true) ||
                it.type.contains("LIC", ignoreCase = true) ||
                it.type.contains("SIP", ignoreCase = true) ||
                it.type.contains("FD", ignoreCase = true)
        }
        val otherInv = investments.filterNot { it in sec80cInv }
        fun isHealthCategory(c: String, n: String): Boolean =
            c.contains("Health", ignoreCase = true) ||
                c.contains("Medical", ignoreCase = true) ||
                c.contains("Insurance", ignoreCase = true) ||
                n.contains("80D", ignoreCase = true)
        val healthInsTxs = fyTxs.filter { tx ->
            if (tx.isTransferEntry || !tx.type.equals("Expense", ignoreCase = true)) return@filter false
            val splits = tx.categorySplits
            if (!splits.isNullOrEmpty()) {
                splits.any { isHealthCategory(it.category, it.note) } || tx.note.contains("80D", ignoreCase = true)
            } else {
                isHealthCategory(tx.category, tx.note)
            }
        }

        fun annualInvestmentAmount(item: InvestmentItem): Double {
            val base = item.manualCurrentValue?.takeIf { it > 0.0 } ?: item.principalAmount
            return when {
                item.manualCurrentValue != null && item.manualCurrentValue > 0.0 -> base
                item.frequency.equals("Monthly", ignoreCase = true) -> item.principalAmount * 12.0
                item.frequency.equals("Quarterly", ignoreCase = true) -> item.principalAmount * 4.0
                item.frequency.equals("Half-Yearly", ignoreCase = true) -> item.principalAmount * 2.0
                else -> item.principalAmount
            }
        }

        val buckets = listOf(
            TaxInvestmentBucket(
                label = "Section 80C Investments (PPF / LIC / SIP / FD)",
                count = sec80cInv.size,
                totalAmount = MoneyAndDateUtils.roundTo2(sec80cInv.sumOf { annualInvestmentAmount(it) })
            ),
            TaxInvestmentBucket(
                label = "Section 80D Health & Medical Insurance",
                count = healthInsTxs.size,
                totalAmount = MoneyAndDateUtils.roundTo2(healthInsTxs.sumOf { it.amount })
            ),
            TaxInvestmentBucket(
                label = "Other Investments (RD / Gold / Mutual Funds)",
                count = otherInv.size,
                totalAmount = MoneyAndDateUtils.roundTo2(otherInv.sumOf { annualInvestmentAmount(it) })
            )
        )
        val totalTaxInv = MoneyAndDateUtils.roundTo2(buckets.sumOf { it.totalAmount })

        val fyMedical = medicalBills.filter { b ->
            MoneyAndDateUtils.isDateInRange(b.visitDate, startDate, endDate, b.timestamp)
        }
        val medSpend = MoneyAndDateUtils.roundTo2(fyMedical.sumOf { it.totalAmount })
        val medSettled = MoneyAndDateUtils.roundTo2(
            fyMedical.filter { it.hasInsuranceClaim }.sumOf { it.settledAmount.coerceAtLeast(0.0) }
        )
        val medPending = MoneyAndDateUtils.roundTo2(
            fyMedical.filter {
                it.hasInsuranceClaim && it.claimStatus in setOf("Draft", "Submitted", "In Review", "Query Raised")
            }.sumOf {
                val base = if (it.claimedAmount > 0.0) it.claimedAmount else it.totalAmount
                (base - it.settledAmount).coerceAtLeast(0.0)
            }
        )
        val medOop = MoneyAndDateUtils.roundTo2((medSpend - medSettled).coerceAtLeast(0.0))

        return CaTaxSummary(
            fyLabel = fyLabel,
            startYear = startYear,
            startDateIso = startDate,
            endDateIso = endDate,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            netSavings = netSavings,
            totalTaxInvestments = totalTaxInv,
            taxInvestmentBuckets = buckets,
            categoryRows = categoryRows,
            openingBalance = openingBalance,
            closingBalance = closingBalance,
            fyTransactions = fyTxs,
            medicalSummary = MedicalTaxSummary(
                count = fyMedical.size,
                totalSpend = medSpend,
                totalPending = medPending,
                totalSettled = medSettled,
                netOutOfPocket = medOop
            ),
            personalExpense = personalExp,
            familyExpense = familyExp,
            businessExpense = businessExp
        )
    }

    fun exportCaPdfReport(
        context: Context,
        userName: String,
        summary: CaTaxSummary
    ): Result<SavedExportResult> {
        return runCatching {
            val sortedTxs = MoneyAndDateUtils.sortTransactionsAscending(summary.fyTransactions)
            val doc = PdfDocument()
            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
            var canvas = page.canvas

            val titlePaint = Paint().apply {
                color = Color.rgb(37, 99, 235)
                textSize = 18f
                isFakeBoldText = true
            }
            val headerPaint = Paint().apply {
                color = Color.BLACK
                textSize = 12.5f
                isFakeBoldText = true
            }
            val bodyPaint = Paint().apply {
                color = Color.DKGRAY
                textSize = 10f
            }
            val ledgerPaint = Paint().apply {
                color = Color.rgb(30, 41, 59)
                textSize = 8.5f
            }
            val ledgerBoldPaint = Paint().apply {
                color = Color.BLACK
                textSize = 8.5f
                isFakeBoldText = true
            }

            var y = 44f

            fun ensureSpace(needed: Float) {
                if (y + needed > 800f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
                    canvas = page.canvas
                    y = 44f
                }
            }

            canvas.drawText("ExpensePro — CA / Tax Financial Year Summary", 36f, y, titlePaint)
            y += 22f
            canvas.drawText("Taxpayer: ${userName.ifBlank { "ExpensePro User" }}   |   Period: ${summary.fyLabel} (${summary.startDateIso} to ${summary.endDateIso})", 36f, y, bodyPaint)
            y += 26f

            canvas.drawText("ANNUAL OVERVIEW", 36f, y, headerPaint)
            y += 18f
            canvas.drawText("Opening Balance (B/F): ${MoneyAndDateUtils.formatInrBankCrDr(summary.openingBalance)}", 36f, y, bodyPaint)
            y += 15f
            canvas.drawText("Total Annual Income: ${MoneyAndDateUtils.formatInrSmart(summary.totalIncome)}", 36f, y, bodyPaint)
            y += 15f
            canvas.drawText("Total Annual Expense: ${MoneyAndDateUtils.formatInrSmart(summary.totalExpense)}", 36f, y, bodyPaint)
            y += 15f
            canvas.drawText("Net Savings: ${MoneyAndDateUtils.formatInrSmart(summary.netSavings)}", 36f, y, bodyPaint)
            y += 15f
            canvas.drawText("Closing Balance (C/F): ${MoneyAndDateUtils.formatInrBankCrDr(summary.closingBalance)}", 36f, y, bodyPaint)
            y += 15f
            canvas.drawText("Tax & Investments Total: ${MoneyAndDateUtils.formatInrSmart(summary.totalTaxInvestments)}", 36f, y, bodyPaint)
            y += 15f
            canvas.drawText(
                "Scope Expense — Personal: ${MoneyAndDateUtils.formatInrSmart(summary.personalExpense)} | Family: ${MoneyAndDateUtils.formatInrSmart(summary.familyExpense)} | Business: ${MoneyAndDateUtils.formatInrSmart(summary.businessExpense)}",
                36f,
                y,
                bodyPaint
            )
            y += 24f

            canvas.drawText("TAX & INVESTMENT BUCKETS (80C / 80D)", 36f, y, headerPaint)
            y += 18f
            summary.taxInvestmentBuckets.forEach { b ->
                ensureSpace(16f)
                canvas.drawText("• ${b.label} (${b.count}): ${MoneyAndDateUtils.formatInrSmart(b.totalAmount)}", 36f, y, bodyPaint)
                y += 15f
            }
            if (summary.medicalSummary.count > 0) {
                y += 10f
                ensureSpace(64f)
                canvas.drawText("MEDICAL BILLS & CLAIMS (READ-ONLY REFERENCE)", 36f, y, headerPaint)
                y += 15f
                val ms = summary.medicalSummary
                canvas.drawText(
                    "Records: ${ms.count} | Total: ${MoneyAndDateUtils.formatInrSmart(ms.totalSpend)} | Settled: ${MoneyAndDateUtils.formatInrSmart(ms.totalSettled)} | Pending: ${MoneyAndDateUtils.formatInrSmart(ms.totalPending)} | Out-of-Pocket: ${MoneyAndDateUtils.formatInrSmart(ms.netOutOfPocket)}",
                    36f,
                    y,
                    bodyPaint
                )
                y += 13f
                canvas.drawText(
                    "Note: Tax deduction eligibility depends on applicable rules & policy type. Verify with a CA.",
                    36f,
                    y,
                    ledgerPaint
                )
                y += 14f
            }
            y += 16f

            ensureSpace(34f)
            canvas.drawText("CATEGORY-WISE ANNUAL BREAKDOWN", 36f, y, headerPaint)
            y += 18f
            summary.categoryRows.forEach { row ->
                ensureSpace(16f)
                val line = "${row.category} (${row.entryCount})  |  Exp: ${MoneyAndDateUtils.formatInrSmart(row.expenseTotal)}  |  Inc: ${MoneyAndDateUtils.formatInrSmart(row.incomeTotal)}"
                canvas.drawText(line, 36f, y, bodyPaint)
                y += 15f
            }

            if (sortedTxs.isNotEmpty()) {
                y += 18f
                ensureSpace(40f)
                canvas.drawText("ITEMIZED LEDGER (${sortedTxs.size} Entries • Date Ascending)", 36f, y, headerPaint)
                y += 16f
                canvas.drawText("DATE", 36f, y, ledgerBoldPaint)
                canvas.drawText("PARTICULARS", 100f, y, ledgerBoldPaint)
                canvas.drawText("TYPE", 316f, y, ledgerBoldPaint)
                canvas.drawText("AMOUNT", 366f, y, ledgerBoldPaint)
                canvas.drawText("RUNNING BAL", 458f, y, ledgerBoldPaint)
                y += 14f

                var running = MoneyAndDateUtils.roundTo2(summary.openingBalance)
                canvas.drawText("Opening Balance (B/F)", 100f, y, ledgerBoldPaint)
                canvas.drawText(MoneyAndDateUtils.formatInrBankCrDr(running), 458f, y, ledgerBoldPaint)
                y += 14f

                sortedTxs.forEach { tx ->
                    ensureSpace(16f)
                    running = MoneyAndDateUtils.roundTo2(running + MoneyAndDateUtils.signedImpact(tx))
                    val splitNote = tx.categorySplits?.takeIf { it.isNotEmpty() }?.joinToString(", ") {
                        "${it.category.substringAfter(" ").ifBlank { it.category }}:${MoneyAndDateUtils.formatPlainSmart(it.amount)}"
                    }
                    val particulars = if (!splitNote.isNullOrBlank()) {
                        "Split(${tx.categorySplits!!.size}): $splitNote"
                    } else if (tx.note.isNotBlank()) "${tx.category} - ${tx.note}" else tx.category
                    val sign = when (tx.type) {
                        "Income" -> "+"
                        "Expense" -> "-"
                        else -> ""
                    }
                    canvas.drawText(tx.date.take(10), 36f, y, ledgerPaint)
                    canvas.drawText(particulars.take(36), 100f, y, ledgerPaint)
                    canvas.drawText(tx.type.take(8), 316f, y, ledgerPaint)
                    canvas.drawText("$sign${MoneyAndDateUtils.formatInrSmart(tx.amount)}", 366f, y, ledgerPaint)
                    canvas.drawText(MoneyAndDateUtils.formatInrBankCrDr(running), 458f, y, ledgerBoldPaint)
                    y += 14f
                }

                ensureSpace(18f)
                canvas.drawText("Closing Balance (C/F)", 100f, y, ledgerBoldPaint)
                canvas.drawText(MoneyAndDateUtils.formatInrBankCrDr(summary.closingBalance), 458f, y, ledgerBoldPaint)
            }

            doc.finishPage(page)
            val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val fileName = "ExpensePro_CA_${summary.fyLabel.replace(" ", "_")}.pdf"
            val tempFile = File(cacheDir, fileName)
            FileOutputStream(tempFile).use { doc.writeTo(it) }
            doc.close()

            ExportStorageHelper.saveToDedicatedFolder(context, tempFile, fileName, "application/pdf")
        }
    }

    fun exportCaExcelReport(
        context: Context,
        userName: String,
        summary: CaTaxSummary
    ): Result<SavedExportResult> {
        return runCatching {
            val sortedTxs = MoneyAndDateUtils.sortTransactionsAscending(summary.fyTransactions)
            val sb = StringBuilder()
            sb.append("\uFEFF")
            sb.appendLine("ExpensePro CA / Tax Financial Year Report")
            sb.appendLine("Taxpayer,\"${userName.ifBlank { "ExpensePro User" }}\"")
            sb.appendLine("Financial Year,${summary.fyLabel}")
            sb.appendLine("Period,${summary.startDateIso} to ${summary.endDateIso}")
            sb.appendLine()
            sb.appendLine("Metric,Amount (INR)")
            sb.appendLine("Opening Balance (B/F),${MoneyAndDateUtils.formatPlainSmart(summary.openingBalance)}")
            sb.appendLine("Annual Income,${MoneyAndDateUtils.formatPlainSmart(summary.totalIncome)}")
            sb.appendLine("Annual Expense,${MoneyAndDateUtils.formatPlainSmart(summary.totalExpense)}")
            sb.appendLine("Net Savings,${MoneyAndDateUtils.formatPlainSmart(summary.netSavings)}")
            sb.appendLine("Closing Balance (C/F),${MoneyAndDateUtils.formatPlainSmart(summary.closingBalance)}")
            sb.appendLine("Tax & Investments,${MoneyAndDateUtils.formatPlainSmart(summary.totalTaxInvestments)}")
            sb.appendLine("Scope Expense - Personal,${MoneyAndDateUtils.formatPlainSmart(summary.personalExpense)}")
            sb.appendLine("Scope Expense - Family,${MoneyAndDateUtils.formatPlainSmart(summary.familyExpense)}")
            sb.appendLine("Scope Expense - Business,${MoneyAndDateUtils.formatPlainSmart(summary.businessExpense)}")
            sb.appendLine()
            sb.appendLine("Tax Bucket,Count,Amount (INR)")
            summary.taxInvestmentBuckets.forEach { b ->
                sb.appendLine("\"${b.label}\",${b.count},${MoneyAndDateUtils.formatPlainSmart(b.totalAmount)}")
            }
            if (summary.medicalSummary.count > 0) {
                val ms = summary.medicalSummary
                sb.appendLine()
                sb.appendLine("MEDICAL BILLS & HEALTH INSURANCE CLAIMS (READ-ONLY REFERENCE)")
                sb.appendLine("Records,Total Spend (INR),Claims Pending (INR),Claims Settled (INR),Net Out-of-Pocket (INR)")
                sb.appendLine("${ms.count},${MoneyAndDateUtils.formatPlainSmart(ms.totalSpend)},${MoneyAndDateUtils.formatPlainSmart(ms.totalPending)},${MoneyAndDateUtils.formatPlainSmart(ms.totalSettled)},${MoneyAndDateUtils.formatPlainSmart(ms.netOutOfPocket)}")
                sb.appendLine("\"Note: Tax deduction eligibility depends on applicable tax rules and policy type — please verify with a CA.\"")
            }
            sb.appendLine()
            sb.appendLine("Category,Entries,Expense (INR),Income (INR)")
            summary.categoryRows.forEach { r ->
                sb.appendLine("\"${r.category.replace("\"", "\"\"")}\",${r.entryCount},${MoneyAndDateUtils.formatPlainSmart(r.expenseTotal)},${MoneyAndDateUtils.formatPlainSmart(r.incomeTotal)}")
            }
            sb.appendLine()
            sb.appendLine("ITEMIZED LEDGER (DATE ASCENDING)")
            sb.appendLine("Date,Type,Category,Amount (INR),Running Balance (INR),Account,Note")
            var running = MoneyAndDateUtils.roundTo2(summary.openingBalance)
            sb.appendLine(",Opening,Opening Balance (B/F),0,${MoneyAndDateUtils.formatPlainSmart(running)},,")
            sortedTxs.forEach { tx ->
                running = MoneyAndDateUtils.roundTo2(running + MoneyAndDateUtils.signedImpact(tx))
                val splitNote = tx.categorySplits?.takeIf { it.isNotEmpty() }?.joinToString(" | ") {
                    "${it.category}:${MoneyAndDateUtils.formatPlainSmart(it.amount)}"
                }
                val escCat = (if (!splitNote.isNullOrBlank()) "${tx.category} [Split(${tx.categorySplits!!.size})]" else tx.category).replace("\"", "\"\"")
                val escAcc = tx.account.replace("\"", "\"\"")
                val combinedNote = if (!splitNote.isNullOrBlank()) {
                    listOfNotNull(tx.note.takeIf { it.isNotBlank() }, "Split: $splitNote").joinToString(" | ")
                } else tx.note
                val escNote = combinedNote.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ")
                sb.appendLine("${tx.date},${tx.type},\"$escCat\",${MoneyAndDateUtils.formatPlainSmart(tx.amount)},${MoneyAndDateUtils.formatPlainSmart(running)},\"$escAcc\",\"$escNote\"")
            }

            val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val fileName = "ExpensePro_CA_${summary.fyLabel.replace(" ", "_")}.csv"
            val tempFile = File(cacheDir, fileName)
            tempFile.writeText(sb.toString())

            ExportStorageHelper.saveToDedicatedFolder(context, tempFile, fileName, "text/csv")
        }
    }

    fun shareExportedFile(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String
    ) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        } catch (_: Exception) {
        }
    }
}
