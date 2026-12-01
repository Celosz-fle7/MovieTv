package com.nobuzero.stream.features.tv.profile.identity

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
import com.nobuzero.stream.domain.AccountSession
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel

@Composable
fun AccountIdentitySubZone(session: AccountSession, vm: StreamViewModel) {
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF171C27), RoundedCornerShape(12.dp))
                .border(1.dp, Color(0xFF26324A), RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            Image(
                painter = painterResource(if (session.isGuest) R.drawable.avatar_guest else R.drawable.avatar_main),
                contentDescription = session.displayName,
                modifier = Modifier.size(56.dp).clip(CircleShape)
            )
            Column {
                Text(session.displayName, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("${session.planLabel} · ${session.deviceName}", color = Color(0xFFB8C7FF), fontSize = 13.sp)
            }
        }
        IdentityAction("Sign In via TV QR Code", "Ready for cloning provider auth contract", "qr_signin", vm) { }
        IdentityAction("Reset to Guest Session", "Switch back to local guest profile", "sign_out", vm) {
            vm.dispatch(StreamIntent.SignOutProfile)
        }
    }
}

@Composable
private fun IdentityAction(title: String, subtitle: String, key: String, vm: StreamViewModel, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.PROFILE_IDENTITY, key))
            }
            .background(if (focused) Color(0xFF33456F) else Color(0xFF1B2334), RoundedCornerShape(10.dp))
            .border(1.dp, if (focused) Color(0xFFB8C7FF) else Color(0xFF2B3854), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .focusable()
            .padding(14.dp)
    ) {
        Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = Color.LightGray, fontSize = 12.sp)
    }
}
