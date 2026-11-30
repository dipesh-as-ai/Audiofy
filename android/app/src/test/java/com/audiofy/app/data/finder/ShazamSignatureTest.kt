package com.audiofy.app.data.finder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32

class ShazamSignatureTest {

    /** Same integer-only clip as scratch make_sig_fixture.py (10 s at 16 kHz). */
    private fun syntheticPcm(n: Int): ShortArray {
        val out = ShortArray(n)
        var seed = 12345L
        for (i in 0 until n) {
            val saw = ((i * 7) % 160 - 80) * 60
            val square = if ((i / 9) % 2 == 0) 4000 else -4000
            val seg = i / 4000
            val period = 8 + (seg % 7) * 3
            val moving = if ((i / period) % 2 == 0) 3000 else -3000
            seed = (seed * 1103515245L + 12345L) and 0x7FFFFFFFL
            val noise = ((seed shr 16) % 2001).toInt() - 1000
            out[i] = (saw + square + moving + noise).coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    private fun fixture(): ByteArray {
        val hex = javaClass.classLoader!!.getResource("shazam/synthetic.sig.hex")!!.readText().trim()
        return ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    @Test
    fun `signature is byte-identical to shazamio's reference algorithm`() {
        val sig = ShazamSignature.fromPcm16kMono(syntheticPcm(16000 * 10))
        val expected = fixture()
        val actual = sig.toBinary()
        assertEquals(160_000, sig.numberSamples)
        assertEquals(10_000, sig.sampleMs)
        assertEquals("size", expected.size, actual.size)
        val firstDiff = expected.indices.firstOrNull { expected[it] != actual[it] }
        assertEquals("first differing byte", null, firstDiff)
    }

    @Test
    fun `header, crc and data uri are well formed`() {
        val sig = ShazamSignature.fromPcm16kMono(syntheticPcm(16000 * 3))
        val bin = sig.toBinary()
        val buf = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0xCAFE2580.toInt(), buf.getInt(0))
        assertEquals(bin.size - 48, buf.getInt(8))
        assertEquals(0x94119C00.toInt(), buf.getInt(12))
        assertEquals(3 shl 27, buf.getInt(28))
        val crc = CRC32().apply { update(bin, 8, bin.size - 8) }.value.toInt()
        assertEquals(crc, buf.getInt(4))
        assertTrue(sig.toUri().startsWith("data:audio/vnd.shazam.sig;base64,"))
        assertTrue(sig.peakCount > 0)
    }

    @Test
    fun `silence produces no peaks`() {
        val sig = ShazamSignature.fromPcm16kMono(ShortArray(16000 * 3))
        assertEquals(0, sig.peakCount)
    }
}
