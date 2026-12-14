package com.example.services

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val downloadUrl: String,
    val changelog: List<String>,
    val forceUpdate: Boolean = false,
    val note: String? = null,
    val supportContact: String? = null
) {
    val currentDisplayVersion: String
        get() = AppUpdateService.formatDisplayVersion(currentVersion)

    val latestDisplayVersion: String
        get() = AppUpdateService.formatDisplayVersion(latestVersion)
}

object AppUpdateService {
    const val VERSION_CHECK_URL =
        "https://raw.githubusercontent.com/yonasbekele166/Cinevault-by-yonas/main/version.json"

    private val moshi: Moshi by lazy { Moshi.Builder().build() }
    private val mapAdapter by lazy {
        val type = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        moshi.adapter<Map<String, Any?>>(type)
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun getInstalledVersion(context: Context): String {
        val pkgVersion = runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            info.versionName
        }.getOrNull()
        return pkgVersion?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME.ifBlank { "1.0.2" }
    }

    fun formatDisplayVersion(rawVersion: String): String {
        val cleaned = rawVersion.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .substringBefore(' ')
            .ifBlank { "1.0.2" }
        val parts = cleaned.split('.').toMutableList()
        while (parts.size < 3) {
            parts.add("0")
        }
        return "V${parts.joinToString(".")}"
    }

    fun isRemoteNewer(remoteVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteVersion)
        val currentParts = parseVersionParts(currentVersion)
        if (remoteParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun parseVersionParts(rawVersion: String): List<Int> {
        val normalized = rawVersion.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .substringBefore(' ')
            .trim()
        if (normalized.isEmpty()) return emptyList()
        return normalized.split('.')
            .mapNotNull { seg -> seg.trim().takeWhile { it.isDigit() }.toIntOrNull() }
    }

    fun parseVersionJson(rawJson: String, currentVersion: String): AppUpdateInfo? {
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("{")) return null

        val json = runCatching { mapAdapter.fromJson(trimmed) }.getOrNull() ?: return null
        val latest = firstNonBlankString(json, "latestVersion", "latest_version", "version")
        if (latest.isBlank()) return null
        if (!isRemoteNewer(latest, currentVersion)) return null

        val downloadUrl = firstNonBlankString(json, "downloadUrl", "download_url", "apkUrl")
        if (!isValidWebUrl(downloadUrl)) return null

        val forceUpdate = extractBoolean(json["forceUpdate"] ?: json["force_update"])

        val changelog = extractChangelog(json["changelog"])
        val note = firstNonBlankString(json, "note", "storageNote", "fallbackNote")
            .takeIf { it.isNotBlank() }

        val supportContact = firstNonBlankString(
            json,
            "supportContact",
            "support_contact",
            "telegram",
            "telegramUrl",
            "supportUrl",
            "support",
            "contact"
        ).takeIf { it.isNotBlank() }

        return AppUpdateInfo(
            currentVersion = currentVersion,
            latestVersion = latest,
            downloadUrl = downloadUrl,
            changelog = changelog,
            forceUpdate = forceUpdate,
            note = note,
            supportContact = supportContact
        )
    }

    private fun firstNonBlankString(map: Map<String, Any?>, vararg keys: String): String {
        for (key in keys) {
            val value = map[key] as? String ?: continue
            val trimmed = value.trim()
            if (trimmed.isNotEmpty()) return trimmed
        }
        return ""
    }

    private fun extractBoolean(value: Any?): Boolean {
        return when (value) {
            is Boolean -> value
            is String -> value.equals("true", ignoreCase = true)
            is Number -> value.toInt() != 0
            else -> false
        }
    }

    private fun extractChangelog(rawField: Any?): List<String> {
        return when (rawField) {
            is List<*> -> rawField.mapNotNull { item ->
                (item as? String)?.trim()?.takeIf { it.isNotBlank() }
            }
            is String -> rawField.lines()
                .map { it.trim().removePrefix("-").removePrefix("*").trim() }
                .filter { it.isNotBlank() }
            else -> emptyList()
        }
    }

    fun isValidWebUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("https://") || lower.startsWith("http://")
    }

    fun resolveSupportLaunchUrl(rawContact: String): String? {
        val trimmed = rawContact.trim()
        if (trimmed.isEmpty()) return null
        if (isValidWebUrl(trimmed)) return trimmed
        if (trimmed.startsWith("mailto:", ignoreCase = true)) return trimmed
        if (trimmed.startsWith("@") && trimmed.length > 1) {
            return "https://t.me/${trimmed.removePrefix("@")}"
        }
        if (trimmed.startsWith("t.me/", ignoreCase = true)) {
            return "https://$trimmed"
        }
        if ('@' in trimmed && '.' in trimmed.substringAfter('@') && ' ' !in trimmed) {
            return "mailto:$trimmed"
        }
        return null
    }

    suspend fun checkForUpdate(
        context: Context,
        url: String = VERSION_CHECK_URL
    ): AppUpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val currentVersion = getInstalledVersion(context)
            val request = Request.Builder()
                .url(url)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .header("Pragma", "no-cache")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string().orEmpty()
                parseVersionJson(body, currentVersion)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }
}
