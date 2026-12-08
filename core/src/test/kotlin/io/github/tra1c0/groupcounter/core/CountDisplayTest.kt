package io.github.tra1c0.groupcounter.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CountDisplayTest {
    private fun song(times: List<Int>, accents: Set<Int>, corrections: Corrections = Corrections()): SongAnalysis {
        val hits = times.mapIndexed { i, t ->
            Hit(t, Candidate(0, t / 1000.0, 1.0, if (i in accents) 25.0 else 18.0, 0.9, -5.0), 0.8, false)
        }
        return SongAnalysis(ANALYSIS_VERSION, 4000, emptyList(), hits,
            Grouper.sections(hits, GroupingMode.BOTH_CYCLE, corrections), false)
    }

    // 3+3+2 twice, one 16th = 125 ms, accents on group starts.
    private val times = (0 until 16).map { 500 + it * 125 }
    private val accents = setOf(0, 3, 6, 8, 11, 14)

    @Test
    fun showsPatternWithCurrentGroupAndHit() {
        val a = song(times, accents)
        val r = CountDisplay.at(a, 500 + 4 * 125 + 10, CountUnit.HITS) // fifth attack: group 2, attack 2
        assertEquals(listOf("3", "3", "2"), r.parts)
        assertEquals(1, r.current)
        assertEquals(2, r.hitNumber)
        assertEquals(3, r.groupHits)
        assertEquals(CountStatus.COUNTED, r.status)
        assertEquals(true, r.isPattern)
    }

    @Test
    fun gridUnitsAndRotation() {
        val a = song(times, accents)
        assertEquals(listOf("3", "3", "2"), CountDisplay.at(a, 600, CountUnit.GRID).parts)
        val rotated = song(times, accents, Corrections(rotation = mapOf(500 to 2)))
        val r = CountDisplay.at(rotated, 500 + 10, CountUnit.HITS)
        assertEquals(listOf("2", "3", "3"), r.parts)
        assertEquals(1, r.current)
    }

    @Test
    fun uniformChugsReportGroupingOpen() {
        val a = song(times, emptySet())
        val r = CountDisplay.at(a, 500 + 5 * 125, CountUnit.HITS)
        assertEquals(CountStatus.GROUPING_OPEN, r.status)
        assertEquals(6, r.hitNumber)
        assertEquals(emptyList(), r.parts)
    }

    @Test
    fun countInAndOutside() {
        val a = song(times, accents)
        assertEquals(CountStatus.OUTSIDE, CountDisplay.at(a, 100, CountUnit.HITS).status)
        assertEquals(listOf("3", "3", "2"), CountDisplay.at(a, 100, CountUnit.HITS).parts)
        assertEquals(CountStatus.OUTSIDE, CountDisplay.at(a, 3900, CountUnit.HITS).status)
        assertNull(CountDisplay.at(a, 3900, CountUnit.HITS).section)
    }

    @Test
    fun cutLastGroupIsOpen() {
        val a = song(times.dropLast(1), accents) // 3+3+2+3+3+1
        val r = CountDisplay.at(a, times[14] + 5, CountUnit.HITS)
        assertEquals(CountStatus.GROUP_OPEN, r.status)
        assertEquals(1, r.hitNumber)
    }
}
