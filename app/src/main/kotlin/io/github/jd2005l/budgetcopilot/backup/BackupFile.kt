package io.github.jd2005l.budgetcopilot.backup

import io.github.jd2005l.budgetcopilot.ai.Talk
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit.DAYS
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * What a backup holds: everything there is to know about how the app was left. Only the ChatGPT sign-in stays out. It is a key to
 * someone's whole account, it stops working once two phones use it, and signing in again takes a minute, which the restore helps with.
 */
@Serializable
data class Backup(
    /** Raised only when an older app could no longer read it. */
    val format: Int = 1,
    val made: Long = 0,
    val money: MoneyData = MoneyData(),
    val switches: Map<String, Boolean> = emptyMap(),
    val choices: Map<String, String> = emptyMap(),
    /** The chat with ChatGPT. Null in a file from before 0.20.0. */
    val talk: Talk? = null,
    /** What was turned on and has to be allowed again on another phone. */
    val had: Set<Had> = emptySet(),
    /** How things were on a few earlier days, newest first. They have none of their own. */
    val older: List<Backup> = emptyList(),
)

/**
 * The earlier days to keep along with a new backup: yesterday, and about three days, a week, two weeks and more than that ago. [was] is what the
 * file had. With [also] it stays even when it is from today: the app went back to an earlier day since, and that may have been a mistake.
 */
fun olderOf(was: Backup, now: Instant, zone: ZoneId, also: Boolean = false): List<Backup> {
    fun Backup.day() = Instant.ofEpochMilli(made).atZone(zone).toLocalDate()
    val today = now.atZone(zone).toLocalDate()
    return (listOf(was.copy(older = emptyList())).filter { also || it.day() < today } + was.older).filter { it.money != MoneyData() }.sortedByDescending { it.made }.distinctBy { it.day() }
        .groupBy { b -> DAYS.between(b.day(), today).let { age -> OLD.indexOfFirst { age <= it } } }
        // The oldest of each group stays, so that it gets to grow old. In the last group the newest is old enough.
        .map { (group, l) -> if (group == OLD.lastIndex) l.first() else l.last() }
        .sortedByDescending { it.made }
}

private val OLD = listOf(0L, 1L, 3L, 7L, 15L, Long.MAX_VALUE)

/** Things only a phone, or a sign-in on it, can give back. */
@Serializable
enum class Had { CHATGPT, ALERTS, NUDGES, WIDGET }

/**
 * The code that opens a backup: 24 random letters and digits and one that catches a typing mistake. That is 120 bits, far too many
 * to guess, so the file is safe wherever it is kept. Letters that look like a digit are left out.
 */
object Code {
    private const val SIGNS = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    const val LENGTH = 25

    fun make(random: SecureRandom = SecureRandom()): String {
        val start = (1..<LENGTH).map { SIGNS[random.nextInt(SIGNS.length)] }.joinToString("")
        return start + check(start)
    }

    /** In groups of five, the way it is shown and saved. */
    fun show(code: String) = code.chunked(5).joinToString("-")

    /** What someone typed or pasted, however they wrote it. Null when it can't be a code. */
    fun read(typed: String): String? {
        val code = clean(typed)
        return code.takeIf { it.length == LENGTH && check(it.dropLast(1)) == it.last() }
    }

    /** Only the signs a code can have, with the ones that look alike put right. */
    fun clean(typed: String) = typed.uppercase().replace('O', '0').replace('I', '1').replace('L', '1').filter { it in SIGNS }

    private fun check(start: String): Char = SIGNS[(sha(start.toByteArray())[0].toInt() and 0xff) % SIGNS.length]
}

/** Why a backup didn't open. The words are shown as they are. */
class BadBackup(message: String) : IOException(message)

private val MAGIC = "BCOPILOT1".toByteArray()
private const val SALT = 16
private const val IV = 12
private const val MOST = 64 * 1024 * 1024
private val LENIENT = Json { ignoreUnknownKeys = true }

private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b)

/** The code is random and long, so one step is enough to turn it into a key. */
private fun key(code: String, salt: ByteArray) =
    SecretKeySpec(Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(salt, "HmacSHA256")) }.doFinal("BudgetCopilot backup $code".toByteArray()), "AES")

fun isBackup(file: ByteArray) = file.size > MAGIC.size + SALT + IV && file.copyOf(MAGIC.size).contentEquals(MAGIC)

/** The same for the same contents, whenever they were saved. */
fun brief(what: Backup): String = sha(Json.encodeToString(Backup.serializer(), what.copy(made = 0, older = emptyList())).toByteArray()).joinToString("") { "%02x".format(it) }

/** Encrypts with a key only the code can make. AES-GCM also shows whether a single byte was changed since. */
fun seal(what: Backup, code: String, random: SecureRandom = SecureRandom()): ByteArray {
    val zipped = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(Json.encodeToString(Backup.serializer(), what).toByteArray()) } }.toByteArray()
    val head = MAGIC + ByteArray(SALT).also(random::nextBytes) + ByteArray(IV).also(random::nextBytes)
    val c = cipher(Cipher.ENCRYPT_MODE, head, code)
    return head + c.doFinal(zipped)
}

fun open(file: ByteArray, code: String): Backup {
    if (!isBackup(file)) throw BadBackup("That file isn't a BudgetCopilot backup. Nothing was changed. Pick another one.")
    val head = file.copyOf(MAGIC.size + SALT + IV)
    val zipped = try {
        cipher(Cipher.DECRYPT_MODE, head, code).doFinal(file, head.size, file.size - head.size)
    } catch (_: GeneralSecurityException) {
        throw BadBackup("This code doesn't open this backup. It may belong to another one, or the file is damaged. Nothing was changed.")
    }
    return try {
        val text = GZIPInputStream(ByteArrayInputStream(zipped)).use { it.readNBytes(MOST) }.decodeToString()
        LENIENT.decodeFromString(Backup.serializer(), text)
    } catch (_: SerializationException) {
        throw BadBackup("This backup was made by a newer version of the app. Update the app first, then try again. Nothing was changed.")
    }.also { if (it.format > 1) throw BadBackup("This backup was made by a newer version of the app. Update the app first, then try again. Nothing was changed.") }
}

private fun cipher(mode: Int, head: ByteArray, code: String) = Cipher.getInstance("AES/GCM/NoPadding").apply {
    init(mode, key(code, head.copyOfRange(MAGIC.size, MAGIC.size + SALT)), GCMParameterSpec(128, head.copyOfRange(MAGIC.size + SALT, head.size)))
    updateAAD(head)
}
