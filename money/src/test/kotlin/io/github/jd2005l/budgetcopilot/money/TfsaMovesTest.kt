package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TfsaMovesTest {
    private val day = LocalDate.of(2026, 5, 4)
    private fun e(dollars: Long, name: String, after: Long = 0, pending: Boolean = false) = Entry(day.plusDays(after), Cents.dollars(dollars), name, pending = pending)
    private fun List<TfsaMove>.dollars() = map { it.amount.value / 100 }

    @After fun back() = TfsaLimits.forget()

    @Test fun oneThatSaysTfsaIsCounted() {
        val m = tfsaMoves(emptyList(), listOf(listOf(e(-50, "Transfer to TFSA"), e(20, "TFSA WITHDRAWAL 1234", 3), e(-9, "Tax-Free Savings", 4), e(-30, "Corner Market"))))
        assertEquals(listOf(50L, -20L, 9L), m.sure.dollars())
        assertTrue(m.maybe.isEmpty())
    }

    @Test fun whatTheAccountMakesByItselfIsNot() {
        val m = tfsaMoves(listOf(listOf(e(50, "Deposit"), e(2, "Interest"), e(-3, "Service fee"), e(4, "Dividend"))), listOf(listOf(e(1, "TFSA interest"))))
        assertEquals(listOf(50L), m.sure.dollars())
    }

    @Test fun aTransferThatDoesNotSayIsAskedAbout() {
        val list = listOf(e(-50, "Customer Transfer Dr."), e(-40, "Interac e-Transfer"), e(-60, "Insurance"), e(-70, "Transfer", 9, pending = true))
        val m = tfsaMoves(emptyList(), listOf(list))
        assertTrue(m.sure.isEmpty())
        assertEquals(listOf(50L), m.maybe.dollars())
        assertEquals("once someone said it always is", listOf(50L), tfsaMoves(emptyList(), listOf(list), setOf(keyOf(list[0]))).sure.dollars())
    }

    @Test fun betweenOtherAccountsIsNotAskedAbout() {
        val m = tfsaMoves(emptyList(), listOf(listOf(e(-50, "Transfer")), listOf(e(50, "Transfer", 1))))
        assertTrue(m.maybe.isEmpty())
    }

    @Test fun seenFromBothEnds() {
        val m = tfsaMoves(listOf(listOf(e(50, "Deposit", 1))), listOf(listOf(e(-50, "Customer Transfer"), e(-50, "Customer Transfer", 20))))
        assertEquals("its own list has it", listOf(true), m.sure.map { it.inside })
        assertEquals("only the other one is asked about", listOf(day.plusDays(20)), m.maybe.map { it.day })
    }

    @Test fun fromOneTfsaToAnotherChangesNothing() {
        assertTrue(tfsaMoves(listOf(listOf(e(-500, "Transfer")), listOf(e(500, "Transfer", 2))), emptyList()).sure.isEmpty())
    }

    @Test fun twoOfTheSameOnADayStayTwoAndKeepTheirKeys() {
        val twice = listOf(e(-25, "TFSA"), e(-25, "TFSA"))
        val m = tfsaMoves(emptyList(), listOf(twice)).sure
        assertEquals(2, m.map { it.key }.toSet().size)
        assertEquals("the same after the next download", m.map { it.key }, tfsaMoves(emptyList(), listOf(twice.map { it.copy(id = "7") } + e(-1, "Other"))).sure.map { it.key })
    }

    @Test fun aNewLimitIsLearnedAndChecked() {
        val last = TFSA_LIMITS.keys.max()
        val file = "# words\n" + TFSA_LIMITS.map { (y, a) -> "$y=$a" }.joinToString("\n")
        assertTrue(newLimits(file).isEmpty())
        assertEquals(mapOf(last + 1 to 8000L), newLimits("$file\n${last + 1}=8000\n"))
        assertTrue("not a limit", newLimits("$file\n${last + 1}=8100").isEmpty())
        assertTrue("far too much", newLimits("$file\n${last + 1}=80000").isEmpty())
        assertTrue("a year is missing", newLimits("$file\n${last + 2}=8000").isEmpty())
        assertTrue("says something else about a known year", newLimits("$last=9000\n${last + 1}=8000").isEmpty())
        assertTrue(newLimits("<html>Not found</html>").isEmpty())
    }

    @Test fun aLearnedLimitCountsRightAway() {
        val last = TFSA_LIMITS.keys.max()
        fun room() = tfsaRoom(Cents.dollars(100), last, emptyList(), LocalDate.of(last, 12, 5))
        assertEquals(false, room().januaryKnown)
        assertEquals("${last + 1}=8000", TfsaLimits.learn("${last + 1}=8000"))
        assertEquals(Cents.dollars(8000), room().january)
        assertEquals("told nothing new, it keeps what it had", "${last + 1}=8000", TfsaLimits.learn("oops"))
        assertEquals(Cents.dollars(8100), tfsaRoom(Cents.dollars(100), last, emptyList(), LocalDate.of(last + 1, 1, 1)).left)
    }

    @Test fun theFileInTheRepositoryFits() {
        val text = java.io.File("../limits/tfsa.txt").readText()
        TFSA_LIMITS.forEach { (y, a) -> assertTrue("$y", text.lines().contains("$y=$a")) }
    }
}
