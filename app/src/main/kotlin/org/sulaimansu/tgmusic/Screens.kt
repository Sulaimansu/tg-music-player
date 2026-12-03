@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package org.sulaimansu.tgmusic

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- shell ----------

@Composable
fun MainScaffold(vm: AppViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var full by remember { mutableStateOf(false) }
    val np by vm.nowPlaying.collectAsState()
    BackHandler(enabled = full) { full = false }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                Column {
                    if (np.hasItem) MiniPlayer(vm, np) { full = true }
                    NavigationBar {
                        NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Ic.Library, null) }, label = { Text("Library") })
                        NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Ic.People, null) }, label = { Text("Sources") })
                        NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Ic.Settings, null) }, label = { Text("Settings") })
                    }
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                when (tab) {
                    0 -> LibraryScreen(vm) { tab = 1 }
                    1 -> SourcesScreen(vm)
                    else -> SettingsScreen(vm)
                }
            }
        }
        if (full) FullPlayer(vm, np) { full = false }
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
fun SearchField(value: String, hint: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(hint) },
        leadingIcon = { Icon(Ic.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) TextButton(onClick = { onChange("") }) { Text("Clear") } },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

fun fmt(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

private fun kindLabel(kind: String) = when (kind) {
    "channel" -> "Channel"
    "group" -> "Group"
    "bot" -> "Bot"
    "saved" -> "Saved messages"
    else -> "Person"
}

// ---------- library ----------

private data class Group(val key: String, val label: String, val tracks: List<Track>)

private val monthKey = SimpleDateFormat("yyyy-MM", Locale.US)
private val monthLabel = SimpleDateFormat("MMMM yyyy", Locale.getDefault())

private fun sortTracks(list: List<Track>, order: String): List<Track> = when (order) {
    "date_asc" -> list.sortedBy { it.date }
    "title" -> list.sortedBy { it.title.lowercase() }
    "artist" -> list.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
    else -> list.sortedByDescending { it.date }
}

private fun groupTracks(mode: String, list: List<Track>): List<Group> = when (mode) {
    "artists" -> list.groupBy { it.artist.ifBlank { "Unknown artist" } }
        .map { (k, v) -> Group(k, k, sortTracks(v, "title")) }
        .sortedBy { it.label.lowercase() }
    "sources" -> list.groupBy { it.chatTitle }
        .map { (k, v) -> Group(k, k, sortTracks(v, "date_desc")) }
        .sortedByDescending { it.tracks.size }
    else -> list.groupBy { monthKey.format(Date(it.date * 1000L)) }
        .map { (k, v) -> Group(k, monthLabel.format(Date(v.first().date * 1000L)), sortTracks(v, "date_desc")) }
        .sortedByDescending { it.key }
}

@Composable
fun LibraryScreen(vm: AppViewModel, openSources: () -> Unit) {
    val all by vm.tracks.collectAsState()
    val sources by vm.sources.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val sort by Settings.sortOrder.collectAsState()
    val minDur by Settings.minDuration.collectAsState()
    val error by vm.error.collectAsState()
    var mode by rememberSaveable { mutableStateOf("songs") }
    var query by rememberSaveable { mutableStateOf("") }
    var drill by rememberSaveable { mutableStateOf<String?>(null) }
    var sortMenu by remember { mutableStateOf(false) }
    BackHandler(enabled = drill != null) { drill = null }

    val filtered = remember(all, query, minDur) {
        val q = query.trim().lowercase()
        all.filter { it.durationSec >= minDur }.filter {
            q.isEmpty() || it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) ||
                it.chatTitle.lowercase().contains(q)
        }
    }

    Column(Modifier.fillMaxSize().systemBarsPaddingTop()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (drill != null) IconButton(onClick = { drill = null }) { Icon(Ic.Back, "Back") }
            Text(
                if (drill != null) drill!!.let { d -> groupTracks(mode, filtered).firstOrNull { it.key == d }?.label ?: d } else "Library",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { vm.sync(full = false) }) { Icon(Ic.Refresh, "Sync") }
        }
        SearchField(query, "Search songs, artists, sources") { query = it }
        if (drill == null) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("songs" to "Songs", "artists" to "Artists", "sources" to "Sources", "time" to "Timeline").forEach { (k, l) ->
                    FilterChip(selected = mode == k, onClick = { mode = k }, label = { Text(l) })
                }
            }
        }
        if (syncing != null) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text("Syncing  ${syncing}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        if (error != null) Text(error ?: "", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))

        Box(Modifier.weight(1f)) {
            when {
                sources.isEmpty() -> Center {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                        Text("No sources yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Pick channels, groups, bots or people to build your library.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                        OutlinedButton(onClick = openSources) { Text("Choose sources") }
                    }
                }
                filtered.isEmpty() -> Center {
                    Text(if (syncing != null) "Collecting tracks..." else "No tracks found", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                drill != null -> {
                    val g = groupTracks(mode, filtered).firstOrNull { it.key == drill }
                    TrackList(vm, g?.tracks.orEmpty())
                }
                mode == "songs" -> Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${filtered.size} tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Box {
                            TextButton(onClick = { sortMenu = true }) { Text(sortLabel(sort)) }
                            DropdownMenu(sortMenu, { sortMenu = false }) {
                                listOf("date_desc", "date_asc", "title", "artist").forEach {
                                    DropdownMenuItem(text = { Text(sortLabel(it)) }, onClick = { Settings.setSort(it); sortMenu = false })
                                }
                            }
                        }
                    }
                    TrackList(vm, remember(filtered, sort) { sortTracks(filtered, sort) })
                }
                else -> {
                    val groups = remember(filtered, mode) { groupTracks(mode, filtered) }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(groups, key = { it.key }) { g ->
                            Row(
                                Modifier.fillMaxWidth().clickable { drill = g.key }.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LetterBadge(g.label)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(g.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    Text("${g.tracks.size} tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun sortLabel(s: String) = when (s) {
    "date_asc" -> "Oldest first"
    "title" -> "Title A-Z"
    "artist" -> "Artist A-Z"
    else -> "Newest first"
}

private fun Modifier.systemBarsPaddingTop(): Modifier = this

@Composable
private fun TrackList(vm: AppViewModel, list: List<Track>) {
    val np by vm.nowPlaying.collectAsState()
    LazyColumn(Modifier.fillMaxSize()) {
        items(list.size, key = { list[it].key }) { i ->
            val t = list[i]
            val current = np.hasItem && np.title == t.title && np.hasItem
            Row(
                Modifier.fillMaxWidth().clickable { vm.playQueue(list, i) }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LetterBadge(t.title, 44)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        t.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        listOf(t.artist, t.chatTitle).filter { it.isNotBlank() }.joinToString("  \u2022  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(fmt(t.durationSec * 1000L), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val q = query.trim().lowercase()
    val local = chats.filter { (kind == "all" || it.kind == kind) && (q.isEmpty() || it.title.lowercase().contains(q)) }
    val localIds = local.map { it.id }.toSet()
    val extra = results.filter { it.id !in localIds && (kind == "all" || it.kind == kind) }
    val selIds = selected.map { it.id }.toSet()
    val shown = (local.sortedByDescending { it.id in selIds } + extra)

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Sources", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text("${selected.size} selected", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SearchField(query, "Search chats, channels, bots") { query = it; vm.searchSources(it) }
        // Telegram folders, like the tab strip in Telegram
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = folder == null, onClick = { vm.loadChats(null) }, label = { Text("All chats") })
            folders.forEach { (id, name) ->
                FilterChip(selected = folder == id, onClick = { vm.loadChats(id) }, label = { Text(name.ifBlank { "Folder" }) })
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("all" to "Everything", "channel" to "Channels", "group" to "Groups", "user" to "People", "bot" to "Bots").forEach { (k, l) ->
                FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(l) })
            }
        }
        Box(Modifier.weight(1f)) {
            if (shown.isEmpty() && loading) Center { androidx.compose.material3.CircularProgressIndicator() }
            else if (shown.isEmpty()) Center { Text("Nothing here", color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
                                kindLabel(c.kind) + (counts[c.id]?.let { "  \u2022  $it tracks" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = on, onCheckedChange = { vm.toggleSource(c) })
                    }
                }
            }
        }
    }
}

// ---------- settings ----------

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val theme by Settings.themeMode.collectAsState()
    val dynamic by Settings.dynamicColor.collectAsState()
    val amoled by Settings.amoled.collectAsState()
    val sort by Settings.sortOrder.collectAsState()
    val autoSync by Settings.autoSync.collectAsState()
    val minDur by Settings.minDuration.collectAsState()
    val tracks by vm.tracks.collectAsState()
    val sources by vm.sources.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
        Text("Settings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))

        SectionTitle("Appearance")
        ChipRow("Theme", listOf("system" to "System", "light" to "Light", "dark" to "Dark"), theme) { Settings.setThemeMode(it) }
        SwitchRow(
            "Material You colors",
            if (Build.VERSION.SDK_INT >= 31) "Use your wallpaper colors" else "Needs Android 12 or newer",
            dynamic && Build.VERSION.SDK_INT >= 31,
            Build.VERSION.SDK_INT >= 31,
        ) { Settings.setDynamic(it) }
        SwitchRow("Pure black (AMOLED)", "Black background in dark theme", amoled, true) { Settings.setAmoled(it) }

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
        SwitchRow("Sync on start", "Check the chosen sources for new tracks when the app opens", autoSync, true) { Settings.setAutoSync(it) }
        Text(
            "${tracks.size} tracks from ${sources.size} sources",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.sync(full = false) }) { Text("Sync now") }
            OutlinedButton(onClick = { vm.rebuildIndex() }) { Text("Rebuild index") }
            OutlinedButton(onClick = { vm.clearIndex() }) { Text("Clear index") }
        }

        SectionTitle("Account")
        Row(Modifier.padding(horizontal = 12.dp)) {
            OutlinedButton(onClick = { vm.logOut() }) { Text("Log out") }
        }

        SectionTitle("About")
        Text(
            "TG Music ${BuildConfig.VERSION_NAME}\nOpen source: github.com/Sulaimansu/tg-music-player",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(
        t,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
    )
}

@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun ChipRow(title: String, options: List<Pair<String, String>>, current: String, onPick: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(title)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (k, l) -> FilterChip(selected = current == k, onClick = { onPick(k) }, label = { Text(l) }) }
        }
    }
}

// ---------- player ----------

@Composable
fun MiniPlayer(vm: AppViewModel, np: NowPlaying, onOpen: () -> Unit) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth().clickable { onOpen() }) {
        Column {
            val frac = if (np.durationMs > 0) (np.positionMs.toFloat() / np.durationMs).coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(2.dp))
            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                LetterBadge(np.title, 40)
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

@Composable
fun FullPlayer(vm: AppViewModel, np: NowPlaying, onClose: () -> Unit) {
    var drag by remember { mutableStateOf<Float?>(null) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth()) {
                IconButton(onClick = onClose) { Icon(Ic.Down, "Close") }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(260.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Ic.Library, null, modifier = Modifier.size(96.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.height(28.dp))
            Text(np.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(np.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (np.source.isNotBlank() && np.source != np.artist) {
                Text(np.source, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(20.dp))
            val dur = np.durationMs
            val frac = if (dur > 0) (np.positionMs.toFloat() / dur).coerceIn(0f, 1f) else 0f
            Slider(
                value = drag ?: frac,
                onValueChange = { drag = it },
                onValueChangeFinished = { drag?.let { if (dur > 0) vm.seekTo((it * dur).toLong()) }; drag = null },
                enabled = dur > 0,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(fmt(((drag ?: frac) * dur).toLong()), style = MaterialTheme.typography.bodySmall)
                Text(fmt(dur), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.toggleShuffle() }) {
                    Icon(Ic.Shuffle, "Shuffle", tint = if (np.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { vm.previous() }, modifier = Modifier.size(56.dp)) { Icon(Ic.Prev, "Previous", modifier = Modifier.size(32.dp)) }
                Box(
                    Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable { vm.togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (np.buffering && !np.isPlaying) androidx.compose.material3.CircularProgressIndicator(Modifier.size(32.dp), color = MaterialTheme.colorScheme.onPrimary)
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
            Spacer(Modifier.weight(1f))
        }
    }
}
