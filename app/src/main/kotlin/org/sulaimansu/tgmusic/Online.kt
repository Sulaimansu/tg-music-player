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

    private fun norm(x: String) = x.lowercase().replace(Regex("""\(.*?\)|\[.*?\]"""), " ").replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()

    /**
     * Front cover (500 px) from the Cover Art Archive, only for a strict match: the recording title must equal
     * the song title and the artist credit must contain the song artist. No artist or no match gives null.
     */
    fun lookupCoverArt(title: String, artist: String): ByteArray? {
        val a = lucene(artist)
        val nt = norm(title); val na = norm(artist)
        if (a.isEmpty() || nt.isEmpty() || na.isEmpty()) return null
        val q = "recording:\"${lucene(title)}\" AND artist:\"$a\""
        val body = http("https://musicbrainz.org/ws/2/recording?query=${enc(q)}&fmt=json&limit=5", 1100) ?: return null
        val recs = JSONObject(body).optJSONArray("recordings") ?: return null
        for (i in 0 until recs.length()) {
            val r = recs.getJSONObject(i)
            if (r.optInt("score", 0) < 95) continue
            if (norm(r.optString("title")) != nt) continue
            val ac = r.optJSONArray("artist-credit") ?: continue
            var ok = false
            for (k in 0 until ac.length()) {
                val n = norm(ac.getJSONObject(k).optJSONObject("artist")?.optString("name").orEmpty())
                if (n.isNotEmpty() && (n == na || na.contains(n) || n.contains(na))) ok = true
            }
            if (!ok) continue
            val rels = r.optJSONArray("releases") ?: continue
            for (j in 0 until minOf(rels.length(), 3)) {
                val id = rels.getJSONObject(j).optString("id")
                if (id.isEmpty()) continue
                bytes("https://coverartarchive.org/release/$id/front-500")?.let { return it }
            }
        }
        return null
    }

    private fun bytes(url: String): ByteArray? {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.setRequestProperty("User-Agent", ua)
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.instanceFollowRedirects = true
            if (c.responseCode !in 200..299) return null
            return c.inputStream.readBytes()
        } finally {
            c.disconnect()
        }
    }

    private fun lyricsFile(key: String): File {
        val h = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(File(dir, "lyrics").also { it.mkdirs() }, "$h.json")
    }

    private fun parse(o: JSONObject): LyricsResult {
        val synced = ArrayList<Pair<Long, String>>()
        val rx = Regex("""^\[(\d+):(\d+(?:\.\d+)?)](.*)$""")
        for (line in o.optString("syncedLyrics", "").lines()) {
            val m = rx.find(line.trim()) ?: continue
            val ms = (m.groupValues[1].toLong() * 60_000 + (m.groupValues[2].toDouble() * 1000).toLong())
            synced.add(ms to m.groupValues[3].trim())
        }
        return LyricsResult(o.optString("plainLyrics", ""), synced, o.optBoolean("instrumental", false))
    }

    /** Returns null when LRCLIB has nothing. Cached on the device after the first fetch. */
    fun lookupLyrics(title: String, artist: String, album: String, durationSec: Int): LyricsResult? {
        val key = Dedupe.norm(title) + "|" + Dedupe.norm(artist)
        val cf = lyricsFile(key)
        if (cf.exists()) try { return parse(JSONObject(cf.readText())) } catch (_: Exception) {}
        var url = "https://lrclib.net/api/get?track_name=${enc(title)}&artist_name=${enc(artist)}"
        if (album.isNotBlank()) url += "&album_name=${enc(album)}"
        if (durationSec > 0) url += "&duration=$durationSec"
        var obj: JSONObject? = try { http(url, 400)?.let { JSONObject(it) } } catch (_: Exception) { null }
        if (obj == null) {
            val arr = try { http("https://lrclib.net/api/search?track_name=${enc(title)}&artist_name=${enc(artist)}", 400)?.let { JSONArray(it) } } catch (_: Exception) { null }
            if (arr != null) for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val d = o.optDouble("duration", 0.0)
                if (durationSec == 0 || d == 0.0 || kotlin.math.abs(d - durationSec) <= 5) { obj = o; break }
            }
        }
        val o = obj ?: return null
        cf.writeText(o.toString())
        return parse(o)
    }
}
