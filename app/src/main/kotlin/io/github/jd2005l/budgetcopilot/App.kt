package io.github.jd2005l.budgetcopilot

import android.app.Application
import io.github.jd2005l.budgetcopilot.update.Updates

class App : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var updates: Updates
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        updates = Updates(this, prefs)
        Nudges.createChannels(this)
        updates.scheduleDailyLook()
    }

    companion object {
        lateinit var instance: App
            private set
    }
}
