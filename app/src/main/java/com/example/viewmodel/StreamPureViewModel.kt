package com.example.viewmodel

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.imageLoader
import com.example.data.AppDatabase
import com.example.data.AppThemeMode
import com.example.data.EqualizerPreset
import com.example.data.SettingsRepository
import com.example.data.StreamCategory
import com.example.data.StreamEntity
import com.example.data.StreamRepository
import com.example.data.UserSettings
import com.example.player.PlaybackService
import com.example.youtube.YouTubeFeedResult
import com.example.youtube.YouTubeRepository
import com.example.youtube.YouTubeUrlParser
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class YouTubeUiState(
    val isLoading: Boolean = false,
    val videos: List<StreamEntity> = emptyList(),
    val errorMessage: String? = null
)

data class PlaybackUiState(
    val activeStreamId: String? = null,
    val activeExternalStream: StreamEntity? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isAudioMode: Boolean = false,
    val isMuted: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val isLooping: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val sleepTimerMinutes: Int = 0,
    val sleepTimerRemainingSec: Int = 0,
    val sponsorSkipNotice: String? = null,
    val errorMessage: String? = null
)

data class StreamPureUiState(
    val allStreams: List<StreamEntity> = emptyList(),
    val unifiedFeedStreams: List<StreamEntity> = emptyList(),
    val savedStreams: List<StreamEntity> = emptyList(),
    val likedStreams: List<StreamEntity> = emptyList(),
    val watchHistory: List<StreamEntity> = emptyList(),
    val youTubeState: YouTubeUiState = YouTubeUiState(),
    val settings: UserSettings = UserSettings(),
    val searchQuery: String = "",
    val searchSuggestions: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val selectedCategory: StreamCategory = StreamCategory.ALL,
    val playback: PlaybackUiState = PlaybackUiState(),
    val snackbarMessage: String? = null
) {
    val activeStream: StreamEntity?
        get() {
            val id = playback.activeStreamId ?: return null
            return allStreams.firstOrNull { it.id == id }
                ?: youTubeState.videos.firstOrNull { it.id == id }
                ?: playback.activeExternalStream?.takeIf { it.id == id }
        }

    val upNextQueue: List<StreamEntity>
        get() {
            val active = activeStream
            val sourceList = if (active?.isYouTube == true && youTubeState.videos.isNotEmpty()) {
                youTubeState.videos
            } else if (unifiedFeedStreams.isNotEmpty()) {
                unifiedFeedStreams
            } else {
                allStreams
            }
            if (active == null) return sourceList
            val idx = sourceList.indexOfFirst { it.id == active.id }
            if (idx == -1) return sourceList.filter { it.id != active.id }
            return sourceList.drop(idx + 1) + sourceList.take(idx)
        }
}

class StreamPureViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val streamRepository = StreamRepository(database.streamDao())
    private val settingsRepository = SettingsRepository(application)
    private val youTubeRepository = YouTubeRepository()

    private val _searchQuery = MutableStateFlow("")
    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    private val _recentSearches = MutableStateFlow<List<String>>(emptyList())
    private val _selectedCategory = MutableStateFlow(StreamCategory.ALL)
    private val _playback = MutableStateFlow(PlaybackUiState())
    private val _youTubeState = MutableStateFlow(YouTubeUiState(isLoading = true))
    private val _snackbarMessage = MutableStateFlow<String?>(null)

    private val _playerFlow = MutableStateFlow<Player?>(null)
    val playerFlow: StateFlow<Player?> = _playerFlow.asStateFlow()

    private val _autoExpandPlayerNonce = MutableStateFlow(0)
    val autoExpandPlayerNonce: StateFlow<Int> = _autoExpandPlayerNonce.asStateFlow()

    private var lastAutoProcessedClipboardVideoId: String? = null

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var sleepTimerJob: Job? = null
    private var positionTickerJob: Job? = null
    private var sponsorNoticeJob: Job? = null
    private var youTubeFetchJob: Job? = null
    private var suggestionFetchJob: Job? = null
    private var lastSkippedStreamId: String? = null
    private val artworkBytesCache = mutableMapOf<Int, ByteArray>()

    private val settingsState = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserSettings()
    )

    private val localDataFlow = combine(
        streamRepository.allStreams,
        streamRepository.savedStreams,
        streamRepository.likedStreams,
        streamRepository.watchHistory
    ) { all, saved, liked, history ->
        LocalStreamBundle(all, saved, liked, history)
    }

    private val searchBundleFlow = combine(
        _searchQuery,
        _searchSuggestions,
        _recentSearches,
        _selectedCategory
    ) { query, suggestions, recent, category ->
        SearchFilterBundle(query, suggestions, recent, category)
    }

    val uiState: StateFlow<StreamPureUiState> = combine(
        localDataFlow,
        settingsRepository.settingsFlow,
        searchBundleFlow,
        _playback,
        _youTubeState,
        _snackbarMessage
    ) { values ->
        val local = values[0] as LocalStreamBundle
        val settings = values[1] as UserSettings
        val searchBundle = values[2] as SearchFilterBundle
        val query = searchBundle.query
        val category = searchBundle.category
        val playback = values[3] as PlaybackUiState
        val ytState = values[4] as YouTubeUiState
        val snackbar = values[5] as String?

        // Sync Room liked/saved status onto live YouTube results
        val savedIds = local.saved.map { it.id }.toSet()
        val likedIds = local.liked.map { it.id }.toSet()
        val syncedYtVideos = ytState.videos.map { video ->
            video.copy(
                isSavedToPlaylist = video.id in savedIds,
                isLiked = video.id in likedIds
            )
        }

        val directStreams = local.all.filter { !it.isYouTube }
        val matchingDirect = directStreams.filter { stream ->
            val matchesQuery = query.isBlank() ||
                stream.title.contains(query, ignoreCase = true) ||
                stream.channelName.contains(query, ignoreCase = true) ||
                stream.category.contains(query, ignoreCase = true)
            val matchesCategory = category == StreamCategory.ALL ||
                category == StreamCategory.AD_FREE_AUDIO ||
                stream.category.equals(category.label, ignoreCase = true)
            matchesQuery && matchesCategory
        }

        val unifiedFeed: List<StreamEntity> = when {
            category == StreamCategory.AD_FREE_AUDIO -> matchingDirect
            query.isNotBlank() -> {
                // Live YouTube search results right at the top, followed by any matching local streams
                (syncedYtVideos + matchingDirect).distinctBy { it.id }
            }
            category == StreamCategory.ALL -> {
                // Seamless unified feed: live YouTube videos + curated ad-free background audio streams
                val customSavedYt = local.all.filter { it.isYouTube && it.isCustom }
                (customSavedYt + syncedYtVideos + matchingDirect).distinctBy { it.id }
            }
            else -> {
                (syncedYtVideos + matchingDirect).distinctBy { it.id }
            }
        }

        StreamPureUiState(
            allStreams = local.all,
            unifiedFeedStreams = unifiedFeed,
            savedStreams = local.saved,
            likedStreams = local.liked,
            watchHistory = local.history,
            youTubeState = ytState.copy(videos = syncedYtVideos),
            settings = settings,
            searchQuery = query,
            searchSuggestions = searchBundle.suggestions,
            recentSearches = searchBundle.recentSearches,
            selectedCategory = category,
            playback = playback,
            snackbarMessage = snackbar
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StreamPureUiState(youTubeState = YouTubeUiState(isLoading = true))
    )

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (uiState.value.activeStream?.isYouTube != true) {
                _playback.update { it.copy(isPlaying = isPlaying) }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (uiState.value.activeStream?.isYouTube == true) return
            val controller = mediaController ?: return
            _playback.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = controller.duration.coerceAtLeast(0L)
                )
            }
            if (playbackState == Player.STATE_ENDED && settingsState.value.autoplayNext && !settingsState.value.autoLoopTrack) {
                skipNext()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (uiState.value.activeStream?.isYouTube == true) return
            val id = mediaItem?.mediaId ?: return
            lastSkippedStreamId = null
            val stream = uiState.value.allStreams.firstOrNull { it.id == id }
            _playback.update { current ->
                val forceAudio = settingsState.value.audioOnlyDataSaver || (stream?.isAudioNative == true)
                current.copy(
                    activeStreamId = id,
                    isAudioMode = if (forceAudio) true else current.isAudioMode,
                    currentPositionMs = 0L,
                    errorMessage = null
                )
            }
            applyVideoTrackSuppression()
            if (settingsState.value.watchHistoryEnabled) {
                viewModelScope.launch { streamRepository.recordWatchHistory(id) }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (uiState.value.activeStream?.isYouTube == true) return
            _playback.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = "Stream error: ${error.errorCodeName.replace('_', ' ')}"
                )
            }
        }
    }

    init {
        viewModelScope.launch {
            streamRepository.ensureSeeded()
        }
        connectMediaController()
        observeSettingsLive()
        startPositionTicker()
        refreshYouTubeFeed()
    }

    private fun connectMediaController() {
        val app = getApplication<Application>()
        val sessionToken = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    _playerFlow.value = controller
                    applySettingsToPlayer(settingsState.value)
                }
            },
            MoreExecutors.directExecutor()
        )
    }

    private fun observeSettingsLive() {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                PlaybackService.setEqualizerPreset(settings.equalizerPreset)
                applySettingsToPlayer(settings)
            }
        }
    }

    private fun applySettingsToPlayer(settings: UserSettings) {
        val controller = mediaController
        val isYt = uiState.value.activeStream?.isYouTube == true
        _playback.update { current ->
            current.copy(
                playbackSpeed = settings.defaultPlaybackSpeed,
                isLooping = settings.autoLoopTrack,
                isAudioMode = if (!isYt && settings.audioOnlyDataSaver) true else current.isAudioMode
            )
        }
        if (controller != null) {
            controller.setPlaybackSpeed(settings.defaultPlaybackSpeed)
            controller.repeatMode = if (settings.autoLoopTrack) {
                Player.REPEAT_MODE_ONE
            } else if (settings.autoplayNext) {
                Player.REPEAT_MODE_ALL
            } else {
                Player.REPEAT_MODE_OFF
            }
            applyVideoTrackSuppression()
        }
    }

    private fun applyVideoTrackSuppression() {
        val controller = mediaController ?: return
        val shouldDisableVideo = _playback.value.isAudioMode || settingsState.value.audioOnlyDataSaver
        val updatedParams = controller.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, shouldDisableVideo)
            .build()
        controller.trackSelectionParameters = updatedParams
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = viewModelScope.launch {
            while (isActive) {
                val controller = mediaController
                val isYt = uiState.value.activeStream?.isYouTube == true
                if (controller != null && _playback.value.activeStreamId != null && !isYt) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.coerceAtLeast(0L)
                    val buf = controller.bufferedPosition.coerceAtLeast(0L)
                    _playback.update {
                        it.copy(
                            currentPositionMs = pos,
                            durationMs = dur,
                            bufferedPositionMs = buf,
                            isPlaying = controller.isPlaying
                        )
                    }
                    checkSponsorSkipSimulation(pos, controller)
                }
                delay(400L)
            }
        }
    }

    private fun checkSponsorSkipSimulation(positionMs: Long, controller: Player) {
        if (!settingsState.value.sponsorSkipSimulation) return
        val stream = uiState.value.activeStream ?: return
        if (stream.isYouTube || stream.introSkipEndSec <= stream.introSkipStartSec) return
        if (lastSkippedStreamId == stream.id) return

        val posSec = positionMs / 1000L
        if (posSec in stream.introSkipStartSec until stream.introSkipEndSec) {
            lastSkippedStreamId = stream.id
            controller.seekTo(stream.introSkipEndSec * 1000L)
            showSponsorSkipNotice("Sponsor / Intro skipped (+${stream.introSkipEndSec - stream.introSkipStartSec}s)")
        }
    }

    private fun showSponsorSkipNotice(message: String) {
        sponsorNoticeJob?.cancel()
        _playback.update { it.copy(sponsorSkipNotice = message) }
        sponsorNoticeJob = viewModelScope.launch {
            delay(3200L)
            _playback.update { it.copy(sponsorSkipNotice = null) }
        }
    }

    // --- Unified Native YouTube Live Search & Category Feed ---

    fun refreshYouTubeFeed(forceRefresh: Boolean = false) {
        val query = _searchQuery.value.trim()
        val category = _selectedCategory.value
        if (category == StreamCategory.AD_FREE_AUDIO && query.isEmpty()) {
            _youTubeState.update { it.copy(isLoading = false, errorMessage = null) }
            return
        }
        youTubeFetchJob?.cancel()
        youTubeFetchJob = viewModelScope.launch {
            _youTubeState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = if (query.isNotEmpty()) {
                youTubeRepository.searchYouTube(query, category, forceRefresh = forceRefresh)
            } else {
                youTubeRepository.fetchCategoryFeed(category, forceRefresh = forceRefresh)
            }
            when (result) {
                is YouTubeFeedResult.Success -> {
                    _youTubeState.update {
                        it.copy(
                            isLoading = false,
                            videos = result.videos,
                            errorMessage = null
                        )
                    }
                }
                is YouTubeFeedResult.Error -> {
                    _youTubeState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    suspend fun resolveYouTubeUrlMetadata(rawUrl: String): Pair<String, String>? {
        return withContext(Dispatchers.IO) {
            youTubeRepository.resolveYouTubeLinkMetadata(rawUrl)
        }
    }

    fun handleIncomingYouTubeText(
        rawText: String?,
        sourceLabel: String,
        isFromClipboard: Boolean = false
    ): Boolean {
        val videoId = YouTubeUrlParser.extractVideoIdFromText(rawText) ?: return false
        if (isFromClipboard && videoId == lastAutoProcessedClipboardVideoId) {
            return false
        }
        if (isFromClipboard) {
            lastAutoProcessedClipboardVideoId = videoId
        }

        val targetId = "yt_$videoId"
        val watchUrl = YouTubeUrlParser.buildWatchUrl(videoId)

        viewModelScope.launch {
            val existing = uiState.value.allStreams.firstOrNull { it.id == targetId }
            if (existing != null) {
                if (isFromClipboard && _playback.value.activeStreamId == existing.id) {
                    return@launch
                }
                showSnackbar("Playing YouTube video ($sourceLabel): ${existing.title}")
                playStream(existing)
                _autoExpandPlayerNonce.update { it + 1 }
                return@launch
            }

            showSnackbar("YouTube link detected ($sourceLabel) — adding automatically…")
            val meta = resolveYouTubeUrlMetadata(watchUrl)
            val created = streamRepository.addCustomStream(
                title = meta?.first.orEmpty(),
                streamUrl = watchUrl,
                category = StreamCategory.TRENDING,
                channelName = meta?.second.orEmpty(),
                youtubeVideoId = videoId
            )
            showSnackbar("Auto-added: ${created.title}")
            delay(120L)
            playStream(created)
            _autoExpandPlayerNonce.update { it + 1 }
        }
        return true
    }

    fun playStream(stream: StreamEntity, forceAudioMode: Boolean = false) {
        viewModelScope.launch {
            if (stream.isYouTube) {
                mediaController?.pause()
                mediaController?.stop()

                val existing = uiState.value.allStreams.firstOrNull { it.id == stream.id }
                if (existing == null) {
                    streamRepository.upsertStream(
                        stream.copy(
                            lastPlayedAt = if (settingsState.value.watchHistoryEnabled) System.currentTimeMillis() else 0L
                        )
                    )
                } else if (settingsState.value.watchHistoryEnabled) {
                    streamRepository.recordWatchHistory(stream.id)
                }

                _playback.update {
                    it.copy(
                        activeStreamId = stream.id,
                        activeExternalStream = stream,
                        isAudioMode = false,
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = 0L,
                        durationMs = stream.durationSeconds * 1000L,
                        errorMessage = null
                    )
                }
                return@launch
            }

            val directStreams = uiState.value.allStreams.filter { !it.isYouTube }.ifEmpty { listOf(stream) }
            val startIndex = directStreams.indexOfFirst { it.id == stream.id }.coerceAtLeast(0)

            val audioMode = forceAudioMode ||
                settingsState.value.audioOnlyDataSaver ||
                stream.isAudioNative

            lastSkippedStreamId = null
            _playback.update {
                it.copy(
                    activeStreamId = stream.id,
                    activeExternalStream = stream,
                    isAudioMode = audioMode,
                    isBuffering = true,
                    errorMessage = null,
                    currentPositionMs = 0L
                )
            }

            if (settingsState.value.watchHistoryEnabled) {
                streamRepository.recordWatchHistory(stream.id)
            }

            val mediaItems = withContext(Dispatchers.IO) {
                directStreams.map { item -> buildMediaItem(item) }
            }

            val controller = mediaController
            if (controller != null) {
                controller.setMediaItems(mediaItems, startIndex, 0L)
                controller.setPlaybackSpeed(_playback.value.playbackSpeed)
                controller.repeatMode = if (_playback.value.isLooping) {
                    Player.REPEAT_MODE_ONE
                } else if (settingsState.value.autoplayNext) {
                    Player.REPEAT_MODE_ALL
                } else {
                    Player.REPEAT_MODE_OFF
                }
                applyVideoTrackSuppression()
                controller.prepare()
                controller.play()
            }
        }
    }

    private fun buildMediaItem(stream: StreamEntity): MediaItem {
        val artworkBytes = getArtworkBytes(stream.artwork.drawableRes)
        val metadata = MediaMetadata.Builder()
            .setTitle(stream.title)
            .setArtist(stream.channelName)
            .setAlbumTitle(stream.category)
            .apply {
                if (artworkBytes != null) {
                    setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                }
            }
            .build()

        return MediaItem.Builder()
            .setMediaId(stream.id)
            .setUri(stream.streamUrl.toUri())
            .setMediaMetadata(metadata)
            .build()
    }

    private fun getArtworkBytes(resId: Int): ByteArray? {
        artworkBytesCache[resId]?.let { return it }
        return runCatching {
            val options = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bitmap = BitmapFactory.decodeResource(
                getApplication<Application>().resources,
                resId,
                options
            ) ?: return null
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            bitmap.recycle()
            out.toByteArray().also { artworkBytesCache[resId] = it }
        }.getOrNull()
    }

    fun togglePlayPause() {
        if (uiState.value.activeStream?.isYouTube == true) return
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0L)
            }
            controller.play()
        }
    }

    fun pauseForBackgroundRestriction() {
        if (!settingsState.value.backgroundPlayback) {
            mediaController?.pause()
        }
    }

    fun seekTo(positionMs: Long) {
        if (uiState.value.activeStream?.isYouTube == true) return
        val controller = mediaController ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        controller.seekTo(clamped)
        _playback.update { it.copy(currentPositionMs = clamped) }
    }

    fun seekBy(deltaMs: Long) {
        if (uiState.value.activeStream?.isYouTube == true) return
        val controller = mediaController ?: return
        val target = (controller.currentPosition + deltaMs).coerceIn(
            0L,
            controller.duration.coerceAtLeast(0L)
        )
        seekTo(target)
    }

    fun skipNext() {
        if (uiState.value.activeStream?.isYouTube == true) {
            val next = uiState.value.upNextQueue.firstOrNull()
            if (next != null) playStream(next)
            return
        }
        val controller = mediaController
        if (controller != null && controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
            controller.play()
            return
        }
        val next = uiState.value.upNextQueue.firstOrNull()
        if (next != null) {
            playStream(next, forceAudioMode = _playback.value.isAudioMode)
        }
    }

    fun skipPrevious() {
        if (uiState.value.activeStream?.isYouTube == true) {
            val list = uiState.value.youTubeState.videos.ifEmpty { uiState.value.allStreams }
            val idx = list.indexOfFirst { it.id == _playback.value.activeStreamId }
            if (list.isNotEmpty() && idx >= 0) {
                playStream(list[(idx - 1 + list.size) % list.size])
            }
            return
        }
        val controller = mediaController
        if (controller != null) {
            if (controller.currentPosition > 3500L) {
                controller.seekTo(0L)
                return
            }
            if (controller.hasPreviousMediaItem()) {
                controller.seekToPreviousMediaItem()
                controller.play()
                return
            }
        }
        val list = uiState.value.allStreams.filter { !it.isYouTube }
        val idx = list.indexOfFirst { it.id == _playback.value.activeStreamId }
        if (list.isNotEmpty() && idx >= 0) {
            val prev = list[(idx - 1 + list.size) % list.size]
            playStream(prev, forceAudioMode = _playback.value.isAudioMode)
        }
    }

    fun toggleAudioMode() {
        val active = uiState.value.activeStream
        if (active?.isYouTube == true) {
            showSnackbar("YouTube videos play with official video player (Audio Mode is for Ad-Free Audio streams)")
            return
        }
        if (active?.isAudioNative == true && _playback.value.isAudioMode) {
            showSnackbar("This stream is audio-only (MP3)")
            return
        }
        val nextMode = !_playback.value.isAudioMode
        _playback.update { it.copy(isAudioMode = nextMode) }
        applyVideoTrackSuppression()
        showSnackbar(
            if (nextMode) "Audio Mode enabled — saving battery & data"
            else "Switched back to HD Video Mode"
        )
    }

    fun toggleMute() {
        if (uiState.value.activeStream?.isYouTube == true) return
        val controller = mediaController ?: return
        val nextMuted = !_playback.value.isMuted
        controller.volume = if (nextMuted) 0f else 1f
        _playback.update { it.copy(isMuted = nextMuted) }
    }

    fun setPlaybackSpeed(speed: Float) {
        mediaController?.setPlaybackSpeed(speed)
        _playback.update { it.copy(playbackSpeed = speed) }
    }

    fun toggleLoop() {
        val nextLoop = !_playback.value.isLooping
        _playback.update { it.copy(isLooping = nextLoop) }
        mediaController?.repeatMode = if (nextLoop) {
            Player.REPEAT_MODE_ONE
        } else if (settingsState.value.autoplayNext) {
            Player.REPEAT_MODE_ALL
        } else {
            Player.REPEAT_MODE_OFF
        }
    }

    fun dismissMiniPlayer() {
        mediaController?.stop()
        mediaController?.clearMediaItems()
        _playback.update {
            it.copy(
                activeStreamId = null,
                activeExternalStream = null,
                isPlaying = false,
                isBuffering = false,
                currentPositionMs = 0L,
                durationMs = 0L,
                errorMessage = null
            )
        }
    }

    fun setSearchQuery(query: String) {
        val directYtId = YouTubeUrlParser.extractVideoId(query)
        if (directYtId != null) {
            _searchQuery.value = ""
            _searchSuggestions.value = emptyList()
            handleIncomingYouTubeText(query, sourceLabel = "Search Bar", isFromClipboard = false)
            return
        }
        _searchQuery.value = query

        // Fast 150ms live YouTube autocomplete suggestions
        suggestionFetchJob?.cancel()
        if (query.trim().isEmpty()) {
            _searchSuggestions.value = emptyList()
        } else {
            suggestionFetchJob = viewModelScope.launch {
                delay(150L)
                val live = youTubeRepository.fetchSearchSuggestions(query)
                if (_searchQuery.value == query) {
                    _searchSuggestions.value = live
                }
            }
        }

        youTubeFetchJob?.cancel()
        youTubeFetchJob = viewModelScope.launch {
            delay(320L)
            refreshYouTubeFeed(forceRefresh = false)
        }
    }

    fun selectSuggestion(suggestion: String) {
        val clean = suggestion.trim()
        if (clean.isEmpty()) return
        suggestionFetchJob?.cancel()
        _searchQuery.value = clean
        _searchSuggestions.value = emptyList()
        recordRecentSearch(clean)
        refreshYouTubeFeed(forceRefresh = false)
    }

    fun fillSuggestionIntoSearch(suggestion: String) {
        val clean = suggestion.trim()
        if (clean.isEmpty()) return
        setSearchQuery("$clean ")
    }

    fun removeRecentSearch(query: String) {
        _recentSearches.update { list -> list.filterNot { it.equals(query, ignoreCase = true) } }
    }

    private fun recordRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        _recentSearches.update { existing ->
            (listOf(clean) + existing.filterNot { it.equals(clean, ignoreCase = true) }).take(6)
        }
    }

    fun submitSearch() {
        val clean = _searchQuery.value.trim()
        if (clean.isNotEmpty()) {
            recordRecentSearch(clean)
        }
        _searchSuggestions.value = emptyList()
        refreshYouTubeFeed(forceRefresh = true)
    }

    fun selectCategory(category: StreamCategory) {
        _selectedCategory.value = category
        refreshYouTubeFeed()
    }

    fun toggleLike(streamId: String) {
        viewModelScope.launch {
            ensureStreamExistsInRoom(streamId)
            streamRepository.toggleLiked(streamId)
        }
    }

    fun toggleSave(streamId: String) {
        viewModelScope.launch {
            ensureStreamExistsInRoom(streamId)
            streamRepository.toggleSaved(streamId)
        }
    }

    private suspend fun ensureStreamExistsInRoom(streamId: String) {
        val existsLocally = uiState.value.allStreams.any { it.id == streamId }
        if (!existsLocally) {
            val ytStream = uiState.value.youTubeState.videos.firstOrNull { it.id == streamId }
                ?: uiState.value.playback.activeExternalStream?.takeIf { it.id == streamId }
            if (ytStream != null) {
                streamRepository.upsertStream(ytStream)
            }
        }
    }

    fun deleteCustomStream(streamId: String) {
        viewModelScope.launch {
            if (_playback.value.activeStreamId == streamId) {
                dismissMiniPlayer()
            }
            streamRepository.deleteCustomStream(streamId)
            showSnackbar("Custom stream removed")
        }
    }

    fun addCustomStream(
        title: String,
        url: String,
        category: StreamCategory,
        channelName: String,
        playImmediately: Boolean = true
    ) {
        viewModelScope.launch {
            val ytVideoId = YouTubeUrlParser.extractVideoId(url)
            var resolvedTitle = title.trim()
            var resolvedChannel = channelName.trim()

            if (ytVideoId != null && (resolvedTitle.isEmpty() || resolvedChannel.isEmpty())) {
                val meta = resolveYouTubeUrlMetadata(url)
                if (meta != null) {
                    if (resolvedTitle.isEmpty()) resolvedTitle = meta.first
                    if (resolvedChannel.isEmpty()) resolvedChannel = meta.second
                }
            }

            val created = streamRepository.addCustomStream(
                title = resolvedTitle,
                streamUrl = url,
                category = category,
                channelName = resolvedChannel,
                youtubeVideoId = ytVideoId
            )
            showSnackbar(
                if (created.isYouTube) "Added YouTube video \"${created.title}\""
                else "Added \"${created.title}\" to your library"
            )
            if (playImmediately) {
                delay(150L)
                playStream(created, forceAudioMode = created.isAudioNative)
            }
        }
    }

    // Sleep Timer
    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _playback.update { it.copy(sleepTimerMinutes = 0, sleepTimerRemainingSec = 0) }
            showSnackbar("Sleep timer turned off")
            return
        }
        val totalSec = minutes * 60
        _playback.update { it.copy(sleepTimerMinutes = minutes, sleepTimerRemainingSec = totalSec) }
        showSnackbar("Sleep timer set for $minutes mins")

        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0 && isActive) {
                delay(1000L)
                remaining -= 1
                _playback.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            if (remaining <= 0) {
                mediaController?.pause()
                _playback.update {
                    it.copy(
                        sleepTimerMinutes = 0,
                        sleepTimerRemainingSec = 0,
                        isPlaying = false
                    )
                }
                showSnackbar("Sleep timer finished — playback paused")
            }
        }
    }

    // Settings updates
    fun setBackgroundPlayback(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setBackgroundPlayback(enabled) }
    }

    fun setAutoplayNext(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoplayNext(enabled) }
    }

    fun setDefaultPlaybackSpeed(speed: Float) {
        viewModelScope.launch { settingsRepository.setDefaultPlaybackSpeed(speed) }
    }

    fun setAutoLoopTrack(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoLoopTrack(enabled) }
    }

    fun setAudioOnlyDataSaver(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAudioOnlyDataSaver(enabled)
            val isYt = uiState.value.activeStream?.isYouTube == true
            if (!isYt) {
                _playback.update { it.copy(isAudioMode = enabled || (uiState.value.activeStream?.isAudioNative == true)) }
                applyVideoTrackSuppression()
            }
        }
    }

    fun setEqualizerPreset(preset: EqualizerPreset) {
        viewModelScope.launch {
            settingsRepository.setEqualizerPreset(preset)
            PlaybackService.setEqualizerPreset(preset)
            showSnackbar("Equalizer: ${preset.label}")
        }
    }

    fun setSponsorSkipSimulation(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSponsorSkipSimulation(enabled) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setWatchHistoryEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setWatchHistoryEnabled(enabled) }
    }

    fun clearWatchHistoryAndCache() {
        viewModelScope.launch {
            streamRepository.clearWatchHistory()
            withContext(Dispatchers.IO) {
                val loader = getApplication<Application>().imageLoader
                loader.memoryCache?.clear()
                runCatching { loader.diskCache?.clear() }
            }
            showSnackbar("Watch history & media cache cleared")
        }
    }

    fun showSnackbar(message: String) {
        _snackbarMessage.value = message
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    override fun onCleared() {
        sleepTimerJob?.cancel()
        positionTickerJob?.cancel()
        sponsorNoticeJob?.cancel()
        youTubeFetchJob?.cancel()
        suggestionFetchJob?.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }
}

private data class LocalStreamBundle(
    val all: List<StreamEntity>,
    val saved: List<StreamEntity>,
    val liked: List<StreamEntity>,
    val history: List<StreamEntity>
)

private data class SearchFilterBundle(
    val query: String,
    val suggestions: List<String>,
    val recentSearches: List<String>,
    val category: StreamCategory
)
