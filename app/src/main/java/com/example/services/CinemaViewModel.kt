package com.example.services

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.config.StreamProviders
import com.example.config.TmdbConfig
import com.example.models.CapturedStreamInfo
import com.example.models.CapturedSubtitleTrack
import com.example.models.ContinueWatchingItem
import com.example.models.DownloadItem
import com.example.models.Genre
import com.example.models.MediaSubtitleConfig
import com.example.models.MediaType
import com.example.models.MovieDetail
import com.example.models.PlayerSettings
import com.example.models.SeasonDetail
import com.example.models.StreamQuality
import com.example.models.TmdbMediaItem
import com.example.models.TvDetail
import com.example.models.UiState
import com.example.models.WatchlistItem
import java.util.concurrent.ConcurrentHashMap
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SearchFilter(val label: String) {
    ALL("All"),
    MOVIE("Movies"),
    TV("TV Series")
}

data class HomeFeedData(
    val heroItem: TmdbMediaItem?,
    val trending: List<TmdbMediaItem>,
    val popularMovies: List<TmdbMediaItem>,
    val topRatedMovies: List<TmdbMediaItem>,
    val trendingTv: List<TmdbMediaItem> = emptyList(),
    val onTheAirTv: List<TmdbMediaItem> = emptyList(),
    val popularTv: List<TmdbMediaItem>,
    val topRatedTv: List<TmdbMediaItem>,
    val genres: List<Genre>,
    val tvGenres: List<Genre> = emptyList(),
    val selectedGenre: Genre? = null,
    val genreResults: List<TmdbMediaItem> = emptyList(),
    val isGenreLoading: Boolean = false,
    val selectedTvGenre: Genre? = null,
    val tvGenreResults: List<TmdbMediaItem> = emptyList(),
    val isTvGenreLoading: Boolean = false
)

sealed interface MediaDetailData {
    data class Movie(val detail: MovieDetail) : MediaDetailData
    data class Tv(val detail: TvDetail) : MediaDetailData
}

@OptIn(FlowPreview::class)
class CinemaViewModel(
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val watchProgressStore: WatchProgressStore,
    private val networkQualityMonitor: NetworkQualityMonitor,
    private val downloadEngine: DownloadEngine,
    private val tmdbApi: TmdbApiService,
    private val currentUserId: String
) : ViewModel() {

    private val _homeState = MutableStateFlow<UiState<HomeFeedData>>(UiState.Loading)
    val homeState: StateFlow<UiState<HomeFeedData>> = _homeState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilter = MutableStateFlow(SearchFilter.ALL)
    val searchFilter: StateFlow<SearchFilter> = _searchFilter.asStateFlow()

    private val _searchState = MutableStateFlow<UiState<List<TmdbMediaItem>>>(UiState.Success(emptyList()))
    val searchState: StateFlow<UiState<List<TmdbMediaItem>>> = _searchState.asStateFlow()

    private val _detailState = MutableStateFlow<UiState<MediaDetailData>>(UiState.Loading)
    val detailState: StateFlow<UiState<MediaDetailData>> = _detailState.asStateFlow()

    private val _seasonState = MutableStateFlow<UiState<SeasonDetail>>(UiState.Loading)
    val seasonState: StateFlow<UiState<SeasonDetail>> = _seasonState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _appUpdateInfo = MutableStateFlow<AppUpdateInfo?>(null)
    val appUpdateInfo: StateFlow<AppUpdateInfo?> = _appUpdateInfo.asStateFlow()

    private var hasRunStartupUpdateCheck = false
    private var dismissedUpdateVersion: String? = null

    val localProgressMap: StateFlow<Map<String, LocalWatchProgress>> = watchProgressStore.progressMapFlow

    val downloadsState: StateFlow<List<DownloadItem>> = downloadEngine.downloads
    val mediaSubtitlesState: StateFlow<Map<String, MediaSubtitleConfig>> = downloadEngine.mediaSubtitles
    val offlineCcEnabled: StateFlow<Boolean> = downloadEngine.offlineCcEnabled
    val offlineCcFontSizeSp: StateFlow<Float> = downloadEngine.offlineCcFontSizeSp

    private val capturedStreams = ConcurrentHashMap<String, CapturedStreamInfo>()
    private val capturedSubtitles = ConcurrentHashMap<String, MutableList<CapturedSubtitleTrack>>()

    val watchlistState: StateFlow<UiState<List<WatchlistItem>>> =
        libraryRepository.observeWatchlist(currentUserId)
            .map<List<WatchlistItem>, UiState<List<WatchlistItem>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing watchlist", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load watchlist"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val cloudContinueWatchingFlow = libraryRepository.observeContinueWatching(currentUserId)
        .map<List<ContinueWatchingItem>, UiState<List<ContinueWatchingItem>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing continue watching", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load continue watching"))
        }

    val continueWatchingState: StateFlow<UiState<List<ContinueWatchingItem>>> =
        combine(cloudContinueWatchingFlow, watchProgressStore.progressMapFlow) { cloudState, localMap ->
            val cloudItems = (cloudState as? UiState.Success)?.data.orEmpty()
            val merged = mergeContinueWatching(cloudItems, localMap)
            if (merged.isNotEmpty()) {
                UiState.Success(merged)
            } else {
                cloudState
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val settingsState: StateFlow<PlayerSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = PlayerSettings()
        )

    val networkSpeedState: StateFlow<NetworkSpeedSnapshot> = networkQualityMonitor.snapshot

    init {
        networkQualityMonitor.startMonitoring()
        loadHomeFeed()
        observeSearchQueries()
    }

    override fun onCleared() {
        super.onCleared()
        networkQualityMonitor.stopMonitoring()
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun checkForAppUpdate(context: Context, manual: Boolean = false) {
        if (!manual && hasRunStartupUpdateCheck) return
        hasRunStartupUpdateCheck = true
        val appContext = context.applicationContext
        viewModelScope.launch {
            val info = AppUpdateService.checkForUpdate(appContext)
            if (info != null) {
                if (manual || info.forceUpdate || dismissedUpdateVersion != info.latestVersion) {
                    _appUpdateInfo.value = info
                }
            } else {
                _appUpdateInfo.value = null
                if (manual) {
                    val installed = AppUpdateService.formatDisplayVersion(
                        AppUpdateService.getInstalledVersion(appContext)
                    )
                    _statusBanner.value = "CineVault $installed is up to date"
                }
            }
        }
    }

    fun dismissAppUpdateDialog() {
        val current = _appUpdateInfo.value ?: return
        if (!current.forceUpdate) {
            dismissedUpdateVersion = current.latestVersion
            _appUpdateInfo.value = null
        }
    }

    fun getSavedProgress(
        mediaType: MediaType,
        tmdbId: Int,
        seasonNumber: Int = 0,
        episodeNumber: Int = 0
    ): LocalWatchProgress? = watchProgressStore.getProgress(mediaType, tmdbId, seasonNumber, episodeNumber)

    fun getExactEpisodeProgress(
        tmdbId: Int,
        seasonNumber: Int,
        episodeNumber: Int
    ): LocalWatchProgress? = watchProgressStore.getExactEpisodeProgress(tmdbId, seasonNumber, episodeNumber)

    fun getLatestShowProgress(tmdbId: Int): LocalWatchProgress? =
        watchProgressStore.getLatestShowProgress(tmdbId)

    fun loadHomeFeed() {
        viewModelScope.launch {
            if (!TmdbConfig.isApiKeyConfigured()) {
                _homeState.value = UiState.Error(
                    "TMDb API key is not configured. Add TMDB_API_KEY in the AI Studio Secrets panel."
                )
                return@launch
            }
            _homeState.value = UiState.Loading
            try {
                val data = coroutineScope {
                    val trendingDeferred = async { tmdbApi.getTrending("all").results }
                    val popularMoviesDeferred = async { tmdbApi.getPopularMovies().results }
                    val topMoviesDeferred = async { tmdbApi.getTopRatedMovies().results }
                    val trendingTvDeferred = async { runCatching { tmdbApi.getTrendingTv().results }.getOrDefault(emptyList()) }
                    val onTheAirTvDeferred = async { runCatching { tmdbApi.getOnTheAirTv().results }.getOrDefault(emptyList()) }
                    val popularTvDeferred = async { tmdbApi.getPopularTv().results }
                    val topTvDeferred = async { tmdbApi.getTopRatedTv().results }
                    val movieGenresDeferred = async { tmdbApi.getMovieGenres().genres }
                    val tvGenresDeferred = async { tmdbApi.getTvGenres().genres }

                    val trending = trendingDeferred.await().filter { it.posterPath != null }
                    val popMovies = popularMoviesDeferred.await()
                        .map { it.copy(mediaTypeRaw = "movie") }
                    val topMovies = topMoviesDeferred.await()
                        .map { it.copy(mediaTypeRaw = "movie") }
                    val trendTv = trendingTvDeferred.await()
                        .filter { it.posterPath != null }
                        .map { it.copy(mediaTypeRaw = "tv") }
                    val onAirTv = onTheAirTvDeferred.await()
                        .filter { it.posterPath != null }
                        .map { it.copy(mediaTypeRaw = "tv") }
                    val popTv = popularTvDeferred.await()
                        .map { it.copy(mediaTypeRaw = "tv") }
                    val topTv = topTvDeferred.await()
                        .map { it.copy(mediaTypeRaw = "tv") }
                    val mGenres = movieGenresDeferred.await()
                    val tGenres = tvGenresDeferred.await()
                    val mergedGenres = (mGenres + tGenres)
                        .distinctBy { it.id }
                        .take(14)

                    val hero = trending.firstOrNull { it.backdropPath != null } ?: trending.firstOrNull()
                    HomeFeedData(
                        heroItem = hero,
                        trending = trending,
                        popularMovies = popMovies,
                        topRatedMovies = topMovies,
                        trendingTv = trendTv.ifEmpty { popTv },
                        onTheAirTv = onAirTv.ifEmpty { topTv },
                        popularTv = popTv,
                        topRatedTv = topTv,
                        genres = mergedGenres,
                        tvGenres = tGenres
                    )
                }
                _homeState.value = UiState.Success(data)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load TMDb home feed", e)
                _homeState.value = UiState.Error(e.localizedMessage ?: "Failed to load catalog")
            }
        }
    }

    fun selectGenre(genre: Genre?) {
        val current = (_homeState.value as? UiState.Success)?.data ?: return
        if (genre == null || current.selectedGenre?.id == genre.id) {
            _homeState.value = UiState.Success(
                current.copy(selectedGenre = null, genreResults = emptyList(), isGenreLoading = false)
            )
            return
        }
        viewModelScope.launch {
            _homeState.value = UiState.Success(
                current.copy(selectedGenre = genre, isGenreLoading = true)
            )
            try {
                val (movies, shows) = coroutineScope {
                    val m = async {
                        runCatching {
                            tmdbApi.discoverMoviesByGenre(genre.id).results.map { it.copy(mediaTypeRaw = "movie") }
                        }.getOrDefault(emptyList())
                    }
                    val t = async {
                        runCatching {
                            tmdbApi.discoverTvByGenre(genre.id).results.map { it.copy(mediaTypeRaw = "tv") }
                        }.getOrDefault(emptyList())
                    }
                    m.await() to t.await()
                }
                val combined = (movies + shows)
                    .filter { it.posterPath != null }
                    .distinctBy { "${it.resolvedMediaType().apiValue}_${it.id}" }
                val latest = (_homeState.value as? UiState.Success)?.data ?: current
                _homeState.value = UiState.Success(
                    latest.copy(selectedGenre = genre, genreResults = combined, isGenreLoading = false)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val latest = (_homeState.value as? UiState.Success)?.data ?: current
                _homeState.value = UiState.Success(latest.copy(isGenreLoading = false))
                _statusBanner.value = "Could not load ${genre.name}: ${e.localizedMessage}"
            }
        }
    }

    fun selectTvGenre(genre: Genre?) {
        val current = (_homeState.value as? UiState.Success)?.data ?: return
        if (genre == null || current.selectedTvGenre?.id == genre.id) {
            _homeState.value = UiState.Success(
                current.copy(selectedTvGenre = null, tvGenreResults = emptyList(), isTvGenreLoading = false)
            )
            return
        }
        viewModelScope.launch {
            _homeState.value = UiState.Success(
                current.copy(selectedTvGenre = genre, isTvGenreLoading = true)
            )
            try {
                val shows = tmdbApi.discoverTvByGenre(genre.id).results
                    .map { it.copy(mediaTypeRaw = "tv") }
                    .filter { it.posterPath != null }
                val latest = (_homeState.value as? UiState.Success)?.data ?: current
                _homeState.value = UiState.Success(
                    latest.copy(selectedTvGenre = genre, tvGenreResults = shows, isTvGenreLoading = false)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val latest = (_homeState.value as? UiState.Success)?.data ?: current
                _homeState.value = UiState.Success(latest.copy(isTvGenreLoading = false))
                _statusBanner.value = "Could not load ${genre.name} series: ${e.localizedMessage}"
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateSearchFilter(filter: SearchFilter) {
        _searchFilter.value = filter
    }

    private fun observeSearchQueries() {
        viewModelScope.launch {
            combine(
                _searchQuery.debounce(350L).distinctUntilChanged(),
                _searchFilter
            ) { query, filter -> query.trim() to filter }
                .collect { (trimmed, filter) ->
                    if (trimmed.isEmpty()) {
                        _searchState.value = UiState.Success(emptyList())
                        return@collect
                    }
                    if (!TmdbConfig.isApiKeyConfigured()) {
                        _searchState.value = UiState.Error("TMDb API key missing in Secrets panel.")
                        return@collect
                    }
                    _searchState.value = UiState.Loading
                    try {
                        val results = when (filter) {
                            SearchFilter.ALL -> coroutineScope {
                                val multiDeferred = async {
                                    tmdbApi.searchMulti(trimmed).results
                                        .filter { it.mediaTypeRaw == "movie" || it.mediaTypeRaw == "tv" }
                                }
                                val tvDeferred = async {
                                    runCatching {
                                        tmdbApi.searchTv(trimmed).results.map { it.copy(mediaTypeRaw = "tv") }
                                    }.getOrDefault(emptyList())
                                }
                                (multiDeferred.await() + tvDeferred.await())
                                    .distinctBy { "${it.resolvedMediaType().apiValue}_${it.id}" }
                            }
                            SearchFilter.MOVIE -> {
                                tmdbApi.searchMovies(trimmed).results.map { it.copy(mediaTypeRaw = "movie") }
                            }
                            SearchFilter.TV -> {
                                tmdbApi.searchTv(trimmed).results.map { it.copy(mediaTypeRaw = "tv") }
                            }
                        }
                        _searchState.value = UiState.Success(results)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _searchState.value = UiState.Error(e.localizedMessage ?: "Search failed")
                    }
                }
        }
    }

    fun loadMediaDetail(mediaType: MediaType, mediaId: Int, preferredSeason: Int? = null) {
        viewModelScope.launch {
            if (!TmdbConfig.isApiKeyConfigured()) {
                _detailState.value = UiState.Error("TMDb API key is not configured.")
                return@launch
            }
            _detailState.value = UiState.Loading
            try {
                if (mediaType == MediaType.MOVIE) {
                    val movie = tmdbApi.getMovieDetail(mediaId)
                    _detailState.value = UiState.Success(MediaDetailData.Movie(movie))
                } else {
                    val tv = tmdbApi.getTvDetail(mediaId)
                    _detailState.value = UiState.Success(MediaDetailData.Tv(tv))
                    val localShowSeason = watchProgressStore.getLatestShowProgress(mediaId)
                        ?.seasonNumber
                        ?.takeIf { it > 0 }
                    val availableSeasons = tv.playableSeasons.ifEmpty { tv.seasons }
                    val candidateSeason = preferredSeason ?: localShowSeason
                    val targetSeason = if (candidateSeason != null && availableSeasons.any { it.seasonNumber == candidateSeason }) {
                        candidateSeason
                    } else {
                        availableSeasons.firstOrNull()?.seasonNumber ?: 1
                    }
                    loadSeasonEpisodes(mediaId, targetSeason)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _detailState.value = UiState.Error(e.localizedMessage ?: "Failed to load details")
            }
        }
    }

    fun loadSeasonEpisodes(tvId: Int, seasonNumber: Int) {
        viewModelScope.launch {
            _seasonState.value = UiState.Loading
            try {
                val season = tmdbApi.getSeasonDetail(tvId, seasonNumber)
                _seasonState.value = UiState.Success(season)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _seasonState.value = UiState.Error(e.localizedMessage ?: "Failed to load episodes")
            }
        }
    }

    fun toggleWatchlist(
        tmdbId: Int,
        mediaType: MediaType,
        title: String,
        posterPath: String?,
        backdropPath: String?,
        voteAverage: Double,
        releaseYear: String,
        overview: String,
        currentlyInWatchlist: Boolean
    ) {
        viewModelScope.launch {
            val result = libraryRepository.toggleWatchlist(
                userId = currentUserId,
                tmdbId = tmdbId,
                mediaType = mediaType,
                title = title,
                posterPath = posterPath,
                backdropPath = backdropPath,
                voteAverage = voteAverage,
                releaseYear = releaseYear,
                overview = overview,
                currentlyInWatchlist = currentlyInWatchlist
            )
            result.onSuccess { added ->
                _statusBanner.value = if (added) "Added \"$title\" to Watchlist" else "Removed \"$title\" from Watchlist"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Could not update Watchlist"
            }
        }
    }

    fun saveContinueWatching(
        tmdbId: Int,
        imdbId: String?,
        mediaType: MediaType,
        title: String,
        posterPath: String?,
        backdropPath: String?,
        seasonNumber: Int,
        episodeNumber: Int,
        episodeTitle: String?,
        preferredServerId: String,
        progressSeconds: Long,
        durationSeconds: Long,
        syncToCloud: Boolean = true
    ) {
        // Persist synchronously to local SharedPreferences so immediate exit/pause never loses timestamp
        val safeServerId = StreamProviders.normalizeId(preferredServerId)
        watchProgressStore.saveProgress(
            tmdbId = tmdbId,
            imdbId = imdbId,
            mediaType = mediaType,
            title = title,
            posterPath = posterPath,
            backdropPath = backdropPath,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            episodeTitle = episodeTitle,
            preferredServerId = safeServerId,
            progressSeconds = progressSeconds,
            durationSeconds = durationSeconds
        )

        if (syncToCloud) {
            viewModelScope.launch {
                libraryRepository.upsertContinueWatching(
                    userId = currentUserId,
                    tmdbId = tmdbId,
                    imdbId = imdbId,
                    mediaType = mediaType,
                    title = title,
                    posterPath = posterPath,
                    backdropPath = backdropPath,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    preferredServerId = safeServerId,
                    progressSeconds = progressSeconds,
                    durationSeconds = durationSeconds
                )
            }
        }
    }

    fun removeContinueWatching(docId: String, mediaType: MediaType, tmdbId: Int) {
        watchProgressStore.removeEntry(mediaType, tmdbId)
        viewModelScope.launch {
            libraryRepository.removeContinueWatching(currentUserId, docId)
        }
    }

    fun setAdBlockerEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAdBlockerEnabled(enabled) }
    }

    fun setSkipIntroSeconds(seconds: Int) {
        viewModelScope.launch { settingsRepository.setSkipIntroSeconds(seconds) }
    }

    fun setDefaultServerId(serverId: String) {
        viewModelScope.launch { settingsRepository.setDefaultServerId(serverId) }
    }

    fun setAutoFallbackServer(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoFallbackServer(enabled) }
    }

    fun setPreferredQualityId(qualityId: String) {
        viewModelScope.launch { settingsRepository.setPreferredQualityId(qualityId) }
    }

    fun setVolumeBoostPercent(percent: Int) {
        viewModelScope.launch { settingsRepository.setVolumeBoostPercent(percent) }
    }

    fun refreshNetworkSpeed() {
        networkQualityMonitor.refreshAll()
    }

    fun recordBlockedAds(delta: Int) {
        viewModelScope.launch { settingsRepository.addBlockedAdsCount(delta) }
    }

    fun recordCapturedStream(info: CapturedStreamInfo) {
        if (!StreamSniffer.isPlayableStreamUrl(info.url)) return
        val existing = capturedStreams[info.mediaKey]
        if (existing == null ||
            existing.providerId != info.providerId ||
            StreamSniffer.scoreStreamCandidate(info.url) >= StreamSniffer.scoreStreamCandidate(existing.url)
        ) {
            capturedStreams[info.mediaKey] = info
        }
    }

    fun recordCapturedSubtitle(track: CapturedSubtitleTrack) {
        if (!StreamSniffer.isSubtitleUrl(track.url)) return
        val list = capturedSubtitles.getOrPut(track.mediaKey) { java.util.Collections.synchronizedList(mutableListOf()) }
        synchronized(list) {
            if (list.none { it.url == track.url }) {
                list.add(track)
            }
        }
    }

    fun getCapturedStream(mediaKey: String, providerId: String? = null): CapturedStreamInfo? {
        val cached = capturedStreams[mediaKey] ?: return null
        if (providerId != null && cached.providerId != providerId) {
            // Still return cached stream if none captured for another provider
            return cached
        }
        return cached
    }

    fun startDownload(
        mediaType: MediaType,
        tmdbId: Int,
        imdbId: String?,
        title: String,
        posterPath: String?,
        backdropPath: String?,
        seasonNumber: Int = 0,
        episodeNumber: Int = 0,
        episodeTitle: String? = null,
        quality: StreamQuality,
        preferredProviderId: String
    ) {
        val mediaKey = DownloadItem.idFor(mediaType, tmdbId, seasonNumber, episodeNumber)
        val cached = getCapturedStream(mediaKey, preferredProviderId)
        val cachedSubs = capturedSubtitles[mediaKey]?.let { synchronized(it) { it.toList() } }.orEmpty()
        downloadEngine.enqueueDownload(
            mediaType = mediaType,
            tmdbId = tmdbId,
            imdbId = imdbId,
            title = title,
            posterPath = posterPath,
            backdropPath = backdropPath,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            episodeTitle = episodeTitle,
            quality = quality,
            preferredProviderId = preferredProviderId,
            cachedStream = cached,
            capturedSubtitles = cachedSubs
        )
        val epLabel = if (mediaType == MediaType.TV) {
            " S${seasonNumber}E${episodeNumber}"
        } else ""
        val qLabel = if (quality == StreamQuality.AUTO) "Auto" else quality.label
        _statusBanner.value = "Downloading $title$epLabel ($qLabel)"
    }

    fun pauseDownload(downloadId: String) {
        downloadEngine.pauseDownload(downloadId)
    }

    fun resumeDownload(downloadId: String) {
        downloadEngine.resumeDownload(downloadId)
    }

    fun retryDownload(downloadId: String) {
        downloadEngine.retryDownload(downloadId)
    }

    fun cancelOrDeleteDownload(downloadId: String) {
        downloadEngine.cancelOrDeleteDownload(downloadId)
        _statusBanner.value = "Removed download"
    }

    fun setOfflineCcEnabled(enabled: Boolean) {
        downloadEngine.setOfflineCcEnabled(enabled)
    }

    fun setOfflineCcFontSizeSp(sizeSp: Float) {
        downloadEngine.setOfflineCcFontSizeSp(sizeSp)
    }

    fun selectOfflineSubtitleTrack(mediaKey: String, trackId: String?) {
        downloadEngine.selectSubtitleTrack(mediaKey, trackId)
        if (trackId == DownloadItem.SUBTITLE_OFF_ID) {
            downloadEngine.setOfflineCcEnabled(false)
        } else if (!trackId.isNullOrBlank()) {
            downloadEngine.setOfflineCcEnabled(true)
        }
    }

    fun adjustSubtitleOffset(mediaKey: String, deltaMs: Long): Long {
        return downloadEngine.adjustSubtitleOffsetMs(mediaKey, deltaMs)
    }

    fun resetSubtitleOffset(mediaKey: String) {
        downloadEngine.setSubtitleOffsetMs(mediaKey, 0L)
    }

    fun importOfflineSubtitle(
        mediaKey: String,
        uri: Uri,
        displayName: String?,
        onComplete: (Result<String>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = downloadEngine.importLocalSubtitle(mediaKey, uri, displayName)
            res.onSuccess { track ->
                onComplete(Result.success("Imported \"${track.label}\""))
            }.onFailure { err ->
                onComplete(Result.failure(err))
            }
        }
    }

    fun fetchSubtitlesForMedia(
        mediaKey: String,
        mediaType: MediaType,
        tmdbId: Int,
        imdbId: String?,
        seasonNumber: Int,
        episodeNumber: Int,
        onComplete: (Result<Int>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val cachedSubs = capturedSubtitles[mediaKey]?.let { synchronized(it) { it.toList() } }.orEmpty()
            val res = downloadEngine.fetchSubtitlesForMedia(
                mediaKey = mediaKey,
                mediaType = mediaType,
                tmdbId = tmdbId,
                imdbId = imdbId,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                capturedTracks = cachedSubs
            )
            res.onSuccess { tracks ->
                onComplete(Result.success(tracks.size))
            }.onFailure { err ->
                onComplete(Result.failure(err))
            }
        }
    }

    fun fetchSubtitlesForDownload(
        downloadId: String,
        onComplete: (Result<Int>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = downloadEngine.fetchSubtitlesForExistingDownload(downloadId)
            res.onSuccess { tracks ->
                onComplete(Result.success(tracks.size))
            }.onFailure { err ->
                onComplete(Result.failure(err))
            }
        }
    }

    private fun mergeContinueWatching(
        cloudItems: List<ContinueWatchingItem>,
        localMap: Map<String, LocalWatchProgress>
    ): List<ContinueWatchingItem> {
        val byDocId = linkedMapOf<String, ContinueWatchingItem>()
        cloudItems.forEach { item ->
            byDocId[item.id] = item.copy(
                preferredServerId = StreamProviders.normalizeId(item.preferredServerId)
            )
        }

        val latestLocalEntries = localMap.values.filter { entry ->
            entry.mediaType == MediaType.MOVIE.apiValue || entry.key.endsWith("_latest")
        }

        latestLocalEntries.forEach { local ->
            val type = MediaType.fromApi(local.mediaType)
            val docId = ContinueWatchingItem.docIdFor(type, local.tmdbId)
            val cloud = byDocId[docId]
            val cloudMillis = (cloud?.updatedAt?.seconds ?: 0L) * 1000L
            if (cloud == null || local.lastWatchedAtMs >= cloudMillis) {
                byDocId[docId] = ContinueWatchingItem(
                    id = docId,
                    userId = currentUserId,
                    tmdbId = local.tmdbId.toLong(),
                    imdbId = local.imdbId ?: cloud?.imdbId.orEmpty(),
                    mediaType = local.mediaType,
                    title = local.title.ifBlank { cloud?.title.orEmpty() },
                    posterPath = local.posterPath ?: cloud?.posterPath.orEmpty(),
                    backdropPath = local.backdropPath ?: cloud?.backdropPath.orEmpty(),
                    seasonNumber = local.seasonNumber.toLong(),
                    episodeNumber = local.episodeNumber.toLong(),
                    episodeTitle = local.episodeTitle ?: cloud?.episodeTitle.orEmpty(),
                    preferredServerId = StreamProviders.normalizeId(local.preferredServerId),
                    progressSeconds = local.progressSeconds,
                    durationSeconds = local.durationSeconds,
                    updatedAt = Timestamp(local.lastWatchedAtMs / 1000L, 0)
                )
            }
        }

        return byDocId.values.sortedByDescending { it.updatedAt?.seconds ?: 0L }
    }

    private companion object {
        const val TAG = "CinemaVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
