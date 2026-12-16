package com.nobuzero.stream

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.Coil
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.StreamingScreen
import com.nobuzero.stream.rendering.AppImageLoader
import com.nobuzero.stream.ui.theme.NobuzeroTheme

class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val isTv = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            (getSystemService(Context.UI_MODE_SERVICE) as UiModeManager)
                .currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION

        Coil.setImageLoader(AppImageLoader.create(this, isTv = isTv))

        container = AppContainer(this)
        val factory = StreamViewModel.Factory(
            repository = container.streamingRepository,
            newTvProvider = container.newTvProvider,
            libraryRepository = container.userLibraryRepository,
            profileRepository = container.profileRepository,
            preferencesRepository = container.appPreferencesRepository,
            memoryCache = container.memoryCache,
            decoderCapabilityManager = container.decoderCapabilityManager,
            zoneManager = container.zoneManager,
            focusManager = container.focusManager,
            backManager = container.backManager
        )

        setContent {
            val vm: StreamViewModel = viewModel(factory = factory)
            val settingsSlice by vm.settingsController.slice.collectAsStateWithLifecycle()
            NobuzeroTheme(theme = settingsSlice.settings.theme) {
                StreamingScreen(
                    viewModel = vm,
                    isTv = isTv,
                    playerController = container.playerController,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    override fun onStop() {
        if (::container.isInitialized) {
            container.playerController.pauseAndSnapshotPosition()
        }
        super.onStop()
    }

    override fun onDestroy() {
        if (::container.isInitialized) {
            container.playerController.release()
        }
        super.onDestroy()
    }
}
