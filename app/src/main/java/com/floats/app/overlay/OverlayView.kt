package com.floats.app.overlay

import android.content.Context
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import androidx.recyclerview.widget.GridLayoutManager
import com.floats.app.R
import com.floats.app.databinding.OverlayFloatingRootBinding
import com.floats.app.model.AppInfo
import com.floats.app.model.FloatingStyle
import com.floats.app.model.OverlayConfig
import com.floats.app.ui.AppDockAdapter
import kotlin.math.abs

class OverlayView(
    context: Context,
    initialConfig: OverlayConfig,
    private val onAppLaunch: (AppInfo) -> Unit,
    private val onBubbleDrag: (dx: Int, dy: Int) -> Unit,
    private val onBubbleDragEnd: () -> Unit,
    private val onOpenMainApp: () -> Unit
) {

    private val binding = OverlayFloatingRootBinding.inflate(LayoutInflater.from(context))
    val rootView: View get() = binding.root

    private var config: OverlayConfig = initialConfig.validated()
    private var isExpanded: Boolean = false
    private val dockAdapter = AppDockAdapter(
        config = config,
        onAppClick = { app ->
            collapsePanel()
            onAppLaunch(app)
        }
    )

    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var isDragging = false

    init {
        binding.rvOverlayDock.adapter = dockAdapter
        binding.rvOverlayDock.layoutManager = GridLayoutManager(context, config.gridColumns)

        binding.btnCollapseOverlay.setOnClickListener { collapsePanel() }
        binding.btnOpenFloatsHome.setOnClickListener {
            collapsePanel()
            onOpenMainApp()
        }

        setupBubbleTouch()
        applyConfig(config)
    }

    private fun setupBubbleTouch() {
        val touchSlop = 12
        binding.floatingBubble.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val totalDx = abs(event.rawX - downRawX)
                    val totalDy = abs(event.rawY - downRawY)
                    if (!isDragging && (totalDx > touchSlop || totalDy > touchSlop)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val dx = (event.rawX - lastRawX).toInt()
                        val dy = (event.rawY - lastRawY).toInt()
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        onBubbleDrag(dx, dy)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (isDragging) {
                        onBubbleDragEnd()
                    } else {
                        togglePanel()
                    }
                    isDragging = false
                    true
                }
                else -> false
            }
        }
    }

    fun applyConfig(newConfig: OverlayConfig) {
        config = newConfig.validated()
        val context = rootView.context

        val bubbleDp = 44 + (config.floatingBubbleSizeLevel * 6)
        val bubblePx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            bubbleDp.toFloat(),
            context.resources.displayMetrics
        ).toInt()

        val bubbleParams = binding.floatingBubble.layoutParams
        bubbleParams.width = bubblePx
        bubbleParams.height = bubblePx
        binding.floatingBubble.layoutParams = bubbleParams

        val bgRes = when (config.style) {
            FloatingStyle.LIQUID_GLASS -> R.drawable.bg_dock_liquid_glass
            FloatingStyle.MONOCHROME -> R.drawable.bg_dock_monochrome
            FloatingStyle.CLASSIC -> R.drawable.bg_dock_classic
            FloatingStyle.FROSTED_WHITE -> R.drawable.bg_dock_frosted_white
            FloatingStyle.NEON_EDGE -> R.drawable.bg_dock_neon_edge
            FloatingStyle.SUNSET_GLOW -> R.drawable.bg_dock_sunset_glow
            FloatingStyle.CYBER_BLUE -> R.drawable.bg_dock_cyber_blue
        }
        binding.overlayDockPanel.setBackgroundResource(bgRes)
        val alphaFactor = (0.76f + (config.glassBlurLevel * 0.022f)).coerceIn(0.76f, 0.98f)
        binding.overlayDockPanel.alpha = alphaFactor

        val layoutManager = binding.rvOverlayDock.layoutManager as? GridLayoutManager
        if (layoutManager == null || layoutManager.spanCount != config.gridColumns) {
            binding.rvOverlayDock.layoutManager = GridLayoutManager(context, config.gridColumns)
        }
    }

    fun updateApps(apps: List<AppInfo>) {
        dockAdapter.submitList(apps, config)
    }

    fun togglePanel() {
        if (isExpanded) collapsePanel() else expandPanel()
    }

    fun expandPanel() {
        isExpanded = true
        binding.overlayDockPanel.visibility = View.VISIBLE
        binding.floatingBubble.visibility = View.GONE
    }

    fun collapsePanel() {
        isExpanded = false
        binding.overlayDockPanel.visibility = View.GONE
        binding.floatingBubble.visibility = View.VISIBLE
    }
}
