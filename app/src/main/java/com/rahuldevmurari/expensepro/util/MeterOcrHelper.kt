package com.rahuldevmurari.expensepro.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

data class MeterOcrResult(
    val candidates: List<Double> = emptyList(),
    val rawText: String = ""
)

/**
 * On-device ML Kit Text Recognition helper for Utility & Solar meter photos.
 * Extracts plausible numeric reading candidates (including decimals like kWh / m³).
 */
object MeterOcrHelper {

    private val READING_REGEX = Regex("""\b\d{1,7}(?:\.\d{1,2})?\b""")

    suspend fun extractReadingCandidates(file: File): MeterOcrResult = withContext(Dispatchers.Default) {
        if (!file.exists() || file.length() <= 0L) return@withContext MeterOcrResult()
        val bitmap = decodeBoundedBitmap(file) ?: return@withContext MeterOcrResult()
        var recognizer = null as com.google.mlkit.vision.text.TextRecognizer?
        try {
            recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val visionText = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            val fullText = visionText.text.orEmpty()
            val candidates = parseCandidates(fullText)
            MeterOcrResult(candidates = candidates, rawText = fullText)
        } catch (_: Exception) {
            MeterOcrResult()
        } finally {
            try { recognizer?.close() } catch (_: Exception) {}
            try { if (!bitmap.isRecycled) bitmap.recycle() } catch (_: Exception) {}
        }
    }

    internal fun parseCandidates(rawText: String): List<Double> {
        if (rawText.isBlank()) return emptyList()
        val scored = linkedMapOf<Double, Int>()
        rawText.lines().forEach { line ->
            val lower = line.lowercase()
            val lineBonus = if (lower.contains("kwh") || lower.contains("unit") || lower.contains("imp") || lower.contains("exp") || lower.contains("total")) 20 else 0
            READING_REGEX.findAll(line.replace(",", "")).forEach { match ->
                val raw = match.value
                // Skip obvious 4-digit years like 2024..2035 unless tagged
                val asInt = raw.toIntOrNull()
                if (raw.length == 4 && asInt != null && asInt in 2020..2035 && lineBonus == 0) {
                    return@forEach
                }
                val num = raw.toDoubleOrNull() ?: return@forEach
                if (num <= 0.0 || num > 9_999_999.0) return@forEach
                val digitScore = raw.replace(".", "").length * 3 + (if (raw.contains('.')) 5 else 0) + lineBonus
                val prev = scored[num] ?: -1
                if (digitScore > prev) scored[num] = digitScore
            }
        }
        return scored.entries
            .sortedWith(compareByDescending<Map.Entry<Double, Int>> { it.value }.thenByDescending { it.key })
            .map { it.key }
            .take(8)
    }

    private fun decodeBoundedBitmap(file: File, maxDim: Int = 1400): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: Exception) {
            null
        }
    }
}
