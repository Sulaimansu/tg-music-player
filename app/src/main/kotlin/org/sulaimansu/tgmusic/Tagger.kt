package org.sulaimansu.tgmusic

import android.media.MediaMetadataRetriever
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Reads album / genre / year from the tags of a downloaded audio file. */
object Tagger {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun read(path: String, key: String) {
        try {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(path)
                val album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty().trim()
                val genre = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).orEmpty().trim()
                val year = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR).orEmpty().trim()
                    .take(4).toIntOrNull() ?: 0
                val artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty().trim()
                Library.updateTrack(key) { t ->
                    t.copy(
                        album = album.ifBlank { t.album },
                        genre = genre.ifBlank { t.genre },
                        year = if (year > 0) year else t.year,
                        artist = if (t.artist.isBlank() && artist.isNotBlank()) artist else t.artist,
                    )
                }
            } finally {
                r.release()
            }
        } catch (_: Exception) {
        }
    }

    fun readAsync(path: String, key: String) { scope.launch { read(path, key) } }
}
