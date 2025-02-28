package com.imi.dolphin.livechat.model

import com.google.gson.annotations.SerializedName
import java.time.Instant

internal data class DolphinAccessToken(
    @SerializedName("access_token") var accessToken: String? = null,
    @SerializedName("token_type") var tokenType: String? = null,
    @SerializedName("refresh_token") var refreshToken: String? = null,
    @SerializedName("expires_in") var expiresIn: Long = 0,
    @SerializedName("scope") var scope: String? = null
) {
    fun isTokenExpired() : Boolean {
        return Instant.ofEpochSecond(this.expiresIn).isBefore(Instant.now())
    }
}