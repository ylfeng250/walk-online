package com.walkonline.app.data

import android.content.Context
import com.walkonline.app.geo.TrackingProfile
import com.walkonline.app.map.MapLayerType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MapRenderStyle(val displayName: String) {
    SPEED_COLORED("多彩轨迹"),
    FOG_OF_WORLD("迷雾点亮"),
    CLASSIC("经典路线");

    companion object {
        fun fromName(name: String?): MapRenderStyle {
            return entries.firstOrNull { it.name == name } ?: SPEED_COLORED
        }
    }
}

data class UserSettings(
    val trackingProfile: TrackingProfile = TrackingProfile.BALANCED,
    val mapLayer: MapLayerType = MapLayerType.AMAP_VECTOR,
    val mapRenderStyle: MapRenderStyle = MapRenderStyle.SPEED_COLORED,
    val autoResumeOnBoot: Boolean = true,
    val followLocation: Boolean = true
)

class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private fun load(): UserSettings {
        return UserSettings(
            trackingProfile = TrackingProfile.fromName(prefs.getString(KEY_PROFILE, null)),
            mapLayer = MapLayerType.fromName(prefs.getString(KEY_MAP_LAYER, null)),
            mapRenderStyle = MapRenderStyle.fromName(prefs.getString(KEY_RENDER_STYLE, null)),
            autoResumeOnBoot = prefs.getBoolean(KEY_AUTO_RESUME, true),
            followLocation = prefs.getBoolean(KEY_FOLLOW_LOCATION, true)
        )
    }

    fun setTrackingProfile(profile: TrackingProfile) {
        prefs.edit().putString(KEY_PROFILE, profile.name).apply()
        _settings.value = _settings.value.copy(trackingProfile = profile)
    }

    fun setMapLayer(layer: MapLayerType) {
        prefs.edit().putString(KEY_MAP_LAYER, layer.name).apply()
        _settings.value = _settings.value.copy(mapLayer = layer)
    }

    fun setMapRenderStyle(style: MapRenderStyle) {
        prefs.edit().putString(KEY_RENDER_STYLE, style.name).apply()
        _settings.value = _settings.value.copy(mapRenderStyle = style)
    }

    fun setAutoResumeOnBoot(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_RESUME, enabled).apply()
        _settings.value = _settings.value.copy(autoResumeOnBoot = enabled)
    }

    fun setFollowLocation(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FOLLOW_LOCATION, enabled).apply()
        _settings.value = _settings.value.copy(followLocation = enabled)
    }

    fun setWasTrackingActive(active: Boolean) {
        prefs.edit().putBoolean(KEY_WAS_TRACKING, active).apply()
    }

    fun wasTrackingActive(): Boolean = prefs.getBoolean(KEY_WAS_TRACKING, false)

    fun skippedUpdateVersion(): String? = prefs.getString(KEY_SKIPPED_UPDATE_VERSION, null)

    fun setSkippedUpdateVersion(version: String?) {
        prefs.edit().putString(KEY_SKIPPED_UPDATE_VERSION, version).apply()
    }

    companion object {
        private const val PREFS_NAME = "walk_online_settings"
        private const val KEY_PROFILE = "tracking_profile"
        private const val KEY_MAP_LAYER = "map_layer"
        private const val KEY_RENDER_STYLE = "map_render_style"
        private const val KEY_AUTO_RESUME = "auto_resume_on_boot"
        private const val KEY_FOLLOW_LOCATION = "follow_location"
        private const val KEY_WAS_TRACKING = "was_tracking_active"
        private const val KEY_SKIPPED_UPDATE_VERSION = "skipped_update_version"
    }
}
