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
import kotlinx.coroutines.delay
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
 * - Per-segment exponential backoff retries (up to 5 attempts) with proper User-Agent / Referer headers
 * - Automatic alternative quality & multi-server fallback when segments fail or expire
 * - Pause, Resume, Cancel, Retry (preserving downloaded segments/bytes), and Delete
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
            status = if (validCached != null) DownloadStatus.DOWNLOADING else DownloadStatus.RESOLVING,
            statusNote = if (validCached != null) "Starting download..." else "Finding stream..."
        )
        store.upsert(item)
        launchDownloadJob(item)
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
                errorMessage = null,
                statusNote = null
            )
        )
    }

    fun resumeDownload(downloadId: String) {
        val current = store.findById(downloadId) ?: return
        if (current.status == DownloadStatus.COMPLETED || current.status == DownloadStatus.DOWNLOADING) return
        pausedOrCanceledIds.remove(downloadId)
        val resumeNote = if (current.completedSegments > 0 && current.totalSegments > 0) {
            "Resuming from part ${current.completedSegments + 1}/${current.totalSegments}..."
        } else if (current.downloadedBytes > 0L) {
            "Resuming download..."
        } else {
            null
        }
        val next = current.copy(
            status = if (current.streamUrl.isBlank()) DownloadStatus.RESOLVING else DownloadStatus.DOWNLOADING,
            errorMessage = null,
            statusNote = resumeNote
        )
        store.upsert(next)
        launchDownloadJob(next)
    }

    fun retryDownload(downloadId: String) {
        val current = store.findById(downloadId) ?: return
        pausedOrCanceledIds.remove(downloadId)
        activeJobs[downloadId]?.cancel()
        val resumeNote = if (current.completedSegments > 0 && current.totalSegments > 0) {
            "Resuming from part ${current.completedSegments + 1}/${current.totalSegments}..."
        } else if (current.downloadedBytes > 0L) {
            "Resuming download..."
        } else {
            "Retrying download..."
        }
        val next = current.copy(
            status = if (current.streamUrl.isBlank()) DownloadStatus.RESOLVING else DownloadStatus.DOWNLOADING,
            errorMessage = null,
            statusNote = resumeNote
        )
        store.upsert(next)
        launchDownloadJob(next)
    }

    fun cancelOrDeleteDownload(downloadId: String) {
        pausedOrCanceledIds.add(downloadId)
        activeJobs.remove(downloadId)?.cancel()
        store.remove(downloadId)
    }

    private fun launchDownloadJob(initialItem: DownloadItem) {
        DownloadForegroundService.startIfPermitted(appContext)
        val job = scope.launch {
            var current = initialItem
            val failedProviders = linkedSetOf<String>()
            var triedSameProviderRefresh = false

            try {
                while (true) {
                    coroutineContext.ensureActive()
                    if (pausedOrCanceledIds.contains(current.id)) return@launch

                    // Step 1: Resolve playable stream URL if missing
                    if (current.streamUrl.isBlank()) {
                        val quality = StreamQuality.fromId(current.qualityId)
                        val targetProvider = if (current.providerId in failedProviders) {
                            StreamProviders.nextFallback(current.providerId, failedProviders)
                        } else {
                            StreamProviders.findById(current.providerId)
                        } ?: throw IOException("No remaining streaming servers available")

                        val resolvingNote = if (failedProviders.isNotEmpty()) {
                            "Trying fallback server (${targetProvider.name})..."
                        } else {
                            "Finding stream on ${targetProvider.name}..."
                        }
                        current = current.copy(
                            providerId = targetProvider.id,
                            status = DownloadStatus.RESOLVING,
                            errorMessage = null,
                            statusNote = resolvingNote
                        )
                        store.upsert(current)

                        val resolved = StreamSniffer.resolvePlayableStream(
                            context = appContext,
                            mediaKey = current.id,
                            mediaType = current.mediaType,
                            tmdbId = current.tmdbId,
                            imdbId = current.imdbId,
                            season = current.seasonNumber,
                            episode = current.episodeNumber,
                            preferredProviderId = targetProvider.id,
                            targetQuality = quality,
                            excludedProviderIds = failedProviders
                        )
                        val info = resolved.getOrElse { err ->
                            throw err
                        }
                        if (info.capturedSubtitles.isNotEmpty()) {
                            val existingSubs = pendingCapturedSubs[current.id].orEmpty()
                            pendingCapturedSubs[current.id] = (existingSubs + info.capturedSubtitles).distinctBy { it.url }
                        }
                        val switchedProvider = info.providerId != current.providerId
                        if (switchedProvider) {
                            clearHlsMediaFilesOnly(store.getItemDir(current.id))
                            File(store.getRootDownloadsDir(), "${current.id}.mp4.part").delete()
                        }
                        current = current.copy(
                            providerId = info.providerId,
                            streamUrl = info.url,
                            headers = info.headers,
                            isHls = info.isHls,
                            downloadedBytes = if (switchedProvider) 0L else current.downloadedBytes,
                            totalBytes = if (switchedProvider) 0L else current.totalBytes,
                            progressPercent = if (switchedProvider) 0 else current.progressPercent,
                            completedSegments = if (switchedProvider) 0 else current.completedSegments,
                            totalSegments = if (switchedProvider) 0 else current.totalSegments,
                            status = DownloadStatus.DOWNLOADING,
                            errorMessage = null,
                            statusNote = "Downloading via ${StreamProviders.findById(info.providerId).name}..."
                        )
                        store.upsert(current)
                    }

                    coroutineContext.ensureActive()

                    // Step 2: Execute either HLS or direct download, with automatic refresh & server fallback
                    try {
                        if (current.isHls || current.streamUrl.contains(".m3u8", ignoreCase = true)) {
                            downloadHlsStream(current)
                        } else {
                            downloadDirectFile(current)
                        }
                        return@launch
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (err: Throwable) {
                        if (pausedOrCanceledIds.contains(current.id)) return@launch
                        val latestSnapshot = store.findById(current.id) ?: current
                        val hasExistingProgress = latestSnapshot.completedSegments > 0 || latestSnapshot.downloadedBytes > 0L

                        // 2a. If link expired OR mid-stream failed after progress on this provider,
                        //     refresh the SAME provider once first so partial segments can resume seamlessly.
                        val shouldRefreshSameProvider = !triedSameProviderRefresh &&
                            (err is HttpExpiredException || hasExistingProgress)
                        if (shouldRefreshSameProvider) {
                            triedSameProviderRefresh = true
                            val sameProviderName = StreamProviders.findById(latestSnapshot.providerId).name
                            current = latestSnapshot.copy(
                                streamUrl = "",
                                headers = emptyMap(),
                                status = DownloadStatus.RESOLVING,
                                errorMessage = null,
                                statusNote = "Refreshing $sameProviderName stream link..."
                            )
                            store.upsert(current)
                            continue
                        }

                        // 2b. Exclude this provider and fall back to another configured server
                        //     among VidLink, VidFast, VidCore, and CineSrc.
                        failedProviders.add(latestSnapshot.providerId)
                        val nextProvider = StreamProviders.nextFallback(latestSnapshot.providerId, failedProviders)
                        if (nextProvider != null) {
                            // Clear mismatched segments from the failed server before switching servers
                            clearHlsMediaFilesOnly(store.getItemDir(latestSnapshot.id))
                            File(store.getRootDownloadsDir(), "${latestSnapshot.id}.mp4.part").delete()
                            triedSameProviderRefresh = false

                            val quality = StreamQuality.fromId(latestSnapshot.qualityId)
                            current = latestSnapshot.copy(
                                providerId = nextProvider.id,
                                resolvedQualityLabel = if (quality == StreamQuality.AUTO) "Auto (Best)" else quality.label,
                                streamUrl = "",
                                headers = emptyMap(),
                                downloadedBytes = 0L,
                                totalBytes = 0L,
                                progressPercent = 0,
                                completedSegments = 0,
                                totalSegments = 0,
                                status = DownloadStatus.RESOLVING,
                                errorMessage = null,
                                statusNote = "Switching server to ${nextProvider.name}..."
                            )
                            store.upsert(current)
                            continue
                        }

                        throw err
                    }
                }
            } catch (ce: CancellationException) {
                // Keep PAUSED state if user explicitly paused/canceled
                if (!pausedOrCanceledIds.contains(current.id)) {
                    store.findById(current.id)?.let { latest ->
                        if (latest.status != DownloadStatus.PAUSED && latest.status != DownloadStatus.COMPLETED) {
                            store.upsert(latest.copy(status = DownloadStatus.PAUSED, statusNote = null))
                        }
                    }
                }
                throw ce
            } catch (err: Throwable) {
                if (!pausedOrCanceledIds.contains(current.id)) {
                    val latest = store.findById(current.id) ?: current
                    val reason = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Download interrupted"
                    val friendlyMsg = if (latest.completedSegments > 0 && latest.totalSegments > 0) {
                        "$reason — tap Retry to resume (${latest.completedSegments}/${latest.totalSegments})"
                    } else if (latest.downloadedBytes > 0L) {
                        "$reason — tap Retry to resume"
                    } else {
                        "$reason — tap Retry"
                    }
                    store.upsert(
                        latest.copy(
                            status = DownloadStatus.FAILED,
                            errorMessage = friendlyMsg,
                            statusNote = null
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
        val requestHeaders = normalizeRequestHeaders(
            headers = startItem.headers,
            targetUrl = startItem.streamUrl,
            providerId = startItem.providerId
        )

        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        val reqBuilder = Request.Builder().url(startItem.streamUrl)
        requestHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            if (isExpiredHttpCode(response.code)) {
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
                errorMessage = null,
                statusNote = null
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
                    errorMessage = null,
                    statusNote = null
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
        val baseHeaders = normalizeRequestHeaders(
            headers = startItem.headers,
            targetUrl = startItem.streamUrl,
            providerId = startItem.providerId
        )

        val masterUrl = startItem.streamUrl
        val masterText = fetchTextWithRetry(masterUrl, baseHeaders)
        val hlsSubtitleTracks = mutableListOf<OfflineSubtitleTrack>()

        // If Master Playlist, extract subtitles and build ranked fallback list of quality variants
        if (masterText.contains("#EXT-X-STREAM-INF")) {
            hlsSubtitleTracks.addAll(
                extractAndDownloadHlsSubtitles(
                    masterUrl = masterUrl,
                    masterText = masterText,
                    headers = baseHeaders,
                    downloadId = startItem.id
                )
            )
            val variants = rankHlsVariants(masterUrl, masterText, requestedQuality)
            if (variants.isEmpty()) {
                val mediaItem = startItem.copy(headers = baseHeaders)
                downloadSingleHlsVariant(
                    itemDir = itemDir,
                    playlistUrl = masterUrl,
                    playlistText = masterText,
                    qualityLabel = startItem.resolvedQualityLabel,
                    startItem = mediaItem,
                    headers = baseHeaders,
                    hlsSubtitleTracks = hlsSubtitleTracks,
                    clearMismatchedSegments = false
                )
                return
            }

            var lastVariantError: Throwable? = null
            for ((index, variant) in variants.withIndex()) {
                coroutineContext.ensureActive()
                val variantHeaders = normalizeRequestHeaders(
                    headers = baseHeaders,
                    targetUrl = variant.url,
                    providerId = startItem.providerId
                )
                val isFallbackVariant = index > 0
                val variantStartItem = if (isFallbackVariant) {
                    // Switching quality on the same master playlist: discard partial segments from the failed quality
                    clearHlsMediaFilesOnly(itemDir)
                    val note = "Trying ${variant.label} quality..."
                    startItem.copy(
                        headers = variantHeaders,
                        resolvedQualityLabel = variant.label,
                        downloadedBytes = 0L,
                        totalBytes = 0L,
                        completedSegments = 0,
                        totalSegments = 0,
                        progressPercent = 0,
                        status = DownloadStatus.DOWNLOADING,
                        statusNote = note
                    ).also { store.upsert(it) }
                } else {
                    startItem.copy(
                        headers = variantHeaders,
                        resolvedQualityLabel = variant.label
                    )
                }

                try {
                    val variantText = fetchTextWithRetry(variant.url, variantHeaders)
                    downloadSingleHlsVariant(
                        itemDir = itemDir,
                        playlistUrl = variant.url,
                        playlistText = variantText,
                        qualityLabel = variant.label,
                        startItem = variantStartItem,
                        headers = variantHeaders,
                        hlsSubtitleTracks = hlsSubtitleTracks,
                        clearMismatchedSegments = isFallbackVariant
                    )
                    return
                } catch (ce: CancellationException) {
                    throw ce
                } catch (err: Throwable) {
                    lastVariantError = err
                    val snapshot = store.findById(startItem.id) ?: variantStartItem
                    // If primary quality already saved partial segments and expired, bubble up once so
                    // launchDownloadJob can refresh the same provider+quality and resume without losing segments.
                    if (!isFallbackVariant && err is HttpExpiredException && snapshot.completedSegments > 0) {
                        throw err
                    }
                }
            }
            throw lastVariantError ?: IOException("All stream quality variants failed")
        } else {
            downloadSingleHlsVariant(
                itemDir = itemDir,
                playlistUrl = masterUrl,
                playlistText = masterText,
                qualityLabel = startItem.resolvedQualityLabel,
                startItem = startItem.copy(headers = baseHeaders),
                headers = baseHeaders,
                hlsSubtitleTracks = hlsSubtitleTracks,
                clearMismatchedSegments = false
            )
        }
    }

    private suspend fun downloadSingleHlsVariant(
        itemDir: File,
        playlistUrl: String,
        playlistText: String,
        qualityLabel: String,
        startItem: DownloadItem,
        headers: Map<String, String>,
        hlsSubtitleTracks: List<OfflineSubtitleTrack>,
        clearMismatchedSegments: Boolean
    ) {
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

        // Only wipe existing segments if switching quality/server OR if a refreshed playlist has a completely different segment count
        val existingSegCount = itemDir.listFiles()?.count { it.name.startsWith("seg_") && it.length() > 0L } ?: 0
        if (clearMismatchedSegments || (existingSegCount > 0 && !shouldPreserveExistingSegments(startItem.totalSegments, mediaSegmentCount))) {
            clearHlsMediaFilesOnly(itemDir)
        }

        var downloadedBytes = segmentTasks.sumOf { task ->
            if (task.targetFile.exists()) task.targetFile.length() else 0L
        }
        var completedCount = segmentTasks.count {
            it.isMediaSegment && it.targetFile.exists() && it.targetFile.length() > 0L
        }

        var latestItem = startItem.copy(
            isHls = true,
            resolvedQualityLabel = qualityLabel,
            status = DownloadStatus.DOWNLOADING,
            downloadedBytes = downloadedBytes,
            totalSegments = mediaSegmentCount,
            completedSegments = completedCount,
            progressPercent = ((completedCount * 100) / mediaSegmentCount).coerceIn(0, 99),
            errorMessage = null,
            statusNote = null
        )
        store.upsert(latestItem)

        var lastUiUpdateMs = 0L
        var mediaSegmentCursor = 0
        for (task in segmentTasks) {
            coroutineContext.ensureActive()
            if (task.isMediaSegment) {
                mediaSegmentCursor++
            }
            if (task.targetFile.exists() && task.targetFile.length() > 0L) {
                continue
            }

            val segLabel = if (task.isMediaSegment) {
                "part $mediaSegmentCursor/$mediaSegmentCount"
            } else {
                "stream key"
            }

            val bytesWritten = downloadAssetFileWithRetry(
                url = task.url,
                target = task.targetFile,
                headers = headers,
                playlistUrl = playlistUrl,
                segmentLabel = segLabel,
                onRetryAttempt = { attempt, maxAttempts ->
                    latestItem = latestItem.copy(
                        statusNote = "Retrying $segLabel ($attempt/$maxAttempts)..."
                    )
                    store.upsert(latestItem)
                }
            )
            downloadedBytes += bytesWritten
            if (task.isMediaSegment) {
                completedCount++
            }

            val avgSegSize = if (completedCount > 0) downloadedBytes / completedCount else 0L
            val estimatedTotal = if (avgSegSize > 0L) avgSegSize * mediaSegmentCount else 0L
            val pct = ((completedCount * 100) / mediaSegmentCount).coerceIn(0, 99)

            val now = System.currentTimeMillis()
            if (now - lastUiUpdateMs >= 260L || completedCount == mediaSegmentCount || latestItem.statusNote != null) {
                lastUiUpdateMs = now
                latestItem = latestItem.copy(
                    downloadedBytes = downloadedBytes,
                    totalBytes = estimatedTotal,
                    completedSegments = completedCount,
                    totalSegments = mediaSegmentCount,
                    progressPercent = pct,
                    statusNote = null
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
                errorMessage = null,
                statusNote = null
            )
        )
        store.upsertMediaSubtitleConfig(
            existingConfig.copy(
                tracks = mergedSubs,
                selectedTrackId = existingConfig.selectedTrackId ?: primarySub?.id
            )
        )
    }

    private fun clearHlsMediaFilesOnly(itemDir: File) {
        if (!itemDir.exists()) return
        itemDir.listFiles()?.forEach { child ->
            if (child.isFile && (
                    child.name.startsWith("seg_") ||
                        child.name.startsWith("key_") ||
                        child.name.startsWith("init_") ||
                        child.name == "index.m3u8" ||
                        child.name.endsWith(".tmp")
                    )
            ) {
                child.delete()
            }
        }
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

    private suspend fun extractAndDownloadHlsSubtitles(
        masterUrl: String,
        masterText: String,
        headers: Map<String, String>,
        downloadId: String
    ): List<OfflineSubtitleTrack> {
        val out = mutableListOf<OfflineSubtitleTrack>()
        val subDir = store.getSubtitlesDir(downloadId)
        var idx = 1
        for (rawLine in masterText.lines()) {
            if (out.size >= 4) break
            val line = rawLine.trim()
            if (!line.startsWith("#EXT-X-MEDIA", ignoreCase = true)) continue
            if (!line.contains("TYPE=SUBTITLES", ignoreCase = true)) continue
            val uriAttr = extractQuotedAttr(line, "URI") ?: continue
            val lang = extractQuotedAttr(line, "LANGUAGE")?.lowercase().orEmpty().ifBlank { "en" }
            val name = extractQuotedAttr(line, "NAME")?.ifBlank { null }
                ?: SubtitleFetcher.languageNameFor(lang)
            val subPlaylistUrl = resolveUrl(masterUrl, uriAttr)

            runCatching {
                val body = fetchTextWithRetry(subPlaylistUrl, headers)
                val vttText = if (body.contains("#EXTM3U")) {
                    val segUrls = body.lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && !it.startsWith("#") }
                        .map { resolveUrl(subPlaylistUrl, it) }
                    if (segUrls.isEmpty()) return@runCatching
                    val merged = StringBuilder("WEBVTT\n\n")
                    for (segUrl in segUrls) {
                        val chunk = fetchTextWithRetry(segUrl, headers)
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

    private suspend fun fetchTextWithRetry(
        url: String,
        headers: Map<String, String>,
        maxAttempts: Int = 3
    ): String {
        var activeHeaders = headers
        var lastError: Throwable? = null
        var triedPlaylistReferer = false

        for (attempt in 1..maxAttempts) {
            coroutineContext.ensureActive()
            try {
                val reqBuilder = Request.Builder().url(url)
                activeHeaders.forEach { (k, v) -> if (v.isNotBlank()) reqBuilder.header(k, v) }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.code == 403 && !triedPlaylistReferer) {
                        val altHeaders = withOriginReferer(activeHeaders, url)
                        if (altHeaders != activeHeaders) {
                            triedPlaylistReferer = true
                            activeHeaders = altHeaders
                            throw RetryableHeaderException("HTTP 403; retrying with stream host Referer")
                        }
                    }
                    if (isExpiredHttpCode(resp.code)) {
                        throw HttpExpiredException("Playlist link expired (HTTP ${resp.code})")
                    }
                    if (!resp.isSuccessful) {
                        throw IOException("Failed to fetch playlist (HTTP ${resp.code})")
                    }
                    return resp.body?.string() ?: throw IOException("Empty playlist body")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (expired: HttpExpiredException) {
                throw expired
            } catch (err: Throwable) {
                lastError = err
                if (attempt < maxAttempts) {
                    delay(backoffDelayForAttemptMs(attempt))
                }
            }
        }
        throw lastError ?: IOException("Failed to fetch playlist")
    }

    private suspend fun downloadAssetFileWithRetry(
        url: String,
        target: File,
        headers: Map<String, String>,
        playlistUrl: String,
        segmentLabel: String,
        onRetryAttempt: (attempt: Int, maxAttempts: Int) -> Unit
    ): Long {
        val temp = File(target.parentFile, "${target.name}.tmp")
        var activeHeaders = headers
        var triedPlaylistReferer = false
        var lastError: Throwable? = null

        for (attempt in 1..MAX_SEGMENT_ATTEMPTS) {
            coroutineContext.ensureActive()
            if (attempt > 1) {
                onRetryAttempt(attempt, MAX_SEGMENT_ATTEMPTS)
            }
            if (temp.exists()) temp.delete()

            try {
                val reqBuilder = Request.Builder().url(url)
                activeHeaders.forEach { (k, v) -> if (v.isNotBlank()) reqBuilder.header(k, v) }

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.code == 403 && !triedPlaylistReferer) {
                        val altHeaders = withOriginReferer(activeHeaders, playlistUrl)
                        if (altHeaders != activeHeaders) {
                            triedPlaylistReferer = true
                            activeHeaders = altHeaders
                            throw RetryableSegmentException("HTTP 403; switching to playlist Referer")
                        }
                    }

                    if (isExpiredHttpCode(resp.code)) {
                        // Allow one quick retry on 403/404 in case of transient CDN edge hiccup; fail expired on second hit
                        if (attempt >= 2 || resp.code == 410) {
                            throw HttpExpiredException("Segment expired (HTTP ${resp.code})")
                        }
                        throw RetryableSegmentException("HTTP ${resp.code}")
                    }

                    if (!resp.isSuccessful) {
                        if (isRetryableHttpCode(resp.code) && attempt < MAX_SEGMENT_ATTEMPTS) {
                            throw RetryableSegmentException("HTTP ${resp.code}")
                        }
                        throw IOException("Segment download failed (HTTP ${resp.code})")
                    }

                    val body = resp.body ?: throw RetryableSegmentException("Empty segment body")
                    var written = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(temp).use { output ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                written += read
                            }
                            output.flush()
                        }
                    }

                    if (written <= 0L) {
                        throw RetryableSegmentException("Segment returned 0 bytes")
                    }

                    if (target.exists()) target.delete()
                    if (!temp.renameTo(target)) {
                        temp.copyTo(target, overwrite = true)
                        temp.delete()
                    }
                    return written
                }
            } catch (ce: CancellationException) {
                if (temp.exists()) temp.delete()
                throw ce
            } catch (expired: HttpExpiredException) {
                if (temp.exists()) temp.delete()
                throw expired
            } catch (err: Throwable) {
                if (temp.exists()) temp.delete()
                lastError = err
                if (attempt < MAX_SEGMENT_ATTEMPTS) {
                    delay(backoffDelayForAttemptMs(attempt))
                }
            }
        }

        val reason = lastError?.localizedMessage?.takeIf { it.isNotBlank() } ?: "network error"
        throw SegmentDownloadFailedException("Segment download failed ($segmentLabel: $reason)")
    }

    data class HlsVariant(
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
    private class RetryableSegmentException(message: String) : IOException(message)
    private class RetryableHeaderException(message: String) : IOException(message)
    private class SegmentDownloadFailedException(message: String) : IOException(message)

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
        const val MAX_SEGMENT_ATTEMPTS = 5

        @Volatile
        private var instance: DownloadEngine? = null

        fun getInstance(context: Context): DownloadEngine {
            return instance ?: synchronized(this) {
                instance ?: DownloadEngine(context.applicationContext).also { instance = it }
            }
        }

        fun backoffDelayForAttemptMs(attempt: Int): Long = when (attempt) {
            1 -> 600L
            2 -> 1200L
            3 -> 2400L
            else -> 4000L
        }

        fun isExpiredHttpCode(code: Int): Boolean =
            code == 401 || code == 403 || code == 404 || code == 410

        fun isRetryableHttpCode(code: Int): Boolean =
            code == 408 || code == 425 || code == 429 || code in 500..599

        fun shouldPreserveExistingSegments(previousTotalSegments: Int, newTotalSegments: Int): Boolean {
            if (previousTotalSegments <= 0) return true
            if (newTotalSegments <= 0) return false
            return abs(previousTotalSegments - newTotalSegments) <= 2
        }

        fun normalizeRequestHeaders(
            headers: Map<String, String>,
            targetUrl: String,
            providerId: String
        ): Map<String, String> {
            fun getIgnoreCase(key: String): String? =
                headers.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
                    ?.value
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }

            val provider = StreamProviders.findById(providerId)
            val fallbackReferer = "https://${provider.primaryDomain}/"
            val referer = getIgnoreCase("Referer") ?: fallbackReferer
            val origin = getIgnoreCase("Origin") ?: extractSchemeHost(referer) ?: extractSchemeHost(targetUrl) ?: "https://${provider.primaryDomain}"
            val userAgent = getIgnoreCase("User-Agent") ?: StreamSniffer.DEFAULT_BROWSER_USER_AGENT
            val accept = getIgnoreCase("Accept") ?: "*/*"

            return buildMap {
                headers.forEach { (k, v) ->
                    if (v.isNotBlank() &&
                        !k.equals("User-Agent", ignoreCase = true) &&
                        !k.equals("Referer", ignoreCase = true) &&
                        !k.equals("Origin", ignoreCase = true) &&
                        !k.equals("Accept", ignoreCase = true)
                    ) {
                        put(k, v)
                    }
                }
                put("User-Agent", userAgent)
                put("Referer", referer)
                put("Origin", origin)
                put("Accept", accept)
            }
        }

        fun withOriginReferer(headers: Map<String, String>, url: String): Map<String, String> {
            val origin = extractSchemeHost(url) ?: return headers
            val referer = "$origin/"
            val currentRef = headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
            if (currentRef == referer) return headers
            return headers.toMutableMap().apply {
                entries.removeAll { it.key.equals("Referer", ignoreCase = true) || it.key.equals("Origin", ignoreCase = true) }
                put("Referer", referer)
                put("Origin", origin)
            }
        }

        private fun extractSchemeHost(url: String): String? = runCatching {
            val uri = URI(url)
            val scheme = uri.scheme?.takeIf { it.isNotBlank() } ?: return@runCatching null
            val authority = uri.rawAuthority?.takeIf { it.isNotBlank() } ?: return@runCatching null
            "$scheme://$authority"
        }.getOrNull()

        fun resolveUrl(baseUrl: String, relative: String): String =
            runCatching { URI(baseUrl).resolve(relative).toString() }.getOrDefault(relative)

        fun rankHlsVariants(
            masterUrl: String,
            masterText: String,
            requestedQuality: StreamQuality
        ): List<HlsVariant> {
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
            if (variants.isEmpty()) return emptyList()

            val unique = variants.distinctBy { it.url }
            return if (requestedQuality == StreamQuality.AUTO || requestedQuality.heightPx <= 0) {
                unique.sortedWith(
                    compareByDescending<HlsVariant> { it.heightPx }.thenByDescending { it.bandwidth }
                )
            } else {
                val targetH = requestedQuality.heightPx
                val withResolution = unique.filter { it.heightPx > 0 }
                if (withResolution.isNotEmpty()) {
                    unique.sortedWith(
                        compareBy<HlsVariant> {
                            if (it.heightPx > 0) abs(it.heightPx - targetH) else Int.MAX_VALUE / 2
                        }.thenByDescending { it.bandwidth }
                    )
                } else {
                    when (requestedQuality) {
                        StreamQuality.Q480 -> unique.sortedBy { it.bandwidth }
                        StreamQuality.Q1080 -> unique.sortedByDescending { it.bandwidth }
                        else -> {
                            val byBw = unique.sortedBy { it.bandwidth }
                            val mid = byBw[byBw.size / 2]
                            listOf(mid) + byBw.filter { it.url != mid.url }
                        }
                    }
                }
            }
        }
    }
}
