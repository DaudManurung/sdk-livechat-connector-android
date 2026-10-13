package com.imi.dolphin.livechat.model

import org.json.JSONArray

data class ButtonCarousel (
    var id: String? = null,
    var pictureLink: String? = null,
    var title: String? = null,
    var subTitle: String? = null,
    var buttonValues: JSONArray? = null,
    var buttonActions: List<ButtonAction> = emptyList(),
    var isShown: Boolean = false
)