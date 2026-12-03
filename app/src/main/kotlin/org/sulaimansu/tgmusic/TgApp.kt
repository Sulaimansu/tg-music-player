package org.sulaimansu.tgmusic

import android.app.Application

class TgApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Tdl.start(this)
    }
}
