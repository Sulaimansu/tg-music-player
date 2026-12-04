package org.sulaimansu.tgmusic

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sqrt

/** Latest audio spectrum, written by the player's audio thread and read by the story card. No microphone is used: it taps the decoded PCM. */
object Spectrum {
    const val BANDS = 32
    @Volatile var bands = FloatArray(BANDS)
    @Volatile var updatedAt = 0L
    /** Last detected beat (kick/bass onset): time and strength 0..1. Use pulse() for a decaying value. */
    @Volatile var beatAt = 0L
    @Volatile var beatStrength = 0f
    @Volatile var energy = 0f
    /** Set while a video export records: receives copies of the decoded 16-bit PCM that passes through. */
    @Volatile var pcmRecorder: ((ByteArray) -> Unit)? = null
    @Volatile var pcmRate = 0
    @Volatile var pcmChannels = 0
    fun pulse(): Float { val dt = System.currentTimeMillis() - beatAt; return if (dt > 600) 0f else beatStrength * Math.exp(-dt / 140.0).toFloat() }
    val live get() = System.currentTimeMillis() - updatedAt < 400
}

@OptIn(UnstableApi::class)
class SpectrumProcessor : BaseAudioProcessor() {
    private val n = 1024
    private val win = FloatArray(n) { (0.5 - 0.5 * cos(2.0 * PI * it / (n - 1))).toFloat() }
    private val re = FloatArray(n)
    private val im = FloatArray(n)
    private val ring = FloatArray(n)
    private var fill = 0
    private var rate = 44100
    private var channels = 2
    private var edges = IntArray(Spectrum.BANDS + 1)
    private val smooth = FloatArray(Spectrum.BANDS)
    private var bassAvg = 0f
    private var lastBeat = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) return AudioProcessor.AudioFormat.NOT_SET
        rate = inputAudioFormat.sampleRate
        channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        Spectrum.pcmRate = rate; Spectrum.pcmChannels = channels
        // log spaced bands from 50 Hz to 12 kHz (bounded by Nyquist)
        val lo = 50.0
        val hi = minOf(12000.0, rate / 2.0 - 1)
        val bin = rate.toDouble() / n
        for (i in 0..Spectrum.BANDS) {
            val f = lo * Math.pow(hi / lo, i.toDouble() / Spectrum.BANDS)
            edges[i] = (f / bin).toInt().coerceIn(1, n / 2 - 1)
        }
        for (i in 1..Spectrum.BANDS) if (edges[i] <= edges[i - 1]) edges[i] = (edges[i - 1] + 1).coerceAtMost(n / 2)
        fill = 0
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: java.nio.ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        Spectrum.pcmRecorder?.let { rec ->
            val copy = ByteArray(size)
            val d = inputBuffer.duplicate()
            d.get(copy)
            runCatching { rec(copy) }
        }
        val out = replaceOutputBuffer(size)
        val dup = inputBuffer.duplicate().order(ByteOrder.nativeOrder())
        val frameBytes = 2 * channels
        while (dup.remaining() >= frameBytes) {
            var s = 0f
            for (c in 0 until channels) s += dup.short / 32768f
            ring[fill++] = s / channels
            if (fill == n) { analyze(); fill = 0 }
        }
        out.put(inputBuffer)
        out.flip()
    }

    override fun onFlush() { fill = 0 }
    override fun onReset() { fill = 0; bassAvg = 0f; java.util.Arrays.fill(smooth, 0f) }

    private fun analyze() {
        for (i in 0 until n) { re[i] = ring[i] * win[i]; im[i] = 0f }
        fft()
        val out = FloatArray(Spectrum.BANDS)
        for (b in 0 until Spectrum.BANDS) {
            var peak = 0f
            for (k in edges[b] until maxOf(edges[b + 1], edges[b] + 1)) {
                val m = sqrt(re[k] * re[k] + im[k] * im[k]) / (n / 4f)
                if (m > peak) peak = m
            }
            // dB scale: -60 dB .. -6 dB mapped to 0..1, with a slight tilt so highs are visible
            val db = 20f * log10(peak + 1e-6f) + b * 0.45f
            out[b] = ((db + 60f) / 54f).coerceIn(0f, 1f)
        }
        // onset detection on the bass: a beat is a clear jump above the recent average
        var bass = 0f
        for (b in 0 until 6) bass += out[b]
        bass /= 6f
        var all = 0f
        for (b in 0 until Spectrum.BANDS) all += out[b]
        Spectrum.energy = all / Spectrum.BANDS
        val now = System.currentTimeMillis()
        if (bass > bassAvg * 1.25f + 0.08f && now - lastBeat > 140) {
            lastBeat = now
            Spectrum.beatStrength = ((bass - bassAvg) * 3f).coerceIn(0.35f, 1f)
            Spectrum.beatAt = now
        }
        bassAvg += (bass - bassAvg) * 0.04f
        Spectrum.bands = out
        Spectrum.updatedAt = System.currentTimeMillis()
    }

    private fun fft() {
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { val tr = re[i]; re[i] = re[j]; re[j] = tr; val ti = im[i]; im[i] = im[j]; im[j] = ti }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wr = cos(ang).toFloat(); val wi = kotlin.math.sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var cr = 1f; var ci = 0f
                for (k in 0 until len / 2) {
                    val a = i + k; val b = i + k + len / 2
                    val xr = re[b] * cr - im[b] * ci
                    val xi = re[b] * ci + im[b] * cr
                    re[b] = re[a] - xr; im[b] = im[a] - xi
                    re[a] += xr; im[a] += xi
                    val nr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = nr
                }
                i += len
            }
            len = len shl 1
        }
    }
}
