package org.sulaimansu.tgmusic

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dev.g000sha256.tdl.TdlResult
import kotlinx.coroutines.runBlocking
import java.io.IOException

/**
 * Background playback. Tracks use tg://file/<tdlibFileId> URIs; the resolver below
 * downloads the file with TDLib (cached in TDLib's files dir) right before it is played.
 */
@OptIn(UnstableApi::class)
class MusicService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        Tdl.start(applicationContext)
        val appCtx = applicationContext
        val dataSourceFactory = androidx.media3.datasource.DataSource.Factory { TgDataSource(appCtx) }
        val renderers = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
            override fun buildAudioSink(context: android.content.Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): androidx.media3.exoplayer.audio.AudioSink =
                androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(SpectrumProcessor()))
                    .build()
        }
        val player = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    dataSourceFactory,
                    androidx.media3.extractor.DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true),
                ),
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        session = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        session?.let {
            it.player.release()
            it.release()
        }
        session = null
        super.onDestroy()
    }
}

/**
 * Streams a Telegram file while TDLib is still downloading it: starts a non-blocking download at the
 * requested offset and serves bytes from TDLib's partially written file as they arrive.
 */
@OptIn(UnstableApi::class)
class TgDataSource(private val ctx: android.content.Context) : androidx.media3.datasource.BaseDataSource(true) {
    private var delegate: androidx.media3.datasource.DataSource? = null
    private var uri: Uri? = null
    private var raf: java.io.RandomAccessFile? = null
    private var fileId = 0
    private var key = ""
    private var pos = 0L
    private var total = 0L
    private var knownEnd = 0L
    private var path = ""
    private var opened = false

    private companion object {
        val metaCache = java.util.concurrent.ConcurrentHashMap<String, Triple<Int, Long, String>>()
    }

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        if (dataSpec.uri.scheme != "tg") {
            val d = DefaultDataSource.Factory(ctx).createDataSource()
            delegate = d
            return d.open(dataSpec)
        }
        transferInitializing(dataSpec)
        val seg = dataSpec.uri.pathSegments
        val chatId = seg.getOrNull(0)?.toLongOrNull()
        val messageId = seg.getOrNull(1)?.toLongOrNull()
        if (chatId == null || messageId == null) throw IOException("Bad track uri: ${dataSpec.uri}")
        key = "$chatId:$messageId"
        pos = dataSpec.position
        val meta = metaCache[key]
        if (meta != null) {
            // seek within a track already opened before: no message lookup, and no download restart
            // when the wanted bytes are already on disk
            fileId = meta.first; total = meta.second; path = meta.third
            if (avail(pos) <= 0) startDownload(pos)
        } else runBlocking {
            val m = (Tdl.client.getMessage(chatId = chatId, messageId = messageId) as? TdlResult.Success)?.result
            val f = fileOf(m?.content) ?: throw IOException("Track message not found")
            fileId = f.id
            val r = Tdl.client.downloadFile(fileId = f.id, priority = 32, offset = pos, limit = 0L, synchronous = false)
            val file = (r as? TdlResult.Success)?.result ?: throw IOException("Download failed")
            total = if (file.size > 0) file.size else file.expectedSize
            path = file.local.path
            if (file.local.isDownloadingCompleted) knownEnd = total
            if (path.isNotEmpty()) metaCache[key] = Triple(fileId, total, path)
        }
        // wait for the file to exist and the first bytes to arrive
        waitFor { avail(pos) > 0 || (total > 0 && pos >= total) }
        val f = java.io.File(path)
        if (!f.exists()) throw IOException("File missing")
        raf = java.io.RandomAccessFile(f, "r")
        opened = true
        transferStarted(dataSpec)
        if (total <= 0) return C.LENGTH_UNSET.toLong()
        val rest = total - pos
        return if (dataSpec.length != C.LENGTH_UNSET.toLong()) minOf(dataSpec.length, rest) else rest
    }

    private fun startDownload(at: Long) {
        runBlocking { Tdl.client.downloadFile(fileId = fileId, priority = 32, offset = at, limit = 0L, synchronous = false) }
    }

    private fun avail(at: Long): Long {
        if (knownEnd > at) return knownEnd - at
        return runBlocking {
            val r = Tdl.client.getFileDownloadedPrefixSize(fileId = fileId, offset = at)
            val n = (r as? TdlResult.Success)?.result?.size ?: 0L
            if (n > 0) knownEnd = maxOf(knownEnd, at + n)
            n
        }
    }

    private fun waitFor(cond: () -> Boolean) {
        val limit = System.currentTimeMillis() + 45_000
        while (!cond()) {
            if (Thread.currentThread().isInterrupted) throw java.io.InterruptedIOException()
            if (System.currentTimeMillis() > limit) throw IOException("Download stalled")
            try { Thread.sleep(20) } catch (_: InterruptedException) { throw java.io.InterruptedIOException() }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        delegate?.let { return it.read(buffer, offset, length) }
        if (length == 0) return 0
        if (total > 0 && pos >= total) return C.RESULT_END_OF_INPUT
        var n = avail(pos)
        if (n <= 0L) {
            // the download is not at this position (after a seek or a restart): point it here if it stays empty
            val since = System.currentTimeMillis()
            var restarted = false
            waitFor {
                n = avail(pos)
                if (n <= 0L && !restarted && System.currentTimeMillis() - since > 700) { startDownload(pos); restarted = true }
                n > 0 || (total > 0 && pos >= total)
            }
        }
        if (n <= 0) return C.RESULT_END_OF_INPUT
        var want = minOf(n, length.toLong())
        if (total > 0) want = minOf(want, total - pos)
        val r = raf ?: throw IOException("Closed")
        r.seek(pos)
        val got = r.read(buffer, offset, want.toInt())
        if (got <= 0) return C.RESULT_END_OF_INPUT
        pos += got
        bytesTransferred(got)
        return got
    }

    override fun getUri(): Uri? = delegate?.uri ?: uri

    override fun close() {
        delegate?.let { it.close(); delegate = null; return }
        try { raf?.close() } catch (_: Exception) {}
        raf = null
        if (opened) {
            opened = false
            transferEnded()
            runBlocking {
                val f = (Tdl.client.getFile(fileId = fileId) as? TdlResult.Success)?.result
                if (f != null && f.local.isDownloadingCompleted && f.local.path.isNotEmpty() && key !in Library.downloaded.value) {
                    Library.markDownloaded(key, true)
                    Tagger.readAsync(f.local.path, key)
                }
            }
        }
    }
}
