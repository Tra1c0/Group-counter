package io.github.tra1c0.groupcounter.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

class FftTest {
    @Test
    fun matchesNaiveDftAndInverts() {
        val n = 64
        val rnd = Random(7)
        val re = DoubleArray(n) { rnd.nextDouble(-1.0, 1.0) }
        val im = DoubleArray(n) { rnd.nextDouble(-1.0, 1.0) }
        val r0 = re.copyOf()
        val i0 = im.copyOf()
        Fft(n).forward(re, im)
        for (k in 0 until n) {
            var sr = 0.0
            var si = 0.0
            for (t in 0 until n) {
                val a = -2 * PI * k * t / n
                sr += r0[t] * cos(a) - i0[t] * sin(a)
                si += r0[t] * sin(a) + i0[t] * cos(a)
            }
            assertTrue(abs(sr - re[k]) < 1e-9 && abs(si - im[k]) < 1e-9, "bin $k")
        }
        Fft(n).inverse(re, im)
        for (t in 0 until n) assertTrue(abs(re[t] - r0[t]) < 1e-9 && abs(im[t] - i0[t]) < 1e-9)
    }
}
