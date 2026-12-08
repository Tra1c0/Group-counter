package io.github.tra1c0.groupcounter.core

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln1p
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Offline onset candidates for the rhythm guitar.
 *
 * 1. STFT (16 kHz, 512-point Hann, 5 ms hop, centred frames).
 * 2. Harmonic/percussive split by median filtering (time 9 frames, frequency 17 bins).
 * 3. Onset strength: log spectral flux (SuperFlux-style, lag 2, 3-bin max filter) of the
 *    harmonic part in 400–3000 Hz. Kick fundamentals and most cymbal energy stay outside.
 * 4. Peak picking with local mean, global and long-range local floors.
 * 5. Per candidate: harmonic band signal by local ISTFT, its periodicity (guitar is pitched,
 *    snare and cymbals mostly are not), its share of the whole signal and its level.
 */
class HitDetector(private val progress: (Double) -> Unit = {}) {

    companion object {
        const val SR = 16000
        const val N = 512
        const val HOP = 80
        const val BINS = N / 2 + 1
        const val HARM_TIME = 9
        const val PERC_FREQ = 17
        const val BAND_LO_HZ = 400.0
        const val BAND_HI_HZ = 3000.0
        const val GAMMA = 100.0
        const val PEAK_W = 3
        const val MEAN_PRE = 20
        const val MEAN_POST = 6
        const val DELTA = 0.05
        const val ABS_FRAC = 0.12
        const val LOCAL_FRAC = 0.04
        const val LOCAL_FRAMES = 800
        const val MIN_DIST_SEC = 0.025
        const val BLOCK = 1024

        val LO_BIN = ceil(BAND_LO_HZ * N / SR).toInt()
        val HI_BIN = ceil(BAND_HI_HZ * N / SR).toInt() - 1
        val WINDOW = DoubleArray(N) { 0.5 - 0.5 * cos(2.0 * PI * it / (N - 1)) }
    }

    private val fft = Fft(N)
    private val re = DoubleArray(N)
    private val im = DoubleArray(N)
    private val scratch = DoubleArray(max(HARM_TIME, PERC_FREQ))

    fun frameCount(samples: Int) = samples / HOP + 1

    /** Fills re/im with the spectrum of frame k (centred at sample k*HOP). */
    private fun spectrum(x: FloatArray, k: Int) {
        val start = k * HOP - N / 2
        for (j in 0 until N) {
            val s = start + j
            re[j] = if (s in x.indices) x[s] * WINDOW[j] else 0.0
            im[j] = 0.0
        }
        fft.forward(re, im)
    }

    private fun magnitude(x: FloatArray, k: Int, out: DoubleArray, offset: Int) {
        spectrum(x, k)
        for (b in 0 until BINS) out[offset + b] = sqrt(re[b] * re[b] + im[b] * im[b])
    }

    /** Harmonic mask value for bin b of frame k, given magnitudes of frames [m0, m1). */
    private fun harmonicMask(mag: DoubleArray, m0: Int, frames: Int, k: Int, b: Int): Double {
        var c = 0
        for (d in -HARM_TIME / 2..HARM_TIME / 2) {
            val kk = (k + d).coerceIn(0, frames - 1)
            scratch[c++] = mag[(kk - m0) * BINS + b]
        }
        val h = Stats.medianOf(scratch, c)
        c = 0
        for (d in -PERC_FREQ / 2..PERC_FREQ / 2) {
            val bb = (b + d).coerceIn(0, BINS - 1)
            scratch[c++] = mag[(k - m0) * BINS + bb]
        }
        val p = Stats.medianOf(scratch, c)
        return h * h / (h * h + p * p + 1e-12)
    }

    class Features(val odf: DoubleArray, val ehDb: DoubleArray)

    /** Pass 1: onset strength and harmonic band level for every frame. */
    fun features(x: FloatArray): Features {
        val frames = frameCount(x.size)
        val odf = DoubleArray(frames)
        val ehDb = DoubleArray(frames)
        val bandBins = HI_BIN - LO_BIN + 1
        var s = 0
        while (s < frames) {
            val e = min(frames, s + BLOCK)
            val l0 = max(0, s - 2)
            val m0 = max(0, l0 - HARM_TIME / 2)
            val m1 = min(frames, e + HARM_TIME / 2)
            val mag = DoubleArray((m1 - m0) * BINS)
            for (k in m0 until m1) magnitude(x, k, mag, (k - m0) * BINS)
            val logs = Array(e - l0) { DoubleArray(bandBins) }
            for (k in l0 until e) {
                val row = logs[k - l0]
                var energy = 0.0
                for (b in LO_BIN..HI_BIN) {
                    val xh = mag[(k - m0) * BINS + b] * harmonicMask(mag, m0, frames, k, b)
                    energy += xh * xh
                    row[b - LO_BIN] = ln1p(GAMMA * xh)
                }
                ehDb[k] = 10.0 * log10(energy + 1e-12)
            }
            for (k in s until e) {
                if (k < 2) continue
                val cur = logs[k - l0]
                val prev = logs[k - 2 - l0]
                var sum = 0.0
                for (j in 0 until bandBins) {
                    var m = prev[j]
                    if (j > 0 && prev[j - 1] > m) m = prev[j - 1]
                    if (j + 1 < bandBins && prev[j + 1] > m) m = prev[j + 1]
                    val d = cur[j] - m
                    if (d > 0) sum += d
                }
                odf[k] = sum
            }
            s = e
            progress(0.7 * s / frames)
        }
        return Features(odf, ehDb)
    }

    /** Pass 2: peak picking on the onset strength. Returns frame indices. */
    fun pickPeaks(odf: DoubleArray): IntArray {
        val frames = odf.size
        if (frames == 0) return IntArray(0)
        val gmax = Stats.percentile(odf, 99.5) + 1e-9
        val prefix = DoubleArray(frames + 1)
        for (i in 0 until frames) prefix[i + 1] = prefix[i] + odf[i]
        val localMax = slidingMax(odf, LOCAL_FRAMES)
        val out = ArrayList<Int>()
        for (i in 0 until frames) {
            val v = odf[i]
            if (v <= 0) continue
            var isMax = true
            for (j in max(0, i - PEAK_W) until min(frames, i + PEAK_W + 1)) if (odf[j] > v) { isMax = false; break }
            if (!isMax) continue
            val ma = max(0, i - MEAN_PRE)
            val mb = min(frames, i + MEAN_POST + 1)
            val mean = (prefix[mb] - prefix[ma]) / (mb - ma)
            if (v < mean + DELTA * gmax) continue
            if (v < ABS_FRAC * gmax) continue
            if (v < LOCAL_FRAC * localMax[i]) continue
            if (out.isNotEmpty() && (i - out.last()) * HOP.toDouble() / SR < MIN_DIST_SEC) {
                if (v > odf[out.last()]) out[out.size - 1] = i
                continue
            }
            out.add(i)
        }
        return out.toIntArray()
    }

    /** Max over [i-w, i+w] for every i, monotonic deque. */
    private fun slidingMax(v: DoubleArray, w: Int): DoubleArray {
        val n = v.size
        val out = DoubleArray(n)
        val dq = IntArray(n)
        var head = 0
        var tail = 0
        var next = 0
        for (i in 0 until n) {
            val hi = min(n - 1, i + w)
            while (next <= hi) {
                while (tail > head && v[dq[tail - 1]] <= v[next]) tail--
                dq[tail++] = next
                next++
            }
            while (dq[head] < i - w) head++
            out[i] = v[dq[head]]
        }
        return out
    }

    /**
     * Harmonic guitar-band time signal on samples [a, b), rebuilt from the masked STFT.
     * Uses exactly the frames and masks of the full-signal analysis.
     */
    fun harmonicSignal(x: FloatArray, a: Int, b: Int): DoubleArray {
        val frames = frameCount(x.size)
        val kA = max(0, ceilDiv(a - (N / 2 - 1), HOP))
        val kB = min(frames - 1, floorDiv(b - 1 + N / 2, HOP))
        val out = DoubleArray(b - a)
        val norm = DoubleArray(b - a)
        if (kA > kB) return out
        val m0 = max(0, kA - HARM_TIME / 2)
        val m1 = min(frames, kB + HARM_TIME / 2 + 1)
        val mag = DoubleArray((m1 - m0) * BINS)
        val specRe = Array(kB - kA + 1) { DoubleArray(BINS) }
        val specIm = Array(kB - kA + 1) { DoubleArray(BINS) }
        for (k in m0 until m1) {
            spectrum(x, k)
            for (bin in 0 until BINS) mag[(k - m0) * BINS + bin] = sqrt(re[bin] * re[bin] + im[bin] * im[bin])
            if (k in kA..kB) {
                System.arraycopy(re, 0, specRe[k - kA], 0, BINS)
                System.arraycopy(im, 0, specIm[k - kA], 0, BINS)
            }
        }
        for (k in kA..kB) {
            java.util.Arrays.fill(re, 0.0)
            java.util.Arrays.fill(im, 0.0)
            for (bin in LO_BIN..HI_BIN) {
                val m = harmonicMask(mag, m0, frames, k, bin)
                re[bin] = specRe[k - kA][bin] * m
                im[bin] = specIm[k - kA][bin] * m
                // Hermitian mirror so the inverse transform is real.
                re[N - bin] = re[bin]
                im[N - bin] = -im[bin]
            }
            fft.inverse(re, im)
            val start = k * HOP - N / 2
            for (j in 0 until N) {
                val sIdx = start + j - a
                if (sIdx < 0 || sIdx >= out.size) continue
                out[sIdx] += re[j] * WINDOW[j]
                norm[sIdx] += WINDOW[j] * WINDOW[j]
            }
        }
        for (i in out.indices) out[i] /= max(norm[i], 1e-8)
        return out
    }

    /** Pass 3: features per candidate. */
    fun candidates(x: FloatArray, features: Features = features(x)): List<Candidate> {
        val peaks = pickPeaks(features.odf)
        val result = ArrayList<Candidate>(peaks.size)
        for ((n, i) in peaks.withIndex()) {
            val e0 = i * HOP
            val e1 = min(x.size, e0 + (0.030 * SR).toInt())
            val s0 = e0 + (0.005 * SR).toInt()
            val s1 = min(x.size, s0 + (0.060 * SR).toInt())
            val end = max(e1, s1)
            val yh = if (end > e0) harmonicSignal(x, e0, end) else DoubleArray(0)
            val per = if (s1 - s0 > (0.03 * SR).toInt()) periodicity(yh, s0 - e0, s1 - e0) else 0.0
            var level = Double.NEGATIVE_INFINITY
            for (k in i until min(features.ehDb.size, i + 6)) level = max(level, features.ehDb[k])
            val share = if (e1 > e0) {
                var sh = 0.0
                var sx = 0.0
                for (s in e0 until e1) {
                    sh += yh[s - e0] * yh[s - e0]
                    sx += x[s].toDouble() * x[s]
                }
                val rmsH = sqrt(sh / (e1 - e0) + 1e-12)
                val rmsX = sqrt(sx / (e1 - e0) + 1e-12)
                20.0 * log10(rmsH / rmsX)
            } else -120.0
            result.add(Candidate(i, i * HOP.toDouble() / SR, features.odf[i], level, per, share))
            if (n % 16 == 0) progress(0.7 + 0.3 * n / max(1, peaks.size))
        }
        progress(1.0)
        return result
    }

    /** Best normalised autocorrelation for lags 2.5–25 ms (f0 40–400 Hz) on y[a, b). */
    fun periodicity(y: DoubleArray, a: Int, b: Int): Double {
        val lagLo = (0.0025 * SR).toInt()
        val lagHi = (0.025 * SR).toInt()
        val len = b - a
        val sq = DoubleArray(len + 1)
        for (i in 0 until len) sq[i + 1] = sq[i] + y[a + i] * y[a + i]
        var best = 0.0
        for (tau in lagLo until min(lagHi, len)) {
            var dot = 0.0
            for (i in 0 until len - tau) dot += y[a + i + tau] * y[a + i]
            val ea = sq[len] - sq[tau]
            val eb = sq[len - tau]
            val r = dot / (sqrt(ea * eb) + 1e-12)
            if (r > best) best = r
        }
        return best
    }

    private fun ceilDiv(a: Int, b: Int) = ceil(a.toDouble() / b).toInt()
    private fun floorDiv(a: Int, b: Int) = floor(a.toDouble() / b).toInt()
}
