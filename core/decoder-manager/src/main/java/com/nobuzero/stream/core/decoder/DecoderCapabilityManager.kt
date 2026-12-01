package com.nobuzero.stream.core.decoder

import android.media.MediaCodecList
import android.os.Build

data class DecoderCapability(
    val name: String,
    val mimeType: String,
    val hardwareAccelerated: Boolean,
    val maxWidth: Int?,
    val maxHeight: Int?,
    val supported: Boolean
)

data class PlaybackCodecPlan(
    val detectedCodecs: List<String>,
    val supportedHardwareCodecs: List<String>,
    val supportedSoftwareCodecs: List<String>,
    val maxSupportedWidth: Int?,
    val maxSupportedHeight: Int?,
    val enableSoftwareFallback: Boolean
)

/**
 * Queries the real Android MediaCodecList registry and evaluates support for
 * avc1 (H.264), vp9 (VP9/vp09), av01 (AV1), hevc (hvc1/hev1), or ANY stream.
 */
class DecoderCapabilityManager {
    fun query(mimeType: String): List<DecoderCapability> =
        runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { !it.isEncoder && it.supportedTypes.any { type -> type.equals(mimeType, ignoreCase = true) } }
                .mapNotNull { info ->
                    val type = info.supportedTypes.firstOrNull { it.equals(mimeType, true) } ?: return@mapNotNull null
                    val caps = runCatching { info.getCapabilitiesForType(type).videoCapabilities }.getOrNull()
                    DecoderCapability(
                        name = info.name,
                        mimeType = type,
                        hardwareAccelerated = if (Build.VERSION.SDK_INT >= 29) info.isHardwareAccelerated
                        else !info.name.startsWith("OMX.google.", true) && !info.name.startsWith("c2.android.", true),
                        maxWidth = caps?.supportedWidths?.upper,
                        maxHeight = caps?.supportedHeights?.upper,
                        supported = caps != null || !mimeType.startsWith("video/")
                    )
                }
        }.getOrDefault(emptyList())

    fun mimeTypeForCodec(codecFamily: String): String? = when (codecFamily.lowercase()) {
        "avc1", "avc", "h264", "video/avc" -> "video/avc"
        "vp9", "vp09", "video/x-vnd.on2.vp9" -> "video/x-vnd.on2.vp9"
        "av01", "av1", "video/av01" -> "video/av01"
        "hevc", "hvc1", "hev1", "h265", "video/hevc" -> "video/hevc"
        else -> null
    }

    fun buildPlaybackPlan(detectedCodecFamilies: List<String>): PlaybackCodecPlan {
        val normalized = if (detectedCodecFamilies.isEmpty()) listOf("any") else detectedCodecFamilies.distinct()
        val hwCodecs = mutableListOf<String>()
        val swCodecs = mutableListOf<String>()
        var bestWidth: Int? = null
        var bestHeight: Int? = null

        for (family in normalized) {
            if (family.equals("any", ignoreCase = true)) continue
            val mime = mimeTypeForCodec(family) ?: continue
            val decoders = query(mime)
            val hw = decoders.filter { it.hardwareAccelerated && it.supported }
            val sw = decoders.filter { !it.hardwareAccelerated && it.supported }
            if (hw.isNotEmpty()) {
                hwCodecs += family
                hw.mapNotNull { it.maxWidth }.maxOrNull()?.let { w ->
                    bestWidth = if (bestWidth == null) w else maxOf(bestWidth!!, w)
                }
                hw.mapNotNull { it.maxHeight }.maxOrNull()?.let { h ->
                    bestHeight = if (bestHeight == null) h else maxOf(bestHeight!!, h)
                }
            } else if (sw.isNotEmpty()) {
                swCodecs += family
            }
        }

        val needsFallback = hwCodecs.isEmpty() || swCodecs.isNotEmpty() || normalized.contains("any")
        return PlaybackCodecPlan(
            detectedCodecs = normalized,
            supportedHardwareCodecs = hwCodecs.distinct(),
            supportedSoftwareCodecs = swCodecs.distinct(),
            maxSupportedWidth = bestWidth,
            maxSupportedHeight = bestHeight,
            enableSoftwareFallback = needsFallback
        )
    }
}
