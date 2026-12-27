package com.walkonline.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.walkonline.app.data.AppThemeMode
import com.walkonline.app.data.UserSettings
import com.walkonline.app.geo.GpxCoordinateSystem
import com.walkonline.app.geo.TrackingProfile
import com.walkonline.app.ui.components.ActionPill
import com.walkonline.app.ui.components.AtlasCard
import com.walkonline.app.ui.components.EditorialHeader
import com.walkonline.app.ui.components.SegmentOption
import com.walkonline.app.ui.components.SegmentedPillBar
import com.walkonline.app.ui.components.SelectableOptionCard
import com.walkonline.app.ui.components.TintedIconBadge
import com.walkonline.app.ui.theme.WalkTheme

data class KeepAliveChecklist(
    val hasFineLocation: Boolean,
    val hasBackgroundLocation: Boolean,
    val hasNotifications: Boolean,
    val isIgnoringBatteryOptimizations: Boolean
)

@Composable
fun SettingsScreen(
    settings: UserSettings,
    checklist: KeepAliveChecklist,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectProfile: (TrackingProfile) -> Unit,
    onToggleAutoResume: (Boolean) -> Unit,
    onRequestForegroundPermissions: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onRequestIgnoreBatteryOptimizations: () -> Unit,
    onOpenOemAutoStartSettings: () -> Unit,
    onExportFullBackup: () -> Unit,
    onImportBackupOrGpx: () -> Unit,
    onImportGpxFiles: (GpxCoordinateSystem) -> Unit,
    onExportAllGpx: () -> Unit,
    onExportAllGeoJson: () -> Unit,
    onClearAllData: () -> Unit,
    installedVersion: String,
    isCheckingUpdate: Boolean,
    onCheckForUpdates: () -> Unit
) {
    val colors = WalkTheme.colors
    var showClearDialog by remember { mutableStateOf(false) }
    var gpxCoordinateSystem by rememberSaveable { mutableStateOf(GpxCoordinateSystem.WGS84) }

    val themeOptions = remember {
        listOf(
            SegmentOption(AppThemeMode.SYSTEM, AppThemeMode.SYSTEM.displayName, Icons.Default.BrightnessAuto),
            SegmentOption(AppThemeMode.LIGHT, AppThemeMode.LIGHT.displayName, Icons.Default.LightMode),
            SegmentOption(AppThemeMode.DARK, AppThemeMode.DARK.displayName, Icons.Default.DarkMode)
        )
    }

    val gpxOptions = remember {
        listOf(
            SegmentOption(GpxCoordinateSystem.WGS84, "WGS-84（标准）"),
            SegmentOption(GpxCoordinateSystem.GCJ02, "GCJ-02（火星）")
        )
    }

    val readyCount = listOf(
        checklist.hasFineLocation,
        checklist.hasBackgroundLocation,
        checklist.hasNotifications,
        checklist.isIgnoringBatteryOptimizations
    ).count { it }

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
            kicker = "PREFERENCES · 系统与外观",
            title = "设置与保活中心"
        )

        // Section 0: Appearance & Dark Mode
        SectionCard(
            title = "外观与暗黑模式",
            icon = Icons.Default.Palette,
            badgeTint = colors.replay,
            badgeBg = colors.replaySoft
        ) {
            SegmentedPillBar(
                options = themeOptions,
                selected = settings.themeMode,
                onSelect = onSelectThemeMode
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = settings.themeMode.description + "；深色模式下矢量地图底图也会同步切换为夜幕色调。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
        }

        // Section 1: Background Keep-Alive Health Check
        SectionCard(
            title = "后台常驻权限自检",
            icon = Icons.Default.Shield,
            badgeTint = if (readyCount == 4) colors.positive else colors.warning,
            badgeBg = if (readyCount == 4) colors.positiveSoft else colors.warningSoft,
            trailing = {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (readyCount == 4) colors.positiveSoft else colors.warningSoft
                ) {
                    Text(
                        text = if (readyCount == 4) "4/4 已就绪" else "$readyCount/4 已开启",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (readyCount == 4) colors.positive else colors.warning,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        ) {
            ChecklistRow(
                title = "精确 GPS 定位权限",
                subtitle = if (checklist.hasFineLocation) "已授权，可获取高精度卫星坐标" else "未授权，无法记录轨迹",
                ok = checklist.hasFineLocation,
                actionText = "去授权",
                onAction = onRequestForegroundPermissions
            )
            HorizontalDivider(color = colors.borderSubtle)
            ChecklistRow(
                title = "后台始终定位权限",
                subtitle = if (checklist.hasBackgroundLocation) "已设为「始终允许」，锁屏也能持续记录" else "建议在系统设置中改为「始终允许」",
                ok = checklist.hasBackgroundLocation,
                actionText = "去设置",
                onAction = onRequestBackgroundLocation
            )
            HorizontalDivider(color = colors.borderSubtle)
            ChecklistRow(
                title = "常驻通知栏权限",
                subtitle = if (checklist.hasNotifications) "已开启，前台服务可稳定保活" else "开启通知权限以防止后台服务被回收",
                ok = checklist.hasNotifications,
                actionText = "去开启",
                onAction = onRequestForegroundPermissions
            )
            HorizontalDivider(color = colors.borderSubtle)
            ChecklistRow(
                title = "忽略电池优化（防杀后台）",
                subtitle = if (checklist.isIgnoringBatteryOptimizations) "已加入白名单，息屏不断轨" else "建议加入系统省电白名单以实现全天后台运行",
                ok = checklist.isIgnoringBatteryOptimizations,
                actionText = "去加白",
                onAction = onRequestIgnoreBatteryOptimizations
            )
            HorizontalDivider(color = colors.borderSubtle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TintedIconBadge(
                    icon = Icons.Default.RocketLaunch,
                    tint = colors.accent,
                    background = colors.accentSoft,
                    size = 34.dp,
                    iconSize = 17.dp
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "系统自启动白名单",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "小米/华为/OPPO/vivo 等国产机型需允许自启动与后台运行",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
                Spacer(Modifier.width(8.dp))
                ActionPill(label = "去开启", onClick = onOpenOemAutoStartSettings)
            }
        }

        // Section 2: GPS Sampling Profile
        SectionCard(
            title = "GPS 采点频率与省电策略",
            icon = Icons.Default.Tune,
            badgeTint = colors.accent,
            badgeBg = colors.accentSoft
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TrackingProfile.entries.forEach { profile ->
                    SelectableOptionCard(
                        title = profile.displayName,
                        subtitle = profile.description,
                        selected = settings.trackingProfile == profile,
                        onClick = { onSelectProfile(profile) }
                    )
                }
            }
        }

        // Section 3: Auto-Resume
        SectionCard(
            title = "后台自启动与续录",
            icon = Icons.Default.PowerSettingsNew,
            badgeTint = colors.positive,
            badgeBg = colors.positiveSoft
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "开机 / 升级后自动后台启动",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "手机重启、APK 覆盖升级或被划掉后台后，自动恢复后台 GPS 轨迹记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = settings.autoResumeOnBoot,
                    onCheckedChange = onToggleAutoResume
                )
            }
        }

        // Section 4: Third-party GPX import
        SectionCard(
            title = "导入 GPX 轨迹",
            icon = Icons.Default.UploadFile,
            badgeTint = colors.accent,
            badgeBg = colors.accentSoft
        ) {
            Text(
                text = "把码表、手表或徒步 / 骑行 App（佳明、高驰、Strava、行者、两步路、六只脚等）导出的 .gpx 同步进开疆，可一次多选，自动去重。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
            Spacer(Modifier.height(12.dp))
            SegmentedPillBar(
                options = gpxOptions,
                selected = gpxCoordinateSystem,
                onSelect = { gpxCoordinateSystem = it }
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = gpxCoordinateSystem.description,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { onImportGpxFiles(gpxCoordinateSystem) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Text("选择 GPX 文件导入", fontWeight = FontWeight.Bold)
            }
        }

        // Section 5: Data Export, Backup & Migration
        SectionCard(
            title = "轨迹数据备份与迁移",
            icon = Icons.Default.Storage,
            badgeTint = colors.warning,
            badgeBg = colors.warningSoft
        ) {
            Text(
                text = "所有数据以标准 WGS-84 坐标保存在本地 SQLite 数据库。同签名升级自动保留数据；换机或重装可用完整 JSON 备份无损迁移。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onExportFullBackup,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("导出完整备份", fontWeight = FontWeight.Bold)
                }
                TonalSecondaryButton(
                    label = "导入/恢复数据",
                    onClick = onImportBackupOrGpx,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TonalSecondaryButton(
                    label = "导出全部 GPX",
                    onClick = onExportAllGpx,
                    modifier = Modifier.weight(1f)
                )
                TonalSecondaryButton(
                    label = "导出 GeoJSON",
                    onClick = onExportAllGeoJson,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { showClearDialog = true }) {
                    Text("清空全部本地轨迹", color = colors.danger, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Section 6: About & Updates
        SectionCard(
            title = "关于与更新",
            icon = Icons.Default.SystemUpdate,
            badgeTint = colors.accent,
            badgeBg = colors.accentSoft
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF0E7490), Color(0xFF06B6D4))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "疆",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "开疆 · WalkOnline",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.accentSoft
                        ) {
                            Text(
                                text = "v$installedVersion",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.accentOnSoft,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "启动时自动查询 GitHub 最新发布",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
                Spacer(Modifier.width(8.dp))
                ActionPill(
                    label = if (isCheckingUpdate) "检查中…" else "检查更新",
                    onClick = { if (!isCheckingUpdate) onCheckForUpdates() }
                )
            }
        }

        Spacer(
            Modifier
                .navigationBarsPadding()
                .height(92.dp)
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(24.dp),
            title = { Text("清空全部轨迹数据？", fontWeight = FontWeight.Bold) },
            text = { Text("此操作会删除本地所有历史行程和 GPS 坐标点，且无法撤销。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAllData()
                        showClearDialog = false
                    }
                ) { Text("确认清空", color = colors.danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("取消", color = colors.textMuted) }
            }
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    badgeTint: Color,
    badgeBg: Color,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = WalkTheme.colors
    AtlasCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TintedIconBadge(
                    icon = icon,
                    tint = badgeTint,
                    background = badgeBg,
                    size = 32.dp,
                    iconSize = 17.dp
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }
            if (trailing != null) {
                trailing()
            }
        }
        Spacer(Modifier.height(14.dp))
        content()
    }
}

@Composable
private fun TonalSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = WalkTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
        }
    }
}

@Composable
private fun ChecklistRow(
    title: String,
    subtitle: String,
    ok: Boolean,
    actionText: String,
    onAction: () -> Unit
) {
    val colors = WalkTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TintedIconBadge(
            icon = if (ok) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
            tint = if (ok) colors.positive else colors.warning,
            background = if (ok) colors.positiveSoft else colors.warningSoft,
            size = 34.dp,
            iconSize = 17.dp
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
        }
        if (!ok) {
            Spacer(Modifier.width(8.dp))
            ActionPill(
                label = actionText,
                onClick = onAction,
                containerColor = colors.warningSoft,
                contentColor = colors.warning
            )
        }
    }
}
