package com.nobuzero.stream.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.nobuzero.stream.core.decoder.DecoderCapabilityManager
import com.nobuzero.stream.core.decoder.PlaybackCodecPlan
import com.nobuzero.stream.domain.StreamSource
import com.nobuzero.stream.nativebridge.NativeStreamInspector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class VideoQualityOption(
    val id: String,
    val label: String,
    val height: Int,
    val bitrate: Int,
    val codec: String?,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1
)

data class MediaTrackOption(
    val id: String,
    val label: String,
    val languageCode: String?,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1
)

data class PlayerRuntimeState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val streamFormat: String = "ANY",
    val detectedCodecs: List<String> = emptyList(),
    val codecPlan: PlaybackCodecPlan? = null,
    val qualityOptions: List<VideoQualityOption> = listOf(VideoQualityOption(AUTO_ID, "Auto", 0, 0, null)),
    val selectedQualityId: String = AUTO_ID,
    val subtitleOptions: List<MediaTrackOption> = listOf(MediaTrackOption(OFF_ID, "Off", null)),
    val selectedSubtitleId: String = OFF_ID,
    val audioOptions: List<MediaTrackOption> = listOf(MediaTrackOption(AUTO_ID, "Default", null)),
    val selectedAudioId: String = AUTO_ID,
    val playbackError: String? = null,
    val activeMirrorIndex: Int = 0,
    val totalMirrors: Int = 1,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val playbackSpeed: Float = 1.0f
) {
    companion object {
        const val AUTO_ID = "auto"
        const val OFF_ID = "off"
    }
}

/**
 * Production-hardened Media3 controller supporting HLS, DASH, MP4, WebM, MKV, and ANY progressive
 * streams with Rust multi-codec inspection (avc1/vp9/av01/hevc/any), MediaCodecList fallback,
 * mirror failover, audio focus, low-RAM TV buffer tuning, and micro-zone track selection.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlayerController(
    context: Context,
    private val streamInspector: NativeStreamInspector = NativeStreamInspector(),
    private val decoderCapabilityManager: DecoderCapabilityManager = DecoderCapabilityManager()
) {
    private val appContext = context.applicationContext
    private val trackSelector = DefaultTrackSelector(appContext)
    private val _runtimeState = MutableStateFlow(PlayerRuntimeState())
    val runtimeState: StateFlow<PlayerRuntimeState> = _runtimeState.asStateFlow()

    private var activeSource: StreamSource? = null
    private var candidateUrls: List<String> = emptyList()
    private var currentCandidateIdx: Int = 0
    private var latestTracks: Tracks = Tracks.EMPTY
    private var exoPlayerInstance: ExoPlayer? = null
    private var preferredSubtitleLang: String = "id"
    private var preferredAudioLang: String = "id"
    private var autoSubtitleApplied: Boolean = false
    private var autoAudioApplied: Boolean = false

    fun updatePreferredLanguages(subtitleLang: String, audioLang: String) {
        preferredSubtitleLang = subtitleLang.trim().lowercase(Locale.ROOT).ifBlank { "id" }
        preferredAudioLang = audioLang.trim().lowercase(Locale.ROOT).ifBlank { "id" }
    }

    val player: ExoPlayer
        get() = exoPlayerInstance ?: createPlayer().also { exoPlayerInstance = it }

    private fun createPlayer(): ExoPlayer {
        val renderersFactory = DefaultRenderersFactory(appContext)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 10_000,
                /* maxBufferMs = */ 40_000,
                /* bufferForPlaybackMs = */ 1_000,
                /* bufferForPlaybackAfterRebufferMs = */ 2_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(appContext, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply { addListener(playerListener) }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _runtimeState.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _runtimeState.update { it.copy(isBuffering = playbackState == Player.STATE_BUFFERING) }
        }

        override fun onTracksChanged(tracks: Tracks) {
            latestTracks = tracks
            rebuildTrackOptions(tracks)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _runtimeState.update {
                    it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val source = activeSource
            if (source != null && currentCandidateIdx + 1 < candidateUrls.size) {
                currentCandidateIdx += 1
                playCandidate(source, candidateUrls[currentCandidateIdx])
                return
            }
            val readable = when (error.errorCode) {
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "Stream access expired or blocked by server."
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Network connection unstable while loading stream."
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FAILED -> "Device video decoder could not play this stream format."
                else -> "Playback interrupted. Please retry."
            }
            _runtimeState.update { it.copy(isPlaying = false, isBuffering = false, playbackError = readable) }
        }
    }

    fun play(source: StreamSource, startPositionMs: Long = 0L) {
        activeSource = source
        candidateUrls = source.allCandidateUrls()
        currentCandidateIdx = 0
        autoSubtitleApplied = false
        autoAudioApplied = false
        val primaryUrl = candidateUrls.firstOrNull() ?: return
        playCandidate(source, primaryUrl, startPositionMs)
    }

    private fun playCandidate(source: StreamSource, targetUrl: String, startPositionMs: Long = 0L) {
        val inspection = streamInspector.inspectStream(
            url = targetUrl,
            contentType = source.mimeType.orEmpty(),
            manifestOrHeader = source.codecHints.joinToString(",")
        )
        val mergedCodecs = (inspection.videoCodecs + source.codecHints).distinct()
        val codecPlan = decoderCapabilityManager.buildPlaybackPlan(mergedCodecs)

        // Apply device-safe max resolution constraints from MediaCodecList
        val paramsBuilder = trackSelector.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .setForceLowestBitrate(false)
        val maxW = codecPlan.maxSupportedWidth
        val maxH = codecPlan.maxSupportedHeight
        if (maxW != null && maxH != null) {
            paramsBuilder.setMaxVideoSize(maxW, maxH)
        }
        trackSelector.parameters = paramsBuilder.build()

        val resolvedMimeType = source.mimeType ?: when (inspection.streamFormat) {
            "HLS" -> MimeTypes.APPLICATION_M3U8
            "DASH" -> MimeTypes.APPLICATION_MPD
            "MP4" -> MimeTypes.VIDEO_MP4
            "WEBM" -> MimeTypes.VIDEO_WEBM
            "MKV" -> MimeTypes.VIDEO_MATROSKA
            else -> null // Let Media3 DefaultExtractorsFactory auto-sniff ANY progressive stream
        }

        val subtitleConfigs = source.subtitles.map { sub ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                .setId(sub.id)
                .setLabel(sub.label)
                .setLanguage(sub.languageCode)
                .setMimeType(sub.mimeType)
                .build()
        }

        val itemBuilder = MediaItem.Builder()
            .setUri(targetUrl)
            .setSubtitleConfigurations(subtitleConfigs)
        resolvedMimeType?.let(itemBuilder::setMimeType)

        source.drmConfig?.let { drm ->
            val uuid = when (drm.scheme.lowercase(Locale.ROOT)) {
                "playready" -> C.PLAYREADY_UUID
                "clearkey" -> C.CLEARKEY_UUID
                else -> C.WIDEVINE_UUID
            }
            itemBuilder.setDrmConfiguration(
                MediaItem.DrmConfiguration.Builder(uuid)
                    .setLicenseUri(drm.licenseUrl)
                    .setLicenseRequestHeaders(drm.headers)
                    .build()
            )
        }

        val userAgent = source.headers.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value
            ?: "NOBUZERO-STREAM/1.0"
        val filteredHeaders = source.headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(filteredHeaders)
        val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)
        val mediaSource = DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(itemBuilder.build())

        _runtimeState.update {
            it.copy(
                streamFormat = inspection.streamFormat,
                detectedCodecs = mergedCodecs,
                codecPlan = codecPlan,
                playbackError = null,
                activeMirrorIndex = currentCandidateIdx,
                totalMirrors = candidateUrls.size.coerceAtLeast(1),
                selectedQualityId = PlayerRuntimeState.AUTO_ID,
                selectedSubtitleId = PlayerRuntimeState.OFF_ID,
                selectedAudioId = PlayerRuntimeState.AUTO_ID,
                videoWidth = 0,
                videoHeight = 0
            )
        }

        val p = player
        p.setMediaSource(mediaSource, startPositionMs.coerceAtLeast(0L))
        p.prepare()
        p.playWhenReady = true
    }

    fun togglePlayPause() {
        val p = exoPlayerInstance ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    fun seekBy(deltaMs: Long) {
        val p = exoPlayerInstance ?: return
        val duration = p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = (p.currentPosition + deltaMs).coerceIn(0L, duration)
        p.seekTo(target)
    }

    fun seekTo(positionMs: Long) {
        val p = exoPlayerInstance ?: return
        val duration = p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        p.seekTo(positionMs.coerceIn(0L, duration))
    }

    fun setPlaybackSpeed(speed: Float) {
        val p = exoPlayerInstance ?: return
        val clamped = speed.coerceIn(0.5f, 2.0f)
        p.setPlaybackSpeed(clamped)
        _runtimeState.update { it.copy(playbackSpeed = clamped) }
    }

    fun selectQuality(optionId: String) {
        val builder = trackSelector.buildUponParameters()
        if (optionId == PlayerRuntimeState.AUTO_ID) {
            builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        } else {
            val opt = _runtimeState.value.qualityOptions.firstOrNull { it.id == optionId } ?: return
            val group = latestTracks.groups.getOrNull(opt.groupIndex) ?: return
            builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(opt.trackIndex)))
        }
        trackSelector.parameters = builder.build()
        _runtimeState.update { it.copy(selectedQualityId = optionId) }
    }

    fun selectSubtitle(optionId: String) {
        autoSubtitleApplied = true
        val builder = trackSelector.buildUponParameters()
        if (optionId == PlayerRuntimeState.OFF_ID) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        } else {
            val opt = _runtimeState.value.subtitleOptions.firstOrNull { it.id == optionId } ?: return
            val group = latestTracks.groups.getOrNull(opt.groupIndex) ?: return
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(opt.trackIndex)))
        }
        trackSelector.parameters = builder.build()
        _runtimeState.update { it.copy(selectedSubtitleId = optionId) }
    }

    fun selectAudio(optionId: String) {
        autoAudioApplied = true
        val builder = trackSelector.buildUponParameters()
        if (optionId == PlayerRuntimeState.AUTO_ID) {
            builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        } else {
            val opt = _runtimeState.value.audioOptions.firstOrNull { it.id == optionId } ?: return
            val group = latestTracks.groups.getOrNull(opt.groupIndex) ?: return
            builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(opt.trackIndex)))
        }
        trackSelector.parameters = builder.build()
        _runtimeState.update { it.copy(selectedAudioId = optionId) }
    }

    fun pauseAndSnapshotPosition(): Pair<Long, Long> {
        val p = exoPlayerInstance ?: return 0L to 0L
        p.pause()
        val pos = p.currentPosition.coerceAtLeast(0L)
        val dur = p.duration.coerceAtLeast(0L)
        return pos to dur
    }

    fun stopPlayback() {
        exoPlayerInstance?.stop()
        exoPlayerInstance?.clearMediaItems()
        _runtimeState.update { it.copy(isPlaying = false, isBuffering = false) }
    }

    fun release() {
        exoPlayerInstance?.removeListener(playerListener)
        exoPlayerInstance?.release()
        exoPlayerInstance = null
    }

    private fun rebuildTrackOptions(tracks: Tracks) {
        val qualities = mutableListOf(VideoQualityOption(PlayerRuntimeState.AUTO_ID, "Auto", 0, 0, null))
        val subtitles = mutableListOf(MediaTrackOption(PlayerRuntimeState.OFF_ID, "Off", null))
        val audios = mutableListOf<MediaTrackOption>()

        tracks.groups.forEachIndexed { gIdx, group ->
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> {
                    for (tIdx in 0 until group.length) {
                        if (!group.isTrackSupported(tIdx)) continue
                        val fmt = group.getTrackFormat(tIdx)
                        val height = fmt.height.coerceAtLeast(0)
                        val bitrateKbps = (fmt.bitrate.coerceAtLeast(0) / 1000)
                        val codec = fmt.codecs ?: fmt.sampleMimeType
                        val label = buildString {
                            append(if (height > 0) "${height}p" else "Video ${tIdx + 1}")
                            if (bitrateKbps > 0) append(" · ${bitrateKbps} kbps")
                        }
                        qualities += VideoQualityOption(
                            id = "v_${gIdx}_$tIdx",
                            label = label,
                            height = height,
                            bitrate = fmt.bitrate,
                            codec = codec,
                            groupIndex = gIdx,
                            trackIndex = tIdx
                        )
                    }
                }
                C.TRACK_TYPE_TEXT -> {
                    for (tIdx in 0 until group.length) {
                        val fmt = group.getTrackFormat(tIdx)
                        val lang = fmt.language
                        val label = fmt.label
                            ?: lang?.let { Locale.forLanguageTag(it).displayLanguage.takeIf(String::isNotBlank) }
                            ?: "Subtitle ${subtitles.size}"
                        subtitles += MediaTrackOption(
                            id = "s_${gIdx}_$tIdx",
                            label = label,
                            languageCode = lang,
                            groupIndex = gIdx,
                            trackIndex = tIdx
                        )
                    }
                }
                C.TRACK_TYPE_AUDIO -> {
                    for (tIdx in 0 until group.length) {
                        val fmt = group.getTrackFormat(tIdx)
                        val lang = fmt.language
                        val label = fmt.label
                            ?: lang?.let { Locale.forLanguageTag(it).displayLanguage.takeIf(String::isNotBlank) }
                            ?: "Audio ${audios.size + 1}"
                        audios += MediaTrackOption(
                            id = "a_${gIdx}_$tIdx",
                            label = label,
                            languageCode = lang,
                            groupIndex = gIdx,
                            trackIndex = tIdx
                        )
                    }
                }
            }
        }

        val sortedQualities = listOf(qualities.first()) +
            qualities.drop(1).sortedWith(compareByDescending<VideoQualityOption> { it.height }.thenByDescending { it.bitrate })

        val finalAudios = if (audios.isEmpty()) {
            listOf(MediaTrackOption(PlayerRuntimeState.AUTO_ID, "Default", null))
        } else audios

        _runtimeState.update {
            it.copy(
                qualityOptions = sortedQualities,
                subtitleOptions = subtitles,
                audioOptions = finalAudios
            )
        }

        if (!autoSubtitleApplied && subtitles.size > 1) {
            val subMatch = subtitles.drop(1).firstOrNull { matchesLanguage(it.languageCode, it.label, preferredSubtitleLang) }
                ?: subtitles.drop(1).firstOrNull()
            if (subMatch != null) {
                selectSubtitle(subMatch.id)
            }
        }
        if (!autoAudioApplied && audios.isNotEmpty()) {
            val audioMatch = audios.firstOrNull { matchesLanguage(it.languageCode, it.label, preferredAudioLang) }
            if (audioMatch != null) {
                selectAudio(audioMatch.id)
            }
        }
    }

    private fun matchesLanguage(code: String?, label: String, preferred: String): Boolean {
        val c = code?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val l = label.trim().lowercase(Locale.ROOT)
        return when (preferred) {
            "id", "ind", "in" -> c in setOf("id", "ind", "in") || l.contains("indonesia")
            "ms", "msa", "may" -> c in setOf("ms", "msa", "may") || l.contains("malay") || l.contains("melayu")
            "en", "eng" -> c in setOf("en", "eng") || l.contains("english")
            else -> c == preferred || l.contains(preferred)
        }
    }
}
