package com.imi.dolphin.livechat.internal.helper

import android.util.Base64
import com.imi.dolphin.livechat.data.DolphinCore
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import kotlin.experimental.and

internal object AuthHelper {
    fun generateBasicToken(dolphinCore: DolphinCore): String {
        return generateBasicToken(
            clientId = dolphinCore.clientId,
            clientSecret = dolphinCore.clientSecret
        )
    }

    fun generateBasicToken(clientId: String, clientSecret: String): String {
        val data = "$clientId:$clientSecret".toByteArray(StandardCharsets.UTF_8)

        return Base64.encodeToString(data, Base64.NO_WRAP)
    }

    fun String.generateMD5(): String {
        val sb = StringBuilder()

        try {
            val md = MessageDigest.getInstance("MD5")
            md.update(this.toByteArray())
            val digest = md.digest()
            for (b in digest) {
                sb.append(String.format("%02x", b and 0xff.toByte()))
            }
        } catch (e: NoSuchAlgorithmException) {
            e.printStackTrace()
        }

        return sb.toString()
    }

}