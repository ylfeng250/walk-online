package com.walkonline.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.walkonline.app.data.MapRenderStyle
import com.walkonline.app.data.PlaceEntity
import com.walkonline.app.data.TrackPointEntity
import com.walkonline.app.data.TrackRepository
import com.walkonline.app.data.UserSettings
import com.walkonline.app.geo.CoordinateTransform
import com.walkonline.app.geo.FootprintAnalytics
import com.walkonline.app.geo.SpeedBand
import com.walkonline.app.map.FogOfWorldOverlay
import com.walkonline.app.map.MapLayerType
import com.walkonline.app.map.MapTileSources
import com.walkonline.app.service.LocationTrackingService
import com.walkonline.app.service.TrackingLiveState
import com.walkonline.app.ui.theme.WalkTheme
import kotlinx.coroutines.delay
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun MapScreen(
    liveState: TrackingLiveState,
    settings: UserSettings,
    mapFilter: MapFilterMode,
    displayedPoints: List<TrackPointEntity>,
    places: List<PlaceEntity>,
    latestRecordedPoint: TrackPointEntity?,
    focusPlace: PlaceEntity?,
    hasLocationPermission: Boolean,
    onRequestStartTracking: () -> Unit,
    onPauseTracking: () -> Unit,
    onResumeTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onStepDate: (Long) -> Unit,
    onSelectToday: () -> Unit,
    onSelectThisWeek: () -> Unit,
    onSelectThisMonth: () -> Unit,
    onSelectThisYear: () -> Unit,
    onSelectAllFootprints: () -> Unit,
    onSelectMapLayer: (MapLayerType) -> Unit,
    onSelectRenderStyle: (MapRenderStyle) -> Unit,
    onToggleFollowLocation: (Boolean) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onShowMessage: (String) -> Unit,
    onAddManualPlace: (name: String, category: String, note: String, lat: Double, lng: Double) -> Unit,
    onConsumeFocusPlace: () -> Unit,
    onOpenDailyPoster: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = WalkTheme.colors

    var layerMenuExpanded by remember { mutableStateOf(false) }
    var styleMenuExpanded by remember { mutableStateOf(false) }
    var hasInitializedCamera by remember { mutableStateOf(false) }
    var fitTrigger by remember { mutableIntStateOf(0) }
    var recenterTrigger by remember { mutableIntStateOf(0) }
    var showCheckInDialog by remember { mutableStateOf(false) }
    var manualLocLat by remember { mutableStateOf<Double?>(null) }
    var manualLocLng by remember { mutableStateOf<Double?>(null) }

    // Trajectory replay state
    var isReplayMode by remember { mutableStateOf(false) }
    var isReplayPlaying by remember { mutableStateOf(false) }
    var replayIndex by remember { mutableIntStateOf(0) }
    var replaySpeedMultiplier by remember { mutableIntStateOf(1) } // 1x, 5x, 20x

    val startIcon = remember { createCircleMarkerDrawable(context, AndroidColor.parseColor("#10B981"), 34) }
    val endIcon = remember { createCircleMarkerDrawable(context, AndroidColor.parseColor("#F59E0B"), 34) }
    val placeIcon = remember { createCircleMarkerDrawable(context, AndroidColor.parseColor("#EC4899"), 38) }
    val replayIcon = remember { createCircleMarkerDrawable(context, AndroidColor.parseColor("#A855F7"), 46) }
    val currentLocIcon = remember { createCurrentLocationDrawable(context, 52) }

    val mapView = remember {
        MapView(context).apply {
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            setTileSource(MapTileSources.getTileSource(settings.mapLayer))
            controller.setZoom(14.5)
            controller.setCenter(
                MapTileSources.toDisplayGeoPoint(39.9042, 116.4074, settings.mapLayer)
            )
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    // Reset replay when filter or point set shrinks
    LaunchedEffect(mapFilter, displayedPoints.size) {
        if (displayedPoints.size < 2) {
            isReplayMode = false
            isReplayPlaying = false
            replayIndex = 0
        } else if (replayIndex >= displayedPoints.size) {
            replayIndex = displayedPoints.lastIndex
        }
    }

    // Drive replay animation smoothly
    LaunchedEffect(isReplayMode, isReplayPlaying, replaySpeedMultiplier, displayedPoints.size) {
        if (!isReplayMode || !isReplayPlaying || displayedPoints.size < 2) return@LaunchedEffect
        val delayMs = when (replaySpeedMultiplier) {
            20 -> 45L
            5 -> 160L
            else -> 450L
        }
        while (isReplayMode && isReplayPlaying && replayIndex < displayedPoints.lastIndex) {
            delay(delayMs)
            val step = if (displayedPoints.size > 400 && replaySpeedMultiplier >= 20) 4 else 1
            replayIndex = (replayIndex + step).coerceAtMost(displayedPoints.lastIndex)
        }
        if (replayIndex >= displayedPoints.lastIndex) {
            isReplayPlaying = false
        }
    }

    // Update tile source & apply sleek midnight carto filter in dark mode (except satellite)
    LaunchedEffect(settings.mapLayer, colors.isDark) {
        mapView.setTileSource(MapTileSources.getTileSource(settings.mapLayer))
        val applyDarkTiles = colors.isDark && settings.mapLayer != MapLayerType.AMAP_SATELLITE
        if (applyDarkTiles) {
            val darkMatrix = ColorMatrix(
                floatArrayOf(
                    -0.73f, 0f, 0f, 0f, 200f,
                    0f, -0.75f, 0f, 0f, 214f,
                    0f, 0f, -0.75f, 0f, 229f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            mapView.overlayManager.tilesOverlay.setColorFilter(ColorMatrixColorFilter(darkMatrix))
            mapView.overlayManager.tilesOverlay.loadingBackgroundColor = AndroidColor.parseColor("#0B1220")
            mapView.overlayManager.tilesOverlay.loadingLineColor = AndroidColor.parseColor("#182336")
        } else {
            mapView.overlayManager.tilesOverlay.setColorFilter(null)
            mapView.overlayManager.tilesOverlay.loadingBackgroundColor = AndroidColor.parseColor("#F1F5F9")
            mapView.overlayManager.tilesOverlay.loadingLineColor = AndroidColor.parseColor("#E2E8F0")
        }
        mapView.invalidate()
    }

    // Fly to a Place selected from the "一生" tab
    LaunchedEffect(focusPlace) {
        val p = focusPlace ?: return@LaunchedEffect
        val geo = MapTileSources.toDisplayGeoPoint(p.latitude, p.longitude, settings.mapLayer)
        mapView.controller.animateTo(geo, 16.5, 500L)
        onConsumeFocusPlace()
    }

    // Points to draw (full or replay slice), with automatic Douglas-Peucker simplification for huge datasets
    val activeRenderPoints = remember(displayedPoints, isReplayMode, replayIndex) {
        val sliced = if (isReplayMode && displayedPoints.isNotEmpty()) {
            displayedPoints.subList(0, (replayIndex + 1).coerceAtMost(displayedPoints.size))
        } else {
            displayedPoints
        }
        if (sliced.size > 5_000) {
            sliced.groupBy { it.sessionId }.values.flatMap { sessionPts ->
                FootprintAnalytics.simplifyPoints(sessionPts, maxOutputPoints = 1_500)
            }
        } else {
            sliced
        }
    }

    // Re-render overlays whenever points, render style, places, or live location changes
    LaunchedEffect(
        activeRenderPoints,
        places,
        liveState.latestLat,
        liveState.latestLng,
        manualLocLat,
        manualLocLng,
        settings.mapLayer,
        settings.mapRenderStyle,
        isReplayMode,
        replayIndex
    ) {
        mapView.overlays.clear()

        val sessionsGrouped = activeRenderPoints.groupBy { it.sessionId }
        val allGeoPoints = mutableListOf<GeoPoint>()
        val fogSegments = mutableListOf<List<GeoPoint>>()

        when (settings.mapRenderStyle) {
            MapRenderStyle.FOG_OF_WORLD -> {
                sessionsGrouped.values.forEach { sessionPoints ->
                    val geoPts = sessionPoints.map {
                        MapTileSources.toDisplayGeoPoint(it.latitude, it.longitude, settings.mapLayer)
                    }
                    allGeoPoints.addAll(geoPts)
                    if (geoPts.isNotEmpty()) {
                        fogSegments.add(geoPts)
                    }
                }
                // Also carve out current live position even before 2 points exist
                if (liveState.latestLat != null && liveState.latestLng != null) {
                    fogSegments.add(
                        listOf(
                            MapTileSources.toDisplayGeoPoint(
                                liveState.latestLat,
                                liveState.latestLng,
                                settings.mapLayer
                            )
                        )
                    )
                }
                mapView.overlays.add(FogOfWorldOverlay(fogSegments))
            }

            MapRenderStyle.SPEED_COLORED -> {
                sessionsGrouped.values.forEach { sessionPoints ->
                    if (sessionPoints.size >= 2) {
                        val coloredSegments = FootprintAnalytics.segmentBySpeedBand(sessionPoints)
                        for (seg in coloredSegments) {
                            val geoPts = seg.points.map {
                                MapTileSources.toDisplayGeoPoint(it.latitude, it.longitude, settings.mapLayer)
                            }
                            allGeoPoints.addAll(geoPts)

                            val haloLine = Polyline(mapView).apply {
                                setPoints(geoPts)
                                outlinePaint.color = AndroidColor.argb(215, 255, 255, 255)
                                outlinePaint.strokeWidth = 16f
                                outlinePaint.strokeCap = Paint.Cap.ROUND
                                outlinePaint.strokeJoin = Paint.Join.ROUND
                            }
                            mapView.overlays.add(haloLine)

                            val routeLine = Polyline(mapView).apply {
                                setPoints(geoPts)
                                outlinePaint.color = seg.band.colorHex
                                outlinePaint.strokeWidth = 10f
                                outlinePaint.strokeCap = Paint.Cap.ROUND
                                outlinePaint.strokeJoin = Paint.Join.ROUND
                            }
                            mapView.overlays.add(routeLine)
                        }
                    } else if (sessionPoints.size == 1) {
                        val pt = sessionPoints.first()
                        allGeoPoints.add(
                            MapTileSources.toDisplayGeoPoint(pt.latitude, pt.longitude, settings.mapLayer)
                        )
                    }
                }
            }

            MapRenderStyle.CLASSIC -> {
                sessionsGrouped.values.forEach { sessionPoints ->
                    if (sessionPoints.size >= 2) {
                        val geoPts = sessionPoints.map {
                            MapTileSources.toDisplayGeoPoint(it.latitude, it.longitude, settings.mapLayer)
                        }
                        allGeoPoints.addAll(geoPts)

                        val haloLine = Polyline(mapView).apply {
                            setPoints(geoPts)
                            outlinePaint.color = AndroidColor.argb(215, 255, 255, 255)
                            outlinePaint.strokeWidth = 16f
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                            outlinePaint.strokeJoin = Paint.Join.ROUND
                        }
                        mapView.overlays.add(haloLine)

                        val routeLine = Polyline(mapView).apply {
                            setPoints(geoPts)
                            outlinePaint.color = AndroidColor.parseColor("#0284C7")
                            outlinePaint.strokeWidth = 10f
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                            outlinePaint.strokeJoin = Paint.Join.ROUND
                        }
                        mapView.overlays.add(routeLine)
                    } else if (sessionPoints.size == 1) {
                        val pt = sessionPoints.first()
                        allGeoPoints.add(
                            MapTileSources.toDisplayGeoPoint(pt.latitude, pt.longitude, settings.mapLayer)
                        )
                    }
                }
            }
        }

        // Saved / Discovered Places markers
        for (place in places) {
            val geo = MapTileSources.toDisplayGeoPoint(place.latitude, place.longitude, settings.mapLayer)
            val marker = Marker(mapView).apply {
                position = geo
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = placeIcon
                title = "${place.name} (${place.category})"
                snippet = if (place.note.isNotBlank()) place.note else "到访 ${place.visitCount} 次"
            }
            mapView.overlays.add(marker)
        }

        // Start & End markers for route (or moving Replay traveler marker)
        if (allGeoPoints.isNotEmpty()) {
            val startMarker = Marker(mapView).apply {
                position = allGeoPoints.first()
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = startIcon
                title = "起点"
            }
            mapView.overlays.add(startMarker)

            if (isReplayMode) {
                val headGeo = allGeoPoints.last()
                val replayMarker = Marker(mapView).apply {
                    position = headGeo
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = replayIcon
                    title = "轨迹回放位置"
                }
                mapView.overlays.add(replayMarker)
                mapView.controller.animateTo(headGeo)
            } else if (allGeoPoints.size >= 2) {
                val endMarker = Marker(mapView).apply {
                    position = allGeoPoints.last()
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = endIcon
                    title = "终点"
                }
                mapView.overlays.add(endMarker)
            }
        }

        // Live GPS position indicator (prefers active service fix, falls back to one-shot fix)
        val curLat = liveState.latestLat ?: manualLocLat
        val curLng = liveState.latestLng ?: manualLocLng
        if (curLat != null && curLng != null && !isReplayMode) {
            val curGeo = MapTileSources.toDisplayGeoPoint(curLat, curLng, settings.mapLayer)
            val currentMarker = Marker(mapView).apply {
                position = curGeo
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = currentLocIcon
                title = "当前位置"
            }
            mapView.overlays.add(currentMarker)

            if (!hasInitializedCamera || (settings.followLocation && liveState.isRunning)) {
                hasInitializedCamera = true
                mapView.controller.animateTo(curGeo, 16.0, 450L)
            }
        } else if (!hasInitializedCamera && allGeoPoints.isNotEmpty()) {
            hasInitializedCamera = true
            zoomToPoints(mapView, allGeoPoints)
        } else if (!hasInitializedCamera && latestRecordedPoint != null) {
            hasInitializedCamera = true
            val geo = MapTileSources.toDisplayGeoPoint(
                latestRecordedPoint.latitude,
                latestRecordedPoint.longitude,
                settings.mapLayer
            )
            mapView.controller.setZoom(15.5)
            mapView.controller.setCenter(geo)
        }

        mapView.invalidate()
    }

    // Fit track bounds when filter changes or user taps Fit button
    LaunchedEffect(mapFilter, fitTrigger) {
        if (displayedPoints.isNotEmpty() && !isReplayMode) {
            val geoPts = displayedPoints.map {
                MapTileSources.toDisplayGeoPoint(it.latitude, it.longitude, settings.mapLayer)
            }
            zoomToPoints(mapView, geoPts)
        }
    }

    // Auto-locate once on first launch if permission is already granted
    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission && liveState.latestLat == null && manualLocLat == null) {
            fetchOneShotLocation(context) { loc ->
                if (loc != null) {
                    manualLocLat = loc.latitude
                    manualLocLng = loc.longitude
                    if (displayedPoints.isEmpty()) {
                        val geo = MapTileSources.toDisplayGeoPoint(
                            loc.latitude, loc.longitude, settings.mapLayer
                        )
                        mapView.controller.animateTo(geo, 16.0, 450L)
                    }
                }
            }
        }
    }

    // Recenter on live location or actively request a fresh GPS/network fix
    LaunchedEffect(recenterTrigger) {
        if (recenterTrigger > 0) {
            if (!hasLocationPermission) {
                onShowMessage("请先授予定位权限")
                onRequestLocationPermission()
                return@LaunchedEffect
            }
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            if (!LocationManagerCompat.isLocationEnabled(lm)) {
                onShowMessage("请先在手机下拉菜单中开启「位置信息 / GPS」开关")
                return@LaunchedEffect
            }

            // 1. Immediately snap to best known location if available
            val immediateLat = liveState.latestLat ?: manualLocLat
            val immediateLng = liveState.latestLng ?: manualLocLng
            if (immediateLat != null && immediateLng != null) {
                val geo = MapTileSources.toDisplayGeoPoint(immediateLat, immediateLng, settings.mapLayer)
                mapView.controller.animateTo(geo, 16.5, 450L)
            } else {
                onShowMessage("正在获取当前位置...")
            }

            // 2. Also fetch a fresh real-time fix (works even before tracking starts & indoors)
            fetchOneShotLocation(context) { loc ->
                if (loc != null) {
                    manualLocLat = loc.latitude
                    manualLocLng = loc.longitude
                    val geo = MapTileSources.toDisplayGeoPoint(
                        loc.latitude, loc.longitude, settings.mapLayer
                    )
                    mapView.controller.animateTo(geo, 16.5, 450L)
                } else if (immediateLat == null) {
                    val fallback = latestRecordedPoint
                    if (fallback != null) {
                        val geo = MapTileSources.toDisplayGeoPoint(
                            fallback.latitude, fallback.longitude, settings.mapLayer
                        )
                        mapView.controller.animateTo(geo, 16.0, 450L)
                    } else {
                        onShowMessage("暂未获取到定位信号，建议靠近窗边或在室外重试")
                    }
                }
            }
        }
    }

    val viewedDistanceMeters = remember(displayedPoints) { computeTrackDistance(displayedPoints) }
    val viewedDurationMs = remember(displayedPoints) { computeTrackDuration(displayedPoints) }
    val viewedAreaKm2 = remember(displayedPoints) { FootprintAnalytics.calculateExploredAreaKm2(displayedPoints) }

    val isToday = mapFilter is MapFilterMode.ByDate && mapFilter.dateKey == TrackRepository.todayDateKey()
    val shownDistanceMeters = if (liveState.isRunning && isToday) {
        maxOf(liveState.distanceMeters, viewedDistanceMeters)
    } else {
        viewedDistanceMeters
    }
    val shownDurationMs = if (liveState.isRunning && isToday) {
        maxOf(liveState.elapsedMs, viewedDurationMs)
    } else {
        viewedDurationMs
    }
    val shownPointCount = if (liveState.isRunning && isToday) {
        maxOf(liveState.pointCount, displayedPoints.size)
    } else {
        displayedPoints.size
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize()
        )

        // Top floating header: Time-range bar + Render Style & Map Layer controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Date / Filter pill
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colors.surfaceOverlay,
                    border = BorderStroke(1.dp, colors.border),
                    shadowElevation = if (colors.isDark) 4.dp else 6.dp,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        when (mapFilter) {
                            is MapFilterMode.ByDate -> {
                                IconButton(
                                    onClick = { onStepDate(-1) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.ChevronLeft, contentDescription = "前一天", tint = colors.textPrimary)
                                }
                                Text(
                                    text = if (isToday) "今日 · ${mapFilter.dateKey}" else mapFilter.dateKey,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .clickable { onSelectToday() }
                                        .padding(horizontal = 4.dp)
                                )
                                IconButton(
                                    onClick = { onStepDate(1) },
                                    enabled = !isToday,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = "后一天",
                                        tint = if (isToday) colors.border else colors.textPrimary
                                    )
                                }
                            }
                            is MapFilterMode.DateRange -> {
                                Text(
                                    text = "${mapFilter.label}足迹",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.accent,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                            is MapFilterMode.BySession -> {
                                Text(
                                    text = mapFilter.title,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                            MapFilterMode.AllFootprints -> {
                                Text(
                                    text = "全部开疆版图",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.accent,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(6.dp))

                // Render style switcher (多彩轨迹 / 迷雾点亮 / 经典路线) & Map layer switcher
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box {
                        val isFog = settings.mapRenderStyle == MapRenderStyle.FOG_OF_WORLD
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = if (isFog) colors.accentSoft else colors.surfaceOverlay,
                            border = BorderStroke(1.dp, if (isFog) colors.accent else colors.border),
                            shadowElevation = if (colors.isDark) 4.dp else 6.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(22.dp))
                                .clickable { styleMenuExpanded = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = "切换轨迹模式",
                                    tint = if (isFog) colors.accentOnSoft else colors.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = settings.mapRenderStyle.displayName,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isFog) colors.accentOnSoft else colors.textPrimary
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = styleMenuExpanded,
                            onDismissRequest = { styleMenuExpanded = false }
                        ) {
                            MapRenderStyle.entries.forEach { style ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (style == settings.mapRenderStyle) "✓ ${style.displayName}" else style.displayName,
                                            fontWeight = if (style == settings.mapRenderStyle) FontWeight.Bold else FontWeight.Normal,
                                            color = if (style == settings.mapRenderStyle) colors.accent else colors.textPrimary
                                        )
                                    },
                                    onClick = {
                                        onSelectRenderStyle(style)
                                        styleMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Box {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = colors.surfaceOverlay,
                            border = BorderStroke(1.dp, colors.border),
                            shadowElevation = if (colors.isDark) 4.dp else 6.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(22.dp))
                                .clickable { layerMenuExpanded = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Layers,
                                    contentDescription = "切换底图",
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = layerMenuExpanded,
                            onDismissRequest = { layerMenuExpanded = false }
                        ) {
                            MapLayerType.entries.forEach { layer ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (layer == settings.mapLayer) "✓ ${layer.displayName}" else layer.displayName,
                                            fontWeight = if (layer == settings.mapLayer) FontWeight.Bold else FontWeight.Normal,
                                            color = if (layer == settings.mapLayer) colors.accent else colors.textPrimary
                                        )
                                    },
                                    onClick = {
                                        onSelectMapLayer(layer)
                                        layerMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Quick time range chips: 今日 / 本周 / 本月 / 今年 / 版图
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickRangePill("今日", isToday, onSelectToday)
                QuickRangePill(
                    "本周",
                    mapFilter is MapFilterMode.DateRange && mapFilter.label == "本周",
                    onSelectThisWeek
                )
                QuickRangePill(
                    "本月",
                    mapFilter is MapFilterMode.DateRange && mapFilter.label == "本月",
                    onSelectThisMonth
                )
                QuickRangePill(
                    "今年",
                    mapFilter is MapFilterMode.DateRange && mapFilter.label == "今年",
                    onSelectThisYear
                )
                QuickRangePill("版图", mapFilter is MapFilterMode.AllFootprints, onSelectAllFootprints)
            }

            // Compact speed color legend when in SPEED_COLORED mode
            if (settings.mapRenderStyle == MapRenderStyle.SPEED_COLORED && displayedPoints.size >= 2) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceOverlay,
                    border = BorderStroke(1.dp, colors.border),
                    shadowElevation = if (colors.isDark) 2.dp else 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SpeedBand.entries.forEach { band ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(band.colorHex))
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = band.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textPrimary
                                )
                            }
                        }
                        Text(
                            text = "km/h",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            }
        }

        // Right-side Unified Vertical Tool Dock
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.surfaceOverlay,
            border = BorderStroke(1.dp, colors.border),
            shadowElevation = if (colors.isDark) 6.dp else 8.dp,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp, bottom = 72.dp)
        ) {
            Column(
                modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MapRailButton(
                    icon = Icons.Default.Image,
                    contentDescription = "生成每日轨迹分享图",
                    tint = colors.accent,
                    onClick = {
                        val targetDate = when (mapFilter) {
                            is MapFilterMode.ByDate -> mapFilter.dateKey
                            else -> TrackRepository.todayDateKey()
                        }
                        onOpenDailyPoster(targetDate)
                    }
                )
                if (displayedPoints.size >= 2) {
                    HorizontalDivider(
                        modifier = Modifier.width(24.dp),
                        color = colors.borderSubtle
                    )
                    MapRailButton(
                        icon = Icons.Default.PlayCircleOutline,
                        contentDescription = "轨迹回放",
                        tint = if (isReplayMode) colors.replay else colors.textPrimary,
                        activeBackground = if (isReplayMode) colors.replaySoft else Color.Transparent,
                        onClick = {
                            if (isReplayMode) {
                                isReplayMode = false
                                isReplayPlaying = false
                            } else {
                                replayIndex = 0
                                isReplayMode = true
                                isReplayPlaying = true
                            }
                        }
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.width(24.dp),
                    color = colors.borderSubtle
                )
                MapRailButton(
                    icon = Icons.Default.AddLocationAlt,
                    contentDescription = "打卡标记地点",
                    tint = colors.pin,
                    onClick = { showCheckInDialog = true }
                )
                HorizontalDivider(
                    modifier = Modifier.width(24.dp),
                    color = colors.borderSubtle
                )
                MapRailButton(
                    icon = Icons.Default.FitScreen,
                    contentDescription = "全览轨迹",
                    tint = colors.textPrimary,
                    onClick = {
                        onToggleFollowLocation(false)
                        fitTrigger++
                    }
                )
                HorizontalDivider(
                    modifier = Modifier.width(24.dp),
                    color = colors.borderSubtle
                )
                MapRailButton(
                    icon = Icons.Default.MyLocation,
                    contentDescription = "定位当前位置",
                    tint = if (settings.followLocation) colors.accentOnSoft else colors.textPrimary,
                    activeBackground = if (settings.followLocation) colors.accentSoft else Color.Transparent,
                    onClick = {
                        onToggleFollowLocation(true)
                        recenterTrigger++
                    }
                )
            }
        }

        // Bottom Card: either Trajectory Replay Bar OR Live Recording Control Card
        if (isReplayMode && displayedPoints.size >= 2) {
            val currentPt = displayedPoints[replayIndex.coerceIn(0, displayedPoints.lastIndex)]
            val timeFmt = remember {
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 92.dp),
                shape = RoundedCornerShape(26.dp),
                color = colors.surfaceOverlay,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = if (colors.isDark) 8.dp else 10.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "轨迹回放 · ${replayIndex + 1} / ${displayedPoints.size}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = timeFmt.format(Instant.ofEpochMilli(currentPt.timestamp)),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                        }
                        IconButton(onClick = {
                            isReplayMode = false
                            isReplayPlaying = false
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "退出回放", tint = colors.textSecondary)
                        }
                    }

                    Slider(
                        value = replayIndex.toFloat(),
                        onValueChange = {
                            isReplayPlaying = false
                            replayIndex = it.toInt().coerceIn(0, displayedPoints.lastIndex)
                        },
                        valueRange = 0f..displayedPoints.lastIndex.toFloat()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1, 5, 20).forEach { mult ->
                                FilterChip(
                                    selected = replaySpeedMultiplier == mult,
                                    onClick = { replaySpeedMultiplier = mult },
                                    label = { Text("${mult}x") }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                if (replayIndex >= displayedPoints.lastIndex) replayIndex = 0
                                isReplayPlaying = !isReplayPlaying
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.replay,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                if (isReplayPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isReplayPlaying) "暂停" else "播放")
                        }
                    }
                }
            }
        } else {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 92.dp),
                shape = RoundedCornerShape(26.dp),
                color = colors.surfaceOverlay,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = if (colors.isDark) 8.dp else 10.dp
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val dotColor = when {
                            liveState.isRunning && !liveState.isPaused -> colors.positive
                            liveState.isRunning && liveState.isPaused -> colors.warning
                            else -> colors.textMuted
                        }
                        val statusBg = when {
                            liveState.isRunning && !liveState.isPaused -> colors.positiveSoft
                            liveState.isRunning && liveState.isPaused -> colors.warningSoft
                            else -> colors.surfaceElevated
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = statusBg
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = liveState.statusMessage,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                            }
                        }

                        val accuracy = liveState.latestAccuracyMeters
                        if (accuracy != null && liveState.isRunning) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.surfaceElevated
                            ) {
                                Text(
                                    text = "精度 ±${accuracy.toInt()}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        } else if (!hasLocationPermission) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.warningSoft
                            ) {
                                Text(
                                    text = "需授予定位权限",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.warning,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Recessed Telemetry Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surfaceElevated)
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricItem(
                            label = "里程",
                            value = String.format(Locale.US, "%.2f", shownDistanceMeters / 1000.0),
                            unit = "km",
                            modifier = Modifier.weight(1f)
                        )
                        MetricItem(
                            label = "点亮面积",
                            value = String.format(Locale.US, "%.2f", viewedAreaKm2),
                            unit = "km²",
                            modifier = Modifier.weight(1f)
                        )
                        MetricItem(
                            label = "时长",
                            value = LocationTrackingService.formatDurationShort(shownDurationMs),
                            unit = "",
                            modifier = Modifier.weight(1f)
                        )
                        MetricItem(
                            label = "轨迹点",
                            value = shownPointCount.toString(),
                            unit = "个",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    if (!liveState.isRunning) {
                        Button(
                            onClick = onRequestStartTracking,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(15.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            )
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "开启开疆 · 后台轨迹记录",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(15.dp),
                                color = colors.surfaceElevated,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(15.dp))
                                    .clickable {
                                        if (liveState.isPaused) onResumeTracking() else onPauseTracking()
                                    }
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (liveState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                        contentDescription = null,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (liveState.isPaused) "继续记录" else "暂停",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.textPrimary
                                    )
                                }
                            }

                            Button(
                                onClick = onStopTracking,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(15.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.danger,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "结束本次",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Manual Check-in Place Dialog
    if (showCheckInDialog) {
        val targetLat = liveState.latestLat ?: manualLocLat ?: latestRecordedPoint?.latitude ?: 39.9042
        val targetLng = liveState.latestLng ?: manualLocLng ?: latestRecordedPoint?.longitude ?: 116.4074
        CheckInPlaceDialog(
            latitude = targetLat,
            longitude = targetLng,
            onDismiss = { showCheckInDialog = false },
            onConfirm = { name, category, note ->
                onAddManualPlace(name, category, note, targetLat, targetLng)
                showCheckInDialog = false
            }
        )
    }
}

@Composable
private fun MapRailButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    activeBackground: Color = Color.Transparent
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(activeBackground)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun QuickRangePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = WalkTheme.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) colors.accent else colors.surfaceOverlay,
        border = BorderStroke(1.dp, if (selected) colors.accent else colors.border),
        shadowElevation = if (colors.isDark) 2.dp else 4.dp,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) colors.onAccent else colors.textPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun CheckInPlaceDialog(
    latitude: Double,
    longitude: Double,
    onDismiss: () -> Unit,
    onConfirm: (name: String, category: String, note: String) -> Unit
) {
    val colors = WalkTheme.colors
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("打卡") }
    var note by remember { mutableStateOf("") }
    val categories = listOf("打卡", "家", "公司", "美食", "旅行", "休闲")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(24.dp),
        title = { Text("打卡标记当前地点", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = String.format(Locale.US, "坐标: %.5f, %.5f", latitude, longitude),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("地点名称（如：王府井书店）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注 / 心情（可选）") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, category, note) }) {
                Text("保存地标", color = colors.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = colors.textMuted) }
        }
    )
}

@Composable
private fun MetricItem(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier
) {
    val colors = WalkTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                ),
                color = colors.textPrimary,
                maxLines = 1
            )
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(2.dp))
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted
        )
    }
}

private fun zoomToPoints(mapView: MapView, points: List<GeoPoint>) {
    if (points.isEmpty()) return
    if (points.size == 1) {
        mapView.controller.animateTo(points.first(), 16.5, 400L)
        return
    }
    var minLat = Double.MAX_VALUE
    var maxLat = -Double.MAX_VALUE
    var minLng = Double.MAX_VALUE
    var maxLng = -Double.MAX_VALUE
    for (p in points) {
        if (p.latitude < minLat) minLat = p.latitude
        if (p.latitude > maxLat) maxLat = p.latitude
        if (p.longitude < minLng) minLng = p.longitude
        if (p.longitude > maxLng) maxLng = p.longitude
    }
    val latSpan = (maxLat - minLat).coerceAtLeast(0.002)
    val lngSpan = (maxLng - minLng).coerceAtLeast(0.002)
    val box = BoundingBox(
        maxLat + latSpan * 0.22,
        maxLng + lngSpan * 0.22,
        minLat - latSpan * 0.22,
        minLng - lngSpan * 0.22
    )
    mapView.post {
        runCatching { mapView.zoomToBoundingBox(box, true, 120) }
    }
}

private fun computeTrackDistance(points: List<TrackPointEntity>): Double {
    if (points.size < 2) return 0.0
    var sum = 0.0
    val grouped = points.groupBy { it.sessionId }
    for (sessionPts in grouped.values) {
        for (i in 1 until sessionPts.size) {
            val a = sessionPts[i - 1]
            val b = sessionPts[i]
            sum += CoordinateTransform.distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude)
        }
    }
    return sum
}

private fun computeTrackDuration(points: List<TrackPointEntity>): Long {
    if (points.size < 2) return 0L
    var total = 0L
    val grouped = points.groupBy { it.sessionId }
    for (sessionPts in grouped.values) {
        if (sessionPts.size >= 2) {
            total += (sessionPts.last().timestamp - sessionPts.first().timestamp).coerceAtLeast(0L)
        }
    }
    return total
}

private fun createCircleMarkerDrawable(
    context: android.content.Context,
    fillColor: Int,
    sizePx: Int
): BitmapDrawable {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = sizePx / 2f
    val cy = sizePx / 2f
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, sizePx * 0.45f, borderPaint)
    canvas.drawCircle(cx, cy, sizePx * 0.31f, fillPaint)
    return BitmapDrawable(context.resources, bmp)
}

private fun createCurrentLocationDrawable(
    context: android.content.Context,
    sizePx: Int
): BitmapDrawable {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = sizePx / 2f
    val cy = sizePx / 2f
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(65, 14, 116, 144)
        style = Paint.Style.FILL
    }
    val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#0284C7")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, sizePx * 0.48f, haloPaint)
    canvas.drawCircle(cx, cy, sizePx * 0.28f, whitePaint)
    canvas.drawCircle(cx, cy, sizePx * 0.20f, dotPaint)
    return BitmapDrawable(context.resources, bmp)
}

@SuppressLint("MissingPermission")
private fun fetchOneShotLocation(
    context: Context,
    onResult: (Location?) -> Unit
) {
    val fine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) {
        onResult(null)
        return
    }

    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val allProviders = listOfNotNull(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null,
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    )

    // 1. Quick cached fix first (if recent within 2 minutes, use immediately)
    val cached = allProviders.mapNotNull { provider ->
        runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
    }.maxByOrNull { it.time }

    val now = System.currentTimeMillis()
    if (cached != null && (now - cached.time) < 120_000L) {
        onResult(cached)
        return
    }

    // 2. Active one-shot current location request (preferring FUSED -> NETWORK -> GPS for fast indoor lock)
    val activeProvider = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false) ->
            LocationManager.FUSED_PROVIDER
        runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
            LocationManager.NETWORK_PROVIDER
        runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
            LocationManager.GPS_PROVIDER
        else -> null
    }

    if (activeProvider == null) {
        onResult(cached)
        return
    }

    try {
        val cancelSignal = CancellationSignal()
        LocationManagerCompat.getCurrentLocation(
            lm,
            activeProvider,
            cancelSignal,
            ContextCompat.getMainExecutor(context)
        ) { freshLoc ->
            onResult(freshLoc ?: cached)
        }
    } catch (_: Exception) {
        onResult(cached)
    }
}
