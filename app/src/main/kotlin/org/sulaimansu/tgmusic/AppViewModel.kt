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
import dev.g000sha256.tdl.dto.AuthorizationStateReady
import dev.g000sha256.tdl.dto.CallbackQueryPayloadData
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.ChatList
import dev.g000sha256.tdl.dto.ChatListArchive
import dev.g000sha256.tdl.dto.ChatListFolder
import dev.g000sha256.tdl.dto.ChatListMain
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeCallback
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeUrl
import dev.g000sha256.tdl.dto.InputMessageText
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessageText
import dev.g000sha256.tdl.dto.ReplyMarkupInlineKeyboard
import dev.g000sha256.tdl.dto.SearchMessagesFilter
import dev.g000sha256.tdl.dto.SearchMessagesFilterAudio
import dev.g000sha256.tdl.dto.SearchMessagesFilterDocument
import dev.g000sha256.tdl.dto.UserTypeBot
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(kotlinx.coroutines.FlowPreview::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val c get() = Tdl.client

    val tracks = Library.tracks
    /** Filtered, merged and sorted song list, built off the main thread and kept across tab switches. */
    val libraryBase = combine(
        listOf(Library.tracks, Library.downloaded, Library.hidden, Settings.hideDuplicates,
            Settings.minDuration, Settings.offlineMode, Settings.sortOrder),
    ) { a ->
        @Suppress("UNCHECKED_CAST")
        val all = a[0] as List<Track>
        val down = a[1] as Set<String>
        val hid = a[2] as Set<String>
        val minD = a[4] as Int
        val off = a[5] as Boolean
        val list = all.filter { (it.durationSec >= minD || it.durationSec == 0) && (!off || it.key in down) }
        sortTracks(Dedupe.apply(list, down, hid, a[3] as Boolean), a[6] as String)
    }.sample(400).flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList<Track>())
    val sources = Library.sources

    val chats = MutableStateFlow<List<ChatItem>>(emptyList())
    val chatsLoading = MutableStateFlow(false)
    val folderId = MutableStateFlow<Int?>(null) // null = all chats
    val searchResults = MutableStateFlow<List<ChatItem>>(emptyList())
    val syncing = MutableStateFlow<String?>(null)
    val error = MutableStateFlow<String?>(null)
    val nowPlaying = MutableStateFlow(NowPlaying())
    val queue = MutableStateFlow<List<QueueEntry>>(emptyList())
    val authBusy = MutableStateFlow(false)

    // bot / chat console
    val botChat = MutableStateFlow<ChatItem?>(null)
    val botMsgs = MutableStateFlow<List<BotMsg>>(emptyList())
    val botNote = MutableStateFlow<String?>(null)

    private var controller: MediaController? = null
    private var syncJob: Job? = null
    private var searchJob: Job? = null
    private var chatsJob: Job? = null
    private var botJob: Job? = null
    private val chatCache = HashMap<Long, ChatItem>()
    private var meId = 0L
    val me = MutableStateFlow<Me?>(null)
    val accent = MutableStateFlow<androidx.compose.ui.graphics.Color?>(null)
    private val avatars = LruCache<Int, ImageBitmap>(300)

    init {
        connectPlayer()
        viewModelScope.launch(Dispatchers.IO) {
            combine(Settings.onlineLookups, Library.tracks.map { it.size }.distinctUntilChanged()) { on, _ -> on }
                .sample(3000)
                .collectLatest { on -> if (on) genreLoop() }
        }
        viewModelScope.launch {
            Tdl.auth.collect { st ->
                if (st is AuthorizationStateReady) {
                    val mu = (c.getMe() as? TdlResult.Success)?.result
                    meId = mu?.id ?: 0L
                    if (mu != null) {
                        me.value = Me(("${mu.firstName} ${mu.lastName}").trim(), mu.usernames?.activeUsernames?.firstOrNull() ?: "", "", mu.profilePhoto?.big?.id ?: mu.profilePhoto?.small?.id ?: 0)
                        val fi = (c.getUserFullInfo(mu.id) as? TdlResult.Success)?.result
                        val vid = (fi?.personalPhoto?.animation ?: fi?.photo?.animation ?: fi?.publicPhoto?.animation)?.file?.id ?: 0
                        me.value = me.value?.copy(bio = fi?.bio?.text ?: "", videoId = vid)
                    }
                    if (Settings.autoSync.value) sync(full = false)
                    verifyDownloads()
                }
            }
        }
        viewModelScope.launch {
            // persist tag/metadata changes made in the background
            while (true) {
                delay(5000)
                if (Library.dirty) withContext(Dispatchers.IO) { Library.saveTracks() }
            }
        }
        if (Settings.checkUpdates.value) viewModelScope.launch { Updates.check() }
    }

    // ---- player connection ----
    private fun connectPlayer() {
        viewModelScope.launch {
            try {
                val token = SessionToken(
                    getApplication(),
                    ComponentName(getApplication(), MusicService::class.java),
                )
                val ctl = MediaController.Builder(getApplication(), token).buildAsync().await()
                controller = ctl
                ctl.addListener(object : Player.Listener {
                    override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) = refreshQueue()
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { refreshQueue(); prefillArtwork() }
                })
                refreshQueue()
            } catch (e: Exception) {
                error.value = "Player: ${e.message}"
            }
            while (true) {
                refreshNowPlaying()
                delay(500)
            }
        }
    }

    private fun refreshQueue() {
        val p = controller ?: return
        queue.value = (0 until p.mediaItemCount).map { i ->
            val it = p.getMediaItemAt(i)
            QueueEntry(i, it.mediaId, it.mediaMetadata.title?.toString().orEmpty(), it.mediaMetadata.artist?.toString().orEmpty())
        }
    }

    private var plKey = ""
    private var plMs = 0L
    private var plCounted = false

    private fun refreshNowPlaying() {
        val p = controller ?: return
        run {
            val k = p.currentMediaItem?.mediaId.orEmpty()
            if (k != plKey) { plKey = k; plMs = 0; plCounted = false }
            if (p.isPlaying) plMs += 500
            if (plCounted && p.currentPosition < 1500) { plCounted = false; plMs = 0 }
            val dur = p.duration.coerceAtLeast(0L)
            if (!plCounted && k.isNotEmpty() && plMs >= (if (dur in 1..59_999) dur / 2 else 30_000L)) {
                plCounted = true
                Library.tracks.value.firstOrNull { it.key == k }?.let { Library.addPlay(Dedupe.nameKeyOf(it), it.key) }
            }
        }
        val item = p.currentMediaItem
        nowPlaying.value = NowPlaying(
            hasItem = item != null,
            key = item?.mediaId.orEmpty(),
            title = item?.mediaMetadata?.title?.toString().orEmpty(),
            artist = item?.mediaMetadata?.artist?.toString().orEmpty(),
            source = item?.mediaMetadata?.albumTitle?.toString().orEmpty(),
            isPlaying = p.isPlaying,
            buffering = p.playbackState == Player.STATE_BUFFERING,
            positionMs = p.currentPosition.coerceAtLeast(0L),
            durationMs = p.duration.coerceAtLeast(0L),
            shuffle = p.shuffleModeEnabled,
            repeat = p.repeatMode,
            index = p.currentMediaItemIndex,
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
            Downloads.cancelAll()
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

    // ---- high-resolution covers ----
    private val coverDir by lazy { java.io.File(getApplication<Application>().filesDir, "covers").also { it.mkdirs() } }
    private fun coverFile(key: String, kind: String) = java.io.File(coverDir, key.replace(':', '_') + "_$kind.jpg")
    private val bigCache = LruCache<String, ImageBitmap>(6)
    private val listCovers = LruCache<String, ImageBitmap>(150)

    private fun decodeSampled(f: java.io.File, maxPx: Int): ImageBitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (o.outWidth / (s * 2) >= maxPx && o.outHeight / (s * 2) >= maxPx) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })?.asImageBitmap()
    }

    /** Cover already stored on disk for list rows (never touches the network). */
    suspend fun cachedCover(key: String): ImageBitmap? {
        listCovers.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            val f = listOf("emb", "ext", "onl").map { coverFile(key, it) }.firstOrNull { it.exists() } ?: return@withContext null
            decodeSampled(f, 160)?.also { listCovers.put(key, it) }
        }
    }

    /**
     * Best cover for the player: art embedded in the downloaded audio file, else the larger external
     * album cover Telegram provides, else (when online lookups are on) Cover Art Archive. Null if nothing
     * better than the list thumbnail exists.
     */
    suspend fun bigCover(t: Track, online: Boolean = true): ImageBitmap? {
        bigCache.get(t.key)?.let { return it }
        return withContext(Dispatchers.IO) {
            val emb = coverFile(t.key, "emb")
            val ext = coverFile(t.key, "ext")
            val onl = coverFile(t.key, "onl")
            val msg = runCatching { (c.getMessage(chatId = t.chatId, messageId = t.messageId) as? TdlResult.Success)?.result }.getOrNull()
            runCatching { if (!emb.exists()) extractEmbedded(t, emb) }
            if (!emb.exists() && !ext.exists()) {
                runCatching {
                    val audio = (msg?.content as? dev.g000sha256.tdl.dto.MessageAudio)?.audio
                    val best = audio?.externalAlbumCovers?.maxByOrNull { it.width }
                    if (best != null) {
                        val p = (c.downloadFile(fileId = best.file.id, priority = 16, offset = 0L, limit = 0L, synchronous = true) as? TdlResult.Success)
                            ?.result?.local?.path.orEmpty()
                        if (p.isNotEmpty()) java.io.File(p).copyTo(ext, overwrite = true)
                    }
                }
            }
            if (!emb.exists() && !ext.exists() && !onl.exists() && online && Settings.onlineLookups.value) {
                runCatching { Online.lookupCoverArt(t.title, t.artist)?.let { if (it.size > 500) onl.writeBytes(it) } }
            }
            // embedded, then Telegram's cover, then the strict online one; a file that cannot be decoded is dropped
            for (f in listOf(emb, ext, onl)) {
                if (!f.exists()) continue
                val bmp = runCatching { decodeSampled(f, 1200) }.getOrNull()
                if (bmp != null) { if (f == emb) bigCache.put(t.key, bmp); return@withContext bmp }
                runCatching { f.delete() }
            }
            // the same picture the notification uses (any saved copy, else Telegram's own thumbnail)
            val saved = coverDir.listFiles { x -> x.name.startsWith("n_" + t.key.replace(':', '_') + "_") && x.length() > 0 }?.firstOrNull()
            runCatching { saved?.let { decodeSampled(it, 1200) } }.getOrNull()?.let { return@withContext it }
            val tb = artworkBytes(t)
            if (tb != null) runCatching { BitmapFactory.decodeByteArray(tb, 0, tb.size)?.asImageBitmap() }.getOrNull()
            else null
        }
    }

    /** Deletes covers that were fetched (Telegram external or online) so they are looked up again; embedded art stays. */
    fun clearFetchedCovers() {
        viewModelScope.launch(Dispatchers.IO) {
            coverDir.listFiles()?.forEach { f ->
                val n = f.name
                if (n.endsWith("_ext.jpg") || n.endsWith("_onl.jpg") || (n.startsWith("n_") && !n.endsWith("_e.jpg"))) f.delete()
            }
            bigCache.evictAll(); listCovers.evictAll()
        }
    }

    fun hasEmbedded(key: String) = coverFile(key, "emb").exists()

    /** Cover picture from the audio file itself: from the first bytes while streaming (ID3v2/FLAC), or from the whole file. */
    private suspend fun extractEmbedded(t: Track, emb: java.io.File) {
        val f = (c.getFile(fileId = t.fileId) as? TdlResult.Success)?.result ?: return
        val l = f.local
        if (l.path.isEmpty()) return
        val done = l.isDownloadingCompleted
        var bytes = Id3.picture(l.path, if (done) Long.MAX_VALUE else l.downloadedPrefixSize)
        if (bytes == null && done) {
            runCatching {
                val r = android.media.MediaMetadataRetriever()
                try { r.setDataSource(l.path); bytes = r.embeddedPicture } finally { r.release() }
            }
        }
        val b = bytes ?: return
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        if (o.outWidth > 0) { emb.writeBytes(b); listCovers.remove(t.key); upgradeArtwork(t) }
    }

    /** The embedded picture if it can be read now (null otherwise); never touches the network. */
    suspend fun embeddedCover(t: Track): ImageBitmap? = withContext(Dispatchers.IO) {
        val emb = coverFile(t.key, "emb")
        if (!emb.exists()) extractEmbedded(t, emb)
        if (!emb.exists()) return@withContext null
        bigCache.get(t.key)?.let { return@withContext it }
        decodeSampled(emb, 1200)?.also { bigCache.put(t.key, it) }
    }

    /** Swaps the notification/lock-screen artwork of a queued item once a sharper cover exists (metadata only, no restart). */
    private fun upgradeArtwork(t: Track) {
        viewModelScope.launch {
            val p = controller ?: return@launch
            val art = artworkFile(t) ?: return@launch
            for (i in 0 until p.mediaItemCount) {
                val item = p.getMediaItemAt(i)
                if (item.mediaId == t.key && i != p.currentMediaItemIndex) p.replaceMediaItem(i, withArtwork(item, art))
            }
        }
    }

    suspend fun filePath(fileId: Int): String? {
        if (fileId == 0) return null
        val r = c.downloadFile(fileId = fileId, priority = 8, offset = 0L, limit = 0L, synchronous = true)
        return (r as? TdlResult.Success)?.result?.local?.path?.takeIf { it.isNotEmpty() }
    }

    suspend fun avatar(fileId: Int): ImageBitmap? {
        if (fileId == 0) return null
        avatars.get(fileId)?.let { return it }
        val r = c.downloadFile(fileId = fileId, priority = 8, offset = 0L, limit = 0L, synchronous = true)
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
            Library.tracks.update { l -> l.filter { it.chatId != item.id } }
            viewModelScope.launch(Dispatchers.IO) { Library.saveSources(); Library.saveTracks() }
        } else {
            Library.sources.value = cur + SourceRef(item.id, item.title, item.kind, item.photoFileId)
            viewModelScope.launch(Dispatchers.IO) { Library.saveSources() }
            sync(full = false)
        }
    }

    fun rebuildIndex() {
        Library.sources.value = Library.sources.value.map { it.copy(fullySynced = false, mark = 0L, resumeFilter = 0, resumeFrom = 0L, resumeMark = 0L) }
        sync(full = true)
    }

    fun clearIndex() {
        syncJob?.cancel()
        syncing.value = null
        Library.sources.value = Library.sources.value.map { it.copy(fullySynced = false, mark = 0L, resumeFilter = 0, resumeFrom = 0L, resumeMark = 0L) }
        Library.tracks.value = emptyList()
        Library.downloaded.value = emptySet()
        viewModelScope.launch(Dispatchers.IO) { Library.saveSources(); Library.saveTracks(); Library.saveDownloaded() }
    }

    fun sync(full: Boolean) {
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch {
            error.value = null
            val list = Library.sources.value
            for ((i, src) in list.withIndex()) {
                syncing.value = "${i + 1}/${list.size}  ${src.title}"
                val fresh = Library.sources.value.firstOrNull { it.id == src.id } ?: continue
                syncSource(fresh, full)
            }
            syncing.value = null
        }
    }

    private suspend fun syncSource(src: SourceRef, full: Boolean) {
        c.getChat(chatId = src.id)
        val incremental = !full && src.fullySynced
        val resuming = !full && !incremental && (src.resumeFilter > 0 || src.resumeFrom != 0L)
        var newMark = if (resuming) maxOf(src.mark, src.resumeMark) else src.mark
        var ok = true
        val filters = listOf<SearchMessagesFilter>(SearchMessagesFilterAudio(), SearchMessagesFilterDocument())
        for ((fi, filter) in filters.withIndex()) {
            if (resuming && fi < src.resumeFilter) continue
            val resumeHere = resuming && fi == src.resumeFilter
            var from = if (resumeHere) src.resumeFrom else 0L
            var first = !resumeHere
            var pages = 0
            while (true) {
                val r = c.searchChatMessages(
                    chatId = src.id,
                    topicId = null,
                    query = "",
                    senderId = null,
                    fromMessageId = from,
                    offset = 0,
                    limit = 100,
                    filter = filter,
                )
                val found = (r as? TdlResult.Success)?.result
                if (found == null) {
                    error.value = r.errorOrNull()
                    ok = false
                    break
                }
                if (found.messages.isEmpty()) break
                if (first) {
                    newMark = maxOf(newMark, found.messages.maxOf { it.id })
                    first = false
                }
                val parsed = found.messages.mapNotNull { toTrack(it, src) }
                withContext(Dispatchers.Default) { mergeTracks(parsed) }
                syncing.value = "${src.title}: ${Library.tracks.value.count { it.chatId == src.id }}"
                if (incremental && found.messages.minOf { it.id } <= src.mark) break
                from = found.nextFromMessageId
                pages++
                if (!incremental && pages % 5 == 0) checkpoint(src.id, fi, from, newMark)
                if (from == 0L) break
            }
            if (!ok) break
            if (!incremental) checkpoint(src.id, fi + 1, 0L, newMark)
        }
        if (ok) {
            val now = System.currentTimeMillis()
            Library.sources.value = Library.sources.value.map {
                if (it.id == src.id) it.copy(fullySynced = true, mark = newMark, lastSync = now, resumeFilter = 0, resumeFrom = 0L, resumeMark = 0L) else it
            }
        }
        withContext(Dispatchers.IO) { Library.saveTracks(); Library.saveSources() }
    }

    /** Remember how far an unfinished first scan got, so an interrupted app resumes instead of restarting. */
    private suspend fun checkpoint(id: Long, filter: Int, from: Long, mark: Long) {
        Library.sources.value = Library.sources.value.map {
            if (it.id == id) it.copy(resumeFilter = filter, resumeFrom = from, resumeMark = mark) else it
        }
        withContext(Dispatchers.IO) { Library.saveTracks(); Library.saveSources() }
    }

    private fun mergeTracks(parsed: List<Track>) {
        Library.tracks.update { cur ->
            val m = LinkedHashMap<String, Track>()
            cur.forEach { m[it.key] = it }
            for (t in parsed) {
                val o = m[t.key]
                m[t.key] = if (o == null) t else t.copy(
                    album = o.album, genre = o.genre, year = o.year,
                    artist = t.artist.ifBlank { o.artist },
                )
            }
            m.values.toList()
        }
    }

    private fun toTrack(m: Message, src: SourceRef): Track? {
        when (val ct = m.content) {
            is MessageAudio -> {
                val a = ct.audio
                val name = a.fileName.substringBeforeLast('.')
                val cover = a.albumCoverThumbnail?.file?.id ?: a.externalAlbumCovers.firstOrNull()?.file?.id ?: 0
                return Track(
                    chatId = m.chatId, messageId = m.id,
                    title = a.title.ifBlank { name }.ifBlank { "Track" },
                    artist = a.performer, durationSec = a.duration, mime = a.mimeType,
                    date = m.date, chatTitle = src.title,
                    fileId = a.audio.id, size = a.audio.size, coverFileId = cover,
                )
            }
            is MessageDocument -> {
                val d = ct.document
                if (!isAudioDocument(d)) return null
                val name = d.fileName.substringBeforeLast('.')
                var title = name.ifBlank { "Track" }
                var artist = ""
                if (name.contains(" - ")) {
                    artist = name.substringBefore(" - ").trim()
                    title = name.substringAfter(" - ").trim().ifBlank { title }
                }
                return Track(
                    chatId = m.chatId, messageId = m.id, title = title, artist = artist,
                    durationSec = 0, mime = d.mimeType, date = m.date, chatTitle = src.title,
                    fileId = d.document.id, size = d.document.size,
                    coverFileId = d.thumbnail?.file?.id ?: 0,
                )
            }
            else -> return null
        }
    }

    // ---- downloads / tags ----
    fun download(list: List<Track>) = Downloads.enqueue(getApplication(), list)

    /** Sets or removes a heart reaction on the song's own Telegram message (the copy being acted on). */
    fun toggleLike(t: Track) {
        viewModelScope.launch {
            val positive = listOf("\u2764\uFE0F", "\uD83D\uDC4D", "\uD83D\uDD25", "\uD83E\uDD70", "\uD83D\uDE0D", "\uD83D\uDC4F", "\uD83C\uDF89", "\uD83E\uDD29", "\uD83D\uDCAF")
            val likedKeys = Dedupe.keysOf(t).filter { it in Library.liked.value }
            if (likedKeys.isNotEmpty() || t.key in Library.liked.value) {
                // unlike: quiet; try to remove whichever positive reaction we may have set
                for (k in (likedKeys + t.key).distinct()) {
                    val parts = k.split(":")
                    for (e in positive) {
                        val r = runCatching { c.removeMessageReaction(chatId = parts[0].toLong(), messageId = parts[1].toLong(), reactionType = dev.g000sha256.tdl.dto.ReactionTypeEmoji(e)) }.getOrNull()
                        if (r is TdlResult.Success) break
                    }
                    Library.setLiked(k, false)
                }
            } else {
                Library.setLiked(t.key, true)
                // best effort: set a reaction the chat allows; otherwise the like stays local, silently
                val av = (runCatching { c.getMessageAvailableReactions(chatId = t.chatId, messageId = t.messageId, rowSize = 8) }.getOrNull() as? TdlResult.Success)?.result
                val offered = av?.let { (it.topReactions.toList() + it.recentReactions.toList() + it.popularReactions.toList()).filter { r -> !r.needsPremium }.mapNotNull { r -> (r.type as? dev.g000sha256.tdl.dto.ReactionTypeEmoji)?.emoji } }.orEmpty()
                val pick = positive.firstOrNull { it in offered }
                if (pick != null) runCatching {
                    c.addMessageReaction(chatId = t.chatId, messageId = t.messageId, reactionType = dev.g000sha256.tdl.dto.ReactionTypeEmoji(pick), isBig = false, updateRecentReactions = false)
                }
            }
        }
    }

    fun removeDownloads(list: List<Track>) {
        viewModelScope.launch { Downloads.deleteDownloads(list) }
    }

    /** Re-check which indexed tracks are really stored on the device. */
    /** Fills in missing genres from MusicBrainz, slowly (1 request per second), caching every answer. */
    private suspend fun genreLoop() {
        fun apply(key: String, g: String) {
            Library.tracks.update { cur ->
                cur.map { if (it.genre.isBlank() && Dedupe.nameKeyOf(it) == key) it.copy(genre = g) else it }
            }
            Library.dirty = true
        }
        // answers already cached from earlier runs
        val todo = LinkedHashMap<String, Track>()
        for (t in Library.tracks.value.sortedByDescending { it.date }) {
            if (t.genre.isNotBlank() || t.title.isBlank()) continue
            val k = Dedupe.nameKeyOf(t)
            val c = Online.cachedGenre(k)
            if (c == null) todo.putIfAbsent(k, t) else if (c.isNotEmpty()) apply(k, c)
        }
        var n = 0
        for ((k, t) in todo) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            while (true) {
                try {
                    val g = Online.lookupGenre(t.title, t.artist)
                    Online.putGenre(k, g)
                    if (g.isNotEmpty()) apply(k, g)
                    break
                } catch (_: RateLimited) {
                    delay(60_000)
                } catch (_: java.io.IOException) {
                    delay(30_000)
                } catch (e: org.json.JSONException) {
                    Online.putGenre(k, "")
                    break
                }
            }
            Online.saveGenres()
        }
        Online.saveGenres()
    }

    fun verifyDownloads() {
        viewModelScope.launch(Dispatchers.Default) {
            val found = HashSet<String>()
            val checkable = HashSet<String>()
            for (t in Library.tracks.value) {
                if (t.fileId == 0) continue
                checkable.add(t.key)
                val f = (c.getFile(fileId = t.fileId) as? TdlResult.Success)?.result ?: continue
                if (f.local.isDownloadingCompleted && f.local.path.isNotEmpty()) found.add(t.key)
            }
            // keep entries for tracks whose fileId could not be checked
            val unchecked = Library.downloaded.value.filter { it !in checkable }
            Library.downloaded.value = found + unchecked
            Library.saveDownloaded()
        }
    }

    fun scanTags() {
        viewModelScope.launch {
            var n = 0
            for (t in Library.tracks.value) {
                if (t.key !in Library.downloaded.value || t.album.isNotBlank() || t.fileId == 0) continue
                val f = (c.getFile(fileId = t.fileId) as? TdlResult.Success)?.result ?: continue
                if (f.local.path.isNotEmpty()) { withContext(Dispatchers.IO) { Tagger.read(f.local.path, t.key) }; n++ }
            }
            withContext(Dispatchers.IO) { Library.saveTracks() }
            botNote.value = "Read tags of $n downloaded tracks"
        }
    }

    // ---- bot / chat console ----
    private fun toBotMsg(m: Message, chat: ChatItem): BotMsg {
        val track = toTrack(m, SourceRef(chat.id, chat.title, chat.kind))
        val text = when (val ct = m.content) {
            is MessageText -> ct.text.text
            is MessageAudio -> ct.caption.text
            is MessageDocument -> ct.caption.text.ifBlank { ct.document.fileName }
            else -> "[${ct::class.simpleName.orEmpty().removePrefix("Message")}]"
        }
        val rows = (m.replyMarkup as? ReplyMarkupInlineKeyboard)?.rows?.map { row ->
            row.map { b ->
                when (val ty = b.type) {
                    is InlineKeyboardButtonTypeCallback -> Btn(b.text, "cb", ty.data, "")
                    is InlineKeyboardButtonTypeUrl -> Btn(b.text, "url", null, ty.url)
                    else -> Btn(b.text, "other", null, "")
                }
            }
        }.orEmpty()
        return BotMsg(m.id, text, m.isOutgoing, track, rows, m.date)
    }

    private fun upsertBot(msg: BotMsg) {
        botMsgs.update { cur -> (cur.filter { it.id != msg.id } + msg).sortedByDescending { it.id } }
    }

    fun openBot(item: ChatItem) {
        botChat.value = item
        botMsgs.value = emptyList()
        botNote.value = null
        botJob?.cancel()
        botJob = viewModelScope.launch {
            c.openChat(chatId = item.id)
            val refetch: suspend (Long) -> Unit = { id ->
                (c.getMessage(chatId = item.id, messageId = id) as? TdlResult.Success)?.result?.let { upsertBot(toBotMsg(it, item)) }
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                c.newMessageUpdates.collect { u -> if (u.message.chatId == item.id) upsertBot(toBotMsg(u.message, item)) }
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                c.messageContentUpdates.collect { u -> if (u.chatId == item.id) refetch(u.messageId) }
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                c.messageEditedUpdates.collect { u -> if (u.chatId == item.id) refetch(u.messageId) }
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                c.messageSendSucceededUpdates.collect { u ->
                    if (u.message.chatId == item.id) {
                        botMsgs.update { cur -> cur.filter { it.id != u.oldMessageId } }
                        upsertBot(toBotMsg(u.message, item))
                    }
                }
            }
            val h = c.getChatHistory(chatId = item.id, fromMessageId = 0L, offset = 0, limit = 40, onlyLocal = false)
            (h as? TdlResult.Success)?.result?.messages?.forEach { m -> if (m != null) upsertBot(toBotMsg(m, item)) }
        }
    }

    fun closeBot() {
        val id = botChat.value?.id
        botJob?.cancel()
        botChat.value = null
        if (id != null) viewModelScope.launch { c.closeChat(chatId = id) }
    }

    fun sendBotText(text: String) {
        val chat = botChat.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            val r = c.sendMessage(
                chatId = chat.id,
                inputMessageContent = InputMessageText(
                    text = FormattedText(text = text, entities = emptyArray()),
                    linkPreviewOptions = null,
                    clearDraft = true,
                ),
            )
            (r as? TdlResult.Success)?.result?.let { upsertBot(toBotMsg(it, chat)) }
            r.errorOrNull()?.let { botNote.value = it }
        }
    }

    fun pressButton(msg: BotMsg, b: Btn) {
        val chat = botChat.value ?: return
        val data = b.data ?: return
        viewModelScope.launch {
            val r = c.getCallbackQueryAnswer(chatId = chat.id, messageId = msg.id, payload = CallbackQueryPayloadData(data = data))
            val ans = (r as? TdlResult.Success)?.result
            botNote.value = ans?.text?.takeIf { it.isNotBlank() } ?: r.errorOrNull()
        }
    }

    // ---- playback ----
    private fun mediaItemOf(t: Track): MediaItem =
        MediaItem.Builder()
            .setMediaId(t.key)
            .setUri("tg://msg/${t.chatId}/${t.messageId}")
            .setMimeType(t.mime.ifBlank { null })
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(t.title)
                    .setArtist(t.artist.ifBlank { t.chatTitle })
                    .setAlbumTitle(t.album.ifBlank { t.chatTitle })
                    .build(),
            )
            .build()

    /** Small JPEG of the song's cover for the system media notification and lock screen. */
    private suspend fun artworkBytes(t: Track): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            var path = listOf("emb", "ext", "onl").map { coverFile(t.key, it) }.firstOrNull { it.exists() }?.path
            if (path == null && t.coverFileId != 0) {
                path = (c.downloadFile(fileId = t.coverFileId, priority = 16, offset = 0L, limit = 0L, synchronous = true) as? TdlResult.Success)
                    ?.result?.local?.path?.takeIf { it.isNotEmpty() }
            }
            if (path == null) return@runCatching null
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, o)
            var s = 1
            while (o.outWidth / (s * 2) >= 512 && o.outHeight / (s * 2) >= 512) s *= 2
            val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return@runCatching null
            val out = java.io.ByteArrayOutputStream()
            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
            out.toByteArray().takeIf { it.size < 400_000 }
        }.getOrNull()
    }

    /**
     * Artwork goes to the media session as a small file URI, never as bytes: bytes in MediaItems are copied over
     * Binder on every queue update and can exceed its 1 MB limit, which freezes controller state (next/previous).
     */
    private suspend fun artworkFile(t: Track): android.net.Uri? = withContext(Dispatchers.IO) {
        val kind = if (coverFile(t.key, "emb").exists()) "e" else if (coverFile(t.key, "ext").exists()) "x" else if (coverFile(t.key, "onl").exists()) "o" else "t"
        val f = java.io.File(coverDir, "n_" + t.key.replace(':', '_') + "_$kind.jpg")
        if (f.exists() && f.length() > 0) return@withContext android.net.Uri.fromFile(f)
        val b = artworkBytes(t) ?: return@withContext null
        f.writeBytes(b)
        android.net.Uri.fromFile(f)
    }

    private fun withArtwork(item: MediaItem, uri: android.net.Uri): MediaItem =
        item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setArtworkUri(uri).build()).build()

    fun position(): Long = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L

    /** Gives the next queue items their cover (the current one already has it), without touching playback. */
    private fun prefillArtwork() {
        val p = controller ?: return
        viewModelScope.launch {
            val cur = p.currentMediaItemIndex
            for (i in cur + 1..minOf(cur + 2, p.mediaItemCount - 1)) {
                val item = p.getMediaItemAt(i)
                if (item.mediaMetadata.artworkUri != null) continue
                val t = Library.tracks.value.firstOrNull { it.key == item.mediaId } ?: continue
                val art = artworkFile(t) ?: continue
                if (i < p.mediaItemCount && p.getMediaItemAt(i).mediaId == item.mediaId && i != p.currentMediaItemIndex) {
                    p.replaceMediaItem(i, withArtwork(item, art))
                }
            }
        }
    }

    fun playQueue(list: List<Track>, index: Int) {
        val p = controller ?: return
        if (index !in list.indices) return
        viewModelScope.launch {
            val art = kotlinx.coroutines.withTimeoutOrNull(1000) { artworkFile(list[index]) }
            val items = list.mapIndexed { i, t -> mediaItemOf(t).let { if (i == index && art != null) withArtwork(it, art) else it } }
            p.setMediaItems(items, index, 0L)
            p.prepare()
            p.play()
            prefillArtwork()
        }
    }

    fun playNext(t: Track) {
        val p = controller ?: return
        if (p.mediaItemCount == 0) { playQueue(listOf(t), 0); return }
        viewModelScope.launch {
            val art = kotlinx.coroutines.withTimeoutOrNull(1000) { artworkFile(t) }
            val item = mediaItemOf(t)
            p.addMediaItem(p.currentMediaItemIndex + 1, if (art != null) withArtwork(item, art) else item)
        }
    }

    fun addToQueue(t: Track) {
        val p = controller ?: return
        if (p.mediaItemCount == 0) { playQueue(listOf(t), 0); return }
        viewModelScope.launch {
            val art = kotlinx.coroutines.withTimeoutOrNull(1000) { artworkFile(t) }
            val item = mediaItemOf(t)
            p.addMediaItem(if (art != null) withArtwork(item, art) else item)
        }
    }

    fun jumpTo(i: Int) {
        val p = controller ?: return
        if (i in 0 until p.mediaItemCount) { p.seekToDefaultPosition(i); p.play() }
    }

    fun removeFromQueue(i: Int) {
        val p = controller ?: return
        if (i in 0 until p.mediaItemCount) p.removeMediaItem(i)
    }

    fun togglePlay() {
        val p = controller ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    fun next() { controller?.let { if (it.hasNextMediaItem()) it.seekToNextMediaItem() else if (it.mediaItemCount > 0 && it.repeatMode == Player.REPEAT_MODE_ALL) it.seekToDefaultPosition(0) } }
    fun previous() {
        controller?.let {
            if (it.currentPosition > 3000 || !it.hasPreviousMediaItem()) it.seekTo(0) else it.seekToPreviousMediaItem()
        }
    }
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
