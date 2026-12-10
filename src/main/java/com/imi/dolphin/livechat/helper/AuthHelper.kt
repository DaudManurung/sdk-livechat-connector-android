package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinProfile
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.time.LocalDateTime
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

        return java.util.Base64.getEncoder().encodeToString(data)
    }

    fun generatePlainToken(dolphinProfile: DolphinProfile) : String {
        return "${dolphinProfile.username}${dolphinProfile.email}${dolphinProfile.phoneNumber}${dolphinProfile.uid}".generateMD5()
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
            throw IllegalStateException("MD5 tidak tersedia", e)
        }

        return sb.toString()
    }

    fun isTokenExpired(expiredDate : LocalDateTime) : Boolean {
        return LocalDateTime.now().isAfter(expiredDate)
    }
}