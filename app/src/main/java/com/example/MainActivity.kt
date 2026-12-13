package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.models.DownloadStatus
import com.example.models.MediaType
import com.example.screens.AuthScreen
import com.example.screens.DetailScreen
import com.example.screens.DownloadsScreen
import com.example.screens.HomeScreen
import com.example.screens.OfflinePlayerScreen
import com.example.screens.PlayerScreen
import com.example.screens.SearchScreen
import com.example.screens.SeriesScreen
import com.example.screens.SettingsScreen
import com.example.screens.WatchlistScreen
import com.example.services.AuthService
import com.example.services.CinemaViewModel
import com.example.services.DownloadEngine
import com.example.services.LibraryRepository
import com.example.services.NetworkQualityMonitor
import com.example.services.SettingsRepository
import com.example.services.TmdbApiClient
import com.example.services.WatchProgressStore
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaObsidian
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CineVaultTheme
import com.example.widgets.VersionUpgradeDialog
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CineVaultTheme {
                AppNavigation()
            }
        }
    }
}

private sealed class TopLevelTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    data object Home : TopLevelTab("home", "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home")
    data object Series : TopLevelTab("series", "Series", Icons.Filled.Tv, Icons.Outlined.Tv, "nav_series")
    data object Search : TopLevelTab("search", "Search", Icons.Filled.Search, Icons.Outlined.Search, "nav_search")
    data object Downloads : TopLevelTab("downloads", "Downloads", Icons.Filled.DownloadForOffline, Icons.Outlined.DownloadForOffline, "nav_downloads")
    data object Watchlist : TopLevelTab("watchlist", "Watchlist", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, "nav_watchlist")
    data object Settings : TopLevelTab("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

private val topLevelTabs = listOf(
    TopLevelTab.Home,
    TopLevelTab.Series,
    TopLevelTab.Search,
    TopLevelTab.Downloads,
    TopLevelTab.Watchlist,
    TopLevelTab.Settings
)

@Composable
fun AppNavigation() {
    val auth = Firebase.auth
    val currentUser by AuthService.authStateFlow(auth)
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { })
    } else {
        key(user.uid) {
            CineVaultMainShell(currentUserId = user.uid)
        }
    }
}

@Composable
fun CineVaultMainShell(currentUserId: String) {
    val viewModel: CinemaViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CinemaViewModel(
                    libraryRepository = LibraryRepository(db),
                    settingsRepository = SettingsRepository(app),
                    watchProgressStore = WatchProgressStore(app, currentUserId),
                    networkQualityMonitor = NetworkQualityMonitor(app),
                    downloadEngine = DownloadEngine.getInstance(app),
                    tmdbApi = TmdbApiClient.service,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isTopLevelRoute = topLevelTabs.any { tab ->
        currentDestination?.hierarchy?.any { it.route == tab.route } == true
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val downloads by viewModel.downloadsState.collectAsStateWithLifecycle()
    val appUpdateInfo by viewModel.appUpdateInfo.collectAsStateWithLifecycle()
    val activeDownloadCount = remember(downloads) {
        downloads.count {
            it.status == DownloadStatus.RESOLVING ||
                it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.DOWNLOADING
        }
    }

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    fun navigateToDetail(mediaType: MediaType, mediaId: Int) {
        navController.navigate("detail/${mediaType.apiValue}/$mediaId")
    }

    fun navigateToPlayer(
        mediaType: MediaType,
        tmdbId: Int,
        imdbId: String? = null,
        title: String,
        posterPath: String? = null,
        backdropPath: String? = null,
        season: Int = 0,
        episode: Int = 0,
        episodeTitle: String? = null,
        serverId: String? = null,
        progressSeconds: Long = 0L
    ) {
        val route = buildString {
            append("player/${mediaType.apiValue}/$tmdbId")
            append("?title=${Uri.encode(title)}")
            append("&imdbId=${Uri.encode(imdbId.orEmpty())}")
            append("&poster=${Uri.encode(posterPath.orEmpty())}")
            append("&backdrop=${Uri.encode(backdropPath.orEmpty())}")
            append("&season=$season")
            append("&episode=$episode")
            append("&epTitle=${Uri.encode(episodeTitle.orEmpty())}")
            append("&serverId=${Uri.encode(serverId.orEmpty())}")
            append("&progress=$progressSeconds")
        }
        navController.navigate(route)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CinemaObsidian)
    ) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = CinemaObsidian,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!useNavRail && isTopLevelRoute) {
                    NavigationBar(
                        containerColor = CinemaSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        topLevelTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    if (tab == TopLevelTab.Downloads && activeDownloadCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = CinemaCrimson, contentColor = Color.White) {
                                                    Text("$activeDownloadCount")
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CinemaCrimson,
                                    selectedTextColor = Color.White,
                                    indicatorColor = CinemaCrimson.copy(alpha = 0.16f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && isTopLevelRoute) {
                    NavigationRail(containerColor = CinemaSurface) {
                        topLevelTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    if (tab == TopLevelTab.Downloads && activeDownloadCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = CinemaCrimson, contentColor = Color.White) {
                                                    Text("$activeDownloadCount")
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    }
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CinemaCrimson,
                                    selectedTextColor = Color.White,
                                    indicatorColor = CinemaCrimson.copy(alpha = 0.16f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = TopLevelTab.Home.route,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(TopLevelTab.Home.route) {
                        HomeScreen(
                            viewModel = viewModel,
                            onOpenDetail = ::navigateToDetail,
                            onPlayNow = { type, id, title, season, ep, serverId, progressSec ->
                                navigateToPlayer(
                                    mediaType = type,
                                    tmdbId = id,
                                    title = title,
                                    season = season,
                                    episode = ep,
                                    serverId = serverId,
                                    progressSeconds = progressSec
                                )
                            }
                        )
                    }
                    composable(TopLevelTab.Series.route) {
                        SeriesScreen(
                            viewModel = viewModel,
                            onOpenDetail = ::navigateToDetail,
                            onPlaySeries = { id, title, season, ep, serverId, progressSec ->
                                navigateToPlayer(
                                    mediaType = MediaType.TV,
                                    tmdbId = id,
                                    title = title,
                                    season = season,
                                    episode = ep,
                                    serverId = serverId,
                                    progressSeconds = progressSec
                                )
                            }
                        )
                    }
                    composable(TopLevelTab.Search.route) {
                        SearchScreen(
                            viewModel = viewModel,
                            onOpenDetail = ::navigateToDetail
                        )
                    }
                    composable(TopLevelTab.Downloads.route) {
                        DownloadsScreen(
                            viewModel = viewModel,
                            onPlayOffline = { downloadId ->
                                navController.navigate("offline_player/${Uri.encode(downloadId)}")
                            }
                        )
                    }
                    composable(TopLevelTab.Watchlist.route) {
                        WatchlistScreen(
                            viewModel = viewModel,
                            onOpenDetail = ::navigateToDetail
                        )
                    }
                    composable(TopLevelTab.Settings.route) {
                        SettingsScreen(viewModel = viewModel)
                    }
                    composable(
                        route = "detail/{mediaType}/{mediaId}",
                        arguments = listOf(
                            navArgument("mediaType") { type = NavType.StringType },
                            navArgument("mediaId") { type = NavType.IntType }
                        )
                    ) { backStackEntry ->
                        val type = MediaType.fromApi(backStackEntry.arguments?.getString("mediaType"))
                        val id = backStackEntry.arguments?.getInt("mediaId") ?: 0
                        DetailScreen(
                            viewModel = viewModel,
                            mediaType = type,
                            mediaId = id,
                            onBack = { navController.popBackStack() },
                            onPlayStream = { mType, tmdbId, imdbId, title, poster, backdrop, season, episode, epTitle, serverId, progressSec ->
                                navigateToPlayer(
                                    mediaType = mType,
                                    tmdbId = tmdbId,
                                    imdbId = imdbId,
                                    title = title,
                                    posterPath = poster,
                                    backdropPath = backdrop,
                                    season = season,
                                    episode = episode,
                                    episodeTitle = epTitle,
                                    serverId = serverId,
                                    progressSeconds = progressSec
                                )
                            },
                            onPlayOffline = { downloadId ->
                                navController.navigate("offline_player/${Uri.encode(downloadId)}")
                            }
                        )
                    }
                    composable(
                        route = "offline_player/{downloadId}",
                        arguments = listOf(
                            navArgument("downloadId") { type = NavType.StringType }
                        )
                    ) { entry ->
                        val downloadId = entry.arguments?.getString("downloadId").orEmpty()
                        OfflinePlayerScreen(
                            viewModel = viewModel,
                            initialDownloadId = downloadId,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(
                        route = "player/{mediaType}/{tmdbId}?title={title}&imdbId={imdbId}&poster={poster}&backdrop={backdrop}&season={season}&episode={episode}&epTitle={epTitle}&serverId={serverId}&progress={progress}",
                        arguments = listOf(
                            navArgument("mediaType") { type = NavType.StringType },
                            navArgument("tmdbId") { type = NavType.IntType },
                            navArgument("title") { type = NavType.StringType; defaultValue = "" },
                            navArgument("imdbId") { type = NavType.StringType; defaultValue = "" },
                            navArgument("poster") { type = NavType.StringType; defaultValue = "" },
                            navArgument("backdrop") { type = NavType.StringType; defaultValue = "" },
                            navArgument("season") { type = NavType.IntType; defaultValue = 0 },
                            navArgument("episode") { type = NavType.IntType; defaultValue = 0 },
                            navArgument("epTitle") { type = NavType.StringType; defaultValue = "" },
                            navArgument("serverId") { type = NavType.StringType; defaultValue = "" },
                            navArgument("progress") { type = NavType.LongType; defaultValue = 0L }
                        )
                    ) { entry ->
                        val args = entry.arguments
                        val type = MediaType.fromApi(args?.getString("mediaType"))
                        val tmdbId = args?.getInt("tmdbId") ?: 0
                        val title = args?.getString("title").orEmpty().ifBlank { "Now Playing" }
                        val imdbId = args?.getString("imdbId")?.takeIf { it.isNotBlank() }
                        val poster = args?.getString("poster")?.takeIf { it.isNotBlank() }
                        val backdrop = args?.getString("backdrop")?.takeIf { it.isNotBlank() }
                        val season = args?.getInt("season") ?: 0
                        val episode = args?.getInt("episode") ?: 0
                        val epTitle = args?.getString("epTitle")?.takeIf { it.isNotBlank() }
                        val serverId = args?.getString("serverId")?.takeIf { it.isNotBlank() }
                        val progress = args?.getLong("progress") ?: 0L

                        PlayerScreen(
                            viewModel = viewModel,
                            mediaType = type,
                            tmdbId = tmdbId,
                            imdbId = imdbId,
                            title = title,
                            posterPath = poster,
                            backdropPath = backdrop,
                            initialSeason = season,
                            initialEpisode = episode,
                            initialEpisodeTitle = epTitle,
                            initialServerId = serverId,
                            initialProgressSeconds = progress,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }

        appUpdateInfo?.let { info ->
            VersionUpgradeDialog(
                updateInfo = info,
                onDismiss = { viewModel.dismissAppUpdateDialog() }
            )
        }
    }
}
