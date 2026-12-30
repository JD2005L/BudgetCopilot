package io.github.jd2005l.budgetcopilot

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import io.github.jd2005l.budgetcopilot.demo.Demo
import io.github.jd2005l.budgetcopilot.guide.GuidePlace
import io.github.jd2005l.budgetcopilot.guide.reviewQuestion
import io.github.jd2005l.budgetcopilot.guide.startAt
import io.github.jd2005l.budgetcopilot.lock.GRACE_MS
import io.github.jd2005l.budgetcopilot.lock.stillOpen
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.bank.figures

class RulesTest {
    @Test fun aGuideOpensWhereItWasLeft() {
        val place = GuidePlace("welcome", "lock")
        assertEquals(place, GuidePlace.read(place.save()))
        for (junk in listOf(null, "", "welcome", "welcome/", "/lock", "a/b/c")) assertNull(GuidePlace.read(junk))
        val steps = listOf("number", "who", "lock")
        assertEquals(2, startAt(steps, "lock"))
        assertEquals("a step an update took away", 0, startAt(steps, "gone"))
        assertEquals(0, startAt(steps, null))
    }

    @Test fun theLockForgivesAMinute() {
        assertTrue(stillOpen(null, 5))
        assertTrue(stillOpen(1_000, 1_000 + GRACE_MS - 1))
        assertFalse(stillOpen(1_000, 1_000 + GRACE_MS))
    }

    @Test fun nightIsQuiet() {
        fun at(h: Int, m: Int = 0) = quietFor(LocalDateTime.of(2030, 5, 4, h, m))
        assertEquals(Duration.ZERO, at(8))
        assertEquals(Duration.ZERO, at(20, 59))
        assertEquals(Duration.ofHours(11), at(21))
        assertEquals(Duration.ofHours(8), at(0))
        assertEquals(Duration.ofMinutes(1), at(7, 59))
    }

    @Test fun demoLooksRightOnAnyDay() {
        for (n in 0L..400L) {
            val today = LocalDate.of(2030, 1, 1).plusDays(n)
            val o = Demo.data(today).figures(today).outlook!!
            assertEquals("$today", "$53", o.perDay.asDollars())
            assertEquals("$today", "Phone bill", o.bills.first().regular.name)
            assertEquals("$today", Demo.payday(today), o.payday!!.day)
            assertEquals("$today", "$1,480", o.payday!!.amount.asDollars())
            assertTrue("$today", o.news.isEmpty() && !o.isShort)
        }
    }

    @Test fun theReviewQuestionNamesBothVersions() {
        assertTrue("/compare/v0.1.0...v0.2.0" in reviewQuestion("0.1.0", "0.2.0"))
    }
}
