package com.em87.weirdclock

import android.app.Application

/**
 * The process, before any screen, widget or alarm of it: the one place
 * that is there whichever of them it was started for, and so the place to
 * begin listening for what might end it — see [LastFall].
 */
class WeirdClockApp : Application() {

    override fun onCreate() {
        super.onCreate()
        LastFall.listen(this)
    }
}
