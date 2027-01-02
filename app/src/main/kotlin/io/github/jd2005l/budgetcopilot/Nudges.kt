package io.github.jd2005l.budgetcopilot

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.media.AudioAttributes
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.compose.ui.graphics.toArgb
import androidx.core.net.toUri
import io.github.jd2005l.budgetcopilot.bank.About
import io.github.jd2005l.budgetcopilot.bank.Reminder
import io.github.jd2005l.budgetcopilot.bank.settledFor
import io.github.jd2005l.budgetcopilot.bank.standing
import io.github.jd2005l.budgetcopilot.ui.Colours
import io.github.jd2005l.budgetcopilot.ui.Shade
import java.time.Duration
import java.time.LocalDate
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

    /** For the few that [stay][About.stays]. Their sound belongs to the channel, and can be changed in the phone's settings. */
    private const val WAITING = "waiting"
    private const val WAITING_ID = 4

    fun createChannels(ctx: Context) {
        val channels = ctx.getSystemService(NotificationManager::class.java)
        channels.createNotificationChannel(
            NotificationChannel(BANK, "Bank alerts read", NotificationManager.IMPORTANCE_LOW).apply {
                description = "When the app has read a new alert from your bank"
            },
        )
        channels.createNotificationChannel(
            NotificationChannel(REMINDERS, "Quiet reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A bill coming up, your week, a day you're saving for. No sound."
                setSound(null, null)
            },
        )
        channels.createNotificationChannel(
            NotificationChannel(WAITING, "Reminders that stay until they're done", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "A card payment, payday, and time for newer transactions. They have their own sound."
                setSound(
                    "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${ctx.packageName}/raw/${ctx.resources.getResourceEntryName(R.raw.chime)}".toUri(),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 60, 90, 60, 90, 160)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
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
    fun remind(ctx: Context, r: Reminder, quietly: Boolean = false) = when (r.about) {
        About.PAYDAY -> stay(ctx, r.about, r.key, "It's payday", "Bring it in, and see your new number.", "Bring it in", quietly)
        About.BILL -> show(ctx, "A bill is coming up", if (r.covered) "Your number already leaves room for it. Tap to see it." else "Tap to see it.", OPEN_BILLS, REMINDERS, REMINDER_ID)
        About.CARD -> stay(ctx, r.about, r.key, "A card payment is due", "See which one, and by when.", "See it", quietly)
        About.UNUSED -> show(ctx, "Something you don't use renews soon", "Tap to see it, while there's time to cancel.", OPEN_RENEWS, REMINDERS, REMINDER_ID)
        About.EVENT -> show(ctx, "A day you're saving for is close", "It's within two weeks. Tap to see it.", OPEN_GOALS, REMINDERS, REMINDER_ID)
        About.ROOM -> show(ctx, "A new year for your TFSA", if (r.covered) "Its new room was added by itself. Tap to see how much." else "Tap to see your room.", OPEN_GOALS, REMINDERS, REMINDER_ID)
        About.WEEK -> show(ctx, "Your week, in two minutes", "How it went and what's coming.", OPEN_WEEK, REMINDERS, REMINDER_ID)
        About.NEWER -> stay(ctx, r.about, r.key, "Time for newer transactions", "Your number is a few days behind. One tap opens your bank.", "Get them", quietly)
    }

    /** For someone who wants to know what to look out for. */
    fun example(ctx: Context) = stay(ctx, null, EXAMPLE, "This is what one looks like", "In your colours, with its own sound.", null, false)

    private fun stay(ctx: Context, about: About?, key: String, title: String, text: String, button: String?, quietly: Boolean) {
        if (!allowed(ctx)) return
        val code = 100 + 10 * (about?.ordinal ?: 9)
        val open = PendingIntent.getActivity(ctx, code, Intent(ctx, MainActivity::class.java).putExtra(EXTRA_OPEN, about?.opens), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun said(what: String, n: Int) =
            PendingIntent.getBroadcast(ctx, code + n, Intent(ctx, NudgeReceiver::class.java).setAction(what).putExtra(KEY, key), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val set = Colours.of(App.instance.prefs.colours)
        val shade = Shade.of(App.instance.prefs.shade)
        val light = (if (shade == Shade.DARK) set.night else set.day).main
        val dark = (if (shade == Shade.LIGHT) set.day else set.night).main
        fun look(layout: Int) = RemoteViews(ctx.packageName, layout).apply {
            setColorStateList(R.id.note, "setBackgroundTintList", ColorStateList.valueOf(light.fill.toArgb()), ColorStateList.valueOf(dark.fill.toArgb()))
            setTextViewText(R.id.note_title, title)
            setColorInt(R.id.note_title, "setTextColor", light.on.toArgb(), dark.on.toArgb())
            if (layout == R.layout.note_big) {
                setTextViewText(R.id.note_text, text)
                setColorInt(R.id.note_text, "setTextColor", light.on.toArgb(), dark.on.toArgb())
            }
        }
        val note = NotificationCompat.Builder(ctx, WAITING)
            .setSmallIcon(R.drawable.ic_note)
            .setColor(set.day.main.fill.toArgb())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(look(R.layout.note_small))
            .setCustomBigContentView(look(R.layout.note_big))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setOngoing(about != null)
            .setAutoCancel(about == null)
            .setSilent(quietly)
            .apply { if (about == null) setTimeoutAfter(60_000) }
            .apply {
                if (button != null) addAction(0, button, open)
                if (about == About.CARD) addAction(NotificationCompat.Action.Builder(0, "I paid it", said(DONE, 1)).setAuthenticationRequired(true).build())
                if (about != null) addAction(0, "Tomorrow", said(TOMORROW, 2))
            }
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(ctx).notify(key, WAITING_ID, note)
    }

    fun clear(ctx: Context, key: String) = NotificationManagerCompat.from(ctx).cancel(key, WAITING_ID)

    /** Takes away what has been done since, such as after newer transactions came in. */
    fun clearDone(ctx: Context) {
        val shown = ctx.getSystemService(NotificationManager::class.java).activeNotifications.filter { it.id == WAITING_ID }.mapNotNull { it.tag }
        if (shown.isEmpty()) return
        val still = App.instance.money.data.standing(LocalDate.now(), App.instance.prefs.reminders()).map { it.key }
        (shown - still.toSet() - EXAMPLE).forEach { clear(ctx, it) }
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

    private const val EXAMPLE = "example"
    const val KEY = "key"
    const val DONE = "done"
    const val TOMORROW = "tomorrow"
    const val EXTRA_OPEN = "open"
    const val OPEN_UPDATE = "update"
    const val OPEN_BANK = "bank"
    const val OPEN_BILLS = "bills"
    const val OPEN_IMPORT = "import"
    const val OPEN_RENEWS = "renews"
    const val OPEN_GOALS = "goals"
    const val OPEN_WEEK = "week"
}

/** The buttons on a reminder that don't open the app. Put off, it is back the next day. */
class NudgeReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val key = intent.getStringExtra(Nudges.KEY) ?: return
        if (intent.action == Nudges.DONE) App.instance.money.change { it.settledFor(key, LocalDate.now()) }
        Nudges.clear(ctx, key)
    }
}
