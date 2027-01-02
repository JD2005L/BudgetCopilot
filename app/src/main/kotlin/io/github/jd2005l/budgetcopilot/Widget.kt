package io.github.jd2005l.budgetcopilot

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.jd2005l.budgetcopilot.bank.About
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.standing
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.ui.Colours
import io.github.jd2005l.budgetcopilot.ui.Palette
import io.github.jd2005l.budgetcopilot.ui.Shade
import io.github.jd2005l.budgetcopilot.ui.near
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the widget says: a small line, the big one, and one under it. */
data class WidgetWords(val top: String, val big: String, val under: String, /** What is waiting, as the reminder in the notifications says it. No amount and no name. */ val todo: About? = null)

private val day = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)

/** It has to fit on one line of a small widget. */
private val short = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)

/** Made-up numbers never show here: outside the app nothing would say that they are made up. */
fun widgetWords(data: MoneyData, today: LocalDate, hidden: Boolean, wanted: Set<About> = emptySet()): WidgetWords {
    val o = if (data.plan.ready && data.hasEntries) data.figures(today).outlook else null
    val todo = if (o == null) null else data.standing(today, wanted).firstOrNull()?.about ?: About.NEWER.takeIf { it in wanted && o.knownTo < today.minusDays(5) }
    return when {
        o == null -> WidgetWords("BudgetCopilot", "Tap", "to set up your number")
        hidden -> WidgetWords("BudgetCopilot", "Tap", "to see your number", todo)
        o.knownTo < today.minusDays(5) -> WidgetWords("You can spend", o.perDay.asDollars(), "a day, as of ${o.knownTo.format(day)}", todo)
        else -> WidgetWords("You can spend", o.perDay.asDollars(), if (o.spentToday > Cents.ZERO) "a day, about ${o.leftToday.asDollars()} left today" else "a day" + (o.payday?.day?.takeIf { it > today }?.let { " until " + if (it < today.plusDays(7)) it.near(today) else it.format(short) } ?: ""), todo)
    }
}

/** The daily number on the home screen. */
class NumberWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, manager: AppWidgetManager, ids: IntArray) = manager.updateAppWidget(ids, views(ctx))

    companion object {
        private fun name(ctx: Context) = ComponentName(ctx, NumberWidget::class.java)

        fun isThere(ctx: Context) = AppWidgetManager.getInstance(ctx).getAppWidgetIds(name(ctx)).isNotEmpty()

        fun canAdd(ctx: Context) = AppWidgetManager.getInstance(ctx).isRequestPinAppWidgetSupported

        /** Android shows it as it will look and asks where it goes. */
        fun add(ctx: Context) = AppWidgetManager.getInstance(ctx).requestPinAppWidget(name(ctx), Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, views(ctx)) }, null)

        /** After anything it shows has changed. */
        fun refresh(ctx: Context) {
            if (isThere(ctx)) AppWidgetManager.getInstance(ctx).updateAppWidget(name(ctx), views(ctx))
        }

        private fun views(ctx: Context): RemoteViews {
            val app = App.instance
            val words = widgetWords(app.money.data, LocalDate.now(), app.prefs.lock && !app.prefs.widgetShows, app.prefs.reminders())
            val set = Colours.of(app.prefs.colours)
            val shade = Shade.of(app.prefs.shade)
            // The home screen has its own light and dark, so both are handed over unless one was chosen.
            val light = if (shade == Shade.DARK) set.night else set.day
            val dark = if (shade == Shade.LIGHT) set.day else set.night
            fun pick(p: Palette, what: (Palette) -> Color) = what(p).toArgb()
            return RemoteViews(ctx.packageName, R.layout.widget).apply {
                setColorStateList(R.id.widget, "setBackgroundTintList", ColorStateList.valueOf(pick(light) { it.main.fill }), ColorStateList.valueOf(pick(dark) { it.main.fill }))
                for ((id, text) in listOf(R.id.widget_top to words.top, R.id.widget_big to words.big, R.id.widget_under to words.under)) {
                    setTextViewText(id, text)
                    setColorInt(id, "setTextColor", pick(light) { it.main.on }, pick(dark) { it.main.on })
                }
                setContentDescription(R.id.widget, "${words.top} ${words.big} ${words.under}")
                setViewVisibility(R.id.widget_todo, if (words.todo == null) View.GONE else View.VISIBLE)
                words.todo?.let { about ->
                    setTextViewText(R.id.widget_todo, about.brief)
                    setColorStateList(R.id.widget_todo, "setBackgroundTintList", ColorStateList.valueOf(pick(light) { it.press.fill }), ColorStateList.valueOf(pick(dark) { it.press.fill }))
                    setColorInt(R.id.widget_todo, "setTextColor", pick(light) { it.press.on }, pick(dark) { it.press.on })
                    setOnClickPendingIntent(R.id.widget_todo, PendingIntent.getActivity(ctx, 8, Intent(ctx, MainActivity::class.java).putExtra(Nudges.EXTRA_OPEN, about.opens), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                }
                setOnClickPendingIntent(R.id.widget, PendingIntent.getActivity(ctx, 9, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
        }
    }
}
