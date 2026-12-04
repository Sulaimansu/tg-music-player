package org.sulaimansu.tgmusic

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One saved Home theme (background, widget layout, lyrics style, clock), kept as JSON with defaults for missing keys. */
class HT(val o: JSONObject) {
    fun f(k: String, d: Float) = o.optDouble(k, d.toDouble()).toFloat()
    fun i(k: String, d: Int) = o.optInt(k, d)
    fun s(k: String, d: String) = o.optString(k, d)
    fun b(k: String, d: Boolean) = o.optBoolean(k, d)
    fun l(k: String, d: Long) = o.optLong(k, d)
    val id: String get() = o.optString("id")
    val name: String get() = o.optString("name")
}

/** Themes are stored in home.json (version field, atomic writes with a .bak copy). Pictures, videos and fonts are copied into the app's private folders. */
object HomeStore {
    private const val VERSION = 1
    private lateinit var dir: File
    val themes = MutableStateFlow<List<String>>(emptyList())
    val activeId = MutableStateFlow("")

    fun init(ctx: Context) {
        dir = ctx.filesDir
        var loaded = false
        for (n in listOf("home.json", "home.json.tmp", "home.json.bak")) {
            val f = File(dir, n)
            if (!f.exists()) continue
            try {
                val o = JSONObject(f.readText())
                val arr = o.getJSONArray("themes")
                val l = (0 until arr.length()).map { arr.getJSONObject(it).toString() }
                if (l.isNotEmpty()) { themes.value = l; activeId.value = o.optString("active", HT(JSONObject(l[0])).id); loaded = true; break }
            } catch (_: Exception) {
            }
        }
        if (!loaded) {
            val d = newTheme("Default")
            themes.value = listOf(d.toString()); activeId.value = d.getString("id"); save()
        }
        if (themes.value.none { HT(JSONObject(it)).id == activeId.value }) activeId.value = HT(JSONObject(themes.value[0])).id
    }

    fun newTheme(name: String, from: JSONObject? = null): JSONObject {
        val o = if (from != null) JSONObject(from.toString()) else JSONObject()
        return o.put("id", "t" + System.currentTimeMillis()).put("name", name)
    }

    fun bgDir() = File(dir, "home_bg").also { it.mkdirs() }
    fun fontDir() = File(dir, "fonts").also { it.mkdirs() }

    @Synchronized
    private fun save() {
        try {
            val o = JSONObject().put("v", VERSION).put("active", activeId.value)
                .put("themes", JSONArray(themes.value.map { JSONObject(it) }))
            val text = o.toString()
            val f = File(dir, "home.json")
            val tmp = File(dir, "home.json.tmp")
            tmp.writeText(text)
            if (f.exists()) { val b = File(dir, "home.json.bak"); b.delete(); f.renameTo(b) }
            if (!tmp.renameTo(f)) f.writeText(text)
        } catch (_: Exception) {
        }
    }

    fun active(): HT {
        val s = themes.value.firstOrNull { HT(JSONObject(it)).id == activeId.value } ?: themes.value.firstOrNull()
        return HT(if (s != null) JSONObject(s) else newTheme("Default"))
    }

    /** Changes the active theme and saves. */
    fun update(block: (JSONObject) -> Unit) {
        val id = activeId.value
        themes.value = themes.value.map { s ->
            val o = JSONObject(s)
            if (o.optString("id") == id) { block(o); o.toString() } else s
        }
        save()
    }

    fun setActive(id: String) { activeId.value = id; save() }

    fun add(name: String) {
        val o = newTheme(name, active().o)
        themes.value = themes.value + o.toString(); activeId.value = o.getString("id"); save()
    }

    fun delete(id: String) {
        if (themes.value.size <= 1) return
        val gone = themes.value.firstOrNull { HT(JSONObject(it)).id == id }?.let { HT(JSONObject(it)) }
        themes.value = themes.value.filter { HT(JSONObject(it)).id != id }
        if (activeId.value == id) activeId.value = HT(JSONObject(themes.value[0])).id
        gone?.s("bgFile", "")?.takeIf { it.isNotEmpty() }?.let { f ->
            // the file is removed only when no other theme uses it
            if (themes.value.none { HT(JSONObject(it)).s("bgFile", "") == f }) runCatching { File(bgDir(), f).delete() }
        }
        save()
    }
}
