package com.imi.dolphin.livechat.contract

import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.FileValidationResult
import com.imi.dolphin.livechat.model.GenerativeRatingType
import com.imi.dolphin.livechat.model.QuickReply
import java.io.File

interface ChatConnector {

    fun connect();

    fun dispose();

    fun sendFile(file : File, type : Chat.Type)

    /**
     * Validasi file terhadap aturan upload di DolphinCore (karakter nama file, ekstensi
     * yang diizinkan lewat `acceptFile`, dan batas ukuran `maxUploadFileMb`) TANPA
     * mengirimnya. Berguna buat nampilin error tepat setelah user memilih file.
     *
     * sendFile() sudah memvalidasi ulang secara internal dan akan menolak file yang tidak
     * lolos (lihat FileValidationEvent), jadi memanggil ini opsional.
     */
    fun validateFile(file : File) : FileValidationResult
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

    /**
     * Ambil chatId generative untuk sebuah pesan AI yang statusnya GENERATED — dibutuhkan
     * sebelum bisa memanggil sendGenerativeRating(). SDK memanggil ini otomatis saat state
     * GENERATED tercapai kalau `enableGenerativeRating = true`; panggil manual hanya kalau
     * perlu retry setelah GenerativeRatingEvent(FAILED). Hasilnya dikirim via GenerativeRatingEvent.
     */
    fun fetchGenerativeChatId(transactionId: String)

    /**
     * Kirim rating 👍/👎 (fitur baru, terpisah dari reaction bar {like-survey:} lama) untuk
     * sebuah pesan AI generative. `generativeChatId` didapat dari GenerativeRatingEvent,
     * BUKAN dari Chat.id. `feedback` opsional — isi kalau rating DOWN disertai komentar user.
     * Hasilnya dikirim via RatingSubmittedEvent.
     */
    fun sendGenerativeRating(generativeChatId: String, rating: GenerativeRatingType, feedback: String? = null)

    /**
     * Toggle favorite sebuah chat generative (add atau remove).
     * `generativeChatId` didapat dari GenerativeRatingEvent — bukan transactionId/Chat.id.
     * Hasilnya dikirim via FavoriteToggleEvent.
     */
    fun toggleFavoriteChat(generativeChatId: String, isFavorite: Boolean)

    /**
     * Ambil daftar riwayat ticket/sesi (drawer "Riwayat"). Hasilnya dikirim via HistoryListEvent.
     * Endpoint-nya gak punya param page — buat "load more", panggil ulang dengan `count` yang
     * lebih besar dari sebelumnya (cek HistoryListEvent.hasMore dulu).
     *
     * @param count jumlah item yang diambil (default 5, sesuai desain drawer).
     */
    fun getHistoryList(count: Int = 5)

    /**
     * Ambil pesan-pesan dalam satu ticket riwayat (buka item drawer "Riwayat" yang di-tap).
     * `ticketNumber` didapat dari HistoryListEvent. Hasilnya dikirim via ChatHistoryEvent
     * (event yang sama dipakai untuk riwayat percakapan aktif).
     */
    fun getTicketHistory(ticketNumber: String)

    /**
     * Hapus satu entri ticket dari panel history (tombol tong sampah di drawer "Riwayat").
     * Hasilnya dikirim via HistoryDeleteEvent.
     */
    fun deleteHistoryItem(ticketNumber: String)

    /**
     * Mulai chat baru (tombol "+"). WAJIB dipanggil sebelum app clear tampilan chat lokal —
     * ini reset kontak & tutup ticket lama di server, biar pesan berikutnya gak nyambung ke
     * ticket sebelumnya. Hasilnya dikirim via NewChatEvent.
     */
    fun startNewChat()
}