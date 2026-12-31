package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.About
import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Put
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.Sort
import io.github.jd2005l.budgetcopilot.bank.Tfsa
import io.github.jd2005l.budgetcopilot.bank.count
import io.github.jd2005l.budgetcopilot.bank.counted
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.maybe
import io.github.jd2005l.budgetcopilot.bank.put
import io.github.jd2005l.budgetcopilot.bank.reminded
import io.github.jd2005l.budgetcopilot.bank.reminder
import io.github.jd2005l.budgetcopilot.bank.settled
import io.github.jd2005l.budgetcopilot.bank.tfsaMoves
import io.github.jd2005l.budgetcopilot.bank.tfsaYear
import io.github.jd2005l.budgetcopilot.bank.unsaid
import io.github.jd2005l.budgetcopilot.bank.without
import io.github.jd2005l.budgetcopilot.bank.worth
import io.github.jd2005l.budgetcopilot.demo.Demo
import io.github.jd2005l.budgetcopilot.money.Kind
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TfsaCountTest {
    private val start = LocalDate.of(2026, 5, 4)
    private val today = start.plusDays(30)
    private fun e(after: Long, dollars: Long, name: String) = SavedEntry(start.plusDays(after).toEpochDay(), dollars * 100, name)
    private val goal = Goal("goal-1", "TFSA", kept = 80_00, moved = 1_000_00, each = 0, counted = today.toEpochDay(), sort = Sort.TFSA,
        tfsa = Tfsa(5_000_00, 2026, seen = start.toEpochDay(), since = start.toEpochDay(), first = start.toEpochDay()))
    private fun data(vararg e: SavedEntry, g: Goal = goal, own: List<SavedEntry>? = null, worth: Long? = null) = MoneyData(
        accounts = listOfNotNull(
            Account(e.toList(), 900_00, today.toEpochDay(), "CHEQUING-1", name = "Chequing"),
            own?.let { Account(it, worth, today.toEpochDay().takeIf { worth != null }, "SAVINGS-1", Kind.SAVINGS, "TFSA") },
        ),
        goals = listOf(g),
    )
    private fun MoneyData.tfsa(on: LocalDate = today) = settled(on).goals.single()
    private fun Goal.room() = room(today)!!.left.value

    @Test fun whatIsFoundIsCountedOnce() {
        val d = data(e(5, -50, "Transfer to TFSA")).settled(today)
        val g = d.goals.single()
        assertEquals(4_950_00, g.room())
        assertEquals(1_050_00, g.moved)
        assertEquals("what waited for it in chequing is gone", 30_00, g.kept)
        assertEquals(d, d.settled(today))
        assertEquals("however often it is downloaded", g.tfsa!!.puts, d.copy(accounts = data(e(5, -50, "Transfer to TFSA"), e(6, -8, "Other")).accounts).tfsa().tfsa!!.puts)
    }

    @Test fun whatWasThereAtTheStartIsNot() {
        assertEquals(5_000_00, data(e(-5, -50, "TFSA"), e(0, -50, "TFSA")).tfsa().room())
    }

    @Test fun oneThatWasTypedFirstIsTheSameMoney() {
        val typed = goal.put(50_00, start.plusDays(6))
        val g = data(e(5, -50, "TFSA"), g = typed).tfsa()
        assertEquals(4_950_00, g.room())
        assertEquals("the bank's day counts", start.plusDays(5).toEpochDay(), g.tfsa!!.puts.single().day)
        assertEquals("another one is another one", 4_900_00, data(e(5, -50, "TFSA"), e(8, -50, "TFSA"), g = typed).tfsa().room())
        assertEquals(4_900_00, data(e(20, -50, "TFSA"), g = typed).tfsa().room())
    }

    @Test fun seenFromBothAccountsItIsTheSameMoney() {
        val own = listOf(e(6, 50, "Deposit"), e(9, 3, "Interest"))
        val g = data(e(5, -50, "TFSA"), own = own).tfsa()
        assertEquals(4_950_00, g.room())
        assertEquals(1_050_00, g.moved)
        assertEquals("whichever came in first", 4_950_00, data(own = own).settled(today).let { it.copy(accounts = data(e(5, -50, "TFSA"), own = own).accounts) }.tfsa().room())
    }

    @Test fun itsOwnAccountSaysWhatItIsWorth() {
        val g = data(own = listOf(e(6, 50, "Deposit"), e(9, 3, "Interest")), worth = 1_053_00).tfsa()
        assertEquals(1_053_00, g.moved)
        assertEquals("only the interest is growth", 3_00, g.tfsa!!.grown)
        assertEquals(today.toEpochDay(), g.tfsa.seen)
    }

    @Test fun moneyTheWorthAlreadyHadInItIsNotGrowth() {
        val seen = goal.worth(1_060_00, start.plusDays(10))
        assertEquals(60_00, seen.tfsa!!.grown)
        val g = data(e(5, -50, "TFSA"), g = seen).tfsa()
        assertEquals(1_060_00, g.moved)
        assertEquals(10_00, g.tfsa!!.grown)
        val back = g.without(0)
        assertEquals(60_00, back.tfsa!!.grown)
        assertEquals(1_060_00, back.moved)
        assertEquals(80_00, back.kept)
    }

    @Test fun takenOffItStaysOff() {
        val d = data(e(5, -50, "TFSA")).settled(today)
        val off = d.copy(goals = d.goals.map { it.without(0) }).settled(today)
        assertEquals(5_000_00, off.goals.single().room())
        assertEquals(1_000_00, off.goals.single().moved)
    }

    @Test fun takingOutGivesRoomBackInJanuary() {
        val g = data(e(5, 200, "TFSA withdrawal")).tfsa()
        assertEquals(800_00, g.moved)
        assertEquals(5_000_00, g.room())
        assertEquals("with the 2027 limit", 12_700_00, g.room(LocalDate.of(2027, 1, 1))!!.left.value)
    }

    @Test fun aTransferThatDoesNotSayWaitsForAnAnswer() {
        val d = data(e(0, -50, "Transfer 1"), e(5, -50, "Transfer 2"), e(-3, -50, "Transfer 3")).settled(today)
        val g = d.goals.single()
        val maybe = g.maybe(d.tfsaMoves(), today)
        assertEquals("from the first day on", 2, g.unsaid(maybe).size)
        val yes = g.count(maybe[0])
        assertEquals(4_950_00, yes.room())
        assertEquals(1, yes.unsaid(maybe).size)
        assertEquals("a picked one stays on the list", 2, yes.maybe(d.tfsaMoves(), today).size)
        val always = d.copy(goals = listOf(yes.copy(tfsa = yes.tfsa!!.copy(always = setOf(maybe[0].like), no = setOf(maybe[1].key)))))
        assertEquals("not the one that was a no", 4_950_00, always.tfsa().room())
        val later = always.copy(accounts = listOf(d.accounts[0].copy(entries = d.accounts[0].entries + e(20, -70, "Transfer 9"))))
        assertEquals(4_880_00, later.tfsa().room())
    }

    @Test fun beforeThisVersionItStartsWhereItWasLeft() {
        val old = goal.copy(tfsa = Tfsa(5_000_00, 2026, seen = start.toEpochDay()))
        val g = data(e(-1, -50, "TFSA"), e(5, -50, "TFSA"), g = old).tfsa()
        assertEquals(4_950_00, g.room())
        assertEquals(start.toEpochDay(), g.tfsa!!.since)
    }

    @Test fun theYearSoFarIsAddedUpForTheQuestions() {
        val y = data(e(5, -50, "TFSA"), e(6, -25, "TFSA"), e(9, 10, "TFSA"), e(-200, -99, "TFSA"), own = listOf(e(6, 50, "Deposit"))).tfsaYear(2026, today)
        assertEquals(75_00, y.put)
        assertEquals(listOf(-10_00L), y.took.map { it.amount })
    }

    @Test fun aRegularTransferIsNotHeldBackTwice() {
        val own = listOf(1L, 2L, 3L).map { SavedEntry(today.minusMonths(it).toEpochDay(), -50_00, "Transfer to TFSA") }.toTypedArray()
        fun bills(each: Long) = data(*own, g = goal.copy(each = each)).let { it.counted(it.figures(today).found).size }
        assertEquals("nothing else holds it back", 1, bills(0))
        assertEquals("the goal does", 0, bills(25_00))
    }

    @Test fun januaryIsMentionedOnce() {
        val january = LocalDate.of(2027, 1, 4)
        val only = setOf(About.ROOM)
        val d = Demo.data(january).let { d -> d.copy(goals = listOf(goal)) }
        val r = reminder(d, january, only)!!
        assertTrue(r.covered)
        assertNull(reminder(d.reminded(r, january), january.plusDays(1), only))
        assertNull(reminder(d, LocalDate.of(2027, 2, 4), only))
        assertNull("set up this year", reminder(d.copy(goals = listOf(goal.copy(tfsa = goal.tfsa!!.copy(year = 2027)))), january, only))
        assertNull("room not known", reminder(d.copy(goals = listOf(goal.copy(tfsa = Tfsa()))), january, only))
    }
}
