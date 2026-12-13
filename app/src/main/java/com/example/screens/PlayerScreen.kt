package com.example.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.ClosedCaptionOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.config.StreamProvider
import com.example.config.StreamProviders
import com.example.models.CapturedStreamInfo
import com.example.models.CapturedSubtitleTrack
import com.example.models.DownloadItem
import com.example.models.DownloadStatus
import com.example.models.Episode
import com.example.models.MediaType
import com.example.models.StreamQuality
import com.example.models.UiState
import com.example.models.formatSubtitleOffset
import com.example.services.AdBlockerEngine
import com.example.services.CinemaViewModel
import com.example.services.StreamSniffer
import com.example.services.SubtitleCue
import com.example.services.SubtitleFetcher
import com.example.services.SubtitleParser
import com.example.services.formatDurationTimestamp
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaObsidian
import com.example.ui.theme.CinemaSurface
import com.example.widgets.DownloadQualitySheet
import com.example.widgets.OfflineSubtitleSheet
import com.example.widgets.PlayerTopBar
import com.example.widgets.QualitySelectorSheet
import com.example.widgets.ResumePromptCard
import com.example.widgets.SeekControlsRow
import com.example.widgets.ServerSwitcherSheet
import com.example.widgets.VolumeBoostSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
@Composable
fun PlayerScreen(
    viewModel: CinemaViewModel,
    mediaType: MediaType,
    tmdbId: Int,
    imdbId: String?,
    title: String,
    posterPath: String?,
    backdropPath: String?,
    initialSeason: Int,
    initialEpisode: Int,
    initialEpisodeTitle: String?,
    initialServerId: String?,
    initialProgressSeconds: Long = 0L,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val networkSnapshot by viewModel.networkSpeedState.collectAsStateWithLifecycle()
    val seasonState by viewModel.seasonState.collectAsStateWithLifecycle()
    val downloads by viewModel.downloadsState.collectAsStateWithLifecycle()
    val mediaSubtitles by viewModel.mediaSubtitlesState.collectAsStateWithLifecycle()
    val ccEnabled by viewModel.offlineCcEnabled.collectAsStateWithLifecycle()
    val subtitleFontSizeSp by viewModel.offlineCcFontSizeSp.collectAsStateWithLifecycle()

    val adBlocker = remember { AdBlockerEngine() }
    val blockedCount by adBlocker.blockedCount.collectAsStateWithLifecycle()

    var currentSeason by remember(tmdbId) { mutableIntStateOf(initialSeason) }
    var currentEpisode by remember(tmdbId) { mutableIntStateOf(initialEpisode) }
    var currentEpisodeTitle by remember(tmdbId) { mutableStateOf(initialEpisodeTitle) }

    val initialLocalSaved = remember(tmdbId, initialSeason, initialEpisode) {
        viewModel.getSavedProgress(mediaType, tmdbId, initialSeason, initialEpisode)
    }
    val resolvedStartProgress = remember(tmdbId, initialSeason, initialEpisode, initialProgressSeconds) {
        maxOf(initialProgressSeconds, initialLocalSaved?.progressSeconds ?: 0L)
    }

    var currentPositionSeconds by remember(tmdbId) {
        mutableLongStateOf(resolvedStartProgress)
    }
    var currentPositionMs by remember(tmdbId) {
        mutableLongStateOf(resolvedStartProgress * 1000L)
    }
    var totalDurationSeconds by remember(tmdbId) {
        mutableLongStateOf(
            initialLocalSaved?.durationSeconds?.takeIf { it > 0L }
                ?: if (mediaType == MediaType.TV) 2700L else 7200L
        )
    }
    var pendingResumeSeekSeconds by remember(tmdbId) {
        mutableLongStateOf(resolvedStartProgress)
    }
    var showResumePrompt by remember(tmdbId) {
        mutableStateOf(resolvedStartProgress >= 10L)
    }
    var resumeAutoApplied by remember(tmdbId) { mutableStateOf(false) }

    var activeProvider by remember {
        mutableStateOf(
            StreamProviders.resolvePreferred(
                initialServerId,
                initialLocalSaved?.preferredServerId,
                settings.defaultServerId
            )
        )
    }
    var triedServers by remember { mutableStateOf(setOf(activeProvider.id)) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    var showServerSheet by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showVolumeBoostSheet by remember { mutableStateOf(false) }
    var webBoostModeLabel by remember { mutableStateOf<String?>(null) }
    var isFetchingSubtitles by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var hudVisible by remember { mutableStateOf(true) }
    var hudInteractionNonce by remember { mutableIntStateOf(0) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var isResumedInLifecycle by remember { mutableStateOf(true) }
    var isVideoConfirmedPaused by remember(tmdbId, currentSeason, currentEpisode, activeProvider.id) {
        mutableStateOf(false)
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastLoadedUrl by remember { mutableStateOf<String?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val topSafeInsets = WindowInsets.statusBarsIgnoringVisibility
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    val bottomSafeInsets = WindowInsets.navigationBarsIgnoringVisibility
        .union(WindowInsets.mandatorySystemGestures)
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)

    fun saveProgressSnapshot(syncToCloud: Boolean) {
        viewModel.saveContinueWatching(
            tmdbId = tmdbId,
            imdbId = imdbId,
            mediaType = mediaType,
            title = title,
            posterPath = posterPath,
            backdropPath = backdropPath,
            seasonNumber = if (mediaType == MediaType.TV) currentSeason.coerceAtLeast(1) else 0,
            episodeNumber = if (mediaType == MediaType.TV) currentEpisode.coerceAtLeast(1) else 0,
            episodeTitle = currentEpisodeTitle,
            preferredServerId = activeProvider.id,
            progressSeconds = currentPositionSeconds,
            durationSeconds = totalDurationSeconds,
            syncToCloud = syncToCloud
        )
    }

    val latestSaveSnapshot by rememberUpdatedState<(Boolean) -> Unit> { sync ->
        saveProgressSnapshot(sync)
    }

    LaunchedEffect(mediaType, tmdbId, currentSeason) {
        if (mediaType == MediaType.TV && currentSeason > 0) {
            viewModel.loadSeasonEpisodes(tmdbId, currentSeason)
        }
    }

    val seasonEpisodes: List<Episode> = (seasonState as? UiState.Success)?.data?.episodes.orEmpty()
    val nextEpisode: Episode? = remember(seasonEpisodes, currentEpisode) {
        if (mediaType == MediaType.TV) {
            seasonEpisodes.firstOrNull { it.episodeNumber == currentEpisode + 1 }
        } else null
    }

    val selectedQuality = settings.preferredQuality
    val effectiveQuality = if (selectedQuality == StreamQuality.AUTO) {
        networkSnapshot.recommendedQuality
    } else {
        selectedQuality
    }
    val currentEffectiveQuality by rememberUpdatedState(effectiveQuality)
    val currentActiveProvider by rememberUpdatedState(activeProvider)
    val currentAdBlockerEnabled by rememberUpdatedState(settings.adBlockerEnabled)
    val currentVolumeBoostPercent by rememberUpdatedState(settings.volumeBoostPercent)

    val qualityBadgeText = if (selectedQuality == StreamQuality.AUTO) {
        "Auto • ${effectiveQuality.label}"
    } else {
        selectedQuality.label
    }

    val streamUrl = remember(activeProvider, mediaType, tmdbId, imdbId, currentSeason, currentEpisode, selectedQuality) {
        if (mediaType == MediaType.TV) {
            activeProvider.buildTvUrl(
                tmdbId = tmdbId,
                imdbId = imdbId,
                season = currentSeason.coerceAtLeast(1),
                episode = currentEpisode.coerceAtLeast(1),
                quality = selectedQuality
            )
        } else {
            activeProvider.buildMovieUrl(
                tmdbId = tmdbId,
                imdbId = imdbId,
                quality = selectedQuality
            )
        }
    }

    val normalizedSeason = if (mediaType == MediaType.TV) currentSeason.coerceAtLeast(1) else 0
    val normalizedEpisode = if (mediaType == MediaType.TV) currentEpisode.coerceAtLeast(1) else 0
    val currentMediaKey = DownloadItem.idFor(
        mediaType = mediaType,
        tmdbId = tmdbId,
        seasonNumber = normalizedSeason,
        episodeNumber = normalizedEpisode
    )
    val activeDownload = remember(downloads, currentMediaKey) {
        downloads.firstOrNull { it.id == currentMediaKey }
    }
    val mediaSubConfig = mediaSubtitles[currentMediaKey]
    val availableSubtitleTracks = remember(mediaSubConfig?.tracks, activeDownload?.subtitleTracks, activeDownload?.subtitlePath) {
        val configTracks = mediaSubConfig?.validTracks.orEmpty()
        val dlTracks = activeDownload?.availableSubtitleTracks.orEmpty()
        (configTracks + dlTracks).distinctBy { it.id }
    }
    val activeSubtitleTrack = remember(
        mediaSubConfig?.selectedTrackId,
        activeDownload?.selectedSubtitleTrackId,
        availableSubtitleTracks,
        ccEnabled
    ) {
        if (!ccEnabled || availableSubtitleTracks.isEmpty()) {
            null
        } else {
            val sel = mediaSubConfig?.selectedTrackId ?: activeDownload?.selectedSubtitleTrackId
            if (sel == DownloadItem.SUBTITLE_OFF_ID) null
            else availableSubtitleTracks.firstOrNull { it.id == sel } ?: availableSubtitleTracks.firstOrNull()
        }
    }
    val subtitleOffsetMs = mediaSubConfig?.offsetMs ?: activeDownload?.subtitleOffsetMs ?: 0L
    var activeCues by remember(currentMediaKey) { mutableStateOf<List<SubtitleCue>>(emptyList()) }

    LaunchedEffect(activeSubtitleTrack?.localPath, ccEnabled) {
        val path = activeSubtitleTrack?.localPath
        activeCues = if (ccEnabled && !path.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                SubtitleParser.parseFile(File(path))
            }
        } else {
            emptyList()
        }
    }

    val activeSubtitleText = remember(activeCues, currentPositionMs, subtitleOffsetMs, ccEnabled) {
        if (ccEnabled && activeCues.isNotEmpty()) {
            val effectivePosMs = (currentPositionMs + subtitleOffsetMs).coerceAtLeast(0L)
            SubtitleParser.findActiveText(activeCues, effectivePosMs)
        } else {
            ""
        }
    }

    val currentMediaKeyState by rememberUpdatedState(currentMediaKey)
    val currentStreamUrlState by rememberUpdatedState(streamUrl)

    fun handleDownloadTap() {
        hudInteractionNonce++
        when (activeDownload?.status) {
            null -> showDownloadSheet = true
            DownloadStatus.DOWNLOADING,
            DownloadStatus.RESOLVING,
            DownloadStatus.QUEUED -> {
                viewModel.pauseDownload(activeDownload.id)
                statusNotice = "Download paused"
            }
            DownloadStatus.PAUSED -> {
                viewModel.resumeDownload(activeDownload.id)
                statusNotice = "Resuming download"
            }
            DownloadStatus.FAILED -> {
                viewModel.retryDownload(activeDownload.id)
                statusNotice = "Retrying download"
            }
            DownloadStatus.COMPLETED -> {
                statusNotice = "Downloaded (${activeDownload.formattedSize}) • Watch offline in Downloads tab"
            }
        }
    }

    fun applySeekToSavedTimestamp(targetSeconds: Long, userInitiated: Boolean = false) {
        val wv = webViewRef ?: return
        wv.evaluateJavascript(AdBlockerEngine.buildSeekToJs(targetSeconds)) { result ->
            val clean = result?.replace("\"", "")?.trim()
            if (clean == "ok") {
                resumeAutoApplied = true
                currentPositionSeconds = targetSeconds
                currentPositionMs = targetSeconds * 1000L
                if (userInitiated) {
                    showResumePrompt = false
                }
                statusNotice = if (targetSeconds == 0L) {
                    "Restarted from beginning"
                } else {
                    "Resumed from ${formatDurationTimestamp(targetSeconds)}"
                }
            } else if (userInitiated) {
                currentPositionSeconds = targetSeconds
                currentPositionMs = targetSeconds * 1000L
                showResumePrompt = false
                statusNotice = "Resume target ${formatDurationTimestamp(targetSeconds)} (use player bar if inside nested iframe)"
            }
        }
    }

    LaunchedEffect(activeProvider.id, currentSeason, currentEpisode) {
        latestSaveSnapshot(true)
    }

    LaunchedEffect(activeProvider.id, currentSeason, currentEpisode, isLoading, loadError, isResumedInLifecycle) {
        if (isLoading || loadError != null || !isResumedInLifecycle) return@LaunchedEffect
        var tickCount = 0
        while (true) {
            delay(5000L)
            tickCount++
            val wv = webViewRef
            if (wv != null) {
                wv.evaluateJavascript(StreamSniffer.STREAM_PROBE_JS, null)
                wv.evaluateJavascript(AdBlockerEngine.EXTRACT_PLAYBACK_STATE_JS) { raw ->
                    val cleaned = raw?.trim()?.trim('"')
                        ?.replace("\\\"", "\"")
                        ?.replace("\\\\", "\\")
                    val parsed = if (!cleaned.isNullOrBlank() && cleaned.startsWith("{")) {
                        runCatching { JSONObject(cleaned) }.getOrNull()
                    } else null

                    if (parsed != null) {
                        val videoTime = parsed.optLong("t", -1L)
                        val videoMs = parsed.optLong("ms", -1L)
                        val videoDuration = parsed.optLong("d", 0L)
                        val paused = parsed.optBoolean("p", false)
                        isVideoConfirmedPaused = paused
                        if (videoDuration > 0L) {
                            totalDurationSeconds = videoDuration
                        }
                        if (videoMs >= 0L && (videoMs > 0L || !paused)) {
                            currentPositionMs = videoMs
                            currentPositionSeconds = videoMs / 1000L
                        } else if (videoTime >= 0L) {
                            if (videoTime > 0L || !paused) {
                                currentPositionSeconds = videoTime
                                currentPositionMs = videoTime * 1000L
                            }
                        } else if (!paused) {
                            currentPositionSeconds += 5L
                            currentPositionMs = currentPositionSeconds * 1000L
                        }
                    } else if (!isLocked) {
                        isVideoConfirmedPaused = false
                        currentPositionSeconds = (currentPositionSeconds + 5L)
                            .coerceAtMost(totalDurationSeconds.coerceAtLeast(86400L))
                        currentPositionMs = currentPositionSeconds * 1000L
                    }

                    if (tickCount % 2 == 0) {
                        latestSaveSnapshot(tickCount % 5 == 0)
                    }
                }
            }
        }
    }

    // Smooth 250ms timer for custom subtitle cues during active online playback
    LaunchedEffect(
        activeSubtitleTrack?.id,
        ccEnabled,
        isLoading,
        loadError,
        isResumedInLifecycle,
        isVideoConfirmedPaused,
        currentMediaKey
    ) {
        if (activeSubtitleTrack == null || !ccEnabled || isLoading || loadError != null || !isResumedInLifecycle || isVideoConfirmedPaused) {
            return@LaunchedEffect
        }
        var tick = 0
        while (true) {
            delay(250L)
            tick++
            val wv = webViewRef
            if (wv != null && tick % 4 == 0) {
                wv.evaluateJavascript(AdBlockerEngine.EXTRACT_PLAYBACK_STATE_JS) { raw ->
                    val cleaned = raw?.trim()?.trim('"')
                        ?.replace("\\\"", "\"")
                        ?.replace("\\\\", "\\")
                    val parsed = if (!cleaned.isNullOrBlank() && cleaned.startsWith("{")) {
                        runCatching { JSONObject(cleaned) }.getOrNull()
                    } else null
                    if (parsed != null) {
                        val paused = parsed.optBoolean("p", false)
                        isVideoConfirmedPaused = paused
                        val ms = parsed.optLong("ms", -1L)
                        if (ms >= 0L && (ms > 0L || !paused)) {
                            currentPositionMs = ms
                            currentPositionSeconds = ms / 1000L
                        } else if (!paused) {
                            currentPositionMs += 250L
                        }
                    } else {
                        currentPositionMs += 250L
                    }
                }
            } else {
                currentPositionMs += 250L
            }
        }
    }

    // Keep screen awake while video playback is active; release when paused, errored, or backgrounded
    val keepScreenAwake = isResumedInLifecycle && loadError == null && !isVideoConfirmedPaused

    DisposableEffect(keepScreenAwake, activity) {
        val window = activity?.window
        if (keepScreenAwake) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            webViewRef?.keepScreenOn = true
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            webViewRef?.keepScreenOn = false
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            webViewRef?.keepScreenOn = false
        }
    }

    LaunchedEffect(effectiveQuality, selectedQuality, isLoading, loadError) {
        if (!isLoading && loadError == null) {
            webViewRef?.evaluateJavascript(
                AdBlockerEngine.buildQualityHintJs(effectiveQuality.heightPx),
                null
            )
        }
    }

    fun applyWebAudioBoost(boostPercent: Int) {
        val wv = webViewRef ?: return
        wv.evaluateJavascript(AdBlockerEngine.buildAudioBoostJs(boostPercent)) { raw ->
            val mode = raw?.trim()?.trim('"')
            webBoostModeLabel = when (mode) {
                "gain_applied" -> if (boostPercent > 100) {
                    "Web Audio Gain Active ($boostPercent%)"
                } else {
                    "Standard Embedded Stream Audio"
                }
                "volume_maxed" -> if (boostPercent > 100) {
                    "Stream Unmuted & Maxed (100%)"
                } else {
                    "Standard Embedded Stream Audio"
                }
                else -> if (boostPercent > 100) {
                    "Boost Active ($boostPercent% • cross-origin iframe uses device volume)"
                } else {
                    "Standard Embedded Stream Audio"
                }
            }
        }
    }

    LaunchedEffect(settings.volumeBoostPercent, isLoading, loadError) {
        if (!isLoading && loadError == null) {
            applyWebAudioBoost(settings.volumeBoostPercent)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumedInLifecycle = true
                Lifecycle.Event.ON_PAUSE -> {
                    isResumedInLifecycle = false
                    activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    webViewRef?.keepScreenOn = false
                    latestSaveSnapshot(true)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isFullscreen, hudVisible, isLocked, showServerSheet, showQualitySheet, showDownloadSheet, showSubtitleSheet, showVolumeBoostSheet, hudInteractionNonce) {
        if (isFullscreen && hudVisible && !isLocked && !showServerSheet && !showQualitySheet && !showDownloadSheet && !showSubtitleSheet && !showVolumeBoostSheet) {
            delay(6500L)
            hudVisible = false
        }
    }

    LaunchedEffect(showResumePrompt) {
        if (showResumePrompt) {
            delay(14000L)
            showResumePrompt = false
        }
    }

    LaunchedEffect(statusNotice) {
        if (statusNotice != null) {
            delay(3200L)
            statusNotice = null
        }
    }

    // Orientation + immersive sticky fullscreen handler
    DisposableEffect(isFullscreen) {
        if (activity != null) {
            val window = activity.window
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
                hudVisible = true
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                controller.show(WindowInsetsCompat.Type.systemBars())
                hudVisible = true
            }
        }
        webViewRef?.let { wv ->
            wv.requestLayout()
            wv.postDelayed({
                wv.evaluateJavascript(AdBlockerEngine.FULLSCREEN_FIT_JS, null)
            }, 250L)
        }
        onDispose { }
    }

    DisposableEffect(Unit) {
        onDispose {
            latestSaveSnapshot(true)
            customViewCallback?.onCustomViewHidden()
            customFullscreenView = null
            customViewCallback = null
            if (activity != null) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val window = activity.window
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.setDecorFitsSystemWindows(window, false)
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
            viewModel.recordBlockedAds(adBlocker.blockedCount.value)
            webViewRef?.keepScreenOn = false
            webViewRef?.destroy()
        }
    }

    fun triggerFallbackOrError(reason: String) {
        val next = if (settings.autoFallbackServer) {
            StreamProviders.nextFallback(
                currentId = activeProvider.id,
                triedIds = triedServers
            )
        } else null
        if (next != null) {
            triedServers = triedServers + next.id
            activeProvider = next
            pendingResumeSeekSeconds = currentPositionSeconds
            resumeAutoApplied = false
            loadError = null
            isLoading = true
            statusNotice = "Switched to ${next.name} (auto-fallback)"
        } else {
            isLoading = false
            loadError = reason
        }
    }

    LaunchedEffect(activeProvider.id, streamUrl, reloadNonce, isLoading, loadError, settings.autoFallbackServer) {
        if (isLoading && loadError == null && settings.autoFallbackServer) {
            delay(16000L)
            if (isLoading && loadError == null) {
                triggerFallbackOrError("${activeProvider.name} took too long to respond")
            }
        }
    }

    fun performSeek(deltaSeconds: Int, label: String) {
        hudInteractionNonce++
        val updatedPos = (currentPositionSeconds + deltaSeconds)
            .coerceIn(0L, totalDurationSeconds.coerceAtLeast(86400L))
        currentPositionSeconds = updatedPos
        currentPositionMs = updatedPos * 1000L
        latestSaveSnapshot(false)
        val wv = webViewRef ?: return
        wv.evaluateJavascript(AdBlockerEngine.buildSeekJs(deltaSeconds)) { result ->
            statusNotice = if (result?.contains("ok") == true) {
                "$label • ${formatDurationTimestamp(updatedPos)}"
            } else {
                "$label sent (if stream is inside nested iframe, use player scrub bar)"
            }
        }
    }

    fun playNextEpisode(nextEp: Episode) {
        hudInteractionNonce++
        latestSaveSnapshot(true)
        val nextSaved = viewModel.getExactEpisodeProgress(
            tmdbId = tmdbId,
            seasonNumber = currentSeason,
            episodeNumber = nextEp.episodeNumber
        )
        val nextResume = nextSaved?.progressSeconds ?: 0L
        currentEpisode = nextEp.episodeNumber
        currentEpisodeTitle = nextEp.name
        currentPositionSeconds = nextResume
        currentPositionMs = nextResume * 1000L
        pendingResumeSeekSeconds = nextResume
        showResumePrompt = nextResume >= 10L
        resumeAutoApplied = false
        loadError = null
        statusNotice = "Playing E${nextEp.episodeNumber}: ${nextEp.name}"
    }

    fun toggleFullscreen() {
        hudInteractionNonce++
        if (customFullscreenView != null && isFullscreen) {
            customViewCallback?.onCustomViewHidden()
            customFullscreenView = null
            customViewCallback = null
        }
        isFullscreen = !isFullscreen
    }

    fun exitPlayerSafely() {
        latestSaveSnapshot(true)
        customViewCallback?.onCustomViewHidden()
        customFullscreenView = null
        customViewCallback = null
        if (activity != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            val window = activity.window
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        webViewRef?.keepScreenOn = false
        onBack()
    }

    BackHandler {
        when {
            customFullscreenView != null -> {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
                isFullscreen = false
            }
            isLocked -> isLocked = false
            isFullscreen -> isFullscreen = false
            else -> exitPlayerSafely()
        }
    }

    val episodeSubtitle = if (mediaType == MediaType.TV) {
        val code = "S${currentSeason.toString().padStart(2, '0')}E${currentEpisode.toString().padStart(2, '0')}"
        if (!currentEpisodeTitle.isNullOrBlank()) "$code • $currentEpisodeTitle" else code
    } else {
        "Feature Film"
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isFullscreen) Color.Black else CinemaObsidian)
    ) {
        // Compute tight 16:9 video frame height in portrait while keeping generous room for controls below
        val portraitVideoHeight = (maxWidth * 9f / 16f)
            .coerceAtMost((maxHeight * 0.48f).coerceAtLeast(190.dp))

        Column(modifier = Modifier.fillMaxSize()) {
            // 1) Fixed slot 0: Portrait Top Bar sitting safely below the status bar
            Box(modifier = Modifier.fillMaxWidth()) {
                if (!isFullscreen) {
                    PlayerTopBar(
                        title = title,
                        subtitle = episodeSubtitle,
                        adBlockerEnabled = settings.adBlockerEnabled,
                        blockedCount = blockedCount,
                        activeProviderName = activeProvider.name,
                        qualityBadgeText = qualityBadgeText,
                        isAutoQuality = selectedQuality == StreamQuality.AUTO,
                        isFullscreen = false,
                        isLocked = isLocked,
                        onBack = { exitPlayerSafely() },
                        onToggleAdBlocker = {
                            viewModel.setAdBlockerEnabled(!settings.adBlockerEnabled)
                            reloadNonce++
                        },
                        onOpenQualitySheet = { showQualitySheet = true },
                        onOpenServerSheet = { showServerSheet = true },
                        onToggleLock = { isLocked = !isLocked },
                        onToggleFullscreen = { toggleFullscreen() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CinemaSurface)
                            .windowInsetsPadding(topSafeInsets)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // 2) Fixed slot 1: Single persistent WebView Container
            key("video_player_container") {
                Box(
                    modifier = if (isFullscreen) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(Color.Black)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .height(portraitVideoHeight)
                            .background(Color.Black)
                    }
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(android.graphics.Color.BLACK)
                                this@apply.settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    mediaPlaybackRequiresUserGesture = false
                                    loadWithOverviewMode = true
                                    useWideViewPort = true
                                    setSupportMultipleWindows(true)
                                    javaScriptCanOpenWindowsAutomatically = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                }

                                val defaultUa = this@apply.settings.userAgentString.orEmpty()
                                fun buildStreamHeaders(requestHeaders: Map<String, String>): Map<String, String> {
                                    val referer = requestHeaders["Referer"] ?: currentStreamUrlState
                                    val defaultOrigin = runCatching {
                                        val parsed = Uri.parse(referer)
                                        if (parsed.scheme != null && parsed.host != null) {
                                            "${parsed.scheme}://${parsed.host}"
                                        } else {
                                            "https://${currentActiveProvider.primaryDomain}"
                                        }
                                    }.getOrDefault("https://${currentActiveProvider.primaryDomain}")
                                    return buildMap {
                                        put("User-Agent", requestHeaders["User-Agent"] ?: defaultUa)
                                        if (referer.isNotBlank()) put("Referer", referer)
                                        put("Origin", requestHeaders["Origin"] ?: defaultOrigin)
                                    }
                                }

                                fun captureSubtitleCandidate(
                                    candidateUrl: String,
                                    label: String,
                                    lang: String,
                                    requestHeaders: Map<String, String>
                                ) {
                                    if (!StreamSniffer.isSubtitleUrl(candidateUrl, requestHeaders["Accept"])) return
                                    val (inferredLang, inferredLabel) = StreamSniffer.inferSubtitleLabelFromUrl(candidateUrl)
                                    val resolvedLang = lang.trim().lowercase().ifBlank { inferredLang }
                                    val resolvedLabel = label.trim().ifBlank {
                                        if (lang.isNotBlank()) SubtitleFetcher.languageNameFor(lang) else inferredLabel
                                    }
                                    viewModel.recordCapturedSubtitle(
                                        CapturedSubtitleTrack(
                                            mediaKey = currentMediaKeyState,
                                            providerId = currentActiveProvider.id,
                                            url = candidateUrl,
                                            label = resolvedLabel,
                                            language = resolvedLang,
                                            headers = buildStreamHeaders(requestHeaders)
                                        )
                                    )
                                }

                                fun captureIfPlayableStream(
                                    candidateUrl: String,
                                    requestHeaders: Map<String, String>
                                ) {
                                    if (StreamSniffer.isSubtitleUrl(candidateUrl, requestHeaders["Accept"])) {
                                        captureSubtitleCandidate(candidateUrl, "", "", requestHeaders)
                                        return
                                    }
                                    if (!StreamSniffer.isPlayableStreamUrl(candidateUrl, requestHeaders["Accept"])) {
                                        return
                                    }
                                    viewModel.recordCapturedStream(
                                        CapturedStreamInfo(
                                            mediaKey = currentMediaKeyState,
                                            providerId = currentActiveProvider.id,
                                            url = candidateUrl,
                                            headers = buildStreamHeaders(requestHeaders),
                                            isHls = candidateUrl.contains(".m3u8", ignoreCase = true)
                                        )
                                    )
                                }

                                addJavascriptInterface(
                                    object {
                                        @JavascriptInterface
                                        fun onStreamDetected(url: String) {
                                            captureIfPlayableStream(url, emptyMap())
                                        }

                                        @JavascriptInterface
                                        fun onSubtitleDetected(url: String, label: String, lang: String) {
                                            captureSubtitleCandidate(url, label, lang, emptyMap())
                                        }
                                    },
                                    "CineVaultStreamBridge"
                                )

                                webChromeClient = object : WebChromeClient() {
                                    override fun onCreateWindow(
                                        view: WebView?,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: Message?
                                    ): Boolean {
                                        adBlocker.recordBlockedEvent("popup_window")
                                        return false
                                    }

                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        if (view == null) {
                                            callback?.onCustomViewHidden()
                                            return
                                        }
                                        customViewCallback?.onCustomViewHidden()
                                        customFullscreenView = view
                                        customViewCallback = callback
                                        isFullscreen = true
                                    }

                                    override fun onHideCustomView() {
                                        customFullscreenView = null
                                        customViewCallback = null
                                        isFullscreen = false
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): WebResourceResponse? {
                                        val reqUrl = request?.url?.toString().orEmpty()
                                        if (adBlocker.shouldBlockResource(
                                                url = reqUrl,
                                                activeProvider = currentActiveProvider,
                                                enabled = currentAdBlockerEnabled
                                            )
                                        ) {
                                            return adBlocker.emptyBlockedResponse()
                                        }
                                        captureIfPlayableStream(reqUrl, request?.requestHeaders.orEmpty())
                                        return super.shouldInterceptRequest(view, request)
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val target = request?.url?.toString().orEmpty()
                                        if (adBlocker.shouldBlockNavigation(
                                                url = target,
                                                activeProvider = currentActiveProvider,
                                                enabled = currentAdBlockerEnabled
                                            )
                                        ) {
                                            statusNotice = "Redirect blocked by AdShield"
                                            return true
                                        }
                                        return false
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        isLoading = false
                                        view?.evaluateJavascript(AdBlockerEngine.FULLSCREEN_FIT_JS, null)
                                        if (currentAdBlockerEnabled) {
                                            view?.evaluateJavascript(AdBlockerEngine.AD_CLEANUP_JS, null)
                                        }
                                        view?.evaluateJavascript(
                                            AdBlockerEngine.buildQualityHintJs(currentEffectiveQuality.heightPx),
                                            null
                                        )
                                        applyWebAudioBoost(currentVolumeBoostPercent)
                                        view?.evaluateJavascript(StreamSniffer.STREAM_PROBE_JS, null)
                                        if (pendingResumeSeekSeconds >= 10L && !resumeAutoApplied) {
                                            applySeekToSavedTimestamp(pendingResumeSeekSeconds, userInitiated = false)
                                            coroutineScope.launch {
                                                delay(1800L)
                                                if (pendingResumeSeekSeconds >= 10L && !resumeAutoApplied) {
                                                    applySeekToSavedTimestamp(pendingResumeSeekSeconds, userInitiated = false)
                                                }
                                            }
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        super.onReceivedError(view, request, error)
                                        if (request?.isForMainFrame == true) {
                                            triggerFallbackOrError(
                                                error?.description?.toString() ?: "Stream unavailable on ${currentActiveProvider.name}"
                                            )
                                        }
                                    }
                                }

                                webViewRef = this
                            }
                        },
                        update = { webView ->
                            if (streamUrl.isNotBlank()) {
                                val targetKey = "$streamUrl#$reloadNonce"
                                if (lastLoadedUrl != targetKey) {
                                    lastLoadedUrl = targetKey
                                    isLoading = true
                                    loadError = null
                                    webView.loadUrl(streamUrl)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Native HTML5 custom fullscreen view container when embed requests fullscreen
                    customFullscreenView?.let { fsView ->
                        AndroidView(
                            factory = { ctx ->
                                FrameLayout(ctx).apply {
                                    setBackgroundColor(android.graphics.Color.BLACK)
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    (fsView.parent as? ViewGroup)?.removeView(fsView)
                                    addView(
                                        fsView,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(2f)
                        )
                    }

                    // Synchronized Custom / Imported Subtitle Overlay (.srt / .vtt)
                    if (loadError == null && activeSubtitleText.isNotBlank()) {
                        Box(
                            contentAlignment = Alignment.BottomCenter,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(
                                    start = 18.dp,
                                    end = 18.dp,
                                    bottom = when {
                                        isFullscreen && hudVisible && !isLocked -> 136.dp
                                        else -> 44.dp
                                    }
                                )
                                .zIndex(4f)
                        ) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.76f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = activeSubtitleText,
                                    color = Color.White,
                                    fontSize = subtitleFontSizeSp.sp,
                                    lineHeight = (subtitleFontSizeSp + 5f).sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                        .testTag("player_subtitle_overlay_text")
                                )
                            }
                        }
                    }

                    // Loading overlay inside video frame
                    if (isLoading && loadError == null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.55f))
                                .zIndex(3f)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = CinemaCrimson)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Connecting to ${activeProvider.name}...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (settings.adBlockerEnabled) "AdShield & Redirect Guard active" else "Standard embed mode",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CinemaEmerald
                                )
                            }
                        }
                    }

                    // Error overlay inside video frame
                    if (loadError != null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(CinemaObsidian.copy(alpha = 0.94f))
                                .padding(16.dp)
                                .zIndex(4f)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = CinemaGold,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Stream Could Not Load",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = loadError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = {
                                            loadError = null
                                            reloadNonce++
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CinemaCrimson),
                                        modifier = Modifier.testTag("player_retry_button")
                                    ) {
                                        Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry")
                                    }
                                    OutlinedButton(
                                        onClick = { showServerSheet = true },
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                        modifier = Modifier.testTag("player_error_switch_server")
                                    ) {
                                        Icon(imageVector = Icons.Filled.Dns, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Switch Server")
                                    }
                                }
                            }
                        }
                    }

                    // Lock scrim in portrait when controls locked
                    if (!isFullscreen && isLocked) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { statusNotice = "Tap Unlock icon in top bar to unlock" }
                                .zIndex(5f)
                        )
                    }
                }
            }

            // 3) Fixed slot 2: Portrait Controls Panel cleanly below the 16:9 video frame & safely above the navigation bar
            Box(
                modifier = if (!isFullscreen) {
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(CinemaObsidian)
                } else {
                    Modifier.fillMaxWidth()
                }
            ) {
                if (!isFullscreen) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .windowInsetsPadding(bottomSafeInsets)
                            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp)
                    ) {
                        // Resume Prompt Card
                        if (showResumePrompt && pendingResumeSeekSeconds >= 10L) {
                            ResumePromptCard(
                                resumeSeconds = pendingResumeSeekSeconds,
                                onResume = {
                                    applySeekToSavedTimestamp(pendingResumeSeekSeconds, userInitiated = true)
                                },
                                onStartOver = {
                                    pendingResumeSeekSeconds = 0L
                                    applySeekToSavedTimestamp(0L, userInitiated = true)
                                    latestSaveSnapshot(true)
                                },
                                onDismiss = { showResumePrompt = false }
                            )
                        }

                        // Skip Intro & Next Episode Actions (TV Series)
                        if (mediaType == MediaType.TV) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        performSeek(
                                            settings.skipIntroSeconds,
                                            "Skipped Intro (+${settings.skipIntroSeconds}s)"
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = CinemaObsidian
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("player_skip_intro_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FastForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Skip Intro (+${settings.skipIntroSeconds}s)",
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                if (nextEpisode != null) {
                                    Button(
                                        onClick = { playNextEpisode(nextEpisode) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = CinemaCrimson,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("player_next_episode_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.SkipNext,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Next E${nextEpisode.episodeNumber}")
                                    }
                                }
                            }
                        }

                        // Seek Controls Card (-10s, +10s, +SkipSec) + Tracked Time
                        Surface(
                            color = CinemaCard,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Quick Seek Controls",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White
                                    )
                                    Surface(
                                        color = CinemaObsidian,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "Tracked: ${formatDurationTimestamp(currentPositionSeconds)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = CinemaGold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }

                                SeekControlsRow(
                                    skipIntroSeconds = settings.skipIntroSeconds,
                                    currentPositionSeconds = currentPositionSeconds,
                                    isFullscreen = false,
                                    showTimestampAndFullscreen = false,
                                    onRewind10 = { performSeek(-10, "Rewound -10s") },
                                    onForward10 = { performSeek(10, "Forwarded +10s") },
                                    onForwardIntro = {
                                        performSeek(
                                            settings.skipIntroSeconds,
                                            "Forwarded +${settings.skipIntroSeconds}s"
                                        )
                                    },
                                    onToggleFullscreen = { toggleFullscreen() }
                                )
                            }
                        }

                        // Fullscreen & Stream Info Row
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { toggleFullscreen() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CinemaCrimson,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("player_bottom_fullscreen_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Fullscreen,
                                    contentDescription = "Landscape fullscreen"
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Landscape Fullscreen", fontWeight = FontWeight.SemiBold)
                            }

                            OutlinedButton(
                                onClick = { showServerSheet = true },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = CinemaCard,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("player_portrait_servers_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Dns,
                                    contentDescription = null,
                                    tint = CinemaGold,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(activeProvider.name)
                            }
                        }

                        // Offline Download Card (idle trigger or live progress + Pause/Resume/Retry/Cancel)
                        Surface(
                            color = CinemaCard,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(
                                1.dp,
                                when (activeDownload?.status) {
                                    DownloadStatus.COMPLETED -> CinemaEmerald.copy(alpha = 0.55f)
                                    DownloadStatus.DOWNLOADING,
                                    DownloadStatus.RESOLVING -> CinemaCrimson.copy(alpha = 0.55f)
                                    DownloadStatus.PAUSED -> CinemaGold.copy(alpha = 0.55f)
                                    else -> Color.White.copy(alpha = 0.08f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { handleDownloadTap() }
                                .testTag("player_portrait_download_card")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = when (activeDownload?.status) {
                                                DownloadStatus.COMPLETED -> Icons.Filled.DownloadDone
                                                DownloadStatus.PAUSED -> Icons.Filled.PlayArrow
                                                DownloadStatus.FAILED -> Icons.Filled.Refresh
                                                else -> Icons.Filled.Download
                                            },
                                            contentDescription = "Offline download",
                                            tint = when (activeDownload?.status) {
                                                DownloadStatus.COMPLETED -> CinemaEmerald
                                                DownloadStatus.PAUSED -> CinemaGold
                                                DownloadStatus.FAILED -> CinemaCrimson
                                                else -> CinemaCrimson
                                            },
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = when (activeDownload?.status) {
                                                    null -> "Download for Offline"
                                                    DownloadStatus.RESOLVING -> "Capturing stream (${activeDownload.resolvedQualityLabel})..."
                                                    DownloadStatus.QUEUED -> "Queued (${activeDownload.resolvedQualityLabel})"
                                                    DownloadStatus.DOWNLOADING -> "Downloading ${activeDownload.progressPercent}% • ${activeDownload.resolvedQualityLabel}"
                                                    DownloadStatus.PAUSED -> "Paused (${activeDownload.progressPercent}%)"
                                                    DownloadStatus.COMPLETED -> "Downloaded (${activeDownload.resolvedQualityLabel})"
                                                    DownloadStatus.FAILED -> "Download Failed"
                                                },
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = when {
                                                    activeDownload == null -> "Save 480p / 720p / 1080p MP4 or HLS for offline viewing"
                                                    activeDownload.status == DownloadStatus.FAILED ->
                                                        activeDownload.errorMessage ?: "Tap Retry to resume download"
                                                    else -> activeDownload.formattedProgress
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    if (activeDownload == null) {
                                        Surface(
                                            color = CinemaCrimson,
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = "Download",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    } else {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (activeDownload.status == DownloadStatus.DOWNLOADING ||
                                                activeDownload.status == DownloadStatus.RESOLVING ||
                                                activeDownload.status == DownloadStatus.QUEUED
                                            ) {
                                                IconButton(
                                                    onClick = { viewModel.pauseDownload(activeDownload.id) },
                                                    modifier = Modifier.testTag("player_download_pause_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Pause,
                                                        contentDescription = "Pause download",
                                                        tint = CinemaGold
                                                    )
                                                }
                                            } else if (activeDownload.status == DownloadStatus.PAUSED) {
                                                IconButton(
                                                    onClick = { viewModel.resumeDownload(activeDownload.id) },
                                                    modifier = Modifier.testTag("player_download_resume_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.PlayArrow,
                                                        contentDescription = "Resume download",
                                                        tint = CinemaEmerald
                                                    )
                                                }
                                            } else if (activeDownload.status == DownloadStatus.FAILED) {
                                                IconButton(
                                                    onClick = { viewModel.retryDownload(activeDownload.id) },
                                                    modifier = Modifier.testTag("player_download_retry_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Refresh,
                                                        contentDescription = "Retry download",
                                                        tint = CinemaGold
                                                    )
                                                }
                                            }

                                            IconButton(
                                                onClick = { viewModel.cancelOrDeleteDownload(activeDownload.id) },
                                                modifier = Modifier.testTag("player_download_cancel_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = "Cancel or remove download",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }

                                if (activeDownload != null &&
                                    (activeDownload.status == DownloadStatus.DOWNLOADING ||
                                        activeDownload.status == DownloadStatus.PAUSED ||
                                        activeDownload.status == DownloadStatus.RESOLVING ||
                                        activeDownload.status == DownloadStatus.QUEUED)
                                ) {
                                    if (activeDownload.status == DownloadStatus.RESOLVING ||
                                        (activeDownload.status == DownloadStatus.DOWNLOADING && activeDownload.progressPercent == 0)
                                    ) {
                                        LinearProgressIndicator(
                                            color = CinemaCrimson,
                                            trackColor = CinemaObsidian,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            progress = { (activeDownload.progressPercent / 100f).coerceIn(0f, 1f) },
                                            color = if (activeDownload.status == DownloadStatus.PAUSED) CinemaGold else CinemaCrimson,
                                            trackColor = CinemaObsidian,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                        )
                                    }
                                }
                            }
                        }

                        // Custom Subtitles & Sync (CC) Card
                        Surface(
                            color = CinemaCard,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(
                                1.dp,
                                if (ccEnabled && activeSubtitleTrack != null) CinemaEmerald.copy(alpha = 0.45f)
                                else Color.White.copy(alpha = 0.08f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { showSubtitleSheet = true }
                                .testTag("player_portrait_cc_card")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (ccEnabled && activeSubtitleTrack != null) {
                                            Icons.Filled.ClosedCaption
                                        } else {
                                            Icons.Outlined.ClosedCaptionOff
                                        },
                                        contentDescription = "Subtitles and Sync",
                                        tint = if (ccEnabled && activeSubtitleTrack != null) CinemaEmerald else CinemaGold,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        val syncSuffix = if (subtitleOffsetMs != 0L) {
                                            " • Sync ${formatSubtitleOffset(subtitleOffsetMs)}"
                                        } else ""
                                        Text(
                                            text = when {
                                                activeSubtitleTrack != null && ccEnabled ->
                                                    "Subtitles: ${activeSubtitleTrack.label}$syncSuffix"
                                                availableSubtitleTracks.isNotEmpty() ->
                                                    "Subtitles: Off (${availableSubtitleTracks.size} saved)"
                                                else -> "Custom Subtitles (CC)"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (availableSubtitleTracks.isNotEmpty()) {
                                                "Tap to switch track, sync (${formatSubtitleOffset(subtitleOffsetMs)}), or add .SRT/.VTT"
                                            } else {
                                                "Load .SRT / .VTT from device storage or adjust sync"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                if (availableSubtitleTracks.isNotEmpty()) {
                                    Surface(
                                        color = if (ccEnabled) CinemaEmerald.copy(alpha = 0.18f) else CinemaObsidian,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                viewModel.setOfflineCcEnabled(!ccEnabled)
                                            }
                                            .testTag("player_cc_quick_toggle")
                                    ) {
                                        Text(
                                            text = if (ccEnabled) "CC ON" else "CC OFF",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (ccEnabled) CinemaEmerald else Color.Gray,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                } else {
                                    Surface(
                                        color = CinemaCrimson,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "Add CC",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Volume & Dialogue Boost Card
                        val isBoosted = settings.isVolumeBoosted
                        Surface(
                            color = CinemaCard,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(
                                1.dp,
                                if (isBoosted) CinemaGold.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { showVolumeBoostSheet = true }
                                .testTag("player_portrait_volume_boost_card")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "Volume Boost",
                                        tint = if (isBoosted) CinemaGold else CinemaCrimson,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isBoosted) {
                                                "Volume Boost: ${settings.volumeBoostPercent}%"
                                            } else {
                                                "Volume Boost: 100% Normal"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = webBoostModeLabel ?: "Tap for 100%–200% dialogue boost & volume lock",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = if (isBoosted) CinemaGold.copy(alpha = 0.16f) else CinemaObsidian,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isBoosted) CinemaGold.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.15f)
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            val next = when {
                                                settings.volumeBoostPercent < 150 -> 150
                                                settings.volumeBoostPercent < 200 -> 200
                                                else -> 100
                                            }
                                            viewModel.setVolumeBoostPercent(next)
                                            statusNotice = if (next > 100) {
                                                "Volume Boost $next% active"
                                            } else {
                                                "Volume Boost Off (100%)"
                                            }
                                        }
                                        .testTag("player_volume_boost_quick_toggle")
                                ) {
                                    Text(
                                        text = if (isBoosted) "${settings.volumeBoostPercent}%" else "Boost",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isBoosted) CinemaGold else Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        // Quality Selector & Screen Awake Status Card
                        Surface(
                            color = CinemaCard,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { showQualitySheet = true }
                                .testTag("player_portrait_quality_card")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.HighQuality,
                                        contentDescription = "Streaming quality",
                                        tint = if (selectedQuality == StreamQuality.AUTO) CinemaEmerald else CinemaGold,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Quality: $qualityBadgeText",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White
                                        )
                                        Text(
                                            text = networkSnapshot.connectionSummary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = CinemaObsidian,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.WbSunny,
                                            contentDescription = "Screen awake status",
                                            tint = if (keepScreenAwake) CinemaGold else Color.Gray,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (keepScreenAwake) "Screen Awake" else "Sleep Allowed",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (keepScreenAwake) CinemaGold else Color.Gray
                                        )
                                    }
                                }
                            }
                        }

                        // AdShield Guard summary footer
                        Surface(
                            color = CinemaCard.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.setAdBlockerEnabled(!settings.adBlockerEnabled)
                                    reloadNonce++
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = null,
                                        tint = if (settings.adBlockerEnabled) CinemaEmerald else Color.Gray,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (settings.adBlockerEnabled) "AdShield & Redirect Guard Active" else "AdShield Disabled",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                }
                                Text(
                                    text = "$blockedCount blocked",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (settings.adBlockerEnabled) CinemaEmerald else Color.Gray
                                )
                            }
                        }
                    }
                }
            }
        }

        // Transient status toast pill (works in both Portrait & Fullscreen)
        AnimatedVisibility(
            visible = statusNotice != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(topSafeInsets)
                .padding(top = 64.dp, start = 16.dp, end = 16.dp)
                .zIndex(20f)
        ) {
            Surface(
                color = CinemaObsidian.copy(alpha = 0.90f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, CinemaGold.copy(alpha = 0.55f))
            ) {
                Text(
                    text = statusNotice.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = CinemaGold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }

        // Fullscreen / Landscape Floating Overlay Controls
        if (isFullscreen) {
            if (isLocked) {
                Surface(
                    color = CinemaObsidian.copy(alpha = 0.80f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(topSafeInsets)
                        .padding(16.dp)
                        .zIndex(12f)
                ) {
                    IconButton(
                        onClick = {
                            isLocked = false
                            hudVisible = true
                        },
                        modifier = Modifier.testTag("player_unlock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Unlock player controls",
                            tint = CinemaGold
                        )
                    }
                }
            } else {
                if (!hudVisible) {
                    Surface(
                        color = CinemaObsidian.copy(alpha = 0.68f),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .windowInsetsPadding(topSafeInsets)
                            .padding(14.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { hudVisible = true }
                            .zIndex(12f)
                            .testTag("player_show_hud_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = "Show player controls",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Controls",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }

                // Fullscreen Top HUD Bar
                AnimatedVisibility(
                    visible = hudVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(10f)
                ) {
                    PlayerTopBar(
                        title = title,
                        subtitle = episodeSubtitle,
                        adBlockerEnabled = settings.adBlockerEnabled,
                        blockedCount = blockedCount,
                        activeProviderName = activeProvider.name,
                        qualityBadgeText = qualityBadgeText,
                        isAutoQuality = selectedQuality == StreamQuality.AUTO,
                        isFullscreen = true,
                        isLocked = isLocked,
                        onBack = { exitPlayerSafely() },
                        onToggleAdBlocker = {
                            hudInteractionNonce++
                            viewModel.setAdBlockerEnabled(!settings.adBlockerEnabled)
                            reloadNonce++
                        },
                        onOpenQualitySheet = {
                            hudInteractionNonce++
                            showQualitySheet = true
                        },
                        onOpenServerSheet = {
                            hudInteractionNonce++
                            showServerSheet = true
                        },
                        onToggleLock = {
                            hudInteractionNonce++
                            isLocked = true
                        },
                        onToggleFullscreen = { toggleFullscreen() },
                        downloadStatus = activeDownload?.status,
                        downloadProgress = activeDownload?.progressPercent ?: 0,
                        onDownloadClick = { handleDownloadTap() },
                        ccActive = ccEnabled && activeSubtitleTrack != null,
                        hasSubtitles = availableSubtitleTracks.isNotEmpty(),
                        onOpenSubtitlesClick = {
                            hudInteractionNonce++
                            showSubtitleSheet = true
                        },
                        volumeBoostPercent = settings.volumeBoostPercent,
                        onOpenVolumeBoostClick = {
                            hudInteractionNonce++
                            showVolumeBoostSheet = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(CinemaObsidian.copy(alpha = 0.90f), Color.Transparent)
                                )
                            )
                            .windowInsetsPadding(topSafeInsets)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                // Fullscreen Bottom HUD Bar protected by nav + gesture insets + 24dp bottom clearance
                AnimatedVisibility(
                    visible = hudVisible || showResumePrompt,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(10f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, CinemaObsidian.copy(alpha = 0.96f))
                                )
                            )
                            .windowInsetsPadding(bottomSafeInsets)
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp)
                    ) {
                        if (showResumePrompt && pendingResumeSeekSeconds >= 10L) {
                            ResumePromptCard(
                                resumeSeconds = pendingResumeSeekSeconds,
                                onResume = {
                                    applySeekToSavedTimestamp(pendingResumeSeekSeconds, userInitiated = true)
                                },
                                onStartOver = {
                                    pendingResumeSeekSeconds = 0L
                                    applySeekToSavedTimestamp(0L, userInitiated = true)
                                    latestSaveSnapshot(true)
                                },
                                onDismiss = { showResumePrompt = false },
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                        }

                        if (hudVisible) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (mediaType == MediaType.TV) {
                                    Button(
                                        onClick = {
                                            performSeek(
                                                settings.skipIntroSeconds,
                                                "Skipped Intro (+${settings.skipIntroSeconds}s)"
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.White,
                                            contentColor = CinemaObsidian
                                        ),
                                        shape = RoundedCornerShape(24.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("player_skip_intro_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.FastForward,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Skip Intro (+${settings.skipIntroSeconds}s)",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.width(1.dp))
                                }

                                if (nextEpisode != null) {
                                    Button(
                                        onClick = { playNextEpisode(nextEpisode) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = CinemaCrimson,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(24.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("player_next_episode_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.SkipNext,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Next Ep (E${nextEpisode.episodeNumber})")
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            SeekControlsRow(
                                skipIntroSeconds = settings.skipIntroSeconds,
                                currentPositionSeconds = currentPositionSeconds,
                                isFullscreen = true,
                                showTimestampAndFullscreen = true,
                                onRewind10 = { performSeek(-10, "Rewound -10s") },
                                onForward10 = { performSeek(10, "Forwarded +10s") },
                                onForwardIntro = {
                                    performSeek(
                                        settings.skipIntroSeconds,
                                        "Forwarded +${settings.skipIntroSeconds}s"
                                    )
                                },
                                onToggleFullscreen = { toggleFullscreen() }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showServerSheet) {
        ServerSwitcherSheet(
            activeProvider = activeProvider,
            adBlockerEnabled = settings.adBlockerEnabled,
            blockedCount = blockedCount,
            onSelectProvider = { chosen: StreamProvider ->
                latestSaveSnapshot(true)
                activeProvider = chosen
                triedServers = triedServers + chosen.id
                pendingResumeSeekSeconds = currentPositionSeconds
                resumeAutoApplied = false
                loadError = null
                isLoading = true
                statusNotice = "Switched to ${chosen.name}"
            },
            onToggleAdBlocker = { enabled ->
                viewModel.setAdBlockerEnabled(enabled)
                reloadNonce++
            },
            onDismiss = { showServerSheet = false }
        )
    }

    if (showQualitySheet) {
        QualitySelectorSheet(
            selectedQuality = selectedQuality,
            networkSnapshot = networkSnapshot,
            onSelectQuality = { chosen ->
                hudInteractionNonce++
                viewModel.setPreferredQualityId(chosen.id)
                val targetHeight = if (chosen == StreamQuality.AUTO) {
                    networkSnapshot.recommendedQuality.heightPx
                } else {
                    chosen.heightPx
                }
                if (activeProvider.supportsQualityQuery && chosen != selectedQuality) {
                    pendingResumeSeekSeconds = currentPositionSeconds
                    resumeAutoApplied = false
                }
                webViewRef?.evaluateJavascript(AdBlockerEngine.buildQualityHintJs(targetHeight), null)
                statusNotice = if (chosen == StreamQuality.AUTO) {
                    "Quality: Auto (${networkSnapshot.recommendedQuality.label})"
                } else {
                    "Quality set to ${chosen.label}"
                }
            },
            onRetestSpeed = {
                hudInteractionNonce++
                viewModel.refreshNetworkSpeed()
            },
            onDismiss = { showQualitySheet = false }
        )
    }

    if (showDownloadSheet) {
        val hasCachedStream = viewModel.getCapturedStream(currentMediaKey, activeProvider.id) != null
        DownloadQualitySheet(
            title = title,
            subtitle = episodeSubtitle,
            initialProviderId = activeProvider.id,
            hasCachedStream = hasCachedStream,
            onStartDownload = { chosenQuality, chosenProviderId ->
                viewModel.startDownload(
                    mediaType = mediaType,
                    tmdbId = tmdbId,
                    imdbId = imdbId,
                    title = title,
                    posterPath = posterPath,
                    backdropPath = backdropPath,
                    seasonNumber = normalizedSeason,
                    episodeNumber = normalizedEpisode,
                    episodeTitle = currentEpisodeTitle,
                    quality = chosenQuality,
                    preferredProviderId = chosenProviderId
                )
                statusNotice = "Download started (${chosenQuality.label})"
            },
            onDismiss = { showDownloadSheet = false }
        )
    }

    if (showSubtitleSheet) {
        OfflineSubtitleSheet(
            tracks = availableSubtitleTracks,
            activeTrackId = activeSubtitleTrack?.id,
            ccEnabled = ccEnabled,
            fontSizeSp = subtitleFontSizeSp,
            isFetchingOnline = isFetchingSubtitles,
            subtitleOffsetMs = subtitleOffsetMs,
            sheetTitle = "Subtitles & Sync",
            onToggleCc = { enabled ->
                hudInteractionNonce++
                viewModel.setOfflineCcEnabled(enabled)
            },
            onSelectTrack = { trackId ->
                hudInteractionNonce++
                viewModel.selectOfflineSubtitleTrack(currentMediaKey, trackId)
            },
            onChangeFontSize = { sizeSp ->
                hudInteractionNonce++
                viewModel.setOfflineCcFontSizeSp(sizeSp)
            },
            onAdjustOffset = { delta ->
                hudInteractionNonce++
                val updated = viewModel.adjustSubtitleOffset(currentMediaKey, delta)
                statusNotice = "Subtitle sync ${formatSubtitleOffset(updated)}"
            },
            onResetOffset = {
                hudInteractionNonce++
                viewModel.resetSubtitleOffset(currentMediaKey)
                statusNotice = "Subtitle sync reset (0.0s)"
            },
            onImportSubtitleUri = { uri, displayName ->
                hudInteractionNonce++
                viewModel.importOfflineSubtitle(
                    mediaKey = currentMediaKey,
                    uri = uri,
                    displayName = displayName
                ) { result ->
                    result.onSuccess { msg ->
                        statusNotice = msg
                    }.onFailure { err ->
                        statusNotice = err.localizedMessage ?: "Invalid subtitle file"
                    }
                }
            },
            onFetchOnlineSubtitles = {
                hudInteractionNonce++
                isFetchingSubtitles = true
                viewModel.fetchSubtitlesForMedia(
                    mediaKey = currentMediaKey,
                    mediaType = mediaType,
                    tmdbId = tmdbId,
                    imdbId = imdbId,
                    seasonNumber = normalizedSeason,
                    episodeNumber = normalizedEpisode
                ) { result ->
                    isFetchingSubtitles = false
                    result.onSuccess { count ->
                        statusNotice = "Saved $count subtitle track${if (count > 1) "s" else ""}"
                    }.onFailure { err ->
                        statusNotice = err.localizedMessage ?: "No subtitles found online"
                    }
                }
            },
            onDismiss = { showSubtitleSheet = false }
        )
    }

    if (showVolumeBoostSheet) {
        VolumeBoostSheet(
            boostPercent = settings.volumeBoostPercent,
            isNativePlayer = false,
            webBoostModeLabel = webBoostModeLabel,
            onSelectBoost = { pct ->
                hudInteractionNonce++
                viewModel.setVolumeBoostPercent(pct)
            },
            onDismiss = { showVolumeBoostSheet = false }
        )
    }
}
