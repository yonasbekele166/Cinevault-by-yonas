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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.models.CastMember
import com.example.models.ContinueWatchingItem
import com.example.models.DownloadItem
import com.example.models.DownloadStatus
import com.example.models.Episode
import com.example.models.MediaType
import com.example.models.SeasonDetail
import com.example.models.UiState
import com.example.services.CinemaViewModel
import com.example.services.LocalWatchProgress
import com.example.services.MediaDetailData
import com.example.services.WatchProgressStore
import com.example.services.formatDurationTimestamp
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaCardElevated
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaObsidian
import com.example.ui.theme.CinemaSurface
import com.example.widgets.DownloadQualitySheet
import com.example.widgets.EpisodeRowCard
import com.example.widgets.TmdbKeyMissingBanner
import com.example.widgets.TrailerPlayerDialog
import java.util.Locale

@Composable
fun DetailScreen(
    viewModel: CinemaViewModel,
    mediaType: MediaType,
    mediaId: Int,
    onBack: () -> Unit,
    onPlayStream: (
        mediaType: MediaType,
        tmdbId: Int,
        imdbId: String?,
        title: String,
        posterPath: String?,
        backdropPath: String?,
        season: Int,
        episode: Int,
        episodeTitle: String?,
        preferredServerId: String?,
        progressSeconds: Long
    ) -> Unit,
    onPlayOffline: (downloadId: String) -> Unit
) {
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val seasonState by viewModel.seasonState.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val continueState by viewModel.continueWatchingState.collectAsStateWithLifecycle()
    val localProgressMap by viewModel.localProgressMap.collectAsStateWithLifecycle()
    val downloads by viewModel.downloadsState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()

    val docKey = "${mediaType.apiValue}_$mediaId"
    val inWatchlist = (watchlistState as? UiState.Success)?.data?.any { it.id == docKey } == true
    val savedProgress: ContinueWatchingItem? =
        (continueState as? UiState.Success)?.data?.firstOrNull { it.id == docKey }
    val localLatestProgress: LocalWatchProgress? = remember(localProgressMap, mediaType, mediaId) {
        viewModel.getSavedProgress(mediaType, mediaId)
    }

    val effectiveSavedSeason = savedProgress?.seasonNumber?.toInt()?.takeIf { it > 0 }
        ?: localLatestProgress?.seasonNumber?.takeIf { it > 0 }
    val effectiveSavedEpisode = savedProgress?.episodeNumber?.toInt()?.takeIf { it > 0 }
        ?: localLatestProgress?.episodeNumber?.takeIf { it > 0 }
    val effectiveSavedSeconds = maxOf(
        savedProgress?.progressSeconds ?: 0L,
        localLatestProgress?.progressSeconds ?: 0L
    )
    val effectivePreferredServer = savedProgress?.preferredServerId?.takeIf { it.isNotBlank() }
        ?: localLatestProgress?.preferredServerId
        ?: settings.defaultServerId

    var selectedSeasonNumber by remember(mediaId) {
        mutableIntStateOf(effectiveSavedSeason ?: 1)
    }
    var userPickedSeason by remember(mediaId) { mutableStateOf(false) }
    var showTrailerKey by remember { mutableStateOf<Pair<String, String>?>(null) }
    var downloadSheetTarget by remember { mutableStateOf<DownloadTarget?>(null) }

    fun handleDownloadAction(target: DownloadTarget, existing: DownloadItem?) {
        when {
            existing?.isPlayableOffline == true -> onPlayOffline(existing.id)
            existing?.status == DownloadStatus.DOWNLOADING ||
                existing?.status == DownloadStatus.RESOLVING ||
                existing?.status == DownloadStatus.QUEUED -> viewModel.pauseDownload(existing.id)
            existing?.status == DownloadStatus.PAUSED -> viewModel.resumeDownload(existing.id)
            existing?.status == DownloadStatus.FAILED -> viewModel.retryDownload(existing.id)
            else -> downloadSheetTarget = target
        }
    }

    LaunchedEffect(mediaType, mediaId) {
        viewModel.loadMediaDetail(
            mediaType = mediaType,
            mediaId = mediaId,
            preferredSeason = effectiveSavedSeason
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CinemaObsidian)
    ) {
        when (val state = detailState) {
            is UiState.Loading -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator(color = CinemaCrimson)
                }
            }

            is UiState.Error -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(24.dp)
                ) {
                    TmdbKeyMissingBanner(message = state.message)
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { viewModel.loadMediaDetail(mediaType, mediaId) },
                        colors = ButtonDefaults.buttonColors(containerColor = CinemaCrimson)
                    ) {
                        Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Retry")
                    }
                }
            }

            is UiState.Success -> {
                when (val data = state.data) {
                    is MediaDetailData.Movie -> {
                        val movie = data.detail
                        val movieDownloadId = DownloadItem.idFor(MediaType.MOVIE, movie.id)
                        val movieDownload = downloads.firstOrNull { it.id == movieDownloadId }
                        MovieDetailContent(
                            movie = movie,
                            inWatchlist = inWatchlist,
                            savedSeconds = effectiveSavedSeconds,
                            downloadItem = movieDownload,
                            onPlayClick = { fromBeginning ->
                                onPlayStream(
                                    MediaType.MOVIE,
                                    movie.id,
                                    movie.externalIds?.imdbId,
                                    movie.title,
                                    movie.posterPath,
                                    movie.backdropPath,
                                    0,
                                    0,
                                    null,
                                    effectivePreferredServer,
                                    if (fromBeginning) 0L else effectiveSavedSeconds
                                )
                            },
                            onDownloadClick = {
                                handleDownloadAction(
                                    DownloadTarget(
                                        mediaType = MediaType.MOVIE,
                                        tmdbId = movie.id,
                                        imdbId = movie.externalIds?.imdbId,
                                        title = movie.title,
                                        subtitle = movie.releaseYear.ifBlank { "Movie" },
                                        posterPath = movie.posterPath,
                                        backdropPath = movie.backdropPath
                                    ),
                                    movieDownload
                                )
                            },
                            onTrailerClick = {
                                movie.primaryTrailerKey?.let { key ->
                                    showTrailerKey = key to movie.title
                                }
                            },
                            onToggleWatchlist = {
                                viewModel.toggleWatchlist(
                                    tmdbId = movie.id,
                                    mediaType = MediaType.MOVIE,
                                    title = movie.title,
                                    posterPath = movie.posterPath,
                                    backdropPath = movie.backdropPath,
                                    voteAverage = movie.voteAverage,
                                    releaseYear = movie.releaseYear,
                                    overview = movie.overview,
                                    currentlyInWatchlist = inWatchlist
                                )
                            }
                        )
                    }

                    is MediaDetailData.Tv -> {
                        val tv = data.detail
                        val seasons = tv.playableSeasons.ifEmpty { tv.seasons }
                        LaunchedEffect(seasons, effectiveSavedSeason) {
                            if (seasons.isEmpty()) return@LaunchedEffect
                            if (!userPickedSeason && effectiveSavedSeason != null && seasons.any { it.seasonNumber == effectiveSavedSeason }) {
                                if (selectedSeasonNumber != effectiveSavedSeason) {
                                    selectedSeasonNumber = effectiveSavedSeason
                                    viewModel.loadSeasonEpisodes(tv.id, effectiveSavedSeason)
                                }
                            } else if (seasons.none { it.seasonNumber == selectedSeasonNumber }) {
                                selectedSeasonNumber = seasons.first().seasonNumber
                                viewModel.loadSeasonEpisodes(tv.id, selectedSeasonNumber)
                            }
                        }
                        TvDetailContent(
                            tv = tv,
                            seasons = seasons,
                            selectedSeasonNumber = selectedSeasonNumber,
                            seasonState = seasonState,
                            inWatchlist = inWatchlist,
                            savedSeason = effectiveSavedSeason ?: 0,
                            savedEpisode = effectiveSavedEpisode ?: 0,
                            savedSeconds = effectiveSavedSeconds,
                            savedEpisodeTitle = savedProgress?.episodeTitle ?: localLatestProgress?.episodeTitle,
                            localProgressMap = localProgressMap,
                            downloads = downloads,
                            onRetrySeason = { viewModel.loadSeasonEpisodes(tv.id, selectedSeasonNumber) },
                            onSelectSeason = { seasonNum ->
                                userPickedSeason = true
                                selectedSeasonNumber = seasonNum
                                viewModel.loadSeasonEpisodes(tv.id, seasonNum)
                            },
                            onPlayEpisode = { seasonNum, ep ->
                                val epSaved = localProgressMap[
                                    WatchProgressStore.exactKeyFor(
                                        MediaType.TV,
                                        tv.id,
                                        seasonNum,
                                        ep.episodeNumber
                                    )
                                ]
                                val resumeSec = if (effectiveSavedSeason == seasonNum && effectiveSavedEpisode == ep.episodeNumber) {
                                    maxOf(effectiveSavedSeconds, epSaved?.progressSeconds ?: 0L)
                                } else {
                                    epSaved?.progressSeconds ?: 0L
                                }
                                onPlayStream(
                                    MediaType.TV,
                                    tv.id,
                                    tv.externalIds?.imdbId,
                                    tv.name,
                                    tv.posterPath,
                                    tv.backdropPath,
                                    seasonNum,
                                    ep.episodeNumber,
                                    ep.name,
                                    epSaved?.preferredServerId ?: effectivePreferredServer,
                                    resumeSec
                                )
                            },
                            onDownloadEpisode = { seasonNum, ep ->
                                val epId = DownloadItem.idFor(MediaType.TV, tv.id, seasonNum, ep.episodeNumber)
                                val existing = downloads.firstOrNull { it.id == epId }
                                handleDownloadAction(
                                    DownloadTarget(
                                        mediaType = MediaType.TV,
                                        tmdbId = tv.id,
                                        imdbId = tv.externalIds?.imdbId,
                                        title = tv.name,
                                        subtitle = "S${seasonNum.toString().padStart(2, '0')}E${ep.episodeNumber.toString().padStart(2, '0')} • ${ep.name}",
                                        posterPath = tv.posterPath,
                                        backdropPath = tv.backdropPath,
                                        seasonNumber = seasonNum,
                                        episodeNumber = ep.episodeNumber,
                                        episodeTitle = ep.name
                                    ),
                                    existing
                                )
                            },
                            onResumeOrStartClick = { episodes, fromBeginning ->
                                val resumeSeason = if (fromBeginning) {
                                    selectedSeasonNumber
                                } else {
                                    effectiveSavedSeason ?: selectedSeasonNumber
                                }
                                val resumeEpNum = if (fromBeginning) {
                                    episodes.firstOrNull()?.episodeNumber ?: 1
                                } else {
                                    effectiveSavedEpisode ?: episodes.firstOrNull()?.episodeNumber ?: 1
                                }
                                val matchedEp = episodes.firstOrNull { it.episodeNumber == resumeEpNum }
                                onPlayStream(
                                    MediaType.TV,
                                    tv.id,
                                    tv.externalIds?.imdbId,
                                    tv.name,
                                    tv.posterPath,
                                    tv.backdropPath,
                                    resumeSeason,
                                    resumeEpNum,
                                    matchedEp?.name ?: savedProgress?.episodeTitle ?: localLatestProgress?.episodeTitle,
                                    effectivePreferredServer,
                                    if (fromBeginning) 0L else effectiveSavedSeconds
                                )
                            },
                            onTrailerClick = {
                                tv.primaryTrailerKey?.let { key ->
                                    showTrailerKey = key to tv.name
                                }
                            },
                            onToggleWatchlist = {
                                viewModel.toggleWatchlist(
                                    tmdbId = tv.id,
                                    mediaType = MediaType.TV,
                                    title = tv.name,
                                    posterPath = tv.posterPath,
                                    backdropPath = tv.backdropPath,
                                    voteAverage = tv.voteAverage,
                                    releaseYear = tv.releaseYear,
                                    overview = tv.overview,
                                    currentlyInWatchlist = inWatchlist
                                )
                            }
                        )
                    }
                }
            }
        }

        // Top Floating Back Button
        Surface(
            color = CinemaObsidian.copy(alpha = 0.72f),
            shape = CircleShape,
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(14.dp)
                .align(Alignment.TopStart)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }
        }
    }

    showTrailerKey?.let { (key, title) ->
        TrailerPlayerDialog(
            youtubeKey = key,
            title = title,
            onDismiss = { showTrailerKey = null }
        )
    }

    downloadSheetTarget?.let { target ->
        val mediaKey = DownloadItem.idFor(
            target.mediaType,
            target.tmdbId,
            target.seasonNumber,
            target.episodeNumber
        )
        DownloadQualitySheet(
            title = target.title,
            subtitle = target.subtitle,
            initialProviderId = effectivePreferredServer,
            hasCachedStream = viewModel.getCapturedStream(mediaKey) != null,
            onStartDownload = { quality, providerId ->
                viewModel.startDownload(
                    mediaType = target.mediaType,
                    tmdbId = target.tmdbId,
                    imdbId = target.imdbId,
                    title = target.title,
                    posterPath = target.posterPath,
                    backdropPath = target.backdropPath,
                    seasonNumber = target.seasonNumber,
                    episodeNumber = target.episodeNumber,
                    episodeTitle = target.episodeTitle,
                    quality = quality,
                    preferredProviderId = providerId
                )
            },
            onDismiss = { downloadSheetTarget = null }
        )
    }
}

private data class DownloadTarget(
    val mediaType: MediaType,
    val tmdbId: Int,
    val imdbId: String?,
    val title: String,
    val subtitle: String,
    val posterPath: String?,
    val backdropPath: String?,
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
    val episodeTitle: String? = null
)

@Composable
private fun MovieDetailContent(
    movie: com.example.models.MovieDetail,
    inWatchlist: Boolean,
    savedSeconds: Long,
    downloadItem: DownloadItem?,
    onPlayClick: (fromBeginning: Boolean) -> Unit,
    onDownloadClick: () -> Unit,
    onTrailerClick: () -> Unit,
    onToggleWatchlist: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 36.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "header") {
            DetailBackdropHeader(
                title = movie.title,
                backdropPath = movie.backdropPath ?: movie.posterPath,
                posterPath = movie.posterPath,
                voteAverage = movie.voteAverage,
                metaLine = buildList {
                    if (movie.releaseYear.isNotBlank()) add(movie.releaseYear)
                    movie.runtime?.takeIf { it > 0 }?.let { add("${it}m") }
                    add("Movie")
                }.joinToString(" • "),
                genres = movie.genres.map { it.name }
            )
        }

        item(key = "actions") {
            val playLabel = if (savedSeconds >= 10L) {
                "Resume Movie • ${formatDurationTimestamp(savedSeconds)}"
            } else {
                "Play Movie"
            }
            DetailActionRow(
                playLabel = playLabel,
                downloadDefaultLabel = "Download Movie",
                downloadItem = downloadItem,
                showStartFromBeginning = savedSeconds >= 10L,
                hasTrailer = movie.primaryTrailerKey != null,
                inWatchlist = inWatchlist,
                onPlayClick = { onPlayClick(false) },
                onStartFromBeginningClick = { onPlayClick(true) },
                onDownloadClick = onDownloadClick,
                onTrailerClick = onTrailerClick,
                onToggleWatchlist = onToggleWatchlist
            )
        }

        if (movie.overview.isNotBlank()) {
            item(key = "overview") {
                OverviewSection(tagline = movie.tagline, overview = movie.overview)
            }
        }

        val cast = movie.credits?.cast.orEmpty().take(16)
        if (cast.isNotEmpty()) {
            item(key = "cast") {
                CastRail(cast = cast)
            }
        }
    }
}

@Composable
private fun TvDetailContent(
    tv: com.example.models.TvDetail,
    seasons: List<com.example.models.SeasonSummary>,
    selectedSeasonNumber: Int,
    seasonState: UiState<SeasonDetail>,
    inWatchlist: Boolean,
    savedSeason: Int,
    savedEpisode: Int,
    savedSeconds: Long,
    savedEpisodeTitle: String?,
    localProgressMap: Map<String, LocalWatchProgress>,
    downloads: List<DownloadItem>,
    onRetrySeason: () -> Unit,
    onSelectSeason: (Int) -> Unit,
    onPlayEpisode: (Int, Episode) -> Unit,
    onDownloadEpisode: (Int, Episode) -> Unit,
    onResumeOrStartClick: (List<Episode>, Boolean) -> Unit,
    onTrailerClick: () -> Unit,
    onToggleWatchlist: () -> Unit
) {
    val episodes = (seasonState as? UiState.Success)?.data?.episodes.orEmpty()
    var seasonDropdownExpanded by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 36.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "header") {
            DetailBackdropHeader(
                title = tv.name,
                backdropPath = tv.backdropPath ?: tv.posterPath,
                posterPath = tv.posterPath,
                voteAverage = tv.voteAverage,
                metaLine = buildList {
                    if (tv.releaseYear.isNotBlank()) add(tv.releaseYear)
                    if (tv.numberOfSeasons > 0) {
                        add("${tv.numberOfSeasons} Season${if (tv.numberOfSeasons > 1) "s" else ""}")
                    }
                    tv.episodeRunTime.firstOrNull()?.takeIf { it > 0 }?.let { add("~${it}m/ep") }
                }.joinToString(" • "),
                genres = tv.genres.map { it.name }
            )
        }

        item(key = "actions") {
            val hasResume = savedSeason > 0 && savedEpisode > 0
            val targetSeason = if (hasResume) savedSeason else selectedSeasonNumber
            val targetEpNum = if (hasResume) savedEpisode else episodes.firstOrNull()?.episodeNumber ?: 1
            val targetEp = episodes.firstOrNull { it.episodeNumber == targetEpNum }
                ?: Episode(
                    id = 0,
                    episodeNumber = targetEpNum,
                    seasonNumber = targetSeason,
                    name = savedEpisodeTitle ?: "Episode $targetEpNum"
                )
            val targetDownloadId = DownloadItem.idFor(MediaType.TV, tv.id, targetSeason, targetEpNum)
            val targetDownload = downloads.firstOrNull { it.id == targetDownloadId }

            val playLabel = if (hasResume) {
                val timePart = if (savedSeconds >= 10L) " • ${formatDurationTimestamp(savedSeconds)}" else ""
                "Resume S$savedSeason E$savedEpisode$timePart"
            } else {
                "Watch S$selectedSeasonNumber E1"
            }
            DetailActionRow(
                playLabel = playLabel,
                downloadDefaultLabel = "Download S$targetSeason E$targetEpNum",
                downloadItem = targetDownload,
                showStartFromBeginning = hasResume && savedSeconds >= 10L,
                hasTrailer = tv.primaryTrailerKey != null,
                inWatchlist = inWatchlist,
                onPlayClick = { onResumeOrStartClick(episodes, false) },
                onStartFromBeginningClick = { onResumeOrStartClick(episodes, true) },
                onDownloadClick = { onDownloadEpisode(targetSeason, targetEp) },
                onTrailerClick = onTrailerClick,
                onToggleWatchlist = onToggleWatchlist
            )
        }

        if (tv.overview.isNotBlank()) {
            item(key = "overview") {
                OverviewSection(tagline = tv.tagline, overview = tv.overview)
            }
        }

        val cast = tv.credits?.cast.orEmpty().take(16)
        if (cast.isNotEmpty()) {
            item(key = "cast") {
                CastRail(cast = cast)
            }
        }

        item(key = "season_selector") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Episodes",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )

                if (seasons.isNotEmpty()) {
                    val activeSeason = seasons.firstOrNull { it.seasonNumber == selectedSeasonNumber }
                        ?: seasons.first()
                    Box {
                        Surface(
                            color = CinemaCardElevated,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.small)
                                .clickable { seasonDropdownExpanded = true }
                                .testTag("season_selector_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "Season ${activeSeason.seasonNumber} (${activeSeason.episodeCount} eps)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = "Select Season",
                                    tint = Color.White
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = seasonDropdownExpanded,
                            onDismissRequest = { seasonDropdownExpanded = false },
                            modifier = Modifier.background(CinemaSurface)
                        ) {
                            seasons.forEach { season ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Season ${season.seasonNumber} • ${season.episodeCount} Episodes",
                                            color = if (season.seasonNumber == selectedSeasonNumber) CinemaCrimson else Color.White
                                        )
                                    },
                                    onClick = {
                                        seasonDropdownExpanded = false
                                        onSelectSeason(season.seasonNumber)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        when (seasonState) {
            is UiState.Loading -> {
                item(key = "episodes_loading") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        CircularProgressIndicator(color = CinemaCrimson)
                    }
                }
            }

            is UiState.Error -> {
                item(key = "episodes_error") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = seasonState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onRetrySeason,
                            border = BorderStroke(1.dp, CinemaCrimson),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry Season $selectedSeasonNumber")
                        }
                    }
                }
            }

            is UiState.Success -> {
                items(
                    items = seasonState.data.episodes,
                    key = { "ep_${it.seasonNumber}_${it.episodeNumber}" }
                ) { episode ->
                    val isActive = savedSeason == episode.seasonNumber &&
                        savedEpisode == episode.episodeNumber
                    val epProgress = localProgressMap[
                        WatchProgressStore.exactKeyFor(
                            MediaType.TV,
                            tv.id,
                            episode.seasonNumber,
                            episode.episodeNumber
                        )
                    ]
                    val epDownloadId = DownloadItem.idFor(
                        MediaType.TV,
                        tv.id,
                        episode.seasonNumber,
                        episode.episodeNumber
                    )
                    val epDownload = downloads.firstOrNull { it.id == epDownloadId }
                    EpisodeRowCard(
                        episode = episode,
                        isActive = isActive,
                        savedProgressSeconds = epProgress?.progressSeconds ?: 0L,
                        savedDurationSeconds = epProgress?.durationSeconds ?: 0L,
                        downloadItem = epDownload,
                        onPlayClick = { onPlayEpisode(selectedSeasonNumber, episode) },
                        onDownloadClick = { onDownloadEpisode(selectedSeasonNumber, episode) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailBackdropHeader(
    title: String,
    backdropPath: String?,
    posterPath: String?,
    voteAverage: Double,
    metaLine: String,
    genres: List<String>
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(340.dp)
    ) {
        AsyncImage(
            model = TmdbConfig.heroBackdropUrl(backdropPath),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to CinemaObsidian.copy(alpha = 0.25f),
                        0.55f to CinemaObsidian.copy(alpha = 0.65f),
                        1.0f to CinemaObsidian
                    )
                )
        )
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            AsyncImage(
                model = TmdbConfig.posterUrl(posterPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(98.dp)
                    .aspectRatio(2f / 3f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(CinemaCard)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.displayMedium,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (voteAverage > 0.0) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = CinemaGold,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = String.format(Locale.US, "%.1f", voteAverage),
                            style = MaterialTheme.typography.labelMedium,
                            color = CinemaGold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (genres.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(genres.take(4)) { genreName ->
                            Surface(
                                color = CinemaCard.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = genreName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.88f),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailActionRow(
    playLabel: String,
    downloadDefaultLabel: String,
    downloadItem: DownloadItem?,
    showStartFromBeginning: Boolean,
    hasTrailer: Boolean,
    inWatchlist: Boolean,
    onPlayClick: () -> Unit,
    onStartFromBeginningClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onTrailerClick: () -> Unit,
    onToggleWatchlist: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Button(
            onClick = onPlayClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = CinemaCrimson,
                contentColor = Color.White
            ),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("detail_play_button")
        ) {
            Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = playLabel, fontWeight = FontWeight.Bold)
        }

        // Offline Download Action Button
        val downloadLabel = when (downloadItem?.status) {
            DownloadStatus.COMPLETED -> "Downloaded (${downloadItem.formattedSize}) • Play Offline"
            DownloadStatus.RESOLVING -> "Finding stream..."
            DownloadStatus.QUEUED -> "Queued for download..."
            DownloadStatus.DOWNLOADING -> "Downloading ${downloadItem.progressPercent}% • Tap to Pause"
            DownloadStatus.PAUSED -> "Paused (${downloadItem.progressPercent}%) • Tap to Resume"
            DownloadStatus.FAILED -> "Download Failed • Tap to Retry"
            null -> downloadDefaultLabel
        }
        val downloadIcon = when (downloadItem?.status) {
            DownloadStatus.COMPLETED -> Icons.Filled.DownloadDone
            DownloadStatus.DOWNLOADING, DownloadStatus.RESOLVING, DownloadStatus.QUEUED -> Icons.Filled.Pause
            DownloadStatus.PAUSED -> Icons.Filled.PlayArrow
            DownloadStatus.FAILED -> Icons.Filled.Refresh
            null -> Icons.Filled.Download
        }
        val downloadTint = when (downloadItem?.status) {
            DownloadStatus.COMPLETED -> CinemaEmerald
            DownloadStatus.PAUSED -> CinemaGold
            DownloadStatus.FAILED -> CinemaCrimson
            else -> Color.White
        }
        OutlinedButton(
            onClick = onDownloadClick,
            border = BorderStroke(
                1.dp,
                if (downloadItem?.status == DownloadStatus.COMPLETED) CinemaEmerald else CinemaCardElevated
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = CinemaCard,
                contentColor = Color.White
            ),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("detail_download_button")
        ) {
            Icon(imageVector = downloadIcon, contentDescription = null, tint = downloadTint)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = downloadLabel,
                color = downloadTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (showStartFromBeginning) {
            OutlinedButton(
                onClick = onStartFromBeginningClick,
                border = BorderStroke(1.dp, CinemaCardElevated),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = CinemaCard,
                    contentColor = Color.White
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("detail_start_over_button")
            ) {
                Icon(imageVector = Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Start from Beginning")
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onToggleWatchlist,
                border = BorderStroke(1.dp, if (inWatchlist) CinemaCrimson else CinemaCardElevated),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = CinemaCard,
                    contentColor = Color.White
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("detail_watchlist_button")
            ) {
                Icon(
                    imageVector = if (inWatchlist) Icons.Filled.Check else Icons.Filled.Add,
                    contentDescription = null,
                    tint = if (inWatchlist) CinemaCrimson else Color.White
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (inWatchlist) "In Watchlist" else "Add to Watchlist")
            }

            if (hasTrailer) {
                OutlinedButton(
                    onClick = onTrailerClick,
                    border = BorderStroke(1.dp, CinemaCardElevated),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = CinemaCard,
                        contentColor = Color.White
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("detail_trailer_button")
                ) {
                    Icon(imageVector = Icons.Filled.Movie, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Trailer")
                }
            }
        }
    }
}

@Composable
private fun OverviewSection(tagline: String?, overview: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (!tagline.isNullOrBlank()) {
            Text(
                text = "\"$tagline\"",
                style = MaterialTheme.typography.titleMedium,
                color = CinemaGold
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        Text(
            text = overview,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CastRail(cast: List<CastMember>) {
    Column(modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)) {
        Text(
            text = "Top Cast",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(cast, key = { it.id }) { member ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(86.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(CinemaCard)
                    ) {
                        if (member.profilePath != null) {
                            AsyncImage(
                                model = TmdbConfig.profileUrl(member.profilePath),
                                contentDescription = member.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = member.name,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = member.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!member.character.isNullOrBlank()) {
                        Text(
                            text = member.character,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
