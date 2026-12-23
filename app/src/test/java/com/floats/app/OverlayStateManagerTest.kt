package com.floats.app

import android.content.SharedPreferences
import com.floats.app.data.OverlayPrefs
import com.floats.app.model.FloatingStyle
import com.floats.app.model.IconShape
import com.floats.app.model.OverlayConfig
import com.floats.app.model.OverlayState
import com.floats.app.state.OverlayStateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OverlayStateManagerTest {

    @Before
    fun setUp() {
        OverlayStateManager.dispatcher = { runnable -> runnable.run() }
        OverlayStateManager.resetForTest()
    }

    @Test
    fun addAndRemoveListener_receivesUpdatesUntilRemoved() {
        val observedStates = mutableListOf<OverlayState>()
        val observedConfigs = mutableListOf<OverlayConfig>()

        val listener = OverlayStateManager.StateListener { state, config ->
            observedStates.add(state)
            observedConfigs.add(config)
        }

        OverlayStateManager.addListener(listener)
        assertEquals(1, observedStates.size)
        assertFalse(observedStates.last().isServiceRunning)

        OverlayStateManager.setServiceRunning(true)
        assertEquals(2, observedStates.size)
        assertTrue(observedStates.last().isServiceRunning)

        OverlayStateManager.updateConfig(
            OverlayConfig(style = FloatingStyle.NEON_EDGE, gridColumns = 5)
        )
        assertEquals(3, observedConfigs.size)
        assertEquals(FloatingStyle.NEON_EDGE, observedConfigs.last().style)
        assertEquals(5, observedConfigs.last().gridColumns)

        OverlayStateManager.removeListener(listener)
        OverlayStateManager.setServiceRunning(false)
        assertEquals(3, observedStates.size)
    }

    @Test
    fun overlayConfigValidated_clampsOutOfBoundsValues() {
        val invalid = OverlayConfig(
            iconSizeLevel = 99,
            floatingBubbleSizeLevel = -5,
            iconShape = IconShape.fromName("unknown_shape"),
            customIconPath = "   ",
            customBgPath = " content://bg/1 ",
            glassBlurLevel = 42,
            gridColumns = 1,
            showAppLabels = false,
            style = FloatingStyle.fromName("invalid_style"),
            bubbleX = -100,
            bubbleY = 99999,
            selectedPackages = listOf("com.a", " ", "com.a", "com.b")
        ).validated()

        assertEquals(OverlayConfig.MAX_ICON_SIZE_LEVEL, invalid.iconSizeLevel)
        assertEquals(OverlayConfig.MIN_BUBBLE_SIZE_LEVEL, invalid.floatingBubbleSizeLevel)
        assertEquals(IconShape.SQUIRCLE, invalid.iconShape)
        assertNull(invalid.customIconPath)
        assertEquals("content://bg/1", invalid.customBgPath)
        assertEquals(OverlayConfig.MAX_GLASS_BLUR_LEVEL, invalid.glassBlurLevel)
        assertEquals(OverlayConfig.MIN_GRID_COLUMNS, invalid.gridColumns)
        assertEquals(FloatingStyle.LIQUID_GLASS, invalid.style)
        assertEquals(0, invalid.bubbleX)
        assertEquals(OverlayConfig.MAX_COORDINATE, invalid.bubbleY)
        assertEquals(listOf("com.a", "com.b"), invalid.selectedPackages)
    }

    @Test
    fun overlayPrefs_persistsConfigPackagesIconsAndCrashTimestamp() {
        val prefs = OverlayPrefs(InMemorySharedPreferences())
        val config = OverlayConfig(
            iconSizeLevel = 4,
            floatingBubbleSizeLevel = 3,
            iconShape = IconShape.ROUND,
            customBgPath = "content://media/wall",
            glassBlurLevel = 8,
            gridColumns = 5,
            showAppLabels = false,
            style = FloatingStyle.CYBER_BLUE,
            bubbleX = 120,
            bubbleY = 340,
            selectedPackages = listOf("com.one", "com.two")
        )

        prefs.saveConfig(config)
        val loaded = prefs.loadConfig()
        assertEquals(config.validated(), loaded)

        prefs.saveBubblePosition(55, 88)
        val afterBubble = prefs.loadConfig()
        assertEquals(55, afterBubble.bubbleX)
        assertEquals(88, afterBubble.bubbleY)

        prefs.saveCustomIconUri("com.one", "content://icons/one")
        assertEquals("content://icons/one", prefs.loadCustomIconUri("com.one"))

        prefs.setLastCrashTimestamp(1734800000L)
        assertEquals(1734800000L, prefs.getLastCrashTimestamp())
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            defValues
        override fun getInt(key: String?, defValue: Int): Int =
            (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long =
            (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float =
            (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) = Unit

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply {
                if (key != null) pending[key] = value
            }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = this
            override fun putInt(key: String?, value: Int) = apply {
                if (key != null) pending[key] = value
            }
            override fun putLong(key: String?, value: Long) = apply {
                if (key != null) pending[key] = value
            }
            override fun putFloat(key: String?, value: Float) = apply {
                if (key != null) pending[key] = value
            }
            override fun putBoolean(key: String?, value: Boolean) = apply {
                if (key != null) pending[key] = value
            }
            override fun remove(key: String?) = apply {
                if (key != null) removals.add(key)
            }
            override fun clear() = apply { clearAll = true }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                data.putAll(pending)
            }
        }
    }
}
