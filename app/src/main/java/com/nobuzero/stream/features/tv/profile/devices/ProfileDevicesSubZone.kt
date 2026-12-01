package com.nobuzero.stream.features.tv.profile.devices

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nobuzero.stream.domain.AccountSession

@Composable
fun ProfileDevicesSubZone(session: AccountSession) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DeviceRow("Current Device", session.deviceName)
        DeviceRow("Sync Adapter", "Local-First (Remote sync activates on cloning API connect)")
    }
}

@Composable
private fun DeviceRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF171C27), RoundedCornerShape(10.dp)).padding(14.dp)) {
        Text(label, color = Color(0xFFB8C7FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(3.dp))
        Text(value, color = Color.White, fontSize = 15.sp)
    }
}
