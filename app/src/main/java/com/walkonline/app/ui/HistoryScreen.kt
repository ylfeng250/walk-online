package com.walkonline.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.walkonline.app.data.DailySummary
import com.walkonline.app.data.TrackSessionEntity
import com.walkonline.app.service.LocationTrackingService
import com.walkonline.app.ui.theme.BrandDark
import com.walkonline.app.ui.theme.BrandGreen
import com.walkonline.app.ui.theme.BrandRed
import com.walkonline.app.ui.theme.BrandTeal
import com.walkonline.app.ui.theme.SurfaceLight
import com.walkonline.app.ui.theme.TextMuted
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HistoryScreen(
    dailySummaries: List<DailySummary>,
    allSessions: List<TrackSessionEntity>,
    onViewDateOnMap: (String) -> Unit,
    onViewSessionOnMap: (TrackSessionEntity) -> Unit,
    onViewAllOnMap: () -> Unit,
    onExportDate: (String, Boolean) -> Unit,
    onShareDatePoster: (String) -> Unit,
    onExportSession: (TrackSessionEntity, Boolean) -> Unit,
    onDeleteDate: (String) -> Unit,
    onDeleteSession: (Long) -> Unit
) {
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Daily, 1 = Sessions
    var pendingDeleteDate by remember { mutableStateOf<String?>(null) }
    var pendingDeleteSession by remember { mutableStateOf<TrackSessionEntity?>(null) }

    val totalDistanceKm = dailySummaries.sumOf { it.totalDistanceMeters } / 1000.0
    val totalPoints = dailySummaries.sumOf { it.totalPoints }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceLight)
            .statusBarsPadding()
    ) {
        // Header & Overview Banner
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "足迹历史",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = BrandDark
                )
                TextButton(onClick = onViewAllOnMap) {
                    Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("地图查看全部")
                }
            }

            Spacer(Modifier.height(8.dp))

            // Cumulative Summary Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = BrandTeal,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    SummaryStat("${dailySummaries.size}", "记录天数")
                    SummaryStat(String.format(Locale.US, "%.2f", totalDistanceKm), "累计里程(km)")
                    SummaryStat("$totalPoints", "GPS 轨迹点")
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = modeTab == 0,
                    onClick = { modeTab = 0 },
                    label = { Text("按日期汇总 (${dailySummaries.size})") },
                    leadingIcon = { Icon(Icons.Default.CalendarMonth, null, Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = modeTab == 1,
                    onClick = { modeTab = 1 },
                    label = { Text("单次行程 (${allSessions.size})") },
                    leadingIcon = { Icon(Icons.Default.Route, null, Modifier.size(16.dp)) }
                )
            }
        }

        if (dailySummaries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.Map,
                        contentDescription = null,
                        tint = Color.LightGray,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "还没有轨迹记录",
                        style = MaterialTheme.typography.titleMedium,
                        color = BrandDark
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "去「地图」页开启后台 GPS 记录，你的日常移动路线就会自动沉淀在这里。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (modeTab == 0) {
                    items(dailySummaries, key = { it.dateKey }) { summary ->
                        DailySummaryCard(
                            summary = summary,
                            onClick = { onViewDateOnMap(summary.dateKey) },
                            onSharePoster = { onShareDatePoster(summary.dateKey) },
                            onExportGpx = { onExportDate(summary.dateKey, false) },
                            onDelete = { pendingDeleteDate = summary.dateKey }
                        )
                    }
                } else {
                    items(allSessions, key = { it.id }) { session ->
                        SessionCard(
                            session = session,
                            onClick = { onViewSessionOnMap(session) },
                            onExportGpx = { onExportSession(session, false) },
                            onDelete = { pendingDeleteSession = session }
                        )
                    }
                }
            }
        }
    }

    pendingDeleteDate?.let { dateKey ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDate = null },
            title = { Text("删除 $dateKey 的轨迹？") },
            text = { Text("该日期下的所有行程与 GPS 坐标点将被永久删除，无法恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteDate(dateKey)
                        pendingDeleteDate = null
                    }
                ) { Text("确认删除", color = BrandRed) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDate = null }) { Text("取消") }
            }
        )
    }

    pendingDeleteSession?.let { session ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSession = null },
            title = { Text("删除行程「${session.title}」？") },
            text = { Text("该行程记录的所有 GPS 点将被永久删除。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSession(session.id)
                        pendingDeleteSession = null
                    }
                ) { Text("确认删除", color = BrandRed) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSession = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SummaryStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = Color.White
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f)
        )
    }
}

@Composable
private fun DailySummaryCard(
    summary: DailySummary,
    onClick: () -> Unit,
    onSharePoster: () -> Unit,
    onExportGpx: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = summary.dateKey,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrandDark
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${summary.sessionCount} 段行程",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrandTeal
                    )
                }
                Spacer(Modifier.height(4.dp))
                val km = String.format(Locale.US, "%.2f km", summary.totalDistanceMeters / 1000.0)
                val dur = LocationTrackingService.formatDurationShort(summary.totalDurationMs)
                Text(
                    text = "里程 $km  ·  时长 $dur  ·  ${summary.totalPoints} 点",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }

            IconButton(onClick = onSharePoster) {
                Icon(Icons.Default.Image, contentDescription = "生成分享图", tint = BrandTeal)
            }
            IconButton(onClick = onExportGpx) {
                Icon(Icons.Default.Share, contentDescription = "导出 GPX", tint = TextMuted)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "删除", tint = TextMuted)
            }
        }
    }
}

@Composable
private fun SessionCard(
    session: TrackSessionEntity,
    onClick: () -> Unit,
    onExportGpx: () -> Unit,
    onDelete: () -> Unit
) {
    val timeFormatter = remember {
        DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())
    }
    val startText = timeFormatter.format(Instant.ofEpochMilli(session.startTime))
    val endText = session.endTime?.let { timeFormatter.format(Instant.ofEpochMilli(it)) } ?: "进行中"

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = session.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandDark
                    )
                    if (session.isActive) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (session.isPaused) "已暂停" else "记录中",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandGreen
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                val km = String.format(Locale.US, "%.2f km", session.totalDistanceMeters / 1000.0)
                val dur = LocationTrackingService.formatDurationShort(session.activeDurationMs)
                Text(
                    text = "$startText - $endText  ·  $km  ·  $dur  ·  ${session.pointCount} 点",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }

            IconButton(onClick = onExportGpx) {
                Icon(Icons.Default.Share, contentDescription = "导出 GPX", tint = BrandTeal)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "删除", tint = TextMuted)
            }
        }
    }
}
