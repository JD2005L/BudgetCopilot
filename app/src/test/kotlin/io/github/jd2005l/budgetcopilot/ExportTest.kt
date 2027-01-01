package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.find
import io.github.jd2005l.budgetcopilot.bank.page
import io.github.jd2005l.budgetcopilot.bank.sheet
import io.github.jd2005l.budgetcopilot.demo.Demo
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportTest {
    private val today = LocalDate.of(2026, 3, 2)
    private val demo = Demo.data(today)
    private val one = demo.accounts.first { it.entries.isNotEmpty() }
    private fun with(vararg e: SavedEntry): MoneyData = demo.copy(accounts = listOf(one.copy(entries = e.toList())))
    private fun entry(name: String, cents: Long, day: LocalDate = today) = one.entries.first().copy(name = name, cents = cents, day = day.toEpochDay())

    @Test fun everyTransactionIsInBoth() {
        val all = demo.accounts.sumOf { it.entries.size }
        assertEquals(all + 1, sheet(demo).trim().lines().size)
        val page = page(demo, today)
        demo.accounts.flatMap { it.entries }.forEach { assertTrue(it.name, page.contains(it.name.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;"))) }
        demo.goals.forEach { assertTrue(it.name, page.contains(it.name)) }
    }

    @Test fun aNameCannotDoAnything() {
        val odd = with(entry("=HYPERLINK(\"x\")", -1205), entry("<script>alert(1)</script>", -5))
        assertTrue(sheet(odd).contains("\"'=HYPERLINK(\"\"x\"\")\""))
        assertTrue(sheet(odd).contains(",-12.05"))
        assertTrue("less than a dollar keeps its sign", sheet(odd).contains(",-0.05"))
        assertFalse(page(odd, today).contains("<script"))
    }

    @Test fun findsByNameAmountAndMonth() {
        val d = with(entry("CORNER MARKET 12", -4250, LocalDate.of(2026, 1, 9)), entry("CORNER MARKET 12", -1250, LocalDate.of(2026, 2, 9)), entry("NORTH PHONE", -142500, LocalDate.of(2026, 2, 3)))
        fun found(t: String) = d.find(t).map { it.second.cents }
        assertEquals(listOf(-1250L, -4250L), found("market"))
        assertEquals(listOf(-4250L), found("42.50"))
        assertEquals(listOf(-4250L), found("$42"))
        assertEquals(listOf(-142500L), found("$1,425.00"))
        assertEquals(listOf(-4250L), found("Corner january"))
        assertEquals(listOf(-142500L), found("feb 3"))
        assertTrue(found("  ").isEmpty() && found("elsewhere").isEmpty())
    }

    @Test fun notesLeaveOutWhatAnErrorSaid() {
        val text = Notes.trace(IllegalStateException("CORNER MARKET 42.50", RuntimeException("secret")))
        assertTrue(text.contains("IllegalStateException") && text.contains("RuntimeException"))
        assertFalse(text.contains("MARKET") || text.contains("secret"))
    }
}
