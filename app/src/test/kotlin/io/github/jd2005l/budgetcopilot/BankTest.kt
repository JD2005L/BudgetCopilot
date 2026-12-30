package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.ai.moneyFacts
import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.Plan
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.Alert
import io.github.jd2005l.budgetcopilot.bank.Check
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.add
import io.github.jd2005l.budgetcopilot.bank.alreadyIn
import io.github.jd2005l.budgetcopilot.bank.place
import io.github.jd2005l.budgetcopilot.bank.visitSteps
import io.github.jd2005l.budgetcopilot.bank.withSpace
import io.github.jd2005l.budgetcopilot.money.asExact
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Statement
import java.time.LocalDate
import kotlinx.serialization.json.Json
import io.github.jd2005l.budgetcopilot.bank.results
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.describe
import io.github.jd2005l.budgetcopilot.money.readBankFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BankTest {
    private fun file(vararg rows: String) = ("Date,Description,Amount,Balance\n" + rows.joinToString("\n")).toByteArray()
    private fun MoneyData.with(bytes: ByteArray) = add(if (accounts.isEmpty()) withSpace(Kind.CHEQUING) else this, "CHEQUING-1", readBankFile(bytes, Kind.CHEQUING).statements.single())

    @Test fun aSecondDownloadAddsOnlyWhatIsNew() {
        val (first, added) = MoneyData().with(file("2026-12-24,Phone Example,-65.00,735.66", "2026-12-23,Imaginary Cafe,-4.50,800.66"))
        assertEquals(2, added)
        assertEquals(73566L, first.account("CHEQUING-1")?.balance)

        val (again, none) = first.with(file("2026-12-24,Phone Example,-65.00,735.66", "2026-12-23,Imaginary Cafe,-4.50,800.66"))
        assertEquals(0, none)
        assertEquals(first, again)

        val (later, one) = first.with(file("2026-12-27,Pretend Pay,1480.00,2215.66", "2026-12-24,Phone Example,-65.00,735.66"))
        assertEquals(1, one)
        assertEquals(221566L, later.account("CHEQUING-1")?.balance)
        assertEquals("an older file never puts an old balance back", 221566L, later.with(file("2026-12-23,Imaginary Cafe,-4.50,800.66")).first.account("CHEQUING-1")?.balance)
    }

    @Test fun resultsHideEveryShopAndAmount() {
        val bytes = file("2026-12-24,Phone Example,-65.00,735.66")
        val data = MoneyData().with(bytes).first.copy(
            check = Check(files = listOf(describe(bytes))),
            alerts = listOf(Alert(0, "Purchase alert", "A purchase of \$12.34 was made at Imaginary Cafe on your card ending 4455.")),
        )
        val text = results(data)
        for (secret in listOf("Phone", "Example", "65.00", "735", "12.34", "Imaginary", "Cafe", "4455", "2026-12-24")) assertFalse(secret, secret in text)
        assertTrue("Amount found, shop found" in text)
        assertTrue("Date | Description | Amount | Balance" in text)
    }

    private val three = MoneyData().withSpace(Kind.CARD).withSpace(Kind.CHEQUING).withSpace(Kind.CHEQUING).withSpace(Kind.SAVINGS)
    private fun e(day: Int, cents: Long, name: String) = Entry(LocalDate.of(2026, 12, day), Cents(cents), name)

    @Test fun everyAccountHasItsOwnPlace() {
        assertEquals(listOf("Chequing", "Chequing 2", "Savings", "Credit card"), three.accounts.map { it.name })
        assertEquals("asked for", "CHEQUING-2", place(three, "CHEQUING-2", Statement(null, emptyList())))
        val named = three.copy(accounts = three.accounts.map { if (it.id == "CHEQUING-2") it.copy(ending = "5678") else it })
        assertEquals("the number in the file wins", "CHEQUING-2", place(named, "CHEQUING-1", Statement(Kind.CHEQUING, emptyList(), ending = "5678")))
        assertEquals("a card's file never lands in chequing", "CARD-1", place(three, "CHEQUING-1", Statement(Kind.CARD, emptyList())))
        assertEquals("another number of the same kind gets the free place", "CHEQUING-1", place(named, "CHEQUING-2", Statement(Kind.CHEQUING, emptyList(), ending = "1111")))
        assertEquals("no place yet", null, place(three, "CHEQUING-1", Statement(Kind.LOAN, emptyList())))
    }

    @Test fun theSameListForASecondAccountIsNoticed() {
        val s = Statement(null, listOf(e(1, -100, "A"), e(2, -200, "B"), e(3, -300, "C")))
        val data = add(three, "CHEQUING-1", s).first
        assertEquals("CHEQUING-1", alreadyIn(data, "CHEQUING-2", s)?.id)
        assertEquals("a second download for the same account is fine", null, alreadyIn(data, "CHEQUING-1", s))
        assertEquals(null, alreadyIn(data, "CHEQUING-2", Statement(null, listOf(e(1, -101, "A"), e(2, -200, "Z"), e(3, -300, "C")))))
    }

    @Test fun aBalanceMovesWithWhatComesIn() {
        val start = three.copy(accounts = three.accounts.map { if (it.id == "CARD-1") it.copy(balance = 10_000, balanceDay = LocalDate.of(2026, 12, 10).toEpochDay()) else it })
        val owed = add(start, "CARD-1", Statement(null, listOf(e(5, -999, "Before"), e(12, -2_500, "After")))).first
        assertEquals("a purchase adds to what is owed", 12_500L, owed.account("CARD-1")?.balance)
        assertEquals("and only once", 12_500L, add(owed, "CARD-1", Statement(null, listOf(e(12, -2_500, "After")))).first.account("CARD-1")?.balance)
    }

    @Test fun whatAnOlderVersionSavedIsKept() {
        val old = """{"accounts":{"CHEQUING":{"entries":[{"day":20000,"cents":-450,"name":"Cafe"}],"balance":100,"balanceDay":20000},"CARD":{}}}"""
        val now = Json.decodeFromString(MoneyData.serializer(), old).upToDate()
        assertEquals(listOf("Chequing", "Credit card"), now.accounts.map { it.name })
        assertEquals(1, now.account("CHEQUING-1")?.entries?.size)
        assertEquals(100L, now.account("CHEQUING-1")?.balance)
        assertEquals(now, Json.decodeFromString(MoneyData.serializer(), Json.encodeToString(MoneyData.serializer(), now)).upToDate())
    }

    @Test fun theBarVisitsEachAccount() {
        val steps = visitSteps(three.accounts)
        assertEquals(listOf("SIGN_IN", "OPEN CHEQUING-1", "CSV CHEQUING-1", "OFX CHEQUING-1", "OPEN CHEQUING-2", "CSV CHEQUING-2"), steps.map { it.key }.take(6))
        assertEquals(10, steps.size)
    }

    @Test fun chatGptIsToldTheNumberOnTheScreen() {
        val today = LocalDate.of(2030, 3, 5)
        fun e(on: LocalDate, cents: Long, name: String) = SavedEntry(on.toEpochDay(), cents, name)
        val entries = (0L..3).map { e(LocalDate.of(2030, 1, 18).plusWeeks(2 * it), 140_000 + it * 700, "PAY 12345678") } + (0L..2).map { e(LocalDate.of(2030, 1, 1).plusMonths(it), -90_000, "RENT") }
        val a = Account(entries, 80_000, today.toEpochDay(), "CHEQUING-1", Kind.CHEQUING, "Chequing")
        val data = MoneyData(accounts = listOf(a))
        assertTrue("not before the questions are answered", "Safe to spend" !in moneyFacts(data, today))
        val ready = data.copy(plan = Plan(ready = true))
        val told = moneyFacts(ready, today)
        assertTrue(told, "Safe to spend: ${ready.figures(today).outlook!!.perDay.asExact()} a day until pay expected 2030-03-15" in told)
        assertTrue("12345678" !in told)
    }
}
