package com.nobuzero.stream

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.Coil
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.StreamingScreen
import com.nobuzero.stream.rendering.AppImageLoader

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
            MaterialTheme(colorScheme = darkColorScheme()) {
                val vm: StreamViewModel = viewModel(factory = factory)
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
