package io.github.tra1c0.groupcounter

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.IOException
import java.nio.ByteOrder

/**
 * Decodes a whole audio file to 16-bit PCM (mono or stereo) with the platform codecs.
 * The result is the one timeline for playback, analysis and export: every time in the app
 * is milliseconds from the first decoded sample.
 */
object AudioDecoder {
    const val MAX_MINUTES = 15

    /** [pcm] may be longer than needed; only the first [samples] values are audio. */
    class Decoded(val pcm: ShortArray, val samples: Int, val channels: Int, val sampleRate: Int) {
        val frames get() = samples / channels
        val durationMs get() = (frames * 1000L / sampleRate).toInt()

        fun mono(): FloatArray {
            val out = FloatArray(frames)
            val scale = 1f / (channels * 32768f)
            for (f in out.indices) {
                var s = 0
                for (c in 0 until channels) s += pcm[f * channels + c]
                out[f] = s * scale
            }
            return out
        }
    }

    private class Growable(capacity: Int) {
        var data = ShortArray(maxOf(capacity, 1 shl 16))
        var size = 0
        fun ensure(extra: Int) {
            if (size + extra <= data.size) return
            var cap = data.size
            while (cap < size + extra) cap = cap + cap / 2
            data = data.copyOf(cap)
        }
    }

    fun decode(context: Context, uri: Uri, progress: (Double) -> Unit): Decoded {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("Keine Audiospur in der Datei")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else -1L
            if (durationUs > MAX_MINUTES * 60_000_000L) throw IOException("Datei länger als $MAX_MINUTES Minuten")
            var srcChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            else AudioFormat.ENCODING_PCM_16BIT
            var outChannels = 0
            val estimate = if (durationUs > 0) (durationUs / 1e6 * rate * minOf(srcChannels, 2) * 1.02).toInt() else 0
            val buf = Growable(estimate)

            val codec = MediaCodec.createDecoderByType(mime)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                while (!outputDone) {
                    if (!inputDone) {
                        val ii = codec.dequeueInputBuffer(10_000)
                        if (ii >= 0) {
                            val input = codec.getInputBuffer(ii)!!
                            val size = extractor.readSampleData(input, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val t = extractor.sampleTime
                                codec.queueInputBuffer(ii, 0, size, t, 0)
                                extractor.advance()
                                if (durationUs > 0) progress((t.toDouble() / durationUs).coerceIn(0.0, 1.0))
                            }
                        }
                    }
                    val oi = codec.dequeueOutputBuffer(info, 10_000)
                    when {
                        oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val of = codec.outputFormat
                            val ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            val r = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            if (buf.size > 0 && (minOf(ch, 2) != outChannels || r != rate)) {
                                throw IOException("Audioformat wechselt mitten in der Datei")
                            }
                            srcChannels = ch
                            rate = r
                            if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = of.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                        oi >= 0 -> {
                            if (outChannels == 0) outChannels = minOf(srcChannels, 2)
                            val out = codec.getOutputBuffer(oi)!!.order(ByteOrder.nativeOrder())
                            out.position(info.offset)
                            out.limit(info.offset + info.size)
                            when (encoding) {
                                AudioFormat.ENCODING_PCM_16BIT -> {
                                    val sb = out.asShortBuffer()
                                    val frames = sb.remaining() / srcChannels
                                    buf.ensure(frames * outChannels)
                                    for (f in 0 until frames) for (c in 0 until outChannels) {
                                        buf.data[buf.size++] = sb.get(f * srcChannels + c)
                                    }
                                }
                                AudioFormat.ENCODING_PCM_FLOAT -> {
                                    val fb = out.asFloatBuffer()
                                    val frames = fb.remaining() / srcChannels
                                    buf.ensure(frames * outChannels)
                                    for (f in 0 until frames) for (c in 0 until outChannels) {
                                        val v = (fb.get(f * srcChannels + c) * 32767f).coerceIn(-32768f, 32767f)
                                        buf.data[buf.size++] = v.toInt().toShort()
                                    }
                                }
                                else -> throw IOException("PCM-Format $encoding wird nicht unterstützt")
                            }
                            codec.releaseOutputBuffer(oi, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                            if (buf.size / outChannels > MAX_MINUTES * 60L * rate) throw IOException("Datei länger als $MAX_MINUTES Minuten")
                        }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }
            if (outChannels == 0 || buf.size == 0) throw IOException("Datei enthält kein dekodierbares Audio")
            progress(1.0)
            // No final copy: a 15-minute stereo file would briefly need twice its ~170 MB.
            return Decoded(buf.data, buf.size - buf.size % outChannels, outChannels, rate)
        } finally {
            extractor.release()
        }
    }
}
