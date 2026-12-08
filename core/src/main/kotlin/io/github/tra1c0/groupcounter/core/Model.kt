package io.github.tra1c0.groupcounter.core

/** Version tag stored with saved corrections; bump when detection or grouping changes results. */
const val ANALYSIS_VERSION = "gc-offline-1"

/** One onset candidate in the guitar band with the features used to classify it. */
data class Candidate(
    val frame: Int,
    val timeSec: Double,
    /** Onset strength of the harmonic guitar band (log spectral flux). */
    val odf: Double,
    /** Harmonic guitar-band level right after the onset, dB. Used as accent measure. */
    val levelDb: Double,
    /** Best normalised autocorrelation of the harmonic guitar-band signal, 0..1. */
    val periodicity: Double,
    /** Harmonic guitar-band RMS relative to the whole signal RMS, dB. */
    val shareDb: Double,
)

/** A candidate accepted as rhythm-guitar attack. */
data class Hit(
    val timeMs: Int,
    val candidate: Candidate,
    /** Probability-like score that this is a guitar attack, 0..1. */
    val pGuitar: Double,
    /** Accepted only because it sits on the local pulse grid. */
    val gridRescued: Boolean,
)

enum class Edge(val json: String) {
    COMPLETE("complete"),
    LEFT_PARTIAL("left_partial"),
    RIGHT_PARTIAL("right_partial"),
    BOTH_PARTIAL("both_partial"),
}

/** Which acoustic cue decided the group boundaries of a section. */
enum class Cue { ACCENT, GAP, NONE, MANUAL }

enum class SectionStatus { LABELED, AMBIGUOUS }

/** Grouping variants, kept for the ablation in the measurement run. */
enum class GroupingMode(val id: String, val useAccent: Boolean, val useGap: Boolean, val useCycle: Boolean) {
    GAP("gap", false, true, false),
    ACCENT("accent", true, false, false),
    BOTH("both", true, true, false),
    BOTH_CYCLE("both+cycle", true, true, true);

    companion object {
        fun parse(id: String) = entries.first { it.id == id }
    }
}

data class Group(
    /** Index of the first hit inside [Section.hits]. */
    val firstHit: Int,
    val hits: Int,
    val atMs: Int,
    /** Exclusive end: next group start, or the estimated end of the last group. */
    val endMs: Int,
    /** Duration in pulse-grid units, null when the grid is unclear. */
    val spanUnits: Int?,
    val edge: Edge,
    /** Probability-like score that this hit starts a group, 0..1. */
    val pStart: Double,
    /** True when the group matches the confirmed cycle at its position. */
    val inPattern: Boolean,
)

data class Cycle(
    /** Number of groups per cycle. */
    val period: Int,
    /** Hit counts of one cycle, starting at [phase]. */
    val pattern: List<Int>,
    /** Index of the group (within the section) where the displayed cycle starts. */
    val phase: Int,
    /** Share of groups that agree with the cycle, 0..1. */
    val pRecur: Double,
    /** At least one full repetition was heard. */
    val confirmed: Boolean,
)

data class Section(
    val startMs: Int,
    val endMs: Int,
    val hits: List<Hit>,
    val status: SectionStatus,
    val cue: Cue,
    val groups: List<Group>,
    val cycle: Cycle?,
    /** Smallest common inter-onset interval in this section, ms. */
    val tatumMs: Double?,
)

data class SongAnalysis(
    val version: String,
    val durationMs: Int,
    val candidates: List<Candidate>,
    val hits: List<Hit>,
    val sections: List<Section>,
    /** True when no window of the song contained enough guitar evidence. */
    val noTarget: Boolean,
)
