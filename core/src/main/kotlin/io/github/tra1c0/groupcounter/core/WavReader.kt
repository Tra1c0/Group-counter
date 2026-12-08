package io.github.tra1c0.groupcounter.core

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Minimal RIFF/WAVE reader (PCM 16/24/32 bit, float 32 bit), mixed down to mono. */
object WavReader {
    class Audio(val samples: FloatArray, val sampleRate: Int)

    fun read(file: File): Audio {
        val buf = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        require(buf.int == 0x46464952) { "not RIFF: $file" }
        buf.int
        require(buf.int == 0x45564157) { "not WAVE: $file" }
        var format = 0
        var channels = 0
        var rate = 0
        var bits = 0
        while (buf.remaining() >= 8) {
            val id = buf.int
            val size = buf.int
            val next = buf.position() + size + (size and 1)
            when (id) {
                0x20746d66 -> { // "fmt "
                    format = buf.short.toInt() and 0xffff
                    channels = buf.short.toInt()
                    rate = buf.int
                    buf.int
                    buf.short
                    bits = buf.short.toInt()
                    if (format == 0xFFFE && size >= 40) {
                        buf.position(buf.position() + 8)
                        format = buf.short.toInt() and 0xffff
                    }
                }
                0x61746164 -> { // "data"
                    val frames = size / (channels * bits / 8)
                    val out = FloatArray(frames)
                    for (f in 0 until frames) {
                        var acc = 0.0
                        for (c in 0 until channels) {
                            acc += when {
                                format == 3 && bits == 32 -> buf.float.toDouble()
                                bits == 16 -> buf.short / 32768.0
                                bits == 24 -> {
                                    val b0 = buf.get().toInt() and 0xff
                                    val b1 = buf.get().toInt() and 0xff
                                    val b2 = buf.get().toInt()
                                    ((b2 shl 16) or (b1 shl 8) or b0) / 8388608.0
                                }
                                bits == 32 -> buf.int / 2147483648.0
                                else -> error("unsupported WAV format $format/$bits")
                            }
                        }
                        out[f] = (acc / channels).toFloat()
                    }
                    return Audio(out, rate)
                }
            }
            buf.position(minOf(next, buf.limit()))
        }
        error("no data chunk: $file")
    }
}
