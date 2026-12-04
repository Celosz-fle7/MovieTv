package com.nobuzero.stream.presentation.controllers

import com.nobuzero.stream.core.cache.NamespacedMemoryCache
import com.nobuzero.stream.core.decoder.DecoderCapabilityManager
import com.nobuzero.stream.core.focus.ZoneFocusManager
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.core.zone.ZoneLifecycle
import com.nobuzero.stream.core.zone.ZoneManager
import com.nobuzero.stream.domain.AccountSession
import com.nobuzero.stream.domain.AppPreferencesRepository
import com.nobuzero.stream.domain.AppSettings
import com.nobuzero.stream.domain.ProfileRepository
import com.nobuzero.stream.domain.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileZoneSlice(
    val session: AccountSession = AccountSession(),
    val profiles: List<UserProfile> = emptyList()
)

data class SettingsSelectorPopup(
    val title: String,
    val triggerKey: String,
    val options: List<Pair<String, String>>,
    val selectedKey: String,
    val onSelected: (String) -> Unit
)

data class SettingsZoneSlice(
    val settings: AppSettings = AppSettings(),
    val deviceCodecSummary: String = "Inspecting device decoders…",
    val activeSelectorPopup: SettingsSelectorPopup? = null,
    val pendingFocusRestoreKey: String? = null
)

class ProfileZoneController(
    private val scope: CoroutineScope,
    private val profileRepository: ProfileRepository?,
    private val memoryCache: NamespacedMemoryCache,
    private val onProfileChanged: (UserProfile?) -> Unit = {},
    private val onReloadHome: () -> Unit
) {
    private val _slice = MutableStateFlow(ProfileZoneSlice())
    val slice: StateFlow<ProfileZoneSlice> = _slice.asStateFlow()

    init {
        profileRepository?.let { repo ->
            scope.launch {
                repo.observeSession().collect { s ->
                    _slice.update { it.copy(session = s) }
                    onProfileChanged(_slice.value.profiles.firstOrNull { it.id == s.activeProfileId })
                }
            }
            scope.launch {
                repo.observeProfiles().collect { p ->
                    _slice.update { it.copy(profiles = p) }
                    onProfileChanged(p.firstOrNull { it.id == _slice.value.session.activeProfileId })
                }
            }
        }
    }

    fun switchProfile(profileId: String) {
        scope.launch {
            profileRepository?.switchProfile(profileId)
            memoryCache.clear()
            onReloadHome()
        }
    }

    fun toggleKidsMode(profileId: String) {
        scope.launch { profileRepository?.toggleKidsMode(profileId) }
    }

    fun setPin(profileId: String, pin: String?) {
        scope.launch { profileRepository?.setProfilePin(profileId, pin) }
    }

    fun verifyPin(profileId: String, pin: String): Boolean {
        return profileRepository?.verifyProfilePin(profileId, pin) ?: true
    }

    fun signOutToGuest() {
        scope.launch { profileRepository?.signOutToGuest() }
    }
}

class SettingsZoneController(
    private val scope: CoroutineScope,
    private val preferencesRepository: AppPreferencesRepository?,
    private val decoderCapabilityManager: DecoderCapabilityManager,
    private val memoryCache: NamespacedMemoryCache,
    private val zoneManager: ZoneManager,
    private val focusManager: ZoneFocusManager,
    private val onReloadHome: () -> Unit
) {
    private val _slice = MutableStateFlow(SettingsZoneSlice())
    val slice: StateFlow<SettingsZoneSlice> = _slice.asStateFlow()

    init {
        preferencesRepository?.let { repo ->
            scope.launch { repo.observeSettings().collect { cfg -> _slice.update { it.copy(settings = cfg) } } }
        }
        scope.launch {
            val plan = decoderCapabilityManager.buildPlaybackPlan(listOf("av01", "vp9", "avc1", "hevc"))
            val hw = plan.supportedHardwareCodecs.ifEmpty { listOf("SW-only") }.joinToString(", ").uppercase()
            val res = if (plan.maxSupportedWidth != null && plan.maxSupportedHeight != null) {
                "${plan.maxSupportedWidth}x${plan.maxSupportedHeight}"
            } else "Auto"
            _slice.update { it.copy(deviceCodecSummary = "HW: $hw · Max: $res") }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val prevProvider = _slice.value.settings.activeProviderId
        scope.launch {
            preferencesRepository?.updateSettings(transform)
            val nextProvider = transform(_slice.value.settings).activeProviderId
            if (nextProvider != prevProvider) {
                memoryCache.clear()
                onReloadHome()
            }
        }
    }

    fun resetDefaults() {
        scope.launch { preferencesRepository?.resetDefaults() }
    }

    fun clearCatalogCache() {
        memoryCache.clear()
        onReloadHome()
    }

    fun openSelectorPopup(popup: SettingsSelectorPopup) {
        focusManager.pushModalZone(
            modalZone = ZoneIds.SETTINGS_POPUP_SELECTOR.value,
            returnZone = ZoneIds.TAB_SETTINGS.value,
            returnItemKey = popup.triggerKey
        )
        zoneManager.setLifecycle(ZoneIds.SETTINGS_POPUP_SELECTOR, ZoneLifecycle.VISIBLE)
        _slice.update { it.copy(activeSelectorPopup = popup) }
    }

    fun closeSelectorPopup() {
        if (_slice.value.activeSelectorPopup == null) return
        zoneManager.setLifecycle(ZoneIds.SETTINGS_POPUP_SELECTOR, ZoneLifecycle.HIDDEN)
        val restore = focusManager.popModalZone()
        _slice.update { it.copy(activeSelectorPopup = null, pendingFocusRestoreKey = restore?.itemKey) }
    }

    fun clearFocusRestore() {
        _slice.update { it.copy(pendingFocusRestoreKey = null) }
    }
}
