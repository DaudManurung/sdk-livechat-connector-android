package com.imi.dolphin.livechat.model

import com.imi.dolphin.livechat.helper.AuthHelper

data class DolphinCore(
    val clientId : String,
    val clientSecret : String,
    val channelUrl : String,
    val triggerMenu : String? = null,
    val enableChatHistory : Boolean = false,
    val enableChatQueue : Boolean = false,
    val multiSession : Boolean? = null,
    val showTriggerMenu : Boolean = false,
    // --- Document Library / Summary Document (source knowledge display) ---
    // Setara dengan Chat.enable_summary_document di web. Kalau false, marker
    // {showSummaryButton=...} di teks bot TIDAK diproses/dibersihkan sama sekali.
    val enableSummaryDocument : Boolean = false,
    // Setara Chat.summary_document_message: prefix pesan yang dikirim ke bot
    // saat user tap tombol "SUMMARY" pada sebuah dokumen.
    val summaryDocumentMessage : String = "Please provide a summary from the document",
    // Setara Chat.summary_document_size_list: ukuran halaman default utk list dokumen.
    val summaryDocumentSizeList : Int = 5,
) {
    val basicToken : String = AuthHelper.generateBasicToken(clientId, clientSecret)
}