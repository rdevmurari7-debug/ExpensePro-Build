package com.rahuldevmurari.expensepro.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.rahuldevmurari.expensepro.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class GithubReleaseInfo(
    val tagName: String,
    val cleanVersion: String,
    val hasNumericVersion: Boolean,
    val releaseName: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val assetName: String,
    val htmlUrl: String,
    val isUpdateAvailable: Boolean
)

object ApkInstallerUtil {

    const val APP_WEB_URL = "https://ais-pre-etr7inhpa5l4wr57fopmg4-339396227161.asia-east1.run.app"
    const val GITHUB_LATEST_RELEASE_API = "https://api.github.com/repos/rdevmurari7-debug/ExpensePro/releases/latest"
    const val GITHUB_LATEST_RELEASE_PAGE = "https://github.com/rdevmurari7-debug/ExpensePro/releases/latest"
    const val DIRECT_LATEST_APK_URL = "https://github.com/rdevmurari7-debug/ExpensePro/releases/latest/download/ExpensePro_Latest.apk"
    const val FALLBACK_APK_URL = DIRECT_LATEST_APK_URL

    private const val PREFS_UPDATE = "expensepro_update_prefs"
    private const val KEY_LAST_INSTALLED_VERSION_NAME = "last_installed_version_name"
    private const val KEY_LAST_INSTALLED_VERSION_CODE = "last_installed_version_code"
    private const val KEY_LAST_CHECKED_RELEASE_TAG = "last_checked_release_tag"
    private const val KEY_DISMISSED_UPDATE_VERSION = "dismissed_update_version"
    private const val KEY_PROMPTED_UPDATE_VERSION = "prompted_update_version"

    private val STRICT_VERSION_REGEX = Regex("^[vV]?(\\d+(?:\\.\\d+)*)(?:[-+].*)?$")

    private val APK_FILE_NAME: String
        get() = "ExpensePro_v${BuildConfig.VERSION_NAME}.apk"

    fun currentVersionLabel(): String {
        return "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
    }

    fun getInstalledVersionName(context: Context?): String {
        if (context == null) return BuildConfig.VERSION_NAME
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
        } catch (_: Exception) {
            BuildConfig.VERSION_NAME
        }
    }

    fun getInstalledVersionCode(context: Context?): Long {
        if (context == null) return BuildConfig.VERSION_CODE.toLong()
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode.toLong()
            }
        } catch (_: Exception) {
            BuildConfig.VERSION_CODE.toLong()
        }
    }

    /**
     * Records the currently installed app version in SharedPreferences and clears any
     * active update notifications on launch or after updating.
     */
    fun recordInstalledVersionAndClearUpdateAlerts(context: Context) {
        try {
            val appCtx = context.applicationContext ?: context
            val installedName = getInstalledVersionName(appCtx)
            val installedCode = getInstalledVersionCode(appCtx)
            val prefs = appCtx.getSharedPreferences(PREFS_UPDATE, Context.MODE_PRIVATE)
            val editor = prefs.edit()
                .putString(KEY_LAST_INSTALLED_VERSION_NAME, installedName)
                .putLong(KEY_LAST_INSTALLED_VERSION_CODE, installedCode)

            val dismissed = prefs.getString(KEY_DISMISSED_UPDATE_VERSION, "").orEmpty()
            if (dismissed.isNotBlank() && !isRemoteVersionNewer(dismissed, installedName)) {
                editor.remove(KEY_DISMISSED_UPDATE_VERSION)
            }
            val prompted = prefs.getString(KEY_PROMPTED_UPDATE_VERSION, "").orEmpty()
            if (prompted.isNotBlank() && !isRemoteVersionNewer(prompted, installedName)) {
                editor.remove(KEY_PROMPTED_UPDATE_VERSION)
            }
            editor.apply()

            NotificationHelper.clearUpdateNotifications(appCtx)
        } catch (t: Throwable) {
            StartupSafety.recordException("ApkInstallerUtil", "Failed to record installed version on startup", t)
        }
    }

    fun recordCheckedRelease(context: Context, info: GithubReleaseInfo) {
        try {
            val appCtx = context.applicationContext ?: context
            appCtx.getSharedPreferences(PREFS_UPDATE, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_CHECKED_RELEASE_TAG, info.tagName)
                .apply()
            if (!info.isUpdateAvailable) {
                NotificationHelper.clearUpdateNotifications(appCtx)
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("ApkInstallerUtil", "Failed to record checked release", t)
        }
    }

    fun markUpdateDismissedOrHandled(context: Context, versionString: String) {
        try {
            val appCtx = context.applicationContext ?: context
            val normalized = normalizeVersion(versionString)
            if (normalized.isNotBlank()) {
                appCtx.getSharedPreferences(PREFS_UPDATE, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_DISMISSED_UPDATE_VERSION, normalized)
                    .putString(KEY_PROMPTED_UPDATE_VERSION, normalized)
                    .apply()
            }
            NotificationHelper.clearUpdateNotifications(appCtx)
        } catch (t: Throwable) {
            StartupSafety.recordException("ApkInstallerUtil", "Failed to mark update dismissed", t)
        }
    }

    /**
     * Returns true ONLY when the GitHub release is strictly newer than the installed app
     * AND has not already been prompted or dismissed for this specific version in SharedPreferences.
     */
    fun shouldShowStartupUpdatePopup(context: Context, info: GithubReleaseInfo): Boolean {
        return try {
            val appCtx = context.applicationContext ?: context
            val installedName = getInstalledVersionName(appCtx)
            if (!info.isUpdateAvailable || !info.hasNumericVersion) {
                NotificationHelper.clearUpdateNotifications(appCtx)
                return false
            }
            if (!isRemoteVersionNewer(info.cleanVersion, installedName)) {
                NotificationHelper.clearUpdateNotifications(appCtx)
                return false
            }
            val prefs = appCtx.getSharedPreferences(PREFS_UPDATE, Context.MODE_PRIVATE)
            val dismissed = prefs.getString(KEY_DISMISSED_UPDATE_VERSION, "").orEmpty()
            val prompted = prefs.getString(KEY_PROMPTED_UPDATE_VERSION, "").orEmpty()
            val targetVersion = normalizeVersion(info.cleanVersion)
            if (targetVersion.isBlank()) return false
            if (dismissed.equals(targetVersion, ignoreCase = true) ||
                prompted.equals(targetVersion, ignoreCase = true)
            ) {
                return false
            }
            // Persist immediately so this specific version won't re-popup on every app startup
            prefs.edit().putString(KEY_PROMPTED_UPDATE_VERSION, targetVersion).apply()
            true
        } catch (t: Throwable) {
            StartupSafety.recordException("ApkInstallerUtil", "Failed to evaluate startup update popup", t)
            false
        }
    }

    /**
     * Fetches the latest GitHub release metadata and compares tag_name safely against
     * installed BuildConfig.VERSION_NAME (ignoring leading v/V and handling non-numeric tags cleanly).
     */
    suspend fun checkLatestRelease(
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): Result<GithubReleaseInfo> = withContext(Dispatchers.IO) {
        try {
            val connection = (URL(GITHUB_LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 12_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ExpensePro-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                connection.disconnect()
                return@withContext Result.failure(IllegalStateException("GitHub API returned HTTP $code"))
            }

            val bodyText = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()

            val json = JSONObject(bodyText)
            val tagName = json.optString("tag_name", "").trim()
            val parsedRemoteSegments = parseNumericVersion(tagName)
            val hasNumericVersion = parsedRemoteSegments != null
            val cleanRemote = if (hasNumericVersion) {
                parsedRemoteSegments!!.joinToString(".")
            } else {
                normalizeVersion(tagName)
            }
            val releaseName = json.optString("name", "").trim().ifBlank {
                if (tagName.isNotBlank()) "ExpensePro $tagName" else "ExpensePro Latest Release"
            }
            val releaseNotes = json.optString("body", "").trim().ifBlank {
                "Performance improvements, bug fixes, and latest ExpensePro enhancements."
            }
            val htmlUrl = json.optString("html_url", "").trim().ifBlank {
                GITHUB_LATEST_RELEASE_PAGE
            }

            var apkDownloadUrl = ""
            var apkAssetName = "ExpensePro_Latest.apk"
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                var firstApkUrl = ""
                var firstApkName = ""
                for (i in 0 until assets.length()) {
                    val assetObj = assets.optJSONObject(i) ?: continue
                    val name = assetObj.optString("name", "").trim()
                    val url = assetObj.optString("browser_download_url", "").trim()
                    if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                        if (name.equals("ExpensePro_Latest.apk", ignoreCase = true)) {
                            apkDownloadUrl = url
                            apkAssetName = name
                            break
                        }
                        if (firstApkUrl.isBlank()) {
                            firstApkUrl = url
                            firstApkName = name
                        }
                    }
                }
                if (apkDownloadUrl.isBlank() && firstApkUrl.isNotBlank()) {
                    apkDownloadUrl = firstApkUrl
                    apkAssetName = firstApkName
                }
            }
            if (apkDownloadUrl.isBlank()) {
                apkDownloadUrl = DIRECT_LATEST_APK_URL
                apkAssetName = "ExpensePro_Latest.apk"
            }

            val isNewer = hasNumericVersion && isRemoteVersionNewer(tagName, currentVersionName)
            Result.success(
                GithubReleaseInfo(
                    tagName = tagName.ifBlank { "latest" },
                    cleanVersion = cleanRemote,
                    hasNumericVersion = hasNumericVersion,
                    releaseName = releaseName,
                    releaseNotes = releaseNotes,
                    downloadUrl = apkDownloadUrl,
                    assetName = apkAssetName,
                    htmlUrl = htmlUrl,
                    isUpdateAvailable = isNewer
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun normalizeVersion(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("v", ignoreCase = true) && trimmed.length > 1 && trimmed[1].isDigit()) {
            trimmed.substring(1).trim()
        } else {
            trimmed
        }
    }

    /**
     * Parses a strict numeric version tag like "v3.10", "V3.11.2", or "3.10-beta".
     * Returns null safely for non-version labels like "ExpensePro_Latest" or "Expansepro_Latest".
     */
    fun parseNumericVersion(raw: String): List<Int>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val match = STRICT_VERSION_REGEX.matchEntire(trimmed) ?: return null
        val numericCore = match.groupValues.getOrNull(1).orEmpty()
        val segments = numericCore.split(".").map { it.toIntOrNull() ?: return null }
        return segments.takeIf { it.isNotEmpty() }
    }

    /**
     * Numeric segment comparison: e.g. 3.10 > 3.9, 3.11 > 3.10, 4.0 > 3.10, 3.10.1 > 3.10.
     * Non-numeric tags (e.g. "ExpensePro_Latest") always return false safely.
     */
    fun isRemoteVersionNewer(remoteVersion: String, localVersion: String): Boolean {
        val remoteParts = parseNumericVersion(remoteVersion) ?: return false
        val localParts = parseNumericVersion(localVersion) ?: return false

        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    /**
     * Downloads an APK from GitHub Releases (handling cross-domain HTTP redirects cleanly)
     * into app cache/updates so FileProvider can launch the Android package installer.
     */
    suspend fun downloadApkForInstall(
        context: Context,
        downloadUrl: String,
        fileName: String,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
            val targetDir = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                File(context.externalCacheDir ?: context.cacheDir, "updates")
            } else {
                File(context.cacheDir, "updates")
            }
            if (!targetDir.exists()) targetDir.mkdirs()

            val targetFile = File(targetDir, safeName)
            if (targetFile.exists()) targetFile.delete()

            var currentUrl = downloadUrl
            var connection: HttpURLConnection? = null
            var redirects = 0
            while (redirects < 8) {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 20_000
                    readTimeout = 60_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "ExpensePro-Android/${BuildConfig.VERSION_NAME}")
                    setRequestProperty("Accept", "application/octet-stream, */*")
                }
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (loc.isNullOrBlank()) {
                        return@withContext Result.failure(IllegalStateException("Empty redirect location"))
                    }
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                } else {
                    connection = conn
                    break
                }
            }

            val finalConn = connection ?: return@withContext Result.failure(
                IllegalStateException("Too many redirects while downloading APK")
            )
            val status = finalConn.responseCode
            if (status !in 200..299) {
                finalConn.disconnect()
                return@withContext Result.failure(IllegalStateException("Download failed (HTTP $status)"))
            }

            val totalBytes = finalConn.contentLengthLong
            var downloadedBytes = 0L
            var lastReportedPct = -1

            BufferedInputStream(finalConn.inputStream).use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0L) {
                            val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                    output.flush()
                }
            }
            finalConn.disconnect()
            onProgress(100)

            if (!targetFile.exists() || targetFile.length() < 100_000L) {
                targetFile.delete()
                return@withContext Result.failure(IllegalStateException("Downloaded APK file appears incomplete"))
            }

            Result.success(targetFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Launches the Android system package installer for the downloaded APK file.
     * Compatible with Android 6.0 (API 23) through Android 15+ (API 35+).
     */
    fun installApkFile(context: Context, apkFile: File): Boolean {
        return try {
            if (!apkFile.exists()) {
                Toast.makeText(context, "Update APK file not found", Toast.LENGTH_SHORT).show()
                return false
            }

            // On Android 8.0+ (API 26+), request 'Install unknown apps' permission if not granted yet
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    Toast.makeText(
                        context,
                        "Allow 'Install unknown apps' for ExpensePro, then tap Update Now again",
                        Toast.LENGTH_LONG
                    ).show()
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(settingsIntent)
                    return false
                }
            }

            val apkUri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile
                )
            } else {
                apkFile.setReadable(true, false)
                Uri.fromFile(apkFile)
            }

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            context.startActivity(installIntent)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Could not launch installer: ${e.message}", Toast.LENGTH_LONG).show()
            false
        }
    }

    /**
     * Directly saves the running app's APK into the device's public "Downloads" folder
     * with 1 click so the user can open or share it anytime.
     */
    fun saveApkToDownloads(context: Context): Boolean {
        return try {
            val sourceApkPath = context.applicationInfo.sourceDir
            val sourceApk = File(sourceApkPath)
            if (!sourceApk.exists()) {
                Toast.makeText(context, "APK source not found on device", Toast.LENGTH_SHORT).show()
                return false
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val contentValues = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, APK_FILE_NAME)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/${ExportStorageHelper.DEDICATED_SUBFOLDER}")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }

                val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val itemUri = resolver.insert(collection, contentValues)
                    ?: throw IllegalStateException("Could not create file in Downloads")

                resolver.openOutputStream(itemUri)?.use { output ->
                    FileInputStream(sourceApk).use { input ->
                        input.copyTo(output)
                    }
                }

                contentValues.clear()
                contentValues.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, contentValues, null, null)

                Toast.makeText(
                    context,
                    "✅ Downloaded! Saved to Download/ExpensePro/$APK_FILE_NAME",
                    Toast.LENGTH_LONG
                ).show()
                true
            } else {
                val downloadsDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    ExportStorageHelper.DEDICATED_SUBFOLDER
                )
                if (!downloadsDir.exists()) downloadsDir.mkdirs()
                val destFile = File(downloadsDir, APK_FILE_NAME)
                FileInputStream(sourceApk).use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
                Toast.makeText(
                    context,
                    "✅ Downloaded! Saved to Download/ExpensePro/$APK_FILE_NAME",
                    Toast.LENGTH_LONG
                ).show()
                true
            }
        } catch (e: Exception) {
            e.printStackTrace()
            // Fallback to sharing if MediaStore fails on custom ROM
            shareAppApk(context)
        }
    }

    /**
     * Extracts the running app's APK and triggers the system share sheet
     * using universal stream + ClipData so WhatsApp, Telegram, Google Drive,
     * Files by Google, and Bluetooth all accept the APK file without blocking.
     */
    fun shareAppApk(context: Context): Boolean {
        return try {
            val sourceApkPath = context.applicationInfo.sourceDir
            val sourceApk = File(sourceApkPath)

            if (!sourceApk.exists()) {
                Toast.makeText(context, "APK file not found on device", Toast.LENGTH_SHORT).show()
                return false
            }

            // Copy to cache directory where FileProvider has access
            val cacheApk = File(context.cacheDir, APK_FILE_NAME)
            FileInputStream(sourceApk).use { input ->
                FileOutputStream(cacheApk).use { output ->
                    input.copyTo(output)
                }
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                cacheApk
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_STREAM, apkUri)
                putExtra(Intent.EXTRA_SUBJECT, "ExpensePro App ($APK_FILE_NAME)")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Install ExpensePro Android App ($APK_FILE_NAME)! Web link: $APP_WEB_URL"
                )
                clipData = ClipData.newRawUri(APK_FILE_NAME, apkUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(shareIntent, "Download / Share $APK_FILE_NAME")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Could not share APK: ${e.message}", Toast.LENGTH_LONG).show()
            false
        }
    }

    /**
     * Copies the app's web/shared link to clipboard
     */
    fun copyAppLink(context: Context) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("ExpensePro App Link", APP_WEB_URL)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, "App link copied to clipboard!", Toast.LENGTH_SHORT).show()
    }

    /**
     * Opens any URL (GitHub release page or direct APK download link) in the device browser.
     */
    fun openUrlInBrowser(context: Context, url: String) {
        try {
            val safeUrl = url.trim().ifBlank { GITHUB_LATEST_RELEASE_PAGE }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Cannot open link: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Opens the app link in mobile browser
     */
    fun openWebVersion(context: Context) {
        openUrlInBrowser(context, APP_WEB_URL)
    }
}
