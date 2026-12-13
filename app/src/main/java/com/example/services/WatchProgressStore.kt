package com.example.services

import android.content.Context
import android.content.SharedPreferences
import com.example.config.StreamProviders
import com.example.models.MediaType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class LocalWatchProgress(
    val key: String,
    val tmdbId: Int,
    val imdbId: String?,
    val mediaType: String,
    val title: String,
    val posterPath: String?,
    val backdropPath: String?,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeTitle: String?,
    val preferredServerId: String,
    val progressSeconds: Long,
    val durationSeconds: Long,
    val lastWatchedAtMs: Long
) {
    val progressFraction: Float
        get() = if (durationSeconds > 0L) {
            (progressSeconds.toFloat() / durationSeconds.toFloat()).coerceIn(0.02f, 1f)
        } else {
            0.15f
        }
}

fun formatDurationTimestamp(totalSeconds: Long): String {
    val clamped = totalSeconds.coerceAtLeast(0L)
    val hours = clamped / 3600L
    val minutes = (clamped % 3600L) / 60L
    val seconds = clamped % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

/**
 * Synchronous SharedPreferences-backed store for per-movie and per-episode watch timestamps.
 * Ensures immediate local resume even before Firestore snapshots settle or while offline.
 */
class WatchProgressStore(
    context: Context,
    userId: String
) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        "cinevault_watch_progress_${userId.ifBlank { "default" }}",
        Context.MODE_PRIVATE
    )

    private val _progressMapFlow = MutableStateFlow(loadAllFromPrefs())
    val progressMapFlow: StateFlow<Map<String, LocalWatchProgress>> = _progressMapFlow.asStateFlow()

    fun saveProgress(
        tmdbId: Int,
        imdbId: String?,
        mediaType: MediaType,
        title: String,
        posterPath: String?,
        backdropPath: String?,
        seasonNumber: Int,
        episodeNumber: Int,
        episodeTitle: String?,
        preferredServerId: String,
        progressSeconds: Long,
        durationSeconds: Long
    ) {
        val now = System.currentTimeMillis()
        val safeSeason = if (mediaType == MediaType.TV) seasonNumber.coerceAtLeast(1) else 0
        val safeEpisode = if (mediaType == MediaType.TV) episodeNumber.coerceAtLeast(1) else 0
        val safeProgress = progressSeconds.coerceIn(0L, 86400L)
        val safeDuration = durationSeconds.coerceIn(0L, 86400L)

        val exactKey = exactKeyFor(mediaType, tmdbId, safeSeason, safeEpisode)
        val entry = LocalWatchProgress(
            key = exactKey,
            tmdbId = tmdbId,
            imdbId = imdbId,
            mediaType = mediaType.apiValue,
            title = title,
            posterPath = posterPath,
            backdropPath = backdropPath,
            seasonNumber = safeSeason,
            episodeNumber = safeEpisode,
            episodeTitle = episodeTitle,
            preferredServerId = StreamProviders.normalizeId(preferredServerId),
            progressSeconds = safeProgress,
            durationSeconds = safeDuration,
            lastWatchedAtMs = now
        )

        val updated = _progressMapFlow.value.toMutableMap()
        updated[exactKey] = entry
        if (mediaType == MediaType.TV) {
            val latestKey = latestShowKeyFor(tmdbId)
            updated[latestKey] = entry.copy(key = latestKey)
        }
        _progressMapFlow.value = updated
        persistToPrefs(updated)
    }

    fun getProgress(
        mediaType: MediaType,
        tmdbId: Int,
        seasonNumber: Int = 0,
        episodeNumber: Int = 0
    ): LocalWatchProgress? {
        val map = _progressMapFlow.value
        if (mediaType == MediaType.MOVIE) {
            return map[exactKeyFor(MediaType.MOVIE, tmdbId, 0, 0)]
        }
        if (seasonNumber > 0 && episodeNumber > 0) {
            map[exactKeyFor(MediaType.TV, tmdbId, seasonNumber, episodeNumber)]?.let { return it }
        }
        return map[latestShowKeyFor(tmdbId)]
    }

    fun getExactEpisodeProgress(
        tmdbId: Int,
        seasonNumber: Int,
        episodeNumber: Int
    ): LocalWatchProgress? {
        return _progressMapFlow.value[exactKeyFor(MediaType.TV, tmdbId, seasonNumber, episodeNumber)]
    }

    fun getLatestShowProgress(tmdbId: Int): LocalWatchProgress? {
        return _progressMapFlow.value[latestShowKeyFor(tmdbId)]
    }

    fun removeEntry(mediaType: MediaType, tmdbId: Int) {
        val updated = _progressMapFlow.value.toMutableMap()
        if (mediaType == MediaType.MOVIE) {
            updated.remove(exactKeyFor(MediaType.MOVIE, tmdbId, 0, 0))
        } else {
            val keysToRemove = updated.keys.filter { it.startsWith("tv_${tmdbId}_") }
            keysToRemove.forEach { updated.remove(it) }
        }
        _progressMapFlow.value = updated
        persistToPrefs(updated)
    }

    private fun loadAllFromPrefs(): Map<String, LocalWatchProgress> {
        val raw = prefs.getString(KEY_ITEMS_JSON, null) ?: return emptyMap()
        return runCatching {
            val array = JSONArray(raw)
            val result = linkedMapOf<String, LocalWatchProgress>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val key = obj.optString("key").takeIf { it.isNotBlank() } ?: continue
                result[key] = LocalWatchProgress(
                    key = key,
                    tmdbId = obj.optInt("tmdbId"),
                    imdbId = obj.optString("imdbId").takeIf { it.isNotBlank() },
                    mediaType = obj.optString("mediaType", "movie"),
                    title = obj.optString("title", "Untitled"),
                    posterPath = obj.optString("posterPath").takeIf { it.isNotBlank() },
                    backdropPath = obj.optString("backdropPath").takeIf { it.isNotBlank() },
                    seasonNumber = obj.optInt("seasonNumber", 0),
                    episodeNumber = obj.optInt("episodeNumber", 0),
                    episodeTitle = obj.optString("episodeTitle").takeIf { it.isNotBlank() },
                    preferredServerId = StreamProviders.normalizeId(obj.optString("preferredServerId", "vidlink")),
                    progressSeconds = obj.optLong("progressSeconds", 0L),
                    durationSeconds = obj.optLong("durationSeconds", 0L),
                    lastWatchedAtMs = obj.optLong("lastWatchedAtMs", 0L)
                )
            }
            result.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun persistToPrefs(map: Map<String, LocalWatchProgress>) {
        // Keep most recent 150 entries to keep SharedPreferences lean
        val trimmed = map.values
            .sortedByDescending { it.lastWatchedAtMs }
            .take(150)
        val array = JSONArray()
        trimmed.forEach { item ->
            val obj = JSONObject().apply {
                put("key", item.key)
                put("tmdbId", item.tmdbId)
                put("imdbId", item.imdbId.orEmpty())
                put("mediaType", item.mediaType)
                put("title", item.title)
                put("posterPath", item.posterPath.orEmpty())
                put("backdropPath", item.backdropPath.orEmpty())
                put("seasonNumber", item.seasonNumber)
                put("episodeNumber", item.episodeNumber)
                put("episodeTitle", item.episodeTitle.orEmpty())
                put("preferredServerId", item.preferredServerId)
                put("progressSeconds", item.progressSeconds)
                put("durationSeconds", item.durationSeconds)
                put("lastWatchedAtMs", item.lastWatchedAtMs)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_ITEMS_JSON, array.toString()).apply()
    }

    companion object {
        private const val KEY_ITEMS_JSON = "watch_progress_entries_v1"

        fun exactKeyFor(
            mediaType: MediaType,
            tmdbId: Int,
            seasonNumber: Int,
            episodeNumber: Int
        ): String = if (mediaType == MediaType.TV) {
            "tv_${tmdbId}_s${seasonNumber}_e${episodeNumber}"
        } else {
            "movie_${tmdbId}"
        }

        fun latestShowKeyFor(tmdbId: Int): String = "tv_${tmdbId}_latest"
    }
}
