package com.example.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.config.TmdbConfig
import com.example.models.MediaType
import com.example.models.TmdbMediaItem
import com.example.models.UiState
import com.example.services.CinemaViewModel
import com.example.services.HomeFeedData
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaObsidian
import com.example.widgets.MediaPosterCard
import com.example.widgets.TmdbKeyMissingBanner
import java.util.Locale

@Composable
fun SeriesScreen(
    viewModel: CinemaViewModel,
    onOpenDetail: (MediaType, Int) -> Unit,
    onPlaySeries: (mediaId: Int, title: String, season: Int, episode: Int, serverId: String?, progressSeconds: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()

    val watchlistIds = when (val ws = watchlistState) {
        is UiState.Success -> ws.data.map { "${it.mediaType}_${it.tmdbId}" }.toSet()
        else -> emptySet()
    }

    when (val state = homeState) {
        is UiState.Loading -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = modifier
                    .fillMaxSize()
                    .background(CinemaObsidian)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = CinemaCrimson)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Loading TV Series...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is UiState.Error -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = modifier
                    .fillMaxSize()
                    .background(CinemaObsidian)
                    .padding(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TmdbKeyMissingBanner(message = state.message)
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { viewModel.loadHomeFeed() },
                        colors = ButtonDefaults.buttonColors(containerColor = CinemaCrimson),
                        modifier = Modifier.testTag("series_retry_button")
                    ) {
                        Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Retry")
                    }
                }
            }
        }

        is UiState.Success -> {
            SeriesCatalogContent(
                feed = state.data,
                watchlistIds = watchlistIds,
                onSelectGenre = { viewModel.selectTvGenre(it) },
                onToggleWatchlist = { item, inList ->
                    viewModel.toggleWatchlist(
                        tmdbId = item.id,
                        mediaType = MediaType.TV,
                        title = item.displayTitle,
                        posterPath = item.posterPath,
                        backdropPath = item.backdropPath,
                        voteAverage = item.voteAverage,
                        releaseYear = item.releaseYear,
                        overview = item.overview,
                        currentlyInWatchlist = inList
                    )
                },
                onOpenDetail = { id -> onOpenDetail(MediaType.TV, id) },
                onPlayNow = { item ->
                    val saved = viewModel.getLatestShowProgress(item.id)
                    onPlaySeries(
                        item.id,
                        item.displayTitle,
                        saved?.seasonNumber?.takeIf { it > 0 } ?: 1,
                        saved?.episodeNumber?.takeIf { it > 0 } ?: 1,
                        saved?.preferredServerId ?: settings.defaultServerId,
                        saved?.progressSeconds ?: 0L
                    )
                },
                modifier = modifier
            )
        }
    }
}

@Composable
private fun SeriesCatalogContent(
    feed: HomeFeedData,
    watchlistIds: Set<String>,
    onSelectGenre: (com.example.models.Genre?) -> Unit,
    onToggleWatchlist: (TmdbMediaItem, Boolean) -> Unit,
    onOpenDetail: (Int) -> Unit,
    onPlayNow: (TmdbMediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val featuredSeries = feed.trendingTv.firstOrNull { it.backdropPath != null }
        ?: feed.popularTv.firstOrNull { it.backdropPath != null }
        ?: feed.popularTv.firstOrNull()

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = modifier
            .fillMaxSize()
            .background(CinemaObsidian)
            .statusBarsPadding()
    ) {
        item(key = "series_header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Tv,
                    contentDescription = null,
                    tint = CinemaCrimson,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "TV Series",
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )
            }
        }

        featuredSeries?.let { series ->
            item(key = "series_spotlight") {
                val inWatchlist = "tv_${series.id}" in watchlistIds
                SeriesSpotlightCard(
                    item = series,
                    inWatchlist = inWatchlist,
                    onPlayClick = { onPlayNow(series) },
                    onWatchlistClick = { onToggleWatchlist(series, inWatchlist) },
                    onInfoClick = { onOpenDetail(series.id) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }

        if (feed.tvGenres.isNotEmpty()) {
            item(key = "tv_genres") {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "all_tv_genres") {
                        FilterChip(
                            selected = feed.selectedTvGenre == null,
                            onClick = { onSelectGenre(null) },
                            label = { Text("All Series") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinemaCrimson,
                                selectedLabelColor = Color.White,
                                containerColor = CinemaCard,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                    items(feed.tvGenres, key = { "tv_genre_${it.id}" }) { genre ->
                        FilterChip(
                            selected = feed.selectedTvGenre?.id == genre.id,
                            onClick = { onSelectGenre(genre) },
                            label = { Text(genre.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinemaCrimson,
                                selectedLabelColor = Color.White,
                                containerColor = CinemaCard,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }

        if (feed.selectedTvGenre != null) {
            item(key = "tv_genre_results") {
                SeriesSectionHeader(title = "${feed.selectedTvGenre.name} Series")
                if (feed.isTvGenreLoading) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        CircularProgressIndicator(color = CinemaCrimson)
                    }
                } else {
                    SeriesPosterRow(items = feed.tvGenreResults, onOpenDetail = onOpenDetail)
                }
            }
        }

        if (feed.trendingTv.isNotEmpty()) {
            item(key = "trending_tv") {
                SeriesSectionHeader(title = "Trending TV Series")
                SeriesPosterRow(items = feed.trendingTv, onOpenDetail = onOpenDetail)
            }
        }

        if (feed.onTheAirTv.isNotEmpty()) {
            item(key = "on_the_air_tv") {
                SeriesSectionHeader(title = "On The Air")
                SeriesPosterRow(items = feed.onTheAirTv, onOpenDetail = onOpenDetail)
            }
        }

        if (feed.popularTv.isNotEmpty()) {
            item(key = "popular_tv") {
                SeriesSectionHeader(title = "Popular Series")
                SeriesPosterRow(items = feed.popularTv, onOpenDetail = onOpenDetail)
            }
        }

        if (feed.topRatedTv.isNotEmpty()) {
            item(key = "top_rated_tv") {
                SeriesSectionHeader(title = "Top Rated Series")
                SeriesPosterRow(items = feed.topRatedTv, onOpenDetail = onOpenDetail)
            }
        }
    }
}

@Composable
private fun SeriesSpotlightCard(
    item: TmdbMediaItem,
    inWatchlist: Boolean,
    onPlayClick: () -> Unit,
    onWatchlistClick: () -> Unit,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(250.dp)
            .clip(MaterialTheme.shapes.large)
            .background(CinemaCard)
    ) {
        AsyncImage(
            model = TmdbConfig.heroBackdropUrl(item.backdropPath ?: item.posterPath),
            contentDescription = item.displayTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to CinemaObsidian.copy(alpha = 0.2f),
                        0.55f to CinemaObsidian.copy(alpha = 0.6f),
                        1.0f to CinemaObsidian.copy(alpha = 0.96f)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = CinemaCrimson,
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = "FEATURED SERIES",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (item.voteAverage > 0.0) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = CinemaGold,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f", item.voteAverage),
                        style = MaterialTheme.typography.labelMedium,
                        color = CinemaGold
                    )
                }
                if (item.releaseYear.isNotBlank()) {
                    Text(
                        text = " • ${item.releaseYear}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.displayTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPlayClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = CinemaObsidian
                    ),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("series_spotlight_play")
                ) {
                    Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Watch S1 E1", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onWatchlistClick,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = CinemaObsidian.copy(alpha = 0.55f),
                        contentColor = Color.White
                    ),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(
                        imageVector = if (inWatchlist) Icons.Filled.Check else Icons.Filled.Add,
                        contentDescription = if (inWatchlist) "In Watchlist" else "Add to Watchlist"
                    )
                }
                OutlinedButton(
                    onClick = onInfoClick,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = CinemaObsidian.copy(alpha = 0.55f),
                        contentColor = Color.White
                    ),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("series_spotlight_info")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = "Episodes & Details"
                    )
                }
            }
        }
    }
}

@Composable
private fun SeriesSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp)
    )
}

@Composable
private fun SeriesPosterRow(
    items: List<TmdbMediaItem>,
    onOpenDetail: (Int) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(
            items = items,
            key = { "tv_${it.id}" }
        ) { item ->
            MediaPosterCard(
                item = item.copy(mediaTypeRaw = "tv"),
                onClick = { onOpenDetail(item.id) }
            )
        }
    }
}
