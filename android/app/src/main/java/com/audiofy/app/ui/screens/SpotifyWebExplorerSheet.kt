package com.audiofy.app.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.audiofy.app.data.importer.SpotifyEmbedClient
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.PurpleBadgeText
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SpotifyWebExplorerOverlay(
    initialUrl: String,
    onClose: () -> Unit,
    onImportSpotifyUrl: (String) -> Unit
) {
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val parsedEntity = remember(currentUrl) {
        SpotifyEmbedClient.parseSpotifyUrl(currentUrl)
    }

    val urlObserverJs = remember {
        """
        (function() {
            if (window.__audiofyHooked) return;
            window.__audiofyHooked = true;
            var last = location.href;
            setInterval(function() {
                if (location.href !== last) {
                    last = location.href;
                    if (window.AudiofyBridge) {
                        window.AudiofyBridge.onUrlChanged(last);
                    }
                }
            }, 500);
        })();
        """.trimIndent()
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
        }
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) wv.goBack() else onClose()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianSurface)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                val wv = webViewRef
                if (wv != null && wv.canGoBack()) wv.goBack() else onClose()
            }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Spotify Web Explorer",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = currentUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = PurpleSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { webViewRef?.reload() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = TextSecondary)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary)
            }
        }

        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = PurpleGlow,
                trackColor = ObsidianSurface
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.userAgentString = SpotifyEmbedClient.DEFAULT_USER_AGENT

                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onUrlChanged(url: String) {
                                    post { currentUrl = url }
                                }
                            },
                            "AudiofyBridge"
                        )

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                                view?.evaluateJavascript(urlObserverJs, null)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val target = request?.url?.toString().orEmpty()
                                if (target.startsWith("spotify:")) {
                                    val parsed = SpotifyEmbedClient.parseSpotifyUrl(target)
                                    if (parsed != null) {
                                        val webUrl = "https://open.spotify.com/${parsed.first.name.lowercase()}/${parsed.second}"
                                        currentUrl = webUrl
                                        view?.loadUrl(webUrl)
                                    }
                                    return true
                                }
                                if (target.startsWith("http://") || target.startsWith("https://")) {
                                    currentUrl = target
                                    return false
                                }
                                return true
                            }
                        }

                        webViewRef = this
                        loadUrl(initialUrl)
                    }
                }
            )

            // Floating Purple Import Action Bar at bottom of WebView
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                if (parsedEntity != null) {
                    val label = when (parsedEntity.first.name) {
                        "TRACK" -> "Import & Download Song"
                        "PLAYLIST" -> "Import & Download Playlist"
                        "ALBUM" -> "Import & Download Album"
                        else -> "Import Top Tracks"
                    }
                    Button(
                        onClick = { onImportSpotifyUrl(currentUrl) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = TextPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text(label, color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PurpleDeep.copy(alpha = 0.9f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Open any Spotify song, album, or playlist to import it directly into Audiofy",
                            style = MaterialTheme.typography.bodySmall,
                            color = PurpleBadgeText
                        )
                    }
                }
            }
        }
    }
}
