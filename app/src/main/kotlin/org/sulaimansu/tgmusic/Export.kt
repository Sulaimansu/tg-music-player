package org.sulaimansu.tgmusic

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import dev.g000sha256.tdl.TdlResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Copies cached songs into Downloads/RythmGram through MediaStore (no storage permission needed on Android 10+). */
object Export {
    private lateinit var ctx: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = HashSet<String>()
    val note = MutableStateFlow<String?>(null)

    fun init(c: Context) { ctx = c.applicationContext }

    fun onDownloaded(key: String) {
        if (!Settings.saveToDevice.value || key in Library.saved.value) return
        val t = Library.tracks.value.firstOrNull { it.key == key } ?: return
        scope.launch { save(t) }
    }

    fun saveAll(list: List<Track>) {
        scope.launch {
            var ok = 0
            var fail: String? = null
            for ((i, t) in list.withIndex()) {
                note.value = "Saving ${i + 1}/${list.size}"
                val r = save(t)
                if (r == null) ok++ else { fail = r; if (Build.VERSION.SDK_INT < 29) break }
            }
            note.value = "Saved $ok of ${list.size}" + (fail?.let { " ($it)" } ?: "")
        }
    }

    /** Returns null on success or when already saved, otherwise a short reason. */
    suspend fun save(t: Track): String? {
        if (Build.VERSION.SDK_INT < 29) return "Needs Android 10 or newer"
        if (t.key in Library.saved.value) return null
        synchronized(inFlight) { if (!inFlight.add(t.key)) return null }
        try {
            val path = downloadTrackFile(t, 16) ?: return "download failed"
            val src = File(path)
            val ext = src.extension.ifBlank { t.mime.substringAfter('/', "mp3").substringBefore(';') }
            val base = listOf(t.artist, t.title).filter { it.isNotBlank() }.joinToString(" - ").ifBlank { "track" }
                .replace(Regex("""[\\/:*?"<>|\u0000-\u001f]"""), "_").take(120)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$base.$ext")
                put(MediaStore.MediaColumns.MIME_TYPE, t.mime.ifBlank { "audio/mpeg" })
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/RythmGram")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val res = ctx.contentResolver
            val uri = res.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return "could not create file"
            try {
                res.openOutputStream(uri)?.use { out -> src.inputStream().use { it.copyTo(out) } } ?: return "could not write"
                res.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) {
                res.delete(uri, null, null)
                return e.message ?: "write failed"
            }
            Library.markSaved(t.key)
            return null
        } finally {
            synchronized(inFlight) { inFlight.remove(t.key) }
        }
    }
}
