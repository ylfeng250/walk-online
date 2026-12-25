package com.walkonline.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.walkonline.app.data.MapRenderStyle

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

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { viewModel.selectTab(0) },
                    icon = { Icon(Icons.Default.Map, contentDescription = "地图") },
                    label = { Text("地图") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { viewModel.selectTab(1) },
                    icon = { Icon(Icons.Default.Explore, contentDescription = "版图") },
                    label = { Text("版图") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { viewModel.selectTab(2) },
                    icon = { Icon(Icons.Default.History, contentDescription = "足迹") },
                    label = { Text("足迹") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { viewModel.selectTab(3) },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "设置") },
                    label = { Text("设置") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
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
                    onConsumeFocusPlace = viewModel::clearFocusPlace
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
                    onExportSession = { session, asGeoJson ->
                        viewModel.exportSession(session, asGeoJson, onShareExportedFile)
                    },
                    onDeleteDate = viewModel::deleteByDate,
                    onDeleteSession = viewModel::deleteSession
                )
                else -> SettingsScreen(
                    settings = settings,
                    checklist = checklist,
                    onSelectProfile = viewModel::setTrackingProfile,
                    onToggleAutoResume = viewModel::setAutoResumeOnBoot,
                    onRequestForegroundPermissions = onRequestForegroundPermissions,
                    onRequestBackgroundLocation = onRequestBackgroundLocation,
                    onRequestIgnoreBatteryOptimizations = onRequestIgnoreBatteryOptimizations,
                    onOpenOemAutoStartSettings = onOpenOemAutoStartSettings,
                    onExportFullBackup = { viewModel.exportFullBackup(onShareExportedFile) },
                    onImportBackupOrGpx = onPickImportFile,
                    onExportAllGpx = { viewModel.exportAll(false, onShareExportedFile) },
                    onExportAllGeoJson = { viewModel.exportAll(true, onShareExportedFile) },
                    onClearAllData = viewModel::clearAllData
                )
            }
        }
    }
}
