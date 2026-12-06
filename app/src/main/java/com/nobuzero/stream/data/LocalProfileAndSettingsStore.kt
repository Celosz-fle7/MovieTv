package com.nobuzero.stream.data

import android.content.Context
import com.nobuzero.stream.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Local-first reactive Profile & Settings store.
 * Every setting applies immediately to Media3, Rust codec pipeline, and UI micro-zones
 * without waiting for a remote server; swap/sync cleanly once the cloning API arrives.
 */
class LocalProfileAndSettingsStore(context: Context) : ProfileRepository, AppPreferencesRepository {
    private val prefs = context.applicationContext.getSharedPreferences("nobuzero_prefs_v2", Context.MODE_PRIVATE)

    private val _session = MutableStateFlow(
        AccountSession(
            isGuest = true,
            displayName = prefs.getString("session_name", "Guest") ?: "Guest",
            planLabel = "Local Mode · API Ready",
            deviceName = android.os.Build.MODEL ?: "Android Device",
            activeProfileId = prefs.getString("active_profile_id", "profile_default") ?: "profile_default"
        )
    )

    private val _profiles = MutableStateFlow(
        listOf(
            UserProfile("profile_default", "Main Profile", isKids = false, maxMaturityRating = "18+", pinHash = prefs.getString("pin_profile_default", null), avatarColorHex = 0xFF33456F),
            UserProfile("profile_kids", "Kids", isKids = true, maxMaturityRating = "G", avatarColorHex = 0xFF0F766E)
        )
    )

    private val _settings = MutableStateFlow(loadSettings())

    private fun loadSettings(): AppSettings = AppSettings(
        defaultQuality = prefs.getString("default_quality", "Auto") ?: "Auto",
        autoplayNextEpisode = prefs.getBoolean("autoplay_next", true),
        autoSkipIntro = prefs.getBoolean("auto_skip_intro", false),
        seekStepSeconds = prefs.getInt("seek_step_sec", 10),
        decoderPreference = runCatching {
            DecoderPreference.valueOf(prefs.getString("decoder_pref", DecoderPreference.AUTO.name)!!)
        }.getOrDefault(DecoderPreference.AUTO),
        codecPreference = runCatching {
            CodecPreference.valueOf(prefs.getString("codec_pref", CodecPreference.AUTO.name)!!)
        }.getOrDefault(CodecPreference.AUTO),
        bufferProfile = runCatching {
            BufferProfile.valueOf(prefs.getString("buffer_profile", BufferProfile.AUTO_RAM.name)!!)
        }.getOrDefault(BufferProfile.AUTO_RAM),
        defaultSubtitleLanguage = prefs.getString("sub_lang", "id") ?: "id",
        followSystemCaptions = prefs.getBoolean("follow_sys_captions", true),
        subtitleSize = runCatching {
            SubtitleSize.valueOf(prefs.getString("sub_size", SubtitleSize.MEDIUM.name)!!)
        }.getOrDefault(SubtitleSize.MEDIUM),
        defaultAudioLanguage = prefs.getString("audio_lang", "en") ?: "en",
        audioPassthrough = prefs.getBoolean("audio_passthrough", false),
        activeProviderId = prefs.getString("active_provider_id", "flixvision") ?: "flixvision",
        preferFastestMirror = prefs.getBoolean("prefer_fastest_mirror", true),
        cellularDataSaver = prefs.getBoolean("cellular_data_saver", false),
        appLanguage = prefs.getString("app_lang", "id") ?: "id",
        heroAutoPreview = prefs.getBoolean("hero_auto_preview", false),
        mobileGestureControls = prefs.getBoolean("mobile_gestures", true),
        downloadWifiOnly = prefs.getBoolean("download_wifi_only", true),
        theme = ThemeConfig(
            preset = enumPref("t_preset", ThemePreset.MIDNIGHT),
            accentArgb = prefs.getLong("t_accent", 0xFFB8C7FF),
            amoled = prefs.getBoolean("t_amoled", false),
            cardShape = enumPref("t_card", CardShape.ROUND_12),
            posterRatio = enumPref("t_poster", PosterRatio.PORTRAIT_2_3),
            showCardMeta = prefs.getBoolean("t_meta", true),
            showMaturityBadge = prefs.getBoolean("t_badge", true),
            navBarStyle = enumPref("t_nav", NavBarStyle.PILL),
            navLabelsVisible = prefs.getBoolean("t_navlabels", true),
            heroStyle = enumPref("t_hero", HeroStyle.BACKDROP),
            railStyle = enumPref("t_rail", RailStyle.POSTER),
            homeDensity = enumPref("t_density", HomeDensity.COMFORTABLE),
            showTrending = prefs.getBoolean("t_show_trending", true),
            showContinueWatching = prefs.getBoolean("t_show_cw", true),
            showPopular = prefs.getBoolean("t_show_popular", true)
        ),
        playerUi = PlayerUiConfig(
            doubleTapSeek = prefs.getBoolean("p_doubletap", true),
            gestureBrightnessVolume = prefs.getBoolean("p_gesture", true),
            gestureSensitivity = prefs.getFloat("p_sensitivity", 0.5f),
            autoHideControlsSeconds = prefs.getInt("p_autohide", 4),
            showRemainingTime = prefs.getBoolean("p_remaining", false),
            resumeOnRelaunch = prefs.getBoolean("p_resume", true),
            tapToPause = prefs.getBoolean("p_tappause", true),
            subtitleBackground = enumPref("p_subbg", SubtitleBackground.DIM),
            videoFit = enumPref("p_fit", VideoFit.FIT)
        )
    )

    private inline fun <reified T : Enum<T>> enumPref(key: String, default: T): T =
        runCatching { enumValueOf<T>(prefs.getString(key, default.name)!!) }.getOrDefault(default)

    override fun observeSession(): Flow<AccountSession> = _session.asStateFlow()
    override fun observeProfiles(): Flow<List<UserProfile>> = _profiles.asStateFlow()

    override suspend fun switchProfile(profileId: String) = withContext(Dispatchers.IO) {
        val target = _profiles.value.firstOrNull { it.id == profileId } ?: return@withContext
        prefs.edit().putString("active_profile_id", target.id).apply()
        _session.update { it.copy(activeProfileId = target.id, displayName = target.name) }
    }

    override suspend fun addProfile(name: String, isKids: Boolean) = withContext(Dispatchers.IO) {
        val clean = name.trim().take(24)
        if (clean.isEmpty() || _profiles.value.size >= 5) return@withContext
        val newProfile = UserProfile(
            id = "profile_${System.currentTimeMillis()}",
            name = clean,
            isKids = isKids,
            maxMaturityRating = if (isKids) "G" else "18+",
            avatarColorHex = if (isKids) 0xFF0F766E else 0xFF35466D
        )
        _profiles.update { it + newProfile }
    }

    override suspend fun toggleKidsMode(profileId: String) = withContext(Dispatchers.IO) {
        _profiles.update { list ->
            list.map { p ->
                if (p.id == profileId) p.copy(isKids = !p.isKids, maxMaturityRating = if (!p.isKids) "G" else "18+")
                else p
            }
        }
    }

    override suspend fun signOutToGuest() = withContext(Dispatchers.IO) {
        prefs.edit().putString("active_profile_id", "profile_default").apply()
        _session.update { it.copy(isGuest = true, displayName = "Guest", activeProfileId = "profile_default") }
    }

    override suspend fun setProfilePin(profileId: String, pin: String?) = withContext(Dispatchers.IO) {
        val cleanPin = pin?.filter(Char::isDigit)?.take(4)?.takeIf { it.length == 4 }
        val hashed = cleanPin?.hashCode()?.toString()
        if (hashed == null) prefs.edit().remove("pin_$profileId").apply()
        else prefs.edit().putString("pin_$profileId", hashed).apply()
        _profiles.update { list -> list.map { if (it.id == profileId) it.copy(pinHash = hashed) else it } }
    }

    override fun verifyProfilePin(profileId: String, pin: String): Boolean {
        val stored = _profiles.value.firstOrNull { it.id == profileId }?.pinHash ?: return true
        return pin.filter(Char::isDigit).take(4).hashCode().toString() == stored
    }

    fun currentActiveProviderId(): String = _settings.value.activeProviderId

    override fun observeSettings(): Flow<AppSettings> = _settings.asStateFlow()

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) = withContext(Dispatchers.IO) {
        val updated = transform(_settings.value)
        _settings.value = updated
        persist(updated)
    }

    override suspend fun resetDefaults() = withContext(Dispatchers.IO) {
        val defaults = AppSettings()
        _settings.value = defaults
        persist(defaults)
    }

    private fun persist(s: AppSettings) {
        prefs.edit()
            .putString("default_quality", s.defaultQuality)
            .putBoolean("autoplay_next", s.autoplayNextEpisode)
            .putBoolean("auto_skip_intro", s.autoSkipIntro)
            .putInt("seek_step_sec", s.seekStepSeconds)
            .putString("decoder_pref", s.decoderPreference.name)
            .putString("codec_pref", s.codecPreference.name)
            .putString("buffer_profile", s.bufferProfile.name)
            .putString("sub_lang", s.defaultSubtitleLanguage)
            .putBoolean("follow_sys_captions", s.followSystemCaptions)
            .putString("sub_size", s.subtitleSize.name)
            .putString("audio_lang", s.defaultAudioLanguage)
            .putBoolean("audio_passthrough", s.audioPassthrough)
            .putString("active_provider_id", s.activeProviderId)
            .putBoolean("prefer_fastest_mirror", s.preferFastestMirror)
            .putBoolean("cellular_data_saver", s.cellularDataSaver)
            .putString("app_lang", s.appLanguage)
            .putBoolean("hero_auto_preview", s.heroAutoPreview)
            .putBoolean("mobile_gestures", s.mobileGestureControls)
            .putBoolean("download_wifi_only", s.downloadWifiOnly)
            .putString("t_preset", s.theme.preset.name)
            .putLong("t_accent", s.theme.accentArgb)
            .putBoolean("t_amoled", s.theme.amoled)
            .putString("t_card", s.theme.cardShape.name)
            .putString("t_poster", s.theme.posterRatio.name)
            .putBoolean("t_meta", s.theme.showCardMeta)
            .putBoolean("t_badge", s.theme.showMaturityBadge)
            .putString("t_nav", s.theme.navBarStyle.name)
            .putBoolean("t_navlabels", s.theme.navLabelsVisible)
            .putString("t_hero", s.theme.heroStyle.name)
            .putString("t_rail", s.theme.railStyle.name)
            .putString("t_density", s.theme.homeDensity.name)
            .putBoolean("t_show_trending", s.theme.showTrending)
            .putBoolean("t_show_cw", s.theme.showContinueWatching)
            .putBoolean("t_show_popular", s.theme.showPopular)
            .putBoolean("p_doubletap", s.playerUi.doubleTapSeek)
            .putBoolean("p_gesture", s.playerUi.gestureBrightnessVolume)
            .putFloat("p_sensitivity", s.playerUi.gestureSensitivity)
            .putInt("p_autohide", s.playerUi.autoHideControlsSeconds)
            .putBoolean("p_remaining", s.playerUi.showRemainingTime)
            .putBoolean("p_resume", s.playerUi.resumeOnRelaunch)
            .putBoolean("p_tappause", s.playerUi.tapToPause)
            .putString("p_subbg", s.playerUi.subtitleBackground.name)
            .putString("p_fit", s.playerUi.videoFit.name)
            .apply()
    }
}
