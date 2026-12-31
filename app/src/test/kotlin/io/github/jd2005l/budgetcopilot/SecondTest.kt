package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.ai.AiProblem
import io.github.jd2005l.budgetcopilot.ai.readFindings
import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.Finding
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Plan
import io.github.jd2005l.budgetcopilot.bank.Said
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.Second
import io.github.jd2005l.budgetcopilot.bank.Sight
import io.github.jd2005l.budgetcopilot.bank.add
import io.github.jd2005l.budgetcopilot.bank.agreed
import io.github.jd2005l.budgetcopilot.bank.counted
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.holds
import io.github.jd2005l.budgetcopilot.bank.nameless
import io.github.jd2005l.budgetcopilot.bank.refused
import io.github.jd2005l.budgetcopilot.bank.sights
import io.github.jd2005l.budgetcopilot.bank.toRead
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Rhythm
import io.github.jd2005l.budgetcopilot.money.Statement
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SecondTest {
    private val today = LocalDate.of(2026, 6, 3)
    private fun s(ago: Long, dollars: Long, name: String) = SavedEntry(today.minusDays(ago).toEpochDay(), dollars * 100, name)
    private val pay = (0..7).map { s(3L + it * 14, 1400, "PAYROLL DEPOSIT PRETENDEMPLOYER 4471") }
    private fun data(vararg more: SavedEntry, said: Map<String, Said> = emptyMap()) = MoneyData(
        accounts = listOf(Account((pay + more).sortedByDescending { it.day }, 2_345_67, today.toEpochDay(), "CHEQUING-1", name = "Chequing", nick = "Madeupnick", ending = "9876")),
        goals = listOf(Goal("goal-1", "Secretgoal", 900_00)), plan = Plan(ready = true, said = said),
    )

    @Test fun noNameLeavesThePhone() {
        val d = data(
            s(1, -20, "INTERAC E-TRANSFER TO JANE MADEUP"), s(2, -30, "PAYPAL *JOHNMADEUP"), s(3, -900, "CUSTOMER TRANSFER MR LANDLORD"), s(4, -55, "SQ *MARY PRETEND MASSAGE"), s(5, -12, "NETFLIX.COM 8665551234"),
            s(6, -80, "PRETENDTOWN INSURANCE SMITHSON"), s(7, -10, "CHQ 0042 BOBBY"), s(8, 40, "E-TRANSFER FROM AUNTIE SUE"), s(9, -60, "ATM WITHDRAWAL PRETENDTOWN"),
            said = mapOf("-pretendtown insurance smithson" to Said(name = "Typedname")),
        )
        val text = d.nameless(today).text
        val words = text.lowercase().split(Regex("[^\\p{L}]+")).toSet()
        for (w in "jane madeup johnmadeup paypal landlord mary pretend massage pretendtown smithson bobby auntie sue pretendemployer payroll typedname madeupnick secretgoal".split(" ")) assertFalse(w, w in words)
        for (n in listOf("4471", "5551234", "0042", "9876", "2,345")) assertFalse(n, n in text)
        assertTrue("Netflix" in text && "shop insurance" in text && "transfer" in text && "money in" in text && "cheque" in text && "cash" in text)
        assertTrue("the same payer has one number", Regex("money in").findAll(text).count() == 9)
    }

    @Test fun onlyWhatItKnowsIsRead() {
        val d = data(s(5, -12, "NETFLIX.COM"), s(35, -12, "NETFLIX.COM"), s(2, -44, "MADEUP SHOP"), s(1, -44, "MADEUP SHOP"))
        val told = d.nameless(today)
        val n = "N${told.keys.indexOf("-madeup shop") + 1}"
        val found = readFindings("Sure!\n```json\n{\"found\":[{\"is\":\"twice\",\"items\":[\"T1\",\"T2\"]},{\"is\":\"bill\",\"items\":[\"$n\"],\"every\":\"month\"},{\"is\":\"bill\",\"items\":[\"$n\"],\"every\":\"day\"},{\"is\":\"habit\",\"items\":[\"N99\"]},{\"is\":\"pay\",\"items\":[\"$n\"]},{\"is\":\"same\",\"items\":[\"$n\"]},7]}\n```", told)
        assertEquals(listOf(Sight.TWICE, Sight.BILL), found.map { it.what })
        assertEquals(-44_00, found[0].cents)
        assertTrue(readFindings("{\"found\":[]}", told).isEmpty())
        for (junk in listOf("", "Nothing found.", "{\"other\":1}", "}{")) assertThrows(AiProblem::class.java) { readFindings(junk, told) }
        assertTrue(d.holds(found[0], today))
        assertFalse("a day apart is not a month", d.holds(found[1], today))
    }

    private val renamed = arrayOf(s(20, -80, "NEWNAME GYM"), s(50, -80, "OLDNAME FIT"), s(80, -80, "OLDNAME FIT"), s(110, -80, "OLDNAME FIT"))

    @Test fun oneBillUnderTwoNames() {
        val d = data(*renamed)
        val f = Finding(Sight.SAME, listOf("-oldname fit", "-newname gym"))
        assertFalse(d.figures(today).found.any { it.key == "-newname gym" })
        assertTrue(d.holds(f, today))
        val yes = d.copy(second = Second(open = listOf(f))).agreed(f)
        assertEquals(4, yes.figures(today).found.single { it.key == "-newname gym" }.seen.size)
        assertTrue(yes.sights(today).isEmpty())
        // Downloaded again, and with the old name once more: they stay together.
        val again = add(yes, "CHEQUING-1", Statement(Kind.CHEQUING, listOf(Entry(today.minusDays(50), Cents(-80_00), "OLDNAME FIT"), Entry(today, Cents(-80_00), "OLDNAME FIT")), ending = "9876")).first
        assertEquals(5, again.figures(today).found.single { it.key == "-newname gym" }.seen.size)
        assertFalse("two bills in the same month are two bills", data(*renamed, s(22, -80, "OLDNAME FIT")).holds(f, today))
    }

    @Test fun aMissedBillAndAHabit() {
        val d = data(s(8, -20, "MADEUP CLUB"), s(38, -75, "MADEUP CLUB"), *(0..5).map { s(2L + it * 7, -50, "MADEUP MARKET") }.toTypedArray())
        val bill = Finding(Sight.BILL, listOf("-madeup club"), Rhythm.MONTHLY)
        assertTrue(d.holds(bill, today))
        assertFalse(d.holds(bill.copy(every = Rhythm.WEEKLY), today))
        assertTrue(d.agreed(bill).figures(today).found.any { it.key == "-madeup club" })
        val habit = Finding(Sight.HABIT, listOf("-madeup market"))
        assertTrue(d.holds(habit, today))
        val yes = d.agreed(habit)
        assertFalse(yes.counted(yes.figures(today).found).any { it.key == "-madeup market" })
        assertFalse(yes.holds(habit, today))
        assertFalse("no is no", d.refused(habit).holds(habit, today))
        assertFalse("their own word counts more", data(s(8, -20, "MADEUP CLUB"), s(38, -75, "MADEUP CLUB"), said = mapOf("-madeup club" to Said(off = true))).holds(bill, today))
        assertNotEquals("a yes is something new to look at", d.toRead(), yes.toRead())
    }
}
