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
        // What has been learnt of home is wanted before the first screen is
        // up, and opening it takes the security chip its time: see
        // [Residence.warm].
        if (Castle.kept(this)) Residence.warm(this)
    }
}
