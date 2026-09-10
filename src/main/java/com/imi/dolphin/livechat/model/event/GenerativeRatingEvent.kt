package com.imi.dolphin.livechat.model.event

/**
 * Di-post lewat EventBus sebagai hasil dari `ChatConnector.fetchGenerativeChatId()`.
 *
 * SDK memanggil fetch ini OTOMATIS begitu sebuah pesan AI generative mencapai
 * `Chat.State.GENERATED` (kalau `DolphinCore.enableGenerativeRating = true`) — app tidak
 * perlu memanggilnya manual di alur normal, cukup dengarkan event ini untuk tahu kapan
 * tombol 👍/👎 boleh ditampilkan/di-enable untuk bubble tsb.
 *
 * `generativeChatId` inilah yang dipakai sebagai `id` saat memanggil `sendGenerativeRating()`.
 */
data class GenerativeRatingEvent(
    val status: Status,
    val transactionId: String? = null,
    val generativeChatId: String? = null,
    val message: String? = null,
)