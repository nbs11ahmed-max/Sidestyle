package com.example.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.ref.WeakReference
import kotlin.coroutines.resume

class FreestyleAccessibilityService : AccessibilityService() {

    companion object {
        private var instanceRef: WeakReference<FreestyleAccessibilityService>? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun getInstance(): FreestyleAccessibilityService? = instanceRef?.get()
    }

    private val gestureMutex = Mutex()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not needed; gestures are dispatched directly by the overlay controller.
    }

    override fun onInterrupt() {
        // Nothing stateful to tear down.
    }

    override fun onDestroy() {
        _isConnected.value = false
        instanceRef = null
        super.onDestroy()
    }

    /**
     * Dispatches a synchronized multi-touch step (Virtual Joystick drag + optional Boost / Jump / Stall)
     * and awaits Android's GestureResultCallback so subsequent steps never cancel the active gesture.
     */
    suspend fun dispatchControlStep(
        screenWidth: Int,
        screenHeight: Int,
        calibration: OverlayCalibration,
        joyDirX: Float,
        joyDirY: Float,
        holdBoost: Boolean,
        tapJump: Boolean,
        tapStall: Boolean,
        durationMs: Long = 135L
    ): Boolean = gestureMutex.withLock {
        if (screenWidth <= 0 || screenHeight <= 0) return@withLock false

        val builder = GestureDescription.Builder()
        val joyCenterX = (calibration.joystick.xNorm * screenWidth).coerceIn(20f, screenWidth - 20f)
        val joyCenterY = (calibration.joystick.yNorm * screenHeight).coerceIn(20f, screenHeight - 20f)
        val joyRadius = (minOf(screenWidth, screenHeight) * 0.14f).coerceIn(70f, 155f)

        val clampedX = joyDirX.coerceIn(-1f, 1f)
        val clampedY = joyDirY.coerceIn(-1f, 1f)
        val targetX = (joyCenterX + clampedX * joyRadius).coerceIn(5f, screenWidth - 5f)
        val targetY = (joyCenterY + clampedY * joyRadius).coerceIn(5f, screenHeight - 5f)

        val joyPath = Path().apply {
            moveTo(joyCenterX, joyCenterY)
            lineTo(targetX, targetY)
        }
        builder.addStroke(GestureDescription.StrokeDescription(joyPath, 0L, durationMs))

        if (holdBoost) {
            val bx = (calibration.boost.xNorm * screenWidth).coerceIn(10f, screenWidth - 10f)
            val by = (calibration.boost.yNorm * screenHeight).coerceIn(10f, screenHeight - 10f)
            val boostPath = Path().apply {
                moveTo(bx, by)
                lineTo(bx + 2f, by + 1f)
            }
            builder.addStroke(GestureDescription.StrokeDescription(boostPath, 0L, durationMs))
        }

        if (tapJump) {
            val jx = (calibration.jump.xNorm * screenWidth).coerceIn(10f, screenWidth - 10f)
            val jy = (calibration.jump.yNorm * screenHeight).coerceIn(10f, screenHeight - 10f)
            val jumpPath = Path().apply {
                moveTo(jx, jy)
                lineTo(jx + 2f, jy + 1f)
            }
            builder.addStroke(GestureDescription.StrokeDescription(jumpPath, 0L, 55L))
        }

        if (tapStall) {
            val sx = (calibration.stall.xNorm * screenWidth).coerceIn(10f, screenWidth - 10f)
            val sy = (calibration.stall.yNorm * screenHeight).coerceIn(10f, screenHeight - 10f)
            val stallPath = Path().apply {
                moveTo(sx, sy)
                lineTo(sx + 2f, sy + 1f)
            }
            builder.addStroke(GestureDescription.StrokeDescription(stallPath, 0L, 55L))
        }

        val gesture = builder.build()
        return@withLock withTimeoutOrNull(durationMs + 180L) {
            suspendCancellableCoroutine { cont ->
                val accepted = dispatchGesture(
                    gesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    },
                    null
                )
                if (!accepted && cont.isActive) {
                    cont.resume(false)
                }
            }
        } ?: false
    }
}
