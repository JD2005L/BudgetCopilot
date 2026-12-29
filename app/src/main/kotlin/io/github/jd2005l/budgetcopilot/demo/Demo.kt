package io.github.jd2005l.budgetcopilot.demo

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import io.github.jd2005l.budgetcopilot.money.Bill
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Position

/** A made-up person's money. Every name and amount here is invented. */
object Demo {
    val pay = Cents.dollars(1_480)

    /** The next Friday that is at least two days off. */
    fun payday(today: LocalDate): LocalDate = today.plusDays(2).with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY))

    /** Whatever day it is, this comes out at $53 a day. */
    fun position(today: LocalDate) = Position(
        chequing = Cents.dollars(735 + 53 * ChronoUnit.DAYS.between(today, payday(today))),
        visaOwed = Cents.dollars(470),
        bills = bills(today),
        setAsideForGoals = Cents.dollars(100),
        cushion = Cents.dollars(100),
        nextPayday = payday(today),
    )

    fun bills(today: LocalDate) = listOf(
        Bill("Phone bill", Cents.dollars(65), payday(today).plusDays(-1)),
        Bill("Power", Cents.dollars(88), payday(today).plusDays(5)),
        Bill("Internet", Cents.dollars(75), payday(today).plusDays(8)),
        Bill("Rent", Cents.dollars(1_150), payday(today).plusDays(13)),
        Bill("Music", Cents.dollars(12), payday(today).plusDays(16)),
    )
}
