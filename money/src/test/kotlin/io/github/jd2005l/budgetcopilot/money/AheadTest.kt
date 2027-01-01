package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AheadTest {
    private val today = LocalDate.of(2030, 1, 4)
    private fun d(dollars: Long) = Cents.dollars(dollars)
    private fun e(on: LocalDate, dollars: Long, name: String) = Entry(on, d(dollars), name)

    // Paid every second Friday, next on January 11. Rent on the first.
    private val pay = (1L..4).map { e(today.plusDays(7).minusWeeks(2 * it), 1600, "Pretend Pay") }.reversed()
    private val rent = (0L..3).map { e(LocalDate.of(2029, 10, 1).plusMonths(it), -1000, "Rent Example") }
    private val floor = Floor(d(300), d(100), d(1000))
    private fun look(balance: Long, savings: List<Saving> = emptyList(), cards: List<CardBill> = emptyList(), entries: List<Entry> = pay + rent, knownTo: LocalDate = today, each: Long = 30): Ahead {
        val pots = listOf(Pot(entries.sortedBy { it.date }, d(balance), knownTo))
        return ahead(pots, regulars(pots), savings, cards, d(each), floor, today, LocalDate.of(2030, 4, 6))!!
    }
    private fun Ahead.on(month: Int, day: Int) = days.first { it.day == LocalDate.of(2030, month, day) }

    @Test fun everyDayFollowsFromTheOneBefore() {
        val a = look(900, listOf(Saving(d(50), d(40), d(100))), listOf(CardBill("Visa", d(200), LocalDate.of(2030, 1, 8))))
        assertEquals(d(900 - 50 - 30), a.days.first().left)
        assertEquals(d(820 - 90), a.on(1, 7).left)
        assertEquals(d(730 - 230), a.on(1, 8).left)
        assertEquals(listOf(What.PAY, What.GOAL), a.on(1, 11).happens.map { it.what })
        assertEquals(d(500 - 90 + 1600 - 40), a.on(1, 11).left)
        assertEquals("the last of a goal is only what is left of it", listOf(40L, 40L, 20L), a.days.flatMap { it.happens }.filter { it.what == What.GOAL }.map { -it.amount.value / 100 })
        a.days.zipWithNext { x, y -> assertEquals(x.left + y.happens.map { it.amount }.total() - d(30), y.left) }
    }

    @Test fun theFloorGrowsWithEachPaydayAndStops() {
        val a = look(900)
        assertEquals(d(300), a.on(1, 10).floor)
        assertEquals(d(400), a.on(1, 11).floor)
        assertEquals(d(500), a.on(1, 25).floor)
        assertEquals(d(1000), Floor(d(300), d(100), d(1000)).after(30))
        assertEquals("one that is higher already stays", d(300), Floor(d(300), d(100), d(200)).after(3))
    }

    @Test fun whatAPurchaseDoes() {
        val a = look(900)
        // 690 is left the day before payday.
        assertEquals(Mood.FINE, a.outcome(d(300), today).mood)
        assertEquals(Mood.DIPS, a.outcome(d(450), today).mood)
        assertEquals(Mood.EMPTY, a.outcome(d(600), today).mood)
        assertEquals(LocalDate.of(2030, 1, 10), a.outcome(d(600), today).low.day)
        assertFalse(a.outcome(d(600), today).anyway)
        assertEquals("only from the day it is bought", a.on(1, 9).left, a.left(a.on(1, 9), d(600), LocalDate.of(2030, 1, 11)))
    }

    @Test fun theFirstDayThatWorks() {
        val a = look(900)
        assertEquals(today, a.best(d(300)))
        val best = a.best(d(600))!!
        assertEquals("right after pay", LocalDate.of(2030, 1, 11), best)
        assertEquals(Mood.FINE, a.outcome(d(600), best).mood)
        assertNull(a.best(d(50_000)))
        // A dearer thing never fits sooner.
        val all = (10L..3000L step 10).map { a.best(d(it)) ?: LocalDate.MAX }
        assertEquals(all.sorted(), all)
    }

    @Test fun withoutPayItLooksAMonthAhead() {
        val a = look(3000, entries = rent)
        assertFalse(a.pay)
        assertEquals(today.plusDays(30), a.days.last().day)
        assertEquals(today, a.best(d(100)))
    }

    @Test fun daysSinceTheLastDownloadAreTakenOff() {
        val a = look(900, knownTo = today.minusDays(3))
        assertEquals("two days in between, and today", d(900 - 90), a.days.first().left)
        assertTrue(a.days.first().day == today)
    }

    @Test fun aCardWithoutADayIsPaidAtOnce() = assertEquals(d(900 - 200 - 30), look(900, cards = listOf(CardBill("Visa", d(200), null))).days.first().left)
}
