package com.walkonline.app.data

import com.walkonline.app.geo.BackupSession
import com.walkonline.app.geo.CoordinateTransform
import com.walkonline.app.geo.FootprintAnalytics
import com.walkonline.app.geo.ImportResult
import com.walkonline.app.geo.RawGpsFix
import com.walkonline.app.geo.TrackBackupCodec
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class TrackRepository(private val dao: TrackDao) {

    fun observeActiveSession(): Flow<TrackSessionEntity?> = dao.observeActiveSession()

    fun observeAllSessions(): Flow<List<TrackSessionEntity>> = dao.observeAllSessions()

    fun observeDailySummaries(): Flow<List<DailySummary>> = dao.observeDailySummaries()

    fun observeTrackedDates(): Flow<List<String>> = dao.observeTrackedDates()

    fun observePointsByDate(dateKey: String): Flow<List<TrackPointEntity>> =
        dao.observePointsByDate(dateKey)

    fun observePointsInDateRange(startDateKey: String, endDateKey: String): Flow<List<TrackPointEntity>> =
        dao.observePointsInDateRange(startDateKey, endDateKey)

    fun observePointsBySession(sessionId: Long): Flow<List<TrackPointEntity>> =
        dao.observePointsBySession(sessionId)

    fun observeAllPoints(): Flow<List<TrackPointEntity>> = dao.observeAllPoints()

    fun observeLatestPoint(): Flow<TrackPointEntity?> = dao.observeLatestPoint()

    fun observeAllPlaces(): Flow<List<PlaceEntity>> = dao.observeAllPlaces()

    suspend fun getAllPlaces(): List<PlaceEntity> = dao.getAllPlaces()

    suspend fun savePlace(place: PlaceEntity): Long {
        return if (place.id == 0L) {
            dao.insertPlace(place)
        } else {
            dao.updatePlace(place)
            place.id
        }
    }

    suspend fun deletePlace(placeId: Long) = dao.deletePlace(placeId)

    /**
     * Automatically scans recorded trajectories for dwell locations (stay points >= 8 min within 120m)
     * and merges them into saved_places without duplicating nearby existing places.
     */
    suspend fun discoverAndSyncPlaces(): Int {
        val allPoints = dao.getAllPoints()
        if (allPoints.size < 2) return 0
        val detected = FootprintAnalytics.detectStayPoints(allPoints)
        if (detected.isEmpty()) return 0

        val existingPlaces = dao.getAllPlaces().toMutableList()
        var newlyAdded = 0

        for (stay in detected) {
            val match = existingPlaces.firstOrNull { place ->
                CoordinateTransform.distanceMeters(
                    place.latitude, place.longitude,
                    stay.latitude, stay.longitude
                ) <= 180.0
            }
            if (match == null) {
                val dateLabel = epochToDateKey(stay.startTime)
                val newPlace = PlaceEntity(
                    name = "停留点 · $dateLabel",
                    category = "常去地",
                    latitude = stay.latitude,
                    longitude = stay.longitude,
                    radiusMeters = 120.0,
                    visitCount = 1,
                    totalStayMs = stay.durationMs,
                    firstVisitTime = stay.startTime,
                    lastVisitTime = stay.endTime,
                    note = "自动识别（停留 ${stay.durationMs / 60_000L} 分钟）",
                    isManual = false
                )
                val id = dao.insertPlace(newPlace)
                existingPlaces.add(newPlace.copy(id = id))
                newlyAdded++
            } else if (stay.endTime > match.lastVisitTime + 30 * 60_000L) {
                val updated = match.copy(
                    visitCount = match.visitCount + 1,
                    totalStayMs = match.totalStayMs + stay.durationMs,
                    lastVisitTime = maxOf(match.lastVisitTime, stay.endTime)
                )
                dao.updatePlace(updated)
                val idx = existingPlaces.indexOfFirst { it.id == match.id }
                if (idx >= 0) existingPlaces[idx] = updated
            }
        }
        return newlyAdded
    }

    /**
     * Rolls over an active session cleanly when crossing local midnight (00:00) during 24/7 recording.
     */
    suspend fun rolloverSessionIfNewDay(
        currentSessionId: Long,
        nowMs: Long = System.currentTimeMillis()
    ): TrackSessionEntity? {
        val current = dao.getSessionById(currentSessionId) ?: return null
        val todayKey = epochToDateKey(nowMs)
        if (current.dateKey == todayKey) return current

        dao.updateSession(current.copy(isActive = false, isPaused = false, endTime = nowMs))
        val timeLabel = Instant.ofEpochMilli(nowMs)
            .atZone(ZoneId.systemDefault())
            .format(TIME_FORMATTER)
        val nextSession = TrackSessionEntity(
            title = "$todayKey $timeLabel 日常足迹",
            dateKey = todayKey,
            startTime = nowMs,
            isActive = true,
            isPaused = false
        )
        val newId = dao.insertSession(nextSession)
        return nextSession.copy(id = newId)
    }

    suspend fun getActiveSession(): TrackSessionEntity? = dao.getActiveSession()

    suspend fun getSessionById(sessionId: Long): TrackSessionEntity? = dao.getSessionById(sessionId)

    suspend fun getPointsByDate(dateKey: String): List<TrackPointEntity> =
        dao.getPointsByDate(dateKey)

    suspend fun getPointsBySession(sessionId: Long): List<TrackPointEntity> =
        dao.getPointsBySession(sessionId)

    suspend fun getAllPoints(): List<TrackPointEntity> = dao.getAllPoints()

    suspend fun getLastPointForSession(sessionId: Long): TrackPointEntity? =
        dao.getLastPointForSession(sessionId)

    suspend fun startOrResumeActiveSession(nowMs: Long = System.currentTimeMillis()): TrackSessionEntity {
        val existing = dao.getActiveSession()
        if (existing != null) {
            if (existing.isPaused) {
                val resumed = existing.copy(isPaused = false)
                dao.updateSession(resumed)
                return resumed
            }
            return existing
        }
        val dateKey = epochToDateKey(nowMs)
        val timeLabel = Instant.ofEpochMilli(nowMs)
            .atZone(ZoneId.systemDefault())
            .format(TIME_FORMATTER)
        val newSession = TrackSessionEntity(
            title = "$dateKey $timeLabel 行程",
            dateKey = dateKey,
            startTime = nowMs,
            isActive = true,
            isPaused = false
        )
        val id = dao.insertSession(newSession)
        return newSession.copy(id = id)
    }

    suspend fun setSessionPaused(sessionId: Long, paused: Boolean): TrackSessionEntity? {
        val session = dao.getSessionById(sessionId) ?: return null
        val updated = session.copy(isPaused = paused)
        dao.updateSession(updated)
        return updated
    }

    suspend fun stopSession(sessionId: Long, endTimeMs: Long = System.currentTimeMillis()): TrackSessionEntity? {
        val session = dao.getSessionById(sessionId) ?: return null
        val updated = session.copy(
            isActive = false,
            isPaused = false,
            endTime = endTimeMs
        )
        dao.updateSession(updated)
        return updated
    }

    suspend fun recordPoint(
        sessionId: Long,
        fix: RawGpsFix,
        segmentDistanceMeters: Double,
        computedSpeedMps: Float,
        deltaActiveDurationMs: Long
    ): TrackSessionEntity? {
        val session = dao.getSessionById(sessionId) ?: return null
        val dateKey = epochToDateKey(fix.timestamp)
        val point = TrackPointEntity(
            sessionId = sessionId,
            dateKey = dateKey,
            latitude = fix.latitude,
            longitude = fix.longitude,
            altitude = fix.altitude,
            accuracy = fix.accuracy,
            speed = computedSpeedMps,
            bearing = fix.bearing,
            timestamp = fix.timestamp,
            provider = fix.provider
        )
        dao.insertPoint(point)

        val updated = session.copy(
            totalDistanceMeters = session.totalDistanceMeters + segmentDistanceMeters,
            activeDurationMs = session.activeDurationMs + deltaActiveDurationMs.coerceAtLeast(0L),
            pointCount = session.pointCount + 1,
            maxSpeedMps = maxOf(session.maxSpeedMps, computedSpeedMps),
            lastPointTime = fix.timestamp
        )
        dao.updateSession(updated)
        return updated
    }

    suspend fun updateSessionDuration(sessionId: Long, activeDurationMs: Long) {
        val session = dao.getSessionById(sessionId) ?: return
        if (activeDurationMs > session.activeDurationMs) {
            dao.updateSession(session.copy(activeDurationMs = activeDurationMs))
        }
    }

    suspend fun deleteSession(sessionId: Long) = dao.deleteSession(sessionId)

    suspend fun deleteByDate(dateKey: String) = dao.deleteSessionsByDate(dateKey)

    suspend fun deleteAll() {
        dao.deleteAllSessions()
        dao.deleteAllPlaces()
    }

    suspend fun exportFullBackupJson(): String {
        val sessions = dao.getAllSessions()
        val pairs = sessions.map { session ->
            session to dao.getPointsBySession(session.id)
        }
        val places = dao.getAllPlaces()
        return TrackBackupCodec.encodeBackupJson(pairs, places)
    }

    suspend fun importBackupPackage(
        sessions: List<BackupSession>,
        places: List<PlaceEntity>
    ): ImportResult {
        val baseResult = importBackupSessions(sessions)
        val existingPlaces = dao.getAllPlaces()
        for (p in places) {
            val dup = existingPlaces.any {
                it.name == p.name && CoordinateTransform.distanceMeters(
                    it.latitude, it.longitude, p.latitude, p.longitude
                ) < 50.0
            }
            if (!dup) {
                dao.insertPlace(p.copy(id = 0L))
            }
        }
        return baseResult
    }

    suspend fun importBackupSessions(sessions: List<BackupSession>): ImportResult {
        var importedSessions = 0
        var importedPoints = 0
        var skippedDuplicates = 0

        for (item in sessions) {
            val existing = dao.findSessionByStartTime(item.startTime)
            if (existing != null && existing.pointCount == item.points.size) {
                skippedDuplicates++
                continue
            }
            val sessionEntity = TrackSessionEntity(
                title = item.title,
                dateKey = item.dateKey,
                startTime = item.startTime,
                endTime = item.endTime ?: item.points.lastOrNull()?.timestamp,
                isActive = false,
                isPaused = false,
                totalDistanceMeters = item.totalDistanceMeters,
                activeDurationMs = item.activeDurationMs,
                pointCount = item.points.size,
                maxSpeedMps = item.maxSpeedMps,
                lastPointTime = item.points.lastOrNull()?.timestamp
            )
            val newSessionId = dao.insertSession(sessionEntity)
            val pointEntities = item.points.map { p ->
                TrackPointEntity(
                    sessionId = newSessionId,
                    dateKey = epochToDateKey(p.timestamp),
                    latitude = p.latitude,
                    longitude = p.longitude,
                    altitude = p.altitude,
                    accuracy = p.accuracy,
                    speed = p.speed,
                    bearing = p.bearing,
                    timestamp = p.timestamp,
                    provider = p.provider
                )
            }
            if (pointEntities.isNotEmpty()) {
                dao.insertPoints(pointEntities)
            }
            importedSessions++
            importedPoints += pointEntities.size
        }

        return ImportResult(
            importedSessions = importedSessions,
            importedPoints = importedPoints,
            skippedDuplicateSessions = skippedDuplicates
        )
    }

    companion object {
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        fun todayDateKey(): String = LocalDate.now().format(DATE_FORMATTER)

        fun epochToDateKey(epochMs: Long): String {
            return Instant.ofEpochMilli(epochMs)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(DATE_FORMATTER)
        }
    }
}
