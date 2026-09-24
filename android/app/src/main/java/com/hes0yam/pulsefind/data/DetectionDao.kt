package com.hes0yam.pulsefind.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface DetectionDao {
    @Insert
    suspend fun insert(detection: Detection)

    @Query("DELETE FROM detections WHERE id NOT IN (SELECT id FROM detections ORDER BY timestampMillis DESC LIMIT 500)")
    suspend fun deleteOlderThanHistoryLimit()

    @Transaction
    suspend fun insertAndPrune(detection: Detection) {
        insert(detection)
        deleteOlderThanHistoryLimit()
    }

    /** Keeps the history screen bounded while retaining the newest records. */
    @Query("SELECT * FROM detections ORDER BY timestampMillis DESC LIMIT 500")
    fun observeAll(): Flow<List<Detection>>

    @Query("SELECT * FROM detections WHERE deviceAddress = :address ORDER BY timestampMillis DESC LIMIT 1")
    fun observeLastForDevice(address: String): Flow<Detection?>

    @Query("DELETE FROM detections")
    suspend fun clearAll()
}
