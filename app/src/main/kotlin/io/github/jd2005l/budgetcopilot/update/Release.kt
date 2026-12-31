package io.github.jd2005l.budgetcopilot.update

import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val MAX_APK_BYTES = 100L * 1024 * 1024

/** What release.json says about the newest version. The release workflow writes it. */
@Serializable
data class Release(
    val versionCode: Int = 0,
    val versionName: String = "",
    val sha256: String = "",
    val size: Long = 0,
    /** The exact source this was built from. */
    val commit: String = "",
    /** What changed, in plain words, one sentence each. */
    val changes: List<String> = emptyList(),
    /** The same for the versions before it, newest first. */
    val earlier: List<Earlier> = emptyList(),
) {
    /** Everything new since the version on this phone, for each version, newest first. A line that comes back is only said once. */
    fun since(installed: String): List<Earlier> {
        val said = mutableSetOf<String>()
        return (listOf(Earlier(versionName, changes)) + earlier.filter { newer(it.versionName, installed) })
            .map { e -> e.copy(changes = e.changes.filter(said::add)) }.filter { it.changes.isNotEmpty() }
    }
}

@Serializable
data class Earlier(val versionName: String = "", val changes: List<String> = emptyList())

private fun newer(a: String, b: String): Boolean {
    val (x, y) = listOf(a, b).map { v -> v.split('.').map { it.toIntOrNull() ?: return false } }
    return x.zip(y).firstOrNull { it.first != it.second }?.let { it.first > it.second } ?: false
}

/** The announcement or the download can't be trusted. [message] is for the screen. */
class BadRelease(message: String) : Exception(message)

private val json = Json { ignoreUnknownKeys = true }

/** Refused if any part of it can't be right. */
fun parseRelease(text: String): Release {
    val r = try {
        json.decodeFromString<Release>(text)
    } catch (_: IllegalArgumentException) {
        throw BadRelease("The update information couldn't be read.")
    }
    val good = r.versionCode > 0 &&
        r.versionName.matches(Regex("\\d{1,4}\\.\\d{1,4}\\.\\d{1,4}")) &&
        r.sha256.matches(Regex("[0-9a-f]{64}")) &&
        r.commit.matches(Regex("[0-9a-f]{40}")) &&
        r.size in 1..MAX_APK_BYTES &&
        r.changes.isNotEmpty() && r.changes.none { it.isBlank() }
    if (!good) throw BadRelease("The update information isn't valid.")
    return r
}

/** Only ever forward. */
fun isNewer(r: Release, installed: Int): Boolean = r.versionCode > installed

/** What an APK file (or this app) is. [signers] are the SHA-256 of its signing certificates. */
data class ApkIdentity(val packageName: String, val versionCode: Long, val signers: Set<String>)

/** Everything that has to be true before an update is installed. Throws [BadRelease] otherwise. */
fun verifyApk(apk: File, release: Release, installed: ApkIdentity, identify: (File) -> ApkIdentity?) {
    fun no(why: String): Nothing = throw BadRelease("$why Nothing was installed, and the version you have still works.")
    if (apk.length() != release.size) no("The download is the wrong size.")
    if (sha256(apk) != release.sha256) no("The download doesn't match its checksum.")
    val id = identify(apk) ?: no("The download isn't a readable app.")
    if (id.packageName != installed.packageName) no("The download is a different app.")
    if (id.versionCode != release.versionCode.toLong()) no("The download isn't the version that was announced.")
    if (id.versionCode <= installed.versionCode) no("The download isn't newer than this version.")
    if (id.signers.isEmpty() || id.signers != installed.signers) no("The download isn't signed with the same key as this app.")
}

fun ByteArray.sha256Hex(): String =
    MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) }

fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            digest.update(buf, 0, n)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** "Later": that version isn't mentioned again until the next day. A newer one is. */
object LaterRule {
    fun save(versionCode: Int, today: LocalDate): String = "$versionCode|$today"

    fun remind(saved: String?, versionCode: Int, today: LocalDate): Boolean {
        val (v, day) = saved?.split('|')?.takeIf { it.size == 2 } ?: return true
        val on = runCatching { LocalDate.parse(day) }.getOrNull() ?: return true
        return v != versionCode.toString() || today != on
    }
}
