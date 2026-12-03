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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.R
import com.nobuzero.stream.presentation.AppDestination
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.AppTokens
import com.nobuzero.stream.ui.theme.NobuzeroTheme

@Composable
fun MobileProfileZone(vm: StreamViewModel) {
    val profileSlice by vm.profileController.slice.collectAsStateWithLifecycle()
    val myListSlice by vm.catalogController.myList.collectAsStateWithLifecycle()
    val cwSlice by vm.homeController.continueWatching.collectAsStateWithLifecycle()
    val settingsSlice by vm.settingsController.slice.collectAsStateWithLifecycle()
    val tokens = NobuzeroTheme.tokens

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.border.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Image(
                    painter = painterResource(if (profileSlice.session.isGuest) R.drawable.avatar_guest else R.drawable.avatar_main),
                    contentDescription = profileSlice.session.displayName,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, tokens.primary.copy(alpha = 0.7f), CircleShape)
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(profileSlice.session.displayName, color = tokens.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(
                        profileSlice.session.planLabel,
                        color = tokens.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(tokens.primary.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                    Text("Device: ${profileSlice.session.deviceName}", color = tokens.textSecondary, fontSize = 11.sp)
                }
            }
        }
        item {
            Text("Switch Profile", color = tokens.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                profileSlice.profiles.forEach { p ->
                    val active = p.id == profileSlice.session.activeProfileId
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) tokens.surfaceFocus else tokens.surface)
                            .border(1.dp, if (active) tokens.borderFocus else tokens.border, RoundedCornerShape(12.dp))
                            .clickable { vm.dispatch(StreamIntent.SwitchProfile(p.id)) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Image(
                            painter = painterResource(if (p.isKids) R.drawable.avatar_kids else R.drawable.avatar_main),
                            contentDescription = p.name,
                            modifier = Modifier.size(24.dp).clip(CircleShape)
                        )
                        Text(p.name, color = tokens.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        item {
            MobileHubRow(tokens, "My List", "${myListSlice.items.size} saved titles") {
                vm.dispatch(StreamIntent.Navigate(AppDestination.MY_LIST))
            }
            MobileHubRow(tokens, "Watch History", "${cwSlice.items.size} recent titles") { }
            MobileHubRow(tokens, "Offline Downloads", if (settingsSlice.settings.downloadWifiOnly) "Wi-Fi Only ON · 0 downloads" else "Any Network · 0 downloads") {
                vm.dispatch(StreamIntent.UpdateSettings { it.copy(downloadWifiOnly = !it.downloadWifiOnly) })
            }
            MobileHubRow(tokens, "Appearance, Home & Player", "Theme, navigation, banner, cards and player controls") {
                vm.dispatch(StreamIntent.Navigate(AppDestination.SETTINGS))
            }
        }
    }
}

@Composable
private fun MobileHubRow(tokens: AppTokens, title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.surface)
            .border(1.dp, tokens.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Text(title, color = tokens.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = tokens.textSecondary, fontSize = 12.sp)
    }
}
