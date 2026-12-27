package com.walkonline.app.service

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.walkonline.app.MainActivity
import com.walkonline.app.R
import com.walkonline.app.WalkOnlineApp
import com.walkonline.app.geo.FilterDecision
import com.walkonline.app.geo.GpsAntiDriftEngine
import com.walkonline.app.geo.RawGpsFix
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

data class TrackingLiveState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val sessionId: Long? = null,
    val elapsedMs: Long = 0L,
    val distanceMeters: Double = 0.0,
    val pointCount: Int = 0,
    val currentSpeedMps: Float = 0f,
    val latestLat: Double? = null,
    val latestLng: Double? = null,
    val latestAccuracyMeters: Float? = null,
    val latestProvider: String? = null,
    val lastFixTimeMs: Long? = null,
    val statusMessage: String = "未开启后台记录"
)

class LocationTrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var locationManager: LocationManager
    private lateinit var notificationManager: NotificationManager
    private var wakeLock: PowerManager.WakeLock? = null

    private var timerJob: Job? = null
    private val antiDriftEngine = GpsAntiDriftEngine()
    private var lastGpsFixReceivedMs: Long = 0L
    private var lastTickTimestampMs: Long = 0L
    private var activeSessionId: Long? = null
    private var isPaused: Boolean = false
    private var accumulatedDurationMs: Long = 0L

    private val gpsListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            lastGpsFixReceivedMs = System.currentTimeMillis()
            handleIncomingLocation(location)
        }

        override fun onProviderEnabled(provider: String) {
            Log.d(TAG, "Provider enabled: $provider")
        }

        override fun onProviderDisabled(provider: String) {
            Log.d(TAG, "Provider disabled: $provider")
            if (provider == LocationManager.GPS_PROVIDER) {
                updateState { it.copy(statusMessage = "GPS 已关闭，请开启定位服务") }
            }
        }

        @Deprecated("Deprecated in Android API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    private val networkListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            // Only fall back to network location if GPS hasn't delivered a fix in 20 seconds
            val gpsStale = System.currentTimeMillis() - lastGpsFixReceivedMs > 20_000L
            if (gpsStale) {
                handleIncomingLocation(location)
            }
        }

        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Deprecated in Android API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startTracking()
            ACTION_PAUSE -> pauseTracking()
            ACTION_RESUME -> resumeTracking()
            ACTION_STOP -> stopTracking()
            ACTION_UPDATE_PROFILE -> {
                if (_liveState.value.isRunning && !isPaused) {
                    unregisterLocationUpdates()
                    registerLocationUpdates()
                }
            }
            null -> {
                // Service restarted by Android system (START_STICKY)
                val app = application as WalkOnlineApp
                if (app.settingsStore.wasTrackingActive()) {
                    startTracking()
                } else {
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    private fun startTracking() {
        if (!hasLocationPermission()) {
            updateState { it.copy(statusMessage = "缺少定位权限，无法记录轨迹") }
            stopSelf()
            return
        }

        if (!promoteToForeground()) {
            updateState { it.copy(statusMessage = "请授予「始终允许」定位权限以支持后台自启") }
            stopSelf()
            return
        }
        acquireWakeLock()

        val app = application as WalkOnlineApp
        app.settingsStore.setWasTrackingActive(true)

        serviceScope.launch {
            val session = app.repository.startOrResumeActiveSession()
            activeSessionId = session.id
            isPaused = false
            accumulatedDurationMs = session.activeDurationMs
            lastTickTimestampMs = System.currentTimeMillis()

            val lastPoint = app.repository.getLastPointForSession(session.id)
            antiDriftEngine.reset(
                lastPoint?.let {
                    RawGpsFix(
                        latitude = it.latitude,
                        longitude = it.longitude,
                        altitude = it.altitude,
                        accuracy = it.accuracy,
                        speed = it.speed,
                        bearing = it.bearing,
                        timestamp = it.timestamp,
                        provider = it.provider,
                        hasSpeed = false,
                        hasBearing = false
                    )
                }
            )

            updateState {
                it.copy(
                    isRunning = true,
                    isPaused = false,
                    sessionId = session.id,
                    elapsedMs = session.activeDurationMs,
                    distanceMeters = session.totalDistanceMeters,
                    pointCount = session.pointCount,
                    latestLat = lastPoint?.latitude ?: it.latestLat,
                    latestLng = lastPoint?.longitude ?: it.latestLng,
                    statusMessage = "后台 GPS 记录中"
                )
            }

            launch(Dispatchers.Main) {
                seedLastKnownLocation()
                registerLocationUpdates()
            }
            startTicker()
            refreshNotification()
        }
    }

    private fun pauseTracking() {
        val sid = activeSessionId ?: return
        isPaused = true
        unregisterLocationUpdates()
        timerJob?.cancel()
        val app = application as WalkOnlineApp
        serviceScope.launch {
            app.repository.updateSessionDuration(sid, accumulatedDurationMs)
            app.repository.setSessionPaused(sid, true)
            updateState {
                it.copy(
                    isPaused = true,
                    currentSpeedMps = 0f,
                    statusMessage = "已暂停记录"
                )
            }
            refreshNotification()
        }
    }

    private fun resumeTracking() {
        val sid = activeSessionId
        if (sid == null) {
            startTracking()
            return
        }
        isPaused = false
        lastTickTimestampMs = System.currentTimeMillis()
        val app = application as WalkOnlineApp
        serviceScope.launch {
            app.repository.setSessionPaused(sid, false)
            updateState {
                it.copy(
                    isRunning = true,
                    isPaused = false,
                    statusMessage = "后台 GPS 记录中"
                )
            }
            launch(Dispatchers.Main) {
                registerLocationUpdates()
            }
            startTicker()
            refreshNotification()
        }
    }

    private fun stopTracking() {
        unregisterLocationUpdates()
        timerJob?.cancel()
        releaseWakeLock()

        val sid = activeSessionId
        activeSessionId = null
        isPaused = false
        antiDriftEngine.reset(null)

        val app = application as WalkOnlineApp
        app.settingsStore.setWasTrackingActive(false)

        serviceScope.launch {
            if (sid != null) {
                app.repository.updateSessionDuration(sid, accumulatedDurationMs)
                app.repository.stopSession(sid)
            }
            accumulatedDurationMs = 0L
            updateState {
                it.copy(
                    isRunning = false,
                    isPaused = false,
                    sessionId = null,
                    elapsedMs = 0L,
                    distanceMeters = 0.0,
                    pointCount = 0,
                    currentSpeedMps = 0f,
                    statusMessage = "未开启后台记录"
                )
            }
            launch(Dispatchers.Main) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun startTicker() {
        timerJob?.cancel()
        lastTickTimestampMs = System.currentTimeMillis()
        timerJob = serviceScope.launch {
            var tickCounter = 0
            while (isActive && !isPaused && activeSessionId != null) {
                delay(1_000L)
                val now = System.currentTimeMillis()
                val delta = (now - lastTickTimestampMs).coerceIn(0L, 10_000L)
                lastTickTimestampMs = now
                accumulatedDurationMs += delta

                updateState { it.copy(elapsedMs = accumulatedDurationMs) }
                tickCounter++
                if (tickCounter % 5 == 0) {
                    activeSessionId?.let { sid ->
                        (application as WalkOnlineApp).repository.updateSessionDuration(
                            sid,
                            accumulatedDurationMs
                        )
                    }
                    refreshNotification()
                }
            }
        }
    }

    private fun seedLastKnownLocation() {
        if (!hasLocationPermission()) return
        try {
            val candidates = mutableListOf<Location>()
            val providers = listOfNotNull(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null,
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            for (provider in providers) {
                runCatching { locationManager.getLastKnownLocation(provider) }
                    .getOrNull()
                    ?.let { candidates.add(it) }
            }
            val best = candidates.maxByOrNull { it.time }
            if (best != null) {
                updateState {
                    it.copy(
                        latestLat = best.latitude,
                        latestLng = best.longitude,
                        latestAccuracyMeters = best.accuracy,
                        latestProvider = best.provider
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot read last known location", e)
        }
    }

    private fun registerLocationUpdates() {
        if (!hasLocationPermission()) return
        val app = application as WalkOnlineApp
        val profile = app.settingsStore.settings.value.trackingProfile

        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    profile.minTimeMs,
                    profile.minDistanceMeters,
                    gpsListener,
                    Looper.getMainLooper()
                )
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    profile.minTimeMs * 2,
                    profile.minDistanceMeters,
                    networkListener,
                    Looper.getMainLooper()
                )
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Location permission revoked", e)
            updateState { it.copy(statusMessage = "定位权限已被系统收回") }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to request location updates", e)
        }
    }

    private fun unregisterLocationUpdates() {
        try {
            locationManager.removeUpdates(gpsListener)
            locationManager.removeUpdates(networkListener)
        } catch (e: Exception) {
            Log.w(TAG, "Error removing location updates", e)
        }
    }

    private fun handleIncomingLocation(location: Location) {
        if (activeSessionId == null || isPaused) return

        val nowMs = System.currentTimeMillis()
        val fixTime = if (location.time > 0L) location.time else nowMs
        val candidate = RawGpsFix(
            latitude = location.latitude,
            longitude = location.longitude,
            altitude = location.altitude,
            accuracy = location.accuracy,
            speed = if (location.hasSpeed()) location.speed else 0f,
            bearing = if (location.hasBearing()) location.bearing else 0f,
            timestamp = fixTime,
            provider = location.provider ?: "gps",
            hasSpeed = location.hasSpeed(),
            hasBearing = location.hasBearing()
        )

        // Always update live pointer position on map
        updateState {
            it.copy(
                latestLat = candidate.latitude,
                latestLng = candidate.longitude,
                latestAccuracyMeters = candidate.accuracy,
                latestProvider = candidate.provider,
                lastFixTimeMs = nowMs
            )
        }

        val app = application as WalkOnlineApp
        val profile = app.settingsStore.settings.value.trackingProfile

        serviceScope.launch {
            val activeSid = activeSessionId ?: return@launch
            // Automatically roll over into a fresh daily session when crossing midnight 00:00
            val rolled = app.repository.rolloverSessionIfNewDay(activeSid, candidate.timestamp)
            val effectiveSid = rolled?.id ?: activeSid
            if (effectiveSid != activeSid) {
                activeSessionId = effectiveSid
                accumulatedDurationMs = 0L
                antiDriftEngine.reset(null)
                updateState {
                    it.copy(
                        sessionId = effectiveSid,
                        elapsedMs = 0L,
                        distanceMeters = 0.0,
                        pointCount = 0
                    )
                }
            }

            when (val decision = antiDriftEngine.process(candidate, profile)) {
                is FilterDecision.Accept -> {
                    val updatedSession = app.repository.recordPoint(
                        sessionId = effectiveSid,
                        fix = decision.smoothedFix,
                        segmentDistanceMeters = decision.segmentDistanceMeters,
                        computedSpeedMps = decision.computedSpeedMps,
                        deltaActiveDurationMs = 0L // tracked smoothly by ticker
                    )
                    if (updatedSession != null) {
                        updateState {
                            it.copy(
                                distanceMeters = updatedSession.totalDistanceMeters,
                                pointCount = updatedSession.pointCount,
                                currentSpeedMps = decision.computedSpeedMps,
                                statusMessage = "开疆 · 后台记录中 (${candidate.provider.uppercase(Locale.US)})"
                            )
                        }
                        refreshNotification()
                    }
                }
                is FilterDecision.Reject -> {
                    Log.d(TAG, "Filtered GPS point: ${decision.reason}")
                }
            }
        }
    }

    private fun promoteToForeground(): Boolean {
        val notification = buildNotification()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot promote location FGS without eligible permission/state", e)
            false
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Foreground service start not allowed from current background state", e)
            false
        }
    }

    private fun refreshNotification() {
        if (!_liveState.value.isRunning) return
        notificationManager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val state = _liveState.value
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAction = if (state.isPaused) ACTION_RESUME else ACTION_PAUSE
        val toggleLabel = if (state.isPaused) "继续" else "暂停"
        val togglePendingIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, LocationTrackingService::class.java).setAction(toggleAction),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPendingIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, LocationTrackingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val distanceKm = String.format(Locale.US, "%.2f km", state.distanceMeters / 1000.0)
        val durationText = formatDurationShort(state.elapsedMs)
        val title = if (state.isPaused) "开疆 · 已暂停记录" else "开疆 · 后台轨迹记录中"
        val content = "今日里程 $distanceKm  ·  时长 $durationText  ·  ${state.pointCount} 个点"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, toggleLabel, togglePendingIntent)
            .addAction(0, "停止", stopPendingIntent)
            .build()
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "后台轨迹记录",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "保持手机后台持续记录 GPS 行为轨迹"
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WalkOnline::GpsTrackingLock").apply {
            setReferenceCounted(false)
            // Renew / cap at 12 hours per start to guard against leaks
            acquire(12 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing wake lock", e)
        } finally {
            wakeLock = null
        }
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val app = application as WalkOnlineApp
        if (app.settingsStore.wasTrackingActive()) {
            Log.i(TAG, "Task removed while tracking active; scheduling self-restart watchdog")
            scheduleSelfRestart()
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun scheduleSelfRestart() {
        try {
            val restartIntent = Intent(this, BootReceiver::class.java).apply {
                action = BootReceiver.ACTION_RESTART_TRACKING
            }
            val pendingIntent = PendingIntent.getBroadcast(
                this,
                2001,
                restartIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + 2_000L,
                pendingIntent
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to schedule self-restart alarm", e)
        }
    }

    override fun onDestroy() {
        unregisterLocationUpdates()
        timerJob?.cancel()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LocationTrackingSvc"
        private const val CHANNEL_ID = "walk_online_tracking_channel"
        private const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.walkonline.app.action.START"
        const val ACTION_PAUSE = "com.walkonline.app.action.PAUSE"
        const val ACTION_RESUME = "com.walkonline.app.action.RESUME"
        const val ACTION_STOP = "com.walkonline.app.action.STOP"
        const val ACTION_UPDATE_PROFILE = "com.walkonline.app.action.UPDATE_PROFILE"

        private val _liveState = MutableStateFlow(TrackingLiveState())
        val liveState: StateFlow<TrackingLiveState> = _liveState.asStateFlow()

        private fun updateState(reducer: (TrackingLiveState) -> TrackingLiveState) {
            _liveState.value = reducer(_liveState.value)
        }

        fun sendCommand(context: Context, action: String) {
            val intent = Intent(context, LocationTrackingService::class.java).setAction(action)
            if (action == ACTION_START || action == ACTION_RESUME) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }

        fun formatDurationShort(ms: Long): String {
            val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }
    }
}
