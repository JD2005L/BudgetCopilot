package io.github.jd2005l.budgetcopilot

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.jd2005l.budgetcopilot.ui.Colours
import io.github.jd2005l.budgetcopilot.ui.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColoursTest {
    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun pairs(p: Palette) = listOf(p.main, p.bill, p.income, p.press, p.dark, p.bar).flatMap { listOf(it.on to it.fill, it.soft to it.fill) } + listOf(
        p.ink to p.ground, p.ink to p.card, p.quiet to p.ground, p.quiet to p.card, p.quiet to p.line,
        p.onChosen to p.chosen, p.onChosen to p.ground, p.onChosen to p.card,
    )

    @Test
    fun `every text is readable on its block in every set, day and night`() {
        for (c in Colours.entries) for ((time, p) in listOf("day" to c.day, "night" to c.night)) pairs(p).forEachIndexed { i, (text, block) ->
            assertTrue("$c $time pair $i: ${contrast(text, block)}", contrast(text, block) >= 4.5f)
        }
    }

    @Test
    fun `the bar stands out from everything behind it`() {
        for (c in Colours.entries) for ((time, p) in listOf("day" to c.day, "night" to c.night)) for (behind in listOf(p.ground, p.card))
            assertTrue("$c $time: ${contrast(p.bar.fill, behind)}", contrast(p.bar.fill, behind) >= 3f)
    }

    @Test
    fun `an unknown set falls back to the first`() {
        assertEquals(Colours.BOLD, Colours.of(null))
        assertEquals(Colours.BOLD, Colours.of("GONE"))
        assertEquals(Colours.LAVENDER, Colours.of("LAVENDER"))
    }

    @Test
    fun `a set that is gone leads to the one that took its place`() {
        assertEquals(Colours.FIG, Colours.of("PEONY"))
        assertEquals(Colours.LINEN, Colours.of("BLOSSOM"))
    }
}
