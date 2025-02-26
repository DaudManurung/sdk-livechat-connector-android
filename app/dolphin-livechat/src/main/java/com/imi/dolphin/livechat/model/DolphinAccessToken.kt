package com.imi.dolphin.livechat.model

import com.google.gson.annotations.SerializedName

internal data class DolphinAccessToken(
    @SerializedName("access_token")
    val accessToken: String? = null,
    @SerializedName("token_type")
    val tokenType: String? = null,
    @SerializedName("refresh_token")
    val refreshToken: String? = null,
    @SerializedName("expires_in")
    val expiresIn: Long = 0,
    @SerializedName("scope")
    val scope: String? = null
)