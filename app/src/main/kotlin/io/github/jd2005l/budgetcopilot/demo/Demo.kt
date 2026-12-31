package io.github.jd2005l.budgetcopilot.demo

import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Plan
import io.github.jd2005l.budgetcopilot.bank.Put
import io.github.jd2005l.budgetcopilot.bank.STAYS
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.Sort
import io.github.jd2005l.budgetcopilot.bank.Tfsa
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.tfsaCounted
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Kind
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** A made-up person's money, in the same shape as real money, so that every screen works with it. Every name and amount is invented. */
object Demo {
    private const val PER_DAY = 53L

    /** The next Friday that is at least two days off. */
    fun payday(today: LocalDate): LocalDate = today.plusDays(2).with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY))

    /** Whatever day it is, this comes out at $53 a day. */
    fun data(today: LocalDate, more: Boolean = true): MoneyData {
        val payday = payday(today)
        fun entry(on: LocalDate, dollars: Long, name: String) = SavedEntry(on.toEpochDay(), dollars * 100, name)
        fun monthly(next: LocalDate, name: String, vararg dollars: Long) = dollars.mapIndexed { i, a -> entry(next.minusMonths(dollars.size - i.toLong()), -a, name) }
        val pay = listOf(1533L, 1467L, 1512L, 1480L, 1480L, 1480L).let { l -> l.mapIndexed { i, a -> entry(payday.minusWeeks(2L * (l.size - i)), a, "Payday") } }
        val bills = monthly(payday.minusDays(1), "Phone bill", 65, 65, 65) + monthly(payday.plusDays(5), "Power", 79, 88, 84) +
            monthly(payday.plusDays(8), "Internet", 75, 75, 75) + monthly(payday.plusDays(13), "Rent", 1150, 1150, 1150)
        val small = listOf(3L to 12L, 8L to 47L, 19L to 23L, 33L to 61L).map { (ago, a) -> entry(today.minusDays(ago), -a, "Corner Market") }
        val moved = if (more) listOf(entry(today.minusDays(9), -100, "Transfer to TFSA"), entry(today.minusDays(15), -60, "Customer Transfer")) else emptyList()
        val card = monthly(payday.plusDays(16), "Music", 12, 12, 12) +
            listOf(1L to 34L, 5L to 118L, 11L to 72L, 24L to 19L, 40L to 146L).map { (ago, a) -> entry(today.minusDays(ago), -a, "Example Groceries") }
        val day = today.toEpochDay()
        fun with(balance: Long) = MoneyData(
            accounts = listOf(
                Account((pay + bills + small + moved).filter { it.day <= day }.sortedBy { it.day }, balance, day, "CHEQUING-1", Kind.CHEQUING, "Chequing", checked = day),
                Account(card.filter { it.day <= day }.sortedBy { it.day }, -470_00, day, "CARD-1", Kind.CARD, "Visa", checked = day, dueDay = today.plusDays(12).dayOfMonth),
            ),
            plan = Plan(ready = true),
            goals = listOfNotNull(Goal("goal-1", "A weekend away", 600_00, payday.plusWeeks(18).toEpochDay(), each = 50_00, kept = 100_00, counted = day, sort = Sort.EVENT, into = STAYS, chosen = 0),
                Goal("goal-2", "Sam's birthday", 80_00, payday.plusWeeks(7).toEpochDay(), each = 15_00, kept = 30_00, counted = day, sort = Sort.DAY, into = STAYS, chosen = 0).takeIf { more },
                Goal("goal-3", "TFSA", 5_000_00, each = 25_00, kept = 125_00, moved = 1_140_00, counted = day, sort = Sort.TFSA,
                    tfsa = Tfsa(6_000_00, today.year, listOf(Put(today.withDayOfYear(1).toEpochDay(), 400_00, within = true)), day - 20, 38_00, since = day - 20, first = day - 90)).takeIf { more }),
        ).tfsaCounted(today)
        // More in the account is never less a day, so the smallest amount that gives $53 can be searched for.
        var low = 0L
        var high = 20_000_00L
        while (low < high) {
            val middle = (low + high) / 2
            if (with(middle).figures(today).outlook!!.perDay >= Cents.dollars(PER_DAY)) high = middle else low = middle + 1
        }
        return with(low)
    }
}
