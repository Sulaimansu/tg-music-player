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
) {
    val key: String get() = "$chatId:$messageId"
}

data class NowPlaying(
    val hasItem: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val source: String = "",
    val isPlaying: Boolean = false,
    val buffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeat: Int = 0,
)
