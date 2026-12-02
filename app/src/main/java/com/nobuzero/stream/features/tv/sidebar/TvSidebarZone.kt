package com.nobuzero.stream.features.tv.sidebar

import androidx.annotation.DrawableRes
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
import com.nobuzero.stream.presentation.AppDestination
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.NobuzeroTheme

private data class SidebarEntry(
    val dest: AppDestination,
    val label: String,
    @DrawableRes val iconRes: Int
)

@Composable
fun TvSidebarZone(
    selectedDestination: AppDestination,
    session: AccountSession,
    vm: StreamViewModel
) {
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
            .width(204.dp)
            .fillMaxHeight()
            .border(1.dp, tokens.border)
            .padding(20.dp)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("NOBUZERO", color = tokens.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(tokens.surface, RoundedCornerShape(10.dp))
                .border(1.dp, tokens.border, RoundedCornerShape(10.dp))
                .clickable { vm.dispatch(StreamIntent.Navigate(AppDestination.PROFILE)) }
                .focusable()
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Image(
                painter = painterResource(if (session.isGuest) R.drawable.avatar_guest else R.drawable.avatar_main),
                contentDescription = session.displayName,
                modifier = Modifier.size(24.dp).clip(CircleShape)
            )
            Text(session.displayName, color = tokens.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(4.dp))
        items.forEach { entry ->
            var focused by remember { mutableStateOf(false) }
            val active = selectedDestination == entry.dest
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.NAV_TV_SIDEBAR, entry.label))
                    }
                    .background(if (focused || active) tokens.surfaceFocus else Color.Transparent, RoundedCornerShape(10.dp))
                    .border(
                        width = if (focused) 1.5.dp else 0.dp,
                        color = if (focused) tokens.borderFocus else Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { vm.dispatch(StreamIntent.Navigate(entry.dest)) }
                    .focusable()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Image(
                    painter = painterResource(entry.iconRes),
                    contentDescription = entry.label,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    entry.label,
                    color = if (focused || active) tokens.textPrimary else tokens.textSecondary,
                    fontSize = 16.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}
