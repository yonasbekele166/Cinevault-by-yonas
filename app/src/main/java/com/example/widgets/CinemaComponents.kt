package com.example.widgets

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.config.StreamProvider
import com.example.config.StreamProviders
import com.example.config.TmdbConfig
import com.example.models.ContinueWatchingItem
import com.example.models.DownloadItem
import com.example.models.DownloadStatus
import com.example.models.Episode
import com.example.models.TmdbMediaItem
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaObsidian
import com.example.ui.theme.CinemaSurface
import java.util.Locale

@Composable
fun MediaPosterCard(
    item: TmdbMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(134.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("poster_card_${item.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(MaterialTheme.shapes.medium)
                .background(CinemaCard)
        ) {
            AsyncImage(
                model = TmdbConfig.posterUrl(item.posterPath),
                contentDescription = item.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (item.voteAverage > 0.0) {
                Surface(
                    color = CinemaObsidian.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = CinemaGold,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = String.format(Locale.US, "%.1f", item.voteAverage),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.displayTitle,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val typeLabel = if (item.resolvedMediaType().apiValue == "tv") "SERIES" else "MOVIE"
        val year = item.releaseYear.ifBlank { typeLabel }
        Text(
            text = "$typeLabel • $year",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
fun ContinueWatchingCard(
    item: ContinueWatchingItem,
    onResumeClick: () -> Unit,
    onRemoveClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val serverName = StreamProviders.findById(item.preferredServerId).name
    Card(
        colors = CardDefaults.cardColors(containerColor = CinemaCard),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .width(248.dp)
            .clickable(onClick = onResumeClick)
            .testTag("continue_card_${item.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
            ) {
                AsyncImage(
                    model = TmdbConfig.backdropUrl(item.backdropPath.ifBlank { item.posterPath }),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, CinemaObsidian.copy(alpha = 0.85f))
                            )
                        )
                )
                Surface(
                    color = CinemaCrimson,
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Resume ${item.title}",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onRemoveClick,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Remove from Continue Watching",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Surface(
                    color = CinemaObsidian.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = serverName,
                        style = MaterialTheme.typography.labelSmall,
                        color = CinemaGold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
            LinearProgressIndicator(
                progress = { item.progressFraction },
                color = CinemaCrimson,
                trackColor = Color.White.copy(alpha = 0.16f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
            )
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val timeLabel = if (item.progressSeconds >= 10L) {
                    com.example.services.formatDurationTimestamp(item.progressSeconds)
                } else null
                val subtitle = if (item.mediaType == "tv") {
                    val epCode = "S${item.seasonNumber} E${item.episodeNumber}"
                    buildList {
                        add(epCode)
                        if (timeLabel != null) add("Resume $timeLabel")
                        else if (item.episodeTitle.isNotBlank()) add(item.episodeTitle)
                    }.joinToString(" • ")
                } else {
                    if (timeLabel != null) "Resume • $timeLabel" else "Resume Movie"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun EpisodeRowCard(
    episode: Episode,
    isActive: Boolean = false,
    savedProgressSeconds: Long = 0L,
    savedDurationSeconds: Long = 0L,
    downloadItem: DownloadItem? = null,
    onPlayClick: () -> Unit,
    onDownloadClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (isActive) CinemaCrimson.copy(alpha = 0.14f) else CinemaCard,
        shape = MaterialTheme.shapes.medium,
        border = if (isActive) BorderStroke(1.dp, CinemaCrimson) else null,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onPlayClick)
            .testTag("episode_card_${episode.seasonNumber}_${episode.episodeNumber}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(128.dp)
                    .height(74.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(CinemaSurface)
            ) {
                AsyncImage(
                    model = TmdbConfig.stillUrl(episode.stillPath),
                    contentDescription = episode.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    color = CinemaObsidian.copy(alpha = 0.72f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play Episode ${episode.episodeNumber}",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (savedProgressSeconds >= 10L) {
                    val fraction = if (savedDurationSeconds > 0L) {
                        (savedProgressSeconds.toFloat() / savedDurationSeconds.toFloat()).coerceIn(0.05f, 1f)
                    } else {
                        0.25f
                    }
                    LinearProgressIndicator(
                        progress = { fraction },
                        color = CinemaCrimson,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "E${episode.episodeNumber.toString().padStart(2, '0')}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CinemaCrimson
                    )
                    episode.runtime?.takeIf { it > 0 }?.let { mins ->
                        Text(
                            text = " • ${mins}m",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (savedProgressSeconds >= 10L) {
                        Text(
                            text = " • ${com.example.services.formatDurationTimestamp(savedProgressSeconds)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CinemaGold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = episode.name.ifBlank { "Episode ${episode.episodeNumber}" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (episode.overview.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = episode.overview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onDownloadClick != null) {
                IconButton(
                    onClick = onDownloadClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("episode_download_${episode.seasonNumber}_${episode.episodeNumber}")
                ) {
                    when (downloadItem?.status) {
                        DownloadStatus.COMPLETED -> {
                            Icon(
                                imageVector = Icons.Filled.DownloadDone,
                                contentDescription = "Downloaded Episode ${episode.episodeNumber}",
                                tint = CinemaEmerald
                            )
                        }
                        DownloadStatus.RESOLVING, DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
                            Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    progress = { (downloadItem.progressPercent / 100f).coerceIn(0.05f, 1f) },
                                    strokeWidth = 2.5.dp,
                                    color = CinemaCrimson,
                                    trackColor = Color.White.copy(alpha = 0.2f),
                                    modifier = Modifier.size(26.dp)
                                )
                                Icon(
                                    imageVector = Icons.Filled.Pause,
                                    contentDescription = "Pause episode download",
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        DownloadStatus.PAUSED -> {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Resume episode download",
                                tint = CinemaGold
                            )
                        }
                        DownloadStatus.FAILED -> {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Retry episode download",
                                tint = CinemaCrimson
                            )
                        }
                        null -> {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Download Episode ${episode.episodeNumber}",
                                tint = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerSwitcherSheet(
    activeProvider: StreamProvider,
    adBlockerEnabled: Boolean,
    blockedCount: Int,
    onSelectProvider: (StreamProvider) -> Unit,
    onToggleAdBlocker: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                        imageVector = Icons.Filled.Dns,
                        contentDescription = null,
                        tint = CinemaCrimson
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Streaming Servers",
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
                Surface(
                    color = if (adBlockerEnabled) CinemaEmerald.copy(alpha = 0.16f) else CinemaCard,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onToggleAdBlocker(!adBlockerEnabled) }
                        .testTag("sheet_adblocker_toggle")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Ad Blocker status",
                            tint = if (adBlockerEnabled) CinemaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (adBlockerEnabled) "AdShield ON ($blockedCount)" else "AdShield OFF",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (adBlockerEnabled) CinemaEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Switch servers instantly if a stream buffers or fails to resolve.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                items(StreamProviders.providers, key = { it.id }) { provider ->
                    val isSelected = provider.id == activeProvider.id
                    Surface(
                        color = if (isSelected) CinemaCrimson.copy(alpha = 0.16f) else CinemaCard,
                        shape = MaterialTheme.shapes.medium,
                        border = if (isSelected) BorderStroke(1.dp, CinemaCrimson) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable {
                                onSelectProvider(provider)
                                onDismiss()
                            }
                            .testTag("server_option_${provider.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = provider.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        color = CinemaObsidian.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = provider.qualityLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CinemaGold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                val idTag = if (provider.supportsImdb) "IMDb + TMDb" else "TMDb"
                                Text(
                                    text = "${provider.primaryDomain} • $idTag",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Selected server",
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerPlayerDialog(
    youtubeKey: String,
    title: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = CinemaObsidian,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(MaterialTheme.shapes.large)
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "$title — Trailer",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close trailer"
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Color.Black)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                webViewClient = WebViewClient()
                                webChromeClient = WebChromeClient()
                                loadUrl("https://www.youtube.com/embed/$youtubeKey?autoplay=1&rel=0")
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
fun TmdbKeyMissingBanner(message: String, modifier: Modifier = Modifier) {
    Surface(
        color = CinemaGold.copy(alpha = 0.14f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, CinemaGold.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = CinemaGold
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
