package com.audiofy.app.data.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrunePolicyTest {

    @Test
    fun `an untrusted scan never forgets anything`() {
        assertFalse(PrunePolicy.canPrune(hasPermission = false, storageMounted = true, queryRows = 50, knownLocalTracks = 50))
        assertFalse(PrunePolicy.canPrune(hasPermission = true, storageMounted = false, queryRows = 50, knownLocalTracks = 50))
        assertFalse(PrunePolicy.canPrune(hasPermission = true, storageMounted = true, queryRows = -1, knownLocalTracks = 50))
        // Zero songs while the library has on-device songs looks like lost access, not an empty phone
        assertFalse(PrunePolicy.canPrune(hasPermission = true, storageMounted = true, queryRows = 0, knownLocalTracks = 12))
        assertTrue(PrunePolicy.canPrune(hasPermission = true, storageMounted = true, queryRows = 0, knownLocalTracks = 0))
        assertTrue(PrunePolicy.canPrune(hasPermission = true, storageMounted = true, queryRows = 40, knownLocalTracks = 50))
    }

    @Test
    fun `a track is forgotten only after being missing three scans in a row`() {
        var strikes = emptyMap<String, Int>()
        repeat(2) {
            val d = PrunePolicy.decide(setOf("a"), strikes, canPrune = true)
            assertTrue(d.delete.isEmpty())
            strikes = d.strikes
        }
        val third = PrunePolicy.decide(setOf("a"), strikes, canPrune = true)
        assertEquals(setOf("a"), third.delete)
        assertTrue(third.strikes.isEmpty())
    }

    @Test
    fun `a track that comes back starts over, an untrusted scan keeps the count`() {
        val two = mapOf("a" to 2, "b" to 1)
        val back = PrunePolicy.decide(setOf("b"), two, canPrune = true)
        assertEquals(mapOf("b" to 2), back.strikes)
        assertTrue(back.delete.isEmpty())
        val untrusted = PrunePolicy.decide(setOf("a", "b"), two, canPrune = false)
        assertTrue(untrusted.delete.isEmpty())
        assertEquals(two, untrusted.strikes)
    }
}
