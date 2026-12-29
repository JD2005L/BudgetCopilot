package io.github.jd2005l.budgetcopilot.bank

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Statement
import io.github.jd2005l.budgetcopilot.money.merge
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Serializable
data class SavedEntry(val day: Long, val cents: Long, val name: String, val id: String? = null, val pending: Boolean = false)

@Serializable
data class Account(val entries: List<SavedEntry> = emptyList(), val balance: Long? = null, val balanceDay: Long? = null)

@Serializable
data class Alert(val at: Long, val title: String, val text: String)

/** What happened on the way through the bank's site. Files are described with everything personal already hidden. */
@Serializable
data class Check(val steps: Map<String, String> = emptyMap(), val files: List<String> = emptyList(), val answers: Map<String, String> = emptyMap())

@Serializable
data class MoneyData(val accounts: Map<Kind, Account> = emptyMap(), val alerts: List<Alert> = emptyList(), val check: Check = Check()) {
    val isEmpty get() = this == MoneyData()
}

fun SavedEntry.open() = Entry(LocalDate.ofEpochDay(day), Cents(cents), name, id, pending)
private fun Entry.saved() = SavedEntry(date.toEpochDay(), amount.value, name, id, pending)

/** [data] with a statement added to an account, and how many of its entries were new. */
fun add(data: MoneyData, kind: Kind, s: Statement): Pair<MoneyData, Int> {
    val old = data.accounts[kind] ?: Account()
    val have = old.entries.map(SavedEntry::open)
    val all = merge(have, s.entries)
    val on = s.balanceOn?.toEpochDay()
    val newer = s.balance != null && (old.balanceDay == null || on == null || on >= old.balanceDay)
    val account = Account(all.map { it.saved() }, if (newer) s.balance?.value else old.balance, if (newer) on else old.balanceDay)
    return data.copy(accounts = data.accounts + (kind to account)) to maxOf(0, all.size - have.size)
}

/**
 * Everything about money, in one encrypted file. The key is made by this phone's Keystore and can't
 * leave it, so a copy of the file is no use anywhere else.
 */
class Money(ctx: Context) {
    private val file = AtomicFile(File(ctx.filesDir, "money"))

    var data by mutableStateOf(read())
        private set

    @Synchronized
    fun change(how: (MoneyData) -> MoneyData) {
        val next = how(data)
        val seal = Cipher.getInstance(SEAL).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = seal.doFinal(Json.encodeToString(MoneyData.serializer(), next).toByteArray())
        val out = file.startWrite()
        try {
            out.write(byteArrayOf(seal.iv.size.toByte()) + seal.iv + sealed)
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
        data = next
    }

    /** Removes the file and the key that could open it. */
    @Synchronized
    fun forget() {
        file.delete()
        KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(NAME)
        data = MoneyData()
    }

    private fun read(): MoneyData {
        val bytes = try {
            file.readFully()
        } catch (_: IOException) {
            return MoneyData()
        }
        return try {
            val iv = bytes.copyOfRange(1, 1 + bytes[0])
            val open = Cipher.getInstance(SEAL).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
            LENIENT.decodeFromString(MoneyData.serializer(), String(open.doFinal(bytes, 1 + iv.size, bytes.size - 1 - iv.size)))
        } catch (e: GeneralSecurityException) {
            unreadable(e)
        } catch (e: SerializationException) {
            unreadable(e)
        } catch (e: IndexOutOfBoundsException) {
            unreadable(e)
        }
    }

    /** The bank still has all of it, so starting again loses nothing. */
    private fun unreadable(e: Exception): MoneyData {
        Log.w("Money", "the saved file couldn't be opened: ${e.javaClass.simpleName}")
        return MoneyData()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(NAME, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply {
            init(
                KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val NAME = "money"
        const val SEAL = "AES/GCM/NoPadding"
        val LENIENT = Json { ignoreUnknownKeys = true }
    }
}
