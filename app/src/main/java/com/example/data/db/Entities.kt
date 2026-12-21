package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "blocked_apps")
data class BlockedAppEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val addedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "prayer_logs")
data class PrayerLogEntity(
    @PrimaryKey val id: String, // e.g. "2026-12-20_fajr"
    val dateKey: String,
    val prayerKey: String,
    val scheduledTimeMillis: Long,
    val confirmedAtMillis: Long,
)
