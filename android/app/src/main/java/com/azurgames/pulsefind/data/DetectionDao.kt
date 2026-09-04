package com.azurgames.pulsefind.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DetectionDao {
    @Insert
    suspend fun insert(detection: Detection)

    @Query("SELECT * FROM detections ORDER BY timestampMillis DESC")
    fun observeAll(): Flow<List<Detection>>

    @Query("SELECT * FROM detections WHERE deviceAddress = :address ORDER BY timestampMillis DESC LIMIT 1")
    fun observeLastForDevice(address: String): Flow<Detection?>

    @Query("DELETE FROM detections")
    suspend fun clearAll()
}
