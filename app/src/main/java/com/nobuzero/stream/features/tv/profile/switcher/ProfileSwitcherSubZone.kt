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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nobuzero.stream.R
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.UserProfile
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.NobuzeroTheme

@Composable
fun ProfileSwitcherSubZone(profiles: List<UserProfile>, activeProfileId: String, vm: StreamViewModel) {
    val tokens = NobuzeroTheme.tokens
    var pinPromptProfile by remember { mutableStateOf<UserProfile?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        profiles.forEach { profile ->
            var focused by remember { mutableStateOf(false) }
            val active = profile.id == activeProfileId
            val hasPin = !profile.pinHash.isNullOrBlank()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.PROFILE_SWITCHER, profile.id))
                    }
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (focused) tokens.surfaceFocus else tokens.surface)
                    .border(1.dp, if (focused || active) tokens.borderFocus else tokens.border, RoundedCornerShape(10.dp))
                    .clickable {
                        if (hasPin && !active) {
                            pinPromptProfile = profile
                            pinInput = ""
                            pinError = null
                        } else {
                            vm.dispatch(StreamIntent.SwitchProfile(profile.id))
                        }
                    }
                    .focusable()
                    .padding(12.dp)
            ) {
                Image(
                    painter = painterResource(if (profile.isKids) R.drawable.avatar_kids else R.drawable.avatar_main),
                    contentDescription = profile.name,
                    modifier = Modifier.size(40.dp).clip(CircleShape)
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        if (active) "●  ${profile.name}" else profile.name,
                        color = tokens.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Maturity: ${profile.maxMaturityRating} · ${if (profile.isKids) "Kids Filter ON" else "Standard"}${if (hasPin) " · PIN Protected" else ""}",
                        color = tokens.textSecondary,
                        fontSize = 12.sp
                    )
                }
                if (!profile.isKids) {
                    Text(
                        text = if (hasPin) "Remove PIN" else "Lock PIN",
                        color = tokens.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(tokens.surfaceElevated)
                            .clickable {
                                if (hasPin) vm.dispatch(StreamIntent.SetProfilePin(profile.id, null))
                                else vm.dispatch(StreamIntent.SetProfilePin(profile.id, "0000"))
                            }
                            .focusable()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }

    pinPromptProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { pinPromptProfile = null },
            title = { Text("Enter 4-Digit PIN for ${target.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter(Char::isDigit).take(4) },
                        placeholder = { Text("Default PIN: 0000") },
                        singleLine = true
                    )
                    pinError?.let { Text(it, color = tokens.danger, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (vm.profileController.verifyPin(target.id, pinInput)) {
                        pinPromptProfile = null
                        vm.dispatch(StreamIntent.SwitchProfile(target.id))
                    } else {
                        pinError = "Incorrect PIN. Try again."
                    }
                }) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { pinPromptProfile = null }) { Text("Cancel") }
            }
        )
    }
}
