package com.imi.dolphin.livechat.model

import org.json.JSONArray

data class ButtonCarousel (
    var id: String? = null,
    var pictureLink: String? = null,
    var title: String? = null,
    var subTitle: String? = null,
    var buttonValues: JSONArray? = null,
    // Versi terklasifikasi dari buttonValues, sudah dipetakan ke ButtonActionType
    // (DEEPLINK/FORM/PAYMENT/THINK/WIDGET/HTML/QUICK_REPLY) supaya aplikasi tidak perlu
    // parsing JSON & pattern-matching URL secara manual. buttonValues tetap dipertahankan
    // untuk backward compatibility.
    var buttonActions: List<ButtonAction> = emptyList(),
    var isShown: Boolean = false
)