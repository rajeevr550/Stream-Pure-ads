package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.PlaybackSpeedOptions
import com.example.data.StreamEntity
import com.example.ui.components.AnimatedEqualizerVisualizer
import com.example.ui.components.ChannelAvatar
import com.example.ui.components.StreamArtworkImage
import com.example.ui.components.YouTubePlayerSurface
import com.example.ui.components.formatCountdown
import com.example.ui.components.formatTimestamp
import com.example.viewmodel.PlaybackUiState
import com.example.viewmodel.StreamPureUiState
import kotlinx.coroutines.delay

@Composable
fun WatchPlayerScreen(
    uiState: StreamPureUiState,
    player: Player?,
    isFullscreen: Boolean,
    isInPictureInPicture: Boolean,
    onCollapseToMiniPlayer: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleAudioMode: () -> Unit,
    onToggleMute: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onToggleLoop: () -> Unit,
    onToggleLike: (String) -> Unit,
    onToggleSave: (String) -> Unit,
    onSelectUpNext: (StreamEntity) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeStream = uiState.activeStream ?: return
    val playback = uiState.playback
    val context = LocalContext.current
    var ytReloadToken by remember(activeStream.youtubeVideoId) { mutableIntStateOf(0) }
    val openExternalYouTube: () -> Unit = {
        val vid = activeStream.youtubeVideoId
        if (com.example.youtube.YouTubeUrlParser.isValidVideoId(vid)) {
            val watchUrl = com.example.youtube.YouTubeUrlParser.buildWatchUrl(vid)
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(watchUrl)))
            }
        }
    }

    // Preserve the exact same live YouTube WebView instance across Normal, Fullscreen, and PiP transitions
    val sharedYouTubePlayer = remember(activeStream.youtubeVideoId) {
        movableContentOf<Modifier, Boolean, Boolean, Int> { surfaceModifier, fullMode, showOverlay, reload ->
            YouTubePlayerSurface(
                videoId = activeStream.youtubeVideoId,
                reloadToken = reload,
                thumbnailUrl = activeStream.thumbnailUrl,
                isFullscreen = fullMode,
                showChromeOverlay = showOverlay,
                onToggleFullscreen = onToggleFullscreen,
                modifier = surfaceModifier
            )
        }
    }

    BackHandler {
        if (isFullscreen) {
            onToggleFullscreen()
        } else {
            onCollapseToMiniPlayer()
        }
    }

    // Picture-in-Picture minimal surface
    if (isInPictureInPicture) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            when {
                activeStream.isYouTube -> sharedYouTubePlayer(
                    Modifier.fillMaxSize(),
                    false,
                    false,
                    ytReloadToken
                )
                playback.isAudioMode -> StreamArtworkImage(
                    stream = activeStream,
                    contentDescription = activeStream.title,
                    modifier = Modifier.fillMaxSize()
                )
                else -> Media3VideoSurface(player = player, modifier = Modifier.fillMaxSize())
            }
        }
        return
    }

    // Fullscreen theater mode
    if (isFullscreen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (activeStream.isYouTube) {
                sharedYouTubePlayer(
                    Modifier.fillMaxSize(),
                    true,
                    true,
                    ytReloadToken
                )
            } else {
                TheaterPlayerStage(
                    stream = activeStream,
                    playback = playback,
                    player = player,
                    isFullscreen = true,
                    onCollapse = onToggleFullscreen,
                    onToggleFullscreen = onToggleFullscreen,
                    onEnterPip = onEnterPip,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekTo = onSeekTo,
                    onSeekBy = onSeekBy,
                    onSkipNext = onSkipNext,
                    onSkipPrevious = onSkipPrevious,
                    onToggleAudioMode = onToggleAudioMode,
                    onToggleMute = onToggleMute,
                    onSelectSpeed = onSelectSpeed,
                    onToggleLoop = onToggleLoop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        return
    }

    // Normal or Expanded Two-Pane Watch View
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        val isWideScreen = maxWidth >= 820.dp

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(0.65f)
                        .fillMaxHeight()
                ) {
                    if (activeStream.isYouTube) {
                        YouTubeTheaterTopBar(
                            onCollapse = onCollapseToMiniPlayer,
                            onReload = { ytReloadToken++ },
                            onOpenExternal = openExternalYouTube,
                            onEnterPip = onEnterPip,
                            onToggleFullscreen = onToggleFullscreen
                        )
                        sharedYouTubePlayer(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f),
                            false,
                            false,
                            ytReloadToken
                        )
                    } else {
                        TheaterPlayerStage(
                            stream = activeStream,
                            playback = playback,
                            player = player,
                            isFullscreen = false,
                            onCollapse = onCollapseToMiniPlayer,
                            onToggleFullscreen = onToggleFullscreen,
                            onEnterPip = onEnterPip,
                            onTogglePlayPause = onTogglePlayPause,
                            onSeekTo = onSeekTo,
                            onSeekBy = onSeekBy,
                            onSkipNext = onSkipNext,
                            onSkipPrevious = onSkipPrevious,
                            onToggleAudioMode = onToggleAudioMode,
                            onToggleMute = onToggleMute,
                            onSelectSpeed = onSelectSpeed,
                            onToggleLoop = onToggleLoop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                        )
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            StreamInfoAndActions(
                                stream = activeStream,
                                uiState = uiState,
                                onToggleLike = { onToggleLike(activeStream.id) },
                                onToggleSave = { onToggleSave(activeStream.id) },
                                onToggleAudioMode = onToggleAudioMode,
                                onOpenSettings = onOpenSettings
                            )
                        }
                    }
                }

                // Side Up-Next Queue Pane
                LazyColumn(
                    modifier = Modifier
                        .weight(0.35f)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text(
                            text = "Up Next Queue",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    items(uiState.upNextQueue, key = { it.id }) { item ->
                        UpNextRowCard(
                            stream = item,
                            onClick = { onSelectUpNext(item) }
                        )
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                if (activeStream.isYouTube) {
                    YouTubeTheaterTopBar(
                        onCollapse = onCollapseToMiniPlayer,
                        onReload = { ytReloadToken++ },
                        onOpenExternal = openExternalYouTube,
                        onEnterPip = onEnterPip,
                        onToggleFullscreen = onToggleFullscreen
                    )
                    sharedYouTubePlayer(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f),
                        false,
                        false,
                        ytReloadToken
                    )
                } else {
                    TheaterPlayerStage(
                        stream = activeStream,
                        playback = playback,
                        player = player,
                        isFullscreen = false,
                        onCollapse = onCollapseToMiniPlayer,
                        onToggleFullscreen = onToggleFullscreen,
                        onEnterPip = onEnterPip,
                        onTogglePlayPause = onTogglePlayPause,
                        onSeekTo = onSeekTo,
                        onSeekBy = onSeekBy,
                        onSkipNext = onSkipNext,
                        onSkipPrevious = onSkipPrevious,
                        onToggleAudioMode = onToggleAudioMode,
                        onToggleMute = onToggleMute,
                        onSelectSpeed = onSelectSpeed,
                        onToggleLoop = onToggleLoop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    )
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        StreamInfoAndActions(
                            stream = activeStream,
                            uiState = uiState,
                            onToggleLike = { onToggleLike(activeStream.id) },
                            onToggleSave = { onToggleSave(activeStream.id) },
                            onToggleAudioMode = onToggleAudioMode,
                            onOpenSettings = onOpenSettings
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Up Next",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (uiState.settings.autoplayNext) "Autoplay ON" else "Autoplay OFF",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (uiState.settings.autoplayNext) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    items(uiState.upNextQueue, key = { it.id }) { item ->
                        UpNextRowCard(
                            stream = item,
                            onClick = { onSelectUpNext(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YouTubeTheaterTopBar(
    onCollapse: () -> Unit,
    onReload: () -> Unit,
    onOpenExternal: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleFullscreen: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onCollapse,
                modifier = Modifier.testTag("yt_player_collapse")
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = Color.White
                )
            }
            Text(
                text = "StreamPure",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.85f)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onReload,
                modifier = Modifier.testTag("yt_player_reload")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reload player",
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onOpenExternal,
                modifier = Modifier.testTag("yt_player_open_external")
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = "Open in YouTube",
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onEnterPip,
                modifier = Modifier.testTag("yt_player_pip")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PictureInPictureAlt,
                    contentDescription = stringResource(R.string.cd_pip),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onToggleFullscreen,
                modifier = Modifier.testTag("yt_player_fullscreen")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Fullscreen,
                    contentDescription = stringResource(R.string.cd_fullscreen),
                    tint = Color.White
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun Media3VideoSurface(
    player: Player?,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                keepScreenOn = true
                this.player = player
            }
        },
        update = { view ->
            if (view.player !== player) {
                view.player = player
            }
        },
        modifier = modifier
    )
}

@Composable
private fun TheaterPlayerStage(
    stream: StreamEntity,
    playback: PlaybackUiState,
    player: Player?,
    isFullscreen: Boolean,
    onCollapse: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleAudioMode: () -> Unit,
    onToggleMute: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onToggleLoop: () -> Unit,
    modifier: Modifier = Modifier
) {
    var controlsVisible by remember { mutableStateOf(true) }
    var speedMenuExpanded by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(controlsVisible, playback.isPlaying, playback.isAudioMode, isScrubbing) {
        if (controlsVisible && playback.isPlaying && !playback.isAudioMode && !isScrubbing) {
            delay(3800L)
            controlsVisible = false
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                controlsVisible = !controlsVisible
            }
    ) {
        // Video Surface vs Animated Audio-Only Music Mode Stage
        AnimatedContent(
            targetState = playback.isAudioMode,
            label = "video_audio_stage"
        ) { audioOnly ->
            if (audioOnly) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(stream.channelColorHex).copy(alpha = 0.42f),
                                    Color(0xFF090B10)
                                )
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isFullscreen) 160.dp else 94.dp)
                                .clip(RoundedCornerShape(16.dp))
                        ) {
                            StreamArtworkImage(
                                stream = stream,
                                contentDescription = stream.title,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = "AUDIO / BACKGROUND MODE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            AnimatedEqualizerVisualizer(
                                isPlaying = playback.isPlaying,
                                barColor = MaterialTheme.colorScheme.secondary,
                                barCount = 16,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isFullscreen) 56.dp else 34.dp)
                            )
                        }
                    }
                }
            } else {
                Media3VideoSurface(
                    player = player,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Buffering spinner
        if (playback.isBuffering) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(42.dp)
            )
        }

        // Error banner if stream fails
        playback.errorMessage?.let { err ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xCC991B1B),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp, start = 16.dp, end = 16.dp)
            ) {
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Sponsor / Intro Skip Toast Pill
        AnimatedVisibility(
            visible = playback.sponsorSkipNotice != null,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.testTag("sponsor_skip_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = Color(0xFF00241F),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = playback.sponsorSkipNotice.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00241F)
                    )
                }
            }
        }

        // Custom HTML5-Inspired Video/Audio Controls Overlay
        AnimatedVisibility(
            visible = controlsVisible || playback.isAudioMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Black.copy(alpha = 0.18f),
                                Color.Black.copy(alpha = 0.85f)
                            )
                        )
                    )
            ) {
                // Top Control Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onCollapse,
                        modifier = Modifier.testTag("player_collapse_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = Color.White
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // 1-Click Audio / Video Toggle Pill
                        Surface(
                            onClick = onToggleAudioMode,
                            shape = RoundedCornerShape(20.dp),
                            color = if (playback.isAudioMode) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                Color.Black.copy(alpha = 0.6f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (playback.isAudioMode) MaterialTheme.colorScheme.secondary else Color.White.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.testTag("player_audio_mode_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (playback.isAudioMode) {
                                        Icons.Rounded.Videocam
                                    } else {
                                        Icons.Rounded.Headphones
                                    },
                                    contentDescription = stringResource(R.string.cd_audio_mode),
                                    tint = if (playback.isAudioMode) Color(0xFF00241F) else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (playback.isAudioMode) "Video" else "Audio Mode",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (playback.isAudioMode) Color(0xFF00241F) else Color.White
                                )
                            }
                        }

                        IconButton(
                            onClick = onEnterPip,
                            modifier = Modifier.testTag("player_pip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = stringResource(R.string.cd_pip),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = onToggleFullscreen,
                            modifier = Modifier.testTag("player_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) {
                                    Icons.Rounded.FullscreenExit
                                } else {
                                    Icons.Rounded.Fullscreen
                                },
                                contentDescription = stringResource(R.string.cd_fullscreen),
                                tint = Color.White
                            )
                        }
                    }
                }

                // Center Transport Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconButton(
                        onClick = onSkipPrevious,
                        modifier = Modifier.testTag("player_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = stringResource(R.string.cd_previous),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = { onSeekBy(-10_000L) }) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Surface(
                        onClick = onTogglePlayPause,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("player_play_pause_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (playback.isPlaying) {
                                    Icons.Rounded.Pause
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                contentDescription = stringResource(
                                    if (playback.isPlaying) R.string.cd_pause else R.string.cd_play
                                ),
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    IconButton(onClick = { onSeekBy(10_000L) }) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier.testTag("player_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = stringResource(R.string.cd_next),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // Bottom Scrubber & Speed/Mute/Loop Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    val duration = playback.durationMs.coerceAtLeast(1L)
                    val displayPos = if (isScrubbing) scrubPositionMs.toLong() else playback.currentPositionMs

                    if (isScrubbing) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(
                                text = "Preview: ${formatTimestamp(displayPos)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Slider(
                        value = (displayPos.toFloat() / duration.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { fraction ->
                            isScrubbing = true
                            scrubPositionMs = fraction * duration
                        },
                        onValueChangeFinished = {
                            onSeekTo(scrubPositionMs.toLong())
                            isScrubbing = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .testTag("player_seek_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = if (playback.isAudioMode) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            activeTrackColor = if (playback.isAudioMode) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${formatTimestamp(displayPos)} / ${formatTimestamp(playback.durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = onToggleMute,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("player_mute_button")
                            ) {
                                Icon(
                                    imageVector = if (playback.isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                    contentDescription = stringResource(R.string.cd_mute),
                                    tint = if (playback.isMuted) MaterialTheme.colorScheme.primary else Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            IconButton(
                                onClick = onToggleLoop,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("player_loop_button")
                            ) {
                                Icon(
                                    imageVector = if (playback.isLooping) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                    contentDescription = stringResource(R.string.cd_loop),
                                    tint = if (playback.isLooping) MaterialTheme.colorScheme.secondary else Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            Box {
                                Surface(
                                    onClick = { speedMenuExpanded = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier.testTag("player_speed_button")
                                ) {
                                    Text(
                                        text = "${playback.playbackSpeed}x",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = speedMenuExpanded,
                                    onDismissRequest = { speedMenuExpanded = false }
                                ) {
                                    PlaybackSpeedOptions.forEach { speed ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "${speed}x",
                                                    fontWeight = if (speed == playback.playbackSpeed) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (speed == playback.playbackSpeed) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                            },
                                            onClick = {
                                                onSelectSpeed(speed)
                                                speedMenuExpanded = false
                                            }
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
private fun StreamInfoAndActions(
    stream: StreamEntity,
    uiState: StreamPureUiState,
    onToggleLike: () -> Unit,
    onToggleSave: () -> Unit,
    onToggleAudioMode: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stream.title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ChannelAvatar(
                channelName = stream.channelName,
                colorHex = stream.channelColorHex,
                size = 42.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stream.channelName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${stream.viewsLabel}  •  ${stream.category}  •  ${stream.streamFormatBadge}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Scrollable Action Pills
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                PlayerActionPill(
                    icon = if (stream.isLiked) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbUpOffAlt,
                    label = if (stream.isLiked) "Liked" else "Like",
                    highlighted = stream.isLiked,
                    onClick = onToggleLike,
                    testTag = "watch_like_button"
                )
            }
            item {
                PlayerActionPill(
                    icon = if (stream.isSavedToPlaylist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    label = if (stream.isSavedToPlaylist) "Saved" else "Save",
                    highlighted = stream.isSavedToPlaylist,
                    onClick = onToggleSave,
                    testTag = "watch_save_button"
                )
            }
            item {
                PlayerActionPill(
                    icon = Icons.Rounded.Headphones,
                    label = if (uiState.playback.isAudioMode) "Audio Active" else "Audio Mode",
                    highlighted = uiState.playback.isAudioMode,
                    onClick = onToggleAudioMode,
                    testTag = "watch_audio_mode_pill"
                )
            }
            item {
                PlayerActionPill(
                    icon = Icons.Rounded.Equalizer,
                    label = "EQ: ${uiState.settings.equalizerPreset.label}",
                    highlighted = uiState.settings.equalizerPreset.name != "NORMAL",
                    onClick = onOpenSettings,
                    testTag = "watch_eq_pill"
                )
            }
            item {
                PlayerActionPill(
                    icon = Icons.Rounded.Bedtime,
                    label = if (uiState.playback.sleepTimerRemainingSec > 0) {
                        formatCountdown(uiState.playback.sleepTimerRemainingSec)
                    } else {
                        "Sleep Timer"
                    },
                    highlighted = uiState.playback.sleepTimerRemainingSec > 0,
                    onClick = onOpenSettings,
                    testTag = "watch_sleep_timer_pill"
                )
            }
            item {
                PlayerActionPill(
                    icon = Icons.Rounded.Speed,
                    label = "${uiState.playback.playbackSpeed}x",
                    highlighted = uiState.playback.playbackSpeed != 1.0f,
                    onClick = onOpenSettings,
                    testTag = "watch_speed_pill"
                )
            }
        }

        // Description Card
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stream.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (stream.isYouTube) {
                    Text(
                        text = "Swipe Home for floating Picture-in-Picture • Use Ad-Free Audio tab for screen-off background music",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                } else if (uiState.settings.backgroundPlayback) {
                    Text(
                        text = "Background audio enabled • Lock screen & notification media controls active",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            1.dp,
            if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@Composable
private fun UpNextRowCard(
    stream: StreamEntity,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("up_next_${stream.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(112.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                StreamArtworkImage(
                    stream = stream,
                    contentDescription = stream.title,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                ) {
                    Text(
                        text = stream.durationLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stream.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${stream.channelName} • ${stream.streamFormatBadge}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
