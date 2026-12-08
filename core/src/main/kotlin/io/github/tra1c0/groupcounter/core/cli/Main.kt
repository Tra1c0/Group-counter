package io.github.tra1c0.groupcounter.core.cli

import io.github.tra1c0.groupcounter.core.Analyzer
import io.github.tra1c0.groupcounter.core.Export
import io.github.tra1c0.groupcounter.core.GroupingMode
import io.github.tra1c0.groupcounter.core.Resampler
import io.github.tra1c0.groupcounter.core.SectionStatus
import io.github.tra1c0.groupcounter.core.WavReader
import java.io.File
import kotlin.system.exitProcess

/**
 * Command line for the measurement run.
 *
 *   predict <wav-dir> <out-dir> [modes]   one prediction JSON per WAV and grouping mode
 *   analyze <wav>...                      one summary line (JSON) per file
 */
fun main(args: Array<String>) {
    when (args.firstOrNull()) {
        "predict" -> predict(File(args[1]), File(args[2]), args.getOrNull(3)?.split(",") ?: GroupingMode.entries.map { it.id })
        "analyze" -> args.drop(1).forEach { analyze(File(it)) }
        else -> {
            System.err.println("usage: predict <wav-dir> <out-dir> [modes] | analyze <wav>...")
            exitProcess(2)
        }
    }
}

private fun load16k(file: File): Pair<FloatArray, Int> {
    val audio = WavReader.read(file)
    val pcm = Resampler.resample(audio.samples, audio.sampleRate, Analyzer.SAMPLE_RATE)
    val durationMs = (audio.samples.size * 1000L / audio.sampleRate).toInt()
    return pcm to durationMs
}

private fun predict(dir: File, out: File, modes: List<String>) {
    val wavs = dir.listFiles { f -> f.name.endsWith(".wav") }!!.sortedBy { it.name }
    for (wav in wavs) {
        val (pcm, durationMs) = load16k(wav)
        val clip = wav.nameWithoutExtension
        val t0 = System.nanoTime()
        var base = Analyzer.analyze(pcm, GroupingMode.BOTH_CYCLE)
        val ms = (System.nanoTime() - t0) / 1e6
        for (m in modes) {
            val mode = GroupingMode.parse(m)
            val a = Analyzer.regroup(base, mode, io.github.tra1c0.groupcounter.core.Corrections())
            val target = File(out, m.replace("+", "_")).apply { mkdirs() }
            File(target, "$clip.json").writeText(Export.prediction(a, clip, durationMs))
        }
        println("$clip analysed in %.1f ms (%.1f s audio)".format(ms, durationMs / 1000.0))
    }
}

private fun analyze(file: File) {
    val (pcm, durationMs) = load16k(file)
    val t0 = System.nanoTime()
    val a = Analyzer.analyze(pcm)
    val ms = (System.nanoTime() - t0) / 1e6
    val labeled = a.sections.filter { it.status == SectionStatus.LABELED }
    println(
        "{\"file\": ${Export.str(file.name)}, \"duration_ms\": $durationMs, \"analysis_ms\": ${"%.1f".format(java.util.Locale.ROOT, ms)}, " +
            "\"candidates\": ${a.candidates.size}, \"hits\": ${a.hits.size}, " +
            "\"hit_times_ms\": ${a.hits.map { it.timeMs }}, " +
            "\"labeled_sections\": ${labeled.size}, \"groups\": ${labeled.sumOf { it.groups.size }}}"
    )
}
