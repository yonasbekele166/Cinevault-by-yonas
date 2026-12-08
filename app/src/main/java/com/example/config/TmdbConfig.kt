package com.example.config

import com.example.BuildConfig

object TmdbConfig {
    const val BASE_URL = "https://api.themoviedb.org/3/"
    private const val IMAGE_BASE_W500 = "https://image.tmdb.org/t/p/w500"
    private const val IMAGE_BASE_W780 = "https://image.tmdb.org/t/p/w780"
    private const val IMAGE_BASE_ORIGINAL = "https://image.tmdb.org/t/p/original"

    val apiKey: String
        get() = BuildConfig.TMDB_API_KEY

    fun isApiKeyConfigured(): Boolean {
        val key = apiKey.trim()
        return key.isNotEmpty() && key != "MY_TMDB_API_KEY"
    }

    fun posterUrl(path: String?): String? =
        path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE_W500$it" }

    fun backdropUrl(path: String?): String? =
        path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE_W780$it" }

    fun heroBackdropUrl(path: String?): String? =
        path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE_ORIGINAL$it" }

    fun stillUrl(path: String?): String? =
        path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE_W500$it" }

    fun profileUrl(path: String?): String? =
        path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE_W500$it" }
}
