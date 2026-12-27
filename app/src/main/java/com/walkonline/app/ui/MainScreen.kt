package com.walkonline.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.walkonline.app.data.MapRenderStyle
import com.walkonline.app.geo.GpxCoordinateSystem
import com.walkonline.app.ui.components.FloatingNavDock
import com.walkonline.app.ui.components.NavDockItem
import com.walkonline.app.ui.theme.WalkTheme
import com.walkonline.app.update.ReleaseInfo

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    checklist: KeepAliveChecklist,
    onRequestStartTracking: () -> Unit,
    onRequestForegroundPermissions: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onRequestIgnoreBatteryOptimizations: () -> Unit,
    onOpenOemAutoStartSettings: () -> Unit,
    onPickImportFile: () -> Unit,
    onPickGpxFiles: (GpxCoordinateSystem) -> Unit,
    onShareExportedFile: (ExportedFileResult) -> Unit
) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val liveState by viewModel.liveState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val mapFilter by viewModel.mapFilter.collectAsStateWithLifecycle()
    val displayedPoints by viewModel.displayedPoints.collectAsStateWithLifecycle()
    val dailySummaries by viewModel.dailySummaries.collectAsStateWithLifecycle()
    val allSessions by viewModel.allSessions.collectAsStateWithLifecycle()
    val latestRecordedPoint by viewModel.latestRecordedPoint.collectAsStateWithLifecycle()
    val places by viewModel.places.collectAsStateWithLifecycle()
    val lifeStats by viewModel.lifeStats.collectAsStateWithLifecycle()
    val focusPlace by viewModel.focusPlace.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val dailyPosterModel by viewModel.dailyPosterModel.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val colors = WalkTheme.colors

    val snackbarHostState = remember { SnackbarHostState() }
    val navItems = remember {
        listOf(
            NavDockItem("地图", Icons.Default.Map),
            NavDockItem("版图", Icons.Default.Explore),
            NavDockItem("足迹", Icons.Default.History),
            NavDockItem("设置", Icons.Default.Settings)
        )
    }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        when (selectedTab) {
            0 -> MapScreen(
                liveState = liveState,
                settings = settings,
                mapFilter = mapFilter,
                displayedPoints = displayedPoints,
                places = places,
                latestRecordedPoint = latestRecordedPoint,
                focusPlace = focusPlace,
                hasLocationPermission = checklist.hasFineLocation,
                onRequestStartTracking = onRequestStartTracking,
                onPauseTracking = viewModel::pauseTracking,
                onResumeTracking = viewModel::resumeTracking,
                onStopTracking = viewModel::stopTracking,
                onStepDate = viewModel::stepSelectedDate,
                onSelectToday = viewModel::selectToday,
                onSelectThisWeek = viewModel::selectThisWeek,
                onSelectThisMonth = viewModel::selectThisMonth,
                onSelectThisYear = viewModel::selectThisYear,
                onSelectAllFootprints = viewModel::selectAllFootprints,
                onSelectMapLayer = viewModel::setMapLayer,
                onSelectRenderStyle = viewModel::setMapRenderStyle,
                onToggleFollowLocation = viewModel::setFollowLocation,
                onRequestLocationPermission = onRequestForegroundPermissions,
                onShowMessage = viewModel::showToast,
                onAddManualPlace = viewModel::addManualPlace,
                onConsumeFocusPlace = viewModel::clearFocusPlace,
                onOpenDailyPoster = viewModel::openDailyPoster
            )
            1 -> LifeScreen(
                stats = lifeStats,
                places = places,
                onOpenFogMap = {
                    viewModel.setMapRenderStyle(MapRenderStyle.FOG_OF_WORLD)
                    viewModel.selectAllFootprints()
                },
                onDiscoverPlaces = viewModel::discoverPlacesNow,
                onPlaceClick = viewModel::focusPlaceOnMap,
                onUpdatePlace = viewModel::updatePlace,
                onDeletePlace = viewModel::deletePlace
            )
            2 -> HistoryScreen(
                dailySummaries = dailySummaries,
                allSessions = allSessions,
                onViewDateOnMap = viewModel::selectDateAndShowMap,
                onViewSessionOnMap = viewModel::selectSessionAndShowMap,
                onViewAllOnMap = viewModel::selectAllFootprints,
                onExportDate = { dateKey, asGeoJson ->
                    viewModel.exportDate(dateKey, asGeoJson, onShareExportedFile)
                },
                onShareDatePoster = viewModel::openDailyPoster,
                onExportSession = { session, asGeoJson ->
                    viewModel.exportSession(session, asGeoJson, onShareExportedFile)
                },
                onDeleteDate = viewModel::deleteByDate,
                onDeleteSession = viewModel::deleteSession
            )
            else -> SettingsScreen(
                settings = settings,
                checklist = checklist,
                onSelectThemeMode = viewModel::setThemeMode,
                onSelectProfile = viewModel::setTrackingProfile,
                onToggleAutoResume = viewModel::setAutoResumeOnBoot,
                onRequestForegroundPermissions = onRequestForegroundPermissions,
                onRequestBackgroundLocation = onRequestBackgroundLocation,
                onRequestIgnoreBatteryOptimizations = onRequestIgnoreBatteryOptimizations,
                onOpenOemAutoStartSettings = onOpenOemAutoStartSettings,
                onExportFullBackup = { viewModel.exportFullBackup(onShareExportedFile) },
                onImportBackupOrGpx = onPickImportFile,
                onImportGpxFiles = onPickGpxFiles,
                onExportAllGpx = { viewModel.exportAll(false, onShareExportedFile) },
                onExportAllGeoJson = { viewModel.exportAll(true, onShareExportedFile) },
                onClearAllData = viewModel::clearAllData,
                installedVersion = viewModel.installedVersion,
                isCheckingUpdate = isCheckingUpdate,
                onCheckForUpdates = { viewModel.checkForUpdates(manual = true) }
            )
        }

        // Floating Snackbar above the dock
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 92.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(16.dp),
                containerColor = if (colors.isDark) colors.surfaceElevated else colors.textPrimary,
                contentColor = if (colors.isDark) colors.textPrimary else colors.surface
            )
        }

        // Signature Floating Pill Navigation Dock
        FloatingNavDock(
            items = navItems,
            selectedIndex = selectedTab,
            onSelect = viewModel::selectTab,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    dailyPosterModel?.let { posterModel ->
        DailyTrackShareDialog(
            model = posterModel,
            mapLayer = settings.mapLayer,
            onDismiss = viewModel::dismissDailyPoster,
            onSaveToGallery = { bitmap, dateKey ->
                viewModel.savePosterToGallery(bitmap, dateKey)
            },
            onShareBitmap = { bitmap, dateKey ->
                viewModel.preparePosterShare(bitmap, dateKey, onShareExportedFile)
            }
        )
    }

    availableUpdate?.let { release ->
        UpdateDialog(
            release = release,
            installedVersion = viewModel.installedVersion,
            onUpdate = {
                runCatching { uriHandler.openUri(release.downloadUrl) }
                    .onFailure { viewModel.showToast("无法打开浏览器，请手动访问 ${release.pageUrl}") }
                viewModel.dismissUpdate()
            },
            onLater = viewModel::dismissUpdate,
            onSkip = viewModel::skipUpdate
        )
    }
}

@Composable
private fun UpdateDialog(
    release: ReleaseInfo,
    installedVersion: String,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onSkip: () -> Unit
) {
    val colors = WalkTheme.colors
    AlertDialog(
        onDismissRequest = onLater,
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "发现新版本 ${release.tagName}",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "当前版本 v$installedVersion。点「立即更新」会用浏览器下载新安装包，下载完成后点开即可覆盖安装，历史轨迹会保留。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
                if (release.notes.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = release.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onUpdate) {
                Text("立即更新", color = colors.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onSkip) { Text("跳过此版本", color = colors.textMuted) }
                TextButton(onClick = onLater) { Text("稍后", color = colors.textSecondary) }
            }
        }
    )
}
