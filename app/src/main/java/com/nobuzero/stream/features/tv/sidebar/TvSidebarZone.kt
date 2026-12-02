package com.nobuzero.stream.features.tv.sidebar

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.R
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.AccountSession
import com.nobuzero.stream.presentation.AppDestination
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.NobuzeroTheme

private data class SidebarEntry(
    val dest: AppDestination,
    val label: String,
    @DrawableRes val iconRes: Int
)

/**
 * Collapsible Android TV navigation rail:
 * shrinks to a sleek 72dp icon rail when focus is in content zones,
 * and smoothly expands to 208dp when D-Pad focus enters the sidebar.
 */
@Composable
fun TvSidebarZone(
    selectedDestination: AppDestination,
    session: AccountSession,
    vm: StreamViewModel
) {
    val profileSlice by vm.profileController.slice.collectAsStateWithLifecycle()
    val activeProfile = profileSlice.profiles.firstOrNull { it.id == session.activeProfileId }
    val isKids = activeProfile?.isKids == true

    var sidebarHasFocus by remember { mutableStateOf(false) }
    val railWidth by animateDpAsState(
        targetValue = if (sidebarHasFocus) 208.dp else 72.dp,
        animationSpec = tween(durationMillis = 160),
        label = "tvSidebarWidth"
    )
    val expanded = sidebarHasFocus

    val items = listOf(
        SidebarEntry(AppDestination.HOME, "Home", R.drawable.ic_nav_home),
        SidebarEntry(AppDestination.MOVIES, "Movies", R.drawable.ic_nav_movies),
        SidebarEntry(AppDestination.SERIES, "Series", R.drawable.ic_nav_series),
        SidebarEntry(AppDestination.SEARCH, "Search", R.drawable.ic_nav_search),
        SidebarEntry(AppDestination.MY_LIST, "My List", R.drawable.ic_nav_mylist),
        SidebarEntry(AppDestination.PROFILE, "Profile", R.drawable.ic_nav_profile),
        SidebarEntry(AppDestination.SETTINGS, "Settings", R.drawable.ic_nav_settings)
    )
    val tokens = NobuzeroTheme.tokens

    Column(
        Modifier
            .width(railWidth)
            .fillMaxHeight()
            .background(tokens.surface.copy(alpha = 0.65f))
            .border(1.dp, tokens.border.copy(alpha = 0.6f))
            .onFocusChanged { sidebarHasFocus = it.hasFocus }
            .padding(horizontal = if (expanded) 16.dp else 12.dp, vertical = 20.dp)
            .focusGroup(),
        horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (expanded) "NOBUZERO" else "NZ",
            color = tokens.primary,
            fontWeight = FontWeight.ExtraBold,
            fontSize = if (expanded) 18.sp else 16.sp,
            letterSpacing = 1.2.sp,
            maxLines = 1
        )

        var profileFocused by remember { mutableStateOf(false) }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.spacedBy(8.dp) else Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged {
                    profileFocused = it.isFocused
                    if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.TV_SIDEBAR_PROFILE, session.activeProfileId))
                }
                .clip(RoundedCornerShape(10.dp))
                .background(if (profileFocused) tokens.surfaceFocus else tokens.surface)
                .border(
                    width = if (profileFocused) 1.5.dp else 1.dp,
                    color = if (profileFocused) tokens.borderFocus else tokens.border,
                    shape = RoundedCornerShape(10.dp)
                )
                .clickable { vm.dispatch(StreamIntent.Navigate(AppDestination.PROFILE)) }
                .focusable()
                .padding(horizontal = if (expanded) 10.dp else 6.dp, vertical = 7.dp)
        ) {
            val avatarRes = when {
                isKids -> R.drawable.avatar_kids
                session.isGuest -> R.drawable.avatar_guest
                else -> R.drawable.avatar_main
            }
            Image(
                painter = painterResource(avatarRes),
                contentDescription = session.displayName,
                modifier = Modifier.size(26.dp).clip(CircleShape)
            )
            if (expanded) {
                Column(Modifier.weight(1f)) {
                    Text(
                        session.displayName,
                        color = tokens.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isKids) {
                        Text("KIDS", color = tokens.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        items.forEach { entry ->
            var focused by remember { mutableStateOf(false) }
            val active = selectedDestination == entry.dest
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (expanded) Arrangement.spacedBy(12.dp) else Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.NAV_TV_SIDEBAR, entry.label))
                    }
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            focused -> tokens.surfaceFocus
                            active -> tokens.primary.copy(alpha = 0.16f)
                            else -> Color.Transparent
                        }
                    )
                    .border(
                        width = if (focused) 1.5.dp else if (active) 1.dp else 0.dp,
                        color = when {
                            focused -> tokens.borderFocus
                            active -> tokens.primary.copy(alpha = 0.45f)
                            else -> Color.Transparent
                        },
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { vm.dispatch(StreamIntent.Navigate(entry.dest)) }
                    .focusable()
                    .padding(horizontal = if (expanded) 12.dp else 8.dp, vertical = 10.dp)
            ) {
                Image(
                    painter = painterResource(entry.iconRes),
                    contentDescription = entry.label,
                    modifier = Modifier.size(20.dp)
                )
                if (expanded) {
                    Text(
                        entry.label,
                        color = if (focused || active) tokens.textPrimary else tokens.textSecondary,
                        fontSize = 15.sp,
                        fontWeight = if (active || focused) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
