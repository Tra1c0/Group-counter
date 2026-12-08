package io.github.tra1c0.groupcounter

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import io.github.tra1c0.groupcounter.core.CountUnit
import io.github.tra1c0.groupcounter.core.Edge
import io.github.tra1c0.groupcounter.core.Grouper
import io.github.tra1c0.groupcounter.core.SectionStatus
import io.github.tra1c0.groupcounter.core.SongAnalysis
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Zoomable timeline: waveform, guitar attacks (accents taller and amber), group bars with
 * their count, open sections, loop region and playhead. Tap an attack to select it, tap
 * elsewhere to seek; drag to scroll, pinch to zoom.
 */
class TimelineView(context: Context) : View(context) {
    interface Listener {
        fun onSeek(ms: Int)
        fun onHitTapped(ms: Int)
    }

    var listener: Listener? = null
    var analysis: SongAnalysis? = null
        set(v) {
            field = v
            accented = HashSet<Int>().also { set ->
                v?.sections?.forEach { s ->
                    val thr = Grouper.accentThreshold(s.hits.map { it.candidate.levelDb }.toDoubleArray())
                    if (thr != null) s.hits.forEach { if (it.candidate.levelDb >= thr) set.add(it.timeMs) }
                }
            }
            invalidate()
        }

    /** Peak per [ENVELOPE_MS] of the analysis signal. */
    var envelope: FloatArray? = null
        set(v) {
            field = v
            envMax = v?.maxOrNull()?.takeIf { it > 0f } ?: 1f
            invalidate()
        }
    var durationMs = 0
    var unit = CountUnit.HITS
        set(v) { field = v; invalidate() }
    var playing = false
    var positionMs = 0
        set(v) {
            field = v
            follow()
            invalidate()
        }
    var loopA = -1
        set(v) { field = v; invalidate() }
    var loopB = -1
        set(v) { field = v; invalidate() }
    var selectedHitMs = -1
        set(v) { field = v; invalidate() }

    private var accented: Set<Int> = emptySet()
    private var envMax = 1f
    private var viewStart = 0.0
    private var msPerPx = 0.0
    private var userScrollUntil = 0L
    private val density = resources.displayMetrics.density

    private val fill = Paint()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2f * density }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 15f * density
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11f * density
        color = 0xFF9E9E9E.toInt()
    }
    private val dashed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        pathEffect = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
    }
    private val rect = RectF()

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            viewStart = clampStart(viewStart + dx * msPerPx)
            userScrollUntil = SystemClock.uptimeMillis() + 3000
            invalidate()
            return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val ms = xToMs(e.x)
            val hit = nearestHit(ms, 28 * density * msPerPx)
            if (hit != null) listener?.onHitTapped(hit) else listener?.onSeek(ms.toInt().coerceIn(0, durationMs))
            return true
        }
    })

    private val scaler = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val focusMs = xToMs(d.focusX)
            msPerPx = clampZoom(msPerPx / d.scaleFactor)
            viewStart = clampStart(focusMs - d.focusX * msPerPx)
            userScrollUntil = SystemClock.uptimeMillis() + 3000
            invalidate()
            return true
        }
    })

    /** Show about [spanMs] across the width, centred on the playhead. */
    fun zoomTo(spanMs: Int) {
        if (width == 0) return
        msPerPx = clampZoom(spanMs.toDouble() / width)
        viewStart = clampStart(positionMs - width * msPerPx * 0.25)
        invalidate()
    }

    fun show(startMs: Int, endMs: Int) {
        if (width == 0) return
        val span = max(1000, endMs - startMs) * 1.2
        msPerPx = clampZoom(span / width)
        viewStart = clampStart(startMs - span * 0.08)
        userScrollUntil = SystemClock.uptimeMillis() + 1500
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (msPerPx == 0.0 && w > 0) msPerPx = 6000.0 / w
        msPerPx = clampZoom(msPerPx)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaler.onTouchEvent(event)
        if (!scaler.isInProgress) gestures.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
        return true
    }

    private fun clampZoom(v: Double): Double {
        val maxPerPx = if (width > 0 && durationMs > 0) max(durationMs.toDouble() / width, 1.0) else 50.0
        return v.coerceIn(0.5, maxPerPx)
    }

    private fun clampStart(v: Double): Double {
        val span = width * msPerPx
        return v.coerceIn(-span * 0.1, max(0.0, durationMs - span * 0.9))
    }

    private fun xToMs(x: Float) = viewStart + x * msPerPx
    private fun msToX(ms: Number) = ((ms.toDouble() - viewStart) / msPerPx).toFloat()

    private fun nearestHit(ms: Double, tolMs: Double): Int? {
        val hits = analysis?.hits ?: return null
        var best: Int? = null
        var bestD = tolMs
        for (h in hits) {
            val d = abs(h.timeMs - ms)
            if (d <= bestD) { bestD = d; best = h.timeMs }
        }
        return best
    }

    private fun follow() {
        if (!playing || width == 0 || SystemClock.uptimeMillis() < userScrollUntil) return
        val span = width * msPerPx
        if (positionMs < viewStart || positionMs > viewStart + span * 0.8) {
            viewStart = clampStart(positionMs - span * 0.2)
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(0xFF121212.toInt())
        if (msPerPx == 0.0) return
        val barTop = 4f * density
        val barBottom = h * 0.22f
        val waveTop = barBottom + 6f * density
        val rulerTop = h - 18f * density
        val waveMid = (waveTop + rulerTop) / 2f
        val t0 = viewStart
        val t1 = viewStart + w * msPerPx
        val a = analysis

        // Sections: background, and the honest "open" state for sections without grouping.
        a?.sections?.forEach { s ->
            if (s.endMs < t0 || s.startMs > t1) return@forEach
            val x0 = msToX(s.startMs - 30)
            val x1 = msToX(s.endMs)
            fill.color = if (s.status == SectionStatus.LABELED) 0xFF1B2631.toInt() else 0xFF2E2414.toInt()
            canvas.drawRect(x0, barTop, x1, rulerTop, fill)
            if (s.status == SectionStatus.AMBIGUOUS) {
                text.color = 0xFFFFB74D.toInt()
                canvas.drawText("Gruppierung offen", ((max(x0, 0f) + min(x1, w)) / 2f), barBottom - 6f * density, text)
            }
        }

        // Loop region.
        if (loopA >= 0) {
            fill.color = 0x3326C6DA
            val xb = if (loopB > loopA) msToX(loopB) else msToX(loopA) + 2f * density
            canvas.drawRect(msToX(loopA), 0f, xb, h, fill)
        }

        // Waveform envelope.
        val env = envelope
        if (env != null) {
            fill.color = 0xFF424242.toInt()
            val half = (rulerTop - waveTop) / 2f
            var x = 0f
            while (x < w) {
                val i0 = ((xToMs(x)) / ENVELOPE_MS).toInt()
                val i1 = ((xToMs(x + 2f)) / ENVELOPE_MS).toInt()
                var peak = 0f
                for (i in max(i0, 0)..min(i1, env.size - 1)) peak = max(peak, env[i])
                val hh = half * (peak / envMax)
                canvas.drawRect(x, waveMid - hh, x + 1.5f, waveMid + hh, fill)
                x += 2f
            }
        }

        // Group bars with counts.
        a?.sections?.forEach { s ->
            if (s.status != SectionStatus.LABELED || s.endMs < t0 || s.startMs > t1) return@forEach
            val cyc = s.cycle
            s.groups.forEachIndexed { gi, g ->
                if (g.endMs < t0 || g.atMs > t1) return@forEachIndexed
                val x0 = msToX(g.atMs) + 1.5f * density
                val x1 = msToX(g.endMs) - 1.5f * density
                rect.set(x0, barTop, max(x0 + 2f, x1), barBottom)
                val open = g.edge != Edge.COMPLETE || !g.inPattern
                if (open) {
                    dashed.color = 0xFFE57373.toInt()
                    canvas.drawRoundRect(rect, 4f * density, 4f * density, dashed)
                } else {
                    fill.color = if (gi % 2 == 0) 0xFF2E7D32.toInt() else 0xFF1565C0.toInt()
                    canvas.drawRoundRect(rect, 4f * density, 4f * density, fill)
                }
                if (cyc != null && Math.floorMod(gi - cyc.phase, cyc.period) == 0) {
                    line.color = 0xFFFFFFFF.toInt()
                    canvas.drawLine(x0 - 1.5f * density, barTop, x0 - 1.5f * density, rulerTop, line)
                }
                val label = if (unit == CountUnit.HITS) g.hits.toString() else (g.spanUnits?.toString() ?: "?")
                if (x1 - x0 > 10f * density) {
                    text.color = 0xFFFFFFFF.toInt()
                    canvas.drawText(label, (x0 + x1) / 2f, (barTop + barBottom) / 2f + text.textSize * 0.35f, text)
                }
            }
        }

        // Guitar attacks.
        a?.sections?.forEach { s ->
            if (s.endMs < t0 || s.startMs > t1) return@forEach
            val top = s.hits.maxOf { it.candidate.levelDb }
            for (hit in s.hits) {
                if (hit.timeMs < t0 - 50 || hit.timeMs > t1 + 50) continue
                val x = msToX(hit.timeMs)
                val rel = ((hit.candidate.levelDb - (top - 24.0)) / 24.0).coerceIn(0.15, 1.0).toFloat()
                val acc = hit.timeMs in accented
                line.color = when {
                    hit.timeMs == selectedHitMs -> 0xFF00E5FF.toInt()
                    acc -> 0xFFFFB300.toInt()
                    hit.gridRescued -> 0xFF9E9E9E.toInt()
                    else -> 0xFFE0E0E0.toInt()
                }
                line.strokeWidth = (if (hit.timeMs == selectedHitMs) 4f else 2f) * density
                canvas.drawLine(x, rulerTop, x, rulerTop - (rulerTop - waveTop) * rel, line)
            }
        }
        line.strokeWidth = 2f * density

        // Ruler.
        val step = rulerStep(w * msPerPx)
        var t = (Math.floor(t0 / step) * step).toLong()
        line.color = 0xFF616161.toInt()
        small.textAlign = Paint.Align.LEFT
        while (t <= t1) {
            if (t >= 0) {
                val x = msToX(t)
                canvas.drawLine(x, rulerTop, x, rulerTop + 5f * density, line)
                canvas.drawText(formatTime(t.toInt(), step < 1000), x + 3f * density, h - 3f * density, small)
            }
            t += step
        }

        // Playhead.
        val px = msToX(positionMs)
        line.color = 0xFFFF5252.toInt()
        canvas.drawLine(px, 0f, px, h, line)
    }

    private fun rulerStep(spanMs: Double): Long {
        val steps = longArrayOf(100, 250, 500, 1000, 2000, 5000, 10000, 30000, 60000)
        return steps.firstOrNull { spanMs / it <= 8 } ?: 120000
    }

    companion object {
        const val ENVELOPE_MS = 10

        fun formatTime(ms: Int, tenths: Boolean = true): String {
            val m = ms / 60000
            val s = (ms / 1000) % 60
            return if (tenths) "%d:%02d,%d".format(m, s, (ms / 100) % 10) else "%d:%02d".format(m, s)
        }
    }
}
