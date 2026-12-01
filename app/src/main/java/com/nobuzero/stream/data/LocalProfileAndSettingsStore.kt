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
            UserProfile("profile_default", "Main Profile", isKids = false, maxMaturityRating = "18+", avatarColorHex = 0xFF33456F),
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
        preferFastestMirror = prefs.getBoolean("prefer_fastest_mirror", true),
        cellularDataSaver = prefs.getBoolean("cellular_data_saver", false),
        appLanguage = prefs.getString("app_lang", "id") ?: "id",
        heroAutoPreview = prefs.getBoolean("hero_auto_preview", false),
        mobileGestureControls = prefs.getBoolean("mobile_gestures", true),
        downloadWifiOnly = prefs.getBoolean("download_wifi_only", true)
    )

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
            .putBoolean("prefer_fastest_mirror", s.preferFastestMirror)
            .putBoolean("cellular_data_saver", s.cellularDataSaver)
            .putString("app_lang", s.appLanguage)
            .putBoolean("hero_auto_preview", s.heroAutoPreview)
            .putBoolean("mobile_gestures", s.mobileGestureControls)
            .putBoolean("download_wifi_only", s.downloadWifiOnly)
            .apply()
    }
}
