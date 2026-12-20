package com.example.utils

import android.net.Uri
import android.webkit.MimeTypeMap
import com.example.models.FileCategory
import java.io.File
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object FormatUtils {
    private val safeFileNameRegex = Regex("[^a-zA-Z0-9._\\-() ]")
    private val dateFormat = SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault())

    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return "—"
        if (bytes < 1024) return "$bytes B"
        val exp = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceAtMost(4)
        val unit = listOf("B", "KB", "MB", "GB", "TB")[exp]
        val value = bytes / 1024.0.pow(exp.toDouble())
        return if (value >= 100) String.format(Locale.US, "%.0f %s", value, unit)
        else String.format(Locale.US, "%.1f %s", value, unit)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0) return "0 B/s"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0) return "—"
        if (seconds < 60) return "${seconds}s"
        val mins = seconds / 60
        val secs = seconds % 60
        if (mins < 60) return "${mins}m ${secs}s"
        val hours = mins / 60
        val remMins = mins % 60
        return "${hours}h ${remMins}m"
    }

    fun formatDate(timestampMs: Long): String = dateFormat.format(Date(timestampMs))

    fun isValidHttpUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = java.net.URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.US)
            (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun isHttpsUrl(raw: String): Boolean {
        return try {
            val uri = java.net.URI(raw.trim())
            uri.scheme?.lowercase(Locale.US) == "https" && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun normalizeBrowserInput(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return "https://www.google.com"
        if (trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
        ) {
            return trimmed
        }
        val looksLikeDomain = !trimmed.contains(' ') && trimmed.contains('.') &&
            trimmed.substringAfterLast('.').length >= 2
        return if (looksLikeDomain) {
            "https://$trimmed"
        } else {
            val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8").replace("+", "%20")
            "https://www.google.com/search?q=$encoded"
        }
    }

    fun sanitizeFileName(rawName: String, fallbackExt: String = ""): String {
        val decoded = runCatching { URLDecoder.decode(rawName, "UTF-8") }.getOrDefault(rawName)
        val baseOnly = decoded.substringAfterLast('/').substringAfterLast('\\')
            .replace("..", "_")
            .replace(safeFileNameRegex, "_")
            .trim()
            .trim('.')
            .take(120)

        var clean = if (baseOnly.isBlank()) "kazistube_file_${System.currentTimeMillis()}" else baseOnly
        if (fallbackExt.isNotBlank() && !clean.contains('.')) {
            val ext = fallbackExt.trimStart('.').lowercase(Locale.US)
            if (ext.isNotBlank()) clean = "$clean.$ext"
        }
        return clean
    }

    fun resolveUniqueFile(directory: File, desiredName: String): File {
        directory.mkdirs()
        val sanitized = sanitizeFileName(desiredName)
        val dotIdx = sanitized.lastIndexOf('.')
        val base = if (dotIdx > 0) sanitized.substring(0, dotIdx) else sanitized
        val ext = if (dotIdx > 0) sanitized.substring(dotIdx) else ""
        var candidate = File(directory, sanitized)
        var counter = 1
        while (candidate.exists()) {
            candidate = File(directory, "${base}_${counter}${ext}")
            counter++
        }
        verifyInsideDirectory(directory, candidate)
        return candidate
    }

    fun verifyInsideDirectory(rootDir: File, targetFile: File) {
        val rootCanonical = rootDir.canonicalPath
        val targetCanonical = targetFile.canonicalPath
        require(targetCanonical == rootCanonical || targetCanonical.startsWith("$rootCanonical${File.separator}")) {
            "Invalid file path outside download directory"
        }
    }

    fun extractFileNameFromDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val utf8Match = Regex("filename\\*\\s*=\\s*UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(header)
        if (utf8Match != null) {
            return runCatching { URLDecoder.decode(utf8Match.groupValues[1].trim(), "UTF-8") }
                .getOrNull()?.takeIf { it.isNotBlank() }
        }
        val plainMatch = Regex("filename\\s*=\\s*\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(header)
        return plainMatch?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    fun guessExtension(mimeType: String?, fileName: String?): String {
        val fromName = fileName?.substringAfterLast('.', "")?.lowercase(Locale.US)
            ?.takeIf { it.isNotBlank() && it.length <= 6 && it.all(Char::isLetterOrDigit) }
        if (fromName != null) return fromName
        val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US)
        if (!cleanMime.isNullOrBlank()) {
            val mapped = MimeTypeMap.getSingleton().getExtensionFromMimeType(cleanMime)
            if (!mapped.isNullOrBlank()) return mapped
        }
        return when (cleanMime) {
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "video/x-matroska" -> "mkv"
            "audio/mpeg" -> "mp3"
            "audio/mp4", "audio/x-m4a" -> "m4a"
            "audio/ogg" -> "ogg"
            "application/pdf" -> "pdf"
            "application/zip" -> "zip"
            else -> ""
        }
    }

    fun guessMimeTypeFromFileName(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isBlank()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: when (ext) {
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "ogg" -> "audio/ogg"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "txt" -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    fun categorize(mimeType: String, extension: String): FileCategory {
        val mime = mimeType.lowercase(Locale.US)
        val ext = extension.lowercase(Locale.US)
        return when {
            mime.startsWith("video/") || ext in setOf("mp4", "webm", "mkv", "mov", "avi", "m4v", "3gp") ->
                FileCategory.VIDEO
            mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "wav", "flac", "ogg", "aac", "opus") ->
                FileCategory.AUDIO
            mime == "application/pdf" || mime.startsWith("text/") ||
                mime.contains("document") || mime.contains("spreadsheet") || mime.contains("presentation") ||
                ext in setOf("pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx", "csv", "epub") ->
                FileCategory.DOCUMENT
            else -> FileCategory.OTHER
        }
    }

    fun getSupportedFormats(): List<String> = listOf("MP4", "WebM", "MP3", "M4A", "PDF", "ZIP", "WAV", "DOCX")
}
