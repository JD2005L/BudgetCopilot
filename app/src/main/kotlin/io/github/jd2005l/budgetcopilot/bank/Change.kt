package io.github.jd2005l.budgetcopilot.bank

import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Month
import io.github.jd2005l.budgetcopilot.money.Statement
import io.github.jd2005l.budgetcopilot.money.bankKeyOf
import io.github.jd2005l.budgetcopilot.money.months
import io.github.jd2005l.budgetcopilot.money.moves
import io.github.jd2005l.budgetcopilot.money.out
import io.github.jd2005l.budgetcopilot.money.spending
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** What the last files brought, until someone has seen it. [was] is the number a day from before them. */
@Serializable
data class Change(val day: Long, val count: Int, val spent: Long = 0, val came: Long = 0, val was: Long? = null)

/** What was bought, and what came into chequing from outside. */
private fun MoneyData.flows(today: LocalDate): Pair<Long, Long> {
    val pots = pots()
    val moved = moves(pots, all = true)
    return spending(pots, counted(figures(today).found), notSpending()).out().value to
        pots.filter { it.kind == Kind.CHEQUING }.flatMap { it.entries }.filter { it.amount > Cents.ZERO && it !in moved }.sumOf { it.amount.value }
}

/** Files that come one after another, such as one for each account, are told about as one. */
fun MoneyData.changedSince(before: MoneyData, added: Int, today: LocalDate): MoneyData {
    if (added == 0 || !before.plan.ready || !before.hasEntries) return this
    val (spent, came) = flows(today)
    val (spentThen, cameThen) = before.flows(today)
    val old = before.latest
    return copy(latest = Change(
        today.toEpochDay(), (old?.count ?: 0) + added, (old?.spent ?: 0) + maxOf(0, spent - spentThen), (old?.came ?: 0) + maxOf(0, came - cameThen),
        if (old != null) old.was else before.figures(today).outlook?.perDay?.value,
    ))
}

/** Every month that is known, the newest first. */
fun MoneyData.months(today: LocalDate): List<Month> {
    val found = figures(today).found
    return months(pots(), counted(found), found.filter { it.income && plan.said[it.key].let { s -> s?.out != true || s.ended != null } }.map { it.key }.toSet(), notSpending())
}

/** The one to show first: in the first days of a month, that is still the month before. */
fun List<Month>.main(): Month? = firstOrNull { it.to.dayOfMonth >= 7 } ?: firstOrNull()

/**
 * True when the bank's Quicken file calls things what its CSV does. Then that one file is enough: it also has the balance and a number
 * for each line. With other names, pay and bills would no longer be recognized.
 */
fun saysTheSame(have: List<Entry>, file: Statement): Boolean {
    val both = file.entries.mapNotNull { e -> have.filter { it.date == e.date && it.amount == e.amount }.ifEmpty { null }?.let { l -> l.any { bankKeyOf(it) == bankKeyOf(e) } } }
    return file.balance != null && both.size >= 10 && both.size * 10 >= file.entries.size * 9 && both.count { it } * 10 >= both.size * 9
}
