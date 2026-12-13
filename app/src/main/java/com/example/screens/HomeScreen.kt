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
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.config.TmdbConfig
import com.example.models.ContinueWatchingItem
import com.example.models.MediaType
import com.example.models.TmdbMediaItem
import com.example.models.UiState
import com.example.services.CinemaViewModel
import com.example.services.HomeFeedData
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaObsidian
import com.example.widgets.ContinueWatchingCard
import com.example.widgets.MediaPosterCard
import com.example.widgets.TmdbKeyMissingBanner
import java.util.Locale

@Composable
fun HomeScreen(
    viewModel: CinemaViewModel,
    onOpenDetail: (MediaType, Int) -> Unit,
    onPlayNow: (mediaType: MediaType, mediaId: Int, title: String, season: Int, episode: Int, serverId: String?, progressSeconds: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val continueState by viewModel.continueWatchingState.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.checkForAppUpdate(context, manual = false)
    }

    val watchlistIds = when (val ws = watchlistState) {
        is UiState.Success -> ws.data.map { "${it.mediaType}_${it.tmdbId}" }.toSet()
        else -> emptySet()
    }
    val continueItems = (continueState as? UiState.Success)?.data.orEmpty()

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
                        text = "Loading Cinema Catalog...",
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
                        modifier = Modifier.testTag("home_retry_button")
                    ) {
                        Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Retry")
                    }
                }
            }
        }

        is UiState.Success -> {
            HomeFeedContent(
                feed = state.data,
                continueWatching = continueItems,
                watchlistIds = watchlistIds,
                adBlockerEnabled = settings.adBlockerEnabled,
                defaultServerId = settings.defaultServerId,
                onSelectGenre = { viewModel.selectGenre(it) },
                onToggleWatchlist = { item, inList ->
                    val type = item.resolvedMediaType()
                    viewModel.toggleWatchlist(
                        tmdbId = item.id,
                        mediaType = type,
                        title = item.displayTitle,
                        posterPath = item.posterPath,
                        backdropPath = item.backdropPath,
                        voteAverage = item.voteAverage,
                        releaseYear = item.releaseYear,
                        overview = item.overview,
                        currentlyInWatchlist = inList
                    )
                },
                onOpenDetail = onOpenDetail,
                onPlayNow = onPlayNow,
                onRemoveContinue = { docId, mType, tmdbId ->
                    viewModel.removeContinueWatching(docId, mType, tmdbId)
                },
                getSavedProgress = { mType, id ->
                    viewModel.getSavedProgress(mType, id)?.progressSeconds ?: 0L
                },
                modifier = modifier
            )
        }
    }
}

@Composable
private fun HomeFeedContent(
    feed: HomeFeedData,
    continueWatching: List<ContinueWatchingItem>,
    watchlistIds: Set<String>,
    adBlockerEnabled: Boolean,
    defaultServerId: String,
    onSelectGenre: (com.example.models.Genre?) -> Unit,
    onToggleWatchlist: (TmdbMediaItem, Boolean) -> Unit,
    onOpenDetail: (MediaType, Int) -> Unit,
    onPlayNow: (MediaType, Int, String, Int, Int, String?, Long) -> Unit,
    onRemoveContinue: (String, MediaType, Int) -> Unit,
    getSavedProgress: (MediaType, Int) -> Long,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = modifier
            .fillMaxSize()
            .background(CinemaObsidian)
    ) {
        feed.heroItem?.let { hero ->
            item(key = "hero") {
                val heroType = hero.resolvedMediaType()
                val inWatchlist = "${heroType.apiValue}_${hero.id}" in watchlistIds
                HeroBanner(
                    item = hero,
                    inWatchlist = inWatchlist,
                    adBlockerEnabled = adBlockerEnabled,
                    onPlayClick = {
                        val saved = getSavedProgress(heroType, hero.id)
                        onPlayNow(
                            heroType,
                            hero.id,
                            hero.displayTitle,
                            if (heroType == MediaType.TV) 1 else 0,
                            if (heroType == MediaType.TV) 1 else 0,
                            defaultServerId,
                            saved
                        )
                    },
                    onWatchlistClick = { onToggleWatchlist(hero, inWatchlist) },
                    onInfoClick = { onOpenDetail(heroType, hero.id) }
                )
            }
        }

        if (continueWatching.isNotEmpty()) {
            item(key = "continue_watching") {
                SectionHeader(title = "Continue Watching")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(continueWatching, key = { it.id }) { cw ->
                        val type = MediaType.fromApi(cw.mediaType)
                        ContinueWatchingCard(
                            item = cw,
                            onResumeClick = {
                                onPlayNow(
                                    type,
                                    cw.tmdbId.toInt(),
                                    cw.title,
                                    cw.seasonNumber.toInt(),
                                    cw.episodeNumber.toInt(),
                                    cw.preferredServerId,
                                    cw.progressSeconds
                                )
                            },
                            onRemoveClick = { onRemoveContinue(cw.id, type, cw.tmdbId.toInt()) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        if (feed.genres.isNotEmpty()) {
            item(key = "genres") {
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "all_genres") {
                        FilterChip(
                            selected = feed.selectedGenre == null,
                            onClick = { onSelectGenre(null) },
                            label = { Text("All") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinemaCrimson,
                                selectedLabelColor = Color.White,
                                containerColor = CinemaCard,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                    items(feed.genres, key = { it.id }) { genre ->
                        FilterChip(
                            selected = feed.selectedGenre?.id == genre.id,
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

        if (feed.selectedGenre != null) {
            item(key = "genre_results") {
                SectionHeader(title = "${feed.selectedGenre.name} Spotlight")
                if (feed.isGenreLoading) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        CircularProgressIndicator(color = CinemaCrimson)
                    }
                } else {
                    MediaPosterRow(items = feed.genreResults, onOpenDetail = onOpenDetail)
                }
            }
        }

        item(key = "trending") {
            SectionHeader(title = "Trending This Week")
            MediaPosterRow(items = feed.trending, onOpenDetail = onOpenDetail)
        }

        if (feed.trendingTv.isNotEmpty()) {
            item(key = "trending_tv") {
                SectionHeader(title = "Trending TV Series")
                MediaPosterRow(items = feed.trendingTv, onOpenDetail = onOpenDetail)
            }
        }

        item(key = "popular_movies") {
            SectionHeader(title = "Popular Movies")
            MediaPosterRow(items = feed.popularMovies, onOpenDetail = onOpenDetail)
        }

        item(key = "popular_tv") {
            SectionHeader(title = "Binge-Worthy Series")
            MediaPosterRow(items = feed.popularTv, onOpenDetail = onOpenDetail)
        }

        if (feed.onTheAirTv.isNotEmpty()) {
            item(key = "on_the_air_tv") {
                SectionHeader(title = "On The Air Series")
                MediaPosterRow(items = feed.onTheAirTv, onOpenDetail = onOpenDetail)
            }
        }

        item(key = "top_rated_movies") {
            SectionHeader(title = "Critically Acclaimed Films")
            MediaPosterRow(items = feed.topRatedMovies, onOpenDetail = onOpenDetail)
        }

        item(key = "top_rated_tv") {
            SectionHeader(title = "Top Rated TV Shows")
            MediaPosterRow(items = feed.topRatedTv, onOpenDetail = onOpenDetail)
        }
    }
}

@Composable
private fun HeroBanner(
    item: TmdbMediaItem,
    inWatchlist: Boolean,
    adBlockerEnabled: Boolean,
    onPlayClick: () -> Unit,
    onWatchlistClick: () -> Unit,
    onInfoClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(450.dp)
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
                        0.0f to CinemaObsidian.copy(alpha = 0.35f),
                        0.55f to CinemaObsidian.copy(alpha = 0.28f),
                        0.82f to CinemaObsidian.copy(alpha = 0.88f),
                        1.0f to CinemaObsidian
                    )
                )
        )

        // Brand & AdShield status header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .align(Alignment.TopCenter)
        ) {
            Text(
                text = "CINEVAULT",
                style = MaterialTheme.typography.headlineLarge,
                color = CinemaCrimson
            )
            Surface(
                color = CinemaObsidian.copy(alpha = 0.72f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(
                    1.dp,
                    if (adBlockerEnabled) CinemaEmerald.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.2f)
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = if (adBlockerEnabled) CinemaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (adBlockerEnabled) "AdShield Active" else "AdShield Off",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (adBlockerEnabled) CinemaEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = CinemaCrimson,
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = if (item.resolvedMediaType() == MediaType.TV) "SERIES" else "FILM",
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
                    Spacer(modifier = Modifier.width(8.dp))
                }
                if (item.releaseYear.isNotBlank()) {
                    Text(
                        text = item.releaseYear,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.displayTitle,
                style = MaterialTheme.typography.displayMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (item.overview.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.overview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onPlayClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = CinemaObsidian
                    ),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("hero_play_button")
                ) {
                    Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onWatchlistClick,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = CinemaObsidian.copy(alpha = 0.55f),
                        contentColor = Color.White
                    ),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("hero_watchlist_button")
                ) {
                    Icon(
                        imageVector = if (inWatchlist) Icons.Filled.Check else Icons.Filled.Add,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (inWatchlist) "Listed" else "My List", maxLines = 1)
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
                        .height(48.dp)
                        .testTag("hero_info_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = "Details"
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp)
    )
}

@Composable
private fun MediaPosterRow(
    items: List<TmdbMediaItem>,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(
            items = items,
            key = { "${it.resolvedMediaType().apiValue}_${it.id}" }
        ) { item ->
            MediaPosterCard(
                item = item,
                onClick = { onOpenDetail(item.resolvedMediaType(), item.id) }
            )
        }
    }
}
