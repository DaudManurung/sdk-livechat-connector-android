package com.imi.dolphin.livechat.feature.auth.service

import android.database.Observable
import com.imi.dolphin.livechat.*
import com.imi.dolphin.livechat.core.RetrofitClient
import com.imi.dolphin.livechat.core.data.DolphinCore
import com.imi.dolphin.livechat.feature.auth.data.DolphinAccessToken
import com.imi.dolphin.livechat.feature.auth.helper.AuthHelper


object AuthService {
    const val USERNAME: String = "username"
    const val PASSWORD: String = "password"
    const val GRANT_TYPE: String = "grant_type"
    const val REFRESH_TOKEN: String = "refresh_token"
    const val BASIC: String = "Basic"
    const val BEARER: String = "Bearer"
    const val MEDIA_TYPE_TEXT_PLAIN: String = "text/plain"

    private var authClient: AuthClient =
        RetrofitClient(DolphinLiveChat.dolphinCore.httpUrl).authClient;

    fun getAccessToken(): Observable<DolphinAccessToken?>? {
        return getAccessToken(
            DolphinLiveChat.dolphinCore.clientId,
            DolphinLiveChat.dolphinCore.clientSecret,
            null
        )
    }
    fun getAccessToken(
        clientId: String, clientSecret: String, refreshToken: String?
    ): Observable<DolphinAccessToken?>? {
        val token: String = BASIC + AuthHelper.generateBasicToken(clientId, clientSecret)

        val data: Map<String?, String?> = if (refreshToken != null) {
            mapOf(
                USERNAME to clientId, GRANT_TYPE to REFRESH_TOKEN, REFRESH_TOKEN to refreshToken
            )
        } else {
            mapOf(
                USERNAME to clientId, GRANT_TYPE to PASSWORD, PASSWORD to clientSecret
            )
        }

        return authClient.getToken(data, token, "application/json")
    }

}