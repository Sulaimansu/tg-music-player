package org.sulaimansu.tgmusic

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Append-only listening history, one JSON object per line, stored only in the app's private folder.
 * A half-written last line (kill during a write) is skipped by readers. Nothing here uses the network.
 * Fields: v (format), t (start, epoch ms), k (song key), ti/ar (title, artist then), d (duration s), l (listened ms),
 * e (end: "done", "skip_early" under 30 s, "skip", "stop"), h (hour 0-23), w (weekday 1-7), plus action events (a).
 */
object ListenLog {
    private const val VERSION = 1
    private var file: File? = null
    private val lock = Any()

    fun init(ctx: Context) { file = File(ctx.filesDir, "listen.log") }

    private fun append(o: JSONObject) {
        if (!Settings.trackListening.value) return
        val f = file ?: return
        synchronized(lock) {
            try {
                FileOutputStream(f, true).use { out ->
                    out.write((o.toString() + "\n").toByteArray())
                    out.fd.sync()
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun base(t: Long): JSONObject {
        val c = java.util.Calendar.getInstance().apply { timeInMillis = t }
        return JSONObject().put("v", VERSION).put("t", t)
            .put("h", c.get(java.util.Calendar.HOUR_OF_DAY)).put("w", c.get(java.util.Calendar.DAY_OF_WEEK))
    }

    /** One finished or interrupted play of a song. Plays under 3 seconds are ignored. */
    fun play(startMs: Long, key: String, title: String, artist: String, durationSec: Int, listenedMs: Long, ended: String) {
        if (listenedMs < 3000) return
        append(base(startMs).put("k", key).put("ti", title).put("ar", artist).put("d", durationSec).put("l", listenedMs).put("e", ended))
    }

    /** Like, unlike, add to playlist, save, hide, lyrics opened. */
    fun action(kind: String, key: String) {
        append(base(System.currentTimeMillis()).put("a", kind).put("k", key))
    }

    fun clear() { synchronized(lock) { runCatching { file?.delete() } } }

    fun count(): Int = synchronized(lock) { runCatching { file?.takeIf { it.exists() }?.useLines { it.count() } ?: 0 }.getOrDefault(0) }
}
