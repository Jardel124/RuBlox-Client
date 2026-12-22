package com.example.data.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object UpdateConfig {
    const val CURRENT_VERSION = "0.0.2.1"
    /**
     * Configure here when the official RuBlox GitHub repository is defined,
     * e.g. "owner/repo". Left blank until defined so no fake releases are invented.
     * Users can also enter their repository in Perfil → Atualizações.
     */
    const val DEFAULT_GITHUB_REPO = ""
    const val MAX_APK_BYTES = 160L * 1024L * 1024L
}

@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
    @Json(name = "tag_name") val tagName: String? = null,
    val name: String? = null,
    val body: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null,
    val draft: Boolean? = null,
    val prerelease: Boolean? = null,
    val assets: List<GitHubReleaseAssetDto>? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubReleaseAssetDto(
    val name: String? = null,
    val size: Long? = null,
    @Json(name = "browser_download_url") val browserDownloadUrl: String? = null,
    val digest: String? = null, // e.g. "sha256:abc123..."
)

data class AvailableUpdate(
    val versionTag: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val expectedSha256: String?,
    val sha256AssetUrl: String?,
)

sealed interface UpdateCheckResult {
    data object RepoNotConfigured : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class UpdateAvailable(val update: AvailableUpdate) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

data class UpdateDownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val percent: Int,
)

sealed interface UpdateInstallResult {
    data class ReadyToInstall(val apkFile: File, val sha256Verified: Boolean, val sha256Hex: String) : UpdateInstallResult
    data class Error(val message: String) : UpdateInstallResult
}

object UpdateVersionComparator {
    private val NON_DIGIT_OR_DOT = Regex("[^0-9.]")

    /** Parses strings like "v0.0.2.1", "0.0.2.1-debug", "1.2" into numeric segments. */
    fun parseParts(version: String): List<Int> {
        val cleaned = version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
            .replace(NON_DIGIT_OR_DOT, "")
        if (cleaned.isBlank()) return listOf(0)
        return cleaned.split(".").map { it.toIntOrNull() ?: 0 }.ifEmpty { listOf(0) }
    }

    /** Returns > 0 if candidate is newer than installed, 0 if equal, < 0 if older. */
    fun compare(candidate: String, installed: String): Int {
        val a = parseParts(candidate)
        val b = parseParts(installed)
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    fun isNewer(candidate: String, installed: String): Boolean = compare(candidate, installed) > 0

    fun isValidRepoSlug(slug: String): Boolean {
        val parts = slug.trim().split("/")
        if (parts.size != 2) return false
        val valid = Regex("^[A-Za-z0-9._-]+$")
        return parts[0].matches(valid) && parts[1].matches(valid)
    }
}

class GitHubUpdateRepository(private val context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("rublox_updater_prefs", Context.MODE_PRIVATE)
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val releaseAdapter = moshi.adapter(GitHubReleaseDto::class.java)

    // Isolated unauthenticated HTTPS-only client (never attaches Roblox cookies)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()

    fun getConfiguredRepo(): String {
        val saved = prefs.getString(KEY_REPO_SLUG, "").orEmpty().trim()
        return saved.ifBlank { UpdateConfig.DEFAULT_GITHUB_REPO }
    }

    fun setConfiguredRepo(slug: String): Boolean {
        val clean = slug.trim().removePrefix("https://github.com/").removeSuffix("/").removeSuffix(".git")
        if (clean.isEmpty()) {
            prefs.edit().remove(KEY_REPO_SLUG).apply()
            return true
        }
        if (!UpdateVersionComparator.isValidRepoSlug(clean)) return false
        prefs.edit().putString(KEY_REPO_SLUG, clean).apply()
        return true
    }

    fun getDismissedVersion(): String? = prefs.getString(KEY_DISMISSED_VERSION, null)

    fun dismissVersion(tag: String) {
        prefs.edit().putString(KEY_DISMISSED_VERSION, tag).apply()
    }

    suspend fun checkForUpdates(
        installedVersion: String = UpdateConfig.CURRENT_VERSION,
        repoOverride: String? = null,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val repo = (repoOverride ?: getConfiguredRepo()).trim()
        if (repo.isBlank()) {
            return@withContext UpdateCheckResult.RepoNotConfigured
        }
        if (!UpdateVersionComparator.isValidRepoSlug(repo)) {
            return@withContext UpdateCheckResult.Error("Repositório GitHub inválido. Use o formato usuario/repositorio.")
        }

        val url = "https://api.github.com/repos/$repo/releases/latest"
        try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "RuBlox/$installedVersion (Android)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    return@withContext UpdateCheckResult.Error("Nenhuma release encontrada em github.com/$repo.")
                }
                if (!resp.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("Falha ao consultar GitHub Releases (HTTP ${resp.code}).")
                }
                val json = resp.body?.string().orEmpty()
                val dto = releaseAdapter.fromJson(json)
                    ?: return@withContext UpdateCheckResult.Error("Resposta de release inválida.")
                parseReleaseCheckResult(dto, installedVersion)
            }
        } catch (_: IOException) {
            UpdateCheckResult.Error("Sem conexão para verificar atualizações.")
        } catch (_: Exception) {
            UpdateCheckResult.Error("Erro ao interpretar informações da release.")
        }
    }

    internal fun parseReleaseCheckResult(
        dto: GitHubReleaseDto,
        installedVersion: String,
    ): UpdateCheckResult {
        if (dto.draft == true) {
            return UpdateCheckResult.UpToDate(installedVersion)
        }
        val tag = dto.tagName?.trim().orEmpty()
        if (tag.isBlank()) {
            return UpdateCheckResult.Error("A última release não possui tag de versão.")
        }
        if (!UpdateVersionComparator.isNewer(tag, installedVersion)) {
            return UpdateCheckResult.UpToDate(installedVersion)
        }
        val assets = dto.assets.orEmpty()
        val apkAsset = assets.firstOrNull { a ->
            a.name.orEmpty().lowercase().endsWith(".apk") &&
                a.browserDownloadUrl.orEmpty().startsWith("https://")
        } ?: return UpdateCheckResult.Error("Nova versão $tag encontrada, mas sem arquivo APK anexado.")

        val digestSha = apkAsset.digest
            ?.takeIf { it.startsWith("sha256:", ignoreCase = true) }
            ?.substringAfter(":")
            ?.trim()
            ?.lowercase()
            ?.takeIf { it.length == 64 }

        val shaAssetUrl = assets.firstOrNull { a ->
            val n = a.name.orEmpty().lowercase()
            (n.endsWith(".sha256") || n.endsWith(".sha256sum")) &&
                a.browserDownloadUrl.orEmpty().startsWith("https://")
        }?.browserDownloadUrl

        return UpdateCheckResult.UpdateAvailable(
            AvailableUpdate(
                versionTag = tag,
                title = dto.name?.takeIf { it.isNotBlank() } ?: "RuBlox $tag",
                releaseNotes = dto.body.orEmpty().trim(),
                htmlUrl = dto.htmlUrl.orEmpty(),
                apkName = apkAsset.name.orEmpty(),
                apkDownloadUrl = apkAsset.browserDownloadUrl.orEmpty(),
                apkSizeBytes = apkAsset.size ?: 0L,
                expectedSha256 = digestSha,
                sha256AssetUrl = shaAssetUrl,
            )
        )
    }

    suspend fun downloadAndVerifyUpdate(
        update: AvailableUpdate,
        onProgress: (UpdateDownloadProgress) -> Unit,
    ): UpdateInstallResult = withContext(Dispatchers.IO) {
        if (!update.apkDownloadUrl.startsWith("https://")) {
            return@withContext UpdateInstallResult.Error("URL de download insegura (não HTTPS).")
        }
        val updatesDir = File(context.applicationContext.cacheDir, "updates").apply { mkdirs() }
        // Clean previous partial/old downloads safely
        updatesDir.listFiles()?.forEach { runCatching { it.delete() } }

        val safeFileName = update.apkName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "rublox-update.apk" }
        val targetFile = File(updatesDir, safeFileName)
        if (!targetFile.canonicalPath.startsWith(updatesDir.canonicalPath)) {
            return@withContext UpdateInstallResult.Error("Nome de arquivo inválido.")
        }

        try {
            // Optional companion .sha256 fetch if GitHub asset.digest wasn't present
            val expectedHash = update.expectedSha256 ?: update.sha256AssetUrl?.let { fetchExpectedSha256(it) }

            val req = Request.Builder()
                .url(update.apkDownloadUrl)
                .header("User-Agent", "RuBlox/${UpdateConfig.CURRENT_VERSION} (Android)")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext UpdateInstallResult.Error("Falha no download da atualização (HTTP ${resp.code}).")
                }
                val body = resp.body ?: return@withContext UpdateInstallResult.Error("Corpo de download vazio.")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: update.apkSizeBytes
                if (totalBytes > UpdateConfig.MAX_APK_BYTES) {
                    return@withContext UpdateInstallResult.Error("Arquivo APK excede o limite de segurança.")
                }

                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            downloaded += read
                            if (downloaded > UpdateConfig.MAX_APK_BYTES) {
                                throw IOException("APK exceeded max limit")
                            }
                            output.write(buffer, 0, read)
                            val pct = if (totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                -1
                            }
                            onProgress(UpdateDownloadProgress(downloaded, totalBytes, pct))
                        }
                        output.flush()
                    }
                }
            }

            // Compute SHA-256 of downloaded APK and strictly require integrity verification
            if (expectedHash.isNullOrBlank()) {
                targetFile.delete()
                return@withContext UpdateInstallResult.Error(
                    "Esta release não fornece hash SHA-256 para verificação. Por segurança, o arquivo não foi executado."
                )
            }
            val actualHash = computeSha256(targetFile)
            if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                targetFile.delete()
                return@withContext UpdateInstallResult.Error(
                    "Falha na verificação de integridade SHA-256. O arquivo foi descartado por segurança."
                )
            }
            val verified = true

            // Validate Android APK structure & matching packageName (platform compatibility)
            if (!isCompatibleApk(targetFile)) {
                targetFile.delete()
                return@withContext UpdateInstallResult.Error(
                    "O arquivo baixado não é um APK compatível com este RuBlox."
                )
            }

            UpdateInstallResult.ReadyToInstall(
                apkFile = targetFile,
                sha256Verified = verified,
                sha256Hex = actualHash,
            )
        } catch (_: IOException) {
            targetFile.delete()
            UpdateInstallResult.Error("Falha de rede durante o download. Sua versão atual foi mantida.")
        } catch (_: Exception) {
            targetFile.delete()
            UpdateInstallResult.Error("Erro ao preparar a atualização. Sua versão atual foi mantida.")
        }
    }

    private fun fetchExpectedSha256(url: String): String? {
        if (!url.startsWith("https://")) return null
        return runCatching {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val text = resp.body?.string().orEmpty().trim()
                val match = Regex("[a-fA-F0-9]{64}").find(text)
                match?.value?.lowercase()
            }
        }.getOrNull()
    }

    private fun isCompatibleApk(apkFile: File): Boolean {
        val pm = context.packageManager
        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
        } ?: return false
        return archiveInfo.packageName == context.packageName
    }

    fun launchSystemInstaller(apkFile: File): Boolean {
        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    companion object {
        private const val KEY_REPO_SLUG = "github_repo_slug"
        private const val KEY_DISMISSED_VERSION = "dismissed_version_tag"

        fun computeSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
