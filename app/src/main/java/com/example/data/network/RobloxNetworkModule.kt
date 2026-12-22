package com.example.data.network

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.security.RobloxDomainValidator
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Cache
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Configures hardened OkHttp, Retrofit, and Coil image caching optimized for modest devices.
 * - Strips Cookie headers if a request targets any non-roblox.com HTTPS host.
 * - Handles Roblox X-CSRF-Token challenge automatically in memory for authenticated POST calls.
 * - Zero HTTP body/header logging to protect credentials.
 */
object RobloxNetworkModule {

    private const val HTTP_CACHE_BYTES = 24L * 1024L * 1024L // 24 MB
    private const val IMAGE_CACHE_BYTES = 48L * 1024L * 1024L // 48 MB
    private const val USER_AGENT = "RuBlox/0.0.2.1 (Android)"

    private val csrfTokenRef = AtomicReference<String?>(null)
    @Volatile
    private var cookieRotationListener: ((String) -> Unit)? = null

    fun clearCsrfToken() {
        csrfTokenRef.set(null)
    }

    fun setCookieRotationListener(listener: ((String) -> Unit)?) {
        cookieRotationListener = listener
    }

    fun createOkHttpClient(context: Context): OkHttpClient {
        val cacheDir = File(context.applicationContext.cacheDir, "rublox_http_cache")
        return OkHttpClient.Builder()
            .cache(Cache(cacheDir, HTTP_CACHE_BYTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(22, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor { chain ->
                val original = chain.request()
                val isOfficial = original.url.isHttps &&
                    RobloxDomainValidator.isOfficialRobloxHttpsHost(original.url.host)
                val isMutation = original.method.equals("POST", ignoreCase = true) ||
                    original.method.equals("PATCH", ignoreCase = true) ||
                    original.method.equals("DELETE", ignoreCase = true)

                val ua = original.header("User-Agent") ?: USER_AGENT
                val builder = original.newBuilder()
                    .header("User-Agent", ua)
                    .header("Accept", "application/json")

                if (!isOfficial) {
                    builder.removeHeader("Cookie")
                    builder.removeHeader("X-CSRF-TOKEN")
                } else if (isMutation) {
                    csrfTokenRef.get()?.let { token ->
                        builder.header("X-CSRF-TOKEN", token)
                    }
                }

                val response = chain.proceed(builder.build())

                // Respect Roblox dynamic .ROBLOSECURITY rotation via Set-Cookie (May 2026+ change)
                if (isOfficial) {
                    extractRotatedSessionCookie(response.headers("Set-Cookie"))?.let { rotated ->
                        cookieRotationListener?.invoke(rotated)
                    }
                }

                // If Roblox responds with 403 + x-csrf-token header, cache it in memory and retry once
                if (isOfficial && isMutation && response.code == 403) {
                    val freshToken = response.header("x-csrf-token") ?: response.header("X-CSRF-TOKEN")
                    if (!freshToken.isNullOrBlank()) {
                        csrfTokenRef.set(freshToken)
                        response.close()
                        val retryRequest = original.newBuilder()
                            .header("User-Agent", ua)
                            .header("Accept", "application/json")
                            .header("X-CSRF-TOKEN", freshToken)
                            .build()
                        val retryResp = chain.proceed(retryRequest)
                        extractRotatedSessionCookie(retryResp.headers("Set-Cookie"))?.let { rotated ->
                            cookieRotationListener?.invoke(rotated)
                        }
                        return@addInterceptor retryResp
                    }
                }
                response
            }
            .build()
    }

    private fun extractRotatedSessionCookie(setCookieHeaders: List<String>): String? {
        for (header in setCookieHeaders) {
            val trimmed = header.trim()
            if (trimmed.startsWith(".ROBLOSECURITY=")) {
                val rawValue = trimmed.removePrefix(".ROBLOSECURITY=").substringBefore(";").trim()
                if (rawValue.length >= 32) {
                    return RobloxDomainValidator.sanitizeCookieInput(rawValue)
                }
            }
        }
        return null
    }

    /**
     * Separate unauthenticated client strictly for public rbxcdn.com 3D assets (OBJ, MTL, PNG textures).
     * Never attaches cookies or CSRF tokens.
     */
    fun createAssetClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .removeHeader("Cookie")
                    .removeHeader("X-CSRF-TOKEN")
                    .header("User-Agent", USER_AGENT)
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    fun createMoshi(): Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun createApiService(okHttpClient: OkHttpClient, moshi: Moshi = createMoshi()): RobloxApiService {
        return Retrofit.Builder()
            .baseUrl("https://games.roblox.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(RobloxApiService::class.java)
    }

    fun createImageLoader(context: Context): ImageLoader {
        val appContext = context.applicationContext
        val imageClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .removeHeader("Cookie")
                        .header("User-Agent", USER_AGENT)
                        .build(),
                )
            }
            .build()

        return ImageLoader.Builder(appContext)
            .okHttpClient(imageClient)
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizePercent(0.18)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(appContext.cacheDir, "rublox_image_cache"))
                    .maxSizeBytes(IMAGE_CACHE_BYTES)
                    .build()
            }
            .crossfade(180)
            .respectCacheHeaders(true)
            .build()
    }
}
