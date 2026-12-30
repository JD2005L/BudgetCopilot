package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The examples are the CRA's own, from its pages about contribution room. */
class TfsaTest {
    private fun d(n: Long) = Cents.dollars(n)
    private fun on(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test fun alexTookSomeOut() {
        val moves = listOf(on(2025, 6, 15) to d(1000), on(2025, 10, 26) to d(-4000))
        val in2025 = tfsaRoom(d(7000), 2025, moves, on(2025, 12, 31))
        assertEquals("what comes out doesn't count until next year", d(6000), in2025.left)
        assertEquals(d(11000), in2025.january)
        assertEquals(d(17000), tfsaRoom(d(7000), 2025, moves, on(2026, 1, 1)).left)
    }

    @Test fun joePutInLess() {
        assertEquals(d(0), tfsaRoom(d(7000), 2024, listOf(on(2024, 5, 1) to d(7000)), on(2024, 6, 1)).left)
        assertEquals(d(12000), tfsaRoom(d(7000), 2025, listOf(on(2025, 5, 1) to d(2000)), on(2026, 2, 1)).left)
    }

    @Test fun moiraPutInTooMuch() {
        assertEquals("18 in 2023, first used in 2024", d(13500), roomSince(2023, 2024))
        val moves = listOf(on(2024, 7, 1) to d(13500), on(2025, 2, 1) to d(11000))
        assertEquals(d(-4000), tfsaRoom(d(13500), 2024, moves, on(2025, 2, 2)).left)
    }

    @Test fun takingOutWhatWasTooMuchEndsIt() {
        val moves = listOf(on(2026, 2, 1) to d(1500), on(2026, 3, 1) to d(-700))
        val r = tfsaRoom(d(1000), 2026, moves, on(2026, 4, 1))
        assertEquals(d(0), r.left)
        assertEquals("the \$500 that was too much gives nothing back, the other \$200 does", d(7700), r.january)
    }

    @Test fun everyoneSinceTheStart() {
        assertEquals(d(109000), roomSince(2009, 2026))
        assertEquals(d(116500), roomSince(1990, 2027))
        assertEquals(d(7000), roomSince(2024, 2024))
        assertEquals("nobody has room before they are 18", d(0), roomSince(2030, 2027))
    }

    @Test fun aYearNobodyKnowsYetAddsNothing() {
        val last = TFSA_LIMITS.keys.max()
        val r = tfsaRoom(d(100), last, listOf(on(last, 3, 1) to d(-40)), on(last, 12, 1))
        assertFalse(r.januaryKnown)
        assertEquals(d(40), r.january)
        assertTrue(r.upToDate)
        val later = tfsaRoom(d(100), last, listOf(on(last, 3, 1) to d(-40)), on(last + 1, 2, 1))
        assertFalse(later.upToDate)
        assertEquals(d(140), later.left)
    }
}
