package org.sulaimansu.tgmusic

import android.app.Application
import android.content.ComponentName
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.ChatList
import dev.g000sha256.tdl.dto.ChatListArchive
import dev.g000sha256.tdl.dto.ChatListFolder
import dev.g000sha256.tdl.dto.ChatListMain
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.SearchMessagesFilterAudio
import dev.g000sha256.tdl.dto.UserTypeBot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val c get() = Tdl.client

    val tracks = Library.tracks
    val sources = Library.sources

    val chats = MutableStateFlow<List<ChatItem>>(emptyList())
    val chatsLoading = MutableStateFlow(false)
    val folderId = MutableStateFlow<Int?>(null) // null = all chats
    val searchResults = MutableStateFlow<List<ChatItem>>(emptyList())
    val syncing = MutableStateFlow<String?>(null)
    val error = MutableStateFlow<String?>(null)
    val nowPlaying = MutableStateFlow(NowPlaying())
    val authBusy = MutableStateFlow(false)

    private var controller: MediaController? = null
    private var syncJob: Job? = null
    private var searchJob: Job? = null
    private var chatsJob: Job? = null
    private val chatCache = HashMap<Long, ChatItem>()
    private var meId = 0L
    private val avatars = LruCache<Int, ImageBitmap>(300)

    init {
        connectPlayer()
        viewModelScope.launch {
            // Start an automatic sync once Telegram is ready.
            Tdl.auth.collect { st ->
                if (st is dev.g000sha256.tdl.dto.AuthorizationStateReady) {
                    meId = (c.getMe() as? TdlResult.Success)?.result?.id ?: 0L
                    if (Settings.autoSync.value) sync(full = false)
                }
            }
        }
    }

    // ---- player connection ----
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
            source = item?.mediaMetadata?.albumTitle?.toString().orEmpty(),
            isPlaying = p.isPlaying,
            buffering = p.playbackState == Player.STATE_BUFFERING,
            positionMs = p.currentPosition.coerceAtLeast(0L),
            durationMs = p.duration.coerceAtLeast(0L),
            shuffle = p.shuffleModeEnabled,
            repeat = p.repeatMode,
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
            controller?.clearMediaItems()
            Library.clear()
            c.logOut()
        }
    }

    // ---- chats and folders ----
    private suspend fun toChatItem(chat: Chat): ChatItem? {
        chatCache[chat.id]?.let { return it }
        val photo = chat.photo?.small?.id ?: 0
        val item = when (val t = chat.type) {
            is ChatTypeSupergroup -> ChatItem(chat.id, chat.title, if (t.isChannel) "channel" else "group", photo)
            is ChatTypeBasicGroup -> ChatItem(chat.id, chat.title, "group", photo)
            is ChatTypePrivate -> {
                val kind = if (t.userId == meId) "saved" else {
                    val u = (c.getUser(userId = t.userId) as? TdlResult.Success)?.result
                    if (u?.type is UserTypeBot) "bot" else "user"
                }
                ChatItem(chat.id, if (kind == "saved") "Saved Messages" else chat.title, kind, photo)
            }
            else -> null
        }
        if (item != null) chatCache[chat.id] = item
        return item
    }

    private suspend fun chatsOf(list: ChatList): List<Long> {
        for (i in 0 until 12) {
            if (c.loadChats(chatList = list, limit = 100) is TdlResult.Failure) break
        }
        return (c.getChats(chatList = list, limit = 2000) as? TdlResult.Success)?.result?.chatIds?.toList().orEmpty()
    }

    fun loadChats(folder: Int? = folderId.value) {
        folderId.value = folder
        chatsJob?.cancel()
        chatsJob = viewModelScope.launch {
            chatsLoading.value = true
            error.value = null
            if (meId == 0L) meId = (c.getMe() as? TdlResult.Success)?.result?.id ?: 0L
            val ids = LinkedHashSet<Long>()
            if (folder == null) {
                ids.addAll(chatsOf(ChatListMain()))
                ids.addAll(chatsOf(ChatListArchive()))
            } else {
                ids.addAll(chatsOf(ChatListFolder(chatFolderId = folder)))
            }
            val out = ArrayList<ChatItem>()
            for (id in ids) {
                val chat = (c.getChat(chatId = id) as? TdlResult.Success)?.result ?: continue
                toChatItem(chat)?.let { out.add(it) }
            }
            chats.value = out
            chatsLoading.value = false
        }
    }

    fun searchSources(q: String) {
        searchJob?.cancel()
        if (q.trim().length < 2) {
            searchResults.value = emptyList()
            return
        }
        searchJob = viewModelScope.launch {
            delay(350)
            val ids = LinkedHashSet<Long>()
            (c.searchChats(query = q, typeFilter = null, limit = 30) as? TdlResult.Success)?.result?.chatIds?.let { ids.addAll(it.toList()) }
            (c.searchChatsOnServer(query = q, typeFilter = null, limit = 30) as? TdlResult.Success)?.result?.chatIds?.let { ids.addAll(it.toList()) }
            (c.searchPublicChats(query = q, typeFilter = null) as? TdlResult.Success)?.result?.chatIds?.let { ids.addAll(it.toList()) }
            val out = ArrayList<ChatItem>()
            for (id in ids) {
                val chat = (c.getChat(chatId = id) as? TdlResult.Success)?.result ?: continue
                toChatItem(chat)?.let { out.add(it) }
            }
            searchResults.value = out
        }
    }

    suspend fun avatar(fileId: Int): ImageBitmap? {
        if (fileId == 0) return null
        avatars.get(fileId)?.let { return it }
        val r = c.downloadFile(fileId = fileId, priority = 1, offset = 0L, limit = 0L, synchronous = true)
        val path = (r as? TdlResult.Success)?.result?.local?.path?.takeIf { it.isNotEmpty() } ?: return null
        val bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) }?.asImageBitmap() ?: return null
        avatars.put(fileId, bmp)
        return bmp
    }

    // ---- sources and sync ----
    fun toggleSource(item: ChatItem) {
        val cur = sources.value
        if (cur.any { it.id == item.id }) {
            Library.sources.value = cur.filter { it.id != item.id }
            Library.tracks.value = Library.tracks.value.filter { it.chatId != item.id }
            viewModelScope.launch(Dispatchers.IO) { Library.saveSources(); Library.saveTracks() }
        } else {
            Library.sources.value = cur + SourceRef(item.id, item.title, item.kind, item.photoFileId)
            viewModelScope.launch(Dispatchers.IO) { Library.saveSources() }
            sync(full = false)
        }
    }

    fun rebuildIndex() {
        Library.sources.value = Library.sources.value.map { it.copy(fullySynced = false) }
        Library.tracks.value = emptyList()
        sync(full = true)
    }

    fun clearIndex() {
        syncJob?.cancel()
        Library.sources.value = Library.sources.value.map { it.copy(fullySynced = false) }
        Library.tracks.value = emptyList()
        viewModelScope.launch(Dispatchers.IO) { Library.saveSources(); Library.saveTracks() }
    }

    fun sync(full: Boolean) {
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch {
            val list = Library.sources.value
            for ((i, src) in list.withIndex()) {
                syncing.value = "${i + 1}/${list.size}  ${src.title}"
                syncSource(src, full)
            }
            syncing.value = null
        }
    }

    private suspend fun syncSource(src: SourceRef, full: Boolean) {
        c.getChat(chatId = src.id)
        val known = HashSet<String>()
        Library.tracks.value.forEach { if (it.chatId == src.id) known.add(it.key) }
        val incremental = !full && src.fullySynced
        var from = 0L
        var completed = false
        val added = ArrayList<Track>()
        while (true) {
            val r = c.searchChatMessages(
                chatId = src.id,
                topicId = null,
                query = "",
                senderId = null,
                fromMessageId = from,
                offset = 0,
                limit = 100,
                filter = SearchMessagesFilterAudio(),
            )
            val found = (r as? TdlResult.Success)?.result
            if (found == null) {
                error.value = r.errorOrNull()
                break
            }
            if (found.messages.isEmpty()) { completed = true; break }
            val fresh = found.messages.mapNotNull { toTrack(it, src) }.filter { known.add(it.key) }
            added.addAll(fresh)
            syncing.value = "${src.title}: ${known.size}"
            if (added.isNotEmpty() && fresh.isNotEmpty()) {
                // publish progress so tracks appear while syncing
                Library.tracks.value = Library.tracks.value + fresh
            }
            if (incremental && fresh.isEmpty()) { completed = true; break }
            from = found.nextFromMessageId
            if (from == 0L) { completed = true; break }
        }
        if (completed) {
            Library.sources.value = Library.sources.value.map { if (it.id == src.id) it.copy(fullySynced = true) else it }
        }
        withContext(Dispatchers.IO) { Library.saveTracks(); Library.saveSources() }
    }

    private fun toTrack(m: Message, src: SourceRef): Track? {
        val a = (m.content as? MessageAudio)?.audio ?: return null
        val name = a.fileName.substringBeforeLast('.')
        return Track(
            chatId = m.chatId,
            messageId = m.id,
            title = a.title.ifBlank { name }.ifBlank { "Track" },
            artist = a.performer,
            durationSec = a.duration,
            mime = a.mimeType,
            date = m.date,
            chatTitle = src.title,
        )
    }

    // ---- playback ----
    fun playQueue(list: List<Track>, index: Int) {
        val p = controller ?: return
        if (index !in list.indices) return
        val items = list.map { t ->
            MediaItem.Builder()
                .setMediaId(t.key)
                .setUri("tg://msg/${t.chatId}/${t.messageId}")
                .setMimeType(t.mime.ifBlank { null })
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(t.title)
                        .setArtist(t.artist.ifBlank { t.chatTitle })
                        .setAlbumTitle(t.chatTitle)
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
    fun toggleShuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() {
        val p = controller ?: return
        p.repeatMode = when (p.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    override fun onCleared() {
        controller?.release()
        super.onCleared()
    }
}
