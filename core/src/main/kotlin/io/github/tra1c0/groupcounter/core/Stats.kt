package io.github.tra1c0.groupcounter.core

import kotlin.math.floor

internal object Stats {
    /** Median as numpy computes it (mean of the two middle values for even sizes). */
    fun median(values: DoubleArray): Double {
        require(values.isNotEmpty())
        val s = values.sortedArray()
        val n = s.size
        return if (n % 2 == 1) s[n / 2] else 0.5 * (s[n / 2 - 1] + s[n / 2])
    }

    fun median(values: List<Double>): Double = median(values.toDoubleArray())

    /** Percentile with linear interpolation (numpy default method). */
    fun percentile(values: DoubleArray, q: Double): Double {
        require(values.isNotEmpty())
        val s = values.sortedArray()
        val pos = q / 100.0 * (s.size - 1)
        val lo = floor(pos).toInt()
        val hi = minOf(lo + 1, s.size - 1)
        val frac = pos - lo
        return s[lo] + (s[hi] - s[lo]) * frac
    }

    fun clip01(v: Double) = v.coerceIn(0.0, 1.0)

    /** Median of a small window without allocation beyond the scratch buffer. */
    fun medianOf(scratch: DoubleArray, count: Int): Double {
        java.util.Arrays.sort(scratch, 0, count)
        return if (count % 2 == 1) scratch[count / 2] else 0.5 * (scratch[count / 2 - 1] + scratch[count / 2])
    }
}
