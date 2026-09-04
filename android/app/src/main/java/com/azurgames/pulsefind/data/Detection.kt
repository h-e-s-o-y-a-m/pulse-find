package com.azurgames.pulsefind.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One recorded "last seen here" event — written only at the moment a paired
 * device's ACL connection drops (see DeviceDisconnectReceiver), never from
 * continuous polling.
 */
@Entity(tableName = "detections")
data class Detection(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceAddress: String,
    val deviceName: String,
    val latitude: Double,
    val longitude: Double,
    val timestampMillis: Long,
)
