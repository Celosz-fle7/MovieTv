package com.nobuzero.stream

import com.nobuzero.stream.core.back.BackManager
import com.nobuzero.stream.core.focus.ZoneFocusManager
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.core.zone.ZoneLifecycle
import com.nobuzero.stream.core.zone.ZoneLoadState
import com.nobuzero.stream.core.zone.ZoneManager
import com.nobuzero.stream.core.zone.ZoneSupervisor
import com.nobuzero.stream.domain.MaturityFilter
import com.nobuzero.stream.domain.Media
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicroZoneArchitectureTest {

    @Test
    fun backManagerClosesPopupsBeforePlayerBeforeDetail() {
        val back = BackManager()
        val order = mutableListOf<String>()
        var playerPopup = true
        var settingsPopup = true
        var playerOpen = true
        var detailOpen = true

        back.register(BackManager.Layer.DETAIL) {
            if (detailOpen) { detailOpen = false; order += "DETAIL"; true } else false
        }
        back.register(BackManager.Layer.PLAYER) {
            if (playerOpen) { playerOpen = false; order += "PLAYER"; true } else false
        }
        back.register(BackManager.Layer.SETTINGS_POPUP) {
            if (settingsPopup) { settingsPopup = false; order += "SETTINGS_POPUP"; true } else false
        }
        back.register(BackManager.Layer.PLAYER_POPUP) {
            if (playerPopup) { playerPopup = false; order += "PLAYER_POPUP"; true } else false
        }

        assertTrue(back.dispatchBack())
        assertTrue(back.dispatchBack())
        assertTrue(back.dispatchBack())
        assertTrue(back.dispatchBack())
        assertFalse(back.dispatchBack())
        assertEquals(listOf("PLAYER_POPUP", "SETTINGS_POPUP", "PLAYER", "DETAIL"), order)
    }

    @Test
    fun remoteStressRapidPopupSpamAlwaysRestoresExactTriggerKey() {
        val focus = ZoneFocusManager()
        focus.remember(ZoneIds.NAV_TV_SIDEBAR.value, "Home")
        focus.remember(ZoneIds.HOME_RAIL_TRENDING.value, "nz-002")

        // Simulate rapid remote navigation: Home -> Detail -> Player -> Spam Quality/Subtitle/Audio -> Back
        focus.pushModalZone(ZoneIds.DETAIL_ROOT.value, ZoneIds.HOME_RAIL_TRENDING.value, "nz-002")
        focus.pushModalZone(ZoneIds.PLAYER_CONTROL_BAR.value, ZoneIds.DETAIL_ACTIONS.value, "detail_play")

        repeat(50) { i ->
            val trigger = when (i % 3) {
                0 -> "player_btn_quality"
                1 -> "player_btn_subtitle"
                else -> "player_btn_audio"
            }
            val modal = when (i % 3) {
                0 -> ZoneIds.PLAYER_POPUP_QUALITY.value
                1 -> ZoneIds.PLAYER_POPUP_SUBTITLE.value
                else -> ZoneIds.PLAYER_POPUP_AUDIO.value
            }
            focus.pushModalZone(modal, ZoneIds.PLAYER_CONTROL_BAR.value, trigger)
            val restored = focus.popModalZone()
            assertEquals(ZoneIds.PLAYER_CONTROL_BAR.value, restored?.zone)
            assertEquals(trigger, restored?.itemKey)
        }

        assertEquals("detail_play", focus.popModalZone()?.itemKey)
        assertEquals("nz-002", focus.popModalZone()?.itemKey)
        assertEquals(ZoneIds.HOME_RAIL_TRENDING.value, focus.activeZone)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun zoneSupervisorIsolatesCrashingZoneFromHealthySibling() = runTest {
        val zoneManager = ZoneManager().apply { registerAll(ZoneIds.ALL_STATIC_ZONES) }
        val supervisor = ZoneSupervisor(this, zoneManager)

        var heroError = ""
        var trendingLoaded = false

        supervisor.launchZone(
            zoneId = ZoneIds.HOME_HERO,
            onSuccess = { throw IllegalStateException("Simulated upstream 503") },
            onError = { heroError = it }
        )
        supervisor.launchZone(
            zoneId = ZoneIds.HOME_RAIL_TRENDING,
            staggerDelayMs = 20L,
            onSuccess = {
                delay(10L)
                zoneManager.setLoadState(ZoneIds.HOME_RAIL_TRENDING, ZoneLoadState.Content(8))
                trendingLoaded = true
            },
            onError = { }
        )

        advanceUntilIdle()
        assertEquals("Simulated upstream 503", heroError)
        assertTrue(zoneManager.snapshot(ZoneIds.HOME_HERO)?.loadState is ZoneLoadState.Error)
        assertTrue(trendingLoaded)
        assertEquals(ZoneLoadState.Content(8), zoneManager.snapshot(ZoneIds.HOME_RAIL_TRENDING)?.loadState)
    }

    @Test
    fun kidsModeMaturityFilterBlocksMatureTitles() {
        val sample = listOf(
            Media("1", "Wild Earth", null, null, "", 9.0, 2025, "series", 3000L, "G"),
            Media("2", "The Long Road", null, null, "", 7.6, 2022, "movie", 6000L, "PG"),
            Media("3", "City of Shadows", null, null, "", 7.9, 2024, "movie", 6000L, "16+")
        )
        val kidsOnly = MaturityFilter.filterMedia(sample, isKidsMode = true, maxAllowedRating = "G")
        assertEquals(listOf("1"), kidsOnly.map { it.id })

        val standard = MaturityFilter.filterMedia(sample, isKidsMode = false, maxAllowedRating = "18+")
        assertEquals(3, standard.size)
    }

    @Test
    fun allPolishedMicroZonesAreRegisteredInStaticRegistry() {
        val zoneManager = ZoneManager().apply { registerAll(ZoneIds.ALL_STATIC_ZONES) }
        val expected = listOf(
            ZoneIds.DETAIL_SEASONS,
            ZoneIds.DETAIL_RELATED,
            ZoneIds.PLAYER_SKIP_MARKER,
            ZoneIds.PLAYER_UP_NEXT,
            ZoneIds.PLAYER_SCREEN_LOCK,
            ZoneIds.SEARCH_RECENT,
            ZoneIds.SEARCH_GENRE_CHIPS,
            ZoneIds.PROFILE_PIN_DIALOG
        )
        expected.forEach { id ->
            assertTrue("Missing zone registration: ${id.value}", zoneManager.snapshot(id) != null)
        }
    }
}
