package com.maimai.favpoc

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.maimai.favpoc.data.LxnsCdn
import com.maimai.favpoc.data.MaiRepository
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit

class MaiApp : Application(), ImageLoaderFactory {
    lateinit var repository: MaiRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = MaiRepository(this)
    }

    override fun newImageLoader(): ImageLoader {
        // Prefer IPv4 before IPv6 so mobile networks with slow IPv6 routes don't stall cover fetches.
        val ipv4FirstDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> =
                Dns.SYSTEM.lookup(hostname).sortedBy { addr ->
                    if (addr is Inet4Address) 0 else 1
                }
        }
        val okHttp = OkHttpClient.Builder()
            .dns(ipv4FirstDns)
            .addInterceptor(LxnsCdn.failoverInterceptor())
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 32
                    maxRequestsPerHost = 6
                },
            )
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(okHttp)
            .respectCacheHeaders(false)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(512L * 1024 * 1024)
                    .build()
            }
            .crossfade(150)
            .build()
    }
}
