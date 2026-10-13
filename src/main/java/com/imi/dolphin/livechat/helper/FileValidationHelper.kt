package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.FileValidationResult
import java.io.File

internal object FileValidationHelper {

    private val RESTRICTED_CHARS = listOf(';', '.', '%')

    fun validate(file: File, dolphinCore: DolphinCore): FileValidationResult {
        if (!file.exists() || !file.canRead()) {
            return FileValidationResult.Invalid(
                FileValidationResult.Reason.FILE_NOT_READABLE,
                "File tidak ditemukan atau tidak bisa dibaca."
            )
        }

        val nameWithoutDots = file.name.split(".").joinToString("")
        if (RESTRICTED_CHARS.any { nameWithoutDots.contains(it) }) {
            return FileValidationResult.Invalid(
                FileValidationResult.Reason.RESTRICTED_CHARACTER,
                "Nama file tidak boleh mengandung karakter ; . atau %"
            )
        }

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

        val maxMb = dolphinCore.maxUploadFileMb
        if (maxMb != null && maxMb > 0) {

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