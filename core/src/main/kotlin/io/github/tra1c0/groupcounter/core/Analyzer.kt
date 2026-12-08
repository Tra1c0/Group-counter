package io.github.tra1c0.groupcounter.core

/** Entry point shared by the app and the command line. Input: mono PCM at 16 kHz. */
object Analyzer {
    const val SAMPLE_RATE = HitDetector.SR

    fun analyze(
        pcm16k: FloatArray,
        mode: GroupingMode = GroupingMode.BOTH_CYCLE,
        corrections: Corrections = Corrections(),
        progress: (Double) -> Unit = {},
    ): SongAnalysis {
        val detector = HitDetector(progress)
        val candidates = detector.candidates(pcm16k)
        val hits = HitClassifier.classify(candidates)
        val durationMs = (pcm16k.size * 1000L / SAMPLE_RATE).toInt()
        return SongAnalysis(
            version = ANALYSIS_VERSION,
            durationMs = durationMs,
            candidates = candidates,
            hits = hits,
            sections = if (hits.isEmpty()) emptyList() else Grouper.sections(hits, mode, corrections),
            noTarget = hits.isEmpty(),
        )
    }

    /** Re-run grouping only, e.g. after the user moved a boundary. */
    fun regroup(analysis: SongAnalysis, mode: GroupingMode, corrections: Corrections): SongAnalysis =
        analysis.copy(sections = if (analysis.hits.isEmpty()) emptyList() else Grouper.sections(analysis.hits, mode, corrections))
}
