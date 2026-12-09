package com.example

import android.app.PictureInPictureParams
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.ui.StreamPureApp
import com.example.viewmodel.StreamPureViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: StreamPureViewModel by viewModels()

    private var isFullscreen by mutableStateOf(false)
    private var isInPipMode by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            StreamPureApp(
                viewModel = viewModel,
                isFullscreen = isFullscreen,
                isInPictureInPicture = isInPipMode,
                onToggleFullscreen = { setFullscreenMode(!isFullscreen) },
                onExitFullscreen = { setFullscreenMode(false) },
                onEnterPip = { triggerPictureInPicture() },
                onAutoPipEligibleChanged = { eligible -> updateAutoPipParams(eligible) }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(incoming: Intent?) {
        if (incoming == null) return
        when (incoming.action) {
            Intent.ACTION_SEND -> {
                if (incoming.type == "text/plain") {
                    val sharedText = incoming.getStringExtra(Intent.EXTRA_TEXT)
                    viewModel.handleIncomingYouTubeText(
                        rawText = sharedText,
                        sourceLabel = "Shared",
                        isFromClipboard = false
                    )
                }
            }
            Intent.ACTION_VIEW -> {
                val url = incoming.dataString
                viewModel.handleIncomingYouTubeText(
                    rawText = url,
                    sourceLabel = "Link",
                    isFromClipboard = false
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !isInPipMode) {
            checkClipboardForYouTubeLink()
        }
    }

    private fun checkClipboardForYouTubeLink() {
        runCatching {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            if (!clipboard.hasPrimaryClip()) return
            val item = clipboard.primaryClip?.getItemAt(0) ?: return
            val text = item.coerceToText(this)?.toString() ?: return
            viewModel.handleIncomingYouTubeText(
                rawText = text,
                sourceLabel = "Clipboard",
                isFromClipboard = true
            )
        }
    }

    private fun setFullscreenMode(fullscreen: Boolean) {
        if (isFullscreen == fullscreen) return
        isFullscreen = fullscreen
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (fullscreen) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    private fun updateAutoPipParams(autoEnterEnabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .setAutoEnterEnabled(autoEnterEnabled)
                .setSeamlessResizeEnabled(true)
                .build()
            runCatching { setPictureInPictureParams(params) }
        }
    }

    private fun triggerPictureInPicture() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val builder = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setAutoEnterEnabled(true).setSeamlessResizeEnabled(true)
            }
            runCatching { enterPictureInPictureMode(builder.build()) }
        } else {
            viewModel.showSnackbar("Picture-in-Picture requires Android 8.0 or higher")
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
        if (isInPictureInPictureMode && isFullscreen) {
            isFullscreen = false
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S) {
            val state = viewModel.uiState.value
            val active = state.activeStream
            val shouldAutoPip = active != null &&
                state.playback.isPlaying &&
                (active.isYouTube || (!state.playback.isAudioMode && !state.settings.audioOnlyDataSaver))
            if (shouldAutoPip) {
                triggerPictureInPicture()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isInPipMode) {
            viewModel.pauseForBackgroundRestriction()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_SPACE -> {
                if (viewModel.uiState.value.activeStream != null) {
                    viewModel.togglePlayPause()
                    true
                } else {
                    super.onKeyDown(keyCode, event)
                }
            }
            KeyEvent.KEYCODE_M -> {
                if (viewModel.uiState.value.activeStream != null) {
                    viewModel.toggleMute()
                    true
                } else {
                    super.onKeyDown(keyCode, event)
                }
            }
            KeyEvent.KEYCODE_F -> {
                if (viewModel.uiState.value.activeStream != null) {
                    setFullscreenMode(!isFullscreen)
                    true
                } else {
                    super.onKeyDown(keyCode, event)
                }
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }
}
