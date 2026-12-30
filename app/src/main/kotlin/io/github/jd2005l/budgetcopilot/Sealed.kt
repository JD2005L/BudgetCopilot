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
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * One encrypted file. Its key is made by this phone's Keystore and can't leave it, so a copy of the
 * file is no use anywhere else.
 */
class Sealed<T>(ctx: Context, private val name: String, private val kind: KSerializer<T>) {
    private val file = AtomicFile(File(ctx.filesDir, name))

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
        return try {
            val iv = bytes.copyOfRange(1, 1 + bytes[0])
            val open = Cipher.getInstance(SEAL).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
            LENIENT.decodeFromString(kind, String(open.doFinal(bytes, 1 + iv.size, bytes.size - 1 - iv.size)))
        } catch (e: GeneralSecurityException) {
            unreadable(e)
        } catch (e: SerializationException) {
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
        const val STORE = "AndroidKeyStore"
        const val SEAL = "AES/GCM/NoPadding"
        val LENIENT = Json { ignoreUnknownKeys = true }
    }
}
