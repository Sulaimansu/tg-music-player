package org.sulaimansu.tgmusic

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** The play queue: what was playing, in which order, where. Restored on the next launch, paused. */
object QueueStore {
    private const val VERSION = 1
    private lateinit var file: File

    fun init(ctx: Context) { file = File(ctx.filesDir, "queue.json") }

    class Entry(
        val chatId: Long, val messageId: Long, val title: String, val artist: String,
        val durationSec: Int, val mime: String, val date: Int, val chatTitle: String,
        val size: Long, val coverFileId: Int, val album: String,
    )

    class State(val items: List<Entry>, val index: Int, val positionMs: Long, val shuffle: Boolean, val repeat: Int)

    @Volatile private var pending: State? = null
    private val saver = java.util.concurrent.Executors.newSingleThreadScheduledExecutor()
    private var fut: java.util.concurrent.ScheduledFuture<*>? = null

    /** Debounced: playback events can arrive in bursts; the write lands a moment after the last one. */
    fun saveSoon(s: State) {
        pending = s
        synchronized(this) { fut?.cancel(false); fut = saver.schedule({ flush() }, 500, java.util.concurrent.TimeUnit.MILLISECONDS) }
    }

    @Synchronized fun flush() {
        val s = pending ?: return
        pending = null
        runCatching {
            val arr = JSONArray()
            s.items.forEach { e ->
                arr.put(JSONObject().put("c", e.chatId).put("m", e.messageId).put("t", e.title).put("a", e.artist)
                    .put("d", e.durationSec).put("mi", e.mime).put("da", e.date).put("ct", e.chatTitle)
                    .put("s", e.size).put("cf", e.coverFileId).put("al", e.album))
            }
            val text = JSONObject().put("v", VERSION).put("i", s.index).put("p", s.positionMs).put("sh", s.shuffle).put("r", s.repeat).put("q", arr).toString()
            val tmp = File(file.path + ".tmp")
            tmp.writeText(text)
            if (file.exists()) { val b = File(file.path + ".bak"); b.delete(); file.renameTo(b) }
            if (!tmp.renameTo(file)) file.writeText(text)
        }
    }

    fun load(): State? {
        for (f in listOf(file, File(file.path + ".tmp"), File(file.path + ".bak"))) {
            if (!f.exists()) continue
            try {
                val o = JSONObject(f.readText())
                val arr = o.getJSONArray("q")
                val items = (0 until arr.length()).map { i ->
                    val e = arr.getJSONObject(i)
                    Entry(e.getLong("c"), e.getLong("m"), e.optString("t"), e.optString("a"), e.optInt("d"),
                        e.optString("mi"), e.optInt("da"), e.optString("ct"), e.optLong("s"), e.optInt("cf"), e.optString("al"))
                }
                if (items.isEmpty()) return null
                return State(items, o.optInt("i").coerceIn(0, items.size - 1), o.optLong("p"), o.optBoolean("sh"), o.optInt("r"))
            } catch (_: Exception) {
            }
        }
        return null
    }
}
