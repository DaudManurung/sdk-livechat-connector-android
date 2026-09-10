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
    // Aktifkan fitur rating 👍/👎 untuk pesan AI generative (REST-based, terpisah dari
    // reaction bar lama berbasis {like-survey:}). Default false biar tidak mengubah
    // perilaku existing app yang belum siap pakai fitur ini.
    val enableGenerativeRating : Boolean = false,
    // Tampilkan daftar "Sources" (dokumen rujukan) di bawah jawaban AI generative,
    // porting dari `Chat.enable_show_document_source` di web. Default false.
    val enableShowDocumentSource : Boolean = false,

    // --- Validasi upload file (porting dari isValidToUpload() + enable_max_upload_file web) ---
    // Daftar ekstensi yang diizinkan, dipisah koma, tanpa titik. Contoh:
    // "jpg,jpeg,png,pdf,doc,docx,xls,xlsx". Kosong/null = semua ekstensi diterima.
    val acceptFile : String? = null,
    // Batas ukuran file dalam MB. Null = tanpa batas. Setara `max_upload_file` di web
    // (web pakai satuan MB desimal: size / 1_000_000, bukan pembagian 1024).
    val maxUploadFileMb : Int? = null,
    // Pesan saat file melebihi batas. Placeholder `[max_filesize]` diganti otomatis
    // dengan nilai maxUploadFileMb, sama seperti `max_upload_message` di web.
    val maxUploadMessage : String = "Ukuran file melebihi batas maksimum [max_filesize].",
) {
    val basicToken : String = AuthHelper.generateBasicToken(clientId, clientSecret)
}