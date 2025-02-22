package com.imi.dolphin.livechat.internal.chat.data

import org.json.JSONArray

class DolphinCarousel {
    var id: String? = null
    var pictureLink: String? = null
    var title: String? = null
    var subTitle: String? = null
    var buttonValues: JSONArray? = null
    var isShown: Boolean = false

    override fun toString(): String {
        return "DolphinCarousel{" +
                "id='" + id + '\'' +
                ", pictureLink='" + pictureLink + '\'' +
                ", title='" + title + '\'' +
                ", subTitle='" + subTitle + '\'' +
                ", buttonValues=" + buttonValues.toString() +
                ", isShown=" + isShown +
                '}'
    }
}