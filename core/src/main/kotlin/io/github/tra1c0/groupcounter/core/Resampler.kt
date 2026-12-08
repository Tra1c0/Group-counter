package io.github.tra1c0.groupcounter.core

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/**
 * Band-limited resampling with a Blackman-windowed sinc kernel (16 zero crossings),
 * looked up from a table with linear interpolation. Used to bring decoded audio to 16 kHz.
 */
object Resampler {
    private const val ZERO_CROSSINGS = 16
    private const val TABLE_RES = 512
    private val table: DoubleArray by lazy {
        val size = ZERO_CROSSINGS * TABLE_RES + 2
        DoubleArray(size) { i ->
            val x = i.toDouble() / TABLE_RES
            val sinc = if (x == 0.0) 1.0 else sin(PI * x) / (PI * x)
            val w = x / ZERO_CROSSINGS
            val blackman = if (w >= 1.0) 0.0 else 0.42 + 0.5 * cos(PI * w) + 0.08 * cos(2 * PI * w)
            sinc * blackman
        }
    }

    private fun kernel(x: Double): Double {
        val ax = kotlin.math.abs(x) * TABLE_RES
        val i = ax.toInt()
        if (i >= table.size - 1) return 0.0
        val f = ax - i
        return table[i] + (table[i + 1] - table[i]) * f
    }

    fun resample(input: FloatArray, inRate: Int, outRate: Int, progress: (Double) -> Unit = {}): FloatArray {
        if (inRate == outRate) return input.copyOf()
        val ratio = outRate.toDouble() / inRate
        val cutoff = min(1.0, ratio) * 0.97
        val outLen = floor(input.size * ratio).toInt()
        val out = FloatArray(outLen)
        val half = ceil(ZERO_CROSSINGS / cutoff).toInt()
        for (n in 0 until outLen) {
            val center = n / ratio
            val k0 = ceil(center - half).toInt()
            val k1 = floor(center + half).toInt()
            var acc = 0.0
            for (k in maxOf(0, k0)..min(input.size - 1, k1)) {
                acc += input[k] * kernel((center - k) * cutoff)
            }
            out[n] = (acc * cutoff).toFloat()
            if (n % 65536 == 0) progress(n.toDouble() / outLen)
        }
        progress(1.0)
        return out
    }
}
