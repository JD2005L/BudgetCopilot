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

    fun createChannels(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(UPDATES, "App updates", NotificationManager.IMPORTANCE_LOW).apply {
                description = "When a new version is ready for you to look at"
            },
        )
    }

    fun allowed(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun updateReady(ctx: Context, version: String) =
        show(ctx, "An update is ready", "See what changed in $version, then decide.", OPEN_UPDATE)

    fun updated(ctx: Context) =
        show(ctx, "BudgetCopilot is up to date", "Version ${BuildConfig.VERSION_NAME} is in. Tap to open.", null)

    private fun show(ctx: Context, title: String, text: String, open: String?) {
        if (!allowed(ctx)) return
        val tap = PendingIntent.getActivity(
            ctx,
            UPDATE_ID,
            Intent(ctx, MainActivity::class.java).putExtra(EXTRA_OPEN, open),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val note = NotificationCompat.Builder(ctx, UPDATES)
            .setSmallIcon(R.drawable.ic_note)
            .setColor(0xFF2B3FD9.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(ctx).notify(UPDATE_ID, note)
    }

    const val EXTRA_OPEN = "open"
    const val OPEN_UPDATE = "update"
}
