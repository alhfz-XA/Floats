package com.floats.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.BitmapDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.floats.app.data.AppRepository
import com.floats.app.data.OverlayPrefs
import com.floats.app.databinding.ActivityMainBinding
import com.floats.app.model.AppInfo
import com.floats.app.model.FloatingStyle
import com.floats.app.model.IconShape
import com.floats.app.model.OverlayConfig
import com.floats.app.model.OverlayState
import com.floats.app.service.FloatingService
import com.floats.app.state.OverlayStateManager
import com.floats.app.ui.AppSelectorAdapter
import com.floats.app.util.FreeformLauncher
import com.floats.app.util.IconProcessor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: OverlayPrefs
    private lateinit var repository: AppRepository

    private var cachedApps: List<AppInfo> = emptyList()
    private var pendingIconTargetPackage: String? = null
    private var localTorchActive = false
    private var localDndActive = false
    private var localWifiHighlight = true
    private val localNotifications = mutableListOf(
        "Floats — Mode privasi lokal aktif (zero telemetry).",
        "Tip: Ketuk Dynamic Island atau Control Center untuk kontrol cepat."
    )

    private val stateListener = OverlayStateManager.StateListener { state, config ->
        runOnUiThread {
            renderState(state, config)
        }
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        startFloatingServiceInternal()
    }

    private val pickBackgroundLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            persistUriPermissionSafely(uri)
            val updated = prefs.loadConfig().copy(customBgPath = uri.toString()).validated()
            prefs.saveConfig(updated)
            OverlayStateManager.updateConfig(updated)
            sendServiceAction(FloatingService.ACTION_RELOAD_CONFIG)
        }
    }

    private val pickCustomIconLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val targetPkg = pendingIconTargetPackage
        pendingIconTargetPackage = null
        if (uri != null && !targetPkg.isNullOrBlank()) {
            persistUriPermissionSafely(uri)
            prefs.saveCustomIconUri(targetPkg, uri.toString())
            reloadAppsAndRender()
            sendServiceAction(FloatingService.ACTION_RELOAD_CONFIG)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = OverlayPrefs(this)
        repository = AppRepository(this, prefs)

        val initialConfig = prefs.loadConfig()
        OverlayStateManager.updateConfig(initialConfig)

        setupShellInteractions()
        setupControlCenter()
        setupLockScreen()
        setupNotificationCenter()
        setupSpotlightAndLibrary()
        updateClockTexts()

        cachedApps = repository.loadLaunchableApps(initialConfig.iconShape)
        runOnUiThread {
            renderState(OverlayStateManager.currentState, OverlayStateManager.currentConfig)
        }
    }

    override fun onStart() {
        super.onStart()
        OverlayStateManager.addListener(stateListener)
        updateClockTexts()
        runOnUiThread {
            renderState(OverlayStateManager.currentState, OverlayStateManager.currentConfig)
        }
    }

    override fun onStop() {
        OverlayStateManager.removeListener(stateListener)
        super.onStop()
    }

    private fun setupShellInteractions() {
        binding.dynamicIslandPill.setOnClickListener {
            toggleFloatingService()
        }

        binding.tvStatusRight.setOnClickListener {
            binding.controlCenterOverlay.visibility = View.VISIBLE
        }

        binding.tvStatusTime.setOnClickListener {
            renderNotificationList()
            binding.notificationCenterOverlay.visibility = View.VISIBLE
        }

        binding.spotlightTrigger.setOnClickListener {
            openAppLibrary()
        }

        binding.btnAppHostClose.setOnClickListener {
            binding.appHostOverlay.visibility = View.GONE
        }

        binding.homeIndicatorArea.setOnClickListener {
            binding.appLibraryOverlay.visibility = View.GONE
            binding.appHostOverlay.visibility = View.GONE
            binding.controlCenterOverlay.visibility = View.GONE
            binding.notificationCenterOverlay.visibility = View.GONE
            binding.lockScreenOverlay.visibility = View.GONE
        }
    }

    private fun setupSpotlightAndLibrary() {
        binding.btnCloseLibrary.setOnClickListener {
            binding.appLibraryOverlay.visibility = View.GONE
        }

        binding.etSpotlightSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                renderLibraryList(s?.toString().orEmpty())
            }
        })
    }

    private fun setupLockScreen() {
        binding.btnUnlockArea.setOnClickListener {
            binding.lockScreenOverlay.visibility = View.GONE
        }
        binding.btnLockTorch.setOnClickListener {
            localTorchActive = !localTorchActive
            binding.tvLockStatus.text = if (localTorchActive) "Senter (indikator lokal) aktif" else "Terkunci"
        }
        binding.btnLockCamera.setOnClickListener {
            binding.lockScreenOverlay.visibility = View.GONE
            openInternalHost("Kamera Cepat", "Pratinjau lokal aman tanpa izin kamera paksa.")
        }
    }

    private fun setupNotificationCenter() {
        binding.btnCloseNotifCenter.setOnClickListener {
            binding.notificationCenterOverlay.visibility = View.GONE
        }
        binding.btnClearNotifs.setOnClickListener {
            localNotifications.clear()
            renderNotificationList()
        }
    }

    private fun setupControlCenter() {
        binding.btnCloseControlCenter.setOnClickListener {
            binding.controlCenterOverlay.visibility = View.GONE
        }

        binding.btnCcWifi.setOnClickListener {
            localWifiHighlight = !localWifiHighlight
            binding.btnCcWifi.alpha = if (localWifiHighlight) 1.0f else 0.55f
            runCatching { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        }

        binding.btnCcTorch.setOnClickListener {
            localTorchActive = !localTorchActive
            binding.btnCcTorch.alpha = if (localTorchActive) 1.0f else 0.55f
            binding.tvIslandText.text = if (localTorchActive) "Torch ON" else getString(R.string.app_name)
        }

        binding.btnCcDnd.setOnClickListener {
            localDndActive = !localDndActive
            binding.btnCcDnd.alpha = if (localDndActive) 1.0f else 0.55f
            binding.tvIslandText.text = if (localDndActive) "Focus DND" else getString(R.string.app_name)
        }

        binding.btnCcLock.setOnClickListener {
            binding.controlCenterOverlay.visibility = View.GONE
            binding.lockScreenOverlay.visibility = View.VISIBLE
            updateClockTexts()
        }

        binding.btnCcCalc.setOnClickListener {
            binding.controlCenterOverlay.visibility = View.GONE
            openInternalHost("Kalkulator Mini", "Gunakan host internal Floats untuk utilitas lokal cepat.")
        }

        binding.btnCcClock.setOnClickListener {
            binding.controlCenterOverlay.visibility = View.GONE
            val now = SimpleDateFormat("EEEE, dd MMM yyyy • HH:mm:ss", Locale.getDefault()).format(Date())
            openInternalHost("Jam Sistem", now)
        }

        binding.btnCcCamera.setOnClickListener {
            binding.controlCenterOverlay.visibility = View.GONE
            openAppSelectorHost()
        }

        binding.btnCcSettings.setOnClickListener {
            binding.controlCenterOverlay.visibility = View.GONE
            openSettingsHost()
        }

        binding.seekBrightness.max = 100
        binding.seekBrightness.progress = 75
        binding.tvBrightnessValue.text = "75%"
        binding.seekBrightness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val clamped = progress.coerceIn(10, 100)
                binding.tvBrightnessValue.text = "$clamped%"
                val lp = window.attributes
                lp.screenBrightness = clamped / 100f
                window.attributes = lp
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        val audioManager = getSystemService(AUDIO_SERVICE) as? AudioManager
        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
        val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 7
        binding.seekVolume.max = maxVol
        binding.seekVolume.progress = curVol
        binding.tvVolumeValue.text = "${(curVol * 100) / maxVol}%"
        binding.seekVolume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                binding.tvVolumeValue.text = "${(progress * 100) / maxVol}%"
                if (fromUser) {
                    runCatching {
                        audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0)
                    }
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
    }

    private fun renderState(state: OverlayState, config: OverlayConfig) {
        val statusText = if (state.isServiceRunning) {
            getString(R.string.status_service_running)
        } else {
            getString(R.string.status_service_stopped)
        }
        binding.tvIslandIcon.text = if (state.isServiceRunning) "●" else "○"
        binding.tvIslandText.text = statusText

        applyCustomWallpaper(config.customBgPath)
        renderWidgets(state, config)
        renderHomeGrid(config)
        renderDock(config)
    }

    private fun applyCustomWallpaper(customBgPath: String?) {
        if (customBgPath.isNullOrBlank()) {
            binding.homeContainer.setBackgroundColor(
                ContextCompat.getColor(this, R.color.ios_wallpaper_dark)
            )
            return
        }
        val bitmap = IconProcessor.decodeSafeBitmap(this, Uri.parse(customBgPath), 1080)
        if (bitmap != null) {
            binding.homeContainer.background = BitmapDrawable(resources, bitmap)
        } else {
            binding.homeContainer.setBackgroundColor(
                ContextCompat.getColor(this, R.color.ios_wallpaper_dark)
            )
        }
    }

    private fun renderWidgets(state: OverlayState, config: OverlayConfig) {
        binding.widgetContainer.removeAllViews()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 24, 32, 24)
            setBackgroundResource(R.drawable.bg_surface_card)
        }

        val title = TextView(this).apply {
            text = "${getString(R.string.app_name)} • ${config.style.name.replace('_', ' ')}"
            setTextColor(ContextCompat.getColor(context, R.color.ios_text_primary))
            textSize = 16f
        }

        val subtitle = TextView(this).apply {
            text = if (state.isServiceRunning) {
                getString(R.string.status_service_running)
            } else {
                getString(R.string.status_service_stopped)
            }
            setTextColor(ContextCompat.getColor(context, R.color.ios_text_secondary))
            textSize = 13f
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 16, 0, 0)
        }

        val btnToggle = Button(this).apply {
            text = if (state.isServiceRunning) {
                getString(R.string.action_stop_service)
            } else {
                getString(R.string.action_start_service)
            }
            setBackgroundResource(R.drawable.bg_liquid_glass_button)
            setTextColor(ContextCompat.getColor(context, R.color.ios_text_primary))
            setOnClickListener { toggleFloatingService() }
        }

        val btnApps = Button(this).apply {
            text = getString(R.string.select_apps_title)
            setBackgroundResource(R.drawable.bg_liquid_glass_button)
            setTextColor(ContextCompat.getColor(context, R.color.ios_text_primary))
            setOnClickListener { openAppSelectorHost() }
        }

        val btnSettings = Button(this).apply {
            text = getString(R.string.settings_title)
            setBackgroundResource(R.drawable.bg_liquid_glass_button)
            setTextColor(ContextCompat.getColor(context, R.color.ios_text_primary))
            setOnClickListener { openSettingsHost() }
        }

        val btnParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = 12
        }
        row.addView(btnToggle, btnParams)
        row.addView(btnApps, btnParams)
        row.addView(btnSettings, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        card.addView(title)
        card.addView(subtitle)
        card.addView(row)
        binding.widgetContainer.addView(card)
    }

    private fun renderHomeGrid(config: OverlayConfig) {
        binding.appGridContainer.removeAllViews()
        val apps = if (cachedApps.isEmpty()) repository.loadLaunchableApps(config.iconShape) else cachedApps
        val displayApps = apps.take(config.gridColumns * 3)

        val cols = config.gridColumns.coerceIn(2, 6)
        var index = 0
        while (index < displayApps.size) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                weightSum = cols.toFloat()
                setPadding(0, 8, 0, 8)
            }
            for (c in 0 until cols) {
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(8, 8, 8, 8)
                }
                if (index < displayApps.size) {
                    val app = displayApps[index]
                    val iconSizePx = ((38 + config.iconSizeLevel * 6) * resources.displayMetrics.density).toInt()
                    val iv = ImageView(this).apply {
                        setImageDrawable(app.icon)
                        layoutParams = LinearLayout.LayoutParams(iconSizePx, iconSizePx)
                    }
                    cell.addView(iv)
                    if (config.showAppLabels) {
                        val tv = TextView(this).apply {
                            text = app.label
                            maxLines = 1
                            textSize = 11f
                            gravity = Gravity.CENTER
                            setTextColor(ContextCompat.getColor(context, R.color.ios_text_primary))
                        }
                        cell.addView(tv)
                    }
                    cell.setOnClickListener {
                        FreeformLauncher.launchApp(this, app.packageName, preferFreeform = true)
                    }
                    index++
                }
                row.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            binding.appGridContainer.addView(row)
        }
    }

    private fun renderDock(config: OverlayConfig) {
        binding.dockContainer.removeAllViews()
        val selected = repository.loadSelectedApps(config.iconShape).take(4)
        for (app in selected) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(12, 8, 12, 8)
            }
            val iconPx = ((42 + config.iconSizeLevel * 4) * resources.displayMetrics.density).toInt()
            val iv = ImageView(this).apply {
                setImageDrawable(app.icon)
                layoutParams = LinearLayout.LayoutParams(iconPx, iconPx)
            }
            item.addView(iv)
            item.setOnClickListener {
                FreeformLauncher.launchApp(this, app.packageName, preferFreeform = true)
            }
            binding.dockContainer.addView(
                item,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
    }

    private fun openAppLibrary() {
        binding.etSpotlightSearch.setText("")
        renderLibraryList("")
        binding.appLibraryOverlay.visibility = View.VISIBLE
    }

    private fun renderLibraryList(query: String) {
        binding.libraryContentContainer.removeAllViews()
        val lower = query.trim().lowercase()
        val filtered = if (lower.isEmpty()) {
            cachedApps
        } else {
            cachedApps.filter {
                it.label.lowercase().contains(lower) || it.packageName.lowercase().contains(lower)
            }
        }

        for (app in filtered) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(16, 14, 16, 14)
                setBackgroundResource(R.drawable.bg_surface_card)
            }
            val iv = ImageView(this).apply {
                setImageDrawable(app.icon)
                layoutParams = LinearLayout.LayoutParams(96, 96)
            }
            val tv = TextView(this).apply {
                text = app.label
                textSize = 15f
                setPadding(24, 0, 0, 0)
                setTextColor(ContextCompat.getColor(context, R.color.ios_text_primary))
            }
            row.addView(iv)
            row.addView(tv)
            row.setOnClickListener {
                binding.appLibraryOverlay.visibility = View.GONE
                FreeformLauncher.launchApp(this, app.packageName, preferFreeform = true)
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12 }
            binding.libraryContentContainer.addView(row, lp)
        }
    }

    private fun openAppSelectorHost() {
        binding.tvAppHostTitle.text = getString(R.string.select_apps_title)
        binding.appHostBody.removeAllViews()

        val rv = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
        }
        val adapter = AppSelectorAdapter(
            onToggleApp = { app, isSelected ->
                val current = prefs.loadSelectedPackages().toMutableList()
                if (isSelected) {
                    if (!current.contains(app.packageName)) current.add(app.packageName)
                } else {
                    current.remove(app.packageName)
                }
                prefs.saveSelectedPackages(current)
                val updated = prefs.loadConfig().copy(selectedPackages = current).validated()
                prefs.saveConfig(updated)
                OverlayStateManager.updateConfig(updated)
                sendServiceAction(FloatingService.ACTION_RELOAD_CONFIG)
            },
            onPickCustomIcon = { app ->
                pendingIconTargetPackage = app.packageName
                pickCustomIconLauncher.launch(arrayOf("image/*"))
            }
        )
        rv.adapter = adapter
        cachedApps = repository.loadLaunchableApps(prefs.loadConfig().iconShape)
        adapter.submitList(cachedApps)

        binding.appHostBody.addView(
            rv,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        )
        binding.appHostOverlay.visibility = View.VISIBLE
    }

    private fun openSettingsHost() {
        binding.tvAppHostTitle.text = getString(R.string.settings_title)
        binding.appHostBody.removeAllViews()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 8, 8, 8)
        }
        val config = prefs.loadConfig()

        val btnCycleStyle = Button(this).apply {
            text = "Style: ${config.style.name}"
            setBackgroundResource(R.drawable.bg_liquid_glass_button)
            setTextColor(ContextCompat.getColor(context, R.color.ios_text_primary))
            setOnClickListener {
                val styles = FloatingStyle.entries
                val next = styles[(prefs.loadConfig().style.ordinal + 1) % styles.size]
                val updated = prefs.loadConfig().copy(style = next).validated()
                prefs.saveConfig(updated)
                OverlayStateManager.updateConfig(updated)
                sendServiceAction(FloatingService.ACTION_RELOAD_CONFIG)
                text = "Style: ${next.name}"
            }
        }

        val btnCycleShape = Button(this).apply {
            text = "Bentuk Ikon: ${config.iconShape.name}"
            setBackgroundResource(R.drawable.bg_liquid_glass_button)
            setTextColor(ContextCompat.getColor(context, R.color.ios_text_primary))
            setOnClickListener {
                val shapes = IconShape.entries
                val next = shapes[(prefs.loadConfig().iconShape.ordinal + 1) % shapes.size]
                val updated = prefs.loadConfig().copy(iconShape = next).validated()
                prefs.saveConfig(updated)
                OverlayStateManager.updateConfig(updated)
                reloadAppsAndRender()
                sendServiceAction(FloatingService.ACTION_RELOAD_CONFIG)
                text = "Bentuk Ikon: ${next.name}"
            }
        }

        val btnPickBg = Button(this).apply {
            text = "Pilih Wallpaper Lokal (URI Persisten)"
            setBackgroundResource(R.drawable.bg_liquid_glass_button)
            setTextColor(ContextCompat.getColor(context, R.color.ios_text_primary))
            setOnClickListener { pickBackgroundLauncher.launch(arrayOf("image/*")) }
        }

        val btnResetBg = Button(this).apply {
            text = "Reset Wallpaper Default"
            setBackgroundResource(R.drawable.bg_liquid_glass_button)
            setTextColor(ContextCompat.getColor(context, R.color.ios_text_primary))
            setOnClickListener {
                val updated = prefs.loadConfig().copy(customBgPath = null).validated()
                prefs.saveConfig(updated)
                OverlayStateManager.updateConfig(updated)
            }
        }

        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 16 }

        container.addView(btnCycleStyle, lp)
        container.addView(btnCycleShape, lp)
        container.addView(btnPickBg, lp)
        container.addView(btnResetBg, lp)

        binding.appHostBody.addView(container)
        binding.appHostOverlay.visibility = View.VISIBLE
    }

    private fun openInternalHost(title: String, message: String) {
        binding.tvAppHostTitle.text = title
        binding.appHostBody.removeAllViews()
        val tv = TextView(this).apply {
            text = message
            textSize = 15f
            setTextColor(ContextCompat.getColor(context, R.color.ios_text_primary))
            setPadding(16, 16, 16, 16)
        }
        binding.appHostBody.addView(tv)
        binding.appHostOverlay.visibility = View.VISIBLE
    }

    private fun renderNotificationList() {
        binding.notifListContainer.removeAllViews()
        if (localNotifications.isEmpty()) {
            val empty = TextView(this).apply {
                text = "Tidak ada notifikasi lokal."
                setTextColor(ContextCompat.getColor(context, R.color.ios_text_secondary))
                setPadding(16, 16, 16, 16)
            }
            binding.notifListContainer.addView(empty)
            return
        }
        for (item in localNotifications) {
            val tv = TextView(this).apply {
                text = item
                setTextColor(ContextCompat.getColor(context, R.color.ios_text_primary))
                setBackgroundResource(R.drawable.bg_surface_card)
                setPadding(24, 20, 24, 20)
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12 }
            binding.notifListContainer.addView(tv, lp)
        }
    }

    private fun toggleFloatingService() {
        if (OverlayStateManager.currentState.isServiceRunning) {
            sendServiceAction(FloatingService.ACTION_STOP)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.toast_overlay_permission_required, Toast.LENGTH_LONG).show()
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            runCatching { startActivity(intent) }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startFloatingServiceInternal()
        }
    }

    private fun startFloatingServiceInternal() {
        val intent = Intent(this, FloatingService::class.java).apply {
            action = FloatingService.ACTION_START
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun sendServiceAction(actionName: String) {
        val intent = Intent(this, FloatingService::class.java).apply {
            action = actionName
        }
        if (actionName == FloatingService.ACTION_START) {
            ContextCompat.startForegroundService(this, intent)
        } else {
            runCatching { startService(intent) }
        }
    }

    private fun reloadAppsAndRender() {
        val config = prefs.loadConfig()
        cachedApps = repository.loadLaunchableApps(config.iconShape)
        renderState(OverlayStateManager.currentState, config)
    }

    private fun persistUriPermissionSafely(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // OEM document provider may reject persistable grant; fallback safely.
        }
    }

    private fun updateClockTexts() {
        val now = Date()
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        val dateFmt = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now)
        binding.tvStatusTime.text = timeFmt
        binding.tvLockTime.text = timeFmt
        binding.tvLockDate.text = dateFmt
    }
}
