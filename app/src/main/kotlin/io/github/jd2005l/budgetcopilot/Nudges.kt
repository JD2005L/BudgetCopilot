package io.github.jd2005l.budgetcopilot

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.compose.ui.graphics.toArgb
import io.github.jd2005l.budgetcopilot.bank.About
import io.github.jd2005l.budgetcopilot.bank.Reminder
import io.github.jd2005l.budgetcopilot.ui.Colours
import java.time.Duration
import java.time.LocalDateTime

/** How long to hold a notification at [now]: none are shown between 9 at night and 8 in the morning. */
fun quietFor(now: LocalDateTime): Duration {
    val morning = when {
        now.hour < 8 -> now.toLocalDate().atTime(8, 0)
        now.hour >= 21 -> now.toLocalDate().plusDays(1).atTime(8, 0)
        else -> return Duration.ZERO
    }
    return Duration.between(now, morning)
}

/** Notifications: few, quiet, and each opens exactly one thing. */
object Nudges {
    private const val UPDATES = "updates"
    private const val UPDATE_ID = 1
    private const val BANK = "bank"
    private const val BANK_ID = 2
    private const val REMINDERS = "reminders"
    private const val REMINDER_ID = 3

    fun createChannels(ctx: Context) {
        val channels = ctx.getSystemService(NotificationManager::class.java)
        channels.createNotificationChannel(
            NotificationChannel(BANK, "Bank alerts read", NotificationManager.IMPORTANCE_LOW).apply {
                description = "When the app has read a new alert from your bank"
            },
        )
        channels.createNotificationChannel(
            NotificationChannel(REMINDERS, "Reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Bills, cards, payday and your week. One a day at most."
                setSound(null, null)
            },
        )
        channels.createNotificationChannel(
            NotificationChannel(UPDATES, "App updates", NotificationManager.IMPORTANCE_LOW).apply {
                description = "When a new version is ready for you to look at"
            },
        )
    }

    fun allowed(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun updateReady(ctx: Context, version: String) =
        show(ctx, "An update is ready", "See what changed in $version, then decide.", OPEN_UPDATE)

    /** No amount or shop: this can show on a locked screen. */
    fun alertRead(ctx: Context, counts: Boolean) =
        show(ctx, if (counts) "A purchase came off your number" else "A bank alert was read", if (counts) "Tap to see it, or to say it isn't one." else "Tap to see it.", OPEN_BANK, BANK, BANK_ID)

    /** No amount or name here either. */
    fun remind(ctx: Context, r: Reminder) = when (r.about) {
        About.PAYDAY -> show(ctx, "It's payday", "Tap to bring it in and see your new number.", OPEN_IMPORT, REMINDERS, REMINDER_ID)
        About.BILL -> show(ctx, "A bill is coming up", if (r.covered) "Your number already leaves room for it. Tap to see it." else "Tap to see it.", OPEN_BILLS, REMINDERS, REMINDER_ID)
        About.CARD -> show(ctx, "A card payment is coming up", "Tap to see when it's due.", OPEN_BILLS, REMINDERS, REMINDER_ID)
        About.UNUSED -> show(ctx, "Something you don't use renews soon", "Tap to see it, while there's time to cancel.", OPEN_RENEWS, REMINDERS, REMINDER_ID)
        About.EVENT -> show(ctx, "A day you're saving for is close", "It's within two weeks. Tap to see it.", OPEN_GOALS, REMINDERS, REMINDER_ID)
        About.ROOM -> show(ctx, "A new year for your TFSA", if (r.covered) "Its new room was added by itself. Tap to see how much." else "Tap to see your room.", OPEN_GOALS, REMINDERS, REMINDER_ID)
        About.WEEK -> show(ctx, "Your week, in two minutes", "How it went and what's coming.", OPEN_WEEK, REMINDERS, REMINDER_ID)
        About.NEWER -> show(ctx, "Your number could be newer", "Tap to bring in the latest transactions.", OPEN_IMPORT, REMINDERS, REMINDER_ID)
    }

    fun updated(ctx: Context) =
        show(ctx, "BudgetCopilot is up to date", "Version ${BuildConfig.VERSION_NAME} is in. Tap to open.", null)

    private fun show(ctx: Context, title: String, text: String, open: String?, channel: String = UPDATES, id: Int = UPDATE_ID) {
        if (!allowed(ctx)) return
        val tap = PendingIntent.getActivity(
            ctx,
            id,
            Intent(ctx, MainActivity::class.java).putExtra(EXTRA_OPEN, open),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val note = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_note)
            .setColor(Colours.of(App.instance.prefs.colours).day.main.fill.toArgb())
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(ctx).notify(id, note)
    }

    const val EXTRA_OPEN = "open"
    const val OPEN_UPDATE = "update"
    const val OPEN_BANK = "bank"
    const val OPEN_BILLS = "bills"
    const val OPEN_IMPORT = "import"
    const val OPEN_RENEWS = "renews"
    const val OPEN_GOALS = "goals"
    const val OPEN_WEEK = "week"
}
