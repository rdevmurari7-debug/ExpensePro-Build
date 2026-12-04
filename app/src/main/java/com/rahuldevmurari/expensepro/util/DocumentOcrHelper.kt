package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

data class ExtractedVehicleDocFields(
    val detectedDocType: String = "",
    val detectedNumber: String = "",
    val detectedExpiryDateIso: String = "",
    val detectedProvider: String = "",
    val detectedTitle: String = "",
    val detectedNotes: String = ""
)

/**
 * 100% On-device ML Kit OCR helper for Vehicle RC, Insurance, PUC, Driving License & Service bills
 * (supports JPEG/PNG images and first page of PDF documents).
 */
object DocumentOcrHelper {

    private val VEHICLE_REG_REGEX = Regex("""\b([A-Z]{2})[\s-]?(\d{2})[\s-]?([A-Z]{1,3})[\s-]?(\d{4})\b""")
    private val DL_REGEX = Regex("""\b([A-Z]{2}\d{2}[\s-]?\d{4}\d{7})\b""")
    private val DATE_SLASH_OR_DASH = Regex("""\b(\d{1,2})[/.-](\d{1,2})[/.-](\d{2,4})\b""")
    private val DATE_ISO = Regex("""\b(20\d{2})-(\d{2})-(\d{2})\b""")
    private val DATE_ALPHA = Regex("""\b(\d{1,2})[\s-](Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*[\s,-]+(20\d{2})\b""", RegexOption.IGNORE_CASE)

    private val KNOWN_INSURERS = listOf(
        "HDFC ERGO", "ICICI Lombard", "Bajaj Allianz", "TATA AIG", "New India Assurance",
        "National Insurance", "United India", "Oriental Insurance", "ACKO", "Digit",
        "Reliance General", "SBI General", "Cholamandalam", "Kotak General", "Royal Sundaram"
    )

    suspend fun extractFromLocalFile(
        context: Context,
        file: File,
        mimeType: String
    ): ExtractedVehicleDocFields = withContext(Dispatchers.Default) {
        if (!file.exists() || file.length() <= 0L) return@withContext ExtractedVehicleDocFields()
        val bitmap = if (mimeType.equals("application/pdf", ignoreCase = true) || file.name.endsWith(".pdf", ignoreCase = true)) {
            renderFirstPdfPage(file)
        } else {
            decodeBoundedBitmap(file)
        } ?: return@withContext ExtractedVehicleDocFields()

        try {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val visionText = recognizer.process(inputImage).await()
            val fullText = visionText.text.orEmpty()
            recognizer.close()
            parseRecognizedText(fullText)
        } catch (_: Exception) {
            ExtractedVehicleDocFields()
        } finally {
            runCatching { bitmap.recycle() }
        }
    }

    private fun decodeBoundedBitmap(file: File): Bitmap? {
        return try {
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
    }

    private fun renderFirstPdfPage(file: File): Bitmap? {
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    renderer.openPage(0).use { page ->
                        val width = (page.width * 2).coerceAtMost(1600)
                        val height = (page.height * 2).coerceAtMost(2200)
                        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseRecognizedText(rawText: String): ExtractedVehicleDocFields {
        if (rawText.isBlank()) return ExtractedVehicleDocFields()
        val upper = rawText.uppercase(Locale.US)

        val docType = when {
            upper.contains("POLLUTION") || upper.contains("PUC") || upper.contains("EMISSION") -> SmartFoldersHelper.DOC_TYPE_PUC
            upper.contains("DRIVING LICEN") || upper.contains("DL NO") -> SmartFoldersHelper.DOC_TYPE_DL
            upper.contains("POLICY") || upper.contains("INSURANCE") || upper.contains("INSURER") || upper.contains("PREMIUM") -> SmartFoldersHelper.DOC_TYPE_INSURANCE
            upper.contains("REGISTRATION CERTIFICATE") || upper.contains("FORM 23") || upper.contains("CHASSIS") -> SmartFoldersHelper.DOC_TYPE_RC
            upper.contains("SERVICE") || upper.contains("INVOICE") || upper.contains("GARAGE") -> SmartFoldersHelper.DOC_TYPE_SERVICE
            else -> ""
        }

        val regMatch = VEHICLE_REG_REGEX.find(upper)
        val detectedNumber = if (regMatch != null) {
            "${regMatch.groupValues[1]}${regMatch.groupValues[2]}${regMatch.groupValues[3]}${regMatch.groupValues[4]}"
        } else {
            DL_REGEX.find(upper)?.groupValues?.getOrNull(1)?.replace(Regex("[\\s-]"), "") ?: ""
        }

        val provider = KNOWN_INSURERS.firstOrNull { upper.contains(it.uppercase(Locale.US)) } ?: ""
        val expiryIso = extractLatestDateIso(rawText)

        val title = buildString {
            if (detectedNumber.isNotBlank()) append(detectedNumber)
            if (docType.isNotBlank()) {
                if (isNotEmpty()) append(" ")
                append(docType)
            }
        }.trim()

        return ExtractedVehicleDocFields(
            detectedDocType = docType,
            detectedNumber = detectedNumber,
            detectedExpiryDateIso = expiryIso,
            detectedProvider = provider,
            detectedTitle = title,
            detectedNotes = if (provider.isNotBlank()) "OCR: $provider" else ""
        )
    }

    private fun extractLatestDateIso(text: String): String {
        val candidates = mutableListOf<String>()
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }

        DATE_ISO.findAll(text).forEach { m ->
            val iso = m.value
            if (runCatching { isoFmt.parse(iso) }.getOrNull() != null) candidates.add(iso)
        }

        DATE_SLASH_OR_DASH.findAll(text).forEach { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@forEach
            val mo = m.groupValues[2].toIntOrNull() ?: return@forEach
            var y = m.groupValues[3].toIntOrNull() ?: return@forEach
            if (y < 100) y += 2000
            if (y in 2020..2050 && mo in 1..12 && d in 1..31) {
                val iso = String.format(Locale.US, "%04d-%02d-%02d", y, mo, d)
                if (runCatching { isoFmt.parse(iso) }.getOrNull() != null) candidates.add(iso)
            }
        }

        val alphaFmt = SimpleDateFormat("d MMM yyyy", Locale.US).apply { isLenient = false }
        DATE_ALPHA.findAll(text).forEach { m ->
            val d = m.groupValues[1]
            val mon = m.groupValues[2].take(3)
            val y = m.groupValues[3]
            val parsed = runCatching { alphaFmt.parse("$d $mon $y") }.getOrNull()
            if (parsed != null) candidates.add(isoFmt.format(parsed))
        }

        return candidates.maxOrNull().orEmpty()
    }
}
