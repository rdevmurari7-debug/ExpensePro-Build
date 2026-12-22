package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.Inflater

data class ParsedStatementRow(
    val id: String,
    val date: String,
    val note: String,
    val amount: Double,
    val type: String, // "Expense" or "Income"
    val category: String,
    val selected: Boolean = true
)

data class CsvColumnMapping(
    val dateCol: Int = -1,
    val narrationCol: Int = -1,
    val debitCol: Int = -1,
    val creditCol: Int = -1,
    val amountCol: Int = -1,
    val drCrCol: Int = -1,
    val headerRowIndex: Int = 0
)

sealed class StatementParseResult {
    data class Success(
        val rows: List<ParsedStatementRow>,
        val sourceType: String, // "CSV" or "PDF"
        val rawCsvTable: List<List<String>> = emptyList(),
        val detectedMapping: CsvColumnMapping? = null,
        val usedOcrFallback: Boolean = false
    ) : StatementParseResult()

    data class NeedsColumnMapping(
        val rawTable: List<List<String>>,
        val suggestedMapping: CsvColumnMapping
    ) : StatementParseResult()

    data object PasswordRequired : StatementParseResult()

    data class Error(val message: String) : StatementParseResult()
}

/**
 * Manual Bank Statement importer supporting:
 * - CSV / TXT exports from common Indian banks (SBI, HDFC, ICICI, Axis, Kotak, BOB)
 *   with automatic header detection and manual column mapping fallback.
 * - PDF statements (detects password-protected /Encrypt PDFs, extracts text streams,
 *   and falls back to PdfRenderer + on-device ML Kit OCR for scanned PDFs).
 */
object BankStatementParser {

    private val DATE_ISO = Regex("""\b(20\d{2})[-/](\d{1,2})[-/](\d{1,2})\b""")
    private val DATE_DMY = Regex("""\b(\d{1,2})[/.-](\d{1,2})[/.-](\d{2,4})\b""")
    private val DATE_ALPHA = Regex("""\b(\d{1,2})[\s-]+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*[\s,-]+(\d{2,4})\b""", RegexOption.IGNORE_CASE)
    private val AMOUNT_TOKEN = Regex("""[0-9][0-9,]*(?:\.[0-9]{1,2})""")

    suspend fun parseUri(
        context: Context,
        uri: Uri,
        displayNameHint: String = "",
        pdfPassword: String? = null
    ): StatementParseResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext ?: context
        val mime = runCatching { appCtx.contentResolver.getType(uri) }.getOrNull().orEmpty()
        val isPdf = mime.equals("application/pdf", ignoreCase = true) ||
            displayNameHint.lowercase(Locale.US).endsWith(".pdf") ||
            uri.toString().lowercase(Locale.US).endsWith(".pdf")

        return@withContext if (isPdf) {
            parsePdfUri(appCtx, uri, pdfPassword)
        } else {
            parseCsvUri(appCtx, uri)
        }
    }

    private fun parseCsvUri(context: Context, uri: Uri): StatementParseResult {
        return try {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: return StatementParseResult.Error("Unable to read file.")
            if (content.isBlank()) return StatementParseResult.Error("Selected file is empty.")

            val table = parseCsvTable(content)
            if (table.isEmpty()) return StatementParseResult.Error("No rows found in CSV file.")

            val mapping = detectCsvMapping(table)
            val hasValidAmountCols = mapping.debitCol >= 0 || mapping.creditCol >= 0 || mapping.amountCol >= 0
            if (mapping.dateCol < 0 || !hasValidAmountCols) {
                return StatementParseResult.NeedsColumnMapping(
                    rawTable = table.take(200),
                    suggestedMapping = mapping
                )
            }

            val rows = applyCsvMapping(table, mapping)
            if (rows.isEmpty()) {
                StatementParseResult.NeedsColumnMapping(
                    rawTable = table.take(200),
                    suggestedMapping = mapping
                )
            } else {
                StatementParseResult.Success(
                    rows = rows,
                    sourceType = "CSV",
                    rawCsvTable = table.take(200),
                    detectedMapping = mapping
                )
            }
        } catch (e: Exception) {
            StatementParseResult.Error("CSV parse failed: ${e.message ?: "Invalid format"}")
        }
    }

    fun applyCsvMapping(table: List<List<String>>, mapping: CsvColumnMapping): List<ParsedStatementRow> {
        val result = mutableListOf<ParsedStatementRow>()
        val startIdx = (mapping.headerRowIndex + 1).coerceAtLeast(0).coerceAtMost(table.size)

        for (i in startIdx until table.size) {
            val cols = table[i]
            val rawDate = cols.getOrNull(mapping.dateCol)?.trim().orEmpty()
            val isoDate = normalizeDate(rawDate)
            if (isoDate.isBlank()) continue

            val narration = if (mapping.narrationCol >= 0) {
                cols.getOrNull(mapping.narrationCol)?.trim().orEmpty()
            } else {
                ""
            }

            var type = "Expense"
            var amount = 0.0

            val debitVal = if (mapping.debitCol >= 0) parseMoney(cols.getOrNull(mapping.debitCol)) else 0.0
            val creditVal = if (mapping.creditCol >= 0) parseMoney(cols.getOrNull(mapping.creditCol)) else 0.0
            val singleAmtRaw = if (mapping.amountCol >= 0) cols.getOrNull(mapping.amountCol)?.trim().orEmpty() else ""
            val singleAmt = parseMoney(singleAmtRaw)
            val drCrStr = if (mapping.drCrCol >= 0) cols.getOrNull(mapping.drCrCol)?.trim()?.uppercase(Locale.US).orEmpty() else ""

            when {
                debitVal > 0.0 -> {
                    amount = debitVal
                    type = "Expense"
                }
                creditVal > 0.0 -> {
                    amount = creditVal
                    type = "Income"
                }
                singleAmt > 0.0 -> {
                    amount = singleAmt
                    type = when {
                        drCrStr.contains("CR") || drCrStr.contains("CREDIT") || drCrStr.contains("DEP") -> "Income"
                        drCrStr.contains("DR") || drCrStr.contains("DEBIT") || drCrStr.contains("WD") -> "Expense"
                        singleAmtRaw.trimStart().startsWith("+") -> "Income"
                        singleAmtRaw.trimStart().startsWith("-") -> "Expense"
                        singleAmtRaw.uppercase(Locale.US).endsWith("CR") -> "Income"
                        else -> "Expense"
                    }
                }
                else -> continue
            }

            if (amount <= 0.0) continue
            val cleanNote = narration.replace(Regex("\\s+"), " ").trim().take(120)
            result.add(
                ParsedStatementRow(
                    id = "imp_${System.currentTimeMillis()}_$i",
                    date = isoDate,
                    note = cleanNote.ifBlank { if (type == "Income") "Bank Credit" else "Bank Debit" },
                    amount = MoneyAndDateUtils.roundTo2(amount),
                    type = type,
                    category = guessCategory(cleanNote, type),
                    selected = true
                )
            )
        }
        return result
    }

    private fun detectCsvMapping(table: List<List<String>>): CsvColumnMapping {
        var bestRow = 0
        var bestMapping = CsvColumnMapping()
        var bestScore = -1

        val searchLimit = minOf(table.size, 25)
        for (rowIdx in 0 until searchLimit) {
            val cols = table[rowIdx]
            var dateCol = -1
            var narrationCol = -1
            var debitCol = -1
            var creditCol = -1
            var amountCol = -1
            var drCrCol = -1

            cols.forEachIndexed { idx, rawHeader ->
                val h = rawHeader.lowercase(Locale.US).trim()
                if (dateCol < 0 && (h == "date" || h.contains("txn date") || h.contains("transaction date") || h.contains("value date") || h.contains("tran date"))) {
                    dateCol = idx
                } else if (narrationCol < 0 && (h.contains("narration") || h.contains("description") || h.contains("particular") || h.contains("remark") || h.contains("detail"))) {
                    narrationCol = idx
                } else if (debitCol < 0 && (h.contains("debit") || h.contains("withdrawal") || h.contains("withdraw") || h == "dr")) {
                    debitCol = idx
                } else if (creditCol < 0 && (h.contains("credit") || h.contains("deposit") || h == "cr")) {
                    creditCol = idx
                } else if (drCrCol < 0 && (h.contains("dr/cr") || h.contains("cr/dr") || h == "type" || h.contains("d/c"))) {
                    drCrCol = idx
                } else if (amountCol < 0 && (h == "amount" || h.contains("transaction amount") || h.contains("txn amount"))) {
                    amountCol = idx
                }
            }

            // Also handle single "Dr/Cr" column combined with "Withdrawal/Deposit"
            var score = 0
            if (dateCol >= 0) score += 3
            if (narrationCol >= 0) score += 2
            if (debitCol >= 0) score += 3
            if (creditCol >= 0) score += 3
            if (amountCol >= 0) score += 2
            if (drCrCol >= 0) score += 1

            if (score > bestScore) {
                bestScore = score
                bestRow = rowIdx
                bestMapping = CsvColumnMapping(
                    dateCol = dateCol,
                    narrationCol = narrationCol,
                    debitCol = debitCol,
                    creditCol = creditCol,
                    amountCol = amountCol,
                    drCrCol = drCrCol,
                    headerRowIndex = bestRow
                )
            }
        }
        return bestMapping
    }

    private fun parseCsvTable(content: String): List<List<String>> {
        val cleaned = content.removePrefix("\uFEFF")
        val firstNonEmpty = cleaned.lineSequence().firstOrNull { it.isNotBlank() } ?: return emptyList()
        val delimiter = when {
            firstNonEmpty.count { it == '\t' } > firstNonEmpty.count { it == ',' } -> '\t'
            firstNonEmpty.count { it == ';' } > firstNonEmpty.count { it == ',' } -> ';'
            else -> ','
        }

        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < cleaned.length) {
            val ch = cleaned[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < cleaned.length && cleaned[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    currentRow.add(field.toString().trim())
                    field.clear()
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < cleaned.length && cleaned[i + 1] == '\n') i++
                    currentRow.add(field.toString().trim())
                    field.clear()
                    if (currentRow.any { it.isNotBlank() }) {
                        rows.add(currentRow.toList())
                    }
                    currentRow.clear()
                }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString().trim())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
        }
        return rows
    }

    private suspend fun parsePdfUri(
        context: Context,
        uri: Uri,
        pdfPassword: String?
    ): StatementParseResult {
        val tempFile = File(context.cacheDir, "tmp_stmt_${System.currentTimeMillis()}.pdf")
        return try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return StatementParseResult.Error("Unable to open PDF file.")
            val bytes = input.use { it.readBytes() }
            if (bytes.isEmpty()) return StatementParseResult.Error("Selected PDF is empty.")

            // Check lightweight /Encrypt marker (password-protected PDF)
            val headerSample = String(bytes, 0, minOf(bytes.size, 65536), Charsets.ISO_8859_1)
            val tailSample = if (bytes.size > 65536) {
                String(bytes, bytes.size - 65536, 65536, Charsets.ISO_8859_1)
            } else ""
            val isEncrypted = headerSample.contains("/Encrypt") || tailSample.contains("/Encrypt")
            if (isEncrypted && pdfPassword.isNullOrBlank()) {
                return StatementParseResult.PasswordRequired
            }

            FileOutputStream(tempFile).use { it.write(bytes) }

            // 1. Try lightweight text stream extraction first
            val extractedText = extractTextFromPdfBytes(bytes)
            val textRows = parseStatementLines(extractedText)
            if (textRows.isNotEmpty()) {
                return StatementParseResult.Success(
                    rows = textRows,
                    sourceType = "PDF",
                    usedOcrFallback = false
                )
            }

            // 2. Fallback to PdfRenderer + On-Device ML Kit OCR (handles scanned statements)
            val ocrText = runOcrOnPdfPages(tempFile, maxPages = 8)
            val ocrRows = parseStatementLines(ocrText)
            if (ocrRows.isNotEmpty()) {
                StatementParseResult.Success(
                    rows = ocrRows,
                    sourceType = "PDF",
                    usedOcrFallback = true
                )
            } else if (isEncrypted) {
                StatementParseResult.Error("This PDF is password-encrypted. Please export an unlocked PDF or CSV from your bank app.")
            } else {
                StatementParseResult.Error("No transaction rows detected in this PDF. Try downloading the CSV statement instead.")
            }
        } catch (se: SecurityException) {
            StatementParseResult.PasswordRequired
        } catch (e: Exception) {
            StatementParseResult.Error("PDF parse failed: ${e.message ?: "Unsupported PDF"}")
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun extractTextFromPdfBytes(pdfBytes: ByteArray): String {
        val sb = StringBuilder()
        val latin = String(pdfBytes, Charsets.ISO_8859_1)
        val streamMarker = "stream"
        val endStreamMarker = "endstream"
        var searchFrom = 0

        while (true) {
            val sIdx = latin.indexOf(streamMarker, searchFrom)
            if (sIdx < 0) break
            var dataStart = sIdx + streamMarker.length
            if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\r'.code.toByte()) dataStart++
            if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\n'.code.toByte()) dataStart++
            val eIdx = latin.indexOf(endStreamMarker, dataStart)
            if (eIdx < 0) break
            searchFrom = eIdx + endStreamMarker.length

            val chunkLen = (eIdx - dataStart).coerceAtMost(1_500_000)
            if (chunkLen <= 0) continue

            val decoded = tryInflate(pdfBytes, dataStart, chunkLen) ?: continue
            val textChunk = String(decoded, Charsets.ISO_8859_1)
            if (!textChunk.contains("Tj") && !textChunk.contains("TJ")) continue

            val tokenRegex = Regex("""\(([^()\\]*(?:\\.[^()\\]*)*)\)""")
            tokenRegex.findAll(textChunk).forEach { m ->
                val clean = m.groupValues[1]
                    .replace("\\n", "\n")
                    .replace("\\r", " ")
                    .replace("\\(", "(")
                    .replace("\\)", ")")
                    .replace("\\\\", "\\")
                if (clean.isNotBlank()) sb.append(clean).append(' ')
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    private fun tryInflate(data: ByteArray, offset: Int, length: Int): ByteArray? {
        return try {
            val inflater = Inflater()
            inflater.setInput(data, offset, length)
            val bos = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var guard = 0
            while (!inflater.finished() && guard < 1500) {
                val count = inflater.inflate(buf)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    bos.write(buf, 0, count)
                }
                guard++
            }
            inflater.end()
            if (bos.size() > 0) bos.toByteArray() else null
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun runOcrOnPdfPages(file: File, maxPages: Int): String {
        val sb = StringBuilder()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = minOf(renderer.pageCount, maxPages)
                    for (idx in 0 until count) {
                        var bmp: Bitmap? = null
                        try {
                            renderer.openPage(idx).use { page ->
                                val w = (page.width * 2).coerceAtMost(1800)
                                val h = (page.height * 2).coerceAtMost(2400)
                                bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                bmp!!.eraseColor(Color.WHITE)
                                page.render(bmp!!, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                            val targetBmp = bmp ?: continue
                            val visionText = recognizer.process(InputImage.fromBitmap(targetBmp, 0)).await()
                            sb.append(visionText.text.orEmpty()).append('\n')
                        } finally {
                            runCatching { bmp?.recycle() }
                        }
                    }
                }
            }
        } finally {
            runCatching { recognizer.close() }
        }
        return sb.toString()
    }

    private fun parseStatementLines(rawText: String): List<ParsedStatementRow> {
        if (rawText.isBlank()) return emptyList()
        val result = mutableListOf<ParsedStatementRow>()
        val lines = rawText.lines().map { it.trim() }.filter { it.length >= 10 }

        lines.forEachIndexed { idx, line ->
            val lower = line.lowercase(Locale.US)
            if (lower.contains("opening balance") || lower.contains("closing balance") ||
                lower.contains("statement summary") || lower.contains("page ")
            ) return@forEachIndexed

            val dateStr = findFirstDateInLine(line) ?: return@forEachIndexed
            val amounts = AMOUNT_TOKEN.findAll(line).mapNotNull { parseMoney(it.value).takeIf { v -> v > 0.0 } }.toList()
            if (amounts.isEmpty()) return@forEachIndexed

            // If 2+ amounts appear (e.g., Amount + Running Balance), take the transaction amount before the balance
            val txAmount = if (amounts.size >= 2) amounts[amounts.size - 2] else amounts.first()
            if (txAmount <= 0.0 || txAmount > 50_000_000.0) return@forEachIndexed

            val type = when {
                lower.contains(" cr") || lower.contains("/cr") || lower.contains("credit") ||
                    lower.contains("salary") || lower.contains("neft cr") || lower.contains("deposit") -> "Income"
                else -> "Expense"
            }

            val note = line
                .replace(DATE_ISO, "")
                .replace(DATE_DMY, "")
                .replace(DATE_ALPHA, "")
                .replace(AMOUNT_TOKEN, "")
                .replace(Regex("\\b(CR|DR|INR|RS)\\b", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(100)
                .ifBlank { if (type == "Income") "Bank Credit" else "Bank Debit" }

            result.add(
                ParsedStatementRow(
                    id = "pdf_${System.currentTimeMillis()}_$idx",
                    date = dateStr,
                    note = note,
                    amount = MoneyAndDateUtils.roundTo2(txAmount),
                    type = type,
                    category = guessCategory(note, type),
                    selected = true
                )
            )
        }
        return result
    }

    private fun findFirstDateInLine(line: String): String? {
        DATE_ISO.find(line)?.let { return normalizeDate(it.value) }
        DATE_ALPHA.find(line)?.let { return normalizeDate(it.value) }
        DATE_DMY.find(line)?.let { return normalizeDate(it.value) }
        return null
    }

    private fun normalizeDate(raw: String): String {
        val clean = raw.trim().replace(",", " ")
        if (clean.isBlank()) return ""
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }

        DATE_ISO.find(clean)?.let { m ->
            val y = m.groupValues[1].toIntOrNull() ?: return@let
            val mo = m.groupValues[2].toIntOrNull() ?: return@let
            val d = m.groupValues[3].toIntOrNull() ?: return@let
            if (y in 2000..2040 && mo in 1..12 && d in 1..31) {
                val iso = String.format(Locale.US, "%04d-%02d-%02d", y, mo, d)
                if (runCatching { isoFmt.parse(iso) }.getOrNull() != null) return iso
            }
        }

        DATE_ALPHA.find(clean)?.let { m ->
            val d = m.groupValues[1]
            val mon = m.groupValues[2].take(3)
            var y = m.groupValues[3].toIntOrNull() ?: return@let
            if (y < 100) y += 2000
            val fmt = SimpleDateFormat("d MMM yyyy", Locale.US).apply { isLenient = false }
            val parsed = runCatching { fmt.parse("$d $mon $y") }.getOrNull()
            if (parsed != null) return isoFmt.format(parsed)
        }

        DATE_DMY.find(clean)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@let
            val mo = m.groupValues[2].toIntOrNull() ?: return@let
            var y = m.groupValues[3].toIntOrNull() ?: return@let
            if (y < 100) y += 2000
            if (y in 2000..2040 && mo in 1..12 && d in 1..31) {
                val iso = String.format(Locale.US, "%04d-%02d-%02d", y, mo, d)
                if (runCatching { isoFmt.parse(iso) }.getOrNull() != null) return iso
            }
        }

        return ""
    }

    private fun parseMoney(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        val cleaned = raw
            .replace("₹", "")
            .replace("INR", "", ignoreCase = true)
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace("CR", "", ignoreCase = true)
            .replace("DR", "", ignoreCase = true)
            .replace(",", "")
            .replace(" ", "")
            .trim()
        val parsed = cleaned.toDoubleOrNull() ?: return 0.0
        return kotlin.math.abs(parsed)
    }

    private fun guessCategory(note: String, type: String): String {
        val lower = note.lowercase(Locale.US)
        if (type == "Income") {
            return when {
                lower.contains("salary") || lower.contains("sal ") -> "💰 Salary Credit"
                lower.contains("refund") || lower.contains("reversal") || lower.contains("cashback") -> "🔄 Bank Return"
                lower.contains("interest") || lower.contains("dividend") || lower.contains("profit") -> "💸 Business Profit"
                else -> "💰 Money In / Credit"
            }
        }
        return when {
            lower.contains("swiggy") || lower.contains("zomato") || lower.contains("restaurant") || lower.contains("cafe") || lower.contains("food") -> "🍔 Dining & Fast Food"
            lower.contains("dmart") || lower.contains("blinkit") || lower.contains("zepto") || lower.contains("bigbasket") || lower.contains("grocery") || lower.contains("mart") -> "🛒 Groceries"
            lower.contains("petrol") || lower.contains("fuel") || lower.contains("hpcl") || lower.contains("bpcl") || lower.contains("iocl") -> "⛽ Petrol / Fuel"
            lower.contains("pharmacy") || lower.contains("apollo") || lower.contains("medical") || lower.contains("hospital") -> "💊 Medicine"
            lower.contains("emi") || lower.contains("loan") -> "🗓️ All EMI"
            lower.contains("rent") || lower.contains("maintenance") -> "🏡 Rent & Maint."
            lower.contains("electric") || lower.contains("jio") || lower.contains("airtel") || lower.contains("bill") || lower.contains("recharge") -> "💡 Utility Bills"
            lower.contains("credit card") || lower.contains("cred ") -> "💳 Credit-Card Bill"
            lower.contains("sip") || lower.contains("mutual fund") || lower.contains("lic") || lower.contains("insurance") -> "🛡️ Insurance & Invest"
            lower.contains("uber") || lower.contains("ola") || lower.contains("irctc") || lower.contains("flight") || lower.contains("metro") -> "🚖 Traveling"
            lower.contains("atm") || lower.contains("cash") -> "💸 Cash Withdrawal"
            lower.contains("netflix") || lower.contains("hotstar") || lower.contains("spotify") || lower.contains("bookmyshow") || lower.contains("pvr") -> "🍿 Entertainment"
            else -> "📌 Misc / Other"
        }
    }
}
