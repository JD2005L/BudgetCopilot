package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RespTest {
    private val today = LocalDate.of(2026, 10, 1)
    private fun put(dollars: Long, year: Int = 2026) = LocalDate.of(year, 3, 1) to Cents.dollars(dollars)
    private fun d(n: Long) = Cents.dollars(n)

    @Test fun aFifthComesUpToFiveHundredAYear() {
        val g = respGrant(2026, d(0), 2026, listOf(put(1000)), today)
        assertEquals(d(200), g.coming)
        assertEquals(d(300), g.more)
        assertEquals(d(1500), g.put)
        assertEquals(d(0), respGrant(2026, d(0), 2026, listOf(put(9000)), today).more)
    }

    @Test fun oneMissedYearCanBeCaughtUpAtATime() {
        // Four years of room, nothing used: still no more than 1000 in one year.
        assertEquals(d(1000), respGrant(2023, d(0), 2026, emptyList(), today).more)
        assertEquals(d(5000), respGrant(2023, d(0), 2026, emptyList(), today).put)
        assertEquals("three years used, so only this one", d(500), respGrant(2023, d(1500), 2026, emptyList(), today).more)
        assertEquals("nobody knows what came before", d(500), respGrant(2023, null, 2026, emptyList(), today).more)
    }

    @Test fun theNextYearCarriesOn() {
        val g = respGrant(2025, d(0), 2025, listOf(put(5000, 2025)), today)
        assertEquals("2025 had only its own room", d(500), g.more)
        assertEquals(d(1000), respGrant(2025, d(0), 2025, listOf(put(0, 2025)), today).more)
    }

    @Test fun thereIsAMostAndAnEnd() {
        assertEquals(d(200), respGrant(2010, d(7000), 2026, emptyList(), today).more)
        assertTrue(respGrant(2010, d(7000), 2026, emptyList(), today).depends)
        assertFalse(respGrant(2011, d(0), 2026, emptyList(), today).depends)
        val old = respGrant(2008, d(1000), 2026, listOf(put(1000)), today)
        assertTrue(old.over)
        assertEquals(d(0), old.coming)
        assertEquals(d(0), old.more)
    }

    @Test fun takingOutGivesNoRoomBack() {
        assertEquals(d(39_000), respLeft(d(10_000), listOf(put(1000), put(-5000)), today))
    }

    @Test fun transfersToItAreFoundAndGrantsAreNot() {
        fun e(dollars: Long, name: String, day: Int) = Entry(LocalDate.of(2026, 5, day), Cents.dollars(dollars), name)
        val m = tfsaMoves(listOf(listOf(e(20, "CESG GRANT", 9), e(100, "Contribution", 2))), listOf(listOf(e(-100, "Transfer to RESP", 1), e(-50, "Transfer to TFSA", 1))), of = Fund.RESP)
        assertEquals(setOf(d(100)), m.sure.map { it.amount }.toSet())
        assertTrue(m.maybe.isEmpty())
        assertTrue(tfsaMoves(emptyList(), listOf(listOf(e(-100, "Transfer to RESP", 1)))).let { it.sure.isEmpty() && it.maybe.isEmpty() })
    }
}
