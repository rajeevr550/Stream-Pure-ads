package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.youtube.YouTubeUrlParser

private val SAFE_PACKAGE_REGEX = Regex("^[a-zA-Z0-9._-]+$")

private val ALLOWED_IFRAME_SUBFRAME_HOSTS = setOf(
    "youtube.com",
    "youtube-nocookie.com",
    "youtu.be",
    "googlevideo.com",
    "google.com",
    "gstatic.com",
    "ytimg.com",
    "doubleclick.net",
    "googlesyndication.com",
    "ggpht.com",
    "accounts.google.com"
)

private val ALLOWED_MAIN_FRAME_HOSTS = setOf(
    "youtube.com",
    "youtube-nocookie.com",
    "consent.youtube.com",
    "accounts.google.com",
    "accounts.youtube.com",
    "myaccount.google.com",
    "gds.google.com"
)

private fun hostMatches(host: String, allowedDomains: Set<String>): Boolean {
    return allowedDomains.any { allowed ->
        host == allowed || host.endsWith(".$allowed")
    }
}

private fun sanitizeMobileChromeUserAgent(rawUa: String): String {
    return rawUa
        .replace("; wv)", ")")
        .replace(Regex("""Version/\d+\.\d+\s*"""), "")
        .trim()
}

/**
 * Builds the official YouTube IFrame Player API HTML page hosted under the app's
 * own HTTPS package origin (https://<packageName>) with
 * referrerpolicy="strict-origin-when-cross-origin" and matching origin parameter.
 */
private fun buildYouTubeIFrameHtml(videoId: String, appOrigin: String): String {
    val encodedOrigin = Uri.encode(appOrigin)
    val embedSrc =
        "https://www.youtube.com/embed/$videoId" +
            "?enablejsapi=1" +
            "&playsinline=1" +
            "&autoplay=1" +
            "&rel=0" +
            "&controls=1" +
            "&fs=1" +
            "&iv_load_policy=3" +
            "&modestbranding=1" +
            "&origin=$encodedOrigin"

    return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
          <style>
            * { margin: 0; padding: 0; box-sizing: border-box; }
            html, body {
              width: 100%;
              height: 100%;
              background-color: #000000;
              overflow: hidden;
            }
            #ytplayer {
              position: fixed;
              top: 0;
              left: 0;
              width: 100%;
              height: 100%;
              border: 0;
              background-color: #000000;
            }
          </style>
        </head>
        <body>
          <iframe
            id="ytplayer"
            type="text/html"
            src="$embedSrc"
            frameborder="0"
            referrerpolicy="strict-origin-when-cross-origin"
            allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share; fullscreen"
            allowfullscreen>
          </iframe>
          <script src="https://www.youtube.com/iframe_api"></script>
          <script>
            var spPlayer = null;
            function onYouTubeIframeAPIReady() {
              try {
                spPlayer = new YT.Player('ytplayer', {
                  events: {
                    'onReady': function(event) {
                      try {
                        event.target.unMute();
                        event.target.setVolume(100);
                        event.target.playVideo();
                      } catch (e) {}
                    }
                  }
                });
              } catch (e) {}
            }
          </script>
        </body>
        </html>
    """.trimIndent()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubePlayerSurface(
    videoId: String,
    reloadToken: Int = 0,
    thumbnailUrl: String = "",
    isFullscreen: Boolean,
    showChromeOverlay: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!YouTubeUrlParser.isValidVideoId(videoId)) {
        Box(
            modifier = modifier.background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Invalid YouTube video ID",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )
        }
        return
    }

    val context = LocalContext.current
    val safePackageHost = remember(context) {
        val pkg = context.packageName.trim()
        if (SAFE_PACKAGE_REGEX.matches(pkg)) pkg else "com.aistudio.streampure.vxkqmr"
    }
    val appOrigin = remember(safePackageHost) { "https://$safePackageHost" }
    val playerHtml = remember(videoId, appOrigin) {
        buildYouTubeIFrameHtml(videoId = videoId, appOrigin = appOrigin)
    }
    val currentPlayerHtml by rememberUpdatedState(playerHtml)
    val currentOnToggleFullscreen by rememberUpdatedState(onToggleFullscreen)

    val webView = remember(context) {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER

            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                setSupportMultipleWindows(true)
                javaScriptCanOpenWindowsAutomatically = false
                userAgentString = sanitizeMobileChromeUserAgent(userAgentString)
            }

            webChromeClient = object : WebChromeClient() {
                override fun getDefaultVideoPoster(): Bitmap {
                    return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    callback?.onCustomViewHidden()
                    currentOnToggleFullscreen()
                }

                // Allow user-tapped YouTube "Sign in" popups to load safely in this WebView
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?
                ): Boolean {
                    if (!isUserGesture || view == null || resultMsg == null) return false
                    val popupHelper = WebView(view.context)
                    popupHelper.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            popup: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val uri = request?.url ?: return true
                            val scheme = uri.scheme?.lowercase()
                            val host = uri.host?.lowercase() ?: return true
                            if (scheme == "https" && hostMatches(host, ALLOWED_MAIN_FRAME_HOSTS)) {
                                view.loadUrl(uri.toString())
                            }
                            popup?.destroy()
                            return true
                        }
                    }
                    val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                    transport.webView = popupHelper
                    resultMsg.sendToTarget()
                    return true
                }
            }

            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    CookieManager.getInstance().flush()
                    // If user finished YouTube sign-in and landed on youtube.com, return to clean video-only player
                    val parsed = url?.let { runCatching { Uri.parse(it) }.getOrNull() }
                    val host = parsed?.host?.lowercase().orEmpty()
                    val path = parsed?.path.orEmpty()
                    if ((host == "www.youtube.com" || host == "m.youtube.com") &&
                        !path.startsWith("/embed/") &&
                        !path.startsWith("/signin")
                    ) {
                        view?.loadDataWithBaseURL(
                            appOrigin,
                            currentPlayerHtml,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri: Uri = request?.url ?: return true
                    val scheme = uri.scheme?.lowercase()
                    val host = uri.host?.lowercase() ?: return true
                    if (scheme != "https") return true

                    if (request.isForMainFrame == false) {
                        val allowedSubframe = host == safePackageHost ||
                            hostMatches(host, ALLOWED_IFRAME_SUBFRAME_HOSTS)
                        return !allowedSubframe
                    }

                    val allowedMain = host == safePackageHost ||
                        hostMatches(host, ALLOWED_MAIN_FRAME_HOSTS)
                    return !allowedMain
                }
            }
        }
    }

    DisposableEffect(videoId, playerHtml, reloadToken) {
        webView.onResume()
        webView.resumeTimers()
        webView.loadDataWithBaseURL(
            appOrigin,
            playerHtml,
            "text/html",
            "UTF-8",
            null
        )
        onDispose {
            webView.loadUrl("about:blank")
            webView.onPause()
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.onPause()
            webView.destroy()
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .testTag("youtube_embed_player")
    ) {
        AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxSize()
        )

        if (isFullscreen && showChromeOverlay) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier.testTag("yt_player_fullscreen")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FullscreenExit,
                        contentDescription = stringResource(R.string.cd_fullscreen),
                        tint = Color.White
                    )
                }
            }
        }
    }
}
