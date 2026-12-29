package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A bill that is expected on [due]. */
data class Bill(val name: String, val amount: Cents, val due: LocalDate)

/** Everything the figure is made of. */
data class Position(
    val chequing: Cents,
    /** What is owed on the Visa: a purchase counts as spent the moment it appears there. */
    val visaOwed: Cents,
    val bills: List<Bill>,
    val setAsideForGoals: Cents,
    val cushion: Cents,
    val nextPayday: LocalDate,
)

data class SafeToSpend(
    /** Can be below zero, which means the pay period is already short. */
    val total: Cents,
    val perDay: Cents,
    /** Today counts, payday itself doesn't. Never less than 1. */
    val days: Int,
)

/** Bills that have to be paid out of the money that is here now. */
fun billsBeforePayday(bills: List<Bill>, today: LocalDate, payday: LocalDate): List<Bill> =
    bills.filter { it.due >= today && it.due < payday }.sortedBy { it.due }

/** Chequing, less the Visa, the bills before payday, the goals and the cushion. */
fun safeToSpend(p: Position, today: LocalDate): SafeToSpend {
    val total = p.chequing - p.visaOwed - billsBeforePayday(p.bills, today, p.nextPayday).map { it.amount }.total() -
        p.setAsideForGoals - p.cushion
    val days = ChronoUnit.DAYS.between(today, p.nextPayday).coerceAtLeast(1).toInt()
    val perDay = if (total > Cents.ZERO) Cents(total.value / days) else Cents.ZERO
    return SafeToSpend(total, perDay, days)
}
