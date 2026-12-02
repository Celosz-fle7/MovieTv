package com.nobuzero.stream.features.mobile.detail

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.nobuzero.stream.R
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.features.common.ZoneReloadFallback
import com.nobuzero.stream.features.common.formatClockMs
import com.nobuzero.stream.features.common.formatDurationBadge
import com.nobuzero.stream.features.tv.detail.related.DetailRelatedSubZone
import com.nobuzero.stream.features.tv.detail.seasons.DetailSeasonTabsSubZone
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.NobuzeroTheme

/**
 * Dedicated Portrait Mobile Detail screen:
 * 16:9 top backdrop + floating close button, full-width primary Play/Smart Resume CTA,
 * horizontal Season chips + vertical episode list, and Related Media rail.
 */
@Composable
fun MobileDetailZone(vm: StreamViewModel, onClose: () -> Unit) {
    val detailSlice by vm.detailController.slice.collectAsStateWithLifecycle()
    val playerSlice by vm.playerControllerZone.slice.collectAsStateWithLifecycle()
    val myListIds by vm.catalogController.myListIds.collectAsStateWithLifecycle()
    val tokens = NobuzeroTheme.tokens
    val context = LocalContext.current

    val media = detailSlice.selected ?: return
    val resume = detailSlice.resumeProgress
    val backdropReq = remember(media.backdropUrl) {
        media.backdropUrl?.takeIf(String::isNotBlank)?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(960, 540)
                .precision(Precision.INEXACT)
                .build()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(tokens.background),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "mobile_detail_backdrop") {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                Image(
                    painter = painterResource(R.drawable.bg_hero_fallback),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (backdropReq != null) {
                    AsyncImage(
                        model = backdropReq,
                        contentDescription = media.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Image(
                    painter = painterResource(R.drawable.bg_hero_scrim),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    Modifier
                        .statusBarsPadding()
                        .padding(14.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(tokens.background.copy(alpha = 0.78f))
                        .border(1.dp, tokens.border, CircleShape)
                        .clickable(onClick = onClose)
                        .align(Alignment.TopStart),
                    contentAlignment = Alignment.Center
                ) {
                    Image(painter = painterResource(R.drawable.ic_player_close), contentDescription = "Close", modifier = Modifier.size(16.dp))
                }
                Column(
                    Modifier.align(Alignment.BottomStart).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(media.title, color = tokens.textPrimary, style = MaterialTheme.typography.headlineMedium)
                    val metaLine = buildList {
                        media.year?.let { add(it.toString()) }
                        add(media.type.uppercase())
                        media.maturityRating?.let { add(it) }
                        media.rating?.let { add("★ %.1f".format(it)) }
                        formatDurationBadge(media.durationSeconds)?.let { add(it) }
                    }.joinToString("  ·  ")
                    Text(metaLine, color = tokens.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        item(key = "mobile_detail_cta") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val hasResume = resume != null && resume.positionMs > 10_000L
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.primary)
                        .clickable(enabled = !playerSlice.streamLoading) {
                            if (hasResume && resume != null) {
                                vm.dispatch(StreamIntent.RequestPlayback(resume.episodeId, resume.positionMs))
                            } else {
                                vm.dispatch(StreamIntent.RequestPlayback())
                            }
                        }
                        .padding(vertical = 13.dp)
                ) {
                    Image(painter = painterResource(R.drawable.ic_player_play), contentDescription = "Play", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            playerSlice.streamLoading -> "Loading…"
                            hasResume && resume != null -> "Resume · ${formatClockMs(resume.positionMs)}"
                            else -> "Play Now"
                        },
                        color = tokens.onPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tokens.surface)
                            .border(1.dp, tokens.border, RoundedCornerShape(10.dp))
                            .clickable { vm.dispatch(StreamIntent.ToggleMyList) }
                            .padding(vertical = 10.dp)
                    ) {
                        Image(painter = painterResource(R.drawable.ic_nav_mylist), contentDescription = "My List", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (media.id in myListIds) "In My List" else "My List", color = tokens.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (hasResume && resume != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(tokens.surface)
                                .border(1.dp, tokens.border, RoundedCornerShape(10.dp))
                                .clickable(enabled = !playerSlice.streamLoading) {
                                    vm.dispatch(StreamIntent.RequestPlayback(resume.episodeId, 0L))
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            Image(painter = painterResource(R.drawable.ic_action_reload), contentDescription = "Start Over", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Start Over", color = tokens.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                playerSlice.streamError?.let { Text(it, color = tokens.danger, fontSize = 12.sp) }
                if (detailSlice.loading) CircularProgressIndicator(color = tokens.primary, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                detailSlice.error?.let { ZoneReloadFallback(it) { vm.dispatch(StreamIntent.RetryZone(ZoneIds.DETAIL_ROOT)) } }

                detailSlice.detail?.genres?.takeIf { it.isNotEmpty() }?.let { genres ->
                    Text(genres.joinToString("  ·  "), color = tokens.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(media.overview, color = tokens.textSecondary, style = MaterialTheme.typography.bodyMedium)
            }
        }

        detailSlice.detail?.seasons?.takeIf { it.isNotEmpty() }?.let { seasons ->
            item(key = "mobile_detail_seasons") {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    DetailSeasonTabsSubZone(
                        seasons = seasons,
                        selectedSeasonIndex = detailSlice.selectedSeasonIndex,
                        vm = vm,
                        verticalEpisodes = true
                    )
                }
            }
        }

        detailSlice.detail?.related?.takeIf { it.isNotEmpty() }?.let { related ->
            item(key = "mobile_detail_related") {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    DetailRelatedSubZone(related = related, vm = vm, cardWidth = 138.dp)
                }
            }
        }
    }
}
