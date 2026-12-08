package io.github.tra1c0.groupcounter

import android.content.Context
import android.net.Uri
import io.github.tra1c0.groupcounter.core.ANALYSIS_VERSION
import io.github.tra1c0.groupcounter.core.CountUnit
import io.github.tra1c0.groupcounter.core.Corrections
import io.github.tra1c0.groupcounter.core.Hit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import kotlin.math.abs

/** Where a song came from; the SHA-256 of the file bytes is the key for saved corrections. */
data class SourceInfo(val uri: Uri, val displayName: String, val sizeBytes: Long, val sha256: String)

/**
 * Saves the user's corrections per file in app storage as JSON, with source, time base and
 * analysis version. Times are ms from the first decoded sample.
 */
object CorrectionStore {
    const val FORMAT = "groupcounter.corrections"
    /** Saved hit times are matched to the current analysis within this tolerance. */
    const val SNAP_MS = 15

    class Loaded(val corrections: Corrections, val unit: CountUnit, val savedVersion: String, val dropped: Int)

    fun sha256(context: Context, uri: Uri, progress: (Double) -> Unit, size: Long): String {
        val md = MessageDigest.getInstance("SHA-256")
        var done = 0L
        context.contentResolver.openInputStream(uri)!!.use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
                done += n
                if (size > 0) progress(done.toDouble() / size)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun file(context: Context, sha: String) = File(File(context.filesDir, "korrekturen"), "$sha.json")

    fun save(context: Context, source: SourceInfo, c: Corrections, unit: CountUnit, decodedRate: Int) {
        val o = JSONObject()
        o.put("format", FORMAT)
        o.put("format_version", 1)
        o.put("analysis_version", ANALYSIS_VERSION)
        o.put("updated_at", Instant.now().toString())
        o.put("source", JSONObject().apply {
            put("display_name", source.displayName)
            put("uri", source.uri.toString())
            put("size_bytes", source.sizeBytes)
            put("sha256", source.sha256)
        })
        o.put("time_base", JSONObject().apply {
            put("unit", "ms")
            put("origin", "first decoded sample of the file (platform decoder, encoder delay not removed)")
            put("decoded_rate_hz", decodedRate)
            put("analysis_rate_hz", 16000)
        })
        o.put("grouping_mode", "both+cycle")
        o.put("count_unit", if (unit == CountUnit.HITS) "hits" else "grid")
        o.put("added_starts_ms", JSONArray(c.addedStarts.sorted()))
        o.put("removed_starts_ms", JSONArray(c.removedStarts.sorted()))
        o.put("rotation", JSONObject().apply { c.rotation.toSortedMap().forEach { (k, v) -> put(k.toString(), v) } })
        val f = file(context, source.sha256)
        f.parentFile!!.mkdirs()
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(o.toString(2))
        if (!tmp.renameTo(f)) {
            f.delete()
            tmp.renameTo(f)
        }
    }

    fun delete(context: Context, sha: String) {
        file(context, sha).delete()
    }

    fun load(context: Context, sha: String, hits: List<Hit>): Loaded? {
        val f = file(context, sha)
        if (!f.isFile) return null
        val o = JSONObject(f.readText())
        if (o.optString("format") != FORMAT) return null
        val times = hits.map { it.timeMs }
        var dropped = 0
        fun snap(t: Int): Int? {
            val best = times.minByOrNull { abs(it - t) }
            return if (best != null && abs(best - t) <= SNAP_MS) best else null.also { dropped++ }
        }
        fun ints(name: String): Set<Int> {
            val a = o.optJSONArray(name) ?: return emptySet()
            return (0 until a.length()).mapNotNull { snap(a.getInt(it)) }.toSet()
        }
        val rot = HashMap<Int, Int>()
        o.optJSONObject("rotation")?.let { r ->
            for (k in r.keys()) snap(k.toInt())?.let { rot[it] = r.getInt(k) }
        }
        val unit = if (o.optString("count_unit") == "grid") CountUnit.GRID else CountUnit.HITS
        return Loaded(Corrections(ints("added_starts_ms"), ints("removed_starts_ms"), rot), unit,
            o.optString("analysis_version"), dropped)
    }
}
