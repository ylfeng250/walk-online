package com.walkonline.app.geo

import com.walkonline.app.data.PlaceEntity
import com.walkonline.app.data.TrackPointEntity
import com.walkonline.app.data.TrackRepository
import com.walkonline.app.data.TrackSessionEntity
import java.time.Instant
import java.util.Locale

data class DecodedBackupPackage(
    val sessions: List<BackupSession>,
    val places: List<PlaceEntity> = emptyList()
)

data class BackupPoint(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double = 0.0,
    val accuracy: Float = 0f,
    val speed: Float = 0f,
    val bearing: Float = 0f,
    val timestamp: Long,
    val provider: String = "gps"
)

data class BackupSession(
    val title: String,
    val dateKey: String,
    val startTime: Long,
    val endTime: Long?,
    val totalDistanceMeters: Double,
    val activeDurationMs: Long,
    val maxSpeedMps: Float,
    val points: List<BackupPoint>
)

data class ImportResult(
    val importedSessions: Int,
    val importedPoints: Int,
    val skippedDuplicateSessions: Int
)

/**
 * Lossless full backup & restore codec for WalkOnline.
 * - Export: WalkOnline JSON backup format (all sessions + full point telemetry).
 * - Import: Supports both WalkOnline JSON backups and standard GPX 1.1 files.
 */
object TrackBackupCodec {

    fun encodeBackupJson(
        sessions: List<Pair<TrackSessionEntity, List<TrackPointEntity>>>,
        places: List<PlaceEntity> = emptyList(),
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"format\": \"walkonline_backup\",\n")
        sb.append("  \"schemaVersion\": 2,\n")
        sb.append("  \"exportedAt\": ").append(exportedAtMs).append(",\n")
        sb.append("  \"sessions\": [\n")
        sessions.forEachIndexed { sIdx, (session, points) ->
            sb.append("    {\n")
            sb.append("      \"title\": ").append(jsonString(session.title)).append(",\n")
            sb.append("      \"dateKey\": ").append(jsonString(session.dateKey)).append(",\n")
            sb.append("      \"startTime\": ").append(session.startTime).append(",\n")
            sb.append("      \"endTime\": ").append(session.endTime?.toString() ?: "null").append(",\n")
            sb.append(String.format(Locale.US, "      \"totalDistanceMeters\": %.3f,\n", session.totalDistanceMeters))
            sb.append("      \"activeDurationMs\": ").append(session.activeDurationMs).append(",\n")
            sb.append(String.format(Locale.US, "      \"maxSpeedMps\": %.3f,\n", session.maxSpeedMps))
            sb.append("      \"points\": [")
            points.forEachIndexed { pIdx, p ->
                if (pIdx > 0) sb.append(',')
                sb.append(
                    String.format(
                        Locale.US,
                        "{\"lat\":%.7f,\"lng\":%.7f,\"ele\":%.2f,\"acc\":%.2f,\"spd\":%.3f,\"brg\":%.2f,\"ts\":%d,\"prv\":%s}",
                        p.latitude,
                        p.longitude,
                        p.altitude,
                        p.accuracy,
                        p.speed,
                        p.bearing,
                        p.timestamp,
                        jsonString(p.provider)
                    )
                )
            }
            sb.append("]\n")
            sb.append("    }")
            if (sIdx < sessions.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append("  ],\n")
        sb.append("  \"places\": [\n")
        places.forEachIndexed { idx, pl ->
            sb.append("    {")
            sb.append("\"name\":").append(jsonString(pl.name)).append(',')
            sb.append("\"category\":").append(jsonString(pl.category)).append(',')
            sb.append(String.format(Locale.US, "\"lat\":%.7f,\"lng\":%.7f,", pl.latitude, pl.longitude))
            sb.append("\"visitCount\":").append(pl.visitCount).append(',')
            sb.append("\"totalStayMs\":").append(pl.totalStayMs).append(',')
            sb.append("\"firstVisitTime\":").append(pl.firstVisitTime).append(',')
            sb.append("\"lastVisitTime\":").append(pl.lastVisitTime).append(',')
            sb.append("\"note\":").append(jsonString(pl.note)).append(',')
            sb.append("\"isManual\":").append(pl.isManual)
            sb.append('}')
            if (idx < places.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append("  ]\n")
        sb.append("}\n")
        return sb.toString()
    }

    fun decodeImport(rawText: String, fallbackTitle: String = "导入行程"): List<BackupSession> {
        return decodeImportPackage(rawText, fallbackTitle).sessions
    }

    fun decodeImportPackage(rawText: String, fallbackTitle: String = "导入行程"): DecodedBackupPackage {
        val trimmed = rawText.trimStart()
        return when {
            trimmed.startsWith("{") -> decodeBackupJsonPackage(trimmed)
            trimmed.contains("<trkpt", ignoreCase = true) || trimmed.contains("<gpx", ignoreCase = true) ->
                DecodedBackupPackage(sessions = decodeGpx(trimmed, fallbackTitle))
            else -> throw IllegalArgumentException("不支持的文件格式，请选择开疆 .json 备份文件或标准 .gpx 文件")
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun decodeBackupJsonPackage(json: String): DecodedBackupPackage {
        val root = MiniJsonParser(json).parseValue() as? Map<String, Any?>
            ?: throw IllegalArgumentException("JSON 备份格式无效")
        val format = root["format"] as? String
        if (format != "walkonline_backup") {
            throw IllegalArgumentException("非开疆完整备份 JSON 文件")
        }
        val rawSessions = root["sessions"] as? List<Any?> ?: emptyList()
        val sessions = rawSessions.mapNotNull sessionLoop@{ item ->
            val map = item as? Map<String, Any?> ?: return@sessionLoop null
            val rawPoints = map["points"] as? List<Any?> ?: emptyList()
            val points = rawPoints.mapNotNull pointLoop@{ pItem ->
                val pm = pItem as? Map<String, Any?> ?: return@pointLoop null
                val lat = (pm["lat"] as? Number)?.toDouble() ?: return@pointLoop null
                val lng = (pm["lng"] as? Number)?.toDouble() ?: return@pointLoop null
                val ts = (pm["ts"] as? Number)?.toLong() ?: return@pointLoop null
                BackupPoint(
                    latitude = lat,
                    longitude = lng,
                    altitude = (pm["ele"] as? Number)?.toDouble() ?: 0.0,
                    accuracy = (pm["acc"] as? Number)?.toFloat() ?: 0f,
                    speed = (pm["spd"] as? Number)?.toFloat() ?: 0f,
                    bearing = (pm["brg"] as? Number)?.toFloat() ?: 0f,
                    timestamp = ts,
                    provider = (pm["prv"] as? String) ?: "gps"
                )
            }
            val startTime = (map["startTime"] as? Number)?.toLong()
                ?: points.firstOrNull()?.timestamp
                ?: System.currentTimeMillis()
            val dateKey = (map["dateKey"] as? String)
                ?: TrackRepository.epochToDateKey(startTime)
            BackupSession(
                title = (map["title"] as? String) ?: "$dateKey 导入行程",
                dateKey = dateKey,
                startTime = startTime,
                endTime = (map["endTime"] as? Number)?.toLong() ?: points.lastOrNull()?.timestamp,
                totalDistanceMeters = (map["totalDistanceMeters"] as? Number)?.toDouble()
                    ?: computeDistance(points),
                activeDurationMs = (map["activeDurationMs"] as? Number)?.toLong()
                    ?: computeDuration(points),
                maxSpeedMps = (map["maxSpeedMps"] as? Number)?.toFloat() ?: 0f,
                points = points
            )
        }
        val rawPlaces = root["places"] as? List<Any?> ?: emptyList()
        val places = rawPlaces.mapNotNull placeLoop@{ item ->
            val pm = item as? Map<String, Any?> ?: return@placeLoop null
            val name = pm["name"] as? String ?: return@placeLoop null
            val lat = (pm["lat"] as? Number)?.toDouble() ?: return@placeLoop null
            val lng = (pm["lng"] as? Number)?.toDouble() ?: return@placeLoop null
            val now = System.currentTimeMillis()
            PlaceEntity(
                name = name,
                category = (pm["category"] as? String) ?: "足迹",
                latitude = lat,
                longitude = lng,
                visitCount = (pm["visitCount"] as? Number)?.toInt() ?: 1,
                totalStayMs = (pm["totalStayMs"] as? Number)?.toLong() ?: 0L,
                firstVisitTime = (pm["firstVisitTime"] as? Number)?.toLong() ?: now,
                lastVisitTime = (pm["lastVisitTime"] as? Number)?.toLong() ?: now,
                note = (pm["note"] as? String) ?: "",
                isManual = (pm["isManual"] as? Boolean) ?: false
            )
        }
        return DecodedBackupPackage(sessions = sessions, places = places)
    }

    private fun decodeGpx(xml: String, fallbackTitle: String): List<BackupSession> {
        val nameMatch = Regex("<name>(.*?)</name>", RegexOption.DOT_MATCHES_ALL).find(xml)
        val title = nameMatch?.groupValues?.getOrNull(1)
            ?.replace("&lt;", "<")
            ?.replace("&gt;", ">")
            ?.replace("&quot;", "\"")
            ?.replace("&apos;", "'")
            ?.replace("&amp;", "&")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: fallbackTitle

        val trkptRegex = Regex(
            "<trkpt\\s+([^>]+)>(.*?)</trkpt>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val latRegex = Regex("lat=\"([^\"]+)\"")
        val lonRegex = Regex("lon=\"([^\"]+)\"")
        val eleRegex = Regex("<ele>([^<]+)</ele>", RegexOption.IGNORE_CASE)
        val timeRegex = Regex("<time>([^<]+)</time>", RegexOption.IGNORE_CASE)

        val baseTime = System.currentTimeMillis()
        val points = mutableListOf<BackupPoint>()
        trkptRegex.findAll(xml).forEachIndexed { idx, match ->
            val attrs = match.groupValues[1]
            val body = match.groupValues[2]
            val lat = latRegex.find(attrs)?.groupValues?.get(1)?.toDoubleOrNull() ?: return@forEachIndexed
            val lon = lonRegex.find(attrs)?.groupValues?.get(1)?.toDoubleOrNull() ?: return@forEachIndexed
            val ele = eleRegex.find(body)?.groupValues?.get(1)?.trim()?.toDoubleOrNull() ?: 0.0
            val tsStr = timeRegex.find(body)?.groupValues?.get(1)?.trim()
            val ts = tsStr?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                ?: (baseTime + idx * 5_000L)
            points.add(
                BackupPoint(
                    latitude = lat,
                    longitude = lon,
                    altitude = ele,
                    timestamp = ts,
                    provider = "gpx"
                )
            )
        }
        if (points.isEmpty()) {
            throw IllegalArgumentException("GPX 文件中未找到有效的轨迹点")
        }
        points.sortBy { it.timestamp }
        val startTime = points.first().timestamp
        val endTime = points.last().timestamp
        return listOf(
            BackupSession(
                title = title,
                dateKey = TrackRepository.epochToDateKey(startTime),
                startTime = startTime,
                endTime = endTime,
                totalDistanceMeters = computeDistance(points),
                activeDurationMs = (endTime - startTime).coerceAtLeast(0L),
                maxSpeedMps = 0f,
                points = points
            )
        )
    }

    private fun computeDistance(points: List<BackupPoint>): Double {
        if (points.size < 2) return 0.0
        var sum = 0.0
        for (i in 1 until points.size) {
            sum += CoordinateTransform.distanceMeters(
                points[i - 1].latitude, points[i - 1].longitude,
                points[i].latitude, points[i].longitude
            )
        }
        return sum
    }

    private fun computeDuration(points: List<BackupPoint>): Long {
        if (points.size < 2) return 0L
        return (points.last().timestamp - points.first().timestamp).coerceAtLeast(0L)
    }

    private fun jsonString(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append(String.format(Locale.US, "\\u%04x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }
}

/**
 * Lightweight zero-dependency recursive-descent JSON parser.
 */
private class MiniJsonParser(private val src: String) {
    private var pos = 0

    fun parseValue(): Any? {
        skipWs()
        if (pos >= src.length) throw IllegalArgumentException("Unexpected end of JSON")
        return when (src[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> parseLiteral("true", true)
            'f' -> parseLiteral("false", false)
            'n' -> parseLiteral("null", null)
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        pos++ // '{'
        val map = LinkedHashMap<String, Any?>()
        skipWs()
        if (pos < src.length && src[pos] == '}') {
            pos++
            return map
        }
        while (pos < src.length) {
            skipWs()
            val key = parseString()
            skipWs()
            if (pos >= src.length || src[pos] != ':') throw IllegalArgumentException("Expected ':' at $pos")
            pos++
            map[key] = parseValue()
            skipWs()
            when {
                pos < src.length && src[pos] == ',' -> pos++
                pos < src.length && src[pos] == '}' -> {
                    pos++
                    return map
                }
                else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
            }
        }
        throw IllegalArgumentException("Unterminated object")
    }

    private fun parseArray(): List<Any?> {
        pos++ // '['
        val list = ArrayList<Any?>()
        skipWs()
        if (pos < src.length && src[pos] == ']') {
            pos++
            return list
        }
        while (pos < src.length) {
            list.add(parseValue())
            skipWs()
            when {
                pos < src.length && src[pos] == ',' -> pos++
                pos < src.length && src[pos] == ']' -> {
                    pos++
                    return list
                }
                else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
            }
        }
        throw IllegalArgumentException("Unterminated array")
    }

    private fun parseString(): String {
        if (src[pos] != '"') throw IllegalArgumentException("Expected '\"' at $pos")
        pos++
        val sb = StringBuilder()
        while (pos < src.length) {
            val ch = src[pos++]
            if (ch == '"') return sb.toString()
            if (ch == '\\') {
                if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
                when (val esc = src[pos++]) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        val hex = src.substring(pos, pos + 4)
                        pos += 4
                        sb.append(hex.toInt(16).toChar())
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(ch)
            }
        }
        throw IllegalArgumentException("Unterminated string")
    }

    private fun parseNumber(): Number {
        val start = pos
        if (src[pos] == '-') pos++
        while (pos < src.length && src[pos] in "0123456789.eE+-") pos++
        val token = src.substring(start, pos)
        return if (token.contains('.') || token.contains('e', true)) {
            token.toDouble()
        } else {
            token.toLong()
        }
    }

    private fun parseLiteral(expected: String, value: Any?): Any? {
        if (!src.startsWith(expected, pos)) {
            throw IllegalArgumentException("Expected $expected at $pos")
        }
        pos += expected.length
        return value
    }

    private fun skipWs() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }
}
