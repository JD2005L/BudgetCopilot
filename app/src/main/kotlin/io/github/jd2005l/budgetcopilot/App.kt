package io.github.jd2005l.budgetcopilot

import android.app.Application
import io.github.jd2005l.budgetcopilot.ai.Chat
import io.github.jd2005l.budgetcopilot.ai.ChatGpt
import io.github.jd2005l.budgetcopilot.ai.Reviews
import io.github.jd2005l.budgetcopilot.ai.SecondLook
import io.github.jd2005l.budgetcopilot.backup.Backups
import io.github.jd2005l.budgetcopilot.backup.Had
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.Morning
import io.github.jd2005l.budgetcopilot.bank.PhoneSetting
import io.github.jd2005l.budgetcopilot.demo.Demo
import io.github.jd2005l.budgetcopilot.money.TfsaLimits
import io.github.jd2005l.budgetcopilot.ui.Colours
import io.github.jd2005l.budgetcopilot.update.Updates
import java.time.LocalDate

class App : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var updates: Updates
        private set

    val money: Money by lazy { Money(this) {
        NumberWidget.refresh(this)
        Nudges.clearDone(this)
        backups.changed()
    } }
    val backups: Backups by lazy { Backups(this, prefs, { money }, { chat }, ::had) }
    private var practice: Pair<LocalDate, Money>? = null

    /** What another phone would have to be asked for again. */
    private fun had(): Set<Had> = setOfNotNull(
        Had.CHATGPT.takeIf { chatGpt.signedIn }, Had.ALERTS.takeIf { PhoneSetting.alertsAllowed(this) },
        Had.NUDGES.takeIf { Nudges.allowed(this) }, Had.WIDGET.takeIf { NumberWidget.isThere(this) },
    )

    /** Made-up money, new each day so that its dates make sense. */
    fun practice(): Money {
        val today = LocalDate.now()
        practice?.let { (day, money) -> if (day == today) return money }
        return Money(Demo.data(today)).also { practice = today to it }
    }

    val chatGpt by lazy { ChatGpt(this) { Colours.of(prefs.colours) } }
    val chat by lazy { Chat(this, chatGpt) { backups.changed() } }
    val reviews by lazy { Reviews(chatGpt) }

    /** The same for the version that is already here. */
    val report by lazy { Reviews(chatGpt, prefs::privacyReport) }
    val second by lazy { SecondLook(chatGpt, prefs) { money } }

    /** Before the first screen is drawn. Made by a reminder at that same moment instead, the screen could not read them, and the app would stop. */
    fun ready() {
        listOf(money, chatGpt, chat, reviews, report, second, backups)
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        Notes.start(this)
        prefs = Prefs(this)
        prefs.tfsaLimits?.let(TfsaLimits::learn)
        updates = Updates(this, prefs)
        Nudges.createChannels(this)
        updates.scheduleDailyLook()
        Morning.plan(this)
        backups.daily()
        prefs.onChange = { backups.changed() }
    }

    companion object {
        lateinit var instance: App
            private set
    }
}
