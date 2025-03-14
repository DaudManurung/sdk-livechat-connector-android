package com.imi.dolphin.livechat.model

import com.google.gson.annotations.SerializedName
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

internal data class DolphinAccessToken(
    @SerializedName("access_token") var accessToken: String? = null,
    @SerializedName("token_type") var tokenType: String? = null,
    @SerializedName("refresh_token") var refreshToken: String? = null,
    @SerializedName("expires_in") val expiresIn: Long? = null,
    @SerializedName("scope") var scope: String? = null
) {
    var expiredTime : LocalDateTime? = expiresIn?.let { LocalDateTime.now().plus(it, ChronoUnit.SECONDS) }
}