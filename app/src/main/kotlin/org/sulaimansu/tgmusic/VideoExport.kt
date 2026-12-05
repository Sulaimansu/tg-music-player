package org.sulaimansu.tgmusic

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

/**
 * Records the story card: the composable is captured through a GraphicsLayer while the song keeps playing,
 * and the decoded PCM tapped by SpectrumProcessor is muxed in as the audio track. Output: vertical 1080x1920 mp4.
 */
object VideoExport {
    private const val W = 1080
    private const val H = 1920
    private const val FPS = 60
    private const val BG = 0xFF101014.toInt()
    private const val VIDEO_BITRATE = 8_000_000
    private const val AUDIO_BITRATE = 128_000

    @Volatile var running = false
    /** Why the last export failed (stage + exception), shown to the user; null when it worked. */
    @Volatile var lastError: String? = null
    @Volatile private var stage = "start"
    @Volatile private var pcmT0Ns = 0L

    /** PCM tap installed while recording; Spectrum.pcmRecorder receives 16-bit PCM chunks with Spectrum.pcmRate/pcmChannels set. */
    class Result(val uri: Uri, val shared: Boolean)

    /**
     * Records [seconds] of the card. [frame] is called on the main thread each frame and must return the card's bitmap.
     * Returns the gallery Uri, or null on failure. The caller handles progress UI and the share sheet.
     */
    suspend fun export(ctx: Context, layer: GraphicsLayer, seconds: Int, onProgress: (Float) -> Unit): Uri? {
        if (running) return null
        running = true
        lastError = null
        stage = "start"
        val pcm = java.io.ByteArrayOutputStream()
        pcmT0Ns = 0L
        Spectrum.pcmRecorder = { b ->
            synchronized(pcm) {
                if (pcm.size() == 0) {
                    // wall-clock start of the first retained sample (same clock the encoder surface stamps frames with)
                    val r = if (Spectrum.pcmRate > 0) Spectrum.pcmRate else 44100
                    val ch = if (Spectrum.pcmChannels > 0) Spectrum.pcmChannels else 2
                    pcmT0Ns = System.nanoTime() - (b.size / (2 * ch)).toLong() * 1_000_000_000L / r
                }
                pcm.write(b, 0, b.size)
            }
        }
        try {
            val tmp = File(ctx.cacheDir, "story_export.mp4")
            if (tmp.exists()) tmp.delete()
            encode(layer, seconds, tmp, pcm, onProgress)
            if (tmp.length() == 0L) { lastError = "$stage: empty file"; return null }
            stage = "save"
            val u = saveToGallery(ctx, tmp, seconds)
            if (u == null) lastError = "save: gallery refused the file"
            return u
        } catch (e: Throwable) {
            lastError = "$stage: ${e.javaClass.simpleName}: ${e.message}"
            return null
        } finally {
            Spectrum.pcmRecorder = null
            running = false
        }
    }

    private suspend fun encode(layer: GraphicsLayer, seconds: Int, out: File, pcm: java.io.ByteArrayOutputStream, onProgress: (Float) -> Unit) = withContext(Dispatchers.Default) {
        val cleanups = mutableListOf<() -> Unit>()
        try {
        stage = "video encoder setup"
        var fps = FPS
        fun videoFormat(f: Int) = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, W, H).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BITRATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, f)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        var venc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        try {
            venc.configure(videoFormat(fps), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        } catch (e: Exception) {
            // this device's AVC encoder refuses 1080x1920 at 60 fps: fall back to 30
            runCatching { venc.release() }
            fps = 30
            venc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            venc.configure(videoFormat(fps), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        }
        val surface = venc.createInputSurface()
        venc.start()
        cleanups.add { venc.stop() }; cleanups.add { venc.release() }; cleanups.add { surface.release() }
        stage = "audio encoder setup"

        val rate = if (Spectrum.pcmRate > 0) Spectrum.pcmRate else 44100
        val channels = if (Spectrum.pcmChannels > 0) Spectrum.pcmChannels else 2
        val af = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
        }
        val aenc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        aenc.configure(af, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        aenc.start()
        cleanups.add { aenc.stop() }; cleanups.add { aenc.release() }

        var muxer: MediaMuxer? = null
        var vTrack = -1
        var aTrack = -1
        var vFmt: MediaFormat? = null
        var aFmt: MediaFormat? = null
        var firstVideoPts = -1L
        val info = MediaCodec.BufferInfo()

        fun maybeStartMuxer() {
            if (muxer == null && vFmt != null && aFmt != null) {
                val m = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                vTrack = m.addTrack(vFmt!!)
                aTrack = m.addTrack(aFmt!!)
                m.start()
                muxer = m
                cleanups.add { m.release() }
            }
        }

        fun drainVideo(timeoutUs: Long = 0): Boolean {
            while (true) {
                val i = venc.dequeueOutputBuffer(info, timeoutUs)
                if (i == MediaCodec.INFO_TRY_AGAIN_LATER) return false
                if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { vFmt = venc.outputFormat; maybeStartMuxer(); continue }
                if (i < 0) continue
                val buf = venc.getOutputBuffer(i)!!
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0 && muxer != null) {
                    // the encoder surface stamps frames with the device uptime clock: rebase so the file starts at 0
                    if (firstVideoPts < 0) firstVideoPts = info.presentationTimeUs
                    info.presentationTimeUs = (info.presentationTimeUs - firstVideoPts).coerceAtLeast(0L)
                    muxer!!.writeSampleData(vTrack, buf, info)
                }
                venc.releaseOutputBuffer(i, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
            }
        }

        // feed a silence chunk so the audio format (and thus the muxer) is ready before the first video frame lands
        var silenceUs = 0L
        run {
            val i = aenc.dequeueInputBuffer(10_000)
            if (i >= 0) {
                val buf = aenc.getInputBuffer(i)!!
                buf.clear()
                val n = minOf(buf.remaining() / (2 * channels), 1024) * (2 * channels)
                silenceUs = n / (2 * channels) * 1_000_000L / rate
                buf.put(ByteArray(n)) // real silence
                aenc.queueInputBuffer(i, 0, n, 0, 0)
            }
            var tries = 0
            while (aFmt == null && tries < 50) {
                val o = aenc.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { aFmt = aenc.outputFormat; maybeStartMuxer() }
                else if (o >= 0) { if (muxer != null && info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) muxer!!.writeSampleData(aTrack, aenc.getOutputBuffer(o)!!, info); aenc.releaseOutputBuffer(o, false) }
                tries++
            }
            // stash: audio samples are written relative to the first video timestamp below
        }

        fun drainAudio() {
            while (true) {
                val i = aenc.dequeueOutputBuffer(info, 0)
                if (i == MediaCodec.INFO_TRY_AGAIN_LATER) return
                if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { if (aFmt == null) { aFmt = aenc.outputFormat; maybeStartMuxer() }; continue }
                if (i < 0) continue
                val buf = aenc.getOutputBuffer(i)!!
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0 && muxer != null) {
                    muxer!!.writeSampleData(aTrack, buf, info)
                }
                aenc.releaseOutputBuffer(i, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
        }

        // video: draw the recorded card layer straight into the encoder surface (GPU, no bitmap readback) in realtime
        stage = "capturing frames"
        var okFrames = 0
        val frameNs = 1_000_000_000L / fps
        val totalNs = seconds * 1_000_000_000L
        var useHw = true
        val dens = androidx.compose.ui.unit.Density(1f)
        val start = System.nanoTime()
        var frame = 0
        while (System.nanoTime() - start < totalNs) {
            withContext(Dispatchers.Main) {
                val lw = layer.size.width.toFloat(); val lh = layer.size.height.toFloat()
                if (lw > 0f && lh > 0f) {
                    // whole card visible: scale to fit inside 1080x1920 and pad with the app background
                    val sc = minOf(W / lw, H / lh)
                    val tx = (W - lw * sc) / 2f; val ty = (H - lh * sc) / 2f
                    if (useHw) {
                        try {
                            val c = surface.lockHardwareCanvas()
                            try {
                                c.drawColor(BG)
                                androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(dens, androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(c), androidx.compose.ui.geometry.Size(W.toFloat(), H.toFloat())) {
                                    withTransform({ translate(tx, ty); scale(sc, sc, androidx.compose.ui.geometry.Offset.Zero) }) { drawLayer(layer) }
                                }
                            } finally { surface.unlockCanvasAndPost(c) }
                            okFrames++
                        } catch (e: Exception) {
                            if (okFrames > 0) throw e
                            useHw = false // GPU draw is not available here: use the slower bitmap path
                        }
                    }
                    if (!useHw) {
                        val bmp = runCatching { layer.toImageBitmap().asAndroidBitmap() }.getOrNull()
                        if (bmp != null) {
                            val soft = if (bmp.config == Bitmap.Config.HARDWARE) (bmp.copy(Bitmap.Config.ARGB_8888, false) ?: throw IllegalStateException("bitmap copy failed")) else bmp
                            val canvas = surface.lockCanvas(null)
                            canvas.drawColor(BG)
                            val m = android.graphics.Matrix().apply { postScale(sc, sc); postTranslate(tx, ty) }
                            canvas.drawBitmap(soft, m, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                            surface.unlockCanvasAndPost(canvas)
                            if (soft != bmp) soft.recycle()
                            okFrames++
                        }
                    }
                }
                Unit
            }
            if (okFrames == 0 && System.nanoTime() - start > 1_500_000_000L) throw IllegalStateException("card capture returned no image")
            drainVideo()
            frame++
            onProgress(((System.nanoTime() - start).toFloat() / totalNs).coerceAtMost(1f) * 0.8f)
            val wait = start + frame * frameNs - System.nanoTime()
            if (wait > 0) delay(wait / 1_000_000)
        }
        stage = "finishing video"
        venc.signalEndOfInputStream()
        run {
            val end = System.currentTimeMillis() + 3000
            while (System.currentTimeMillis() < end) { if (drainVideo(10_000)) break }
        }
        if (muxer == null) throw IllegalStateException("muxer never started (video=${vFmt != null}, audio=${aFmt != null})")
        stage = "encoding audio"

        // audio: encode the PCM collected during the same window, timestamps aligned to the video timeline
        val pcmBytes = synchronized(pcm) { pcm.toByteArray() }
        val frameBytes = 2 * channels
        // Align the audio to the first video frame by wall clock: the PCM tap started recording at pcmT0Ns, the first
        // frame landed at firstVideoPts. Drop the audio that came before the frame, or delay it if it came after.
        val diffUs = if (pcmT0Ns > 0L && firstVideoPts >= 0) firstVideoPts - pcmT0Ns / 1000L else 0L
        val silenceFrames = silenceUs * rate / 1_000_000L
        val skipFrames = if (diffUs > 0) diffUs * rate / 1_000_000L + silenceFrames else 0L
        var off = (skipFrames * frameBytes).coerceAtMost(pcmBytes.size.toLong()).toInt()
        val endB = minOf(pcmBytes.size.toLong(), off + seconds.toLong() * rate * frameBytes).toInt() // never longer than the video
        var pts = if (diffUs > 0) silenceUs else maxOf(silenceUs, -diffUs)
        while (off < endB) {
            val i = aenc.dequeueInputBuffer(10_000)
            if (i >= 0) {
                val buf = aenc.getInputBuffer(i)!!
                buf.clear()
                val n = minOf(buf.remaining(), endB - off, frameBytes * 1024)
                val aligned = n / frameBytes * frameBytes
                buf.put(pcmBytes, off, aligned)
                aenc.queueInputBuffer(i, 0, aligned, pts, 0)
                pts += aligned / frameBytes * 1_000_000L / rate
                off += aligned
            }
            drainAudio()
        }
        val ei = aenc.dequeueInputBuffer(10_000)
        if (ei >= 0) aenc.queueInputBuffer(ei, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        var eos = false
        val eosEnd = System.currentTimeMillis() + 5000
        while (!eos && System.currentTimeMillis() < eosEnd) {
            val i = aenc.dequeueOutputBuffer(info, 10_000)
            if (i >= 0) {
                val buf = aenc.getOutputBuffer(i)!!
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0 && muxer != null) muxer!!.writeSampleData(aTrack, buf, info)
                eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                aenc.releaseOutputBuffer(i, false)
            } else if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                drainAudio()
            }
        }
        onProgress(1f)

        stage = "closing file"
        runCatching { venc.stop() }; runCatching { venc.release() }
        runCatching { aenc.stop() }; runCatching { aenc.release() }
        muxer?.stop()
        runCatching { muxer?.release() }
        runCatching { surface.release() }
        } finally {
            cleanups.reversed().forEach { runCatching { it() } }
        }
    }

    /** Center-crop to the 9:16 target aspect. */
    private fun cropCenter(b: Bitmap): Bitmap {
        val target = W.toFloat() / H
        val src = b.width.toFloat() / b.height
        if (kotlin.math.abs(src - target) < 0.01f) return b
        return if (src > target) {
            val w = (b.height * target).toInt()
            Bitmap.createBitmap(b, (b.width - w) / 2, 0, w, b.height)
        } else {
            val h = (b.width / target).toInt()
            Bitmap.createBitmap(b, 0, (b.height - h) / 2, b.width, h)
        }
    }

    private fun saveToGallery(ctx: Context, f: File, seconds: Int): Uri? {
        val name = "RythmGram-story-${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/RythmGram")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v) ?: return null
            ctx.contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } } ?: return null
            v.clear(); v.put(MediaStore.Video.Media.IS_PENDING, 0)
            ctx.contentResolver.update(uri, v, null, null)
            return uri
        }
        // pre-29: no storage permission, so the file goes to the app's external files dir (visible via share, not gallery)
        val dir = ctx.getExternalFilesDir("stories") ?: return null
        val dest = File(dir, name)
        f.copyTo(dest, overwrite = true)
        return Uri.fromFile(dest)
    }
}
