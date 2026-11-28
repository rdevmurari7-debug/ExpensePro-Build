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
     * Microsoft Excel, Google Sheets, and LibreOffice will open this cleanly.
     */
    fun exportToCsv(
        context: Context,
        transactions: List<TransactionEntity>,
        filePrefix: String = "ExpensePro_Transactions",
        dateRangeHeader: String? = null
    ): File? {
        return try {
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
                        "Merchant / Note",
                        "Account",
                        "Visibility",
                        "Tags",
                        "Location",
                        "Remarks"
                    )
                    writer.write(headers.joinToString(separator = ",", postfix = "\r\n") { escapeCsv(it) })

                    // Data rows
                    transactions.forEach { tx ->
                        val row = listOf(
                            tx.id,
                            tx.date,
                            tx.type,
                            tx.category,
                            String.format(Locale.US, "%.2f", tx.amount),
                            tx.note,
                            tx.account,
                            tx.scope,
                            tx.tags,
                            tx.location,
                            tx.remarks
                        )
                        writer.write(row.joinToString(separator = ",", postfix = "\r\n") { escapeCsv(it) })
                    }

                    // Summary statistics at bottom
                    val totalIncome = transactions.filter { it.type == "Income" }.sumOf { it.amount }
                    val totalExpense = transactions.filter { it.type == "Expense" }.sumOf { it.amount }
                    val netBalance = totalIncome - totalExpense

                    writer.write("\r\n")
                    writer.write("--- SUMMARY ---\r\n")
                    writer.write("Total Transactions,${transactions.size}\r\n")
                    writer.write("Total Credit (Income),${String.format(Locale.US, "%.2f", totalIncome)}\r\n")
                    writer.write("Total Debit (Expense),${String.format(Locale.US, "%.2f", totalExpense)}\r\n")
                    writer.write("Net Savings,${String.format(Locale.US, "%.2f", netBalance)}\r\n")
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
        dateRangeHeader: String? = null
    ): SavedExportResult? {
        val cacheFile = exportToCsv(context, transactions, filePrefix, dateRangeHeader) ?: return null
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
