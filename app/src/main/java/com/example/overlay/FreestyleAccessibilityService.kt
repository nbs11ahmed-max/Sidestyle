package com.example.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

class FreestyleAccessibilityService : AccessibilityService() {

    companion object {
        private var instanceRef: WeakReference<FreestyleAccessibilityService>? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun getInstance(): FreestyleAccessibilityService? = instanceRef?.get()
    }

    private var prevJoyStroke: GestureDescription.StrokeDescription? = null
    private var prevJoyEndX: Float = 0f
    private var prevJoyEndY: Float = 0f

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No event scraping needed; gestures are dispatched directly on demand.
    }

    override fun onInterrupt() {
        resetJoystickStroke()
    }

    override fun onDestroy() {
        resetJoystickStroke()
        _isConnected.value = false
        instanceRef = null
        super.onDestroy()
    }

    fun resetJoystickStroke() {
        prevJoyStroke = null
    }

    /**
     * Dispatches simultaneous joystick steering + optional Boost / Jump / Stall button taps
     * directly over the active game window using Android AccessibilityService gestures.
     */
    fun dispatchFreestyleControls(
        screenWidth: Int,
        screenHeight: Int,
        calibration: OverlayCalibration,
        joyDirX: Float,
        joyDirY: Float,
        holdBoost: Boolean,
        tapJump: Boolean,
        tapStall: Boolean,
        durationMs: Long = 90L
    ) {
        if (screenWidth <= 0 || screenHeight <= 0) return

        val builder = GestureDescription.Builder()
        val joyCenterX = (calibration.joystick.xNorm * screenWidth).coerceIn(10f, screenWidth - 10f)
        val joyCenterY = (calibration.joystick.yNorm * screenHeight).coerceIn(10f, screenHeight - 10f)
        val joyRadius = (minOf(screenWidth, screenHeight) * 0.085f).coerceIn(40f, 110f)

        val targetX = (joyCenterX + joyDirX.coerceIn(-1f, 1f) * joyRadius).coerceIn(5f, screenWidth - 5f)
        val targetY = (joyCenterY + joyDirY.coerceIn(-1f, 1f) * joyRadius).coerceIn(5f, screenHeight - 5f)

        val joyPath = Path()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val activePrev = prevJoyStroke
            if (activePrev == null) {
                joyPath.moveTo(joyCenterX, joyCenterY)
                joyPath.lineTo(targetX, targetY)
                val nextStroke = GestureDescription.StrokeDescription(joyPath, 0L, durationMs, true)
                prevJoyStroke = nextStroke
                builder.addStroke(nextStroke)
            } else {
                joyPath.moveTo(prevJoyEndX, prevJoyEndY)
                joyPath.lineTo(targetX, targetY)
                val nextStroke = activePrev.continueStroke(joyPath, 0L, durationMs, true)
                prevJoyStroke = nextStroke
                builder.addStroke(nextStroke)
            }
            prevJoyEndX = targetX
            prevJoyEndY = targetY
        } else {
            joyPath.moveTo(joyCenterX, joyCenterY)
            joyPath.lineTo(targetX, targetY)
            builder.addStroke(GestureDescription.StrokeDescription(joyPath, 0L, durationMs))
        }

        if (holdBoost) {
            val bx = (calibration.boost.xNorm * screenWidth).coerceIn(5f, screenWidth - 5f)
            val by = (calibration.boost.yNorm * screenHeight).coerceIn(5f, screenHeight - 5f)
            val boostPath = Path().apply { moveTo(bx, by); lineTo(bx + 1f, by) }
            builder.addStroke(GestureDescription.StrokeDescription(boostPath, 0L, durationMs))
        }

        if (tapJump) {
            val jx = (calibration.jump.xNorm * screenWidth).coerceIn(5f, screenWidth - 5f)
            val jy = (calibration.jump.yNorm * screenHeight).coerceIn(5f, screenHeight - 5f)
            val jumpPath = Path().apply { moveTo(jx, jy); lineTo(jx + 1f, jy) }
            builder.addStroke(GestureDescription.StrokeDescription(jumpPath, 0L, 45L))
        }

        if (tapStall) {
            val sx = (calibration.stall.xNorm * screenWidth).coerceIn(5f, screenWidth - 5f)
            val sy = (calibration.stall.yNorm * screenHeight).coerceIn(5f, screenHeight - 5f)
            val stallPath = Path().apply { moveTo(sx, sy); lineTo(sx + 1f, sy) }
            builder.addStroke(GestureDescription.StrokeDescription(stallPath, 0L, 50L))
        }

        dispatchGesture(builder.build(), null, null)
    }

    fun tapControl(screenWidth: Int, screenHeight: Int, point: ControlPoint, durationMs: Long = 55L) {
        if (screenWidth <= 0 || screenHeight <= 0) return
        val x = (point.xNorm * screenWidth).coerceIn(5f, screenWidth - 5f)
        val y = (point.yNorm * screenHeight).coerceIn(5f, screenHeight - 5f)
        val path = Path().apply {
            moveTo(x, y)
            lineTo(x + 1f, y + 1f)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs))
            .build()
        dispatchGesture(gesture, null, null)
    }
}
