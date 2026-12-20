package com.example.services

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.example.KazisTubeApp
import com.example.notifications.DownloadNotificationHelper

class DownloadForegroundService : Service() {

    private lateinit var notificationHelper: DownloadNotificationHelper

    override fun onCreate() {
        super.onCreate()
        notificationHelper = (application as KazisTubeApp).notificationHelper
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_UPDATE -> {
                val activeCount = intent.getIntExtra(EXTRA_ACTIVE_COUNT, 1)
                val fileName = intent.getStringExtra(EXTRA_FILE_NAME) ?: "KazisTube"
                val downloaded = intent.getLongExtra(EXTRA_DOWNLOADED, 0L)
                val total = intent.getLongExtra(EXTRA_TOTAL, -1L)
                val speed = intent.getLongExtra(EXTRA_SPEED, 0L)
                promoteForeground(activeCount, fileName, downloaded, total, speed)
            }

            else -> {
                promoteForeground(1, "Preparing download...", 0L, -1L, 0L)
            }
        }
        return START_NOT_STICKY
    }

    private fun promoteForeground(
        activeCount: Int,
        fileName: String,
        downloaded: Long,
        total: Long,
        speed: Long
    ) {
        val notification = notificationHelper.buildForegroundNotification(
            activeCount = activeCount,
            primaryFileName = fileName,
            downloadedBytes = downloaded,
            totalBytes = total,
            speedBytesPerSec = speed
        )
        runCatching {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                DownloadNotificationHelper.FOREGROUND_NOTIFICATION_ID,
                notification,
                type
            )
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.action.DOWNLOAD_START"
        const val ACTION_UPDATE = "com.example.action.DOWNLOAD_UPDATE"
        const val ACTION_STOP = "com.example.action.DOWNLOAD_STOP"
        const val EXTRA_ACTIVE_COUNT = "active_count"
        const val EXTRA_FILE_NAME = "file_name"
        const val EXTRA_DOWNLOADED = "downloaded"
        const val EXTRA_TOTAL = "total"
        const val EXTRA_SPEED = "speed"
    }
}
