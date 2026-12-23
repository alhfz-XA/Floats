package com.floats.app.state

import android.os.Handler
import android.os.Looper
import com.floats.app.model.OverlayConfig
import com.floats.app.model.OverlayState
import java.util.concurrent.CopyOnWriteArraySet

object OverlayStateManager {

    fun interface StateListener {
        fun onStateChanged(state: OverlayState, config: OverlayConfig)
    }

    private val lock = Any()
    private val listeners = CopyOnWriteArraySet<StateListener>()

    @Volatile
    private var _currentState: OverlayState = OverlayState()

    @Volatile
    private var _currentConfig: OverlayConfig = OverlayConfig().validated()

    val currentState: OverlayState
        get() = _currentState

    val currentConfig: OverlayConfig
        get() = _currentConfig

    @Volatile
    internal var dispatcher: (Runnable) -> Unit = { runnable ->
        val mainLooper = runCatching { Looper.getMainLooper() }.getOrNull()
        if (mainLooper != null && Looper.myLooper() != mainLooper) {
            Handler(mainLooper).post(runnable)
        } else {
            runnable.run()
        }
    }

    fun addListener(listener: StateListener) {
        listeners.add(listener)
        val stateSnapshot: OverlayState
        val configSnapshot: OverlayConfig
        synchronized(lock) {
            stateSnapshot = _currentState
            configSnapshot = _currentConfig
        }
        dispatcher(Runnable {
            if (listeners.contains(listener)) {
                listener.onStateChanged(stateSnapshot, configSnapshot)
            }
        })
    }

    fun removeListener(listener: StateListener) {
        listeners.remove(listener)
    }

    fun updateConfig(config: OverlayConfig) {
        val safeConfig = config.validated()
        val stateSnapshot: OverlayState
        synchronized(lock) {
            _currentConfig = safeConfig
            stateSnapshot = _currentState
        }
        notifyListeners(stateSnapshot, safeConfig)
    }

    fun setServiceRunning(running: Boolean) {
        val stateSnapshot: OverlayState
        val configSnapshot: OverlayConfig
        synchronized(lock) {
            _currentState = _currentState.copy(isServiceRunning = running)
            stateSnapshot = _currentState
            configSnapshot = _currentConfig
        }
        notifyListeners(stateSnapshot, configSnapshot)
    }

    private fun notifyListeners(state: OverlayState, config: OverlayConfig) {
        val targets = listeners.toList()
        if (targets.isEmpty()) return
        dispatcher(Runnable {
            for (listener in targets) {
                if (listeners.contains(listener)) {
                    listener.onStateChanged(state, config)
                }
            }
        })
    }

    internal fun resetForTest() {
        synchronized(lock) {
            listeners.clear()
            _currentState = OverlayState()
            _currentConfig = OverlayConfig().validated()
        }
    }
}
