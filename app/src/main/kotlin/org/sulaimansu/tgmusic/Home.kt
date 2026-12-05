@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package org.sulaimansu.tgmusic

import android.graphics.BitmapFactory
import android.net.Uri
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

// ---------- wallpaper mode helpers ----------

/** True when Home is drawn as the live wallpaper. */
val LocalWallpaperMode = androidx.compose.runtime.compositionLocalOf { false }
/** Minimum milliseconds between animation frames (0 = every frame). Set by the wallpaper from its fps setting. */
val LocalFrameCapMs = androidx.compose.runtime.compositionLocalOf { 0L }

/** Next animation frame time in nanos, skipping frames until at least capMs passed since `last`. */
suspend fun capFrame(capMs: Long, last: Long): Long {
    while (true) {
        val n = androidx.compose.runtime.withFrameNanos { it }
        if (capMs <= 0L || last == 0L || (n - last) / 1_000_000L >= capMs - 3) return n
    }
}

// ---------- background ----------

@Composable
private fun HomeBackground(th: HT, active: Boolean) {
    val file = th.s("bgFile", "")
    val type = th.s("bgType", "none")
    if (file.isEmpty() || type == "none") return
    val path = File(HomeStore.bgDir(), file)
    if (!path.exists()) return
    if (type == "image") {
        val bmp by produceState<ImageBitmap?>(null, file) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path.path, o)
                    var s = 1
                    while (o.outWidth / (s * 2) >= 1440 && o.outHeight / (s * 2) >= 1440) s *= 2
                    BitmapFactory.decodeFile(path.path, BitmapFactory.Options().apply { inSampleSize = s })?.asImageBitmap()
                }.getOrNull()
            }
        }
        bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    } else {
        VideoBackground(path, active)
    }
}

/** Muted, looping video. It pauses whenever Home is not visible and is released when the screen leaves. */
@Composable
private fun VideoBackground(path: File, active: Boolean) {
    val ctx = LocalContext.current
    val player = remember(path.path) {
        ExoPlayer.Builder(ctx).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            setMediaItem(MediaItem.fromUri(Uri.fromFile(path)))
            prepare()
        }
    }
    DisposableEffect(player) {
        val ls = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { WLog.i("video error: " + error.errorCodeName + " " + error.message) }
            override fun onRenderedFirstFrame() { WLog.i("video first frame rendered") }
        }
        player.addListener(ls)
        onDispose { runCatching { player.removeListener(ls); player.release() } }
    }
    LaunchedEffect(active, player) { runCatching { player.playWhenReady = active } }
    // pause when the app goes to the background
    val owner = ctx as? androidx.lifecycle.LifecycleOwner
    DisposableEffect(owner, player, active) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            runCatching {
                if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) player.playWhenReady = false
                else if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) player.playWhenReady = active
            }
        }
        owner?.lifecycle?.addObserver(obs)
        onDispose { owner?.lifecycle?.removeObserver(obs) }
    }
    AndroidView(factory = { c -> SurfaceView(c).also { runCatching { player.setVideoSurfaceView(it) } } }, modifier = Modifier.fillMaxSize())
}

// ---------- fonts ----------

private fun fontFor(kind: String, file: String): FontFamily = when (kind) {
    "serif" -> FontFamily.Serif
    "mono" -> FontFamily.Monospace
    "cursive" -> FontFamily.Cursive
    "sans" -> FontFamily.SansSerif
    "custom" -> runCatching {
        FontFamily(androidx.compose.ui.text.font.Font(File(HomeStore.fontDir(), file)))
    }.getOrDefault(FontFamily.Default)
    else -> FontFamily.Default
}

// ---------- movable widget frame ----------

private const val MIN_W = 0.25f
private const val MIN_H = 0.10f

@Composable
internal fun Movable(
    xIn: Float, yIn: Float, wIn: Float, hIn: Float, cw: Float, ch: Float,
    editing: Boolean, selected: Boolean, onSelect: () -> Unit,
    onCommit: (Float, Float, Float, Float) -> Unit, content: @Composable () -> Unit,
) {
    // stable state objects: the gesture lambdas below are created once and must keep writing to the same state
    var x by remember { mutableStateOf(xIn) }
    var y by remember { mutableStateOf(yIn) }
    var w by remember { mutableStateOf(wIn) }
    var h by remember { mutableStateOf(hIn) }
    // one clamp for everything: size within [min, 1], position within [0, 1 - size], in the same fractions used for drawing
    fun fix() {
        w = w.coerceIn(MIN_W, 1f); h = h.coerceIn(MIN_H, 1f)
        x = x.coerceIn(0f, 1f - w); y = y.coerceIn(0f, 1f - h)
    }
    LaunchedEffect(xIn, yIn, wIn, hIn) { x = xIn; y = yIn; w = wIn; h = hIn; fix() }
    val cwS by rememberUpdatedState(cw)
    val chS by rememberUpdatedState(ch)
    val commit by rememberUpdatedState(onCommit)
    val sel by rememberUpdatedState(onSelect)
    val d = LocalDensity.current
    val frame = if (editing) Modifier.border(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color(0x66FFFFFF), RoundedCornerShape(12.dp)) else Modifier
    val drag = if (editing) Modifier.pointerInput(Unit) {
        detectDragGestures(onDragStart = { sel() }, onDragEnd = { commit(x, y, w, h) }) { c, a ->
            c.consume()
            x += a.x / cwS; y += a.y / chS; fix()
        }
    } else Modifier
    // The root is forced LTR so TopStart is the physical left edge: x * width is then measured from the left in every language.
    // (In RTL the default TopStart is the right edge, which shifted the widget by (1 - w) * width and let it leave the screen.)
    val realDir = androidx.compose.ui.platform.LocalLayoutDirection.current
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
    Box(Modifier.fillMaxSize()) {
    Box(
        Modifier.absoluteOffset { IntOffset((x * cw).roundToInt(), (y * ch).roundToInt()) }
            .size(with(d) { (w * cw).toDp() }, with(d) { (h * ch).toDp() })
            .then(frame).then(drag),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides realDir) {
        content()
        if (editing) {
            Box(
                Modifier.align(Alignment { sz, sp, _ -> IntOffset(sp.width - sz.width, sp.height - sz.height) }).size(26.dp).background(MaterialTheme.colorScheme.primary, CircleShape)
                    .pointerInput(Unit) {
                        detectDragGestures(onDragStart = { sel() }, onDragEnd = { commit(x, y, w, h) }) { c, a ->
                            c.consume()
                            // resize keeps the top-left corner fixed
                            w = (w + a.x / cwS).coerceIn(MIN_W, 1f - x)
                            h = (h + a.y / chS).coerceIn(MIN_H, 1f - y)
                        }
                    },
            )
        }
        }
    }
    }
    }
}

// ---------- widgets ----------

@Composable
private fun PlayerWidget(vm: AppViewModel, np: NowPlaying, th: HT, plain: Boolean = false, onOpen: () -> Unit) {
    val mode = th.s("pColor", "dark")
    val glass = th.f("pGlass", 0.55f)
    val base = when (mode) {
        "light" -> Color.White
        "accent" -> MaterialTheme.colorScheme.primaryContainer
        else -> Color.Black
    }
    val fg = when (mode) { "light" -> Color(0xFF111111); "accent" -> MaterialTheme.colorScheme.onPrimaryContainer; else -> Color.White }
    val shape = RoundedCornerShape(th.i("pRadius", 24).dp)
    val cc by vm.currentCover.collectAsState()
    val cb = if (cc.key == np.key) (cc.bmp ?: cc.mini) else null
    val layout = th.s("pLayout", "card").let { if (plain && it == "cover") "card" else it }
    val showCover = th.b("pCover", true)
    val showArtist = th.b("pArtist", true)
    val showButtons = !plain && th.b("pButtons", true)
    val showProgress = !plain && th.b("pProgress", true)
    Box(Modifier.fillMaxSize().clip(shape).background(base.copy(alpha = glass)).clickable { onOpen() }) {
        if (!np.hasItem) {
            Text(tr("Nothing playing"), Modifier.align(Alignment.Center), color = fg.copy(alpha = 0.7f))
            return@Box
        }
        val frac = if (np.durationMs > 0) (np.positionMs.toFloat() / np.durationMs).coerceIn(0f, 1f) else 0f
        @Composable fun coverBox(m: Modifier) {
            if (cb != null) Image(cb, null, m.clip(RoundedCornerShape((th.i("pRadius", 24) / 2).dp)), contentScale = ContentScale.Crop)
            else Box(m.clip(RoundedCornerShape((th.i("pRadius", 24) / 2).dp)).background(fg.copy(alpha = 0.15f)))
        }
        @Composable fun buttons() {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.previous() }) { Icon(Ic.Prev, "Previous", tint = fg) }
                IconButton(onClick = { vm.togglePlay() }) { Icon(if (np.isPlaying) Ic.Pause else Ic.Play, "Play or pause", tint = fg) }
                IconButton(onClick = { vm.next() }) { Icon(Ic.Next, "Next", tint = fg) }
            }
        }
        @Composable fun bar() {
            Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(fg.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(fg))
            }
        }
        @Composable fun texts(align: TextAlign) {
            Text(np.title, color = fg, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align, modifier = Modifier.fillMaxWidth())
            if (showArtist) Text(np.artist, color = fg.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
        }
        when (layout) {
            "cover" -> coverBox(Modifier.fillMaxSize())
            "minimal" -> Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                texts(TextAlign.Center)
                if (showButtons) buttons()
                if (showProgress) bar()
            }
            "big" -> Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (showCover) coverBox(Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true))
                Spacer(Modifier.height(6.dp))
                texts(TextAlign.Center)
                if (showButtons) buttons()
                if (showProgress) bar()
            }
            else -> Row(Modifier.fillMaxSize().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (showCover) { coverBox(Modifier.fillMaxHeight().aspectRatio(1f)); Spacer(Modifier.width(10.dp)) }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    texts(TextAlign.Start)
                    if (showButtons) buttons()
                    if (showProgress) bar()
                }
            }
        }
    }
}

@Composable
private fun LyricsWidget(vm: AppViewModel, np: NowPlaying, th: HT) {
    val tracks by vm.tracks.collectAsState()
    val t = remember(np.key, tracks) { tracks.firstOrNull { it.key == np.key } }
    val res by produceState<LyricsResult?>(null, np.key) {
        value = null
        var tries = 0
        while (value == null && tries < 8) {
            value = withContext(Dispatchers.IO) { runCatching { Online.lyricsCached(t?.title ?: np.title, t?.artist ?: np.artist)?.result }.getOrNull() }
            if (value == null) delay(4000)
            tries++
        }
    }
    val pos by produceState(0L) { while (true) { value = vm.position(); delay(150) } }
    val offsetMs by Settings.lyricsOffsetMs.collectAsState() // same manual "Lyrics timing" as the Player
    val l = res ?: return
    if (LocalWallpaperMode.current && l.synced.isEmpty()) return // wallpaper shows only timestamp-synced lyrics
    val fam = fontFor(th.s("lFont", "system"), th.s("lFile", ""))
    val align = when (th.s("lAlign", "center")) { "start" -> TextAlign.Start; "end" -> TextAlign.End; else -> TextAlign.Center }
    val color = Color(th.l("lColor", 0xFFFFFFFF))
    val size = th.i("lSize", 22)
    val shadow = if (th.b("lShadow", true)) Shadow(Color.Black.copy(alpha = 0.8f), Offset(2f, 2f), 8f) else null
    val lines: List<String>
    val cur: Int
    if (l.synced.isNotEmpty()) {
        lines = l.synced.map { it.second.ifBlank { "\u266A" } }
        cur = l.synced.indexOfLast { it.first <= pos + 300 + offsetMs }.coerceAtLeast(0)
    } else {
        lines = l.plain.lines().filter { it.isNotBlank() }
        cur = 0
    }
    if (lines.isEmpty()) return
    // Smooth line transition: the window position animates as a float, so on a line change the lines slide
    // vertically and crossfade (alpha + scale follow the distance to the animated current line).
    // A seek that jumps more than 2 lines snaps instead of cascading through every line.
    var prev by remember { mutableStateOf(cur) }
    val far = abs(cur - prev) > 2
    prev = cur
    val anim by animateFloatAsState(cur.toFloat(), if (far) snap() else tween(300, easing = FastOutSlowInEasing), label = "lyrics")
    val d = LocalDensity.current
    val slotH = with(d) { (size * 1.35f).sp.toPx() }
    val n = th.i("lLines", 3)
    val span = if (n >= 3) 1f else 0.6f
    val lo = kotlin.math.max(0, kotlin.math.floor(anim - span - 1).toInt())
    val hi = kotlin.math.min(lines.lastIndex, kotlin.math.ceil(anim + span + 1).toInt())
    Box(Modifier.fillMaxSize().clipToBounds()) {
        for (i in lo..hi) {
            val dist = abs(i - anim)
            if (dist > span + 0.5f) continue
            val vis = min(dist, 1f)
            Text(
                lines[i],
                Modifier.align(Alignment.Center).fillMaxWidth().graphicsLayer {
                    translationY = (i - anim) * slotH
                    val s = 1f - 0.22f * vis
                    scaleX = s; scaleY = s
                    alpha = (1f - 0.5f * vis) * (1f - (dist - span).coerceIn(0f, 0.5f) * 2f)
                },
                textAlign = align, maxLines = 3, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = fam, fontSize = size.toFloat().sp, shadow = shadow,
                    fontWeight = if (dist < 0.5f) FontWeight.Bold else FontWeight.Normal, textDirection = androidx.compose.ui.text.style.TextDirection.Content),
                color = color,
            )
        }
    }
}

@Composable
private fun ClockWidget(th: HT) {
    val ctx = LocalContext.current
    val now by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); delay(1000) } }
    val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
    val time = java.text.SimpleDateFormat(if (is24) "HH:mm" else "h:mm", java.util.Locale.getDefault()).format(java.util.Date(now))
    val date = java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "EEEEMMMd"), java.util.Locale.getDefault()).format(java.util.Date(now))
    val fam = fontFor(th.s("cFont", "system"), th.s("cFile", ""))
    val color = Color(th.l("cColor", 0xFFFFFFFF))
    val size = th.i("cSize", 56)
    val shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(2f, 2f), 8f)
    val showDate = th.b("cDate", true)
    if (th.s("cStyle", "big") == "minimal") {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Text(time, color = color, style = TextStyle(fontFamily = fam, fontSize = (size * 0.5f).sp, fontWeight = FontWeight.SemiBold, shadow = shadow))
            if (showDate) Text("  $date", color = color.copy(alpha = 0.8f), style = TextStyle(fontFamily = fam, fontSize = (size * 0.3f).sp, shadow = shadow))
        }
    } else {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Text(time, color = color, style = TextStyle(fontFamily = fam, fontSize = size.sp, fontWeight = FontWeight.Bold, shadow = shadow))
            if (showDate) Text(date, color = color.copy(alpha = 0.85f), style = TextStyle(fontFamily = fam, fontSize = (size * 0.3f).sp, shadow = shadow))
        }
    }
}

// ---------- screen ----------

@Composable
fun HomeScreen(vm: AppViewModel, np: NowPlaying, active: Boolean, goTab: (Int) -> Unit, openFull: () -> Unit, wallpaper: Boolean = false) {
    val themes by HomeStore.themes.collectAsState()
    val activeId by HomeStore.activeId.collectAsState()
    val th = remember(themes, activeId) { HomeStore.active() }
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(active) {
        val win = (view.context as? android.app.Activity)?.window
        val ctl = win?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        runCatching {
            if (active) {
                ctl?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                ctl?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            } else ctl?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose { runCatching { ctl?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) } }
    }
    var edit by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var sel by remember { mutableStateOf("player") }
    var tab by remember { mutableStateOf("player") }
    var chrome by remember { mutableStateOf(true) }
    // keep the screen on while Home is visible; released automatically when Home leaves composition or the app backgrounds
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF101014)).then(if (active && !wallpaper) Modifier.keepScreenOn() else Modifier)) {
        val d = LocalDensity.current
        val cw = with(d) { maxWidth.toPx() }
        val chh = with(d) { maxHeight.toPx() }
        HomeBackground(th, active && !edit.let { false })
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = th.f("dim", 0.3f))).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { if (!edit) chrome = !chrome })
        val particles = th.s("hParticles", "off")
        if (particles != "off") Particles(particles, Modifier.fillMaxSize(), th.b("hParticlesReact", true))
        if (edit && panel) Box(Modifier.fillMaxSize().clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { panel = false })
        if (th.b("clockOn", false)) {
            Movable(th.f("cx", 0.06f), th.f("cy", 0.08f), th.f("cw", 0.6f), th.f("ch", 0.14f), cw, chh, edit, sel == "clock", { sel = "clock"; tab = "clock"; panel = false },
                { x, y, w, h -> HomeStore.update { it.put("cx", x.toDouble()).put("cy", y.toDouble()).put("cw", w.toDouble()).put("ch", h.toDouble()) } }) { ClockWidget(th) }
        }
        if (th.b("lyricsOn", true)) {
            Movable(th.f("lx", 0.06f), th.f("ly", 0.30f), th.f("lw", 0.88f), th.f("lh", 0.24f), cw, chh, edit, sel == "lyrics", { sel = "lyrics"; tab = "lyrics"; panel = false },
                { x, y, w, h -> HomeStore.update { it.put("lx", x.toDouble()).put("ly", y.toDouble()).put("lw", w.toDouble()).put("lh", h.toDouble()) } }) { LyricsWidget(vm, np, th) }
        }
        Movable(th.f("px", 0.05f), th.f("py", 0.60f), th.f("pw", 0.90f), th.f("ph", 0.17f), cw, chh, edit, sel == "player", { sel = "player"; tab = "player"; panel = false },
            { x, y, w, h -> HomeStore.update { it.put("px", x.toDouble()).put("py", y.toDouble()).put("pw", w.toDouble()).put("ph", h.toDouble()) } }) {
            PlayerWidget(vm, np, th, plain = wallpaper) { if (!edit) openFull() }
        }
        if (th.b("visOn", false)) {
            Movable(th.f("vx", 0.05f), th.f("vy", 0.84f), th.f("vw", 0.90f), th.f("vh", 0.10f), cw, chh, edit, sel == "vis", { sel = "vis"; tab = "vis"; panel = false },
                { x, y, w, h -> HomeStore.update { it.put("vx", x.toDouble()).put("vy", y.toDouble()).put("vw", w.toDouble()).put("vh", h.toDouble()) } }) { VisWidget(vm, np) }
        }
        androidx.compose.animation.AnimatedVisibility((chrome && !wallpaper) || edit, enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)), exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(300)), modifier = Modifier.align(Alignment.TopEnd)) {
        Row(Modifier.statusBarsPadding().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (edit && !panel) Surface(shape = RoundedCornerShape(20.dp), color = Color.Black.copy(alpha = 0.45f), modifier = Modifier.clickable { panel = true }) {
                Text(tr("Options"), Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = Color.White)
            }
            Surface(shape = RoundedCornerShape(20.dp), color = Color.Black.copy(alpha = 0.45f), modifier = Modifier.clickable { edit = !edit; panel = edit }) {
                Text(tr(if (edit) "Done" else "Edit"), Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = Color.White)
            }
            if (!edit) Box {
                Surface(shape = RoundedCornerShape(20.dp), color = Color.Black.copy(alpha = 0.45f), modifier = Modifier.clickable { menu = true }) {
                    Text(tr("Menu"), Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = Color.White)
                }
                androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    listOf(1 to "Library", 2 to "Sources", 3 to "Settings").forEach { (i, l) ->
                        androidx.compose.material3.DropdownMenuItem(text = { Text(tr(l)) }, onClick = { menu = false; goTab(i) })
                    }
                }
            }
        }
        }
        if (edit && panel) {
            Surface(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 330.dp),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), tonalElevation = 8.dp,
            ) {
                Column(Modifier.padding(top = 8.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("player" to "Player", "lyrics" to "Lyrics", "clock" to "Clock", "vis" to "Visualizer", "bg" to "Background", "themes" to "Themes").forEach { (k, v) ->
                            FilterChip(selected = tab == k, onClick = { tab = k; if (k == "player" || k == "lyrics" || k == "clock" || k == "vis") sel = k }, label = { Text(tr(v)) })
                        }
                    }
                    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val prefix = when (tab) { "player" -> "p"; "lyrics" -> "l"; "clock" -> "c"; "vis" -> "v"; else -> "" }
                        if (prefix.isNotEmpty()) androidx.compose.material3.TextButton(onClick = {
                            HomeStore.update { o -> listOf("x", "y", "w", "h").forEach { o.remove(prefix + it) } }
                        }) { Text(tr("Reset position and size")) }
                        androidx.compose.material3.TextButton(onClick = {
                            HomeStore.update { o -> listOf("p", "l", "c", "v").forEach { p -> listOf("x", "y", "w", "h").forEach { o.remove(p + it) } } }
                        }) { Text(tr("Reset layout")) }
                    }
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        when (tab) {
                            "player" -> PlayerOptions(th)
                            "lyrics" -> LyricsOptions(th)
                            "clock" -> ClockOptions(th)
                            "vis" -> VisOptions(th)
                            "bg" -> BackgroundOptions(th)
                            else -> ThemeOptions(th)
                        }
                    }
                }
            }
        }
    }
}

// ---------- edit panel ----------

@Composable
private fun Opt(title: String, options: List<Pair<String, String>>, current: String, onPick: (String) -> Unit) {
    Text(tr(title), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (k, v) -> FilterChip(selected = current == k, onClick = { onPick(k) }, label = { Text(tr(v)) }) }
    }
}

@Composable
private fun Sw(title: String, v: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr(title), Modifier.weight(1f))
        Switch(checked = v, onCheckedChange = onChange)
    }
}

@Composable
private fun Sl(title: String, v: Float, range: ClosedFloatingPointRange<Float>, onDone: (Float) -> Unit) {
    var x by remember(v) { mutableStateOf(v) }
    Text(tr(title), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(value = x, onValueChange = { x = it }, valueRange = range, onValueChangeFinished = { onDone(x) })
}

private val colorChoices = listOf("white" to 0xFFFFFFFFL, "black" to 0xFF000000L, "yellow" to 0xFFFFE066L, "pink" to 0xFFFF8FB1L, "blue" to 0xFF7FB8FFL, "green" to 0xFF9BE89BL)

@Composable
private fun ColorOpt(title: String, current: Long, onPick: (Long) -> Unit) {
    Text(tr(title), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        colorChoices.forEach { (_, c) ->
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                    .border(if (current == c) 3.dp else 1.dp, if (current == c) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                    .clickable { onPick(c) },
            )
        }
    }
}

private fun copyPicked(ctx: android.content.Context, uri: Uri, dest: File): Boolean = try {
    ctx.contentResolver.openInputStream(uri)?.use { i -> dest.outputStream().use { o -> i.copyTo(o) } } != null
} catch (_: Exception) { false }

@Composable
private fun FontOpts(th: HT, kindKey: String, fileKey: String) {
    val ctx = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = "f" + System.currentTimeMillis() + ".ttf"
            if (copyPicked(ctx, uri, File(HomeStore.fontDir(), name))) HomeStore.update { it.put(kindKey, "custom").put(fileKey, name) }
        }
    }
    Opt("Font", listOf("system" to "Default", "sans" to "Sans", "serif" to "Serif", "mono" to "Mono", "cursive" to "Cursive", "custom" to "My font"), th.s(kindKey, "system")) { HomeStore.update { o -> o.put(kindKey, it) } }
    OutlinedButton(onClick = { pick.launch(arrayOf("*/*")) }) { Text(tr("Import a font file")) }
}

@Composable
private fun PlayerOptions(th: HT) {
    Opt("Layout", listOf("card" to "Card", "minimal" to "Minimal", "big" to "Big cover", "cover" to "Cover only"), th.s("pLayout", "card")) { HomeStore.update { o -> o.put("pLayout", it) } }
    Opt("Color", listOf("dark" to "Dark", "light" to "Light", "accent" to "Accent"), th.s("pColor", "dark")) { HomeStore.update { o -> o.put("pColor", it) } }
    Sl("Transparency", th.f("pGlass", 0.55f), 0f..1f) { v -> HomeStore.update { it.put("pGlass", v.toDouble()) } }
    Sl("Corner radius", th.i("pRadius", 24).toFloat(), 0f..48f) { v -> HomeStore.update { it.put("pRadius", v.roundToInt()) } }
    Sw("Cover", th.b("pCover", true)) { v -> HomeStore.update { it.put("pCover", v) } }
    Sw("Artist", th.b("pArtist", true)) { v -> HomeStore.update { it.put("pArtist", v) } }
    Sw("Buttons", th.b("pButtons", true)) { v -> HomeStore.update { it.put("pButtons", v) } }
    Sw("Progress", th.b("pProgress", true)) { v -> HomeStore.update { it.put("pProgress", v) } }
    Text(tr("Drag the player to move it and the corner dot to resize."), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun LyricsOptions(th: HT) {
    Sw("Show lyrics", th.b("lyricsOn", true)) { v -> HomeStore.update { it.put("lyricsOn", v) } }
    FontOpts(th, "lFont", "lFile")
    Sl("Size", th.i("lSize", 22).toFloat(), 12f..48f) { v -> HomeStore.update { it.put("lSize", v.roundToInt()) } }
    Opt("Lines", listOf("1" to "1 line", "3" to "3 lines"), th.i("lLines", 3).toString()) { HomeStore.update { o -> o.put("lLines", it.toInt()) } }
    Opt("Align", listOf("start" to "Start", "center" to "Center", "end" to "End"), th.s("lAlign", "center")) { HomeStore.update { o -> o.put("lAlign", it) } }
    ColorOpt("Color", th.l("lColor", 0xFFFFFFFF)) { c -> HomeStore.update { it.put("lColor", c) } }
    Sw("Shadow", th.b("lShadow", true)) { v -> HomeStore.update { it.put("lShadow", v) } }
}

@Composable
private fun ClockOptions(th: HT) {
    Sw("Show clock", th.b("clockOn", false)) { v -> HomeStore.update { it.put("clockOn", v) } }
    Opt("Style", listOf("big" to "Big", "minimal" to "Minimal"), th.s("cStyle", "big")) { HomeStore.update { o -> o.put("cStyle", it) } }
    FontOpts(th, "cFont", "cFile")
    Sl("Size", th.i("cSize", 56).toFloat(), 20f..110f) { v -> HomeStore.update { it.put("cSize", v.roundToInt()) } }
    ColorOpt("Color", th.l("cColor", 0xFFFFFFFF)) { c -> HomeStore.update { it.put("cColor", c) } }
    Sw("Date", th.b("cDate", true)) { v -> HomeStore.update { it.put("cDate", v) } }
}

@Composable
private fun VisWidget(vm: AppViewModel, np: NowPlaying) {
    val pos by produceState(0L, np.key) { while (true) { value = vm.position(); delay(120) } }
    Visualizer(np, pos, Color.White, Modifier.fillMaxSize())
}

@Composable
private fun VisOptions(th: HT) {
    Sw("Show visualizer", th.b("visOn", false)) { v -> HomeStore.update { it.put("visOn", v) } }
    Text(tr("Bars follow the music; the bright part is the progress. It sleeps when the music is paused."), style = MaterialTheme.typography.bodySmall)
    Text(tr("Drag the player to move it and the corner dot to resize."), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun BackgroundOptions(th: HT) {
    val ctx = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val mime = ctx.contentResolver.getType(uri).orEmpty()
            val video = mime.startsWith("video/")
            val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: if (video) "mp4" else "jpg"
            val name = "bg" + System.currentTimeMillis() + "." + ext
            val old = th.s("bgFile", "")
            if (copyPicked(ctx, uri, File(HomeStore.bgDir(), name))) {
                HomeStore.update { it.put("bgFile", name).put("bgType", if (video) "video" else "image") }
                // remove the old file only if no other theme uses it
                if (old.isNotEmpty() && HomeStore.themes.value.none { HT(JSONObject(it)).s("bgFile", "") == old }) runCatching { File(HomeStore.bgDir(), old).delete() }
            }
        }
    }
    Button(onClick = { pick.launch(arrayOf("image/*", "video/*")) }) { Text(tr("Choose picture or video")) }
    if (th.s("bgFile", "").isNotEmpty()) {
        TextButton(onClick = { HomeStore.update { it.put("bgType", "none") } }) { Text(tr("No background")) }
    }
    Sl("Dim", th.f("dim", 0.3f), 0f..0.85f) { v -> HomeStore.update { it.put("dim", v.toDouble()) } }
    Opt("Particles", listOf("off" to "Off", "embers" to "Embers", "ash" to "Ash", "snow" to "Snow", "fireflies" to "Fireflies", "bubbles" to "Bubbles"), th.s("hParticles", "off")) { HomeStore.update { o -> o.put("hParticles", it) } }
    if (th.s("hParticles", "off") != "off") Sw("Particles follow the music", th.b("hParticlesReact", true)) { v -> HomeStore.update { it.put("hParticlesReact", v) } }
    if (th.s("bgType", "none") == "video") Text(tr("A video background uses battery. It is muted, loops, and pauses when you leave the app."), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ThemeOptions(th: HT) {
    val themes by HomeStore.themes.collectAsState()
    val activeId by HomeStore.activeId.collectAsState()
    var name by remember(th.id) { mutableStateOf(th.name) }
    OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text(tr("Theme name")) }, modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { HomeStore.update { it.put("name", name.ifBlank { "Theme" }) } }) { Text(tr("Save name")) }
        OutlinedButton(onClick = { HomeStore.add("Theme " + (themes.size + 1)) }) { Text(tr("New theme from this one")) }
    }
    themes.forEach { s ->
        val t = HT(JSONObject(s))
        Row(Modifier.fillMaxWidth().clickable { HomeStore.setActive(t.id) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text((if (t.id == activeId) "\u25CF " else "\u25CB ") + t.name, Modifier.weight(1f))
            if (themes.size > 1) TextButton(onClick = { HomeStore.delete(t.id) }) { Text(tr("Delete")) }
        }
    }
}
