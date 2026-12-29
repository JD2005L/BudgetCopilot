package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class SafeToSpendTest {
    private val today = LocalDate.of(2030, 3, 5)
    private val payday = today.plusDays(4)
    private fun d(n: Long) = Cents.dollars(n)
    private val base = Position(
        chequing = d(900),
        visaOwed = d(423),
        bills = listOf(Bill("Phone", d(65), today.plusDays(2))),
        setAsideForGoals = d(100),
        cushion = d(100),
        nextPayday = payday,
    )

    @Test fun takesOffEverythingThatIsSpokenFor() {
        assertEquals(SafeToSpend(d(212), d(53), 4), safeToSpend(base, today))
    }

    @Test fun billsTodayCountAndBillsOnPaydayWait() {
        val bills = listOf(
            Bill("yesterday", d(1), today.minusDays(1)),
            Bill("today", d(10), today),
            Bill("day before payday", d(20), payday.minusDays(1)),
            Bill("payday", d(500), payday),
        )
        assertEquals(listOf("today", "day before payday"), billsBeforePayday(bills, today, payday).map { it.name })
        assertEquals(d(900 - 423 - 30 - 200), safeToSpend(base.copy(bills = bills), today).total)
    }

    @Test fun aShortPeriodHasNothingPerDay() {
        val short = safeToSpend(base.copy(chequing = d(500)), today)
        assertEquals(d(-188), short.total)
        assertEquals(Cents.ZERO, short.perDay)
    }

    @Test fun onOrAfterPaydayItIsOneDay() {
        assertEquals(1, safeToSpend(base, payday).days)
        assertEquals(1, safeToSpend(base, payday.plusDays(3)).days)
    }

    @Test fun neverRoundsUp() {
        val s = safeToSpend(base.copy(nextPayday = today.plusDays(7)), today)
        assertEquals(Cents(3028), s.perDay)
        assertEquals("$30", s.perDay.asDollars())
        assertEquals("$0", Cents(99).asDollars())
        assertEquals("-$1", Cents(-1).asDollars())
        assertEquals("$1,480", d(1480).asDollars())
    }
}
