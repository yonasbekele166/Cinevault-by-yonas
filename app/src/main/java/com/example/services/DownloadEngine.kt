package com.example.services

import android.content.Context
import android.net.Uri
import com.example.config.StreamProviders
import com.example.models.CapturedStreamInfo
import com.example.models.CapturedSubtitleTrack
import com.example.models.DownloadItem
import com.example.models.DownloadStatus
import com.example.models.MediaSubtitleConfig
import com.example.models.MediaType
import com.example.models.OfflineSubtitleTrack
import com.example.models.StreamQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

/**
 * Offline Download Engine supporting:
 * - Stream sniffing/capture from VidLink, VidFast, VidCore, and CineSrc
 * - Resumable MP4 / direct video downloads (HTTP Range)
 * - HLS (.m3u8) quality selection (480p / 720p / 1080p / Auto) & local offline segment assembly
 * - Pause, Resume, Cancel, Retry, and Delete
 */
class DownloadEngine private constructor(context: Context) {

    private val appContext = context.applicationContext
    val store = DownloadStore(appContext)
    val downloads: StateFlow<List<DownloadItem>> = store.downloads

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pausedOrCanceledIds = ConcurrentHashMap.newKeySet<String>()
    private val pendingCapturedSubs = ConcurrentHashMap<String, List<CapturedSubtitleTrack>>()

    val offlineCcEnabled: StateFlow<Boolean> = store.offlineCcEnabled
    val offlineCcFontSizeSp: StateFlow<Float> = store.offlineCcFontSizeSp
    val mediaSubtitles: StateFlow<Map<String, MediaSubtitleConfig>> = store.mediaSubtitles

    fun setOfflineCcEnabled(enabled: Boolean) = store.setOfflineCcEnabled(enabled)
    fun setOfflineCcFontSizeSp(sizeSp: Float) = store.setOfflineCcFontSizeSp(sizeSp)

    fun setSubtitleOffsetMs(mediaKey: String, offsetMs: Long) {
        val current = store.getMediaSubtitleConfig(mediaKey)
        val clamped = offsetMs.coerceIn(-60_000L, 60_000L)
        store.upsertMediaSubtitleConfig(current.copy(offsetMs = clamped))
    }

    fun adjustSubtitleOffsetMs(mediaKey: String, deltaMs: Long): Long {
        val current = store.getMediaSubtitleConfig(mediaKey)
        val next = (current.offsetMs + deltaMs).coerceIn(-60_000L, 60_000L)
        store.upsertMediaSubtitleConfig(current.copy(offsetMs = next))
        return next
    }

    fun selectSubtitleTrack(mediaKey: String, trackId: String?) {
        val current = store.getMediaSubtitleConfig(mediaKey)
        val isTurningOff = trackId == DownloadItem.SUBTITLE_OFF_ID
        store.upsertMediaSubtitleConfig(
            current.copy(
                selectedTrackId = trackId,
                ccEnabled = !isTurningOff
            )
        )
    }

    suspend fun importLocalSubtitle(
        mediaKey: String,
        uri: Uri,
        displayName: String? = null
    ): Result<OfflineSubtitleTrack> = withContext(Dispatchers.IO) {
        runCatching {
            val rawText = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: throw IOException("Could not open selected subtitle file")

            if (!SubtitleParser.looksLikeSubtitleContent(rawText) || SubtitleParser.parse(rawText).isEmpty()) {
                throw IOException("Selected file does not contain valid SRT or WebVTT cues")
            }

            val trimmedName = displayName?.trim().orEmpty()
            val isVtt = rawText.trimStart().removePrefix("\uFEFF").startsWith("WEBVTT", ignoreCase = true) ||
                trimmedName.endsWith(".vtt", ignoreCase = true)
            val format = if (isVtt) "vtt" else "srt"
            val subDir = store.getCustomSubtitlesDir(mediaKey)
            val trackId = "imported_${System.currentTimeMillis()}"
            val targetFile = File(subDir, "$trackId.$format")
            targetFile.writeText(rawText, Charsets.UTF_8)

            val label = trimmedName
                .substringBeforeLast('.')
                .takeIf { it.isNotBlank() }
                ?.take(28)
                ?: "Custom (${format.uppercase()})"

            val track = OfflineSubtitleTrack(
                id = trackId,
                language = "custom",
                label = label,
                localPath = targetFile.absolutePath,
                format = format
            )
            val current = store.getMediaSubtitleConfig(mediaKey)
            val updatedTracks = (current.validTracks + track).distinctBy { it.localPath }
            store.setOfflineCcEnabled(true)
            store.upsertMediaSubtitleConfig(
                current.copy(
                    tracks = updatedTracks,
                    selectedTrackId = track.id,
                    ccEnabled = true
                )
            )
            track
        }
    }

    suspend fun fetchSubtitlesForMedia(
        mediaKey: String,
        mediaType: MediaType,
        tmdbId: Int,
        imdbId: String?,
        seasonNumber: Int,
        episodeNumber: Int,
        capturedTracks: List<CapturedSubtitleTrack> = emptyList()
    ): Result<List<OfflineSubtitleTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val fallback = SubtitleFetcher.fetchFallbackSubtitleCandidates(
                client = client,
                mediaType = mediaType,
                tmdbId = tmdbId,
                imdbId = imdbId,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber
            )
            if (fallback.isEmpty() && capturedTracks.isEmpty()) {
                throw IOException("No subtitles found online for this title")
            }
            val saved = SubtitleFetcher.downloadSubtitlesToDir(
                client = client,
                subtitlesDir = store.getCustomSubtitlesDir(mediaKey),
                capturedTracks = capturedTracks,
                fallbackCandidates = fallback
            )
            if (saved.isEmpty()) {
                throw IOException("Subtitle files could not be downloaded")
            }
            val current = store.getMediaSubtitleConfig(mediaKey)
            val merged = (current.validTracks + saved).distinctBy { it.localPath }
            val primary = current.activeTrack ?: merged.first()
            store.setOfflineCcEnabled(true)
            store.upsertMediaSubtitleConfig(
                current.copy(
                    tracks = merged,
                    selectedTrackId = primary.id,
                    ccEnabled = true
                )
            )
            merged
        }
    }

    suspend fun fetchSubtitlesForExistingDownload(downloadId: String): Result<List<OfflineSubtitleTrack>> {
        val item = store.findById(downloadId)
            ?: return Result.failure(IOException("Download entry not found"))
        return fetchSubtitlesForMedia(
            mediaKey = item.id,
            mediaType = item.mediaType,
            tmdbId = item.tmdbId,
            imdbId = item.imdbId,
            seasonNumber = item.seasonNumber,
            episodeNumber = item.episodeNumber
        )
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun enqueueDownload(
        mediaType: MediaType,
        tmdbId: Int,
        imdbId: String?,
        title: String,
        posterPath: String?,
        backdropPath: String?,
        seasonNumber: Int = 0,
        episodeNumber: Int = 0,
        episodeTitle: String? = null,
        quality: StreamQuality,
        preferredProviderId: String,
        cachedStream: CapturedStreamInfo? = null,
        capturedSubtitles: List<CapturedSubtitleTrack> = emptyList()
    ): DownloadItem {
        val downloadId = DownloadItem.idFor(mediaType, tmdbId, seasonNumber, episodeNumber)
        pausedOrCanceledIds.remove(downloadId)
        activeJobs[downloadId]?.cancel()

        // Clean up any stale files if re-downloading from scratch
        store.findById(downloadId)?.let { store.deleteItemFiles(it) }

        val validCached = cachedStream?.takeIf { StreamSniffer.isPlayableStreamUrl(it.url) }
        val normalizedProvider = StreamProviders.normalizeId(validCached?.providerId ?: preferredProviderId)

        val mergedCapturedSubs = buildList {
            validCached?.capturedSubtitles?.forEach { add(it) }
            capturedSubtitles.forEach { sub ->
                if (none { it.url == sub.url }) add(sub)
            }
        }
        if (mergedCapturedSubs.isNotEmpty()) {
            pendingCapturedSubs[downloadId] = mergedCapturedSubs
        } else {
            pendingCapturedSubs.remove(downloadId)
        }

        val item = DownloadItem(
            id = downloadId,
            tmdbId = tmdbId,
            imdbId = imdbId,
            mediaType = mediaType,
            title = title,
            posterPath = posterPath,
            backdropPath = backdropPath,
            seasonNumber = if (mediaType == MediaType.TV) seasonNumber.coerceAtLeast(1) else 0,
            episodeNumber = if (mediaType == MediaType.TV) episodeNumber.coerceAtLeast(1) else 0,
            episodeTitle = episodeTitle,
            qualityId = quality.id,
            resolvedQualityLabel = if (quality == StreamQuality.AUTO) "Auto (Best)" else quality.label,
            providerId = normalizedProvider,
            streamUrl = validCached?.url.orEmpty(),
            headers = validCached?.headers.orEmpty(),
            isHls = validCached?.isHls == true,
            status = if (validCached != null) DownloadStatus.DOWNLOADING else DownloadStatus.RESOLVING
        )
        store.upsert(item)
        launchDownloadJob(item, allowReSniffOn403 = true)
        return item
    }

    fun pauseDownload(downloadId: String) {
        pausedOrCanceledIds.add(downloadId)
        activeJobs.remove(downloadId)?.cancel()
        val current = store.findById(downloadId) ?: return
        if (current.status == DownloadStatus.COMPLETED) return
        store.upsert(
            current.copy(
                status = DownloadStatus.PAUSED,
                errorMessage = null
            )
        )
    }

    fun resumeDownload(downloadId: String) {
        val current = store.findById(downloadId) ?: return
        if (current.status == DownloadStatus.COMPLETED || current.status == DownloadStatus.DOWNLOADING) return
        pausedOrCanceledIds.remove(downloadId)
        val next = current.copy(
            status = if (current.streamUrl.isBlank()) DownloadStatus.RESOLVING else DownloadStatus.DOWNLOADING,
            errorMessage = null
        )
        store.upsert(next)
        launchDownloadJob(next, allowReSniffOn403 = true)
    }

    fun retryDownload(downloadId: String) {
        val current = store.findById(downloadId) ?: return
        pausedOrCanceledIds.remove(downloadId)
        activeJobs[downloadId]?.cancel()
        val next = current.copy(
            status = if (current.streamUrl.isBlank()) DownloadStatus.RESOLVING else DownloadStatus.DOWNLOADING,
            errorMessage = null
        )
        store.upsert(next)
        launchDownloadJob(next, allowReSniffOn403 = true)
    }

    fun cancelOrDeleteDownload(downloadId: String) {
        pausedOrCanceledIds.add(downloadId)
        activeJobs.remove(downloadId)?.cancel()
        store.remove(downloadId)
    }

    private fun launchDownloadJob(initialItem: DownloadItem, allowReSniffOn403: Boolean) {
        DownloadForegroundService.startIfPermitted(appContext)
        val job = scope.launch {
            var current = initialItem
            try {
                // Step 1: Resolve playable stream URL if missing
                if (current.streamUrl.isBlank()) {
                    current = current.copy(status = DownloadStatus.RESOLVING, errorMessage = null)
                    store.upsert(current)
                    val quality = StreamQuality.fromId(current.qualityId)
                    val resolved = StreamSniffer.resolvePlayableStream(
                        context = appContext,
                        mediaKey = current.id,
                        mediaType = current.mediaType,
                        tmdbId = current.tmdbId,
                        imdbId = current.imdbId,
                        season = current.seasonNumber,
                        episode = current.episodeNumber,
                        preferredProviderId = current.providerId,
                        targetQuality = quality
                    )
                    val info = resolved.getOrElse { err ->
                        throw err
                    }
                    if (info.capturedSubtitles.isNotEmpty()) {
                        val existingSubs = pendingCapturedSubs[current.id].orEmpty()
                        pendingCapturedSubs[current.id] = (existingSubs + info.capturedSubtitles).distinctBy { it.url }
                    }
                    current = current.copy(
                        providerId = info.providerId,
                        streamUrl = info.url,
                        headers = info.headers,
                        isHls = info.isHls,
                        status = DownloadStatus.DOWNLOADING,
                        errorMessage = null
                    )
                    store.upsert(current)
                }

                ensureActive()

                // Step 2: Execute either HLS or direct MP4 download
                try {
                    if (current.isHls || current.streamUrl.contains(".m3u8", ignoreCase = true)) {
                        downloadHlsStream(current)
                    } else {
                        downloadDirectFile(current)
                    }
                } catch (httpErr: HttpExpiredException) {
                    if (allowReSniffOn403 && !pausedOrCanceledIds.contains(current.id)) {
                        // Stream URL expired/rejected: re-sniff fresh link once automatically
                        val refreshed = current.copy(
                            streamUrl = "",
                            headers = emptyMap(),
                            status = DownloadStatus.RESOLVING,
                            errorMessage = null
                        )
                        store.upsert(refreshed)
                        val quality = StreamQuality.fromId(refreshed.qualityId)
                        val resolved = StreamSniffer.resolvePlayableStream(
                            context = appContext,
                            mediaKey = refreshed.id,
                            mediaType = refreshed.mediaType,
                            tmdbId = refreshed.tmdbId,
                            imdbId = refreshed.imdbId,
                            season = refreshed.seasonNumber,
                            episode = refreshed.episodeNumber,
                            preferredProviderId = refreshed.providerId,
                            targetQuality = quality
                        ).getOrThrow()
                        if (resolved.capturedSubtitles.isNotEmpty()) {
                            val existingSubs = pendingCapturedSubs[refreshed.id].orEmpty()
                            pendingCapturedSubs[refreshed.id] = (existingSubs + resolved.capturedSubtitles).distinctBy { it.url }
                        }
                        val ready = refreshed.copy(
                            providerId = resolved.providerId,
                            streamUrl = resolved.url,
                            headers = resolved.headers,
                            isHls = resolved.isHls,
                            status = DownloadStatus.DOWNLOADING
                        )
                        store.upsert(ready)
                        if (ready.isHls || ready.streamUrl.contains(".m3u8", ignoreCase = true)) {
                            downloadHlsStream(ready)
                        } else {
                            downloadDirectFile(ready)
                        }
                    } else {
                        throw httpErr
                    }
                }
            } catch (ce: CancellationException) {
                // Keep PAUSED state if user explicitly paused/canceled
                if (!pausedOrCanceledIds.contains(current.id)) {
                    store.findById(current.id)?.let { latest ->
                        if (latest.status != DownloadStatus.PAUSED && latest.status != DownloadStatus.COMPLETED) {
                            store.upsert(latest.copy(status = DownloadStatus.PAUSED))
                        }
                    }
                }
                throw ce
            } catch (err: Throwable) {
                if (!pausedOrCanceledIds.contains(current.id)) {
                    val latest = store.findById(current.id) ?: current
                    store.upsert(
                        latest.copy(
                            status = DownloadStatus.FAILED,
                            errorMessage = err.localizedMessage ?: "Download interrupted — tap Retry"
                        )
                    )
                }
            } finally {
                activeJobs.remove(initialItem.id)
            }
        }
        activeJobs[initialItem.id] = job
    }

    private suspend fun downloadDirectFile(startItem: DownloadItem) {
        val rootDir = store.getRootDownloadsDir()
        val ext = when {
            startItem.streamUrl.contains(".webm", ignoreCase = true) -> "webm"
            startItem.streamUrl.contains(".mkv", ignoreCase = true) -> "mkv"
            else -> "mp4"
        }
        val finalFile = File(rootDir, "${startItem.id}.$ext")
        val partFile = File(rootDir, "${startItem.id}.$ext.part")

        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        val reqBuilder = Request.Builder().url(startItem.streamUrl)
        startItem.headers.forEach { (k, v) -> if (v.isNotBlank()) reqBuilder.header(k, v) }
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            if (response.code == 403 || response.code == 410 || response.code == 404) {
                throw HttpExpiredException("Stream link expired (HTTP ${response.code})")
            }
            if (!response.isSuccessful && response.code != 416) {
                throw IOException("Server returned HTTP ${response.code}")
            }

            // Verify Content-Type isn't an HLS playlist disguised without .m3u8 extension
            val contentType = response.header("Content-Type")?.lowercase().orEmpty()
            if (contentType.contains("mpegurl")) {
                response.close()
                downloadHlsStream(startItem.copy(isHls = true))
                return
            }

            val body = response.body ?: throw IOException("Empty video response")
            val isPartial = response.code == 206
            val append = isPartial && existingBytes > 0L
            if (!append) {
                existingBytes = 0L
            }

            val bodyLength = body.contentLength()
            val totalBytes = if (bodyLength > 0L) existingBytes + bodyLength else startItem.totalBytes
            var downloaded = existingBytes
            var lastUiUpdateMs = 0L

            var latestItem = startItem.copy(
                status = DownloadStatus.DOWNLOADING,
                downloadedBytes = downloaded,
                totalBytes = totalBytes,
                progressPercent = calcPercent(downloaded, totalBytes),
                errorMessage = null
            )
            store.upsert(latestItem)

            body.byteStream().use { input ->
                FileOutputStream(partFile, append).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastUiUpdateMs >= 260L) {
                            lastUiUpdateMs = now
                            latestItem = latestItem.copy(
                                downloadedBytes = downloaded,
                                totalBytes = totalBytes,
                                progressPercent = calcPercent(downloaded, totalBytes)
                            )
                            store.upsert(latestItem)
                        }
                    }
                    output.flush()
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            val existingConfig = store.getMediaSubtitleConfig(latestItem.id)
            val downloadedSubs = resolveAndDownloadSubtitles(latestItem)
            val mergedSubs = (existingConfig.validTracks + downloadedSubs).distinctBy { it.localPath }
            val primarySub = existingConfig.activeTrack ?: mergedSubs.firstOrNull()
            val finalSize = finalFile.length()
            store.upsert(
                latestItem.copy(
                    status = DownloadStatus.COMPLETED,
                    localPath = finalFile.absolutePath,
                    subtitlePath = primarySub?.localPath.orEmpty(),
                    subtitleLabel = primarySub?.label.orEmpty(),
                    subtitleTracks = mergedSubs,
                    selectedSubtitleTrackId = existingConfig.selectedTrackId ?: primarySub?.id,
                    subtitleOffsetMs = existingConfig.offsetMs,
                    downloadedBytes = finalSize,
                    totalBytes = finalSize,
                    progressPercent = 100,
                    errorMessage = null
                )
            )
            store.upsertMediaSubtitleConfig(
                existingConfig.copy(
                    tracks = mergedSubs,
                    selectedTrackId = existingConfig.selectedTrackId ?: primarySub?.id
                )
            )
        }
    }

    private suspend fun downloadHlsStream(startItem: DownloadItem) {
        val itemDir = store.getItemDir(startItem.id)
        val requestedQuality = StreamQuality.fromId(startItem.qualityId)

        var playlistUrl = startItem.streamUrl
        var playlistText = fetchText(playlistUrl, startItem.headers)
        var qualityLabel = startItem.resolvedQualityLabel
        val hlsSubtitleTracks = mutableListOf<OfflineSubtitleTrack>()

        // If Master Playlist, extract #EXT-X-MEDIA:TYPE=SUBTITLES and choose video variant
        if (playlistText.contains("#EXT-X-STREAM-INF")) {
            hlsSubtitleTracks.addAll(
                extractAndDownloadHlsSubtitles(
                    masterUrl = playlistUrl,
                    masterText = playlistText,
                    headers = startItem.headers,
                    downloadId = startItem.id
                )
            )
            val selected = selectBestHlsVariant(playlistUrl, playlistText, requestedQuality)
            if (selected != null) {
                playlistUrl = selected.url
                qualityLabel = selected.label
                playlistText = fetchText(playlistUrl, startItem.headers)
            }
        }

        val lines = playlistText.lines()
        val rewrittenLines = mutableListOf<String>()
        val segmentTasks = mutableListOf<HlsAssetTask>()

        var segIndex = 0
        var keyIndex = 0
        var mapIndex = 0

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("#EXT-X-KEY", ignoreCase = true)) {
                val uriAttr = extractQuotedAttr(line, "URI")
                if (!uriAttr.isNullOrBlank()) {
                    val keyUrl = resolveUrl(playlistUrl, uriAttr)
                    val localKeyName = "key_${keyIndex++}.bin"
                    segmentTasks.add(HlsAssetTask(keyUrl, File(itemDir, localKeyName), isMediaSegment = false))
                    rewrittenLines.add(replaceQuotedAttr(line, "URI", localKeyName))
                } else {
                    rewrittenLines.add(line)
                }
            } else if (line.startsWith("#EXT-X-MAP", ignoreCase = true)) {
                val uriAttr = extractQuotedAttr(line, "URI")
                if (!uriAttr.isNullOrBlank()) {
                    val mapUrl = resolveUrl(playlistUrl, uriAttr)
                    val localMapName = "init_${mapIndex++}.mp4"
                    segmentTasks.add(HlsAssetTask(mapUrl, File(itemDir, localMapName), isMediaSegment = false))
                    rewrittenLines.add(replaceQuotedAttr(line, "URI", localMapName))
                } else {
                    rewrittenLines.add(line)
                }
            } else if (line.startsWith("#")) {
                rewrittenLines.add(line)
            } else {
                val segUrl = resolveUrl(playlistUrl, line)
                val ext = guessSegmentExtension(segUrl)
                val localSegName = "seg_${segIndex.toString().padStart(5, '0')}.$ext"
                segIndex++
                segmentTasks.add(HlsAssetTask(segUrl, File(itemDir, localSegName), isMediaSegment = true))
                rewrittenLines.add(localSegName)
            }
        }

        val mediaSegmentCount = segmentTasks.count { it.isMediaSegment }
        if (mediaSegmentCount == 0) {
            throw IOException("HLS playlist contained no playable video segments")
        }

        var downloadedBytes = segmentTasks.sumOf { task ->
            if (task.targetFile.exists()) task.targetFile.length() else 0L
        }
        var completedCount = segmentTasks.count { it.isMediaSegment && it.targetFile.exists() && it.targetFile.length() > 0L }

        var latestItem = startItem.copy(
            isHls = true,
            resolvedQualityLabel = qualityLabel,
            status = DownloadStatus.DOWNLOADING,
            downloadedBytes = downloadedBytes,
            totalSegments = mediaSegmentCount,
            completedSegments = completedCount,
            progressPercent = ((completedCount * 100) / mediaSegmentCount).coerceIn(0, 99),
            errorMessage = null
        )
        store.upsert(latestItem)

        var lastUiUpdateMs = 0L
        for (task in segmentTasks) {
            coroutineContext.ensureActive()
            if (task.targetFile.exists() && task.targetFile.length() > 0L) {
                continue
            }

            val bytesWritten = downloadAssetFile(task.url, task.targetFile, startItem.headers)
            downloadedBytes += bytesWritten
            if (task.isMediaSegment) {
                completedCount++
            }

            val avgSegSize = if (completedCount > 0) downloadedBytes / completedCount else 0L
            val estimatedTotal = if (avgSegSize > 0L) avgSegSize * mediaSegmentCount else 0L
            val pct = ((completedCount * 100) / mediaSegmentCount).coerceIn(0, 99)

            val now = System.currentTimeMillis()
            if (now - lastUiUpdateMs >= 260L || completedCount == mediaSegmentCount) {
                lastUiUpdateMs = now
                latestItem = latestItem.copy(
                    downloadedBytes = downloadedBytes,
                    totalBytes = estimatedTotal,
                    completedSegments = completedCount,
                    totalSegments = mediaSegmentCount,
                    progressPercent = pct
                )
                store.upsert(latestItem)
            }
        }

        // Write clean offline index.m3u8 referencing only local files
        val localPlaylistFile = File(itemDir, "index.m3u8")
        localPlaylistFile.writeText(rewrittenLines.joinToString("\n") + "\n")

        val existingConfig = store.getMediaSubtitleConfig(latestItem.id)
        val savedSubTracks = resolveAndDownloadSubtitles(
            item = latestItem,
            preDownloadedTracks = hlsSubtitleTracks
        )
        val mergedSubs = (existingConfig.validTracks + savedSubTracks).distinctBy { it.localPath }
        val primarySub = existingConfig.activeTrack ?: mergedSubs.firstOrNull()

        val totalDirBytes = itemDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        store.upsert(
            latestItem.copy(
                status = DownloadStatus.COMPLETED,
                localPath = localPlaylistFile.absolutePath,
                subtitlePath = primarySub?.localPath.orEmpty(),
                subtitleLabel = primarySub?.label.orEmpty(),
                subtitleTracks = mergedSubs,
                selectedSubtitleTrackId = existingConfig.selectedTrackId ?: primarySub?.id,
                subtitleOffsetMs = existingConfig.offsetMs,
                downloadedBytes = totalDirBytes,
                totalBytes = totalDirBytes,
                completedSegments = mediaSegmentCount,
                totalSegments = mediaSegmentCount,
                progressPercent = 100,
                errorMessage = null
            )
        )
        store.upsertMediaSubtitleConfig(
            existingConfig.copy(
                tracks = mergedSubs,
                selectedTrackId = existingConfig.selectedTrackId ?: primarySub?.id
            )
        )
    }

    private fun resolveAndDownloadSubtitles(
        item: DownloadItem,
        preDownloadedTracks: List<OfflineSubtitleTrack> = emptyList()
    ): List<OfflineSubtitleTrack> {
        return runCatching {
            val subDir = store.getSubtitlesDir(item.id)
            val captured = pendingCapturedSubs.remove(item.id).orEmpty()
            val needFallback = (preDownloadedTracks.size + captured.size) == 0
            val fallback = if (needFallback) {
                SubtitleFetcher.fetchFallbackSubtitleCandidates(
                    client = client,
                    mediaType = item.mediaType,
                    tmdbId = item.tmdbId,
                    imdbId = item.imdbId,
                    seasonNumber = item.seasonNumber,
                    episodeNumber = item.episodeNumber
                )
            } else emptyList()

            val downloaded = SubtitleFetcher.downloadSubtitlesToDir(
                client = client,
                subtitlesDir = subDir,
                capturedTracks = captured,
                fallbackCandidates = fallback
            )
            (preDownloadedTracks + downloaded).distinctBy { it.localPath }
        }.getOrDefault(preDownloadedTracks)
    }

    private fun extractAndDownloadHlsSubtitles(
        masterUrl: String,
        masterText: String,
        headers: Map<String, String>,
        downloadId: String
    ): List<OfflineSubtitleTrack> {
        val out = mutableListOf<OfflineSubtitleTrack>()
        val subDir = store.getSubtitlesDir(downloadId)
        var idx = 1
        masterText.lines().forEach { rawLine ->
            if (out.size >= 4) return@forEach
            val line = rawLine.trim()
            if (!line.startsWith("#EXT-X-MEDIA", ignoreCase = true)) return@forEach
            if (!line.contains("TYPE=SUBTITLES", ignoreCase = true)) return@forEach
            val uriAttr = extractQuotedAttr(line, "URI") ?: return@forEach
            val lang = extractQuotedAttr(line, "LANGUAGE")?.lowercase().orEmpty().ifBlank { "en" }
            val name = extractQuotedAttr(line, "NAME")?.ifBlank { null }
                ?: SubtitleFetcher.languageNameFor(lang)
            val subPlaylistUrl = resolveUrl(masterUrl, uriAttr)

            runCatching {
                val body = fetchText(subPlaylistUrl, headers)
                val vttText = if (body.contains("#EXTM3U")) {
                    val segUrls = body.lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && !it.startsWith("#") }
                        .map { resolveUrl(subPlaylistUrl, it) }
                    if (segUrls.isEmpty()) return@runCatching
                    val merged = StringBuilder("WEBVTT\n\n")
                    segUrls.forEach { segUrl ->
                        val chunk = fetchText(segUrl, headers)
                            .removePrefix("\uFEFF")
                            .replace(Regex("^WEBVTT[^\\n]*\\n+", RegexOption.IGNORE_CASE), "")
                        merged.append(chunk).append("\n\n")
                    }
                    merged.toString()
                } else {
                    body
                }

                if (SubtitleParser.looksLikeSubtitleContent(vttText) && SubtitleParser.parse(vttText).isNotEmpty()) {
                    val safeLang = lang.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "en" }
                    val trackId = "hls_${idx}_${safeLang}"
                    val outFile = File(subDir, "$trackId.vtt")
                    outFile.writeText(vttText, Charsets.UTF_8)
                    out.add(
                        OfflineSubtitleTrack(
                            id = trackId,
                            language = safeLang,
                            label = name,
                            localPath = outFile.absolutePath,
                            format = "vtt",
                            sourceUrl = subPlaylistUrl
                        )
                    )
                    idx++
                }
            }
        }
        return out
    }

    private fun fetchText(url: String, headers: Map<String, String>): String {
        val reqBuilder = Request.Builder().url(url)
        headers.forEach { (k, v) -> if (v.isNotBlank()) reqBuilder.header(k, v) }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (resp.code == 403 || resp.code == 410 || resp.code == 404) {
                throw HttpExpiredException("Playlist link expired (HTTP ${resp.code})")
            }
            if (!resp.isSuccessful) {
                throw IOException("Failed to fetch playlist (HTTP ${resp.code})")
            }
            return resp.body?.string() ?: throw IOException("Empty playlist body")
        }
    }

    private fun downloadAssetFile(
        url: String,
        target: File,
        headers: Map<String, String>
    ): Long {
        val temp = File(target.parentFile, "${target.name}.tmp")
        val reqBuilder = Request.Builder().url(url)
        headers.forEach { (k, v) -> if (v.isNotBlank()) reqBuilder.header(k, v) }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (resp.code == 403 || resp.code == 410) {
                throw HttpExpiredException("Segment expired (HTTP ${resp.code})")
            }
            if (!resp.isSuccessful) {
                throw IOException("Segment download failed (HTTP ${resp.code})")
            }
            val body = resp.body ?: throw IOException("Empty segment body")
            var written = 0L
            body.byteStream().use { input ->
                FileOutputStream(temp).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        written += read
                    }
                    output.flush()
                }
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            return written
        }
    }

    private data class HlsVariant(
        val url: String,
        val heightPx: Int,
        val bandwidth: Long,
        val label: String
    )

    private data class HlsAssetTask(
        val url: String,
        val targetFile: File,
        val isMediaSegment: Boolean
    )

    private class HttpExpiredException(message: String) : IOException(message)

    private fun selectBestHlsVariant(
        masterUrl: String,
        masterText: String,
        requestedQuality: StreamQuality
    ): HlsVariant? {
        val lines = masterText.lines()
        val variants = mutableListOf<HlsVariant>()
        for (i in lines.indices) {
            val line = lines[i].trim()
            if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                val nextUriLine = lines.drop(i + 1).firstOrNull {
                    val t = it.trim()
                    t.isNotEmpty() && !t.startsWith("#")
                }?.trim() ?: continue

                val resMatch = Regex("RESOLUTION=\\d+x(\\d+)", RegexOption.IGNORE_CASE).find(line)
                val height = resMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val bwMatch = Regex("BANDWIDTH=(\\d+)", RegexOption.IGNORE_CASE).find(line)
                val bandwidth = bwMatch?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                val label = if (height > 0) "${height}p" else if (requestedQuality != StreamQuality.AUTO) requestedQuality.label else "Auto"
                variants.add(
                    HlsVariant(
                        url = resolveUrl(masterUrl, nextUriLine),
                        heightPx = height,
                        bandwidth = bandwidth,
                        label = label
                    )
                )
            }
        }
        if (variants.isEmpty()) return null

        return if (requestedQuality == StreamQuality.AUTO || requestedQuality.heightPx <= 0) {
            variants.maxWithOrNull(compareBy<HlsVariant> { it.heightPx }.thenBy { it.bandwidth })
        } else {
            val targetH = requestedQuality.heightPx
            val withResolution = variants.filter { it.heightPx > 0 }
            if (withResolution.isNotEmpty()) {
                withResolution.minByOrNull { abs(it.heightPx - targetH) }
            } else {
                when (requestedQuality) {
                    StreamQuality.Q480 -> variants.minByOrNull { it.bandwidth }
                    StreamQuality.Q1080 -> variants.maxByOrNull { it.bandwidth }
                    else -> variants.sortedBy { it.bandwidth }[variants.size / 2]
                }
            }
        }
    }

    private fun resolveUrl(baseUrl: String, relative: String): String =
        runCatching { URI(baseUrl).resolve(relative).toString() }.getOrDefault(relative)

    private fun extractQuotedAttr(line: String, attrName: String): String? {
        val regex = Regex("$attrName=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
        return regex.find(line)?.groupValues?.getOrNull(1)
    }

    private fun replaceQuotedAttr(line: String, attrName: String, replacement: String): String {
        val regex = Regex("($attrName=\")([^\"]+)(\")", RegexOption.IGNORE_CASE)
        return regex.replace(line) { mr -> "${mr.groupValues[1]}$replacement${mr.groupValues[3]}" }
    }

    private fun guessSegmentExtension(url: String): String {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".m4s") -> "m4s"
            path.endsWith(".mp4") -> "mp4"
            path.endsWith(".aac") -> "aac"
            else -> "ts"
        }
    }

    private fun calcPercent(downloaded: Long, total: Long): Int {
        if (total <= 0L) return 0
        return ((downloaded * 100L) / total).toInt().coerceIn(0, 99)
    }

    companion object {
        @Volatile
        private var instance: DownloadEngine? = null

        fun getInstance(context: Context): DownloadEngine {
            return instance ?: synchronized(this) {
                instance ?: DownloadEngine(context.applicationContext).also { instance = it }
            }
        }
    }
}
