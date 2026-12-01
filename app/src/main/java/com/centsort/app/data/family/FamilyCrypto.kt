package com.centsort.app.data.family

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Криптография семейного обмена: ключ из общего пароля (PBKDF2),
 * шифрование пакетов AES-GCM, HMAC-challenge для Wi-Fi рукопожатия.
 */
object FamilyCrypto {

    private const val PBKDF2_ITERATIONS = 60_000
    private const val KEY_BITS = 256
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val HMAC_SALT = "centsort-family-hmac-v1"
    private const val PBKDF2_SALT = "centsort-family-key-v1"

    private val random = SecureRandom()

    fun deriveKey(password: String): SecretKeySpec {
        val spec = PBEKeySpec(
            password.toCharArray(),
            PBKDF2_SALT.toByteArray(Charsets.UTF_8),
            PBKDF2_ITERATIONS,
            KEY_BITS
        )
        val keyBytes = SecretKeyFactory
            .getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    /** AES-GCM: [12-byte IV][ciphertext+tag]. */
    fun encrypt(password: String, plain: ByteArray): ByteArray {
        val iv = ByteArray(GCM_IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            deriveKey(password),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        return iv + cipher.doFinal(plain)
    }

    fun decrypt(password: String, data: ByteArray): ByteArray {
        require(data.size > GCM_IV_BYTES) { "package too short" }
        val iv = data.copyOfRange(0, GCM_IV_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            deriveKey(password),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        return cipher.doFinal(data, GCM_IV_BYTES, data.size - GCM_IV_BYTES)
    }

    /** HMAC-SHA256 ключ для рукопожатия (отдельный от ключа шифрования). */
    fun hmacKey(password: String): SecretKeySpec {
        val spec = PBEKeySpec(
            password.toCharArray(),
            HMAC_SALT.toByteArray(Charsets.UTF_8),
            10_000,
            KEY_BITS
        )
        val keyBytes = SecretKeyFactory
            .getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
        return SecretKeySpec(keyBytes, "HmacSHA256")
    }

    fun hmac(password: String, message: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(hmacKey(password))
        return mac.doFinal(message)
    }

    fun randomNonce(): ByteArray = ByteArray(16).also { random.nextBytes(it) }

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].toInt() xor b[i].toInt())
        return diff == 0
    }
}
