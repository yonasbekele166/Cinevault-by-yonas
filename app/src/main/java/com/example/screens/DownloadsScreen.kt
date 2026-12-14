package com.example.screens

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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.config.StreamProviders
import com.example.config.TmdbConfig
import com.example.models.DownloadItem
import com.example.models.DownloadStatus
import com.example.models.MediaType
import com.example.models.formatFileSize
import com.example.services.CinemaViewModel
import com.example.services.LocalWatchProgress
import com.example.services.WatchProgressStore
import com.example.services.formatDurationTimestamp
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaCardElevated
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaObsidian
import com.example.ui.theme.CinemaSurface
import com.example.widgets.DeleteDownloadDialog

private enum class DownloadsFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    MOVIES("Movies"),
    SERIES("TV Series")
}

@Composable
fun DownloadsScreen(
    viewModel: CinemaViewModel,
    onPlayOffline: (downloadId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val downloads by viewModel.downloadsState.collectAsStateWithLifecycle()
    val localProgressMap by viewModel.localProgressMap.collectAsStateWithLifecycle()

    var selectedFilter by remember { mutableStateOf(DownloadsFilter.ALL) }
    var pendingDeleteItem by remember { mutableStateOf<DownloadItem?>(null) }
    val expandedShows = remember { mutableStateMapOf<Int, Boolean>() }

    val activeItems = remember(downloads) {
        downloads.filter { it.status != DownloadStatus.COMPLETED }
    }
    val completedMovies = remember(downloads) {
        downloads.filter { it.status == DownloadStatus.COMPLETED && !it.isTv }
    }
    val completedTvShows = remember(downloads) {
        downloads
            .filter { it.status == DownloadStatus.COMPLETED && it.isTv }
            .groupBy { it.tmdbId }
            .entries
            .map { (tmdbId, eps) ->
                val sortedEps = eps.sortedWith(
                    compareBy<DownloadItem> { it.seasonNumber }.thenBy { it.episodeNumber }
                )
                Triple(tmdbId, sortedEps.first(), sortedEps)
            }
    }

    val totalBytesUsed = remember(downloads) {
        downloads.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
    }
    val completedCount = remember(downloads) {
        downloads.count { it.status == DownloadStatus.COMPLETED }
    }

    val showActive = selectedFilter == DownloadsFilter.ALL || selectedFilter == DownloadsFilter.ACTIVE
    val showMovies = selectedFilter == DownloadsFilter.ALL || selectedFilter == DownloadsFilter.MOVIES
    val showSeries = selectedFilter == DownloadsFilter.ALL || selectedFilter == DownloadsFilter.SERIES

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .background(CinemaObsidian)
            .statusBarsPadding()
    ) {
        item(key = "header") {
            Text(
                text = "Downloads",
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Watch downloaded movies & episodes offline anytime",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Storage Summary Card
        item(key = "storage_summary") {
            Surface(
                color = CinemaCard,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            color = CinemaCrimson.copy(alpha = 0.16f),
                            shape = CircleShape,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Storage,
                                    contentDescription = null,
                                    tint = CinemaCrimson,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Offline Storage",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = "$completedCount ready • ${activeItems.size} in queue",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        color = CinemaObsidian,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = formatFileSize(totalBytesUsed),
                            style = MaterialTheme.typography.labelLarge,
                            color = CinemaGold,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Filter Chips
        item(key = "filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DownloadsFilter.entries, key = { it.name }) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinemaCrimson,
                            selectedLabelColor = Color.White,
                            containerColor = CinemaCard,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.testTag("downloads_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        if (downloads.isEmpty()) {
            item(key = "empty") {
                EmptyDownloadsView()
            }
        } else {
            // Active / Paused / Failed Queue
            if (showActive && activeItems.isNotEmpty()) {
                item(key = "active_header") {
                    Text(
                        text = "Active & Queued (${activeItems.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(activeItems, key = { "active_${it.id}" }) { item ->
                    ActiveDownloadCard(
                        item = item,
                        onPause = { viewModel.pauseDownload(item.id) },
                        onResume = { viewModel.resumeDownload(item.id) },
                        onRetry = { viewModel.retryDownload(item.id) },
                        onCancel = { viewModel.cancelOrDeleteDownload(item.id) }
                    )
                }
            }

            // Completed Movies
            if (showMovies && completedMovies.isNotEmpty()) {
                item(key = "movies_header") {
                    Text(
                        text = "Downloaded Movies (${completedMovies.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(completedMovies, key = { "movie_${it.id}" }) { movie ->
                    val savedProg = localProgressMap[
                        WatchProgressStore.exactKeyFor(MediaType.MOVIE, movie.tmdbId, 0, 0)
                    ]
                    CompletedMovieDownloadCard(
                        item = movie,
                        localProgress = savedProg,
                        onPlay = { onPlayOffline(movie.id) },
                        onDelete = { pendingDeleteItem = movie }
                    )
                }
            }

            // Completed TV Series (grouped by Show -> Season)
            if (showSeries && completedTvShows.isNotEmpty()) {
                item(key = "tv_header") {
                    Text(
                        text = "Downloaded TV Series (${completedTvShows.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(completedTvShows, key = { "show_${it.first}" }) { (showId, sample, episodes) ->
                    val isExpanded = expandedShows[showId] ?: true
                    DownloadedShowGroupCard(
                        sampleItem = sample,
                        episodes = episodes,
                        expanded = isExpanded,
                        localProgressMap = localProgressMap,
                        onToggleExpand = { expandedShows[showId] = !isExpanded },
                        onPlayEpisode = { ep -> onPlayOffline(ep.id) },
                        onDeleteEpisode = { ep -> pendingDeleteItem = ep }
                    )
                }
            }

            val nothingForFilter = (!showActive || activeItems.isEmpty()) &&
                (!showMovies || completedMovies.isEmpty()) &&
                (!showSeries || completedTvShows.isEmpty())
            if (nothingForFilter) {
                item(key = "filter_empty") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp)
                    ) {
                        Text(
                            text = "No ${selectedFilter.label.lowercase()} downloads yet.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    pendingDeleteItem?.let { itemToDelete ->
        DeleteDownloadDialog(
            item = itemToDelete,
            onConfirmDelete = { viewModel.cancelOrDeleteDownload(itemToDelete.id) },
            onDismiss = { pendingDeleteItem = null }
        )
    }
}

@Composable
private fun ActiveDownloadCard(
    item: DownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit
) {
    val providerName = StreamProviders.findById(item.providerId).name
    val isRunning = item.status == DownloadStatus.RESOLVING ||
        item.status == DownloadStatus.QUEUED ||
        item.status == DownloadStatus.DOWNLOADING
    val statusColor = when (item.status) {
        DownloadStatus.DOWNLOADING -> CinemaEmerald
        DownloadStatus.RESOLVING, DownloadStatus.QUEUED -> CinemaGold
        DownloadStatus.PAUSED -> Color.White
        DownloadStatus.FAILED -> CinemaCrimson
        DownloadStatus.COMPLETED -> CinemaEmerald
    }

    Surface(
        color = CinemaCard,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_download_card_${item.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            AsyncImage(
                model = TmdbConfig.posterUrl(item.posterPath ?: item.backdropPath),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(64.dp)
                    .aspectRatio(2f / 3f)
                    .clip(MaterialTheme.shapes.small)
                    .background(CinemaSurface)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (item.isTv) "${item.displaySubtitle} • ${item.resolvedQualityLabel} • $providerName" else "${item.resolvedQualityLabel} • $providerName",
                    style = MaterialTheme.typography.labelMedium,
                    color = CinemaGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))

                if (item.progressPercent <= 0 && (item.status == DownloadStatus.RESOLVING || item.status == DownloadStatus.DOWNLOADING)) {
                    LinearProgressIndicator(
                        color = statusColor,
                        trackColor = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { (item.progressPercent / 100f).coerceIn(0f, 1f) },
                        color = statusColor,
                        trackColor = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }

                Spacer(modifier = Modifier.height(5.dp))
                val hasSavedProgress = item.downloadedBytes > 0L || item.completedSegments > 0
                val statusDetailText = when {
                    item.status == DownloadStatus.FAILED -> {
                        item.errorMessage ?: "Download interrupted — tap Retry"
                    }
                    !item.statusNote.isNullOrBlank() && hasSavedProgress -> {
                        "${item.statusNote} • ${item.formattedProgress}"
                    }
                    !item.statusNote.isNullOrBlank() -> {
                        item.statusNote
                    }
                    else -> {
                        "${item.status.label} • ${item.formattedProgress}"
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = statusDetailText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.status == DownloadStatus.FAILED) CinemaCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.status == DownloadStatus.FAILED && hasSavedProgress) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Saved: ${item.formattedProgress}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CinemaGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${item.progressPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                when {
                    isRunning -> {
                        IconButton(
                            onClick = onPause,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("download_pause_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = "Pause download",
                                tint = Color.White
                            )
                        }
                    }
                    item.status == DownloadStatus.PAUSED -> {
                        IconButton(
                            onClick = onResume,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("download_resume_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Resume download",
                                tint = CinemaEmerald
                            )
                        }
                    }
                    else -> {
                        IconButton(
                            onClick = onRetry,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("download_retry_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Retry download",
                                tint = CinemaGold
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("download_cancel_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Cancel download",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletedMovieDownloadCard(
    item: DownloadItem,
    localProgress: LocalWatchProgress?,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = CinemaCard,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onPlay)
            .testTag("completed_download_movie_${item.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .aspectRatio(2f / 3f)
                    .clip(MaterialTheme.shapes.small)
                    .background(CinemaSurface)
            ) {
                AsyncImage(
                    model = TmdbConfig.posterUrl(item.posterPath ?: item.backdropPath),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    color = CinemaObsidian.copy(alpha = 0.78f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play ${item.title} offline",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = CinemaEmerald.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DownloadDone,
                                contentDescription = null,
                                tint = CinemaEmerald,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = item.resolvedQualityLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = CinemaEmerald
                            )
                        }
                    }
                    Text(
                        text = item.formattedSize,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.hasOfflineSubtitles) {
                        Surface(
                            color = CinemaGold.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "CC",
                                style = MaterialTheme.typography.labelSmall,
                                color = CinemaGold,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (localProgress != null && localProgress.progressSeconds >= 10L) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Resume from ${formatDurationTimestamp(localProgress.progressSeconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CinemaGold
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    LinearProgressIndicator(
                        progress = { localProgress.progressFraction },
                        color = CinemaCrimson,
                        trackColor = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                } else {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Ready for offline playback",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_download_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete ${item.title}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DownloadedShowGroupCard(
    sampleItem: DownloadItem,
    episodes: List<DownloadItem>,
    expanded: Boolean,
    localProgressMap: Map<String, LocalWatchProgress>,
    onToggleExpand: () -> Unit,
    onPlayEpisode: (DownloadItem) -> Unit,
    onDeleteEpisode: (DownloadItem) -> Unit
) {
    val totalBytes = episodes.sumOf { it.downloadedBytes }
    val seasonGroups = remember(episodes) {
        episodes.groupBy { it.seasonNumber }.toSortedMap()
    }

    Surface(
        color = CinemaCard,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("downloaded_show_group_${sampleItem.tmdbId}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(12.dp)
            ) {
                AsyncImage(
                    model = TmdbConfig.posterUrl(sampleItem.posterPath ?: sampleItem.backdropPath),
                    contentDescription = sampleItem.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(58.dp)
                        .aspectRatio(2f / 3f)
                        .clip(MaterialTheme.shapes.small)
                        .background(CinemaSurface)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sampleItem.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${episodes.size} Episode${if (episodes.size > 1) "s" else ""} • ${formatFileSize(totalBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CinemaGold
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse episodes" else "Expand episodes",
                    tint = Color.White
                )
            }

            if (expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                ) {
                    seasonGroups.forEach { (seasonNum, seasonEpisodes) ->
                        Text(
                            text = "Season $seasonNum",
                            style = MaterialTheme.typography.labelLarge,
                            color = CinemaCrimson,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        seasonEpisodes.forEach { ep ->
                            val epProg = localProgressMap[
                                WatchProgressStore.exactKeyFor(
                                    MediaType.TV,
                                    ep.tmdbId,
                                    ep.seasonNumber,
                                    ep.episodeNumber
                                )
                            ]
                            Surface(
                                color = CinemaCardElevated,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { onPlayEpisode(ep) }
                                    .testTag("completed_download_ep_${ep.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Surface(
                                        color = CinemaCrimson.copy(alpha = 0.2f),
                                        shape = CircleShape,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.PlayArrow,
                                                contentDescription = "Play ${ep.displaySubtitle}",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "E${ep.episodeNumber.toString().padStart(2, '0')} • ${ep.episodeTitle?.ifBlank { "Episode ${ep.episodeNumber}" } ?: "Episode ${ep.episodeNumber}"}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${ep.resolvedQualityLabel} • ${ep.formattedSize}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (ep.hasOfflineSubtitles) {
                                                Surface(
                                                    color = CinemaGold.copy(alpha = 0.16f),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = "CC",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = CinemaGold,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                            if (epProg != null && epProg.progressSeconds >= 10L) {
                                                Text(
                                                    text = "• ${formatDurationTimestamp(epProg.progressSeconds)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CinemaGold
                                                )
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = { onDeleteEpisode(ep) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("delete_download_${ep.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete Episode ${ep.episodeNumber}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDownloadsView() {
    Surface(
        color = CinemaCard,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 36.dp)
        ) {
            Surface(
                color = CinemaCrimson.copy(alpha = 0.14f),
                shape = CircleShape,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.DownloadForOffline,
                        contentDescription = null,
                        tint = CinemaCrimson,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "No Offline Downloads Yet",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Tap Download on any movie, episode, or inside the video player to save it for offline viewing without an internet connection.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
