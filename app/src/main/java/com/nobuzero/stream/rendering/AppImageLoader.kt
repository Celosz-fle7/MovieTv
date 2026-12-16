package com.nobuzero.stream.rendering

import android.app.ActivityManager
import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.nobuzero.stream.data.newtv.NewTvProvider
import java.io.File

/**
 * Low-RAM-aware Coil ImageLoader factory and request builder.
 * Automatically attaches NewTV Referer & User-Agent headers for `imgcdn.kim` assets.
 */
object AppImageLoader {
    fun create(context: Context, isTv: Boolean): ImageLoader {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice == true
        val memPercent = when {
            isLowRam -> 0.12
            isTv -> 0.16
            else -> 0.20
        }
        val diskBytes = if (isLowRam || isTv) 50L * 1024 * 1024 else 100L * 1024 * 1024

        return ImageLoader.Builder(appContext)
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizePercent(memPercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(appContext.cacheDir, "nobuzero_poster_cache"))
                    .maxSizeBytes(diskBytes)
                    .build()
            }
            .allowRgb565(isLowRam || isTv)
            .crossfade(if (isLowRam) 0 else 150)
            .respectCacheHeaders(false)
            .networkCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    fun buildRequest(
        context: Context,
        url: String?,
        width: Int? = null,
        height: Int? = null,
        crossfade: Boolean = false
    ): ImageRequest? {
        val clean = url?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return ImageRequest.Builder(context)
            .data(clean)
            .apply {
                if (width != null && height != null) {
                    size(width, height)
                    precision(Precision.INEXACT)
                }
                if (crossfade) crossfade(true)
                if (clean.contains("imgcdn.kim", ignoreCase = true)) {
                    addHeader("Referer", NewTvProvider.DEFAULT_MEDIA_REFERER)
                    addHeader("User-Agent", NewTvProvider.USER_AGENT)
                }
            }
            .build()
    }
}
