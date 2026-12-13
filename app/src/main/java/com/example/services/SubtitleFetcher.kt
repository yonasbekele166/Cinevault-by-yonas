package com.example.services

import com.example.models.CapturedSubtitleTrack
import com.example.models.MediaType
import com.example.models.OfflineSubtitleTrack
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.net.URLEncoder

data class SubtitleSourceCandidate(
    val url: String,
    val language: String,
    val label: String,
    val formatHint: String = "vtt",
    val headers: Map<String, String> = emptyMap()
)

/**
 * Resolves and downloads offline .vtt / .srt subtitle files from:
 * 1) Captured player network / <track> subtitle URLs
 * 2) HLS #EXT-X-MEDIA SUBTITLES playlists
 * 3) Public Wyzie Subs API fallback keyed by TMDb / IMDb ID (+ season/episode)
 */
object SubtitleFetcher {

    private const val WYZIE_SUBS_BASE = "https://sub.wyzie.ru/search"

    fun fetchFallbackSubtitleCandidates(
        client: OkHttpClient,
        mediaType: MediaType,
        tmdbId: Int,
        imdbId: String?,
        seasonNumber: Int,
        episodeNumber: Int
    ): List<SubtitleSourceCandidate> {
        val idCandidates = buildList {
            if (!imdbId.isNullOrBlank()) add(imdbId.trim())
            if (tmdbId > 0) add(tmdbId.toString())
        }.distinct()

        for (lookupId in idCandidates) {
            val encodedId = runCatching { URLEncoder.encode(lookupId, "UTF-8") }.getOrDefault(lookupId)
            val url = if (mediaType == MediaType.TV && seasonNumber > 0 && episodeNumber > 0) {
                "$WYZIE_SUBS_BASE?id=$encodedId&season=$seasonNumber&episode=$episodeNumber"
            } else {
                "$WYZIE_SUBS_BASE?id=$encodedId"
            }
            val parsed = queryWyzieEndpoint(client, url)
            if (parsed.isNotEmpty()) {
                return parsed
            }
        }
        return emptyList()
    }

    private fun queryWyzieEndpoint(
        client: OkHttpClient,
        url: String
    ): List<SubtitleSourceCandidate> {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "CineVault/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val raw = resp.body?.string().orEmpty().trim()
                if (!raw.startsWith("[")) return emptyList()
                val arr = JSONArray(raw)
                val out = mutableListOf<SubtitleSourceCandidate>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val subUrl = obj.optString("url").trim()
                    if (!subUrl.startsWith("http", ignoreCase = true)) continue
                    val lang = obj.optString("language", "en").ifBlank { "en" }.lowercase()
                    val display = obj.optString("display")
                        .ifBlank { obj.optString("languageName") }
                        .ifBlank { languageNameFor(lang) }
                    val fmt = obj.optString("format")
                        .ifBlank { guessFormatFromUrl(subUrl) }
                        .lowercase()
                    val isHi = obj.optBoolean("isHearingImpaired", false)
                    val label = if (isHi && !display.contains("SDH", ignoreCase = true)) {
                        "$display (SDH)"
                    } else {
                        display
                    }
                    out.add(
                        SubtitleSourceCandidate(
                            url = subUrl,
                            language = lang,
                            label = label,
                            formatHint = if (fmt == "srt") "srt" else "vtt"
                        )
                    )
                }
                // Prioritize English first, then distinct languages
                out.sortedByDescending { candidate ->
                    when {
                        candidate.language == "en" && !candidate.label.contains("SDH") -> 3
                        candidate.language.startsWith("en") -> 2
                        else -> 1
                    }
                }.distinctBy { "${it.language}_${it.label}" }.take(5)
            }
        }.getOrDefault(emptyList())
    }

    fun downloadSubtitlesToDir(
        client: OkHttpClient,
        subtitlesDir: File,
        capturedTracks: List<CapturedSubtitleTrack>,
        fallbackCandidates: List<SubtitleSourceCandidate>,
        maxTracks: Int = 5
    ): List<OfflineSubtitleTrack> {
        if (!subtitlesDir.exists()) subtitlesDir.mkdirs()

        val combined = buildList {
            capturedTracks.forEach { cap ->
                add(
                    SubtitleSourceCandidate(
                        url = cap.url,
                        language = cap.language.ifBlank { "en" }.lowercase(),
                        label = cap.label.ifBlank { languageNameFor(cap.language) },
                        formatHint = guessFormatFromUrl(cap.url),
                        headers = cap.headers
                    )
                )
            }
            fallbackCandidates.forEach { fb ->
                if (none { it.url == fb.url }) add(fb)
            }
        }

        val saved = mutableListOf<OfflineSubtitleTrack>()
        var trackIndex = 1
        for (candidate in combined) {
            if (saved.size >= maxTracks) break
            val downloaded = downloadSingleSubtitle(
                client = client,
                subtitlesDir = subtitlesDir,
                candidate = candidate,
                index = trackIndex
            )
            if (downloaded != null) {
                saved.add(downloaded)
                trackIndex++
            }
        }
        return saved
    }

    private fun downloadSingleSubtitle(
        client: OkHttpClient,
        subtitlesDir: File,
        candidate: SubtitleSourceCandidate,
        index: Int
    ): OfflineSubtitleTrack? {
        return runCatching {
            val reqBuilder = Request.Builder().url(candidate.url)
            candidate.headers.forEach { (k, v) -> if (v.isNotBlank()) reqBuilder.header(k, v) }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val rawBody = resp.body?.string().orEmpty()
                if (!SubtitleParser.looksLikeSubtitleContent(rawBody)) return null

                val detectedFormat = when {
                    rawBody.trimStart().removePrefix("\uFEFF").startsWith("WEBVTT", ignoreCase = true) -> "vtt"
                    candidate.formatHint == "srt" || candidate.url.contains(".srt", ignoreCase = true) -> "srt"
                    else -> "vtt"
                }
                val safeLang = candidate.language.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "sub" }
                val fileName = "sub_${index}_${safeLang}.$detectedFormat"
                val outFile = File(subtitlesDir, fileName)
                outFile.writeText(rawBody, Charsets.UTF_8)

                if (SubtitleParser.parse(rawBody).isEmpty()) {
                    outFile.delete()
                    return null
                }

                OfflineSubtitleTrack(
                    id = "sub_${index}_${safeLang}",
                    language = safeLang,
                    label = candidate.label.ifBlank { languageNameFor(safeLang) },
                    localPath = outFile.absolutePath,
                    format = detectedFormat,
                    sourceUrl = candidate.url
                )
            }
        }.getOrNull()
    }

    fun guessFormatFromUrl(url: String): String {
        val lower = url.lowercase()
        return when {
            lower.contains(".srt") || lower.contains("format=srt") -> "srt"
            else -> "vtt"
        }
    }

    fun languageNameFor(code: String): String = when (code.lowercase().substringBefore('-')) {
        "en" -> "English"
        "es" -> "Spanish"
        "fr" -> "French"
        "de" -> "German"
        "ar" -> "Arabic"
        "pt" -> "Portuguese"
        "it" -> "Italian"
        "ru" -> "Russian"
        "ja" -> "Japanese"
        "ko" -> "Korean"
        "zh" -> "Chinese"
        "hi" -> "Hindi"
        "tr" -> "Turkish"
        else -> code.uppercase().ifBlank { "Subtitles" }
    }
}
