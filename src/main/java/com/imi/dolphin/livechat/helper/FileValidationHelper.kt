package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.FileValidationResult
import java.io.File

/**
 * Validasi file sebelum upload, porting dari web bundle:
 * - `isValidToUpload()` → cek karakter terlarang di nama file + cek ekstensi vs accept_file
 * - blok `enable_max_upload_file` di uploadAttachment() → cek ukuran file
 */
internal object FileValidationHelper {

    /**
     * Karakter yang tidak boleh ada di nama file (di luar ekstensi). Persis sama dengan
     * `restrictedCharInFilename` di web. Alasannya: nama file ini masuk ke URL path
     * `/webchat/in/<type>/<filename>` saat di-download balik, jadi karakter ini bisa
     * bikin path-nya rusak.
     */
    private val RESTRICTED_CHARS = listOf(';', '.', '%')

    fun validate(file: File, dolphinCore: DolphinCore): FileValidationResult {
        if (!file.exists() || !file.canRead()) {
            return FileValidationResult.Invalid(
                FileValidationResult.Reason.FILE_NOT_READABLE,
                "File tidak ditemukan atau tidak bisa dibaca."
            )
        }

        // --- 1. Cek karakter terlarang di nama file (di luar ekstensi) ---
        // Web: split nama by '.', join lagi tanpa titik, lalu cek tiap karakter terlarang.
        // Efeknya: titik pemisah ekstensi tidak dihitung, tapi titik KEDUA (mis. "a.b.pdf")
        // akan terdeteksi sebagai pelanggaran — perilaku ini dipertahankan biar sama dgn web.
        val nameWithoutDots = file.name.split(".").joinToString("")
        if (RESTRICTED_CHARS.any { nameWithoutDots.contains(it) }) {
            return FileValidationResult.Invalid(
                FileValidationResult.Reason.RESTRICTED_CHARACTER,
                "Nama file tidak boleh mengandung karakter ; . atau %"
            )
        }

        // --- 2. Cek ekstensi vs acceptFile ---
        // Catatan: web-nya sendiri BUGGY di sini (checkAcceptedFileTypeByBrowser cuma cek
        // apakah string 'ext' ada di daftar, bukan membandingkan ekstensi file yang asli).
        // Di SDK ini sengaja diimplementasi dengan benar: bandingkan ekstensi file betulan.
        val acceptFile = dolphinCore.acceptFile
        if (!acceptFile.isNullOrBlank()) {
            val allowed = acceptFile.split(",")
                .map { it.trim().removePrefix(".").lowercase() }
                .filter { it.isNotEmpty() }
            val extension = file.extension.lowercase()

            if (allowed.isNotEmpty() && extension !in allowed) {
                return FileValidationResult.Invalid(
                    FileValidationResult.Reason.EXTENSION_NOT_ACCEPTED,
                    "Tipe file .$extension tidak didukung. Yang diizinkan: ${allowed.joinToString(", ")}"
                )
            }
        }

        // --- 3. Cek ukuran file ---
        val maxMb = dolphinCore.maxUploadFileMb
        if (maxMb != null && maxMb > 0) {
            // Web pakai MB desimal (size / 1_000_000), bukan MiB — dipertahankan biar
            // batasnya identik dengan yang berlaku di webchat.
            val fileSizeMb = file.length().toDouble() / 1_000_000
            if (fileSizeMb > maxMb) {
                val message = dolphinCore.maxUploadMessage
                    .replace("[max_filesize]", "${maxMb}MB", ignoreCase = true)
                return FileValidationResult.Invalid(
                    FileValidationResult.Reason.EXCEEDS_MAX_SIZE,
                    message
                )
            }
        }

        return FileValidationResult.Valid
    }
}