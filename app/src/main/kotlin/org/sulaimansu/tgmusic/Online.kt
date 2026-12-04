package org.sulaimansu.tgmusic

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

class RateLimited : IOException("rate limited")

class LyricsResult(val plain: String, val synced: List<Pair<Long, String>>, val instrumental: Boolean)

/**
 * Optional online lookups. Only title, artist, album and duration are sent:
 * genre from MusicBrainz (1 request per second, in the background), lyrics from LRCLIB (only when
 * the lyrics view is opened).
 */
object Online {
    private const val UA_BASE = "RythmGram/"
    private val ua get() = "$UA_BASE${BuildConfig.VERSION_NAME} ( https://github.com/Sulaimansu/tg-music-player )"
    private lateinit var dir: File
    private val genres = HashMap<String, String>()
    @Volatile private var lastCall = 0L

    @Synchronized
    fun init(ctx: Context) {
        dir = ctx.filesDir
        try {
            val f = File(dir, "genres.json")
            if (f.exists()) {
                val o = JSONObject(f.readText())
                for (k in o.keys()) genres[k] = o.getString(k)
            }
        } catch (_: Exception) {
        }
    }

    @Synchronized fun cachedGenre(key: String): String? = genres[key]

    @Synchronized fun putGenre(key: String, g: String) { genres[key] = g }

    @Synchronized
    fun saveGenres() {
        val o = JSONObject()
        for ((k, v) in genres) o.put(k, v)
        val tmp = File(dir, "genres.json.tmp"); tmp.writeText(o.toString()); if (!tmp.renameTo(File(dir, "genres.json"))) File(dir, "genres.json").writeText(o.toString())
    }

    @Synchronized fun clearGenreCache() { genres.clear(); File(dir, "genres.json").delete() }

    private fun http(url: String, minGapMs: Long): String? {
        synchronized(this) {
            val wait = lastCall + minGapMs - System.currentTimeMillis()
            if (wait > 0) Thread.sleep(wait)
            lastCall = System.currentTimeMillis()
        }
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.setRequestProperty("User-Agent", ua)
            c.setRequestProperty("Accept", "application/json")
            c.connectTimeout = 15000
            c.readTimeout = 20000
            val code = c.responseCode
            if (code == 404) return null
            if (code == 429 || code == 503) throw RateLimited()
            if (code !in 200..299) throw IOException("HTTP $code")
            return c.inputStream.bufferedReader().readText()
        } finally {
            c.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun lucene(s: String) = s.replace(Regex("""[\\"+\-&|!(){}\[\]^~*?:/]"""), " ").trim()

    private val badTags = setOf(
        "seen live", "favorites", "favourite", "favorite", "male vocalists", "female vocalists", "american", "british",
        "english", "german", "french", "swedish", "canadian", "australian", "love", "male vocalist", "female vocalist",
    )

    private fun pickTag(tags: JSONArray?): String? {
        if (tags == null) return null
        var best: String? = null
        var bestCount = -1
        for (i in 0 until tags.length()) {
            val t = tags.getJSONObject(i)
            val n = t.optString("name").trim().lowercase()
            if (n.isEmpty() || n in badTags || Regex("""\d0s""").containsMatchIn(n) || n.length > 30) continue
            val cnt = t.optInt("count", 0)
            if (cnt > bestCount) { best = n; bestCount = cnt }
        }
        return best?.split(" ")?.joinToString(" ") { w ->
            w.split("-").joinToString("-") { p -> p.replaceFirstChar { c -> c.uppercase() } }
        }
    }

    /** Returns the genre, "" when MusicBrainz has none, throws on network errors. */
    fun lookupGenre(title: String, artist: String): String {
        val a = lucene(artist)
        val q = "recording:\"${lucene(title)}\"" + if (a.isNotEmpty()) " AND artist:\"$a\"" else ""
        val body = http("https://musicbrainz.org/ws/2/recording?query=${enc(q)}&fmt=json&limit=3", 1100)
        if (body != null) {
            val recs = JSONObject(body).optJSONArray("recordings")
            if (recs != null) for (i in 0 until recs.length()) {
                val r = recs.getJSONObject(i)
                if (r.optInt("score", 0) < 85) continue
                pickTag(r.optJSONArray("tags"))?.let { return it }
            }
        }
        if (a.isNotEmpty()) {
            val ab = http("https://musicbrainz.org/ws/2/artist?query=${enc("artist:\"$a\"")}&fmt=json&limit=1", 1100)
            val arr = ab?.let { JSONObject(it).optJSONArray("artists") }
            if (arr != null && arr.length() > 0) {
                val o = arr.getJSONObject(0)
                if (o.optInt("score", 0) >= 90) pickTag(o.optJSONArray("tags"))?.let { return it }
            }
        }
        return ""
    }


    private fun lyricsFile(key: String): File {
        val h = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(File(dir, "lyrics").also { it.mkdirs() }, "$h.json")
    }

    private fun parse(o: JSONObject): LyricsResult {
        val synced = ArrayList<Pair<Long, String>>()
        val rx = Regex("""^\[(\d+):(\d+(?:\.\d+)?)](.*)$""")
        // optString returns the literal "null" for a JSON null; LRCLIB sends plainLyrics/syncedLyrics as null when absent
        val syncedRaw = if (o.isNull("syncedLyrics")) "" else o.optString("syncedLyrics", "")
        for (line in syncedRaw.lines()) {
            val m = rx.find(line.trim()) ?: continue
            val ms = (m.groupValues[1].toLong() * 60_000 + (m.groupValues[2].toDouble() * 1000).toLong())
            synced.add(ms to m.groupValues[3].trim())
        }
        val plainRaw = if (o.isNull("plainLyrics")) "" else o.optString("plainLyrics", "")
        // the "null" check also repairs cached files written before this fix
        return LyricsResult(if (plainRaw == "null") "" else plainRaw, synced, o.optBoolean("instrumental", false))
    }

    class LyricsOutcome(val kind: Int, val result: LyricsResult?) {
        companion object { const val FOUND = 0; const val NONE = 1; const val NO_CONNECTION = 2; const val OFF = 3 }
    }

    private const val NONE_RETRY_MS = 14L * 24 * 3600 * 1000
    private val lyricsLock = Any()

    private fun lyricsKey(title: String, artist: String) = Dedupe.norm(title) + "|" + Dedupe.norm(artist)
    private fun noneFile(key: String) = File(lyricsFile(key).path.removeSuffix(".json") + ".none")

    /** Saved lyrics, or a "no lyrics" answer younger than 14 days. Never touches the network; null when unknown. */
    fun lyricsCached(title: String, artist: String): LyricsOutcome? {
        val key = lyricsKey(title, artist)
        val cf = lyricsFile(key)
        if (cf.exists()) try { return LyricsOutcome(LyricsOutcome.FOUND, parse(JSONObject(cf.readText()))) } catch (_: Exception) {}
        val nf = noneFile(key)
        if (nf.exists() && System.currentTimeMillis() - nf.lastModified() < NONE_RETRY_MS) return LyricsOutcome(LyricsOutcome.NONE, null)
        return null
    }

    /** Deletes every saved lyrics file. Only called from the explicit Clear lyrics action. */
    fun clearLyrics() { File(dir, "lyrics").listFiles()?.forEach { it.delete() } }

    /**
     * Saved lyrics are kept forever. A real "not found" is remembered for 14 days (force = retry now).
     * A network failure is never saved and comes back as NO_CONNECTION.
     */
    fun lyricsFetch(title: String, artist: String, album: String, durationSec: Int, force: Boolean = false): LyricsOutcome = synchronized(lyricsLock) {
        if (!force) lyricsCached(title, artist)?.let { return it }
        val key = lyricsKey(title, artist)
        var netFail = false
        var url = "https://lrclib.net/api/get?track_name=${enc(title)}&artist_name=${enc(artist)}"
        if (album.isNotBlank()) url += "&album_name=${enc(album)}"
        if (durationSec > 0) url += "&duration=$durationSec"
        var obj: JSONObject? = try { http(url, 400)?.let { JSONObject(it) } } catch (_: Exception) { netFail = true; null }
        if (obj == null) {
            val arr = try { http("https://lrclib.net/api/search?track_name=${enc(title)}&artist_name=${enc(artist)}", 400)?.let { JSONArray(it) } } catch (_: Exception) { netFail = true; null }
            if (arr != null) for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val d = o.optDouble("duration", 0.0)
                if (durationSec == 0 || d == 0.0 || kotlin.math.abs(d - durationSec) <= 5) { obj = o; break }
            }
        }
        val o = obj
        if (o == null) {
            if (netFail) return LyricsOutcome(LyricsOutcome.NO_CONNECTION, null)
            runCatching { noneFile(key).writeText(System.currentTimeMillis().toString()) }
            return LyricsOutcome(LyricsOutcome.NONE, null)
        }
        val cf = lyricsFile(key)
        val tmp = File(cf.path + ".tmp")
        runCatching { tmp.writeText(o.toString()); if (!tmp.renameTo(cf)) cf.writeText(o.toString()) }
        runCatching { noneFile(key).delete() }
        return LyricsOutcome(LyricsOutcome.FOUND, parse(o))
    }
}
