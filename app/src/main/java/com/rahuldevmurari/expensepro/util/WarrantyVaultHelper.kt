package com.rahuldevmurari.expensepro.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.WarrantyItem
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

enum class WarrantyStatus {
    ACTIVE,
    EXPIRING_SOON,
    EXPIRED
}

object WarrantyVaultHelper {
    private const val BILLS_DIR_NAME = "warranty_bills"
    private const val CAMERA_CACHE_DIR_NAME = "warranty_camera"
    private const val MAX_SAVED_EDGE_PX = 1600
    private const val JPEG_QUALITY = 82

    const val CATEGORY_ELECTRONICS = "Electronics"
    const val CATEGORY_APPLIANCE = "Appliance"
    const val CATEGORY_VEHICLE_PART = "Vehicle Part"
    const val CATEGORY_FURNITURE = "Furniture"
    const val CATEGORY_OTHER = "Other"

    val allCategories = listOf(
        CATEGORY_ELECTRONICS,
        CATEGORY_APPLIANCE,
        CATEGORY_VEHICLE_PART,
        CATEGORY_FURNITURE,
        CATEGORY_OTHER
    )

    const val DURATION_6M = "6M"
    const val DURATION_1Y = "1Y"
    const val DURATION_2Y = "2Y"
    const val DURATION_3Y = "3Y"
    const val DURATION_5Y = "5Y"
    const val DURATION_CUSTOM = "CUSTOM"

    val allDurations = listOf(
        DURATION_6M,
        DURATION_1Y,
        DURATION_2Y,
        DURATION_3Y,
        DURATION_5Y,
        DURATION_CUSTOM
    )

    private fun isoFormat(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        isLenient = false
    }

    fun todayIsoDate(): String = isoFormat().format(Date())

    fun parseIsoToCalendar(isoDate: String): Calendar? {
        if (isoDate.isBlank()) return null
        return try {
            val parsed = isoFormat().parse(isoDate.trim()) ?: return null
            Calendar.getInstance().apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun calculateExpiryDate(purchaseDateIso: String, durationKey: String, existingCustomExpiry: String = ""): String {
        if (durationKey == DURATION_CUSTOM) {
            return existingCustomExpiry.ifBlank { calculateExpiryDate(purchaseDateIso, DURATION_1Y) }
        }
        val cal = parseIsoToCalendar(purchaseDateIso) ?: Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        when (durationKey) {
            DURATION_6M -> cal.add(Calendar.MONTH, 6)
            DURATION_1Y -> cal.add(Calendar.YEAR, 1)
            DURATION_2Y -> cal.add(Calendar.YEAR, 2)
            DURATION_3Y -> cal.add(Calendar.YEAR, 3)
            DURATION_5Y -> cal.add(Calendar.YEAR, 5)
            else -> cal.add(Calendar.YEAR, 1)
        }
        return isoFormat().format(cal.time)
    }

    fun extendExpiryDate(currentExpiryIso: String, addMonths: Int): String {
        val todayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val currentCal = parseIsoToCalendar(currentExpiryIso)
        val baseCal = if (currentCal != null && currentCal.timeInMillis > todayCal.timeInMillis) {
            currentCal
        } else {
            todayCal
        }
        baseCal.add(Calendar.MONTH, addMonths.coerceAtLeast(1))
        return isoFormat().format(baseCal.time)
    }

    /**
     * Exact local-calendar day difference:
     * 0 = expires today, >0 = days remaining, <0 = days since expired.
     */
    fun daysUntilExpiry(expiryDateIso: String): Long {
        val expiryCal = parseIsoToCalendar(expiryDateIso) ?: return 0L
        val todayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMs = expiryCal.timeInMillis - todayCal.timeInMillis
        return TimeUnit.MILLISECONDS.toDays(diffMs)
    }

    fun getStatus(expiryDateIso: String): WarrantyStatus {
        val days = daysUntilExpiry(expiryDateIso)
        return when {
            days < 0L -> WarrantyStatus.EXPIRED
            days <= 30L -> WarrantyStatus.EXPIRING_SOON
            else -> WarrantyStatus.ACTIVE
        }
    }

    fun formatDisplayDate(isoDate: String): String {
        val cal = parseIsoToCalendar(isoDate) ?: return isoDate
        return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)
    }

    // --- Local App-Internal Bill Photo Storage (Never uploads images to Firestore) ---

    fun getBillsDir(context: Context): File {
        val appCtx = context.applicationContext ?: context
        return File(appCtx.filesDir, BILLS_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
    }

    fun getBillImageFile(context: Context, fileName: String): File? {
        if (fileName.isBlank()) return null
        val safeName = File(fileName).name
        val file = File(getBillsDir(context), safeName)
        return if (file.exists() && file.length() > 0L) file else null
    }

    fun createTempCameraCaptureFile(context: Context): File {
        val appCtx = context.applicationContext ?: context
        val dir = File(appCtx.cacheDir, CAMERA_CACHE_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
        return File(dir, "bill_cap_${System.currentTimeMillis()}.jpg")
    }

    fun getFileProviderUri(context: Context, file: File): Uri {
        val appCtx = context.applicationContext ?: context
        return FileProvider.getUriForFile(appCtx, "${appCtx.packageName}.fileprovider", file)
    }

    fun deleteBillImage(context: Context, fileName: String) {
        if (fileName.isBlank()) return
        try {
            val safeName = File(fileName).name
            val file = File(getBillsDir(context), safeName)
            if (file.exists()) {
                file.delete()
            }
        } catch (_: Exception) {
        }
    }

    fun saveCompressedBillFromUri(context: Context, sourceUri: Uri, targetFileName: String): String? {
        val appCtx = context.applicationContext ?: context
        return try {
            val cr = appCtx.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_SAVED_EDGE_PX)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val rawBitmap = cr.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: return null

            val rotation = readExifRotationFromUri(appCtx, sourceUri)
            val finalBitmap = transformAndScaleBitmap(rawBitmap, rotation, MAX_SAVED_EDGE_PX)

            val safeName = File(targetFileName).name
            val outFile = File(getBillsDir(appCtx), safeName)
            FileOutputStream(outFile).use { fos ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
                fos.flush()
            }
            if (finalBitmap !== rawBitmap) {
                rawBitmap.recycle()
            }
            finalBitmap.recycle()
            if (outFile.exists() && outFile.length() > 0L) safeName else null
        } catch (t: Throwable) {
            StartupSafety.recordException("WarrantyVaultHelper", "Failed to save compressed bill from gallery URI", t)
            null
        }
    }

    fun saveCompressedBillFromFile(context: Context, sourceFile: File, targetFileName: String): String? {
        val appCtx = context.applicationContext ?: context
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return null
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_SAVED_EDGE_PX)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val rawBitmap = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts) ?: return null
            val rotation = readExifRotationFromFile(sourceFile)
            val finalBitmap = transformAndScaleBitmap(rawBitmap, rotation, MAX_SAVED_EDGE_PX)

            val safeName = File(targetFileName).name
            val outFile = File(getBillsDir(appCtx), safeName)
            FileOutputStream(outFile).use { fos ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
                fos.flush()
            }
            if (finalBitmap !== rawBitmap) {
                rawBitmap.recycle()
            }
            finalBitmap.recycle()
            try {
                sourceFile.delete()
            } catch (_: Exception) {
            }
            if (outFile.exists() && outFile.length() > 0L) safeName else null
        } catch (t: Throwable) {
            StartupSafety.recordException("WarrantyVaultHelper", "Failed to save compressed bill from camera file", t)
            null
        }
    }

    fun decodeScaledBitmap(file: File, maxDimensionPx: Int): Bitmap? {
        if (!file.exists() || file.length() <= 0L) return null
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimensionPx)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }
            BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        } catch (_: Throwable) {
            null
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var inSampleSize = 1
        val longest = max(width, height)
        while ((longest / inSampleSize) > maxEdge * 2) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun readExifRotationFromUri(context: Context, uri: Uri): Float {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return 0f
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                exifOrientationToDegrees(
                    exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                )
            } ?: 0f
        } catch (_: Exception) {
            0f
        }
    }

    private fun readExifRotationFromFile(file: File): Float {
        return try {
            val exif = ExifInterface(file.absolutePath)
            exifOrientationToDegrees(
                exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            )
        } catch (_: Exception) {
            0f
        }
    }

    private fun exifOrientationToDegrees(orientation: Int): Float = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }

    private fun transformAndScaleBitmap(source: Bitmap, rotationDegrees: Float, maxEdge: Int): Bitmap {
        val longest = max(source.width, source.height)
        val scale = if (longest > maxEdge) maxEdge.toFloat() / longest.toFloat() else 1f
        if (rotationDegrees == 0f && scale >= 0.99f) return source

        val matrix = Matrix().apply {
            if (scale < 0.99f) postScale(scale, scale)
            if (rotationDegrees != 0f) postRotate(rotationDegrees)
        }
        return try {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } catch (_: Throwable) {
            val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }
    }

    // --- 1-Tap Share Bill (Image + Summary Caption via FileProvider) ---

    fun shareBill(context: Context, item: WarrantyItem, billFile: File?) {
        val nf = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
            maximumFractionDigits = if (item.purchasePrice % 1.0 == 0.0) 0 else 2
        }
        val priceFormatted = "₹${nf.format(item.purchasePrice)}"
        val caption = buildString {
            append(context.getString(R.string.warranty_share_header, item.productName))
            if (item.brandOrStore.isNotBlank()) {
                append("\n")
                append(context.getString(R.string.warranty_share_brand, item.brandOrStore))
            }
            append("\n")
            append(context.getString(R.string.warranty_share_purchase, formatDisplayDate(item.purchaseDate), priceFormatted))
            append("\n")
            append(context.getString(R.string.warranty_share_expiry, formatDisplayDate(item.expiryDate)))
            if (item.serialNumber.isNotBlank()) {
                append("\n")
                append(context.getString(R.string.warranty_share_serial, item.serialNumber))
            }
        }

        val shareIntent = if (billFile != null && billFile.exists() && billFile.length() > 0L) {
            val contentUri = getFileProviderUri(context, billFile)
            Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_TEXT, caption)
                putExtra(Intent.EXTRA_SUBJECT, item.productName)
                clipData = ClipData.newRawUri("warranty_bill", contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, caption)
                putExtra(Intent.EXTRA_SUBJECT, item.productName)
            }
        }

        val chooser = Intent.createChooser(
            shareIntent,
            context.getString(R.string.warranty_share_chooser_title)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(chooser)
        } catch (t: Throwable) {
            StartupSafety.recordException("WarrantyVaultHelper", "Failed to share warranty bill", t)
        }
    }
}
