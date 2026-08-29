package com.imi.dolphin.livechat.model.event

import com.imi.dolphin.livechat.model.SummaryDocument

/** Hasil load daftar dokumen di Document Library (dari getSummaryDocumentList()). */
data class SummaryDocumentListEvent(
    val status: Status,
    val documents: List<SummaryDocument> = emptyList(),
    val totalResults: Int = 0,
    val message: String? = null,
)

/** Hasil upload dokumen baru ke Document Library. */
data class SummaryDocumentUploadEvent(
    val status: Status,
    val message: String? = null,
)

/** Hasil hapus dokumen dari Document Library. */
data class SummaryDocumentDeleteEvent(
    val status: Status,
    val documentId: String? = null,
    val message: String? = null,
)