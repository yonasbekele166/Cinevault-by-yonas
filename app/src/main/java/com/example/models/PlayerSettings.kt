package com.example.models

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class StreamQuality(
    val id: String,
    val label: String,
    val subtitle: String,
    val heightPx: Int
) {
    AUTO("auto", "Auto", "Adapts automatically to network speed", 0),
    Q480("480p", "480p", "SD • Data Saver (< 2.5 Mbps)", 480),
    Q720("720p", "720p", "HD • Balanced (2.5–8 Mbps)", 720),
    Q1080("1080p", "1080p", "Full HD • Fast connection (8+ Mbps)", 1080);

    companion object {
        fun fromId(id: String?): StreamQuality =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

data class PlayerSettings(
    val adBlockerEnabled: Boolean = true,
    val skipIntroSeconds: Int = 85,
    val defaultServerId: String = "vidlink",
    val autoFallbackServer: Boolean = true,
    val totalAdsBlocked: Int = 0,
    val preferredQualityId: String = StreamQuality.AUTO.id,
    val volumeBoostPercent: Int = DEFAULT_VOLUME_BOOST
) {
    val preferredQuality: StreamQuality
        get() = StreamQuality.fromId(preferredQualityId)

    val isVolumeBoosted: Boolean
        get() = volumeBoostPercent > DEFAULT_VOLUME_BOOST

    companion object {
        const val DEFAULT_VOLUME_BOOST = 100
        const val MAX_VOLUME_BOOST = 200
        val SKIP_DURATION_OPTIONS = listOf(60, 75, 85, 90)
        val VOLUME_BOOST_PRESETS = listOf(100, 150, 200)

        fun clampVolumeBoost(percent: Int): Int =
            percent.coerceIn(DEFAULT_VOLUME_BOOST, MAX_VOLUME_BOOST)
    }
}
