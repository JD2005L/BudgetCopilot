package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.About
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Put
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.Sort
import io.github.jd2005l.budgetcopilot.bank.Tfsa
import io.github.jd2005l.budgetcopilot.bank.knownDay
import io.github.jd2005l.budgetcopilot.bank.put
import io.github.jd2005l.budgetcopilot.bank.reminded
import io.github.jd2005l.budgetcopilot.bank.reminder
import io.github.jd2005l.budgetcopilot.bank.settled
import io.github.jd2005l.budgetcopilot.bank.spent
import io.github.jd2005l.budgetcopilot.bank.without
import io.github.jd2005l.budgetcopilot.bank.worth
import io.github.jd2005l.budgetcopilot.demo.Demo
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LongGoalsTest {
    private val today = LocalDate.of(2026, 3, 2)
    private val data = Demo.data(today)
    private fun birthday(on: LocalDate, sort: Sort = Sort.DAY) = Goal("goal-1", "A birthday", 100_00, on.toEpochDay(), each = 20_00, kept = 60_00, moved = 40_00, counted = today.toEpochDay(), sort = sort)
    private fun with(vararg g: Goal) = data.copy(goals = g.toList())
    private val tfsa = Goal("goal-1", "TFSA", each = 50_00, moved = 1_000_00, counted = today.toEpochDay(), sort = Sort.TFSA, tfsa = Tfsa(120_00, 2026, seen = today.toEpochDay()))

    @Test fun aBirthdayStartsOverTheDayAfter() {
        val g = birthday(today)
        assertEquals("on the day it is still there to spend", g, with(g).settled(today).goals.single())
        val next = with(birthday(today.minusDays(1))).settled(today).goals.single()
        assertEquals(today.minusDays(1).plusYears(1), LocalDate.ofEpochDay(next.by!!))
        assertEquals(0, next.saved)
        assertTrue("a year to do it in", next.each in 5_00..10_00)
        assertEquals("only once", next, with(next).settled(today).goals.single())
    }

    @Test fun aBirthdayLongAgoComesNextInTheFuture() {
        val next = with(birthday(today.minusYears(3).minusDays(5))).settled(today).goals.single()
        assertEquals(today.minusDays(5).plusYears(1), LocalDate.ofEpochDay(next.by!!))
    }

    @Test fun aHolidayThatMovesMovesAlong() {
        assertEquals(LocalDate.of(2026, 5, 10), knownDay("Mother's Day", today))
        assertEquals(LocalDate.of(2026, 6, 21), knownDay("Father's Day", today))
        val g = birthday(LocalDate.of(2026, 5, 10)).copy(name = "Mother's Day")
        assertEquals(LocalDate.of(2027, 5, 9), LocalDate.ofEpochDay(g.spent(LocalDate.of(2026, 5, 8), null).by!!))
        assertEquals(LocalDate.of(2026, 12, 25), knownDay("Christmas", today))
    }

    @Test fun anEventThatIsOverStaysUntilItIsClearedAway() {
        val g = birthday(today.minusDays(3), Sort.EVENT)
        assertEquals(g, with(g).settled(today).goals.single())
    }

    @Test fun aDayIsMentionedTwoWeeksBefore() {
        val only = setOf(About.EVENT)
        assertNull(reminder(with(birthday(today.plusDays(15))), today, only))
        val d = with(birthday(today.plusDays(14)))
        val r = reminder(d, today, only)!!
        assertNull(reminder(d.reminded(r, today), today.plusDays(1), only))
        assertNull("too late", reminder(d, today.plusDays(14), only))
    }

    @Test fun aTfsaNeverSetsAsideMoreThanItsRoom() {
        assertEquals(120_00, tfsa.left(today))
        assertEquals("what waits in chequing uses it too", 40_00, tfsa.copy(kept = 80_00).left(today))
        assertEquals(20_00, tfsa.copy(target = 1_020_00).left(today))
        assertEquals("the new year brings the new limit", 7_620_00, tfsa.left(LocalDate.of(2027, 1, 1)))
        assertTrue("without a room there is no end to it", tfsa.copy(tfsa = Tfsa()).left(today) >= 1_000_000_00)
        val payday = Demo.payday(today)
        val paid = with(tfsa.copy(kept = 100_00)).let { d ->
            d.copy(accounts = d.accounts.map { if (it.id == "CHEQUING-1") it.copy(entries = it.entries + SavedEntry(payday.toEpochDay(), 1480_00, "NORTHWIND BOOKS INC PAYROLL DEP")) else it })
        }
        assertEquals(120_00, paid.settled(payday).goals.single().kept)
    }

    @Test fun movingItUsesTheRoomOnce() {
        val moved = tfsa.copy(kept = 50_00).put(50_00, today)
        assertEquals(0, moved.kept)
        assertEquals(1_050_00, moved.moved)
        assertEquals(70_00, moved.room(today)!!.left.value)
        assertEquals("a mistake can be taken back", 120_00, moved.without(0).room(today)!!.left.value)
        assertEquals(1_000_00, moved.without(0).moved)
        val out = moved.put(-200_00, today)
        assertEquals("not until January", 70_00, out.room(today)!!.left.value)
        assertEquals(7_770_00, out.room(LocalDate.of(2027, 1, 1))!!.left.value)
    }

    @Test fun whatItMakesByItselfIsKeptApart() {
        val g = tfsa.put(100_00, today).worth(1_130_00, today)
        assertEquals(30_00, g.tfsa!!.grown)
        assertEquals("nothing to compare with the first time", 0, tfsa.copy(moved = 0, tfsa = Tfsa(puts = listOf(Put(0, 1)))).worth(500_00, today).tfsa!!.grown)
    }

    @Test fun olderGoalsStillOpen() {
        val old = """{"goals":[{"id":"goal-1","name":"A trip","target":50000,"each":1000}]}"""
        val g = kotlinx.serialization.json.Json.decodeFromString(MoneyData.serializer(), old).goals.single()
        assertEquals(Sort.THING, g.sort)
        assertEquals(500_00, g.left(today))
    }
}
