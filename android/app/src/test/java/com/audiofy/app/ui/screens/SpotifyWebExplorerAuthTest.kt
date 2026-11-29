package com.audiofy.app.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyWebExplorerAuthTest {

    @Test
    fun `hasSpotifyAuthCookie detects non-empty sp_dc session cookie`() {
        assertFalse(hasSpotifyAuthCookie(null))
        assertFalse(hasSpotifyAuthCookie(""))
        assertFalse(hasSpotifyAuthCookie("sp_t=anon123; sp_landing=https%3A%2F%2Fopen.spotify.com"))
        assertFalse(hasSpotifyAuthCookie("sp_dc=; sp_t=anon123"))

        assertTrue(hasSpotifyAuthCookie("sp_t=anon123; sp_dc=AQB_valid_session_token; sp_key=xyz"))
        assertTrue(hasSpotifyAuthCookie("sp_dc=AQB_only_cookie"))
    }

    @Test
    fun `bridge only trusts https spotify origins`() {
        assertTrue(isTrustedBridgeOrigin("https://open.spotify.com/collection/tracks"))
        assertTrue(isTrustedBridgeOrigin("https://accounts.spotify.com/en/login"))
        assertTrue(isTrustedBridgeOrigin("https://OPEN.SPOTIFY.COM/"))

        assertFalse(isTrustedBridgeOrigin(null))
        assertFalse(isTrustedBridgeOrigin(""))
        assertFalse(isTrustedBridgeOrigin("http://open.spotify.com/"))
        assertFalse(isTrustedBridgeOrigin("https://exportify.net/"))
        assertFalse(isTrustedBridgeOrigin("https://evil.com/?next=https://open.spotify.com"))
        assertFalse(isTrustedBridgeOrigin("https://open.spotify.com.evil.com/"))
        assertFalse(isTrustedBridgeOrigin("https://evilspotify.com/"))
        assertFalse(isTrustedBridgeOrigin("https://user@evil.com/open.spotify.com"))
        assertFalse(isTrustedBridgeOrigin("javascript:alert(1)"))
        assertFalse(isTrustedBridgeOrigin("file:///sdcard/x.html"))
    }

    @Test
    fun `liked tracks payload is size capped`() {
        assertTrue(isAcceptableLikedPayload("[]"))
        assertTrue(isAcceptableLikedPayload("[{\"id\":\"1\"}]"))
        assertFalse(isAcceptableLikedPayload(""))
        assertFalse(isAcceptableLikedPayload("{\"id\":1}"))
        assertFalse(isAcceptableLikedPayload("[" + "x".repeat(MAX_LIKED_PAYLOAD_CHARS) + "]"))
    }
}
