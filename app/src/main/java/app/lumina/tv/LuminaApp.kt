package app.lumina.tv

import android.app.Application
import app.lumina.tv.data.AddonClient
import app.lumina.tv.data.LuminaRepository
import app.lumina.tv.data.PhoneBridge
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class LuminaApp : Application(), ImageLoaderFactory {
    lateinit var repository: LuminaRepository
        private set
    lateinit var bridge: PhoneBridge
        private set

    override fun onCreate() {
        super.onCreate()
        repository = LuminaRepository(this, AddonClient(cacheDir))
        repository.start()
        bridge = PhoneBridge(repository, CoroutineScope(SupervisorJob() + Dispatchers.IO))
        bridge.start()
    }

    override fun newImageLoader(): ImageLoader {
        val imageHttp = OkHttpClient.Builder()
            .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 32
                    maxRequestsPerHost = 12
                },
            )
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(imageHttp)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(120L * 1024L * 1024L)
                    .build()
            }
            .allowHardware(true)
            .allowRgb565(true)
            .respectCacheHeaders(false)
            .build()
    }
}
