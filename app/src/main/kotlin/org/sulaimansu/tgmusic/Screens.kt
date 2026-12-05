@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package org.sulaimansu.tgmusic

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.animation.togetherWith
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- shell ----------

@Composable
fun MainScaffold(vm: AppViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var full by remember { mutableStateOf(false) }
    val np by vm.nowPlaying.collectAsState()
    val bot by vm.botChat.collectAsState()
    var storage by remember { mutableStateOf(false) }
    var story by remember { mutableStateOf(false) }
    var libReset by remember { mutableIntStateOf(0) }
    // a launcher widget asked for a tab
    val wantTab by Nav.pendingTab.collectAsState()
    androidx.compose.runtime.LaunchedEffect(wantTab) {
        wantTab?.let { t -> if (bot != null) vm.closeBot(); storage = false; full = false; if (t == 1) libReset++; tab = t; Nav.pendingTab.value = null }
    }
    // back from another tab returns to the library before the app closes
    BackHandler(enabled = tab != 0 && bot == null && !storage && !full) { tab = 0 }
    BackHandler(enabled = storage && !full) { storage = false }
    BackHandler(enabled = full) { full = false }
    BackHandler(enabled = bot != null && !full) { vm.closeBot() }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                if (tab != 0) Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (np.hasItem) MiniPlayer(vm, np) { full = true }
                    Surface(
                        shape = RoundedCornerShape(32.dp),
                        tonalElevation = 6.dp,
                        shadowElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            listOf(Triple(0, Ic.Play, "Home"), Triple(1, Ic.Library, "Library"), Triple(2, Ic.People, "Sources"), Triple(3, Ic.Settings, "Settings")).forEach { (i, icon, label) ->
                                val on = tab == i
                                val bg by androidx.compose.animation.animateColorAsState(
                                    if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    androidx.compose.animation.core.tween(180), label = "pill",
                                )
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(bg)
                                        .clickable { if (bot != null) vm.closeBot(); storage = false; if (i == 1) libReset++; tab = i }.padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(icon, null, tint = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        tr(label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                    }
                }
            },
        ) { pad ->
            // Home is fullscreen: skip the top inset there (it left a dark band over the background), other tabs keep it
            Box(Modifier.padding(if (tab == 0) androidx.compose.foundation.layout.PaddingValues(bottom = pad.calculateBottomPadding()) else pad).fillMaxSize()) {
                androidx.compose.animation.AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)) togetherWith
                            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(90))
                    },
                    label = "tabs",
                ) { t ->
                    when (t) {
                        0 -> HomeScreen(vm, np, tab == 0 && !full, { i -> if (bot != null) vm.closeBot(); storage = false; if (i == 1) libReset++; tab = i }, openFull = { full = true })
                        1 -> LibraryScreen(vm, { tab = 2 }, { story = true }, libReset)
                        2 -> SourcesScreen(vm)
                        else -> SettingsScreen(vm) { storage = true }
                    }
                }
                if (storage) StorageScreen(vm) { storage = false }
                if (bot != null) BotScreen(vm, bot!!)
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = full,
            enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(240)) { it / 3 } +
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(240)),
            exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(200)) { it / 3 } +
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)),
        ) { FullPlayer(vm, np) { full = false } }
        androidx.compose.animation.AnimatedVisibility(
            visible = story,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(300)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(300), initialScale = 0.92f),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)),
        ) { StoryScreen(vm, np) { story = false } }
    }
}

// ---------- shared bits ----------

@Composable
fun SourceAvatar(vm: AppViewModel, fileId: Int, label: String, size: Int = 48) {
    val bmp by produceState<ImageBitmap?>(null, fileId) { value = vm.avatar(fileId) }
    val m = Modifier.size(size.dp).clip(CircleShape)
    val b = bmp
    if (b != null) {
        Image(b, null, modifier = m, contentScale = ContentScale.Crop)
    } else {
        Box(m.background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Text(
                label.trim().take(1).uppercase().ifEmpty { "?" },
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private val coverFailed = java.util.concurrent.ConcurrentHashMap<String, Long>()

/** Cover art with bounded retries (about 5 s, 30 s, 2 min), a 30 minute cool-down after giving up, and a note placeholder. */
@Composable
fun Cover(vm: AppViewModel, fileId: Int, label: String, size: Int = 48, radius: Int = 12, key: String? = null) {
    val bmp by produceState<ImageBitmap?>(null, fileId, key) {
        val id = key ?: "f$fileId"
        val recent = System.currentTimeMillis() - (coverFailed[id] ?: 0L) < 30 * 60_000L
        val delays = if (recent) longArrayOf(0) else longArrayOf(0, 5_000, 30_000, 120_000)
        for (d in delays) {
            if (d > 0) kotlinx.coroutines.delay(d)
            val b = (key?.let { vm.cachedCover(it) }) ?: runCatching { vm.avatar(fileId) }.getOrNull()
            if (b != null) { value = b; coverFailed.remove(id); return@produceState }
        }
        coverFailed[id] = System.currentTimeMillis()
    }
    val m = Modifier.size(size.dp).clip(RoundedCornerShape(radius.dp))
    val b = bmp
    if (b != null) {
        Image(b, null, modifier = m, contentScale = ContentScale.Crop)
    } else {
        val hue = ((label.hashCode() and 0x7fffffff) % 360).toFloat()
        Box(m.background(androidx.compose.ui.graphics.Color.hsv(hue, 0.35f, 0.38f)), contentAlignment = Alignment.Center) {
            Icon(Ic.Library, null, Modifier.size((size / 2).dp), tint = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
fun LetterBadge(label: String, size: Int = 48) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label.trim().take(1).uppercase().ifEmpty { "#" },
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun SearchField(value: String, hint: String, autoFocus: Boolean = false, onChange: (String) -> Unit) {
    val req = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { if (autoFocus) runCatching { req.requestFocus() } }
    val fm = androidx.compose.ui.platform.LocalFocusManager.current
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    BackHandler(enabled = focused) { fm.clearFocus(); kb?.hide() }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(tr(hint)) },
        leadingIcon = { Icon(Ic.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Ic.Close, "Clear") } },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { fm.clearFocus(); kb?.hide() }, onDone = { fm.clearFocus(); kb?.hide() }),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).focusRequester(req).onFocusChanged { focused = it.isFocused },
    )
}

fun fmt(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

private fun kindLabel(kind: String) = when (kind) {
    "channel" -> tr("Channel")
    "group" -> tr("Group")
    "bot" -> tr("Bot")
    "saved" -> tr("Saved messages")
    else -> tr("Person")
}

private fun dlLabel(list: List<Track>, downloaded: Set<String>): String {
    val todo = list.filter { it.key !in downloaded }
    val total = todo.sumOf { it.size }
    return tr("Download all") + if (total > 0) " (" + mb(total) + ")" else ""
}

private fun mb(bytes: Long) = "%.1f MB".format(bytes / 1048576.0)

// ---------- library ----------

private val skCache = java.util.concurrent.ConcurrentHashMap<String, String>()
/** Search/grouping key: case, Latin diacritics, Arabic marks and letter variants, punctuation and spacing ignored. */
fun skey(s: String): String {
    if (s.isEmpty()) return ""
    skCache[s]?.let { return it }
    var x = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFKD)
    x = x.replace(Regex("\\p{Mn}+"), "").replace("\u0640", "")
        .replace(Regex("[\u0623\u0625\u0622\u0671]"), "\u0627").replace('\u0649', '\u064A').replace('\u0629', '\u0647')
    x = x.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    if (skCache.size > 40000) skCache.clear()
    skCache[s] = x
    return x
}

private fun searchFields(mode: String, t: Track): List<String> = when (mode) {
    "artists" -> listOf(t.artist)
    "albums" -> listOf(t.album)
    "genres" -> listOf(t.genre)
    "sources" -> listOf(t.chatTitle)
    else -> listOf(t.title, t.artist, t.album, t.chatTitle)
}

private fun matchRank(tokens: List<String>, t: Track): Int {
    val title = skey(t.title)
    val first = tokens[0]
    return if (title.startsWith(first)) 0 else if (title.contains(" $first")) 1 else 2
}

private fun groupNorm(list: List<Track>, unknown: String, sel: (Track) -> String): List<Group> =
    list.groupBy { skey(sel(it)).ifEmpty { "\u0000" } }.map { (k, v) ->
        val label = if (k == "\u0000") unknown else v.groupingBy { sel(it).trim() }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { e -> e.key.count { c -> c.isUpperCase() } })
            .first().key
        Group(k, label, sortTracks(v, "title"))
    }

private fun groupArtists(list: List<Track>): List<Group> {
    val al = Library.artistAliases.value
    val shown = al.values.associateBy { skey(it) }
    val groups = list.groupBy { val k = skey(it.artist); val tg = al[k]; if (tg != null) skey(tg) else k.ifEmpty { "\u0000" } }.map { (k, v) ->
        val label = if (k == "\u0000") "Unknown artist" else shown[k] ?: v.groupingBy { it.artist.trim() }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { e -> e.key.count { c -> c.isUpperCase() } })
            .first().key
        Group(k, label, sortTracks(v, "title"))
    }
    val unk = { g: Group -> g.key == "\u0000" }
    return when (Settings.artistSort.value) {
        "name_desc" -> groups.sortedWith(compareBy<Group> { unk(it) }.thenByDescending { it.label.lowercase() })
        "count_desc" -> groups.sortedWith(compareBy<Group> { unk(it) }.thenByDescending { it.tracks.size }.thenBy { it.label.lowercase() })
        "count_asc" -> groups.sortedWith(compareBy<Group> { unk(it) }.thenBy { it.tracks.size }.thenBy { it.label.lowercase() })
        else -> groups.sortedWith(compareBy<Group> { unk(it) }.thenBy { it.label.lowercase() })
    }
}

private data class Group(val key: String, val label: String, val tracks: List<Track>)

private val monthKey = SimpleDateFormat("yyyy-MM", Locale.US)
private val monthLabel = SimpleDateFormat("MMMM yyyy", Locale.getDefault())

fun sortTracks(list: List<Track>, order: String): List<Track> = when (order) {
    "date_asc" -> list.sortedBy { it.date }
    "title" -> list.sortedBy { it.title.lowercase() }
    "artist" -> list.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
    else -> list.sortedByDescending { it.date }
}

private fun groupTracks(mode: String, list: List<Track>): List<Group> = when (mode) {
    "artists" -> groupArtists(list)
    "albums" -> groupNorm(list, "Unknown album") { it.album }
        .sortedWith(compareBy({ it.key == "\u0000" }, { it.label.lowercase() }))
    "genres" -> groupNorm(list, "Unknown genre") { it.genre }
        .sortedWith(compareBy({ it.key == "\u0000" }, { it.label.lowercase() }))
    "sources" -> list.groupBy { it.chatTitle }
        .map { (k, v) -> Group(k, k, sortTracks(v, "date_desc")) }
        .sortedByDescending { it.tracks.size }
    else -> list.groupBy { monthKey.format(Date(it.date * 1000L)) }
        .map { (k, v) -> Group(k, monthLabel.format(Date(v.first().date * 1000L)), sortTracks(v, "date_desc")) }
        .sortedByDescending { it.key }
}

@Composable
fun LibraryScreen(vm: AppViewModel, openSources: () -> Unit, openStory: () -> Unit = {}, resetSignal: Int = 0) {
    val all by vm.tracks.collectAsState()
    val sources by vm.sources.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val sort by Settings.sortOrder.collectAsState()
    val minDur by Settings.minDuration.collectAsState()
    val offline by Settings.offlineMode.collectAsState()
    val downloaded by Library.downloaded.collectAsState()
    val error by vm.error.collectAsState()
    val update by Updates.available.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf("songs") }
    val modes = remember { listOf("songs", "top", "recent", "playlists", "artists", "albums", "genres", "sources", "time") }
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = modes.indexOf(mode).coerceAtLeast(0)) { modes.size }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { mode = modes[it] } }
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var likedOnly by rememberSaveable { mutableStateOf(false) }
    val likedNow by Library.liked.collectAsState()
    var drill by rememberSaveable { mutableStateOf<String?>(null) }
    var sortMenu by remember { mutableStateOf(false) }
    BackHandler(enabled = drill != null) { drill = null }
    LaunchedEffect(resetSignal) { if (resetSignal > 0) drill = null }

    val base by vm.libraryBase.collectAsState()
    val hiddenNow by Library.hidden.collectAsState()
    var qd by remember { mutableStateOf(query) }
    LaunchedEffect(query) { if (query.isNotEmpty()) kotlinx.coroutines.delay(200); qd = query }
    val playsNow by Library.plays.collectAsState()
    val cache = remember(base, qd, hiddenNow, likedOnly, likedNow, playsNow) { HashMap<String, List<Track>>() }
    fun listFor(m: String): List<Track> = cache.getOrPut(m) {
        val tokens = skey(qd).split(" ").filter { it.isNotEmpty() }
        // hidden songs drop out right away; the background rebuild catches up afterwards
        val v0 = if (hiddenNow.isEmpty()) base else base.filter { it.key !in hiddenNow }
        val visible = if (likedOnly) v0.filter { Dedupe.isLiked(it, likedNow) } else v0
        val pool = when (m) {
            "recent" -> {
                val since = (System.currentTimeMillis() / 1000L).toInt() - 24 * 3600
                visible.filter { it.date >= since }.sortedByDescending { it.date }
            }
            "top" -> visible.filter { Library.playsOf(it, playsNow) > 0 }
                .sortedByDescending { Library.playsOf(it, playsNow) }.take(100)
            else -> visible
        }
        if (tokens.isEmpty()) pool else {
            val hit = pool.filter { t ->
                val f = searchFields(m, t).map { skey(it) }
                tokens.all { tk -> f.any { it.contains(tk) } }
            }
            if (m == "songs") hit.sortedBy { matchRank(tokens, it) } else hit
        }
    }
    val filtered = listFor(mode)
    val aliasesNow by Library.artistAliases.collectAsState()
    val artSort by Settings.artistSort.collectAsState()
    val groups = remember(filtered, mode, aliasesNow, artSort) { if (mode == "songs" || mode == "top" || mode == "recent" || mode == "playlists") emptyList() else groupTracks(mode, filtered) }

    val focusMgr = androidx.compose.ui.platform.LocalFocusManager.current
    Column(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { focusMgr.clearFocus() } }) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (drill != null) IconButton(onClick = { drill = null }) { Icon(Ic.Back, "Back") }
            Text(
                tr(drill?.let { d -> groups.firstOrNull { it.key == d }?.label ?: d } ?: when (mode) {
                    "top" -> "Most played"; "recent" -> "Recent (24 h)"; "playlists" -> "Playlists"; "artists" -> "Artists"; "albums" -> "Albums"; "genres" -> "Genres"; "sources" -> "Sources"; "time" -> "Timeline"; else -> "Songs"
                }),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val showStory by Settings.showStory.collectAsState()
            val meInfo by vm.me.collectAsState()
            if (showStory && meInfo != null) Box(Modifier.padding(horizontal = 4.dp).size(36.dp).clip(CircleShape).clickable { openStory() }, contentAlignment = Alignment.Center) {
                SourceAvatar(vm, meInfo!!.photoId, meInfo!!.name, 32)
            }
            IconButton(onClick = { expanded = !expanded; if (!expanded) query = "" }) { Icon(if (expanded) Ic.Close else Ic.Search, "Search") }
            IconButton(onClick = { vm.sync(full = false) }) { Icon(Ic.Refresh, "Sync") }
        }
        if (drill == null) Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalArrangement = Arrangement.Center) {
            listOf("songs", "top", "recent", "playlists", "artists", "albums", "genres", "sources", "time").forEach { m ->
                Box(Modifier.padding(horizontal = 3.dp).size(if (m == mode) 7.dp else 5.dp).clip(CircleShape).background(if (m == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
            }
        }
        update?.let { u ->
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Update ${u.version} is available"), Modifier.weight(1f), color = MaterialTheme.colorScheme.onPrimaryContainer)
                    TextButton(onClick = { scope.launch { Updates.downloadAndInstall(ctx) } }) { Text(tr("Update")) }
                }
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = expanded,
            enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(280)) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(280)),
            exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(220)) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)),
        ) { Column {
        SearchField(query, "Search songs, artists, albums, sources", autoFocus = true) { query = it }
        if (drill == null) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "songs" to "Songs", "top" to "Most played", "recent" to "Recent", "playlists" to "Playlists", "artists" to "Artists", "albums" to "Albums", "genres" to "Genres",
                    "sources" to "Sources", "time" to "Timeline",
                ).forEach { (k, l) ->
                    FilterChip(selected = mode == k, onClick = { scope.launch { pager.animateScrollToPage(modes.indexOf(k)) } }, label = { Text(tr(l)) })
                }
                FilterChip(selected = offline, onClick = { Settings.setOffline(!offline) }, label = { Text(tr("Downloaded only")) })
                Spacer(Modifier.width(8.dp))
                FilterChip(selected = likedOnly, onClick = { likedOnly = !likedOnly }, label = { Text(tr("Liked")) })
            }
        }
        } }
        if (syncing != null) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(tr("Syncing  ${syncing}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        DownloadBar()
        LaunchedEffect(error) {
            error?.let { android.widget.Toast.makeText(ctx, tr(it), android.widget.Toast.LENGTH_SHORT).show(); vm.error.value = null }
        }

        androidx.compose.foundation.pager.HorizontalPager(
            state = pager, modifier = Modifier.weight(1f), userScrollEnabled = drill == null, key = { modes[it] },
        ) { page ->
            val m = modes[page]
            val filtered = listFor(m)
            val groups = remember(filtered, m, aliasesNow, artSort) { if (m == "songs" || m == "top" || m == "recent" || m == "playlists") emptyList() else groupTracks(m, filtered) }
            Box(Modifier.fillMaxSize()) {
            when {
                sources.isEmpty() -> Center {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                        Text(tr("No sources yet"), style = MaterialTheme.typography.titleMedium)
                        Text(
                            tr("Pick channels, groups, bots or people to build your library."),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                        OutlinedButton(onClick = openSources) { Text(tr("Choose sources")) }
                    }
                }
                m == "playlists" -> PlaylistsPage(vm)
                filtered.isEmpty() -> Center {
                    Text(
                        tr(if (qd.isNotBlank()) "No results" else if (syncing != null) "Collecting tracks..." else if (offline) "Nothing downloaded yet" else "No tracks found"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                drill != null -> {
                    val g = groups.firstOrNull { it.key == drill }
                    Column(Modifier.fillMaxSize()) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("${g?.tracks?.size ?: 0} tracks"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.download(g?.tracks.orEmpty()) }) { Icon(Ic.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(dlLabel(g?.tracks.orEmpty(), downloaded)) }
                        }
                        TrackList(vm, g?.tracks.orEmpty())
                    }
                }
                m == "songs" || m == "top" || m == "recent" -> Column(Modifier.fillMaxSize()) {
                    androidx.compose.animation.AnimatedVisibility(expanded) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("${filtered.size} tracks"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.download(filtered) }) { Icon(Ic.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(dlLabel(filtered, downloaded)) }
                        Box {
                            TextButton(onClick = { sortMenu = true }) { Text(sortLabel(sort)) }
                            DropdownMenu(sortMenu, { sortMenu = false }) {
                                listOf("date_desc", "date_asc", "title", "artist").forEach {
                                    DropdownMenuItem(text = { Text(sortLabel(it)) }, onClick = { Settings.setSort(it); sortMenu = false })
                                }
                            }
                        }
                    }
                    }
                    TrackList(vm, filtered)
                }
                else -> Column(Modifier.fillMaxSize()) {
                    if (m == "artists") ArtistGrid(vm, groups) { drill = it } else LazyColumn(Modifier.fillMaxSize()) {
                        items(groups, key = { it.key }) { g ->
                            Row(
                                Modifier.fillMaxWidth().clickable { drill = g.key }.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val coverId = g.tracks.firstOrNull { it.coverFileId != 0 }?.coverFileId ?: 0
                                if (m == "albums") Cover(vm, coverId, g.label) else LetterBadge(g.label)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(tr(g.label), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    Text(tr("${g.tracks.size} tracks"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun ArtistGrid(vm: AppViewModel, groups: List<Group>, open: (String) -> Unit) {
    var sel by remember { mutableStateOf(setOf<String>()) }
    var dialog by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    val sort by Settings.artistSort.collectAsState()
    BackHandler(enabled = sel.isNotEmpty()) { sel = emptySet() }
    fun srcKeys(keys: Set<String>) = groups.filter { it.key in keys }.flatMap { g -> g.tracks.map { skey(it.artist) } }.filter { it.isNotEmpty() }.toSet()
    Column(Modifier.fillMaxSize()) {
        if (sel.isEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("${groups.size} artists"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Box {
                    TextButton(onClick = { sortMenu = true }) { Text(tr(when (sort) { "name_desc" -> "Name Z-A"; "count_desc" -> "Most songs"; "count_asc" -> "Fewest songs"; else -> "Name A-Z" })) }
                    DropdownMenu(sortMenu, { sortMenu = false }) {
                        listOf("name_asc" to "Name A-Z", "name_desc" to "Name Z-A", "count_desc" to "Most songs", "count_asc" to "Fewest songs").forEach { (k, l) ->
                            DropdownMenuItem(text = { Text(tr(l)) }, onClick = { Settings.setArtistSort(k); sortMenu = false })
                        }
                    }
                }
            }
        } else {
            val merged = groups.any { it.key in sel && it.tracks.any { t -> skey(t.artist) != it.key } }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { sel = emptySet() }) { Icon(Ic.Close, "Cancel") }
                Text(tr("${sel.size} selected"), Modifier.weight(1f))
                if (merged) TextButton(onClick = { Library.unmergeArtists(srcKeys(sel)); sel = emptySet() }) { Text(tr("Unmerge")) }
                if (sel.size >= 2) Button(onClick = { dialog = true }) { Text(tr("Merge")) }
            }
        }
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(104.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
        ) {
            items(groups.size, key = { groups[it].key }) { i ->
                val g = groups[i]
                val on = g.key in sel
                Column(
                    Modifier.padding(4.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (on) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .combinedClickable(
                            onClick = { if (sel.isNotEmpty()) sel = if (on) sel - g.key else sel + g.key else open(g.key) },
                            onLongClick = { sel = if (on) sel - g.key else sel + g.key },
                        ).padding(vertical = 10.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        val coverId = g.tracks.firstOrNull { it.coverFileId != 0 }?.coverFileId ?: 0
                        if (coverId != 0) Box(Modifier.size(84.dp).clip(CircleShape)) { Cover(vm, coverId, g.label, 84, 42) } else LetterBadge(g.label, 84)
                        if (on) Icon(Ic.Check, null, Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(3.dp), tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Text(tr(g.label), Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                    Text(tr("${g.tracks.size} tracks"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (dialog) {
        val first = groups.filter { it.key in sel }.maxByOrNull { it.tracks.size }?.label ?: ""
        var name by remember { mutableStateOf(first) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { dialog = false },
            title = { Text(tr("Merge artists")) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(tr("Name to show")) }) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { Library.mergeArtists(srcKeys(sel), name.trim()); sel = emptySet(); dialog = false }) { Text(tr("Merge")) }
            },
            dismissButton = { TextButton(onClick = { dialog = false }) { Text(tr("Cancel")) } },
        )
    }
}

@Composable
private fun DownloadBar() {
    val total by Downloads.total.collectAsState()
    val done by Downloads.done.collectAsState()
    val active by Downloads.active.collectAsState()
    val wifi by Downloads.waitingForWifi.collectAsState()
    if (total == 0) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr((if (wifi) "Waiting for Wi-Fi  " else "Downloading  ") + "$done/$total" + (active?.let { "  ${it.title}" } ?: "")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { Downloads.cancelAll() }) { Text(tr("Cancel")) }
        }
        LinearProgressIndicator(progress = { if (total > 0) done.toFloat() / total else 0f }, modifier = Modifier.fillMaxWidth())
    }
}

private fun sortLabel(s: String) = when (s) {
    "date_asc" -> tr("Oldest first")
    "title" -> tr("Title A-Z")
    "artist" -> tr("Artist A-Z")
    else -> tr("Newest first")
}

@Composable
fun TrackList(vm: AppViewModel, list: List<Track>, playlistId: String? = null) {
    val np by vm.nowPlaying.collectAsState()
    val downloaded by Library.downloaded.collectAsState()
    val likedSet by Library.liked.collectAsState()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val fmL = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(listState.isScrollInProgress) { if (listState.isScrollInProgress) fmL.clearFocus() }
    var sel by remember { mutableStateOf(setOf<String>()) }
    var pick by remember { mutableStateOf(false) }
    BackHandler(enabled = sel.isNotEmpty()) { sel = emptySet() }
    // a list that changes under a selection (search, filters) drops the selection
    LaunchedEffect(list) { if (sel.isNotEmpty()) sel = sel.filter { k -> list.any { it.key == k } }.toSet() }
    Column(Modifier.fillMaxSize()) {
    if (sel.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { sel = emptySet() }) { Icon(Ic.Close, "Cancel") }
            Text(tr("${sel.size} selected"), Modifier.weight(1f))
            TextButton(onClick = { sel = list.map { it.key }.toSet() }) { Text(tr("All")) }
            if (playlistId != null) TextButton(onClick = { Library.removeFromPlaylist(playlistId, sel); sel = emptySet() }) { Text(tr("Remove")) }
            else TextButton(onClick = {
                val keys = list.filter { it.key in sel }.flatMap { Dedupe.keysOf(it) }
                Library.hide(keys); sel = emptySet()
            }) { Text(tr("Hide")) }
            Button(onClick = { pick = true }) { Text(tr("Add to playlist")) }
        }
    }
    if (pick) PlaylistPicker(list.filter { it.key in sel }, onDone = { pick = false; if (it) sel = emptySet() })
    LazyColumn(Modifier.weight(1f), state = listState) {
        items(list.size, key = { list[it].key }) { i ->
            val t = list[i]
            val current = np.hasItem && np.key == t.key
            var menu by remember { mutableStateOf(false) }
            val isDown = t.key in downloaded
            Row(
                Modifier.fillMaxWidth().animateItem()
                    .background(if (t.key in sel) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                    .combinedClickable(
                        onClick = { if (sel.isNotEmpty()) sel = if (t.key in sel) sel - t.key else sel + t.key else vm.playQueue(list, i) },
                        onLongClick = { sel = if (t.key in sel) sel - t.key else sel + t.key },
                    )
                    .padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(vm, t.coverFileId, t.title, 46, key = t.key)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        t.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                    val showSrc by Settings.rowSource.collectAsState()
                    Text(
                        run {
                            val src = Dedupe.sourcesOf(t)
                            val where = if (!showSrc) "" else if (src.size > 1) "${t.chatTitle} +${src.size - 1}" else t.chatTitle
                            listOf(t.artist, t.album, where).filter { it.isNotBlank() }.distinct().joinToString("  \u2022  ")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (Dedupe.isLiked(t, likedSet)) Icon(Ic.Heart, "Liked", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                if (isDown) Icon(Ic.Check, "Downloaded", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                if (!isDown && t.size > 0) Text("  " + mb(t.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (t.durationSec > 0) Text("  " + fmt(t.durationSec * 1000L), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Ic.More, "More") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(tr("Play next")) }, onClick = { vm.playNext(t); menu = false })
                        DropdownMenuItem(text = { Text(tr("Add to queue")) }, onClick = { vm.addToQueue(t); menu = false })
                        if (isDown) DropdownMenuItem(text = { Text(tr("Remove download")) }, onClick = { vm.removeDownloads(listOf(t)); menu = false })
                        else DropdownMenuItem(text = { Text(tr("Download")) }, onClick = { vm.download(listOf(t)); menu = false })
                        DropdownMenuItem(
                            text = { Text(tr(if (Dedupe.isLiked(t, likedSet)) "Unlike" else "Like")) },
                            onClick = { vm.toggleLike(t); menu = false },
                        )
                        DropdownMenuItem(text = { Text(tr("Add to playlist")) }, onClick = { sel = setOf(t.key); pick = true; menu = false })
                        if (playlistId != null) {
                            DropdownMenuItem(text = { Text(tr("Move up")) }, onClick = { Library.moveInPlaylist(playlistId, t.key, -1); menu = false })
                            DropdownMenuItem(text = { Text(tr("Move down")) }, onClick = { Library.moveInPlaylist(playlistId, t.key, 1); menu = false })
                            DropdownMenuItem(text = { Text(tr("Remove from playlist")) }, onClick = { Library.removeFromPlaylist(playlistId, setOf(t.key)); menu = false })
                        } else DropdownMenuItem(text = { Text(tr("Hide song")) }, onClick = { Library.hide(Dedupe.keysOf(t)); menu = false })
                    }
                }
            }
        }
    }
    }
}

// ---------- sources ----------

@Composable
fun SourcesScreen(vm: AppViewModel) {
    val chats by vm.chats.collectAsState()
    val loading by vm.chatsLoading.collectAsState()
    val folder by vm.folderId.collectAsState()
    val folders by Tdl.folders.collectAsState()
    val selected by vm.sources.collectAsState()
    val results by vm.searchResults.collectAsState()
    val tracks by vm.tracks.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf("all") }
    LaunchedEffect(Unit) { vm.loadChats(folder) }

    val counts = remember(tracks) { tracks.groupingBy { it.chatId }.eachCount() }
    val oldest = remember(tracks) {
        val m = HashMap<Long, Int>()
        for (t in tracks) { val o = m[t.chatId]; if (o == null || t.date < o) m[t.chatId] = t.date }
        m
    }
    val q = query.trim().lowercase()
    val local = chats.filter { (kind == "all" || it.kind == kind) && (q.isEmpty() || it.title.lowercase().contains(q)) }
    val localIds = local.map { it.id }.toSet()
    val extra = results.filter { it.id !in localIds && (kind == "all" || it.kind == kind) }
    val selIds = selected.map { it.id }.toSet()
    val shown = local + extra

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Sources"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text(tr("${selected.size} selected"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SearchField(query, "Search chats, channels, bots") { query = it; vm.searchSources(it) }
        // Telegram folders, like the tab strip in Telegram
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = folder == null, onClick = { vm.loadChats(null) }, label = { Text(tr("All chats")) })
            folders.forEach { (id, name) ->
                FilterChip(selected = folder == id, onClick = { vm.loadChats(id) }, label = { Text(tr(name.ifBlank { "Folder" })) })
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("all" to "Everything", "channel" to "Channels", "group" to "Groups", "user" to "People", "bot" to "Bots").forEach { (k, l) ->
                FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(tr(l)) })
            }
        }
        Box(Modifier.weight(1f)) {
            if (shown.isEmpty() && loading) Center { CircularProgressIndicator() }
            else if (shown.isEmpty()) Center { Text(tr("Nothing here"), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            LazyColumn(Modifier.fillMaxSize()) {
                items(shown, key = { it.id }) { c ->
                    val on = c.id in selIds
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.toggleSource(c) }.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SourceAvatar(vm, c.photoFileId, c.title)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            Text(
                                kindLabel(c.kind) + (counts[c.id]?.let { "  \u2022  " + tr("$it tracks") } ?: "") +
                                    (oldest[c.id]?.takeIf { it > 0 }?.let { "  \u2022  " + tr("oldest") + " " + android.text.format.DateFormat.format("yyyy-MM", it * 1000L) } ?: "") +
                                    (selected.firstOrNull { it.id == c.id }?.let { sr ->
                                        when {
                                            sr.lastSync > 0 -> "  \u2022  " + tr("synced") + " " + android.text.format.DateUtils.getRelativeTimeSpanString(sr.lastSync, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS)
                                            sr.resumeFilter > 0 || sr.resumeFrom != 0L -> "  \u2022  " + tr("first scan unfinished")
                                            else -> ""
                                        }
                                    } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (c.kind == "bot" || c.kind == "user") TextButton(onClick = { vm.openBot(c) }) { Text(tr("Open")) }
                        Switch(checked = on, onCheckedChange = { vm.toggleSource(c) })
                    }
                }
            }
        }
    }
}

// ---------- settings ----------

@Composable
fun SettingsScreen(vm: AppViewModel, openStorage: () -> Unit) {
    val theme by Settings.themeMode.collectAsState()
    val dynamic by Settings.dynamicColor.collectAsState()
    val amoled by Settings.amoled.collectAsState()
    val sort by Settings.sortOrder.collectAsState()
    val autoSync by Settings.autoSync.collectAsState()
    val minDur by Settings.minDuration.collectAsState()
    val offline by Settings.offlineMode.collectAsState()
    val wifiOnly by Settings.wifiOnly.collectAsState()
    val checkUpd by Settings.checkUpdates.collectAsState()
    val hideDup by Settings.hideDuplicates.collectAsState()
    val online by Settings.onlineLookups.collectAsState()
    val trackOn by Settings.trackListening.collectAsState()
    val saveDev by Settings.saveToDevice.collectAsState()
    val lang by Settings.language.collectAsState()
    val fontSel by Settings.font.collectAsState()
    val fscale by Settings.fontScale.collectAsState()
    val hiddenKeys by Library.hidden.collectAsState()
    var showHidden by remember { mutableStateOf(false) }
    val tracks by vm.tracks.collectAsState()
    val sources by vm.sources.collectAsState()
    val downloaded by Library.downloaded.collectAsState()
    val update by Updates.available.collectAsState()
    val ustatus by Updates.status.collectAsState()
    val uprogress by Updates.progress.collectAsState()
    val note by vm.botNote.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val downTracks = tracks.filter { it.key in downloaded }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
        Text(tr("Settings"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))

        var stab by rememberSaveable { mutableStateOf(0) }
        androidx.compose.material3.ScrollableTabRow(selectedTabIndex = stab, edgePadding = 8.dp, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
            listOf("Look", "Library", "Storage", "App").forEachIndexed { i, n ->
                androidx.compose.material3.Tab(selected = stab == i, onClick = { stab = i }, text = { Text(tr(n)) })
            }
        }
        if (stab == 0) Column {
        SectionTitle("Appearance")
        ChipRow("Theme", listOf("system" to "System", "light" to "Light", "dark" to "Dark"), theme) { Settings.setThemeMode(it) }
        ChipRow("Language", listOf("system" to "System", "en" to "English", "ar" to "\u0627\u0644\u0639\u0631\u0628\u064A\u0629"), lang) { Settings.setLanguage(it) }
        ChipRow("Font", listOf("system" to "System", "cairo" to "Cairo", "tajawal" to "Tajawal"), fontSel) { Settings.setFont(it) }
        ChipRow("Font size", listOf("small" to "Small", "normal" to "Normal", "large" to "Large", "xl" to "Extra large"), fscale) { Settings.setFontScale(it) }
        run { val ca by Settings.coverAccent.collectAsState(); SwitchRow("Colors from cover", "Player buttons and the story bars take an accent color from the song cover.", ca, true) { Settings.setCoverAccent(it) } }
        run { val ss by Settings.showStory.collectAsState(); SwitchRow("Story button", "Show your profile picture in the library header. It opens a card you can screen-record for a story.", ss, true) { Settings.setShowStory(it) } }
        SwitchRow(
            "Material You colors",
            if (Build.VERSION.SDK_INT >= 31) "Use your wallpaper colors" else "Needs Android 12 or newer",
            dynamic && Build.VERSION.SDK_INT >= 31,
            Build.VERSION.SDK_INT >= 31,
        ) { Settings.setDynamic(it) }
        SwitchRow("Pure black (AMOLED)", "Black background in dark theme", amoled, true) { Settings.setAmoled(it) }

        }
        if (stab == 1) Column {
        run { val rs by Settings.rowSource.collectAsState(); SwitchRow("Show source on song rows", "Shows the chat or channel name under each song.", rs, true) { Settings.setRowSource(it) } }
        SectionTitle("Library")
        ChipRow(
            "Default sort",
            listOf("date_desc" to "Newest", "date_asc" to "Oldest", "title" to "Title", "artist" to "Artist"),
            sort,
        ) { Settings.setSort(it) }
        ChipRow(
            "Hide tracks shorter than",
            listOf("0" to "Off", "30" to "30 s", "60" to "1 min", "120" to "2 min"),
            minDur.toString(),
        ) { Settings.setMinDuration(it.toInt()) }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            val lo by Settings.lyricsOffsetMs.collectAsState()
            Text(tr("Lyrics timing") + ": " + (if (lo > 0) "+" else "") + "%.1f".format(lo / 1000f) + " s", style = MaterialTheme.typography.bodyMedium)
            Text(tr("Positive shows each line earlier. Lines already show 0.3 s early."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(value = lo / 1000f, onValueChange = { Settings.setLyricsOffset((Math.round(it * 10) * 100)) }, valueRange = -1f..1f)
        }
        run {
            val wctx = androidx.compose.ui.platform.LocalContext.current
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(tr("Live wallpaper (experiment)"), style = MaterialTheme.typography.bodyMedium)
                Text(tr("Shows your Home (background, particles, visualizer, lyrics, song name) as the home screen wallpaper. Experimental: it may show a black screen on some phones, and it uses more battery."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.material3.OutlinedButton(onClick = {
                    runCatching {
                        wctx.startActivity(android.content.Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                            .putExtra(android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, android.content.ComponentName(wctx, HomeWallpaperService::class.java)))
                    }.onFailure {
                        runCatching { wctx.startActivity(android.content.Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }, modifier = Modifier.padding(top = 6.dp)) { Text(tr("Set as live wallpaper")) }
                WLog.init(wctx)
                var wfps by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(WLog.fps) }
                var wlock by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(WLog.pauseLocked) }
                Text(tr("Wallpaper frame rate (applies next time the wallpaper starts)"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Row {
                    listOf(60, 30, 15).forEach { f ->
                        androidx.compose.material3.TextButton(onClick = { WLog.fps = f; wfps = f }) { Text((if (wfps == f) "\u25CF " else "") + f + " fps") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Pause the wallpaper when the phone is locked"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = wlock, onCheckedChange = { WLog.pauseLocked = it; wlock = it })
                }
                var showWLog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                androidx.compose.material3.TextButton(onClick = { showWLog = true }) { Text(tr("Wallpaper log")) }
                if (showWLog) {
                    WLog.init(wctx)
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { showWLog = false },
                        title = { Text("Wallpaper log (level " + WLog.level + ")") },
                        text = { Text(WLog.read(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) },
                        confirmButton = {
                            Row {
                                androidx.compose.material3.TextButton(onClick = {
                                    runCatching { wctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, WLog.read()), null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }) { Text("Share") }
                                androidx.compose.material3.TextButton(onClick = { WLog.clear(); WLog.level = 3; showWLog = false }) { Text("Clear, level 3") }
                            }
                        },
                        dismissButton = { androidx.compose.material3.TextButton(onClick = { showWLog = false }) { Text(tr("Cancel")) } },
                    )
                }
            }
        }
        SwitchRow("Remember what I listen to", "Keeps a private listening history on this phone for a future summary. It never leaves the phone.", trackOn, true) { Settings.setTrackListening(it) }
        SwitchRow("Online lookups", "Fill in genres (MusicBrainz) and fetch lyrics (LRCLIB). Sends only title, artist, album and duration. Covers never use the internet.", online, true) { Settings.setOnlineLookups(it) }
        SwitchRow("Hide duplicates", "Show a song once when the same song is in several sources", hideDup, true) { Settings.setHideDuplicates(it) }
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showHidden = true }) { Text(tr("Hidden songs (${hiddenKeys.size})")) }
        }
        if (showHidden) {
            val items = tracks.filter { it.key in hiddenKeys }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showHidden = false },
                confirmButton = { TextButton(onClick = { showHidden = false }) { Text(tr("Close")) } },
                dismissButton = { if (hiddenKeys.isNotEmpty()) TextButton(onClick = { Library.unhide(hiddenKeys.toList()) }) { Text(tr("Show all")) } },
                title = { Text(tr("Hidden songs")) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (items.isEmpty()) Text(tr("No hidden songs"))
                        items.forEach { t ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(listOf(t.artist, t.chatTitle).filter { it.isNotBlank() }.joinToString("  \u2022  "), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                TextButton(onClick = { Library.unhide(listOf(t.key)) }) { Text(tr("Show")) }
                            }
                        }
                    }
                },
            )
        }
        SwitchRow("Sync on start", "Check the chosen sources for new tracks when the app opens", autoSync, true) { Settings.setAutoSync(it) }
        Text(
            tr("${tracks.size} tracks from ${sources.size} sources"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Row(Modifier.padding(horizontal = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.sync(full = false) }) { Text(tr("Sync now")) }
            OutlinedButton(onClick = { vm.rebuildIndex() }) { Text(tr("Rebuild index")) }
            OutlinedButton(onClick = { vm.clearIndex() }) { Text(tr("Clear index")) }
            OutlinedButton(onClick = { vm.clearLyrics() }) { Text(tr("Clear lyrics")) }
            OutlinedButton(onClick = { ListenLog.clear() }) { Text(tr("Erase listening history")) }
        }

        }
        if (stab == 2) Column {
        SectionTitle("Offline")
        SwitchRow("Also save to Downloads", "Songs you download are also copied to Downloads/RythmGram, so other apps can see them. This uses extra storage.", saveDev, true) { Settings.setSaveToDevice(it) }
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = openStorage) { Text(tr("Manage storage")) }
        }
        SwitchRow("Offline mode", "Only show tracks stored on this device", offline, true) { Settings.setOffline(it) }
        SwitchRow("Download on Wi-Fi only", "Explicit downloads wait for an unmetered network", wifiOnly, true) { Settings.setWifiOnly(it) }
        Text(
            tr("${downTracks.size} tracks stored on this device (${mb(downTracks.sumOf { it.size })})"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Row(Modifier.padding(horizontal = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.verifyDownloads() }) { Text(tr("Re-check storage")) }
            OutlinedButton(onClick = { vm.scanTags() }) { Text(tr("Read tags of downloads")) }
            OutlinedButton(onClick = { vm.removeDownloads(downTracks) }) { Text(tr("Delete downloads")) }
        }
        if (note != null) Text(tr(note ?: ""), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))

        }
        if (stab == 3) Column {
        SectionTitle("Updates")
        Text(
            tr("Installed version ${BuildConfig.VERSION_NAME}") + (ustatus?.let { "\n" + tr(it) } ?: ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        uprogress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) }
        SwitchRow("Check on start", "Look for a new release when the app opens", checkUpd, true) { Settings.setCheckUpdates(it) }
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { scope.launch { Updates.check() } }) { Text(tr("Check for updates")) }
            if (update != null) OutlinedButton(onClick = { scope.launch { Updates.downloadAndInstall(ctx) } }) { Text(tr("Update to ${update?.version}")) }
        }

        SectionTitle("Account")
        Row(Modifier.padding(horizontal = 12.dp)) {
            OutlinedButton(onClick = { vm.logOut() }) { Text(tr("Log out")) }
        }

        SectionTitle("About")
        Text(
            "RythmGram ${BuildConfig.VERSION_NAME}\n" + tr("Unofficial app that uses the Telegram API."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        }
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(
        tr(t),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
    )
}

@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(tr(title))
            Text(tr(sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun ChipRow(title: String, options: List<Pair<String, String>>, current: String, onPick: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(tr(title))
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (k, l) -> FilterChip(selected = current == k, onClick = { onPick(k) }, label = { Text(tr(l)) }) }
        }
    }
}

// ---------- player ----------

/** Swipe left = next song, swipe right = previous, whatever the UI language direction. */
@Composable
fun Modifier.swipeSongs(vm: AppViewModel): Modifier {
    var dx by remember { mutableStateOf(0f) }
    return this
        .graphicsLayer { translationX = dx * 0.5f; alpha = 1f - (kotlin.math.abs(dx) / 800f).coerceAtMost(0.5f) }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = { if (dx < -120f) vm.next() else if (dx > 120f) vm.previous(); dx = 0f },
                onDragCancel = { dx = 0f },
            ) { _, d -> dx += d }
        }
}

@Composable
fun MiniPlayer(vm: AppViewModel, np: NowPlaying, onOpen: () -> Unit) {
    val tracks by vm.tracks.collectAsState()
    val cover = remember(np.key, tracks) { tracks.firstOrNull { it.key == np.key }?.coverFileId ?: 0 }
    Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable { onOpen() }.swipeSongs(vm)) {
        Column {
            val frac = if (np.durationMs > 0) (np.positionMs.toFloat() / np.durationMs).coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(2.dp))
            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                val mcc by vm.currentCover.collectAsState()
                val mb = if (mcc.key == np.key) (mcc.bmp ?: mcc.mini) else null
                if (mb != null) Image(mb, null, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                else Cover(vm, cover, np.title, 40, 10)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(np.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text(np.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { vm.togglePlay() }) { Icon(if (np.isPlaying) Ic.Pause else Ic.Play, "Play or pause") }
                IconButton(onClick = { vm.next() }) { Icon(Ic.Next, "Next") }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun FullPlayer(vm: AppViewModel, np: NowPlaying, onClose: () -> Unit) {
    val on by Settings.coverAccent.collectAsState()
    val a by vm.accent.collectAsState()
    val cs = MaterialTheme.colorScheme
    val target = if (on && a != null) a!! else cs.primary
    val anim by androidx.compose.animation.animateColorAsState(target, androidx.compose.animation.core.tween(600), label = "accent")
    val onc = if (anim.luminance() > 0.5f) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White
    MaterialTheme(
        colorScheme = cs.copy(
            primary = anim, onPrimary = onc,
            primaryContainer = androidx.compose.ui.graphics.lerp(cs.surface, anim, 0.3f), onPrimaryContainer = cs.onSurface,
        ),
    ) { FullPlayerBody(vm, np, onClose) }
}

@Composable
private fun FullPlayerBody(vm: AppViewModel, np: NowPlaying, onClose: () -> Unit) {
    var drag by remember { mutableStateOf<Float?>(null) }
    var pendingSeek by remember { mutableStateOf<Float?>(null) }
    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    val tracks by vm.tracks.collectAsState()
    val queue by vm.queue.collectAsState()
    val cover = remember(np.key, tracks) { tracks.firstOrNull { it.key == np.key }?.coverFileId ?: 0 }
    BackHandler(enabled = showQueue || showLyrics) { showQueue = false; showLyrics = false }
        val curT = remember(np.key, tracks) { tracks.firstOrNull { it.key == np.key } }
        val isDownNow = np.key in Library.downloaded.collectAsState().value
        val cc by vm.currentCover.collectAsState()
        val bigBmp: ImageBitmap? = if (cc.key == np.key) cc.bmp else null
    val bb = bigBmp
    val blurBg = remember(bb) {
        bb?.let {
            runCatching {
                val src = it.asAndroidBitmap()
                val mid = android.graphics.Bitmap.createScaledBitmap(src, 120, 120, true)
                android.graphics.Bitmap.createScaledBitmap(mid, 20, 20, true).asImageBitmap()
            }.getOrNull()
        }
    }
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val acc = remember(blurBg, darkTheme) { blurBg?.let { accentFrom(it, darkTheme) } }
    LaunchedEffect(acc) { vm.accent.value = acc }
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    val side = minOf(cfg.screenWidthDp - 32, (cfg.screenHeightDp * 0.46f).toInt())
    var dragY by remember { mutableStateOf(0f) }
    Surface(
        Modifier.fillMaxSize().graphicsLayer { translationY = dragY.coerceAtLeast(0f) * 0.5f }.pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragEnd = { if (dragY > 250f) onClose(); dragY = 0f },
                onDragCancel = { dragY = 0f },
            ) { _, d -> dragY += d }
        },
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(Modifier.fillMaxSize()) {
        androidx.compose.animation.Crossfade(blurBg, animationSpec = androidx.compose.animation.core.tween(600), label = "bg") { bg ->
            if (bg != null) Image(bg, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
        }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = if (blurBg != null) 0.55f else 0f)))
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Ic.Down, "Close") }
                Spacer(Modifier.weight(1f))
                val likedP by Library.liked.collectAsState()
                val cur = remember(np.key, tracks) { tracks.firstOrNull { it.key == np.key } }
                if (cur != null) {
                    val isL = Dedupe.isLiked(cur, likedP)
                    IconButton(onClick = { vm.toggleLike(cur) }) {
                        Icon(if (isL) Ic.Heart else Ic.HeartOutline, "Like", tint = if (isL) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
                TextButton(onClick = { showLyrics = !showLyrics; showQueue = false }) {
                    Text(tr("Lyrics"), color = if (showLyrics) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
                var pmenu by remember { mutableStateOf(false) }
                val downNow by Library.downloaded.collectAsState()
                Box {
                    IconButton(onClick = { pmenu = true }) {
                        Icon(Ic.More, "Options", tint = if (showQueue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                    DropdownMenu(pmenu, { pmenu = false }) {
                        DropdownMenuItem(
                            text = { Text(tr(if (showQueue) "Hide queue" else "Show queue")) },
                            onClick = { showQueue = !showQueue; showLyrics = false; pmenu = false },
                        )
                        if (cur != null) {
                            val isD = cur.key in downNow
                            val sz = if (cur.size > 0) "  (" + mb(cur.size) + ")" else ""
                            if (isD) DropdownMenuItem(text = { Text(tr("Delete from cache")) }, onClick = { vm.removeDownloads(listOf(cur)); pmenu = false })
                            else DropdownMenuItem(text = { Text(tr("Download") + sz) }, onClick = { vm.download(listOf(cur)); pmenu = false })
                            DropdownMenuItem(text = { Text(tr("Save to Downloads") + if (isD) sz else "") }, onClick = { Export.saveAll(listOf(cur)); pmenu = false })
                            DropdownMenuItem(text = { Text(tr("Hide song")) }, onClick = { Library.hide(Dedupe.keysOf(cur)); pmenu = false })
                        }
                    }
                }
            }
            if (showLyrics) {
                LyricsView(vm, np, Modifier.weight(1f).fillMaxWidth())
            } else if (showQueue) {
                Text(tr("Queue  (${queue.size})"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
                LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                    items(queue, key = { it.index.toString() + it.key }) { q ->
                        val cur = q.index == np.index
                        Row(Modifier.fillMaxWidth().clickable { vm.jumpTo(q.index) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(q.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (cur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal)
                                Text(q.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!cur) IconButton(onClick = { vm.removeFromQueue(q.index) }) { Icon(Ic.Close, "Remove") }
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
                val pulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "load").animateFloat(
                    0.2f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(700), androidx.compose.animation.core.RepeatMode.Reverse), label = "pulse",
                )
                val frameColor = if (np.buffering) MaterialTheme.colorScheme.primary.copy(alpha = pulse) else androidx.compose.ui.graphics.Color.Transparent
                Box(Modifier.swipeSongs(vm).border(4.dp, frameColor, RoundedCornerShape(32.dp)).padding(6.dp)) {
                    androidx.compose.animation.Crossfade(bb, animationSpec = androidx.compose.animation.core.tween(400), label = "cover") { b ->
                        if (b != null) Image(b, null, modifier = Modifier.size((side - 20).dp).clip(RoundedCornerShape(26.dp)), contentScale = ContentScale.Crop)
                        else if (cc.key == np.key && cc.mini != null) Image(cc.mini!!, null, modifier = Modifier.size((side - 20).dp).clip(RoundedCornerShape(26.dp)), contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
                        else Cover(vm, cover, np.title, side - 20, 26)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(np.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(np.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                LyricsView(vm, np, Modifier.weight(1f).fillMaxWidth(), compact = true)
            }
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            val dur = np.durationMs
            val frac = if (dur > 0) (np.positionMs.toFloat() / dur).coerceIn(0f, 1f) else 0f
            Slider(
                value = drag ?: pendingSeek ?: frac,
                onValueChange = { drag = it },
                onValueChangeFinished = { drag?.let { if (dur > 0) { vm.seekTo((it * dur).toLong()); pendingSeek = it } }; drag = null },
                enabled = dur > 0,
                thumb = { Box(Modifier.size(14.dp).background(MaterialTheme.colorScheme.primary, CircleShape)) },
                track = { st -> androidx.compose.material3.SliderDefaults.Track(st, Modifier.height(4.dp), thumbTrackGapSize = 0.dp, drawStopIndicator = null) },
            )
            LaunchedEffect(pendingSeek, frac) {
                val p = pendingSeek
                if (p != null) {
                    if (kotlin.math.abs(frac - p) < 0.01f) pendingSeek = null
                    else { kotlinx.coroutines.delay(1500); pendingSeek = null }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(fmt(((drag ?: pendingSeek ?: frac) * dur).toLong()), style = MaterialTheme.typography.bodySmall)
                Text(fmt(dur), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.toggleShuffle() }) {
                    Icon(Ic.Shuffle, "Shuffle", tint = if (np.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { vm.previous() }, modifier = Modifier.size(56.dp)) { Icon(Ic.Prev, "Previous", modifier = Modifier.size(32.dp)) }
                val playSrc = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val playPressed by playSrc.collectIsPressedAsState()
                val playScale by androidx.compose.animation.core.animateFloatAsState(if (playPressed) 0.9f else 1f, androidx.compose.animation.core.tween(90), label = "press")
                Box(
                    Modifier.size(72.dp).graphicsLayer { scaleX = playScale; scaleY = playScale }.clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(interactionSource = playSrc, indication = null) { vm.togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (np.buffering && !np.isPlaying) CircularProgressIndicator(Modifier.size(32.dp), color = MaterialTheme.colorScheme.onPrimary)
                    else Icon(if (np.isPlaying) Ic.Pause else Ic.Play, "Play or pause", modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimary)
                }
                IconButton(onClick = { vm.next() }, modifier = Modifier.size(56.dp)) { Icon(Ic.Next, "Next", modifier = Modifier.size(32.dp)) }
                IconButton(onClick = { vm.cycleRepeat() }) {
                    Icon(
                        if (np.repeat == Player.REPEAT_MODE_ONE) Ic.RepeatOne else Ic.Repeat,
                        "Repeat",
                        tint = if (np.repeat != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            }
            Spacer(Modifier.height(24.dp))
        }
        }
    }
}


@Composable
fun LyricsView(vm: AppViewModel, np: NowPlaying, modifier: Modifier, compact: Boolean = false) {
    val online by Settings.onlineLookups.collectAsState()
    val tracks by vm.tracks.collectAsState()
    val t = remember(np.key, tracks) { tracks.firstOrNull { it.key == np.key } }
    var retryN by remember(np.key) { mutableStateOf(0) }
    val state by produceState<Online.LyricsOutcome?>(null, np.key, online, retryN) {
        val ti = t?.title ?: np.title
        val ar = t?.artist ?: np.artist
        value = null
        // saved lyrics always show, with or without internet and with the switch on or off
        val cached = if (retryN == 0) withContext(Dispatchers.IO) { runCatching { Online.lyricsCached(ti, ar) }.getOrNull() } else null
        if (cached != null) { value = cached; return@produceState }
        if (!online) { value = Online.LyricsOutcome(Online.LyricsOutcome.OFF, null); return@produceState }
        value = withContext(Dispatchers.IO) {
            runCatching { Online.lyricsFetch(ti, ar, t?.album ?: "", t?.durationSec ?: (np.durationMs / 1000).toInt(), force = retryN > 0) }
                .getOrElse { Online.LyricsOutcome(Online.LyricsOutcome.NO_CONNECTION, null) }
        }
    }
    val offsetMs by Settings.lyricsOffsetMs.collectAsState()
    val posNow by produceState(0L, np.key) { while (true) { value = vm.position(); kotlinx.coroutines.delay(100) } }
    val center = androidx.compose.ui.text.style.TextAlign.Center
    val dir = androidx.compose.ui.text.style.TextDirection.Content
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val r = state
        when {
            r == null -> CircularProgressIndicator(Modifier.size(if (compact) 20.dp else 40.dp))
            r.kind == Online.LyricsOutcome.OFF -> if (!compact) Text(tr("Online lookups are off. Turn them on in Settings to fetch lyrics."), color = dim, textAlign = center)
            r.kind == Online.LyricsOutcome.NO_CONNECTION -> if (!compact) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("No connection, lyrics not saved yet."), color = dim, textAlign = center)
                TextButton(onClick = { retryN++ }) { Text(tr("Retry")) }
            }
            r.kind == Online.LyricsOutcome.NONE -> if (!compact) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("No lyrics found for this song."), color = dim)
                TextButton(onClick = { retryN++ }) { Text(tr("Retry")) }
            }
            else -> {
                val l = r.result!!
                val hasSync = l.synced.isNotEmpty()
                val cur = if (hasSync) l.synced.indexOfLast { it.first <= posNow + 300 + offsetMs }.coerceAtLeast(0) else 0
                if (l.instrumental) Text(tr("Instrumental"), color = dim)
                else if (compact) {
                    // one centered line: follows the song when the lyrics are timed, and can always be moved by hand
                    val lines = remember(l) { if (hasSync) l.synced.map { it.second.ifBlank { "\u266A" } } else l.plain.lines().filter { it.isNotBlank() } }
                    if (lines.isNotEmpty()) {
                        var manual by remember(np.key) { mutableStateOf<Int?>(null) }
                        LaunchedEffect(cur) { if (hasSync) manual = null }
                        val i = (manual ?: cur).coerceIn(0, lines.lastIndex)
                        Box(
                            Modifier.fillMaxSize().pointerInput(lines.size, i) {
                                var acc = 0f
                                detectVerticalDragGestures(onDragStart = { acc = 0f }, onDragEnd = { acc = 0f }) { ch, d ->
                                    ch.consume()
                                    acc += d
                                    if (acc < -60f) { manual = (i + 1).coerceAtMost(lines.lastIndex); acc = 0f }
                                    else if (acc > 60f) { manual = (i - 1).coerceAtLeast(0); acc = 0f }
                                }
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.animation.Crossfade(i, animationSpec = androidx.compose.animation.core.tween(250), label = "lyric") { k ->
                                Text(
                                    lines[k.coerceIn(0, lines.lastIndex)], Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                    style = MaterialTheme.typography.titleLarge.copy(textDirection = dir, textAlign = center),
                                    color = MaterialTheme.colorScheme.onBackground, maxLines = 4, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                else if (hasSync) {
                    val ls = rememberLazyListState()
                    LaunchedEffect(cur) { ls.animateScrollToItem(cur) }
                    LazyColumn(Modifier.fillMaxSize(), state = ls, contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = maxHeight / 2)) {
                        items(l.synced.size) { i ->
                            Text(
                                l.synced[i].second.ifBlank { "\u266A" },
                                style = MaterialTheme.typography.titleMedium.copy(textDirection = dir, textAlign = center),
                                fontWeight = if (i == cur) FontWeight.Bold else FontWeight.Normal,
                                color = if (i == cur) MaterialTheme.colorScheme.primary else dim,
                                modifier = Modifier.fillMaxWidth().clickable { vm.seekTo(l.synced[i].first) }.padding(vertical = 8.dp),
                            )
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = maxHeight / 4), horizontalAlignment = Alignment.CenterHorizontally) {
                        l.plain.split("\n").forEach { line ->
                            Text(
                                line.ifBlank { " " }, Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodyLarge.copy(textDirection = dir, textAlign = center),
                            )
                        }
                    }
                }
            }
        }
    }
}


// ---------- storage ----------

@Composable
fun StorageScreen(vm: AppViewModel, onBack: () -> Unit) {
    val base by vm.libraryBase.collectAsState()
    val downloaded by Library.downloaded.collectAsState()
    val saved by Library.saved.collectAsState()
    val note by Export.note.collectAsState()
    var filter by rememberSaveable { mutableStateOf("all") }
    var sel by remember { mutableStateOf(setOf<String>()) }
    val list = remember(base, filter, downloaded, saved) {
        when (filter) {
            "cached" -> base.filter { it.key in downloaded }
            "saved" -> base.filter { it.key in saved }
            else -> base
        }
    }
    val chosen = remember(list, sel) { list.filter { it.key in sel } }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Ic.Back, "Back") }
                Text(tr("Storage"), style = MaterialTheme.typography.titleLarge)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("all" to "All", "cached" to "Cached", "saved" to "Saved").forEach { (k, l) ->
                    FilterChip(selected = filter == k, onClick = { filter = k }, label = { Text(tr(l)) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Checkbox(
                    checked = list.isNotEmpty() && chosen.size == list.size,
                    onCheckedChange = { sel = if (it) list.map { t -> t.key }.toSet() else emptySet() },
                )
                Text(tr("Select all"), Modifier.weight(1f))
                Text(tr("${chosen.size} selected") + "  \u2022  " + mb(chosen.sumOf { it.size }), style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = chosen.isNotEmpty(), onClick = { Export.saveAll(chosen) }) { Text(tr("Save to Downloads")) }
                OutlinedButton(enabled = chosen.any { it.key in downloaded }, onClick = { vm.removeDownloads(chosen); sel = emptySet() }) { Text(tr("Delete from cache")) }
            }
            Text(
                tr("Saved songs are copies in Downloads/RythmGram and use extra storage. Deleting from cache keeps those copies."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (note != null) Text(tr(note ?: ""), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            LazyColumn(Modifier.fillMaxSize()) {
                items(list.size, key = { list[it].key }) { i ->
                    val t = list[i]
                    Row(
                        Modifier.fillMaxWidth().clickable { sel = if (t.key in sel) sel - t.key else sel + t.key }.padding(horizontal = 12.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Checkbox(checked = t.key in sel, onCheckedChange = { sel = if (it) sel + t.key else sel - t.key })
                        Column(Modifier.weight(1f)) {
                            Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val st = listOfNotNull(
                                mb(t.size).takeIf { t.size > 0 },
                                tr("Cached").takeIf { t.key in downloaded },
                                tr("Saved").takeIf { t.key in saved },
                            ).joinToString("  \u2022  ")
                            Text(st, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
