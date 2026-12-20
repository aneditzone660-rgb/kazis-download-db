package com.example.downloader

import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.database.AppRepository
import com.example.database.DownloadEntity
import com.example.database.QueueMetaEntity
import com.example.models.AppSettings
import com.example.models.DownloadStatus
import com.example.notifications.DownloadNotificationHelper
import com.example.services.DownloadForegroundService
import com.example.storage.LocalStorageManager
import com.example.utils.FormatUtils
import com.example.utils.NetworkUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap

data class EnqueueRequest(
    val sourceUrl: String,
    val resolvedUrl: String,
    val fileName: String,
    val mimeType: String,
    val totalBytes: Long,
    val supportsResume: Boolean,
    val allowDuplicate: Boolean = false
)

sealed class EnqueueResult {
    data class Enqueued(val downloadId: Long) : EnqueueResult()
    data class DuplicateFound(val existing: DownloadEntity) : EnqueueResult()
    data class Rejected(val reason: String) : EnqueueResult()
}

class DownloadEngine(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val repository: AppRepository,
    private val storageManager: LocalStorageManager,
    private val notificationHelper: DownloadNotificationHelper
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val activeCalls = ConcurrentHashMap<Long, Call>()
    private val pausedFlags = ConcurrentHashMap<Long, Boolean>()
    private val cancelledFlags = ConcurrentHashMap<Long, Boolean>()

    private val _engineEvents = MutableStateFlow<String?>(null)
    val engineEvents: StateFlow<String?> = _engineEvents.asStateFlow()

    @Volatile
    private var currentSettings: AppSettings = AppSettings()

    init {
        scope.launch {
            repository.resetInFlightDownloads()
            repository.settings.collect { settings ->
                currentSettings = settings
            }
        }
    }

    fun clearEvent() {
        _engineEvents.value = null
    }

    suspend fun enqueue(req: EnqueueRequest): EnqueueResult {
        if (!FormatUtils.isHttpsUrl(req.resolvedUrl)) {
            return EnqueueResult.Rejected("Only secure HTTPS URLs can be downloaded.")
        }

        if (!req.allowDuplicate) {
            val duplicate = repository.findDuplicateByUrl(req.sourceUrl)
            if (duplicate != null) {
                return EnqueueResult.DuplicateFound(duplicate)
            }
        }

        val dir = storageManager.getDownloadDirectory()
        val availableBytes = NetworkUtils.getAvailableBytes(dir)
        val requiredBytes = if (req.totalBytes > 0) req.totalBytes + (5L * 1024 * 1024) else 5L * 1024 * 1024
        if (availableBytes in 1 until requiredBytes) {
            return EnqueueResult.Rejected(
                "Insufficient storage. Available: ${FormatUtils.formatBytes(availableBytes)}"
            )
        }

        val targetFile = FormatUtils.resolveUniqueFile(dir, req.fileName)
        val ext = FormatUtils.guessExtension(req.mimeType, targetFile.name)
        val category = FormatUtils.categorize(req.mimeType, ext).name

        val entity = DownloadEntity(
            sourceUrl = req.sourceUrl,
            resolvedUrl = req.resolvedUrl,
            fileName = targetFile.name,
            filePath = targetFile.absolutePath,
            mimeType = req.mimeType.ifBlank { "application/octet-stream" },
            category = category,
            totalBytes = req.totalBytes,
            downloadedBytes = 0L,
            speedBytesPerSec = 0L,
            etaSeconds = -1L,
            status = DownloadStatus.QUEUED.name,
            supportsResume = req.supportsResume
        )

        val newId = repository.insertDownload(entity)
        repository.upsertQueueMeta(
            QueueMetaEntity(
                downloadId = newId,
                providerId = "direct_http"
            )
        )

        pumpQueue()
        return EnqueueResult.Enqueued(newId)
    }

    fun pause(downloadId: Long) {
        pausedFlags[downloadId] = true
        activeCalls[downloadId]?.cancel()
        activeJobs[downloadId]?.cancel()
        scope.launch {
            repository.updateDownloadStatus(downloadId, DownloadStatus.PAUSED.name, null)
            pumpQueue()
        }
    }

    fun resume(downloadId: Long) {
        pausedFlags[downloadId] = false
        cancelledFlags[downloadId] = false
        scope.launch {
            val entity = repository.getDownloadById(downloadId) ?: return@launch
            if (!entity.supportsResume && entity.downloadedBytes > 0L) {
                _engineEvents.value = "Server does not support resume — restarting from 0 B."
            }
            repository.updateDownloadStatus(downloadId, DownloadStatus.QUEUED.name, null)
            pumpQueue()
        }
    }

    fun cancel(downloadId: Long) {
        cancelledFlags[downloadId] = true
        activeCalls[downloadId]?.cancel()
        activeJobs[downloadId]?.cancel()
        scope.launch {
            val entity = repository.getDownloadById(downloadId)
            if (entity != null) {
                val partFile = File("${entity.filePath}.part")
                if (partFile.exists()) partFile.delete()
            }
            repository.updateDownloadStatus(downloadId, DownloadStatus.CANCELLED.name, null)
            pumpQueue()
        }
    }

    fun retry(downloadId: Long) {
        pausedFlags[downloadId] = false
        cancelledFlags[downloadId] = false
        scope.launch {
            val entity = repository.getDownloadById(downloadId) ?: return@launch
            repository.updateDownload(
                entity.copy(
                    status = DownloadStatus.QUEUED.name,
                    errorMessage = null,
                    speedBytesPerSec = 0L,
                    etaSeconds = -1L,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            pumpQueue()
        }
    }

    fun deleteEntry(downloadId: Long, deleteFileToo: Boolean) {
        cancelledFlags[downloadId] = true
        activeCalls[downloadId]?.cancel()
        activeJobs[downloadId]?.cancel()
        scope.launch {
            val entity = repository.getDownloadById(downloadId)
            if (entity != null) {
                File("${entity.filePath}.part").delete()
                if (deleteFileToo) {
                    storageManager.deleteFile(entity.filePath)
                }
            }
            repository.deleteDownloadById(downloadId)
            pumpQueue()
        }
    }

    fun pauseAll() {
        val ids = activeJobs.keys.toList()
        ids.forEach { pause(it) }
    }

    private fun pumpQueue() {
        scope.launch {
            val settings = runCatching { repository.settings.first() }.getOrDefault(currentSettings)
            currentSettings = settings
            val maxSlots = settings.maxConcurrentDownloads.coerceIn(1, 5)
            val queuedItems = repository.getActiveOrQueued()
                .filter { it.status == DownloadStatus.QUEUED.name && !activeJobs.containsKey(it.id) }

            var availableSlots = (maxSlots - activeJobs.size).coerceAtLeast(0)
            for (item in queuedItems) {
                if (availableSlots <= 0) break
                startWorker(item.id)
                availableSlots--
            }

            if (activeJobs.isNotEmpty()) {
                startForegroundService()
            } else {
                stopForegroundService()
            }
        }
    }

    private fun startWorker(downloadId: Long) {
        if (activeJobs.containsKey(downloadId)) return
        pausedFlags[downloadId] = false
        cancelledFlags[downloadId] = false

        val job = scope.launch {
            try {
                executeDownload(downloadId)
            } finally {
                activeJobs.remove(downloadId)
                activeCalls.remove(downloadId)
                if (activeJobs.isEmpty()) {
                    stopForegroundService()
                }
                pumpQueue()
            }
        }
        activeJobs[downloadId] = job
        startForegroundService()
    }

    private suspend fun executeDownload(downloadId: Long) {
        val entity = repository.getDownloadById(downloadId) ?: return
        val settings = currentSettings

        if (!NetworkUtils.isNetworkAvailable(context)) {
            repository.updateDownloadStatus(downloadId, DownloadStatus.FAILED.name, "No internet connection.")
            notificationHelper.showFailedNotification(downloadId, entity.fileName, "No internet connection.", settings.notificationsEnabled)
            return
        }

        if (settings.wifiOnly && !NetworkUtils.isWifiConnected(context)) {
            repository.updateDownloadStatus(downloadId, DownloadStatus.PAUSED.name, "Waiting for Wi-Fi connection.")
            _engineEvents.value = "Wi-Fi only mode enabled. Connect to Wi-Fi to resume."
            return
        }

        val finalFile = File(entity.filePath)
        val partFile = File("${entity.filePath}.part")
        val dir = storageManager.getDownloadDirectory()
        FormatUtils.verifyInsideDirectory(dir, finalFile)
        FormatUtils.verifyInsideDirectory(dir, partFile)
        dir.mkdirs()

        val existingBytes = if (entity.supportsResume && partFile.exists()) partFile.length() else 0L
        if (!entity.supportsResume && partFile.exists()) {
            partFile.delete()
        }

        val reqBuilder = Request.Builder()
            .url(entity.resolvedUrl)
            .get()
            .header("User-Agent", "KazisTube/1.0.0 (Android)")

        if (existingBytes > 0L && entity.supportsResume) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        repository.updateDownloadStatus(downloadId, DownloadStatus.DOWNLOADING.name, null)

        try {
            val call = okHttpClient.newCall(reqBuilder.build())
            activeCalls[downloadId] = call

            call.execute().use { response ->
                val code = response.code
                if (!response.isSuccessful && code != 206) {
                    throw IOException("Server returned HTTP $code ${response.message}")
                }

                val isResumedResponse = code == 206 && existingBytes > 0L
                val acceptRanges = response.header("Accept-Ranges")?.lowercase().orEmpty()
                val supportsResume = entity.supportsResume || acceptRanges.contains("bytes") || code == 206

                val body = response.body ?: throw IOException("Empty response body from server.")
                val bodyLength = body.contentLength()
                val totalBytes = when {
                    isResumedResponse && bodyLength > 0 -> existingBytes + bodyLength
                    !isResumedResponse && bodyLength > 0 -> bodyLength
                    else -> entity.totalBytes
                }

                var downloaded = if (isResumedResponse) existingBytes else 0L
                if (!isResumedResponse && partFile.exists()) {
                    partFile.delete()
                }

                val buffer = ByteArray(16 * 1024)
                var lastEmitTime = System.currentTimeMillis()
                var bytesSinceLastEmit = 0L
                var smoothedSpeed = 0L

                val writeStream = if (isResumedResponse) {
                    val raf = RandomAccessFile(partFile, "rw")
                    raf.seek(existingBytes)
                    raf
                } else {
                    null
                }
                val fileOut = if (!isResumedResponse) FileOutputStream(partFile, false) else null

                try {
                    body.byteStream().use { input ->
                        while (true) {
                            if (pausedFlags[downloadId] == true || cancelledFlags[downloadId] == true) {
                                break
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            if (writeStream != null) {
                                writeStream.write(buffer, 0, read)
                            } else {
                                fileOut?.write(buffer, 0, read)
                            }
                            downloaded += read
                            bytesSinceLastEmit += read

                            val now = System.currentTimeMillis()
                            val elapsed = now - lastEmitTime
                            if (elapsed >= 450L) {
                                val instantSpeed = (bytesSinceLastEmit * 1000L) / elapsed.coerceAtLeast(1L)
                                smoothedSpeed = if (smoothedSpeed == 0L) instantSpeed else ((smoothedSpeed * 6 + instantSpeed * 4) / 10)
                                val eta = if (totalBytes > downloaded && smoothedSpeed > 0) {
                                    (totalBytes - downloaded) / smoothedSpeed
                                } else -1L

                                repository.updateDownloadProgress(
                                    id = downloadId,
                                    downloaded = downloaded,
                                    total = totalBytes,
                                    speed = smoothedSpeed,
                                    eta = eta,
                                    supportsResume = supportsResume,
                                    status = DownloadStatus.DOWNLOADING.name
                                )
                                updateForegroundNotification(entity.fileName, downloaded, totalBytes, smoothedSpeed)
                                lastEmitTime = now
                                bytesSinceLastEmit = 0L
                            }
                        }
                    }
                } finally {
                    runCatching { writeStream?.close() }
                    runCatching { fileOut?.flush(); fileOut?.close() }
                }

                if (cancelledFlags[downloadId] == true) {
                    partFile.delete()
                    repository.updateDownloadStatus(downloadId, DownloadStatus.CANCELLED.name, null)
                    return
                }

                if (pausedFlags[downloadId] == true) {
                    repository.updateDownloadProgress(
                        id = downloadId,
                        downloaded = downloaded,
                        total = totalBytes,
                        speed = 0L,
                        eta = -1L,
                        supportsResume = supportsResume,
                        status = DownloadStatus.PAUSED.name
                    )
                    return
                }

                // Finalize file atomically without overwriting existing unrelated files.
                val destination = if (finalFile.exists() && finalFile.length() > 0L) {
                    FormatUtils.resolveUniqueFile(dir, finalFile.name)
                } else {
                    finalFile
                }

                val renamed = partFile.renameTo(destination)
                if (!renamed) {
                    partFile.copyTo(destination, overwrite = true)
                    partFile.delete()
                }

                val finalSize = destination.length()
                val exported = if (settings.exportToPublicDownloads) {
                    storageManager.exportToPublicDownloads(destination, entity.mimeType)
                } else false

                repository.updateDownload(
                    entity.copy(
                        fileName = destination.name,
                        filePath = destination.absolutePath,
                        totalBytes = finalSize,
                        downloadedBytes = finalSize,
                        speedBytesPerSec = 0L,
                        etaSeconds = 0L,
                        supportsResume = supportsResume,
                        status = DownloadStatus.COMPLETED.name,
                        exportedToPublic = exported,
                        errorMessage = null,
                        updatedAtMs = System.currentTimeMillis(),
                        completedAtMs = System.currentTimeMillis()
                    )
                )
                notificationHelper.showCompletedNotification(downloadId, destination.name, settings.notificationsEnabled)
            }
        } catch (_: CancellationException) {
            if (pausedFlags[downloadId] == true) {
                repository.updateDownloadStatus(downloadId, DownloadStatus.PAUSED.name, null)
            } else if (cancelledFlags[downloadId] == true) {
                partFile.delete()
                repository.updateDownloadStatus(downloadId, DownloadStatus.CANCELLED.name, null)
            }
        } catch (e: Exception) {
            if (pausedFlags[downloadId] == true) {
                repository.updateDownloadStatus(downloadId, DownloadStatus.PAUSED.name, null)
                return
            }
            if (cancelledFlags[downloadId] == true) {
                partFile.delete()
                repository.updateDownloadStatus(downloadId, DownloadStatus.CANCELLED.name, null)
                return
            }

            val latest = repository.getDownloadById(downloadId)
            val retries = (latest?.retryCount ?: 0) + 1
            if (settings.autoRetry && retries <= 2 && NetworkUtils.isNetworkAvailable(context)) {
                repository.updateDownload(
                    (latest ?: entity).copy(
                        status = DownloadStatus.QUEUED.name,
                        retryCount = retries,
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L,
                        errorMessage = "Retrying ($retries/2)...",
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
                delay(1800L)
            } else {
                val msg = e.message ?: "Download interrupted."
                repository.updateDownload(
                    (latest ?: entity).copy(
                        status = DownloadStatus.FAILED.name,
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L,
                        errorMessage = msg,
                        retryCount = retries,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
                notificationHelper.showFailedNotification(downloadId, entity.fileName, msg, settings.notificationsEnabled)
            }
        }
    }

    private fun startForegroundService() {
        val intent = Intent(context, DownloadForegroundService::class.java).apply {
            action = DownloadForegroundService.ACTION_START
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private fun updateForegroundNotification(fileName: String, downloaded: Long, total: Long, speed: Long) {
        val intent = Intent(context, DownloadForegroundService::class.java).apply {
            action = DownloadForegroundService.ACTION_UPDATE
            putExtra(DownloadForegroundService.EXTRA_ACTIVE_COUNT, activeJobs.size.coerceAtLeast(1))
            putExtra(DownloadForegroundService.EXTRA_FILE_NAME, fileName)
            putExtra(DownloadForegroundService.EXTRA_DOWNLOADED, downloaded)
            putExtra(DownloadForegroundService.EXTRA_TOTAL, total)
            putExtra(DownloadForegroundService.EXTRA_SPEED, speed)
        }
        runCatching { context.startService(intent) }
    }

    private fun stopForegroundService() {
        val intent = Intent(context, DownloadForegroundService::class.java).apply {
            action = DownloadForegroundService.ACTION_STOP
        }
        runCatching { context.startService(intent) }
    }
}
