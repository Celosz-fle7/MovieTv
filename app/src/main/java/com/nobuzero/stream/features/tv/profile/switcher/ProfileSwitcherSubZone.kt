package com.nobuzero.stream.features.tv.profile.switcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nobuzero.stream.R
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.UserProfile
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel

@Composable
fun ProfileSwitcherSubZone(profiles: List<UserProfile>, activeProfileId: String, vm: StreamViewModel) {
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        profiles.forEach { profile ->
            var focused by remember { mutableStateOf(false) }
            val active = profile.id == activeProfileId
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.PROFILE_SWITCHER, profile.id))
                    }
                    .background(if (focused) Color(0xFF33456F) else Color(0xFF1B2334), RoundedCornerShape(10.dp))
                    .border(1.dp, if (focused || active) Color(0xFFB8C7FF) else Color(0xFF2B3854), RoundedCornerShape(10.dp))
                    .clickable { vm.dispatch(StreamIntent.SwitchProfile(profile.id)) }
                    .focusable()
                    .padding(12.dp)
            ) {
                Image(
                    painter = painterResource(if (profile.isKids) R.drawable.avatar_kids else R.drawable.avatar_main),
                    contentDescription = profile.name,
                    modifier = Modifier.size(40.dp).clip(CircleShape)
                )
                Column {
                    Text(if (active) "●  ${profile.name}" else profile.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Maturity: ${profile.maxMaturityRating} · ${if (profile.isKids) "Kids Mode ON" else "Standard"}", color = Color.LightGray, fontSize = 12.sp)
                }
            }
        }
    }
}
