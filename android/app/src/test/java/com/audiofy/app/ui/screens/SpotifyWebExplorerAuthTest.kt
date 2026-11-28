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
}
