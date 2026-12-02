package com.voicecontroller.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance == this) {
            instance = null
        }
        super.onDestroy()
    }

    fun scrollDown(): Boolean = performVerticalSwipe(startYFraction = 0.75f, endYFraction = 0.25f)

    fun scrollUp(): Boolean = performVerticalSwipe(startYFraction = 0.25f, endYFraction = 0.75f)

    fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun pressHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun performScroll(down: Boolean): Boolean = if (down) scrollDown() else scrollUp()

    fun performScroll(direction: String): Boolean {
        val d = direction.lowercase()
        return if (d.contains("up") || d.contains("juu")) scrollUp() else scrollDown()
    }

    fun performBackAction(): Boolean = pressBack()

    fun performHomeAction(): Boolean = pressHome()

    private fun performVerticalSwipe(startYFraction: Float, endYFraction: Float): Boolean {
        val dm = resources.displayMetrics
        val x = dm.widthPixels * 0.5f
        val startY = dm.heightPixels * startYFraction
        val endY = dm.heightPixels * endYFraction

        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }

        val stroke = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            GestureDescription.StrokeDescription(path, 0L, 300L, false)
        } else {
            @Suppress("DEPRECATION")
            GestureDescription.StrokeDescription(path, 0L, 300L)
        }

        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .build()

        return dispatchGesture(gesture, null, null)
    }
}
