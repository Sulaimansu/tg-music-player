package org.sulaimansu.tgmusic

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** User settings, persisted in SharedPreferences. */
object Settings {
    private lateinit var sp: SharedPreferences
    val themeMode = MutableStateFlow("system") // system, light, dark
    val dynamicColor = MutableStateFlow(false)
    val amoled = MutableStateFlow(false)
    val sortOrder = MutableStateFlow("date_desc") // date_desc, date_asc, title, artist
    val autoSync = MutableStateFlow(true)
    val minDuration = MutableStateFlow(0) // seconds, tracks shorter than this are hidden

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        themeMode.value = sp.getString("theme", "system") ?: "system"
        dynamicColor.value = sp.getBoolean("dynamic", Build.VERSION.SDK_INT >= 31)
        amoled.value = sp.getBoolean("amoled", false)
        sortOrder.value = sp.getString("sort", "date_desc") ?: "date_desc"
        autoSync.value = sp.getBoolean("autosync", true)
        minDuration.value = sp.getInt("mindur", 0)
    }

    fun setThemeMode(v: String) { themeMode.value = v; sp.edit().putString("theme", v).apply() }
    fun setDynamic(v: Boolean) { dynamicColor.value = v; sp.edit().putBoolean("dynamic", v).apply() }
    fun setAmoled(v: Boolean) { amoled.value = v; sp.edit().putBoolean("amoled", v).apply() }
    fun setSort(v: String) { sortOrder.value = v; sp.edit().putString("sort", v).apply() }
    fun setAutoSync(v: Boolean) { autoSync.value = v; sp.edit().putBoolean("autosync", v).apply() }
    fun setMinDuration(v: Int) { minDuration.value = v; sp.edit().putInt("mindur", v).apply() }
}

/** Offline index of tracks from the chosen sources, stored as JSON files. */
object Library {
    private lateinit var dir: File
    val tracks = MutableStateFlow<List<Track>>(emptyList())
    val sources = MutableStateFlow<List<SourceRef>>(emptyList())

    fun init(ctx: Context) {
        dir = ctx.filesDir
        try {
            val sf = File(dir, "sources.json")
            if (sf.exists()) {
                val a = JSONArray(sf.readText())
                sources.value = (0 until a.length()).map { i ->
                    val o = a.getJSONObject(i)
                    SourceRef(
                        o.getLong("id"), o.getString("title"), o.getString("kind"),
                        o.optInt("photo", 0), o.optBoolean("synced", false),
                    )
                }
            }
            val tf = File(dir, "tracks.json")
            if (tf.exists()) {
                val a = JSONArray(tf.readText())
                tracks.value = (0 until a.length()).map { i ->
                    val o = a.getJSONObject(i)
                    Track(
                        o.getLong("c"), o.getLong("m"), o.getString("t"), o.getString("a"),
                        o.getInt("d"), o.getString("mi"), o.getInt("dt"), o.getString("ct"),
                    )
                }
            }
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun saveSources() {
        val a = JSONArray()
        for (s in sources.value) a.put(
            JSONObject().put("id", s.id).put("title", s.title).put("kind", s.kind)
                .put("photo", s.photoFileId).put("synced", s.fullySynced),
        )
        File(dir, "sources.json").writeText(a.toString())
    }

    @Synchronized
    fun saveTracks() {
        val a = JSONArray()
        for (t in tracks.value) a.put(
            JSONObject().put("c", t.chatId).put("m", t.messageId).put("t", t.title).put("a", t.artist)
                .put("d", t.durationSec).put("mi", t.mime).put("dt", t.date).put("ct", t.chatTitle),
        )
        File(dir, "tracks.json").writeText(a.toString())
    }

    fun clear() {
        tracks.value = emptyList()
        sources.value = emptyList()
        saveTracks()
        saveSources()
    }
}
