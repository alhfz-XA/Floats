package com.floats.app.overlay

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import com.floats.app.MainActivity
import com.floats.app.data.AppRepository
import com.floats.app.data.OverlayPrefs
import com.floats.app.model.OverlayConfig
import com.floats.app.state.OverlayStateManager
import com.floats.app.util.FreeformLauncher

class OverlayController(
    private val context: Context,
    private val prefs: OverlayPrefs,
    private val repository: AppRepository
) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: OverlayView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var isAttached = false

    fun show() {
        if (isAttached) {
            reloadConfig(prefs.loadConfig())
            return
        }

        val config = prefs.loadConfig()
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = config.bubbleX
            y = config.bubbleY
        }

        val view = OverlayView(
            context = context,
            initialConfig = config,
            onAppLaunch = { app ->
                FreeformLauncher.launchApp(context, app.packageName, preferFreeform = true)
            },
            onBubbleDrag = { dx, dy ->
                moveBubbleBy(dx, dy)
            },
            onBubbleDragEnd = {
                snapBubbleToEdge()
            },
            onOpenMainApp = {
                val intent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                context.startActivity(intent)
            }
        )

        view.updateApps(repository.loadSelectedApps(config.iconShape))

        try {
            windowManager.addView(view.rootView, params)
            overlayView = view
            layoutParams = params
            isAttached = true
        } catch (_: Exception) {
            isAttached = false
        }
    }

    fun reloadConfig(config: OverlayConfig) {
        val safe = config.validated()
        overlayView?.applyConfig(safe)
        overlayView?.updateApps(repository.loadSelectedApps(safe.iconShape))
        if (isAttached) {
            val root = overlayView?.rootView ?: return
            layoutParams?.let { params ->
                params.x = safe.bubbleX
                params.y = safe.bubbleY
                runCatching {
                    windowManager.updateViewLayout(root, params)
                }
            }
        }
    }

    fun hide() {
        if (!isAttached) return
        runCatching {
            overlayView?.rootView?.let { windowManager.removeViewImmediate(it) }
        }
        overlayView = null
        layoutParams = null
        isAttached = false
    }

    private fun moveBubbleBy(dx: Int, dy: Int) {
        val params = layoutParams ?: return
        val root = overlayView?.rootView ?: return
        val dm = context.resources.displayMetrics
        val maxX = (dm.widthPixels - root.width).coerceAtLeast(0)
        val maxY = (dm.heightPixels - root.height).coerceAtLeast(0)

        params.x = (params.x + dx).coerceIn(0, maxX)
        params.y = (params.y + dy).coerceIn(0, maxY)
        runCatching { windowManager.updateViewLayout(root, params) }
    }

    private fun snapBubbleToEdge() {
        val params = layoutParams ?: return
        val root = overlayView?.rootView ?: return
        val dm = context.resources.displayMetrics
        val maxX = (dm.widthPixels - root.width).coerceAtLeast(0)
        val margin = (12 * dm.density).toInt()

        params.x = if (params.x + (root.width / 2) < dm.widthPixels / 2) {
            margin
        } else {
            (maxX - margin).coerceAtLeast(0)
        }

        runCatching { windowManager.updateViewLayout(root, params) }
        prefs.saveBubblePosition(params.x, params.y)
        val updated = prefs.loadConfig().copy(bubbleX = params.x, bubbleY = params.y)
        OverlayStateManager.updateConfig(updated)
    }
}
