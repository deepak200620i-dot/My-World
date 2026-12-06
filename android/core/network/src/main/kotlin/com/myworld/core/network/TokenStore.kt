package com.myworld.core.network

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class StoredAuthTokens(
    val accessToken: String,
    val refreshToken: String,
    val deviceId: String,
)

interface TokenStore {
    fun read(): StoredAuthTokens?
    fun write(tokens: StoredAuthTokens)
    fun clear()
    fun getOrCreateDeviceId(): String
}

/**
 * Encrypts session tokens at rest with a non-exportable AES-256-GCM key in Android Keystore.
 */
@Singleton
class AndroidKeystoreTokenStore @Inject constructor(
    @ApplicationContext context: Context,
    private val json: Json,
) : TokenStore {

    private val prefs = context.getSharedPreferences("myworld_secure_auth", Context.MODE_PRIVATE)

    @Synchronized
    override fun read(): StoredAuthTokens? {
        val blob = prefs.getString(KEY_TOKENS_BLOB, null) ?: return null
        return runCatching {
            val parts = blob.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(cipherBytes).decodeToString()
            json.decodeFromString<StoredAuthTokens>(plain)
        }.getOrNull()
    }

    @Synchronized
    override fun write(tokens: StoredAuthTokens) {
        val plain = json.encodeToString(tokens).encodeToByteArray()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val cipherBytes = cipher.doFinal(plain)
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        prefs.edit().putString(KEY_TOKENS_BLOB, "$ivB64:$dataB64").apply()
    }

    @Synchronized
    override fun clear() {
        prefs.edit().remove(KEY_TOKENS_BLOB).apply()
    }

    @Synchronized
    override fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "myworld_auth_tokens_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val KEY_TOKENS_BLOB = "tokens_gcm"
        const val KEY_DEVICE_ID = "device_id"
    }
}
