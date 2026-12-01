package com.nobuzero.stream.features.tv.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.features.tv.profile.devices.ProfileDevicesSubZone
import com.nobuzero.stream.features.tv.profile.history.ProfileHistorySubZone
import com.nobuzero.stream.features.tv.profile.identity.AccountIdentitySubZone
import com.nobuzero.stream.features.tv.profile.mylist.ProfileMyListSubZone
import com.nobuzero.stream.features.tv.profile.switcher.ProfileSwitcherSubZone
import com.nobuzero.stream.presentation.StreamViewModel

private enum class TvProfileSubZone(val label: String) {
    IDENTITY("Account & Sign-In"),
    SWITCHER("Profiles & Kids Lock"),
    MY_LIST("My List"),
    HISTORY("Watch History"),
    DEVICES("Devices & Sessions")
}

@Composable
fun TvProfileZone(vm: StreamViewModel) {
    val profileSlice by vm.profileController.slice.collectAsStateWithLifecycle()
    val myListSlice by vm.catalogController.myList.collectAsStateWithLifecycle()
    val cwSlice by vm.homeController.continueWatching.collectAsStateWithLifecycle()

    var activeSubZone by remember { mutableStateOf(TvProfileSubZone.IDENTITY) }

    Row(Modifier.fillMaxSize().padding(30.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(Modifier.width(230.dp).fillMaxHeight().focusGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Profile", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            TvProfileSubZone.entries.forEach { sub ->
                var focused by remember { mutableStateOf(false) }
                val selected = activeSubZone == sub
                Text(
                    sub.label,
                    color = if (focused || selected) Color.White else Color.LightGray,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged {
                            focused = it.isFocused
                            if (it.isFocused) activeSubZone = sub
                        }
                        .background(if (focused || selected) Color(0xFF33456F) else Color(0xFF171C27), RoundedCornerShape(10.dp))
                        .clickable { activeSubZone = sub }
                        .focusable()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }
        }

        LazyColumn(Modifier.weight(1f).fillMaxHeight().focusGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                when (activeSubZone) {
                    TvProfileSubZone.IDENTITY -> AccountIdentitySubZone(profileSlice.session, vm)
                    TvProfileSubZone.SWITCHER -> ProfileSwitcherSubZone(profileSlice.profiles, profileSlice.session.activeProfileId, vm)
                    TvProfileSubZone.MY_LIST -> ProfileMyListSubZone(myListSlice.items, vm)
                    TvProfileSubZone.HISTORY -> ProfileHistorySubZone(cwSlice.items, vm)
                    TvProfileSubZone.DEVICES -> ProfileDevicesSubZone(profileSlice.session)
                }
            }
        }
    }
}
