package com.voicecontroller.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

class ScreenActionAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: ScreenActionAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not required for gesture execution
    }

    override fun onInterrupt() {
        instance = null
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    fun performScroll(down: Boolean) {
        val dm = resources.displayMetrics
        val centerX = dm.widthPixels * 0.5f
        val startY = if (down) dm.heightPixels * 0.72f else dm.heightPixels * 0.28f
        val endY = if (down) dm.heightPixels * 0.28f else dm.heightPixels * 0.72f

        val path = Path().apply {
            moveTo(centerX, startY)
            lineTo(centerX, endY)
        }

        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 260L))
            .build()

        dispatchGesture(gesture, null, null)
    }

    fun performBackAction() {
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    fun performHomeAction() {
        performGlobalAction(GLOBAL_ACTION_HOME)
    }
}
