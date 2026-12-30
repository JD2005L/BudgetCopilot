package io.github.jd2005l.budgetcopilot

import android.app.Application
import io.github.jd2005l.budgetcopilot.ai.Chat
import io.github.jd2005l.budgetcopilot.ai.ChatGpt
import io.github.jd2005l.budgetcopilot.ai.Reviews
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.ui.Colours
import io.github.jd2005l.budgetcopilot.update.Updates

class App : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var updates: Updates
        private set

    val money by lazy { Money(this) }
    val chatGpt by lazy { ChatGpt(this) { Colours.of(prefs.colours) } }
    val chat by lazy { Chat(this, chatGpt) }
    val reviews by lazy { Reviews(chatGpt) }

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
