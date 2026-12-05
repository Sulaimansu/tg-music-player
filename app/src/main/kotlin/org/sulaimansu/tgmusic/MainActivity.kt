package org.sulaimansu.tgmusic

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.g000sha256.tdl.dto.AuthorizationStateReady
import dev.g000sha256.tdl.dto.AuthorizationStateWaitCode
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPassword
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPhoneNumber

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by lazy { AppVm.get(application) }

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onStop() {
        super.onStop()
        // save pending changes (genres, tags) as soon as the app leaves the screen
        Thread { runCatching { Library.flush(); Online.saveGenres(); QueueStore.flush() } }.start()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Nav.fromIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Nav.fromIntent(intent)
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            TgTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Root(vm)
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
        is AuthorizationStateReady -> MainScaffold(vm)
        else -> Center { Text(tr("Waiting for Telegram...") + "  (${auth?.javaClass?.simpleName})") }
    }
}

@Composable
fun Center(content: @Composable () -> Unit) {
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
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        if (BuildConfig.TG_API_ID == 0 || BuildConfig.TG_API_HASH.isEmpty()) {
            Text(
                tr("This build has no Telegram api_id/api_hash. Set TG_API_ID and TG_API_HASH and rebuild."),
                color = MaterialTheme.colorScheme.error,
            )
        }
        Text(tr("RythmGram"), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            tr("Unofficial app that uses the Telegram API. Not made or endorsed by Telegram."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(tr(label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        )
        if (error != null) Text(tr(error), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
        Button(
            onClick = { onSubmit(text) },
            enabled = !busy && text.isNotBlank(),
            modifier = Modifier.padding(top = 16.dp),
        ) { Text(if (busy) "..." else tr(button)) }
    }
}
