package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Put
import io.github.jd2005l.budgetcopilot.bank.Resp
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.Sort
import io.github.jd2005l.budgetcopilot.bank.Tfsa
import io.github.jd2005l.budgetcopilot.bank.maybe
import io.github.jd2005l.budgetcopilot.bank.movesFor
import io.github.jd2005l.budgetcopilot.bank.restated
import io.github.jd2005l.budgetcopilot.bank.settled
import io.github.jd2005l.budgetcopilot.bank.uncounted
import io.github.jd2005l.budgetcopilot.money.Fund
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RespCountTest {
    private val today = LocalDate.of(2026, 6, 3)
    private fun e(ago: Long, dollars: Long, name: String) = SavedEntry(today.minusDays(ago).toEpochDay(), dollars * 100, name)
    private fun plan(id: String, born: Int = 2020, year: Int = 2026) = Goal(id, "Plan $id", moved = 4_000_00, counted = today.toEpochDay(), sort = Sort.RESP,
        tfsa = Tfsa(year = year, seen = today.minusDays(30).toEpochDay(), since = today.minusDays(30).toEpochDay(), resp = Resp(born, 3_000_00, 600_00)))
    private fun data(vararg e: SavedEntry, goals: List<Goal>) = MoneyData(accounts = listOf(Account(e.toList(), 900_00, today.toEpochDay(), "CHEQUING-1", name = "Chequing")), goals = goals)

    @Test fun whatGoesInMovesTheGrantAndTheLimit() {
        val g = data(e(5, -500, "Transfer to RESP"), e(6, -70, "Transfer to TFSA"), goals = listOf(plan("a"))).settled(today).goals.single()
        assertEquals(4_500_00, g.moved)
        assertEquals(100_00, g.grant(today)!!.coming.value)
        assertEquals("one year to catch up as well", 900_00, g.grant(today)!!.more.value)
        assertEquals(46_500_00, g.room(today)!!.left.value)
    }

    @Test fun withTwoPlansItAsksWhichOne() {
        val d = data(e(5, -500, "Transfer to RESP"), goals = listOf(plan("a"), plan("b", 2022))).settled(today)
        assertTrue(d.goals.all { it.tfsa!!.puts.isEmpty() })
        assertEquals(1, d.goals[0].maybe(d.movesFor(d.goals[0]), today).size)
    }

    @Test fun aNewYearKeepsWhatWasSaid() {
        val was = plan("a", year = 2025).let { g -> g.copy(tfsa = g.tfsa!!.copy(puts = listOf(Put(LocalDate.of(2025, 3, 1).toEpochDay(), 1_000_00), Put(LocalDate.of(2026, 3, 1).toEpochDay(), 200_00)))) }
        val now = was.restated(today)
        assertEquals(4_000_00L, now.resp!!.put)
        assertEquals(800_00L, now.resp!!.grant)
        assertEquals(was.room(today)!!.left, now.room(today)!!.left)
        assertEquals(was.grant(today)!!.more, now.grant(today)!!.more)
    }

    @Test fun oneThatIsThereAlreadyIsOffered() {
        val d = data(e(5, -500, "Transfer to RESP"), goals = emptyList())
        assertEquals(Fund.RESP, d.uncounted())
        assertNull(d.copy(goals = listOf(plan("a"))).uncounted())
    }
}
