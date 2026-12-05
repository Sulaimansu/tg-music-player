package org.sulaimansu.tgmusic

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.cos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val STORY_PARTS = listOf(
    "profile" to "Profile", "bio" to "Bio", "lyrics" to "Lyrics",
    "viz" to "Visualizer", "time" to "Time", "name" to "App name",
)

/** Full screen "story" card meant for screen recording: profile, cover, lyrics line and an animated progress visualizer. */
@Composable
fun StoryScreen(vm: AppViewModel, np: NowPlaying, onClose: () -> Unit) {
    val hidden by Settings.storyHidden.collectAsState()
    val me by vm.me.collectAsState()
    val tracks by vm.tracks.collectAsState()
    var chrome by remember { mutableStateOf(true) }
    var panel by remember { mutableStateOf(false) }
    var touch by remember { mutableStateOf(0) }
    var exporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableStateOf(0f) }
    var exportPick by remember { mutableStateOf(false) }
    val cardLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val appCtx = LocalContext.current.applicationContext
    fun startExport(seconds: Int) {
        if (exporting) return
        if (!np.isPlaying) vm.togglePlay() // no audio flows while paused, so make sure the song plays
        exporting = true; exportProgress = 0f; chrome = false; panel = false
        scope.launch {
            val uri = VideoExport.export(appCtx, cardLayer, seconds) { exportProgress = it }
            exporting = false
            if (uri == null) {
                android.widget.Toast.makeText(appCtx, tr("Export failed") + ": " + (VideoExport.lastError ?: "unknown"), android.widget.Toast.LENGTH_LONG).show()
            }
            if (uri != null) {
                runCatching {
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "video/mp4"
                        putExtra(android.content.Intent.EXTRA_STREAM, uri)
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    appCtx.startActivity(android.content.Intent.createChooser(send, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
    }
    // controls fade away after a few seconds so the recording is clean; a tap brings them back
    LaunchedEffect(touch, panel) {
        if (chrome && !panel) { delay(3500); chrome = false }
    }
    BackHandler { if (exporting) Unit else if (panel) panel = false else onClose() }
    val t = remember(np.key, tracks) { tracks.firstOrNull { it.key == np.key } }
    val cc by vm.currentCover.collectAsState()
    val bigBmp: ImageBitmap? = if (cc.key == np.key) cc.bmp else null
    val bb = bigBmp
    val blurBg = remember(bb) {
        bb?.let {
            runCatching {
                val mid = android.graphics.Bitmap.createScaledBitmap(it.asAndroidBitmap(), 120, 120, true)
                android.graphics.Bitmap.createScaledBitmap(mid, 20, 20, true).asImageBitmap()
            }.getOrNull()
        }
    }
    val accOn by Settings.coverAccent.collectAsState()
    val accRaw = remember(blurBg) { blurBg?.let { accentFrom(it, true) } }
    val accent by androidx.compose.animation.animateColorAsState(if (accOn && accRaw != null) accRaw else Color.White, tween(600), label = "sacc")
    val pos by produceState(0L, np.key) { while (true) { value = vm.position(); delay(100) } }
    val cfg = LocalConfiguration.current
    val side = minOf(cfg.screenWidthDp - 64, (cfg.screenHeightDp * 0.34f).toInt()).coerceAtLeast(120)
    val pulseOn by Settings.storyPulse.collectAsState()
    val videoOn by Settings.storyVideo.collectAsState()
    val particles by Settings.storyParticles.collectAsState()
    val breathe by rememberInfiniteTransition(label = "br").animateFloat(
        1f, 1.03f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "breathe",
    )
    // bass energy from the real spectrum, smoothed: fast attack, slow release
    var energy by remember { mutableStateOf(0f) }
    val capMs = LocalFrameCapMs.current
    LaunchedEffect(np.isPlaying, pulseOn) {
        var last = 0L
        while (true) {
            val now = capFrame(capMs, last)
            val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceAtMost(0.05f)
            last = now
            val b = Spectrum.bands
            val raw = if (pulseOn && np.isPlaying && Spectrum.live) minOf(1f, ((b[0] + b[1] + b[2] + b[3] + b[4]) / 5f).let { it * it } * 0.5f + Spectrum.pulse()) else 0f
            val k = if (raw > energy) 1f - Math.exp((-dt * 45f).toDouble()).toFloat() else 1f - Math.exp((-dt * 9f).toDouble()).toFloat()
            energy += (raw - energy) * k
        }
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = Color.White, onBackground = Color.White, onSurfaceVariant = Color(0xCCFFFFFF), background = Color(0xFF101014))) {
        Surface(Modifier.fillMaxSize().then(if (exporting) androidx.compose.ui.Modifier.keepScreenOn() else androidx.compose.ui.Modifier).clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {
            if (panel) panel = false else { chrome = !chrome; touch++ }
        }, color = Color(0xFF101014)) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().drawWithContent {
                    cardLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(cardLayer)
                }) {
                androidx.compose.animation.Crossfade(blurBg, animationSpec = tween(700), label = "sbg") { bg ->
                    if (bg != null) Image(bg, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99000000), Color(0x55000000), Color(0xCC000000)))))
                if (particles != "off") Particles(particles, Modifier.fillMaxSize())
                Column(
                    Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 28.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val m = me
                    if ("profile" !in hidden && m != null) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(58.dp).clip(CircleShape).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                                SourceAvatar(vm, m.photoId, m.name, 52)
                                if (videoOn && m.videoId != 0) {
                                    val vp by produceState<String?>(null, m.videoId) { value = runCatching { vm.filePath(m.videoId) }.getOrNull() }
                                    vp?.let { VideoAvatar(it, 52) }
                                }
                            }
                            Spacer(Modifier.size(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (m.username.isNotEmpty()) Text("@" + m.username, style = MaterialTheme.typography.bodyMedium, color = Color(0xCCFFFFFF), maxLines = 1)
                            }
                        }
                        if ("bio" !in hidden && m.bio.isNotBlank()) {
                            Text(
                                m.bio, Modifier.fillMaxWidth().padding(top = 10.dp),
                                style = MaterialTheme.typography.bodySmall.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content),
                                color = Color(0xB3FFFFFF), maxLines = 3, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(side.dp).graphicsLayer { val s = if (pulseOn && Spectrum.live && np.isPlaying) 1f + 0.06f * energy else if (np.isPlaying) breathe else 1f; scaleX = s; scaleY = s }
                            .shadow(28.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = Color.Black)
                            .clip(RoundedCornerShape(28.dp)).background(Color(0x33FFFFFF)),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.animation.Crossfade(bb, animationSpec = tween(500), label = "scov") { b ->
                            if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else if (cc.key == np.key && cc.mini != null) Image(cc.mini!!, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
                            else Icon(Ic.Library, null, Modifier.size(64.dp), tint = Color(0x99FFFFFF))
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    Text(
                        np.title, Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.headlineSmall.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content, textAlign = TextAlign.Center),
                        fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (np.artist.isNotBlank()) Text(
                        np.artist, Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content, textAlign = TextAlign.Center),
                        color = Color(0xCCFFFFFF), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if ("lyrics" !in hidden) {
                        LyricsView(vm, np, Modifier.fillMaxWidth().height(96.dp).padding(top = 8.dp), compact = true)
                    } else Spacer(Modifier.height(16.dp))
                    if ("viz" !in hidden) {
                        Visualizer(np, pos, accent, Modifier.fillMaxWidth().height(56.dp).padding(top = 8.dp))
                    } else {
                        val f = if (np.durationMs > 0) (pos.toFloat() / np.durationMs).coerceIn(0f, 1f) else 0f
                        Box(Modifier.fillMaxWidth().padding(top = 16.dp).height(4.dp).clip(CircleShape).background(Color(0x40FFFFFF))) {
                            Box(Modifier.fillMaxWidth(f).fillMaxSize().clip(CircleShape).background(accent))
                        }
                    }
                    if ("time" !in hidden) {
                        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(fmtMs(pos), style = MaterialTheme.typography.labelMedium, color = Color(0xB3FFFFFF))
                                Text(fmtMs(np.durationMs), style = MaterialTheme.typography.labelMedium, color = Color(0xB3FFFFFF))
                            }
                        }
                    }
                    Spacer(Modifier.weight(0.6f))
                    if ("name" !in hidden) {
                        Text("RythmGram", style = MaterialTheme.typography.labelMedium, color = Color(0x80FFFFFF), letterSpacing = androidx.compose.ui.unit.TextUnit(3f, androidx.compose.ui.unit.TextUnitType.Sp))
                    }
                }
                }
                AnimatedVisibility(chrome, enter = fadeIn(tween(200)), exit = fadeOut(tween(400)), modifier = Modifier.align(Alignment.TopEnd)) {
                    Row(Modifier.systemBarsPadding().padding(4.dp)) {
                        IconButton(onClick = { exportPick = true; touch++ }) { Icon(Ic.Download, "Export video", tint = Color.White) }
                        IconButton(onClick = { panel = !panel; touch++ }) { Icon(Ic.Settings, "Customize", tint = Color.White) }
                        IconButton(onClick = onClose) { Icon(Ic.Close, "Close", tint = Color.White) }
                    }
                }
                if (exportPick) androidx.compose.material3.AlertDialog(
                    onDismissRequest = { exportPick = false },
                    title = { Text(tr("Export video")) },
                    text = { Text(tr("Records the card with the music, from the current position. The video is saved to the gallery.")) },
                    confirmButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(15, 30, 60).forEach { s -> TextButton(onClick = { exportPick = false; startExport(s) }) { Text("$s") } }
                        }
                    },
                    dismissButton = { TextButton(onClick = { exportPick = false }) { Text(tr("Cancel")) } },
                )
                if (exporting) Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {}, contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.material3.CircularProgressIndicator(progress = { exportProgress }, color = Color.White)
                        Text(tr("Exporting..."), Modifier.padding(top = 12.dp), color = Color.White)
                    }
                }
                AnimatedVisibility(panel, enter = fadeIn(tween(200)), exit = fadeOut(tween(200)), modifier = Modifier.align(Alignment.BottomCenter)) {
                    Column(
                        Modifier.fillMaxWidth().systemBarsPadding().padding(12.dp).clip(RoundedCornerShape(28.dp))
                            .background(Color(0xE6181820)).clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {}
                            .padding(vertical = 8.dp).heightIn(max = 520.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
                    ) {
                        Text(tr("Show on the card"), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), fontWeight = FontWeight.Bold, color = Color.White)
                        STORY_PARTS.forEach { (k, label) ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(tr(label), Modifier.weight(1f), color = Color.White)
                                Switch(checked = k !in hidden, onCheckedChange = { Settings.setStoryPart(k, it) })
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("Cover pulse"), Modifier.weight(1f), color = Color.White)
                            Switch(checked = pulseOn, onCheckedChange = { Settings.setStoryPulse(it) })
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("Animated profile photo"), Modifier.weight(1f), color = Color.White)
                            Switch(checked = videoOn, onCheckedChange = { Settings.setStoryVideo(it) })
                        }
                        Text(tr("Particles"), Modifier.padding(horizontal = 20.dp, vertical = 6.dp), color = Color.White)
                        Row(Modifier.padding(horizontal = 16.dp).horizontalScroll(androidx.compose.foundation.rememberScrollState())) {
                            listOf("off" to "Off", "embers" to "Embers", "ash" to "Ash", "snow" to "Snow", "fireflies" to "Fireflies", "bubbles" to "Bubbles").forEach { (k, l) ->
                                androidx.compose.material3.FilterChip(
                                    selected = particles == k, onClick = { Settings.setStoryParticles(k) },
                                    label = { Text(tr(l)) }, modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                        }
                        Text(tr("Tap the screen to hide the buttons before you record."), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = Color(0x99FFFFFF))
                    }
                }
            }
        }
    }
}

private fun fmtMs(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

/** Bars driven by the real audio spectrum (decoded PCM, no microphone). Falls back to a gentle animation when no audio data arrives. Played bars are bright, so it doubles as the progress line. */
@Composable
internal fun Visualizer(np: NowPlaying, pos: Long, accent: Color, modifier: Modifier) {
    val n = 44
    val vals = remember { FloatArray(n) }
    var tick by remember { mutableStateOf(0L) }
    val capMs = LocalFrameCapMs.current
    LaunchedEffect(np.isPlaying) {
        var last = 0L
        while (true) {
            // settled-frame skip: paused and every bar at rest means a static frame, so wake only occasionally and skip the redraw
            if (!np.isPlaying && vals.all { it < 0.002f }) { delay(400); last = 0; continue }
            val now = capFrame(capMs, last)
            val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceAtMost(0.05f)
            last = now
            val live = np.isPlaying && Spectrum.live
            val pulse = Spectrum.pulse()
            val b = Spectrum.bands
            val ph = now / 1e9f
            for (i in 0 until n) {
                val target = if (live) {
                    val x = i * (Spectrum.BANDS - 1f) / (n - 1)
                    val lo = x.toInt(); val hi = (lo + 1).coerceAtMost(Spectrum.BANDS - 1)
                    val v = b[lo] + (b[hi] - b[lo]) * (x - lo)
                    // quiet parts stay low, peaks stand out; the low bars get an extra kick on every beat
                    val sh = v * v * 0.8f + v * 0.2f
                    val kick = pulse * (if (i < n / 3) (1f - i / (n / 3f)) * 0.55f else 0.12f)
                    (sh * (0.75f + 0.25f * pulse) + kick).coerceAtMost(1f)
                } else if (np.isPlaying) {
                    0.2f + 0.15f * (1f + sin(ph * 3f + i * 0.5f))
                } else 0f
                val cur = vals[i]
                // fast attack, slow release
                val k = if (target > cur) 1f - Math.exp((-dt * 55f).toDouble()).toFloat() else 1f - Math.exp((-dt * 9f).toDouble()).toFloat()
                vals[i] = cur + (target - cur) * k
            }
            tick = now
        }
    }
    val frac = if (np.durationMs > 0) (pos.toFloat() / np.durationMs).coerceIn(0f, 1f) else 0f
    Canvas(modifier) {
        tick.hashCode()
        val gap = 4.dp.toPx()
        val w = (size.width - gap * (n - 1)) / n
        for (i in 0 until n) {
            val h = (0.06f + 0.94f * vals[i]).coerceIn(0.06f, 1f) * size.height
            val played = (i + 0.5f) / n <= frac
            drawRoundRect(
                color = if (played) accent else Color(0x55FFFFFF),
                topLeft = Offset(i * (w + gap), (size.height - h) / 2f),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2f, w / 2f),
            )
        }
    }
}

/** Muted, looping profile video (Telegram animated profile photo), drawn in a circle. */
@Composable
private fun VideoAvatar(path: String, size: Int) {
    androidx.compose.ui.viewinterop.AndroidView(
        modifier = Modifier.size(size.dp).clip(CircleShape),
        factory = { ctx ->
            android.view.TextureView(ctx).apply {
                var mp: android.media.MediaPlayer? = null
                surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                        mp = runCatching {
                            android.media.MediaPlayer().apply {
                                setDataSource(path)
                                setSurface(android.view.Surface(st))
                                isLooping = true
                                setVolume(0f, 0f)
                                setOnPreparedListener { it.start() }
                                setOnErrorListener { _, _, _ -> true }
                                prepareAsync()
                            }
                        }.getOrNull()
                    }
                    override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean { runCatching { mp?.release() }; mp = null; return true }
                    override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) {}
                }
            }
        },
    )
}

private class Pt(val x: Float, val y: Float, val sp: Float, val sz: Float, val ph: Float, val sw: Float)

/** Background particles. Positions are a pure function of time, so they stay smooth and cost almost nothing. */
@Composable
internal fun Particles(style: String, modifier: Modifier, reactive: Boolean = true) {
    val pts = remember(style) {
        val r = java.util.Random(7)
        List(if (style == "snow") 60 else 42) { Pt(r.nextFloat(), r.nextFloat(), 0.4f + r.nextFloat(), 0.4f + r.nextFloat(), r.nextFloat() * 6.28f, 0.5f + r.nextFloat()) }
    }
    var t by remember { mutableStateOf(0f) }
    var boost by remember { mutableStateOf(0f) }
    val capMs = LocalFrameCapMs.current
    LaunchedEffect(style, reactive) {
        var last = 0L
        var e = 0f
        while (true) {
            // settled-frame skip: no live music and no pulse left, so the drift runs at ~30 fps instead of full refresh
            val now = if (!Spectrum.live && e < 0.002f) { delay(maxOf(33L, capMs)); System.nanoTime() } else capFrame(capMs, last)
            val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceAtMost(0.05f)
            last = now
            // they follow the music: faster and a little bigger with energy, and a quick jump on each beat
            val target = if (reactive && Spectrum.live) minOf(1f, Spectrum.energy * 1.6f + Spectrum.pulse() * 0.8f) else 0f
            e += (target - e) * (1f - Math.exp((-dt * (if (target > e) 20f else 4f)).toDouble()).toFloat())
            boost = e
            t += dt * (0.7f + 2.6f * e)
        }
    }
    Canvas(modifier) {
        val w = size.width; val h = size.height; val d = density * 0.5f * (1f + 0.3f * boost)
        for (p in pts) {
            when (style) {
                "embers" -> {
                    val y = 1f - ((p.y + t * 0.06f * p.sp) % 1f)
                    val x = p.x + sin(t * p.sw + p.ph) * 0.04f
                    val a = (sin(t * 6f * p.sw + p.ph) * 0.3f + 0.7f) * (if (y < 0.25f) y / 0.25f else 1f)
                    val c = if (p.sz > 0.9f) Color(0xFFFFB347) else Color(0xFFFF6A2B)
                    drawCircle(c.copy(alpha = a * 0.22f), 4f * d * p.sz, Offset(x * w, y * h))
                    drawCircle(c.copy(alpha = a), 2.4f * d * p.sz, Offset(x * w, y * h))
                }
                "ash" -> {
                    val y = (p.y + t * 0.035f * p.sp) % 1f
                    val x = p.x + sin(t * 0.6f * p.sw + p.ph) * 0.05f
                    drawCircle(Color(0xFFBDBDBD).copy(alpha = 0.45f * p.sz.coerceAtMost(1f)), 2.2f * d * p.sz, Offset(x * w, y * h))
                }
                "snow" -> {
                    val y = (p.y + t * 0.05f * p.sp) % 1f
                    val x = p.x + sin(t * 0.8f * p.sw + p.ph) * 0.035f
                    drawCircle(Color.White.copy(alpha = 0.5f + 0.4f * p.sz.coerceAtMost(1f)), 2.4f * d * p.sz, Offset(x * w, y * h))
                }
                "fireflies" -> {
                    val x = p.x + sin(t * 0.35f * p.sw + p.ph) * 0.08f
                    val y = p.y + cos(t * 0.3f * p.sp + p.ph) * 0.06f
                    val a = (sin(t * 1.6f * p.sw + p.ph) * 0.5f + 0.5f)
                    drawCircle(Color(0xFFE9F57A).copy(alpha = a * 0.18f), 6f * d * p.sz, Offset(x * w, y * h))
                    drawCircle(Color(0xFFF4FFB0).copy(alpha = a), 2.2f * d * p.sz, Offset(x * w, y * h))
                }
                else -> { // bubbles
                    val y = 1f - ((p.y + t * 0.045f * p.sp) % 1f)
                    val x = p.x + sin(t * 0.9f * p.sw + p.ph) * 0.03f
                    val rr = 5f * d + 9f * d * p.sz
                    drawCircle(Color.White.copy(alpha = 0.10f), rr, Offset(x * w, y * h))
                    drawCircle(Color.White.copy(alpha = 0.45f), rr, Offset(x * w, y * h), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f * d))
                }
            }
        }
    }
}
