package com.imi.dolphin.livechat.model

/**
 * Satu entri "Sources" — dokumen rujukan yang dipakai AI generative buat menyusun
 * jawabannya. Porting dari `buildSourceDocumentHtml()` di web bundle.
 *
 * `url` di-extract dari `file_path` (JSON string bersarang berisi
 * `{bucket, filename, contentType, fileLink}`) — ini link signed-URL yang bisa langsung
 * dibuka/preview, konfirmasi dari widget web yang bikin accordion Source clickable
 * (buka dokumen begitu di-tap).
 */
data class ChatSourceDocument(
    val id: String? = null,
    val title: String? = null,
    val filePath: String? = null,
    val downloadable: Boolean = false,
    val url: String? = null,
)