package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.rahuldevmurari.expensepro.data.model.InvestmentItem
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
    val categoryRows: List<CaCategoryRow>
)

/**
 * Indian Financial Year (01 April – 31 March) CA / Tax Report calculator and PDF/Excel exporter.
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
        investments: List<InvestmentItem>
    ): CaTaxSummary {
        val startDate = String.format(Locale.US, "%04d-04-01", startYear)
        val endDate = String.format(Locale.US, "%04d-03-31", startYear + 1)
        val fyLabel = String.format(Locale.US, "FY %d-%02d", startYear, (startYear + 1) % 100)

        val fyTxs = transactions.filter { tx ->
            tx.date.length >= 10 && tx.date >= startDate && tx.date <= endDate
        }

        val totalIncome = fyTxs.filter { it.type.equals("Income", ignoreCase = true) }.sumOf { it.amount }
        val totalExpense = fyTxs.filter { it.type.equals("Expense", ignoreCase = true) }.sumOf { it.amount }
        val netSavings = totalIncome - totalExpense

        val catGrouped = fyTxs.groupBy { it.category.ifBlank { "Uncategorized" } }
        val categoryRows = catGrouped.map { (cat, list) ->
            CaCategoryRow(
                category = cat,
                entryCount = list.size,
                expenseTotal = list.filter { it.type.equals("Expense", ignoreCase = true) }.sumOf { it.amount },
                incomeTotal = list.filter { it.type.equals("Income", ignoreCase = true) }.sumOf { it.amount }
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
        val healthInsTxs = fyTxs.filter {
            it.type.equals("Expense", ignoreCase = true) && (
                it.category.contains("Health", ignoreCase = true) ||
                    it.category.contains("Medical", ignoreCase = true) ||
                    it.category.contains("Insurance", ignoreCase = true) ||
                    it.note.contains("80D", ignoreCase = true)
                )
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
                totalAmount = sec80cInv.sumOf { annualInvestmentAmount(it) }
            ),
            TaxInvestmentBucket(
                label = "Section 80D Health & Medical Insurance",
                count = healthInsTxs.size,
                totalAmount = healthInsTxs.sumOf { it.amount }
            ),
            TaxInvestmentBucket(
                label = "Other Investments (RD / Gold / Mutual Funds)",
                count = otherInv.size,
                totalAmount = otherInv.sumOf { annualInvestmentAmount(it) }
            )
        )
        val totalTaxInv = buckets.sumOf { it.totalAmount }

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
            categoryRows = categoryRows
        )
    }

    fun exportCaPdfReport(
        context: Context,
        userName: String,
        summary: CaTaxSummary
    ): Result<SavedExportResult> {
        return runCatching {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            var page = doc.startPage(pageInfo)
            var canvas = page.canvas

            val titlePaint = Paint().apply {
                color = Color.rgb(37, 99, 235)
                textSize = 18f
                isFakeBoldText = true
            }
            val headerPaint = Paint().apply {
                color = Color.BLACK
                textSize = 13f
                isFakeBoldText = true
            }
            val bodyPaint = Paint().apply {
                color = Color.DKGRAY
                textSize = 11f
            }

            var y = 44f
            canvas.drawText("ExpensePro — CA / Tax Financial Year Summary", 36f, y, titlePaint)
            y += 22f
            canvas.drawText("Taxpayer: ${userName.ifBlank { "ExpensePro User" }}   |   Period: ${summary.fyLabel} (${summary.startDateIso} to ${summary.endDateIso})", 36f, y, bodyPaint)
            y += 28f

            canvas.drawText("ANNUAL OVERVIEW", 36f, y, headerPaint)
            y += 18f
            canvas.drawText("Total Annual Income: Rs. ${String.format(Locale.US, "%,.2f", summary.totalIncome)}", 36f, y, bodyPaint)
            y += 16f
            canvas.drawText("Total Annual Expense: Rs. ${String.format(Locale.US, "%,.2f", summary.totalExpense)}", 36f, y, bodyPaint)
            y += 16f
            canvas.drawText("Net Savings: Rs. ${String.format(Locale.US, "%,.2f", summary.netSavings)}", 36f, y, bodyPaint)
            y += 16f
            canvas.drawText("Tax & Investments Total: Rs. ${String.format(Locale.US, "%,.2f", summary.totalTaxInvestments)}", 36f, y, bodyPaint)
            y += 26f

            canvas.drawText("TAX & INVESTMENT BUCKETS (80C / 80D)", 36f, y, headerPaint)
            y += 18f
            summary.taxInvestmentBuckets.forEach { b ->
                canvas.drawText("• ${b.label} (${b.count}): Rs. ${String.format(Locale.US, "%,.2f", b.totalAmount)}", 36f, y, bodyPaint)
                y += 16f
            }
            y += 18f

            canvas.drawText("CATEGORY-WISE ANNUAL BREAKDOWN", 36f, y, headerPaint)
            y += 18f
            var pageNum = 1
            summary.categoryRows.forEach { row ->
                if (y > 790f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
                    canvas = page.canvas
                    y = 44f
                }
                val line = "${row.category} (${row.entryCount})  |  Exp: Rs. ${String.format(Locale.US, "%,.2f", row.expenseTotal)}  |  Inc: Rs. ${String.format(Locale.US, "%,.2f", row.incomeTotal)}"
                canvas.drawText(line, 36f, y, bodyPaint)
                y += 16f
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
            val sb = StringBuilder()
            sb.appendLine("ExpensePro CA / Tax Financial Year Report")
            sb.appendLine("Taxpayer,\"${userName.ifBlank { "ExpensePro User" }}\"")
            sb.appendLine("Financial Year,${summary.fyLabel}")
            sb.appendLine("Period,${summary.startDateIso} to ${summary.endDateIso}")
            sb.appendLine()
            sb.appendLine("Metric,Amount (INR)")
            sb.appendLine("Annual Income,${String.format(Locale.US, "%.2f", summary.totalIncome)}")
            sb.appendLine("Annual Expense,${String.format(Locale.US, "%.2f", summary.totalExpense)}")
            sb.appendLine("Net Savings,${String.format(Locale.US, "%.2f", summary.netSavings)}")
            sb.appendLine("Tax & Investments,${String.format(Locale.US, "%.2f", summary.totalTaxInvestments)}")
            sb.appendLine()
            sb.appendLine("Tax Bucket,Count,Amount (INR)")
            summary.taxInvestmentBuckets.forEach { b ->
                sb.appendLine("\"${b.label}\",${b.count},${String.format(Locale.US, "%.2f", b.totalAmount)}")
            }
            sb.appendLine()
            sb.appendLine("Category,Entries,Expense (INR),Income (INR)")
            summary.categoryRows.forEach { r ->
                sb.appendLine("\"${r.category.replace("\"", "\"\"")}\",${r.entryCount},${String.format(Locale.US, "%.2f", r.expenseTotal)},${String.format(Locale.US, "%.2f", r.incomeTotal)}")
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
