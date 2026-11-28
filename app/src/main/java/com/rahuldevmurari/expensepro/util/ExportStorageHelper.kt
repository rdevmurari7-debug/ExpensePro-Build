package com.rahuldevmurari.expensepro.util

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class SavedExportResult(
    val shareableFile: File,
    val fileName: String,
    val folderPath: String,
    val fullDisplayPath: String,
    val savedToPublicDownloads: Boolean
)

/**
 * Saves exported PDF and Excel/CSV files into a dedicated "Download/ExpensePro" folder
 * safely on Android 10+ (Scoped Storage / MediaStore.Downloads) and Android 6.0-9.
 */
object ExportStorageHelper {

    const val DEDICATED_SUBFOLDER = "ExpensePro"
    const val PUBLIC_FOLDER_DISPLAY = "Download/ExpensePro"

    fun saveToDedicatedFolder(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String
    ): SavedExportResult {
        val safeFileName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")

        // Android 10+ (API 29+): Use MediaStore.Downloads with RELATIVE_PATH = Download/ExpensePro (zero permissions required)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val resolver = context.contentResolver
                val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$DEDICATED_SUBFOLDER"
                val contentValues = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeFileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }

                val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val itemUri = resolver.insert(collection, contentValues)
                if (itemUri != null) {
                    resolver.openOutputStream(itemUri)?.use { output ->
                        FileInputStream(sourceFile).use { input ->
                            input.copyTo(output)
                        }
                    }
                    contentValues.clear()
                    contentValues.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(itemUri, contentValues, null, null)

                    return SavedExportResult(
                        shareableFile = sourceFile,
                        fileName = safeFileName,
                        folderPath = PUBLIC_FOLDER_DISPLAY,
                        fullDisplayPath = "$PUBLIC_FOLDER_DISPLAY/$safeFileName",
                        savedToPublicDownloads = true
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        } else {
            // Android 6.0 - 9 (API 23-28): Try public Download/ExpensePro directly if writable
            try {
                val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val expenseProDir = File(publicDownloads, DEDICATED_SUBFOLDER)
                if (expenseProDir.exists() || expenseProDir.mkdirs()) {
                    val destFile = File(expenseProDir, safeFileName)
                    FileInputStream(sourceFile).use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    MediaScannerConnection.scanFile(
                        context.applicationContext,
                        arrayOf(destFile.absolutePath),
                        arrayOf(mimeType),
                        null
                    )
                    return SavedExportResult(
                        shareableFile = sourceFile,
                        fileName = safeFileName,
                        folderPath = PUBLIC_FOLDER_DISPLAY,
                        fullDisplayPath = "$PUBLIC_FOLDER_DISPLAY/$safeFileName",
                        savedToPublicDownloads = true
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // Safe zero-permission fallback: App-specific Documents/ExpensePro folder
        return try {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
                ?: context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: context.filesDir
            val fallbackDir = File(baseDir, DEDICATED_SUBFOLDER).apply { mkdirs() }
            val destFile = File(fallbackDir, safeFileName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            val displayFolder = "Documents/$DEDICATED_SUBFOLDER"
            SavedExportResult(
                shareableFile = sourceFile,
                fileName = safeFileName,
                folderPath = displayFolder,
                fullDisplayPath = "$displayFolder/$safeFileName",
                savedToPublicDownloads = false
            )
        } catch (e: Exception) {
            e.printStackTrace()
            SavedExportResult(
                shareableFile = sourceFile,
                fileName = safeFileName,
                folderPath = "App Storage/$DEDICATED_SUBFOLDER",
                fullDisplayPath = "App Storage/$DEDICATED_SUBFOLDER/$safeFileName",
                savedToPublicDownloads = false
            )
        }
    }
}
