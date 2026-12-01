package com.nobuzero.stream.features.tv.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.features.common.ZoneReloadFallback
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel

@Composable
fun TvDetailZone(vm: StreamViewModel, onClose: () -> Unit) {
    val detailSlice by vm.detailController.slice.collectAsStateWithLifecycle()
    val playerSlice by vm.playerControllerZone.slice.collectAsStateWithLifecycle()
    val myListIds by vm.catalogController.myListIds.collectAsStateWithLifecycle()

    val media = detailSlice.selected ?: return
    val playFocusRequester = remember { FocusRequester() }
    LaunchedEffect(media.id) { runCatching { playFocusRequester.requestFocus() } }

    Box(Modifier.fillMaxSize().background(Color(0xF5090B10)).focusGroup()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                var backFocused by remember { mutableStateOf(false) }
                Text(
                    "‹  BACK",
                    color = if (backFocused) Color.White else Color(0xFFB8C7FF),
                    modifier = Modifier
                        .onFocusChanged { backFocused = it.isFocused }
                        .background(if (backFocused) Color(0xFF33456F) else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable(onClick = onClose)
                        .focusable()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            item {
                Text(media.title, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "${media.year ?: "—"}  ·  ${media.type.uppercase()}  ·  ${media.rating?.let { "★ %.1f".format(it) } ?: "Unrated"}",
                    color = Color.LightGray
                )
                Spacer(Modifier.height(8.dp))
                Text(media.overview, color = Color.LightGray)
            }
            item {
                if (detailSlice.loading) CircularProgressIndicator(color = Color(0xFFB8C7FF))
                detailSlice.error?.let { ZoneReloadFallback(it) { vm.dispatch(StreamIntent.RetryZone(ZoneIds.DETAIL_ROOT)) } }
                detailSlice.detail?.genres?.takeIf { it.isNotEmpty() }?.let {
                    Text("Genres: ${it.joinToString(" · ")}", color = Color.LightGray)
                }
            }
            item {
                Row(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { vm.dispatch(StreamIntent.RequestPlayback()) },
                        enabled = !playerSlice.streamLoading,
                        modifier = Modifier.focusRequester(playFocusRequester)
                    ) {
                        Text(if (playerSlice.streamLoading) "Loading…" else "▶  Play")
                    }
                    OutlinedButton(onClick = { vm.dispatch(StreamIntent.ToggleMyList) }) {
                        Text(if (media.id in myListIds) "♥  In My List" else "♡  My List")
                    }
                }
                playerSlice.streamError?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Color(0xFFFF9B9B))
                }
            }
            detailSlice.detail?.seasons?.takeIf { it.isNotEmpty() }?.let { seasons ->
                item {
                    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Episodes (${seasons.first().title})", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(seasons.first().episodes, key = { it.id }) { ep ->
                                var epFocused by remember { mutableStateOf(false) }
                                Column(
                                    Modifier
                                        .width(210.dp)
                                        .onFocusChanged { epFocused = it.isFocused }
                                        .background(if (epFocused) Color(0xFF33456F) else Color(0xFF171C27), RoundedCornerShape(10.dp))
                                        .clickable { vm.dispatch(StreamIntent.RequestPlayback(ep.id)) }
                                        .focusable()
                                        .padding(12.dp)
                                ) {
                                    Text("E${ep.episodeNumber} · ${ep.title}", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text("Play episode", color = Color(0xFFB8C7FF), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
