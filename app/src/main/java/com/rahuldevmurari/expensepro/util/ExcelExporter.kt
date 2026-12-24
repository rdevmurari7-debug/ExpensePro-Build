package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExcelExporter {

    /**
     * Exports transactions list to an Excel-compatible CSV file with UTF-8 BOM.
     * Transactions are strictly sorted in ascending date order (oldest -> newest) BEFORE
     * computing Running Balance and Closing Balance.
     */
    fun exportToCsv(
        context: Context,
        transactions: List<TransactionEntity>,
        filePrefix: String = "ExpensePro_Transactions",
        dateRangeHeader: String? = null,
        openingBalance: Double = 0.0
    ): File? {
        return try {
            val sortedTransactions = MoneyAndDateUtils.sortTransactionsAscending(transactions)

            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val fileName = "${filePrefix}_$timestamp.csv"
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, fileName)

            FileOutputStream(file).use { fos ->
                OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                    // Write UTF-8 Byte Order Mark (BOM) so Excel opens UTF-8 properly
                    writer.write("\uFEFF")

                    if (!dateRangeHeader.isNullOrBlank()) {
                        writer.write("Report Period,${escapeCsv(dateRangeHeader)}\r\n")
                    }

                    // Header row
                    val headers = listOf(
                        "Transaction ID",
                        "Date",
                        "Type",
                        "Category",
                        "Amount (₹)",
                        "Running Balance (₹)",
                        "Merchant / Note",
                        "Account",
                        "Visibility",
                        "Tags",
                        "Location",
                        "Remarks"
                    )
                    writer.write(headers.joinToString(separator = ",", postfix = "\r\n") { escapeCsv(it) })

                    // Opening Balance B/F row
                    var runningBalance = MoneyAndDateUtils.roundTo2(openingBalance)
                    val openingRow = listOf(
                        "",
                        "",
                        "Opening",
                        "Opening Balance (B/F)",
                        "",
                        MoneyAndDateUtils.formatPlainSmart(runningBalance),
                        "",
                        "",
                        "",
                        "",
                        "",
                        ""
                    )
                    writer.write(openingRow.joinToString(separator = ",", postfix = "\r\n") { escapeCsv(it) })

                    // Data rows (strictly date ascending)
                    sortedTransactions.forEach { tx ->
                        runningBalance = MoneyAndDateUtils.roundTo2(runningBalance + MoneyAndDateUtils.signedImpact(tx))
                        val splitNote = tx.categorySplits?.takeIf { it.isNotEmpty() }?.joinToString(" | ") {
                            "${it.category}: ${MoneyAndDateUtils.formatPlainSmart(it.amount)}" + if (it.note.isNotBlank()) " (${it.note})" else ""
                        }
                        val remarksOut = when {
                            splitNote.isNullOrBlank() -> tx.remarks
                            tx.remarks.isBlank() -> "Split(${tx.categorySplits!!.size}): $splitNote"
                            else -> "${tx.remarks} | Split(${tx.categorySplits!!.size}): $splitNote"
                        }
                        val catOut = if (!tx.categorySplits.isNullOrEmpty()) "${tx.category} [Split(${tx.categorySplits.size})]" else tx.category
                        val row = listOf(
                            tx.id,
                            tx.date,
                            tx.type,
                            catOut,
                            MoneyAndDateUtils.formatPlainSmart(tx.amount),
                            MoneyAndDateUtils.formatPlainSmart(runningBalance),
                            tx.note,
                            tx.account,
                            tx.canonicalScope,
                            tx.tags,
                            tx.location,
                            remarksOut
                        )
                        writer.write(row.joinToString(separator = ",", postfix = "\r\n") { escapeCsv(it) })
                    }

                    // Summary statistics at bottom
                    val totalIncome = MoneyAndDateUtils.roundTo2(sortedTransactions.filter { !it.isTransferEntry && it.type == "Income" }.sumOf { it.amount })
                    val totalExpense = MoneyAndDateUtils.roundTo2(sortedTransactions.filter { !it.isTransferEntry && it.type == "Expense" }.sumOf { it.amount })
                    val netBalance = MoneyAndDateUtils.roundTo2(totalIncome - totalExpense)
                    val closingBalance = MoneyAndDateUtils.roundTo2(openingBalance + netBalance)
                    val personalExp = MoneyAndDateUtils.roundTo2(sortedTransactions.filter { !it.isTransferEntry && it.type == "Expense" && it.canonicalScope == "personal" }.sumOf { it.amount })
                    val familyExp = MoneyAndDateUtils.roundTo2(sortedTransactions.filter { !it.isTransferEntry && it.type == "Expense" && it.canonicalScope == "family" }.sumOf { it.amount })
                    val businessExp = MoneyAndDateUtils.roundTo2(sortedTransactions.filter { !it.isTransferEntry && it.type == "Expense" && it.canonicalScope == "business" }.sumOf { it.amount })

                    writer.write("\r\n")
                    writer.write("--- SUMMARY ---\r\n")
                    writer.write("Opening Balance,${MoneyAndDateUtils.formatPlainSmart(openingBalance)}\r\n")
                    writer.write("Total Transactions,${sortedTransactions.size}\r\n")
                    writer.write("Total Credit (Income),${MoneyAndDateUtils.formatPlainSmart(totalIncome)}\r\n")
                    writer.write("Total Debit (Expense),${MoneyAndDateUtils.formatPlainSmart(totalExpense)}\r\n")
                    writer.write("Net Savings,${MoneyAndDateUtils.formatPlainSmart(netBalance)}\r\n")
                    writer.write("Closing Balance,${MoneyAndDateUtils.formatPlainSmart(closingBalance)}\r\n")
                    writer.write("Scope Expense - Personal,${MoneyAndDateUtils.formatPlainSmart(personalExp)}\r\n")
                    writer.write("Scope Expense - Family,${MoneyAndDateUtils.formatPlainSmart(familyExp)}\r\n")
                    writer.write("Scope Expense - Business,${MoneyAndDateUtils.formatPlainSmart(businessExp)}\r\n")
                }
            }
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Exports transactions to an Excel-compatible CSV and saves it directly into "Download/ExpensePro".
     */
    fun exportAndSaveToDedicatedFolder(
        context: Context,
        transactions: List<TransactionEntity>,
        filePrefix: String = "ExpensePro_Transactions",
        dateRangeHeader: String? = null,
        openingBalance: Double = 0.0
    ): SavedExportResult? {
        val cacheFile = exportToCsv(context, transactions, filePrefix, dateRangeHeader, openingBalance) ?: return null
        return ExportStorageHelper.saveToDedicatedFolder(
            context = context,
            sourceFile = cacheFile,
            fileName = cacheFile.name,
            mimeType = "text/csv"
        )
    }

    /**
     * Shares the generated CSV file via Android Share sheet to Excel, Sheets, WhatsApp, Gmail, etc.
     */
    fun shareFile(context: Context, file: File, title: String = "Export Expense Data") {
        try {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, "Here is the exported Excel/CSV expense report from ExpensePro.")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(shareIntent, "Open in Excel / Share Report")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Failed to share file: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun escapeCsv(value: String): String {
        var str = value.replace("\r", " ").replace("\n", " ")
        if (str.contains(",") || str.contains("\"") || str.contains(";")) {
            str = str.replace("\"", "\"\"")
            return "\"$str\""
        }
        return str
    }
}
