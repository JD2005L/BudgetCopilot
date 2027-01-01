package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.ai.Line
import io.github.jd2005l.budgetcopilot.ai.Talk
import io.github.jd2005l.budgetcopilot.backup.BadBackup
import io.github.jd2005l.budgetcopilot.backup.Had
import io.github.jd2005l.budgetcopilot.backup.Backup
import io.github.jd2005l.budgetcopilot.backup.Code
import io.github.jd2005l.budgetcopilot.backup.brief
import io.github.jd2005l.budgetcopilot.backup.olderOf
import io.github.jd2005l.budgetcopilot.backup.isBackup
import io.github.jd2005l.budgetcopilot.backup.open
import io.github.jd2005l.budgetcopilot.backup.seal
import io.github.jd2005l.budgetcopilot.backup.untilNight
import io.github.jd2005l.budgetcopilot.demo.Demo
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val what = Backup(made = 5, money = Demo.data(LocalDate.of(2026, 3, 2)), switches = mapOf("motion" to false), choices = mapOf("colours" to "LAGOON"), talk = Talk(listOf(Line(true, "Can I go out?"), Line(false, "Yes."))), had = setOf(Had.CHATGPT, Had.ALERTS))
    private val code = Code.make()

    @Test fun everythingComesBack() = assertEquals(what, open(seal(what, code), code))

    @Test fun aFileFromBeforeStillOpens() {
        // Exactly what 0.10.0 to 0.19.0 wrote: no chat and nothing about what was on.
        val old = Json.parseToJsonElement(Json.encodeToString(Backup.serializer(), what)).jsonObject.filterKeys { it != "talk" && it != "had" }
        val read = Json.decodeFromString(Backup.serializer(), Json.encodeToString(JsonObject.serializer(), JsonObject(old)))
        assertEquals(what.money, read.money)
        assertNull("so the chat that is there stays", read.talk)
        assertTrue(read.had.isEmpty())
    }

    @Test fun nothingInItCanBeRead() {
        val file = seal(what, code)
        assertTrue(isBackup(file))
        assertFalse(file.toString(Charsets.ISO_8859_1).contains("Corner Market"))
        assertNotEquals("never the same twice", file.toList(), seal(what, code).toList())
    }

    @Test fun anotherCodeDoesNotOpenIt() {
        assertThrows(BadBackup::class.java) { open(seal(what, code), Code.make()) }
    }

    @Test fun aChangedOrCutFileDoesNotOpen() {
        val file = seal(what, code)
        for (at in listOf(3, 12, 30, file.size / 2, file.size - 1)) {
            assertThrows(BadBackup::class.java) { open(file.copyOf().also { it[at] = (it[at] + 1).toByte() }, code) }
        }
        assertThrows(BadBackup::class.java) { open(file.copyOf(file.size - 10), code) }
        assertThrows(BadBackup::class.java) { open(ByteArray(0), code) }
    }

    @Test fun aNewerKindOfBackupAsksForAnUpdate() {
        val e = assertThrows(BadBackup::class.java) { open(seal(what.copy(format = 2), code), code) }
        assertTrue(e.message!!.contains("Update the app"))
    }

    @Test fun aCodeIsReadHoweverItIsTyped() {
        assertEquals(Code.LENGTH, code.length)
        assertEquals(code, Code.read(Code.show(code)))
        assertEquals(code, Code.read(" " + Code.show(code).lowercase().replace("-", " ").replace('0', 'o').replace('1', 'l') + "\n"))
        assertNull("one is missing", Code.read(code.drop(1)))
        assertNull(Code.read(""))
    }

    @Test fun theDailySaveWaitsForTheNight() {
        assertEquals(Duration.ofHours(7), untilNight(LocalDateTime.of(2026, 12, 31, 20, 0)))
        assertEquals(Duration.ofHours(1), untilNight(LocalDateTime.of(2026, 3, 2, 2, 0)))
        assertEquals("never right away", Duration.ofDays(1), untilNight(LocalDateTime.of(2026, 3, 2, 3, 0)))
    }

    @Test fun mostTypingMistakesAreNoticed() {
        val wrong = (0..<24).count { at -> Code.read(code.replaceRange(at, at + 1, if (code[at] == '7') "8" else "7")) == null }
        assertTrue("$wrong of 24", wrong >= 18)
    }

    @Test fun earlierDaysThinOutAsTheyGrowOld() {
        val zone = ZoneId.of("America/Edmonton")
        fun at(day: Int, hour: Int = 20) = LocalDate.of(2026, 3, 1).plusDays(day.toLong()).atTime(hour, 0).atZone(zone).toInstant()
        var file = what.copy(made = at(0).toEpochMilli())
        for (day in 1..60) for (hour in listOf(9, 20)) {
            val now = at(day, hour)
            file = what.copy(made = now.toEpochMilli(), older = olderOf(file, now, zone))
            val ages = file.older.map { ChronoUnit.DAYS.between(Instant.ofEpochMilli(it.made).atZone(zone).toLocalDate(), at(day).atZone(zone).toLocalDate()) }
            assertTrue("$day: $ages", ages.size <= 5 && ages.first() == 1L && ages == ages.sorted() && file.older.all { it.older.isEmpty() })
            if (day > 20) assertTrue("$day: $ages", ages.size == 5 && ages[2] in 4..7 && ages[3] in 8..15 && ages[4] in 16..31)
        }
        assertEquals("with them it opens the same", file, open(seal(file, code), code))
        val back = at(60, 21)
        assertEquals("going back by mistake can be undone", file.made, olderOf(file, back, zone, also = true).first().made)
        assertEquals("they don't count as a change", brief(what), brief(file))
    }
}
