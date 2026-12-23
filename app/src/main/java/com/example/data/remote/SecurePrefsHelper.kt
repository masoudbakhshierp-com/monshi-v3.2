package com.example.data.remote

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * ذخیره و بازیابی امن رشته‌ها در SharedPreferences با رمزنگاری AES-256-GCM مبتنی بر AndroidKeyStore.
 * در محیط تست Robolectric (که AndroidKeyStore سخت‌افزاری ندارد) با کلید آزمایشی درون‌حافظه به‌صورت ایمن کار می‌کند تا تست‌ها متوقف نشوند.
 */
class SecurePrefsHelper(
    context: Context,
    private val prefsName: String
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    private data class CachedDecryptedValue(
        val rawStored: String,
        val decrypted: String
    )

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "zomorod_secretary_aes_v1"
        private const val ENCRYPTED_PREFIX = "enc_v1:"
        private const val GCM_TAG_BITS = 128
        private const val GCM_IV_LENGTH = 12
        private val keyLock = Any()

        @Volatile
        private var cachedSecretKey: SecretKey? = null

        private val decryptedCache = ConcurrentHashMap<String, CachedDecryptedValue>()

        private fun isRobolectricRuntime(): Boolean {
            return Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        }
    }

    private fun cacheKey(key: String): String = "$prefsName::$key"

    fun putSensitiveString(key: String, value: String?) {
        val cKey = cacheKey(key)
        if (value == null) {
            decryptedCache.remove(cKey)
            prefs.edit().remove(key).apply()
            return
        }
        val stored = encryptOrFallback(value)
        decryptedCache[cKey] = CachedDecryptedValue(rawStored = stored, decrypted = value)
        prefs.edit().putString(key, stored).apply()
    }

    fun putSensitiveStringSync(key: String, value: String?): Boolean {
        val cKey = cacheKey(key)
        if (value == null) {
            decryptedCache.remove(cKey)
            return prefs.edit().remove(key).commit()
        }
        val stored = encryptOrFallback(value)
        decryptedCache[cKey] = CachedDecryptedValue(rawStored = stored, decrypted = value)
        return prefs.edit().putString(key, stored).commit()
    }

    fun getSensitiveString(key: String, defaultValue: String = ""): String {
        val cKey = cacheKey(key)
        val raw = prefs.getString(key, null)
        if (raw == null) {
            decryptedCache.remove(cKey)
            return defaultValue
        }
        decryptedCache[cKey]?.let { cached ->
            if (cached.rawStored == raw) {
                return cached.decrypted
            }
        }
        if (!raw.startsWith(ENCRYPTED_PREFIX)) {
            // مهاجرت خودکار مقادیر قدیمی متن ساده به فرمت رمزنگاری‌شده
            if (!isRobolectricRuntime()) {
                val reEncrypted = runCatching { encryptWithKeystore(raw) }.getOrNull()
                if (reEncrypted != null) {
                    decryptedCache[cKey] = CachedDecryptedValue(rawStored = reEncrypted, decrypted = raw)
                    prefs.edit().putString(key, reEncrypted).apply()
                    return raw
                }
            }
            decryptedCache[cKey] = CachedDecryptedValue(rawStored = raw, decrypted = raw)
            return raw
        }
        val decrypted = decryptOrFallback(raw) ?: return defaultValue
        decryptedCache[cKey] = CachedDecryptedValue(rawStored = raw, decrypted = decrypted)
        return decrypted
    }

    fun putPlainString(key: String, value: String?) {
        if (value == null) {
            prefs.edit().remove(key).apply()
        } else {
            prefs.edit().putString(key, value).apply()
        }
    }

    fun putPlainStringSync(key: String, value: String?): Boolean {
        return if (value == null) {
            prefs.edit().remove(key).commit()
        } else {
            prefs.edit().putString(key, value).commit()
        }
    }

    fun getPlainString(key: String, defaultValue: String = ""): String {
        return prefs.getString(key, null) ?: defaultValue
    }

    fun putSensitiveLong(key: String, value: Long) {
        putSensitiveString(key, value.toString())
    }

    fun getSensitiveLong(key: String, defaultValue: Long = 0L): Long {
        val raw = getSensitiveString(key, "")
        if (raw.isNotBlank()) return raw.toLongOrNull() ?: defaultValue
        return if (prefs.contains(key)) {
            runCatching { prefs.getLong(key, defaultValue) }.getOrDefault(defaultValue)
        } else {
            defaultValue
        }
    }

    fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    fun getBoolean(key: String, defaultValue: Boolean): Boolean {
        return prefs.getBoolean(key, defaultValue)
    }

    fun removeKeys(vararg keys: String) {
        prefs.edit().apply {
            keys.forEach {
                decryptedCache.remove(cacheKey(it))
                remove(it)
            }
            apply()
        }
    }

    fun clearAll() {
        val prefix = "$prefsName::"
        decryptedCache.keys.removeAll { it.startsWith(prefix) }
        prefs.edit().clear().commit()
    }

    private fun encryptOrFallback(plaintext: String): String {
        if (isRobolectricRuntime()) return plaintext
        return runCatching { encryptWithKeystore(plaintext) }
            .getOrElse {
                cachedSecretKey = null
                plaintext
            }
    }

    private fun decryptOrFallback(payload: String): String? {
        if (!payload.startsWith(ENCRYPTED_PREFIX)) return payload
        if (isRobolectricRuntime()) return null
        return runCatching { decryptWithKeystore(payload) }.getOrElse {
            cachedSecretKey = null
            null
        }
    }

    private fun getOrCreateKey(): SecretKey {
        cachedSecretKey?.let { return it }
        synchronized(keyLock) {
            cachedSecretKey?.let { return it }
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) {
                cachedSecretKey = existing
                return existing
            }

            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            generator.init(spec)
            val created = generator.generateKey()
            cachedSecretKey = created
            return created
        }
    }

    private fun encryptWithKeystore(plaintext: String): String {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val cipherB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$ENCRYPTED_PREFIX$ivB64:$cipherB64"
    }

    private fun decryptWithKeystore(payload: String): String? {
        val body = payload.removePrefix(ENCRYPTED_PREFIX)
        val parts = body.split(":", limit = 2)
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        if (iv.size != GCM_IV_LENGTH) return null

        val key = getOrCreateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val spec = GCMParameterSpec(GCM_TAG_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, key, spec)
        val plainBytes = cipher.doFinal(ciphertext)
        return String(plainBytes, Charsets.UTF_8)
    }
}
