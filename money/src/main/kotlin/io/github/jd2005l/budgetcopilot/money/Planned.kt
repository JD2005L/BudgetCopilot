package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS
import kotlin.math.abs

/** A bill or a cost someone typed in, because no transaction could tell about it, or not clearly enough. */
class Planned(val id: String, val name: String, val amount: Cents, /** The first day it has to be paid. */ val first: LocalDate, /** Null: one time only. */ val rhythm: Rhythm?, /** See [Regular.skipped]. */ val skipped: LocalDate? = null)

/** The key a planned one goes by. No bank line can have it. */
fun plannedKey(id: String) = "=$id"

/** Below this, an equal amount alone is no proof that it was paid: plenty of things cost $20. */
private val TELLING = Cents.dollars(100)

/**
 * A planned one the way the sums know a bill, next due on the first day that no transaction paid for. What paid it is looked for
 * around each day: the same amount, or nearly so from a payee with a name like it. Null for one that is paid and doesn't come back.
 */
fun Planned.regular(pots: List<Pot>, used: MutableSet<Entry>): Regular? {
    val from = candidates(pots).filter { it.second.isNotEmpty() || it.first.kind == Kind.CHEQUING }
    val knownTo = pots.filter { it.kind == Kind.CHEQUING }.minOfOrNull { it.knownTo } ?: return null
    val out = from.flatMap { it.second.entries }.filter { it.key[0] == '-' }.flatMap { it.value }.sortedBy { it.date }
    val every = Regular(plannedKey(id), name, false, rhythm ?: Rhythm.YEARLY, listOf(Entry(first, Cents(-amount.value), name)), knownTo, skipped = skipped, typed = amount, due = first, once = rhythm == null)
    val wide = minOf(10L, every.rhythm.days / 3L)
    val paid = mutableListOf<Entry>()
    var due: LocalDate? = first
    for (day in every.days().takeWhile { it <= knownTo.plusDays(wide) }) {
        val e = out.filter { it !in used && it !in paid && DAYS.between(day, it.date) in -wide..maxOf(wide, minOf(20L, every.rhythm.days / 2L)) && pays(it) }.minByOrNull { abs(DAYS.between(day, it.date)) } ?: continue
        paid += e
        due = every.days().firstOrNull { it > day }
    }
    used += paid
    return due?.let { every.copy(seen = paid.ifEmpty { every.seen }, due = it) }
}

private fun Planned.pays(e: Entry): Boolean {
    val same = -e.amount.value == amount.value
    return same && amount >= TELLING || alike(name, e.name) && (same || near(amount.value, -e.amount.value))
}

/**
 * [found] and [planned] together. Someone's own word goes first: one that was found in the transactions and is the same bill is left out.
 */
fun together(found: List<Regular>, planned: List<Regular>): List<Regular> =
    (found.filterNot { f -> !f.income && planned.any { p -> f.sameAs(p) } } + planned).sortedBy { it.next() }

private fun Regular.sameAs(p: Regular): Boolean =
    seen.takeLast(2).all { it in p.seen } || rhythm == p.rhythm && !p.once && near(p.estimate.value, estimate.value) && abs(DAYS.between(next(), p.next())) <= 6 && (estimate == p.estimate || alike(p.name, name))

/** Money for a bill that comes seldom, put aside bit by bit from [since] on so that all of it is there on [due]. */
fun aside(amount: Cents, since: LocalDate, due: LocalDate, pay: Regular?, today: LocalDate): Saving {
    val gone = if (pay != null) pay.seen.count { it.date > since && it.date <= today } else paydays(null, since, today).size
    val ahead = paydays(pay, today, due.minusDays(1)).size
    val times = maxOf(1, gone + ahead)
    val each = (amount.value + times - 1) / times
    val held = minOf(amount.value, each * gone)
    return Saving(Cents(held), Cents(each), Cents(amount.value - held), goal = false, bill = true)
}
