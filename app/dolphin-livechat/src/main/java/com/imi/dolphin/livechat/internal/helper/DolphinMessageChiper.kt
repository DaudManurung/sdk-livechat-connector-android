package com.imi.dolphin.livechat.internal.helper

import com.imi.dolphin.livechat.internal.chat.data.DolphinMessage


internal object DolphinMessageChiper {
 //   @Throws(Exception::class)
//    fun decryptMessage(msgToDecrypt: DolphinMessage?, key: String?): DolphinMessage {
//        if (msgToDecrypt == null || key.isNullOrEmpty()) {
//            throw Exception("Invalid arguments")
//        }
//
//        val decryptedMessage: DolphinMessage = DolphinMessage()
//        decryptMessagePart1(msgToDecrypt, decryptedMessage, key)
//        decryptMessagePart2(msgToDecrypt, decryptedMessage, key)
//        decryptFile(msgToDecrypt, decryptedMessage, key)
//
//        decryptedMessage.setInbound(msgToDecrypt.isInbound())
//        decryptedMessage.setOutbound(msgToDecrypt.isOutbound())
//        decryptedMessage.setDisconnect(msgToDecrypt.isDisconnect())
//        decryptedMessage.setAttFilesize(msgToDecrypt.getAttFilesize())
//        decryptedMessage.setMessageHash(msgToDecrypt.getMessageHash())
//
//        decryptedMessage.setLatitude(msgToDecrypt.getLatitude())
//        decryptedMessage.setLongitude(msgToDecrypt.getLongitude())
//
//        return decryptedMessage
//    }
//
//    @Throws(java.lang.Exception::class)
//    private fun decryptMessagePart1(
//        msgToDecrypt: DolphinMessage,
//        decryptedMessage: DolphinMessage,
//        key: String
//    ) {
//        if (msgToDecrypt.agent != null && !msgToDecrypt.agent!!.isEmpty()) {
//            decryptedMessage.agent =
//                Encryption.decryptCbc(msgToDecrypt.iv, msgToDecrypt.salt, key, msgToDecrypt.agent)
//        }
//        if (msgToDecrypt.agentAvatar != null && !msgToDecrypt.agentAvatar!!.isEmpty()) {
//            decryptedMessage.agentAvatar = Encryption.decryptCbc(
//                msgToDecrypt.iv,
//                msgToDecrypt.salt,
//                key,
//                msgToDecrypt.agentAvatar
//            )
//        }
//        if (msgToDecrypt.agentName != null && !msgToDecrypt.agentName!!.isEmpty()) {
//            decryptedMessage.agentName = Encryption.decryptCbc(
//                msgToDecrypt.iv,
//                msgToDecrypt.salt,
//                key,
//                msgToDecrypt.agentName
//            )
//        }
//        if (msgToDecrypt.message != null && !msgToDecrypt.message!!.isEmpty()) {
//            decryptedMessage.message = Encryption.decryptCbc(
//                msgToDecrypt.iv, msgToDecrypt.salt, key,
//                msgToDecrypt.message
//            )
//        }
//        if (msgToDecrypt.token != null && !msgToDecrypt.token!!.isEmpty()) {
//            decryptedMessage.token =
//                Encryption.decryptCbc(msgToDecrypt.iv, msgToDecrypt.salt, key, msgToDecrypt.token)
//        }
//        if (msgToDecrypt.sessionId != null && !msgToDecrypt.sessionId!!.isEmpty()) {
//            decryptedMessage.sessionId = Encryption.decryptCbc(
//                msgToDecrypt.iv, msgToDecrypt.salt, key,
//                msgToDecrypt.sessionId
//            )
//        }
//        if (msgToDecrypt.attUrl != null && !msgToDecrypt.attUrl!!.isEmpty()) {
//            decryptedMessage.attUrl =
//                Encryption.decryptCbc(msgToDecrypt.iv, msgToDecrypt.salt, key, msgToDecrypt.attUrl)
//        }
//    }
//
//    /**
//     * Decrypt message part 2
//     */
//    @Throws(java.lang.Exception::class)
//    private fun decryptMessagePart2(
//        msgToDecrypt: DolphinMessage,
//        decryptedMessage: DolphinMessage,
//        key: String
//    ) {
//        if (msgToDecrypt.label != null && !msgToDecrypt.label!!.isEmpty()) {
//            decryptedMessage.label = Encryption.decryptCbc(
//                msgToDecrypt.iv, msgToDecrypt.salt, key,
//                msgToDecrypt.label
//            )
//        }
//        if (msgToDecrypt.event != null && !msgToDecrypt.event!!.isEmpty()) {
//            decryptedMessage.event =
//                Encryption.decryptCbc(msgToDecrypt.iv, msgToDecrypt.salt, key, msgToDecrypt.event)
//        }
//        if (msgToDecrypt.transactionId != null && !msgToDecrypt.transactionId!!.isEmpty()) {
//            decryptedMessage.transactionId = Encryption.decryptCbc(
//                msgToDecrypt.iv, msgToDecrypt.salt, key,
//                msgToDecrypt.transactionId
//            )
//        }
//    }
}