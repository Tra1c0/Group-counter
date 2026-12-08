package io.github.tra1c0.groupcounter.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

class ResamplerTest {
    private fun rms(x: FloatArray, from: Int, to: Int) = sqrt((from until to).sumOf { x[it].toDouble() * x[it] } / (to - from))

    @Test
    fun keepsPassbandToneAndRemovesAliasingTone() {
        for (rate in listOf(44100, 48000)) {
            val n = rate
            val pass = FloatArray(n) { (0.5 * sin(2 * PI * 1000.0 * it / rate)).toFloat() }
            val out = Resampler.resample(pass, rate, 16000)
            assertTrue(abs(out.size - 16000) <= 1)
            val r = rms(out, 1000, 15000)
            assertTrue(abs(r - 0.5 / sqrt(2.0)) < 0.01, "passband rms $r at $rate")
            // 12 kHz would alias to 4 kHz at 16 kHz output; it must be filtered out.
            val stop = FloatArray(n) { (0.5 * sin(2 * PI * 12000.0 * it / rate)).toFloat() }
            val outStop = Resampler.resample(stop, rate, 16000)
            assertTrue(rms(outStop, 1000, 15000) < 0.005, "stopband leak at $rate")
        }
    }
}
