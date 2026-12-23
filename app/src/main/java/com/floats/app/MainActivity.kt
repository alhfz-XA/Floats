package com.floats.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.floats.app.data.AppRepository
import com.floats.app.data.OverlayPrefs
import com.floats.app.databinding.ActivityMainBinding
import com.floats.app.model.FloatingStyle
import com.floats.app.model.IconShape
import com.floats.app.model.OverlayConfig
import com.floats.app.model.OverlayState
import com.floats.app.service.FloatingService
import com.floats.app.state.OverlayStateManager
import com.floats.app.ui.AppSelectorAdapter
import com.floats.app.util.IconProcessor
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: OverlayPrefs
    private lateinit var repository: AppRepository
    private lateinit var selectorAdapter: AppSelectorAdapter

    private val bgExecutor = Executors.newSingleThreadExecutor()
    private var pendingIconTargetPackage: String? = null
    private var isSelectorLoaded = false

    private val stateListener = OverlayStateManager.StateListener { state, config ->
        runOnUiThread { renderState(state, config) }
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { startFloatingServiceInternal() }

    private val pickBubbleIconLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            persistUriPermissionSafely(uri)
            val updated = prefs.loadConfig().copy(customIconPath = uri.toString()).validated()
            saveAndBroadcast(updated)
        }
    }

    private val pickAppIconLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val targetPkg = pendingIconTargetPackage
        pendingIconTargetPackage = null
        if (uri != null && !targetPkg.isNullOrBlank()) {
            persistUriPermissionSafely(uri)
            prefs.saveCustomIconUri(targetPkg, uri.toString())
            loadAppsAsync()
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

        setupControls()
        setupSelector()
        renderState(OverlayStateManager.currentState, initialConfig)
    }

    override fun onStart() {
        super.onStart()
        OverlayStateManager.addListener(stateListener)
    }

    override fun onStop() {
        OverlayStateManager.removeListener(stateListener)
        super.onStop()
    }

    override fun onDestroy() {
        bgExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun setupControls() {
        binding.btnToggleOverlay.setOnClickListener { toggleFloatingService() }

        binding.btnManageApps.setOnClickListener {
            val show = binding.selectorSection.visibility != View.VISIBLE
            binding.selectorSection.visibility = if (show) View.VISIBLE else View.GONE
            if (show && !isSelectorLoaded) {
                loadAppsAsync()
            }
        }

        binding.btnPickBubbleIcon.setOnClickListener {
            pickBubbleIconLauncher.launch(arrayOf("image/*"))
        }

        binding.btnResetBubbleIcon.setOnClickListener {
            val updated = prefs.loadConfig().copy(customIconPath = null).validated()
            saveAndBroadcast(updated)
        }

        binding.seekAutoHide.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val seconds = progress + 1 // 1..10
                binding.tvAutoHideValue.text = "$seconds dtk"
                if (fromUser) {
                    val updated = prefs.loadConfig().copy(autoHideDelaySeconds = seconds).validated()
                    saveAndBroadcast(updated)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        binding.seekIdleAlpha.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val percent = progress + 10 // 10..80
                binding.tvIdleAlphaValue.text = "$percent%"
                if (fromUser) {
                    val updated = prefs.loadConfig().copy(idleAlphaPercent = percent).validated()
                    saveAndBroadcast(updated)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        binding.btnCycleStyle.setOnClickListener {
            val styles = FloatingStyle.entries
            val current = prefs.loadConfig()
            val next = styles[(current.style.ordinal + 1) % styles.size]
            saveAndBroadcast(current.copy(style = next).validated())
        }

        binding.btnCycleShape.setOnClickListener {
            val shapes = IconShape.entries
            val current = prefs.loadConfig()
            val next = shapes[(current.iconShape.ordinal + 1) % shapes.size]
            saveAndBroadcast(current.copy(iconShape = next).validated())
            if (isSelectorLoaded) loadAppsAsync()
        }
    }

    private fun setupSelector() {
        selectorAdapter = AppSelectorAdapter(
            onToggleApp = { app, isSelected ->
                val list = prefs.loadSelectedPackages().toMutableList()
                if (isSelected) {
                    if (!list.contains(app.packageName)) list.add(app.packageName)
                } else {
                    list.remove(app.packageName)
                }
                prefs.saveSelectedPackages(list)
                saveAndBroadcast(prefs.loadConfig().copy(selectedPackages = list).validated())
            },
            onPickCustomIcon = { app ->
                pendingIconTargetPackage = app.packageName
                pickAppIconLauncher.launch(arrayOf("image/*"))
            }
        )

        binding.rvAppSelector.layoutManager = LinearLayoutManager(this)
        binding.rvAppSelector.adapter = selectorAdapter
        binding.rvAppSelector.setHasFixedSize(true)

        binding.etSearchApps.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                selectorAdapter.filter(s?.toString().orEmpty())
            }
        })
    }

    private fun loadAppsAsync() {
        val shape = prefs.loadConfig().iconShape
        bgExecutor.execute {
            val apps = repository.loadLaunchableApps(shape)
            runOnUiThread {
                isSelectorLoaded = true
                selectorAdapter.submitList(apps)
            }
        }
    }

    private fun renderState(state: OverlayState, config: OverlayConfig) {
        if (state.isServiceRunning) {
            binding.tvServiceStatus.text = getString(R.string.status_service_running)
            binding.btnToggleOverlay.text = getString(R.string.action_stop_service)
        } else {
            binding.tvServiceStatus.text = getString(R.string.status_service_stopped)
            binding.btnToggleOverlay.text = getString(R.string.action_start_service)
        }

        binding.tvAutoHideValue.text = "${config.autoHideDelaySeconds} dtk"
        binding.seekAutoHide.progress = (config.autoHideDelaySeconds - 1).coerceIn(0, 9)

        binding.tvIdleAlphaValue.text = "${config.idleAlphaPercent}%"
        binding.seekIdleAlpha.progress = (config.idleAlphaPercent - 10).coerceIn(0, 70)

        binding.btnCycleStyle.text = "Style: ${config.style.name}"
        binding.btnCycleShape.text = "Bentuk Ikon: ${config.iconShape.name}"

        val preview = if (!config.customIconPath.isNullOrBlank()) {
            IconProcessor.loadMaskedDrawable(this, config.customIconPath, null, config.iconShape)
        } else {
            null
        }
        binding.ivPreviewBubble.setImageDrawable(preview)
    }

    private fun saveAndBroadcast(config: OverlayConfig) {
        prefs.saveConfig(config)
        OverlayStateManager.updateConfig(config)
        sendServiceAction(FloatingService.ACTION_RELOAD_CONFIG)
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

    private fun persistUriPermissionSafely(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // OEM provider may reject persistable grant.
        }
    }
}
