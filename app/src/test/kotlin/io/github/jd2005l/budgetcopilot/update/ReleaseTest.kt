package io.github.jd2005l.budgetcopilot.update

import java.io.File
import java.net.URL
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReleaseTest {
    @get:Rule val folder = TemporaryFolder()

    private val bytes = ByteArray(2_000) { it.toByte() }
    private val commit = "c".repeat(40)
    private val good = Release(7, "0.3.0", bytes.sha256Hex(), bytes.size.toLong(), commit, listOf("Something new."))
    private val us = ApkIdentity("io.github.jd2005l.budgetcopilot", 6, setOf("aa"))
    private fun apk(b: ByteArray = bytes): File = folder.newFile().apply { writeBytes(b) }
    private fun refused(r: Release = good, file: File = apk(), id: ApkIdentity? = us.copy(versionCode = 7)): String =
        assertThrows(BadRelease::class.java) { verifyApk(file, r, us) { id } }.message!!

    @Test fun onlyAHigherVersion() {
        assertTrue(isNewer(good, 6))
        assertFalse(isNewer(good, 7))
        assertFalse(isNewer(good, 8))
    }

    @Test fun readsTheAnnouncement() {
        val hash = "a".repeat(64)
        fun text(code: String = "7", name: String = "0.3.0", sha: String = hash, size: String = "100", from: String = commit, changes: String = "[\"New.\"]") =
            """{"versionCode":$code,"versionName":"$name","sha256":"$sha","size":$size,"commit":"$from","changes":$changes,"publishedAt":"x"}"""
        assertEquals(Release(7, "0.3.0", hash, 100, commit, listOf("New.")), parseRelease(text()))
        val bad = listOf(
            text(code = "0"), text(name = " "), text(name = "../0.3.0"), text(name = "0.3"), text(sha = "abc"), text(sha = "A".repeat(64)),
            text(size = "0"), text(size = "999999999"), text(from = "main"), text(changes = "[]"), text(changes = "[\" \"]"), "{}", "<html>",
        )
        for (b in bad) assertThrows(b, BadRelease::class.java) { parseRelease(b) }
    }

    @Test fun aGoodDownloadPasses() = verifyApk(apk(), good, us) { us.copy(versionCode = 7) }

    @Test fun eachMismatchIsRefused() {
        assertTrue("size" in refused(file = apk(bytes + 1)))
        assertTrue("checksum" in refused(file = apk(bytes.copyOf().also { it[5] = 99 })))
        assertTrue("readable" in refused(id = null))
        assertTrue("different app" in refused(id = us.copy(packageName = "com.example.other", versionCode = 7)))
        assertTrue("announced" in refused(id = us.copy(versionCode = 8)))
        assertTrue("newer" in refused(r = good.copy(versionCode = 6), id = us))
        assertTrue("same key" in refused(id = us.copy(versionCode = 7, signers = setOf("bb"))))
        assertTrue("same key" in refused(id = us.copy(versionCode = 7, signers = setOf("aa", "bb"))))
        assertTrue("same key" in refused(id = us.copy(versionCode = 7, signers = emptySet())))
    }

    @Test fun onlyGitHubOverHttps() {
        for (ok in listOf(GitHub.announcementUrl(), GitHub.apkUrl(good), "https://release-assets.githubusercontent.com/x")) assertTrue(ok, GitHub.allowed(URL(ok)))
        for (no in listOf("http://github.com/x", "https://github.com.example.org/x", "https://evilgithubusercontent.com/x", "https://example.org/github.com")) {
            assertFalse(no, GitHub.allowed(URL(no)))
        }
    }

    @Test fun laterIsQuietUntilTomorrowForThatVersion() {
        val today = LocalDate.of(2030, 5, 4)
        val saved = LaterRule.save(7, today)
        assertFalse(LaterRule.remind(saved, 7, today))
        assertTrue("the next day", LaterRule.remind(saved, 7, today.plusDays(1)))
        assertTrue("a newer one", LaterRule.remind(saved, 8, today))
        assertTrue(LaterRule.remind(null, 7, today))
        assertTrue(LaterRule.remind("junk", 7, today))
    }

    @Test fun skippedVersionsAreAnnouncedToo() {
        val r = Release(versionName = "0.14.0", changes = listOf("D", "Same"), earlier = listOf(Earlier("0.13.0", listOf("C", "Same")), Earlier("0.12.0", listOf("B")), Earlier("0.9.0", listOf("A"))))
        assertEquals(listOf("0.14.0" to listOf("D", "Same"), "0.13.0" to listOf("C"), "0.12.0" to listOf("B")), r.since("0.10.0").map { it.versionName to it.changes })
        assertEquals(1, r.since("0.13.0").size)
    }
}
