@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package org.sulaimansu.tgmusic

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
private fun NameDialog(title: String, initial: String, ok: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(title)) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(tr("Playlist name")) }) },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onOk(name.trim()) }) { Text(tr(ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

/** Choose a playlist (or make a new one) for the given songs. onDone(true) when songs were added. */
@Composable
fun PlaylistPicker(tracks: List<Track>, onDone: (Boolean) -> Unit) {
    val lists by Library.playlists.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NameDialog("New playlist", "", "Create", { creating = false }) { n ->
            Library.createPlaylist(n, tracks)
            android.widget.Toast.makeText(ctx, tr("Added to $n"), android.widget.Toast.LENGTH_SHORT).show()
            onDone(true)
        }
        return
    }
    AlertDialog(
        onDismissRequest = { onDone(false) },
        title = { Text(tr("Add to playlist")) },
        text = {
            Column {
                TextButton(onClick = { creating = true }) { Text(tr("New playlist")) }
                LazyColumn {
                    items(lists, key = { it.id }) { p ->
                        Text(
                            "${p.name}  (${p.items.size})",
                            Modifier.fillMaxWidth().clickable {
                                Library.addToPlaylist(p.id, tracks)
                                android.widget.Toast.makeText(ctx, tr("Added to ${p.name}"), android.widget.Toast.LENGTH_SHORT).show()
                                onDone(true)
                            }.padding(vertical = 12.dp, horizontal = 8.dp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { onDone(false) }) { Text(tr("Cancel")) } },
    )
}

@Composable
fun PlaylistsPage(vm: AppViewModel) {
    val lists by Library.playlists.collectAsState()
    val all by vm.tracks.collectAsState()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var create by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<Playlist?>(null) }
    var delete by remember { mutableStateOf<Playlist?>(null) }
    BackHandler(enabled = open != null) { open = null }
    val cur = lists.firstOrNull { it.id == open }
    if (open != null && cur == null) open = null
    if (cur != null) {
        val resolved = remember(cur, all) {
            val m = all.associateBy { it.key }
            cur.items.mapNotNull { m[it.key] }
        }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { open = null }) { Icon(Ic.Back, "Back") }
                Column(Modifier.weight(1f)) {
                    Text(cur.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val missing = cur.items.size - resolved.size
                    Text(
                        tr("${resolved.size} tracks") + (if (missing > 0) "  \u2022  " + tr("$missing not in your library") else ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(enabled = resolved.isNotEmpty(), onClick = { vm.playQueue(resolved, 0) }) { Icon(Ic.Play, null); Spacer(Modifier.width(6.dp)); Text(tr("Play")) }
            }
            if (resolved.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(tr("Empty playlist. Select songs in a list and choose Add to playlist."), Modifier.padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else TrackList(vm, resolved, playlistId = cur.id)
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("${lists.size} playlists"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                TextButton(onClick = { create = true }) { Text(tr("New playlist")) }
            }
            if (lists.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(tr("No playlists yet"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else LazyColumn(Modifier.fillMaxSize()) {
                items(lists, key = { it.id }) { p ->
                    var menu by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().clickable { open = p.id }.padding(start = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        LetterBadge(p.name)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            Text(tr("${p.items.size} tracks"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Ic.More, "More") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text(tr("Rename")) }, onClick = { rename = p; menu = false })
                                DropdownMenuItem(text = { Text(tr("Delete")) }, onClick = { delete = p; menu = false })
                            }
                        }
                    }
                }
            }
        }
    }
    if (create) NameDialog("New playlist", "", "Create", { create = false }) { Library.createPlaylist(it); create = false }
    rename?.let { p -> NameDialog("Rename playlist", p.name, "Save", { rename = null }) { Library.renamePlaylist(p.id, it); rename = null } }
    delete?.let { p ->
        AlertDialog(
            onDismissRequest = { delete = null },
            title = { Text(tr("Delete playlist")) },
            text = { Text(p.name + "\n" + tr("The songs stay in your library.")) },
            confirmButton = { TextButton(onClick = { Library.deletePlaylist(p.id); delete = null }) { Text(tr("Delete")) } },
            dismissButton = { TextButton(onClick = { delete = null }) { Text(tr("Cancel")) } },
        )
    }
}
