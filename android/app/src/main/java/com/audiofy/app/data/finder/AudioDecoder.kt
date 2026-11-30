package com.audiofy.app.data.finder

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.nio.ByteOrder

/**
 * Decodes the audio track of any video or audio file (reel, Short, saved video) into
 * 16 kHz mono signed 16-bit PCM, which is what the fingerprint needs.
 */
object AudioDecoder {

    /** Decodes up to [maxSeconds] of audio starting at [startSeconds]. */
    fun decode16kMono(context: Context, uri: Uri, startSeconds: Double = 0.0, maxSeconds: Double = 60.0): ShortArray =
        MediaExtractor().runAndRelease { setDataSource(context, uri, null); decodeTrack(this, startSeconds, maxSeconds) }

    fun decode16kMono(file: File, startSeconds: Double = 0.0, maxSeconds: Double = 60.0): ShortArray =
        MediaExtractor().runAndRelease { setDataSource(file.absolutePath); decodeTrack(this, startSeconds, maxSeconds) }

    private inline fun <T> MediaExtractor.runAndRelease(block: MediaExtractor.() -> T): T =
        try { block() } finally { release() }

    private fun decodeTrack(extractor: MediaExtractor, startSeconds: Double, maxSeconds: Double): ShortArray {
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: throw IllegalArgumentException("This video has no sound track.")
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        if (startSeconds > 0) extractor.seekTo((startSeconds * 1_000_000).toLong(), MediaExtractor.SEEK_TO_CLOSEST_SYNC)

        var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()

        val mono = ShortArrayBuilder()
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        val maxMonoSamples = { (maxSeconds * sampleRate).toInt() }
        try {
            while (!outputDone && mono.size < maxMonoSamples()) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buffer = codec.getInputBuffer(inIndex)!!
                        val read = extractor.readSampleData(buffer, 0)
                        if (read < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val out = codec.outputFormat
                        sampleRate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    outIndex >= 0 -> {
                        val buffer = codec.getOutputBuffer(outIndex)!!.order(ByteOrder.LITTLE_ENDIAN)
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val shorts = buffer.asShortBuffer()
                        val frames = shorts.remaining() / channels
                        for (f in 0 until frames) {
                            var sum = 0
                            for (c in 0 until channels) sum += shorts.get(f * channels + c)
                            mono.add((sum / channels).toShort())
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
        }
        return resampleTo16k(mono.toArray(), sampleRate)
    }

    /** Downsample to 16 kHz by averaging the source samples each output sample covers (box low-pass). */
    fun resampleTo16k(input: ShortArray, fromRate: Int): ShortArray {
        if (fromRate == ShazamSignature.SAMPLE_RATE || input.isEmpty()) return input
        val ratio = fromRate.toDouble() / ShazamSignature.SAMPLE_RATE
        val outLen = (input.size / ratio).toInt()
        val window = ratio.toInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        for (i in 0 until outLen) {
            val pos = i * ratio
            val base = pos.toInt()
            // Average the source samples this output sample covers (anti-aliasing for e.g. 44.1/48 kHz)
            var sum = 0.0
            var count = 0
            for (k in 0 until window) {
                val idx = base + k
                if (idx < input.size) {
                    sum += input[idx]
                    count++
                }
            }
            val avg = if (count > 0) sum / count else 0.0
            out[i] = avg.toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    private class ShortArrayBuilder {
        private var data = ShortArray(1 shl 16)
        var size = 0
            private set

        fun add(v: Short) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = v
        }

        fun toArray(): ShortArray = data.copyOf(size)
    }
}
