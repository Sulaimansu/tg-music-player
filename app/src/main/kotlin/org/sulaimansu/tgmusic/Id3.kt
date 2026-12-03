package org.sulaimansu.tgmusic

import java.io.RandomAccessFile

/**
 * Reads an embedded cover picture from the START of an audio file (ID3v2 for MP3, PICTURE block for FLAC),
 * so it works on a file that is still downloading as long as the first [avail] bytes are on disk.
 * Returns null when there is no picture or the tag is not fully downloaded yet.
 */
object Id3 {
    fun picture(path: String, avail: Long): ByteArray? = try {
        RandomAccessFile(path, "r").use { f ->
            val head = ByteArray(10)
            if (avail < 10 || f.length() < 10) return null
            f.readFully(head)
            when {
                head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte() -> id3(f, head, avail)
                head[0] == 'f'.code.toByte() && head[1] == 'L'.code.toByte() && head[2] == 'a'.code.toByte() && head[3] == 'C'.code.toByte() -> flac(f, avail)
                else -> null
            }
        }
    } catch (_: Exception) { null }

    private fun synch(b: ByteArray, o: Int) = (b[o].toInt() and 0x7f shl 21) or (b[o + 1].toInt() and 0x7f shl 14) or (b[o + 2].toInt() and 0x7f shl 7) or (b[o + 3].toInt() and 0x7f)
    private fun be32(b: ByteArray, o: Int) = (b[o].toInt() and 0xff shl 24) or (b[o + 1].toInt() and 0xff shl 16) or (b[o + 2].toInt() and 0xff shl 8) or (b[o + 3].toInt() and 0xff)

    private fun id3(f: RandomAccessFile, head: ByteArray, avail: Long): ByteArray? {
        val ver = head[3].toInt()
        val flags = head[5].toInt()
        val size = synch(head, 6)
        if (size <= 0 || size > 16_000_000 || avail < 10L + size || f.length() < 10L + size) return null
        var tag = ByteArray(size)
        f.readFully(tag)
        if (ver < 4 && (flags and 0x80) != 0) {
            val o = java.io.ByteArrayOutputStream(tag.size)
            var i = 0
            while (i < tag.size) { val x = tag[i]; o.write(x.toInt()); if (x == 0xFF.toByte() && i + 1 < tag.size && tag[i + 1] == 0.toByte()) i++; i++ }
            tag = o.toByteArray()
        }
        var p = 0
        if ((flags and 0x40) != 0 && tag.size >= 4) p = if (ver == 4) synch(tag, 0) else be32(tag, 0) + 4
        var best: ByteArray? = null
        var bestType = -1
        val idLen = if (ver == 2) 3 else 4
        val hLen = if (ver == 2) 6 else 10
        while (p + hLen <= tag.size) {
            if (tag[p] == 0.toByte()) break
            val id = String(tag, p, idLen, Charsets.ISO_8859_1)
            val fs = when {
                ver == 2 -> (tag[p + 3].toInt() and 0xff shl 16) or (tag[p + 4].toInt() and 0xff shl 8) or (tag[p + 5].toInt() and 0xff)
                ver == 4 -> synch(tag, p + 4)
                else -> be32(tag, p + 4)
            }
            val body = p + hLen
            if (fs < 0 || body + fs > tag.size) break
            if (id == "APIC" || id == "PIC") {
                var q = body
                var end = body + fs
                if (ver == 4 && (tag[p + 9].toInt() and 0x01) != 0) q += 4
                val enc = tag[q].toInt(); q++
                if (id == "PIC") q += 3 else { while (q < end && tag[q] != 0.toByte()) q++; q++ }
                if (q >= end) { p = body + fs; continue }
                val type = tag[q].toInt() and 0xff; q++
                // description, terminated per encoding
                if (enc == 1 || enc == 2) { while (q + 1 < end && !(tag[q] == 0.toByte() && tag[q + 1] == 0.toByte())) q += 2; q += 2 }
                else { while (q < end && tag[q] != 0.toByte()) q++; q++ }
                if (q < end) {
                    val score = if (type == 3) 2 else if (best == null) 1 else 0
                    if (score > bestType) { best = tag.copyOfRange(q, end); bestType = score }
                }
            }
            p = body + fs
        }
        return best
    }

    private fun flac(f: RandomAccessFile, avail: Long): ByteArray? {
        var pos = 4L
        while (true) {
            if (pos + 4 > avail || pos + 4 > f.length()) return null
            f.seek(pos)
            val h = ByteArray(4); f.readFully(h)
            val last = (h[0].toInt() and 0x80) != 0
            val type = h[0].toInt() and 0x7f
            val len = (h[1].toInt() and 0xff shl 16) or (h[2].toInt() and 0xff shl 8) or (h[3].toInt() and 0xff)
            val bodyEnd = pos + 4 + len
            if (type == 6) {
                if (bodyEnd > avail || bodyEnd > f.length() || len > 16_000_000) return null
                val b = ByteArray(len); f.readFully(b)
                var o = 4
                val ml = be32(b, o); o += 4 + ml
                val dl = be32(b, o); o += 4 + dl + 16
                val n = be32(b, o); o += 4
                if (n <= 0 || o + n > b.size) return null
                return b.copyOfRange(o, o + n)
            }
            if (last) return null
            pos = bodyEnd
        }
    }
}
