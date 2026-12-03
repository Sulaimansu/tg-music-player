package org.sulaimansu.tgmusic

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val version: String, val url: String, val notes: String, val size: Long)

/** Checks the GitHub releases of this project and installs a newer APK. */
object Updates {
    private const val API = "https://api.github.com/repos/Sulaimansu/tg-music-player/releases/latest"
    val available = MutableStateFlow<UpdateInfo?>(null)
    val status = MutableStateFlow<String?>(null)
    val progress = MutableStateFlow<Float?>(null)

    private fun parts(v: String) = v.trim().removePrefix("v").split(".").map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }

    fun isNewer(remote: String, local: String): Boolean {
        val a = parts(remote); val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    suspend fun check() {
        status.value = "Checking..."
        withContext(Dispatchers.IO) {
            try {
                val c = URL(API).openConnection() as HttpURLConnection
                c.setRequestProperty("Accept", "application/vnd.github+json")
                c.connectTimeout = 15000; c.readTimeout = 15000
                if (c.responseCode != 200) { status.value = "Update check failed (${c.responseCode})"; return@withContext }
                val o = JSONObject(c.inputStream.bufferedReader().readText())
                val tag = o.getString("tag_name")
                val assets = o.getJSONArray("assets")
                var url = ""; var size = 0L
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.getString("name").endsWith(".apk")) { url = a.getString("browser_download_url"); size = a.optLong("size"); break }
                }
                if (url.isNotEmpty() && isNewer(tag, BuildConfig.VERSION_NAME)) {
                    available.value = UpdateInfo(tag.removePrefix("v"), url, o.optString("body"), size)
                    status.value = "Version ${tag.removePrefix("v")} is available"
                } else {
                    available.value = null
                    status.value = "You are up to date (${BuildConfig.VERSION_NAME})"
                }
            } catch (e: Exception) {
                status.value = "Update check failed: ${e.message}"
            }
        }
    }

    suspend fun downloadAndInstall(ctx: Context) {
        val info = available.value ?: return
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            status.value = "Allow installs from this app, then tap Update again"
            ctx.startActivity(
                Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        val file = withContext(Dispatchers.IO) {
            try {
                val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
                val out = File(dir, "RythmGram.apk")
                val c = URL(info.url).openConnection() as HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 30000
                val len = c.contentLengthLong.takeIf { it > 0 } ?: info.size
                c.inputStream.use { ins ->
                    out.outputStream().use { os ->
                        val buf = ByteArray(64 * 1024); var done = 0L
                        while (true) {
                            val n = ins.read(buf); if (n < 0) break
                            os.write(buf, 0, n); done += n
                            if (len > 0) progress.value = done.toFloat() / len
                        }
                    }
                }
                out
            } catch (e: Exception) {
                status.value = "Download failed: ${e.message}"
                null
            }
        }
        progress.value = null
        if (file == null) return
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
