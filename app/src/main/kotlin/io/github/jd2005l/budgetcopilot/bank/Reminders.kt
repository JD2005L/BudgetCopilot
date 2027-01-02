package io.github.jd2005l.budgetcopilot.bank

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.jd2005l.budgetcopilot.App
import io.github.jd2005l.budgetcopilot.Nudges
import io.github.jd2005l.budgetcopilot.NumberWidget
import io.github.jd2005l.budgetcopilot.guide.weekIsDue
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Rhythm
import io.github.jd2005l.budgetcopilot.money.TfsaLimits
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * What a reminder can be about. Each can be turned off by itself. One that [stays] costs money or makes the number wrong when it is
 * missed: it looks and sounds different from every other app's, and it is there until it's done. [brief] is how the widget says it.
 */
enum class About(val opens: String, val stays: Boolean = false, val brief: String = "") {
    CARD(Nudges.OPEN_BILLS, true, "A card payment is due"),
    PAYDAY(Nudges.OPEN_IMPORT, true, "Payday: bring it in"),
    UNUSED(Nudges.OPEN_RENEWS), EVENT(Nudges.OPEN_GOALS), ROOM(Nudges.OPEN_GOALS), BILL(Nudges.OPEN_BILLS), WEEK(Nudges.OPEN_WEEK),
    NEWER(Nudges.OPEN_IMPORT, true, "Get newer transactions"),
}

/** One reminder. [key] keeps it from coming twice. */
data class Reminder(val about: About, val key: String, /** False when money is short: then nothing should say that it is taken care of. */ val covered: Boolean = true)

private const val STALE = 5L
private const val TRIES = 3
private val WORTH_IT = Cents.dollars(50)

private const val LATER = 14L

/** For the widget and the notifications: this long something keeps waiting after the day it was first said. */
private const val WAITS = 6L
private const val SETTLED = "settled "

/**
 * The one reminder worth giving today, if there is one. Never two on a day, never the same one twice,
 * and after three about newer transactions with no answer it asks less often.
 */
fun reminder(data: MoneyData, today: LocalDate, wanted: Set<About>): Reminder? {
    if (!data.plan.ready || !data.hasEntries) return null
    val now = today.toEpochDay()
    if (now in data.told.values) return null
    val o = data.figures(today).outlook ?: return null
    val card = data.cardsDue(today).map { "card ${it.id} ${it.on}" }.firstOrNull { it !in data.told }?.let { Reminder(About.CARD, it) }
    val unused = o.bills.firstOrNull { e ->
        data.plan.said[e.regular.key]?.unused == true && e.day in today.plusDays(1)..today.plusDays(5) && "unused ${e.regular.key} ${e.day}" !in data.told
    }?.let { Reminder(About.UNUSED, "unused ${it.regular.key} ${it.day}") }
    val event = data.goals.firstOrNull { g ->
        (g.sort == Sort.DAY || g.sort == Sort.EVENT) && g.by != null && g.by - now in 1..14 && "event ${g.id} ${g.by}" !in data.told
    }?.let { Reminder(About.EVENT, "event ${it.id} ${it.by}") }
    val room = data.goals.find { g -> g.isTfsa && g.tfsa?.room != null && g.tfsa.year < today.year }?.let { Reminder(About.ROOM, "room ${today.year}", (it.room(today)?.left ?: Cents.ZERO) > Cents.ZERO) }
        ?.takeIf { today.monthValue == 1 && TfsaLimits[today.year] != null && it.key !in data.told }
    val week = Reminder(About.WEEK, "week $today").takeIf { today.dayOfWeek == DayOfWeek.SUNDAY && weekIsDue(data, today) }
    val pay = o.pay.firstOrNull { it.day == today }?.let { Reminder(About.PAYDAY, "pay $today") }
    val bill = o.bills.firstOrNull { e ->
        // A weekly one would be a reminder every week for something that is no surprise.
        e.regular.rhythm != Rhythm.WEEKLY && e.amount >= WORTH_IT && (e.day == today.plusDays(2) || e.day == today.plusDays(1)) &&
            "bill ${e.regular.key} ${e.day}" !in data.told
    }?.let { Reminder(About.BILL, "bill ${it.regular.key} ${it.day}", !o.isShort) }
    val asked = data.told.filter { it.key.startsWith("newer") && it.value > o.knownTo.toEpochDay() }.values
    val newer = Reminder(About.NEWER, "newer $today").takeIf {
        now - o.knownTo.toEpochDay() > STALE && asked.all { now - it > if (asked.size < TRIES) STALE else LATER }
    }
    return listOfNotNull(card, pay, unused, event, room, bill, week, newer).firstOrNull { it.about in wanted }
}

/** The reminders that were given and still hold, the most pressing first. What someone did about one is seen in the transactions, or said. */
fun MoneyData.standing(today: LocalDate, wanted: Set<About>): List<Reminder> {
    val now = today.toEpochDay()
    val open = told.filter { now - it.value in 0..WAITS && SETTLED + it.key !in offered }
    if (open.isEmpty() || !plan.ready) return emptyList()
    val cards = cardsDue(today).map { "card ${it.id} ${it.on}" }.filter { it in open }.map { Reminder(About.CARD, it) }
    val known = figures(today).outlook?.knownTo?.toEpochDay() ?: return cards.filter { it.about in wanted }
    // Both are done by bringing in newer transactions, so they are one.
    val fetch = open.filter { known < it.value }.keys.let { l ->
        l.find { it.startsWith("pay ") }?.let { Reminder(About.PAYDAY, it) } ?: l.filter { it.startsWith("newer ") }.maxOrNull()?.let { Reminder(About.NEWER, it) }
    }
    return (cards + listOfNotNull(fetch)).filter { it.about in wanted }
}

/** Someone said it is done. */
fun MoneyData.settledFor(key: String, today: LocalDate) =
    copy(offered = offered.filterNot { it.key.startsWith(SETTLED) && it.value < today.toEpochDay() - 90 } + (SETTLED + key to today.toEpochDay()))

/** [data] with a reminder given. Old ones are forgotten. */
fun MoneyData.reminded(r: Reminder, today: LocalDate) =
    copy(told = told.filterValues { it > today.toEpochDay() - 90 } + (r.key to today.toEpochDay()))

/** Once a day at the chosen hour, on this phone, without the internet. */
class Morning(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = App.instance
        val now = LocalDateTime.now()
        // The phone was off or asleep until the evening: tomorrow is soon enough.
        if (now.hour in app.prefs.remindHour..20 && Nudges.allowed(app)) {
            app.money.change { it }
            val today = now.toLocalDate()
            // Swiped away or put off yesterday, and still not done: back again, without a sound.
            app.money.data.standing(today, app.prefs.reminders()).forEach { Nudges.remind(app, it, quietly = true) }
            reminder(app.money.data, today, app.prefs.reminders())?.let { r ->
                Nudges.remind(app, r)
                app.money.change { it.reminded(r, today) }
            }
        }
        NumberWidget.refresh(app)
        plan(app, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    companion object {
        fun plan(ctx: Context, how: ExistingWorkPolicy = ExistingWorkPolicy.KEEP) {
            val now = LocalDateTime.now()
            val next = now.toLocalDate().atTime(App.instance.prefs.remindHour, 0).let { if (it > now) it else it.plusDays(1) }
            WorkManager.getInstance(ctx).enqueueUniqueWork("morning", how, OneTimeWorkRequestBuilder<Morning>().setInitialDelay(Duration.between(now, next)).build())
        }
    }
}
