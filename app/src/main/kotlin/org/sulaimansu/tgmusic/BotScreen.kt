@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package org.sulaimansu.tgmusic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** A small chat console for bots and people: send text, press inline buttons, play the audio that comes back. */
@Composable
fun BotScreen(vm: AppViewModel, chat: ChatItem) {
    val msgs by vm.botMsgs.collectAsState()
    val note by vm.botNote.collectAsState()
    val sources by vm.sources.collectAsState()
    val uri = LocalUriHandler.current
    var text by remember { mutableStateOf("") }
    val audio = remember(msgs) { msgs.reversed().mapNotNull { it.track } }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.closeBot() }) { Icon(Ic.Back, "Back") }
                SourceAvatar(vm, chat.photoFileId, chat.title, 36)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(chat.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(tr("Add as source"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = sources.any { it.id == chat.id }, onCheckedChange = { vm.toggleSource(chat) })
            }
            if (note != null) {
                Text(tr(note ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp), reverseLayout = true) {
                items(msgs, key = { it.id }) { m ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = if (m.outgoing) Arrangement.End else Arrangement.Start) {
                        Column(
                            Modifier.widthIn(max = 320.dp).background(
                                if (m.outgoing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(16.dp),
                            ).padding(10.dp),
                        ) {
                            val trk = m.track
                            if (trk != null) {
                                Row(
                                    Modifier.clickable { vm.playQueue(audio, audio.indexOfFirst { it.key == trk.key }) },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Cover(vm, trk.coverFileId, trk.title, 40, 10)
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(trk.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            listOf(trk.artist, if (trk.durationSec > 0) fmt(trk.durationSec * 1000L) else "").filter { it.isNotBlank() }.joinToString("  \u2022  "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            } else if (m.text.isNotBlank()) {
                                Text(m.text)
                            }
                            m.buttons.forEach { row ->
                                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    row.forEach { b ->
                                        OutlinedButton(
                                            onClick = { if (b.kind == "url") runCatching { uri.openUri(b.url) } else vm.pressButton(m, b) },
                                            enabled = b.kind != "other",
                                            modifier = Modifier.weight(1f),
                                        ) { Text(b.text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(tr("Message")) },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                )
                IconButton(onClick = { vm.sendBotText(text); text = "" }, enabled = text.isNotBlank()) { Icon(Ic.Send, "Send") }
            }
        }
    }
}
