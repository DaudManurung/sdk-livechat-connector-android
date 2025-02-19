package com.imi.dolphin.livechat.core

import com.google.gson.*

object GsonCore {
    val gson: Gson by lazy {
        GsonBuilder()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .create()
    }
}