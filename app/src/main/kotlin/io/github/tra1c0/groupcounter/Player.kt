package io.github.tra1c0.groupcounter

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Handler
import android.os.Looper
import kotlin.concurrent.thread

/**
 * Plays the decoded PCM through its own AudioTrack, so playback and analysis share one
 * timeline. A loop A–B is played by writing A..B repeatedly; every jump is recorded as
 * (track frame, song frame), which maps the presented track position back to song time.
 *
 * Each play() starts a fresh AudioTrack. That keeps the track's frame counter and timestamps
 * starting at 0 for every session, so no flush semantics are involved.
 */
class Player(private val pcm: ShortArray, samples: Int, private val channels: Int, val sampleRate: Int) {
    val frames = samples / channels
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private var track: AudioTrack? = null
    private var writer: Thread? = null
    @Volatile private var running = false
    private var cursor = 0
    private var written = 0L
    private val jumps = ArrayList<LongArray>()
    private var pausedAt = 0
    private val stamp = AudioTimestamp()

    @Volatile private var loopStart = -1
    @Volatile private var loopEnd = -1

    var speed = 1f
        private set
    var onEnded: (() -> Unit)? = null
    /** Playback stopped by an AudioTrack error (device removed, track dead). */
    var onError: ((String) -> Unit)? = null
    /** The device refused the chosen speed on a new track; playback fell back to 1.0×. */
    var onSpeedReset: (() -> Unit)? = null

    val isPlaying get() = running

    fun msToFrame(ms: Int) = (ms.toLong() * sampleRate / 1000).toInt().coerceIn(0, frames)
    fun frameToMs(f: Int) = (f.toLong() * 1000 / sampleRate).toInt()

    fun positionMs(): Int = frameToMs(positionFrames())

    private fun positionFrames(): Int {
        synchronized(lock) {
            if (!running || jumps.isEmpty()) return pausedAt
            val played = playedTrackFrames()
            var base = jumps[0]
            for (j in jumps) if (j[0] <= played) base = j else break
            return (base[1] + (played - base[0])).coerceIn(0, frames.toLong()).toInt()
        }
    }

    /** Frames of the current track that have reached the output (timestamp), else the mixer head. */
    private fun playedTrackFrames(): Long {
        val t = track ?: return 0
        val pos = if (t.getTimestamp(stamp)) {
            val elapsed = System.nanoTime() - stamp.nanoTime
            stamp.framePosition + (elapsed * sampleRate.toDouble() * speed / 1e9).toLong()
        } else {
            t.playbackHeadPosition.toLong() and 0xffffffffL
        }
        return pos.coerceIn(0, written)
    }

    fun play() {
        if (running) return
        startSession(if (pausedAt >= frames - sampleRate / 100) 0 else pausedAt)
    }

    fun pause() {
        if (!running) return
        val pos = positionFrames()
        stopSession()
        pausedAt = pos
    }

    fun seekMs(ms: Int) {
        val f = msToFrame(ms)
        if (running) {
            stopSession()
            startSession(f)
        } else {
            pausedAt = f
        }
    }

    /** Loop between two song times; pass -1 to switch it off. Jumps to A when outside. */
    fun setLoop(startMs: Int, endMs: Int) {
        if (startMs < 0 || endMs <= startMs) {
            loopStart = -1
            loopEnd = -1
            return
        }
        loopStart = msToFrame(startMs)
        loopEnd = msToFrame(endMs)
        val pos = positionFrames()
        // The writer runs up to one buffer ahead of what is heard; if it already passed B it would
        // play on to the end of the file before wrapping, so restart at A in that case too.
        val ahead = synchronized(lock) { running && cursor >= loopEnd }
        if (pos < loopStart || pos >= loopEnd || ahead) seekMs(startMs)
    }

    /** Pitch-preserving speed. Returns false when the device refuses it. */
    fun setSpeed(s: Float): Boolean {
        val old = speed
        speed = s
        val t = track ?: return true
        return try {
            apply(t)
            true
        } catch (e: RuntimeException) {
            speed = old
            runCatching { apply(t) }
            false
        }
    }

    fun release() {
        stopSession()
    }

    private fun apply(t: AudioTrack) {
        t.playbackParams = PlaybackParams().setSpeed(speed).setPitch(1f)
            .setAudioFallbackMode(PlaybackParams.AUDIO_FALLBACK_MODE_DEFAULT)
    }

    private fun buildTrack(): AudioTrack {
        val mask = if (channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val min = AudioTrack.getMinBufferSize(sampleRate, mask, AudioFormat.ENCODING_PCM_16BIT)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(mask)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(min * 2, sampleRate * channels * 2 / 5))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun startSession(from: Int) {
        val t = buildTrack()
        if (speed != 1f) runCatching { apply(t) }.onFailure {
            speed = 1f
            main.post { onSpeedReset?.invoke() }
        }
        synchronized(lock) {
            track = t
            written = 0
            cursor = from.coerceIn(0, frames)
            jumps.clear()
            jumps.add(longArrayOf(0, cursor.toLong()))
            running = true
        }
        t.play()
        writer = thread(name = "gc-audio-writer") { writeLoop(t) }
    }

    private fun stopSession() {
        val t: AudioTrack?
        synchronized(lock) {
            running = false
            t = track
            track = null
        }
        writer?.join(1000)
        writer = null
        if (t != null) {
            runCatching { t.pause() }
            runCatching { t.flush() }
            t.release()
        }
    }

    private fun writeLoop(t: AudioTrack) {
        val chunk = 2048
        while (running && track === t) {
            val ls = loopStart
            val le = loopEnd
            val looping = ls >= 0 && le > ls
            val end = if (looping && cursor < le) le else frames
            if (cursor >= end) {
                if (looping) {
                    synchronized(lock) {
                        cursor = ls
                        jumps.add(longArrayOf(written, ls.toLong()))
                        if (jumps.size > 32) jumps.subList(0, jumps.size - 32).clear()
                    }
                    continue
                }
                if (synchronized(lock) { playedTrackFrames() >= written }) {
                    main.post {
                        if (track === t) {
                            stopSession()
                            pausedAt = frames
                            onEnded?.invoke()
                        }
                    }
                    return
                }
                Thread.sleep(10)
                continue
            }
            val n = minOf(chunk, end - cursor)
            val w = t.write(pcm, cursor * channels, n * channels, AudioTrack.WRITE_NON_BLOCKING)
            if (w < 0) {
                main.post {
                    if (track === t) {
                        val pos = positionFrames()
                        stopSession()
                        pausedAt = pos
                        onError?.invoke("AudioTrack-Fehler $w")
                    }
                }
                return
            }
            if (w == 0) {
                Thread.sleep(5)
                continue
            }
            synchronized(lock) {
                cursor += w / channels
                written += w / channels
            }
        }
    }
}
