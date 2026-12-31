package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.About
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.goalPay
import io.github.jd2005l.budgetcopilot.bank.reminded
import io.github.jd2005l.budgetcopilot.bank.reminder
import io.github.jd2005l.budgetcopilot.bank.settled
import io.github.jd2005l.budgetcopilot.bank.withDraft
import io.github.jd2005l.budgetcopilot.demo.Demo
import io.github.jd2005l.budgetcopilot.money.Answer
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.afford
import io.github.jd2005l.budgetcopilot.money.doneBy
import io.github.jd2005l.budgetcopilot.money.eachPayday
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalsTest {
    private val today = LocalDate.of(2030, 3, 4)
    private val payday = Demo.payday(today)
    private val data = Demo.data(today, more = false)
    private fun d(n: Long) = Cents.dollars(n)

    /** The same money once pay has come in on [on]. */
    private fun MoneyData.paid(on: LocalDate, dollars: Long = 1480) = copy(accounts = accounts.map {
        if (it.id != "CHEQUING-1") it
        else it.copy(entries = it.entries + SavedEntry(on.toEpochDay(), dollars * 100, "Payday"), balance = it.balance!! + dollars * 100, balanceDay = on.toEpochDay(), checked = on.toEpochDay())
    })

    @Test fun setAsideMoneyIsNotForSpending() {
        val days = 4
        val more = data.copy(goals = data.goals.map { it.copy(kept = it.kept + days * 100) })
        assertTrue(more.figures(today).outlook!!.perDay < d(53))
        val moved = data.copy(goals = data.goals.map { it.copy(kept = 0, moved = it.kept) })
        assertTrue("what is in another account isn't counted", moved.figures(today).outlook!!.perDay > d(53))
    }

    @Test fun eachPaydayAddsOnce() {
        assertEquals(data.goals, data.settled(today).goals)
        val once = data.paid(payday).settled(payday)
        assertEquals(150_00, once.goals.single().kept)
        assertEquals("not again the next day", once.goals, once.settled(payday.plusDays(1)).goals)
        assertEquals(200_00, once.paid(payday.plusWeeks(2)).settled(payday.plusWeeks(2)).goals.single().kept)
    }

    @Test fun aPauseIsNotCaughtUpLater() {
        val paused = data.copy(goals = data.goals.map { it.copy(paused = true) }).paid(payday).settled(payday)
        assertEquals(100_00, paused.goals.single().kept)
        val on = paused.copy(goals = paused.goals.map { it.copy(paused = false) })
        val after = on.settled(payday.plusDays(1)).goals.single()
        assertEquals("nothing is added for the time it was paused", 100_00, after.kept)
        assertEquals("the paydays that are left add more, so it still gets there", 60_00, after.each)
        assertEquals(50_00, after.was)
    }

    @Test fun theLastPaydayAddsOnlyWhatIsLeft() {
        val near = data.copy(goals = data.goals.map { it.copy(target = 120_00) }).paid(payday).settled(payday)
        assertEquals(120_00, near.goals.single().kept)
    }

    @Test fun withoutRegularPayEachMonthAdds() {
        val g = Goal("goal-1", "Trip", 300_00, each = 25_00, counted = LocalDate.of(2030, 1, 20).toEpochDay())
        val d = MoneyData(goals = listOf(g)).settled(LocalDate.of(2030, 3, 4))
        assertEquals("February 1 and March 1", 50_00, d.goals.single().kept)
        assertEquals(d, d.settled(LocalDate.of(2030, 3, 31)))
    }

    @Test fun aNewGoalStartsWithTheNextPay() {
        val made = data.copy(draft = Goal(name = "Gifts", target = 200_00, each = 20_00)).withDraft(today)
        assertNull(made.draft)
        assertEquals("goal-2", made.goals.last().id)
        assertEquals(0, made.settled(today).goals.last().kept)
        assertEquals(20_00, made.paid(payday).settled(payday).goals.last().kept)
        val changed = made.copy(draft = made.goals.last().copy(name = "Presents")).withDraft(today)
        assertEquals(listOf("A weekend away", "Presents"), changed.goals.map { it.name })
    }

    @Test fun theProposedAmountGetsThereInTime() {
        val pay = data.goalPay(today)!!
        for (target in listOf(1L, 99L, 500L, 1234L)) for (weeks in listOf(1L, 9L, 40L)) {
            val by = payday.plusWeeks(weeks)
            val each = eachPayday(d(target), pay, today, by)
            assertTrue("$target in $weeks weeks", doneBy(d(target), each, pay, today)!! <= by)
        }
        assertNull(doneBy(Cents.ZERO, d(5), pay, today))
    }

    private fun ask(price: Long) = data.figures(today).outlook!!.let { o -> afford(o, today) { on -> data.figures(today, d(price), on).outlook!! } }

    @Test fun affordingSomething() {
        assertEquals(Answer.YES, ask(10).answer)
        assertTrue(ask(10).after.perDay < d(53))
        assertEquals(Answer.NO, ask(5000).answer)
        // A dear thing is never easier to buy than a cheap one.
        val answers = (10L..2000L step 10).map { ask(it).answer.ordinal }
        assertTrue(Answer.TIGHT.ordinal in answers)
        assertEquals(answers.sorted(), answers)
        (10L..2000L step 10).map(::ask).filter { it.answer == Answer.LATER }.forEach { assertTrue(it.on!! > today) }
    }

    @Test fun oneReminderADayAndNeverTwice() {
        val all = About.entries.toSet()
        // The phone bill is the day before payday.
        val before = payday.minusDays(3)
        var d = data
        val given = generateSequence(before) { it.plusDays(1) }.takeWhile { it < payday.plusDays(30) }.mapNotNull { day ->
            reminder(d, day, all)?.also { r ->
                d = d.reminded(r, day)
                assertNull(reminder(d, day, all))
            }?.let { day to it.about }
        }.toList()
        assertEquals(before to About.BILL, given.first())
        assertTrue(payday to About.PAYDAY in given)
        assertEquals("stops asking", 3, given.count { it.second == About.NEWER })
        assertEquals(given.size, d.told.size)
        assertNull(reminder(data, before, setOf(About.NEWER)))
        assertNull(reminder(MoneyData(), today, all))
    }
}
