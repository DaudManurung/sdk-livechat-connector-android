package com.imi.dolphin.livechat.model

/**
 * Pilihan pada komponen `confirmation`. [value] adalah nilai yang dikirim ke endpoint konfirmasi
 * (selalu bahasa Inggris, apa pun teks tombol yang ditampilkan).
 */
enum class ConfirmationAction(val value: String) {
    ACCEPT("accept"),
    REJECT("reject");

    companion object {
        fun fromValue(raw: String?): ConfirmationAction? =
            entries.firstOrNull { it.value.equals(raw?.trim(), ignoreCase = true) }
    }
}
