package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Plan
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.add
import io.github.jd2005l.budgetcopilot.bank.changedSince
import io.github.jd2005l.budgetcopilot.bank.months
import io.github.jd2005l.budgetcopilot.bank.saysTheSame
import io.github.jd2005l.budgetcopilot.bank.visitSteps
import io.github.jd2005l.budgetcopilot.demo.Demo
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Statement
import io.github.jd2005l.budgetcopilot.money.Went
import io.github.jd2005l.budgetcopilot.money.out
import io.github.jd2005l.budgetcopilot.money.wentTo
import io.github.jd2005l.budgetcopilot.ui.how
import io.github.jd2005l.budgetcopilot.ui.words
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthsTest {
    private val today = LocalDate.of(2026, 6, 4)
    private fun e(day: LocalDate, dollars: Long, name: String) = Entry(day, Cents(dollars * 100), name)
    private fun saved(day: LocalDate, dollars: Long, name: String) = SavedEntry(day.toEpochDay(), dollars * 100, name)

    /** From March 20 through June 3: pay every two weeks, rent, groceries twice a week and a meal out once a week. */
    private val list = buildList {
        for (i in 0L..5L) add(saved(LocalDate.of(2026, 3, 20).plusWeeks(2 * i), 1500, "MADEUP BOOKS LTD PAYROLL DEP"))
        for (m in 4..6) add(saved(LocalDate.of(2026, m, 1), -900, "HILLTOP RENTALS RENT"))
        var d = LocalDate.of(2026, 3, 21)
        while (d < today) {
            add(saved(d, if (d.monthValue == 5) -60L - d.dayOfMonth % 7 else -40L - d.dayOfMonth % 7, "CORNER MARKET 0042"))
            if (d.toEpochDay() % 2 == 0L) add(saved(d, -20L - d.dayOfMonth % 5, "LANTERN CAFE"))
            d = d.plusDays(4)
        }
    }
    private val data = MoneyData(accounts = listOf(Account(list.sortedByDescending { it.day }, 2000_00, today.minusDays(1).toEpochDay(), "CHEQUING-1", Kind.CHEQUING, "Chequing", checked = today.minusDays(1).toEpochDay())), plan = Plan(ready = true))

    @Test fun theBanksWordsSayWhatItWas() {
        fun went(name: String) = wentTo(e(today, -5, name))
        assertEquals(Went.GROCERIES, went("WAL-MART #3012 WALMART"))
        assertEquals(Went.EATING, went("MCDONALD'S #40412"))
        assertEquals(Went.EATING, went("UBER EATS 8005928996"))
        assertEquals(Went.AROUND, went("UBER TRIP"))
        assertEquals(Went.AROUND, went("CANADIAN TIRE GAS BAR"))
        assertEquals(Went.PEOPLE, went("INTERAC E-TRANSFER"))
        assertEquals(Went.PEOPLE, went("ABM WITHDRAWAL"))
        assertEquals(Went.EATING, went("INTERAC PURCHASE A&W 1142"))
        assertEquals("nothing inside another word", Went.OTHER, went("PUBLICATIONS INC"))
        assertEquals(Went.OTHER, went("QWERTY 22"))
    }

    @Test fun aMonthAddsUp() {
        val all = data.months(today)
        assertEquals(listOf(6, 5, 4, 3), all.map { it.from.monthValue })
        assertEquals("only what is known from the first to the last day", listOf(false, true, true, false), all.map { it.whole })
        val may = all[1]
        assertEquals(may.spent, Cents(may.went.sumOf { it.second.out().value }))
        assertEquals(Cents.dollars(900), may.bills)
        assertEquals(Cents.dollars(4500), may.pay)
        assertEquals(Went.GROCERIES, may.went.first().first)
        assertTrue(may.how(all[2], today), Regex("About \\$\\d+ more than April\\. Groceries changed the most: about \\$\\d+ more\\.").matches(may.how(all[2], today)))
        assertTrue(all[2].how(all[3], today).startsWith("There's no whole month before"))
        assertEquals("That's through June 3.", all[0].how(may, today))
    }

    @Test fun nothingIsLeftOutOrCountedTwice() {
        for (d in 0L..40L) {
            val day = LocalDate.of(2026, 1, 20).plusDays(d)
            val demo = Demo.data(day)
            assertTrue(demo.months(day).all { m -> m.spent == Cents(m.went.sumOf { it.second.out().value }) && m.spent >= Cents.ZERO })
        }
    }

    @Test fun whatADownloadBroughtIsToldOnce() {
        val new = Statement(Kind.CHEQUING, listOf(e(today, -30, "CORNER MARKET 0042"), e(today, 1500, "MADEUP BOOKS LTD PAYROLL DEP")), Cents.dollars(3470), today)
        val (after, added) = add(data, "CHEQUING-1", new, today)
        val told = after.changedSince(data, added, today)
        val c = told.latest!!
        assertEquals(2, c.count)
        assertEquals(30_00L, c.spent)
        assertEquals(1500_00L, c.came)
        assertTrue(c.words(Cents.dollars(40)), c.words(Cents.dollars(40)).startsWith("$30 spent besides bills and $1,500 came in. Your number was $"))
        val (more, one) = add(told, "CHEQUING-1", Statement(Kind.CHEQUING, listOf(e(today, -12, "LANTERN CAFE"))), today)
        assertEquals("the next file joins it", 3 to c.was, more.changedSince(told, one, today).latest!!.let { it.count to it.was })
        assertNull("nothing new, nothing to tell", data.changedSince(data, 0, today).latest)
    }

    @Test fun oneFileIsEnoughOnceItSaysTheSame() {
        val have = list.map { Entry(LocalDate.ofEpochDay(it.day), Cents(it.cents), it.name) }
        assertTrue(saysTheSame(have, Statement(Kind.CHEQUING, have.map { it.copy(id = "x${it.hashCode()}") }, Cents.dollars(1))))
        assertFalse("other names", saysTheSame(have, Statement(Kind.CHEQUING, have.map { it.copy(name = it.name.take(7)) }, Cents.dollars(1))))
        assertFalse("no balance", saysTheSame(have, Statement(Kind.CHEQUING, have)))
        assertFalse("nothing to hold it against", saysTheSame(emptyList(), Statement(Kind.CHEQUING, have, Cents.dollars(1))))
        assertEquals(listOf("SIGN_IN", "OPEN CHEQUING-1", "CSV CHEQUING-1", "OFX CHEQUING-1"), visitSteps(data.accounts).map { it.key })
        val steps = visitSteps(data.accounts, quicken = true)
        assertEquals(listOf("SIGN_IN", "OPEN CHEQUING-1", "CSV CHEQUING-1"), steps.map { it.key })
        assertTrue("QFX" in steps.last().say)
    }
}
