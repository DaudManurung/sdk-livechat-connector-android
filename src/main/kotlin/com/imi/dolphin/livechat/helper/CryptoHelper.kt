package com.imi.dolphin.livechat.helper

import android.util.Base64
import com.imi.dolphin.livechat.helper.AuthHelper.generateMD5
import com.imi.dolphin.livechat.model.DolphinCore
import timber.log.Timber
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal object CryptoHelper {
    private fun String.decodeBase64(): ByteArray {
        return Base64.decode(this, Base64.DEFAULT)
    }

    fun Timber.Forest.logThis(): Timber.Tree {
        return Timber.tag(Thread.currentThread().stackTrace[2].methodName)
    }

    private fun performAESCrypto(iv : String, salt: String, key: String, value: String, action : Int) : String {
        return try {
            val passphrase = key.generateMD5()
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
            val spec = PBEKeySpec(passphrase.toCharArray(), salt.decodeBase64(), 1000, 128)
            val secretKey = SecretKeySpec(factory.generateSecret(spec).encoded, "AES")

            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
                init(action, secretKey, IvParameterSpec(iv.decodeBase64()))
            }

            String(cipher.doFinal(value.decodeBase64()))
        } catch (e: Exception) {
            Timber.logThis().e(e, "Decryption failed")
            value // Return original value in case of failure
        }
    }

    fun encryptMessage(iv : String, salt: String, key: String, value: String) : String {
        return performAESCrypto(iv, salt, key, value, Cipher.ENCRYPT_MODE)
    }

    fun decryptMessage(iv: String, salt: String, key: String, value: String): String {
        return performAESCrypto(iv, salt, key, value, Cipher.DECRYPT_MODE)
    }

    fun generateCipherKey(clientSecret : String, token : String) : String {
        return "$clientSecret$token".generateMD5()
    }

}