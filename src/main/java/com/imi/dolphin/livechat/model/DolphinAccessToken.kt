package com.imi.dolphin.livechat.model

import com.google.gson.annotations.SerializedName
import java.time.Instant
import java.util.Date

internal data class DolphinAccessToken(
    @SerializedName("access_token") var accessToken: String? = null,
    @SerializedName("token_type") var tokenType: String? = null,
    @SerializedName("refresh_token") var refreshToken: String? = null,
    @SerializedName("expires_in") var expiresIn: Long = 0,
    @SerializedName("scope") var scope: String? = null
) {
    fun isTokenExpired() : Boolean {
        val expiresIn = Date(this.expiresIn)
        val now = Date()
        return expiresIn.after(now)
    }
}