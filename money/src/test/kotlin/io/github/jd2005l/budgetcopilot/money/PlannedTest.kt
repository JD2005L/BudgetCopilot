package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannedTest {
    private val today = LocalDate.of(2030, 3, 10)
    private fun d(dollars: Long) = Cents.dollars(dollars)
    private fun e(on: LocalDate, dollars: Long, name: String) = Entry(on, d(dollars), name)
    private fun e(month: Int, day: Int, dollars: Long, name: String) = e(LocalDate.of(2030, month, day), dollars, name)
    private fun pot(vararg e: Entry, known: LocalDate = today) = Pot(e.toList(), d(2000), known)
    private fun every(months: Long, times: Int, dollars: Long, name: String) = (0L until times).map { e(today.minusDays(3).minusMonths(it * months), dollars, name) }.toTypedArray()

    @Test fun billsThatComeSeldomAreFound() {
        for ((months, rhythm) in listOf(2L to Rhythm.TWO_MONTHS, 3L to Rhythm.THREE_MONTHS, 6L to Rhythm.SIX_MONTHS, 12L to Rhythm.YEARLY)) {
            val r = regulars(listOf(pot(*every(months, 3, -240, "Pretend Water")))).single()
            assertEquals(rhythm, r.rhythm)
            assertEquals(today.minusDays(3).plusMonths(months), r.next())
            assertEquals("two visits to a shop aren't a bill", 0, regulars(listOf(pot(*every(months, 2, -240, "Pretend Shoes")))).size)
            assertEquals("two payments to an insurer are", 1, regulars(listOf(pot(*every(months, 2, -240, "Pretend Insurance")))).size)
            assertEquals("a benefit every few months isn't pay", 0, regulars(listOf(pot(*every(months, 4, 240, "Pretend Benefit")))).size)
        }
        assertEquals(Rhythm.MONTHLY, regulars(listOf(pot(*every(1, 4, -240, "Pretend Water")))).single().rhythm)
    }

    @Test fun rentByTransferCountsOnce() {
        val rent = Planned("1", "Rent", d(900), LocalDate.of(2030, 2, 1), Rhythm.MONTHLY)
        val other = e(2, 20, -40, "Interac e-Transfer")
        fun of(vararg e: Entry) = rent.regular(listOf(pot(*e)), mutableSetOf())!!
        assertEquals("nothing paid yet", LocalDate.of(2030, 2, 1), of(other).due)
        assertEquals("the last one that didn't come stays", LocalDate.of(2030, 3, 1), of(other).overdue())
        val both = arrayOf(other, e(2, 2, -900, "Interac e-Transfer"), e(3, 1, -900, "Interac e-Transfer"))
        val r = of(*both)
        assertEquals(LocalDate.of(2030, 4, 1), r.due)
        assertNull(r.overdue())
        assertEquals(listOf(LocalDate.of(2030, 4, 1)), r.expected(LocalDate.of(2030, 4, 20)).map { it.day })
        assertEquals("rent isn't everyday spending, the other transfer is", listOf(other), spending(listOf(pot(*both)), listOf(r)))
        assertEquals("one skipped", LocalDate.of(2030, 4, 1), Planned("1", "Rent", d(900), LocalDate.of(2030, 3, 1), Rhythm.MONTHLY, LocalDate.of(2030, 3, 1)).regular(listOf(pot(other)), mutableSetOf())!!.expected(LocalDate.of(2030, 4, 20)).single().day)
    }

    @Test fun twoThatCostTheSameNeedTwoPayments() {
        val used = mutableSetOf<Entry>()
        val pots = listOf(pot(e(3, 5, -150, "Somewhere")))
        val (a, b) = listOf("1", "2").map { Planned(it, "Thing $it", d(150), LocalDate.of(2030, 3, 5), null).regular(pots, used) }
        assertNull("paid, and it doesn't come back", a)
        assertNotNull(b)
    }

    @Test fun aSmallAmountNeedsItsName() {
        fun paid(name: String) = Planned("1", "Chess club", d(20), LocalDate.of(2030, 3, 5), null).regular(listOf(pot(e(3, 5, -20, name))), mutableSetOf()) == null
        assertFalse(paid("Corner Market"))
        assertTrue(paid("CHESS ASSOCIATION"))
    }

    @Test fun oneFoundAndTypedCountsOnce() {
        val p = pot(e(1, 15, -95, "Example Internet"), e(2, 15, -95, "Example Internet"))
        val typed = Planned("1", "Internet", d(95), LocalDate.of(2030, 3, 15), Rhythm.MONTHLY).regular(listOf(p), mutableSetOf())!!
        assertEquals(listOf("Internet"), together(regulars(listOf(p)), listOf(typed)).map { it.name })
        val other = Planned("2", "Dance", d(95), LocalDate.of(2030, 3, 28), Rhythm.MONTHLY).regular(listOf(p), mutableSetOf())!!
        assertEquals(2, together(regulars(listOf(p)), listOf(other)).size)
    }

    @Test fun aYearlyBillIsThereInTime() {
        val pay = (0L..5).map { e(today.minusDays(2).minusWeeks(2 * it), 1000, "Pretend Pay") }.toTypedArray()
        val due = LocalDate.of(2030, 9, 1)
        for (weeks in 0L..22L step 2) {
            val now = today.plusWeeks(weeks)
            val seen = (0L..weeks / 2).map { e(today.minusDays(2).plusWeeks(2 * it), 1000, "Pretend Pay") }
            val main = mainPay(regulars(listOf(pot(*pay.drop(1).toTypedArray(), *seen.toTypedArray(), known = now))))
            val s = aside(d(1200), today, due, main, now)
            val times = paydays(main, now, due.minusDays(1)).size
            assertTrue("$weeks weeks", s.held.value + s.each.value * times >= 1200_00)
            assertEquals(1200_00L, s.held.value + s.left.value)
            if (weeks == 0L) assertEquals("nothing yet on the day it's added", Cents.ZERO, s.held)
        }
    }

    @Test fun theSameOneFromBothKindsOfFile() {
        val csv = listOf(e(3, 5, -12, "Example Cafe 12"), e(3, 6, -12, "Example Cafe 12"), e(3, 7, -40, "Example Books"))
        val qfx = listOf(e(3, 5, -12, "Example Cafe").copy(id = "a"), e(3, 6, -12, "Example Cafe").copy(id = "b"), e(3, 8, -40, "Example Books").copy(id = "c"))
        assertEquals(3, merge(csv, qfx).size)
        assertEquals(3, merge(qfx, csv).size)
        assertEquals("two days with the same coffee stay two", 2, merge(listOf(csv[0]), listOf(csv[1])).size)
    }

    @Test fun aFileThatDoesNotSayIsTurnedDown() {
        fun read(text: String) = readBankFile(text.toByteArray(), Kind.CHEQUING)
        val french = "Date,Description,Retraits,Dépôts,Solde\n2030-03-01,Achat Exemple,12.40,,100.00\n2030-03-02,Paie Exemple,,900.00,1000.00"
        assertEquals(listOf(-1240L, 90000L), read(french).statements[0].entries.map { it.amount.value })
        val silent = "Date,Libellé,Montant\n" + (1..5).joinToString("\n") { "2030-03-0$it,Exemple $it,1$it.40" }
        try {
            read(silent)
            throw AssertionError("it was read")
        } catch (_: UnreadableFile) {
        }
    }
}
