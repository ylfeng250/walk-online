package com.walkonline.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.walkonline.app.data.AppThemeMode
import com.walkonline.app.geo.GpxCoordinateSystem
import com.walkonline.app.service.OemAutoStartHelper
import com.walkonline.app.ui.ExportedFileResult
import com.walkonline.app.ui.KeepAliveChecklist
import com.walkonline.app.ui.MainScreen
import com.walkonline.app.ui.MainViewModel
import com.walkonline.app.ui.theme.WalkOnlineTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val checklistState = mutableStateOf(
        KeepAliveChecklist(
            hasFineLocation = false,
            hasBackgroundLocation = false,
            hasNotifications = true,
            isIgnoringBatteryOptimizations = false
        )
    )
    private var startTrackingAfterGrant = false

    private val foregroundPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        refreshChecklist()
        if (checklistState.value.hasFineLocation && startTrackingAfterGrant) {
            startTrackingAfterGrant = false
            viewModel.startTracking()
        } else if (!checklistState.value.hasFineLocation) {
            startTrackingAfterGrant = false
            viewModel.showToast("请授予定位权限以开始记录 GPS 轨迹")
        }
    }

    private val backgroundPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        refreshChecklist()
    }

    private val importDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            handleImportUri(uri)
        }
    }

    private var pendingGpxCoordinateSystem = GpxCoordinateSystem.WGS84

    private val gpxImportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        viewModel.importGpxFiles(uris, pendingGpxCoordinateSystem)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshChecklist()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
            }

            val view = LocalView.current
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }

            WalkOnlineTheme(darkTheme = darkTheme) {
                MainScreen(
                    viewModel = viewModel,
                    checklist = checklistState.value,
                    onRequestStartTracking = { handleStartTrackingClicked() },
                    onRequestForegroundPermissions = { requestForegroundPermissions(startAfter = false) },
                    onRequestBackgroundLocation = { requestBackgroundLocationPermission() },
                    onRequestIgnoreBatteryOptimizations = { requestIgnoreBatteryOptimizations() },
                    onOpenOemAutoStartSettings = { openOemAutoStartSettings() },
                    onPickImportFile = {
                        importDocumentLauncher.launch(arrayOf("*/*"))
                    },
                    onPickGpxFiles = { coordinateSystem ->
                        pendingGpxCoordinateSystem = coordinateSystem
                        // .gpx has no reliably registered MIME type across file providers
                        gpxImportLauncher.launch(arrayOf("*/*"))
                    },
                    onShareExportedFile = { shareExportedFile(it) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshChecklist()
    }

    private fun handleStartTrackingClicked() {
        refreshChecklist()
        if (checklistState.value.hasFineLocation) {
            viewModel.startTracking()
        } else {
            requestForegroundPermissions(startAfter = true)
        }
    }

    private fun requestForegroundPermissions(startAfter: Boolean) {
        startTrackingAfterGrant = startAfter
        val needed = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        foregroundPermissionLauncher.launch(needed.toTypedArray())
    }

    private fun requestBackgroundLocationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            refreshChecklist()
            return
        }
        if (!checklistState.value.hasFineLocation) {
            requestForegroundPermissions(startAfter = false)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+ opens app permissions page where user selects "Allow all the time"
            try {
                backgroundPermissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            } catch (_: Exception) {
                openAppSettings()
            }
        } else {
            backgroundPermissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }

    @SuppressLint("BatteryLife")
    private fun requestIgnoreBatteryOptimizations() {
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        } catch (_: Exception) {
            openAppSettings()
        }
    }

    private fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
        }
        startActivity(intent)
    }

    private fun openOemAutoStartSettings() {
        val openedOem = OemAutoStartHelper.openAutoStartSettings(this)
        if (!openedOem) {
            viewModel.showToast("已打开应用详情页，请在此允许后台运行与自启动")
        }
    }

    private fun handleImportUri(uri: Uri) {
        try {
            val fileName = resolveDisplayName(uri) ?: "imported_track"
            val text = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            }
            if (text.isNullOrBlank()) {
                viewModel.showToast("所选文件为空")
                return
            }
            viewModel.importBackupContent(text, fileName)
        } catch (e: Exception) {
            viewModel.showToast("读取文件失败：${e.message ?: "权限不足"}")
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }

    private fun shareExportedFile(result: ExportedFileResult) {
        val uri = FileProvider.getUriForFile(
            this,
            "$packageName.fileprovider",
            result.file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, result.title)
            clipData = ClipData.newUri(contentResolver, result.title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooserTitle = if (result.mimeType.startsWith("image/")) {
            "分享每日轨迹图"
        } else {
            "分享轨迹文件"
        }
        startActivity(Intent.createChooser(shareIntent, chooserTitle))
    }

    private fun refreshChecklist() {
        val fine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val background = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            fine
        }

        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val ignoringBattery = pm.isIgnoringBatteryOptimizations(packageName)

        checklistState.value = KeepAliveChecklist(
            hasFineLocation = fine,
            hasBackgroundLocation = background,
            hasNotifications = notifications,
            isIgnoringBatteryOptimizations = ignoringBattery
        )
    }
}
