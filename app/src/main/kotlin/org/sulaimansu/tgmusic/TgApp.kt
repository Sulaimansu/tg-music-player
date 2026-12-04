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
