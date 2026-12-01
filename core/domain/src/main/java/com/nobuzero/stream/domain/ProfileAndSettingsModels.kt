package com.nobuzero.stream.domain

import kotlinx.coroutines.flow.Flow

enum class DecoderPreference { AUTO, HARDWARE_FIRST, SOFTWARE_FALLBACK }
enum class CodecPreference { AUTO, AV01, VP9, AVC1, HEVC }
enum class BufferProfile { AUTO_RAM, LOW_RAM_1GB, STANDARD_1_5GB, HIGH_RAM_2GB_PLUS }
enum class SubtitleSize { SMALL, MEDIUM, LARGE, EXTRA_LARGE }

data class UserProfile(
    val id: String,
    val name: String,
    val isKids: Boolean = false,
    val maxMaturityRating: String = "18+",
    val pinHash: String? = null,
    val avatarColorHex: Long = 0xFF33456F
)

data class AccountSession(
    val isGuest: Boolean = true,
    val displayName: String = "Guest",
    val planLabel: String = "Free · Local Ready",
    val deviceName: String = "Android Device",
    val activeProfileId: String = "profile_default"
)

data class AppSettings(
    // 1. Playback engine
    val defaultQuality: String = "Auto",
    val autoplayNextEpisode: Boolean = true,
    val autoSkipIntro: Boolean = false,
    val seekStepSeconds: Int = 10,
    // 2. Codec & decoder
    val decoderPreference: DecoderPreference = DecoderPreference.AUTO,
    val codecPreference: CodecPreference = CodecPreference.AUTO,
    val bufferProfile: BufferProfile = BufferProfile.AUTO_RAM,
    // 3. Subtitle & audio
    val defaultSubtitleLanguage: String = "id",
    val followSystemCaptions: Boolean = true,
    val subtitleSize: SubtitleSize = SubtitleSize.MEDIUM,
    val defaultAudioLanguage: String = "en",
    val audioPassthrough: Boolean = false,
    // 4. Network & mirrors
    val preferFastestMirror: Boolean = true,
    val cellularDataSaver: Boolean = false,
    // 5. Appearance & UX
    val appLanguage: String = "id",
    val heroAutoPreview: Boolean = false,
    val mobileGestureControls: Boolean = true,
    // 6. Downloads (Mobile)
    val downloadWifiOnly: Boolean = true
)

interface ProfileRepository {
    fun observeSession(): Flow<AccountSession>
    fun observeProfiles(): Flow<List<UserProfile>>
    suspend fun switchProfile(profileId: String)
    suspend fun addProfile(name: String, isKids: Boolean)
    suspend fun toggleKidsMode(profileId: String)
    suspend fun signOutToGuest()
}

interface AppPreferencesRepository {
    fun observeSettings(): Flow<AppSettings>
    suspend fun updateSettings(transform: (AppSettings) -> AppSettings)
    suspend fun resetDefaults()
}
