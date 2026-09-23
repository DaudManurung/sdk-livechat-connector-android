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
    // Fallback penyelesaian stream generative: sebagian backend gak selalu nutup stream
    // pakai state GENERATED atau ngisi sourceDocuments (lihat komentar isStreamDone di
    // StompConnector.processIncomingChat), jadi tombol rating/favorite bisa stuck disabled
    // selamanya. Kalau gak ada chunk STREAMING baru masuk buat satu transactionId dalam
    // durasi ini, SDK anggap stream tsb selesai & tetap panggil fetchGenerativeChatId().
    // Cuma efektif kalau enableGenerativeRating = true.
    val generativeStreamIdleTimeoutMs : Long = 6000L,
    // Tampilkan daftar "Sources" (dokumen rujukan) di bawah jawaban AI generative,
    // porting dari `Chat.enable_show_document_source` di web. Default false.
    val enableShowDocumentSource : Boolean = false,
    // TEST ONLY — JANGAN dipakai di app production. Endpoint /dolphin/apiv1/graph/*
    // (favorite chat & rating) butuh JWT dari POST /dolphin/apiv1/graph/auth, yang minta
    // username/password akun asli (bukan client credential), dan kredensial ini BEDA per
    // environment/tenant (mis. beta vs Apollo pakai akun berbeda) — makanya di-configure
    // di sini, bukan di-hardcode di SDK. Null = fitur favorite/rating gak akan bisa fetch
    // token (getFavoriteChats/toggleFavoriteChat/sendGenerativeRating bakal gagal).
    val generativeAuthUsername : String? = null,
    val generativeAuthPassword : String? = null,
    // Minta server ngirim jawaban generative secara streaming (token-by-token, chat
    // yang sama diupdate berkali-kali lewat Chat.State.STREAMING_FIRST -> STREAMING ->
    // GENERATED) alih-alih satu jawaban utuh langsung jadi. Porting dari `streaming_type`
    // di widget web (nilai yang dipakai web: "streaming"). Dikirim sebagai STOMP CONNECT
    // header `streamingType` (lihat StompConnector.buildStompHeader()) — null berarti
    // gak dikirim sama sekali (server pakai default lama/non-streaming).
    val streamingType : String? = null,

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