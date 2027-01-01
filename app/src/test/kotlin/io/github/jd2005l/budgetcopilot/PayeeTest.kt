package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Plan
import io.github.jd2005l.budgetcopilot.bank.Said
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.add
import io.github.jd2005l.budgetcopilot.bank.called
import io.github.jd2005l.budgetcopilot.bank.counted
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.named
import io.github.jd2005l.budgetcopilot.bank.payers
import io.github.jd2005l.budgetcopilot.bank.plainName
import io.github.jd2005l.budgetcopilot.bank.say
import io.github.jd2005l.budgetcopilot.bank.seen
import io.github.jd2005l.budgetcopilot.bank.unseen
import io.github.jd2005l.budgetcopilot.demo.Demo
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Rhythm
import io.github.jd2005l.budgetcopilot.money.Statement
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The payee on the bank's line is who it is: one name for all its lines, and never mixed with another payee. */
class PayeeTest {
    private val today = LocalDate.now()
    private fun s(ago: Long, dollars: Long, name: String) = SavedEntry(today.minusDays(ago).toEpochDay(), dollars * 100, name)
    private fun every(days: Long, from: Long, to: Long, dollars: Long, name: String) = generateSequence(from) { it - days }.takeWhile { it >= to }.map { s(it, dollars, name) }.toList()
    private fun data(vararg lists: List<SavedEntry>, said: Map<String, Said> = emptyMap()) = MoneyData(
        accounts = listOf(Account(lists.toList().flatten().sortedByDescending { it.day }, 900_00, today.toEpochDay(), "CHEQUING-1", Kind.CHEQUING, "Chequing", checked = today.toEpochDay())),
        plan = Plan(ready = true, said = said),
    )
    private fun MoneyData.counts() = counted(figures(today).found)

    @Test fun twoEmployersWithTheSameAmountsAndDaysStayApart() {
        val d = data(every(14, 130, 4, 1400, "MADEUP BAKERY PAYROLL"), every(14, 130, 4, 1400, "PRETEND BOOKS PAYROLL"))
        assertEquals(setOf("Madeup Bakery", "Pretend Books"), d.counts().map { it.name }.toSet())
        assertEquals(20, d.counts().sumOf { it.seen.size })
    }

    @Test fun aReferenceInTheLineDoesNotMakeItSomeoneElse() {
        val d = data(every(14, 130, 4, 1400, "x").mapIndexed { i, e -> e.copy(name = "PRETEND BOOKS A${i}F7K PAYROLL") })
        assertEquals(10, d.counts().single().seen.size)
        assertEquals(1, d.unseen(today).size)
    }

    @Test fun whatWasSaidBeforeTheUpdateIsKept() {
        val d = data(every(30, 95, 5, -60, "MADEUP GYM B2K9Q FEE"), said = mapOf("-madeup gym b k q fee" to Said(name = "The gym"))).upToDate()
        assertEquals("The gym", d.counts().single().name)
        assertEquals(d, d.upToDate())
        assertTrue(d.unseen(today).isEmpty())
    }

    @Test fun namingOneLineNamesThemAll() {
        val d = data(every(14, 130, 4, 1400, "MADEUP BAKERY PAYROLL"), listOf(s(40, -210, "SOMETOWN WATER"))).named("-sometown water", "Water", today)
        val water = d.plan.said.getValue("-sometown water")
        assertEquals("Water", water.name)
        assertEquals(Rhythm.MONTHLY, water.rhythm)
        assertEquals("Water", d.counts().single { !it.income }.name)
        val next = add(d, "CHEQUING-1", Statement(Kind.CHEQUING, listOf(Entry(today.minusDays(9), Cents.dollars(-215), "SOMETOWN WATER 0091")))).first
        assertEquals(2, next.counts().single { it.name == "Water" }.seen.size)
    }

    @Test fun anEmployerTheBankHidesCanBeNamedAndIsAskedAbout() {
        val d = data(every(14, 130, 4, 1400, "MADEUP BAKERY PAYROLL"), listOf(s(2, 700, "E-TRANSFER 881 SOMEONE")))
        assertTrue(d.payers(today).isEmpty())
        val named = d.named("+e transfer someone", "Pretend Cleaning", today)
        assertEquals("Pretend Cleaning", named.payers(today).single().name)
    }

    @Test fun theSameNameJoinsThemUnlessTheyComeTogether() {
        val d = data(every(14, 130, 60, 1400, "OLDWORDS PAYROLL"), every(14, 46, 4, 1400, "NEWWORDS PAYROLL"), every(30, 95, 5, -60, "INSURER ONE"), every(30, 95, 5, -90, "INSURER TWO"))
            .named("+oldwords payroll", "Bakery", today).named("-insurer one", "Insurance", today)
        val one = d.named("+newwords payroll", "bakery ", today)
        assertEquals(10, one.figures(today).found.single { it.income }.seen.size)
        // The next one goes along.
        val next = add(one, "CHEQUING-1", Statement(Kind.CHEQUING, listOf(Entry(today, Cents.dollars(1400), "NEWWORDS PAYROLL")))).first
        assertEquals(11, next.figures(today).found.single { it.income }.seen.size)
        assertNull(d.called("-insurer two", "Insurance", today))
        assertEquals(2, d.named("-insurer two", "Insurance", today).counts().count { !it.income })
    }

    @Test fun whatIsFoundIsShownOnce() {
        val d = data(every(14, 130, 4, 1400, "MADEUP BAKERY PAYROLL"), every(30, 95, 5, -60, "MADEUP GYM"))
        val first = d.unseen(today)
        assertEquals(setOf("Madeup Bakery", "Madeup Gym"), first.map { it.name }.toSet())
        val yes = d.seen(first.map { it.key }, today)
        assertTrue(yes.unseen(today).isEmpty())
        // A new one in a later file is asked about by itself, and a no is kept.
        val more = add(yes, "CHEQUING-1", Statement(Kind.CHEQUING, every(30, 62, 2, -35, "STREAMING THING").map { Entry(LocalDate.ofEpochDay(it.day), Cents(it.cents), it.name) })).first
        assertEquals("Streaming Thing", more.unseen(today).single().name)
        assertTrue(more.say("-streaming thing") { it.copy(off = true) }.unseen(today).isEmpty())
    }

    @Test fun someoneNewInAShortHistoryIsAskedAbout() =
        assertEquals("Pretend Books", data(every(14, 46, 18, 1400, "MADEUP BAKERY PAYROLL"), every(14, 24, 10, 900, "PRETEND BOOKS PAYROLL")).payers(today).single().name)

    @Test fun theFirstGuessAtANameIsThePayee() {
        assertEquals("Acme Foods", plainName("PAYROLL DEP. ACME FOODS INC"))
        assertEquals("Prairie Mobile", plainName("PRAIRIE MOBILE 88121 PREAUTH PMT"))
        assertEquals("Sometown Gym", plainName("SOMETOWN GYM A12K5Q PREAUTH PMT"))
        assertEquals("Payroll Deposit", plainName("PAYROLL DEPOSIT"))
        assertEquals("Hilltop Properties Rent", plainName("HILLTOP PROPERTIES RENT"))
    }

    @Test fun theExampleHasSomethingToAskOnAnyDay() {
        for (n in 0L..40) {
            val on = today.plusDays(n)
            val d = Demo.data(on)
            assertEquals("$on", "Riverside Cafe", d.payers(on).single().name)
            assertEquals("$on", "Lakeside Gym", d.unseen(on).single().name)
            assertEquals("$on", "Northwind Books", d.counted(d.figures(on).found).single { it.income }.name)
        }
    }
}
