package com.imi.dolphin.livechat.feature.auth.service

import android.database.Observable
import com.imi.dolphin.livechat.feature.auth.data.DolphinAccessToken
import retrofit2.http.*

interface AuthClient {
    @POST("/oauth/token")
    @FormUrlEncoded
    fun getToken(
        @FieldMap data: Map<String?, String?>?,
        @Header("Authorization") auth: String?,
        @Header("Accept") accept: String?
    ): Observable<DolphinAccessToken?>?
}