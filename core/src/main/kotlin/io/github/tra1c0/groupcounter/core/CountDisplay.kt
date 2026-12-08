package io.github.tra1c0.groupcounter.core

/** What the count shows per group: number of attacks, or length in pulse-grid steps. */
enum class CountUnit { HITS, GRID }

enum class CountStatus {
    /** The whole file has no guitar attacks. */
    NO_GUITAR,
    /** No section at this position. */
    OUTSIDE,
    /** Inside a section, before its first attack (count-in). */
    UPCOMING,
    /** Attacks found, but no acoustic cue for boundaries: "Gruppierung offen". */
    GROUPING_OPEN,
    /** Current group is cut, deviates from the pattern or its end is unknown: "Gruppe offen". */
    GROUP_OPEN,
    /** Current group is complete and fits the confirmed pattern (or no pattern is claimed). */
    COUNTED,
}

/** Everything the count panel shows at one playback position. */
data class CountReadout(
    /** Labels of the shown groups, e.g. ["3", "3", "2"]. */
    val parts: List<String>,
    /** Index of the current group in [parts], -1 if none. */
    val current: Int,
    /** True when [parts] shows one cycle of a confirmed pattern. */
    val isPattern: Boolean,
    val moreBefore: Boolean,
    val moreAfter: Boolean,
    /** 1-based attack number inside the current group (or section when grouping is open), 0 if none. */
    val hitNumber: Int,
    /** Attacks in the current group, 0 if unknown. */
    val groupHits: Int,
    val status: CountStatus,
    /** Actual size of the current group when it differs from the pattern slot shown. */
    val deviation: String?,
    val pGuitar: Double?,
    val pStart: Double?,
    val pRecur: Double?,
    val section: Section?,
    val groupIndex: Int,
    val hit: Hit?,
)

object CountDisplay {
    /** Groups shown when there is no confirmed pattern. */
    const val WINDOW = 8
    /** A section still counts as current this long after its last group ends. */
    const val TAIL_MS = 400
    /** An upcoming section is previewed this long before its first attack. */
    const val PREVIEW_MS = 3000

    fun label(group: Group, unit: CountUnit): String = when (unit) {
        CountUnit.HITS -> group.hits.toString()
        CountUnit.GRID -> group.spanUnits?.toString() ?: "?"
    }

    fun sectionAt(analysis: SongAnalysis, posMs: Int): Section? =
        analysis.sections.firstOrNull { posMs >= it.startMs && posMs < it.endMs + TAIL_MS }

    /** Index of the group in [section] that contains the hit at [hitIndex]. */
    fun groupOfHit(section: Section, hitIndex: Int): Int =
        section.groups.indexOfLast { it.firstHit <= hitIndex }

    /** Indices of the groups of the pattern occurrence that contains group [gi], clipped to the section. */
    fun cycleRange(section: Section, gi: Int): IntRange? {
        val c = section.cycle ?: return null
        val first = gi - Math.floorMod(gi - c.phase, c.period)
        return maxOf(0, first)..minOf(section.groups.size - 1, first + c.period - 1)
    }

    fun at(analysis: SongAnalysis, posMs: Int, unit: CountUnit): CountReadout {
        val empty = CountReadout(emptyList(), -1, false, false, false, 0, 0, CountStatus.OUTSIDE,
            null, null, null, null, null, -1, null)
        if (analysis.noTarget) return empty.copy(status = CountStatus.NO_GUITAR)
        val section = sectionAt(analysis, posMs)
        if (section == null) {
            val next = analysis.sections.firstOrNull { it.startMs > posMs && it.startMs - posMs <= PREVIEW_MS }
                ?: return empty
            return preview(next, unit).copy(status = CountStatus.OUTSIDE)
        }
        val hitIndex = section.hits.indexOfLast { it.timeMs <= posMs }
        if (hitIndex < 0) return preview(section, unit).copy(status = CountStatus.UPCOMING)
        val hit = section.hits[hitIndex]
        if (section.status == SectionStatus.AMBIGUOUS) {
            return empty.copy(status = CountStatus.GROUPING_OPEN, hitNumber = hitIndex + 1,
                pGuitar = hit.pGuitar, section = section, hit = hit)
        }
        val groups = section.groups
        val gi = groupOfHit(section, hitIndex)
        val group = groups[gi]
        val cycle = section.cycle
        val parts: List<String>
        val current: Int
        var before = false
        var after = false
        var deviation: String? = null
        if (cycle != null) {
            parts = patternLabels(section, unit)
            current = Math.floorMod(gi - cycle.phase, cycle.period)
            val slot = parts[current]
            val actual = label(group, unit)
            if (group.edge == Edge.COMPLETE && actual != slot) deviation = actual
        } else {
            val from = maxOf(0, minOf(gi - 3, groups.size - WINDOW))
            val to = minOf(groups.size, from + WINDOW)
            parts = (from until to).map { label(groups[it], unit) }
            current = gi - from
            before = from > 0
            after = to < groups.size
        }
        val open = group.edge != Edge.COMPLETE || !group.inPattern || deviation != null ||
            (cycle == null && gi == groups.size - 1)
        return CountReadout(
            parts = parts, current = current, isPattern = cycle != null, moreBefore = before, moreAfter = after,
            hitNumber = hitIndex - group.firstHit + 1, groupHits = group.hits,
            status = if (open) CountStatus.GROUP_OPEN else CountStatus.COUNTED,
            deviation = deviation, pGuitar = hit.pGuitar, pStart = group.pStart, pRecur = cycle?.pRecur,
            section = section, groupIndex = gi, hit = hit,
        )
    }

    /** One cycle, starting at the displayed phase. Grid labels come from the first complete group per slot. */
    fun patternLabels(section: Section, unit: CountUnit): List<String> {
        val c = section.cycle ?: return emptyList()
        return (0 until c.period).map { j ->
            val k = (j + c.phase) % c.period
            when (unit) {
                CountUnit.HITS -> c.pattern[k].toString()
                CountUnit.GRID -> section.groups.withIndex()
                    .firstOrNull { (g, grp) -> g % c.period == k && grp.edge == Edge.COMPLETE && grp.inPattern }
                    ?.value?.spanUnits?.toString() ?: "?"
            }
        }
    }

    private fun preview(section: Section, unit: CountUnit): CountReadout {
        val parts = when {
            section.status == SectionStatus.AMBIGUOUS -> emptyList()
            section.cycle != null -> patternLabels(section, unit)
            else -> section.groups.take(WINDOW).map { label(it, unit) }
        }
        return CountReadout(parts, -1, section.cycle != null, false, section.cycle == null && section.groups.size > WINDOW,
            0, 0, CountStatus.UPCOMING, null, null, null, section.cycle?.pRecur, section, -1, null)
    }
}
