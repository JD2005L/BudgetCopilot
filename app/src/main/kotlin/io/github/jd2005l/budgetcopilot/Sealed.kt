package io.github.jd2005l.budgetcopilot

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * One encrypted file. Its key is made by this phone's Keystore and can't leave it, so a copy of the
 * file is no use anywhere else.
 */
class Sealed<T>(ctx: Context, private val name: String, private val kind: KSerializer<T>) {
    private val file = AtomicFile(File(ctx.filesDir, name))

    private val copies = File(ctx.filesDir, "$name-copies")

    /** True while there is a file, whether or not it opens. */
    val there get() = file.baseFile.exists()

    /** Writes, and first keeps the last one of an earlier day: a week of them stays on the phone. */
    @Synchronized
    fun writeKeeping(what: T, today: LocalDate) {
        try {
            val old = file.baseFile
            val copy = File(copies, today.toString())
            if (old.exists() && !copy.exists()) {
                copies.mkdirs()
                val half = File(copies, "half")
                old.copyTo(half, overwrite = true)
                if (!half.renameTo(copy)) half.delete()
                days().drop(KEPT).forEach { File(copies, it.toString()).delete() }
            }
        } catch (e: IOException) {
            // Without room for a copy, the real one still has to be saved.
            Log.w("Sealed", "no copy: ${e.javaClass.simpleName}")
            Notes.add("no copy of a saved file", e)
        }
        write(what)
    }

    /** The days there is a copy for, newest first. Each holds how things were before the first change of that day. */
    fun days(): List<LocalDate> = copies.list().orEmpty().mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.sortedDescending()
    fun readCopy(day: LocalDate): T? = open(File(copies, day.toString()))

    /** Out of the way, and not gone. */
    @Synchronized
    fun setAside(how: String): Boolean = File(file.baseFile.path + how).let { to -> to.delete(); file.baseFile.renameTo(to) }
    fun aside(how: String): File? = File(file.baseFile.path + how).takeIf { it.exists() }
    fun readAside(how: String): T? = aside(how)?.let(::open)

    fun deleteCopies() {
        copies.deleteRecursively()
    }

    @Synchronized
    fun write(what: T) {
        val seal = Cipher.getInstance(SEAL).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = seal.doFinal(Json.encodeToString(kind, what).toByteArray())
        val out = file.startWrite()
        try {
            out.write(byteArrayOf(seal.iv.size.toByte()) + seal.iv + sealed)
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
    }

    /** Null when there is nothing, or nothing that can be opened any more. */
    @Synchronized
    fun read(): T? {
        val bytes = try {
            file.readFully()
        } catch (_: IOException) {
            return null
        }
        return open(bytes)
    }

    @Synchronized
    private fun open(from: File): T? = try {
        open(from.readBytes())
    } catch (_: IOException) {
        null
    }

    private fun open(bytes: ByteArray): T? {
        return try {
            val iv = bytes.copyOfRange(1, 1 + bytes[0])
            val open = Cipher.getInstance(SEAL).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
            LENIENT.decodeFromString(kind, String(open.doFinal(bytes, 1 + iv.size, bytes.size - 1 - iv.size)))
        } catch (e: GeneralSecurityException) {
            unreadable(e)
        } catch (e: ProviderException) {
            unreadable(e)
        } catch (e: IllegalArgumentException) {
            unreadable(e)
        } catch (e: IndexOutOfBoundsException) {
            unreadable(e)
        }
    }

    /** Removes the file and the key that could open it. */
    @Synchronized
    fun delete() {
        file.delete()
        KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(name)
    }

    private fun unreadable(e: Exception): T? {
        Log.w("Sealed", "a saved file couldn't be opened: ${e.javaClass.simpleName}")
        Notes.add("the file $name couldn't be opened", e)
        return null
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(name, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply {
            init(
                KeyGenParameterSpec.Builder(name, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
    }

    private companion object {
        const val KEPT = 7
        const val STORE = "AndroidKeyStore"
        const val SEAL = "AES/GCM/NoPadding"
        val LENIENT = Json { ignoreUnknownKeys = true }
    }
}
