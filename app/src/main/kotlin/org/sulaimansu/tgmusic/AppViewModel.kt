package org.sulaimansu.tgmusic

import android.app.Application
import android.content.ComponentName
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dev.g000sha256.tdl.dto.ChatListMain
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.SearchMessagesFilterAudio
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

data class ChatItem(val id: Long, val title: String, val isChannel: Boolean)

data class Track(
    val messageId: Long,
    val fileId: Int,
    val title: String,
    val artist: String,
    val durationSec: Int,
    val mime: String,
)

data class NowPlaying(
    val hasItem: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val isPlaying: Boolean = false,
    val buffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val c get() = Tdl.client

    val chats = MutableStateFlow<List<ChatItem>>(emptyList())
    val selectedChat = MutableStateFlow<ChatItem?>(null)
    val tracks = MutableStateFlow<List<Track>>(emptyList())
    val loading = MutableStateFlow(false)
    val canLoadMore = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val nowPlaying = MutableStateFlow(NowPlaying())

    private var nextFrom = 0L
    private var controller: MediaController? = null

    val authBusy = MutableStateFlow(false)

    init {
        connectPlayer()
    }

    private fun connectPlayer() {
        viewModelScope.launch {
            try {
                val token = SessionToken(
                    getApplication(),
                    ComponentName(getApplication(), MusicService::class.java),
                )
                controller = MediaController.Builder(getApplication(), token).buildAsync().await()
            } catch (e: Exception) {
                error.value = "Player: ${e.message}"
            }
            while (true) {
                refreshNowPlaying()
                delay(500)
            }
        }
    }

    private fun refreshNowPlaying() {
        val p = controller ?: return
        val item = p.currentMediaItem
        nowPlaying.value = NowPlaying(
            hasItem = item != null,
            title = item?.mediaMetadata?.title?.toString().orEmpty(),
            artist = item?.mediaMetadata?.artist?.toString().orEmpty(),
            isPlaying = p.isPlaying,
            buffering = p.playbackState == Player.STATE_BUFFERING,
            positionMs = p.currentPosition.coerceAtLeast(0L),
            durationMs = p.duration.coerceAtLeast(0L),
        )
    }

    // ---- auth ----
    fun submitPhone(phone: String) = auth { c.setAuthenticationPhoneNumber(phoneNumber = phone.trim()).errorOrNull() }
    fun submitCode(code: String) = auth { c.checkAuthenticationCode(code = code.trim()).errorOrNull() }
    fun submitPassword(pw: String) = auth { c.checkAuthenticationPassword(password = pw).errorOrNull() }

    private fun auth(block: suspend () -> String?) {
        viewModelScope.launch {
            authBusy.value = true
            error.value = block()
            authBusy.value = false
        }
    }

    fun logOut() {
        viewModelScope.launch {
            controller?.pause()
            c.logOut()
        }
    }

    // ---- chats ----
    fun loadChats() {
        viewModelScope.launch {
            loading.value = true
            error.value = null
            c.loadChats(chatList = ChatListMain(), limit = 100)
            val ids = c.getChats(chatList = ChatListMain(), limit = 100).valueOrNull()?.chatIds
            if (ids == null) {
                error.value = "Could not load chats"
            } else {
                val items = mutableListOf<ChatItem>()
                for (id in ids) {
                    val chat = c.getChat(chatId = id).valueOrNull() ?: continue
                    when (val t = chat.type) {
                        is ChatTypeSupergroup -> items.add(ChatItem(chat.id, chat.title, t.isChannel))
                        is ChatTypeBasicGroup -> items.add(ChatItem(chat.id, chat.title, false))
                        else -> {}
                    }
                }
                chats.value = items
            }
            loading.value = false
        }
    }

    fun openChat(chat: ChatItem) {
        selectedChat.value = chat
        tracks.value = emptyList()
        nextFrom = 0L
        canLoadMore.value = false
        loadMoreTracks()
    }

    fun closeChat() {
        selectedChat.value = null
    }

    fun loadMoreTracks() {
        val chat = selectedChat.value ?: return
        if (loading.value) return
        viewModelScope.launch {
            loading.value = true
            val r = c.searchChatMessages(
                chatId = chat.id,
                topicId = null,
                query = "",
                senderId = null,
                fromMessageId = nextFrom,
                offset = 0,
                limit = 100,
                filter = SearchMessagesFilterAudio(),
            )
            val found = r.valueOrNull()
            if (found == null) {
                error.value = r.errorOrNull()
            } else {
                val newTracks = found.messages.mapNotNull { m ->
                    val content = m.content as? MessageAudio ?: return@mapNotNull null
                    val a = content.audio
                    Track(
                        messageId = m.id,
                        fileId = a.audio.id,
                        title = a.title.ifBlank { a.fileName }.ifBlank { "Track" },
                        artist = a.performer,
                        durationSec = a.duration,
                        mime = a.mimeType,
                    )
                }
                tracks.value = tracks.value + newTracks
                nextFrom = found.nextFromMessageId
                canLoadMore.value = nextFrom != 0L && newTracks.isNotEmpty()
            }
            loading.value = false
        }
    }

    // ---- playback ----
    fun play(index: Int) {
        val p = controller ?: return
        val list = tracks.value
        if (index !in list.indices) return
        val items = list.map { t ->
            MediaItem.Builder()
                .setMediaId(t.messageId.toString())
                .setUri("tg://file/${t.fileId}")
                .setMimeType(t.mime.ifBlank { null })
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(t.title)
                        .setArtist(t.artist.ifBlank { selectedChat.value?.title })
                        .build(),
                )
                .build()
        }
        p.setMediaItems(items, index, 0L)
        p.prepare()
        p.play()
    }

    fun togglePlay() {
        val p = controller ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.seekToPreviousMediaItem() }
    fun seekTo(ms: Long) { controller?.seekTo(ms) }

    override fun onCleared() {
        controller?.release()
        super.onCleared()
    }
}
