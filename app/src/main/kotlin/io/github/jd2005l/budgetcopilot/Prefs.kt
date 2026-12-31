package io.github.jd2005l.budgetcopilot

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import io.github.jd2005l.budgetcopilot.bank.About

/**
 * Settings and where each guide was left. Nothing about money and no secrets are ever kept here:
 * this is a plain file inside the app's private storage.
 */
class Prefs(ctx: Context) {
    private val file: SharedPreferences = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private inner class Flag(private val key: String, default: Boolean) {
        private var state by mutableStateOf(file.getBoolean(key, default))
        operator fun getValue(owner: Any?, property: Any?) = state
        operator fun setValue(owner: Any?, property: Any?, value: Boolean) {
            state = value
            file.edit { putBoolean(key, value) }
        }
    }

    private inner class Text(private val key: String) {
        private var state by mutableStateOf(file.getString(key, null))
        operator fun getValue(owner: Any?, property: Any?) = state
        operator fun setValue(owner: Any?, property: Any?, value: String?) {
            state = value
            file.edit { putString(key, value) }
        }
    }

    /** Ask for a fingerprint, face or the phone's PIN before showing anything. */
    var lock by Flag("lock", false)

    /** Made-up numbers instead of real ones. */
    var demo by Flag("demo", false)
    var motion by Flag("motion", true)
    var lookForUpdates by Flag("look_for_updates", true)
    var welcomed by Flag("welcomed", false)

    var remindPayday by Flag("remind_payday", true)
    var remindBills by Flag("remind_bills", true)
    var remindNewer by Flag("remind_newer", true)

    var remindCards by Flag("remind_cards", true)
    var remindUnused by Flag("remind_unused", true)
    var remindEvents by Flag("remind_events", true)
    var remindRoom by Flag("remind_room", true)
    var remindWeek by Flag("remind_week", true)

    /** With the lock on, the widget keeps the number to itself unless this is on too. */
    var widgetShows by Flag("widget_shows", false)

    fun reminders(): Set<About> = setOfNotNull(
        About.CARD.takeIf { remindCards }, About.UNUSED.takeIf { remindUnused }, About.WEEK.takeIf { remindWeek }, About.EVENT.takeIf { remindEvents }, About.ROOM.takeIf { remindRoom },
        About.PAYDAY.takeIf { remindPayday }, About.BILL.takeIf { remindBills }, About.NEWER.takeIf { remindNewer },
    )

    /** The chosen set of colours, by name. See [io.github.jd2005l.budgetcopilot.ui.Colours]. */
    var colours by Text("colours")

    /** Light, dark or like the phone. See [io.github.jd2005l.budgetcopilot.ui.Shade]. */
    var shade by Text("shade")

    /** The guide that was left partway, as "guide/step". */
    var openGuide by Text("open_guide")

    /** See [io.github.jd2005l.budgetcopilot.update.LaterRule]. */
    var updateLater by Text("update_later")

    /** The newest version there was already a notification for. */
    var updateNudged by Text("update_nudged")

    /** Yearly TFSA limits announced after this version was made, and the day it last looked for one. */
    var tfsaLimits by Text("tfsa_limits")
    var limitsLooked by Text("limits_looked")

    /** Where the trip through the bank's site is, and since when. See [io.github.jd2005l.budgetcopilot.bank.Visit]. */
    var visitStep by Text("visit_step")
    var visitAt: Long
        get() = file.getLong("visit_at", 0)
        set(value) = file.edit { putLong("visit_at", value) }
}
