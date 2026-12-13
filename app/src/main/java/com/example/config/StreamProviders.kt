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
        if (!supportsQualityQuery || baseUrl.isBlank() || quality == StreamQuality.AUTO || quality.heightPx <= 0) {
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
            id = "cinesrc",
            name = "CineSrc",
            primaryDomain = "cinesrc.st",
            allowedMediaHosts = setOf("cinesrc.st", "www.cinesrc.st", "cinesrc.pro", "www.cinesrc.pro"),
            supportsImdb = false,
            supportsQualityQuery = false,
            qualityLabel = "HD • Clean",
            priority = 4,
            movieUrlBuilder = { tmdbId, _ ->
                "https://cinesrc.st/embed/movie/$tmdbId"
            },
            tvUrlBuilder = { tmdbId, _, season, episode ->
                "https://cinesrc.st/embed/tv/$tmdbId?s=$season&e=$episode"
            }
        )
    )

    val defaultProvider: StreamProvider = providers.first()

    fun isSupported(id: String?): Boolean =
        !id.isNullOrBlank() && providers.any { it.id == id }

    fun findById(id: String?): StreamProvider =
        providers.firstOrNull { it.id == id } ?: defaultProvider

    fun normalizeId(id: String?): String = findById(id).id

    fun resolvePreferred(vararg candidateIds: String?): StreamProvider {
        for (candidate in candidateIds) {
            val match = providers.firstOrNull { it.id == candidate }
            if (match != null) return match
        }
        return defaultProvider
    }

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
