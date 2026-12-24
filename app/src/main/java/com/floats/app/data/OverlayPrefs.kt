package com.floats.app.data

import android.content.Context
import android.content.SharedPreferences
import com.floats.app.model.FloatingStyle
import com.floats.app.model.IconShape
import com.floats.app.model.OverlayConfig

class OverlayPrefs(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    fun loadConfig(): OverlayConfig {
        val config = OverlayConfig(
            iconSizeLevel = prefs.getInt(KEY_ICON_SIZE_LEVEL, 2),
            floatingBubbleSizeLevel = prefs.getInt(KEY_BUBBLE_SIZE_LEVEL, 2),
            iconShape = IconShape.fromName(prefs.getString(KEY_ICON_SHAPE, IconShape.ROUND.name)),
            customIconPath = prefs.getString(KEY_CUSTOM_ICON_PATH, null),
            customBgPath = prefs.getString(KEY_CUSTOM_BG_PATH, null),
            glassBlurLevel = prefs.getInt(KEY_GLASS_BLUR_LEVEL, 6),
            gridColumns = prefs.getInt(KEY_GRID_COLUMNS, 3),
            showAppLabels = prefs.getBoolean(KEY_SHOW_APP_LABELS, true),
            style = FloatingStyle.fromName(prefs.getString(KEY_STYLE, FloatingStyle.LIQUID_GLASS.name)),
            bubbleX = prefs.getInt(KEY_BUBBLE_X, 0),
            bubbleY = prefs.getInt(KEY_BUBBLE_Y, 280),
            selectedPackages = loadSelectedPackages(),
            autoHideDelaySeconds = prefs.getInt(KEY_AUTO_HIDE_SECONDS, 3),
            idleAlphaPercent = prefs.getInt(KEY_IDLE_ALPHA_PERCENT, 45),
            panelCornerRadiusDp = prefs.getInt(KEY_PANEL_CORNER_DP, 24),
            panelOpacityPercent = prefs.getInt(KEY_PANEL_OPACITY_PCT, 82),
            panelColorHex = prefs.getInt(KEY_PANEL_COLOR_HEX, 0xFF161E31.toInt()),
            panelBlurPercent = prefs.getInt(KEY_PANEL_BLUR_PCT, 40),
            panelBorderPercent = prefs.getInt(KEY_PANEL_BORDER_PCT, 25)
        )
        return config.validated()
    }

    fun saveConfig(config: OverlayConfig) {
        val safe = config.validated()
        prefs.edit()
            .putInt(KEY_ICON_SIZE_LEVEL, safe.iconSizeLevel)
            .putInt(KEY_BUBBLE_SIZE_LEVEL, safe.floatingBubbleSizeLevel)
            .putString(KEY_ICON_SHAPE, safe.iconShape.name)
            .putString(KEY_CUSTOM_ICON_PATH, safe.customIconPath)
            .putString(KEY_CUSTOM_BG_PATH, safe.customBgPath)
            .putInt(KEY_GLASS_BLUR_LEVEL, safe.glassBlurLevel)
            .putInt(KEY_GRID_COLUMNS, safe.gridColumns)
            .putBoolean(KEY_SHOW_APP_LABELS, safe.showAppLabels)
            .putString(KEY_STYLE, safe.style.name)
            .putInt(KEY_BUBBLE_X, safe.bubbleX)
            .putInt(KEY_BUBBLE_Y, safe.bubbleY)
            .putString(KEY_SELECTED_PACKAGES, safe.selectedPackages.joinToString(PACKAGE_SEPARATOR))
            .putInt(KEY_AUTO_HIDE_SECONDS, safe.autoHideDelaySeconds)
            .putInt(KEY_IDLE_ALPHA_PERCENT, safe.idleAlphaPercent)
            .putInt(KEY_PANEL_CORNER_DP, safe.panelCornerRadiusDp)
            .putInt(KEY_PANEL_OPACITY_PCT, safe.panelOpacityPercent)
            .putInt(KEY_PANEL_COLOR_HEX, safe.panelColorHex)
            .putInt(KEY_PANEL_BLUR_PCT, safe.panelBlurPercent)
            .putInt(KEY_PANEL_BORDER_PCT, safe.panelBorderPercent)
            .apply()
    }

    fun saveBubblePosition(x: Int, y: Int) {
        val safeX = x.coerceIn(0, OverlayConfig.MAX_COORDINATE)
        val safeY = y.coerceIn(0, OverlayConfig.MAX_COORDINATE)
        prefs.edit()
            .putInt(KEY_BUBBLE_X, safeX)
            .putInt(KEY_BUBBLE_Y, safeY)
            .apply()
    }

    fun loadSelectedPackages(): List<String> {
        val raw = prefs.getString(KEY_SELECTED_PACKAGES, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(PACKAGE_SEPARATOR)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun saveSelectedPackages(packages: List<String>) {
        val cleaned = packages
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        prefs.edit()
            .putString(KEY_SELECTED_PACKAGES, cleaned.joinToString(PACKAGE_SEPARATOR))
            .apply()
    }

    fun saveCustomIconUri(packageName: String, uri: String?) {
        val key = KEY_CUSTOM_ICON_PREFIX + packageName.trim()
        val editor = prefs.edit()
        if (uri.isNullOrBlank()) {
            editor.remove(key)
        } else {
            editor.putString(key, uri.trim())
        }
        editor.apply()
    }

    fun loadCustomIconUri(packageName: String): String? {
        val key = KEY_CUSTOM_ICON_PREFIX + packageName.trim()
        return prefs.getString(key, null)?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun getLastCrashTimestamp(): Long = prefs.getLong(KEY_LAST_CRASH_TIMESTAMP, 0L)

    fun setLastCrashTimestamp(timestamp: Long) {
        prefs.edit().putLong(KEY_LAST_CRASH_TIMESTAMP, timestamp.coerceAtLeast(0L)).apply()
    }

    companion object {
        const val PREFS_NAME = "floats_prefs"
        private const val KEY_ICON_SIZE_LEVEL = "icon_size_level"
        private const val KEY_BUBBLE_SIZE_LEVEL = "floating_bubble_size_level"
        private const val KEY_ICON_SHAPE = "icon_shape"
        private const val KEY_CUSTOM_ICON_PATH = "custom_icon_path"
        private const val KEY_CUSTOM_BG_PATH = "custom_bg_path"
        private const val KEY_GLASS_BLUR_LEVEL = "glass_blur_level"
        private const val KEY_GRID_COLUMNS = "grid_columns"
        private const val KEY_SHOW_APP_LABELS = "show_app_labels"
        private const val KEY_STYLE = "floating_style"
        private const val KEY_BUBBLE_X = "bubble_x"
        private const val KEY_BUBBLE_Y = "bubble_y"
        private const val KEY_SELECTED_PACKAGES = "selected_packages"
        private const val KEY_CUSTOM_ICON_PREFIX = "custom_icon_uri_"
        private const val KEY_LAST_CRASH_TIMESTAMP = "last_crash_timestamp"
        private const val KEY_AUTO_HIDE_SECONDS = "auto_hide_seconds"
        private const val KEY_IDLE_ALPHA_PERCENT = "idle_alpha_percent"
        private const val KEY_PANEL_CORNER_DP = "panel_corner_dp"
        private const val KEY_PANEL_OPACITY_PCT = "panel_opacity_pct"
        private const val KEY_PANEL_COLOR_HEX = "panel_color_hex"
        private const val KEY_PANEL_BLUR_PCT = "panel_blur_pct"
        private const val KEY_PANEL_BORDER_PCT = "panel_border_pct"
        private const val PACKAGE_SEPARATOR = "|"
    }
}
