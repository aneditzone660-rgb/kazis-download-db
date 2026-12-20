package com.example.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "downloads",
    indices = [
        Index(value = ["status"]),
        Index(value = ["createdAtMs"]),
        Index(value = ["sourceUrl"])
    ]
)
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceUrl: String,
    val resolvedUrl: String,
    val fileName: String,
    val filePath: String,
    val mimeType: String,
    val category: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
    val status: String,
    val supportsResume: Boolean,
    val errorMessage: String? = null,
    val retryCount: Int = 0,
    val exportedToPublic: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val completedAtMs: Long? = null
)

@Entity(
    tableName = "browser_history",
    indices = [Index(value = ["visitedAtMs"]), Index(value = ["url"])]
)
data class BrowserHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val visitedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "bookmarks",
    indices = [Index(value = ["url"], unique = true)]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_preferences")
data class UserPreferenceEntity(
    @PrimaryKey val key: String,
    val value: String
)

@Entity(tableName = "queue_metadata")
data class QueueMetaEntity(
    @PrimaryKey val downloadId: Long,
    val priority: Int = 0,
    val etag: String? = null,
    val lastModifiedHeader: String? = null,
    val providerId: String = "direct_http",
    val lastAttemptMs: Long = System.currentTimeMillis()
)
