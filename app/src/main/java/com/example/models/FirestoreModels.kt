package com.example.models

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class WatchlistItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tmdbId: Long = 0L,
    val mediaType: String = "movie",
    val title: String = "",
    val posterPath: String = "",
    val backdropPath: String = "",
    val voteAverage: Double = 0.0,
    val releaseYear: String = "",
    val overview: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toMediaItem(): TmdbMediaItem = TmdbMediaItem(
        id = tmdbId.toInt(),
        title = if (mediaType == "movie") title else null,
        name = if (mediaType == "tv") title else null,
        overview = overview,
        posterPath = posterPath.ifBlank { null },
        backdropPath = backdropPath.ifBlank { null },
        voteAverage = voteAverage,
        releaseDate = if (mediaType == "movie") releaseYear else null,
        firstAirDate = if (mediaType == "tv") releaseYear else null,
        mediaTypeRaw = mediaType
    )

    companion object {
        fun docIdFor(mediaType: MediaType, tmdbId: Int): String = "${mediaType.apiValue}_$tmdbId"

        fun toCreateMap(
            userId: String,
            tmdbId: Int,
            mediaType: MediaType,
            title: String,
            posterPath: String?,
            backdropPath: String?,
            voteAverage: Double,
            releaseYear: String,
            overview: String
        ): Map<String, Any> = buildMap {
            put("userId", userId)
            put("tmdbId", tmdbId.toLong())
            put("mediaType", mediaType.apiValue)
            put("title", title.take(200).ifBlank { "Untitled" })
            posterPath?.takeIf { it.isNotBlank() }?.let { put("posterPath", it.take(300)) }
            backdropPath?.takeIf { it.isNotBlank() }?.let { put("backdropPath", it.take(300)) }
            put("voteAverage", voteAverage.coerceIn(0.0, 10.0))
            releaseYear.takeIf { it.isNotBlank() }?.let { put("releaseYear", it.take(10)) }
            overview.takeIf { it.isNotBlank() }?.let { put("overview", it.take(2000)) }
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ContinueWatchingItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tmdbId: Long = 0L,
    val imdbId: String = "",
    val mediaType: String = "movie",
    val title: String = "",
    val posterPath: String = "",
    val backdropPath: String = "",
    val seasonNumber: Long = 0L,
    val episodeNumber: Long = 0L,
    val episodeTitle: String = "",
    val preferredServerId: String = "vidlink",
    val progressSeconds: Long = 0L,
    val durationSeconds: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val progressFraction: Float
        get() = if (durationSeconds > 0L) {
            (progressSeconds.toFloat() / durationSeconds.toFloat()).coerceIn(0.02f, 1f)
        } else {
            0.15f
        }

    companion object {
        fun docIdFor(mediaType: MediaType, tmdbId: Int): String = "${mediaType.apiValue}_$tmdbId"

        fun toCreateMap(
            userId: String,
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
        ): Map<String, Any> = buildMap {
            put("userId", userId)
            put("tmdbId", tmdbId.toLong())
            imdbId?.takeIf { it.isNotBlank() }?.let { put("imdbId", it.take(30)) }
            put("mediaType", mediaType.apiValue)
            put("title", title.take(200).ifBlank { "Untitled" })
            posterPath?.takeIf { it.isNotBlank() }?.let { put("posterPath", it.take(300)) }
            backdropPath?.takeIf { it.isNotBlank() }?.let { put("backdropPath", it.take(300)) }
            put("seasonNumber", seasonNumber.coerceIn(0, 1000).toLong())
            put("episodeNumber", episodeNumber.coerceIn(0, 10000).toLong())
            episodeTitle?.takeIf { it.isNotBlank() }?.let { put("episodeTitle", it.take(200)) }
            put("preferredServerId", preferredServerId.take(64).ifBlank { "vidlink" })
            put("progressSeconds", progressSeconds.coerceIn(0L, 86400L))
            put("durationSeconds", durationSeconds.coerceIn(0L, 86400L))
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }

        fun toUpdateMap(
            imdbId: String?,
            title: String,
            posterPath: String?,
            backdropPath: String?,
            seasonNumber: Int,
            episodeNumber: Int,
            episodeTitle: String?,
            preferredServerId: String,
            progressSeconds: Long,
            durationSeconds: Long
        ): Map<String, Any> = buildMap {
            imdbId?.takeIf { it.isNotBlank() }?.let { put("imdbId", it.take(30)) }
            put("title", title.take(200).ifBlank { "Untitled" })
            posterPath?.takeIf { it.isNotBlank() }?.let { put("posterPath", it.take(300)) }
            backdropPath?.takeIf { it.isNotBlank() }?.let { put("backdropPath", it.take(300)) }
            put("seasonNumber", seasonNumber.coerceIn(0, 1000).toLong())
            put("episodeNumber", episodeNumber.coerceIn(0, 10000).toLong())
            episodeTitle?.takeIf { it.isNotBlank() }?.let { put("episodeTitle", it.take(200)) }
            put("preferredServerId", preferredServerId.take(64).ifBlank { "vidlink" })
            put("progressSeconds", progressSeconds.coerceIn(0L, 86400L))
            put("durationSeconds", durationSeconds.coerceIn(0L, 86400L))
            put("updatedAt", FieldValue.serverTimestamp())
        }
    }
}
