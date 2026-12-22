package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

data class ExtractedReceiptFields(
    val amount: Double? = null,
    val dateIso: String = "",
    val merchantOrNote: String = "",
    val suggestedCategory: String = "",
    val rawText: String = ""
)

/**
 * On-device ML Kit OCR parser for normal expense bills & receipts.
 * Extracts Total/Grand Total/Net Payable amount, Indian date formats,
 * clean business/merchant name, and category suggestion.
 */
object ReceiptOcrHelper {

    private val TOTAL_LINE_REGEX = Regex(
        """(grand\s*total|net\s*payable|amount\s*due|total\s*payable|bill\s*total|amount\s*paid|final\s*amount|total\s*amount|total)\s*[:=-]?\s*(?:rs\.?|inr|₹)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val CURRENCY_NUMBER_REGEX = Regex(
        """(?:₹|rs\.?|inr)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val PLAIN_DECIMAL_REGEX = Regex("""\b([0-9]{1,6}(?:,[0-9]{2,3})*\.[0-9]{2})\b""")

    private val DATE_ISO = Regex("""\b(20\d{2})[-/](\d{1,2})[-/](\d{1,2})\b""")
    private val DATE_DMY = Regex("""\b(\d{1,2})[/.-](\d{1,2})[/.-](\d{2,4})\b""")
    private val DATE_ALPHA = Regex(
        """\b(\d{1,2})[\s-]+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*[\s,-]+(20\d{2})\b""",
        RegexOption.IGNORE_CASE
    )

    private val HEADER_NOISE = listOf(
        "tax invoice", "cash memo", "invoice", "receipt", "bill of supply",
        "gstin", "gst no", "cin", "fssai", "welcome", "thank you", "duplicate",
        "original", "copy", "phone", "tel:", "mob:", "date:", "time:", "bill no",
        "order id", "table no", "cashier", "www.", "http", "@", "pos"
    )

    suspend fun extractFromFile(file: File): ExtractedReceiptFields = withContext(Dispatchers.Default) {
        if (!file.exists() || file.length() <= 0L) return@withContext ExtractedReceiptFields()
        val bitmap = decodeBoundedBitmap(file) ?: return@withContext ExtractedReceiptFields()
        try {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val visionText = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            val fullText = visionText.text.orEmpty()
            recognizer.close()
            parseText(fullText)
        } catch (_: Exception) {
            ExtractedReceiptFields()
        } finally {
            runCatching { bitmap.recycle() }
        }
    }

    suspend fun extractFromUri(context: Context, uri: Uri): ExtractedReceiptFields = withContext(Dispatchers.Default) {
        val appCtx = context.applicationContext ?: context
        val bitmap = try {
            val raw = appCtx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext ExtractedReceiptFields()
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, opts)
            var sample = 1
            while ((opts.outWidth / sample) > 1600 || (opts.outHeight / sample) > 1600) {
                sample *= 2
            }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (_: Exception) {
            null
        } ?: return@withContext ExtractedReceiptFields()

        try {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val visionText = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            val fullText = visionText.text.orEmpty()
            recognizer.close()
            parseText(fullText)
        } catch (_: Exception) {
            ExtractedReceiptFields()
        } finally {
            runCatching { bitmap.recycle() }
        }
    }

    private fun decodeBoundedBitmap(file: File): Bitmap? = try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        while ((opts.outWidth / sample) > 1600 || (opts.outHeight / sample) > 1600) {
            sample *= 2
        }
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (_: Exception) {
        null
    }

    fun parseText(rawText: String): ExtractedReceiptFields {
        if (rawText.isBlank()) return ExtractedReceiptFields()
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotBlank() }

        val amount = extractTotalAmount(rawText, lines)
        val dateIso = extractDateIso(rawText)
        val merchant = extractMerchantName(lines)
        val category = suggestCategory(rawText)

        return ExtractedReceiptFields(
            amount = amount,
            dateIso = dateIso,
            merchantOrNote = merchant,
            suggestedCategory = category,
            rawText = rawText
        )
    }

    private fun extractTotalAmount(fullText: String, lines: List<String>): Double? {
        // 1. Highest priority: explicit Total / Grand Total / Net Payable / Amount Due lines
        val totalMatches = mutableListOf<Pair<Int, Double>>()
        for (line in lines) {
            val m = TOTAL_LINE_REGEX.find(line) ?: continue
            val lowerLine = line.lowercase(Locale.US)
            if (lowerLine.contains("sub total") || lowerLine.contains("subtotal")) continue
            val valNum = parseAmount(m.groupValues[2]) ?: continue
            if (valNum in 1.0..10_000_000.0) {
                val keyword = m.groupValues[1].lowercase(Locale.US)
                val priority = when {
                    keyword.contains("grand") || keyword.contains("net payable") || keyword.contains("amount due") -> 4
                    keyword.contains("payable") || keyword.contains("final") || keyword.contains("paid") -> 3
                    else -> 2
                }
                totalMatches.add(priority to valNum)
            }
        }
        if (totalMatches.isNotEmpty()) {
            return totalMatches.sortedWith(compareByDescending<Pair<Int, Double>> { it.first }.thenByDescending { it.second })
                .first().second
        }

        // 2. Next priority: largest ₹ / Rs. / INR prefixed value
        val currencyValues = CURRENCY_NUMBER_REGEX.findAll(fullText)
            .mapNotNull { parseAmount(it.groupValues[1]) }
            .filter { it in 1.0..10_000_000.0 }
            .toList()
        if (currencyValues.isNotEmpty()) {
            return currencyValues.maxOrNull()
        }

        // 3. Fallback: largest decimal number with 2 fractional digits
        val decimalValues = PLAIN_DECIMAL_REGEX.findAll(fullText)
            .mapNotNull { parseAmount(it.groupValues[1]) }
            .filter { it in 1.0..1_000_000.0 }
            .toList()
        return decimalValues.maxOrNull()
    }

    private fun parseAmount(raw: String): Double? {
        val cleaned = raw.replace(",", "").trim()
        return cleaned.toDoubleOrNull()?.let { MoneyAndDateUtils.roundTo2(it) }
    }

    private fun extractDateIso(text: String): String {
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }

        DATE_ISO.findAll(text).forEach { m ->
            val y = m.groupValues[1].toIntOrNull() ?: return@forEach
            val mo = m.groupValues[2].toIntOrNull() ?: return@forEach
            val d = m.groupValues[3].toIntOrNull() ?: return@forEach
            if (y in 2015..2035 && mo in 1..12 && d in 1..31) {
                val iso = String.format(Locale.US, "%04d-%02d-%02d", y, mo, d)
                if (runCatching { isoFmt.parse(iso) }.getOrNull() != null) return iso
            }
        }

        val alphaFmt = SimpleDateFormat("d MMM yyyy", Locale.US).apply { isLenient = false }
        DATE_ALPHA.findAll(text).forEach { m ->
            val d = m.groupValues[1]
            val mon = m.groupValues[2].take(3)
            val y = m.groupValues[3]
            val parsed = runCatching { alphaFmt.parse("$d $mon $y") }.getOrNull()
            if (parsed != null) return isoFmt.format(parsed)
        }

        DATE_DMY.findAll(text).forEach { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@forEach
            val mo = m.groupValues[2].toIntOrNull() ?: return@forEach
            var y = m.groupValues[3].toIntOrNull() ?: return@forEach
            if (y < 100) y += 2000
            if (y in 2015..2035 && mo in 1..12 && d in 1..31) {
                val iso = String.format(Locale.US, "%04d-%02d-%02d", y, mo, d)
                if (runCatching { isoFmt.parse(iso) }.getOrNull() != null) return iso
            }
        }

        return ""
    }

    private fun extractMerchantName(lines: List<String>): String {
        for (line in lines.take(6)) {
            val lower = line.lowercase(Locale.US)
            if (line.length < 3 || line.length > 52) continue
            if (HEADER_NOISE.any { lower.contains(it) }) continue
            val letterCount = line.count { it.isLetter() }
            if (letterCount < 3) continue
            val digitRatio = line.count { it.isDigit() }.toFloat() / line.length.toFloat()
            if (digitRatio > 0.45f) continue
            return line.trim()
        }
        return ""
    }

    private fun suggestCategory(rawText: String): String {
        val lower = rawText.lowercase(Locale.US)
        return when {
            lower.containsAny("petrol", "diesel", "fuel", "cng", "hpcl", "bpcl", "iocl", "indian oil", "shell", "bharat petroleum") -> "⛽ Petrol / Fuel"
            lower.containsAny("pharmacy", "medical", "chemist", "apollo", "medplus", "hospital", "clinic", "tablet", "medicine", "doctor", "pathology", "lab") -> "💊 Medicine"
            lower.containsAny("restaurant", "cafe", "coffee", "pizza", "burger", "dining", "hotel", "bistro", "bakery", "swiggy", "zomato", "dominos", "kfc", "mcdonald", "starbucks", "food") -> "🍔 Dining & Fast Food"
            lower.containsAny("dmart", "d-mart", "supermarket", "mart", "reliance fresh", "bigbasket", "blinkit", "zepto", "instamart", "kirana", "grocery", "groceries", "more retail", "spencer") -> "🛒 Groceries"
            lower.containsAny("vegetable", "sabzi", "fruits", "mandi", "fresh produce") -> "🥦 Vegetables"
            lower.containsAny("electricity", "power", "gas bill", "broadband", "jiofiber", "airtel", "recharge", "water bill", "utility", "bescom", "torrent power", "dgvcl", "pgvcl") -> "💡 Utility Bills"
            lower.containsAny("uber", "ola", "rapido", "irctc", "train", "flight", "indigo", "airline", "metro", "bus", "toll", "fastag") -> "🚖 Traveling"
            lower.containsAny("cinema", "movie", "pvr", "inox", "bookmyshow", "multiplex") -> "🍿 Entertainment"
            lower.containsAny("myntra", "ajio", "zara", "h&m", "trends", "westside", "pantaloons", "apparel", "garment", "clothing", "shoe", "lifestyle") -> "🛍️ Clothes & Personal"
            lower.containsAny("service center", "garage", "tyre", "engine oil", "spare parts", "car wash", "bike service") -> "🛠️ Vehicle Care"
            lower.containsAny("tuition", "school", "college", "university", "course", "books", "stationery", "fees") -> "📚 Education & Fees"
            else -> ""
        }
    }

    private fun String.containsAny(vararg keywords: String): Boolean =
        keywords.any { this.contains(it) }
}
