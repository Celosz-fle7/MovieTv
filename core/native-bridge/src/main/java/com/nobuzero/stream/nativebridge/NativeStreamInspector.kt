package com.nobuzero.stream.nativebridge

import org.json.JSONArray
import org.json.JSONObject

data class StreamInspectionResult(
    val streamFormat: String,
    val videoCodecs: List<String>,
    val audioCodecs: List<String>,
    val rawCodecs: List<String>,
    val hasResolutionMetadata: Boolean,
    val supportsAdaptive: Boolean
)

/**
 * Multi-format & multi-codec stream inspector backed by Rust JNI with Kotlin fallback.
 * Recognizes HLS, DASH, MP4, WebM, MKV, and ANY progressive stream plus
 * avc1 (H.264), vp9 (VP9/vp09), av01 (AV1), hevc (hvc1/hev1), and any fallback.
 */
class NativeStreamInspector {
    private val nativeAvailable = runCatching { System.loadLibrary("nobuzero_engine") }.isSuccess

    private external fun nativeInspectStream(url: String, contentType: String, content: String): String
    private external fun nativeInspectManifest(content: String): String

    fun inspectStream(
        url: String,
        contentType: String = "",
        manifestOrHeader: String = ""
    ): StreamInspectionResult {
        val json = if (nativeAvailable) {
            runCatching { JSONObject(nativeInspectStream(url, contentType, manifestOrHeader)) }
                .getOrElse { fallbackInspect(url, contentType, manifestOrHeader) }
        } else {
            fallbackInspect(url, contentType, manifestOrHeader)
        }
        return StreamInspectionResult(
            streamFormat = json.optString("streamFormat", "ANY"),
            videoCodecs = json.optJSONArray("videoCodecs").toList(),
            audioCodecs = json.optJSONArray("audioCodecs").toList(),
            rawCodecs = json.optJSONArray("codecs").toList(),
            hasResolutionMetadata = json.optBoolean("hasResolutionMetadata", false),
            supportsAdaptive = json.optBoolean("supportsAdaptive", false)
        )
    }

    fun inspect(manifest: String): JSONObject = fallbackInspect("", "", manifest)

    private fun fallbackInspect(url: String, contentType: String, content: String): JSONObject {
        val u = url.lowercase()
        val ct = contentType.lowercase()
        val trimmed = content.trimStart()
        val format = when {
            trimmed.startsWith("#EXTM3U") || u.contains(".m3u8") || ct.contains("mpegurl") -> "HLS"
            trimmed.contains("<MPD", ignoreCase = true) || u.contains(".mpd") || ct.contains("dash+xml") -> "DASH"
            u.contains(".mp4") || u.contains(".m4s") || ct.contains("video/mp4") || content.contains("ftyp") -> "MP4"
            u.contains(".webm") || ct.contains("video/webm") -> "WEBM"
            u.contains(".mkv") || ct.contains("matroska") -> "MKV"
            else -> "ANY"
        }
        val rawCodecs = Regex("codecs=\\\"([^\\\"]+)\\\"", RegexOption.IGNORE_CASE)
            .findAll(content)
            .flatMap { it.groupValues[1].split(',') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()

        val videoCodecs = linkedSetOf<String>()
        val audioCodecs = linkedSetOf<String>()
        val allTokens = rawCodecs + listOf(u, ct)
        allTokens.forEach { token ->
            val lower = token.lowercase()
            when {
                lower.startsWith("av01") || lower.contains("av01") || lower == "av1" -> videoCodecs += "av01"
                lower.startsWith("vp09") || lower.startsWith("vp9") || lower.contains("vp09") || lower.contains("vp9") -> videoCodecs += "vp9"
                lower.startsWith("avc1") || lower.startsWith("avc3") || lower.contains("avc1") || lower.contains("h264") -> videoCodecs += "avc1"
                lower.startsWith("hvc1") || lower.startsWith("hev1") || lower.contains("hevc") || lower.contains("h265") -> videoCodecs += "hevc"
            }
            when {
                lower.startsWith("mp4a") || lower == "aac" -> audioCodecs += "aac"
                lower.startsWith("opus") -> audioCodecs += "opus"
                lower.startsWith("ec-3") || lower.startsWith("ac-3") -> audioCodecs += "dolby"
            }
        }
        if (videoCodecs.isEmpty()) videoCodecs += "any"

        return JSONObject()
            .put("streamFormat", format)
            .put("manifestType", format)
            .put("videoCodecs", JSONArray(videoCodecs.toList()))
            .put("audioCodecs", JSONArray(audioCodecs.toList()))
            .put("codecs", JSONArray(rawCodecs))
            .put("hasResolutionMetadata", content.contains("RESOLUTION=") || content.contains("width=", true))
            .put("supportsAdaptive", format == "HLS" || format == "DASH")
    }

    private fun JSONArray?.toList(): List<String> =
        this?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
}
