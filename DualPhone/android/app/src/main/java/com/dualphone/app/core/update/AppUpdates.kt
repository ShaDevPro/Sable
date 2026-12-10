package com.dualphone.app.core.update

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import com.dualphone.app.BuildConfig
import com.dualphone.app.R
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class AppReleaseInfo(
    val versionName: String,
    val downloadUrl: String,
    val sha256: String,
    val updateAvailable: Boolean,
)

class UpdateChecksumException : IOException("Downloaded APK checksum does not match")

private const val CHECK_INTERVAL_MS = 60_000L
private const val SNOOZE_INTERVAL_MS = 24 * 60 * 60 * 1_000L
private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
private const val UPDATE_PREFS = "app_update"

suspend fun fetchLatestAppRelease(appId: String, currentVersion: String): AppReleaseInfo =
    withContext(Dispatchers.IO) {
        val endpoint = Uri.parse(BuildConfig.CALLER_ID_API_BASE_URL.trimEnd('/') + "/api/app-update")
            .buildUpon()
            .appendQueryParameter("app", appId)
            .build()
        val connection = URL(endpoint.toString()).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.requestMethod = "GET"
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                throw IOException("Update service returned HTTP $status")
            }
            val json = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            if (json.getString("app") != appId) throw IOException("Update service returned a different app")
            val version = json.getString("latestVersion")
            val assetName = json.getString("assetName")
            val downloadUrl = json.getString("downloadUrl")
            val digest = json.getString("sha256")
            val expectedAssetName = when (appId) {
                "sable" -> "Sable.apk"
                "dualphone" -> "DualPhone.apk"
                else -> throw IOException("Unknown app update identifier")
            }
            val apiBaseUri = Uri.parse(BuildConfig.CALLER_ID_API_BASE_URL)
            val expectedUrl = "${BuildConfig.CALLER_ID_API_BASE_URL.trimEnd('/')}/apk/$expectedAssetName"
            if (
                !version.matches(Regex("""\d+\.\d+\.\d+""")) ||
                assetName != expectedAssetName ||
                downloadUrl != expectedUrl ||
                apiBaseUri.scheme != "https" ||
                Uri.parse(downloadUrl).let { it.scheme != "https" || it.host != apiBaseUri.host } ||
                !digest.matches(Regex("""[a-fA-F0-9]{64}"""))
            ) {
                throw IOException("Update service returned invalid release metadata")
            }
            AppReleaseInfo(
                versionName = version,
                downloadUrl = downloadUrl,
                sha256 = digest.lowercase(Locale.ROOT),
                updateAvailable = compareVersionNames(version, currentVersion) > 0,
            )
        } finally {
            connection.disconnect()
        }
    }

private fun compareVersionNames(left: String, right: String): Int {
    val pattern = Regex("""^(\d+)\.(\d+)\.(\d+)(?:[-+][0-9A-Za-z.-]+)?$""")
    fun parts(value: String): List<Long> {
        val match = pattern.matchEntire(value) ?: throw IOException("Invalid app version")
        return match.groupValues.drop(1).map { it.toLongOrNull() ?: throw IOException("Invalid app version") }
    }

    val leftParts = parts(left)
    val rightParts = parts(right)
    for (index in leftParts.indices) {
        if (leftParts[index] != rightParts[index]) return leftParts[index].compareTo(rightParts[index])
    }
    return 0
}

fun shouldCheckForUpdate(context: Context): Boolean {
    val preferences = context.getSharedPreferences(UPDATE_PREFS, Context.MODE_PRIVATE)
    val now = System.currentTimeMillis()
    val lastCheck = preferences.getLong("last_check", 0L)
    if (now >= lastCheck && now - lastCheck < CHECK_INTERVAL_MS) return false
    preferences.edit().putLong("last_check", now).apply()
    return true
}

fun isUpdateSnoozed(context: Context, versionName: String): Boolean {
    val preferences = context.getSharedPreferences(UPDATE_PREFS, Context.MODE_PRIVATE)
    return preferences.getString("snoozed_version", null) == versionName &&
        System.currentTimeMillis() < preferences.getLong("snoozed_until", 0L)
}

fun snoozeUpdate(context: Context, versionName: String) {
    context.getSharedPreferences(UPDATE_PREFS, Context.MODE_PRIVATE).edit()
        .putString("snoozed_version", versionName)
        .putLong("snoozed_until", System.currentTimeMillis() + SNOOZE_INTERVAL_MS)
        .apply()
}

suspend fun downloadAndVerifyUpdate(context: Context, release: AppReleaseInfo): Uri =
    withContext(Dispatchers.IO) {
        val downloadManager = context.getSystemService(DownloadManager::class.java)
            ?: throw IOException("Download service is unavailable")
        val request = DownloadManager.Request(Uri.parse(release.downloadUrl))
            .setTitle(context.getString(R.string.update_download_title))
            .setDescription(context.getString(R.string.update_download_description))
            .setMimeType(APK_MIME_TYPE)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(
                context,
                Environment.DIRECTORY_DOWNLOADS,
                "dualphone-${release.versionName}-${System.currentTimeMillis()}.apk",
            )
        val downloadId = downloadManager.enqueue(request)
        val deadline = SystemClock.elapsedRealtime() + 15 * 60_000L
        try {
            while (SystemClock.elapsedRealtime() < deadline) {
                val query = DownloadManager.Query().setFilterById(downloadId)
                val cursor = downloadManager.query(query) ?: throw IOException("Download status is unavailable")
                val result = cursor.use {
                    if (!it.moveToFirst()) throw IOException("Download record disappeared")
                    val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    status to reason
                }
                when (result.first) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val uri = downloadManager.getUriForDownloadedFile(downloadId)
                            ?: throw IOException("Downloaded APK is unavailable")
                        verifySha256(context, uri, release.sha256)
                        return@withContext uri
                    }
                    DownloadManager.STATUS_FAILED -> throw IOException("APK download failed (${result.second})")
                }
                delay(750)
            }
            throw IOException("APK download timed out")
        } catch (error: Exception) {
            downloadManager.remove(downloadId)
            throw error
        }
    }

private fun verifySha256(context: Context, uri: Uri, expectedHex: String) {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IOException("Downloaded APK cannot be read")
    val digest = MessageDigest.getInstance("SHA-256")
    input.use { stream ->
        val buffer = ByteArray(32 * 1024)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    val expected = expectedHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    if (!MessageDigest.isEqual(digest.digest(), expected)) {
        throw UpdateChecksumException()
    }
}
