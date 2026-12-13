package com.example.widgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.ClosedCaptionOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.models.DownloadStatus
import com.example.models.PlayerSettings
import com.example.models.StreamQuality
import com.example.services.AudioBoostMath
import com.example.services.NetworkSpeedSnapshot
import com.example.services.formatDurationTimestamp
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaObsidian
import com.example.ui.theme.CinemaSurface

@Composable
fun PlayerTopBar(
    title: String,
    subtitle: String,
    adBlockerEnabled: Boolean,
    blockedCount: Int,
    activeProviderName: String,
    qualityBadgeText: String,
    isAutoQuality: Boolean,
    isFullscreen: Boolean,
    isLocked: Boolean,
    onBack: () -> Unit,
    onToggleAdBlocker: () -> Unit,
    onOpenQualitySheet: () -> Unit,
    onOpenServerSheet: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleFullscreen: () -> Unit,
    downloadStatus: DownloadStatus? = null,
    downloadProgress: Int = 0,
    onDownloadClick: (() -> Unit)? = null,
    ccActive: Boolean = false,
    hasSubtitles: Boolean = false,
    onOpenSubtitlesClick: (() -> Unit)? = null,
    volumeBoostPercent: Int = PlayerSettings.DEFAULT_VOLUME_BOOST,
    onOpenVolumeBoostClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("player_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = Color.White
            )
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
            color = if (adBlockerEnabled) CinemaEmerald.copy(alpha = 0.18f) else CinemaCard,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onToggleAdBlocker)
                .testTag("player_adblocker_pill")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = "Toggle Ad Blocker",
                    tint = if (adBlockerEnabled) CinemaEmerald else Color.Gray,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "$blockedCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (adBlockerEnabled) CinemaEmerald else Color.Gray
                )
            }
        }

        Spacer(modifier = Modifier.width(5.dp))

        Surface(
            color = CinemaCard,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(
                1.dp,
                if (isAutoQuality) CinemaEmerald.copy(alpha = 0.55f) else CinemaGold.copy(alpha = 0.55f)
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenQualitySheet)
                .testTag("player_quality_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.HighQuality,
                    contentDescription = "Select streaming quality",
                    tint = if (isAutoQuality) CinemaEmerald else CinemaGold,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = qualityBadgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.width(5.dp))

        Surface(
            color = CinemaCrimson,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenServerSheet)
                .testTag("player_server_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Dns,
                    contentDescription = "Switch server",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = activeProviderName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }

        if (onDownloadClick != null) {
            IconButton(
                onClick = onDownloadClick,
                modifier = Modifier.testTag("player_topbar_download_button")
            ) {
                when (downloadStatus) {
                    DownloadStatus.COMPLETED -> {
                        Icon(
                            imageVector = Icons.Filled.DownloadDone,
                            contentDescription = "Downloaded for offline viewing",
                            tint = CinemaEmerald
                        )
                    }
                    DownloadStatus.DOWNLOADING,
                    DownloadStatus.RESOLVING,
                    DownloadStatus.QUEUED -> {
                        Box(contentAlignment = Alignment.Center) {
                            if (downloadStatus == DownloadStatus.DOWNLOADING && downloadProgress > 0) {
                                CircularProgressIndicator(
                                    progress = { (downloadProgress / 100f).coerceIn(0f, 1f) },
                                    strokeWidth = 2.dp,
                                    color = CinemaCrimson,
                                    trackColor = Color.White.copy(alpha = 0.25f),
                                    modifier = Modifier.size(28.dp)
                                )
                            } else {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = CinemaCrimson,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = "Pause download",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    DownloadStatus.PAUSED -> {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Resume download",
                            tint = CinemaGold
                        )
                    }
                    DownloadStatus.FAILED -> {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Retry download",
                            tint = CinemaCrimson
                        )
                    }
                    null -> {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = "Download for offline viewing",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        if (onOpenSubtitlesClick != null) {
            IconButton(
                onClick = onOpenSubtitlesClick,
                modifier = Modifier.testTag("player_topbar_cc_button")
            ) {
                Icon(
                    imageVector = if (ccActive) Icons.Filled.ClosedCaption else Icons.Outlined.ClosedCaptionOff,
                    contentDescription = "Subtitles and sync",
                    tint = when {
                        ccActive -> CinemaEmerald
                        hasSubtitles -> CinemaGold
                        else -> Color.White.copy(alpha = 0.85f)
                    }
                )
            }
        }

        if (onOpenVolumeBoostClick != null) {
            val isBoosted = volumeBoostPercent > PlayerSettings.DEFAULT_VOLUME_BOOST
            if (isBoosted) {
                Surface(
                    color = CinemaGold.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CinemaGold.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenVolumeBoostClick)
                        .testTag("player_topbar_volume_boost_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Volume Boost $volumeBoostPercent%",
                            tint = CinemaGold,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "$volumeBoostPercent%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = CinemaGold,
                            maxLines = 1
                        )
                    }
                }
            } else {
                IconButton(
                    onClick = onOpenVolumeBoostClick,
                    modifier = Modifier.testTag("player_topbar_volume_boost_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Volume Boost",
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }

        IconButton(
            onClick = onToggleLock,
            modifier = Modifier.testTag("player_lock_button")
        ) {
            Icon(
                imageVector = if (isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                contentDescription = if (isLocked) "Unlock controls" else "Lock controls",
                tint = if (isLocked) CinemaGold else Color.White
            )
        }

        IconButton(
            onClick = onToggleFullscreen,
            modifier = Modifier.testTag("player_fullscreen_button")
        ) {
            Icon(
                imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                contentDescription = if (isFullscreen) "Exit fullscreen" else "Enter landscape fullscreen",
                tint = Color.White
            )
        }
    }
}

@Composable
fun SeekControlsRow(
    skipIntroSeconds: Int,
    currentPositionSeconds: Long,
    isFullscreen: Boolean,
    showTimestampAndFullscreen: Boolean,
    onRewind10: () -> Unit,
    onForward10: () -> Unit,
    onForwardIntro: () -> Unit,
    onToggleFullscreen: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedButton(
            onClick = onRewind10,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = CinemaObsidian.copy(alpha = 0.85f),
                contentColor = Color.White
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .heightIn(min = 48.dp)
                .then(if (!showTimestampAndFullscreen) Modifier.weight(1f) else Modifier)
                .testTag("player_rewind_10_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Replay10,
                contentDescription = "Rewind 10s",
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("-10s", fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
            onClick = onForward10,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = CinemaObsidian.copy(alpha = 0.85f),
                contentColor = Color.White
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .heightIn(min = 48.dp)
                .then(if (!showTimestampAndFullscreen) Modifier.weight(1f) else Modifier)
                .testTag("player_forward_10_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Forward10,
                contentDescription = "Forward 10s",
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("+10s", fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
            onClick = onForwardIntro,
            border = BorderStroke(1.dp, CinemaGold.copy(alpha = 0.6f)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = CinemaObsidian.copy(alpha = 0.85f),
                contentColor = CinemaGold
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .heightIn(min = 48.dp)
                .then(if (!showTimestampAndFullscreen) Modifier.weight(1f) else Modifier)
                .testTag("player_forward_intro_button")
        ) {
            Text("+${skipIntroSeconds}s", fontWeight = FontWeight.SemiBold)
        }
        if (showTimestampAndFullscreen) {
            Spacer(modifier = Modifier.weight(1f))
            Surface(
                color = CinemaCard.copy(alpha = 0.90f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = formatDurationTimestamp(currentPositionSeconds),
                    style = MaterialTheme.typography.labelMedium,
                    color = CinemaGold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                )
            }
            Surface(
                color = CinemaObsidian.copy(alpha = 0.82f),
                shape = CircleShape,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
            ) {
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_bottom_fullscreen_button")
                ) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = if (isFullscreen) "Exit fullscreen" else "Landscape fullscreen",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun ResumePromptCard(
    resumeSeconds: Long,
    onResume: () -> Unit,
    onStartOver: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CinemaCard.copy(alpha = 0.95f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CinemaGold.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("player_resume_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onResume)
                    .padding(vertical = 4.dp)
                    .testTag("player_resume_from_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = CinemaGold,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Resume from ${formatDurationTimestamp(resumeSeconds)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onStartOver,
                modifier = Modifier.testTag("player_start_beginning_button")
            ) {
                Text(
                    text = "Start Over",
                    style = MaterialTheme.typography.labelMedium,
                    color = CinemaCrimson
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss resume prompt",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QualitySelectorSheet(
    selectedQuality: StreamQuality,
    networkSnapshot: NetworkSpeedSnapshot,
    onSelectQuality: (StreamQuality) -> Unit,
    onRetestSpeed: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val orderedQualities = listOf(
        StreamQuality.AUTO,
        StreamQuality.Q1080,
        StreamQuality.Q720,
        StreamQuality.Q480
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CinemaSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.HighQuality,
                        contentDescription = null,
                        tint = CinemaCrimson
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Streaming Quality",
                        style = MaterialTheme.typography.headlineMedium
                    )
                }

                TextButton(
                    onClick = onRetestSpeed,
                    enabled = !networkSnapshot.isTesting,
                    modifier = Modifier.testTag("quality_retest_button")
                ) {
                    if (networkSnapshot.isTesting) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = CinemaGold,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Re-test network speed",
                            tint = CinemaGold,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (networkSnapshot.isTesting) "Testing..." else "Test Speed",
                        color = CinemaGold,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Live connection & recommended tier pill
            Surface(
                color = CinemaCard,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NetworkCheck,
                        contentDescription = null,
                        tint = if (networkSnapshot.isConnected) CinemaEmerald else CinemaGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = networkSnapshot.connectionSummary,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                        Text(
                            text = "Recommended for current speed: ${networkSnapshot.recommendedQuality.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                orderedQualities.forEach { quality ->
                    val isSelected = selectedQuality == quality
                    val isRecommended = quality == StreamQuality.AUTO ||
                        (selectedQuality == StreamQuality.AUTO && quality == networkSnapshot.recommendedQuality)

                    Surface(
                        color = if (isSelected) CinemaCrimson.copy(alpha = 0.16f) else CinemaCard,
                        shape = MaterialTheme.shapes.medium,
                        border = if (isSelected) BorderStroke(1.dp, CinemaCrimson) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable {
                                onSelectQuality(quality)
                                onDismiss()
                            }
                            .testTag("quality_option_${quality.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (quality == StreamQuality.AUTO) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            tint = CinemaEmerald,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = if (quality == StreamQuality.AUTO) {
                                            "Auto • ${networkSnapshot.recommendedQuality.label}"
                                        } else {
                                            quality.label
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White
                                    )
                                    if (quality == StreamQuality.AUTO || (selectedQuality != StreamQuality.AUTO && quality == networkSnapshot.recommendedQuality)) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            color = CinemaEmerald.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = if (quality == StreamQuality.AUTO) "Adaptive" else "Suggested",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CinemaEmerald,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    } else if (isRecommended && selectedQuality == StreamQuality.AUTO) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            color = CinemaGold.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "Active Tier",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CinemaGold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (quality == StreamQuality.AUTO) {
                                        "Automatically switches 480p / 720p / 1080p based on speed"
                                    } else {
                                        quality.subtitle
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Selected quality",
                                    tint = CinemaCrimson
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VolumeBoostSheet(
    boostPercent: Int,
    isNativePlayer: Boolean,
    webBoostModeLabel: String? = null,
    onSelectBoost: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clamped = PlayerSettings.clampVolumeBoost(boostPercent)
    val isBoosted = clamped > PlayerSettings.DEFAULT_VOLUME_BOOST

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CinemaSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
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
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = if (isBoosted) CinemaGold else CinemaCrimson
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Volume & Dialogue Boost",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = if (isBoosted) CinemaGold.copy(alpha = 0.16f) else CinemaEmerald.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isBoosted) CinemaGold.copy(alpha = 0.6f) else CinemaEmerald.copy(alpha = 0.5f)
                    )
                ) {
                    Text(
                        text = if (isBoosted) "$clamped% Boost" else "100% Normal",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isBoosted) CinemaGold else CinemaEmerald,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("volume_boost_badge")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                color = CinemaCard,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Audio Gain Level",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        Text(
                            text = if (isNativePlayer) {
                                "${AudioBoostMath.shortBadgeText(clamped)} (${AudioBoostMath.gainDbLabel(clamped)})"
                            } else {
                                AudioBoostMath.shortBadgeText(clamped)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isBoosted) CinemaGold else CinemaEmerald
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Slider(
                        value = clamped.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 5f).let { kotlin.math.round(it) } * 5f).toInt()
                            onSelectBoost(PlayerSettings.clampVolumeBoost(snapped))
                        },
                        valueRange = PlayerSettings.DEFAULT_VOLUME_BOOST.toFloat()..PlayerSettings.MAX_VOLUME_BOOST.toFloat(),
                        steps = 19,
                        colors = SliderDefaults.colors(
                            thumbColor = if (isBoosted) CinemaGold else CinemaCrimson,
                            activeTrackColor = if (isBoosted) CinemaGold else CinemaCrimson,
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier.testTag("volume_boost_slider")
                    )

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("100% Normal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("150%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("200% Max", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val presets = listOf(
                    100 to "100% Normal",
                    150 to "150% Boost",
                    200 to "200% Max"
                )
                presets.forEach { (pct, label) ->
                    val selected = clamped == pct
                    OutlinedButton(
                        onClick = { onSelectBoost(pct) },
                        border = BorderStroke(
                            1.dp,
                            when {
                                selected && pct > 100 -> CinemaGold
                                selected -> CinemaCrimson
                                else -> Color.White.copy(alpha = 0.25f)
                            }
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = when {
                                selected && pct > 100 -> CinemaGold.copy(alpha = 0.16f)
                                selected -> CinemaCrimson.copy(alpha = 0.18f)
                                else -> CinemaCard
                            },
                            contentColor = when {
                                selected && pct > 100 -> CinemaGold
                                else -> Color.White
                            }
                        ),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("volume_boost_preset_$pct")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                color = CinemaCard,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(
                    1.dp,
                    if (isBoosted) CinemaGold.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = if (isBoosted) CinemaGold else CinemaEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isNativePlayer) {
                                if (isBoosted) {
                                    "Native Dialogue Gain Active (${AudioBoostMath.gainDbLabel(clamped)})"
                                } else {
                                    "Standard Native Audio (0.0 dB)"
                                }
                            } else {
                                webBoostModeLabel ?: if (isBoosted) {
                                    "Stream Unmuted & Volume Maxed (100%)"
                                } else {
                                    "Standard Embedded Stream Audio"
                                }
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isNativePlayer) {
                                "Applies smooth hardware loudness gain to offline ExoPlayer audio without external apps."
                            } else {
                                "Ensures embedded video is unmuted and set to full player volume, with Web Audio gain applied when permitted by the host."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
