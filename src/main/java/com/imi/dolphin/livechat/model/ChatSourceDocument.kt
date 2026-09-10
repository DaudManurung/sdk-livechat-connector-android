package com.imi.dolphin.livechat.model

/**
 * Satu entri "Sources" — dokumen rujukan yang dipakai AI generative buat menyusun
 * jawabannya. Porting dari `buildSourceDocumentHtml()` di web bundle.
 *
 * Catatan: di web, entri ini CUMA teks judul biasa (tidak clickable, tidak ada
 * preview dokumen) — jadi `filePath` & `downloadable` disertakan buat jaga-jaga kalau
 * app mau bikin UI yang lebih kaya, tapi UI web referensinya sendiri tidak memakainya.
 */
data class ChatSourceDocument(
    val id: String? = null,
    val title: String? = null,
    val filePath: String? = null,
    val downloadable: Boolean = false,
)