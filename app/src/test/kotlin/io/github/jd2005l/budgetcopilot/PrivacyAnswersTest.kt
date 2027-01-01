package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.ai.Ask
import io.github.jd2005l.budgetcopilot.ai.Found
import io.github.jd2005l.budgetcopilot.ai.HOW_TO_READ
import io.github.jd2005l.budgetcopilot.ai.HOW_TO_REPORT
import io.github.jd2005l.budgetcopilot.ai.answers
import io.github.jd2005l.budgetcopilot.ai.anythingElse
import io.github.jd2005l.budgetcopilot.ui.verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyAnswersTest {
    private val good = (1..8).joinToString("\n") { "$it. no | Nothing is sent." } + "\nAnything else: nothing"

    @Test fun everyQuestionIsAsked() {
        assertEquals(8, Ask.entries.size)
        Ask.entries.forEach { assertTrue(it.ask in HOW_TO_REPORT && it.ask in HOW_TO_READ) }
    }

    @Test fun plainAnswersAreRead() {
        val a = answers(good)
        assertTrue(a.values.all { it.found == Found.NO && it.why == "Nothing is sent." })
        assertEquals("ChatGPT says your data stays private", verdict(a))
        assertNull(anythingElse(good))
    }

    @Test fun otherWaysOfWritingItAreReadToo() {
        val a = answers("**1.** **No** | Fine.\n- 2) YES: It goes to example.com.\nQ3. unsure - can't tell\nAnything else: The widget shows your number.")
        assertEquals(Found.NO, a.getValue(Ask.MAKER).found)
        assertEquals(Found.YES, a.getValue(Ask.OTHERS).found)
        assertEquals("It goes to example.com.", a.getValue(Ask.OTHERS).why)
        assertEquals(Found.UNSURE, a.getValue(Ask.OPENAI).found)
        assertEquals("The widget shows your number.", anythingElse("x\nAnything else: The widget shows your number."))
        assertEquals("ChatGPT found something to look at", verdict(a))
    }

    @Test fun nothingSaidIsNeverAGoodAnswer() {
        assertTrue(answers("I can't help with that.").values.all { it.found == Found.UNSURE })
        assertEquals(Found.YES, answers("1. no | a\n1. yes | b").getValue(Ask.MAKER).found)
        assertEquals(Found.UNSURE, answers("1. no | a\n1. unsure | b").getValue(Ask.MAKER).found)
        assertEquals("ChatGPT found nothing wrong, but couldn't tell about one thing", verdict(answers(good.replace("4. no", "4. unsure"))))
    }
}
