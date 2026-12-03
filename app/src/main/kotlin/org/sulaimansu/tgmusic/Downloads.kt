package org.sulaimansu.tgmusic

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Explicit "download for offline" queue. A foreground service works through it. */
object Downloads {
    val pending = MutableStateFlow<List<Track>>(emptyList())
    val active = MutableStateFlow<Track?>(null)
    val done = MutableStateFlow(0)
    val total = MutableStateFlow(0)
    val waitingForWifi = MutableStateFlow(false)

    fun enqueue(ctx: Context, tracks: List<Track>) {
        val have = Library.downloaded.value
        val queued = pending.value.map { it.key }.toSet() + (active.value?.key ?: "")
        val add = tracks.filter { it.key !in have && it.key !in queued }
        if (add.isEmpty()) return
        pending.update { it + add }
        total.value += add.size
        ContextCompat.startForegroundService(ctx, Intent(ctx, DownloadService::class.java))
    }

    fun cancelAll() {
        pending.value = emptyList()
    }

    fun reset() {
        done.value = 0
        total.value = 0
    }

    suspend fun deleteDownloads(list: List<Track>) {
        for (t in list) {
            if (t.key !in Library.downloaded.value) continue
            val m = (Tdl.client.getMessage(chatId = t.chatId, messageId = t.messageId) as? dev.g000sha256.tdl.TdlResult.Success)?.result
            val f = fileOf(m?.content)
            if (f != null) Tdl.client.deleteFile(fileId = f.id)
            Library.markDownloaded(t.key, false)
        }
        Library.saveDownloaded()
    }

    fun isUnmetered(ctx: Context): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}

class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("downloads", "Downloads", NotificationManager.IMPORTANCE_LOW))
        val total = Downloads.total.value
        val b = NotificationCompat.Builder(this, "downloads")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading for offline")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (total > 0) b.setProgress(total, Downloads.done.value, false)
        return b.build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(42, notification("Starting"))
        if (job?.isActive != true) {
            job = scope.launch {
                Tdl.start(applicationContext)
                val nm = getSystemService(NotificationManager::class.java)
                while (true) {
                    val next = Downloads.pending.value.firstOrNull() ?: break
                    Downloads.pending.update { it.drop(1) }
                    if (Settings.wifiOnly.value) {
                        while (!Downloads.isUnmetered(applicationContext)) {
                            Downloads.waitingForWifi.value = true
                            nm.notify(42, notification("Waiting for Wi-Fi"))
                            delay(10_000)
                            if (Downloads.pending.value.isEmpty() && Downloads.total.value == 0) break
                        }
                        Downloads.waitingForWifi.value = false
                    }
                    Downloads.active.value = next
                    nm.notify(42, notification("${Downloads.done.value + 1}/${Downloads.total.value}  ${next.title}"))
                    val path = downloadTrackFile(next, priority = 16)
                    if (path != null) Tagger.read(path, next.key)
                    Downloads.active.value = null
                    Downloads.done.value += 1
                }
                Library.saveDownloaded()
                Library.saveTracks()
                Downloads.reset()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.coroutineContext[Job]?.cancel()
        super.onDestroy()
    }
}
