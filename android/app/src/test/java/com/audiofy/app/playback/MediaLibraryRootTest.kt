package com.audiofy.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression for the production crash
 * `IllegalArgumentException: mediaMetadata must specify isBrowsable` thrown from
 * MediaBrowserService.onGetRoot whenever a system/legacy media browser (lock screen,
 * Bluetooth, Android Auto, MIUI media controls) connected to AudiofyMediaService.
 */
class MediaLibraryRootTest {

    @Test
    fun `library root item declares itself browsable and not playable`() {
        val root = buildLibraryRootItem()
        assertEquals(AudiofyMediaService.LIBRARY_ROOT_ID, root.mediaId)
        assertEquals(true, root.mediaMetadata.isBrowsable)
        assertEquals(false, root.mediaMetadata.isPlayable)
    }

    @Test
    fun `library root item carries a title for system browsers`() {
        val root = buildLibraryRootItem()
        assertTrue(root.mediaMetadata.title?.isNotBlank() == true)
        assertFalse(root.mediaId.isBlank())
    }
}
