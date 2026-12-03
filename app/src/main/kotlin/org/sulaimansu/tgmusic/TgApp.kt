package org.sulaimansu.tgmusic

import android.app.Application

class TgApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Settings.init(this)
        Library.init(this)
        Tdl.start(this)
    }
}
