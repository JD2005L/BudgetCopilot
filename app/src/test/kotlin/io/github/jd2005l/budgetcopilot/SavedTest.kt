package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.settled
import java.io.File
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What older versions saved has to open in this one, with everything still in it. The files are example data, written by those versions. */
class SavedTest {
    private val lenient = Json { ignoreUnknownKeys = true }
    private val today = LocalDate.of(2026, 12, 28)

    @Test fun whatOlderVersionsSavedStillOpens() {
        val files = File("src/test/resources/saved").listFiles()!!
        assertEquals(3, files.size)
        for (f in files) {
            val text = f.readText()
            val data = lenient.decodeFromString(MoneyData.serializer(), text).upToDate().settled(today)
            assertEquals(f.name, Regex("\"day\":").findAll(text.substringBefore("\"plan\"")).count(), data.accounts.sumOf { it.entries.size })
            assertEquals(f.name, 2, data.accounts.size)
            assertTrue(f.name, data.accounts.all { it.balance != null } && data.plan.ready && data.goals.isNotEmpty())
            assertNotNull(f.name, data.figures(today).outlook)
            assertEquals(f.name, data, lenient.decodeFromString(MoneyData.serializer(), Json.encodeToString(MoneyData.serializer(), data)))
        }
    }
}
