package com.imi.dolphin.livechat.internal.chat.data

import org.json.JSONArray

data class ButtonCarousel (
    var id: String? = null,
    var pictureLink: String? = null,
    var title: String? = null,
    var subTitle: String? = null,
    var buttonValues: JSONArray? = null,
    var isShown: Boolean = false
)