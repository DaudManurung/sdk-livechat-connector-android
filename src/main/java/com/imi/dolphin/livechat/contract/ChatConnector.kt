package com.imi.dolphin.livechat.contract

import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.QuickReply
import java.io.File

interface ChatConnector {

    fun connect();

    fun dispose();

    fun sendFile(file : File, type : Chat.Type)

    fun sendMessage(message : String);

    /**
     * Kirim reaction bar (👍/👎) dari sebuah QuickReply yang reactionType-nya
     * LIKE/DISLIKE. Bubble outgoing yang tampil ke user otomatis pakai emoji,
     * bukan payload mentah ("{like-survey:...}").
     */
    fun sendReaction(quickReply: QuickReply);

    fun cancelStreaming(transactionId : String);

    /**
     * Set/override trigger menu untuk sesi chat berikutnya. WAJIB dipanggil SEBELUM connect(),
     * karena trigger menu otomatis terkirim begitu koneksi & session terbentuk.
     *
     * Contoh pemakaian dari aplikasi:
     * ```
     * chatConnector.setTriggerMenu("Info Produk A")
     * chatConnector.connect()
     * ```
     *
     * @param menu teks menu/topik yang mau otomatis dikirim ke bot begitu chat connect
     * @param showTriggerMenu true (default) untuk mengaktifkan trigger menu ini
     */
    fun setTriggerMenu(menu : String, showTriggerMenu : Boolean = true);

    /**
     * Cek apakah sesi chat saat ini sedang ditangani agent manusia (sudah terjadi handover)
     * atau masih bot. Berguna kalau UI baru dimount setelah handover terjadi, jadi tidak
     * bergantung sepenuhnya pada HandoverEvent yang cuma terpost sekali saat transisi.
     */
    fun isHandedOverToAgent() : Boolean

    // --- Document Library / Summary Document ---

    /** Load daftar dokumen Document Library. Hasil dikirim lewat SummaryDocumentListEvent. */
    fun getSummaryDocumentList(page: Int = 1, size: Int = 5, search: String = "", showUserDocs: Boolean = true)

    /** Upload dokumen baru ke Document Library. Hasil dikirim lewat SummaryDocumentUploadEvent. */
    fun uploadSummaryDocument(file: File)

    /** Hapus dokumen dari Document Library. Hasil dikirim lewat SummaryDocumentDeleteEvent. */
    fun deleteSummaryDocument(documentId: String)

    /** Minta bot menjawab berdasarkan dokumen tertentu (tombol "SUMMARY" di Document Library). */
    fun sendSummaryDocument(documentId: String, message: String)

}