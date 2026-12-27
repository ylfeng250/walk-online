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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walkonline.app.data.DailySummary
import com.walkonline.app.data.TrackSessionEntity
import com.walkonline.app.service.LocationTrackingService
import com.walkonline.app.ui.components.ActionPill
import com.walkonline.app.ui.components.AtlasCard
import com.walkonline.app.ui.components.EditorialHeader
import com.walkonline.app.ui.components.SegmentOption
import com.walkonline.app.ui.components.SegmentedPillBar
import com.walkonline.app.ui.components.TintedIconBadge
import com.walkonline.app.ui.theme.WalkTheme
import java.time.Instant
import java.time.LocalDate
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
    val colors = WalkTheme.colors
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Daily, 1 = Sessions
    var pendingDeleteDate by remember { mutableStateOf<String?>(null) }
    var pendingDeleteSession by remember { mutableStateOf<TrackSessionEntity?>(null) }

    val totalDistanceKm = dailySummaries.sumOf { it.totalDistanceMeters } / 1000.0
    val totalPoints = dailySummaries.sumOf { it.totalPoints }

    val modeOptions = remember(dailySummaries.size, allSessions.size) {
        listOf(
            SegmentOption(0, "按日期 (${dailySummaries.size})", Icons.Default.CalendarMonth),
            SegmentOption(1, "单次行程 (${allSessions.size})", Icons.Default.Route)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EditorialHeader(
                kicker = "CHRONICLE · 行程档案",
                title = "足迹历史",
                action = {
                    ActionPill(
                        label = "地图全览",
                        icon = Icons.Default.Public,
                        onClick = onViewAllOnMap
                    )
                }
            )

            // Cumulative Gradient Overview Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(colors.heroStart, colors.heroMid, colors.heroEnd)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SummaryStat("${dailySummaries.size}", "记录天数")
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(Color.White.copy(alpha = 0.16f))
                    )
                    SummaryStat(String.format(Locale.US, "%.2f", totalDistanceKm), "累计里程(km)")
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(Color.White.copy(alpha = 0.16f))
                    )
                    SummaryStat("$totalPoints", "GPS 轨迹点")
                }
            }

            SegmentedPillBar(
                options = modeOptions,
                selected = modeTab,
                onSelect = { modeTab = it }
            )
        }

        if (dailySummaries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp, vertical = 48.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TintedIconBadge(
                        icon = Icons.Default.Map,
                        tint = colors.accent,
                        background = colors.accentSoft,
                        size = 64.dp,
                        iconSize = 30.dp
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "还没有轨迹记录",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "去「地图」页开启后台 GPS 记录，你的日常移动路线就会自动沉淀在这里。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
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
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除 $dateKey 的轨迹？", fontWeight = FontWeight.Bold) },
            text = { Text("该日期下的所有行程与 GPS 坐标点将被永久删除，无法恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteDate(dateKey)
                        pendingDeleteDate = null
                    }
                ) { Text("确认删除", color = colors.danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDate = null }) { Text("取消", color = colors.textMuted) }
            }
        )
    }

    pendingDeleteSession?.let { session ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSession = null },
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除行程「${session.title}」？", fontWeight = FontWeight.Bold) },
            text = { Text("该行程记录的所有 GPS 点将被永久删除。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSession(session.id)
                        pendingDeleteSession = null
                    }
                ) { Text("确认删除", color = colors.danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSession = null }) { Text("取消", color = colors.textMuted) }
            }
        )
    }
}

@Composable
private fun SummaryStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = Color.White
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFBAE6FD)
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
    val colors = WalkTheme.colors
    val parsedDate = remember(summary.dateKey) {
        runCatching { LocalDate.parse(summary.dateKey) }.getOrNull()
    }
    val dayStr = parsedDate?.let { String.format(Locale.US, "%02d", it.dayOfMonth) } ?: "--"
    val monthStr = parsedDate?.let { "${it.monthValue}月" } ?: ""

    AtlasCard(
        cornerRadius = 20.dp,
        contentPadding = 14.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Editorial Calendar Badge
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.accentSoft,
                modifier = Modifier.size(48.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = dayStr,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.accentOnSoft,
                        lineHeight = 20.sp
                    )
                    Text(
                        text = monthStr,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = colors.accentOnSoft.copy(alpha = 0.85f)
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = summary.dateKey,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.width(7.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.surfaceElevated
                    ) {
                        Text(
                            text = "${summary.sessionCount} 段",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                val km = String.format(Locale.US, "%.2f km", summary.totalDistanceMeters / 1000.0)
                val dur = LocationTrackingService.formatDurationShort(summary.totalDurationMs)
                Text(
                    text = "$km · $dur · ${summary.totalPoints} 点",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CircleActionIcon(
                    icon = Icons.Default.Image,
                    contentDescription = "生成分享图",
                    tint = colors.accentOnSoft,
                    bg = colors.accentSoft,
                    onClick = onSharePoster
                )
                CircleActionIcon(
                    icon = Icons.Default.Share,
                    contentDescription = "导出 GPX",
                    tint = colors.textSecondary,
                    bg = colors.surfaceElevated,
                    onClick = onExportGpx
                )
                CircleActionIcon(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = "删除",
                    tint = colors.textMuted,
                    bg = Color.Transparent,
                    onClick = onDelete
                )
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
    val colors = WalkTheme.colors
    val timeFormatter = remember {
        DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())
    }
    val startText = timeFormatter.format(Instant.ofEpochMilli(session.startTime))
    val endText = session.endTime?.let { timeFormatter.format(Instant.ofEpochMilli(it)) } ?: "进行中"

    AtlasCard(
        cornerRadius = 20.dp,
        contentPadding = 14.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TintedIconBadge(
                icon = Icons.Default.Route,
                tint = if (session.isActive) colors.positive else colors.accent,
                background = if (session.isActive) colors.positiveSoft else colors.accentSoft,
                size = 42.dp,
                iconSize = 20.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = session.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (session.isActive) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (session.isPaused) colors.warningSoft else colors.positiveSoft
                        ) {
                            Text(
                                text = if (session.isPaused) "已暂停" else "记录中",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (session.isPaused) colors.warning else colors.positive,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                val km = String.format(Locale.US, "%.2f km", session.totalDistanceMeters / 1000.0)
                val dur = LocationTrackingService.formatDurationShort(session.activeDurationMs)
                Text(
                    text = "$startText–$endText · $km · $dur · ${session.pointCount} 点",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CircleActionIcon(
                    icon = Icons.Default.Share,
                    contentDescription = "导出 GPX",
                    tint = colors.accentOnSoft,
                    bg = colors.accentSoft,
                    onClick = onExportGpx
                )
                CircleActionIcon(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = "删除",
                    tint = colors.textMuted,
                    bg = Color.Transparent,
                    onClick = onDelete
                )
            }
        }
    }
}

@Composable
private fun CircleActionIcon(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}
