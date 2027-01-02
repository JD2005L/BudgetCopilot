package io.github.jd2005l.budgetcopilot

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import io.github.jd2005l.budgetcopilot.backup.Backup
import io.github.jd2005l.budgetcopilot.bank.About

/**
 * Settings and where each guide was left. Nothing about money and no secrets are ever kept here:
 * this is a plain file inside the app's private storage.
 */
class Prefs(ctx: Context) {
    private val file: SharedPreferences = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Told when something changed that a backup holds. */
    var onChange: () -> Unit = {}

    private inner class Flag(private val key: String, default: Boolean) {
        private var state by mutableStateOf(file.getBoolean(key, default))
        operator fun getValue(owner: Any?, property: Any?) = state
        operator fun setValue(owner: Any?, property: Any?, value: Boolean) {
            state = value
            file.edit { putBoolean(key, value) }
            if (key in SWITCHES) onChange()
        }
    }

    private inner class Text(private val key: String) {
        private var state by mutableStateOf(file.getString(key, null))
        operator fun getValue(owner: Any?, property: Any?) = state
        operator fun setValue(owner: Any?, property: Any?, value: String?) {
            state = value
            file.edit { putString(key, value) }
            if (key in CHOICES) onChange()
        }
    }

    /** Ask for a fingerprint, face or the phone's PIN before showing anything. */
    var lock by Flag("lock", false)

    /** Made-up numbers instead of real ones. */
    var demo by Flag("demo", false)
    var motion by Flag("motion", true)
    var lookForUpdates by Flag("look_for_updates", true)
    var welcomed by Flag("welcomed", false)

    /** The backup guide has opened by itself once. */
    var backupShown by Flag("backup_shown", false)

    /** After a restore: what was on before and hasn't been asked about yet. */
    var again by Text("again")

    /** Someone said they want no backup. Nothing else stops the app from asking. */
    var noBackup by Flag("no_backup", false)

    /** Their own ChatGPT may double-check. It only does while they are signed in. */
    var secondLook by Flag("second_look", false)

    var remindPayday by Flag("remind_payday", true)
    var remindBills by Flag("remind_bills", true)
    var remindNewer by Flag("remind_newer", true)

    var remindCards by Flag("remind_cards", true)
    var remindUnused by Flag("remind_unused", true)
    var remindEvents by Flag("remind_events", true)
    var remindRoom by Flag("remind_room", true)
    var remindWeek by Flag("remind_week", true)

    /** The hour of the day for reminders. */
    private var remindAt by Text("remind_at")
    var remindHour: Int
        get() = remindAt?.toIntOrNull()?.takeIf { it in REMIND_HOURS } ?: REMIND_HOURS.first()
        set(value) { remindAt = "$value" }

    val hourChosen get() = remindAt != null

    /** With the lock on, the widget keeps the number to itself unless this is on too. */
    var widgetShows by Flag("widget_shows", false)

    fun reminders(): Set<About> = setOfNotNull(
        About.CARD.takeIf { remindCards }, About.UNUSED.takeIf { remindUnused }, About.WEEK.takeIf { remindWeek }, About.EVENT.takeIf { remindEvents }, About.ROOM.takeIf { remindRoom },
        About.PAYDAY.takeIf { remindPayday }, About.BILL.takeIf { remindBills }, About.NEWER.takeIf { remindNewer },
    )

    /** For a backup: everything someone chose. */
    fun switches(): Map<String, Boolean> = SWITCHES.filter(file::contains).associateWith { file.getBoolean(it, true) }
    fun choices(): Map<String, String> = CHOICES.mapNotNull { k -> file.getString(k, null)?.let { k to it } }.toMap()

    /** [canLock]: a phone without a lock of its own can't lock the app either. */
    fun restore(b: Backup, canLock: Boolean) {
        b.switches["lock"]?.let { lock = it && canLock }
        b.switches["second_look"]?.let { secondLook = it }
        b.switches["widget_shows"]?.let { widgetShows = it }
        b.switches["motion"]?.let { motion = it }
        b.switches["look_for_updates"]?.let { lookForUpdates = it }
        b.switches["remind_payday"]?.let { remindPayday = it }
        b.switches["remind_bills"]?.let { remindBills = it }
        b.switches["remind_newer"]?.let { remindNewer = it }
        b.switches["remind_cards"]?.let { remindCards = it }
        b.switches["remind_unused"]?.let { remindUnused = it }
        b.switches["remind_events"]?.let { remindEvents = it }
        b.switches["remind_room"]?.let { remindRoom = it }
        b.switches["bank_desktop"]?.let { bankDesktop = it }
        b.switches["remind_week"]?.let { remindWeek = it }
        b.choices["colours"]?.let { colours = it }
        b.choices["shade"]?.let { shade = it }
        b.choices["remind_at"]?.let { remindAt = it }
        b.choices["bank_way"]?.let { bankWay = it }
        b.choices["privacy_report"]?.let { privacyReport = it }
        demo = false
        welcomed = true
        noBackup = false
        openGuide = null
    }

    companion object {
        /** The bank's page opens inside this app, which repeats the taps that were shown to it. Experimental. */
        const val REPEAT = "repeat"
        /** The bank's page opens in Chrome, where this app can't see or touch it. */
        const val CHROME = "chrome"

        /** None at night: see [quietFor]. */
        val REMIND_HOURS = listOf(9, 12, 17, 19)
        private val SWITCHES = listOf("lock", "second_look", "widget_shows", "motion", "look_for_updates", "remind_payday", "remind_bills", "remind_newer", "remind_cards", "remind_unused", "remind_events", "remind_room", "remind_week", "bank_desktop")
        private val CHOICES = listOf("colours", "shade", "remind_at", "privacy_report", "bank_way")
    }

    /** The chosen set of colours, by name. See [io.github.jd2005l.budgetcopilot.ui.Colours]. */
    var colours by Text("colours")

    /** Light, dark or like the phone. See [io.github.jd2005l.budgetcopilot.ui.Shade]. */
    var shade by Text("shade")

    /** The guide that was left partway, as "guide/step". */
    var openGuide by Text("open_guide")

    /** The last file that was handed to the app and opened. Android can hand over the same one again by itself. */
    var lastFile by Text("last_file")

    /** See [io.github.jd2005l.budgetcopilot.update.LaterRule]. */
    var updateLater by Text("update_later")

    /** The newest version there was already a notification for. */
    var updateNudged by Text("update_nudged")

    /** Yearly TFSA limits announced after this version was made, and the day it last looked for one. */
    var tfsaLimits by Text("tfsa_limits")
    var limitsLooked by Text("limits_looked")

    /** ChatGPT's last privacy report, about the public source only. */
    var privacyReport by Text("privacy_report")

    /** How transactions are fetched: [REPEAT], [CHROME], or null while nobody was asked. */
    var bankWay by Text("bank_way")
    val repeats get() = bankWay == REPEAT

    /** The bank's page inside this app shows itself as it would on a computer. */
    var bankDesktop by Flag("bank_desktop", false)

    /** Where the trip through the bank's site is, and since when. See [io.github.jd2005l.budgetcopilot.bank.Visit]. */
    var visitStep by Text("visit_step")
    var visitAt: Long
        get() = file.getLong("visit_at", 0)
        set(value) = file.edit { putLong("visit_at", value) }
}
