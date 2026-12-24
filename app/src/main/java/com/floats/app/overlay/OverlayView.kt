package com.floats.app.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import androidx.recyclerview.widget.GridLayoutManager
import com.floats.app.R
import com.floats.app.databinding.OverlayFloatingRootBinding
import com.floats.app.model.AppInfo
import com.floats.app.model.FloatingStyle
import com.floats.app.model.OverlayConfig
import com.floats.app.ui.AppDockAdapter
import com.floats.app.util.IconProcessor
import kotlin.math.abs

class OverlayView(
    private val context: Context,
    initialConfig: OverlayConfig,
    private val onAppLaunch: (AppInfo) -> Unit,
    private val onBubbleDrag: (dx: Int, dy: Int) -> Unit,
    private val onBubbleDragEnd: () -> Unit,
    private val onExpandedChanged: (Boolean) -> Unit,
    private val onOpenMainApp: () -> Unit,
    private val onUserInteraction: () -> Unit
) {

    private var currentConfig: OverlayConfig = initialConfig.validated()
    private val binding: OverlayFloatingRootBinding =
        OverlayFloatingRootBinding.inflate(LayoutInflater.from(context))

    val rootView: View = binding.root

    private val dockAdapter = AppDockAdapter(currentConfig) { app ->
        onUserInteraction()
        onAppLaunch(app)
    }

    private var dockOnLeft: Boolean = true
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var downRawX = 0f
    private var downRawY = 0f
    private var isDragging = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    var isExpanded: Boolean = false
        private set

    init {
        binding.rvOverlayDock.apply {
            layoutManager = GridLayoutManager(context, 3)
            adapter = dockAdapter
            itemAnimator = null
        }

        binding.btnOpenFloatsHome.setOnClickListener {
            onUserInteraction()
            collapsePanel()
            onOpenMainApp()
        }

        setupBubbleTouch()
        applyConfig(currentConfig)
    }

    fun updateApps(apps: List<AppInfo>) {
        val applyUpdate = {
            dockAdapter.submitList(apps, currentConfig)
            binding.rvOverlayDock.visibility = if (apps.isNotEmpty()) View.VISIBLE else View.GONE
            binding.rvOverlayDock.requestLayout()
            binding.overlayDockPanel.requestLayout()
        }
        if (rootView.isAttachedToWindow) {
            rootView.post(applyUpdate)
        } else {
            applyUpdate()
        }
    }

    fun applyConfig(config: OverlayConfig) {
        currentConfig = config.validated()
        dockAdapter.submitList(currentDockItems(), currentConfig)
        applyBubbleIcon(currentConfig)
        applyPanelStyle(currentConfig)
        setIdlePeekState(
            tuckedHalf = false,
            onLeftEdge = !dockOnLeft,
            idleAlphaPercent = currentConfig.idleAlphaPercent
        )
    }

    fun alignSide(dockOnLeft: Boolean) {
        this.dockOnLeft = dockOnLeft
        val container = binding.overlayContainer as LinearLayout
        container.removeAllViews()
        if (dockOnLeft) {
            container.addView(binding.overlayDockPanel)
            container.addView(binding.floatingBubble)
        } else {
            container.addView(binding.floatingBubble)
            container.addView(binding.overlayDockPanel)
        }
    }

    fun expandPanel() {
        if (isExpanded) return
        isExpanded = true
        onUserInteraction()
        binding.overlayDockPanel.visibility = View.VISIBLE
        binding.overlayDockPanel.alpha = 1f
        binding.overlayDockPanel.requestLayout()
        rootView.requestLayout()
        onExpandedChanged(true)
    }

    fun collapsePanel() {
        if (!isExpanded) return
        isExpanded = false
        binding.overlayDockPanel.visibility = View.GONE
        rootView.requestLayout()
        onExpandedChanged(false)
    }

    fun setIdlePeekState(tuckedHalf: Boolean, onLeftEdge: Boolean, idleAlphaPercent: Int) {
        val alpha = if (isExpanded) 1f else (idleAlphaPercent.coerceIn(10, 80) / 100f)
        binding.floatingBubble.alpha = alpha

        val bubbleWidth = binding.floatingBubble.width.takeIf { it > 0 }
            ?: dpToPx(54)
        val targetTranslationX = if (!isExpanded && tuckedHalf) {
            if (onLeftEdge) -(bubbleWidth * 0.45f) else (bubbleWidth * 0.45f)
        } else {
            0f
        }
        binding.floatingBubble.animate()
            .translationX(targetTranslationX)
            .setDuration(180L)
            .start()
    }

    private fun currentDockItems(): List<AppInfo> {
        val count = dockAdapter.itemCount
        if (count == 0) return emptyList()
        return (0 until count).mapNotNull { idx ->
            runCatching {
                val holder = binding.rvOverlayDock.findViewHolderForAdapterPosition(idx)
                null
            }.getOrNull()
        }
    }

    private fun setupBubbleTouch() {
        binding.floatingBubble.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    onUserInteraction()
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    downRawX = event.rawX
                    downRawY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - lastRawX).toInt()
                    val dy = (event.rawY - lastRawY).toInt()
                    if (!isDragging &&
                        (abs(event.rawX - downRawX) > touchSlop || abs(event.rawY - downRawY) > touchSlop)
                    ) {
                        isDragging = true
                        if (isExpanded) collapsePanel()
                    }
                    if (isDragging) {
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        onBubbleDrag(dx, dy)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (isDragging) {
                        isDragging = false
                        onBubbleDragEnd()
                    } else {
                        if (isExpanded) collapsePanel() else expandPanel()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    isDragging = false
                    onBubbleDragEnd()
                    true
                }
                else -> false
            }
        }
    }

    private fun applyBubbleIcon(config: OverlayConfig) {
        val customPath = config.customIconPath
        if (!customPath.isNullOrBlank()) {
            val drawable = IconProcessor.loadMaskedDrawable(
                context = context,
                uriString = Uri.parse(customPath).toString(),
                fallback = null,
                shape = config.iconShape
            )
            if (drawable != null) {
                binding.ivBubbleIcon.setImageDrawable(drawable)
                binding.ivBubbleIcon.visibility = View.VISIBLE
                binding.tvBubbleFallback.visibility = View.GONE
                return
            }
        }
        binding.ivBubbleIcon.setImageDrawable(null)
        binding.ivBubbleIcon.visibility = View.GONE
        binding.tvBubbleFallback.visibility = View.VISIBLE
    }

    private fun applyPanelStyle(config: OverlayConfig) {
        val radiusPx = dpToPx(config.panelCornerRadiusDp).toFloat()
        val alphaInt = ((config.panelOpacityPercent.coerceIn(10, 100) / 100f) * 255).toInt()
        val baseColor = config.panelColorHex
        val fillColor = Color.argb(
            alphaInt,
            Color.red(baseColor),
            Color.green(baseColor),
            Color.blue(baseColor)
        )

        val strokeWidthPx = when (config.style) {
            FloatingStyle.LIQUID_GLASS -> dpToPx(1.5f)
            FloatingStyle.CLASSIC_DOCK -> dpToPx(1f)
            FloatingStyle.MINIMAL_PILL -> dpToPx(0.5f)
        }
        val strokeAlpha = ((config.panelBorderPercent.coerceIn(0, 100) / 100f) * 220).toInt()
        val strokeColor = Color.argb(strokeAlpha, 255, 255, 255)

        val drawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            setStroke(strokeWidthPx, strokeColor)
        }
        binding.overlayDockPanel.background = drawable

        val bubbleDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(210, 28, 32, 42))
            setStroke(dpToPx(1.5f), Color.argb(140, 255, 255, 255))
        }
        binding.floatingBubble.background = bubbleDrawable
    }

    private fun dpToPx(dp: Float): Int = (dp * context.resources.displayMetrics.density).toInt()
    private fun dpToPx(dp: Int): Int = (dp * context.resources.displayMetrics.density).toInt()
}
