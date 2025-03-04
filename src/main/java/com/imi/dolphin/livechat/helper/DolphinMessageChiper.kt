package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.ChatPayload
import com.imi.dolphin.livechat.model.annotation.Encrypt
import timber.log.Timber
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

    fun encryptMessage(message: ChatPayload, key: String): ChatPayload {
        require(key.isNotEmpty()) { "Encryption key cannot be empty" }

        val encryptedMessage = message.copy() // Clone instead of modifying input

        val secureRandom = SecureRandom()
        val iv = ByteArray(IV_SIZE).apply { secureRandom.nextBytes(this) }.encodeToString()
        val salt = ByteArray(SALT_SIZE).apply { secureRandom.nextBytes(this) }.encodeToString()

        encryptedMessage.iv = iv
        encryptedMessage.salt = salt

        processMessageProperties(encryptedMessage) { _, value ->
            CryptoHelper.encryptMessage(iv, salt, key, value)
        }

        return encryptedMessage
    }

    fun decryptMessage(msgToDecrypt: ChatPayload?, key: String?): ChatPayload {
        requireNotNull(msgToDecrypt) { "Message cannot be null" }
        require(!key.isNullOrEmpty()) { "Decryption key cannot be null or empty" }
        require(!msgToDecrypt.iv.isNullOrEmpty() && !msgToDecrypt.salt.isNullOrEmpty()) { "IV and Salt are required for decryption" }

        val decryptedMessage = msgToDecrypt.copy()

        processMessageProperties(decryptedMessage) { _, value ->
            CryptoHelper.decryptMessage(msgToDecrypt.iv.orEmpty(), msgToDecrypt.salt.orEmpty(), key, value)
        }

        return decryptedMessage
    }

    private inline fun processMessageProperties(message: ChatPayload, transform: (KMutableProperty1<ChatPayload, String?>, String) -> String) {
        ChatPayload::class.memberProperties
            .filterIsInstance<KMutableProperty1<ChatPayload, String?>>()
            .filter { it.findAnnotation<Encrypt>() != null }
            .forEach { prop ->
                Timber.d("prop that decyrpted : ${prop.name}")
                prop.isAccessible = true
                prop.get(message)?.takeIf { it.isNotEmpty() }?.let { value ->
                    prop.set(message, transform(prop, value))
                }
            }
    }

}