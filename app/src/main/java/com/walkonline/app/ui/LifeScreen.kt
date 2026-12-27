package com.walkonline.app.ui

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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walkonline.app.data.PlaceEntity
import com.walkonline.app.geo.LifeStats
import com.walkonline.app.geo.SpeedBand
import com.walkonline.app.service.LocationTrackingService
import com.walkonline.app.ui.theme.BrandDark
import com.walkonline.app.ui.theme.BrandTeal
import com.walkonline.app.ui.theme.SurfaceLight
import com.walkonline.app.ui.theme.TextMuted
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
    var editingPlace by remember { mutableStateOf<PlaceEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceLight)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "我的开疆版图",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = BrandDark
            )
            TextButton(onClick = onOpenFogMap) {
                Icon(Icons.Default.AutoAwesome, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("迷雾开疆图")
            }
        }

        // Hero Footprint Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF0F172A), Color(0xFF0E7490), Color(0xFF0891B2))
                    )
                )
                .padding(20.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Public,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "累计开拓与征程",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = String.format(Locale.US, "%.2f", stats.totalDistanceMeters / 1000.0),
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "km",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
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

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = String.format(Locale.US, "%.2f km²", stats.exploredAreaKm2),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF34D399)
                        )
                        Text(
                            text = "已开拓版图面积",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }
                }
            }
        }

        // 4 Key Stats Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatTile("记录天数", "${stats.totalDays} 天", Modifier.weight(1f))
            StatTile("出行段数", "${stats.totalSessions} 段", Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatTile("GPS 轨迹点", "${stats.totalPoints} 个", Modifier.weight(1f))
            StatTile(
                "累计时长",
                LocationTrackingService.formatDurationShort(stats.totalDurationMs),
                Modifier.weight(1f)
            )
        }

        // Speed Band Breakdown Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "速度区间分布",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = BrandTeal
                )
                Spacer(Modifier.height(10.dp))

                val totalBandDist = stats.distanceBySpeedBand.values.sum().coerceAtLeast(1.0)
                // Stacked horizontal progress bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFF1F5F9))
                ) {
                    SpeedBand.entries.forEach { band ->
                        val fraction = ((stats.distanceBySpeedBand[band] ?: 0.0) / totalBandDist).toFloat()
                        if (fraction > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .weight(fraction)
                                    .fillMaxHeight()
                                    .background(Color(band.colorHex))
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                SpeedBand.entries.forEach { band ->
                    val meters = stats.distanceBySpeedBand[band] ?: 0.0
                    val pct = if (stats.totalDistanceMeters > 0) (meters / totalBandDist) * 100.0 else 0.0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(band.colorHex))
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(band.displayName, style = MaterialTheme.typography.bodyMedium, color = BrandDark)
                        }
                        Text(
                            text = String.format(Locale.US, "%.2f km (%.0f%%)", meters / 1000.0, pct),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }

        // Monthly Distance Bar Chart
        if (stats.monthlyDistancesKm.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "月度足迹里程 (km)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandTeal
                    )
                    Spacer(Modifier.height(12.dp))
                    val maxKm = stats.monthlyDistancesKm.maxOf { it.second }.coerceAtLeast(0.1)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(90.dp)
                    ) {
                        val barCount = stats.monthlyDistancesKm.size
                        val slotWidth = size.width / barCount
                        val barWidth = (slotWidth * 0.48f).coerceAtMost(72f)
                        stats.monthlyDistancesKm.forEachIndexed { idx, (_, km) ->
                            val ratio = (km / maxKm).toFloat().coerceIn(0.08f, 1f)
                            val barH = size.height * ratio
                            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                            drawRoundRect(
                                color = Color(0xFF0E7490),
                                topLeft = Offset(left, size.height - barH),
                                size = Size(barWidth, barH),
                                cornerRadius = CornerRadius(12f, 12f)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        stats.monthlyDistancesKm.forEach { (month, km) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = String.format(Locale.US, "%.1f", km),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = BrandDark
                                )
                                Text(
                                    text = month.takeLast(5),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        // My Places (我去过的地方 / 停留地点 + 手动打卡)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "我去过的地方 (${places.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandTeal
                    )
                    FilledTonalButton(onClick = onDiscoverPlaces) {
                        Text("自动识别停留点", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Spacer(Modifier.height(8.dp))

                if (places.isEmpty()) {
                    Text(
                        text = "暂无已标记地点。你可以在「地图」页点右侧粉色图钉一键打卡当前位置，或点上方按钮自动识别停留超过 8 分钟的常去地点。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
                    places.forEach { place ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlaceClick(place) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = Color(0xFFEC4899),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = place.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = BrandDark
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFDF2F8)
                                    ) {
                                        Text(
                                            text = place.category,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFDB2777),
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
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                            IconButton(onClick = { editingPlace = place }) {
                                Icon(Icons.Default.Edit, contentDescription = "编辑", tint = BrandTeal)
                            }
                            IconButton(onClick = { onDeletePlace(place.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "删除", tint = TextMuted)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }

    editingPlace?.let { place ->
        var newName by remember(place.id) { mutableStateOf(place.name) }
        var newNote by remember(place.id) { mutableStateOf(place.note) }
        AlertDialog(
            onDismissRequest = { editingPlace = null },
            title = { Text("编辑地点信息") },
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
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingPlace = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = BrandDark
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}
