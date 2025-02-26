package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.DolphinMessage
import com.imi.dolphin.livechat.model.annotation.Encrypt
import kotlin.reflect.KMutableProperty1
import kotlin.reflect.full.findAnnotation
import kotlin.reflect.full.memberProperties
import kotlin.reflect.jvm.isAccessible


internal object DolphinMessageChiper {
    fun decryptMessage(msgToDecrypt: DolphinMessage?, key: String?): DolphinMessage {
        if (msgToDecrypt == null || key.isNullOrEmpty() || msgToDecrypt.iv.isNullOrEmpty() || msgToDecrypt.salt.isNullOrEmpty()) {
            throw Exception("Invalid arguments")
        }

        val decryptedMessage: DolphinMessage = DolphinMessage()


        DolphinMessage::class.memberProperties
            .filterIsInstance<KMutableProperty1<DolphinMessage, String?>>()
            .filter { it.findAnnotation<Encrypt>() != null}
            .forEach { prop ->
                prop.isAccessible = true
                val value = prop.get(msgToDecrypt)
                if (!value.isNullOrEmpty()) {
                    prop.set(decryptedMessage,
                        CryptoHelper.decryptCbc(msgToDecrypt.iv!!, msgToDecrypt.salt!!, key, value)
                    )
                }
            }

        return decryptedMessage
    }

}