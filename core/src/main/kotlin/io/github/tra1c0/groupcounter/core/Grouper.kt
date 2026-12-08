package io.github.tra1c0.groupcounter.core

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

/** User edits, keyed by hit time in ms so they survive re-opening the same file. */
data class Corrections(
    /** Hits that must start a group. */
    val addedStarts: Set<Int> = emptySet(),
    /** Hits that must not start a group. */
    val removedStarts: Set<Int> = emptySet(),
    /** Cycle display rotation per section, keyed by section start ms. */
    val rotation: Map<Int, Int> = emptyMap(),
) {
    val isEmpty get() = addedStarts.isEmpty() && removedStarts.isEmpty() && rotation.isEmpty()
}

/**
 * Turns guitar hits into sections, groups and cycles.
 *
 * Boundary cues, in order: accent (a clear level split ≥ 3 dB inside the section),
 * then rest (inter-onset interval ≥ 1.6 × tatum). Without either cue the section stays
 * "Gruppierung offen". The cycle is the shortest repeating group sequence; it marks a
 * shortened last group as right_partial.
 */
object Grouper {
    const val ACCENT_GAP_DB = 3.0
    const val REST_FACTOR = 1.6
    const val SECTION_BREAK_SEC = 1.0

    /** Smallest common inter-onset interval: median of IOIs up to 1.4 × their 10th percentile. */
    fun tatum(times: DoubleArray): Double? {
        if (times.size < 2) return null
        val ioi = DoubleArray(times.size - 1) { times[it + 1] - times[it] }
        val lo = Stats.percentile(ioi, 10.0)
        val small = ioi.filter { it <= 1.4 * lo }
        return if (small.isEmpty()) null else Stats.median(small)
    }

    /** Accent split: largest gap in the sorted levels, if at least [ACCENT_GAP_DB]. */
    fun accentThreshold(levels: DoubleArray): Double? {
        if (levels.size < 2) return null
        val s = levels.sortedArray()
        var best = -1.0
        var at = -1
        for (i in 0 until s.size - 1) {
            val g = s[i + 1] - s[i]
            if (g > best) { best = g; at = i }
        }
        if (best < ACCENT_GAP_DB) return null
        return (s[at] + s[at + 1]) / 2.0
    }

    fun sections(hits: List<Hit>, mode: GroupingMode, corrections: Corrections = Corrections()): List<Section> {
        val out = ArrayList<Section>()
        var start = 0
        for (i in 1..hits.size) {
            val split = i == hits.size || (hits[i].timeMs - hits[i - 1].timeMs) / 1000.0 > SECTION_BREAK_SEC
            if (split && i > start) {
                out.add(groupSection(hits.subList(start, i), mode, corrections))
                start = i
            }
        }
        return out
    }

    fun groupSection(hits: List<Hit>, mode: GroupingMode, corrections: Corrections = Corrections()): Section {
        val n = hits.size
        val startMs = hits.first().timeMs
        val times = DoubleArray(n) { hits[it].timeMs / 1000.0 }
        val tau = tatum(times)
        val tatumMs = tau?.times(1000.0)
        val lastEnd = hits.last().timeMs + (tatumMs ?: 0.0).roundToInt()
        if (n < 3) {
            return Section(startMs, lastEnd, hits, SectionStatus.AMBIGUOUS, Cue.NONE, emptyList(), null, tatumMs)
        }
        val levels = DoubleArray(n) { hits[it].candidate.levelDb }
        val thr = if (mode.useAccent) accentThreshold(levels) else null
        val starts = BooleanArray(n)
        val pStart = DoubleArray(n)
        var cue = Cue.NONE
        var leftPartial = false
        if (thr != null) {
            cue = Cue.ACCENT
            for (i in 0 until n) {
                starts[i] = levels[i] > thr
                pStart[i] = 1.0 / (1.0 + exp(-(levels[i] - thr)))
            }
            leftPartial = !starts[0]
        } else if (mode.useGap && tau != null) {
            for (i in 1 until n) {
                val ratio = (times[i] - times[i - 1]) / tau
                starts[i] = ratio >= REST_FACTOR
                pStart[i] = Stats.clip01((ratio - 1.2) / 0.8)
            }
            if ((1 until n).any { starts[it] }) cue = Cue.GAP
        }
        // Manual boundaries override the acoustic decision.
        var manual = false
        for (i in 1 until n) {
            val t = hits[i].timeMs
            if (t in corrections.addedStarts) { starts[i] = true; pStart[i] = 1.0; manual = true }
            if (t in corrections.removedStarts) { starts[i] = false; pStart[i] = 0.0; manual = true }
        }
        if (cue == Cue.NONE && !manual) {
            return Section(startMs, lastEnd, hits, SectionStatus.AMBIGUOUS, Cue.NONE, emptyList(), null, tatumMs)
        }
        if (cue == Cue.NONE) cue = Cue.MANUAL
        starts[0] = true
        pStart[0] = 1.0

        val firsts = (0 until n).filter { starts[it] }
        val sizes = firsts.indices.map { g -> (if (g + 1 < firsts.size) firsts[g + 1] else n) - firsts[g] }
        val edges = Array(sizes.size) { Edge.COMPLETE }
        if (leftPartial) edges[0] = Edge.LEFT_PARTIAL

        var cycle: Cycle? = null
        var inPattern = BooleanArray(sizes.size) { true }
        if (mode.useCycle) {
            val found = findCycle(sizes)
            if (found != null) {
                inPattern = BooleanArray(sizes.size) { g -> sizes[g] == found.pattern[g % found.period] }
                val lastPred = found.pattern[(sizes.size - 1) % found.period]
                if (sizes.last() < lastPred) {
                    edges[edges.size - 1] = if (edges.last() == Edge.LEFT_PARTIAL) Edge.BOTH_PARTIAL else Edge.RIGHT_PARTIAL
                    inPattern[sizes.size - 1] = true
                }
                val rot = Math.floorMod(corrections.rotation[startMs] ?: 0, found.period)
                cycle = found.copy(phase = rot)
            }
        }

        val groups = ArrayList<Group>(sizes.size)
        for (g in sizes.indices) {
            val i0 = firsts[g]
            val at = hits[i0].timeMs
            val nextAt = if (g + 1 < firsts.size) hits[firsts[g + 1]].timeMs else null
            val span: Int? = when {
                tatumMs == null -> null
                nextAt != null -> max(1, ((nextAt - at) / tatumMs).roundToInt())
                cycle != null && g >= cycle.period && edges[g] == Edge.COMPLETE -> groups[g - cycle.period].spanUnits
                else -> ((hits[n - 1].timeMs - at) / tatumMs).roundToInt() + 1
            }
            val end = nextAt ?: (if (span != null && tatumMs != null) at + (span * tatumMs).roundToInt() else lastEnd)
            groups.add(Group(i0, sizes[g], at, end, span, edges[g], pStart[i0], inPattern[g]))
        }
        return Section(startMs, groups.last().endMs, hits, SectionStatus.LABELED, cue, groups, cycle, tatumMs)
    }

    /**
     * Shortest period p (in groups) such that every complete group equals the one p earlier
     * and the last group is not longer than predicted. Needs one full repetition.
     * Long sections (≥ 8 groups) fall back to ≥ 80 % agreement.
     */
    fun findCycle(sizes: List<Int>): Cycle? {
        val n = sizes.size
        for (p in 1..n / 2) {
            val body = n - 1
            var ok = true
            for (i in 0 until body - p) if (sizes[i] != sizes[i + p]) { ok = false; break }
            if (!ok || n < 2 * p) continue
            if (sizes[n - 1] > sizes[n - 1 - p]) continue
            if (p == 1 && n < 3) continue
            return Cycle(p, sizes.subList(0, p).toList(), 0, 1.0, true)
        }
        if (n < 8) return null
        val body = n - 1
        for (p in 1..minOf(16, body / 2)) {
            var agree = 0
            for (i in p until body) if (sizes[i] == sizes[i - p]) agree++
            val frac = agree.toDouble() / (body - p)
            if (frac < 0.8) continue
            val pattern = (0 until p).map { j ->
                (j until body step p).map { sizes[it] }.groupingBy { it }.eachCount().maxBy { it.value }.key
            }
            val match = (0 until body).count { sizes[it] == pattern[it % p] }.toDouble() / body
            return Cycle(p, pattern, 0, match, true)
        }
        return null
    }
}
