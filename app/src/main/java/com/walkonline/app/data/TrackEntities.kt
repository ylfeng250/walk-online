package com.walkonline.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "track_sessions",
    indices = [
        Index(value = ["dateKey"]),
        Index(value = ["startTime"])
    ]
)
data class TrackSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    /** Local date key formatted as yyyy-MM-dd */
    val dateKey: String,
    val startTime: Long,
    val endTime: Long? = null,
    val isActive: Boolean = true,
    val isPaused: Boolean = false,
    val totalDistanceMeters: Double = 0.0,
    val activeDurationMs: Long = 0L,
    val pointCount: Int = 0,
    val maxSpeedMps: Float = 0f,
    val lastPointTime: Long? = null
)

@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(
            entity = TrackSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["sessionId", "timestamp"]),
        Index(value = ["dateKey", "timestamp"])
    ]
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sessionId: Long,
    /** Local date key formatted as yyyy-MM-dd for fast daily queries */
    val dateKey: String,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double = 0.0,
    val accuracy: Float = 0f,
    val speed: Float = 0f,
    val bearing: Float = 0f,
    val timestamp: Long,
    val provider: String = "gps"
)

data class DailySummary(
    val dateKey: String,
    val sessionCount: Int,
    val totalDistanceMeters: Double,
    val totalDurationMs: Long,
    val totalPoints: Int,
    val firstStartTime: Long,
    val lastEndTime: Long
)

@Entity(
    tableName = "saved_places",
    indices = [Index(value = ["lastVisitTime"])]
)
data class PlaceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val category: String = "足迹",
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double = 120.0,
    val visitCount: Int = 1,
    val totalStayMs: Long = 0L,
    val firstVisitTime: Long,
    val lastVisitTime: Long,
    val note: String = "",
    val isManual: Boolean = false
)

