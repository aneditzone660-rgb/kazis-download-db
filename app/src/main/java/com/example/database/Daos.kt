package com.example.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status IN ('DOWNLOADING', 'QUEUED') ORDER BY createdAtMs ASC")
    suspend fun getActiveOrQueued(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE status = 'DOWNLOADING'")
    suspend fun getDownloading(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE sourceUrl = :url AND status IN ('QUEUED', 'DOWNLOADING', 'PAUSED', 'COMPLETED') ORDER BY createdAtMs DESC LIMIT 1")
    suspend fun findDuplicateByUrl(url: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE filePath = :path LIMIT 1")
    suspend fun getByFilePath(path: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadEntity): Long

    @Update
    suspend fun update(entity: DownloadEntity)

    @Query("UPDATE downloads SET status = :status, speedBytesPerSec = 0, etaSeconds = -1, errorMessage = :error, updatedAtMs = :now WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, error: String? = null, now: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET downloadedBytes = :downloaded, totalBytes = :total, speedBytesPerSec = :speed, etaSeconds = :eta, supportsResume = :supportsResume, status = :status, updatedAtMs = :now WHERE id = :id")
    suspend fun updateProgress(
        id: Long,
        downloaded: Long,
        total: Long,
        speed: Long,
        eta: Long,
        supportsResume: Boolean,
        status: String,
        now: Long = System.currentTimeMillis()
    )

    @Query("UPDATE downloads SET fileName = :newName, filePath = :newPath, updatedAtMs = :now WHERE id = :id")
    suspend fun updateFileLocation(id: Long, newName: String, newPath: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET status = 'PAUSED', speedBytesPerSec = 0, etaSeconds = -1, updatedAtMs = :now WHERE status = 'DOWNLOADING'")
    suspend fun resetInFlightDownloads(now: Long = System.currentTimeMillis())

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloads WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinished()

    @Query("DELETE FROM downloads")
    suspend fun clearAll()
}

@Dao
interface BrowserHistoryDao {
    @Query("SELECT * FROM browser_history ORDER BY visitedAtMs DESC LIMIT 300")
    fun observeAll(): Flow<List<BrowserHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: BrowserHistoryEntity)

    @Query("DELETE FROM browser_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM browser_history")
    suspend fun clearAll()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE url = :url LIMIT 1")
    suspend fun findByUrl(url: String): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface PreferenceDao {
    @Query("SELECT * FROM user_preferences")
    fun observeAll(): Flow<List<UserPreferenceEntity>>

    @Query("SELECT value FROM user_preferences WHERE `key` = :key LIMIT 1")
    suspend fun getValue(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(pref: UserPreferenceEntity)
}

@Dao
interface QueueMetaDao {
    @Query("SELECT * FROM queue_metadata WHERE downloadId = :downloadId LIMIT 1")
    suspend fun get(downloadId: Long): QueueMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(meta: QueueMetaEntity)

    @Query("DELETE FROM queue_metadata WHERE downloadId = :downloadId")
    suspend fun delete(downloadId: Long)
}
