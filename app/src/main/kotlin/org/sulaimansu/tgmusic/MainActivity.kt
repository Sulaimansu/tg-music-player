package org.sulaimansu.tgmusic

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.g000sha256.tdl.dto.AuthorizationStateReady
import dev.g000sha256.tdl.dto.AuthorizationStateWaitCode
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPassword
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPhoneNumber

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                        Root(vm)
                    }
                }
            }
        }
    }
}

@Composable
private fun Root(vm: AppViewModel) {
    val auth by Tdl.auth.collectAsState()
    val error by vm.error.collectAsState()
    when (auth) {
        null -> Center { CircularProgressIndicator() }
        is AuthorizationStateWaitPhoneNumber -> AuthField(
            vm, "Phone number (with country code)", "Next", KeyboardType.Phone, false, error,
        ) { vm.submitPhone(it) }
        is AuthorizationStateWaitCode -> AuthField(
            vm, "Code from Telegram", "Confirm", KeyboardType.Number, false, error,
        ) { vm.submitCode(it) }
        is AuthorizationStateWaitPassword -> AuthField(
            vm, "2FA password", "Confirm", KeyboardType.Password, true, error,
        ) { vm.submitPassword(it) }
        is AuthorizationStateReady -> Library(vm)
        else -> Center { Text("Waiting for Telegram...  (${auth?.javaClass?.simpleName})") }
    }
}

@Composable
private fun Center(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun AuthField(
    vm: AppViewModel,
    label: String,
    button: String,
    keyboard: KeyboardType,
    secret: Boolean,
    error: String?,
    onSubmit: (String) -> Unit,
) {
    var text by remember(label) { mutableStateOf("") }
    val busy by vm.authBusy.collectAsState()
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        if (BuildConfig.TG_API_ID == 0 || BuildConfig.TG_API_HASH.isEmpty()) {
            Text(
                "This build has no Telegram api_id/api_hash. Set TG_API_ID and TG_API_HASH and rebuild.",
                color = MaterialTheme.colorScheme.error,
            )
        }
        Text("TG Music", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(label) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        )
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
        Button(
            onClick = { onSubmit(text) },
            enabled = !busy && text.isNotBlank(),
            modifier = Modifier.padding(top = 16.dp),
        ) { Text(if (busy) "..." else button) }
    }
}

@Composable
private fun Library(vm: AppViewModel) {
    val chat by vm.selectedChat.collectAsState()
    val error by vm.error.collectAsState()
    LaunchedEffect(Unit) { vm.loadChats() }
    BackHandler(enabled = chat != null) { vm.closeChat() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                chat?.title ?: "Channels and groups",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (chat == null) TextButton(onClick = { vm.logOut() }) { Text("Log out") }
            else TextButton(onClick = { vm.closeChat() }) { Text("Back") }
        }
        if (error != null) Text(error ?: "", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
        Box(Modifier.weight(1f)) {
            if (chat == null) ChatList(vm) else TrackList(vm)
        }
        PlayerBar(vm)
    }
}

@Composable
private fun ChatList(vm: AppViewModel) {
    val chats by vm.chats.collectAsState()
    val loading by vm.loading.collectAsState()
    if (chats.isEmpty() && loading) Center { CircularProgressIndicator() }
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(chats, key = { _, c -> c.id }) { _, c ->
            Column(Modifier.fillMaxWidth().clickable { vm.openChat(c) }.padding(16.dp)) {
                Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (c.isChannel) "Channel" else "Group",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun TrackList(vm: AppViewModel) {
    val tracks by vm.tracks.collectAsState()
    val loading by vm.loading.collectAsState()
    val more by vm.canLoadMore.collectAsState()
    if (tracks.isEmpty() && loading) Center { CircularProgressIndicator() }
    if (tracks.isEmpty() && !loading) Center { Text("No audio messages here") }
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(tracks, key = { _, t -> t.messageId }) { i, t ->
            Column(Modifier.fillMaxWidth().clickable { vm.play(i) }.padding(16.dp)) {
                Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(t.artist, fmt(t.durationSec * 1000L)).filter { it.isNotBlank() }.joinToString("  -  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider()
        }
        if (more) item {
            TextButton(onClick = { vm.loadMoreTracks() }, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
                Text(if (loading) "Loading..." else "Load more")
            }
        }
    }
}

@Composable
private fun PlayerBar(vm: AppViewModel) {
    val np by vm.nowPlaying.collectAsState()
    if (!np.hasItem) return
    Surface(tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(np.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            if (np.artist.isNotBlank()) Text(np.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            val dur = np.durationMs
            Slider(
                value = if (dur > 0) (np.positionMs.toFloat() / dur).coerceIn(0f, 1f) else 0f,
                onValueChange = { if (dur > 0) vm.seekTo((it * dur).toLong()) },
                enabled = dur > 0,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(fmt(np.positionMs) + " / " + fmt(dur), style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { vm.previous() }) { Text("Prev") }
                    Button(onClick = { vm.togglePlay() }) {
                        Text(if (np.buffering) "Loading" else if (np.isPlaying) "Pause" else "Play")
                    }
                    TextButton(onClick = { vm.next() }) { Text("Next") }
                }
            }
        }
    }
}

private fun fmt(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}
