package com.floats.app.overlay

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.floats.app.MainActivity
import com.floats.app.data.AppRepository
import com.floats.app.data.OverlayPrefs
import com.floats.app.model.OverlayConfig
import com.floats.app.state.OverlayStateManager
import com.floats.app.util.FreeformLauncher
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class OverlayController(
    private val context: Context,
    private val prefs: OverlayPrefs,
    private val repository: AppRepository
) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var bgExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var overlayView: OverlayView? = null
    private var backdropView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var isAttached = false
    private var isBackdropAttached = false
    private var currentConfig: OverlayConfig = prefs.loadConfig()
    private var isOnLeftEdge: Boolean = true

    private val autoHideRunnable = Runnable {
        val view = overlayView ?: return@Runnable
        if (!view.isExpanded && isAttached) {
            view.setIdlePeekState(
                tuckedHalf = true,
                onLeftEdge = isOnLeftEdge,
                idleAlphaPercent = currentConfig.idleAlphaPercent
            )
        }
    }

    fun show() {
        ensureExecutor()
        currentConfig = prefs.loadConfig()
        if (isAttached) {
            overlayView?.applyConfig(currentConfig)
            loadAppsAsync(currentConfig)
            scheduleAutoHide()
            return
        }

        val overlayType = overlayWindowType()
        val dm = context.resources.displayMetrics
        isOnLeftEdge = currentConfig.bubbleX < (dm.widthPixels / 2)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = currentConfig.bubbleX
            y = currentConfig.bubbleY
        }

        val view = OverlayView(
            context = context,
            initialConfig = currentConfig,
            onAppLaunch = { app ->
                FreeformLauncher.launchApp(context, app.packageName, preferFreeform = true)
            },
            onBubbleDrag = { dx, dy ->
                moveBubbleBy(dx, dy)
            },
            onBubbleDragEnd = {
                snapBubbleToEdge()
                scheduleAutoHide()
            },
            onExpandedChanged = { expanded ->
                if (expanded) {
                    cancelAutoHide()
                    attachBackdrop()
                    overlayView?.alignSide(dockOnLeft = !isOnLeftEdge)
                    loadAppsAsync(prefs.loadConfig())
                    overlayView?.rootView?.post {
                        keepViewInsideScreen()
                    }
                } else {
                    detachBackdrop()
                    snapBubbleToEdge()
                    scheduleAutoHide()
                }
            },
            onOpenMainApp = {
                val intent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                context.startActivity(intent)
            },
            onUserInteraction = {
                cancelAutoHide()
                overlayView?.setIdlePeekState(
                    tuckedHalf = false,
                    onLeftEdge = isOnLeftEdge,
                    idleAlphaPercent = currentConfig.idleAlphaPercent
                )
                scheduleAutoHide()
            }
        )

        view.alignSide(dockOnLeft = !isOnLeftEdge)

        try {
            windowManager.addView(view.rootView, params)
            overlayView = view
            layoutParams = params
            isAttached = true
            loadAppsAsync(currentConfig)
            scheduleAutoHide()
        } catch (_: Exception) {
            isAttached = false
        }
    }

    fun reloadConfig(config: OverlayConfig) {
        ensureExecutor()
        currentConfig = prefs.loadConfig().takeIf { it.selectedPackages.isNotEmpty() } ?: config.validated()
        overlayView?.applyConfig(currentConfig)
        loadAppsAsync(currentConfig)
        if (isAttached) {
            val root = overlayView?.rootView ?: return
            layoutParams?.let { params ->
                params.x = currentConfig.bubbleX
                params.y = currentConfig.bubbleY
                runCatching { windowManager.updateViewLayout(root, params) }
            }
            scheduleAutoHide()
        }
    }

    fun hide() {
        cancelAutoHide()
        detachBackdrop()
        if (!isAttached) return
        runCatching {
            overlayView?.rootView?.let { windowManager.removeViewImmediate(it) }
        }
        overlayView = null
        layoutParams = null
        isAttached = false
    }

    private fun ensureExecutor() {
        if (bgExecutor.isShutdown || bgExecutor.isTerminated) {
            bgExecutor = Executors.newSingleThreadExecutor()
        }
    }

    private fun loadAppsAsync(config: OverlayConfig) {
        val latestConfig = prefs.loadConfig()
        val shape = latestConfig.iconShape.takeIf { true } ?: config.iconShape
        bgExecutor.execute {
            val apps = repository.loadSelectedApps(shape)
            mainHandler.post {
                val view = overlayView ?: return@post
                view.applyConfig(latestConfig)
                view.updateApps(apps)
            }
        }
    }

    private fun attachBackdrop() {
        if (isBackdropAttached || !isAttached) return
        val overlayRoot = overlayView?.rootView ?: return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        val backdrop = View(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener {
                overlayView?.collapsePanel()
            }
        }

        val addedBackdrop = runCatching {
            windowManager.addView(backdrop, params)
            backdropView = backdrop
            isBackdropAttached = true
            true
        }.getOrDefault(false)

        if (addedBackdrop) {
            layoutParams?.let { lp ->
                runCatching {
                    windowManager.removeViewImmediate(overlayRoot)
                    windowManager.addView(overlayRoot, lp)
                }
            }
        }
    }

    private fun detachBackdrop() {
        if (!isBackdropAttached) return
        runCatching {
            backdropView?.let { windowManager.removeViewImmediate(it) }
        }
        backdropView = null
        isBackdropAttached = false
    }

    private fun moveBubbleBy(dx: Int, dy: Int) {
        val params = layoutParams ?: return
        val root = overlayView?.rootView ?: return
        val dm = context.resources.displayMetrics
        val maxX = (dm.widthPixels - root.width).coerceAtLeast(0)
        val maxY = (dm.heightPixels - root.height).coerceAtLeast(0)

        val newX = (params.x + dx).coerceIn(0, maxX)
        val newY = (params.y + dy).coerceIn(0, maxY)
        if (newX == params.x && newY == params.y) return

        params.x = newX
        params.y = newY
        runCatching { windowManager.updateViewLayout(root, params) }
    }

    private fun keepViewInsideScreen() {
        val params = layoutParams ?: return
        val root = overlayView?.rootView ?: return
        val dm = context.resources.displayMetrics
        val maxX = (dm.widthPixels - root.width).coerceAtLeast(0)
        val maxY = (dm.heightPixels - root.height).coerceAtLeast(0)
        params.x = params.x.coerceIn(0, maxX)
        params.y = params.y.coerceIn(0, maxY)
        runCatching { windowManager.updateViewLayout(root, params) }
    }

    private fun snapBubbleToEdge() {
        val params = layoutParams ?: return
        val root = overlayView?.rootView ?: return
        val dm = context.resources.displayMetrics
        val maxX = (dm.widthPixels - root.width).coerceAtLeast(0)

        isOnLeftEdge = params.x + (root.width / 2) < dm.widthPixels / 2
        params.x = if (isOnLeftEdge) 0 else maxX

        runCatching { windowManager.updateViewLayout(root, params) }
        prefs.saveBubblePosition(params.x, params.y)
        val updated = prefs.loadConfig().copy(bubbleX = params.x, bubbleY = params.y)
        currentConfig = updated
        OverlayStateManager.updateConfig(updated)
    }

    private fun scheduleAutoHide() {
        cancelAutoHide()
        if (overlayView?.isExpanded == true || !isAttached) return
        val delayMs = currentConfig.autoHideDelaySeconds.coerceIn(1, 10) * 1000L
        mainHandler.postDelayed(autoHideRunnable, delayMs)
    }

    private fun cancelAutoHide() {
        mainHandler.removeCallbacks(autoHideRunnable)
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }
}
