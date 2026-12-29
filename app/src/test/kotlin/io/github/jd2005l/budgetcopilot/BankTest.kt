package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.Alert
import io.github.jd2005l.budgetcopilot.bank.Check
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.add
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
    private fun MoneyData.with(bytes: ByteArray) = add(this, Kind.CHEQUING, readBankFile(bytes, Kind.CHEQUING).statements.single())

    @Test fun aSecondDownloadAddsOnlyWhatIsNew() {
        val (first, added) = MoneyData().with(file("2026-12-24,Phone Example,-65.00,735.66", "2026-12-23,Imaginary Cafe,-4.50,800.66"))
        assertEquals(2, added)
        assertEquals(73566L, first.accounts[Kind.CHEQUING]?.balance)

        val (again, none) = first.with(file("2026-12-24,Phone Example,-65.00,735.66", "2026-12-23,Imaginary Cafe,-4.50,800.66"))
        assertEquals(0, none)
        assertEquals(first, again)

        val (later, one) = first.with(file("2026-12-27,Pretend Pay,1480.00,2215.66", "2026-12-24,Phone Example,-65.00,735.66"))
        assertEquals(1, one)
        assertEquals(221566L, later.accounts[Kind.CHEQUING]?.balance)
        assertEquals("an older file never puts an old balance back", 221566L, later.with(file("2026-12-23,Imaginary Cafe,-4.50,800.66")).first.accounts[Kind.CHEQUING]?.balance)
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
}
