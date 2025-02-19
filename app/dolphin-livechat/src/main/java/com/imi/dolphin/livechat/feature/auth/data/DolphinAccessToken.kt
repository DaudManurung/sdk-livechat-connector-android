package com.imi.dolphin.livechat.feature.auth.data

import androidx.annotation.RestrictTo
import com.google.gson.annotations.*

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
data class DolphinAccessToken(
    val accessToken: String? = null,
    val tokenType: String? = null,
    val refreshToken: String? = null,
    val expiresIn: Int = 0,
    val scope: String? = null
) {
    override fun toString(): String {
        return "DolphinAccessToken(accessToken=$accessToken, tokenType=$tokenType, refreshToken=$refreshToken, expiresIn=$expiresIn, scope=$scope)"
    }
}
