package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.helper.AuthHelper.generateMD5
import com.imi.dolphin.livechat.helper.DolphinMessageChiper.encodeToString
import timber.log.Timber
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal object CryptoHelper {
    /** Dilempar kalau enkripsi/dekripsi gagal. Pesan sengaja tidak memuat key maupun isi pesan. */
    class CryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

    // MIME decoder: mengabaikan karakter di luar alfabet (spasi/newline), setara perilaku android.util.Base64.DEFAULT.
    private fun String.decodeBase64(): ByteArray = java.util.Base64.getMimeDecoder().decode(this)

    fun Timber.Forest.logThis(): Timber.Tree {
        return tag(Thread.currentThread().stackTrace[2].methodName)
    }

    private fun performAESCrypto(
        iv: String,
        salt: String,
        key: String,
        value: String,
        action: Int
    ): String {
        return try {
            val passphrase = key.generateMD5()
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
            val spec = PBEKeySpec(passphrase.toCharArray(), salt.decodeBase64(), 1000, 128)
            val secretKey = SecretKeySpec(factory.generateSecret(spec).encoded, "AES")

            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
                init(action, secretKey, IvParameterSpec(iv.decodeBase64()))
            }

            when (action) {
                Cipher.ENCRYPT_MODE -> cipher.doFinal(value.toByteArray(StandardCharsets.UTF_8))
                    .encodeToString()
                Cipher.DECRYPT_MODE -> String(cipher.doFinal(value.decodeBase64()))
                else -> value
            }
        } catch (e: Exception) {
            // Gagal tertutup: jangan pernah mengembalikan teks asli sebagai "hasil" enkripsi/dekripsi.
            val op = if (action == Cipher.ENCRYPT_MODE) "enkripsi" else "dekripsi"
            Timber.e("Crypto gagal ($op): ${e.javaClass.simpleName}")
            throw CryptoException("Gagal $op pesan", e)
        }
    }

    fun encryptMessage(iv: String, salt: String, key: String, value: String): String {
        return performAESCrypto(iv, salt, key, value, Cipher.ENCRYPT_MODE)
    }

    fun decryptMessage(iv: String, salt: String, key: String, value: String): String {
        return performAESCrypto(iv, salt, key, value, Cipher.DECRYPT_MODE)
    }

    fun generateCipherKey(clientSecret: String, token: String): String {
        return "$clientSecret$token".generateMD5()
    }

}