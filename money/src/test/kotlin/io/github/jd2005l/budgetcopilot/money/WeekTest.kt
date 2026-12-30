package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeekTest {
    private val today = LocalDate.of(2030, 3, 10)
    private fun d(n: Long) = Cents.dollars(n)
    private fun e(ago: Long, dollars: Long, name: String) = Entry(today.minusDays(ago), d(dollars), name)
    private fun bill(name: String, income: Boolean = false, vararg dollars: Long) = Regular(
        name, name, income, Rhythm.MONTHLY, dollars.mapIndexed { i, a -> Entry(today.minusMonths(dollars.size - i.toLong()), d(a), name) }, today,
    )

    @Test fun aWeekIsSevenDaysWithoutMoves() {
        val chequing = Pot(listOf(e(20, -5, "Kiosk"), e(13, -30, "Kiosk"), e(7, -20, "Kiosk"), e(6, -40, "Kiosk"), e(2, -200, "Visa payment")), d(500), today)
        val card = Pot(listOf(e(20, -5, "Diner"), e(2, 200, "Payment thank you"), e(0, -11, "Diner")), d(-10), today, Kind.CARD)
        val w = lastWeek(listOf(chequing, card), emptyList())!!
        assertEquals(d(51), w.spent)
        assertEquals(d(50), w.before)
    }

    @Test fun aWeekThatIsOnlyPartlyKnownIsNotCompared() {
        val w = lastWeek(listOf(Pot(listOf(e(9, -30, "Kiosk"), e(1, -20, "Kiosk")), d(500), today)), emptyList())!!
        assertEquals(d(20), w.spent)
        assertNull(w.before)
        assertNull(lastWeek(emptyList(), emptyList()))
    }

    @Test fun smallAndSteadyIsASubscription() {
        val list = listOf(
            bill("Music", false, -12, -12, -13), bill("Power", false, -40, -70, -55), bill("Rent", false, -1150, -1150, -1150),
            bill("Films", false, -20, -20, -20), bill("Allowance", true, 50, 50, 50),
        )
        assertEquals(listOf("Films", "Music"), subscriptions(list).map { it.name })
        assertEquals(d(156), list[0].aYear())
    }

    @Test fun aCardIsDueOnceAMonth() {
        fun due(day: Int, on: LocalDate = today, vararg e: Entry) = cardDue(day, e.toList(), emptySet(), on)
        assertEquals(LocalDate.of(2030, 3, 10), due(10).on)
        assertEquals(LocalDate.of(2030, 4, 9), due(9).on)
        assertEquals("the last day of a short month", LocalDate.of(2030, 2, 28), due(31, LocalDate.of(2030, 2, 3)).on)
        assertEquals(LocalDate.of(2031, 1, 5), due(5, LocalDate.of(2030, 12, 20)).on)
    }

    @Test fun aRefundIsNotAPayment() {
        val refund = e(3, 200, "Shoe shop")
        assertNull(cardDue(12, listOf(refund), emptySet(), today).paid)
        assertEquals(refund.date, cardDue(12, listOf(refund), setOf(refund), today).paid)
        assertEquals(today.minusDays(3), cardDue(12, listOf(e(3, 200, "PAYMENT - THANK YOU")), emptySet(), today).paid)
        assertNull("that was for the month before", cardDue(12, listOf(e(30, 200, "Payment")), emptySet(), today).paid)
    }
}
