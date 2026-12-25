package com.walkonline.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: TrackSessionEntity): Long

    @Update
    suspend fun updateSession(session: TrackSessionEntity)

    @Query("SELECT * FROM track_sessions WHERE isActive = 1 ORDER BY startTime DESC LIMIT 1")
    suspend fun getActiveSession(): TrackSessionEntity?

    @Query("SELECT * FROM track_sessions WHERE isActive = 1 ORDER BY startTime DESC LIMIT 1")
    fun observeActiveSession(): Flow<TrackSessionEntity?>

    @Query("SELECT * FROM track_sessions WHERE id = :sessionId")
    suspend fun getSessionById(sessionId: Long): TrackSessionEntity?

    @Query("SELECT * FROM track_sessions ORDER BY startTime DESC")
    fun observeAllSessions(): Flow<List<TrackSessionEntity>>

    @Query("SELECT * FROM track_sessions ORDER BY startTime ASC")
    suspend fun getAllSessions(): List<TrackSessionEntity>

    @Query("SELECT * FROM track_sessions WHERE startTime = :startTime LIMIT 1")
    suspend fun findSessionByStartTime(startTime: Long): TrackSessionEntity?

    @Query("SELECT * FROM track_sessions WHERE dateKey = :dateKey ORDER BY startTime DESC")
    fun observeSessionsByDate(dateKey: String): Flow<List<TrackSessionEntity>>

    @Query(
        """
        SELECT 
            dateKey,
            COUNT(*) AS sessionCount,
            COALESCE(SUM(totalDistanceMeters), 0.0) AS totalDistanceMeters,
            COALESCE(SUM(activeDurationMs), 0) AS totalDurationMs,
            COALESCE(SUM(pointCount), 0) AS totalPoints,
            MIN(startTime) AS firstStartTime,
            MAX(COALESCE(endTime, lastPointTime, startTime)) AS lastEndTime
        FROM track_sessions
        GROUP BY dateKey
        ORDER BY dateKey DESC
        """
    )
    fun observeDailySummaries(): Flow<List<DailySummary>>

    @Query("SELECT DISTINCT dateKey FROM track_sessions ORDER BY dateKey DESC")
    fun observeTrackedDates(): Flow<List<String>>

    @Query("DELETE FROM track_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("DELETE FROM track_sessions WHERE dateKey = :dateKey")
    suspend fun deleteSessionsByDate(dateKey: String)

    @Query("DELETE FROM track_sessions")
    suspend fun deleteAllSessions()

    // --- Points ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoint(point: TrackPointEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoints(points: List<TrackPointEntity>)

    @Query("SELECT * FROM track_points WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun observePointsBySession(sessionId: Long): Flow<List<TrackPointEntity>>

    @Query("SELECT * FROM track_points WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    suspend fun getPointsBySession(sessionId: Long): List<TrackPointEntity>

    @Query("SELECT * FROM track_points WHERE dateKey = :dateKey ORDER BY timestamp ASC")
    fun observePointsByDate(dateKey: String): Flow<List<TrackPointEntity>>

    @Query("SELECT * FROM track_points WHERE dateKey >= :startDateKey AND dateKey <= :endDateKey ORDER BY timestamp ASC")
    fun observePointsInDateRange(startDateKey: String, endDateKey: String): Flow<List<TrackPointEntity>>

    @Query("SELECT * FROM track_points WHERE dateKey = :dateKey ORDER BY timestamp ASC")
    suspend fun getPointsByDate(dateKey: String): List<TrackPointEntity>

    @Query("SELECT * FROM track_points ORDER BY timestamp ASC")
    fun observeAllPoints(): Flow<List<TrackPointEntity>>

    @Query("SELECT * FROM track_points ORDER BY timestamp ASC")
    suspend fun getAllPoints(): List<TrackPointEntity>

    @Query("SELECT * FROM track_points WHERE sessionId = :sessionId ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastPointForSession(sessionId: Long): TrackPointEntity?

    @Query("SELECT * FROM track_points ORDER BY timestamp DESC LIMIT 1")
    fun observeLatestPoint(): Flow<TrackPointEntity?>

    // --- Saved / Discovered Places (人生足迹地标) ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlace(place: PlaceEntity): Long

    @Update
    suspend fun updatePlace(place: PlaceEntity)

    @Query("SELECT * FROM saved_places ORDER BY lastVisitTime DESC")
    fun observeAllPlaces(): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM saved_places ORDER BY lastVisitTime DESC")
    suspend fun getAllPlaces(): List<PlaceEntity>

    @Query("DELETE FROM saved_places WHERE id = :placeId")
    suspend fun deletePlace(placeId: Long)

    @Query("DELETE FROM saved_places")
    suspend fun deleteAllPlaces()
}
