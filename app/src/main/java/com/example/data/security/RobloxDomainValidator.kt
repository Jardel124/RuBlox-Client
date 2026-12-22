package com.example.data.security

import android.net.Uri
import android.webkit.CookieManager

/**
 * Security guards for Roblox domains, rbxcdn 3D assets, cookie sanitization, and WebView navigation.
 * Ensures session credentials are never attached to third-party origins or injected with CRLF.
 */
object RobloxDomainValidator {

    private val allowedWebViewSuffixes = listOf(
        "roblox.com",
        "rbxcdn.com",
        "arkoselabs.com",
        "funcaptcha.com",
        "hcaptcha.com",
        "recaptcha.net",
        "gstatic.com",
    )

    fun isOfficialRobloxHttpsHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val normalized = host.lowercase()
        return normalized == "roblox.com" || normalized.endsWith(".roblox.com")
    }

    fun isOfficialRbxCdnHttpsUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = try {
            Uri.parse(url)
        } catch (_: Exception) {
            return false
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return host == "rbxcdn.com" || host.endsWith(".rbxcdn.com")
    }

    fun isOfficialAssetDownloadUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = try {
            Uri.parse(url)
        } catch (_: Exception) {
            return false
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return host == "rbxcdn.com" || host.endsWith(".rbxcdn.com") ||
            host == "roblox.com" || host.endsWith(".roblox.com")
    }

    fun isValidAssetHash(hash: String?): Boolean {
        if (hash.isNullOrBlank()) return false
        return hash.length in 16..80 && hash.all { it.isLetterOrDigit() || it == '-' || it == '_' }
    }

    fun isAllowedWebViewUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = try {
            Uri.parse(url)
        } catch (_: Exception) {
            return false
        }
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme == "about" && url == "about:blank") return true
        if (scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        return allowedWebViewSuffixes.any { suffix ->
            host == suffix || host.endsWith(".$suffix")
        }
    }

    /**
     * Normalizes a user-supplied .ROBLOSECURITY cookie value and rejects control characters
     * to prevent HTTP header injection.
     */
    fun sanitizeCookieInput(rawInput: String): String? {
        var cleaned = rawInput.trim()
        if (cleaned.startsWith(".ROBLOSECURITY=", ignoreCase = true)) {
            cleaned = cleaned.substringAfter("=")
        }
        cleaned = cleaned.trim().trim('"', '\'')
        cleaned = cleaned.substringBefore(";").trim()
        if (cleaned.length < 20) return null
        if (cleaned.any { it.code < 0x21 || it.code > 0x7E }) return null
        return cleaned
    }

    /**
     * Reads only the .ROBLOSECURITY cookie for the official Roblox origin from WebView's CookieManager.
     * Does not inspect or intercept form inputs, passwords, 2FA codes, or CAPTCHAs.
     */
    fun extractRobloxSessionCookieFromWebView(): String? {
        val manager = CookieManager.getInstance()
        val cookieHeader = manager.getCookie("https://www.roblox.com") ?: return null
        val pairs = cookieHeader.split(";")
        for (pair in pairs) {
            val trimmed = pair.trim()
            if (trimmed.startsWith(".ROBLOSECURITY=", ignoreCase = false)) {
                val value = trimmed.substringAfter(".ROBLOSECURITY=")
                return sanitizeCookieInput(value)
            }
        }
        return null
    }

    fun clearWebViewRobloxCookies() {
        val manager = CookieManager.getInstance()
        manager.removeAllCookies(null)
        manager.flush()
    }

    fun buildExperienceWebUrl(placeId: Long): String {
        require(placeId > 0L) { "placeId inválido" }
        return "https://www.roblox.com/games/$placeId"
    }

    fun buildRbxCdnHashUrl(hash: String): String {
        require(isValidAssetHash(hash)) { "Hash de asset inválido" }
        // Deterministic shard selection (t0..t7) matching Roblox's official CDN distribution
        val shard = (hash.fold(0) { acc, c -> acc xor c.code } and 7)
        return "https://t$shard.rbxcdn.com/$hash"
    }
}
