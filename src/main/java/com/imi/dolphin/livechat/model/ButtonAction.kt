package com.imi.dolphin.livechat.model

enum class ButtonActionType {
    DEEPLINK,

    /** `value` mengandung "form.client" -> form pengisian data (mini form / webview). */
    FORM,

    /** `value` mengandung "payment.client" -> halaman pembayaran. */
    PAYMENT,

    /** `value` mengandung "think.3dolphins.ai" -> artikel/berita dari Think. */
    THINK,

    /** `value` mengandung "view=widget" -> widget page, di web dirender inline lewat <object>/iframe. */
    WIDGET,

    /** `value` berupa markup HTML mentah (bukan URL) -> render langsung, misal lewat WebView.loadData(). */
    HTML,

    QUICK_REPLY
}

data class ButtonAction(
    val name: String,
    val value: String,
    val type: ButtonActionType
)