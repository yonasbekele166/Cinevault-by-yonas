package com.example.models

import java.io.File
import java.util.Locale

enum class DownloadStatus(val label: String) {
    RESOLVING("Finding stream..."),
    QUEUED("Queued"),
    DOWNLOADING("Downloading"),
    PAUSED("Paused"),
    COMPLETED("Downloaded"),
    FAILED("Failed")
}

data class CapturedSubtitleTrack(
    val mediaKey: String,
    val providerId: String,
    val url: String,
    val label: String = "English",
    val language: String = "en",
    val headers: Map<String, String> = emptyMap(),
    val capturedAtMs: Long = System.currentTimeMillis()
)

data class CapturedStreamInfo(
    val mediaKey: String,
    val providerId: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val isHls: Boolean = url.contains(".m3u8", ignoreCase = true),
    val capturedSubtitles: List<CapturedSubtitleTrack> = emptyList(),
    val capturedAtMs: Long = System.currentTimeMillis()
)

data class OfflineSubtitleTrack(
    val id: String,
    val language: String,
    val label: String,
    val localPath: String,
    val format: String = "vtt",
    val sourceUrl: String = ""
) {
    val fileExists: Boolean
        get() = localPath.isNotBlank() && File(localPath).let { it.exists() && it.length() > 0L }
}

data class DownloadItem(
    val id: String,
    val tmdbId: Int,
    val imdbId: String? = null,
    val mediaType: MediaType,
    val title: String,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
    val episodeTitle: String? = null,
    val qualityId: String = StreamQuality.AUTO.id,
    val resolvedQualityLabel: String = "Auto",
    val providerId: String = "vidlink",
    val streamUrl: String = "",
    val headers: Map<String, String> = emptyMap(),
    val isHls: Boolean = false,
    val localPath: String = "",
    val subtitlePath: String = "",
    val subtitleLabel: String = "",
    val subtitleTracks: List<OfflineSubtitleTrack> = emptyList(),
    val selectedSubtitleTrackId: String? = null,
    val subtitleOffsetMs: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val progressPercent: Int = 0,
    val completedSegments: Int = 0,
    val totalSegments: Int = 0,
    val errorMessage: String? = null,
    val statusNote: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val isTv: Boolean
        get() = mediaType == MediaType.TV

    val displaySubtitle: String
        get() = if (isTv) {
            val code = "S${seasonNumber.toString().padStart(2, '0')}E${episodeNumber.toString().padStart(2, '0')}"
            if (!episodeTitle.isNullOrBlank()) "$code • $episodeTitle" else code
        } else {
            "Movie • $resolvedQualityLabel"
        }

    val formattedSize: String
        get() = when {
            status == DownloadStatus.COMPLETED && downloadedBytes > 0L -> formatFileSize(downloadedBytes)
            totalBytes > 0L -> formatFileSize(totalBytes)
            downloadedBytes > 0L -> formatFileSize(downloadedBytes)
            else -> "Pending"
        }

    val formattedProgress: String
        get() {
            val downStr = formatFileSize(downloadedBytes)
            return if (totalBytes > 0L) {
                "$downStr / ${formatFileSize(totalBytes)}"
            } else if (totalSegments > 0) {
                "$downStr • $completedSegments/$totalSegments parts"
            } else if (downloadedBytes > 0L) {
                downStr
            } else {
                status.label
            }
        }

    val isPlayableOffline: Boolean
        get() = status == DownloadStatus.COMPLETED &&
            localPath.isNotBlank() &&
            File(localPath).let { it.exists() && it.length() > 0L }

    val availableSubtitleTracks: List<OfflineSubtitleTrack>
        get() {
            val existing = subtitleTracks.filter { it.fileExists }
            if (existing.isNotEmpty()) return existing
            if (subtitlePath.isNotBlank() && File(subtitlePath).let { it.exists() && it.length() > 0L }) {
                val ext = subtitlePath.substringAfterLast('.', "vtt").lowercase()
                return listOf(
                    OfflineSubtitleTrack(
                        id = "primary",
                        language = "en",
                        label = subtitleLabel.ifBlank { "Subtitles" },
                        localPath = subtitlePath,
                        format = ext
                    )
                )
            }
            return emptyList()
        }

    val activeSubtitleTrack: OfflineSubtitleTrack?
        get() {
            val tracks = availableSubtitleTracks
            if (tracks.isEmpty()) return null
            val selected = selectedSubtitleTrackId
            if (selected == SUBTITLE_OFF_ID) return null
            if (!selected.isNullOrBlank()) {
                tracks.firstOrNull { it.id == selected }?.let { return it }
            }
            return tracks.first()
        }

    val hasOfflineSubtitles: Boolean
        get() = availableSubtitleTracks.isNotEmpty()

    companion object {
        const val SUBTITLE_OFF_ID = "__off__"

        fun idFor(
            mediaType: MediaType,
            tmdbId: Int,
            seasonNumber: Int = 0,
            episodeNumber: Int = 0
        ): String = if (mediaType == MediaType.TV) {
            "tv_${tmdbId}_s${seasonNumber.coerceAtLeast(1)}_e${episodeNumber.coerceAtLeast(1)}"
        } else {
            "movie_${tmdbId}"
        }
    }
}

data class MediaSubtitleConfig(
    val mediaKey: String,
    val tracks: List<OfflineSubtitleTrack> = emptyList(),
    val selectedTrackId: String? = null,
    val ccEnabled: Boolean = true,
    val offsetMs: Long = 0L
) {
    val validTracks: List<OfflineSubtitleTrack>
        get() = tracks.filter { it.fileExists }

    val activeTrack: OfflineSubtitleTrack?
        get() {
            if (!ccEnabled) return null
            val valid = validTracks
            if (valid.isEmpty()) return null
            val sel = selectedTrackId
            if (sel == DownloadItem.SUBTITLE_OFF_ID) return null
            if (!sel.isNullOrBlank()) {
                valid.firstOrNull { it.id == sel }?.let { return it }
            }
            return valid.first()
        }
}

fun formatSubtitleOffset(offsetMs: Long): String {
    val roundedTenths = kotlin.math.round(offsetMs / 100.0).toLong()
    if (roundedTenths == 0L) return "0.0s"
    val absTenths = kotlin.math.abs(roundedTenths)
    val whole = absTenths / 10L
    val frac = absTenths % 10L
    val sign = if (roundedTenths > 0L) "+" else "-"
    return "$sign$whole.${frac}s"
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
    }
}
