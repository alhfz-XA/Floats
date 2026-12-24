package com.floats.app.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import androidx.recyclerview.widget.GridLayoutManager
import com.floats.app.databinding.OverlayFloatingRootBinding
import com.floats.app.model.AppInfo
import com.floats.app.model.OverlayConfig
import com.floats.app.ui.AppDockAdapter
import com.floats.app.util.IconProcessor
import kotlin.math.abs

class OverlayView(
    context: Context,
    initialConfig: OverlayConfig,
    private val onAppLaunch: (AppInfo) -> Unit,
    private val onBubbleDrag: (dx: Int, dy: Int) -> Unit,
    private val onBubbleDragEnd: () -> Unit,
    private val onExpandedChanged: (Boolean) -> Unit,
    private val onOpenMainApp: () -> Unit,
    private val onUserInteraction: () -> Unit
) {

    private val binding = OverlayFloatingRootBinding.inflate(LayoutInflater.from(context))
    val rootView: View get() = binding.root
    val bubbleView: View get() = binding.floatingBubble

    private var config: OverlayConfig = initialConfig.validated()
    var isExpanded: Boolean = false
        private set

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
        binding.rvOverlayDock.setHasFixedSize(true)

        binding.btnOpenFloatsHome.setOnClickListener {
            collapsePanel()
            onOpenMainApp()
        }

        setupBubbleTouch()
        applyConfig(config)
    }

    private fun setupBubbleTouch() {
        val touchSlop = 10
        binding.floatingBubble.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    onUserInteraction()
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
                        if (dx != 0 || dy != 0) {
                            lastRawX = event.rawX
                            lastRawY = event.rawY
                            onBubbleDrag(dx, dy)
                        }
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
                    onUserInteraction()
                    true
                }
                else -> false
            }
        }
    }

    fun applyConfig(newConfig: OverlayConfig) {
        config = newConfig.validated()
        val context = rootView.context
        val density = context.resources.displayMetrics.density

        val bubbleDp = 44 + (config.floatingBubbleSizeLevel * 6)
        val bubblePx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            bubbleDp.toFloat(),
            context.resources.displayMetrics
        ).toInt()

        val bubbleParams = binding.floatingBubble.layoutParams
        if (bubbleParams.width != bubblePx || bubbleParams.height != bubblePx) {
            bubbleParams.width = bubblePx
            bubbleParams.height = bubblePx
            binding.floatingBubble.layoutParams = bubbleParams
        }

        val customDrawable = if (!config.customIconPath.isNullOrBlank()) {
            IconProcessor.loadMaskedDrawable(
                context = context,
                uriString = config.customIconPath,
                fallback = null,
                shape = config.iconShape
            )
        } else {
            null
        }

        if (customDrawable != null) {
            binding.ivBubbleIcon.setImageDrawable(customDrawable)
            binding.ivBubbleIcon.visibility = View.VISIBLE
            binding.tvBubbleFallback.visibility = View.GONE
        } else {
            binding.ivBubbleIcon.setImageDrawable(null)
            binding.ivBubbleIcon.visibility = View.GONE
            binding.tvBubbleFallback.visibility = View.VISIBLE
        }

        val baseColor = config.panelColorHex
        val alphaByte = ((config.panelOpacityPercent.coerceIn(10, 100) / 100f) * 255).toInt()
        val fillColor = Color.argb(
            alphaByte,
            Color.red(baseColor),
            Color.green(baseColor),
            Color.blue(baseColor)
        )
        val borderAlpha = ((config.panelBorderPercent.coerceIn(0, 100) / 100f) * 210).toInt()
        val borderColor = Color.argb(borderAlpha, 255, 255, 255)
        val strokePx = ((config.panelBorderPercent.coerceIn(0, 100) / 100f) * 5f * density).toInt()

        val panelDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = config.panelCornerRadiusDp * density
            setColor(fillColor)
            if (strokePx > 0) {
                setStroke(strokePx, borderColor)
            }
        }
        binding.overlayDockPanel.background = panelDrawable

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val blurRadius = (config.panelBlurPercent / 100f) * 24f
            binding.overlayDockPanel.setRenderEffect(
                if (blurRadius > 0.5f) {
                    RenderEffect.createBlurEffect(
                        blurRadius,
                        blurRadius,
                        Shader.TileMode.CLAMP
                    )
                } else {
                    null
                }
            )
        }

        val layoutManager = binding.rvOverlayDock.layoutManager as? GridLayoutManager
        if (layoutManager == null || layoutManager.spanCount != config.gridColumns) {
            binding.rvOverlayDock.layoutManager = GridLayoutManager(context, config.gridColumns)
        }
    }

    fun alignSide(dockOnLeft: Boolean) {
        val container = binding.overlayContainer
        container.removeAllViews()
        val margin = (8 * rootView.context.resources.displayMetrics.density).toInt()
        val panelLp = binding.overlayDockPanel.layoutParams as LinearLayout.LayoutParams
        if (dockOnLeft) {
            panelLp.marginStart = 0
            panelLp.marginEnd = margin
            container.addView(binding.overlayDockPanel, panelLp)
            container.addView(binding.floatingBubble)
        } else {
            panelLp.marginStart = margin
            panelLp.marginEnd = 0
            container.addView(binding.floatingBubble)
            container.addView(binding.overlayDockPanel, panelLp)
        }
    }

    fun updateApps(apps: List<AppInfo>) {
        dockAdapter.submitList(apps, config)
    }

    fun setIdlePeekState(tuckedHalf: Boolean, onLeftEdge: Boolean, idleAlphaPercent: Int) {
        val bubble = binding.floatingBubble
        bubble.animate().cancel()
        if (tuckedHalf && !isExpanded) {
            val half = (bubble.width.takeIf { it > 0 } ?: 108) / 2f
            val targetX = if (onLeftEdge) -half else half
            val targetAlpha = (idleAlphaPercent.coerceIn(10, 80)) / 100f
            bubble.animate()
                .translationX(targetX)
                .alpha(targetAlpha)
                .setDuration(220)
                .start()
        } else {
            bubble.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(150)
                .start()
        }
    }

    fun togglePanel() {
        if (isExpanded) collapsePanel() else expandPanel()
    }

    fun expandPanel() {
        if (isExpanded) return
        isExpanded = true
        setIdlePeekState(tuckedHalf = false, onLeftEdge = true, idleAlphaPercent = 100)
        binding.overlayDockPanel.visibility = View.VISIBLE
        onExpandedChanged(true)
    }

    fun collapsePanel() {
        if (!isExpanded) return
        isExpanded = false
        binding.overlayDockPanel.visibility = View.GONE
        onExpandedChanged(false)
    }
}
