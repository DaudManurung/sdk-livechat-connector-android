package com.imi.dolphin.livechat.model

/**
 * Satu dokumen di Document Library (fitur Summary Document di web).
 * Field-nya mengikuti response `POST /webchat/summary/document` (lihat
 * buildSummaryDataList() di web bundle): id, title, documentContentType, createdDate.
 */
data class SummaryDocument(
    val id: String,
    val title: String,
    val documentContentType: String? = null,
    val createdDate: Long = 0L,
)

/**
 * Hasil GET list Document Library, sudah termasuk info pagination (`totalResults`
 * dipakai buat hitung total halaman, mirip `total_page_summary` di web).
 */
data class SummaryDocumentListResult(
    val documents: List<SummaryDocument> = emptyList(),
    val totalResults: Int = 0,
)