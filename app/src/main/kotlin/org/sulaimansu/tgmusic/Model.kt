package org.sulaimansu.tgmusic

/** kind: channel, group, user, bot, saved */
data class ChatItem(
    val id: Long,
    val title: String,
    val kind: String,
    val photoFileId: Int = 0,
)

data class SourceRef(
    val id: Long,
    val title: String,
    val kind: String,
    val photoFileId: Int = 0,
    val fullySynced: Boolean = false,
    /** Highest message id seen by the last completed scan, used to stop incremental syncs early. */
    val mark: Long = 0L,
    /** Epoch millis of the last finished sync of this source. */
    val lastSync: Long = 0L,
    /** Where an unfinished first scan stopped: filter index, next message id, and highest id seen so far. */
    val resumeFilter: Int = 0,
    val resumeFrom: Long = 0L,
    val resumeMark: Long = 0L,
)

data class Track(
    val chatId: Long,
    val messageId: Long,
    val title: String,
    val artist: String,
    val durationSec: Int,
    val mime: String,
    val date: Int,
    val chatTitle: String,
    val fileId: Int = 0,
    val size: Long = 0L,
    val coverFileId: Int = 0,
    val album: String = "",
    val genre: String = "",
    val year: Int = 0,
) {
    val key: String get() = "$chatId:$messageId"
}

data class NowPlaying(
    val hasItem: Boolean = false,
    val key: String = "",
    val title: String = "",
    val artist: String = "",
    val source: String = "",
    val isPlaying: Boolean = false,
    val buffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeat: Int = 0,
    val index: Int = 0,
)

data class QueueEntry(val index: Int, val key: String, val title: String, val artist: String)

/** Inline keyboard button of a bot message. kind: cb (callback), url, other */
class Btn(val text: String, val kind: String, val data: ByteArray?, val url: String)

class BotMsg(
    val id: Long,
    val text: String,
    val outgoing: Boolean,
    val track: Track?,
    val buttons: List<List<Btn>>,
    val date: Int,
)

data class Me(val name: String, val username: String, val bio: String, val photoId: Int, val videoId: Int = 0)

data class PItem(val chatId: Long, val messageId: Long, val title: String, val artist: String) {
    val key: String get() = "$chatId:$messageId"
    companion object { fun of(t: Track) = PItem(t.chatId, t.messageId, t.title, t.artist) }
}
data class Playlist(val id: String, val name: String, val created: Long, val items: List<PItem>)
