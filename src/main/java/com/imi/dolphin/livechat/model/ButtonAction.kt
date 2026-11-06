package com.imi.dolphin.livechat.model

enum class ButtonActionType {
    DEEPLINK,
    FORM,
    PAYMENT,
    THINK,
    WIDGET,
    HTML,
    QUICK_REPLY
}

data class ButtonAction(
    val name: String,
    val value: String,
    val type: ButtonActionType
)