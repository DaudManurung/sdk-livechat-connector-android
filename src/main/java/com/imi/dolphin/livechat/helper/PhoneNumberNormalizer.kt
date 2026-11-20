package com.imi.dolphin.livechat.helper

/**
 * Backend (dan web widget) memakai nomor HP format internasional Indonesia tanpa "+" (`62812...`) sebagai bagian
 * dari socialId (`<phone>-<username>`). Nomor lokal `0812...` dinormalisasi supaya user yang sama di web dan mobile
 * jatuh ke contact yang sama.
 *
 * Aturan: spasi, `-`, `(`, `)`, `.` dibuang; `+62...` -> `62...`; `0...` -> `62...`; selain itu dibiarkan apa adanya.
 */
internal object PhoneNumberNormalizer {
    private val SEPARATORS = Regex("[\\s\\-().]")

    fun normalize(raw: String): String {
        val cleaned = raw.trim().replace(SEPARATORS, "")
        return when {
            cleaned.startsWith("+62") -> cleaned.substring(1)
            cleaned.startsWith("62") -> cleaned
            cleaned.startsWith("0") -> "62" + cleaned.substring(1)
            else -> cleaned
        }
    }
}
