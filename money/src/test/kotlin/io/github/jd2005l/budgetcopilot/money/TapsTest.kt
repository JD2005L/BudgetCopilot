package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TapsTest {
    private val today = LocalDate.of(2030, 3, 1)
    private fun d(n: Long) = Cents.dollars(n)
    private fun e(ahead: Long, dollars: Long, name: String) = Entry(today.plusDays(ahead), d(dollars), name)
    private fun tap(ahead: Long, dollars: Long, where: String? = null, at: Long = ahead) = Tap(today.plusDays(ahead), d(dollars), where, at)
    private fun pot(balance: Long, known: Long, vararg e: Entry, kind: Kind = Kind.CHEQUING) = Pot(e.toList(), d(balance), today.plusDays(known), kind)
    /** $30 a day for 10 days, pay after that. */
    private val pay = listOf(e(-32, 1000, "Pay"), e(-18, 1000, "Pay"), e(-4, 1000, "Pay"))
    private fun look(balance: Long, known: Long, vararg taps: Tap) = pot(balance, known, *pay.toTypedArray()).let { p -> outlook(listOf(p), regulars(listOf(p)), Cents.ZERO, today, taps = taps.toList())!! }

    @Test fun onlyMoneyThatWentOut() {
        listOf(
            "Purchase alert. A purchase of $12.40 was made at Imaginary Cafe.",
            "Your debit card was used for a purchase of $1,012.40 at Shop on Mar 1. Your available balance is $400.00.",
            "You spent $9.00 at Kiosk, available credit $200.00.",
            "An Interac e-Transfer of $50.00 to Example Person was sent.",
            "Your bill payment of $80.00 to Example Power has been made.",
            "Your credit card was used for a $20.00 purchase online.",
            "Withdrawal of $60.00 at an ABM.",
        ).forEach { assertTrue(it, wentOut(it)) }
        listOf(
            "A deposit of $1,200.00 was made to your account.",
            "You received an Interac e-Transfer of $50.00.",
            "A purchase of $12.40 at Shop was declined.",
            "Your balance is below $100.00.",
            "Your payment is due. The minimum is $10.00.",
            "A refund of $12.40 was made at Shop.",
            "Your payment of $500.00 to your Visa has been made.",
            "Your statement is ready.",
            "Something about $5.00.",
        ).forEach { assertFalse(it, wentOut(it)) }
    }

    @Test fun aDownloadConfirmsEachOnce() {
        val taps = listOf(tap(-2, 5, "Cafe", 1), tap(-1, 5, "Cafe", 2), tap(-1, 40, "Pretend Diner", 3), tap(0, 12, "Kiosk", 4))
        val p = pot(100, 0, e(-2, -5, "CAFE 12"), e(-1, -48, "PRETEND DINER TORONTO"))
        assertEquals("one coffee, and the kiosk; the diner only got a tip", listOf(2L, 4L), unconfirmed(taps, listOf(p), today).map { it.at })
        assertEquals("what never came is let go", emptyList<Long>(), unconfirmed(taps, listOf(pot(100, 9, e(8, -1, "Other"))), today.plusDays(9)).map { it.at })
    }

    @Test fun billsAreSetAsideAlready() {
        val gym = listOf(-88L, -58L, -29L).map { e(it, -42, "Lakeside Gym") }
        val r = regulars(listOf(pot(100, 0, *gym.toTypedArray())))
        assertEquals(listOf(2L), notBills(listOf(tap(0, 42, null, 1), tap(0, 9, "Gym Cafe", 2)), r, today).map { it.at })
    }

    @Test fun spendingAsPlannedChangesNothing() {
        val plain = look(300, 0)
        val o = look(300, 0, tap(0, 20))
        assertEquals(plain.perDay, o.perDay)
        assertEquals(d(20), o.spentToday)
        assertEquals(plain.perDay - d(20), o.leftToday)
        assertEquals(plain.total - d(20), o.total)
    }

    @Test fun spendingMoreLowersTheRest() {
        val plain = look(300, 0)
        val o = look(300, 0, tap(0, 120))
        assertEquals("ten days, one of them gone", Math.floorDiv(18000L, 9L), o.perDay.value)
        assertEquals(Cents.ZERO, o.leftToday)
        assertTrue(o.perDay < plain.perDay && o.total <= d(180))
        // Days since the download count as spent the usual way, unless alerts say it was more.
        assertEquals(look(300, -3).perDay, look(300, -3, tap(-1, 10)).perDay)
        assertTrue(look(300, -3, tap(-1, 200)).perDay < look(300, -3).perDay)
        // Before the download and not in it: gone in any case.
        assertEquals(look(260, 0).perDay, look(300, 0, tap(-2, 40)).perDay)
        assertTrue(look(300, 0, tap(0, 2000)).isShort)
    }

    @Test fun theCalendarKnowsToo() {
        val p = pot(300, 0, *pay.toTypedArray())
        fun left(vararg t: Tap) = ahead(listOf(p), regulars(listOf(p)), emptyList(), emptyList(), d(10), Floor(d(0), d(0), d(0)), today, today.plusDays(20), t.toList())!!.days[0].left
        assertEquals(d(290), left(tap(0, 4)))
        assertEquals(d(250), left(tap(0, 50)))
        assertEquals(d(250), left(tap(-3, 40)))
    }

    @Test fun aCardPaymentCountsOnce() {
        val before = listOf(e(-40, -200, "SCOTIA VISA PAYMENT"))
        val card = pot(-500, -6, e(-39, 200, "PAYMENT THANK YOU"), e(-10, -500, "Shop"), kind = Kind.CARD)
        fun way(vararg more: Entry, c: Pot = card) = paymentsOnTheWay(listOf(pot(1000, 0, *(before + more).toTypedArray()), c)).values.flatten().map { it.amount }
        assertEquals("all of it", listOf(d(-500)), way(e(-2, -500, "VISA PAYMENT ONLINE")))
        assertEquals("part, by the name that paid it before", listOf(d(-300)), way(e(-2, -300, "SCOTIA VISA PAYMENT")))
        assertEquals("another bank's card", emptyList<Cents>(), way(e(-2, -300, "OTHER BANK VISA")))
        assertEquals("the card knows by now", emptyList<Cents>(), way(e(-2, -500, "VISA PAYMENT"), c = pot(-20, 3, e(-1, 500, "PAYMENT THANK YOU"), kind = Kind.CARD)))
    }
}
