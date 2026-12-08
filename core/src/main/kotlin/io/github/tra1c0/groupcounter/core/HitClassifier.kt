package io.github.tra1c0.groupcounter.core

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Decides which candidates are rhythm-guitar attacks.
 *
 * Every candidate is judged inside a ±2 s context:
 * - Guitar must be present there: at least 3 strong candidates (periodicity ≥ 0.6,
 *   harmonic share ≥ -30 dB) and a median periodicity ≥ 0.6. Real snares can ring
 *   periodically, but they rarely make up the majority of events.
 * - pGuitar combines periodicity, level against the local guitar level and harmonic share.
 * - A weakly periodic candidate is rescued when it sits on the local pulse grid,
 *   e.g. a chug that coincides with a snare hit.
 */
object HitClassifier {
    const val PER_STRONG = 0.6
    const val SHARE_MIN = -30.0
    const val CONTEXT_SEC = 2.0
    /** Detection time is 6.4 ms early on the bundled DI notes (median); see docs/MESSUNG.md. */
    const val ONSET_SHIFT_MS = 6

    private fun strong(c: Candidate) = c.periodicity >= PER_STRONG && c.shareDb >= SHARE_MIN

    private class Context(val present: Boolean, val guitarLevel: Double)

    private fun context(ctx: List<Candidate>): Context {
        val strong = ctx.filter(::strong)
        if (ctx.isEmpty() || strong.size < 3) return Context(false, 0.0)
        val med = Stats.median(ctx.map { it.periodicity })
        if (med < PER_STRONG) return Context(false, 0.0)
        return Context(true, Stats.median(strong.map { it.levelDb }))
    }

    private fun score(c: Candidate, guitarLevel: Double): Double =
        Stats.clip01((c.periodicity - 0.40) / 0.20) *
            Stats.clip01((c.levelDb - (guitarLevel - 18.0)) / 6.0) *
            Stats.clip01((c.shareDb - SHARE_MIN + 3.0) / 6.0)

    fun classify(cands: List<Candidate>): List<Hit> {
        val hits = ArrayList<Hit>()
        var lo = 0
        var hi = 0
        for (c in cands) {
            while (lo < cands.size && cands[lo].timeSec < c.timeSec - CONTEXT_SEC) lo++
            while (hi < cands.size && cands[hi].timeSec <= c.timeSec + CONTEXT_SEC) hi++
            val ctxList = cands.subList(lo, hi)
            val ctx = context(ctxList)
            if (!ctx.present) continue
            val p = score(c, ctx.guitarLevel)
            if (p >= 0.5) {
                hits.add(Hit(c.timeSec.toMs() + ONSET_SHIFT_MS, c, p, false))
                continue
            }
            if (c.periodicity < 0.3 || c.levelDb < ctx.guitarLevel - 8.0 || c.shareDb < SHARE_MIN) continue
            val accepted = ctxList.filter { score(it, ctx.guitarLevel) >= 0.5 }
            if (accepted.size < 4) continue
            val tau = Grouper.tatum(accepted.map { it.timeSec }.toDoubleArray()) ?: continue
            val nearest = accepted.minBy { abs(it.timeSec - c.timeSec) }
            val k = abs(c.timeSec - nearest.timeSec) / tau
            if (k.roundToInt() >= 1 && abs(k - k.roundToInt()) < 0.2) {
                hits.add(Hit(c.timeSec.toMs() + ONSET_SHIFT_MS, c, 0.5, true))
            }
        }
        // Keep times strictly increasing after rounding.
        val out = ArrayList<Hit>(hits.size)
        for (h in hits) if (out.isEmpty() || h.timeMs > out.last().timeMs) out.add(h)
        return out
    }

    private fun Double.toMs() = (this * 1000.0).roundToInt()
}
