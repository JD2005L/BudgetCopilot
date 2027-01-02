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
import io.github.jd2005l.budgetcopilot.bank.nothingIn
import io.github.jd2005l.budgetcopilot.bank.pots
import io.github.jd2005l.budgetcopilot.bank.unknown
import io.github.jd2005l.budgetcopilot.bank.stepAfter
import io.github.jd2005l.budgetcopilot.bank.visitSteps
import io.github.jd2005l.budgetcopilot.bank.laterSteps
import io.github.jd2005l.budgetcopilot.bank.dates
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
        val none = visitSteps(three.nothingIn("CHEQUING-1", LocalDate.of(2026, 12, 20)).accounts.map { if (it.id == "SAVINGS-1") it.copy(nick = "Trip") else it })
        assertEquals("one without a download only has its balance looked at", listOf("SIGN_IN", "OPEN CHEQUING-1", "BALANCE CHEQUING-1", "OPEN CHEQUING-2", "CSV CHEQUING-2", "OFX CHEQUING-2"), none.map { it.key }.take(6))
        assertTrue(none.any { "Savings, your Trip" in it.say })
    }

    @Test fun laterVisitsHaveOneStepForEachAccount() {
        val day = LocalDate.of(2026, 12, 20)
        fun had(a: Account, on: LocalDate) = a.copy(entries = listOf(SavedEntry(on.toEpochDay(), -450, "Cafe")), checked = on.toEpochDay())
        val d = three.copy(accounts = three.accounts.map { if (it.id == "SAVINGS-1") it.copy(noFile = true, balance = 100, balanceDay = day.minusDays(5).toEpochDay()) else had(it, day.minusDays(6)) })
        val steps = laterSteps(d.accounts, true, day)
        assertEquals("a balance from five days ago will do", listOf("CSV CHEQUING-1", "CSV CHEQUING-2", "CSV CARD-1"), steps.map { it.key })
        assertTrue(steps[0].say.startsWith("Sign in, tap "))
        assertTrue(steps[1].say.startsWith("Go back, tap "))
        assertTrue(steps.all { it.sure && it.from == LocalDate.of(2026, 12, 11) && it.say.endsWith("QFX and Open") })
        assertEquals("If it asks for dates: from December 11.", steps[0].dates())
        assertEquals(4, laterSteps(d.accounts, true, day.plusDays(10)).size)
        assertEquals("typed during the visit, so its step is still on the list", 4, laterSteps(d.accounts.map { if (it.noFile) it.copy(balanceDay = day.toEpochDay()) else it }, true, day).size)
        assertEquals("the other kind of file, until it says the same", "OFX CHEQUING-1", laterSteps(d.accounts, false, day)[1].key)
        val fresh = laterSteps(d.accounts + Account(id = "CARD-2", kind = Kind.CARD, name = "New"), true, day).last()
        assertEquals("If it asks for dates: the longest.", fresh.dates())
        assertFalse(fresh.sure)
        assertEquals("nothing else to ask for", 1, laterSteps(d.accounts.filter { it.noFile }, true, day).size)
        val hole = laterSteps(d.accounts.map { it.copy(gapFrom = day.minusDays(30).toEpochDay()) }, true, day)
        assertEquals(day.minusDays(30), hole[0].from)
    }

    @Test fun theBarGoesOnAfterAnAccountWithoutADownload() {
        val csv = visitSteps(three.accounts).first { it.key == "CSV CHEQUING-2" }
        val after = visitSteps(three.nothingIn("CHEQUING-2", LocalDate.of(2026, 12, 20)).accounts)
        assertEquals("OPEN SAVINGS-1", stepAfter(after, csv, wholeAccount = true)?.key)
        val last = after.last()
        assertEquals("OPEN CARD-1", after[after.size - 2].key)
        assertEquals(null, stepAfter(after, last, wholeAccount = true))
        assertEquals("OPEN CHEQUING-1", stepAfter(after, after[0], wholeAccount = false)?.key)
        assertEquals("skipping one", "OPEN CHEQUING-2", stepAfter(after, after[1], wholeAccount = true)?.key)
    }

    @Test fun aNicknameIsWhatTheAppCallsIt() {
        val a = Account(id = "SAVINGS-1", kind = Kind.SAVINGS, name = "Savings")
        assertEquals("Savings", a.called)
        assertEquals("Trip", a.copy(nick = "Trip").called)
    }

    @Test fun anAccountWithNothingInItIsLinked() {
        val today = LocalDate.of(2026, 12, 20)
        val d = three.nothingIn("SAVINGS-1", today)
        assertTrue(d.account("SAVINGS-1")!!.linked && d.hasEntries && !d.account("CARD-1")!!.linked)
        val later = add(d, "SAVINGS-1", Statement(null, listOf(e(19, 500, "Interest"))), today).first.account("SAVINGS-1")!!
        assertTrue(!later.noFile && later.linked)
        assertEquals("with some there already, it only means nothing new", false, MoneyData(accounts = listOf(later)).nothingIn("SAVINGS-1", today).account("SAVINGS-1")!!.noFile)
        assertTrue("an empty file says the same", add(three, "SAVINGS-1", Statement(null, emptyList()), today).first.account("SAVINGS-1")!!.linked)
    }

    @Test fun addingAnAccountLaterLeavesTheNumberAlone() {
        val today = LocalDate.of(2026, 12, 20)
        val a = Account(listOf(SavedEntry(today.toEpochDay(), -500, "Cafe")), 90_000, today.toEpochDay(), "CHEQUING-1", Kind.CHEQUING, "Chequing", checked = today.toEpochDay())
        val ready = MoneyData(accounts = listOf(a), plan = Plan(ready = true))
        val number = ready.figures(today).outlook!!.perDay
        val more = ready.withSpace(Kind.CARD).withSpace(Kind.CHEQUING)
        assertEquals(number, more.figures(today).outlook!!.perDay)
        assertTrue(more.unknown().isEmpty())
        assertEquals("once it is linked, its balance matters", listOf("CARD-1"), more.nothingIn("CARD-1", today).unknown().map { it.id })
        assertEquals("before there is a number, every one is asked about", 1, MoneyData().withSpace(Kind.CARD).unknown().size)
        assertEquals("one that isn't visited doesn't hold the rest back", today.plusDays(9), ready.copy(accounts = listOf(a, a.copy(id = "CHEQUING-2", checked = today.plusDays(9).toEpochDay())).mapIndexed { i, it -> if (i == 0) it.copy(skip = true) else it }).pots()[0].knownTo)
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
