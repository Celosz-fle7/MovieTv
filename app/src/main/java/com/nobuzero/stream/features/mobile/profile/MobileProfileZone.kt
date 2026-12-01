package com.nobuzero.stream.features.mobile.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.R
import com.nobuzero.stream.presentation.AppDestination
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel

@Composable
fun MobileProfileZone(vm: StreamViewModel) {
    val profileSlice by vm.profileController.slice.collectAsStateWithLifecycle()
    val myListSlice by vm.catalogController.myList.collectAsStateWithLifecycle()
    val cwSlice by vm.homeController.continueWatching.collectAsStateWithLifecycle()
    val settingsSlice by vm.settingsController.slice.collectAsStateWithLifecycle()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1B2334), RoundedCornerShape(14.dp))
                    .border(1.dp, Color(0xFF2B3A59), RoundedCornerShape(14.dp))
                    .padding(16.dp)
            ) {
                Image(
                    painter = painterResource(if (profileSlice.session.isGuest) R.drawable.avatar_guest else R.drawable.avatar_main),
                    contentDescription = profileSlice.session.displayName,
                    modifier = Modifier.size(54.dp).clip(CircleShape)
                )
                Column {
                    Text(profileSlice.session.displayName, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(profileSlice.session.planLabel, color = Color(0xFFB8C7FF), fontSize = 13.sp)
                    Text("Device: ${profileSlice.session.deviceName}", color = Color.LightGray, fontSize = 12.sp)
                }
            }
        }
        item {
            Text("Switch Profile", color = Color(0xFFB8C7FF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                profileSlice.profiles.forEach { p ->
                    val active = p.id == profileSlice.session.activeProfileId
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .background(if (active) Color(0xFF33456F) else Color(0xFF171C27), RoundedCornerShape(10.dp))
                            .border(1.dp, if (active) Color(0xFFB8C7FF) else Color(0xFF26324A), RoundedCornerShape(10.dp))
                            .clickable { vm.dispatch(StreamIntent.SwitchProfile(p.id)) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Image(
                            painter = painterResource(if (p.isKids) R.drawable.avatar_kids else R.drawable.avatar_main),
                            contentDescription = p.name,
                            modifier = Modifier.size(24.dp).clip(CircleShape)
                        )
                        Text(p.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        item {
            MobileHubRow("My List", "${myListSlice.items.size} saved titles") {
                vm.dispatch(StreamIntent.Navigate(AppDestination.MY_LIST))
            }
            MobileHubRow("Watch History", "${cwSlice.items.size} recent titles") { }
            MobileHubRow("Offline Downloads", if (settingsSlice.settings.downloadWifiOnly) "Wi-Fi Only ON · 0 downloads" else "Any Network · 0 downloads") {
                vm.dispatch(StreamIntent.UpdateSettings { it.copy(downloadWifiOnly = !it.downloadWifiOnly) })
            }
            MobileHubRow("App Settings", "Playback, Codec, Subtitles, Network & Cache") {
                vm.dispatch(StreamIntent.Navigate(AppDestination.SETTINGS))
            }
        }
    }
}

@Composable
private fun MobileHubRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .background(Color(0xFF171C27), RoundedCornerShape(10.dp))
            .border(1.dp, Color(0xFF26324A), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = Color.LightGray, fontSize = 12.sp)
    }
}
