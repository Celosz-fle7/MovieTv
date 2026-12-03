package com.nobuzero.stream.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class OtaManifest(
    val versionCode: Int,
    val versionName: String,
    val soUrl: String,
    val sha256: String,
    val libName: String = "nobuzero_engine"
)

sealed class OtaUpdateResult {
    data class UpToDate(val versionCode: Int) : OtaUpdateResult()
    data class Updated(val versionCode: Int, val soFile: File) : OtaUpdateResult()
    data class Failed(val reason: String) : OtaUpdateResult()
}

/**
 * OTA updater for native `.so` engine libraries (e.g. compiled from `native/rust-engine`).
 * Downloads the `.so` to internal `filesDir/ota/` (safe for dynamic `System.load`),
 * verifies SHA-256, and falls back to bundled `System.loadLibrary` if no OTA binary exists.
 */
class OtaEngineUpdater(
    private val context: Context,
    private val defaultLibName: String = "nobuzero_engine"
) {
    private val prefs = context.getSharedPreferences("nobuzero_ota", Context.MODE_PRIVATE)
    private val otaDir: File
        get() = File(context.filesDir, "ota").apply { mkdirs() }

    fun currentVersionCode(): Int = prefs.getInt("ota_version_code", 0)

    fun activeSoFile(libName: String = defaultLibName): File? {
        val file = File(otaDir, "lib${libName}.so")
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    /**
     * Loads the OTA `.so` if present and valid, otherwise falls back to the APK-bundled library.
     */
    fun loadEngineLibrary(libName: String = defaultLibName): Boolean {
        val otaFile = activeSoFile(libName)
        if (otaFile != null) {
            val loaded = runCatching { System.load(otaFile.absolutePath) }.isSuccess
            if (loaded) return true
        }
        return runCatching { System.loadLibrary(libName) }.isSuccess
    }

    suspend fun checkAndUpdate(manifestUrl: String): OtaUpdateResult = withContext(Dispatchers.IO) {
        if (manifestUrl.isBlank()) {
            return@withContext OtaUpdateResult.Failed("OTA manifest URL is empty")
        }
        val manifest = runCatching { fetchManifest(manifestUrl) }.getOrElse {
            return@withContext OtaUpdateResult.Failed("Manifest fetch failed: ${it.message}")
        }
        if (manifest.versionCode <= currentVersionCode() && activeSoFile(manifest.libName) != null) {
            return@withContext OtaUpdateResult.UpToDate(manifest.versionCode)
        }

        val tempFile = File(otaDir, "lib${manifest.libName}.so.tmp")
        val targetFile = File(otaDir, "lib${manifest.libName}.so")
        runCatching {
            downloadFile(manifest.soUrl, tempFile)
            val actualHash = sha256Hex(tempFile)
            if (!actualHash.equals(manifest.sha256, ignoreCase = true)) {
                tempFile.delete()
                return@withContext OtaUpdateResult.Failed("SHA-256 mismatch")
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            prefs.edit()
                .putInt("ota_version_code", manifest.versionCode)
                .putString("ota_version_name", manifest.versionName)
                .apply()
            OtaUpdateResult.Updated(manifest.versionCode, targetFile)
        }.getOrElse {
            tempFile.delete()
            OtaUpdateResult.Failed("Download failed: ${it.message}")
        }
    }

    private fun fetchManifest(url: String): OtaManifest {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            requestMethod = "GET"
        }
        return conn.useInput { body ->
            val json = JSONObject(body)
            OtaManifest(
                versionCode = json.getInt("versionCode"),
                versionName = json.optString("versionName", "1.0.0"),
                soUrl = json.getString("soUrl"),
                sha256 = json.getString("sha256"),
                libName = json.optString("libName", defaultLibName)
            )
        }
    }

    private fun downloadFile(url: String, dest: File) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            requestMethod = "GET"
        }
        try {
            if (conn.responseCode !in 200..299) {
                error("HTTP ${conn.responseCode}")
            }
            conn.inputStream.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private inline fun <T> HttpURLConnection.useInput(block: (String) -> T): T {
        try {
            if (responseCode !in 200..299) error("HTTP $responseCode")
            val text = inputStream.bufferedReader().use { it.readText() }
            return block(text)
        } finally {
            disconnect()
        }
    }
}
