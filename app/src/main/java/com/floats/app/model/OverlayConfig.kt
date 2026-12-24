package com.floats.app.model

enum class IconShape(val displayName: String) {
    SQUARE("Kotak"),
    SQUIRCLE("Melengkung"),
    ROUND("Bulat"),
    RECTANGLE("Persegi");

    companion object {
        fun fromName(name: String?): IconShape {
            if (name.isNullOrBlank()) return ROUND
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: ROUND
        }
    }
}

enum class FloatingStyle(val displayName: String) {
    LIQUID_GLASS("Liquid Glass"),
    MONOCHROME("Monochrome"),
    CLASSIC("Classic"),
    FROSTED_WHITE("Frosted White"),
    NEON_EDGE("Neon Edge"),
    SUNSET_GLOW("Sunset Glow"),
    CYBER_BLUE("Cyber Blue");

    companion object {
        fun fromName(name: String?): FloatingStyle {
            if (name.isNullOrBlank()) return LIQUID_GLASS
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: LIQUID_GLASS
        }
    }
}

data class OverlayState(
    val isServiceRunning: Boolean = false
)

data class OverlayConfig(
    val iconSizeLevel: Int = 2,
    val floatingBubbleSizeLevel: Int = 2,
    val iconShape: IconShape = IconShape.ROUND,
    val customIconPath: String? = null,
    val customBgPath: String? = null,
    val glassBlurLevel: Int = 6,
    val gridColumns: Int = 3,
    val showAppLabels: Boolean = true,
    val style: FloatingStyle = FloatingStyle.LIQUID_GLASS,
    val bubbleX: Int = 0,
    val bubbleY: Int = 280,
    val selectedPackages: List<String> = emptyList(),
    val autoHideDelaySeconds: Int = 3,
    val idleAlphaPercent: Int = 45,
    // Kustomisasi manual bingkai & latar daftar aplikasi
    val panelCornerRadiusDp: Int = 24,
    val panelOpacityPercent: Int = 82,
    val panelColorHex: Int = 0xFF161E31.toInt(),
    val panelBlurPercent: Int = 40,
    val panelBorderPercent: Int = 25
) {
    fun validated(): OverlayConfig {
        return copy(
            iconSizeLevel = iconSizeLevel.coerceIn(MIN_ICON_SIZE_LEVEL, MAX_ICON_SIZE_LEVEL),
            floatingBubbleSizeLevel = floatingBubbleSizeLevel.coerceIn(
                MIN_BUBBLE_SIZE_LEVEL,
                MAX_BUBBLE_SIZE_LEVEL
            ),
            customIconPath = customIconPath?.trim()?.takeIf { it.isNotEmpty() },
            customBgPath = customBgPath?.trim()?.takeIf { it.isNotEmpty() },
            glassBlurLevel = glassBlurLevel.coerceIn(MIN_GLASS_BLUR_LEVEL, MAX_GLASS_BLUR_LEVEL),
            gridColumns = gridColumns.coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS),
            bubbleX = bubbleX.coerceIn(0, MAX_COORDINATE),
            bubbleY = bubbleY.coerceIn(0, MAX_COORDINATE),
            selectedPackages = selectedPackages
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct(),
            autoHideDelaySeconds = autoHideDelaySeconds.coerceIn(MIN_AUTO_HIDE_SECONDS, MAX_AUTO_HIDE_SECONDS),
            idleAlphaPercent = idleAlphaPercent.coerceIn(MIN_IDLE_ALPHA_PERCENT, MAX_IDLE_ALPHA_PERCENT),
            panelCornerRadiusDp = panelCornerRadiusDp.coerceIn(0, 40),
            panelOpacityPercent = panelOpacityPercent.coerceIn(10, 100),
            panelBlurPercent = panelBlurPercent.coerceIn(0, 100),
            panelBorderPercent = panelBorderPercent.coerceIn(0, 100)
        )
    }

    companion object {
        const val MIN_ICON_SIZE_LEVEL = 1
        const val MAX_ICON_SIZE_LEVEL = 5
        const val MIN_BUBBLE_SIZE_LEVEL = 1
        const val MAX_BUBBLE_SIZE_LEVEL = 5
        const val MIN_GLASS_BLUR_LEVEL = 0
        const val MAX_GLASS_BLUR_LEVEL = 10
        const val MIN_GRID_COLUMNS = 2
        const val MAX_GRID_COLUMNS = 6
        const val MAX_COORDINATE = 10000
        const val MIN_AUTO_HIDE_SECONDS = 1
        const val MAX_AUTO_HIDE_SECONDS = 10
        const val MIN_IDLE_ALPHA_PERCENT = 10
        const val MAX_IDLE_ALPHA_PERCENT = 80
    }
}
