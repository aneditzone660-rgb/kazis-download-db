package com.example.storage

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.database.DownloadEntity
import com.example.models.FileCategory
import com.example.models.LocalFileItem
import com.example.models.StorageStats
import com.example.utils.FormatUtils
import com.example.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

class LocalStorageManager(private val context: Context) {

    fun getDownloadDirectory(): File = NetworkUtils.getDownloadsDirectory(context)

    fun listLocalFiles(downloadsFromDb: List<DownloadEntity>): List<LocalFileItem> {
        val dir = getDownloadDirectory()
        val dbByPath = downloadsFromDb.associateBy { it.filePath }
        val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") } ?: emptyList()

        return files.map { file ->
            val entity = dbByPath[file.absolutePath]
            val mime = entity?.mimeType ?: FormatUtils.guessMimeTypeFromFileName(file.name)
            val ext = FormatUtils.guessExtension(mime, file.name)
            LocalFileItem(
                name = file.name,
                path = file.absolutePath,
                sizeBytes = file.length(),
                lastModifiedMs = file.lastModified(),
                mimeType = mime,
                category = FormatUtils.categorize(mime, ext),
                sourceUrl = entity?.sourceUrl,
                downloadId = entity?.id
            )
        }.sortedByDescending { it.lastModifiedMs }
    }

    fun calculateStorageStats(files: List<LocalFileItem>): StorageStats {
        val dir = getDownloadDirectory()
        var video = 0L
        var audio = 0L
        var doc = 0L
        var other = 0L
        files.forEach { item ->
            when (item.category) {
                FileCategory.VIDEO -> video += item.sizeBytes
                FileCategory.AUDIO -> audio += item.sizeBytes
                FileCategory.DOCUMENT -> doc += item.sizeBytes
                else -> other += item.sizeBytes
            }
        }
        return StorageStats(
            appDownloadsBytes = video + audio + doc + other,
            availableBytes = NetworkUtils.getAvailableBytes(dir),
            totalBytes = NetworkUtils.getTotalBytes(dir),
            fileCount = files.size,
            videoBytes = video,
            audioBytes = audio,
            documentBytes = doc,
            otherBytes = other
        )
    }

    fun getContentUri(file: File): Uri {
        val authority = "${context.packageName}.fileprovider"
        return FileProvider.getUriForFile(context, authority, file)
    }

    fun openFile(filePath: String, mimeType: String): Result<Unit> {
        val file = File(filePath)
        if (!file.exists()) {
            return Result.failure(IllegalStateException("File not found on disk."))
        }
        return try {
            val uri = getContentUri(file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (_: ActivityNotFoundException) {
            Result.failure(IllegalStateException("No installed app can open this file format."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareFile(filePath: String, mimeType: String): Result<Unit> {
        val file = File(filePath)
        if (!file.exists()) {
            return Result.failure(IllegalStateException("File not found on disk."))
        }
        return try {
            val uri = getContentUri(file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, file.name).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun renameFile(currentPath: String, rawNewName: String): Result<File> {
        val dir = getDownloadDirectory()
        val currentFile = File(currentPath)
        if (!currentFile.exists()) {
            return Result.failure(IllegalStateException("Original file does not exist."))
        }
        return try {
            val currentExt = currentFile.extension
            val sanitized = FormatUtils.sanitizeFileName(rawNewName, currentExt)
            val target = File(dir, sanitized)
            FormatUtils.verifyInsideDirectory(dir, target)
            if (target.exists() && target.absolutePath != currentFile.absolutePath) {
                return Result.failure(IllegalStateException("A file with that name already exists."))
            }
            val ok = currentFile.renameTo(target)
            if (!ok) {
                Result.failure(IllegalStateException("Could not rename file."))
            } else {
                Result.success(target)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun deleteFile(filePath: String): Boolean {
        val dir = getDownloadDirectory()
        val file = File(filePath)
        return runCatching {
            FormatUtils.verifyInsideDirectory(dir, file)
            if (file.exists()) file.delete() else true
        }.getOrDefault(false)
    }

    /**
     * Scoped-storage safe export into public Downloads/KazisTube on Android 10+ (zero permissions).
     */
    suspend fun exportToPublicDownloads(file: File, mimeType: String): Boolean = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !file.exists()) return@withContext false
        return@withContext runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/KazisTube")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
            resolver.openOutputStream(itemUri)?.use { out ->
                FileInputStream(file).use { input ->
                    input.copyTo(out, bufferSize = 32 * 1024)
                }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
            true
        }.getOrDefault(false)
    }
}
