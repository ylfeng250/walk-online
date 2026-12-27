package com.walkonline.app.geo

import com.walkonline.app.data.TrackRepository
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import javax.xml.parsers.SAXParserFactory

/**
 * Coordinate datum used by the app that produced a GPX file. The GPX standard is WGS-84
 * (Garmin, COROS, Strava, 行者, 两步路, 六只脚 …), but some domestic apps write GCJ-02.
 */
enum class GpxCoordinateSystem(val displayName: String, val description: String) {
    WGS84("WGS-84（默认）", "国际标准坐标，码表与绝大多数运动 App 导出的 GPX 都是这种"),
    GCJ02("GCJ-02（火星坐标）", "部分国内 App 导出的坐标，若默认导入后轨迹整体偏移几百米请改选此项")
}

/**
 * Streaming GPX 1.0 / 1.1 reader tolerant of what real-world exporters produce:
 * namespace prefixes, single-quoted or self-closing points, multiple tracks per file,
 * timestamps with any UTC offset or none at all, and Garmin / GPX 1.0 speed extensions.
 */
object GpxParser {

    fun parse(
        xml: String,
        fallbackTitle: String,
        coordinateSystem: GpxCoordinateSystem = GpxCoordinateSystem.WGS84,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<BackupSession> {
        val handler = GpxHandler()
        try {
            newParser().parse(InputSource(StringReader(xml.removePrefix("\uFEFF"))), handler)
        } catch (e: Exception) {
            throw IllegalArgumentException("GPX 文件解析失败，文件可能已损坏或不是 GPX 格式", e)
        }

        val baseTitle = handler.documentName?.takeIf { it.isNotBlank() } ?: fallbackTitle
        var pointsWithoutTime = 0
        val sessions = mutableListOf<BackupSession>()
        handler.tracks.forEachIndexed { index, track ->
            val points = track.points.mapNotNull { raw ->
                val ts = raw.time?.let { parseTime(it, zone) }
                if (ts == null) {
                    pointsWithoutTime++
                    return@mapNotNull null
                }
                val (lat, lng) = when (coordinateSystem) {
                    GpxCoordinateSystem.WGS84 -> raw.lat to raw.lon
                    GpxCoordinateSystem.GCJ02 -> CoordinateTransform.gcj02ToWgs84(raw.lat, raw.lon)
                        .let { it.latitude to it.longitude }
                }
                BackupPoint(
                    latitude = lat,
                    longitude = lng,
                    altitude = raw.ele ?: 0.0,
                    speed = raw.speed?.toFloat()?.coerceAtLeast(0f) ?: 0f,
                    timestamp = ts,
                    provider = PROVIDER
                )
            }.sortedBy { it.timestamp }
            if (points.isEmpty()) return@forEachIndexed

            val title = track.name?.takeIf { it.isNotBlank() }
                ?: if (handler.tracks.size > 1) "$baseTitle (${index + 1})" else baseTitle
            val startTime = points.first().timestamp
            val endTime = points.last().timestamp
            sessions.add(
                BackupSession(
                    title = title,
                    dateKey = TrackRepository.epochToDateKey(startTime),
                    startTime = startTime,
                    endTime = endTime,
                    totalDistanceMeters = distanceOf(points),
                    activeDurationMs = (endTime - startTime).coerceAtLeast(0L),
                    maxSpeedMps = points.maxOf { it.speed },
                    points = points
                )
            )
        }

        if (sessions.isEmpty()) {
            if (pointsWithoutTime > 0) {
                throw IllegalArgumentException("GPX 中的轨迹点没有时间信息，可能是路线规划文件而不是实际运动记录")
            }
            throw IllegalArgumentException("GPX 文件中未找到有效的轨迹点")
        }
        return sessions
    }

    internal fun parseTime(value: String, zone: ZoneId): Long? {
        val text = value.trim().replace(' ', 'T')
        runCatching { return OffsetDateTime.parse(text).toInstant().toEpochMilli() }
        runCatching { return Instant.parse(text).toEpochMilli() }
        // Some exporters omit the offset entirely; treat that as the phone's local time
        runCatching { return LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli() }
        return null
    }

    private fun newParser() = SAXParserFactory.newInstance().apply {
        isNamespaceAware = false
        isValidating = false
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    }.newSAXParser()

    private fun distanceOf(points: List<BackupPoint>): Double {
        var sum = 0.0
        for (i in 1 until points.size) {
            sum += CoordinateTransform.distanceMeters(
                points[i - 1].latitude, points[i - 1].longitude,
                points[i].latitude, points[i].longitude
            )
        }
        return sum
    }

    private const val PROVIDER = "gpx"

    private class RawPoint(
        val lat: Double,
        val lon: Double,
        val ele: Double?,
        val time: String?,
        val speed: Double?
    )

    private class RawTrack {
        var name: String? = null
        val points = mutableListOf<RawPoint>()
    }

    private class GpxHandler : DefaultHandler() {
        val tracks = mutableListOf<RawTrack>()
        var documentName: String? = null

        private val path = ArrayDeque<String>()
        private val text = StringBuilder()
        private var track: RawTrack? = null
        private var inPoint = false
        private var lat: Double? = null
        private var lon: Double? = null
        private var ele: Double? = null
        private var time: String? = null
        private var speed: Double? = null

        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
            val name = elementName(localName, qName)
            text.setLength(0)
            when (name) {
                "trk", "rte" -> track = RawTrack()
                "trkpt", "rtept" -> {
                    inPoint = true
                    lat = attribute(attributes, "lat")
                    lon = attribute(attributes, "lon")
                    ele = null
                    time = null
                    speed = null
                }
            }
            path.addLast(name)
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            text.appendRange(ch, start, start + length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            val name = elementName(localName, qName)
            if (path.lastOrNull() == name) path.removeLast()
            val parent = path.lastOrNull()
            val value = text.toString().trim()
            text.setLength(0)

            when (name) {
                "ele" -> if (inPoint) ele = value.toDoubleOrNull()
                "time" -> if (inPoint) time = value
                "speed" -> if (inPoint) speed = value.toDoubleOrNull()
                "name" -> when (parent) {
                    "trk", "rte" -> track?.name = value
                    "metadata", "gpx" -> if (documentName == null) documentName = value
                }
                "trkpt", "rtept" -> {
                    val pLat = lat
                    val pLon = lon
                    if (pLat != null && pLon != null && pLat in -90.0..90.0 && pLon in -180.0..180.0 &&
                        !(pLat == 0.0 && pLon == 0.0)
                    ) {
                        val target = track ?: RawTrack().also { track = it }
                        target.points.add(RawPoint(pLat, pLon, ele, time, speed))
                    }
                    inPoint = false
                }
                "trk", "rte" -> {
                    track?.let { tracks.add(it) }
                    track = null
                }
                "gpx" -> track?.let { if (it.points.isNotEmpty()) tracks.add(it) }
            }
        }

        private fun attribute(attributes: Attributes, name: String): Double? {
            for (i in 0 until attributes.length) {
                if (elementName(attributes.getLocalName(i), attributes.getQName(i)) == name) {
                    return attributes.getValue(i)?.trim()?.toDoubleOrNull()
                }
            }
            return null
        }

        private fun elementName(localName: String?, qName: String?): String {
            val raw = qName?.takeIf { it.isNotEmpty() } ?: localName.orEmpty()
            return raw.substringAfter(':').lowercase()
        }
    }
}
