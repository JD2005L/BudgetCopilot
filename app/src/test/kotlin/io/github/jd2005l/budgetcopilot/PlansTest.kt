package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.CatchUp
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Plan
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.Sort
import io.github.jd2005l.budgetcopilot.bank.add
import io.github.jd2005l.budgetcopilot.bank.behind
import io.github.jd2005l.budgetcopilot.bank.clear
import io.github.jd2005l.budgetcopilot.bank.clearing
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.give
import io.github.jd2005l.budgetcopilot.bank.places
import io.github.jd2005l.budgetcopilot.bank.settled
import io.github.jd2005l.budgetcopilot.bank.toClear
import io.github.jd2005l.budgetcopilot.bank.toPay
import io.github.jd2005l.budgetcopilot.bank.toSpare
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Statement
import io.github.jd2005l.budgetcopilot.money.ways
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlansTest {
    private val today = LocalDate.of(2030, 3, 1)
    private fun s(ago: Long, dollars: Long, name: String) = SavedEntry(today.minusDays(ago).toEpochDay(), dollars * 100, name)
    private fun e(ahead: Long, dollars: Long, name: String) = Entry(today.plusDays(ahead), Cents.dollars(dollars), name)
    private val usual = listOf(61L, 47L, 33L, 19L, 5L).map { s(it, 1400, "Pretend Pay") } + listOf(83L, 52L, 24L).map { s(it, -900, "Rent Example") } +
        listOf(3L, 9L, 14L, 20L, 26L).map { s(it, -80, "Corner $it") }

    private fun chequing(balance: Long) = Account(usual.sortedBy { it.day }, balance * 100, today.toEpochDay(), "CHEQUING-1", Kind.CHEQUING, "Chequing", checked = today.toEpochDay())
    private fun card(owed: Long, carried: Long? = null) = Account(emptyList(), -owed * 100, today.toEpochDay(), "CARD-1", Kind.CARD, "Visa", carried = carried?.times(100))
    private fun data(balance: Long, vararg more: Account) = MoneyData(accounts = listOf(chequing(balance)) + more, plan = Plan(ready = true)).settled(today)
    private fun MoneyData.after(days: Long, balance: Long, vararg spent: Entry, id: String = "CHEQUING-1") =
        today.plusDays(days).let { on -> add(this, id, Statement(null, spent.toList(), Cents.dollars(balance), on), on).first.settled(on) to on }

    @Test fun spendingMoreIsNoticedAndMadeUp() {
        val before = data(1300)
        val number = before.figures(today).outlook!!.perDay
        val (d, on) = before.after(2, 1300 - 2 * number.value / 100 - 60, e(1, -2 * number.value / 100 - 60, "Big Shop"))
        val o = d.figures(on).outlook!!
        val slip = d.behind(o)!!
        assertEquals(number.value, slip.usual)
        assertTrue("about 60: ${slip.over}", slip.over in 58_00..62_00)
        val f = ways(o, number, on).faster!!
        val fast = d.copy(slip = null, catchUp = CatchUp(slip.usual, f.perDay.value, on.toEpochDay(), f.until.toEpochDay()))
        assertEquals(f.perDay, fast.figures(on).outlook!!.perDay)
        assertTrue("back by then", fast.figures(f.until).outlook!!.let { it.pull == null && it.perDay >= number })
    }

    @Test fun oneAccountAfterTheOther() {
        val visa = card(0).copy(entries = listOf(s(30, -10, "Kiosk")), checked = today.toEpochDay())
        val before = data(1300, visa)
        val number = before.figures(today).outlook!!.perDay.value
        val half = before.after(2, 1300 - 2 * number / 100, e(1, -2 * number / 100, "Shop")).first
        assertNull("the card isn't in yet", half.slip)
        val whole = half.after(2, -70, e(1, -70, "Big Shop"), id = "CARD-1").first
        assertEquals(number, whole.slip!!.usual)
        assertTrue(whole.slip!!.over in 68_00..72_00)
    }

    @Test fun keepingToTheNumberSaysNothing() {
        val before = data(1300)
        val number = before.figures(today).outlook!!.perDay.value / 100
        val (d, _) = before.after(2, 1300 - 2 * number, e(1, -2 * number, "Shop"))
        assertNull(d.slip)
        assertNull("a month without a look says nothing", before.after(40, 10, e(1, -900, "Big Shop")).first.slip)
    }

    @Test fun aCardIsClearedFromEveryPayday() {
        val d = data(1500, card(2000, 2000))
        assertEquals("CARD-1", d.toClear()!!.id)
        val fast = d.clearing("CARD-1", 50, today)!!
        val steady = d.clearing("CARD-1", 75, today)!!
        assertTrue(fast.each > steady.each && fast.done!! < steady.done!!)
        assertTrue(fast.perDay >= Cents.dollars(10))
        val planned = d.clear("CARD-1", fast.each.value, today).settled(today)
        assertNull(planned.toClear())
        assertEquals("nothing set aside before a payday", 0, planned.account("CARD-1")!!.aside)
        val (paid, _) = planned.after(9, 2500, e(9, 1400, "Pretend Pay"))
        assertEquals(fast.each.value, paid.account("CARD-1")!!.aside)
        assertEquals(fast.each, paid.account("CARD-1")!!.toPay())
        val (less, _) = paid.after(10, -(2000 - fast.each.value / 100), e(10, fast.each.value / 100, "Payment Thank You"), id = "CARD-1")
        assertEquals("paid, so no longer set aside", 0, less.account("CARD-1")!!.aside)
        assertEquals(2000_00 - fast.each.value, less.account("CARD-1")!!.carried)
        val (clear, _) = less.after(11, 0, e(11, 2000 - fast.each.value / 100, "Payment Thank You"), id = "CARD-1")
        assertNull("from here on it is paid in full", clear.account("CARD-1")!!.carried)
    }

    @Test fun buyingAfterAPaymentIsNotOldDebt() {
        val d = data(1500, card(2000, 2000)).after(4, -1900, e(2, 300, "Payment"), e(4, -200, "Shop"), id = "CARD-1").first
        assertEquals(1700_00L, d.account("CARD-1")!!.carried)
    }

    @Test fun savingWaitsForACard() {
        val g = Goal("goal-1", "A phone", 500_00, each = 50_00, counted = today.toEpochDay(), waits = true)
        val d = data(1500, card(2000, 2000)).copy(goals = listOf(g)).clear("CARD-1", 50_00, today)
        assertEquals(0L, d.after(9, 2500, e(9, 1400, "Pretend Pay")).first.goals.single().kept)
        val clear = d.after(3, 0, e(3, 2000, "Payment"), id = "CARD-1").first
        assertEquals(false, clear.goals.single().waits)
    }

    @Test fun spareMoneyGoesToTheCardFirst() {
        assertEquals(Cents.ZERO, data(1000).toSpare(today))
        val d = data(4000)
        val spare = d.toSpare(today)
        assertTrue("${spare.value}", spare > Cents.dollars(500))
        assertEquals("Just in case", d.places(today).first().name)
        val put = d.give(d.places(today).first(), 200_00, today).settled(today)
        assertEquals(200_00L, put.goals.single().kept)
        assertEquals(Sort.LONG, put.goals.single().sort)
        assertTrue(put.toSpare(today).value in spare.value - 210_00..spare.value - 190_00)
        val owing = data(4000, card(900, 900))
        val first = owing.places(today).first()
        assertEquals("CARD-1", first.card)
        assertNotNull(owing.give(first, 300_00, today).account("CARD-1")!!.toPay()?.takeIf { it == Cents.dollars(300) })
    }
}
