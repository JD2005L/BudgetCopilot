package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate

/** Something being saved for, the way the sums need it. */
class Saving(
    /** Set aside already and still in chequing, so not for spending. */
    val held: Cents,
    /** What each payday adds. */
    val each: Cents,
    /** What is still to go. The last payday adds only this much. */
    val left: Cents,
    /** False for what goes to a card. */
    val goal: Boolean = true,
    /** For a bill that comes seldom. */
    val bill: Boolean = false,
)

/** The pay that goals grow with: the one that brings in the most. Null while no regular pay is known. */
fun mainPay(regulars: List<Regular>): Regular? = regulars.filter { it.income }.maxByOrNull { it.estimate.value * 30 / it.rhythm.days }

/** Paydays after [today] through [until], or the firsts of the months when no regular pay is known. */
fun paydays(pay: Regular?, today: LocalDate, until: LocalDate): List<LocalDate> =
    if (pay != null) pay.expected(until).map { it.day }.filter { it > today }
    else generateSequence(today.withDayOfMonth(1).plusMonths(1)) { it.plusMonths(1) }.takeWhile { it <= until }.toList()

private const val STEP = 5_00L

/** How many times [part] it takes to reach [whole]. */
private fun timesFor(whole: Long, part: Long) = (whole + part - 1) / part

/** What to set aside each payday to have [left] by [by], in steps of $5, rounded up so that it gets there. */
fun eachPayday(left: Cents, pay: Regular?, today: LocalDate, by: LocalDate): Cents {
    val times = paydays(pay, today, by).size.coerceAtLeast(1)
    return Cents(timesFor(left.value, times * STEP) * STEP)
}

/** With no date to reach: a twentieth of pay, which is easy to miss and still adds up. */
fun easyAmount(left: Cents, pay: Regular?): Cents =
    minOf(Cents(maxOf(10_00L, (pay?.estimate?.value ?: 0) / 20 / STEP * STEP)), left)

/** The payday that brings the last of it, if that is within ten years. */
fun doneBy(left: Cents, each: Cents, pay: Regular?, today: LocalDate): LocalDate? {
    if (left <= Cents.ZERO || each <= Cents.ZERO) return null
    val times = timesFor(left.value, each.value)
    return paydays(pay, today, today.plusYears(10)).getOrNull((times - 1).coerceAtMost(10_000).toInt())
}
