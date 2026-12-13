package com.example.services

import android.media.audiofx.LoudnessEnhancer
import com.example.models.PlayerSettings
import java.util.Locale

object AudioBoostMath {
    private const val MILLIBELS_PER_PERCENT = 14

    fun gainMillibelsForPercent(percent: Int): Int {
        val clamped = PlayerSettings.clampVolumeBoost(percent)
        return (clamped - PlayerSettings.DEFAULT_VOLUME_BOOST) * MILLIBELS_PER_PERCENT
    }

    fun gainDbLabel(percent: Int): String {
        val mb = gainMillibelsForPercent(percent)
        if (mb <= 0) return "0.0 dB"
        val db = mb / 100.0
        return String.format(Locale.US, "+%.1f dB", db)
    }

    fun shortBadgeText(percent: Int): String {
        val clamped = PlayerSettings.clampVolumeBoost(percent)
        return "$clamped%"
    }
}

/**
 * Applies smooth dialogue/volume gain to a native ExoPlayer audio session via Android LoudnessEnhancer.
 */
class NativeAudioBoostController {
    private var enhancer: LoudnessEnhancer? = null
    private var boundSessionId: Int = 0

    fun apply(audioSessionId: Int, boostPercent: Int): Boolean {
        if (audioSessionId <= 0) return false
        val gainMb = AudioBoostMath.gainMillibelsForPercent(boostPercent)
        return runCatching {
            if (boundSessionId != audioSessionId || enhancer == null) {
                releaseEnhancerOnly()
                enhancer = LoudnessEnhancer(audioSessionId)
                boundSessionId = audioSessionId
            }
            val fx = enhancer ?: return@runCatching false
            if (gainMb <= 0) {
                fx.setTargetGain(0)
                fx.enabled = false
            } else {
                fx.setTargetGain(gainMb)
                fx.enabled = true
            }
            true
        }.getOrDefault(false)
    }

    private fun releaseEnhancerOnly() {
        runCatching {
            enhancer?.enabled = false
            enhancer?.release()
        }
        enhancer = null
        boundSessionId = 0
    }

    fun release() {
        releaseEnhancerOnly()
    }
}
