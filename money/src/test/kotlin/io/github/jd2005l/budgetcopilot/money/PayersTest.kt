package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PayersTest {
    private val today = LocalDate.of(2026, 12, 31)
    private fun e(ago: Long, dollars: Long, name: String) = Entry(today.minusDays(ago), Cents.dollars(dollars), name)
    private fun every(days: Long, from: Long, to: Long, dollars: Long, name: String) = generateSequence(from) { it - days }.takeWhile { it >= to }.map { e(it, dollars, name) }.toList()
    private fun pot(vararg lists: List<Entry>) = listOf(Pot(lists.toList().flatten().sortedByDescending { it.date }, Cents.dollars(900), today))
    private fun ask(pots: List<Pot>, said: Map<String, Answered> = emptyMap()) = newPayers(pots, regulars(pots), said)
    private val old = every(14, 200, 46, 1400, "PRETENDPAY 0042")

    @Test fun someoneNewIsAskedAbout() {
        val p = ask(pot(old, every(14, 30, 2, 1600, "NEWPLACE PAYROLL"))).single()
        assertEquals("NEWPLACE PAYROLL", p.name)
        assertEquals(3, p.run.size)
        assertEquals(Rhythm.TWO_WEEKS, p.rhythm)
        assertEquals(Pay.JOB, p.pay)
        assertFalse(p.back)
    }

    @Test fun theFirstDepositIsEnough() = assertEquals(1, ask(pot(old, listOf(e(1, 1300, "OTHER EMPLOYER INC")))).size)

    @Test fun insuranceIsRecognised() {
        assertEquals(Pay.EI, ask(pot(old, listOf(e(1, 1100, "EMPLOYMENT INSURANCE")))).single().pay)
        assertEquals(Pay.EI, payOf("EI CANADA"))
        assertEquals(Pay.JOB, payOf("EINSTEIN BAGELS PAYROLL"))
        assertEquals(Pay.OTHER, payOf("CANADA CHILD BENEFIT"))
    }

    @Test fun payFromTheStartOfTheHistoryIsNotNew() = assertTrue(ask(pot(every(14, 200, 4, 1400, "PRETENDPAY"))).isEmpty())

    @Test fun moneyFromFriendsRefundsAndSmallThingsAreLeftAlone() {
        val steady = every(14, 200, 4, 1400, "PRETENDPAY")
        assertTrue(ask(pot(steady, listOf(e(5, 900, "INTERAC E-TRANSFER JO"), e(6, 800, "REFUND SHOP"), e(7, 40, "SMALL THING"), e(9, 700, "TAX REFUND")))).isEmpty())
    }

    @Test fun oneThatStoppedLongAgoIsNotAskedAbout() = assertTrue(ask(pot(old, every(14, 130, 60, 1600, "NEWPLACE PAYROLL"), every(14, 40, 2, 1400, "PRETENDPAY 0042"))).isEmpty())

    @Test fun anAnswerIsKept() {
        val pots = pot(old, every(14, 30, 2, 1600, "NEWPLACE PAYROLL"))
        val key = ask(pots).single().key
        assertTrue(ask(pots, mapOf(key to Answered(false, today, null))).isEmpty())
        assertTrue(ask(pots, mapOf(key to Answered(true, today, null))).isEmpty())
    }

    @Test fun anOldEmployerCanComeBack() {
        val pots = pot(every(14, 300, 200, 1400, "PRETENDPAY"), every(14, 190, 20, 1500, "NEWPLACE PAYROLL"), listOf(e(3, 1450, "PRETENDPAY")))
        val key = keyOf(e(3, 1450, "PRETENDPAY"))
        val p = ask(pots, mapOf(key to Answered(false, today.minusDays(250), today.minusDays(200)), keyOf(e(1, 1, "NEWPLACE PAYROLL")) to Answered(false, today.minusDays(150), null))).single()
        assertEquals(key, p.key)
        assertTrue(p.back)
        assertEquals(1, p.run.size)
    }

    @Test fun oneLastPayAfterTheEndSaysNothing() {
        val key = keyOf(old[0])
        val pots = pot(old, listOf(e(30, 600, "PRETENDPAY 0042")), every(14, 32, 4, 1600, "NEWPLACE PAYROLL"))
        val said = mapOf(key to Answered(false, null, today.minusDays(46)), "+newplace payroll" to Answered(false, today, null))
        assertTrue(ask(pots, said).isEmpty())
    }

    @Test fun aShortFirstPayDoesNotPullTheEstimateDown() {
        val pots = pot(listOf(e(30, 400, "NEWPLACE PAYROLL"), e(16, 1600, "NEWPLACE PAYROLL"), e(2, 1600, "NEWPLACE PAYROLL")))
        assertEquals(Cents.dollars(1600), regulars(pots, mapOf("+newplace payroll" to Choice(rhythm = Rhythm.TWO_WEEKS, since = today.minusDays(30)))).single().estimate)
    }

    @Test fun latePayIsNoticedAfterAWeek() {
        fun r(ago: Long) = regulars(pot(every(14, 200 + ago, ago, 1400, "PRETENDPAY"))).single()
        assertFalse(r(15).missed())
        assertTrue(r(22).missed())
    }
}
