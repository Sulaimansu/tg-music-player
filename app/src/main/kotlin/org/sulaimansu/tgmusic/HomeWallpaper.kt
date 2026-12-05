package org.sulaimansu.tgmusic

import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Bundle
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.Display
import android.view.SurfaceHolder
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** Diagnostics for the wallpaper: a small log file the app can show, and the render level (3 = full Home, 2 = Compose text, 1 = plain View). */
object WLog {
    private var app: Context? = null
    private val sdf = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US)
    fun init(c: Context) { app = c.applicationContext }
    private fun file() = app?.let { java.io.File(it.filesDir, "wallpaper.log") }
    private fun prefs() = app?.getSharedPreferences("wp", Context.MODE_PRIVATE)
    @Synchronized fun i(msg: String) {
        Log.i("HomeWallpaper", msg)
        runCatching {
            val f = file() ?: return
            if (f.length() > 60_000) f.writeText(f.readText().takeLast(20_000))
            f.appendText(sdf.format(java.util.Date()) + " " + msg + "\n")
        }
    }
    fun e(msg: String, t: Throwable) = i(msg + ": " + Log.getStackTraceString(t).take(2500))
    fun read(): String = runCatching { file()?.takeIf { it.exists() }?.readText()?.takeLast(6000) }.getOrNull().orEmpty().ifBlank { "(empty)" }
    fun clear() { runCatching { file()?.delete() } }
    var level: Int
        get() = prefs()?.getInt("level", 3) ?: 3
        set(v) { prefs()?.edit()?.putInt("level", v.coerceIn(1, 3))?.commit() }
    /** Wallpaper frame rate cap: 60, 30 or 15. */
    var fps: Int
        get() = prefs()?.getInt("fps", 30) ?: 30
        set(v) { prefs()?.edit()?.putInt("fps", v)?.commit() }
    /** Stop rendering while the phone is locked (and always while the screen is off). */
    var pauseLocked: Boolean
        get() = prefs()?.getBoolean("pauselock", true) ?: true
        set(v) { prefs()?.edit()?.putBoolean("pauselock", v)?.commit() }
    var active: Boolean
        get() = prefs()?.getBoolean("active", false) ?: false
        set(v) { prefs()?.edit()?.putBoolean("active", v)?.commit() }
    private var hooked = false
    /** A crash while the wallpaper was running is recorded, and the next start uses a simpler level. */
    fun hook() {
        if (hooked) return
        hooked = true
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, ex ->
            runCatching {
                e("CRASH on ${th.name} (level ${level}, wallpaper active=$active)", ex)
                if (active) { val l = level; level = if (l > 1) l - 1 else 1; active = false; i("next start uses level $level") }
            }
            prev?.uncaughtException(th, ex)
        }
    }
}

/**
 * Live wallpaper (experiment). The app renders its own Compose Home in a Presentation on an app-owned VirtualDisplay
 * whose output Surface is the wallpaper engine's surface, so the system composes Home straight into the wallpaper.
 * The engine is a dumb receiver; nothing here draws. Home runs in "wallpaper mode": no buttons, no touch.
 */
class HomeWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = HomeEngine()

    private inner class HomeEngine : Engine() {
        private var vd: VirtualDisplay? = null
        private var pres: HomePresentation? = null
        private var surfaceW = 0
        private var surfaceH = 0
        private var visible = false
        private var surfaceOk = false
        private val screenReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context?, i: android.content.Intent?) {
                WLog.i("broadcast ${i?.action}")
                update()
            }
        }

        private fun screenOn() = (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive
        private fun locked() = (getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isKeyguardLocked

        /** Render only while visible, the screen is on and (if the setting is on) the phone is unlocked. The preview always renders. */
        private fun update() {
            val want = visible && surfaceOk && (isPreview || (screenOn() && !(WLog.pauseLocked && locked())))
            if (want && pres == null) build()
            else if (!want && (pres != null || vd != null)) { WLog.i("paused (visible=$visible screenOn=${screenOn()} locked=${locked()})"); teardown() }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            WLog.init(applicationContext); WLog.hook()
            WLog.i("engine created (level ${WLog.level}, preview=$isPreview, fps cap ${WLog.fps}, pause when locked ${WLog.pauseLocked})")
            val f = android.content.IntentFilter().apply {
                addAction(android.content.Intent.ACTION_SCREEN_OFF); addAction(android.content.Intent.ACTION_SCREEN_ON); addAction(android.content.Intent.ACTION_USER_PRESENT)
            }
            runCatching { registerReceiver(screenReceiver, f) }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceW = width; surfaceH = height; surfaceOk = true
            WLog.i("surface changed ${width}x$height format=$format visible=$visible")
            teardown()
            update()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            WLog.i("surface destroyed")
            surfaceOk = false
            teardown()
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            WLog.i("visibility $v")
            update() // nothing runs while the wallpaper is hidden, the screen is off, or the phone is locked
        }

        override fun onDestroy() {
            runCatching { unregisterReceiver(screenReceiver) }
            teardown()
            super.onDestroy()
        }

        private fun build() {
            if (surfaceW < 2 || surfaceH < 2) return
            val level = WLog.level
            try {
                val dm = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
                val dpi = resources.displayMetrics.densityDpi
                val surface = surfaceHolder.surface
                WLog.i("build level $level ${surfaceW}x$surfaceH dpi=$dpi surfaceValid=${surface?.isValid}")
                val base = DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                val d = dm.createVirtualDisplay("RythmGramHome", surfaceW, surfaceH, dpi, surface, base)
                    ?: throw IllegalStateException("createVirtualDisplay returned null")
                vd = d
                WLog.i("virtual display created: id=${d.display.displayId} state=${d.display.state} flags=${d.display.flags}")
                WLog.active = true
                val p = HomePresentation(this@HomeWallpaperService, d.display, AppVm.get(application), level, WLog.fps)
                pres = p
                p.show()
                WLog.i("presentation shown (level $level)")
            } catch (e: Throwable) {
                WLog.e("start failed at level $level", e)
                lastError = "${e.javaClass.simpleName}: ${e.message}"
                WLog.active = false
                teardown()
            }
        }

        private fun teardown() {
            if (pres != null || vd != null) WLog.i("teardown")
            WLog.active = false
            runCatching { pres?.dismiss() }
            pres = null
            runCatching { vd?.release() }
            vd = null
        }
    }

    companion object {
                /** Last reason the wallpaper failed to start (kept for diagnostics). */
        @Volatile var lastError: String? = null
    }
}

/** A window on the virtual display hosting the Compose Home, with the lifecycle owners Compose needs outside an Activity. */
private class HomePresentation(ctx: Context, display: Display, private val vm: AppViewModel, private val level: Int, private val fps: Int) :
    Presentation(ctx, display), LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        saved.performAttach()
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
        window?.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
        if (level <= 1) {
            // no Compose at all: tells whether the virtual display itself reaches the wallpaper surface
            val tv = android.widget.TextView(context).apply {
                text = "RythmGram wallpaper test, level 1\nThe virtual display works."
                textSize = 24f; gravity = android.view.Gravity.CENTER
                setTextColor(android.graphics.Color.WHITE); setBackgroundColor(0xFF203060.toInt())
            }
            setContentView(tv)
            WLog.i("level 1 view set")
            return
        }
        val cv = ComposeView(context)
        setContentView(cv)
        val decor = window!!.decorView
        decor.setViewTreeLifecycleOwner(this)
        decor.setViewTreeSavedStateRegistryOwner(this)
        decor.setViewTreeViewModelStoreOwner(this)
        cv.setContent {
            androidx.compose.runtime.LaunchedEffect(Unit) { WLog.i("composition running (level $level)") }
            if (level == 2) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF204060)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    androidx.compose.material3.Text("RythmGram wallpaper test, level 2\nCompose works.", color = androidx.compose.ui.graphics.Color.White)
                }
            } else TgTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalWallpaperMode provides true,
                    LocalFrameCapMs provides (when (fps) { 15 -> 66L; 30 -> 33L; else -> 0L }),
                ) { WallpaperHome(vm) }
            }
        }
        WLog.i("compose view set (level $level)")
    }

    override fun onStart() {
        super.onStart()
        registry.currentState = Lifecycle.State.RESUMED
    }

    override fun onStop() {
        registry.currentState = Lifecycle.State.DESTROYED
        store.clear()
        super.onStop()
    }
}

@androidx.compose.runtime.Composable
private fun WallpaperHome(vm: AppViewModel) {
    val np by vm.nowPlaying.collectAsState()
    HomeScreen(vm, np, true, { }, { }, wallpaper = true)
}
