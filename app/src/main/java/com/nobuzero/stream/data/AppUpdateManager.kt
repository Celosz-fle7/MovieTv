package com.nobuzero.stream.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.nobuzero.stream.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class AppReleaseInfo(
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String = ""
)

sealed class AppUpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : AppUpdateCheckResult()
    data class UpToDate(val currentVersion: String) : AppUpdateCheckResult()
    data class Error(val message: String) : AppUpdateCheckResult()
}

/**
 * Checks GitHub Releases (`Celosz-fle7/MovieTv`) for newer APK builds and triggers Android package installation.
 */
object AppUpdateManager {
    private const val RELEASES_API = "https://api.github.com/repos/Celosz-fle7/MovieTv/releases/latest"

    suspend fun checkLatestRelease(): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", BuildConfig.APP_USER_AGENT)
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext AppUpdateCheckResult.Error("GitHub API HTTP $code")
                }
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(raw)
                val tag = json.optString("tag_name", "").trim().removePrefix("v").removePrefix("V")
                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "")
                            break
                        }
                    }
                }
                if (tag.isBlank() || apkUrl.isBlank()) {
                    return@withContext AppUpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }
                if (compareSemver(tag, BuildConfig.VERSION_NAME) > 0) {
                    AppUpdateCheckResult.UpdateAvailable(
                        AppReleaseInfo(
                            versionName = tag,
                            apkUrl = apkUrl,
                            releaseNotes = json.optString("body", "")
                        )
                    )
                } else {
                    AppUpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrElse {
            AppUpdateCheckResult.Error(it.message ?: "Update check failed")
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val tempFile = File(updatesDir, "movietv-update.apk.tmp")
            val apkFile = File(updatesDir, "movietv-update.apk")

            val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", BuildConfig.APP_USER_AGENT)
            }
            try {
                if (conn.responseCode !in 200..299) {
                    error("Download HTTP ${conn.responseCode}")
                }
                val totalBytes = conn.getHeaderField("Content-Length")?.toLongOrNull()
                    ?: conn.contentLength.toLong()
                var downloaded = 0L
                var lastPct = -1
                val buffer = ByteArray(16 * 1024)
                conn.inputStream.use { input ->
                    tempFile.outputStream().use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                    }
                }
                onProgress(100)
                if (apkFile.exists()) apkFile.delete()
                if (!tempFile.renameTo(apkFile)) {
                    tempFile.copyTo(apkFile, overwrite = true)
                    tempFile.delete()
                }
            } finally {
                conn.disconnect()
            }

            withContext(Dispatchers.Main) {
                launchInstaller(context, apkFile)
            }
        }
    }

    private fun launchInstaller(context: Context, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
            return
        }
        val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }

    private fun compareSemver(remote: String, current: String): Int {
        val rParts = remote.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val cParts = current.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }
}
