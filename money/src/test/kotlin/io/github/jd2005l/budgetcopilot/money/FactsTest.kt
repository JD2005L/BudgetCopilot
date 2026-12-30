package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FactsTest {
    private val today = LocalDate.of(2026, 12, 30)
    private fun e(day: Long, cents: Long, name: String) = Entry(today.minusDays(day), Cents(cents), name)

    @Test
    fun `sums are done per month and per name`() {
        val text = facts(
            listOf(AccountFacts("Chequing", Cents(50_000), today, listOf(e(1, -450, "PRETEND CAFE 0012345"), e(2, -550, "Pretend Cafe 0099999"), e(3, 90_000, "PRETEND PAY"), e(40, -1_000, "PRETEND SHOP")))),
            today,
        )
        assertTrue(text, "2026-12: in \$900.00, out -\$10.00" in text)
        assertTrue(text, "2026-11: in \$0.00, out -\$10.00" in text)
        assertTrue(text, "PRETEND CAFE #: -\$10.00 in 2" in text)
        assertFalse(text, "0012345" in text)
    }

    @Test
    fun `old entries stay out, and nothing says so plainly`() {
        assertFalse("OLD" in facts(listOf(AccountFacts("Chequing", null, null, listOf(e(1, -1, "NEW"), e(300, -1, "OLD")))), today))
        assertTrue("no transactions" in facts(emptyList(), today))
    }

    @Test
    fun `numbers are taken out of names`() {
        assertEquals("TRANSFER TO #", withoutNumbers("TRANSFER TO 1234 5678  9012"))
        assertEquals("ROUTE 66 CAFE", withoutNumbers("ROUTE 66 CAFE"))
    }
}
