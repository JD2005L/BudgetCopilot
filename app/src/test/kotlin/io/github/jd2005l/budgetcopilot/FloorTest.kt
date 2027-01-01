package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Plan
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.add
import io.github.jd2005l.budgetcopilot.bank.ahead
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.floorIs
import io.github.jd2005l.budgetcopilot.bank.settled
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Mood
import io.github.jd2005l.budgetcopilot.money.Statement
import io.github.jd2005l.budgetcopilot.demo.Demo
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloorTest {
    private val today = LocalDate.of(2030, 3, 1)
    private fun s(ago: Long, dollars: Long, name: String) = SavedEntry(today.minusDays(ago).toEpochDay(), dollars * 100, name)
    private val usual = (listOf(61L, 47L, 33L, 19L, 5L).map { s(it, 1400, "Pretend Pay") } + listOf(83L, 52L, 24L).map { s(it, -900, "Rent Example") } +
        listOf(3L, 9L, 14L, 20L, 26L).map { s(it, -80, "Shop " + "ABCDE"[(it % 5).toInt()] + "x".repeat(it.toInt())) }).sortedBy { it.day }

    private fun chequing(balance: Long) = Account(usual, balance * 100, today.toEpochDay(), "CHEQUING-1", Kind.CHEQUING, "Chequing", checked = today.toEpochDay())
    private fun data(balance: Long, plan: Plan = Plan(ready = true), vararg more: Account) = MoneyData(accounts = listOf(chequing(balance)) + more, plan = plan).settled(today)
    private fun MoneyData.number() = figures(today).outlook!!.most
    private fun MoneyData.after(days: Long, balance: Long, vararg e: Entry) = today.plusDays(days).let { on -> add(this, "CHEQUING-1", Statement(null, e.toList(), Cents.dollars(balance), on), on).first.settled(on) }

    @Test fun itStartsFromWhatIsThereAlready() {
        val rich = data(6000)
        assertEquals("all of it at once when there is plenty", 1_000_00, rich.plan.cushion)
        assertEquals(0, rich.plan.floorStep)
        val some = data(1300)
        assertTrue("${some.plan.cushion}", some.plan.cushion in 100_00L..999_00L)
        assertTrue("${some.plan.floorStep}", some.plan.floorStep > 0)
        assertEquals("nothing is missing because of it", false, some.figures(today).outlook!!.isShort)
        assertEquals("doing it again changes nothing", some, some.settled(today))
    }

    @Test fun whatWasChosenBeforeStays() {
        assertEquals(0, data(6000, Plan(ready = true, cushion = 0)).plan.cushion)
        assertTrue(data(300, Plan(ready = true, cushion = 200_00)).plan.cushion in listOf(200_00L))
        val old = Json.decodeFromString<Plan>("""{"ready":true,"cushion":50000}""")
        assertEquals(1_000_00L, data(6000, old).plan.floor)
        assertEquals("nothing happens before there is a number", Plan(), data(6000, Plan()).plan)
    }

    @Test fun paydaysMakeItGrow() {
        val before = data(1300)
        val step = before.plan.floorStep
        val payday = today.plusDays(9)
        val after = before.after(9, 2500, Entry(payday, Cents.dollars(1400), "Pretend Pay"))
        assertTrue("${before.plan.cushion} + $step: ${after.plan.cushion}", after.plan.cushion == minOf(1_000_00, before.plan.cushion + step))
        assertEquals("once for each payday", after, after.settled(payday))
    }

    @Test fun itGivesWayAndComesBack() {
        val before = data(6000)
        val low = before.after(1, 700, Entry(today.plusDays(1), Cents.dollars(-5300), "Big Repair")).copy(slip = null).settled(today.plusDays(1))
        assertTrue("${low.plan.cushion}", low.plan.cushion < 1_000_00)
        assertEquals("it is remembered", 1_000_00, low.plan.floorBuilt)
        val back = low.after(2, 6000, Entry(today.plusDays(2), Cents.dollars(5300), "Repair refund"))
        assertEquals(1_000_00, back.plan.cushion)
    }

    @Test fun aCardComesFirst() {
        val visa = Account(emptyList(), -900_00, today.toEpochDay(), "CARD-1", Kind.CARD, "Visa", carried = 900_00)
        val d = data(3000, Plan(ready = true), visa)
        assertEquals(100_00, d.plan.cushion)
        assertEquals(0, d.plan.floorStep)
    }

    @Test fun someoneCanChangeIt() {
        val d = data(6000)
        val less = d.floorIs(500_00, today)
        assertEquals(500_00, less.plan.cushion)
        assertTrue(less.number() > d.number())
        assertEquals(0, d.floorIs(0, today).plan.cushion)
        assertEquals("and back", 1_000_00, d.floorIs(0, today).floorIs(1_000_00, today).plan.cushion)
        assertTrue(d.floorIs(2_000_00, today).plan.cushion in 1_000_00L..2_000_00L)
    }

    @Test fun theCalendarAgreesWithTheNumber() {
        for (balance in listOf(1300L, 2000L, 6000L)) {
            val d = data(balance)
            val a = d.ahead(today)!!
            val o = d.figures(today).outlook!!
            // Spending less than the number never reaches the floor in the weeks the number is made for.
            if (a.everyday <= o.most) a.days.filter { it.day < today.plusDays(44) }.forEach { assertEquals("$balance on ${it.day}", Mood.FINE, a.mood(it.left, it.floor).let { m -> if (m == Mood.EMPTY && it.left >= it.floor) Mood.FINE else m }) }
        }
    }

    @Test fun aCardIsPaidOnItsDay() {
        val visa = Account(emptyList(), -120_00, today.toEpochDay(), "CARD-1", Kind.CARD, "Visa", dueDay = 12)
        val a = data(3000, Plan(ready = true), visa).ahead(today)!!
        assertEquals(listOf(LocalDate.of(2030, 3, 12)), a.days.filter { d -> d.happens.any { it.name == "Visa" } }.map { it.day })
    }

    @Test fun practiceShowsAllOfIt() {
        for (i in 0L..40L) {
            val on = today.plusDays(i)
            val d = Demo.data(on)
            val a = d.ahead(on)!!
            assertEquals("$on", 53_00, d.figures(on).outlook!!.perDay.value / 100 * 100)
            assertEquals("$on", d.plan, d.settled(on).plan)
            assertEquals("$on", listOf(Mood.FINE, Mood.FINE), listOf(0L, 300).map { a.outcome(Cents.dollars(it), on).mood })
            val later = a.best(Cents.dollars(1200))!!
            assertTrue("$on", later > on && a.outcome(Cents.dollars(1200), on).mood != Mood.FINE && a.outcome(Cents.dollars(1200), later).mood == Mood.FINE)
        }
    }
}
