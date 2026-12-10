package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.ChatPayload
import com.imi.dolphin.livechat.model.annotation.Encrypt
import timber.log.Timber
import java.security.SecureRandom
import java.util.Base64


internal object DolphinMessageChiper {
    fun ByteArray.encodeToString() : String {
        return Base64.getEncoder().encodeToString(this)
    }

    private const val IV_SIZE = 16
    private const val SALT_SIZE = 16

    fun encryptMessage(message: ChatPayload, key: String): ChatPayload {
        require(key.isNotEmpty()) { "Encryption key cannot be empty" }

        val encryptedMessage = message.copy()

        val secureRandom = SecureRandom()
        val iv = ByteArray(IV_SIZE).apply { secureRandom.nextBytes(this) }.encodeToString()
        val salt = ByteArray(SALT_SIZE).apply { secureRandom.nextBytes(this) }.encodeToString()

        encryptedMessage.iv = iv
        encryptedMessage.salt = salt

        processMessageProperties(encryptedMessage) { value ->
            CryptoHelper.encryptMessage(iv, salt, key, value)
        }

        return encryptedMessage
    }

    fun decryptMessage(msgToDecrypt: ChatPayload?, key: String?): ChatPayload {
        requireNotNull(msgToDecrypt) { "Message cannot be null" }
        require(!key.isNullOrEmpty()) { "Decryption key cannot be null or empty" }
        require(!msgToDecrypt.iv.isNullOrEmpty() && !msgToDecrypt.salt.isNullOrEmpty()) { "IV and Salt are required for decryption" }

        val decryptedMessage = msgToDecrypt.copy()

        processMessageProperties(decryptedMessage) { value ->
            CryptoHelper.decryptMessage(msgToDecrypt.iv.orEmpty(), msgToDecrypt.salt.orEmpty(), key, value)
        }

        return decryptedMessage
    }

    // Java reflection (bukan kotlin-reflect) supaya SDK tidak butuh library tambahan. @Encrypt bertarget FIELD.
    internal val encryptedFields by lazy {
        ChatPayload::class.java.declaredFields
            .filter { it.type == String::class.java && it.isAnnotationPresent(Encrypt::class.java) }
            .onEach { it.isAccessible = true }
    }

    internal fun processMessageProperties(message: ChatPayload, transform: (String) -> String) {
        encryptedFields.forEach { field ->
            Timber.d("field diproses: ${field.name}")
            (field.get(message) as String?)?.takeIf { it.isNotEmpty() }?.let { value ->
                field.set(message, transform(value))
            }
        }
    }

}