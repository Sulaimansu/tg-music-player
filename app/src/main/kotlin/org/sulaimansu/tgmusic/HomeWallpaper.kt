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

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            // render at 75% of the screen: lighter on the GPU, the system scales it up to the screen
            val dm = resources.displayMetrics
            surfaceHolder.setFixedSize(((dm.widthPixels * SCALE).toInt() and 1.inv()).coerceAtLeast(2), ((dm.heightPixels * SCALE).toInt() and 1.inv()).coerceAtLeast(2))
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceW = width; surfaceH = height; surfaceOk = true
            teardown()
            if (visible) build()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceOk = false
            teardown()
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            if (v) { if (surfaceOk && pres == null) build() } else teardown() // nothing runs while the wallpaper is hidden
        }

        override fun onDestroy() {
            teardown()
            super.onDestroy()
        }

        private fun build() {
            if (surfaceW < 2 || surfaceH < 2) return
            try {
                val dm = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
                val dpi = (resources.displayMetrics.densityDpi * SCALE).toInt().coerceAtLeast(60)
                val flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                val d = dm.createVirtualDisplay("RythmGramHome", surfaceW, surfaceH, dpi, surfaceHolder.surface, flags)
                    ?: throw IllegalStateException("createVirtualDisplay returned null")
                vd = d
                val p = HomePresentation(this@HomeWallpaperService, d.display, AppVm.get(application))
                pres = p
                p.show()
                Log.i("HomeWallpaper", "started ${surfaceW}x$surfaceH dpi=$dpi")
            } catch (e: Throwable) {
                Log.e("HomeWallpaper", "start failed", e)
                lastError = "${e.javaClass.simpleName}: ${e.message}"
                teardown()
            }
        }

        private fun teardown() {
            runCatching { pres?.dismiss() }
            pres = null
            runCatching { vd?.release() }
            vd = null
        }
    }

    companion object {
        private const val SCALE = 0.75f
        /** Last reason the wallpaper failed to start (kept for diagnostics). */
        @Volatile var lastError: String? = null
    }
}

/** A window on the virtual display hosting the Compose Home, with the lifecycle owners Compose needs outside an Activity. */
private class HomePresentation(ctx: Context, display: Display, private val vm: AppViewModel) :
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
        val cv = ComposeView(context)
        setContentView(cv)
        val decor = window!!.decorView
        decor.setViewTreeLifecycleOwner(this)
        decor.setViewTreeSavedStateRegistryOwner(this)
        decor.setViewTreeViewModelStoreOwner(this)
        cv.setContent {
            TgTheme { WallpaperHome(vm) }
        }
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
