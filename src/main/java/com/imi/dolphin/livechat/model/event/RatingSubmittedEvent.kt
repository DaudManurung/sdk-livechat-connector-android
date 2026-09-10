package com.imi.dolphin.livechat.model.event

import com.imi.dolphin.livechat.model.GenerativeRatingType

/**
 * Di-post lewat EventBus sebagai hasil dari `ChatConnector.sendGenerativeRating()`.
 * App bisa pakai ini untuk update state tombol 👍/👎 (mis. jadi "active") atau
 * menutup modal feedback setelah submit thumbs-down berhasil.
 */
data class RatingSubmittedEvent(
    val status: Status,
    val generativeChatId: String,
    val rating: GenerativeRatingType,
    val message: String? = null,
)