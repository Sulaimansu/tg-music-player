package org.sulaimansu.tgmusic

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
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
    val offlineMode = MutableStateFlow(false) // only show downloaded tracks
    val wifiOnly = MutableStateFlow(true) // explicit downloads only on unmetered networks
    val checkUpdates = MutableStateFlow(true)
    val hideDuplicates = MutableStateFlow(true)
    val saveToDevice = MutableStateFlow(false) // also copy downloads to Downloads/RythmGram
    val language = MutableStateFlow("system") // system, en, ar
    val font = MutableStateFlow("system") // system, cairo, tajawal
    val fontScale = MutableStateFlow("normal") // small, normal, large, xl
    val lyricsOffsetMs = MutableStateFlow(0) // user tweak for synced lyrics, -1000..1000
    val showStory = MutableStateFlow(true) // avatar button in the library header
    val storyHidden = MutableStateFlow(setOf<String>()) // parts of the story card the user turned off
    val artistSort = MutableStateFlow("name_asc") // name_asc, name_desc, count_desc, count_asc
    val coverAccent = MutableStateFlow(true) // player controls take their color from the cover
    val rowSource = MutableStateFlow(false) // show the source chat on song rows
    val storyPulse = MutableStateFlow(true)
    val storyVideo = MutableStateFlow(true)
    val storyParticles = MutableStateFlow("off") // off, embers, ash, snow, fireflies, bubbles
    val trackListening = MutableStateFlow(true) // local listening history for the taste summary
    val onlineLookups = MutableStateFlow(true) // genre (MusicBrainz) and lyrics (LRCLIB)

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        themeMode.value = sp.getString("theme", "system") ?: "system"
        dynamicColor.value = sp.getBoolean("dynamic", Build.VERSION.SDK_INT >= 31)
        amoled.value = sp.getBoolean("amoled", false)
        sortOrder.value = sp.getString("sort", "date_desc") ?: "date_desc"
        autoSync.value = sp.getBoolean("autosync", true)
        minDuration.value = sp.getInt("mindur", 0)
        offlineMode.value = sp.getBoolean("offline", false)
        wifiOnly.value = sp.getBoolean("wifionly", true)
        checkUpdates.value = sp.getBoolean("checkupd", true)
        hideDuplicates.value = sp.getBoolean("hidedup", true)
        saveToDevice.value = sp.getBoolean("savedev", false)
        language.value = sp.getString("lang", "system") ?: "system"
        Lang.code = language.value
        font.value = sp.getString("font", "system") ?: "system"
        fontScale.value = sp.getString("fscale", "normal") ?: "normal"
        onlineLookups.value = sp.getBoolean("online", true)
        trackListening.value = sp.getBoolean("tracklisten", true)
        lyricsOffsetMs.value = sp.getInt("lyroff", 0)
        showStory.value = sp.getBoolean("showstory", true)
        artistSort.value = sp.getString("artsort", "name_asc") ?: "name_asc"
        coverAccent.value = sp.getBoolean("coveracc", true)
        rowSource.value = sp.getBoolean("rowsrc", false)
        storyPulse.value = sp.getBoolean("stpulse", true)
        storyVideo.value = sp.getBoolean("stvideo", true)
        storyParticles.value = sp.getString("stpart", "off") ?: "off"
        storyHidden.value = (sp.getString("storyhide", "") ?: "").split(",").filter { it.isNotEmpty() }.toSet()
    }

    fun setThemeMode(v: String) { themeMode.value = v; sp.edit().putString("theme", v).commit() }
    fun setDynamic(v: Boolean) { dynamicColor.value = v; sp.edit().putBoolean("dynamic", v).commit() }
    fun setAmoled(v: Boolean) { amoled.value = v; sp.edit().putBoolean("amoled", v).commit() }
    fun setHideDuplicates(v: Boolean) { hideDuplicates.value = v; sp.edit().putBoolean("hidedup", v).commit() }
    fun setArtistSort(v: String) { artistSort.value = v; sp.edit().putString("artsort", v).commit() }
    fun setCoverAccent(v: Boolean) { coverAccent.value = v; sp.edit().putBoolean("coveracc", v).commit() }
    fun setRowSource(v: Boolean) { rowSource.value = v; sp.edit().putBoolean("rowsrc", v).commit() }
    fun setStoryPulse(v: Boolean) { storyPulse.value = v; sp.edit().putBoolean("stpulse", v).commit() }
    fun setStoryVideo(v: Boolean) { storyVideo.value = v; sp.edit().putBoolean("stvideo", v).commit() }
    fun setStoryParticles(v: String) { storyParticles.value = v; sp.edit().putString("stpart", v).commit() }
    fun setShowStory(v: Boolean) { showStory.value = v; sp.edit().putBoolean("showstory", v).commit() }
    fun setStoryPart(k: String, show: Boolean) { val n = if (show) storyHidden.value - k else storyHidden.value + k; storyHidden.value = n; sp.edit().putString("storyhide", n.joinToString(",")).commit() }
    fun setLyricsOffset(v: Int) { lyricsOffsetMs.value = v.coerceIn(-1000, 1000); sp.edit().putInt("lyroff", v.coerceIn(-1000, 1000)).commit() }
    fun setTrackListening(v: Boolean) { trackListening.value = v; sp.edit().putBoolean("tracklisten", v).commit() }
    fun setOnlineLookups(v: Boolean) { onlineLookups.value = v; sp.edit().putBoolean("online", v).commit() }
    fun setLanguage(v: String) { language.value = v; Lang.code = v; sp.edit().putString("lang", v).commit() }
    fun setFont(v: String) { font.value = v; sp.edit().putString("font", v).commit() }
    fun setFontScale(v: String) { fontScale.value = v; sp.edit().putString("fscale", v).commit() }
    fun setSaveToDevice(v: Boolean) { saveToDevice.value = v; sp.edit().putBoolean("savedev", v).commit() }
    fun setSort(v: String) { sortOrder.value = v; sp.edit().putString("sort", v).commit() }
    fun setAutoSync(v: Boolean) { autoSync.value = v; sp.edit().putBoolean("autosync", v).commit() }
    fun setMinDuration(v: Int) { minDuration.value = v; sp.edit().putInt("mindur", v).commit() }
    fun setOffline(v: Boolean) { offlineMode.value = v; sp.edit().putBoolean("offline", v).commit() }
    fun setWifiOnly(v: Boolean) { wifiOnly.value = v; sp.edit().putBoolean("wifionly", v).commit() }
    fun setCheckUpdates(v: Boolean) { checkUpdates.value = v; sp.edit().putBoolean("checkupd", v).commit() }
}

/** Offline index of tracks from the chosen sources, stored as JSON files. */
object Library {
    private const val SCHEMA = 3
    private lateinit var dir: File
    val tracks = MutableStateFlow<List<Track>>(emptyList())
    val sources = MutableStateFlow<List<SourceRef>>(emptyList())
    /** Keys of tracks whose audio file is fully stored on the device. */
    val downloaded = MutableStateFlow<Set<String>>(emptySet())
    private var dirtyFlag = false
    private val saver = java.util.concurrent.Executors.newSingleThreadScheduledExecutor()
    @Volatile private var pendingSave: java.util.concurrent.ScheduledFuture<*>? = null
    /** Set when tracks changed (genres, tags). A save follows within a fraction of a second, not on a long timer. */
    var dirty: Boolean
        get() = dirtyFlag
        set(v) {
            dirtyFlag = v
            if (v) {
                pendingSave?.cancel(false)
                pendingSave = saver.schedule({ if (dirtyFlag) runCatching { saveTracks() } }, 400, java.util.concurrent.TimeUnit.MILLISECONDS)
            }
        }
    /** Version of the JSON files' layout. Raise it and add a step in migrate() when a file format changes. */
    private const val DATA_VERSION = 1
    private fun migrate(from: Int) {
        // v0 -> v1: no layout change; this only starts recording the version.
    }
    /** Keys of tracks the user chose to hide. */
    val hidden = MutableStateFlow<Set<String>>(emptySet())

    /** Writes through a temp file and keeps the previous good copy as .bak, so a kill in the middle of a save cannot leave a half-written file. */
    @Synchronized
    fun writeAtomic(name: String, text: String) {
        val f = File(dir, name)
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(text)
        if (f.exists()) { val b = File(dir, "$name.bak"); b.delete(); f.renameTo(b) }
        if (!tmp.renameTo(f)) f.writeText(text)
    }

    /** Reads a JSON file; if it is broken, keeps a copy as .broken and falls back to the .bak. Returns null when nothing usable exists. */
    private fun <T> readJson(name: String, parse: (String) -> T): T? {
        for (n in listOf(name, "$name.tmp", "$name.bak")) {
            val f = File(dir, n)
            if (!f.exists()) continue
            try { return parse(f.readText()) } catch (_: Exception) {
                runCatching { f.copyTo(File(dir, "$n.broken"), overwrite = true) }
            }
        }
        return null
    }

    fun flush() { if (dirty) saveTracks(); }

    @Synchronized
    fun saveHidden() {
        val a = JSONArray()
        for (k in hidden.value) a.put(k)
        writeAtomic("hidden.json", a.toString())
    }

    /** Keys of songs liked with a Telegram heart reaction. */
    val liked = MutableStateFlow<Set<String>>(emptySet())
    /** Keys of songs copied to the public Downloads folder. */
    val saved = MutableStateFlow<Set<String>>(emptySet())

    @Synchronized
    fun saveSet(name: String, s: Set<String>) {
        val a = JSONArray()
        for (k in s) a.put(k)
        writeAtomic(name, a.toString())
    }
    fun setLiked(key: String, yes: Boolean) { runCatching { ListenLog.action(if (yes) "like" else "unlike", key) }; liked.update { if (yes) it + key else it - key }; val s = liked.value; Thread { saveSet("liked.json", s) }.start() }
    /** Playlists. Items carry the Telegram chat and message ids (and title/artist), so a playlist can later be shared as a file and rebuilt on another device. */
    val playlists = MutableStateFlow<List<Playlist>>(emptyList())
    private fun savePlaylists(l: List<Playlist>) {
        val arr = JSONArray()
        for (p in l) {
            val items = JSONArray()
            for (i in p.items) items.put(JSONObject().put("c", i.chatId).put("m", i.messageId).put("t", i.title).put("a", i.artist))
            arr.put(JSONObject().put("id", p.id).put("name", p.name).put("created", p.created).put("items", items))
        }
        writeAtomic("playlists.json", JSONObject().put("v", 1).put("playlists", arr).toString())
    }
    private fun updatePlaylists(f: (List<Playlist>) -> List<Playlist>) {
        val n = f(playlists.value)
        playlists.value = n
        Thread { savePlaylists(n) }.start()
    }
    fun createPlaylist(name: String, tracks: Collection<Track> = emptyList()): String {
        val id = "pl_" + System.currentTimeMillis().toString(36) + (0..999).random()
        updatePlaylists { it + Playlist(id, name.trim(), System.currentTimeMillis(), tracks.map { t -> PItem.of(t) }.distinctBy { i -> i.key }) }
        return id
    }
    fun renamePlaylist(id: String, name: String) = updatePlaylists { l -> l.map { if (it.id == id) it.copy(name = name.trim()) else it } }
    fun deletePlaylist(id: String) = updatePlaylists { l -> l.filter { it.id != id } }
    fun addToPlaylist(id: String, tracks: Collection<Track>) = updatePlaylists { l ->
        l.map { p -> if (p.id != id) p else { val have = p.items.map { it.key }.toSet(); p.copy(items = p.items + tracks.filter { it.key !in have }.map { PItem.of(it) }.distinctBy { it.key }) } }
    }
    fun removeFromPlaylist(id: String, keys: Set<String>) = updatePlaylists { l -> l.map { if (it.id == id) it.copy(items = it.items.filter { i -> i.key !in keys }) else it } }
    fun moveInPlaylist(id: String, key: String, delta: Int) = updatePlaylists { l ->
        l.map { p ->
            if (p.id != id) p else {
                val a = p.items.toMutableList()
                val i = a.indexOfFirst { it.key == key }
                val j = i + delta
                if (i >= 0 && j in a.indices) { val x = a.removeAt(i); a.add(j, x) }
                p.copy(items = a)
            }
        }
    }

    /** Artist merges chosen by the user: normalized artist name -> name to show. Applied when grouping, so re-indexing never undoes it. */
    val artistAliases = MutableStateFlow<Map<String, String>>(emptyMap())
    private fun saveAliases(m: Map<String, String>) {
        val o = JSONObject()
        for ((k, v) in m) o.put(k, v)
        writeAtomic("artist_alias.json", o.toString())
    }
    fun mergeArtists(sourceKeys: Collection<String>, target: String) {
        val m = artistAliases.value + sourceKeys.filter { it.isNotEmpty() && it != "\u0000" }.associateWith { target }
        artistAliases.value = m
        Thread { saveAliases(m) }.start()
    }
    fun unmergeArtists(sourceKeys: Collection<String>) {
        val m = artistAliases.value - sourceKeys.toSet()
        artistAliases.value = m
        Thread { saveAliases(m) }.start()
    }
    /** Play counts per song name key (the same song in several chats counts together). */
    val plays = MutableStateFlow<Map<String, Int>>(emptyMap())
    /** Plays of a song: counted under its name key (same song in several chats) and under its own track key (survives tag edits). */
    fun playsOf(t: Track, m: Map<String, Int>): Int = maxOf(m[Dedupe.nameKeyOf(t)] ?: 0, m["k:" + t.key] ?: 0)
    fun addPlay(nameKey: String, trackKey: String = "") {
        plays.update {
            var r = it + (nameKey to ((it[nameKey] ?: 0) + 1))
            if (trackKey.isNotEmpty()) r = r + ("k:$trackKey" to ((it["k:$trackKey"] ?: 0) + 1))
            r
        }
        val m = plays.value
        Thread { savePlays(m) }.start()
    }
    @Synchronized
    private fun savePlays(m: Map<String, Int>) {
        val o = JSONObject()
        for ((k, v) in m) o.put(k, v)
        writeAtomic("plays.json", o.toString())
    }
    fun markSaved(key: String) { saved.update { it + key }; val s = saved.value; Thread { saveSet("saved.json", s) }.start() }

    fun hide(keys: Collection<String>) { hidden.update { it + keys }; Thread { saveHidden() }.start() }
    fun unhide(keys: Collection<String>) { hidden.update { it - keys.toSet() }; Thread { saveHidden() }.start() }

    fun init(ctx: Context) {
        dir = ctx.filesDir
        val sp = ctx.getSharedPreferences("library", Context.MODE_PRIVATE)
        val old = sp.getInt("schema", 0)
        migrate(sp.getInt("datav", 0))
        // each file loads on its own, so one broken file can never wipe the others
        readJson("sources.json") { txt ->
            val a = JSONArray(txt)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                SourceRef(
                    o.getLong("id"), o.getString("title"), o.getString("kind"),
                    o.optInt("photo", 0),
                    // older indexes lack covers, document audio and the scan mark: rescan once
                    o.optBoolean("synced", false) && old >= SCHEMA,
                    o.optLong("mark", 0L),
                    o.optLong("ls", 0L), o.optInt("rf", 0), o.optLong("rfr", 0L), o.optLong("rm", 0L),
                )
            }
        }?.let { sources.value = it }
        readJson("tracks.json") { txt ->
            val a = JSONArray(txt)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Track(
                    o.getLong("c"), o.getLong("m"), o.getString("t"), o.getString("a"),
                    o.getInt("d"), o.getString("mi"), o.getInt("dt"), o.getString("ct"),
                    o.optInt("f", 0), o.optLong("sz", 0L), o.optInt("cv", 0),
                    o.optString("al", ""), o.optString("gn", ""), o.optInt("yr", 0),
                )
            }
        }?.let { tracks.value = it }
        for ((fn, flow) in listOf("liked.json" to liked, "saved.json" to saved, "hidden.json" to hidden, "downloaded.json" to downloaded)) {
            readJson(fn) { txt -> val a = JSONArray(txt); (0 until a.length()).map { a.getString(it) }.toSet() }?.let { flow.value = it }
        }
        readJson("playlists.json") { txt ->
            val arr = JSONObject(txt).getJSONArray("playlists")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val its = o.getJSONArray("items")
                Playlist(o.getString("id"), o.getString("name"), o.optLong("created", 0L),
                    (0 until its.length()).map { j -> val x = its.getJSONObject(j); PItem(x.getLong("c"), x.getLong("m"), x.optString("t", ""), x.optString("a", "")) })
            }
        }?.let { playlists.value = it }
        readJson("artist_alias.json") { txt -> val o = JSONObject(txt); o.keys().asSequence().associateWith { o.getString(it) } }?.let { artistAliases.value = it }
        readJson("plays.json") { txt -> val o = JSONObject(txt); o.keys().asSequence().associateWith { o.getInt(it) } }?.let { plays.value = it }
        sp.edit().putInt("schema", SCHEMA).putInt("datav", DATA_VERSION).commit()
    }

    @Synchronized
    fun saveSources() {
        val a = JSONArray()
        for (s in sources.value) a.put(
            JSONObject().put("id", s.id).put("title", s.title).put("kind", s.kind)
                .put("photo", s.photoFileId).put("synced", s.fullySynced).put("mark", s.mark)
                .put("ls", s.lastSync).put("rf", s.resumeFilter).put("rfr", s.resumeFrom).put("rm", s.resumeMark),
        )
        writeAtomic("sources.json", a.toString())
    }

    @Synchronized
    fun saveTracks() {
        dirty = false
        val a = JSONArray()
        for (t in tracks.value) a.put(
            JSONObject().put("c", t.chatId).put("m", t.messageId).put("t", t.title).put("a", t.artist)
                .put("d", t.durationSec).put("mi", t.mime).put("dt", t.date).put("ct", t.chatTitle)
                .put("f", t.fileId).put("sz", t.size).put("cv", t.coverFileId)
                .put("al", t.album).put("gn", t.genre).put("yr", t.year),
        )
        writeAtomic("tracks.json", a.toString())
    }

    @Synchronized
    fun saveDownloaded() {
        val a = JSONArray()
        for (k in downloaded.value) a.put(k)
        writeAtomic("downloaded.json", a.toString())
    }

    fun markDownloaded(key: String, yes: Boolean) {
        downloaded.update { if (yes) it + key else it - key }
        if (yes) Export.onDownloaded(key)
    }

    fun updateTrack(key: String, f: (Track) -> Track) {
        tracks.update { l ->
            val i = l.indexOfFirst { it.key == key }
            if (i < 0) l else {
                val n = f(l[i])
                if (n == l[i]) l else {
                    dirty = true
                    l.toMutableList().also { it[i] = n }
                }
            }
        }
    }

    fun clear() {
        tracks.value = emptyList()
        sources.value = emptyList()
        downloaded.value = emptySet()
        saveTracks()
        saveSources()
        saveDownloaded()
    }
}
