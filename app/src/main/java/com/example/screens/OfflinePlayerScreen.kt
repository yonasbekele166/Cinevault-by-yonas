package com.example.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.ClosedCaptionOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.models.DownloadItem
import com.example.models.DownloadStatus
import com.example.models.MediaType
import com.example.models.PlayerSettings
import com.example.models.formatSubtitleOffset
import com.example.services.AudioBoostMath
import com.example.services.CinemaViewModel
import com.example.services.NativeAudioBoostController
import com.example.services.SubtitleCue
import com.example.services.SubtitleParser
import com.example.services.formatDurationTimestamp
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaObsidian
import com.example.ui.theme.CinemaSurface
import com.example.widgets.OfflineSubtitleSheet
import com.example.widgets.SeekControlsRow
import com.example.widgets.VolumeBoostSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Dedicated local offline video player powered by Media3 ExoPlayer.
 * Plays downloaded MP4 and local HLS playlists with zero internet required,
 * supporting Wakelock, landscape fullscreen, SafeArea spacing, Skip Intro, and resume persistence.
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfflinePlayerScreen(
    viewModel: CinemaViewModel,
    initialDownloadId: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    val downloads by viewModel.downloadsState.collectAsStateWithLifecycle()
    val mediaSubtitles by viewModel.mediaSubtitlesState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val ccEnabled by viewModel.offlineCcEnabled.collectAsStateWithLifecycle()
    val subtitleFontSizeSp by viewModel.offlineCcFontSizeSp.collectAsStateWithLifecycle()

    var currentDownloadId by remember(initialDownloadId) { mutableStateOf(initialDownloadId) }
    val item = remember(downloads, currentDownloadId) {
        downloads.firstOrNull { it.id == currentDownloadId }
    }
    val mediaConfig = mediaSubtitles[item?.id]

    val nextOfflineEpisode = remember(downloads, item) {
        if (item != null && item.isTv) {
            downloads
                .filter {
                    it.isTv &&
                        it.tmdbId == item.tmdbId &&
                        it.seasonNumber == item.seasonNumber &&
                        it.episodeNumber > item.episodeNumber &&
                        it.status == DownloadStatus.COMPLETED &&
                        it.isPlayableOffline
                }
                .minByOrNull { it.episodeNumber }
        } else null
    }

    var isFullscreen by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var hudVisible by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var currentPosMs by remember(currentDownloadId) { mutableLongStateOf(0L) }
    var durationMs by remember(currentDownloadId) { mutableLongStateOf(0L) }
    var isResumedInLifecycle by remember { mutableStateOf(true) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showVolumeBoostSheet by remember { mutableStateOf(false) }
    var isFetchingSubtitles by remember { mutableStateOf(false) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    val availableSubtitleTracks = remember(item?.subtitleTracks, item?.subtitlePath, mediaConfig?.tracks) {
        val configTracks = mediaConfig?.validTracks.orEmpty()
        val itemTracks = item?.availableSubtitleTracks.orEmpty()
        (configTracks + itemTracks).distinctBy { it.id }
    }
    val activeSubtitleTrack = remember(
        item?.selectedSubtitleTrackId,
        mediaConfig?.selectedTrackId,
        availableSubtitleTracks,
        ccEnabled
    ) {
        if (!ccEnabled || availableSubtitleTracks.isEmpty()) {
            null
        } else {
            val sel = mediaConfig?.selectedTrackId ?: item?.selectedSubtitleTrackId
            if (sel == DownloadItem.SUBTITLE_OFF_ID) null
            else availableSubtitleTracks.firstOrNull { it.id == sel } ?: availableSubtitleTracks.firstOrNull()
        }
    }
    val subtitleOffsetMs = mediaConfig?.offsetMs ?: item?.subtitleOffsetMs ?: 0L
    var activeCues by remember(currentDownloadId) { mutableStateOf<List<SubtitleCue>>(emptyList()) }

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

    LaunchedEffect(statusNotice) {
        if (statusNotice != null) {
            delay(3200L)
            statusNotice = null
        }
    }

    val activeSubtitleText = remember(activeCues, currentPosMs, subtitleOffsetMs, ccEnabled) {
        if (ccEnabled && activeCues.isNotEmpty()) {
            val effectivePosMs = (currentPosMs + subtitleOffsetMs).coerceAtLeast(0L)
            SubtitleParser.findActiveText(activeCues, effectivePosMs)
        } else {
            ""
        }
    }

    val topSafeInsets = WindowInsets.statusBarsIgnoringVisibility
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    val bottomSafeInsets = WindowInsets.navigationBarsIgnoringVisibility
        .union(WindowInsets.mandatorySystemGestures)
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build()
    }
    val audioBoostController = remember { NativeAudioBoostController() }
    var exoAudioSessionId by remember(exoPlayer) { mutableIntStateOf(exoPlayer.audioSessionId) }

    LaunchedEffect(exoAudioSessionId, settings.volumeBoostPercent, item?.id) {
        exoPlayer.volume = 1.0f
        if (exoAudioSessionId > 0) {
            audioBoostController.apply(exoAudioSessionId, settings.volumeBoostPercent)
        }
    }

    fun saveOfflineProgress(syncCloud: Boolean) {
        val current = item ?: return
        val posSec = (exoPlayer.currentPosition / 1000L).coerceAtLeast(0L)
        val durSec = (exoPlayer.duration.takeIf { it > 0L }?.div(1000L)) ?: 0L
        if (posSec < 3L) return
        viewModel.saveContinueWatching(
            tmdbId = current.tmdbId,
            imdbId = current.imdbId,
            mediaType = current.mediaType,
            title = current.title,
            posterPath = current.posterPath,
            backdropPath = current.backdropPath,
            seasonNumber = current.seasonNumber,
            episodeNumber = current.episodeNumber,
            episodeTitle = current.episodeTitle,
            preferredServerId = current.providerId,
            progressSeconds = posSec,
            durationSeconds = durSec,
            syncToCloud = syncCloud
        )
    }

    val latestSave by rememberUpdatedState<(Boolean) -> Unit> { sync ->
        saveOfflineProgress(sync)
    }

    // Load local file into ExoPlayer whenever currentDownloadId changes
    LaunchedEffect(item?.id, item?.localPath) {
        val current = item ?: return@LaunchedEffect
        val file = File(current.localPath)
        if (!file.exists() || file.length() == 0L) {
            playbackError = "Downloaded file is missing from device storage."
            return@LaunchedEffect
        }
        playbackError = null
        val saved = viewModel.getSavedProgress(
            mediaType = current.mediaType,
            tmdbId = current.tmdbId,
            seasonNumber = current.seasonNumber,
            episodeNumber = current.episodeNumber
        )
        val startMs = ((saved?.progressSeconds ?: 0L).coerceAtLeast(0L)) * 1000L
        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        exoPlayer.prepare()
        if (startMs >= 10_000L) {
            exoPlayer.seekTo(startMs)
        }
        exoPlayer.playWhenReady = true
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                exoAudioSessionId = audioSessionId
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = error.localizedMessage ?: "Unable to play local video file."
                isPlaying = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            latestSave(false)
            audioBoostController.release()
            exoPlayer.release()
        }
    }

    // Poll position/duration every 150ms for crisp subtitle synchronization + periodic resume persistence
    LaunchedEffect(exoPlayer, item?.id, isResumedInLifecycle) {
        var tick = 0
        while (true) {
            delay(150L)
            currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val d = exoPlayer.duration
            if (d > 0L) durationMs = d
            tick++
            if (tick % 34 == 0 && isPlaying) {
                latestSave(false)
            }
        }
    }

    // Screen Wakelock while actively playing offline video
    val keepScreenAwake = isResumedInLifecycle && isPlaying && playbackError == null
    DisposableEffect(keepScreenAwake, activity) {
        val window = activity?.window
        if (keepScreenAwake) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumedInLifecycle = true
                Lifecycle.Event.ON_PAUSE -> {
                    isResumedInLifecycle = false
                    exoPlayer.pause()
                    activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    latestSave(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Orientation + immersive fullscreen handler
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
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }

    fun exitOfflinePlayer() {
        latestSave(false)
        if (activity != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            val window = activity.window
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onBack()
    }

    BackHandler {
        when {
            isLocked -> isLocked = false
            isFullscreen -> isFullscreen = false
            else -> exitOfflinePlayer()
        }
    }

    fun seekBySeconds(deltaSec: Int) {
        val dur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (exoPlayer.currentPosition + deltaSec * 1000L).coerceIn(0L, dur)
        exoPlayer.seekTo(target)
        currentPosMs = target
    }

    if (item == null) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(CinemaObsidian)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Download not found.", color = Color.White)
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = { exitOfflinePlayer() }) { Text("Back") }
            }
        }
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isFullscreen) Color.Black else CinemaObsidian)
    ) {
        val portraitVideoHeight = (maxWidth * 9f / 16f)
            .coerceAtMost((maxHeight * 0.48f).coerceAtLeast(190.dp))

        Column(modifier = Modifier.fillMaxSize()) {
            if (!isFullscreen) {
                OfflineTopBar(
                    title = item.title,
                    subtitle = item.displaySubtitle,
                    qualityLabel = item.resolvedQualityLabel,
                    ccEnabled = ccEnabled && activeSubtitleTrack != null,
                    hasSubtitles = availableSubtitleTracks.isNotEmpty(),
                    isFullscreen = false,
                    isLocked = isLocked,
                    volumeBoostPercent = settings.volumeBoostPercent,
                    onBack = { exitOfflinePlayer() },
                    onOpenSubtitles = { showSubtitleSheet = true },
                    onOpenVolumeBoost = { showVolumeBoostSheet = true },
                    onToggleLock = { isLocked = !isLocked },
                    onToggleFullscreen = { isFullscreen = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CinemaSurface)
                        .windowInsetsPadding(topSafeInsets)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Video Frame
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
                        PlayerView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            useController = false
                            keepScreenOn = true
                            player = exoPlayer
                        }
                    },
                    update = { pv ->
                        if (pv.player !== exoPlayer) pv.player = exoPlayer
                        pv.keepScreenOn = keepScreenAwake
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            if (!isLocked && isFullscreen) hudVisible = !hudVisible
                        }
                )

                // Synchronized Offline Subtitle Overlay (.vtt / .srt)
                if (playbackError == null && activeSubtitleText.isNotBlank()) {
                    Box(
                        contentAlignment = Alignment.BottomCenter,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(
                                start = 18.dp,
                                end = 18.dp,
                                bottom = when {
                                    isFullscreen && hudVisible && !isLocked -> 132.dp
                                    isFullscreen -> 26.dp
                                    else -> 10.dp
                                }
                            )
                            .zIndex(4f)
                    ) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.74f),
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
                                    .testTag("offline_subtitle_overlay_text")
                            )
                        }
                    }
                }

                // Center Play/Pause tap button inside video frame when paused or HUD visible
                if (playbackError == null && (!isFullscreen || hudVisible) && !isLocked) {
                    Surface(
                        color = CinemaObsidian.copy(alpha = 0.65f),
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(58.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            }
                            .testTag("offline_center_play_pause")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                playbackError?.let { errMsg ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(CinemaObsidian.copy(alpha = 0.92f))
                            .padding(16.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = CinemaGold,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = errMsg, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            // Portrait Controls Area below video frame
            if (!isFullscreen) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(bottomSafeInsets)
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp)
                ) {
                    // Scrub Slider & Duration
                    val totalSec = (durationMs / 1000L).coerceAtLeast(1L)
                    val currentSec = (currentPosMs / 1000L).coerceIn(0L, totalSec)
                    Surface(
                        color = CinemaCard,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Slider(
                                value = (currentPosMs.toFloat() / durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f),
                                onValueChange = { frac ->
                                    val seekMs = (frac * durationMs.coerceAtLeast(1L)).toLong()
                                    exoPlayer.seekTo(seekMs)
                                    currentPosMs = seekMs
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = CinemaCrimson,
                                    activeTrackColor = CinemaCrimson,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                                )
                            )
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = formatDurationTimestamp(currentSec),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CinemaGold
                                )
                                Text(
                                    text = formatDurationTimestamp(totalSec),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Skip Intro + Next Downloaded Episode
                    if (item.isTv || nextOfflineEpisode != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (item.isTv) {
                                Button(
                                    onClick = { seekBySeconds(settings.skipIntroSeconds) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = CinemaObsidian
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(imageVector = Icons.Filled.FastForward, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Skip Intro (+${settings.skipIntroSeconds}s)", fontWeight = FontWeight.Bold)
                                }
                            }
                            if (nextOfflineEpisode != null) {
                                Button(
                                    onClick = {
                                        latestSave(false)
                                        currentDownloadId = nextOfflineEpisode.id
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CinemaCrimson,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(imageVector = Icons.Filled.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Next E${nextOfflineEpisode.episodeNumber}")
                                }
                            }
                        }
                    }

                    // Quick Seek Row (-10s, +10s, +SkipSec)
                    Surface(
                        color = CinemaCard,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            SeekControlsRow(
                                skipIntroSeconds = settings.skipIntroSeconds,
                                currentPositionSeconds = currentSec,
                                isFullscreen = false,
                                showTimestampAndFullscreen = false,
                                onRewind10 = { seekBySeconds(-10) },
                                onForward10 = { seekBySeconds(10) },
                                onForwardIntro = { seekBySeconds(settings.skipIntroSeconds) },
                                onToggleFullscreen = { isFullscreen = true }
                            )
                        }
                    }

                    // Landscape Fullscreen & Offline Wakelock Status
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { isFullscreen = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CinemaCrimson,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("offline_landscape_button")
                        ) {
                            Icon(imageVector = Icons.Filled.Fullscreen, contentDescription = "Landscape fullscreen")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Landscape Fullscreen", fontWeight = FontWeight.SemiBold)
                        }

                        Surface(
                            color = CinemaCard,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WbSunny,
                                    contentDescription = null,
                                    tint = if (keepScreenAwake) CinemaGold else Color.Gray,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (keepScreenAwake) "Awake" else "Paused",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (keepScreenAwake) CinemaGold else Color.Gray
                                )
                            }
                        }
                    }

                    // Offline Subtitles (CC) Control Card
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
                            .testTag("offline_portrait_cc_card")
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
                                    contentDescription = "Offline Subtitles",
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
                                            else -> "No Subtitles Saved"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (availableSubtitleTracks.isNotEmpty()) {
                                            "Tap to switch track, adjust sync (${formatSubtitleOffset(subtitleOffsetMs)}) or add .SRT/.VTT"
                                        } else {
                                            "Tap to add local .SRT/.VTT file or fetch subtitles"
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
                                        .testTag("offline_cc_quick_toggle")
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

                    // Offline Volume & Dialogue Boost Card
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
                            .testTag("offline_portrait_volume_boost_card")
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
                                            "Volume Boost: ${settings.volumeBoostPercent}% (${AudioBoostMath.gainDbLabel(settings.volumeBoostPercent)})"
                                        } else {
                                            "Volume Boost: 100% Normal"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Tap for 100%–200% speaker dialogue gain slider",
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
                                            "Volume Boost $next% (${AudioBoostMath.gainDbLabel(next)})"
                                        } else {
                                            "Volume Boost Off (100%)"
                                        }
                                    }
                                    .testTag("offline_volume_boost_quick_toggle")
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
                }
            }
        }

        // Fullscreen Floating HUD
        if (isFullscreen) {
            if (isLocked) {
                Surface(
                    color = CinemaObsidian.copy(alpha = 0.8f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(topSafeInsets)
                        .padding(16.dp)
                        .zIndex(12f)
                ) {
                    IconButton(onClick = { isLocked = false; hudVisible = true }) {
                        Icon(imageVector = Icons.Filled.Lock, contentDescription = "Unlock", tint = CinemaGold)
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
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Icon(imageVector = Icons.Filled.Tune, contentDescription = "Show controls", tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Controls", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                }

                AnimatedVisibility(
                    visible = hudVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(10f)
                ) {
                    OfflineTopBar(
                        title = item.title,
                        subtitle = item.displaySubtitle,
                        qualityLabel = item.resolvedQualityLabel,
                        ccEnabled = ccEnabled && activeSubtitleTrack != null,
                        hasSubtitles = availableSubtitleTracks.isNotEmpty(),
                        isFullscreen = true,
                        isLocked = isLocked,
                        volumeBoostPercent = settings.volumeBoostPercent,
                        onBack = { exitOfflinePlayer() },
                        onOpenSubtitles = { showSubtitleSheet = true },
                        onOpenVolumeBoost = { showVolumeBoostSheet = true },
                        onToggleLock = { isLocked = true },
                        onToggleFullscreen = { isFullscreen = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(CinemaObsidian.copy(alpha = 0.9f), Color.Transparent)))
                            .windowInsetsPadding(topSafeInsets)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                AnimatedVisibility(
                    visible = hudVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(10f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, CinemaObsidian.copy(alpha = 0.95f))))
                            .windowInsetsPadding(bottomSafeInsets)
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp)
                    ) {
                        Slider(
                            value = (currentPosMs.toFloat() / durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f),
                            onValueChange = { frac ->
                                val seekMs = (frac * durationMs.coerceAtLeast(1L)).toLong()
                                exoPlayer.seekTo(seekMs)
                                currentPosMs = seekMs
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = CinemaCrimson,
                                activeTrackColor = CinemaCrimson,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            )
                        )
                        SeekControlsRow(
                            skipIntroSeconds = settings.skipIntroSeconds,
                            currentPositionSeconds = (currentPosMs / 1000L).coerceAtLeast(0L),
                            isFullscreen = true,
                            showTimestampAndFullscreen = true,
                            onRewind10 = { seekBySeconds(-10) },
                            onForward10 = { seekBySeconds(10) },
                            onForwardIntro = { seekBySeconds(settings.skipIntroSeconds) },
                            onToggleFullscreen = { isFullscreen = false }
                        )
                    }
                }
            }
        }

        // Transient status notice pill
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
                color = CinemaObsidian.copy(alpha = 0.92f),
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
    }

    if (showSubtitleSheet) {
        OfflineSubtitleSheet(
            tracks = availableSubtitleTracks,
            activeTrackId = activeSubtitleTrack?.id,
            ccEnabled = ccEnabled,
            fontSizeSp = subtitleFontSizeSp,
            isFetchingOnline = isFetchingSubtitles,
            subtitleOffsetMs = subtitleOffsetMs,
            sheetTitle = "Offline Subtitles",
            onToggleCc = { enabled ->
                viewModel.setOfflineCcEnabled(enabled)
            },
            onSelectTrack = { trackId ->
                viewModel.selectOfflineSubtitleTrack(item.id, trackId)
            },
            onChangeFontSize = { sizeSp ->
                viewModel.setOfflineCcFontSizeSp(sizeSp)
            },
            onAdjustOffset = { delta ->
                val updated = viewModel.adjustSubtitleOffset(item.id, delta)
                statusNotice = "Subtitle sync ${formatSubtitleOffset(updated)}"
            },
            onResetOffset = {
                viewModel.resetSubtitleOffset(item.id)
                statusNotice = "Subtitle sync reset (0.0s)"
            },
            onImportSubtitleUri = { uri, displayName ->
                viewModel.importOfflineSubtitle(
                    mediaKey = item.id,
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
                isFetchingSubtitles = true
                viewModel.fetchSubtitlesForDownload(item.id) { result ->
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
            isNativePlayer = true,
            onSelectBoost = { pct ->
                viewModel.setVolumeBoostPercent(pct)
            },
            onDismiss = { showVolumeBoostSheet = false }
        )
    }
}

@Composable
private fun OfflineTopBar(
    title: String,
    subtitle: String,
    qualityLabel: String,
    ccEnabled: Boolean,
    hasSubtitles: Boolean,
    isFullscreen: Boolean,
    isLocked: Boolean,
    volumeBoostPercent: Int,
    onBack: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenVolumeBoost: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBoosted = volumeBoostPercent > PlayerSettings.DEFAULT_VOLUME_BOOST
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("offline_player_back")) {
            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            color = CinemaEmerald.copy(alpha = 0.16f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, CinemaEmerald.copy(alpha = 0.45f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Icon(imageVector = Icons.Filled.DownloadDone, contentDescription = null, tint = CinemaEmerald, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = qualityLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = CinemaEmerald
                )
            }
        }
        IconButton(
            onClick = onOpenSubtitles,
            modifier = Modifier.testTag("offline_topbar_cc_button")
        ) {
            Icon(
                imageVector = if (ccEnabled) Icons.Filled.ClosedCaption else Icons.Outlined.ClosedCaptionOff,
                contentDescription = "Subtitles and CC settings",
                tint = when {
                    ccEnabled -> CinemaEmerald
                    hasSubtitles -> CinemaGold
                    else -> Color.White.copy(alpha = 0.75f)
                }
            )
        }
        IconButton(
            onClick = onOpenVolumeBoost,
            modifier = Modifier.testTag("offline_topbar_volume_boost_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = if (isBoosted) "Volume Boost $volumeBoostPercent%" else "Volume Boost",
                tint = if (isBoosted) CinemaGold else Color.White.copy(alpha = 0.85f)
            )
        }
        IconButton(onClick = onToggleLock) {
            Icon(
                imageVector = if (isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                contentDescription = if (isLocked) "Unlock" else "Lock",
                tint = if (isLocked) CinemaGold else Color.White
            )
        }
        IconButton(onClick = onToggleFullscreen) {
            Icon(
                imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                tint = Color.White
            )
        }
    }
}
