package org.sulaimansu.tgmusic

import android.app.Application

class TgApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Settings.init(this)
        Library.init(this)
        Online.init(this)
        runCatching { ListenLog.init(this) }
        runCatching { HomeStore.init(this) }
        runCatching { QueueStore.init(this) }
        Export.init(this)
        Tdl.start(this)
    }
}

/**
 * The one AppViewModel for the whole process, held by the Application instead of by an Activity: the Activity and
 * the live wallpaper share it (one player connection, one queue restore, one save loop). Main thread only.
 */
object AppVm {
    private val owner = object : androidx.lifecycle.ViewModelStoreOwner {
        override val viewModelStore = androidx.lifecycle.ViewModelStore()
    }

    fun get(app: android.app.Application): AppViewModel =
        androidx.lifecycle.ViewModelProvider(owner, androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app))[AppViewModel::class.java]
}
