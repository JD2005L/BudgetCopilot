package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.About
import io.github.jd2005l.budgetcopilot.bank.Reminder
import io.github.jd2005l.budgetcopilot.bank.settledFor
import io.github.jd2005l.budgetcopilot.bank.standing
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.cardsDue
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.reminded
import io.github.jd2005l.budgetcopilot.bank.reminder
import io.github.jd2005l.budgetcopilot.bank.say
import io.github.jd2005l.budgetcopilot.demo.Demo
import io.github.jd2005l.budgetcopilot.guide.weekIsDue
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekTest {
    /** A Monday. */
    private val today = LocalDate.of(2030, 3, 4)
    private val data = Demo.data(today)
    private fun MoneyData.card(day: Int?, balance: Long? = -470_00, vararg more: SavedEntry) = copy(accounts = accounts.map { if (it.id == "CARD-1") it.copy(dueDay = day, balance = balance, entries = it.entries + more) else it })

    @Test fun theWeekWaitsFromSundayOn() {
        assertFalse("not before there is a number to look at", weekIsDue(data, today))
        val done = data.copy(weekDone = today.toEpochDay())
        val sunday = LocalDate.of(2030, 3, 10)
        assertFalse(weekIsDue(done, sunday.minusDays(1)))
        assertTrue(weekIsDue(done, sunday))
        assertTrue(weekIsDue(done, sunday.plusDays(12)))
        assertFalse(weekIsDue(done.copy(weekDone = sunday.toEpochDay()), sunday.plusDays(6)))
        assertEquals(About.WEEK, reminder(done, sunday, setOf(About.WEEK))!!.about)
        assertNull("only on the day itself", reminder(done, sunday.plusDays(1), setOf(About.WEEK)))
    }

    @Test fun itStartsCountingWithTheNumber() {
        val money = Money(data)
        money.change { it }
        assertEquals(LocalDate.now().toEpochDay(), money.data.weekDone)
    }

    @Test fun aCardIsAskedAboutUntilItIsPaid() {
        assertEquals(today.plusDays(4), data.card(8).cardsDue(today).single().on)
        assertTrue(data.card(9).cardsDue(today).isEmpty())
        assertTrue(data.card(null).cardsDue(today).isEmpty())
        assertEquals("typed in without a minus", 1, data.card(8, 300_00).cardsDue(today).size)
        assertTrue("nothing owed", data.card(8, 0).cardsDue(today).isEmpty())
        assertEquals("not known is not the same as nothing", 1, data.card(8, null).cardsDue(today).size)
        assertTrue(data.card(8, -470_00, SavedEntry(today.minusDays(2).toEpochDay(), 470_00, "Payment thank you")).cardsDue(today).isEmpty())
        assertEquals("a refund pays nothing", 1, data.card(8, -470_00, SavedEntry(today.minusDays(2).toEpochDay(), 20_00, "Example Groceries")).cardsDue(today).size)
        val r = reminder(data.card(8), today, About.entries.toSet())!!
        assertEquals(About.CARD, r.about)
        assertNull("once is enough", reminder(data.card(8).reminded(r, today), today.plusDays(1), setOf(About.CARD)))
    }

    @Test fun aReminderThatMattersHoldsUntilItIsDone() {
        val all = About.entries.toSet()
        val due = data.card(8)
        val given = due.reminded(reminder(due, today, setOf(About.CARD))!!, today)
        assertTrue("nothing was said yet", due.standing(today, all).isEmpty())
        assertEquals(About.CARD, given.standing(today.plusDays(2), all).single().about)
        assertTrue("turned off", given.standing(today, setOf(About.NEWER)).isEmpty())
        assertTrue("paid", given.card(8, -470_00, SavedEntry(today.toEpochDay(), 470_00, "Payment thank you")).standing(today.plusDays(1), all).isEmpty())
        assertTrue("said to be paid", given.settledFor(given.standing(today, all).single().key, today).standing(today.plusDays(1), all).isEmpty())
        assertEquals(About.CARD, widgetWords(given, today, hidden = false, all).todo)
        assertEquals("no amount in it", About.CARD, widgetWords(given, today, hidden = true, all).todo)

        val later = today.plusDays(7)
        val asked = data.reminded(Reminder(About.NEWER, "newer $later"), later).reminded(Reminder(About.PAYDAY, "pay ${later.plusDays(1)}"), later.plusDays(1))
        assertEquals("both are done the same way, so they are one", About.PAYDAY, asked.standing(later.plusDays(1), all).single().about)
        val fetched = asked.copy(accounts = asked.accounts.map { it.copy(checked = later.plusDays(1).toEpochDay()) })
        assertTrue("fetched", fetched.standing(later.plusDays(1), all).isEmpty())
        assertTrue("old news", asked.standing(later.plusDays(9), all).isEmpty())
        assertEquals(About.NEWER, widgetWords(data, today.plusDays(8), hidden = false, all).todo)
        assertNull(widgetWords(data, today, hidden = false, all).todo)
        assertTrue(About.entries.filter { it.stays }.all { it.brief.isNotEmpty() && '$' !in it.brief })
    }

    @Test fun somethingUnusedIsMentionedBeforeItRenews() {
        val music = data.figures(today).outlook!!.bills.first { it.regular.name == "Music" }
        val said = data.say(music.regular.key) { it.copy(unused = true) }
        val only = setOf(About.UNUSED)
        assertNull(reminder(data, music.day.minusDays(3), only))
        assertNull("too early", reminder(said, music.day.minusDays(6), only))
        assertEquals(About.UNUSED, reminder(said, music.day.minusDays(5), only)!!.about)
        assertNull("too late to cancel", reminder(said, music.day, only))
    }

    @Test fun theWidgetNeverShowsMoreThanItShould() {
        val w = widgetWords(data, today, hidden = false)
        assertEquals("$53", w.big)
        assertTrue(w.under, Regex("a day, about \\$\\d+ left today").matches(w.under))
        assertTrue(widgetWords(data.copy(alerts = emptyList()), today, hidden = false).under.startsWith("a day until "))
        assertFalse('$' in widgetWords(data, today, hidden = true).toString())
        assertFalse('$' in widgetWords(MoneyData(), today, hidden = false).toString())
        assertTrue("old numbers say so", "as of March 4" in widgetWords(data, today.plusDays(8), hidden = false).under)
    }
}
