package io.github.tra1c0.groupcounter.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class GrouperTest {
    private fun hits(times: List<Int>, levels: List<Double>) = times.indices.map { i ->
        Hit(times[i], Candidate(0, times[i] / 1000.0, 1.0, levels[i], 0.9, -5.0), 1.0, false)
    }

    @Test
    fun cycleStrictAndPartialEnd() {
        assertEquals(3, Grouper.findCycle(listOf(3, 3, 2, 3, 3, 2))!!.period)
        assertEquals(listOf(3, 3, 2), Grouper.findCycle(listOf(3, 3, 2, 3, 3, 1))!!.pattern)
        assertEquals(6, Grouper.findCycle(listOf(3, 3, 2, 2, 2, 4, 3, 3, 2, 2, 2, 4))!!.period)
        assertNull(Grouper.findCycle(listOf(3, 2)))
    }

    @Test
    fun cycleToleratesOneDeviationInLongSections() {
        val c = assertNotNull(Grouper.findCycle(listOf(3, 3, 2, 3, 3, 2, 3, 2, 2, 3, 3, 2, 3, 3, 2, 3)))
        assertEquals(listOf(3, 3, 2), c.pattern)
    }

    @Test
    fun accentsDecideGroupsEvenWithRests() {
        // 5+3 grid units with hits on 0,1,3 | 5,6 (research kit case 03), accents on group starts.
        val grid = listOf(0, 1, 3, 5, 6, 8, 9, 11, 13, 14).map { 80 + it * 118 }
        val lv = listOf(25.0, 18.0, 18.0, 25.0, 18.0, 25.0, 18.0, 18.0, 25.0, 18.0)
        val s = Grouper.groupSection(hits(grid, lv), GroupingMode.BOTH_CYCLE)
        assertEquals(listOf(3, 2, 3, 2), s.groups.map { it.hits })
        assertEquals(listOf(5, 3, 5, 3), s.groups.map { it.spanUnits })
        assertEquals(Cue.ACCENT, s.cue)
    }

    @Test
    fun uniformChugsStayOpenUntilTheUserSetsBoundaries() {
        val t = (0 until 16).map { 80 + it * 125 }
        val lv = List(16) { 18.0 }
        val open = Grouper.groupSection(hits(t, lv), GroupingMode.BOTH_CYCLE)
        assertEquals(SectionStatus.AMBIGUOUS, open.status)
        val fixed = Grouper.groupSection(hits(t, lv), GroupingMode.BOTH_CYCLE, Corrections(addedStarts = setOf(t[3], t[6], t[8], t[11], t[14])))
        assertEquals(listOf(3, 3, 2, 3, 3, 2), fixed.groups.map { it.hits })
        assertEquals(Cue.MANUAL, fixed.cue)
    }

    @Test
    fun rotationShiftsDisplayedPhase() {
        val t = (0 until 16).map { 80 + it * 125 }
        val lv = (0 until 16).map { if (it in setOf(0, 3, 6, 8, 11, 14)) 25.0 else 18.0 }
        val s = Grouper.groupSection(hits(t, lv), GroupingMode.BOTH_CYCLE, Corrections(rotation = mapOf(t[0] to 2)))
        assertEquals(2, s.cycle!!.phase)
    }
}
