package com.walkonline.app.geo

import com.walkonline.app.data.TrackPointEntity
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Exports recorded WGS-84 track points to standard GPX 1.1 or GeoJSON formats.
 */
object TrackExporter {

    private val isoFormatter = DateTimeFormatter.ISO_INSTANT.withZone(ZoneOffset.UTC)

    fun toGpx(name: String, points: List<TrackPointEntity>): String {
        val escapedName = escapeXml(name)
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine(
            """<gpx version="1.1" creator="WalkOnline" xmlns="http://www.topografix.com/GPX/1/1">"""
        )
        sb.appendLine("  <metadata>")
        sb.appendLine("    <name>$escapedName</name>")
        val firstTs = points.firstOrNull()?.timestamp ?: System.currentTimeMillis()
        sb.appendLine("    <time>${formatIso(firstTs)}</time>")
        sb.appendLine("  </metadata>")
        sb.appendLine("  <trk>")
        sb.appendLine("    <name>$escapedName</name>")
        sb.appendLine("    <trkseg>")
        for (p in points) {
            sb.appendLine(
                String.format(
                    Locale.US,
                    """      <trkpt lat="%.7f" lon="%.7f">""",
                    p.latitude,
                    p.longitude
                )
            )
            sb.appendLine(String.format(Locale.US, "        <ele>%.1f</ele>", p.altitude))
            sb.appendLine("        <time>${formatIso(p.timestamp)}</time>")
            sb.appendLine("      </trkpt>")
        }
        sb.appendLine("    </trkseg>")
        sb.appendLine("  </trk>")
        sb.appendLine("</gpx>")
        return sb.toString()
    }

    fun toGeoJson(name: String, points: List<TrackPointEntity>): String {
        val escapedName = name.replace("\\", "\\\\").replace("\"", "\\\"")
        val coords = points.joinToString(",") { p ->
            String.format(Locale.US, "[%.7f,%.7f,%.1f]", p.longitude, p.latitude, p.altitude)
        }
        return """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "properties": {
                    "name": "$escapedName",
                    "pointCount": ${points.size}
                  },
                  "geometry": {
                    "type": "LineString",
                    "coordinates": [$coords]
                  }
                }
              ]
            }
        """.trimIndent()
    }

    private fun formatIso(epochMs: Long): String {
        return isoFormatter.format(Instant.ofEpochMilli(epochMs))
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
