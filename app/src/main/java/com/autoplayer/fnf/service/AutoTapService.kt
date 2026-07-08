package com.autoplayer.fnf.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

/**
 * Accessibility service used purely to inject tap gestures into the foreground
 * game. Android does not allow one app to send touch events to another app
 * without an AccessibilityService (or root), which is why this is required.
 */
class AutoTapService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) { /* not used */ }

    override fun onInterrupt() { /* not used */ }

    /** Dispatch a short tap at the given screen coordinates. */
    fun tap(x: Float, y: Float, durationMs: Long = 30L) {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }

    companion object {
        @Volatile
        var instance: AutoTapService? = null
            private set

        val isRunning: Boolean get() = instance != null
    }
}
