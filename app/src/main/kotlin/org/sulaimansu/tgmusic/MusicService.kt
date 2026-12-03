package org.sulaimansu.tgmusic

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dev.g000sha256.tdl.TdlResult
import kotlinx.coroutines.runBlocking
import java.io.File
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
        val dataSourceFactory = ResolvingDataSource.Factory(DefaultDataSource.Factory(this), TgResolver())
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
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

@OptIn(UnstableApi::class)
class TgResolver : ResolvingDataSource.Resolver {
    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        if (dataSpec.uri.scheme != "tg") return dataSpec
        val seg = dataSpec.uri.pathSegments
        val chatId = seg.getOrNull(0)?.toLongOrNull()
        val messageId = seg.getOrNull(1)?.toLongOrNull()
        if (chatId == null || messageId == null) throw IOException("Bad track uri: ${dataSpec.uri}")
        val result = runBlocking {
            val m = Tdl.client.getMessage(chatId = chatId, messageId = messageId)
            val f = fileOf((m as? TdlResult.Success)?.result?.content) ?: return@runBlocking null
            Tdl.client.downloadFile(fileId = f.id, priority = 32, offset = 0L, limit = 0L, synchronous = true)
        } ?: throw IOException("Track message not found")
        if (result is TdlResult.Failure) throw IOException("Download failed: ${result.code} ${result.message}")
        val file = (result as TdlResult.Success).result
        if (!file.local.isDownloadingCompleted || file.local.path.isEmpty()) {
            throw IOException("File not downloaded")
        }
        val key = "$chatId:$messageId"
        if (key !in Library.downloaded.value) {
            Library.markDownloaded(key, true)
            Tagger.readAsync(file.local.path, key)
        }
        return dataSpec.withUri(Uri.fromFile(File(file.local.path)))
    }
}
