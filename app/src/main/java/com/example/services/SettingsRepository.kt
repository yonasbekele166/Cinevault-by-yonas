package com.example.services

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.config.StreamProviders
import com.example.models.PlayerSettings
import com.example.models.StreamQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.playerSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cinevault_player_settings"
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val AD_BLOCKER_ENABLED = booleanPreferencesKey("ad_blocker_enabled")
        val SKIP_INTRO_SECONDS = intPreferencesKey("skip_intro_seconds")
        val DEFAULT_SERVER_ID = stringPreferencesKey("default_server_id")
        val AUTO_FALLBACK_SERVER = booleanPreferencesKey("auto_fallback_server")
        val TOTAL_ADS_BLOCKED = intPreferencesKey("total_ads_blocked")
        val PREFERRED_QUALITY_ID = stringPreferencesKey("preferred_stream_quality")
        val VOLUME_BOOST_PERCENT = intPreferencesKey("volume_boost_percent")
    }

    val settingsFlow: Flow<PlayerSettings> = context.playerSettingsDataStore.data.map { prefs ->
        PlayerSettings(
            adBlockerEnabled = prefs[Keys.AD_BLOCKER_ENABLED] ?: true,
            skipIntroSeconds = prefs[Keys.SKIP_INTRO_SECONDS] ?: 85,
            defaultServerId = StreamProviders.normalizeId(prefs[Keys.DEFAULT_SERVER_ID]),
            autoFallbackServer = prefs[Keys.AUTO_FALLBACK_SERVER] ?: true,
            totalAdsBlocked = prefs[Keys.TOTAL_ADS_BLOCKED] ?: 0,
            preferredQualityId = prefs[Keys.PREFERRED_QUALITY_ID] ?: StreamQuality.AUTO.id,
            volumeBoostPercent = PlayerSettings.clampVolumeBoost(
                prefs[Keys.VOLUME_BOOST_PERCENT] ?: PlayerSettings.DEFAULT_VOLUME_BOOST
            )
        )
    }

    suspend fun setAdBlockerEnabled(enabled: Boolean) {
        context.playerSettingsDataStore.edit { it[Keys.AD_BLOCKER_ENABLED] = enabled }
    }

    suspend fun setSkipIntroSeconds(seconds: Int) {
        context.playerSettingsDataStore.edit { it[Keys.SKIP_INTRO_SECONDS] = seconds }
    }

    suspend fun setDefaultServerId(serverId: String) {
        val normalized = StreamProviders.normalizeId(serverId)
        context.playerSettingsDataStore.edit { it[Keys.DEFAULT_SERVER_ID] = normalized }
    }

    suspend fun setAutoFallbackServer(enabled: Boolean) {
        context.playerSettingsDataStore.edit { it[Keys.AUTO_FALLBACK_SERVER] = enabled }
    }

    suspend fun setPreferredQualityId(qualityId: String) {
        val valid = StreamQuality.fromId(qualityId).id
        context.playerSettingsDataStore.edit { it[Keys.PREFERRED_QUALITY_ID] = valid }
    }

    suspend fun setVolumeBoostPercent(percent: Int) {
        val clamped = PlayerSettings.clampVolumeBoost(percent)
        context.playerSettingsDataStore.edit { it[Keys.VOLUME_BOOST_PERCENT] = clamped }
    }

    suspend fun addBlockedAdsCount(delta: Int) {
        if (delta <= 0) return
        context.playerSettingsDataStore.edit { prefs ->
            val current = prefs[Keys.TOTAL_ADS_BLOCKED] ?: 0
            prefs[Keys.TOTAL_ADS_BLOCKED] = current + delta
        }
    }
}
