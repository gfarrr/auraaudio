package com.example

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.util.AudioCoverFetcher
import com.example.util.AudioCoverKeyer

class AuraApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        val startTime = System.currentTimeMillis()
        Log.d("StartupTiming", "==================================================")
        Log.d("StartupTiming", "[AuraApplication.onCreate] App Process Started at $startTime ms")
        super.onCreate()
        Log.d("StartupTiming", "[AuraApplication.onCreate] App Process Initialized in ${System.currentTimeMillis() - startTime} ms")
        Log.d("StartupTiming", "==================================================")
    }

    override fun newImageLoader(): ImageLoader {
        val loaderStart = System.currentTimeMillis()
        Log.d("StartupTiming", "[AuraApplication.newImageLoader] Initializing Coil ImageLoader asynchronously")
        val loader = ImageLoader.Builder(this)
            .components {
                add(AudioCoverFetcher.Factory(this@AuraApplication))
                add(AudioCoverKeyer())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100 * 1024 * 1024)
                    .build()
            }
            .crossfade(true)
            .build()
        Log.d("StartupTiming", "[AuraApplication.newImageLoader] ImageLoader created in ${System.currentTimeMillis() - loaderStart} ms")
        return loader
    }
}

