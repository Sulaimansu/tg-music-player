package org.sulaimansu.tgmusic

import java.text.Normalizer

/**
 * Duplicate detection. Two tracks are the same song when their normalized title and artist match and
 * either their file sizes are equal (a forwarded copy) or their durations are within 3 seconds
 * (or one of them has no duration). Different durations with different sizes stay separate
 * (live versions, remixes).
 */
object Dedupe {
    /** representative key -> every key in its group (including itself) */
    @Volatile var members: Map<String, List<Track>> = emptyMap()

    private val junk = Regex("""[\(\[][^\)\]]*(official|lyrics?|video|audio|hd|hq|320|kbps|visualizer)[^\)\]]*[\)\]]""")
    private val nonWord = Regex("""[^\p{L}\p{N}]+""")

    fun norm(s: String): String {
        var x = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFKD)
        x = x.replace(Regex("\\p{Mn}+"), "")
        x = junk.replace(x, " ")
        x = nonWord.replace(x, " ").trim()
        return x
    }

    private val keyCache = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>()

    fun nameKeyOf(t: Track): String = nameKey(t)

    private fun nameKey(t: Track): String {
        val raw = t.title + "\u0000" + t.artist
        val c = keyCache[t.key]
        if (c != null && c.first == raw) return c.second
        val k = norm(t.title) + "|" + norm(t.artist)
        keyCache[t.key] = raw to k
        return k
    }

    private fun same(a: Track, b: Track): Boolean {
        if (a.size > 0 && b.size > 0 && a.size == b.size) return true
        if (a.durationSec == 0 || b.durationSec == 0) return true
        return kotlin.math.abs(a.durationSec - b.durationSec) <= 3
    }

    /** Groups tracks; returns one representative per group, preferring downloaded copies. */
    fun group(list: List<Track>, downloaded: Set<String>): List<List<Track>> {
        val buckets = LinkedHashMap<String, MutableList<MutableList<Track>>>()
        for (t in list) {
            val nk = nameKey(t)
            if (nk.startsWith("|")) { // no usable title: never merge
                buckets.getOrPut(t.key) { mutableListOf() }.add(mutableListOf(t)); continue
            }
            val clusters = buckets.getOrPut(nk) { mutableListOf() }
            val c = clusters.firstOrNull { same(it[0], t) }
            if (c != null) c.add(t) else clusters.add(mutableListOf(t))
        }
        return buckets.values.flatten().map { c ->
            c.sortedWith(compareByDescending<Track> { it.key in downloaded }.thenByDescending { it.size })
        }
    }

    fun apply(list: List<Track>, downloaded: Set<String>, hidden: Set<String>, dedupe: Boolean): List<Track> {
        if (!dedupe) {
            members = emptyMap()
            return list.filter { it.key !in hidden }
        }
        val groups = group(list, downloaded).filter { g -> g.none { it.key in hidden } }
        members = groups.associateBy { it[0].key }
        // keep the original ordering of the list
        val reps = groups.map { it[0] }.toSet()
        return list.filter { it in reps }
    }

    fun sourcesOf(t: Track): List<String> =
        members[t.key]?.map { it.chatTitle }?.filter { it.isNotBlank() }?.distinct() ?: emptyList()

    fun isLiked(t: Track, liked: Set<String>): Boolean =
        t.key in liked || (members[t.key]?.any { it.key in liked } ?: false)

    fun keysOf(t: Track): List<String> = members[t.key]?.map { it.key } ?: listOf(t.key)
}
