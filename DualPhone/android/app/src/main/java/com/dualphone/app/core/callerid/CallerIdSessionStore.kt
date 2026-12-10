package com.dualphone.app.core.callerid

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CallerIdSessionStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val preferences = context.getSharedPreferences("caller_id_session", Context.MODE_PRIVATE)
    private val lock = Any()

    fun hasSession(slot: Int): Boolean = try {
        readSession(slot) != null
    } catch (error: Exception) {
        android.util.Log.w("CallerIdSetup", "Stored session unavailable: ${error.javaClass.simpleName}")
        false
    }

    fun readSession(slot: Int): String? = synchronized(lock) {
        val packed = preferences.getString(keyFor(slot), null) ?: return@synchronized null
        val bytes = try {
            Base64.decode(packed, Base64.NO_WRAP)
        } catch (_: IllegalArgumentException) {
            throw IOException("Stored caller identification session is damaged.")
        }
        if (bytes.size <= IV_SIZE) throw IOException("Stored caller identification session is damaged.")
        val iv = bytes.copyOfRange(0, IV_SIZE)
        val payload = bytes.copyOfRange(IV_SIZE, bytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
        String(cipher.doFinal(payload), Charsets.UTF_8)
    }

    fun saveSession(slot: Int, installationId: String?) = synchronized(lock) {
        val key = keyFor(slot)
        val editor = preferences.edit()
        if (installationId.isNullOrBlank()) {
            editor.remove(key)
        } else {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val packed = cipher.iv + cipher.doFinal(installationId.toByteArray(Charsets.UTF_8))
            editor.putString(key, Base64.encodeToString(packed, Base64.NO_WRAP))
        }
        if (!editor.commit()) throw IOException("Could not save caller identification session.")
    }

    private fun keyFor(slot: Int): String = when (slot) {
        0 -> "sim_1"
        1 -> "sim_2"
        else -> throw IllegalArgumentException("SIM slot must be 0 or 1")
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val KEY_ALIAS = "caller_id_session_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val TAG_BITS = 128
    }
}
