package com.example.services

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.SystemClock
import com.example.models.StreamQuality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

data class NetworkSpeedSnapshot(
    val isConnected: Boolean = true,
    val transportLabel: String = "Wi-Fi",
    val speedTierLabel: String = "Balanced",
    val estimatedMbps: Double? = null,
    val latencyMs: Long? = null,
    val isMetered: Boolean = false,
    val recommendedQuality: StreamQuality = StreamQuality.Q720,
    val isTesting: Boolean = false
) {
    val connectionSummary: String
        get() {
            if (!isConnected) return "Offline • ${recommendedQuality.label}"
            val mbpsText = estimatedMbps?.let { String.format(Locale.US, "%.1f Mbps", it) }
            val meteredText = if (isMetered) "Metered" else null
            return listOfNotNull(transportLabel, speedTierLabel, mbpsText, meteredText)
                .joinToString(" • ")
        }
}

/**
 * Monitors Android connectivity & estimates network bandwidth/latency to recommend
 * the optimal streaming quality (480p, 720p, or 1080p) when Auto mode is active.
 */
class NetworkQualityMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var probeJob: Job? = null
    private var callbackRegistered = false

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    private val _snapshot = MutableStateFlow(readCapabilitiesSnapshot())
    val snapshot: StateFlow<NetworkSpeedSnapshot> = _snapshot.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshAll()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val base = buildSnapshotFromCapabilities(networkCapabilities)
            _snapshot.update { current ->
                base.copy(
                    estimatedMbps = current.estimatedMbps,
                    latencyMs = current.latencyMs,
                    recommendedQuality = resolveRecommendedQuality(
                        isConnected = base.isConnected,
                        isMetered = base.isMetered,
                        downstreamKbps = networkCapabilities.linkDownstreamBandwidthKbps,
                        measuredMbps = current.estimatedMbps,
                        latencyMs = current.latencyMs
                    ),
                    speedTierLabel = resolveTierLabel(
                        isConnected = base.isConnected,
                        recommended = resolveRecommendedQuality(
                            isConnected = base.isConnected,
                            isMetered = base.isMetered,
                            downstreamKbps = networkCapabilities.linkDownstreamBandwidthKbps,
                            measuredMbps = current.estimatedMbps,
                            latencyMs = current.latencyMs
                        )
                    ),
                    isTesting = current.isTesting
                )
            }
        }

        override fun onLost(network: Network) {
            _snapshot.value = readCapabilitiesSnapshot()
        }
    }

    @SuppressLint("MissingPermission")
    fun startMonitoring() {
        val cm = connectivityManager ?: return
        if (!callbackRegistered) {
            runCatching {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm.registerNetworkCallback(request, networkCallback)
                callbackRegistered = true
            }
        }
        refreshAll()
    }

    fun stopMonitoring() {
        val cm = connectivityManager
        if (cm != null && callbackRegistered) {
            runCatching { cm.unregisterNetworkCallback(networkCallback) }
            callbackRegistered = false
        }
        probeJob?.cancel()
        scope.cancel()
    }

    fun refreshAll() {
        val base = readCapabilitiesSnapshot()
        _snapshot.value = base
        if (!base.isConnected) return
        probeJob?.cancel()
        probeJob = scope.launch {
            runSpeedProbe()
        }
    }

    @SuppressLint("MissingPermission")
    private fun readCapabilitiesSnapshot(): NetworkSpeedSnapshot {
        val cm = connectivityManager ?: return NetworkSpeedSnapshot()
        val activeNetwork = cm.activeNetwork
            ?: return NetworkSpeedSnapshot(
                isConnected = false,
                transportLabel = "Offline",
                speedTierLabel = "No Internet",
                recommendedQuality = StreamQuality.Q480
            )
        val caps = cm.getNetworkCapabilities(activeNetwork)
            ?: return NetworkSpeedSnapshot(
                isConnected = false,
                transportLabel = "Offline",
                speedTierLabel = "No Internet",
                recommendedQuality = StreamQuality.Q480
            )
        return buildSnapshotFromCapabilities(caps)
    }

    private fun buildSnapshotFromCapabilities(caps: NetworkCapabilities): NetworkSpeedSnapshot {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val downstreamKbps = caps.linkDownstreamBandwidthKbps.coerceAtLeast(0)
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Network"
        }
        val recommended = resolveRecommendedQuality(
            isConnected = hasInternet,
            isMetered = isMetered,
            downstreamKbps = downstreamKbps,
            measuredMbps = null,
            latencyMs = null
        )
        return NetworkSpeedSnapshot(
            isConnected = hasInternet,
            transportLabel = transport,
            speedTierLabel = resolveTierLabel(hasInternet, recommended),
            estimatedMbps = if (downstreamKbps > 0) downstreamKbps / 1000.0 else null,
            isMetered = isMetered,
            recommendedQuality = recommended
        )
    }

    private suspend fun runSpeedProbe() = withContext(Dispatchers.IO) {
        _snapshot.update { it.copy(isTesting = true) }
        val result = runCatching {
            val probeUrl = "https://image.tmdb.org/t/p/w300/wwemzKWzjKYJFfCeiB57q3r4Bcm.jpg"
            val request = Request.Builder()
                .url(probeUrl)
                .header("Cache-Control", "no-cache")
                .build()
            val startMs = SystemClock.elapsedRealtime()
            httpClient.newCall(request).execute().use { response ->
                val ttfbMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
                val bytes = response.body?.bytes()?.size ?: 0
                val totalMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
                val mbps = if (bytes > 1024) {
                    (bytes * 8.0) / (totalMs / 1000.0) / 1_000_000.0
                } else null
                ttfbMs to mbps
            }
        }.getOrNull()

        val base = readCapabilitiesSnapshot()
        val latencyMs = result?.first
        val measuredMbps = result?.second ?: base.estimatedMbps
        val downstreamKbps = ((measuredMbps ?: 0.0) * 1000.0).toInt()
        val recommended = resolveRecommendedQuality(
            isConnected = base.isConnected,
            isMetered = base.isMetered,
            downstreamKbps = downstreamKbps,
            measuredMbps = measuredMbps,
            latencyMs = latencyMs
        )
        _snapshot.value = base.copy(
            estimatedMbps = measuredMbps,
            latencyMs = latencyMs,
            recommendedQuality = recommended,
            speedTierLabel = resolveTierLabel(base.isConnected, recommended),
            isTesting = false
        )
    }

    private fun resolveRecommendedQuality(
        isConnected: Boolean,
        isMetered: Boolean,
        downstreamKbps: Int,
        measuredMbps: Double?,
        latencyMs: Long?
    ): StreamQuality {
        if (!isConnected) return StreamQuality.Q480

        if (measuredMbps != null && measuredMbps > 0.0) {
            if ((latencyMs != null && latencyMs > 480L) || measuredMbps < 2.5) {
                return StreamQuality.Q480
            }
            if (isMetered) {
                return if (measuredMbps >= 5.0) StreamQuality.Q720 else StreamQuality.Q480
            }
            return when {
                measuredMbps >= 8.0 && (latencyMs == null || latencyMs <= 320L) -> StreamQuality.Q1080
                measuredMbps >= 2.5 -> StreamQuality.Q720
                else -> StreamQuality.Q480
            }
        }

        if (isMetered) {
            return if (downstreamKbps >= 15000) StreamQuality.Q720 else StreamQuality.Q480
        }
        return when {
            downstreamKbps >= 12000 -> StreamQuality.Q1080
            downstreamKbps >= 3000 -> StreamQuality.Q720
            downstreamKbps > 0 -> StreamQuality.Q480
            else -> StreamQuality.Q720
        }
    }

    private fun resolveTierLabel(isConnected: Boolean, recommended: StreamQuality): String {
        if (!isConnected) return "Offline"
        return when (recommended) {
            StreamQuality.Q1080 -> "Fast"
            StreamQuality.Q720 -> "Moderate"
            StreamQuality.Q480 -> "Slow / Saver"
            StreamQuality.AUTO -> "Balanced"
        }
    }
}
