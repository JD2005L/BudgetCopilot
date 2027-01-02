package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Route
import io.github.jd2005l.budgetcopilot.bank.Tap
import io.github.jd2005l.budgetcopilot.bank.askFrom
import io.github.jd2005l.budgetcopilot.bank.endsRange
import io.github.jd2005l.budgetcopilot.bank.fetchOrder
import io.github.jd2005l.budgetcopilot.bank.isBank
import io.github.jd2005l.budgetcopilot.bank.mayTouch
import io.github.jd2005l.budgetcopilot.bank.results
import io.github.jd2005l.budgetcopilot.bank.routed
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepeatTest {
    private fun account(id: String, noFile: Boolean = false, skip: Boolean = false) = Account(id = id, name = id, noFile = noFile, skip = skip)
    private val tap = Tap(Tap.TAP, "BUTTON", "Download")

    @Test fun theSignInPageIsNeverTouched() {
        assertTrue(isBank("https", "auth.scotiaonline.scotiabank.com"))
        for (h in listOf("auth.scotiaonline.scotiabank.com", "passport.scotiabank.com", "secure-login.scotiabank.com", "sso.scotiabank.com")) assertFalse(h, mayTouch("https", h))
        assertTrue(mayTouch("https", "www.scotiaonline.scotiabank.com"))
        assertTrue(mayTouch("https", "secure.scotiabank.com"))
        for ((s, h) in listOf("http" to "www.scotiabank.com", "https" to "scotiabank.com.example.net", "https" to "notscotiabank.com", "https" to null, "file" to "", "https" to "localhost")) assertFalse("$h", isBank(s, h) || mayTouch(s, h))
    }

    /** The script looks for itself as well, before it does anything else. */
    @Test fun theScriptRefusesTheSamePages() {
        val first = File("src/main/assets/repeat.js").readText().substringBefore("window.__repeat")
        assertTrue("return 'sign-in page'" in first && "input[type=password]" in first && "return 'password field on the page'" in first)
        assertFalse(Regex("fetch\\(|XMLHttpRequest|WebSocket|sendBeacon|importScripts").containsMatchIn(File("src/main/assets/repeat.js").readText()))
    }

    @Test fun theSecondDayIsToday() {
        fun l(vararg how: String) = how.map { Tap(it) }
        assertEquals(listOf(false, false, false, true), l("tap", "day", "tap", "day").let { x -> x.indices.map { endsRange(x, it) } })
        assertFalse(endsRange(l("day", "tap", "tap", "tap", "tap", "day"), 5))
        assertTrue(endsRange(listOf(Tap(Tap.DATE, last = true)), 0))
    }

    @Test fun accountsComeInTheOrderTheyWereShown() {
        val all = listOf(account("a"), account("b"), account("c", noFile = true), account("d"), account("e", skip = true))
        assertEquals(listOf("d", "a", "b"), fetchOrder(all, listOf(Route("d", listOf(tap)), Route("e", listOf(tap)), Route("gone", listOf(tap)), Route("a", listOf(tap)))).map { it.id })
        assertEquals(listOf("a", "b", "d"), fetchOrder(all, emptyList()).map { it.id })
    }

    @Test fun aNewWayTakesThePlaceOfTheOldOne() {
        val d = MoneyData().routed(Route("a", listOf(tap, Tap(Tap.LEFT_OUT, words = "Pay a bill")))).routed(Route("b", listOf(tap)))
        assertEquals(listOf(1, 1), d.routes.map { it.taps.size })
        assertEquals(listOf("a", "b"), d.routed(Route("a", listOf(tap, tap))).routes.map { it.account })
        assertEquals(listOf("b"), d.routed(Route("a", emptyList())).routes.map { it.account })
    }

    @Test fun theResultsHoldNoNames() {
        val d = MoneyData(accounts = listOf(account("a"))).routed(Route("a", listOf(Tap(Tap.TAP, "BUTTON", "Everdale's trip fund #", "Everdale_row"), tap)))
        val text = results(d)
        assertFalse("Everdale" in text || "trip" in text)
        assertTrue("2. Tap \"Download\"" in text)
    }

    @Test fun anAccountWithNothingGoesBackThreeMonths() {
        val today = LocalDate.of(2027, 1, 2)
        assertEquals(today.minusDays(90), account("a").askFrom(today))
        assertEquals(LocalDate.of(2026, 12, 20), account("a").copy(checked = LocalDate.of(2026, 12, 23).toEpochDay()).askFrom(today))
    }
}
