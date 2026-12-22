package com.example.data.assets

import android.content.Context
import com.example.data.security.RobloxDomainValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Disk cache and in-flight download deduplicator for real Roblox 3D assets (OBJ, MTL, PNG textures, JSON).
 * Optimized for modest devices: capped disk size with oldest-first eviction.
 */
class AssetCacheManager(
    context: Context,
    private val assetClient: OkHttpClient,
) {
    private val cacheDir = File(context.applicationContext.cacheDir, "rublox_3d_assets").apply {
        if (!exists()) mkdirs()
    }
    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun fetchTextByUrl(url: String): String? = withContext(Dispatchers.IO) {
        if (!RobloxDomainValidator.isOfficialAssetDownloadUrl(url)) return@withContext null
        val key = "url_${url.hashCode().toUInt()}"
        val file = downloadAndCache(key, url) ?: return@withContext null
        runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    suspend fun fetchTextByHash(hash: String): String? = withContext(Dispatchers.IO) {
        if (!RobloxDomainValidator.isValidAssetHash(hash)) return@withContext null
        val url = RobloxDomainValidator.buildRbxCdnHashUrl(hash)
        val file = downloadAndCache("h_$hash", url) ?: return@withContext null
        runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    suspend fun fetchFileByHash(hash: String): File? = withContext(Dispatchers.IO) {
        if (!RobloxDomainValidator.isValidAssetHash(hash)) return@withContext null
        val url = RobloxDomainValidator.buildRbxCdnHashUrl(hash)
        downloadAndCache("h_$hash", url)
    }

    suspend fun fetchFileByUrl(url: String): File? = withContext(Dispatchers.IO) {
        if (!RobloxDomainValidator.isOfficialAssetDownloadUrl(url)) return@withContext null
        val key = "img_${url.hashCode().toUInt()}"
        downloadAndCache(key, url)
    }

    suspend fun fetchRawBytesByUrl(url: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!RobloxDomainValidator.isOfficialAssetDownloadUrl(url)) return@withContext null
        val key = "raw_${url.hashCode().toUInt()}"
        val file = downloadAndCache(key, url) ?: return@withContext null
        runCatching { file.readBytes() }.getOrNull()
    }

    suspend fun saveRawBytes(safeKey: String, bytes: ByteArray): File? = withContext(Dispatchers.IO) {
        val sanitized = safeKey.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(80)
        if (sanitized.isBlank() || bytes.isEmpty() || bytes.size > MAX_SINGLE_ASSET_BYTES) return@withContext null
        val mutex = locks.computeIfAbsent(sanitized) { Mutex() }
        mutex.withLock {
            val target = File(cacheDir, sanitized)
            if (!target.canonicalPath.startsWith(cacheDir.canonicalPath + File.separator)) {
                return@withLock null
            }
            try {
                val tmp = File(cacheDir, "$sanitized.tmp")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(target)) {
                    target.writeBytes(bytes)
                    tmp.delete()
                }
                evictIfNeeded()
                target
            } catch (_: Exception) {
                null
            }
        }
    }

    private suspend fun downloadAndCache(safeKey: String, url: String): File? {
        val mutex = locks.computeIfAbsent(safeKey) { Mutex() }
        return mutex.withLock {
            val target = File(cacheDir, safeKey)
            // Strict path confinement check
            if (!target.canonicalPath.startsWith(cacheDir.canonicalPath + File.separator)) {
                return@withLock null
            }
            if (target.exists() && target.length() > 0L) {
                target.setLastModified(System.currentTimeMillis())
                return@withLock target
            }

            try {
                val req = Request.Builder().url(url).get().build()
                assetClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withLock null
                    val body = resp.body ?: return@withLock null
                    val bytes = body.bytes()
                    if (bytes.isEmpty() || bytes.size > MAX_SINGLE_ASSET_BYTES) return@withLock null
                    val tmp = File(cacheDir, "$safeKey.tmp")
                    tmp.writeBytes(bytes)
                    if (!tmp.renameTo(target)) {
                        target.writeBytes(bytes)
                        tmp.delete()
                    }
                    evictIfNeeded()
                    target
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun evictIfNeeded() {
        val files = cacheDir.listFiles()?.filter { !it.name.endsWith(".tmp") } ?: return
        var totalBytes = files.sumOf { it.length() }
        if (totalBytes <= MAX_CACHE_BYTES) return

        val sortedOldestFirst = files.sortedBy { it.lastModified() }
        for (file in sortedOldestFirst) {
            if (totalBytes <= MAX_CACHE_BYTES * 0.75) break
            val size = file.length()
            if (file.delete()) totalBytes -= size
        }
    }

    companion object {
        private const val MAX_CACHE_BYTES = 32L * 1024L * 1024L // 32 MB
        private const val MAX_SINGLE_ASSET_BYTES = 8 * 1024 * 1024 // 8 MB safety guard
    }
}
