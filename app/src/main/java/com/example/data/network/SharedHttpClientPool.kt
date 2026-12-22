package com.example.data.network

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Centralized OkHttp connection & dispatcher pool shared across Jellyfin, Chart Bridge,
 * OpenList, Subtitles, AI, Update Checker, and Coil image loading.
 *
 * OkHttp officially recommends deriving feature-specific clients via `.newBuilder()` so all
 * HTTP traffic reuses one bounded thread pool and HTTP/2 keep-alive connection pool instead
 * of spawning 7+ independent pools and leaking threads/sockets.
 */
object SharedHttpClientPool {

    private val sharedDispatcher = Dispatcher().apply {
        maxRequests = 48
        maxRequestsPerHost = 12
    }

    private val sharedConnectionPool = ConnectionPool(
        maxIdleConnections = 12,
        keepAliveDuration = 5,
        timeUnit = TimeUnit.MINUTES
    )

    val baseClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(sharedDispatcher)
        .connectionPool(sharedConnectionPool)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    val coilClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    fun newClient(
        connectTimeoutSec: Long = 15L,
        readTimeoutSec: Long = 25L,
        writeTimeoutSec: Long = 20L,
        followRedirects: Boolean = true
    ): OkHttpClient = baseClient.newBuilder()
        .connectTimeout(connectTimeoutSec, TimeUnit.SECONDS)
        .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
        .writeTimeout(writeTimeoutSec, TimeUnit.SECONDS)
        .followRedirects(followRedirects)
        .build()

    /**
     * Strips volatile auth query parameters (e.g. Jellyfin `api_key=...`) so Coil memory and
     * disk cache keys remain stable across re-logins and token rotations.
     */
    fun stableImageCacheKey(url: String): String {
        val qIdx = url.indexOf('?')
        if (qIdx < 0) return url
        val base = url.substring(0, qIdx)
        val query = url.substring(qIdx + 1)
        if (query.isBlank()) return base
        val kept = query.split('&').filterNot { pair ->
            val key = pair.substringBefore('=').lowercase()
            key == "api_key" || key == "token" || key == "x-emby-token"
        }
        return if (kept.isEmpty()) base else "$base?${kept.joinToString("&")}"
    }
}
