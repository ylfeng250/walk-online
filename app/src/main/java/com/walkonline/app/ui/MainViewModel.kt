package com.walkonline.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.walkonline.app.BuildConfig
import com.walkonline.app.WalkOnlineApp
import com.walkonline.app.data.AppThemeMode
import com.walkonline.app.data.DailySummary
import com.walkonline.app.data.MapRenderStyle
import com.walkonline.app.data.PlaceEntity
import com.walkonline.app.data.TrackPointEntity
import com.walkonline.app.data.TrackRepository
import com.walkonline.app.data.TrackSessionEntity
import com.walkonline.app.data.UserSettings
import com.walkonline.app.geo.BackupSession
import com.walkonline.app.geo.FootprintAnalytics
import com.walkonline.app.geo.GpxCoordinateSystem
import com.walkonline.app.geo.GpxParser
import com.walkonline.app.geo.LifeStats
import com.walkonline.app.geo.TrackBackupCodec
import com.walkonline.app.geo.TrackExporter
import com.walkonline.app.geo.TrackingProfile
import com.walkonline.app.map.MapLayerType
import com.walkonline.app.service.LocationTrackingService
import com.walkonline.app.service.TrackingLiveState
import com.walkonline.app.share.DailyPosterMath
import com.walkonline.app.share.DailyPosterModel
import com.walkonline.app.share.PosterStorage
import com.walkonline.app.update.ReleaseInfo
import com.walkonline.app.update.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

sealed class MapFilterMode {
    data class ByDate(val dateKey: String) : MapFilterMode()
    data class DateRange(val startDateKey: String, val endDateKey: String, val label: String) : MapFilterMode()
    data class BySession(val sessionId: Long, val title: String) : MapFilterMode()
    data object AllFootprints : MapFilterMode()
}

data class ExportedFileResult(
    val file: File,
    val mimeType: String,
    val title: String
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as WalkOnlineApp
    private val repository = app.repository
    private val settingsStore = app.settingsStore

    val liveState: StateFlow<TrackingLiveState> = LocationTrackingService.liveState
    val settings: StateFlow<UserSettings> = settingsStore.settings

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val _mapFilter = MutableStateFlow<MapFilterMode>(
        MapFilterMode.ByDate(TrackRepository.todayDateKey())
    )
    val mapFilter: StateFlow<MapFilterMode> = _mapFilter.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _focusPlace = MutableStateFlow<PlaceEntity?>(null)
    val focusPlace: StateFlow<PlaceEntity?> = _focusPlace.asStateFlow()

    val displayedPoints: StateFlow<List<TrackPointEntity>> = _mapFilter
        .flatMapLatest { filter ->
            when (filter) {
                is MapFilterMode.ByDate -> repository.observePointsByDate(filter.dateKey)
                is MapFilterMode.DateRange -> repository.observePointsInDateRange(
                    filter.startDateKey,
                    filter.endDateKey
                )
                is MapFilterMode.BySession -> repository.observePointsBySession(filter.sessionId)
                MapFilterMode.AllFootprints -> repository.observeAllPoints()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dailySummaries: StateFlow<List<DailySummary>> = repository.observeDailySummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allSessions: StateFlow<List<TrackSessionEntity>> = repository.observeAllSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val latestRecordedPoint: StateFlow<TrackPointEntity?> = repository.observeLatestPoint()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val places: StateFlow<List<PlaceEntity>> = repository.observeAllPlaces()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val lifeStats: StateFlow<LifeStats> = combine(
        repository.observeAllPoints(),
        dailySummaries,
        allSessions
    ) { allPoints, dailies, sessions ->
        val totalDuration = sessions.sumOf { it.activeDurationMs }
        FootprintAnalytics.computeLifeStats(
            allPoints = allPoints,
            totalDays = dailies.size,
            totalSessions = sessions.size,
            totalSessionDurationMs = totalDuration
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LifeStats())

    val installedVersion: String = BuildConfig.VERSION_NAME

    private val _availableUpdate = MutableStateFlow<ReleaseInfo?>(null)
    val availableUpdate: StateFlow<ReleaseInfo?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _dailyPosterModel = MutableStateFlow<DailyPosterModel?>(null)
    val dailyPosterModel: StateFlow<DailyPosterModel?> = _dailyPosterModel.asStateFlow()

    init {
        // ViewModel outlives rotation, so this runs once per app launch
        checkForUpdates(manual = false)
    }

    /**
     * Automatic checks stay silent on failure and respect "skip this version";
     * a manual check always reports its outcome and shows any newer release.
     */
    fun checkForUpdates(manual: Boolean) {
        if (_isCheckingUpdate.value) return
        _isCheckingUpdate.value = true
        viewModelScope.launch {
            runCatching {
                UpdateChecker.fetchLatestRelease("WalkOnline/$installedVersion (Android)")
            }.onSuccess { release ->
                val newer = UpdateChecker.isNewer(release.versionName, installedVersion)
                val skipped = settingsStore.skippedUpdateVersion() == release.versionName
                when {
                    newer && (manual || !skipped) -> _availableUpdate.value = release
                    manual -> showToast("已是最新版本 v$installedVersion")
                }
            }.onFailure { err ->
                if (manual) showToast("检查更新失败：${err.message ?: "网络不可用"}")
            }
            _isCheckingUpdate.value = false
        }
    }

    fun dismissUpdate() {
        _availableUpdate.value = null
    }

    fun skipUpdate() {
        _availableUpdate.value?.let { settingsStore.setSkippedUpdateVersion(it.versionName) }
        _availableUpdate.value = null
    }

    fun selectTab(index: Int) {
        _selectedTab.value = index
    }

    fun selectDateAndShowMap(dateKey: String) {
        _mapFilter.value = MapFilterMode.ByDate(dateKey)
        _selectedTab.value = 0
    }

    fun selectSessionAndShowMap(session: TrackSessionEntity) {
        _mapFilter.value = MapFilterMode.BySession(session.id, session.title)
        _selectedTab.value = 0
    }

    fun selectToday() {
        _mapFilter.value = MapFilterMode.ByDate(TrackRepository.todayDateKey())
    }

    fun selectThisWeek() {
        val today = LocalDate.now()
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        _mapFilter.value = MapFilterMode.DateRange(
            startDateKey = monday.format(DateTimeFormatter.ISO_LOCAL_DATE),
            endDateKey = today.format(DateTimeFormatter.ISO_LOCAL_DATE),
            label = "本周"
        )
    }

    fun selectThisMonth() {
        val today = LocalDate.now()
        val firstDay = today.withDayOfMonth(1)
        _mapFilter.value = MapFilterMode.DateRange(
            startDateKey = firstDay.format(DateTimeFormatter.ISO_LOCAL_DATE),
            endDateKey = today.format(DateTimeFormatter.ISO_LOCAL_DATE),
            label = "本月"
        )
    }

    fun selectThisYear() {
        val today = LocalDate.now()
        val firstDay = today.withDayOfYear(1)
        _mapFilter.value = MapFilterMode.DateRange(
            startDateKey = firstDay.format(DateTimeFormatter.ISO_LOCAL_DATE),
            endDateKey = today.format(DateTimeFormatter.ISO_LOCAL_DATE),
            label = "今年"
        )
    }

    fun selectAllFootprints() {
        _mapFilter.value = MapFilterMode.AllFootprints
        _selectedTab.value = 0
    }

    fun stepSelectedDate(deltaDays: Long) {
        val currentDate = when (val filter = _mapFilter.value) {
            is MapFilterMode.ByDate -> runCatching { LocalDate.parse(filter.dateKey) }.getOrNull()
            else -> null
        } ?: LocalDate.now()
        val nextDate = currentDate.plusDays(deltaDays)
        val today = LocalDate.now()
        val clamped = if (nextDate.isAfter(today)) today else nextDate
        _mapFilter.value = MapFilterMode.ByDate(clamped.format(DateTimeFormatter.ISO_LOCAL_DATE))
    }

    fun startTracking() {
        LocationTrackingService.sendCommand(app, LocationTrackingService.ACTION_START)
    }

    fun pauseTracking() {
        LocationTrackingService.sendCommand(app, LocationTrackingService.ACTION_PAUSE)
    }

    fun resumeTracking() {
        LocationTrackingService.sendCommand(app, LocationTrackingService.ACTION_RESUME)
    }

    fun stopTracking() {
        LocationTrackingService.sendCommand(app, LocationTrackingService.ACTION_STOP)
    }

    fun setMapLayer(layer: MapLayerType) {
        settingsStore.setMapLayer(layer)
    }

    fun setMapRenderStyle(style: MapRenderStyle) {
        settingsStore.setMapRenderStyle(style)
    }

    fun setThemeMode(mode: AppThemeMode) {
        settingsStore.setThemeMode(mode)
    }

    fun setTrackingProfile(profile: TrackingProfile) {
        settingsStore.setTrackingProfile(profile)
        if (liveState.value.isRunning) {
            LocationTrackingService.sendCommand(app, LocationTrackingService.ACTION_UPDATE_PROFILE)
        }
    }

    fun setAutoResumeOnBoot(enabled: Boolean) {
        settingsStore.setAutoResumeOnBoot(enabled)
    }

    fun setFollowLocation(enabled: Boolean) {
        settingsStore.setFollowLocation(enabled)
    }

    fun addManualPlace(name: String, category: String, note: String, lat: Double, lng: Double) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            showToast("请输入地点名称")
            return
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.savePlace(
                PlaceEntity(
                    name = trimmed,
                    category = category,
                    latitude = lat,
                    longitude = lng,
                    visitCount = 1,
                    totalStayMs = 0L,
                    firstVisitTime = now,
                    lastVisitTime = now,
                    note = note.trim(),
                    isManual = true
                )
            )
            showToast("已标记足迹地点「$trimmed」")
        }
    }

    fun updatePlace(place: PlaceEntity) {
        viewModelScope.launch {
            repository.savePlace(place)
            showToast("已更新地点「${place.name}」")
        }
    }

    fun deletePlace(placeId: Long) {
        viewModelScope.launch {
            repository.deletePlace(placeId)
            showToast("已删除该地点")
        }
    }

    fun discoverPlacesNow() {
        viewModelScope.launch {
            val added = withContext(Dispatchers.Default) {
                repository.discoverAndSyncPlaces()
            }
            if (added > 0) {
                showToast("已自动发现 $added 个新的停留地点")
            } else {
                showToast("暂无新发现的停留地点（单处停留满 8 分钟即可自动识别）")
            }
        }
    }

    fun focusPlaceOnMap(place: PlaceEntity) {
        _focusPlace.value = place
        _selectedTab.value = 0
    }

    fun clearFocusPlace() {
        _focusPlace.value = null
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            if (liveState.value.sessionId == sessionId) {
                stopTracking()
            }
            repository.deleteSession(sessionId)
            showToast("已删除行程记录")
        }
    }

    fun deleteByDate(dateKey: String) {
        viewModelScope.launch {
            if (liveState.value.isRunning && dateKey == TrackRepository.todayDateKey()) {
                stopTracking()
            }
            repository.deleteByDate(dateKey)
            showToast("已删除 $dateKey 的轨迹")
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            if (liveState.value.isRunning) {
                stopTracking()
            }
            repository.deleteAll()
            showToast("已清空全部轨迹与地点数据")
        }
    }

    fun exportDate(
        dateKey: String,
        asGeoJson: Boolean,
        onReady: (ExportedFileResult) -> Unit
    ) {
        viewModelScope.launch {
            val points = repository.getPointsByDate(dateKey)
            if (points.isEmpty()) {
                showToast("该日期暂无轨迹点可导出")
                return@launch
            }
            val result = writeExportFile("kaijiang_$dateKey", "$dateKey 开疆轨迹", points, asGeoJson)
            onReady(result)
        }
    }

    fun exportSession(
        session: TrackSessionEntity,
        asGeoJson: Boolean,
        onReady: (ExportedFileResult) -> Unit
    ) {
        viewModelScope.launch {
            val points = repository.getPointsBySession(session.id)
            if (points.isEmpty()) {
                showToast("该行程暂无轨迹点可导出")
                return@launch
            }
            val result = writeExportFile(
                "footprint_${session.dateKey}_${session.id}",
                session.title,
                points,
                asGeoJson
            )
            onReady(result)
        }
    }

    fun exportAll(
        asGeoJson: Boolean,
        onReady: (ExportedFileResult) -> Unit
    ) {
        viewModelScope.launch {
            val points = repository.getAllPoints()
            if (points.isEmpty()) {
                showToast("暂无历史轨迹可导出")
                return@launch
            }
            val result = writeExportFile("kaijiang_all", "开疆 全部版图轨迹", points, asGeoJson)
            onReady(result)
        }
    }

    fun exportFullBackup(onReady: (ExportedFileResult) -> Unit) {
        viewModelScope.launch {
            val points = repository.getAllPoints()
            val savedPlaces = repository.getAllPlaces()
            if (points.isEmpty() && savedPlaces.isEmpty()) {
                showToast("暂无轨迹或地点可备份")
                return@launch
            }
            val result = withContext(Dispatchers.IO) {
                val json = repository.exportFullBackupJson()
                val dir = File(app.cacheDir, "exports").apply { mkdirs() }
                val dateKey = TrackRepository.todayDateKey()
                val file = File(dir, "kaijiang_backup_$dateKey.json")
                file.writeText(json, Charsets.UTF_8)
                ExportedFileResult(
                    file = file,
                    mimeType = "application/json",
                    title = "开疆 完整版图数据备份 ($dateKey)"
                )
            }
            onReady(result)
        }
    }

    fun importBackupContent(rawText: String, fileName: String) {
        viewModelScope.launch {
            runCatching {
                val pkg = withContext(Dispatchers.Default) {
                    TrackBackupCodec.decodeImportPackage(
                        rawText,
                        fallbackTitle = fileName.substringBeforeLast('.')
                    )
                }
                repository.importBackupPackage(pkg.sessions, pkg.places) to pkg.places.size
            }.onSuccess { (result, placeCount) ->
                val msg = buildString {
                    append("成功导入 ${result.importedSessions} 段行程（${result.importedPoints} 个点）")
                    if (placeCount > 0) append("、$placeCount 个地点")
                    if (result.skippedDuplicateSessions > 0) {
                        append("，跳过 ${result.skippedDuplicateSessions} 段重复行程")
                    }
                }
                showToast(msg)
            }.onFailure { err ->
                showToast("导入失败：${err.message ?: "文件格式错误"}")
            }
        }
    }

    fun importGpxFiles(uris: List<Uri>, coordinateSystem: GpxCoordinateSystem) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            showToast("正在导入 ${uris.size} 个 GPX 文件…")
            var sessions = 0
            var points = 0
            var duplicates = 0
            var latestSession: BackupSession? = null
            val failures = mutableListOf<String>()

            for (uri in uris) {
                val fileName = withContext(Dispatchers.IO) { displayName(uri) } ?: "导入轨迹.gpx"
                runCatching {
                    val decoded = withContext(Dispatchers.IO) {
                        val text = app.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                        require(!text.isNullOrBlank()) { "文件为空" }
                        require(TrackBackupCodec.looksLikeGpx(text)) { "不是 GPX 文件" }
                        GpxParser.parse(text, fileName.substringBeforeLast('.'), coordinateSystem)
                    }
                    decoded to repository.importBackupSessions(decoded)
                }.onSuccess { (decoded, result) ->
                    sessions += result.importedSessions
                    points += result.importedPoints
                    duplicates += result.skippedDuplicateSessions
                    decoded.maxByOrNull { it.startTime }?.let { candidate ->
                        if (latestSession == null || candidate.startTime > latestSession!!.startTime) {
                            latestSession = candidate
                        }
                    }
                }.onFailure { err ->
                    failures.add("$fileName（${err.message ?: "格式错误"}）")
                }
            }

            val msg = buildString {
                if (sessions > 0) {
                    append("已导入 $sessions 段轨迹（$points 个点）")
                    latestSession?.let { append("，最近一段在 ${it.dateKey}") }
                } else if (failures.isEmpty()) {
                    append("没有新的轨迹")
                }
                if (duplicates > 0) {
                    if (isNotEmpty()) append("，")
                    append("跳过 $duplicates 段已导入过的轨迹")
                }
                if (failures.isNotEmpty()) {
                    if (isNotEmpty()) append("；")
                    append("${failures.size} 个文件失败：")
                    append(failures.joinToString("、"))
                }
            }
            showToast(msg)
        }
    }

    private fun displayName(uri: Uri): String? {
        return app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }

    private suspend fun writeExportFile(
        baseFileName: String,
        trackTitle: String,
        points: List<TrackPointEntity>,
        asGeoJson: Boolean
    ): ExportedFileResult = withContext(Dispatchers.IO) {
        val dir = File(app.cacheDir, "exports").apply { mkdirs() }
        val ext = if (asGeoJson) "geojson" else "gpx"
        val mime = if (asGeoJson) "application/geo+json" else "application/gpx+xml"
        val content = if (asGeoJson) {
            TrackExporter.toGeoJson(trackTitle, points)
        } else {
            TrackExporter.toGpx(trackTitle, points)
        }
        val file = File(dir, "$baseFileName.$ext")
        file.writeText(content, Charsets.UTF_8)
        ExportedFileResult(file = file, mimeType = mime, title = trackTitle)
    }

    fun openDailyPoster(dateKey: String) {
        viewModelScope.launch {
            val points = repository.getPointsByDate(dateKey)
            if (points.isEmpty()) {
                showToast("$dateKey 暂无轨迹记录，无法生成分享图")
                return@launch
            }
            val model = withContext(Dispatchers.Default) {
                DailyPosterMath.buildModel(dateKey, points)
            }
            if (model == null) {
                showToast("$dateKey 暂无轨迹记录")
            } else {
                _dailyPosterModel.value = model
            }
        }
    }

    fun dismissDailyPoster() {
        _dailyPosterModel.value = null
    }

    suspend fun savePosterToGallery(bitmap: Bitmap, dateKey: String) {
        val result = withContext(Dispatchers.IO) {
            PosterStorage.saveToGallery(app, bitmap, dateKey)
        }
        result.onSuccess { msg ->
            showToast(msg)
        }.onFailure { err ->
            showToast("保存失败：${err.message ?: "请检查存储权限"}")
        }
    }

    suspend fun preparePosterShare(
        bitmap: Bitmap,
        dateKey: String,
        onReady: (ExportedFileResult) -> Unit
    ) {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val file = PosterStorage.writeTempShareFile(app, bitmap, dateKey)
                ExportedFileResult(
                    file = file,
                    mimeType = "image/png",
                    title = "开疆 $dateKey 行动轨迹"
                )
            }
        }
        result.onSuccess(onReady).onFailure { err ->
            showToast("分享失败：${err.message ?: "无法生成图片"}")
        }
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun clearToast() {
        _toastMessage.value = null
    }
}
