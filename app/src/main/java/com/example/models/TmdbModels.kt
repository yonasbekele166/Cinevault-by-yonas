package com.example.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

enum class MediaType(val apiValue: String) {
    MOVIE("movie"),
    TV("tv");

    companion object {
        fun fromApi(value: String?): MediaType =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: MOVIE
    }
}

@JsonClass(generateAdapter = true)
data class TmdbPagedResponse(
    val page: Int = 1,
    val results: List<TmdbMediaItem> = emptyList(),
    @Json(name = "total_pages") val totalPages: Int = 1,
    @Json(name = "total_results") val totalResults: Int = 0
)

@JsonClass(generateAdapter = true)
data class TmdbMediaItem(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    val overview: String = "",
    @Json(name = "poster_path") val posterPath: String? = null,
    @Json(name = "backdrop_path") val backdropPath: String? = null,
    @Json(name = "vote_average") val voteAverage: Double = 0.0,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "first_air_date") val firstAirDate: String? = null,
    @Json(name = "media_type") val mediaTypeRaw: String? = null,
    @Json(name = "genre_ids") val genreIds: List<Int> = emptyList()
) {
    val displayTitle: String
        get() = title?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: "Untitled"

    val releaseYear: String
        get() {
            val raw = releaseDate ?: firstAirDate
            return raw?.take(4).orEmpty()
        }

    fun resolvedMediaType(fallback: MediaType = MediaType.MOVIE): MediaType =
        when (mediaTypeRaw?.lowercase()) {
            "movie" -> MediaType.MOVIE
            "tv" -> MediaType.TV
            else -> if (!name.isNullOrBlank() && title.isNullOrBlank()) MediaType.TV else fallback
        }
}

@JsonClass(generateAdapter = true)
data class Genre(
    val id: Int,
    val name: String
)

@JsonClass(generateAdapter = true)
data class GenresResponse(
    val genres: List<Genre> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CastMember(
    val id: Int,
    val name: String,
    val character: String? = null,
    @Json(name = "profile_path") val profilePath: String? = null
)

@JsonClass(generateAdapter = true)
data class CreditsResponse(
    val cast: List<CastMember> = emptyList()
)

@JsonClass(generateAdapter = true)
data class VideoTrailer(
    val id: String = "",
    val key: String = "",
    val name: String = "",
    val site: String = "",
    val type: String = "",
    val official: Boolean = false
)

@JsonClass(generateAdapter = true)
data class VideosResponse(
    val results: List<VideoTrailer> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ExternalIds(
    @Json(name = "imdb_id") val imdbId: String? = null
)

@JsonClass(generateAdapter = true)
data class MovieDetail(
    val id: Int,
    val title: String = "",
    val tagline: String? = null,
    val overview: String = "",
    @Json(name = "poster_path") val posterPath: String? = null,
    @Json(name = "backdrop_path") val backdropPath: String? = null,
    @Json(name = "vote_average") val voteAverage: Double = 0.0,
    @Json(name = "release_date") val releaseDate: String? = null,
    val runtime: Int? = null,
    val genres: List<Genre> = emptyList(),
    val credits: CreditsResponse? = null,
    val videos: VideosResponse? = null,
    @Json(name = "external_ids") val externalIds: ExternalIds? = null
) {
    val releaseYear: String get() = releaseDate?.take(4).orEmpty()
    val primaryTrailerKey: String?
        get() = videos?.results
            ?.filter { it.site.equals("YouTube", ignoreCase = true) && it.key.isNotBlank() }
            ?.sortedByDescending { (if (it.type == "Trailer") 2 else 0) + (if (it.official) 1 else 0) }
            ?.firstOrNull()
            ?.key
}

@JsonClass(generateAdapter = true)
data class SeasonSummary(
    val id: Int = 0,
    val name: String = "",
    @Json(name = "season_number") val seasonNumber: Int = 0,
    @Json(name = "episode_count") val episodeCount: Int = 0,
    @Json(name = "poster_path") val posterPath: String? = null,
    val overview: String = ""
)

@JsonClass(generateAdapter = true)
data class TvDetail(
    val id: Int,
    val name: String = "",
    val tagline: String? = null,
    val overview: String = "",
    @Json(name = "poster_path") val posterPath: String? = null,
    @Json(name = "backdrop_path") val backdropPath: String? = null,
    @Json(name = "vote_average") val voteAverage: Double = 0.0,
    @Json(name = "first_air_date") val firstAirDate: String? = null,
    @Json(name = "number_of_seasons") val numberOfSeasons: Int = 0,
    @Json(name = "episode_run_time") val episodeRunTime: List<Int> = emptyList(),
    val genres: List<Genre> = emptyList(),
    val seasons: List<SeasonSummary> = emptyList(),
    val credits: CreditsResponse? = null,
    val videos: VideosResponse? = null,
    @Json(name = "external_ids") val externalIds: ExternalIds? = null
) {
    val releaseYear: String get() = firstAirDate?.take(4).orEmpty()
    val playableSeasons: List<SeasonSummary>
        get() = seasons.filter { it.seasonNumber > 0 }.sortedBy { it.seasonNumber }

    val primaryTrailerKey: String?
        get() = videos?.results
            ?.filter { it.site.equals("YouTube", ignoreCase = true) && it.key.isNotBlank() }
            ?.sortedByDescending { (if (it.type == "Trailer") 2 else 0) + (if (it.official) 1 else 0) }
            ?.firstOrNull()
            ?.key
}

@JsonClass(generateAdapter = true)
data class Episode(
    val id: Int = 0,
    val name: String = "",
    val overview: String = "",
    @Json(name = "episode_number") val episodeNumber: Int = 1,
    @Json(name = "season_number") val seasonNumber: Int = 1,
    val runtime: Int? = null,
    @Json(name = "still_path") val stillPath: String? = null,
    @Json(name = "air_date") val airDate: String? = null,
    @Json(name = "vote_average") val voteAverage: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class SeasonDetail(
    val id: Int = 0,
    val name: String = "",
    @Json(name = "season_number") val seasonNumber: Int = 1,
    val episodes: List<Episode> = emptyList()
)
