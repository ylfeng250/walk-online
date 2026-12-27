package com.walkonline.app.share

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.walkonline.app.geo.CoordinateTransform
import com.walkonline.app.geo.SpeedBand
import com.walkonline.app.map.MapLayerType
import com.walkonline.app.map.MapTileSources
import com.walkonline.app.service.LocationTrackingService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.MapTileIndex
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.floor
import kotlin.math.pow

/**
 * Renders a crisp 1080x1440 (3:4) daily trajectory poster Bitmap matching the
 * "夜幕流光" (Dark) and "素雅卡片" (Light) layouts.
 */
object DailyTrackPosterRenderer {

    const val WIDTH = 1080
    const val HEIGHT = 1440

    private const val MAX_TILES_PER_RENDER = 20

    suspend fun render(
        model: DailyPosterModel,
        theme: PosterTheme,
        showMapTiles: Boolean,
        mapLayer: MapLayerType,
        userAgent: String
    ): Bitmap = withContext(Dispatchers.Default) {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val stageRect = when (theme) {
            PosterTheme.DARK -> RectF(0f, 0f, WIDTH.toFloat(), 876f)
            PosterTheme.LIGHT -> RectF(44f, 44f, WIDTH - 44f, 868f)
        }
        val stageCorner = if (theme == PosterTheme.LIGHT) 42f else 0f

        val useGcj = showMapTiles && mapLayer.usesGcj02InChina
        fun displayCoords(lat: Double, lng: Double): Pair<Double, Double> {
            return if (useGcj) {
                val gcj = CoordinateTransform.wgs84ToGcj02(lat, lng)
                gcj.latitude to gcj.longitude
            } else {
                lat to lng
            }
        }

        val allDisplayLatLngs = model.allPoints.map { displayCoords(it.latitude, it.longitude) }
        val viewport = DailyPosterMath.computeViewport(
            latLngs = allDisplayLatLngs,
            stageWidthPx = stageRect.width(),
            stageHeightPx = stageRect.height()
        )

        val tileBitmaps = if (showMapTiles) {
            fetchStageTiles(viewport, mapLayer, userAgent)
        } else {
            emptyList()
        }

        // 1. Background canvas
        drawPosterBackground(canvas, theme)

        // 2. Map / trajectory stage
        canvas.save()
        if (stageCorner > 0f) {
            val clipPath = Path().apply {
                addRoundRect(stageRect, stageCorner, stageCorner, Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
        } else {
            canvas.clipRect(stageRect)
        }

        drawStageBackdrop(canvas, stageRect, theme, viewport, tileBitmaps)
        drawTrajectory(canvas, stageRect, model, viewport, theme, ::displayCoords)
        drawStageOverlays(canvas, stageRect, model, viewport, theme)
        canvas.restore()

        if (theme == PosterTheme.LIGHT) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                color = Color.parseColor("#E2E8F0")
            }
            canvas.drawRoundRect(stageRect, stageCorner, stageCorner, borderPaint)
        }

        // 3. Bottom daily summary panel
        drawInfoPanel(canvas, model, theme, topY = 876f)

        // Recycle temporary tile bitmaps now that they are composited
        tileBitmaps.forEach { it.bitmap.recycle() }

        bitmap
    }

    private fun drawPosterBackground(canvas: Canvas, theme: PosterTheme) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (theme == PosterTheme.DARK) {
            bgPaint.shader = LinearGradient(
                0f, 0f, WIDTH * 0.35f, HEIGHT.toFloat(),
                intArrayOf(
                    Color.parseColor("#0B1220"),
                    Color.parseColor("#0F172A"),
                    Color.parseColor("#0C1A2C")
                ),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            bgPaint.color = Color.WHITE
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)
    }

    private fun drawStageBackdrop(
        canvas: Canvas,
        stageRect: RectF,
        theme: PosterTheme,
        viewport: PosterViewport,
        tiles: List<FetchedTile>
    ) {
        if (theme == PosterTheme.DARK) {
            // Soft ambient teal & emerald glow behind the route
            val tealGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    stageRect.left + stageRect.width() * 0.56f,
                    stageRect.top + stageRect.height() * 0.50f,
                    stageRect.width() * 0.62f,
                    intArrayOf(Color.argb(38, 6, 182, 212), Color.TRANSPARENT),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(stageRect, tealGlow)

            val greenGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    stageRect.left + stageRect.width() * 0.24f,
                    stageRect.top + stageRect.height() * 0.78f,
                    stageRect.width() * 0.48f,
                    intArrayOf(Color.argb(24, 16, 185, 129), Color.TRANSPARENT),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(stageRect, greenGlow)
        } else {
            val lightBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F1F5F9")
            }
            canvas.drawRect(stageRect, lightBg)
        }

        if (tiles.isNotEmpty()) {
            drawStitchedTiles(canvas, stageRect, viewport, tiles, theme)
        } else {
            drawCartographicGrid(canvas, stageRect, theme)
        }
    }

    private fun drawStitchedTiles(
        canvas: Canvas,
        stageRect: RectF,
        viewport: PosterViewport,
        tiles: List<FetchedTile>,
        theme: PosterTheme
    ) {
        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (theme == PosterTheme.DARK) {
            // Desaturate and invert/dim slightly for sleek dark cartographic look
            val cm = ColorMatrix(
                floatArrayOf(
                    -0.55f, 0f, 0f, 0f, 165f,
                    0f, -0.52f, 0f, 0f, 175f,
                    0f, 0f, -0.45f, 0f, 195f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            tilePaint.colorFilter = ColorMatrixColorFilter(cm)
        }

        val worldSpanX = viewport.maxX - viewport.minX
        val worldSpanY = viewport.maxY - viewport.minY

        for (tile in tiles) {
            val n = 2.0.pow(tile.z.toDouble())
            val tMinX = tile.x / n
            val tMaxX = (tile.x + 1) / n
            val tMinY = tile.y / n
            val tMaxY = (tile.y + 1) / n

            val left = stageRect.left + ((tMinX - viewport.minX) / worldSpanX * stageRect.width()).toFloat()
            val right = stageRect.left + ((tMaxX - viewport.minX) / worldSpanX * stageRect.width()).toFloat()
            val top = stageRect.top + ((tMinY - viewport.minY) / worldSpanY * stageRect.height()).toFloat()
            val bottom = stageRect.top + ((tMaxY - viewport.minY) / worldSpanY * stageRect.height()).toFloat()

            val dst = RectF(left, top, right + 0.8f, bottom + 0.8f)
            canvas.drawBitmap(tile.bitmap, null, dst, tilePaint)
        }

        // Scrim so route and overlays stay legible over any map tile
        val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (theme == PosterTheme.DARK) {
                Color.argb(155, 11, 18, 32)
            } else {
                Color.argb(42, 255, 255, 255)
            }
        }
        canvas.drawRect(stageRect, scrim)
    }

    private fun drawCartographicGrid(canvas: Canvas, stageRect: RectF, theme: PosterTheme) {
        val cols = 5
        val rows = 5
        val dx = stageRect.width() / cols
        val dy = stageRect.height() / rows

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (theme == PosterTheme.DARK) 2.5f else 3f
            color = if (theme == PosterTheme.DARK) {
                Color.argb(24, 148, 163, 184)
            } else {
                Color.parseColor("#E2E8F0")
            }
        }

        for (c in 1 until cols) {
            val x = stageRect.left + dx * c
            canvas.drawLine(x, stageRect.top, x, stageRect.bottom, gridPaint)
        }
        for (r in 1 until rows) {
            val y = stageRect.top + dy * r
            canvas.drawLine(stageRect.left, y, stageRect.right, y, gridPaint)
        }

        // Subtle intersection crosshairs
        val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = if (theme == PosterTheme.DARK) {
                Color.argb(56, 148, 163, 184)
            } else {
                Color.parseColor("#CBD5E1")
            }
        }
        val arm = 10f
        for (c in 1 until cols) {
            for (r in 1 until rows) {
                if ((c + r) % 2 == 0) {
                    val cx = stageRect.left + dx * c
                    val cy = stageRect.top + dy * r
                    canvas.drawLine(cx - arm, cy, cx + arm, cy, crossPaint)
                    canvas.drawLine(cx, cy - arm, cx, cy + arm, crossPaint)
                }
            }
        }
    }

    private fun drawTrajectory(
        canvas: Canvas,
        stageRect: RectF,
        model: DailyPosterModel,
        viewport: PosterViewport,
        theme: PosterTheme,
        displayCoords: (Double, Double) -> Pair<Double, Double>
    ) {
        fun project(lat: Double, lng: Double): StagePoint {
            val (dLat, dLng) = displayCoords(lat, lng)
            val p = DailyPosterMath.projectToStage(dLat, dLng, viewport)
            return StagePoint(stageRect.left + p.x, stageRect.top + p.y)
        }

        // 1. Subtle stay-point halos (at most 5 so canvas stays uncluttered)
        if (model.stayPoints.isNotEmpty()) {
            val haloFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = if (theme == PosterTheme.DARK) {
                    Color.argb(30, 16, 185, 129)
                } else {
                    Color.argb(42, 16, 185, 129)
                }
            }
            val haloStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                pathEffect = DashPathEffect(floatArrayOf(8f, 8f), 0f)
                color = if (theme == PosterTheme.DARK) {
                    Color.argb(90, 16, 185, 129)
                } else {
                    Color.argb(115, 16, 185, 129)
                }
            }
            for (stay in model.stayPoints.take(5)) {
                val pt = project(stay.latitude, stay.longitude)
                canvas.drawCircle(pt.x, pt.y, 34f, haloFill)
                canvas.drawCircle(pt.x, pt.y, 34f, haloStroke)
            }
        }

        // Build Android Paths per speed-colored segment
        val segmentPaths = model.segments.mapNotNull { seg ->
            if (seg.points.size < 2) return@mapNotNull null
            val path = Path()
            val first = project(seg.points.first().latitude, seg.points.first().longitude)
            path.moveTo(first.x, first.y)
            for (i in 1 until seg.points.size) {
                val pt = project(seg.points[i].latitude, seg.points[i].longitude)
                path.lineTo(pt.x, pt.y)
            }
            seg.band to path
        }

        if (theme == PosterTheme.DARK) {
            // Soft outer glow pass
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 24f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                maskFilter = BlurMaskFilter(14f, BlurMaskFilter.Blur.NORMAL)
            }
            for ((band, path) in segmentPaths) {
                glowPaint.color = withAlpha(band.colorHex, 105)
                canvas.drawPath(path, glowPaint)
            }
        } else {
            // Crisp white outer casing so colored route stands out on light map/grid
            val casingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 22f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = Color.argb(235, 255, 255, 255)
            }
            for ((_, path) in segmentPaths) {
                canvas.drawPath(path, casingPaint)
            }
        }

        // Main colored stroke pass
        val routePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 12f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for ((band, path) in segmentPaths) {
            routePaint.color = band.colorHex
            canvas.drawPath(path, routePaint)
        }

        // Start & End markers
        val startPt = project(model.startPoint.latitude, model.startPoint.longitude)
        val endPt = project(model.endPoint.latitude, model.endPoint.longitude)

        drawEndpointMarker(
            canvas = canvas,
            x = startPt.x,
            y = startPt.y,
            fillColor = Color.parseColor("#10B981"),
            haloColor = Color.argb(62, 16, 185, 129),
            ringColor = if (theme == PosterTheme.DARK) Color.parseColor("#0B1220") else Color.WHITE
        )

        if (model.allPoints.size >= 2) {
            drawEndpointMarker(
                canvas = canvas,
                x = endPt.x,
                y = endPt.y,
                fillColor = if (theme == PosterTheme.DARK) Color.parseColor("#F43F5E") else Color.parseColor("#EF4444"),
                haloColor = Color.argb(64, 244, 63, 94),
                ringColor = if (theme == PosterTheme.DARK) Color.parseColor("#0B1220") else Color.WHITE
            )
        }
    }

    private fun drawEndpointMarker(
        canvas: Canvas,
        x: Float,
        y: Float,
        fillColor: Int,
        haloColor: Int,
        ringColor: Int
    ) {
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = haloColor }
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ringColor }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }
        canvas.drawCircle(x, y, 26f, haloPaint)
        canvas.drawCircle(x, y, 16f, ringPaint)
        canvas.drawCircle(x, y, 11f, dotPaint)
    }

    private fun drawStageOverlays(
        canvas: Canvas,
        stageRect: RectF,
        model: DailyPosterModel,
        viewport: PosterViewport,
        theme: PosterTheme
    ) {
        val isDark = theme == PosterTheme.DARK

        // --- 1. Top-left Date Block ---
        val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = if (isDark) 96f else 82f
            color = if (isDark) Color.WHITE else Color.parseColor("#0E7490")
        }
        val ymPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 33f
            letterSpacing = 0.06f
            color = if (isDark) Color.parseColor("#38BDF8") else Color.parseColor("#0F172A")
        }
        val weekPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 31f
            color = if (isDark) Color.argb(188, 226, 232, 240) else Color.parseColor("#64748B")
        }

        val ymText = if (isDark) model.yearMonthEn else model.yearMonthNumeric
        val weekText = if (isDark) "${model.weekdayZh} · 行动轨迹" else "${model.weekdayShortZh} · 行动轨迹"

        val dayW = dayPaint.measureText(model.dayText)
        val metaW = maxOf(ymPaint.measureText(ymText), weekPaint.measureText(weekText))

        if (isDark) {
            val baseX = stageRect.left + 56f
            val centerY = stageRect.top + 96f
            drawTextVerticallyCentered(canvas, model.dayText, baseX, centerY, dayPaint)

            val divX = baseX + dayW + 26f
            val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(72, 148, 163, 184)
                strokeWidth = 3f
            }
            canvas.drawLine(divX, centerY - 36f, divX, centerY + 36f, divPaint)

            val metaX = divX + 26f
            drawTextVerticallyCentered(canvas, ymText, metaX, centerY - 19f, ymPaint)
            drawTextVerticallyCentered(canvas, weekText, metaX, centerY + 21f, weekPaint)
        } else {
            val pillLeft = stageRect.left + 36f
            val pillTop = stageRect.top + 36f
            val pillH = 122f
            val pillW = 30f + dayW + 24f + 3f + 24f + metaW + 34f
            val pillRect = RectF(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH)

            val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(238, 255, 255, 255)
            }
            val pillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
                color = Color.argb(24, 15, 23, 42)
            }
            canvas.drawRoundRect(pillRect, 30f, 30f, pillBg)
            canvas.drawRoundRect(pillRect, 30f, 30f, pillBorder)

            val centerY = pillRect.centerY()
            val dayX = pillLeft + 30f
            drawTextVerticallyCentered(canvas, model.dayText, dayX, centerY, dayPaint)

            val divX = dayX + dayW + 24f
            val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E2E8F0")
                strokeWidth = 3f
            }
            canvas.drawLine(divX, centerY - 34f, divX, centerY + 34f, divPaint)

            val metaX = divX + 24f
            drawTextVerticallyCentered(canvas, ymText, metaX, centerY - 19f, ymPaint)
            drawTextVerticallyCentered(canvas, weekText, metaX, centerY + 21f, weekPaint)
        }

        // --- 2. Top-right Compass Badge ---
        val compassR = 39f
        val compassCx = stageRect.right - (if (isDark) 52f else 36f) - compassR
        val compassCy = stageRect.top + (if (isDark) 52f else 36f) + compassR
        val compassFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) Color.argb(175, 15, 23, 42) else Color.argb(238, 255, 255, 255)
        }
        val compassBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = if (isDark) Color.argb(72, 148, 163, 184) else Color.argb(30, 15, 23, 42)
        }
        canvas.drawCircle(compassCx, compassCy, compassR, compassFill)
        canvas.drawCircle(compassCx, compassCy, compassR, compassBorder)

        val compassText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 27f
            textAlign = Paint.Align.CENTER
            color = if (isDark) Color.argb(220, 226, 232, 240) else Color.parseColor("#475569")
        }
        drawTextVerticallyCentered(canvas, "N", compassCx, compassCy, compassText)

        // --- 3. Bottom-left Scale Bar ---
        val scaleSpec = DailyPosterMath.computeScaleBar(viewport.metersPerPixel, targetWidthPx = 150f)
        val scaleLeft = stageRect.left + (if (isDark) 52f else 36f)
        val scaleBottom = stageRect.bottom - 34f
        val scaleColor = if (isDark) Color.argb(195, 203, 213, 225) else Color.parseColor("#475569")

        val scaleLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = scaleColor
        }
        val tickH = 12f
        canvas.drawLine(scaleLeft, scaleBottom, scaleLeft + scaleSpec.pixelWidth, scaleBottom, scaleLinePaint)
        canvas.drawLine(scaleLeft, scaleBottom - tickH, scaleLeft, scaleBottom, scaleLinePaint)
        canvas.drawLine(
            scaleLeft + scaleSpec.pixelWidth,
            scaleBottom - tickH,
            scaleLeft + scaleSpec.pixelWidth,
            scaleBottom,
            scaleLinePaint
        )

        val scaleLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 27f
            color = scaleColor
        }
        canvas.drawText(scaleSpec.label, scaleLeft, scaleBottom - 20f, scaleLabelPaint)

        // --- 4. Bottom-right Speed Legend Pill ---
        drawSpeedLegendPill(canvas, stageRect, isDark)
    }

    private fun drawSpeedLegendPill(canvas: Canvas, stageRect: RectF, isDark: Boolean) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 24f
            color = if (isDark) Color.parseColor("#CBD5E1") else Color.parseColor("#475569")
        }
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 23f
            color = if (isDark) Color.argb(165, 203, 213, 225) else Color.parseColor("#64748B")
        }

        val dotR = 8f
        val dotGap = 9f
        val itemGap = 18f
        val padH = 24f
        val pillH = 54f

        var contentW = 0f
        for (band in SpeedBand.entries) {
            contentW += dotR * 2 + dotGap + textPaint.measureText(band.shortLabel) + itemGap
        }
        val unitText = "km/h"
        contentW += unitPaint.measureText(unitText)

        val pillW = contentW + padH * 2
        val rightEdge = stageRect.right - (if (isDark) 48f else 32f)
        val bottomEdge = stageRect.bottom - 26f
        val pillRect = RectF(rightEdge - pillW, bottomEdge - pillH, rightEdge, bottomEdge)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) Color.argb(196, 15, 23, 42) else Color.argb(238, 255, 255, 255)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = if (isDark) Color.argb(56, 148, 163, 184) else Color.argb(24, 15, 23, 42)
        }
        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, bgPaint)
        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, borderPaint)

        val cy = pillRect.centerY()
        var cursorX = pillRect.left + padH
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (band in SpeedBand.entries) {
            dotPaint.color = band.colorHex
            canvas.drawCircle(cursorX + dotR, cy, dotR, dotPaint)
            cursorX += dotR * 2 + dotGap
            drawTextVerticallyCentered(canvas, band.shortLabel, cursorX, cy, textPaint)
            cursorX += textPaint.measureText(band.shortLabel) + itemGap
        }
        drawTextVerticallyCentered(canvas, unitText, cursorX, cy, unitPaint)
    }

    private fun drawInfoPanel(
        canvas: Canvas,
        model: DailyPosterModel,
        theme: PosterTheme,
        topY: Float
    ) {
        val isDark = theme == PosterTheme.DARK
        val padX = 60f
        val rightX = WIDTH - padX

        if (isDark) {
            val panelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, topY, 0f, HEIGHT.toFloat(),
                    Color.argb(55, 15, 23, 42),
                    Color.argb(242, 11, 18, 32),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, topY, WIDTH.toFloat(), HEIGHT.toFloat(), panelBg)

            val topLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(38, 148, 163, 184)
                strokeWidth = 2.5f
            }
            canvas.drawLine(0f, topY, WIDTH.toFloat(), topY, topLine)
        }

        // --- 1. Hero Distance + Time Range Pill ---
        val distText = String.format(Locale.US, "%.2f", model.totalDistanceMeters / 1000.0)
        val distPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 104f
            color = if (isDark) Color.WHITE else Color.parseColor("#0F172A")
        }
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 40f
            color = if (isDark) Color.parseColor("#38BDF8") else Color.parseColor("#0E7490")
        }

        val heroBaselineY = topY + 116f
        canvas.drawText(distText, padX, heroBaselineY, distPaint)
        val distW = distPaint.measureText(distText)
        canvas.drawText("km", padX + distW + 16f, heroBaselineY - 4f, unitPaint)

        // Right-aligned Time Range Pill
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 33f
            color = if (isDark) Color.parseColor("#7DD3FC") else Color.parseColor("#0E7490")
        }
        val timeW = timePaint.measureText(model.timeRangeText)
        val timePillH = 60f
        val timePillW = timeW + 52f
        val timePillCy = heroBaselineY - 34f
        val timePillRect = RectF(
            rightX - timePillW,
            timePillCy - timePillH / 2f,
            rightX,
            timePillCy + timePillH / 2f
        )
        val timePillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) Color.argb(32, 56, 189, 248) else Color.parseColor("#ECFEFF")
        }
        val timePillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = if (isDark) Color.argb(60, 56, 189, 248) else Color.parseColor("#CFFAFE")
        }
        canvas.drawRoundRect(timePillRect, timePillH / 2f, timePillH / 2f, timePillBg)
        canvas.drawRoundRect(timePillRect, timePillH / 2f, timePillH / 2f, timePillBorder)
        drawTextVerticallyCentered(
            canvas,
            model.timeRangeText,
            timePillRect.left + 26f,
            timePillRect.centerY(),
            timePaint
        )

        // --- 2. Three Secondary Metrics ---
        val colWidth = (rightX - padX) / 3f
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 44f
            color = if (isDark) Color.parseColor("#F1F5F9") else Color.parseColor("#0F172A")
        }
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 30f
            color = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#64748B")
        }

        val metrics = listOf(
            LocationTrackingService.formatDurationShort(model.totalDurationMs) to "记录时长",
            String.format(Locale.US, "%.2f km²", model.exploredAreaKm2) to "今日开拓面积",
            "${model.sessionCount} 段" to "行程段数"
        )
        val metricValY = topY + 216f
        val metricLblY = topY + 260f
        metrics.forEachIndexed { idx, (value, label) ->
            val x = padX + colWidth * idx
            canvas.drawText(value, x, metricValY, valPaint)
            canvas.drawText(label, x, metricLblY, lblPaint)
        }

        // --- 3. Speed Band Composition Bar ---
        val barTop = topY + 318f
        val barH = 18f
        val barTotalW = rightX - padX
        val gap = 7f
        val shares = model.speedBandShares

        if (shares.isNotEmpty()) {
            val totalGap = gap * (shares.size - 1).coerceAtLeast(0)
            val usableW = (barTotalW - totalGap).coerceAtLeast(10f)
            var cursorX = padX
            val segPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            shares.forEachIndexed { idx, share ->
                val rawW = usableW * share.fraction
                val segW = if (idx == shares.lastIndex) {
                    (rightX - cursorX).coerceAtLeast(8f)
                } else {
                    rawW.coerceAtLeast(10f)
                }
                segPaint.color = share.band.colorHex
                canvas.drawRoundRect(
                    RectF(cursorX, barTop, (cursorX + segW).coerceAtMost(rightX), barTop + barH),
                    9f,
                    9f,
                    segPaint
                )
                cursorX += segW + gap
            }

            // Speed band percentage labels row (up to 3 top bands or all active if <=3)
            val labelShares = if (shares.size <= 3) shares else shares.sortedByDescending { it.distanceMeters }.take(3)
            val barLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 27f
                color = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#64748B")
            }
            val labelsY = barTop + barH + 42f
            when (labelShares.size) {
                1 -> {
                    val s = labelShares[0]
                    canvas.drawText("${s.band.displayName} · ${s.percentInt}%", padX, labelsY, barLabelPaint)
                }
                2 -> {
                    val s0 = labelShares[0]
                    val s1 = labelShares[1]
                    canvas.drawText("${s0.band.displayName} · ${s0.percentInt}%", padX, labelsY, barLabelPaint)
                    val rightText = "${s1.band.shortLabel} km/h · ${s1.percentInt}%"
                    barLabelPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(rightText, rightX, labelsY, barLabelPaint)
                }
                else -> {
                    val s0 = labelShares[0]
                    val s1 = labelShares[1]
                    val s2 = labelShares[2]
                    barLabelPaint.textAlign = Paint.Align.LEFT
                    canvas.drawText("${s0.band.displayName} · ${s0.percentInt}%", padX, labelsY, barLabelPaint)
                    barLabelPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText("${s1.band.shortLabel} · ${s1.percentInt}%", (padX + rightX) / 2f, labelsY, barLabelPaint)
                    barLabelPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText("${s2.band.shortLabel} · ${s2.percentInt}%", rightX, labelsY, barLabelPaint)
                }
            }
        } else {
            // Single-point day placeholder bar
            val emptyBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isDark) Color.argb(40, 148, 163, 184) else Color.parseColor("#E2E8F0")
            }
            canvas.drawRoundRect(RectF(padX, barTop, rightX, barTop + barH), 9f, 9f, emptyBarPaint)
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 27f
                color = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#64748B")
            }
            canvas.drawText("已记录 ${model.allPoints.size} 个定位点", padX, barTop + barH + 42f, notePaint)
        }

        // --- 4. Footer Brand Bar ---
        val footerLineY = topY + 434f
        val footerLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) Color.argb(38, 148, 163, 184) else Color.parseColor("#F1F5F9")
            strokeWidth = 2.5f
        }
        canvas.drawLine(padX, footerLineY, rightX, footerLineY, footerLinePaint)

        val footerCy = topY + 498f
        val markSize = 54f
        val markRect = RectF(padX, footerCy - markSize / 2f, padX + markSize, footerCy + markSize / 2f)
        val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                markRect.left, markRect.top, markRect.right, markRect.bottom,
                Color.parseColor("#0E7490"),
                Color.parseColor("#06B6D4"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(markRect, 14f, 14f, markPaint)

        val markTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 30f
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
        }
        drawTextVerticallyCentered(canvas, "疆", markRect.centerX(), markRect.centerY(), markTextPaint)

        val brandNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 33f
            letterSpacing = 0.04f
            color = if (isDark) Color.parseColor("#E2E8F0") else Color.parseColor("#0F172A")
        }
        drawTextVerticallyCentered(canvas, "开疆 · WALKONLINE", markRect.right + 20f, footerCy, brandNamePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 28f
            letterSpacing = 0.06f
            textAlign = Paint.Align.RIGHT
            color = if (isDark) Color.parseColor("#64748B") else Color.parseColor("#94A3B8")
        }
        val rightFooterText = if (isDark) "DAILY TRACK" else model.dateKey
        drawTextVerticallyCentered(canvas, rightFooterText, rightX, footerCy, subPaint)
    }

    private fun drawTextVerticallyCentered(
        canvas: Canvas,
        text: String,
        x: Float,
        centerY: Float,
        paint: Paint
    ) {
        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        val baseline = centerY - (bounds.top + bounds.bottom) / 2f
        canvas.drawText(text, x, baseline, paint)
    }

    private fun withAlpha(argb: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(argb), Color.green(argb), Color.blue(argb))
    }

    private data class FetchedTile(
        val z: Int,
        val x: Int,
        val y: Int,
        val bitmap: Bitmap
    )

    private suspend fun fetchStageTiles(
        viewport: PosterViewport,
        mapLayer: MapLayerType,
        userAgent: String
    ): List<FetchedTile> = withContext(Dispatchers.IO) {
        val tileSource = MapTileSources.getTileSource(mapLayer) as? OnlineTileSourceBase
            ?: return@withContext emptyList()

        var zoom = viewport.suggestedTileZoom
        while (zoom > 3 && DailyPosterMath.tileCountForZoom(viewport, zoom) > MAX_TILES_PER_RENDER) {
            zoom--
        }

        val maxIdx = (1 shl zoom) - 1
        val n = 2.0.pow(zoom.toDouble())
        val minTx = floor(viewport.minX * n).toInt().coerceIn(0, maxIdx)
        val maxTx = floor(viewport.maxX * n).toInt().coerceIn(0, maxIdx)
        val minTy = floor(viewport.minY * n).toInt().coerceIn(0, maxIdx)
        val maxTy = floor(viewport.maxY * n).toInt().coerceIn(0, maxIdx)

        val coords = mutableListOf<Pair<Int, Int>>()
        for (tx in minTx..maxTx) {
            for (ty in minTy..maxTy) {
                coords.add(tx to ty)
            }
        }
        if (coords.size > MAX_TILES_PER_RENDER) return@withContext emptyList()

        coroutineScope {
            coords.map { (tx, ty) ->
                async(Dispatchers.IO) {
                    runCatching {
                        val tileIndex = MapTileIndex.getTileIndex(zoom, tx, ty)
                        val url = tileSource.getTileURLString(tileIndex)
                        downloadTileBitmap(url, userAgent)?.let { bmp ->
                            FetchedTile(zoom, tx, ty, bmp)
                        }
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull()
        }
    }

    private fun downloadTileBitmap(urlStr: String, userAgent: String): Bitmap? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 4_000
            readTimeout = 5_000
            setRequestProperty("User-Agent", userAgent)
        }
        return try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { BitmapFactory.decodeStream(it) }
        } finally {
            conn.disconnect()
        }
    }
}
