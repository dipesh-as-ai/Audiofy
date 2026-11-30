package com.audiofy.app.data.finder

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin

/**
 * Audio fingerprint in Shazam's signature format.
 *
 * A faithful Kotlin port of the open SongRec / shazamio algorithm: 16 kHz mono PCM is cut into
 * 128-sample hops, each hop gets a Hanning-windowed 2048-point FFT, spectral peaks are spread and
 * picked across four frequency bands, and the peaks are packed into the binary signature that the
 * recognition service matches against its catalogue. Only this fingerprint (never the audio) is sent.
 */
class ShazamSignature private constructor(
    val numberSamples: Int,
    private val peaksByBand: Map<Int, List<Peak>>
) {
    data class Peak(val fftPassNumber: Int, val magnitude: Int, val correctedBin: Int)

    val sampleMs: Int get() = (numberSamples.toLong() * 1000 / SAMPLE_RATE).toInt()
    val peakCount: Int get() = peaksByBand.values.sumOf { it.size }

    fun toUri(): String = DATA_URI_PREFIX + Base64.getEncoder().encodeToString(toBinary())

    fun toBinary(): ByteArray {
        val contents = ByteArrayOutputStream()
        for (band in peaksByBand.keys.sorted()) {
            val peaks = ByteArrayOutputStream()
            var fftPass = 0
            for (peak in peaksByBand.getValue(band)) {
                if (peak.fftPassNumber - fftPass >= 255) {
                    peaks.write(0xFF)
                    peaks.write(le32(peak.fftPassNumber))
                    fftPass = peak.fftPassNumber
                }
                peaks.write(peak.fftPassNumber - fftPass)
                peaks.write(le16(peak.magnitude))
                peaks.write(le16(peak.correctedBin))
                fftPass = peak.fftPassNumber
            }
            val bytes = peaks.toByteArray()
            contents.write(le32(0x60030040 + band))
            contents.write(le32(bytes.size))
            contents.write(bytes)
            repeat((4 - bytes.size % 4) % 4) { contents.write(0) }
        }
        val body = contents.toByteArray()

        val header = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(0xCAFE2580.toInt()) // magic1
        header.putInt(0) // crc32, filled below
        header.putInt(body.size + 8) // size_minus_header
        header.putInt(0x94119C00.toInt()) // magic2
        repeat(3) { header.putInt(0) } // void1
        header.putInt(SAMPLE_RATE_ID_16000 shl 27)
        repeat(2) { header.putInt(0) } // void2
        header.putInt((numberSamples + SAMPLE_RATE * 0.24).toInt())
        header.putInt((15 shl 19) + 0x40000) // fixed_value

        val message = ByteArrayOutputStream()
        message.write(header.array())
        message.write(le32(0x40000000))
        message.write(le32(body.size + 8))
        message.write(body)
        val out = message.toByteArray()

        val crc = CRC32().apply { update(out, 8, out.size - 8) }.value.toInt()
        ByteBuffer.wrap(out, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc)
        return out
    }

    companion object {
        const val SAMPLE_RATE = 16000
        const val DATA_URI_PREFIX = "data:audio/vnd.shazam.sig;base64,"
        private const val SAMPLE_RATE_ID_16000 = 3
        private const val HEADER_SIZE = 48

        private fun le32(v: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
        private fun le16(v: Int) = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array()

        /** Fingerprints all of [samples] (signed 16-bit, 16 kHz, mono). Callers pass a ~10-12 s window. */
        fun fromPcm16kMono(samples: ShortArray): ShazamSignature = Generator().run(samples)
    }

    /** The streaming generator: ring buffers of samples, FFT outputs and spread FFT outputs. */
    private class Generator {
        private val samplesRing = DoubleArray(2048)
        private var samplesPos = 0

        private val fftOutputs = Array(256) { DoubleArray(1025) }
        private var fftPos = 0

        private val spread = Array(256) { DoubleArray(1025) }
        private var spreadPos = 0
        private var spreadWritten = 0

        private val peaks = sortedMapOf<Int, MutableList<Peak>>()
        private var numberSamples = 0

        private val re = DoubleArray(2048)
        private val im = DoubleArray(2048)

        fun run(samples: ShortArray): ShazamSignature {
            var offset = 0
            while (samples.size - offset >= 128) {
                numberSamples += 128
                doFft(samples, offset)
                doPeakSpreading()
                if (spreadWritten >= 46) doPeakRecognition()
                offset += 128
            }
            return ShazamSignature(numberSamples, peaks)
        }

        private fun doFft(samples: ShortArray, offset: Int) {
            for (i in 0 until 128) samplesRing[samplesPos + i] = samples[offset + i].toDouble()
            samplesPos = (samplesPos + 128) % 2048

            // Oldest sample first, windowed with numpy's hanning(2050)[1:-1]
            for (i in 0 until 2048) {
                re[i] = samplesRing[(samplesPos + i) % 2048] * HANNING[i]
                im[i] = 0.0
            }
            fft(re, im)
            val out = fftOutputs[fftPos]
            for (k in 0..1024) {
                out[k] = max((re[k] * re[k] + im[k] * im[k]) / (1 shl 17), 0.0000000001)
            }
            fftPos = (fftPos + 1) % 256
        }

        private fun doPeakSpreading() {
            val last = fftOutputs[(fftPos - 1 + 256) % 256]
            val spreadLast = DoubleArray(1025)
            for (i in 0 until 1022) spreadLast[i] = max(last[i], max(last[i + 1], last[i + 2]))
            for (i in 1022 until 1025) spreadLast[i] = last[i]

            val i1 = (spreadPos - 1 + 256) % 256
            val i2 = (spreadPos - 3 + 256) % 256
            val i3 = (spreadPos - 6 + 256) % 256
            val a = spread[i1]
            val b = spread[i2]
            val c = spread[i3]
            for (k in 0 until 1025) {
                val t1 = max(spreadLast[k], a[k])
                val t2 = max(t1, b[k])
                val t3 = max(t2, c[k])
                a[k] = t1
                b[k] = t2
                c[k] = t3
            }
            spread[spreadPos] = spreadLast
            spreadPos = (spreadPos + 1) % 256
            spreadWritten++
        }

        private fun doPeakRecognition() {
            val fft46 = fftOutputs[(fftPos - 46 + 256) % 256]
            val spread49 = spread[(spreadPos - 49 + 256) % 256]

            for (bin in 10 until 1015) {
                val v = fft46[bin]
                if (v < 1.0 / 64 || v < spread49[bin - 1]) continue

                var maxNeighbor = 0.0
                for (off in FREQ_NEIGHBORS) maxNeighbor = max(spread49[bin + off], maxNeighbor)
                if (v <= maxNeighbor) continue

                var maxOther = maxNeighbor
                for (off in TIME_NEIGHBORS) {
                    maxOther = max(spread[((spreadPos + off) % 256 + 256) % 256][bin - 1], maxOther)
                }
                if (v <= maxOther) continue

                val fftNumber = spreadWritten - 46
                val mag = ln(max(1.0 / 64, v)) * 1477.3 + 6144
                val before = ln(max(1.0 / 64, fft46[bin - 1])) * 1477.3 + 6144
                val after = ln(max(1.0 / 64, fft46[bin + 1])) * 1477.3 + 6144
                val variation1 = mag * 2 - before - after
                if (variation1 <= 0) continue
                val variation2 = (after - before) * 32 / variation1
                val corrected = bin * 64 + variation2
                val hz = corrected * (16000.0 / 2 / 1024 / 64)

                val band = when {
                    hz > 250 && hz < 520 -> 0
                    hz > 520 && hz < 1450 -> 1
                    hz > 1450 && hz < 3500 -> 2
                    hz > 3500 && hz < 5500 -> 3
                    else -> continue
                }
                peaks.getOrPut(band) { mutableListOf() } += Peak(fftNumber, mag.toInt(), corrected.toInt())
            }
        }

        /** In-place iterative radix-2 FFT (n = 2048). */
        private fun fft(re: DoubleArray, im: DoubleArray) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                if (i < j) {
                    var t = re[i]; re[i] = re[j]; re[j] = t
                    t = im[i]; im[i] = im[j]; im[j] = t
                }
            }
            var len = 2
            while (len <= n) {
                val half = len / 2
                val tableStep = n / len
                for (start in 0 until n step len) {
                    for (k in 0 until half) {
                        val wr = COS_TABLE[k * tableStep]
                        val wi = -SIN_TABLE[k * tableStep]
                        val ur = re[start + k]
                        val ui = im[start + k]
                        val xr = re[start + k + half]
                        val xi = im[start + k + half]
                        val vr = xr * wr - xi * wi
                        val vi = xr * wi + xi * wr
                        re[start + k] = ur + vr
                        im[start + k] = ui + vi
                        re[start + k + half] = ur - vr
                        im[start + k + half] = ui - vi
                    }
                }
                len = len shl 1
            }
        }

        companion object {
            /** numpy.hanning(2050)[1:-1] */
            val HANNING = DoubleArray(2048) { i -> 0.5 - 0.5 * cos(2.0 * PI * (i + 1) / 2049) }
            val COS_TABLE = DoubleArray(1024) { cos(2.0 * PI * it / 2048) }
            val SIN_TABLE = DoubleArray(1024) { sin(2.0 * PI * it / 2048) }
            val FREQ_NEIGHBORS = intArrayOf(-10, -7, -4, -3, 1, 2, 5, 8)
            val TIME_NEIGHBORS = intArrayOf(-53, -45, 165, 172, 179, 186, 193, 200, 214, 221, 228, 235, 242, 249)
        }
    }
}
