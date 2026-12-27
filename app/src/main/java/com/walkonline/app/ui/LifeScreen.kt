package com.walkonline.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walkonline.app.data.PlaceEntity
import com.walkonline.app.geo.LifeStats
import com.walkonline.app.geo.SpeedBand
import com.walkonline.app.service.LocationTrackingService
import com.walkonline.app.ui.components.ActionPill
import com.walkonline.app.ui.components.AtlasCard
import com.walkonline.app.ui.components.EditorialHeader
import com.walkonline.app.ui.components.TintedIconBadge
import com.walkonline.app.ui.theme.WalkTheme
import java.util.Locale

@Composable
fun LifeScreen(
    stats: LifeStats,
    places: List<PlaceEntity>,
    onOpenFogMap: () -> Unit,
    onDiscoverPlaces: () -> Unit,
    onPlaceClick: (PlaceEntity) -> Unit,
    onUpdatePlace: (PlaceEntity) -> Unit,
    onDeletePlace: (Long) -> Unit
) {
    val colors = WalkTheme.colors
    var editingPlace by remember { mutableStateOf<PlaceEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        EditorialHeader(
            kicker = "ATLAS · 个人征程",
            title = "我的开疆版图",
            action = {
                ActionPill(
                    label = "迷雾开疆图",
                    icon = Icons.Default.AutoAwesome,
                    onClick = onOpenFogMap
                )
            }
        )

        // Hero Atlas Card with subtle cartographic grid texture
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(colors.heroStart, colors.heroMid, colors.heroEnd)
                    )
                )
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val gridColor = Color.White.copy(alpha = 0.06f)
                val step = 42.dp.toPx()
                var x = step
                while (x < size.width) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += step
                }
                var y = step
                while (y < size.height) {
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += step
                }
                drawCircle(
                    color = Color(0xFF38BDF8).copy(alpha = 0.14f),
                    radius = size.width * 0.45f,
                    center = Offset(size.width * 0.88f, size.height * 0.18f)
                )
            }

            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Public,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "累计开拓与征程",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White.copy(alpha = 0.92f)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = String.format(Locale.US, "%.2f", stats.totalDistanceMeters / 1000.0),
                                fontSize = 36.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.8).sp,
                                color = Color.White
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "km",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFF7DD3FC),
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = String.format(
                                Locale.US,
                                "已环绕地球赤道 %.4f%%",
                                stats.earthEquatorPercent
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFBAE6FD)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.2f km²", stats.exploredAreaKm2),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF34D399)
                            )
                            Text(
                                text = "已开拓版图",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            }
        }

        // 4 Key Stats Grid with tinted squircle icons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatTile(
                icon = Icons.Default.CalendarMonth,
                tint = colors.accent,
                badgeBg = colors.accentSoft,
                label = "记录天数",
                value = "${stats.totalDays} 天",
                modifier = Modifier.weight(1f)
            )
            StatTile(
                icon = Icons.Default.Route,
                tint = colors.positive,
                badgeBg = colors.positiveSoft,
                label = "出行段数",
                value = "${stats.totalSessions} 段",
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatTile(
                icon = Icons.Default.Timeline,
                tint = colors.replay,
                badgeBg = colors.replaySoft,
                label = "GPS 轨迹点",
                value = "${stats.totalPoints} 个",
                modifier = Modifier.weight(1f)
            )
            StatTile(
                icon = Icons.Default.Schedule,
                tint = colors.warning,
                badgeBg = colors.warningSoft,
                label = "累计时长",
                value = LocationTrackingService.formatDurationShort(stats.totalDurationMs),
                modifier = Modifier.weight(1f)
            )
        }

        // Speed Band Breakdown Card
        AtlasCard {
            Text(
                text = "速度区间分布",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            Spacer(Modifier.height(12.dp))

            val totalBandDist = stats.distanceBySpeedBand.values.sum().coerceAtLeast(1.0)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.surfaceElevated),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                SpeedBand.entries.forEach { band ->
                    val fraction = ((stats.distanceBySpeedBand[band] ?: 0.0) / totalBandDist).toFloat()
                    if (fraction > 0.01f) {
                        Box(
                            modifier = Modifier
                                .weight(fraction)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(band.colorHex))
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            SpeedBand.entries.forEachIndexed { idx, band ->
                if (idx > 0) {
                    HorizontalDivider(color = colors.borderSubtle, modifier = Modifier.padding(vertical = 6.dp))
                }
                val meters = stats.distanceBySpeedBand[band] ?: 0.0
                val pct = if (stats.totalDistanceMeters > 0) (meters / totalBandDist) * 100.0 else 0.0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(band.colorHex))
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            text = band.displayName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = colors.textPrimary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = String.format(Locale.US, "%.2f km", meters / 1000.0),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.surfaceElevated
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.0f%%", pct),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        // Monthly Distance Bar Chart
        if (stats.monthlyDistancesKm.isNotEmpty()) {
            AtlasCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "月度足迹里程",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "单位 · km",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
                Spacer(Modifier.height(14.dp))
                val maxKm = stats.monthlyDistancesKm.maxOf { it.second }.coerceAtLeast(0.1)
                val gridStrokeColor = colors.borderSubtle
                val barTopColor = colors.accent
                val barBottomColor = colors.accentStrong.copy(alpha = 0.65f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                ) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    listOf(0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                        val y = size.height * frac
                        drawLine(
                            color = gridStrokeColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 2f,
                            pathEffect = if (frac < 1f) dash else null
                        )
                    }

                    val barCount = stats.monthlyDistancesKm.size
                    val slotWidth = size.width / barCount
                    val barWidth = (slotWidth * 0.44f).coerceAtMost(64f)
                    stats.monthlyDistancesKm.forEachIndexed { idx, (_, km) ->
                        val ratio = (km / maxKm).toFloat().coerceIn(0.08f, 1f)
                        val barH = (size.height - 6f) * ratio
                        val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                        val top = size.height - barH
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(barTopColor, barBottomColor),
                                startY = top,
                                endY = size.height
                            ),
                            topLeft = Offset(left, top),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(14f, 14f)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    stats.monthlyDistancesKm.forEach { (month, km) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = String.format(Locale.US, "%.1f", km),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = month.takeLast(5),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }
        }

        // My Places Card
        AtlasCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "我去过的地方 (${places.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                ActionPill(
                    label = "识别停留点",
                    onClick = onDiscoverPlaces
                )
            }
            Spacer(Modifier.height(10.dp))

            if (places.isEmpty()) {
                Text(
                    text = "暂无已标记地点。你可以在「地图」页点右侧粉色图钉一键打卡当前位置，或点上方按钮自动识别停留超过 8 分钟的常去地点。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            } else {
                places.forEachIndexed { idx, place ->
                    if (idx > 0) HorizontalDivider(color = colors.borderSubtle)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlaceClick(place) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TintedIconBadge(
                            icon = Icons.Default.LocationOn,
                            tint = colors.pin,
                            background = colors.pinSoft,
                            size = 38.dp,
                            iconSize = 19.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = place.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                                Spacer(Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = colors.pinSoft
                                ) {
                                    Text(
                                        text = place.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.pin,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            val stayMin = place.totalStayMs / 60_000L
                            val subtitle = buildString {
                                append("到访 ${place.visitCount} 次")
                                if (stayMin > 0) append(" · 停留 $stayMin 分钟")
                                if (place.note.isNotBlank()) append(" · ${place.note}")
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                        }
                        IconButton(onClick = { editingPlace = place }) {
                            Icon(Icons.Default.Edit, contentDescription = "编辑", tint = colors.accent, modifier = Modifier.size(19.dp))
                        }
                        IconButton(onClick = { onDeletePlace(place.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "删除", tint = colors.textMuted, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }

        Spacer(
            Modifier
                .navigationBarsPadding()
                .height(92.dp)
        )
    }

    editingPlace?.let { place ->
        var newName by remember(place.id) { mutableStateOf(place.name) }
        var newNote by remember(place.id) { mutableStateOf(place.note) }
        AlertDialog(
            onDismissRequest = { editingPlace = null },
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(24.dp),
            title = { Text("编辑地点信息", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("地点名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newNote,
                        onValueChange = { newNote = it },
                        label = { Text("备注") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newName.isNotBlank()) {
                        onUpdatePlace(place.copy(name = newName.trim(), note = newNote.trim()))
                    }
                    editingPlace = null
                }) { Text("保存", color = colors.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { editingPlace = null }) { Text("取消", color = colors.textMuted) }
            }
        )
    }
}

@Composable
private fun StatTile(
    icon: ImageVector,
    tint: Color,
    badgeBg: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = WalkTheme.colors
    AtlasCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        contentPadding = 14.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TintedIconBadge(
                icon = icon,
                tint = tint,
                background = badgeBg,
                size = 36.dp,
                iconSize = 18.dp
            )
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }
    }
}
