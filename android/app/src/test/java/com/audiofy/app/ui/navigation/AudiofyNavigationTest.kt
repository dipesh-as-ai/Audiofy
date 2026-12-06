package com.audiofy.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiofyNavigationTest {

    @Test
    fun `tab history maintains unique order and always returns to Home`() {
        val stack = TabHistoryStack()
        assertEquals(BottomTab.HOME, stack.currentTab)
        assertFalse(stack.hasPreviousTab)

        stack.select(BottomTab.EXPLORE)
        stack.select(BottomTab.LIBRARY)
        assertEquals(BottomTab.LIBRARY, stack.currentTab)
        assertTrue(stack.hasPreviousTab)

        // Revisiting Explore promotes it without duplicating history entries
        stack.select(BottomTab.EXPLORE)
        assertEquals(listOf(BottomTab.HOME, BottomTab.LIBRARY, BottomTab.EXPLORE), stack.history.toList())

        assertEquals(BottomTab.LIBRARY, stack.popTab())
        assertEquals(BottomTab.HOME, stack.popTab())
        assertNull(stack.popTab())
        assertFalse(stack.hasPreviousTab)
    }

    @Test
    fun `selecting Home clears intermediate tab history`() {
        val stack = TabHistoryStack()
        stack.select(BottomTab.SEARCH)
        stack.select(BottomTab.LIBRARY)
        stack.select(BottomTab.HOME)

        assertEquals(listOf(BottomTab.HOME), stack.history.toList())
        assertFalse(stack.hasPreviousTab)
    }

    @Test
    fun `explore view-all pages survive save and restore`() {
        val dest = AppDestination.ExploreRow("cat_HINDI", "Hindi for you | & more")
        assertEquals(dest, AppDestination.fromToken(dest.toToken()))
    }

    @Test
    fun `route argument encoding and decoding preserves special characters`() {
        val raw = "Rock & Roll / Hits (2026)"
        val encoded = NavRoutes.playlist(raw)
        val arg = encoded.substringAfter("playlist/")
        assertEquals(raw, NavRoutes.decode(arg))
    }

    @Test
    fun `multi-tab switching preserves independent stacks and never drops Search root`() {
        val navState = AudiofyNavState()
        assertEquals(AppDestination.TabRoot(BottomTab.HOME), navState.currentDestination)

        // Push a playlist inside Home
        navState.navigateInActiveTab(AppDestination.PlaylistDetail("pl_1"))
        assertTrue(navState.activeTabHasNestedStack)

        // Switch across Explore -> Library -> Search
        navState.selectTab(BottomTab.EXPLORE)
        navState.selectTab(BottomTab.LIBRARY)
        navState.navigateInActiveTab(AppDestination.CollectionDetail("artist", "The Weeknd", "The Weeknd"))
        navState.selectTab(BottomTab.SEARCH)

        // Search must always show its root destination cleanly
        assertEquals(BottomTab.SEARCH, navState.selectedTab)
        assertEquals(AppDestination.TabRoot(BottomTab.SEARCH), navState.currentDestination)
        assertFalse(navState.activeTabHasNestedStack)

        // State save/restore retains all stacks cleanly
        val restored = AudiofyNavState.restoreFromState(navState.serializeState())
        assertEquals(BottomTab.SEARCH, restored.selectedTab)
        assertEquals(AppDestination.TabRoot(BottomTab.SEARCH), restored.currentDestination)

        // Back unwinds Library -> collection pop -> Library root -> Explore -> Home playlist -> Home root
        assertTrue(restored.handleSystemBack())
        assertEquals(BottomTab.LIBRARY, restored.selectedTab)
        assertTrue(restored.activeTabHasNestedStack)
        assertTrue(restored.handleSystemBack())
        assertFalse(restored.activeTabHasNestedStack)
    }

    @Test
    fun `library tab keeps its own stack and survives save-restore`() {
        val navState = AudiofyNavState()
        navState.selectTab(BottomTab.LIBRARY)
        navState.navigateInActiveTab(AppDestination.PlaylistDetail("pl_42"))

        val restored = AudiofyNavState.restoreFromState(navState.serializeState())
        assertEquals(BottomTab.LIBRARY, restored.selectedTab)
        assertEquals(AppDestination.PlaylistDetail("pl_42"), restored.currentDestination)
        assertTrue(restored.handleSystemBack())
        assertEquals(AppDestination.TabRoot(BottomTab.LIBRARY), restored.currentDestination)
    }

    @Test
    fun `state saved while the old playlists tab existed still restores`() {
        val legacy = listOf(
            "tabs:HOME,PLAYLISTS",
            "stack:HOME:root|HOME",
            "stack:PLAYLISTS:root|PLAYLISTS;playlist|pl_1",
            "stack:LIBRARY:root|LIBRARY"
        )
        val restored = AudiofyNavState.restoreFromState(legacy)
        assertEquals(BottomTab.HOME, restored.selectedTab)
        assertEquals(listOf(AppDestination.TabRoot(BottomTab.LIBRARY)), restored.stackFor(BottomTab.LIBRARY))
    }
}
