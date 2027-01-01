package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.add
import io.github.jd2005l.budgetcopilot.bank.balanceIs
import io.github.jd2005l.budgetcopilot.bank.pots
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Statement
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BalanceTest {
    private val today = LocalDate.of(2030, 5, 20)

    private fun start(kind: Kind, balance: Long, day: LocalDate = today.minusDays(5)) =
        MoneyData(accounts = listOf(Account(listOf(SavedEntry(day.toEpochDay(), -10_00, "TOYTOWN")), balance, day.toEpochDay(), "A", kind)))

    private fun MoneyData.file(balance: Long?, vararg e: Pair<Int, Long>) = add(
        this, "A", Statement(null, e.map { (ago, c) -> Entry(today.minusDays(ago.toLong()), Cents(c), "SHOP $ago") }, balance?.let(::Cents), today.takeIf { balance != null }), today,
    ).first
    private val MoneyData.a get() = accounts[0]
    private val MoneyData.counts get() = pots()[0].balance!!.value

    @Test fun `a balance that a download moved is asked about, until someone says what the bank shows`() {
        val typed = start(Kind.CHEQUING, 0).balanceIs("A", 1000_00, today)
        assertFalse(typed.a.ask)
        val moved = typed.file(null, 0 to -40_00)
        assertEquals(960_00L, moved.a.balance)
        assertTrue(moved.a.ask)
        assertFalse(moved.balanceIs("A", 1000_00, today).a.ask)
        assertFalse("a file with a balance settles it", moved.file(1000_00, 0 to -40_00).a.ask)
    }

    @Test fun `paying more than was owed is not a debt, whichever sign the bank uses`() {
        val minus = start(Kind.CARD, -100_00).file(200_00, 1 to 300_00)
        assertTrue(minus.a.credit)
        assertEquals(0L, minus.counts)
        // Buying something uses it up, and then it is owed again.
        val less = minus.file(150_00, 0 to -50_00)
        assertTrue(less.a.credit)
        val again = less.file(-30_00, 0 to -50_00, 0 to -180_00)
        assertFalse(again.a.credit)
        assertEquals(-30_00L, again.counts)
        val plus = start(Kind.CARD, 100_00).file(-200_00, 1 to 300_00)
        assertTrue(plus.a.credit)
        assertEquals(0L, plus.counts)
    }

    @Test fun `a file that writes a debt with the other sign is still a debt`() {
        val typed = start(Kind.CARD, 0).balanceIs("A", 500_00, today.minusDays(5))
        val file = typed.file(-540_00, 1 to -40_00)
        assertFalse(file.a.credit)
        assertEquals(-540_00L, file.counts)
        assertFalse("nor when the sums don't agree", start(Kind.CARD, -100_00).file(200_00, 1 to -20_00).a.credit)
    }

    @Test fun `days that may be missing between two downloads are noticed and filled`() {
        val old = start(Kind.CHEQUING, 1000_00, today.minusDays(40))
        val gap = old.file(700_00, 1 to -40_00)
        assertEquals(today.minusDays(40).toEpochDay(), gap.a.gapFrom)
        assertNull("the balances add up, so nothing is missing", old.file(960_00, 1 to -40_00).a.gapFrom)
        assertNull(gap.file(700_00, 20 to -260_00, 1 to -40_00).a.gapFrom)
    }
}
