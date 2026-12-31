package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatchUpTest {
    private val today = LocalDate.of(2030, 3, 1)
    private fun d(n: Long) = Cents.dollars(n)
    private fun e(ago: Long, dollars: Long, name: String) = Entry(today.minusDays(ago), d(dollars), name)

    /** Paid every two weeks, next in nine days, with rent after that. */
    private val pay = listOf(47L, 33L, 19L, 5L).map { e(it, 1400, "Pretend Pay") }
    private val rent = listOf(83L, 52L, 24L).map { e(it, -900, "Rent Example") }
    private fun at(balance: Long, pull: Pull? = null, now: LocalDate = today) = listOf(Pot(pay + rent, d(balance), today)).let { outlook(it, regulars(it), Cents.ZERO, now, pull = pull)!! }

    @Test fun bothWaysCoverEveryBill() {
        val usual = at(1300).most
        val o = at(1220)
        assertTrue(o.most < usual)
        val w = ways(o, usual, today)
        assertEquals(o.most, w.gently.perDay)
        val f = w.faster!!
        assertTrue("less for now", f.perDay < o.most)
        assertTrue("and sooner done", f.until < w.gently.until)
        val days = DAYS.between(today, f.until)
        assertTrue("really back", o.after(f.perDay, days, today)!! >= usual)
        assertTrue("and not a day later than needed", days == 1L || o.after(f.perDay, days - 1, today)!! < usual)
    }

    @Test fun keepingToItBringsTheNumberBack() {
        val usual = at(1300).most
        val f = ways(at(1220), usual, today).faster!!
        val days = DAYS.between(today, f.until)
        val during = at(1220, Pull(usual, f.perDay, days, 0))
        assertEquals(f.perDay, during.perDay)
        val after = at(1220, Pull(usual, f.perDay, 0, days), today.plusDays(days))
        assertNull(after.pull)
        assertTrue("${after.perDay.value} is back at ${usual.value}", after.perDay >= usual)
    }

    @Test fun almostNothingIsNotOffered() = assertNull(ways(at(150), d(40), today).faster)

    @Test fun spareLeavesUsualSpendingAndBillsAlone() {
        val o = at(3000)
        val s = o.spare(d(20), today)
        assertTrue(s > Cents.ZERO)
        val left = at(3000 - s.value / 100)
        assertTrue(left.most >= d(20) && !left.isShort)
        assertEquals("nothing when money is tight", Cents.ZERO, at(300).spare(at(300).most, today))
    }

    @Test fun movesAreNotSpending() {
        val chequing = Pot(listOf(e(40, -5, "Kiosk"), e(3, -200, "Transfer Out"), e(3, -50, "TRANSFER TO TFSA"), e(2, -300, "VISA PAYMENT"), e(2, -28, "Kiosk")), d(500), today)
        val savings = Pot(listOf(e(3, 200, "Transfer In")), d(900), today, Kind.SAVINGS)
        assertEquals(d(28), spending(listOf(chequing, savings), emptyList()).between(today.minusDays(7), today))
        assertEquals(d(1), usualDay(listOf(chequing, savings), emptyList()))
        assertNull(usualDay(listOf(Pot(listOf(e(3, -5, "Kiosk")), d(5), today)), emptyList()))
    }

    @Test fun aPaymentToACardBeingClearedIsNotAlsoABill() {
        val payments = listOf(70L, 40L, 10L).map { e(it, -150, "Card Pmt") }
        val card = listOf(70L, 40L, 10L).map { e(it, 150, "Thanks") }
        fun found(planned: Boolean) = regulars(listOf(Pot(payments, d(900), today), Pot(card, d(2000), today, Kind.CARD, d(2000), planned)))
        assertEquals(1, found(false).size)
        assertEquals(0, found(true).size)
        assertNotNull(found(false).first())
    }
}
