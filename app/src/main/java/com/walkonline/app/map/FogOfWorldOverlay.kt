package com.walkonline.app.map

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay

/**
 * Signature "一生足迹 / 迷雾点亮" (Fog of World) overlay.
 * Renders a sleek deep-slate semi-transparent mist over unexplored areas and carves out
 * bright, crystal-clear corridors along every trajectory the user has ever walked or traveled.
 */
class FogOfWorldOverlay(
    private val trackSegments: List<List<GeoPoint>>,
    private val fogAlpha: Int = 185
) : Overlay() {

    private val fogPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(fogAlpha, 15, 23, 42) // Rich deep slate mist
        style = Paint.Style.FILL
    }

    private val clearStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val clearDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        style = Paint.Style.FILL
    }

    private val glowEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(95, 56, 189, 248) // Subtle cyan discovery glow along carved path
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val reusePoint = Point()
    private val reusePath = Path()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val w = mapView.width.toFloat()
        val h = mapView.height.toFloat()
        if (w <= 0f || h <= 0f) return

        val projection = mapView.projection
        // Convert ~80m ground exploration corridor into screen pixels, clamped for visual elegance
        val metersPerPixel = projection.metersToPixels(1f)
        val carveRadiusPx = (metersPerPixel * 75f).coerceIn(18f, 90f)
        clearStrokePaint.strokeWidth = carveRadiusPx * 2f
        glowEdgePaint.strokeWidth = (carveRadiusPx * 0.22f).coerceIn(3f, 8f)

        val layerId = canvas.saveLayer(0f, 0f, w, h, null)
        try {
            // 1. Paint unexplored fog across the entire viewport
            canvas.drawRect(0f, 0f, w, h, fogPaint)

            // 2. Carve out every visited trajectory corridor
            for (segment in trackSegments) {
                if (segment.isEmpty()) continue
                if (segment.size == 1) {
                    projection.toPixels(segment[0], reusePoint)
                    canvas.drawCircle(
                        reusePoint.x.toFloat(),
                        reusePoint.y.toFloat(),
                        carveRadiusPx,
                        clearDotPaint
                    )
                    continue
                }
                reusePath.reset()
                var started = false
                for (gp in segment) {
                    projection.toPixels(gp, reusePoint)
                    val px = reusePoint.x.toFloat()
                    val py = reusePoint.y.toFloat()
                    if (!started) {
                        reusePath.moveTo(px, py)
                        started = true
                    } else {
                        reusePath.lineTo(px, py)
                    }
                }
                if (started) {
                    canvas.drawPath(reusePath, clearStrokePaint)
                }
            }
        } finally {
            canvas.restoreToCount(layerId)
        }

        // 3. Draw a delicate bright trail centerline inside the cleared corridor
        for (segment in trackSegments) {
            if (segment.size < 2) continue
            reusePath.reset()
            var started = false
            for (gp in segment) {
                projection.toPixels(gp, reusePoint)
                val px = reusePoint.x.toFloat()
                val py = reusePoint.y.toFloat()
                if (!started) {
                    reusePath.moveTo(px, py)
                    started = true
                } else {
                    reusePath.lineTo(px, py)
                }
            }
            if (started) {
                canvas.drawPath(reusePath, glowEdgePaint)
            }
        }
    }
}
