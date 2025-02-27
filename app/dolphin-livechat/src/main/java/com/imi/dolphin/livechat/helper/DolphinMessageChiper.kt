package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.DolphinMessage
import com.imi.dolphin.livechat.model.annotation.Encrypt
import java.security.SecureRandom
import java.util.Base64
import kotlin.reflect.KMutableProperty1
import kotlin.reflect.full.findAnnotation
import kotlin.reflect.full.memberProperties
import kotlin.reflect.jvm.isAccessible


internal object DolphinMessageChiper {
    fun ByteArray.encodeToString() : String {
        return Base64.getEncoder().encodeToString(this)
    }

    private const val IV_SIZE = 16
    private const val SALT_SIZE = 16

    fun encryptMessage(message: DolphinMessage, key: String): DolphinMessage {
        require(key.isNotEmpty()) { "Encryption key cannot be empty" }

        val encryptedMessage = message.copy() // Clone instead of modifying input

        val secureRandom = SecureRandom()
        val iv = ByteArray(IV_SIZE).apply { secureRandom.nextBytes(this) }.encodeToString()
        val salt = ByteArray(SALT_SIZE).apply { secureRandom.nextBytes(this) }.encodeToString()

        encryptedMessage.iv = iv
        encryptedMessage.salt = salt

        processMessageProperties(encryptedMessage) { prop, value ->
            CryptoHelper.encryptMessage(iv, salt, key, value)
        }

        return encryptedMessage
    }

    fun decryptMessage(msgToDecrypt: DolphinMessage?, key: String?): DolphinMessage {
        requireNotNull(msgToDecrypt) { "Message cannot be null" }
        require(!key.isNullOrEmpty()) { "Decryption key cannot be null or empty" }
        require(!msgToDecrypt.iv.isNullOrEmpty() && !msgToDecrypt.salt.isNullOrEmpty()) { "IV and Salt are required for decryption" }

        val decryptedMessage = msgToDecrypt.copy()

        processMessageProperties(decryptedMessage) { prop, value ->
            CryptoHelper.decryptMessage(msgToDecrypt.iv!!, msgToDecrypt.salt!!, key, value)
        }

        return decryptedMessage
    }

    private inline fun processMessageProperties(message: DolphinMessage, transform: (KMutableProperty1<DolphinMessage, String?>, String) -> String) {
        DolphinMessage::class.memberProperties
            .filterIsInstance<KMutableProperty1<DolphinMessage, String?>>()
            .filter { it.findAnnotation<Encrypt>() != null }
            .forEach { prop ->
                prop.isAccessible = true
                prop.get(message)?.takeIf { it.isNotEmpty() }?.let { value ->
                    prop.set(message, transform(prop, value))
                }
            }
    }

}