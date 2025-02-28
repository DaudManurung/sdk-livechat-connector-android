package com.imi.dolphin.livechat.model

import org.json.JSONArray

data class DolphinProfile(
    val username: String,
    val email: String,
    val phoneNumber: String,
    val customerId: String? =  null,
    val uid: String? = null,
    val customVariableJsonArray : JSONArray? = null,
)
