package com.nobuzero.stream.features.mobile.detail

import androidx.compose.runtime.Composable
import com.nobuzero.stream.features.tv.detail.TvDetailZone
import com.nobuzero.stream.presentation.StreamViewModel

@Composable
fun MobileDetailZone(vm: StreamViewModel, onClose: () -> Unit) {
    TvDetailZone(vm = vm, onClose = onClose)
}
