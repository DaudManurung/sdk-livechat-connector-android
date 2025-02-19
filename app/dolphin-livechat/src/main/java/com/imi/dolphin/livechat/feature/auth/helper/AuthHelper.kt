package com.imi.dolphin.livechat.feature.auth.helper

import android.util.Base64
import com.imi.dolphin.livechat.DolphinLiveChat
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import kotlin.experimental.and

object AuthHelper {
    fun generateBasicToken(): String {
        return generateBasicToken(
            clientId = DolphinLiveChat.dolphinCore.clientId,
            clientSecret = DolphinLiveChat.dolphinCore.clientSecret
        )
    }

    fun generateBasicToken(clientId: String, clientSecret: String): String {
        val data = "$clientId:$clientSecret".toByteArray(StandardCharsets.UTF_8)

        return Base64.encodeToString(data, Base64.DEFAULT)
    }


    fun String.generateMD5(value: String): String {
        val sb = StringBuilder()

        try {
            val md = MessageDigest.getInstance("MD5")
            md.update(value.toByteArray())
            val digest = md.digest()
            for (b in digest) {
                sb.append(String.format("%02x", b and  0xff.toByte()))
            }
        } catch (e: NoSuchAlgorithmException) {
            e.printStackTrace()
        }

        return sb.toString()
    }

}