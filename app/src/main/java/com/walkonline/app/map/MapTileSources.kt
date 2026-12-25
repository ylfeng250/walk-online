package com.walkonline.app.map

import com.walkonline.app.geo.CoordinateTransform
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex

enum class MapLayerType(
    val displayName: String,
    val usesGcj02InChina: Boolean
) {
    AMAP_VECTOR("高德标准", true),
    AMAP_SATELLITE("高德卫星", true),
    ARCGIS_STREET("ArcGIS 街道", false),
    OSM_STANDARD("OpenStreetMap", false);

    companion object {
        fun fromName(name: String?): MapLayerType {
            return entries.firstOrNull { it.name == name } ?: AMAP_VECTOR
        }
    }
}

object MapTileSources {

    private val amapVector: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "AmapVector",
        1,
        18,
        256,
        ".png",
        arrayOf(
            "https://webrd01.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8",
            "https://webrd02.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8",
            "https://webrd03.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8",
            "https://webrd04.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return "${baseUrl}&x=$x&y=$y&z=$z"
        }
    }

    private val amapSatellite: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "AmapSatellite",
        1,
        18,
        256,
        ".jpg",
        arrayOf(
            "https://webst01.is.autonavi.com/appmaptile?style=6",
            "https://webst02.is.autonavi.com/appmaptile?style=6",
            "https://webst03.is.autonavi.com/appmaptile?style=6",
            "https://webst04.is.autonavi.com/appmaptile?style=6"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return "${baseUrl}&x=$x&y=$y&z=$z"
        }
    }

    private val arcgisStreet: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "ArcGISWorldStreet",
        1,
        18,
        256,
        ".png",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/")
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return "${baseUrl}$z/$y/$x"
        }
    }

    fun getTileSource(layer: MapLayerType): ITileSource {
        return when (layer) {
            MapLayerType.AMAP_VECTOR -> amapVector
            MapLayerType.AMAP_SATELLITE -> amapSatellite
            MapLayerType.ARCGIS_STREET -> arcgisStreet
            MapLayerType.OSM_STANDARD -> TileSourceFactory.MAPNIK
        }
    }

    /**
     * Converts raw WGS-84 GPS coordinates into the display projection matching [layer].
     */
    fun toDisplayGeoPoint(lat: Double, lng: Double, layer: MapLayerType): GeoPoint {
        return if (layer.usesGcj02InChina) {
            val gcj = CoordinateTransform.wgs84ToGcj02(lat, lng)
            GeoPoint(gcj.latitude, gcj.longitude)
        } else {
            GeoPoint(lat, lng)
        }
    }
}
