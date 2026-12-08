package com.example.config

import com.example.models.StreamQuality

/**
 * Central, swappable configuration for multi-provider streaming embed endpoints.
 * Update domains or URL templates here without modifying UI or player logic.
 */
data class StreamProvider(
    val id: String,
    val name: String,
    val primaryDomain: String,
    val allowedMediaHosts: Set<String>,
    val supportsImdb: Boolean,
    val supportsQualityQuery: Boolean = false,
    val qualityLabel: String,
    val priority: Int,
    private val movieUrlBuilder: (tmdbId: Int, imdbId: String?) -> String,
    private val tvUrlBuilder: (tmdbId: Int, imdbId: String?, season: Int, episode: Int) -> String,
) {
    fun buildMovieUrl(
        tmdbId: Int,
        imdbId: String?,
        quality: StreamQuality = StreamQuality.AUTO
    ): String = appendQualityIfSupported(movieUrlBuilder(tmdbId, imdbId), quality)

    fun buildTvUrl(
        tmdbId: Int,
        imdbId: String?,
        season: Int,
        episode: Int,
        quality: StreamQuality = StreamQuality.AUTO
    ): String = appendQualityIfSupported(tvUrlBuilder(tmdbId, imdbId, season, episode), quality)

    private fun appendQualityIfSupported(baseUrl: String, quality: StreamQuality): String {
        if (!supportsQualityQuery || quality == StreamQuality.AUTO || quality.heightPx <= 0) {
            return baseUrl
        }
        val sep = if (baseUrl.contains("?")) "&" else "?"
        return "${baseUrl}${sep}quality=${quality.heightPx}"
    }
}

object StreamProviders {
    val providers: List<StreamProvider> = listOf(
        StreamProvider(
            id = "vidlink",
            name = "VidLink",
            primaryDomain = "vidlink.pro",
            allowedMediaHosts = setOf("vidlink.pro", "www.vidlink.pro"),
            supportsImdb = false,
            supportsQualityQuery = true,
            qualityLabel = "HD • Fast",
            priority = 1,
            movieUrlBuilder = { tmdbId, _ ->
                "https://vidlink.pro/movie/$tmdbId?primaryColor=E50914&secondaryColor=16161F&autoplay=true"
            },
            tvUrlBuilder = { tmdbId, _, season, episode ->
                "https://vidlink.pro/tv/$tmdbId/$season/$episode?primaryColor=E50914&secondaryColor=16161F&autoplay=true"
            }
        ),
        StreamProvider(
            id = "vidfast",
            name = "VidFast",
            primaryDomain = "vidfast.pro",
            allowedMediaHosts = setOf("vidfast.pro", "www.vidfast.pro"),
            supportsImdb = true,
            supportsQualityQuery = true,
            qualityLabel = "4K / HD",
            priority = 2,
            movieUrlBuilder = { tmdbId, imdbId ->
                val id = imdbId?.takeIf { it.isNotBlank() } ?: tmdbId.toString()
                "https://vidfast.pro/movie/$id?autoPlay=true"
            },
            tvUrlBuilder = { tmdbId, _, season, episode ->
                "https://vidfast.pro/tv/$tmdbId/$season/$episode?autoPlay=true"
            }
        ),
        StreamProvider(
            id = "vidcore",
            name = "VidCore",
            primaryDomain = "vidcore.org",
            allowedMediaHosts = setOf("vidcore.org", "www.vidcore.org"),
            supportsImdb = false,
            supportsQualityQuery = false,
            qualityLabel = "HD • Fast",
            priority = 3,
            movieUrlBuilder = { tmdbId, _ ->
                "https://vidcore.org/embed/movie/$tmdbId"
            },
            tvUrlBuilder = { tmdbId, _, season, episode ->
                "https://vidcore.org/embed/tv/$tmdbId/$season/$episode"
            }
        ),
        StreamProvider(
            id = "embedsu",
            name = "Embed.su",
            primaryDomain = "embed.su",
            allowedMediaHosts = setOf("embed.su", "www.embed.su"),
            supportsImdb = true,
            qualityLabel = "HD • Multi",
            priority = 4,
            movieUrlBuilder = { tmdbId, imdbId ->
                val id = imdbId?.takeIf { it.isNotBlank() } ?: tmdbId.toString()
                "https://embed.su/embed/movie/$id"
            },
            tvUrlBuilder = { tmdbId, _, season, episode ->
                "https://embed.su/embed/tv/$tmdbId/$season/$episode"
            }
        ),
        StreamProvider(
            id = "autoembed",
            name = "AutoEmbed",
            primaryDomain = "player.autoembed.cc",
            allowedMediaHosts = setOf("player.autoembed.cc", "autoembed.co", "www.autoembed.co"),
            supportsImdb = true,
            qualityLabel = "HD • Backup",
            priority = 5,
            movieUrlBuilder = { tmdbId, imdbId ->
                val id = imdbId?.takeIf { it.isNotBlank() } ?: tmdbId.toString()
                "https://player.autoembed.cc/embed/movie/$id"
            },
            tvUrlBuilder = { tmdbId, _, season, episode ->
                "https://player.autoembed.cc/embed/tv/$tmdbId/$season/$episode"
            }
        ),
        StreamProvider(
            id = "twoembed",
            name = "2Embed",
            primaryDomain = "www.2embed.cc",
            allowedMediaHosts = setOf("2embed.cc", "www.2embed.cc", "2embed.skin", "www.2embed.skin"),
            supportsImdb = true,
            qualityLabel = "HD • Classic",
            priority = 6,
            movieUrlBuilder = { tmdbId, imdbId ->
                val id = imdbId?.takeIf { it.isNotBlank() } ?: tmdbId.toString()
                "https://www.2embed.cc/embed/$id"
            },
            tvUrlBuilder = { tmdbId, imdbId, season, episode ->
                val id = imdbId?.takeIf { it.isNotBlank() } ?: tmdbId.toString()
                "https://www.2embed.cc/embedtv/$id&s=$season&e=$episode"
            }
        ),
        StreamProvider(
            id = "moviesapi",
            name = "MoviesAPI",
            primaryDomain = "moviesapi.club",
            allowedMediaHosts = setOf("moviesapi.club", "moviesapi.to", "www.moviesapi.to"),
            supportsImdb = false,
            qualityLabel = "HD • Mirror",
            priority = 7,
            movieUrlBuilder = { tmdbId, _ ->
                "https://moviesapi.club/movie/$tmdbId"
            },
            tvUrlBuilder = { tmdbId, _, season, episode ->
                "https://moviesapi.club/tv/$tmdbId-$season-$episode"
            }
        ),
        StreamProvider(
            id = "smashystream",
            name = "SmashyStream",
            primaryDomain = "player.smashy.stream",
            allowedMediaHosts = setOf("player.smashy.stream", "smashystream.com", "embed.smashystream.com"),
            supportsImdb = true,
            qualityLabel = "HD • Alt",
            priority = 8,
            movieUrlBuilder = { tmdbId, imdbId ->
                val imdbParam = imdbId?.takeIf { it.isNotBlank() }?.let { "&imdb=$it" }.orEmpty()
                "https://player.smashy.stream/movie/$tmdbId?tmdb=$tmdbId$imdbParam"
            },
            tvUrlBuilder = { tmdbId, imdbId, season, episode ->
                val imdbParam = imdbId?.takeIf { it.isNotBlank() }?.let { "&imdb=$it" }.orEmpty()
                "https://player.smashy.stream/tv/$tmdbId?s=$season&e=$episode$imdbParam"
            }
        )
    )

    val defaultProvider: StreamProvider = providers.first()

    fun findById(id: String?): StreamProvider =
        providers.firstOrNull { it.id == id } ?: defaultProvider

    fun nextFallback(currentId: String, triedIds: Set<String>): StreamProvider? {
        val currentIndex = providers.indexOfFirst { it.id == currentId }
        val ordered = if (currentIndex >= 0) {
            providers.drop(currentIndex + 1) + providers.take(currentIndex)
        } else {
            providers
        }
        return ordered.firstOrNull { it.id !in triedIds }
    }
}
