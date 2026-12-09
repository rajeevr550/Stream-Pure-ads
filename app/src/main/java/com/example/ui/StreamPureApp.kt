package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.AddStreamDialog
import com.example.ui.components.PersistentMiniPlayer
import com.example.ui.screens.HomeFeedScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MusicModeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WatchPlayerScreen
import com.example.ui.theme.StreamPureTheme
import com.example.viewmodel.StreamPureViewModel

enum class StreamPureTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    MUSIC("music", R.string.nav_music, Icons.Rounded.Headphones, Icons.Outlined.Headphones),
    LIBRARY("library", R.string.nav_library, Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
    SETTINGS("settings", R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
}

@Composable
fun StreamPureApp(
    viewModel: StreamPureViewModel,
    isFullscreen: Boolean,
    isInPictureInPicture: Boolean,
    onToggleFullscreen: () -> Unit,
    onExitFullscreen: () -> Unit,
    onEnterPip: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val player by viewModel.playerFlow.collectAsStateWithLifecycle()
    val autoExpandNonce by viewModel.autoExpandPlayerNonce.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(StreamPureTab.HOME) }
    var isWatchPlayerExpanded by rememberSaveable { mutableStateOf(false) }
    var showAddStreamDialog by rememberSaveable { mutableStateOf(false) }
    var notificationPermissionRequested by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(autoExpandNonce) {
        if (autoExpandNonce > 0) {
            isWatchPlayerExpanded = true
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Media playback continues gracefully whether granted or denied */ }

    LaunchedEffect(uiState.playback.activeStreamId) {
        if (uiState.playback.activeStreamId != null && !notificationPermissionRequested) {
            notificationPermissionRequested = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (uiState.playback.activeStreamId == null) {
            isWatchPlayerExpanded = false
            onExitFullscreen()
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    StreamPureTheme(themeMode = uiState.settings.themeMode) {
        // When in Android Picture-in-Picture, render WatchPlayerScreen edge-to-edge immediately
        if (isInPictureInPicture && uiState.activeStream != null) {
            WatchPlayerScreen(
                uiState = uiState,
                player = player,
                isFullscreen = false,
                isInPictureInPicture = true,
                onCollapseToMiniPlayer = {},
                onToggleFullscreen = {},
                onEnterPip = {},
                onTogglePlayPause = viewModel::togglePlayPause,
                onSeekTo = viewModel::seekTo,
                onSeekBy = viewModel::seekBy,
                onSkipNext = viewModel::skipNext,
                onSkipPrevious = viewModel::skipPrevious,
                onToggleAudioMode = viewModel::toggleAudioMode,
                onToggleMute = viewModel::toggleMute,
                onSelectSpeed = viewModel::setPlaybackSpeed,
                onToggleLoop = viewModel::toggleLoop,
                onToggleLike = viewModel::toggleLike,
                onToggleSave = viewModel::toggleSave,
                onSelectUpNext = { viewModel.playStream(it, forceAudioMode = uiState.playback.isAudioMode) },
                onOpenSettings = {}
            )
            return@StreamPureTheme
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 700.dp
            val showMiniPlayer = uiState.activeStream != null &&
                !isWatchPlayerExpanded &&
                currentTab != StreamPureTab.MUSIC

            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!useNavigationRail && !isWatchPlayerExpanded) {
                        Column {
                            AnimatedVisibility(
                                visible = showMiniPlayer,
                                enter = slideInVertically { it } + fadeIn(),
                                exit = slideOutVertically { it } + fadeOut()
                            ) {
                                uiState.activeStream?.let { active ->
                                    PersistentMiniPlayer(
                                        stream = active,
                                        playback = uiState.playback,
                                        onTogglePlayPause = viewModel::togglePlayPause,
                                        onSkipNext = viewModel::skipNext,
                                        onToggleAudioMode = viewModel::toggleAudioMode,
                                        onExpand = { isWatchPlayerExpanded = true },
                                        onDismiss = viewModel::dismissMiniPlayer
                                    )
                                }
                            }

                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                StreamPureTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        modifier = Modifier.testTag("nav_tab_${tab.route}"),
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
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
                    if (useNavigationRail && !isWatchPlayerExpanded) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxHeight()
                                .statusBarsPadding()
                        ) {
                            StreamPureTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    modifier = Modifier.testTag("nav_rail_${tab.route}"),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                Crossfade(
                                    targetState = currentTab,
                                    animationSpec = tween(durationMillis = 180),
                                    label = "tab_crossfade"
                                ) { activeTab ->
                                    when (activeTab) {
                                        StreamPureTab.HOME -> HomeFeedScreen(
                                            uiState = uiState,
                                            onSearchQueryChange = viewModel::setSearchQuery,
                                            onSubmitSearch = viewModel::submitSearch,
                                            onRefreshFeed = { viewModel.refreshYouTubeFeed(forceRefresh = true) },
                                            onSelectCategory = viewModel::selectCategory,
                                        onPlayVideo = { stream ->
                                            viewModel.playStream(stream, forceAudioMode = false)
                                            isWatchPlayerExpanded = true
                                        },
                                        onPlayAudioMode = { stream ->
                                            viewModel.playStream(stream, forceAudioMode = true)
                                            currentTab = StreamPureTab.MUSIC
                                        },
                                        onToggleSave = viewModel::toggleSave,
                                        onOpenSettings = { currentTab = StreamPureTab.SETTINGS },
                                        onOpenAddStream = { showAddStreamDialog = true }
                                    )

                                    StreamPureTab.MUSIC -> MusicModeScreen(
                                        uiState = uiState,
                                        onPlayAudioStream = { stream ->
                                            viewModel.playStream(stream, forceAudioMode = true)
                                        },
                                        onSwitchToVideoPlayer = {
                                            if (uiState.playback.isAudioMode) {
                                                viewModel.toggleAudioMode()
                                            }
                                            isWatchPlayerExpanded = true
                                        },
                                        onTogglePlayPause = viewModel::togglePlayPause,
                                        onSkipNext = viewModel::skipNext,
                                        onSkipPrevious = viewModel::skipPrevious,
                                        onSeekTo = viewModel::seekTo,
                                        onToggleLoop = viewModel::toggleLoop,
                                        onToggleLike = viewModel::toggleLike,
                                        onToggleSave = viewModel::toggleSave,
                                        onSelectEqualizerPreset = viewModel::setEqualizerPreset,
                                        onOpenSettings = { currentTab = StreamPureTab.SETTINGS }
                                    )

                                    StreamPureTab.LIBRARY -> LibraryScreen(
                                        uiState = uiState,
                                        onPlayVideo = { stream ->
                                            viewModel.playStream(stream, forceAudioMode = false)
                                            isWatchPlayerExpanded = true
                                        },
                                        onPlayAudioMode = { stream ->
                                            viewModel.playStream(stream, forceAudioMode = true)
                                            currentTab = StreamPureTab.MUSIC
                                        },
                                        onDeleteCustomStream = viewModel::deleteCustomStream,
                                        onClearHistory = viewModel::clearWatchHistoryAndCache,
                                        onOpenAddStream = { showAddStreamDialog = true }
                                    )

                                    StreamPureTab.SETTINGS -> SettingsScreen(
                                        uiState = uiState,
                                        onToggleBackgroundPlayback = viewModel::setBackgroundPlayback,
                                        onToggleAutoplayNext = viewModel::setAutoplayNext,
                                        onSelectDefaultSpeed = viewModel::setDefaultPlaybackSpeed,
                                        onToggleAutoLoop = viewModel::setAutoLoopTrack,
                                        onToggleAudioOnlyDataSaver = viewModel::setAudioOnlyDataSaver,
                                        onSelectSleepTimer = viewModel::setSleepTimer,
                                        onSelectEqualizerPreset = viewModel::setEqualizerPreset,
                                        onToggleSponsorSkip = viewModel::setSponsorSkipSimulation,
                                        onSelectThemeMode = viewModel::setThemeMode,
                                        onToggleWatchHistory = viewModel::setWatchHistoryEnabled,
                                        onClearHistoryAndCache = viewModel::clearWatchHistoryAndCache
                                    )
                                    }
                                }
                            }

                            if (useNavigationRail && showMiniPlayer) {
                                uiState.activeStream?.let { active ->
                                    PersistentMiniPlayer(
                                        stream = active,
                                        playback = uiState.playback,
                                        onTogglePlayPause = viewModel::togglePlayPause,
                                        onSkipNext = viewModel::skipNext,
                                        onToggleAudioMode = viewModel::toggleAudioMode,
                                        onExpand = { isWatchPlayerExpanded = true },
                                        onDismiss = viewModel::dismissMiniPlayer
                                    )
                                }
                            }
                        }

                        // Full Watch / Player Sheet Overlay
                        androidx.compose.animation.AnimatedVisibility(
                            visible = isWatchPlayerExpanded && uiState.activeStream != null,
                            enter = slideInVertically { it / 3 } + fadeIn(),
                            exit = slideOutVertically { it / 3 } + fadeOut()
                        ) {
                            WatchPlayerScreen(
                                uiState = uiState,
                                player = player,
                                isFullscreen = isFullscreen,
                                isInPictureInPicture = false,
                                onCollapseToMiniPlayer = {
                                    onExitFullscreen()
                                    isWatchPlayerExpanded = false
                                },
                                onToggleFullscreen = onToggleFullscreen,
                                onEnterPip = onEnterPip,
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onSeekTo = viewModel::seekTo,
                                onSeekBy = viewModel::seekBy,
                                onSkipNext = viewModel::skipNext,
                                onSkipPrevious = viewModel::skipPrevious,
                                onToggleAudioMode = viewModel::toggleAudioMode,
                                onToggleMute = viewModel::toggleMute,
                                onSelectSpeed = viewModel::setPlaybackSpeed,
                                onToggleLoop = viewModel::toggleLoop,
                                onToggleLike = viewModel::toggleLike,
                                onToggleSave = viewModel::toggleSave,
                                onSelectUpNext = { stream ->
                                    viewModel.playStream(stream, forceAudioMode = uiState.playback.isAudioMode)
                                },
                                onOpenSettings = {
                                    onExitFullscreen()
                                    isWatchPlayerExpanded = false
                                    currentTab = StreamPureTab.SETTINGS
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showAddStreamDialog) {
            AddStreamDialog(
                onResolveYouTubeMetadata = viewModel::resolveYouTubeUrlMetadata,
                onDismiss = { showAddStreamDialog = false },
                onAddStream = { title, url, category, channel, playNow ->
                    viewModel.addCustomStream(title, url, category, channel, playNow)
                    if (playNow) {
                        isWatchPlayerExpanded = true
                    }
                }
            )
        }
    }
}
