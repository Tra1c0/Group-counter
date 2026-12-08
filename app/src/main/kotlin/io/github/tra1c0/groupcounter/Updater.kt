package io.github.tra1c0.groupcounter

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.ProgressBar
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Update check against the latest GitHub release of [BuildConfig.UPDATE_REPO].
 * The APK is downloaded over HTTPS into app cache and handed to the system installer.
 * Android only installs it over this app if it carries the same signing key.
 */
class Updater(private val activity: Activity) {
    data class Release(val version: String, val tag: String, val apkUrl: String, val apkName: String, val notes: String)

    private val main = Handler(Looper.getMainLooper())
    private var pendingInstall: File? = null

    /** Silent checks show nothing unless a newer version exists. */
    fun check(silent: Boolean) {
        val prefs = activity.getSharedPreferences("updates", Activity.MODE_PRIVATE)
        if (silent && System.currentTimeMillis() - prefs.getLong("last_check", 0) < 24 * 3600_000L) return
        thread(name = "gc-update-check") {
            val result = runCatching { latest() }
            if (result.isSuccess) prefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
            main.post {
                if (activity.isFinishing || activity.isDestroyed) return@post
                result.onSuccess { rel ->
                    when {
                        rel != null && isNewer(rel.version, BuildConfig.VERSION_NAME) -> offer(rel)
                        !silent && rel == null -> toast("Noch keine Veröffentlichung mit APK gefunden.")
                        !silent -> toast("Aktuell: ${BuildConfig.VERSION_NAME} ist die neueste Version.")
                    }
                }.onFailure { if (!silent) toast("Update-Prüfung fehlgeschlagen: ${it.message}") }
            }
        }
    }

    /** Call from onResume: continues an install that waited for the "unknown apps" permission. */
    fun resume() {
        val f = pendingInstall ?: return
        if (activity.packageManager.canRequestPackageInstalls()) {
            pendingInstall = null
            install(f)
        }
    }

    private fun latest(): Release? {
        val conn = URL("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest").openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "GroupCounter-Android")
        try {
            if (conn.responseCode == 404) return null
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            val o = JSONObject(conn.inputStream.bufferedReader().readText())
            val tag = o.getString("tag_name")
            val assets = o.getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val name = a.getString("name")
                if (name.endsWith(".apk")) {
                    return Release(tag.removePrefix("v"), tag, a.getString("browser_download_url"), name, o.optString("body"))
                }
            }
            return null
        } finally {
            conn.disconnect()
        }
    }

    private fun offer(rel: Release) {
        AlertDialog.Builder(activity)
            .setTitle("Version ${rel.version} verfügbar")
            .setMessage("Installiert: ${BuildConfig.VERSION_NAME}\n\n${rel.notes.take(800)}")
            .setPositiveButton("Herunterladen") { _, _ -> download(rel) }
            .setNegativeButton("Später", null)
            .show()
    }

    private fun download(rel: Release) {
        val bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            val p = (16 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        val dialog = AlertDialog.Builder(activity)
            .setTitle("Lade ${rel.apkName}")
            .setView(bar)
            .setCancelable(false)
            .show()
        thread(name = "gc-update-download") {
            val dir = File(activity.cacheDir, ApkProvider.DIR).apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val safeName = rel.apkName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val target = File(dir, safeName)
            val result = runCatching {
                var url = URL(rel.apkUrl)
                var conn: HttpURLConnection
                var redirects = 0
                while (true) {
                    conn = url.openConnection() as HttpURLConnection
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = 15_000
                    conn.readTimeout = 30_000
                    conn.setRequestProperty("User-Agent", "GroupCounter-Android")
                    val code = conn.responseCode
                    if (code in 300..399 && redirects++ < 5) {
                        val next = URL(url, conn.getHeaderField("Location"))
                        conn.disconnect()
                        if (next.protocol != "https") throw IOException("Umleitung ohne HTTPS abgelehnt")
                        url = next
                        continue
                    }
                    if (code != 200) throw IOException("HTTP $code")
                    break
                }
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    target.outputStream().use { out ->
                        val buf = ByteArray(1 shl 16)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) main.post { bar.progress = (done * 1000 / total).toInt() }
                        }
                    }
                }
                conn.disconnect()
                if (total > 0 && target.length() != total) throw IOException("Download unvollständig")
                target
            }
            main.post {
                if (activity.isFinishing || activity.isDestroyed) return@post
                runCatching { dialog.dismiss() }
                result.onSuccess { install(it) }.onFailure { toast("Download fehlgeschlagen: ${it.message}") }
            }
        }
    }

    private fun install(apk: File) {
        if (!activity.packageManager.canRequestPackageInstalls()) {
            pendingInstall = apk
            AlertDialog.Builder(activity)
                .setTitle("Installation erlauben")
                .setMessage("Android fragt einmalig, ob GroupCounter Updates installieren darf. Danach geht es automatisch weiter.")
                .setPositiveButton("Einstellungen öffnen") { _, _ ->
                    activity.startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
                    )
                }
                .setNegativeButton("Abbrechen") { _, _ -> pendingInstall = null }
                .show()
            return
        }
        val uri = ApkProvider.uri(activity.packageName, apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, ApkProvider.MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(intent)
    }

    private fun toast(msg: String) = Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()

    companion object {
        /** True when [remote] is a higher version than [local]; a "-dev" or other suffix counts as lower. */
        fun isNewer(remote: String, local: String): Boolean {
            fun parse(v: String): Pair<List<Int>, Boolean> {
                val core = v.substringBefore('-').substringBefore('+')
                val nums = core.split('.').map { it.toIntOrNull() ?: 0 }
                return nums to (core.length != v.length)
            }
            val (r, rPre) = parse(remote)
            val (l, lPre) = parse(local)
            for (i in 0 until maxOf(r.size, l.size)) {
                val a = r.getOrElse(i) { 0 }
                val b = l.getOrElse(i) { 0 }
                if (a != b) return a > b
            }
            return lPre && !rPre
        }
    }
}
