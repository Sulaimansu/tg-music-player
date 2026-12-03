package org.sulaimansu.tgmusic

import android.content.Context
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.AuthorizationState
import dev.g000sha256.tdl.dto.AuthorizationStateWaitTdlibParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Process-wide TDLib client shared by the UI and the playback service. */
object Tdl {
    val client: TdlClient by lazy { TdlClient.create() }
    val auth = MutableStateFlow<AuthorizationState?>(null)
    /** Telegram chat folders: id to name. Updates have no replay, so this is filled from process start. */
    val folders = MutableStateFlow<List<Pair<Int, String>>>(emptyList())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false

    @Synchronized
    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        val c = client
        // Subscribe before the first request: update flows have no replay.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            c.authorizationStateUpdates.collect { update ->
                val state = update.authorizationState
                if (state is AuthorizationStateWaitTdlibParameters) {
                    scope.launch {
                        val dir = File(app.filesDir, "td").apply { mkdirs() }
                        val files = File(app.getExternalFilesDir(null) ?: app.filesDir, "td-files").apply { mkdirs() }
                        c.setTdlibParameters(
                            useTestDc = false,
                            databaseDirectory = dir.absolutePath,
                            filesDirectory = files.absolutePath,
                            databaseEncryptionKey = ByteArray(0),
                            useFileDatabase = true,
                            useChatInfoDatabase = true,
                            useMessageDatabase = true,
                            useSecretChats = false,
                            apiId = BuildConfig.TG_API_ID,
                            apiHash = BuildConfig.TG_API_HASH,
                            systemLanguageCode = "en",
                            deviceModel = "Android",
                            systemVersion = android.os.Build.VERSION.RELEASE ?: "",
                            applicationVersion = BuildConfig.VERSION_NAME,
                        )
                    }
                }
                auth.value = state
            }
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            c.chatFoldersUpdates.collect { u ->
                folders.value = u.chatFolders.map { it.id to it.name.text.text }
            }
        }
        scope.launch { c.setLogVerbosityLevel(newVerbosityLevel = 1) }
    }
}

fun <T> TdlResult<T>.valueOrNull(): T? = (this as? TdlResult.Success)?.result

fun <T> TdlResult<T>.errorOrNull(): String? =
    (this as? TdlResult.Failure)?.let { "${it.code}: ${it.message}" }
