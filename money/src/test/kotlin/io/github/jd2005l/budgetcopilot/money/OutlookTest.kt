package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OutlookTest {
    private fun day(m: Int, d: Int) = LocalDate.of(2030, m, d)
    private fun d(n: Long) = Cents.dollars(n)
    private fun e(on: LocalDate, dollars: Long, name: String) = Entry(on, d(dollars), name)

    /** Paid every second Friday, never quite the same. */
    private val pay = listOf(1480L, 1395L, 1510L, 1420L).mapIndexed { i, a -> e(day(1, 11).plusWeeks(2L * i), a, "PRETEND PAY 00${i}42") }
    private val phone = listOf(65L, 65L, 71L).mapIndexed { i, a -> e(day(1, 20).plusMonths(i.toLong()), -a, "Phone Example") }
    private val rent = listOf(day(1, 1), day(2, 1), day(3, 1)).map { e(it, -1150, "Rent Example") }

    private fun pot(entries: List<Entry>, balance: Long?, knownTo: LocalDate, kind: Kind = Kind.CHEQUING, carried: Long? = null) =
        Pot(entries, balance?.let(::d), knownTo, kind, carried?.let(::d))

    private fun only(entries: List<Entry>, knownTo: LocalDate) = regulars(listOf(pot(entries, 0, knownTo))).single()

    @Test fun findsPayThatIsNeverTheSame() {
        val r = only(pay, day(2, 23))
        assertEquals(Rhythm.TWO_WEEKS, r.rhythm)
        assertTrue(r.income && r.varies)
        assertEquals("the low side", d(1395), r.estimate)
        assertEquals(day(3, 8), r.next())
    }

    @Test fun billsAreGuessedHighAndGoBackToTheirUsualDay() {
        val r = only(listOf(e(day(1, 20), -65, "Phone"), e(day(2, 20), -66, "Phone"), e(day(3, 17), -71, "Phone")), day(3, 18))
        assertEquals(Rhythm.MONTHLY, r.rhythm)
        assertEquals(d(71), r.estimate)
        assertEquals(day(4, 20), r.next())
    }

    @Test fun earlyRentIsNotExpectedAgainDaysLater() {
        val r = only(listOf(e(day(1, 1), -1150, "Rent"), e(day(2, 1), -1150, "Rent"), e(day(2, 27), -1150, "Rent")), day(2, 28))
        assertEquals(day(4, 1), r.next())
    }

    @Test fun payMovedForAHolidayGoesBackToItsWeekday() {
        val r = only(pay + e(day(3, 6), 1310, "PRETEND PAY 00942"), day(3, 7))
        assertEquals(day(3, 22), r.next())
        assertEquals(d(1395), r.lastGuess)
    }

    @Test fun theThirtyFirstStaysInTheMonth() {
        val r = only(listOf(e(day(1, 31), -20, "Gym"), e(day(2, 28), -20, "Gym"), e(day(3, 31), -20, "Gym")), day(4, 1))
        assertEquals(listOf(day(4, 30), day(5, 31)), r.expected(day(6, 1)).map { it.day })
    }

    @Test fun twiceAMonthIsNotEveryTwoWeeks() {
        val days = listOf(day(1, 15), day(1, 31), day(2, 15), day(2, 28), day(3, 15))
        val r = only(days.map { e(it, 1200, "Pay") }, day(3, 16))
        assertEquals(Rhythm.TWICE_A_MONTH, r.rhythm)
        assertEquals(listOf(day(3, 31), day(4, 15), day(4, 30)), r.expected(day(5, 1)).map { it.day })
    }

    private fun paid(vararg on: LocalDate) = only(on.map { e(it, 1200, "Pay") }, on.last().plusDays(1)).expected(on.last().plusDays(33)).map { it.day }

    @Test fun payKeepsToItsTwoDaysOfTheMonth() {
        // The 31st of March is a Sunday: paid on the Friday before, and back to the last day after.
        assertEquals(listOf(day(4, 15), day(4, 30)), paid(day(1, 15), day(1, 31), day(2, 15), day(2, 28), day(3, 15), day(3, 29)))
        assertEquals(listOf(day(3, 14), day(3, 28)), paid(day(1, 14), day(1, 28), day(2, 14), day(2, 28)))
        // The first came a day early, in the month before.
        assertEquals(listOf(day(3, 16), day(4, 1)), paid(day(1, 1), day(1, 16), day(2, 1), day(2, 16), day(2, 28)))
    }

    @Test fun theSumShownIsTheNumber() {
        val r = java.util.Random(7)
        repeat(300) { n ->
            val known = day(3, 10)
            val today = known.plusDays(r.nextInt(6).toLong())
            val entries = listOf(
                e(day(1, 12), 1000L + r.nextInt(900), "Pay"), e(day(1, 26), 1500, "Pay"), e(day(2, 9), 1500, "Pay"), e(day(2, 23), 1500, "Pay"), e(day(3, 9), 1500, "Pay"),
                e(day(1, 20), -900, "Rent"), e(day(2, 20), -900, "Rent"),
            )
            val pots = listOf(Pot(entries, d(300L + r.nextInt(4000)), known), Pot(listOf(e(day(3, 1), -50, "Shop")), d(-r.nextInt(400).toLong()), known, Kind.CARD))
            val savings = if (r.nextBoolean()) listOf(Saving(d(r.nextInt(300).toLong()), d(r.nextInt(80).toLong()), d(500))) else emptyList()
            val taps = List(r.nextInt(3)) { Tap(today.minusDays(r.nextInt(4).toLong()), d(5L + r.nextInt(90)), "Shop", it.toLong()) }
            val pull = if (r.nextInt(4) == 0) Pull(d(60), d(10), 3, r.nextInt(3).toLong()) else null
            val o = outlook(pots, regulars(pots), d(r.nextInt(500).toLong()), today, savings, pull = pull, taps = taps, usual = d(r.nextInt(60).toLong()))!!
            val sum = o.sum!!
            assertEquals("$n", o.most, Cents(maxOf(0, Math.floorDiv(sum.left.value, sum.days))))
        }
    }

    @Test fun aTransferIsPairedOneTime() {
        val a = pot(listOf(e(day(1, 2), -100, "Out"), e(day(1, 4), -100, "Out again")), 0, day(1, 9))
        val b = pot(listOf(e(day(1, 4), 100, "In")), 0, day(1, 9))
        val c = pot(listOf(e(day(1, 2), 100, "In there"), e(day(1, 5), 100, "From someone")), 0, day(1, 9))
        assertEquals(setOf("Out", "Out again", "In", "In there"), moves(listOf(a, b, c)).map { it.name }.toSet())
    }

    @Test fun shoppingIsNotABill() {
        val groceries = listOf(82L, 34L, 120L, 57L, 90L).mapIndexed { i, a -> e(day(1, 5).plusDays(7L * i), -a, "Made Up Grocer") }
        val coffee = listOf(0L, 1, 4, 5, 11, 12).map { e(day(2, 1).plusDays(it), -4, "Imaginary Cafe") }
        assertEquals(emptyList<Regular>(), regulars(listOf(pot(groceries + coffee, 0, day(2, 14)))))
    }

    @Test fun oneThatStoppedIsLetGo() {
        assertEquals(1, regulars(listOf(pot(rent, 0, day(4, 3)))).size)
        assertEquals(0, regulars(listOf(pot(rent, 0, day(5, 20)))).size)
    }

    @Test fun whatSomeoneSaysWins() {
        val once = listOf(e(day(3, 2), -40, "Club"))
        assertEquals(emptyList<Regular>(), regulars(listOf(pot(once, 0, day(3, 3)))))
        assertEquals(day(4, 2), regulars(listOf(pot(once, 0, day(3, 3))), mapOf("-club" to Choice(rhythm = Rhythm.MONTHLY))).single().next())
        assertEquals("doesn't vanish", 1, regulars(listOf(pot(rent, 0, day(3, 30))), mapOf("-rent example" to Choice(rhythm = Rhythm.WEEKLY))).size)
        assertEquals(emptyList<Regular>(), regulars(listOf(pot(rent, 0, day(3, 3))), mapOf("-rent example" to Choice(off = true))))
    }

    @Test fun payingTheCardIsNotABillBecauseTheCardIsCounted() {
        val card = pot(listOf(e(day(1, 6), 300, "Payment"), e(day(2, 6), 310, "Payment")), 200, day(2, 20), Kind.CARD)
        val from = listOf(e(day(1, 5), -300, "Transfer"), e(day(2, 5), -310, "Transfer"), e(day(3, 5), -305, "Transfer"))
        assertEquals(1, regulars(listOf(pot(from, 900, day(3, 6)), pot(emptyList(), null, day(3, 6), Kind.CARD))).size)
        assertEquals(0, regulars(listOf(pot(from.take(2), 900, day(2, 20)), card)).size)
        val named = from.map { it.copy(name = "Example Visa payment") }
        assertEquals(0, regulars(listOf(pot(named, 900, day(3, 6)), card)).size)
        assertEquals("a card that is being paid down", 1, regulars(listOf(pot(named, 900, day(3, 6)), pot(emptyList(), 4000, day(3, 6), Kind.CARD, carried = 4000))).size)
    }

    @Test fun movingMoneyInIsNotPay() {
        val out = (0L..3).map { e(day(1, 3).plusMonths(it), -200, "To chequing") }
        val into = (0L..3).map { e(day(1, 3).plusMonths(it), 200, "From savings") }
        assertEquals(emptyList<Regular>(), regulars(listOf(pot(into, 0, day(4, 5)), pot(out, 0, day(4, 5), Kind.SAVINGS))))
    }

    private fun look(entries: List<Entry>, balance: Long, knownTo: LocalDate, today: LocalDate = knownTo, cushion: Long = 0): Outlook {
        val pots = listOf(pot(entries, balance, knownTo))
        return outlook(pots, regulars(pots), d(cushion), today)!!
    }

    @Test fun aSimplePayPeriod() {
        // Paid February 22 and next on March 8; nothing due in between.
        val o = look(pay, 1000, day(2, 26), cushion = 100)
        assertEquals(day(3, 8), o.payday!!.day)
        assertEquals(Cents(90_00), o.perDay)
        assertEquals(d(900), o.total)
        assertEquals(Cents.ZERO, o.held)
    }

    @Test fun aBigBillAfterPaydayIsSavedForNow() {
        val weekly = (0L..5).map { e(day(1, 18).plusWeeks(it), 400, "Weekly pay") }
        val o = look(weekly + rent.take(2) , 900, day(2, 23))
        // Rent of 1,150 on March 1 comes before the pay of March 8: 900 + 400 - 1,150 has to last 13 days.
        assertEquals(day(3, 1), o.payday!!.day)
        assertEquals(Cents(150_00 / 13), o.perDay)
        assertEquals("Rent Example", o.heldFor!!.regular.name)
        assertTrue(o.held > d(800))
    }

    @Test fun theRealAmountReplacesTheEstimate() {
        val before = look(pay + phone.take(2), 1000, day(3, 1).minusDays(1))
        assertEquals(d(65), before.bills.first { it.regular.name.startsWith("Phone") }.amount)
        val after = look(pay + e(day(3, 8), 1475, "PRETEND PAY 00942") + phone, 2300, day(3, 21))
        assertEquals("the pay before it is old news", listOf("Phone Example"), after.news.map { it.name })
        val r = after.news.first { it.name == "Phone Example" }
        assertEquals(d(65), r.lastGuess)
        assertEquals("the next guess has learned", d(71), r.estimate)
    }

    @Test fun aLateBillStaysSetAsideAndLatePayIsNotSpent() {
        val o = look(pay + phone.take(2), 300, day(3, 9))
        assertEquals("pay was due on the 8th, and is given until the 12th", day(3, 8), o.payday!!.day)
        assertEquals(d(100), o.perDay)
        val late = look(phone.take(2), 1000, day(3, 22))
        assertEquals(day(3, 20), late.bills.first().day)
        assertEquals("that one and the next, a month later", Cents((1000 - 130) * 100L / 30), late.perDay)
        val weeks = look(phone.take(2), 1000, day(4, 2))
        assertEquals("its money is never freed by itself", listOf(day(3, 20), day(4, 20)), weeks.bills.take(2).map { it.day })
        assertEquals(d((1000 - 130) / 30), weeks.perDay)
        val said = regulars(listOf(pot(phone.take(2), 1000, day(4, 2))), mapOf("-phone example" to Choice(skipped = day(3, 20))))
        assertEquals("paid another way", day(4, 20), said.single().expected(day(4, 30)).single().day)
        val long = pot(phone.take(2), 1000, day(5, 10))
        assertEquals("nobody ever confirmed it", 0, regulars(listOf(long)).size)
        assertEquals("somebody did", day(4, 20), regulars(listOf(long), mapOf("-phone example" to Choice(sure = true))).single().overdue())
    }

    @Test fun daysWithoutADownloadCountAsUsual() {
        val p = pot(phone.take(2), 1000, day(2, 20))
        fun at(usual: Long) = outlook(listOf(p), regulars(listOf(p)), Cents.ZERO, day(3, 2), usual = d(usual))!!
        assertEquals("less than the number changes nothing", at(0).perDay, at(5).perDay)
        assertTrue("more than the number does", at(60).perDay < at(0).perDay)
        assertEquals("until a download shows it", outlook(listOf(p), regulars(listOf(p)), Cents.ZERO, day(2, 20), usual = d(60))!!.perDay, outlook(listOf(p), regulars(listOf(p)), Cents.ZERO, day(2, 20))!!.perDay)
    }

    @Test fun aFullAccountIsNotAllForThisWeek() {
        // 5,000 until March 8 would be 500 a day, and then the pay alone would have to do.
        assertTrue(look(pay, 5000, day(2, 26)).perDay < d(250))
    }

    @Test fun oldTransactionsDontMakeTheNumberGrow() {
        val fresh = look(pay, 900, day(2, 25), today = day(2, 26))
        val stale = look(pay, 900, day(2, 25), today = day(3, 4))
        assertEquals(fresh.perDay, stale.perDay)
        assertEquals(Cents(fresh.perDay.value * 4), stale.total)
    }

    @Test fun sayingItIsShortAndByHowMuch() {
        val o = look(pay + rent.take(2), 700, day(2, 26))
        assertEquals(Cents.ZERO, o.perDay)
        assertEquals(d(450), o.short)
        assertEquals(day(3, 8), o.shortBy)
    }

    @Test fun withoutRegularPayTheMoneyLastsAMonth() {
        val o = look(rent, 2050, day(3, 5))
        assertNull(o.payday)
        assertEquals(Cents(900_00 / 30), o.perDay)
    }

    @Test fun cardsCountAndACarriedBalanceOnlyWhenItGrows() {
        fun with(owed: Long?, carried: Long?) = listOf(pot(pay, 500, day(2, 26)), pot(emptyList(), owed, day(2, 26), Kind.CARD, carried)).let { outlook(it, regulars(it), Cents.ZERO, day(2, 26)) }
        assertEquals(d(30), with(200, null)!!.perDay)
        assertEquals("either sign", d(30), with(-200, null)!!.perDay)
        assertEquals(d(50), with(4000, 4000)!!.perDay)
        assertEquals(d(45), with(4050, 4000)!!.perDay)
        assertNull("not knowing what is owed is not the same as nothing", with(null, null))
        assertNotNull(missingBalance(listOf(pot(pay, null, day(2, 26)))))
    }
}
