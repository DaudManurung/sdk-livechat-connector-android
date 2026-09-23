package com.imi.dolphin.livechat.model

/** Body JSON untuk POST /dolphin/apiv1/graph/auth. */
internal data class GraphAuthRequest(
    val username: String,
    val password: String,
)

/**
 * Response POST /dolphin/apiv1/graph/auth. `token` (JWT) inilah yang dipakai sebagai
 * Bearer token khusus buat endpoint-endpoint di bawah /dolphin/apiv1/graph (favorite chat)
 * — beda dari access_token OAuth biasa (UUID) yang dipakai endpoint-endpoint /webchat lainnya.
 */
internal data class GraphAuthResponse(
    val token: String,
    val expireAt: String? = null,
    val refreshToken: String? = null,
    val refreshExpireAt: String? = null,
)
