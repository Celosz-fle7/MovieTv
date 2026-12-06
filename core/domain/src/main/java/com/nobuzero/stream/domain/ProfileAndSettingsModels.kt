package com.nobuzero.stream.domain

import kotlinx.coroutines.flow.Flow

enum class DecoderPreference { AUTO, HARDWARE_FIRST, SOFTWARE_FALLBACK }
enum class CodecPreference { AUTO, AV01, VP9, AVC1, HEVC }
enum class BufferProfile { AUTO_RAM, LOW_RAM_1GB, STANDARD_1_5GB, HIGH_RAM_2GB_PLUS }
enum class SubtitleSize { SMALL, MEDIUM, LARGE, EXTRA_LARGE }

enum class ThemePreset(val label: String) {
    MIDNIGHT("Midnight"),
    AMOLED("AMOLED Black"),
    OCEAN("Deep Ocean"),
    EMERALD("Emerald"),
    ROSE("Rose Noir"),
    SLATE("Slate")
}

enum class CardShape(val label: String) {
    ROUND_8("Compact 8dp"),
    ROUND_12("Soft 12dp"),
    ROUND_16("Round 16dp"),
    PILL("Pill 22dp")
}

enum class PosterRatio(val label: String) {
    PORTRAIT_2_3("Poster 2:3"),
    POSTER_3_4("Poster 3:4"),
    LANDSCAPE_16_9("Landscape 16:9")
}

enum class NavBarStyle(val label: String) {
    PILL("Pill Highlight"),
    UNDERLINE("Underline"),
    MINIMAL("Minimal")
}

enum class HeroStyle(val label: String) {
    BACKDROP("Full Backdrop"),
    COMPACT("Compact Card")
}

enum class HomeDensity(val label: String) {
    COMPACT("Compact"),
    COMFORTABLE("Comfortable"),
    SPACIOUS("Spacious")
}

enum class RailStyle(val label: String) {
    POSTER("Poster Rail"),
    THUMBNAIL("Wide Thumbnail")
}

enum class SubtitleBackground(val label: String) {
    NONE("None"),
    DIM("Dim"),
    SOLID("Solid")
}

enum class VideoFit(val label: String) {
    FIT("Fit (letterbox)"),
    FILL("Fill"),
    ZOOM("Zoom (crop)")
}

data class ThemeConfig(
    val preset: ThemePreset = ThemePreset.MIDNIGHT,
    val accentArgb: Long = 0xFFB8C7FF,
    val amoled: Boolean = false,
    val cardShape: CardShape = CardShape.ROUND_12,
    val posterRatio: PosterRatio = PosterRatio.PORTRAIT_2_3,
    val showCardMeta: Boolean = true,
    val showMaturityBadge: Boolean = true,
    val navBarStyle: NavBarStyle = NavBarStyle.PILL,
    val navLabelsVisible: Boolean = true,
    val heroStyle: HeroStyle = HeroStyle.BACKDROP,
    val railStyle: RailStyle = RailStyle.POSTER,
    val homeDensity: HomeDensity = HomeDensity.COMFORTABLE,
    val showTrending: Boolean = true,
    val showContinueWatching: Boolean = true,
    val showPopular: Boolean = true
)

data class PlayerUiConfig(
    val doubleTapSeek: Boolean = true,
    val gestureBrightnessVolume: Boolean = true,
    val gestureSensitivity: Float = 0.5f,
    val autoHideControlsSeconds: Int = 4,
    val showRemainingTime: Boolean = false,
    val resumeOnRelaunch: Boolean = true,
    val tapToPause: Boolean = true,
    val subtitleBackground: SubtitleBackground = SubtitleBackground.DIM,
    val videoFit: VideoFit = VideoFit.FIT
)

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
    val activeProviderId: String = "flixvision",
    val preferFastestMirror: Boolean = true,
    val cellularDataSaver: Boolean = false,
    // 5. Appearance & UX
    val appLanguage: String = "id",
    val heroAutoPreview: Boolean = false,
    val mobileGestureControls: Boolean = true,
    // 6. Downloads (Mobile)
    val downloadWifiOnly: Boolean = true,
    // 7. Appearance personalization
    val theme: ThemeConfig = ThemeConfig(),
    // 8. Player UI personalization
    val playerUi: PlayerUiConfig = PlayerUiConfig()
)

interface ProfileRepository {
    fun observeSession(): Flow<AccountSession>
    fun observeProfiles(): Flow<List<UserProfile>>
    suspend fun switchProfile(profileId: String)
    suspend fun addProfile(name: String, isKids: Boolean)
    suspend fun toggleKidsMode(profileId: String)
    suspend fun signOutToGuest()
    suspend fun setProfilePin(profileId: String, pin: String?) {}
    fun verifyProfilePin(profileId: String, pin: String): Boolean = true
}

interface AppPreferencesRepository {
    fun observeSettings(): Flow<AppSettings>
    suspend fun updateSettings(transform: (AppSettings) -> AppSettings)
    suspend fun resetDefaults()
}
