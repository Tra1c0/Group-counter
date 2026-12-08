package io.github.tra1c0.groupcounter.core

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** End-to-end check on synthetic audio, independent of the research kit. */
class SyntheticRiffTest {
    private val sr = 16000

    private fun chug(out: FloatArray, at: Int, amp: Double, f0: Double, len: Int) {
        for (i in 0 until len) {
            val idx = at + i
            if (idx >= out.size) break
            val t = i.toDouble() / sr
            var saw = 0.0
            for (h in 1..20) saw += sin(2 * PI * f0 * h * t) / h
            val env = exp(-t / 0.12) * minOf(1.0, (len - i) / 96.0)
            out[idx] += (amp * tanh(2.5 * saw) * env).toFloat()
        }
    }

    @Test
    fun accentedChugsGiveThreeThreeTwo() {
        val step = sr * 60 / 120 / 4 // 16ths at 120 BPM
        val x = FloatArray(step * 18)
        val accents = setOf(0, 3, 6, 8, 11, 14)
        for (k in 0 until 16) chug(x, 1280 + k * step, if (k in accents) 0.75 else 0.34, 82.4, (0.83 * step).toInt())
        val a = Analyzer.analyze(x)
        assertEquals(16, a.hits.size, "hits ${a.hits.map { it.timeMs }}")
        val s = a.sections.single()
        assertEquals(listOf(3, 3, 2, 3, 3, 2), s.groups.map { it.hits })
        assertEquals(listOf(3, 3, 2), s.cycle!!.pattern)
    }

    @Test
    fun noiseBurstsAreNotGuitar() {
        val rnd = Random(3)
        val x = FloatArray(sr * 3)
        for (k in 0 until 24) {
            val at = 800 + k * 1800
            for (i in 0 until 1600) if (at + i < x.size) x[at + i] += (0.4 * rnd.nextDouble(-1.0, 1.0) * exp(-i / 300.0)).toFloat()
        }
        val a = Analyzer.analyze(x)
        assertTrue(a.noTarget, "false hits ${a.hits.size}")
    }
}
