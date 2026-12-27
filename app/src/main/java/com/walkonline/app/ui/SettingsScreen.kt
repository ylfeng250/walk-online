package com.walkonline.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.walkonline.app.data.UserSettings
import com.walkonline.app.geo.GpxCoordinateSystem
import com.walkonline.app.geo.TrackingProfile
import com.walkonline.app.ui.theme.BrandAmber
import com.walkonline.app.ui.theme.BrandDark
import com.walkonline.app.ui.theme.BrandGreen
import com.walkonline.app.ui.theme.BrandRed
import com.walkonline.app.ui.theme.BrandTeal
import com.walkonline.app.ui.theme.SurfaceLight
import com.walkonline.app.ui.theme.TextMuted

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
    var showClearDialog by remember { mutableStateOf(false) }
    var gpxCoordinateSystem by rememberSaveable { mutableStateOf(GpxCoordinateSystem.WGS84) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceLight)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "记录与后台保活设置",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = BrandDark
        )

        // Section 1: Background Keep-Alive Health Check
        SectionCard(title = "后台常驻权限自检") {
            ChecklistRow(
                title = "精确 GPS 定位权限",
                subtitle = if (checklist.hasFineLocation) "已授权，可获取高精度卫星坐标" else "未授权，无法记录轨迹",
                ok = checklist.hasFineLocation,
                actionText = "去授权",
                onAction = onRequestForegroundPermissions
            )
            HorizontalDivider(color = Color(0xFFF1F5F9))
            ChecklistRow(
                title = "后台始终定位权限",
                subtitle = if (checklist.hasBackgroundLocation) "已设为「始终允许」，锁屏也能持续记录" else "建议在系统设置中改为「始终允许」",
                ok = checklist.hasBackgroundLocation,
                actionText = "去设置",
                onAction = onRequestBackgroundLocation
            )
            HorizontalDivider(color = Color(0xFFF1F5F9))
            ChecklistRow(
                title = "常驻通知栏权限",
                subtitle = if (checklist.hasNotifications) "已开启，前台服务可稳定保活" else "开启通知权限以防止后台服务被回收",
                ok = checklist.hasNotifications,
                actionText = "去开启",
                onAction = onRequestForegroundPermissions
            )
            HorizontalDivider(color = Color(0xFFF1F5F9))
            ChecklistRow(
                title = "忽略电池优化（防杀后台）",
                subtitle = if (checklist.isIgnoringBatteryOptimizations) "已加入白名单，息屏不断轨" else "建议加入系统省电白名单以实现全天后台运行",
                ok = checklist.isIgnoringBatteryOptimizations,
                actionText = "去加白",
                onAction = onRequestIgnoreBatteryOptimizations
            )
            HorizontalDivider(color = Color(0xFFF1F5F9))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.RocketLaunch,
                    contentDescription = null,
                    tint = BrandTeal,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "系统自启动白名单（国产手机必开）",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = BrandDark
                    )
                    Text(
                        text = "小米/华为/OPPO/vivo 等机型需在系统设置中开启“允许自启动/后台运行”",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                TextButton(onClick = onOpenOemAutoStartSettings) {
                    Text("去开启", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Section 2: GPS Sampling Profile
        SectionCard(title = "GPS 采点频率与省电策略") {
            TrackingProfile.entries.forEachIndexed { index, profile ->
                if (index > 0) HorizontalDivider(color = Color(0xFFF1F5F9))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectProfile(profile) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.trackingProfile == profile,
                        onClick = { onSelectProfile(profile) }
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = BrandDark
                        )
                        Text(
                            text = profile.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }

        // Section 3: Auto-Resume
        SectionCard(title = "后台自启动与续录") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "开机 / 升级后自动后台启动",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = BrandDark
                    )
                    Text(
                        text = "手机重启、APK 覆盖升级或被划掉后台后，自动恢复后台 GPS 轨迹记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                Switch(
                    checked = settings.autoResumeOnBoot,
                    onCheckedChange = onToggleAutoResume
                )
            }
        }

        // Section 4: Third-party GPX import
        SectionCard(title = "导入 GPX 轨迹") {
            Text(
                text = "把码表、手表或徒步 / 骑行 App（佳明、高驰、Strava、行者、两步路、六只脚等）导出的 .gpx 同步进开疆，可一次多选。轨迹按原始记录时间归入对应日期，重复导入的同一段会自动跳过。",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            Spacer(Modifier.height(8.dp))
            GpxCoordinateSystem.entries.forEach { system ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { gpxCoordinateSystem = system }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = gpxCoordinateSystem == system,
                        onClick = { gpxCoordinateSystem = system }
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = system.displayName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = BrandDark
                        )
                        Text(
                            text = system.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onImportGpxFiles(gpxCoordinateSystem) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandTeal)
            ) {
                Text("选择 GPX 文件导入")
            }
        }

        // Section 5: Data Export, Backup & Migration
        SectionCard(title = "轨迹数据备份、导出与迁移") {
            Text(
                text = "所有数据以标准 WGS-84 坐标保存在本地 SQLite 数据库（walk_online.db）。同签名 APK 覆盖升级会自动保留全部历史数据；换机或重装可使用完整 JSON 备份无损迁移。",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onExportFullBackup,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandTeal)
                ) {
                    Text("导出完整备份")
                }
                OutlinedButton(
                    onClick = onImportBackupOrGpx,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("导入/恢复数据")
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onExportAllGpx,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("导出全部 GPX")
                }
                OutlinedButton(
                    onClick = onExportAllGeoJson,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("导出 GeoJSON")
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = { showClearDialog = true },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("清空全部本地轨迹", color = BrandRed)
            }
        }

        // Section 6: About & Updates
        SectionCard(title = "关于与更新") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "当前版本 v$installedVersion",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = BrandDark
                    )
                    Text(
                        text = "每次打开 App 会自动检查 GitHub 上的最新发布，有新版本时弹窗提示",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                OutlinedButton(
                    onClick = onCheckForUpdates,
                    enabled = !isCheckingUpdate,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (isCheckingUpdate) "检查中…" else "检查更新")
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("清空全部轨迹数据？") },
            text = { Text("此操作会删除本地所有历史行程和 GPS 坐标点，且无法撤销。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAllData()
                        showClearDialog = false
                    }
                ) { Text("确认清空", color = BrandRed) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = BrandTeal
            )
            Spacer(Modifier.height(10.dp))
            content()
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
            contentDescription = null,
            tint = if (ok) BrandGreen else BrandAmber,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = BrandDark
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
        if (!ok) {
            TextButton(onClick = onAction) {
                Text(actionText, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
