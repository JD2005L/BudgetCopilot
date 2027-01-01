package io.github.jd2005l.budgetcopilot.bank

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.jd2005l.budgetcopilot.App
import io.github.jd2005l.budgetcopilot.Nudges
import io.github.jd2005l.budgetcopilot.NumberWidget
import io.github.jd2005l.budgetcopilot.money.hide
import io.github.jd2005l.budgetcopilot.money.readAlert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val BANK_APP = "com.scotiabank.banking"
private const val KEEP = 100

/**
 * Reads the bank app's own alerts. Android shows every notification to a service like this one, so
 * the first thing it does is drop all that aren't from the bank's app, unread.
 */
class BankAlerts : NotificationListenerService() {
    override fun onNotificationPosted(note: StatusBarNotification) {
        if (note.packageName != BANK_APP) return
        if (note.isOngoing || note.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val x = note.notification.extras
        val title = x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        // Without an amount it isn't a purchase, and could be a sign-in code. Then only the shape of it is kept.
        val alert = if (readAlert("$title. $text").amount != null) Alert(note.postTime, title, text) else Alert(note.postTime, hide(title), hide(text))
        val app = App.instance
        // The bank's app may post the same alert again when it changes how it looks.
        if (app.money.data.alerts.any { it.title == alert.title && it.text == alert.text && alert.at - it.at in 0..10 * 60_000L }) return
        app.money.change { it.copy(alerts = (listOf(alert) + it.alerts).take(KEEP)) }
        Nudges.alertRead(app, alert.tap() != null && app.money.data.plan.ready)
        NumberWidget.refresh(app)
    }
}

/** Android's own switches: where they stand, and coming back by itself once one is changed. */
object PhoneSetting {
    private fun service(ctx: Context) = ComponentName(ctx, BankAlerts::class.java)

    fun alertsAllowed(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(service(ctx))

    /**
     * The setting someone was just sent to. Android won't tell an app whether it refused the switch or
     * lifted that, so coming back from the page counts as having done it.
     */
    private var sentTo: String? = null

    fun sentTo(step: String) {
        sentTo = step
    }

    fun backFrom(step: String) = (sentTo == step).also { if (it) sentTo = null }

    fun openAlerts(from: Activity) = from.startActivity(
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, service(from).flattenToString()),
    )

    fun openAppInfo(from: Activity) = from.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${from.packageName}")),
    )

    private val scope = CoroutineScope(Dispatchers.Main)
    private var watch: Job? = null

    /** While a phone setting this app opened is on screen, comes back as soon as [done]. */
    fun comeBackWhen(ctx: Context, done: () -> Boolean) {
        val app = ctx.applicationContext
        watch?.cancel()
        watch = scope.launch {
            repeat(400) {
                delay(300)
                if (done()) {
                    delay(600)
                    Visit.front(app)
                    return@launch
                }
            }
        }
    }

    fun stopWatching() {
        watch?.cancel()
    }
}
