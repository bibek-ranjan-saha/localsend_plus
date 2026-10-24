package com.crazylabs.localsendplus.data.sftp

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A saved SFTP endpoint. The password lives separately in encrypted storage. */
data class SftpProfile(
    val host: String,
    val port: Int = 22,
    val username: String,
    val remotePath: String = "",
)

/**
 * Connection settings for the built-in SFTP browser.
 *
 * The password is encrypted with a key held by the Android Keystore, so the
 * preferences file never contains a readable secret. If the key is invalidated
 * (for example after a device restore) the saved password simply stops
 * decrypting and the user is asked for it again.
 */
object SftpProfileStore {
    private const val PREFS = "sftp_profile"
    private const val KEY_HOST = "host"
    private const val KEY_PORT = "port"
    private const val KEY_USER = "username"
    private const val KEY_PATH = "remote_path"
    private const val KEY_SECRET = "password"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): SftpProfile? {
        val values = prefs(context)
        val host = values.getString(KEY_HOST, null)?.takeIf { it.isNotBlank() } ?: return null
        val username = values.getString(KEY_USER, null)?.takeIf { it.isNotBlank() } ?: return null
        return SftpProfile(
            host = host,
            port = values.getInt(KEY_PORT, 22),
            username = username,
            remotePath = values.getString(KEY_PATH, "").orEmpty(),
        )
    }

    fun save(context: Context, profile: SftpProfile, password: String) {
        val editor = prefs(context).edit()
            .putString(KEY_HOST, profile.host)
            .putInt(KEY_PORT, profile.port)
            .putString(KEY_USER, profile.username)
            .putString(KEY_PATH, profile.remotePath)
        if (password.isNotBlank()) {
            val encrypted = runCatching { SftpSecret.encrypt(password) }.getOrNull()
            if (encrypted != null) editor.putString(KEY_SECRET, encrypted)
        }
        // This is called from Dispatchers.IO after a successful connection.
        // Commit rather than apply so a profile cannot be lost if the process
        // is killed immediately after the user closes the SFTP popup.
        editor.commit()
    }

    fun password(context: Context): String? {
        val encrypted = prefs(context).getString(KEY_SECRET, null) ?: return null
        return runCatching { SftpSecret.decrypt(encrypted) }.getOrNull()
    }

    fun hasProfile(context: Context): Boolean = load(context) != null

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
        runCatching { SftpSecret.deleteKey() }
    }
}

private object SftpSecret {
    private const val ALIAS = "localsend_sftp_password"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12

    private fun keyStore(): KeyStore =
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun secretKey(): SecretKey {
        val store = keyStore()
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val payload = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): String {
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        if (payload.size <= IV_BYTES) error("Invalid secret")
        val iv = payload.copyOfRange(0, IV_BYTES)
        val ciphertext = payload.copyOfRange(IV_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    fun deleteKey() {
        keyStore().deleteEntry(ALIAS)
    }
}
