package com.hakkanshah.wingman.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

fun interface KeySource { fun key(): SecretKey }

/** AES key that lives in the Android Keystore and cannot be exported from the device. */
class AndroidKeystoreSource(private val alias: String = "wingman_master") : KeySource {
    override fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build(),
            )
            generateKey()
        }
    }
}

/** Small encrypted key-value store for API credentials and the database passphrase. */
class SecretStore(context: Context, private val keys: KeySource, file: String = "secrets") {
    private val prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE)

    @Synchronized
    fun put(name: String, value: ByteArray) {
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, keys.key()) }
        // Binding the entry name stops one stored secret from being swapped for another.
        cipher.updateAAD(name.toByteArray())
        val sealed = cipher.iv + cipher.doFinal(value)
        prefs.edit(commit = true) { putString(name, Base64.encodeToString(sealed, Base64.NO_WRAP)) }
    }

    /** Null when absent or when the Keystore key is gone, for example after a restore to a new phone. */
    @Synchronized
    fun get(name: String): ByteArray? {
        val sealed = prefs.getString(name, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return null
        return try {
            Cipher.getInstance(TRANSFORM).run {
                init(Cipher.DECRYPT_MODE, keys.key(), GCMParameterSpec(128, sealed, 0, IV))
                updateAAD(name.toByteArray())
                doFinal(sealed, IV, sealed.size - IV)
            }
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    fun putString(name: String, value: String) = put(name, value.toByteArray())
    fun getString(name: String): String? = get(name)?.decodeToString()
    fun contains(name: String) = prefs.contains(name)
    fun remove(name: String) = prefs.edit(commit = true) { remove(name) }
    fun clear() = prefs.edit(commit = true) { clear() }

    private companion object {
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV = 12
    }
}

/** Random database passphrase, generated once and kept sealed in [SecretStore]. */
class DatabaseKey(private val secrets: SecretStore) {
    fun exists() = secrets.get(NAME) != null
    fun getOrCreate(): ByteArray = secrets.get(NAME) ?: ByteArray(32).also { SecureRandom().nextBytes(it); secrets.put(NAME, it) }

    /**
     * SQLCipher's raw key notation. The key is already random, so stretching it like a password
     * would only add a noticeable delay to every connection on a slow phone.
     */
    fun raw(): ByteArray = getOrCreate().joinToString("", "x'", "'") { "%02x".format(it) }.toByteArray()

    private companion object { const val NAME = "db_key" }
}
