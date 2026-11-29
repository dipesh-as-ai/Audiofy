package com.audiofy.app.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.audiofy.app.data.importer.SpotifyEmbedClient
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.ObsidianSurfaceElevated
import com.audiofy.app.ui.theme.PurpleBadgeText
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.StatusError
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary

private const val SPOTIFY_HOME_URL = "https://open.spotify.com/"
private const val SPOTIFY_LIKED_SONGS_URL = "https://open.spotify.com/collection/tracks"
private const val SPOTIFY_LOGIN_FOR_LIKED_URL =
    "https://accounts.spotify.com/en/login?continue=https%3A%2F%2Fopen.spotify.com%2Fcollection%2Ftracks"
private const val EXPORTIFY_URL = "https://exportify.net/"

internal fun hasSpotifyAuthCookie(cookieHeader: String?): Boolean {
    if (cookieHeader.isNullOrBlank()) return false
    return cookieHeader.split(';').any { part ->
        val trimmed = part.trim()
        trimmed.startsWith("sp_dc=", ignoreCase = true) &&
            trimmed.substringAfter('=', "").trim().isNotEmpty()
    }
}

/** Upper bound for the liked-songs JSON handed over the JS bridge (~50k tracks). */
internal const val MAX_LIKED_PAYLOAD_CHARS = 8_000_000

/**
 * The `AudiofyBridge` JS interface is injected into every page this WebView loads (including
 * exportify.net and any link a user follows), so each bridge call is only honoured while the
 * main frame is an https *.spotify.com page.
 */
internal fun isTrustedBridgeOrigin(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    if (uri.rawUserInfo != null) return false
    val host = uri.host?.lowercase() ?: return false
    return host == "spotify.com" || host.endsWith(".spotify.com")
}

internal fun isAcceptableLikedPayload(json: String): Boolean {
    if (json.length > MAX_LIKED_PAYLOAD_CHARS) return false
    val trimmed = json.trim()
    return trimmed.startsWith("[") && trimmed.endsWith("]")
}

private fun hasAnySpotifySessionCookie(): Boolean {
    val cm = CookieManager.getInstance()
    return hasSpotifyAuthCookie(cm.getCookie(SPOTIFY_HOME_URL)) ||
        hasSpotifyAuthCookie(cm.getCookie("https://accounts.spotify.com"))
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SpotifyWebExplorerOverlay(
    initialUrl: String,
    onClose: () -> Unit,
    onImportSpotifyUrl: (String) -> Unit,
    onImportLikedTracksJson: (String) -> Unit,
    onPickLikedExportFile: () -> Unit
) {
    val context = LocalContext.current
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var userPinnedMobile by remember { mutableStateOf(false) }
    var desktopMode by remember {
        mutableStateOf(!initialUrl.contains("accounts.spotify.com", ignoreCase = true))
    }
    var isLoggedIn by remember { mutableStateOf(hasAnySpotifySessionCookie()) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var playbackBlocked by remember { mutableStateOf(false) }
    var isExtractingLiked by remember { mutableStateOf(false) }
    var capturedLikedCount by remember { mutableIntStateOf(0) }

    fun logoutAndResetSession(targetUrl: String = SPOTIFY_HOME_URL) {
        isLoggedIn = false
        isExtractingLiked = false
        capturedLikedCount = 0
        playbackBlocked = false
        pageError = null
        val cm = CookieManager.getInstance()
        cm.removeAllCookies {
            cm.flush()
            WebStorage.getInstance().deleteAllData()
            webViewRef?.let { wv ->
                wv.evaluateJavascript("window.__audiofyBearerToken = null;", null)
                wv.clearCache(true)
                wv.clearHistory()
                currentUrl = targetUrl
                wv.loadUrl(targetUrl)
            }
        }
    }

    val mobileUserAgent = remember(context) {
        runCatching {
            WebSettings.getDefaultUserAgent(context)
                .replace("; wv)", ")")
                .replace("; wv", "")
        }.getOrElse {
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
        }
    }

    // Match the exact Chromium version installed on the device so Spotify Web Player accepts Desktop UA
    val desktopUserAgent = remember(mobileUserAgent) {
        val chromeMatch = Regex("""Chrome/([0-9.]+)""").find(mobileUserAgent)?.groupValues?.getOrNull(1)
            ?: "130.0.0.0"
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeMatch Safari/537.36"
    }

    val parsedEntity = remember(currentUrl) {
        SpotifyEmbedClient.parseSpotifyUrl(currentUrl)
    }
    val isLikedSongsPage = remember(currentUrl) {
        currentUrl.contains("open.spotify.com/collection/tracks", ignoreCase = true)
    }
    val isAccountsLoginPage = remember(currentUrl) {
        currentUrl.contains("accounts.spotify.com", ignoreCase = true)
    }

    // Tracks SPA route transitions, Spotify Web Player auth state, and "Playback disabled" gate
    val urlObserverJs = remember {
        """
        (function() {
            function reportDomAuthState() {
                if (!window.AudiofyBridge || location.hostname.indexOf('open.spotify.com') === -1) return;
                var hasUserWidget = Boolean(
                    document.querySelector('[data-testid="user-widget-link"], [data-testid="user-widget-name"], button[data-testid="user-widget-link"], button[data-testid="user-widget-dropdown-menu"]')
                );
                var hasLoginBtn = Boolean(
                    document.querySelector('[data-testid="login-button"], [data-testid="signup-button"], button[data-testid="login-button"]')
                );
                var hasLikedLink = Boolean(document.querySelector('a[href*="/collection/tracks"]'));
                if (hasUserWidget || (hasLikedLink && !hasLoginBtn)) {
                    window.AudiofyBridge.onAuthStateChanged(true);
                } else if (hasLoginBtn) {
                    window.AudiofyBridge.onAuthStateChanged(false);
                }
            }
            if (!window.__audiofyHooked) {
                window.__audiofyHooked = true;
                var last = location.href;
                setInterval(function() {
                    if (location.href !== last) {
                        last = location.href;
                        if (window.AudiofyBridge) {
                            window.AudiofyBridge.onUrlChanged(last);
                        }
                    }
                    reportDomAuthState();
                }, 450);
            }
            reportDomAuthState();
            setTimeout(reportDomAuthState, 900);
            if (location.hostname.indexOf('open.spotify.com') !== -1) {
                setTimeout(function() {
                    var txt = (document.body && document.body.innerText) || '';
                    if (txt.indexOf('Playback disabled') !== -1 || txt.indexOf('block protected content') !== -1) {
                        if (window.AudiofyBridge) {
                            window.AudiofyBridge.onPlaybackBlockedDetected();
                        }
                    }
                }, 1300);
            }
        })();
        """.trimIndent()
    }

    // Passively captures Spotify Web Player's active bearer token on open.spotify.com
    val openSpotifyTokenHookJs = remember {
        """
        (function() {
            if (window.__audiofyFetchHooked) return;
            window.__audiofyFetchHooked = true;
            var origFetch = window.fetch;
            if (typeof origFetch === 'function') {
                window.fetch = function(input, init) {
                    try {
                        var hdrs = (init && init.headers) || (input && input.headers);
                        var auth = '';
                        if (hdrs) {
                            if (typeof hdrs.get === 'function') {
                                auth = hdrs.get('authorization') || hdrs.get('Authorization') || '';
                            } else {
                                auth = hdrs.authorization || hdrs.Authorization || '';
                            }
                        }
                        if (auth && auth.toLowerCase().indexOf('bearer ') === 0) {
                            window.__audiofyBearerToken = auth.slice(7).trim();
                        }
                    } catch (e) {}
                    return origFetch.apply(this, arguments);
                };
            }
        })();
        """.trimIndent()
    }

    val extractLikedSongsJs = remember {
        """
        (async function() {
            if (window.__audiofyExtracting) return;
            window.__audiofyExtracting = true;
            window.__audiofyStopLiked = false;
            var collected = new Map();

            function reportProgress() {
                if (window.AudiofyBridge) {
                    window.AudiofyBridge.onLikedProgress(collected.size);
                }
            }

            function finishExtraction() {
                window.__audiofyExtracting = false;
                var list = Array.from(collected.values());
                if (window.AudiofyBridge) {
                    window.AudiofyBridge.onLikedComplete(JSON.stringify(list));
                }
            }

            function parseDurationMs(str) {
                if (!str) return 0;
                var parts = str.trim().split(':');
                if (parts.length === 2) {
                    return ((parseInt(parts[0], 10) || 0) * 60 + (parseInt(parts[1], 10) || 0)) * 1000;
                }
                if (parts.length === 3) {
                    return ((parseInt(parts[0], 10) || 0) * 3600 + (parseInt(parts[1], 10) || 0) * 60 + (parseInt(parts[2], 10) || 0)) * 1000;
                }
                return 0;
            }

            // Fast path: reuse Spotify Web Player's captured Authorization bearer token if present
            try {
                var token = window.__audiofyBearerToken;
                if (token) {
                    var nextUrl = 'https://api.spotify.com/v1/me/tracks?limit=50&offset=0';
                    while (nextUrl && !window.__audiofyStopLiked) {
                        var apiResp = await fetch(nextUrl, { headers: { 'Authorization': 'Bearer ' + token } });
                        if (!apiResp.ok) break;
                        var page = await apiResp.json();
                        var items = (page && page.items) || [];
                        for (var i = 0; i < items.length; i++) {
                            var tr = items[i] && items[i].track;
                            if (!tr || !tr.id || !tr.name) continue;
                            var artists = (tr.artists || []).map(function(a) { return a.name; }).filter(Boolean).join(', ');
                            var imgs = (tr.album && tr.album.images) || [];
                            var cover = imgs.length > 0 ? imgs[0].url : '';
                            collected.set(tr.id, {
                                id: tr.id,
                                title: tr.name,
                                artist: artists || 'Unknown Artist',
                                durationMs: tr.duration_ms || 0,
                                coverUrl: cover
                            });
                        }
                        reportProgress();
                        nextUrl = page.next;
                    }
                    if (collected.size > 0) {
                        finishExtraction();
                        return;
                    }
                }
            } catch (e) {}

            // Fallback path: auto-scroll and scrape desktop [data-testid="tracklist-row"] or mobile track rows
            function scrapeVisibleRows() {
                var desktopRows = document.querySelectorAll('[data-testid="tracklist-row"]');
                desktopRows.forEach(function(row) {
                    var link = row.querySelector('a[href*="/track/"]');
                    if (!link) return;
                    var href = link.getAttribute('href') || '';
                    var m = href.match(/\/track\/([a-zA-Z0-9]+)/);
                    if (!m) return;
                    var id = m[1];
                    var title = (link.textContent || '').trim();
                    if (!title) return;
                    var artistLinks = row.querySelectorAll('a[href*="/artist/"]');
                    var artists = [];
                    artistLinks.forEach(function(a) {
                        var t = (a.textContent || '').trim();
                        if (t && artists.indexOf(t) === -1) artists.push(t);
                    });
                    var img = row.querySelector('img');
                    var cover = img ? (img.getAttribute('src') || '') : '';
                    var durEl = row.querySelector('[data-testid="tracklist-row-duration"], div[aria-colindex="5"], div[aria-colindex="4"]');
                    var durMs = durEl ? parseDurationMs(durEl.textContent) : 0;
                    collected.set(id, {
                        id: id,
                        title: title,
                        artist: artists.join(', ') || 'Unknown Artist',
                        durationMs: durMs,
                        coverUrl: cover
                    });
                });

                if (desktopRows.length === 0) {
                    var trackLinks = document.querySelectorAll('a[href*="/track/"]');
                    trackLinks.forEach(function(link) {
                        var href = link.getAttribute('href') || '';
                        var m = href.match(/\/track\/([a-zA-Z0-9]+)/);
                        if (!m) return;
                        var id = m[1];
                        var title = (link.textContent || '').trim();
                        if (!title) return;
                        var container = link.closest('[role="row"], li, div');
                        for (var up = 0; up < 3 && container && !container.querySelector('a[href*="/artist/"], img'); up++) {
                            container = container.parentElement;
                        }
                        var artists = [];
                        if (container) {
                            container.querySelectorAll('a[href*="/artist/"]').forEach(function(a) {
                                var t = (a.textContent || '').trim();
                                if (t && artists.indexOf(t) === -1) artists.push(t);
                            });
                        }
                        var img = container ? container.querySelector('img') : null;
                        var cover = img ? (img.getAttribute('src') || '') : '';
                        collected.set(id, {
                            id: id,
                            title: title,
                            artist: artists.join(', ') || 'Unknown Artist',
                            durationMs: 0,
                            coverUrl: cover
                        });
                    });
                }
                reportProgress();
            }

            function findScrollContainer() {
                var list = document.querySelector('[data-testid="playlist-tracklist"], main');
                var el = list;
                while (el && el !== document.body) {
                    var st = window.getComputedStyle(el);
                    if ((st.overflowY === 'auto' || st.overflowY === 'scroll') && el.scrollHeight > el.clientHeight + 50) {
                        return el;
                    }
                    el = el.parentElement;
                }
                return document.scrollingElement || document.documentElement;
            }

            var scroller = findScrollContainer();
            var unchangedTicks = 0;
            var prevCount = -1;
            for (var step = 0; step < 220 && !window.__audiofyStopLiked; step++) {
                scrapeVisibleRows();
                if (collected.size === prevCount) {
                    unchangedTicks++;
                } else {
                    unchangedTicks = 0;
                    prevCount = collected.size;
                }
                var atBottom = scroller.scrollTop + scroller.clientHeight >= scroller.scrollHeight - 20;
                if (atBottom && unchangedTicks >= 3) break;
                scroller.scrollBy(0, Math.max(scroller.clientHeight * 0.75, 450));
                await new Promise(function(r) { setTimeout(r, 380); });
            }
            scrapeVisibleRows();
            finishExtraction();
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
            .imePadding()
    ) {
        // Top Browser Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianSurface)
                .padding(horizontal = 4.dp, vertical = 6.dp),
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
            IconButton(onClick = {
                val nextDesktop = !desktopMode
                desktopMode = nextDesktop
                userPinnedMobile = !nextDesktop
                playbackBlocked = false
                webViewRef?.let { wv ->
                    wv.settings.userAgentString = if (nextDesktop) desktopUserAgent else mobileUserAgent
                    wv.reload()
                }
            }) {
                Icon(
                    imageVector = if (desktopMode) Icons.Rounded.PhoneAndroid else Icons.Rounded.DesktopWindows,
                    contentDescription = if (desktopMode) "Switch to Mobile View" else "Switch to Desktop View",
                    tint = PurpleSoft
                )
            }
            IconButton(onClick = {
                logoutAndResetSession(initialUrl)
            }) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Reset Cookies", tint = TextSecondary)
            }
            IconButton(onClick = {
                pageError = null
                playbackBlocked = false
                webViewRef?.reload()
            }) {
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

        // Main WebView Container
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(AndroidColor.parseColor("#121212"))

                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                            textZoom = 100
                            javaScriptCanOpenWindowsAutomatically = true
                            setSupportMultipleWindows(true)
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            mediaPlaybackRequiresUserGesture = false
                            userAgentString = if (desktopMode) desktopUserAgent else mobileUserAgent
                        }

                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onUrlChanged(url: String) {
                                    post {
                                        if (!isTrustedBridgeOrigin(this@apply.url)) return@post
                                        currentUrl = url
                                        if (hasAnySpotifySessionCookie()) {
                                            isLoggedIn = true
                                        }
                                    }
                                }

                                @JavascriptInterface
                                fun onAuthStateChanged(loggedIn: Boolean) {
                                    post {
                                        if (!isTrustedBridgeOrigin(this@apply.url)) return@post
                                        isLoggedIn = loggedIn
                                    }
                                }

                                @JavascriptInterface
                                fun onPlaybackBlockedDetected() {
                                    post {
                                        if (!isTrustedBridgeOrigin(this@apply.url)) return@post
                                        // If Spotify rejected mobile UA after login, auto-retry once with Desktop UA
                                        if (!desktopMode && !userPinnedMobile) {
                                            desktopMode = true
                                            settings.userAgentString = desktopUserAgent
                                            reload()
                                        } else {
                                            playbackBlocked = true
                                        }
                                    }
                                }

                                @JavascriptInterface
                                fun onLikedProgress(count: Int) {
                                    post {
                                        if (!isTrustedBridgeOrigin(this@apply.url)) return@post
                                        capturedLikedCount = count
                                    }
                                }

                                @JavascriptInterface
                                fun onLikedComplete(jsonArray: String) {
                                    post {
                                        if (!isTrustedBridgeOrigin(this@apply.url)) return@post
                                        isExtractingLiked = false
                                        if (!isAcceptableLikedPayload(jsonArray)) {
                                            pageError = "Liked Songs data was too large or malformed."
                                            return@post
                                        }
                                        CookieManager.getInstance().flush()
                                        onImportLikedTracksJson(jsonArray)
                                    }
                                }
                            },
                            "AudiofyBridge"
                        )

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }

                            // Grant Widevine / EME protected media permission so Spotify Web Player does not block content
                            override fun onPermissionRequest(request: PermissionRequest?) {
                                val req = request ?: return
                                val allowed = req.resources?.filter {
                                    it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                                }.orEmpty()
                                if (allowed.isNotEmpty()) {
                                    req.grant(allowed.toTypedArray())
                                } else {
                                    req.deny()
                                }
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                val parentView = view ?: return false
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                val tempPopup = WebView(parentView.context).apply {
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            popupView: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val popupUrl = request?.url?.toString().orEmpty()
                                            if (popupUrl.startsWith("http://") || popupUrl.startsWith("https://")) {
                                                parentView.loadUrl(popupUrl)
                                            }
                                            popupView?.destroy()
                                            return true
                                        }
                                    }
                                }
                                transport.webView = tempPopup
                                resultMsg.sendToTarget()
                                return true
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                pageError = null
                                playbackBlocked = false
                                if (!url.isNullOrBlank()) currentUrl = url
                                isLoggedIn = hasAnySpotifySessionCookie()
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                                CookieManager.getInstance().flush()
                                isLoggedIn = hasAnySpotifySessionCookie()
                                view?.evaluateJavascript(urlObserverJs, null)
                                if (url?.contains("open.spotify.com", ignoreCase = true) == true) {
                                    view?.evaluateJavascript(openSpotifyTokenHookJs, null)
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    pageError = error?.description?.toString()?.takeIf { it.isNotBlank() }
                                        ?: "Failed to load Spotify page."
                                }
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                // Ignore subframes (reCAPTCHA, OneTrust cookie iframes, telemetry)
                                if (request?.isForMainFrame == false) {
                                    return false
                                }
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
                                    // Keep accounts.spotify.com mobile-sized for login, open.spotify.com desktop-compatible
                                    val isLoginTarget = target.contains("accounts.spotify.com", ignoreCase = true)
                                    val desiredDesktop = !isLoginTarget && !userPinnedMobile
                                    if (desktopMode != desiredDesktop) {
                                        desktopMode = desiredDesktop
                                        view?.settings?.userAgentString = if (desiredDesktop) desktopUserAgent else mobileUserAgent
                                        currentUrl = target
                                        view?.loadUrl(target)
                                        return true
                                    }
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

            if (playbackBlocked) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(20.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ObsidianSurfaceElevated)
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Spotify Blocked In-App WebView Playback",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Spotify requires full Chrome Widevine DRM after login on some devices. Use Exportify in your real Chrome browser to download your Liked Songs CSV in seconds, then tap Import CSV/JSON.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(EXPORTIFY_URL)))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = TextPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Open Exportify in Chrome", color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPickLikedExportFile,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.6f))
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = PurpleSoft, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Import CSV", color = PurpleBadgeText)
                        }
                        OutlinedButton(
                            onClick = {
                                playbackBlocked = false
                                desktopMode = !desktopMode
                                webViewRef?.let { wv ->
                                    wv.settings.userAgentString = if (desktopMode) desktopUserAgent else mobileUserAgent
                                    wv.reload()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Retry Web", color = PurpleSoft)
                        }
                    }
                }
            } else if (pageError != null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianSurfaceElevated)
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = pageError.orEmpty(),
                        color = StatusError,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            pageError = null
                            webViewRef?.reload()
                        }) {
                            Text("Retry", color = PurpleSoft)
                        }
                        Button(
                            onClick = {
                                logoutAndResetSession(SPOTIFY_LOGIN_FOR_LIKED_URL)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                        ) {
                            Text("Reset & Login", color = TextPrimary)
                        }
                    }
                }
            }
        }

        // Unobstructed Bottom Action Bar below the WebView
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianSurface)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            when {
                isLikedSongsPage -> {
                    if (isExtractingLiked) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(PurpleDeep)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = PurpleGlow,
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Capturing Liked Songs ($capturedLikedCount)...",
                                color = TextPrimary,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    webViewRef?.evaluateJavascript("window.__audiofyStopLiked = true;", null)
                                }
                            ) {
                                Text("Finish", color = PurpleBadgeText, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else if (isLoggedIn) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { logoutAndResetSession(SPOTIFY_HOME_URL) },
                                border = BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.55f))
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = PurpleSoft, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Log out", color = PurpleBadgeText)
                            }
                            Button(
                                onClick = {
                                    capturedLikedCount = 0
                                    isExtractingLiked = true
                                    webViewRef?.evaluateJavascript(extractLikedSongsJs, null)
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                            ) {
                                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = TextPrimary)
                                Spacer(Modifier.width(6.dp))
                                Text("Extract Liked Songs", color = TextPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Sign in to load your Liked Songs",
                                style = MaterialTheme.typography.bodySmall,
                                color = PurpleBadgeText,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { webViewRef?.loadUrl(SPOTIFY_LOGIN_FOR_LIKED_URL) },
                                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Log in", color = TextPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                parsedEntity != null -> {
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
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = TextPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text(label, color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                }

                isAccountsLoginPage -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sign in with email/username. After login you will open Liked Songs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PurpleBadgeText,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { webViewRef?.reload() }) {
                            Text("Reload", color = PurpleGlow)
                        }
                    }
                }

                else -> {
                    if (isLoggedIn) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Signed in • Open Liked Songs or any playlist",
                                style = MaterialTheme.typography.bodySmall,
                                color = PurpleBadgeText,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    currentUrl = SPOTIFY_LIKED_SONGS_URL
                                    webViewRef?.loadUrl(SPOTIFY_LIKED_SONGS_URL)
                                },
                                border = BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.55f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = PurpleGlow, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Liked Songs", color = PurpleBadgeText)
                            }
                            OutlinedButton(
                                onClick = { logoutAndResetSession(SPOTIFY_HOME_URL) },
                                border = BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.55f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = PurpleSoft, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Log out", color = PurpleBadgeText)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Sign in for Liked Songs or open any playlist",
                                style = MaterialTheme.typography.bodySmall,
                                color = PurpleBadgeText,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { webViewRef?.loadUrl(SPOTIFY_LOGIN_FOR_LIKED_URL) },
                                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Log in", color = TextPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
