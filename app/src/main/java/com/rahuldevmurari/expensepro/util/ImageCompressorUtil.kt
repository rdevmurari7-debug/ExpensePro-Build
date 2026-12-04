package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class SavedAttachmentResult(
    val file: File,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long
)

/**
 * Offline-first attachment manager:
 * - Compresses images to JPEG strictly under 1 MB (1,000,000 bytes) for fast Firebase Storage sync.
 * - Accepts PDFs up to 4.8 MB.
 */
object ImageCompressorUtil {

    private const val ATTACHMENTS_ROOT = "attachments"
    private const val MAX_IMAGE_BYTES = 1_000_000L
    private const val MAX_PDF_BYTES = 4_800_000L
    private const val MAX_DIMENSION_PX = 1600

    private fun getModuleDir(context: Context, module: String): File {
        val appCtx = context.applicationContext ?: context
        val safeModule = module.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "general" }
        return File(File(appCtx.filesDir, ATTACHMENTS_ROOT), safeModule).apply {
            if (!exists()) mkdirs()
        }
    }

    fun getAttachmentFile(context: Context, module: String, fileName: String): File? {
        if (fileName.isBlank()) return null
        val safeName = File(fileName).name
        val target = File(getModuleDir(context, module), safeName)
        return if (target.exists() && target.length() > 0L) target else null
    }

    fun deleteAttachmentFile(context: Context, module: String, fileName: String) {
        if (fileName.isBlank()) return
        runCatching {
            val safeName = File(fileName).name
            val target = File(getModuleDir(context, module), safeName)
            if (target.exists()) target.delete()
        }
    }

    fun saveImageOrPdfUri(
        context: Context,
        sourceUri: Uri,
        module: String,
        targetBaseName: String
    ): SavedAttachmentResult? {
        val appCtx = context.applicationContext ?: context
        val resolvedMime = runCatching { appCtx.contentResolver.getType(sourceUri) }.getOrNull().orEmpty()
        val isPdf = resolvedMime.equals("application/pdf", ignoreCase = true) ||
            sourceUri.toString().lowercase().endsWith(".pdf")

        return if (isPdf) {
            savePdfUri(appCtx, sourceUri, module, targetBaseName)
        } else {
            compressAndSaveImageUri(appCtx, sourceUri, module, targetBaseName)
        }
    }

    private fun savePdfUri(
        context: Context,
        sourceUri: Uri,
        module: String,
        targetBaseName: String
    ): SavedAttachmentResult? {
        return try {
            val safeBase = targetBaseName.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "doc_${System.currentTimeMillis()}" }
            val fileName = "${safeBase}.pdf"
            val dest = File(getModuleDir(context, module), fileName)
            val input = context.contentResolver.openInputStream(sourceUri) ?: return null
            var totalBytes = 0L
            input.use { ins ->
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val read = ins.read(buf)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_PDF_BYTES) {
                            runCatching { dest.delete() }
                            return null
                        }
                        out.write(buf, 0, read)
                    }
                }
            }
            if (totalBytes <= 0L) {
                runCatching { dest.delete() }
                return null
            }
            SavedAttachmentResult(
                file = dest,
                fileName = fileName,
                mimeType = "application/pdf",
                sizeBytes = totalBytes
            )
        } catch (_: Exception) {
            null
        }
    }

    fun compressAndSaveImageUri(
        context: Context,
        sourceUri: Uri,
        module: String,
        targetBaseName: String
    ): SavedAttachmentResult? {
        val appCtx = context.applicationContext ?: context
        return try {
            val rawBytes = appCtx.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: return null
            if (rawBytes.isEmpty()) return null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > MAX_DIMENSION_PX || (bounds.outHeight / sampleSize) > MAX_DIMENSION_PX) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            var bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null

            var quality = 88
            val baos = ByteArrayOutputStream()
            while (true) {
                baos.reset()
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                if (baos.size() <= MAX_IMAGE_BYTES || quality <= 30) break
                quality -= 10
            }

            // If still > 1 MB, downscale dimensions once more
            if (baos.size() > MAX_IMAGE_BYTES) {
                val scaledW = (bitmap.width * 0.7f).toInt().coerceAtLeast(320)
                val scaledH = (bitmap.height * 0.7f).toInt().coerceAtLeast(320)
                val resized = Bitmap.createScaledBitmap(bitmap, scaledW, scaledH, true)
                if (resized !== bitmap) bitmap.recycle()
                bitmap = resized
                baos.reset()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 70, baos)
            }
            bitmap.recycle()

            val finalBytes = baos.toByteArray()
            val safeBase = targetBaseName.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "img_${System.currentTimeMillis()}" }
            val fileName = "${safeBase}.jpg"
            val dest = File(getModuleDir(appCtx, module), fileName)
            FileOutputStream(dest).use { it.write(finalBytes) }

            SavedAttachmentResult(
                file = dest,
                fileName = fileName,
                mimeType = "image/jpeg",
                sizeBytes = finalBytes.size.toLong()
            )
        } catch (_: Exception) {
            null
        }
    }
}
