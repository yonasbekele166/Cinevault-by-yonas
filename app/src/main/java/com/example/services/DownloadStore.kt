package com.example.services

import android.content.Context
import android.content.SharedPreferences
import com.example.config.StreamProviders
import com.example.models.DownloadItem
import com.example.models.DownloadStatus
import com.example.models.MediaSubtitleConfig
import com.example.models.MediaType
import com.example.models.OfflineSubtitleTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local persistent store for offline downloads & metadata.
 * Works 100% offline using SharedPreferences + app-private internal storage (filesDir).
 */
class DownloadStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val lock = Any()

    private val _downloads = MutableStateFlow(loadInitialFromPrefs())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    private val _mediaSubtitles = MutableStateFlow(loadMediaSubtitlesFromPrefs())
    val mediaSubtitles: StateFlow<Map<String, MediaSubtitleConfig>> = _mediaSubtitles.asStateFlow()

    private val _offlineCcEnabled = MutableStateFlow(prefs.getBoolean(KEY_OFFLINE_CC_ENABLED, true))
    val offlineCcEnabled: StateFlow<Boolean> = _offlineCcEnabled.asStateFlow()

    private val _offlineCcFontSizeSp = MutableStateFlow(prefs.getFloat(KEY_OFFLINE_CC_FONT_SP, 18f))
    val offlineCcFontSizeSp: StateFlow<Float> = _offlineCcFontSizeSp.asStateFlow()

    fun setOfflineCcEnabled(enabled: Boolean) {
        _offlineCcEnabled.value = enabled
        prefs.edit().putBoolean(KEY_OFFLINE_CC_ENABLED, enabled).apply()
    }

    fun setOfflineCcFontSizeSp(sizeSp: Float) {
        val clamped = sizeSp.coerceIn(13f, 28f)
        _offlineCcFontSizeSp.value = clamped
        prefs.edit().putFloat(KEY_OFFLINE_CC_FONT_SP, clamped).apply()
    }

    fun getRootDownloadsDir(): File {
        val dir = File(appContext.filesDir, "cinevault_downloads")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getItemDir(downloadId: String): File {
        val dir = File(getRootDownloadsDir(), downloadId)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getSubtitlesDir(downloadId: String): File {
        val dir = File(getItemDir(downloadId), "subtitles")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getCustomSubtitlesDir(mediaKey: String): File {
        val dir = File(File(appContext.filesDir, "cinevault_custom_subtitles"), mediaKey)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getAll(): List<DownloadItem> = _downloads.value

    fun findById(id: String): DownloadItem? =
        _downloads.value.firstOrNull { it.id == id }

    fun getMediaSubtitleConfig(mediaKey: String): MediaSubtitleConfig {
        val stored = _mediaSubtitles.value[mediaKey]
        val download = _downloads.value.firstOrNull { it.id == mediaKey }
        val combinedTracks = buildList {
            stored?.validTracks?.forEach { add(it) }
            download?.availableSubtitleTracks?.forEach { track ->
                if (none { it.localPath == track.localPath }) add(track)
            }
        }
        val selectedTrackId = stored?.selectedTrackId ?: download?.selectedSubtitleTrackId
        val ccEnabled = stored?.ccEnabled ?: (selectedTrackId != DownloadItem.SUBTITLE_OFF_ID)
        val offsetMs = stored?.offsetMs ?: download?.subtitleOffsetMs ?: 0L
        return MediaSubtitleConfig(
            mediaKey = mediaKey,
            tracks = combinedTracks,
            selectedTrackId = selectedTrackId,
            ccEnabled = ccEnabled,
            offsetMs = offsetMs
        )
    }

    fun upsertMediaSubtitleConfig(config: MediaSubtitleConfig) {
        synchronized(lock) {
            val mutableMap = _mediaSubtitles.value.toMutableMap()
            mutableMap[config.mediaKey] = config
            val immutable = mutableMap.toMap()
            _mediaSubtitles.value = immutable
            persistMediaSubtitlesToPrefs(immutable)

            // Keep matching DownloadItem synchronized if present
            val list = _downloads.value.toMutableList()
            val idx = list.indexOfFirst { it.id == config.mediaKey }
            if (idx >= 0) {
                val existing = list[idx]
                val mergedTracks = (existing.subtitleTracks.filter { it.fileExists } + config.validTracks)
                    .distinctBy { it.localPath }
                val primary = config.activeTrack ?: mergedTracks.firstOrNull()
                list[idx] = existing.copy(
                    subtitleTracks = mergedTracks,
                    selectedSubtitleTrackId = config.selectedTrackId ?: existing.selectedSubtitleTrackId,
                    subtitlePath = primary?.localPath ?: existing.subtitlePath,
                    subtitleLabel = primary?.label ?: existing.subtitleLabel,
                    subtitleOffsetMs = config.offsetMs,
                    updatedAtMs = System.currentTimeMillis()
                )
                val sorted = list.sortedByDescending { it.createdAtMs }
                _downloads.value = sorted
                persistToPrefs(sorted)
            }
        }
    }

    fun upsert(item: DownloadItem) {
        synchronized(lock) {
            val list = _downloads.value.toMutableList()
            val idx = list.indexOfFirst { it.id == item.id }
            val updated = item.copy(updatedAtMs = System.currentTimeMillis())
            if (idx >= 0) {
                list[idx] = updated
            } else {
                list.add(0, updated)
            }
            val sorted = list.sortedByDescending { it.createdAtMs }
            _downloads.value = sorted
            persistToPrefs(sorted)
        }
    }

    fun remove(downloadId: String) {
        synchronized(lock) {
            val existing = _downloads.value.firstOrNull { it.id == downloadId }
            if (existing != null) {
                deleteItemFiles(existing)
            } else {
                File(getRootDownloadsDir(), downloadId).deleteRecursively()
                File(getRootDownloadsDir(), "$downloadId.mp4").delete()
                File(getRootDownloadsDir(), "$downloadId.mp4.part").delete()
            }
            val filtered = _downloads.value.filterNot { it.id == downloadId }
            _downloads.value = filtered
            persistToPrefs(filtered)
        }
    }

    fun deleteItemFiles(item: DownloadItem) {
        runCatching {
            val downloadsRootPath = getRootDownloadsDir().absolutePath
            if (item.localPath.isNotBlank()) {
                val localFile = File(item.localPath)
                if (localFile.exists()) localFile.delete()
            }
            if (item.subtitlePath.isNotBlank() && item.subtitlePath.startsWith(downloadsRootPath)) {
                val subFile = File(item.subtitlePath)
                if (subFile.exists()) subFile.delete()
            }
            item.subtitleTracks.forEach { track ->
                if (track.localPath.isNotBlank() && track.localPath.startsWith(downloadsRootPath)) {
                    val f = File(track.localPath)
                    if (f.exists()) f.delete()
                }
            }
            File(getRootDownloadsDir(), item.id).deleteRecursively()
            File(getRootDownloadsDir(), "${item.id}.mp4").delete()
            File(getRootDownloadsDir(), "${item.id}.mp4.part").delete()
        }
    }

    private fun loadInitialFromPrefs(): List<DownloadItem> {
        val raw = prefs.getString(KEY_DOWNLOADS_JSON, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val list = mutableListOf<DownloadItem>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val statusName = obj.optString("status", DownloadStatus.FAILED.name)
                var status = runCatching { DownloadStatus.valueOf(statusName) }.getOrDefault(DownloadStatus.FAILED)
                val localPath = obj.optString("localPath")
                val downloadedBytes = obj.optLong("downloadedBytes", 0L)
                var errorMessage = obj.optString("errorMessage").takeIf { it.isNotBlank() }

                // Recover cleanly if app was killed mid-download
                if (status == DownloadStatus.RESOLVING ||
                    status == DownloadStatus.QUEUED ||
                    status == DownloadStatus.DOWNLOADING
                ) {
                    status = if (downloadedBytes > 0L) {
                        errorMessage = "Paused when app closed"
                        DownloadStatus.PAUSED
                    } else {
                        errorMessage = "Interrupted — tap Retry"
                        DownloadStatus.FAILED
                    }
                } else if (status == DownloadStatus.COMPLETED) {
                    val fileOk = localPath.isNotBlank() && File(localPath).let { it.exists() && it.length() > 0L }
                    if (!fileOk) {
                        status = DownloadStatus.FAILED
                        errorMessage = "Offline file missing — tap Retry"
                    }
                }

                val headersMap = mutableMapOf<String, String>()
                val headersObj = obj.optJSONObject("headers")
                if (headersObj != null) {
                    val keys = headersObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        headersMap[k] = headersObj.optString(k)
                    }
                }

                val parsedTracks = mutableListOf<OfflineSubtitleTrack>()
                val tracksArr = obj.optJSONArray("subtitleTracks")
                if (tracksArr != null) {
                    for (t in 0 until tracksArr.length()) {
                        val tObj = tracksArr.optJSONObject(t) ?: continue
                        val tPath = tObj.optString("localPath")
                        if (tPath.isNotBlank() && File(tPath).let { it.exists() && it.length() > 0L }) {
                            parsedTracks.add(
                                OfflineSubtitleTrack(
                                    id = tObj.optString("id", "sub_$t"),
                                    language = tObj.optString("language", "en"),
                                    label = tObj.optString("label", "Subtitles"),
                                    localPath = tPath,
                                    format = tObj.optString("format", "vtt"),
                                    sourceUrl = tObj.optString("sourceUrl")
                                )
                            )
                        }
                    }
                }

                list.add(
                    DownloadItem(
                        id = id,
                        tmdbId = obj.optInt("tmdbId"),
                        imdbId = obj.optString("imdbId").takeIf { it.isNotBlank() },
                        mediaType = MediaType.fromApi(obj.optString("mediaType", "movie")),
                        title = obj.optString("title", "Untitled"),
                        posterPath = obj.optString("posterPath").takeIf { it.isNotBlank() },
                        backdropPath = obj.optString("backdropPath").takeIf { it.isNotBlank() },
                        seasonNumber = obj.optInt("seasonNumber", 0),
                        episodeNumber = obj.optInt("episodeNumber", 0),
                        episodeTitle = obj.optString("episodeTitle").takeIf { it.isNotBlank() },
                        qualityId = obj.optString("qualityId", "auto"),
                        resolvedQualityLabel = obj.optString("resolvedQualityLabel", "Auto"),
                        providerId = StreamProviders.normalizeId(obj.optString("providerId", "vidlink")),
                        streamUrl = obj.optString("streamUrl"),
                        headers = headersMap,
                        isHls = obj.optBoolean("isHls", false),
                        localPath = localPath,
                        subtitlePath = obj.optString("subtitlePath"),
                        subtitleLabel = obj.optString("subtitleLabel"),
                        subtitleTracks = parsedTracks,
                        selectedSubtitleTrackId = obj.optString("selectedSubtitleTrackId").takeIf { it.isNotBlank() },
                        subtitleOffsetMs = obj.optLong("subtitleOffsetMs", 0L),
                        status = status,
                        downloadedBytes = downloadedBytes,
                        totalBytes = obj.optLong("totalBytes", 0L),
                        progressPercent = obj.optInt("progressPercent", 0),
                        completedSegments = obj.optInt("completedSegments", 0),
                        totalSegments = obj.optInt("totalSegments", 0),
                        errorMessage = errorMessage,
                        createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                        updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
                    )
                )
            }
            list.sortedByDescending { it.createdAtMs }
        }.getOrDefault(emptyList())
    }

    private fun persistToPrefs(list: List<DownloadItem>) {
        val array = JSONArray()
        list.forEach { item ->
            val headersObj = JSONObject()
            item.headers.forEach { (k, v) -> headersObj.put(k, v) }
            val tracksArr = JSONArray()
            item.subtitleTracks.forEach { track ->
                tracksArr.put(
                    JSONObject().apply {
                        put("id", track.id)
                        put("language", track.language)
                        put("label", track.label)
                        put("localPath", track.localPath)
                        put("format", track.format)
                        put("sourceUrl", track.sourceUrl)
                    }
                )
            }
            val obj = JSONObject().apply {
                put("id", item.id)
                put("tmdbId", item.tmdbId)
                put("imdbId", item.imdbId.orEmpty())
                put("mediaType", item.mediaType.apiValue)
                put("title", item.title)
                put("posterPath", item.posterPath.orEmpty())
                put("backdropPath", item.backdropPath.orEmpty())
                put("seasonNumber", item.seasonNumber)
                put("episodeNumber", item.episodeNumber)
                put("episodeTitle", item.episodeTitle.orEmpty())
                put("qualityId", item.qualityId)
                put("resolvedQualityLabel", item.resolvedQualityLabel)
                put("providerId", item.providerId)
                put("streamUrl", item.streamUrl)
                put("headers", headersObj)
                put("isHls", item.isHls)
                put("localPath", item.localPath)
                put("subtitlePath", item.subtitlePath)
                put("subtitleLabel", item.subtitleLabel)
                put("subtitleTracks", tracksArr)
                put("selectedSubtitleTrackId", item.selectedSubtitleTrackId.orEmpty())
                put("subtitleOffsetMs", item.subtitleOffsetMs)
                put("status", item.status.name)
                put("downloadedBytes", item.downloadedBytes)
                put("totalBytes", item.totalBytes)
                put("progressPercent", item.progressPercent)
                put("completedSegments", item.completedSegments)
                put("totalSegments", item.totalSegments)
                put("errorMessage", item.errorMessage.orEmpty())
                put("createdAtMs", item.createdAtMs)
                put("updatedAtMs", item.updatedAtMs)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_DOWNLOADS_JSON, array.toString()).apply()
    }

    private fun loadMediaSubtitlesFromPrefs(): Map<String, MediaSubtitleConfig> {
        val raw = prefs.getString(KEY_MEDIA_SUBTITLES_JSON, null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = linkedMapOf<String, MediaSubtitleConfig>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val mediaKey = keys.next()
                val obj = root.optJSONObject(mediaKey) ?: continue
                val tracks = mutableListOf<OfflineSubtitleTrack>()
                val arr = obj.optJSONArray("tracks")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val tObj = arr.optJSONObject(i) ?: continue
                        val localPath = tObj.optString("localPath")
                        if (localPath.isNotBlank() && File(localPath).let { it.exists() && it.length() > 0L }) {
                            tracks.add(
                                OfflineSubtitleTrack(
                                    id = tObj.optString("id", "sub_$i"),
                                    language = tObj.optString("language", "custom"),
                                    label = tObj.optString("label", "Subtitles"),
                                    localPath = localPath,
                                    format = tObj.optString("format", "srt"),
                                    sourceUrl = tObj.optString("sourceUrl")
                                )
                            )
                        }
                    }
                }
                result[mediaKey] = MediaSubtitleConfig(
                    mediaKey = mediaKey,
                    tracks = tracks,
                    selectedTrackId = obj.optString("selectedTrackId").takeIf { it.isNotBlank() },
                    ccEnabled = obj.optBoolean("ccEnabled", true),
                    offsetMs = obj.optLong("offsetMs", 0L)
                )
            }
            result.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun persistMediaSubtitlesToPrefs(map: Map<String, MediaSubtitleConfig>) {
        val root = JSONObject()
        map.forEach { (mediaKey, cfg) ->
            val tracksArr = JSONArray()
            cfg.tracks.forEach { track ->
                tracksArr.put(
                    JSONObject().apply {
                        put("id", track.id)
                        put("language", track.language)
                        put("label", track.label)
                        put("localPath", track.localPath)
                        put("format", track.format)
                        put("sourceUrl", track.sourceUrl)
                    }
                )
            }
            root.put(
                mediaKey,
                JSONObject().apply {
                    put("tracks", tracksArr)
                    put("selectedTrackId", cfg.selectedTrackId.orEmpty())
                    put("ccEnabled", cfg.ccEnabled)
                    put("offsetMs", cfg.offsetMs)
                }
            )
        }
        prefs.edit().putString(KEY_MEDIA_SUBTITLES_JSON, root.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "cinevault_offline_downloads_v1"
        private const val KEY_DOWNLOADS_JSON = "download_entries_v1"
        private const val KEY_MEDIA_SUBTITLES_JSON = "media_subtitles_v1"
        private const val KEY_OFFLINE_CC_ENABLED = "offline_cc_enabled"
        private const val KEY_OFFLINE_CC_FONT_SP = "offline_cc_font_sp"
    }
}
