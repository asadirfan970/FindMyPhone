package com.example.findmyphone.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "logs")
data class LogEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long,
    val triggerType: String, // "KEYWORD" or "LOCATE"
    val keyword: String,
    val sourceApp: String, // Package name or "SMS"
    val messageContent: String,
    val actionTaken: String, // "ALARM_PLAYED", "LOCATION_SENT", etc.
    val locationData: String? = null // Coordinates if applicable
)
