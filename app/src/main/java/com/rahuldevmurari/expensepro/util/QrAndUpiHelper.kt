package com.rahuldevmurari.expensepro.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.rahuldevmurari.expensepro.data.model.UdhaarEntry
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.text.NumberFormat
import java.util.Locale

object QrAndUpiHelper {

    fun formatInr(amount: Double): String {
        val formatter = NumberFormat.getNumberInstance(Locale("en", "IN"))
        formatter.maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        return "₹${formatter.format(amount)}"
    }

    fun buildUpiUri(
        pa: String,
        pn: String,
        amount: Double,
        note: String
    ): String {
        val cleanPa = pa.trim()
        val cleanPn = URLEncoder.encode(pn.trim().ifBlank { "ExpensePro" }, "UTF-8")
        val cleanAm = String.format(Locale.US, "%.2f", amount.coerceAtLeast(0.01))
        val cleanTn = URLEncoder.encode(note.trim().ifBlank { "Udhaar Settlement" }.take(60), "UTF-8")
        return "upi://pay?pa=$cleanPa&pn=$cleanPn&am=$cleanAm&cu=INR&tn=$cleanTn"
    }

    fun launchUpiPayment(
        context: Context,
        upiIdOrPhone: String,
        payeeName: String,
        amount: Double,
        note: String
    ): Boolean {
        val trimmed = upiIdOrPhone.trim()
        if (trimmed.isBlank()) {
            Toast.makeText(context, "Please enter a valid UPI ID", Toast.LENGTH_SHORT).show()
            return false
        }
        val upiUri = buildUpiUri(trimmed, payeeName, amount, note)
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Pay ${formatInr(amount)} via UPI").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No UPI app found on this device", Toast.LENGTH_LONG).show()
            false
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to open UPI app: ${e.message}", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun generateQrBitmap(content: String, sizePx: Int = 640): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 2
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun saveQrBitmapToCache(context: Context, bitmap: Bitmap, fileName: String = "upi_qr_payment.png"): File? {
        return try {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            file
        } catch (_: Exception) {
            null
        }
    }

    fun buildUdhaarReminderMessage(
        language: String,
        entry: UdhaarEntry,
        userName: String,
        myUpiId: String = ""
    ): String {
        val pendingAmt = if (!entry.isSettled && entry.remainingAmount > 0.0) {
            entry.remainingAmount
        } else {
            entry.amount
        }
        val amtStr = formatInr(pendingAmt)
        val notePart = entry.note.ifBlank { "Hisab" }
        val upiLineEn = if (myUpiId.isNotBlank()) "\nUPI ID: $myUpiId" else ""
        val upiLineHi = if (myUpiId.isNotBlank()) "\nUPI ID: $myUpiId" else ""
        val upiLineGu = if (myUpiId.isNotBlank()) "\nUPI ID: $myUpiId" else ""

        return when (language.uppercase(Locale.US)) {
            "HI" -> {
                if (entry.type == "GAVE") {
                    "नमस्ते ${entry.personName} जी 🙏\nयह एक विनम्र रिमाइंडर है कि $notePart का $amtStr बाकी है (दिनांक: ${entry.date})। कृपया सुविधा अनुसार भुगतान कर दें।$upiLineHi\nधन्यवाद,\n$userName"
                } else {
                    "नमस्ते ${entry.personName} जी 🙏\n$notePart का मेरा $amtStr बकाया है (दिनांक: ${entry.date})। मैं जल्द ही भुगतान कर दूंगा। धन्यवाद!\n- $userName"
                }
            }
            "GU" -> {
                if (entry.type == "GAVE") {
                    "નમસ્તે ${entry.personName} ભાઈ/બેન 🙏\n$notePart ના $amtStr બાકી છે (તારીખ: ${entry.date}). કૃપા કરીને અનુકૂળતાએ ચૂકવી દેવા વિનંતી.$upiLineGu\nઆભાર,\n$userName"
                } else {
                    "નમસ્તે ${entry.personName} 🙏\n$notePart ના મારા $amtStr બાકી છે (તારીખ: ${entry.date}). હું જલ્દી ચૂકવી દઈશ. આભાર!\n- $userName"
                }
            }
            else -> {
                if (entry.type == "GAVE") {
                    "Hello ${entry.personName}, friendly reminder that $amtStr is pending for $notePart (Date: ${entry.date}). Please pay at your convenience.$upiLineEn\nThanks,\n$userName"
                } else {
                    "Hello ${entry.personName}, I have noted $amtStr payable to you for $notePart (Date: ${entry.date}). I will settle it soon.\nThanks,\n$userName"
                }
            }
        }
    }

    fun openWhatsAppTextMessage(context: Context, phone: String, message: String) {
        val cleanPhone = phone.replace(Regex("[^0-9]"), "")
        val formattedPhone = when {
            cleanPhone.length == 10 -> "91$cleanPhone"
            cleanPhone.startsWith("91") && cleanPhone.length == 12 -> cleanPhone
            else -> cleanPhone
        }
        val encodedMsg = URLEncoder.encode(message, "UTF-8")
        val url = if (formattedPhone.isNotBlank()) {
            "https://wa.me/$formattedPhone?text=$encodedMsg"
        } else {
            "https://wa.me/?text=$encodedMsg"
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share Reminder"))
        }
    }

    fun shareQrOnWhatsApp(
        context: Context,
        qrFile: File,
        phone: String,
        messageText: String
    ) {
        val uri = try {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", qrFile)
        } catch (e: Exception) {
            Toast.makeText(context, "Could not prepare QR image: ${e.message}", Toast.LENGTH_SHORT).show()
            return
        }

        val cleanPhone = phone.replace(Regex("[^0-9]"), "")
        val jidPhone = when {
            cleanPhone.length == 10 -> "91$cleanPhone"
            cleanPhone.startsWith("91") && cleanPhone.length == 12 -> cleanPhone
            else -> cleanPhone
        }

        val whatsappPackages = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in whatsappPackages) {
            try {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    setPackage(pkg)
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, messageText)
                    if (jidPhone.isNotBlank()) {
                        putExtra("jid", "$jidPhone@s.whatsapp.net")
                    }
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // Try next package
            } catch (_: Exception) {
                // Fallback below
            }
        }

        // Generic chooser fallback
        try {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, messageText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(
                Intent.createChooser(fallback, "Share Payment QR").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to share QR: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
