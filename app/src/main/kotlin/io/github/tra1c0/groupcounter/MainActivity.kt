package io.github.tra1c0.groupcounter

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import io.github.tra1c0.groupcounter.core.ANALYSIS_VERSION
import io.github.tra1c0.groupcounter.core.Analyzer
import io.github.tra1c0.groupcounter.core.CountDisplay
import io.github.tra1c0.groupcounter.core.CountReadout
import io.github.tra1c0.groupcounter.core.CountStatus
import io.github.tra1c0.groupcounter.core.CountUnit
import io.github.tra1c0.groupcounter.core.Corrections
import io.github.tra1c0.groupcounter.core.Cue
import io.github.tra1c0.groupcounter.core.Edge
import io.github.tra1c0.groupcounter.core.Export
import io.github.tra1c0.groupcounter.core.GroupingMode
import io.github.tra1c0.groupcounter.core.Resampler
import io.github.tra1c0.groupcounter.core.Section
import io.github.tra1c0.groupcounter.core.SectionStatus
import io.github.tra1c0.groupcounter.core.SongAnalysis
import java.util.Locale
import java.util.concurrent.CancellationException
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * Workflow: open a file, let it analyse, loop a passage, read the count, correct a boundary,
 * play again. Everything runs on the device; nothing is uploaded.
 */
class MainActivity : Activity(), TimelineView.Listener {
    private val main = Handler(Looper.getMainLooper())
    private val mode = GroupingMode.BOTH_CYCLE
    private lateinit var updater: Updater

    private lateinit var titleText: TextView
    private lateinit var statusText: TextView
    private lateinit var progress: ProgressBar
    private lateinit var countText: TextView
    private lateinit var hitText: TextView
    private lateinit var stateText: TextView
    private lateinit var probText: TextView
    private lateinit var timeline: TimelineView
    private lateinit var playButton: Button
    private lateinit var speedButton: Button
    private lateinit var unitButton: Button
    private lateinit var timeText: TextView
    private lateinit var selectionText: TextView
    private val songControls = ArrayList<View>()

    private var player: Player? = null
    private var decodedRate = 0
    private var base: SongAnalysis? = null
    private var analysis: SongAnalysis? = null
    private var source: SourceInfo? = null
    private var corrections = Corrections()
    private val undo = ArrayDeque<Corrections>()
    private var unit = CountUnit.HITS
    private var selectedHitMs = -1
    private var loopA = -1
    private var loopB = -1
    private var lastReadout: CountReadout? = null
    private var jobToken = 0
    private var pendingExport: String? = null
    private val speeds = floatArrayOf(1f, 0.75f, 0.5f)
    private val speedLabels = arrayOf("1,0×", "0,75×", "0,5×")
    private var speedIndex = 0

    private var focusRequest: AudioFocusRequest? = null

    private val ticker = object : Runnable {
        override fun run() {
            val p = player ?: return
            showPosition(p.positionMs())
            if (p.isPlaying) timeline.postOnAnimation(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        updater = Updater(this)
        setContentView(buildUi())
        setSongControlsEnabled(false)
        showReadout(null)
        handleIntent(intent)
        updater.check(silent = true)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        updater.resume()
    }

    override fun onStop() {
        super.onStop()
        if (player?.isPlaying == true) togglePlay()
    }

    override fun onDestroy() {
        player?.release()
        abandonFocus()
        super.onDestroy()
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) intent.data?.let { open(it) }
    }

    // ---------------------------------------------------------------- UI

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        minWidth = 0
        minimumWidth = 0
        setPadding(dp(12), 0, dp(12), 0)
        setOnClickListener { action() }
    }

    private fun songButton(label: String, action: () -> Unit) = button(label, action).also { songControls.add(it) }

    private fun scrollRow(vararg views: View) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            views.forEach { addView(it) }
        })
    }

    private fun label(sizeSp: Float, color: Int = Color.WHITE) = TextView(this).apply {
        textSize = sizeSp
        setTextColor(color)
        gravity = Gravity.CENTER_HORIZONTAL
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF000000.toInt())
        }
        val pad = dp(10)
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(pad + i.left, pad + i.top, pad + i.right, pad + i.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(pad + insets.systemWindowInsetLeft, pad + insets.systemWindowInsetTop,
                    pad + insets.systemWindowInsetRight, pad + insets.systemWindowInsetBottom)
            }
            insets
        }
        root.fitsSystemWindows = false
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            root.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
        }

        titleText = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.MIDDLE
            text = "Keine Datei"
        }
        lateinit var menuButton: Button
        menuButton = button("⋮") { showMenu(menuButton) }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(titleText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(button("Datei öffnen") { pickFile() })
            addView(menuButton)
        }
        menuButton.contentDescription = "Menü"
        statusText = label(13f, 0xFFB0B0B0.toInt()).apply { gravity = Gravity.START }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            visibility = View.GONE
        }

        countText = label(44f).apply { setTypeface(typeface, Typeface.BOLD) }
        hitText = label(22f)
        stateText = label(16f)
        probText = label(12f, 0xFF9E9E9E.toInt())

        timeline = TimelineView(this).apply { listener = this@MainActivity }

        playButton = songButton("▶  Abspielen") { togglePlay() }
        speedButton = songButton("Tempo 1,0×") { cycleSpeed() }
        timeText = label(14f, 0xFFB0B0B0.toInt())
        val transport = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(songButton("−5 s") { skip(-5000) })
            addView(playButton)
            addView(songButton("+5 s") { skip(5000) })
            addView(timeText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(speedButton)
        }

        val loops = scrollRow(
            songButton("A hier") { setLoopPoint(true) },
            songButton("B hier") { setLoopPoint(false) },
            songButton("Loop Gruppe") { loopGroup() },
            songButton("Loop Muster") { loopPattern() },
            songButton("Loop aus") { setLoop(-1, -1) },
        )
        unitButton = songButton("Einheit: Anschläge") { toggleUnit() }
        val edits = scrollRow(
            songButton("Grenze an/aus") { toggleBoundary() },
            songButton("Teilen") { split() },
            songButton("Verbinden") { merge() },
            songButton("Muster drehen") { rotate() },
            unitButton,
            songButton("Rückgängig") { undoLast() },
            songButton("Zurücksetzen") { resetCorrections() },
        )
        selectionText = label(12f, 0xFF9E9E9E.toInt())

        root.addView(top)
        root.addView(statusText)
        root.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(countText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        root.addView(hitText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(stateText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(probText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        root.addView(timeline, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { bottomMargin = dp(6) })
        root.addView(transport)
        root.addView(loops)
        root.addView(edits)
        root.addView(selectionText)
        return root
    }

    private fun showMenu(anchor: View) {
        val menu = PopupMenu(this, anchor)
        val hasSong = analysis != null
        menu.menu.add(0, 1, 0, "Vorhersage exportieren (JSON)").isEnabled = hasSong
        menu.menu.add(0, 2, 0, "Abschnitt als Referenz exportieren").isEnabled = hasSong
        menu.menu.add(0, 3, 0, "Nach Update suchen")
        menu.menu.add(0, 4, 0, "Über GroupCounter")
        menu.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> exportPrediction()
                2 -> exportReference()
                3 -> updater.check(silent = false)
                4 -> about()
            }
            true
        }
        menu.show()
    }

    private fun setSongControlsEnabled(on: Boolean) = songControls.forEach { it.isEnabled = on }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    // ---------------------------------------------------------------- open + analyse

    private fun pickFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("audio/*")
        startActivityForResult(intent, REQ_OPEN)
    }

    @Deprecated("Framework Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            REQ_OPEN -> {
                runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                open(uri)
            }
            REQ_EXPORT -> {
                val text = pendingExport ?: return
                pendingExport = null
                runCatching {
                    contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }.onSuccess { toast("Gespeichert") }.onFailure { toast("Speichern fehlgeschlagen: ${it.message}") }
            }
        }
    }

    private fun open(uri: Uri) {
        player?.release()
        player = null
        playbackStopped()
        base = null
        analysis = null
        source = null
        undo.clear()
        corrections = Corrections()
        selectedHitMs = -1
        loopA = -1
        loopB = -1
        speedIndex = 0
        speedButton.text = "Tempo 1,0×"
        playButton.text = "▶  Abspielen"
        timeline.analysis = null
        timeline.envelope = null
        timeline.loopA = -1
        timeline.loopB = -1
        timeline.selectedHitMs = -1
        setSongControlsEnabled(false)
        showReadout(null)
        selectionText.text = ""

        val (name, size) = queryName(uri)
        titleText.text = name
        progress.visibility = View.VISIBLE
        progress.progress = 0
        statusText.text = "Lese Datei …"
        val token = ++jobToken
        fun step(label: String, from: Double, to: Double): (Double) -> Unit {
            var last = 0L
            return { f ->
                // A newer file was opened: stop this analysis and free its buffers.
                if (token != jobToken) throw CancellationException()
                val now = SystemClock.uptimeMillis()
                if (now - last > 80 || f >= 1.0) {
                    last = now
                    main.post {
                        if (token == jobToken) {
                            statusText.text = label
                            progress.progress = ((from + (to - from) * f) * 1000).toInt()
                        }
                    }
                }
            }
        }
        thread(name = "gc-analysis") {
            try {
                val t0 = SystemClock.elapsedRealtime()
                val sha = CorrectionStore.sha256(this, uri, step("Prüfsumme …", 0.0, 0.05), size)
                val decoded = AudioDecoder.decode(this, uri, step("Dekodiere …", 0.05, 0.35))
                val mono = decoded.mono()
                val pcm16k = Resampler.resample(mono, decoded.sampleRate, Analyzer.SAMPLE_RATE, step("Bereite Analyse vor …", 0.35, 0.45))
                val envelope = envelope(pcm16k)
                val result = Analyzer.analyze(pcm16k, mode, Corrections(), step("Suche Gitarrenanschläge …", 0.45, 1.0))
                val seconds = (SystemClock.elapsedRealtime() - t0) / 1000.0
                main.post {
                    if (token != jobToken) return@post
                    loaded(SourceInfo(uri, name, size, sha), decoded, envelope, result, seconds)
                }
            } catch (e: CancellationException) {
                // superseded by a newer file
            } catch (e: Throwable) {
                main.post {
                    if (token != jobToken) return@post
                    progress.visibility = View.GONE
                    statusText.text = "Fehler: ${e.message ?: e.javaClass.simpleName}"
                }
            }
        }
    }

    private fun queryName(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment ?: "Audio"
        var size = -1L
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    if (!c.isNull(0)) name = c.getString(0)
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        }
        return name to size
    }

    private fun envelope(pcm16k: FloatArray): FloatArray {
        val step = Analyzer.SAMPLE_RATE * TimelineView.ENVELOPE_MS / 1000
        return FloatArray((pcm16k.size + step - 1) / step) { i ->
            var peak = 0f
            for (k in i * step until minOf(pcm16k.size, (i + 1) * step)) peak = maxOf(peak, abs(pcm16k[k]))
            peak
        }
    }

    private fun loaded(src: SourceInfo, decoded: AudioDecoder.Decoded, envelope: FloatArray, result: SongAnalysis, seconds: Double) {
        source = src
        base = result
        decodedRate = decoded.sampleRate
        val saved = runCatching { CorrectionStore.load(this, src.sha256, result.hits) }.getOrNull()
        val notes = ArrayList<String>()
        if (saved != null) {
            corrections = saved.corrections
            unit = saved.unit
            notes.add("Korrekturen geladen")
            if (saved.savedVersion != ANALYSIS_VERSION) notes.add("aus Analyse ${saved.savedVersion}")
            if (saved.dropped > 0) notes.add("${saved.dropped} passen nicht mehr")
        }
        unitButton.text = if (unit == CountUnit.HITS) "Einheit: Anschläge" else "Einheit: Rasterschritte"
        analysis = Analyzer.regroup(result, mode, corrections)
        player = Player(decoded.pcm, decoded.samples, decoded.channels, decoded.sampleRate).also { p ->
            p.onEnded = {
                playbackStopped()
                showPosition(p.positionMs())
            }
            p.onError = { msg ->
                playbackStopped()
                stateText.text = "Transportfehler: $msg"
                stateText.setTextColor(0xFFE57373.toInt())
            }
            p.onSpeedReset = {
                speedIndex = 0
                speedButton.text = "Tempo " + speedLabels[0]
                toast("Tempo zurück auf 1,0×: Gerät lehnt das gewählte Tempo ab")
            }
        }
        timeline.durationMs = result.durationMs
        timeline.envelope = envelope
        timeline.unit = unit
        timeline.analysis = analysis
        timeline.positionMs = 0
        progress.visibility = View.GONE
        setSongControlsEnabled(true)
        statusText.text = summary(seconds) + (if (notes.isEmpty()) "" else " · " + notes.joinToString(", "))
        showPosition(0)
        analysis?.sections?.firstOrNull { it.status == SectionStatus.LABELED }?.let { timeline.show(it.startMs, minOf(it.endMs, it.startMs + 8000)) }
    }

    private fun summary(seconds: Double? = null): String {
        val a = analysis ?: return ""
        if (a.noTarget) return "Keine Gitarrenanschläge erkannt (Analyse sucht palm-mute/Riff-Anschläge)."
        val labeled = a.sections.count { it.status == SectionStatus.LABELED }
        val open = a.sections.size - labeled
        val t = seconds?.let { " · Analyse %.1f s".format(Locale.GERMAN, it) } ?: ""
        return "${a.hits.size} Anschläge · $labeled Abschnitte gezählt · $open offen$t"
    }

    // ---------------------------------------------------------------- playback

    private fun togglePlay() {
        val p = player ?: return
        if (p.isPlaying) {
            p.pause()
            playbackStopped()
            showPosition(p.positionMs())
        } else {
            requestFocus()
            p.play()
            playButton.text = "❚❚  Pause"
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            timeline.postOnAnimation(ticker)
        }
        timeline.playing = p.isPlaying
    }

    /** UI state after playback stopped for any reason (pause, end, error, new file). */
    private fun playbackStopped() {
        playButton.text = "▶  Abspielen"
        timeline.playing = false
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        abandonFocus()
    }

    private fun skip(deltaMs: Int) {
        val p = player ?: return
        seek((p.positionMs() + deltaMs).coerceIn(0, timeline.durationMs))
    }

    private fun seek(ms: Int) {
        val p = player ?: return
        p.seekMs(ms)
        showPosition(ms)
    }

    private fun cycleSpeed() {
        val p = player ?: return
        val next = (speedIndex + 1) % speeds.size
        if (p.setSpeed(speeds[next])) {
            speedIndex = next
            speedButton.text = "Tempo " + speedLabels[next]
        } else {
            toast("Tempo ${speedLabels[next]} lehnt dieses Gerät ab")
        }
    }

    private fun requestFocus() {
        val am = getSystemService(AudioManager::class.java)
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    main.post { if (player?.isPlaying == true) togglePlay() }
                }
            }
            .build()
        focusRequest = req
        am.requestAudioFocus(req)
    }

    private fun abandonFocus() {
        val req = focusRequest ?: return
        getSystemService(AudioManager::class.java).abandonAudioFocusRequest(req)
        focusRequest = null
    }

    override fun onSeek(ms: Int) {
        seek(ms)
    }

    override fun onHitTapped(ms: Int) {
        selectedHitMs = ms
        timeline.selectedHitMs = ms
        if (player?.isPlaying != true) seek(ms)
        updateSelection()
    }

    // ---------------------------------------------------------------- count display

    private fun showPosition(ms: Int) {
        timeline.playing = player?.isPlaying == true
        timeline.positionMs = ms
        timeText.text = TimelineView.formatTime(ms) + " / " + TimelineView.formatTime(timeline.durationMs, false)
        val a = analysis ?: return
        val r = CountDisplay.at(a, ms, unit)
        // Count-in text depends on the position, not only on the readout.
        if (r != lastReadout || r.status == CountStatus.OUTSIDE || r.status == CountStatus.UPCOMING) showReadout(r)
    }

    private fun showReadout(r: CountReadout?) {
        lastReadout = r
        if (r == null) {
            countText.text = "–"
            hitText.text = if (analysis == null) "Datei öffnen, um zu zählen" else ""
            stateText.text = ""
            probText.text = ""
            return
        }
        val sb = SpannableStringBuilder()
        if (r.moreBefore) sb.append("… + ")
        r.parts.forEachIndexed { i, part ->
            if (i > 0) sb.append(" + ")
            val start = sb.length
            sb.append(part)
            if (i == r.current) {
                val color = if (r.status == CountStatus.GROUP_OPEN) 0xFFE57373.toInt() else 0xFFFFB300.toInt()
                sb.setSpan(ForegroundColorSpan(color), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(RelativeSizeSpan(1.25f), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else if (r.current >= 0) {
                sb.setSpan(ForegroundColorSpan(0xFF9E9E9E.toInt()), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        if (r.moreAfter) sb.append(" + …")
        countText.text = if (sb.isEmpty()) "–" else sb

        val posMs = timeline.positionMs
        hitText.text = when (r.status) {
            CountStatus.NO_GUITAR -> "Keine Gitarre erkannt"
            CountStatus.OUTSIDE, CountStatus.UPCOMING -> r.section?.let { s ->
                val wait = s.hits.first().timeMs - posMs
                if (wait > 0) "Einsatz in %.1f s".format(Locale.GERMAN, wait / 1000.0) else ""
            } ?: ""
            CountStatus.GROUPING_OPEN -> "Anschlag ${r.hitNumber} im Abschnitt"
            CountStatus.GROUP_OPEN -> "${r.hitNumber} gehört · Gruppe offen"
            else -> "Anschlag ${r.hitNumber} von ${r.groupHits}"
        }
        val g = r.section?.groups?.getOrNull(r.groupIndex)
        val (state, color) = when (r.status) {
            CountStatus.NO_GUITAR -> "Nichts zu zählen" to 0xFF9E9E9E.toInt()
            CountStatus.OUTSIDE -> (if (r.section != null) "Nächster Abschnitt" else "Kein Riff an dieser Stelle") to 0xFF9E9E9E.toInt()
            CountStatus.UPCOMING -> (if (r.section?.status == SectionStatus.AMBIGUOUS) "Gleich: Gruppierung offen" else "Gleich geht's los") to 0xFF9E9E9E.toInt()
            CountStatus.GROUPING_OPEN -> "Gruppierung offen – keine Akzente oder Pausen. Grenze selbst setzen." to 0xFFFFB74D.toInt()
            CountStatus.GROUP_OPEN -> "Gruppe offen – " + when {
                r.deviation != null -> "hier ${r.deviation} statt ${r.parts[r.current]}"
                g != null && g.edge != Edge.COMPLETE -> "abgeschnitten"
                g != null && !g.inPattern -> "weicht vom Muster ab"
                else -> "Ende nicht sicher"
            } to 0xFFE57373.toInt()
            CountStatus.COUNTED -> (if (r.isPattern) "Muster bestätigt" else "Gruppen aus " + cueName(r.section)) to 0xFF81C784.toInt()
        }
        stateText.text = state
        stateText.setTextColor(color)
        val probs = ArrayList<String>()
        r.pGuitar?.let { probs.add("Gitarre %.2f".format(Locale.GERMAN, it)) }
        r.pStart?.let { probs.add("Gruppenstart %.2f".format(Locale.GERMAN, it)) }
        r.pRecur?.let { probs.add("Muster %.2f".format(Locale.GERMAN, it)) }
        if (r.section != null && r.section!!.status == SectionStatus.LABELED) probs.add("Grenzen: " + cueName(r.section))
        probText.text = if (probs.isEmpty()) "" else "p " + probs.joinToString(" · ")
    }

    private fun cueName(s: Section?) = when (s?.cue) {
        Cue.ACCENT -> "Akzent"
        Cue.GAP -> "Pause"
        Cue.MANUAL -> "Hand"
        else -> "–"
    }

    // ---------------------------------------------------------------- loops

    private fun setLoop(a: Int, b: Int) {
        loopA = a
        loopB = b
        timeline.loopA = a
        timeline.loopB = b
        player?.setLoop(a, b)
        if (a >= 0 && b > a) timeline.show(a, b)
        player?.let { showPosition(it.positionMs()) }
    }

    private fun setLoopPoint(isA: Boolean) {
        val pos = player?.positionMs() ?: return
        if (isA) {
            loopA = pos
            if (loopB <= pos) loopB = -1
        } else {
            if (loopA < 0 || pos <= loopA) return toast("Erst A vor B setzen")
            loopB = pos
        }
        timeline.loopA = loopA
        timeline.loopB = loopB
        if (loopA >= 0 && loopB > loopA) setLoop(loopA, loopB)
    }

    private fun currentSection(): Section? = lastReadout?.section ?: analysis?.let { CountDisplay.sectionAt(it, timeline.positionMs) }

    private fun loopGroup() {
        val r = lastReadout
        val s = currentSection() ?: return toast("Kein Abschnitt an dieser Stelle")
        val g = r?.section?.groups?.getOrNull(r.groupIndex)
        if (g != null) setLoop(g.atMs, g.endMs) else setLoop(s.startMs, s.endMs)
    }

    private fun loopPattern() {
        val r = lastReadout
        val s = currentSection() ?: return toast("Kein Abschnitt an dieser Stelle")
        val range = if (r != null && r.groupIndex >= 0) CountDisplay.cycleRange(s, r.groupIndex) else null
        if (range == null) {
            toast("Kein bestätigtes Muster – loope den Abschnitt")
            setLoop(s.startMs, s.endMs)
        } else {
            setLoop(s.groups[range.first].atMs, s.groups[range.last].endMs)
        }
    }

    // ---------------------------------------------------------------- corrections

    private fun targetHit(): Int? = selectedHitMs.takeIf { it >= 0 } ?: lastReadout?.hit?.timeMs

    private fun locate(t: Int): Pair<Section, Int>? {
        val a = analysis ?: return null
        for (s in a.sections) {
            val i = s.hits.indexOfFirst { it.timeMs == t }
            if (i >= 0) return s to i
        }
        return null
    }

    private fun isStart(s: Section, i: Int) = s.status == SectionStatus.LABELED && s.groups.any { it.firstHit == i }

    private fun withStart(c: Corrections, t: Int, start: Boolean) =
        if (start) c.copy(addedStarts = c.addedStarts + t, removedStarts = c.removedStarts - t)
        else c.copy(addedStarts = c.addedStarts - t, removedStarts = c.removedStarts + t)

    private fun toggleBoundary() {
        val t = targetHit() ?: return toast("Erst einen Anschlag in der Zeitleiste antippen")
        val (s, i) = locate(t) ?: return
        if (s.hits.size < 3) return toast(SHORT_SECTION)
        if (i == 0) return toast("Der erste Anschlag eines Abschnitts beginnt immer eine Gruppe")
        applyCorrection(withStart(corrections, t, !isStart(s, i)))
    }

    private fun split() {
        val t = targetHit() ?: return toast("Erst einen Anschlag antippen: dort beginnt die neue Gruppe")
        val (s, i) = locate(t) ?: return
        if (s.hits.size < 3) return toast(SHORT_SECTION)
        if (i == 0 || isStart(s, i)) return toast("Hier beginnt schon eine Gruppe")
        applyCorrection(withStart(corrections, t, true))
    }

    private fun merge() {
        val t = targetHit() ?: return toast("Erst einen Anschlag der Gruppe antippen")
        val (s, i) = locate(t) ?: return
        if (s.status != SectionStatus.LABELED) return toast("Gruppierung offen: erst eine Grenze setzen")
        val gi = CountDisplay.groupOfHit(s, i)
        val next = s.groups.getOrNull(gi + 1) ?: return toast("Keine folgende Gruppe in diesem Abschnitt")
        applyCorrection(withStart(corrections, next.atMs, false))
    }

    private fun rotate() {
        val s = currentSection() ?: return toast("Kein Abschnitt an dieser Stelle")
        if (s.cycle == null) return toast("Kein bestätigtes Muster in diesem Abschnitt")
        val old = corrections.rotation[s.startMs] ?: 0
        applyCorrection(corrections.copy(rotation = corrections.rotation + (s.startMs to old + 1)))
    }

    private fun toggleUnit() {
        unit = if (unit == CountUnit.HITS) CountUnit.GRID else CountUnit.HITS
        unitButton.text = if (unit == CountUnit.HITS) "Einheit: Anschläge" else "Einheit: Rasterschritte"
        timeline.unit = unit
        save()
        lastReadout = null
        showPosition(timeline.positionMs)
    }

    private fun undoLast() {
        val prev = undo.removeLastOrNull() ?: return toast("Nichts rückgängig zu machen")
        corrections = prev
        regroup()
    }

    private fun resetCorrections() {
        if (corrections.isEmpty) return toast("Keine Korrekturen gespeichert")
        AlertDialog.Builder(this)
            .setMessage("Alle Korrekturen für diese Datei verwerfen?")
            .setPositiveButton("Verwerfen") { _, _ -> applyCorrection(Corrections()) }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun applyCorrection(c: Corrections) {
        undo.addLast(corrections)
        if (undo.size > 100) undo.removeFirst()
        corrections = c
        regroup()
    }

    private fun regroup() {
        val b = base ?: return
        analysis = Analyzer.regroup(b, mode, corrections)
        timeline.analysis = analysis
        save()
        statusText.text = summary() + if (corrections.isEmpty) "" else " · Korrekturen gespeichert"
        lastReadout = null
        showPosition(player?.positionMs() ?: timeline.positionMs)
        updateSelection()
    }

    private fun save() {
        val src = source ?: return
        runCatching {
            if (corrections.isEmpty && unit == CountUnit.HITS) CorrectionStore.delete(this, src.sha256)
            else CorrectionStore.save(this, src, corrections, unit, decodedRate)
        }.onFailure { toast("Korrekturen nicht gespeichert: ${it.message}") }
    }

    private fun updateSelection() {
        val t = selectedHitMs
        val loc = if (t >= 0) locate(t) else null
        selectionText.text = if (loc == null) "" else {
            val (s, i) = loc
            val kind = if (isStart(s, i)) "beginnt eine Gruppe" else "in einer Gruppe"
            "Auswahl: Anschlag bei ${TimelineView.formatTime(t)} · $kind"
        }
    }

    // ---------------------------------------------------------------- export + about

    private fun baseName() = (source?.displayName ?: "song").substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifEmpty { "song" }

    private fun saveAs(fileName: String, text: String) {
        pendingExport = text
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json")
            .putExtra(Intent.EXTRA_TITLE, fileName)
        startActivityForResult(intent, REQ_EXPORT)
    }

    private fun exportPrediction() {
        val a = analysis ?: return
        saveAs("${baseName()}.prediction.json", Export.prediction(a, baseName()))
    }

    private fun exportReference() {
        val s = currentSection() ?: return toast("Erst zu einem Abschnitt spulen")
        val origin = maxOf(0, s.startMs - 200)
        val duration = minOf(timeline.durationMs, s.endMs + 200) - origin
        val clip = "${baseName()}_${s.startMs}"
        saveAs("$clip.reference.json", Export.reference(s, clip, source?.displayName ?: "", origin, duration, null))
    }

    private fun about() {
        AlertDialog.Builder(this)
            .setTitle("GroupCounter ${BuildConfig.VERSION_NAME}")
            .setMessage(
                "Analyse: $ANALYSIS_VERSION\n\n" +
                    "Zählt Gruppen von Rhythmusgitarren-Anschlägen (z. B. 3 + 3 + 2) offline auf dem Gerät. " +
                    "Grenzen kommen aus Akzenten und Pausen; ohne solche Hinweise bleibt die Gruppierung offen.\n\n" +
                    "Netz: nur für die Update-Prüfung (api.github.com, github.com). Audio verlässt das Gerät nicht.\n\n" +
                    "Quelle: github.com/${BuildConfig.UPDATE_REPO}"
            )
            .setPositiveButton("OK", null)
            .show()
    }

    companion object {
        private const val REQ_OPEN = 1
        private const val REQ_EXPORT = 2
        private const val SHORT_SECTION = "Abschnitt mit weniger als 3 Anschlägen: keine Gruppen möglich"
    }
}
