package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Plan
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.add
import io.github.jd2005l.budgetcopilot.bank.before
import io.github.jd2005l.budgetcopilot.bank.cameFrom
import io.github.jd2005l.budgetcopilot.bank.counted
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.latePay
import io.github.jd2005l.budgetcopilot.bank.payers
import io.github.jd2005l.budgetcopilot.bank.say
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Rhythm
import io.github.jd2005l.budgetcopilot.money.Statement
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The clock is real here, because naming a deposit looks at what is counted today. */
class PayTest {
    private val today = LocalDate.now()
    private fun s(ago: Long, dollars: Long, name: String) = SavedEntry(today.minusDays(ago).toEpochDay(), dollars * 100, name)
    private fun every(from: Long, to: Long, dollars: Long, name: String) = generateSequence(from) { it - 14 }.takeWhile { it >= to }.map { s(it, dollars, name) }.toList()
    private fun data(vararg lists: List<SavedEntry>) = MoneyData(
        accounts = listOf(Account(lists.toList().flatten().sortedByDescending { it.day }, 900_00, today.toEpochDay(), "CHEQUING-1", Kind.CHEQUING, "Chequing", checked = today.toEpochDay())),
        plan = Plan(ready = true),
    )
    private fun MoneyData.pay() = counted(figures(today).found).filter { it.income }.map { it.key }

    @Test fun whileNobodyHasSaidTheOverduePayIsNotCounted() {
        val d = data(every(192, 24, 1400, "PRETENDPAY"), listOf(s(3, 1500, "NEWPLACE PAYROLL")))
        assertEquals("+newplace payroll", d.payers(today).single().key)
        assertEquals(emptyList<String>(), d.pay())
        assertEquals(listOf("+pretendpay"), d.before(d.payers(today).single(), today).map { it.key })
    }

    @Test fun aNewJobTakesTheOldOnesPlaceOrJoinsIt() {
        val d = data(every(193, 11, 1400, "PRETENDPAY"), listOf(s(3, 1500, "NEWPLACE PAYROLL")))
        val yes = d.say("+newplace payroll") { it.copy(rhythm = Rhythm.TWO_WEEKS, asked = today.toEpochDay(), since = today.minusDays(3).toEpochDay()) }
        assertEquals(setOf("+pretendpay", "+newplace payroll"), yes.pay().toSet())
        assertTrue(yes.payers(today).isEmpty())
        val instead = yes.say("+pretendpay") { it.copy(ended = today.minusDays(11).toEpochDay()) }
        assertEquals(listOf("+newplace payroll"), instead.pay())
        assertTrue(instead.payers(today).isEmpty())
    }

    @Test fun payThatStaysAwayIsAskedAbout() {
        assertEquals("+pretendpay", data(every(192, 24, 1400, "PRETENDPAY")).latePay(today)?.key)
        assertNull(data(every(193, 11, 1400, "PRETENDPAY")).latePay(today))
    }

    @Test fun aDepositCanBeGivenAnEmployer() {
        // Both are paid through the same service, so the bank writes the same.
        val d = data(every(185, 31, 1400, "PAYROLL SERVICE"), every(17, 3, 1700, "PAYROLL SERVICE"))
        val first = d.accounts[0].entries.first { it.cents == 1700_00L && it.day == today.minusDays(17).toEpochDay() }
        val named = d.cameFrom(first, "Made-up Bakery", after = true)
        assertEquals(2, named.accounts[0].entries.count { it.from != null })
        val p = named.payers(today).single()
        assertEquals("Made-up Bakery", p.name)
        assertEquals(2, p.run.size)

        // The next one goes to whoever paid about that much, and survives being saved.
        val kept = Json.decodeFromString(MoneyData.serializer(), Json.encodeToString(MoneyData.serializer(), named))
        fun next(dollars: Long) = add(kept, "CHEQUING-1", Statement(Kind.CHEQUING, listOf(Entry(today, Cents.dollars(dollars), "PAYROLL SERVICE")))).first.accounts[0].entries.first { it.day == today.toEpochDay() }.from
        assertEquals(p.key, next(1690))
        assertNull(next(1410))
    }

    @Test fun aNameThatIsThereAlreadyJoinsIt() {
        val d = data(every(193, 11, 1400, "PRETENDPAY"), listOf(s(4, 1400, "DIRECT DEPOSIT")))
        val e = d.accounts[0].entries.first { it.name == "DIRECT DEPOSIT" }
        assertEquals("+pretendpay", d.cameFrom(e, "pretendpay", after = false).accounts[0].entries.first { it.name == "DIRECT DEPOSIT" }.from)
    }
}
