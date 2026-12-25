package com.walkonline.app

import android.app.Application
import com.walkonline.app.data.AppDatabase
import com.walkonline.app.data.SettingsStore
import com.walkonline.app.data.TrackRepository
import org.osmdroid.config.Configuration
import java.io.File

class WalkOnlineApp : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var repository: TrackRepository
        private set

    lateinit var settingsStore: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        repository = TrackRepository(database.trackDao())
        settingsStore = SettingsStore(this)

        // Configure osmdroid user agent & local tile cache inside app cache directory
        val osmConfig = Configuration.getInstance()
        osmConfig.userAgentValue = "WalkOnline/${BuildConfig.VERSION_NAME} (Android)"
        val tileCache = File(cacheDir, "osmdroid_tiles")
        if (!tileCache.exists()) {
            tileCache.mkdirs()
        }
        osmConfig.osmdroidBasePath = File(cacheDir, "osmdroid")
        osmConfig.osmdroidTileCache = tileCache
    }
}
