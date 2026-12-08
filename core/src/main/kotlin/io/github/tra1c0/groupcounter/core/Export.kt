package io.github.tra1c0.groupcounter.core

/**
 * JSON output in the research-kit formats, without dependencies.
 * - [prediction]: what werkzeuge/auswerten.py reads as prediction.
 * - [reference]: annotation/schema.json v1, so app results can become reference clips.
 */
object Export {
    fun prediction(analysis: SongAnalysis, clipId: String, durationMs: Int = analysis.durationMs): String {
        val onsets = analysis.hits.map { it.timeMs }.filter { it in 0 until durationMs }
        val labeled = analysis.sections.filter { it.status == SectionStatus.LABELED }
        val status = when {
            onsets.isEmpty() -> "no_target"
            labeled.isEmpty() -> "ambiguous"
            else -> "labeled"
        }
        val groups = labeled.flatMap { it.groups }.filter { it.atMs in 0 until durationMs }
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"clip_id\": ").append(str(clipId)).append(",\n")
        sb.append("  \"target\": \"rhythm_guitar.chug\",\n")
        sb.append("  \"status\": ").append(str(status)).append(",\n")
        sb.append("  \"analysis_version\": ").append(str(analysis.version)).append(",\n")
        sb.append("  \"onsets_ms\": ").append(if (status == "no_target") "[]" else onsets.joinToString(", ", "[", "]")).append(",\n")
        sb.append("  \"groups\": [")
        if (status == "labeled") {
            sb.append(groups.joinToString(",", "\n", "\n  ") { g ->
                "    {\"at_ms\": ${g.atMs}, \"hits\": ${g.hits}, \"edge\": ${str(g.edge.json)}, " +
                    "\"span_units\": ${g.spanUnits ?: "null"}, \"p_start\": ${fmt(g.pStart)}, \"in_pattern\": ${g.inPattern}}"
            })
        }
        sb.append("],\n")
        sb.append("  \"hit_probabilities\": ").append(analysis.hits.joinToString(", ", "[", "]") { fmt(it.pGuitar) }).append(",\n")
        sb.append("  \"cycles\": ").append(labeled.mapNotNull { it.cycle }.joinToString(", ", "[", "]") { c ->
            "{\"pattern\": ${c.pattern.joinToString(",", "[", "]")}, \"p_recur\": ${fmt(c.pRecur)}}"
        }).append("\n")
        sb.append("}\n")
        return sb.toString()
    }

    /** One section as reference clip (schema v1). Times relative to [Section.startMs] clip start. */
    fun reference(section: Section, clipId: String, audioFile: String, originMs: Int, durationMs: Int, gridPerQuarter: Int?): String {
        val status = if (section.status == SectionStatus.LABELED) "labeled" else "ambiguous"
        val rel = { t: Int -> (t - originMs).coerceIn(0, durationMs - 1) }
        val sb = StringBuilder()
        sb.append("{\n  \"version\": 1,\n")
        sb.append("  \"clip_id\": ").append(str(clipId)).append(",\n")
        sb.append("  \"target\": \"rhythm_guitar.chug\",\n")
        sb.append("  \"source_kind\": \"own_recording\",\n")
        sb.append("  \"status\": ").append(str(status)).append(",\n")
        sb.append("  \"audio_file\": ").append(str(audioFile)).append(",\n")
        sb.append("  \"origin_ms\": ").append(originMs).append(",\n")
        sb.append("  \"duration_ms\": ").append(durationMs).append(",\n")
        sb.append("  \"grid_per_quarter\": ").append(gridPerQuarter ?: "null").append(",\n")
        sb.append("  \"onsets_ms\": ").append(section.hits.map { rel(it.timeMs) }.distinct().joinToString(", ", "[", "]")).append(",\n")
        sb.append("  \"downbeats_ms\": [],\n")
        sb.append("  \"readings\": [")
        if (status == "labeled") {
            sb.append("\n    {\"id\": \"groupcounter\", \"groups\": [")
            sb.append(section.groups.joinToString(",", "\n", "\n    ") { g ->
                val span = if (gridPerQuarter == null) "null" else (g.spanUnits?.toString() ?: "null")
                "      {\"at_ms\": ${rel(g.atMs)}, \"end_ms\": ${maxOf(rel(g.atMs) + 1, minOf(durationMs, g.endMs - originMs))}, " +
                    "\"hits\": ${g.hits}, \"span_units\": $span, \"edge\": ${str(g.edge.json)}}"
            })
            sb.append("]}\n  ")
        }
        sb.append("]\n}\n")
        return sb.toString()
    }

    private fun fmt(v: Double) = String.format(java.util.Locale.ROOT, "%.3f", v)

    fun str(s: String): String {
        val sb = StringBuilder("\"")
        for (ch in s) when (ch) {
            '"' -> sb.append("\\\"")
            '\\' -> sb.append("\\\\")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            else -> if (ch < ' ') sb.append(String.format("\\u%04x", ch.code)) else sb.append(ch)
        }
        return sb.append('"').toString()
    }
}
