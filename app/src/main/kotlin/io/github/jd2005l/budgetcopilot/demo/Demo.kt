package io.github.jd2005l.budgetcopilot.demo

import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.Alert
import io.github.jd2005l.budgetcopilot.bank.Change
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Plan
import io.github.jd2005l.budgetcopilot.bank.PlannedBill
import io.github.jd2005l.budgetcopilot.money.plannedKey
import io.github.jd2005l.budgetcopilot.bank.Put
import io.github.jd2005l.budgetcopilot.bank.STAYS
import io.github.jd2005l.budgetcopilot.bank.Said
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.Sort
import io.github.jd2005l.budgetcopilot.bank.Tfsa
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.tfsaCounted
import io.github.jd2005l.budgetcopilot.bank.withFloor
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Pay
import io.github.jd2005l.budgetcopilot.money.Rhythm
import io.github.jd2005l.budgetcopilot.money.bankKeyOf
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** A made-up person's money, in the same shape as real money, so that every screen works with it. Every name and amount is invented. */
object Demo {
    private const val PER_DAY = 53L
    private const val FIRST = "MAPLE LANE BAKERY LTD PAYROLL DEP"
    private const val BETWEEN = "EMPLOYMENT INSURANCE DEPOSIT"
    private const val JOB = "NORTHWIND BOOKS INC PAYROLL DEP"
    private const val PHONE = "PRAIRIE MOBILE PREAUTH PMT"
    private const val POWER = "BRIGHTWATER ENERGY BILL PAYMENT"
    private const val INTERNET = "FERNWAY INTERNET PREAUTH PMT"
    private const val RENT = "HILLTOP PROPERTIES RENT"
    private const val MUSIC = "TUNEBIRD MUSIC SUBSCRIPTION"

    private val CARD = listOf("Example Groceries", "Example Groceries", "Lantern Cafe", "Roundabout Gas Bar", "Lantern Cafe", "Example Groceries", "Sample Cinema", "Bluebell Clothing", "Example Groceries", "Example Groceries", "Example Groceries", "Roundabout Gas Bar", "Lantern Cafe", "Example Groceries", "Sample Hardware", "Example Groceries", "Example Groceries", "Example Groceries", "Roundabout Gas Bar", "Example Groceries", "Lantern Cafe")

    /** The next Friday that is at least two days off. */
    fun payday(today: LocalDate): LocalDate = today.plusDays(2).with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY))

    /** Whatever day it is, this comes out at $53 a day. */
    fun data(today: LocalDate, more: Boolean = true): MoneyData {
        val payday = payday(today)
        fun entry(on: LocalDate, dollars: Long, name: String) = SavedEntry(on.toEpochDay(), dollars * 100, name)
        fun monthly(next: LocalDate, name: String, vararg dollars: Long) = dollars.mapIndexed { i, a -> entry(next.minusMonths(dollars.size - i.toLong()), -a, name) }
        fun paid(name: String, vararg weeksAgo: Pair<Long, Long>) = weeksAgo.map { (w, a) -> entry(payday.minusWeeks(w), a, name) }
        // One job ended, insurance came in between, and the next job took its place.
        val before = if (more) paid(FIRST, 30L to 1385, 28L to 1402, 26L to 1390, 24L to 1390, 22L to 1375, 20L to 1390) + paid(BETWEEN, 18L to 905, 16L to 905, 14L to 905) else emptyList()
        val pay = before + paid(JOB, 12L to 1533, 10L to 1467, 8L to 1512, 6L to 1480, 4L to 1480, 2L to 1480)
        // Somebody new has paid once. The app asks whether that comes on top, or takes the place of the job.
        val new = if (more) listOf(entry(today.minusDays(1), 260, "RIVERSIDE CAFE PAYROLL")) else emptyList()
        val bills = monthly(payday.minusDays(1), PHONE, 65, 65, 65) + monthly(payday.plusDays(5), POWER, 79, 88, 84) +
            monthly(payday.plusDays(8), INTERNET, 75, 75, 75) + monthly(payday.plusDays(13), RENT, 1150, 1150, 1150) +
            // Nobody has looked at this one yet, so the app asks.
            if (more) monthly(payday.plusDays(10), "LAKESIDE GYM 20417 PREAUTH PMT", 42, 42, 42) else emptyList()
        val small = listOf(2L to 18L, 4L to 64L, 8L to 47L, 11L to 82L, 15L to 39L, 18L to 76L, 22L to 58L, 25L to 71L, 29L to 44L, 33L to 61L, 37L to 90L, 43L to 52L, 48L to 66L, 54L to 41L, 59L to 79L, 65L to 37L, 70L to 68L, 76L to 55L, 81L to 84L, 87L to 46L, 92L to 62L, 97L to 73L).map { (ago, a) -> entry(today.minusDays(ago), -a, "Corner Market") }
        val moved = if (more) listOf(entry(today.minusDays(9), -100, "Transfer to TFSA"), entry(today.minusDays(15), -60, "Customer Transfer")) else emptyList()
        val card = monthly(payday.plusDays(16), MUSIC, 12, 12, 12) +
            listOf(1L to 34L, 5L to 118L, 9L to 56L, 12L to 92L, 17L to 64L, 20L to 105L, 24L to 49L, 27L to 88L, 31L to 97L, 36L to 63L, 40L to 146L, 46L to 58L, 51L to 71L, 57L to 112L, 63L to 52L, 68L to 95L, 73L to 84L, 79L to 127L, 85L to 69L, 90L to 101L, 96L to 77L).mapIndexed { i, (ago, a) -> entry(today.minusDays(ago), -a, CARD[i % CARD.size]) }
        val day = today.toEpochDay()
        val said = mapOf("+" to JOB to "Northwind Books", "-" to PHONE to "Phone bill", "-" to POWER to "Power", "-" to INTERNET to "Internet", "-" to RENT to "Rent", "-" to MUSIC to "Music").entries
            .associate { (k, name) -> bankKeyOf(Entry(today, Cents(if (k.first == "+") 1 else -1), k.second)) to Said(name = name, sure = day) } + if (more) listOf(
            Triple(FIRST, "Maple Lane Bakery", Pay.JOB) to 20L, Triple(BETWEEN, "EI", Pay.EI) to 14L,
        ).associate { (p, last) -> bankKeyOf(Entry(today, Cents(1), p.first)) to Said(name = p.second, pay = p.third, asked = day, sure = day, rhythm = Rhythm.TWO_WEEKS, ended = payday.minusWeeks(last).toEpochDay()) } +
            (bankKeyOf(Entry(today, Cents(1), JOB)) to Said(name = "Northwind Books", pay = Pay.JOB, asked = day, sure = day, rhythm = Rhythm.TWO_WEEKS, since = payday.minusWeeks(12).toEpochDay())) else emptyMap()
        fun with(balance: Long, step: Long) = MoneyData(
            accounts = listOf(
                Account((pay + new + bills + small + moved).filter { it.day <= day }.sortedBy { it.day }, balance, day, "CHEQUING-1", Kind.CHEQUING, "Chequing", checked = day),
                Account(card.filter { it.day <= day }.sortedBy { it.day }, -470_00, day, "CARD-1", Kind.CARD, "Visa", checked = day, dueDay = today.plusDays(12).dayOfMonth),
            ),
            plan = Plan(ready = true, cushion = 300_00, floor = 1_000_00, floorBase = 100_00, floorStep = step, floorBuilt = 300_00, floorCounted = day, said = said),
            goals = listOfNotNull(Goal("goal-1", "A weekend away", 600_00, payday.plusWeeks(18).toEpochDay(), each = 50_00, kept = 100_00, counted = day, sort = Sort.EVENT, into = STAYS, chosen = 0),
                Goal("goal-2", "Sam's birthday", 80_00, payday.plusWeeks(7).toEpochDay(), each = 15_00, kept = 30_00, counted = day, sort = Sort.DAY, into = STAYS, chosen = 0).takeIf { more },
                Goal("goal-3", "TFSA", 5_000_00, each = 25_00, kept = 125_00, moved = 1_140_00, counted = day, sort = Sort.TFSA,
                    tfsa = Tfsa(6_000_00, today.year, listOf(Put(today.withDayOfYear(1).toEpochDay(), 400_00, within = true)), day - 20, 38_00, since = day - 20, first = day - 90)).takeIf { more }),
            // Once a year, and no transaction could tell.
            planned = if (more) listOf(PlannedBill("bill-1", "Car insurance", 960_00, payday.plusWeeks(20).toEpochDay(), Rhythm.YEARLY)) else emptyList(),
            asides = if (more) mapOf(plannedKey("bill-1") to payday.minusWeeks(9).toEpochDay()) else emptyMap(),
            // A purchase the bank told about, which no download has shown yet.
            alerts = if (more) listOf(Alert(today.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), "Purchase alert", "A purchase of $18.40 was made at Maple Market on your card.")) else emptyList(),
            latest = if (more) Change(day, 6, 170_00, 260_00, 55_00) else null,
        ).tfsaCounted(today)
        // More in the account is never less a day, so the smallest amount that gives $53 can be searched for.
        fun find(step: Long): Long {
            var low = 0L
            var high = 20_000_00L
            while (low < high) {
                val middle = (low + high) / 2
                if (with(middle, step).figures(today).outlook!!.perDay >= Cents.dollars(PER_DAY)) high = middle else low = middle + 1
            }
            return low
        }
        // What the floor grows by depends on the rest, and the rest on that.
        val step = with(find(0), 0).withFloor(today).plan.floorStep
        return with(find(step), step)
    }
}
