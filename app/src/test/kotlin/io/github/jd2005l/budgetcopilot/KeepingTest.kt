package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Plan
import io.github.jd2005l.budgetcopilot.bank.STAYS
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.Slip
import io.github.jd2005l.budgetcopilot.bank.Sort
import io.github.jd2005l.budgetcopilot.bank.balanceIs
import io.github.jd2005l.budgetcopilot.bank.free
import io.github.jd2005l.budgetcopilot.bank.homeless
import io.github.jd2005l.budgetcopilot.bank.movedTo
import io.github.jd2005l.budgetcopilot.bank.now
import io.github.jd2005l.budgetcopilot.bank.settled
import io.github.jd2005l.budgetcopilot.bank.wentTo
import io.github.jd2005l.budgetcopilot.bank.whereTo
import io.github.jd2005l.budgetcopilot.money.Kind
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepingTest {
    private val today = LocalDate.of(2026, 6, 3)
    private fun s(ago: Long, dollars: Long, name: String) = SavedEntry(today.minusDays(ago).toEpochDay(), dollars * 100, name)
    private val pay = (0..9).map { s(3L + it * 14, 1400, "PRETENDPAY") }
    private fun goal(id: String, target: Long, kept: Long = 0, moved: Long = 0, by: LocalDate? = null, each: Long = 0, into: String? = "SAVINGS-1", chosen: Long? = 0) =
        Goal(id, id, target * 100, by?.toEpochDay(), each * 100, kept * 100, moved * 100, today.toEpochDay(), sort = if (by == null) Sort.LONG else Sort.EVENT, into = into, intoDay = today.minusDays(20).toEpochDay(), chosen = chosen)
    private fun data(savings: Long?, vararg goals: Goal, more: List<SavedEntry> = emptyList()) = MoneyData(
        accounts = listOf(
            Account((pay + more).sortedByDescending { it.day }, 2_000_00, today.toEpochDay(), "CHEQUING-1", name = "Chequing", checked = today.toEpochDay()),
            Account(balance = savings?.times(100), balanceDay = today.minusDays(10).toEpochDay(), id = "SAVINGS-1", kind = Kind.SAVINGS, name = "Savings", noFile = true),
        ),
        goals = goals.toList(), plan = Plan(ready = true),
    ).settled(today)
    private fun MoneyData.g(id: String) = goals.single { it.id == id }
    private fun MoneyData.savings() = account("SAVINGS-1")!!

    @Test fun moreInTheAccountIsWhatWasWaitingForIt() {
        val d = data(500, goal("trip", 600, kept = 80, moved = 300, by = today.plusDays(90)), goal("home", 9000, kept = 50, moved = 200))
        assertEquals("nothing moves by itself", 80_00, d.g("trip").kept)
        val now = d.balanceIs("SAVINGS-1", 600_00, today).settled(today)
        assertEquals("the one with a day first", 0, now.g("trip").kept)
        assertEquals(380_00, now.g("trip").moved)
        assertEquals(30_00, now.g("home").kept)
        assertEquals(220_00, now.g("home").moved)
        assertEquals(0L, now.free(now.savings()))
        assertEquals(now, now.settled(today))
    }

    @Test fun takingSomeOutComesOffWhatIsNotNeededSoon() {
        val d = data(500, goal("trip", 600, moved = 300, by = today.plusDays(90), each = 50), goal("home", 9000, moved = 200))
        val now = d.balanceIs("SAVINGS-1", 250_00, today).settled(today)
        assertEquals(0, now.g("home").moved)
        assertEquals(250_00, now.g("trip").moved)
        assertEquals(50_00, now.g("trip").lost)
        assertTrue("it takes more each payday now", now.g("trip").each > d.g("trip").each)
    }

    @Test fun whatWasSaidToBeMovedIsNotCountedTwice() {
        val d = data(300, goal("trip", 600, kept = 80, moved = 300)).movedTo("SAVINGS-1", 80_00, today).settled(today)
        assertEquals(380_00, d.g("trip").moved)
        assertEquals(380_00L, d.savings().now)
        val seen = d.balanceIs("SAVINGS-1", 380_00, today.plusDays(2)).settled(today.plusDays(2))
        assertEquals(380_00, seen.g("trip").moved)
        assertEquals(380_00L, seen.savings().now)
        // It never got there: it is still in chequing.
        val never = d.balanceIs("SAVINGS-1", 300_00, today.plusDays(9)).settled(today.plusDays(9))
        assertEquals(300_00, never.g("trip").moved)
        assertTrue(never.g("trip").kept >= 80_00)
        assertEquals(0, never.g("trip").lost)
    }

    @Test fun aTransferIsAskedAboutAndThenKnown() {
        val two = listOf(s(2, -80, "CUSTOMER TRANSFER 991"), s(9, -50, "CUSTOMER TRANSFER 992"), s(4, -20, "INTERAC E-TRANSFER JO"))
        val d = data(300, goal("trip", 900, kept = 200, moved = 300), more = two)
        val (moves, to) = d.whereTo(today)!!
        assertEquals(2, moves.size)
        assertEquals("SAVINGS-1", to.single().id)
        val done = moves.fold(d) { n, m -> n.wentTo(m, "SAVINGS-1", today) }.settled(today)
        assertEquals(430_00, done.g("trip").moved)
        assertNull(done.whereTo(today))
        val next = done.copy(accounts = done.accounts.map { if (it.id == "CHEQUING-1") it.copy(entries = listOf(s(0, -30, "CUSTOMER TRANSFER 993")) + it.entries) else it }).settled(today)
        assertEquals("the third time it knows", 460_00, next.g("trip").moved)
        assertEquals("none of them", 300_00, moves.fold(d) { n, m -> n.wentTo(m, STAYS, today) }.settled(today).g("trip").moved)
    }

    @Test fun oneFromBeforeTheBalanceIsInItAlready() {
        val d = data(300, goal("trip", 900, kept = 200, moved = 300), more = listOf(s(12, -80, "CUSTOMER TRANSFER 991")))
        assertEquals(300_00, d.wentTo(d.whereTo(today)!!.first.single(), "SAVINGS-1", today).g("trip").moved)
    }

    @Test fun existingGoalsAreAskedAndPutRight() {
        val behind = goal("trip", 900, moved = 300, by = today.plusDays(60), each = 20, into = null, chosen = null)
        val d = data(null, behind)
        assertEquals(listOf("trip"), d.homeless().map { it.id })
        assertTrue(d.g("trip").each > 20_00)
        assertEquals(20_00, d.g("trip").was)
        val ahead = data(null, goal("trip", 900, moved = 300, by = today.plusDays(60), each = 500, into = null, chosen = null))
        assertEquals("more than it takes was a choice", 500_00, ahead.g("trip").each)
    }

    @Test fun theFirstBalanceHasWhatWasMovedInIt() {
        val asked = data(null, goal("trip", 900, moved = 0), more = listOf(s(2, -80, "CUSTOMER TRANSFER 991")))
        val d = asked.wentTo(asked.whereTo(today)!!.first.single(), "SAVINGS-1", today).settled(today)
        assertNull("not known yet", d.savings().now)
        val typed = d.balanceIs("SAVINGS-1", 500_00, today).settled(today)
        assertEquals(500_00L, typed.savings().now)
        assertEquals(500_00L, typed.free(typed.savings()))
    }

    @Test fun putAwayIsNotSpent() {
        val asked = data(300, goal("trip", 900, moved = 300), more = listOf(s(2, -80, "CUSTOMER TRANSFER 991")))
        val m = asked.whereTo(today)!!.first.single()
        val over = asked.copy(slip = Slip(today.minusDays(3).toEpochDay(), today.minusDays(1).toEpochDay(), 100_00, 40_00))
        assertEquals(20_00L, over.wentTo(m, "SAVINGS-1", today).slip?.over)
        assertNull(over.copy(slip = over.slip!!.copy(over = 50_00)).wentTo(m, "SAVINGS-1", today).slip)
        assertEquals("gone somewhere else is spent", 100_00L, over.wentTo(m, STAYS, today).slip?.over)
    }
}
