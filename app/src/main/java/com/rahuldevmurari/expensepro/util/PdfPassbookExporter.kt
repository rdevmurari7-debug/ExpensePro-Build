package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.core.content.FileProvider
import com.rahuldevmurari.expensepro.BuildConfig
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfPassbookExporter {

    private fun formatCurrency(amount: Double): String {
        val format = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
        format.maximumFractionDigits = 0
        return format.format(amount)
    }

    /**
     * Generates a clean, multi-page A4 Bank Passbook PDF statement.
     */
    fun generatePassbookPdf(
        context: Context,
        userName: String,
        periodLabel: String,
        transactions: List<TransactionEntity>,
        balanceBank: Double,
        balanceCash: Double,
        balanceCreditCard: Double,
        totalNetWorth: Double
    ): File? {
        val pdfDocument = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 18f
            color = Color.WHITE
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textSize = 10f
            color = Color.parseColor("#CBD5E1")
        }
        val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 12f
            color = Color.parseColor("#0F172A")
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textSize = 9.5f
            color = Color.parseColor("#64748B")
        }
        val valueBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 12.5f
            color = Color.parseColor("#0F172A")
        }
        val greenValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 12f
            color = Color.parseColor("#059669")
        }
        val redValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 12f
            color = Color.parseColor("#DC2626")
        }
        val tableHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 9.5f
            color = Color.WHITE
        }
        val cellTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textSize = 9f
            color = Color.parseColor("#1E293B")
        }
        val cellBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 9f
            color = Color.parseColor("#0F172A")
        }
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
            color = Color.parseColor("#E2E8F0")
        }

        val totalIncome = transactions.filter { it.type == "Income" }.sumOf { it.amount }
        val totalExpense = transactions.filter { it.type == "Expense" }.sumOf { it.amount }
        val netSavings = totalIncome - totalExpense

        val categoryTotals = mutableMapOf<String, Double>()
        transactions.filter { it.type == "Expense" }.forEach { tx ->
            categoryTotals[tx.category] = (categoryTotals[tx.category] ?: 0.0) + tx.amount
        }
        val topCategories = categoryTotals.entries.sortedByDescending { it.value }.take(6)

        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        var page = pdfDocument.startPage(pageInfo)
        var canvas = page.canvas

        // 1. Draw Top Header Banner
        boxPaint.color = Color.parseColor("#0F172A")
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 92f, boxPaint)
        boxPaint.color = Color.parseColor("#10B981")
        canvas.drawRect(0f, 88f, pageWidth.toFloat(), 92f, boxPaint)

        canvas.drawText("EXPENSE PRO • MONTHLY PASSBOOK STATEMENT", 32f, 36f, titlePaint)
        val genDate = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
        canvas.drawText("Account Holder: $userName   |   Period: $periodLabel", 32f, 56f, subtitlePaint)
        canvas.drawText("Generated on: $genDate   |   Helpline / WhatsApp: +91 9722556755", 32f, 74f, subtitlePaint)

        var y = 114f

        // 2. Account Balances Summary Box
        canvas.drawText("1. OVERALL WALLET & BANK BALANCES", 32f, y, sectionTitlePaint)
        y += 10f

        val balRect = RectF(32f, y, pageWidth - 32f, y + 58f)
        boxPaint.color = Color.parseColor("#F8FAFC")
        canvas.drawRoundRect(balRect, 8f, 8f, boxPaint)
        canvas.drawRoundRect(balRect, 8f, 8f, strokePaint)

        val colW = (pageWidth - 64f) / 4f
        val balances = listOf(
            "Total Net Worth" to formatCurrency(totalNetWorth),
            "Bank Account" to formatCurrency(balanceBank),
            "Cash in Hand" to formatCurrency(balanceCash),
            "Credit Card" to formatCurrency(balanceCreditCard)
        )
        balances.forEachIndexed { idx, (lbl, valStr) ->
            val x = 44f + idx * colW
            canvas.drawText(lbl, x, y + 22f, labelPaint)
            canvas.drawText(valStr, x, y + 42f, valueBoldPaint)
        }

        y += 76f

        // 3. Monthly Income vs Expense Passbook Summary Box
        canvas.drawText("2. PASSBOOK CASHFLOW SUMMARY ($periodLabel)", 32f, y, sectionTitlePaint)
        y += 10f

        val flowRect = RectF(32f, y, pageWidth - 32f, y + 58f)
        boxPaint.color = Color.parseColor("#EFF6FF")
        canvas.drawRoundRect(flowRect, 8f, 8f, boxPaint)
        canvas.drawRoundRect(flowRect, 8f, 8f, strokePaint)

        val flowColW = (pageWidth - 64f) / 3f
        canvas.drawText("Total Credit (Money In)", 44f, y + 22f, labelPaint)
        canvas.drawText("+ ${formatCurrency(totalIncome)}", 44f, y + 42f, greenValuePaint)

        canvas.drawText("Total Debit (Money Out)", 44f + flowColW, y + 22f, labelPaint)
        canvas.drawText("- ${formatCurrency(totalExpense)}", 44f + flowColW, y + 42f, redValuePaint)

        canvas.drawText("Net Period Balance", 44f + flowColW * 2, y + 22f, labelPaint)
        val netPaint = if (netSavings >= 0) greenValuePaint else redValuePaint
        val netPrefix = if (netSavings >= 0) "+ " else ""
        canvas.drawText("$netPrefix${formatCurrency(netSavings)}", 44f + flowColW * 2, y + 42f, netPaint)

        y += 76f

        // 4. Category Summary Table
        if (topCategories.isNotEmpty()) {
            canvas.drawText("3. TOP EXPENSE CATEGORIES BREAKDOWN", 32f, y, sectionTitlePaint)
            y += 10f

            val catBoxHeight = (topCategories.size * 20f) + 16f
            val catRect = RectF(32f, y, pageWidth - 32f, y + catBoxHeight)
            boxPaint.color = Color.parseColor("#FFFFFF")
            canvas.drawRoundRect(catRect, 8f, 8f, boxPaint)
            canvas.drawRoundRect(catRect, 8f, 8f, strokePaint)

            var catY = y + 18f
            topCategories.forEach { (catName, amt) ->
                val pct = if (totalExpense > 0) (amt / totalExpense) * 100.0 else 0.0
                val cleanCat = catName.take(28)
                canvas.drawText(cleanCat, 44f, catY, cellBoldPaint)

                // Draw mini progress bar
                val barLeft = 220f
                val barMaxW = 180f
                val barFillW = ((pct / 100.0) * barMaxW).toFloat().coerceIn(4f, barMaxW)
                boxPaint.color = Color.parseColor("#E2E8F0")
                canvas.drawRoundRect(RectF(barLeft, catY - 7f, barLeft + barMaxW, catY - 1f), 3f, 3f, boxPaint)
                boxPaint.color = Color.parseColor("#2563EB")
                canvas.drawRoundRect(RectF(barLeft, catY - 7f, barLeft + barFillW, catY - 1f), 3f, 3f, boxPaint)

                canvas.drawText(
                    "${formatCurrency(amt)} (${String.format(Locale.US, "%.1f", pct)}%)",
                    415f,
                    catY,
                    cellBoldPaint
                )
                catY += 20f
            }
            y += catBoxHeight + 18f
        }

        // 5. Detailed Transaction Passbook Table
        canvas.drawText("4. ITEMIZED PASSBOOK LEDGER (${transactions.size} Entries)", 32f, y, sectionTitlePaint)
        y += 10f

        fun drawTableHeader(c: Canvas, topY: Float): Float {
            val headerRect = RectF(32f, topY, pageWidth - 32f, topY + 24f)
            boxPaint.color = Color.parseColor("#1E3A8A")
            c.drawRoundRect(headerRect, 4f, 4f, boxPaint)
            c.drawText("DATE", 40f, topY + 15f, tableHeaderPaint)
            c.drawText("CATEGORY & PARTICULARS", 110f, topY + 15f, tableHeaderPaint)
            c.drawText("ACCOUNT", 340f, topY + 15f, tableHeaderPaint)
            c.drawText("TYPE", 420f, topY + 15f, tableHeaderPaint)
            c.drawText("AMOUNT (INR)", 475f, topY + 15f, tableHeaderPaint)
            return topY + 26f
        }

        fun drawFooter(c: Canvas, pgNum: Int) {
            c.drawText(
                "Generated by ExpensePro v${BuildConfig.VERSION_NAME} • 100% Offline & Cloud Synced Personal Finance Passbook • Page $pgNum",
                32f,
                pageHeight - 20f,
                labelPaint
            )
        }

        y = drawTableHeader(canvas, y)

        if (transactions.isEmpty()) {
            canvas.drawText("No transactions recorded in this statement period.", 44f, y + 20f, labelPaint)
        } else {
            transactions.forEachIndexed { index, tx ->
                if (y > pageHeight - 54f) {
                    drawFooter(canvas, pageNumber)
                    pdfDocument.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    page = pdfDocument.startPage(pageInfo)
                    canvas = page.canvas

                    // Continuation header
                    boxPaint.color = Color.parseColor("#0F172A")
                    canvas.drawRect(0f, 0f, pageWidth.toFloat(), 48f, boxPaint)
                    canvas.drawText("EXPENSE PRO PASSBOOK • $periodLabel (Continued)", 32f, 30f, titlePaint)
                    y = drawTableHeader(canvas, 64f)
                }

                if (index % 2 == 0) {
                    boxPaint.color = Color.parseColor("#F8FAFC")
                    canvas.drawRect(32f, y, pageWidth - 32f, y + 20f, boxPaint)
                }

                val rowTextY = y + 14f
                canvas.drawText(tx.date, 40f, rowTextY, cellTextPaint)

                val particulars = if (tx.note.isNotBlank()) "${tx.category} - ${tx.note}" else tx.category
                canvas.drawText(particulars.take(36), 110f, rowTextY, cellBoldPaint)
                canvas.drawText(tx.account.take(12), 340f, rowTextY, cellTextPaint)

                val isIncome = tx.type == "Income"
                val typeLabel = if (isIncome) "CR (+)" else "DR (-)"
                val amtPaint = Paint(cellBoldPaint).apply {
                    color = if (isIncome) Color.parseColor("#059669") else Color.parseColor("#DC2626")
                }
                canvas.drawText(typeLabel, 420f, rowTextY, amtPaint)
                val sign = if (isIncome) "+" else "-"
                canvas.drawText("$sign${formatCurrency(tx.amount)}", 475f, rowTextY, amtPaint)

                y += 20f
            }
        }

        drawFooter(canvas, pageNumber)
        pdfDocument.finishPage(page)

        return try {
            val safePeriod = periodLabel.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
            val fileName = "ExpensePro_Passbook_${safePeriod}_${timestamp}.pdf"
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, fileName)
            FileOutputStream(file).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfDocument.close()
            file
        } catch (e: Exception) {
            e.printStackTrace()
            pdfDocument.close()
            null
        }
    }

    /**
     * Generates the PDF Passbook and saves it directly into the dedicated "Download/ExpensePro" folder.
     */
    fun generateAndSavePassbookPdf(
        context: Context,
        userName: String,
        periodLabel: String,
        transactions: List<TransactionEntity>,
        balanceBank: Double,
        balanceCash: Double,
        balanceCreditCard: Double,
        totalNetWorth: Double
    ): SavedExportResult? {
        val cacheFile = generatePassbookPdf(
            context = context,
            userName = userName,
            periodLabel = periodLabel,
            transactions = transactions,
            balanceBank = balanceBank,
            balanceCash = balanceCash,
            balanceCreditCard = balanceCreditCard,
            totalNetWorth = totalNetWorth
        ) ?: return null

        return ExportStorageHelper.saveToDedicatedFolder(
            context = context,
            sourceFile = cacheFile,
            fileName = cacheFile.name,
            mimeType = "application/pdf"
        )
    }

    /**
     * Opens the generated PDF directly in a PDF viewer app if available (falling back to Share chooser).
     */
    fun openPdfViewer(context: Context, file: File) {
        try {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
        } catch (_: Exception) {
            shareOrSavePdf(context, file, "Open / Share PDF Passbook")
        }
    }

    /**
     * Shares the PDF Passbook directly to WhatsApp (or system share sheet if WhatsApp isn't installed).
     */
    fun sharePdfOnWhatsApp(
        context: Context,
        file: File,
        periodLabel: String,
        totalIncome: Double,
        totalExpense: Double,
        netBalance: Double
    ) {
        try {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val summaryText = buildString {
                append("📊 *ExpensePro Monthly Passbook ($periodLabel)*\n")
                append("━━━━━━━━━━━━━━━━━━━━\n")
                append("🟢 *Total Income:* ${formatCurrency(totalIncome)}\n")
                append("🔴 *Total Expense:* ${formatCurrency(totalExpense)}\n")
                append("💰 *Net Savings:* ${formatCurrency(netBalance)}\n")
                append("━━━━━━━━━━━━━━━━━━━━\n")
                append("📄 Detailed PDF Passbook Statement attached below.")
            }

            val whatsappIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, summaryText)
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            try {
                context.startActivity(whatsappIntent)
            } catch (_: Exception) {
                // Fallback to universal chooser if standard WhatsApp package is not present
                shareOrSavePdf(context, file, "Share Passbook PDF ($periodLabel)", summaryText)
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to share PDF: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Opens system share / save sheet for the generated PDF Passbook.
     */
    fun shareOrSavePdf(
        context: Context,
        file: File,
        title: String = "Download / Share PDF Passbook",
        caption: String = "Attached is the official ExpensePro PDF Passbook Statement."
    ) {
        try {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(shareIntent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to open PDF: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
