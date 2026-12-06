package com.example.overlay

import android.content.Context
import android.provider.Settings
import android.text.TextUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ControlPoint(
    val xNorm: Float,
    val yNorm: Float
)

data class OverlayCalibration(
    val joystick: ControlPoint = ControlPoint(0.145f, 0.775f),
    val boost: ControlPoint = ControlPoint(0.655f, 0.845f),
    val jump: ControlPoint = ControlPoint(0.775f, 0.835f),
    val stall: ControlPoint = ControlPoint(0.900f, 0.815f)
)

data class OverlayRuntimeStatus(
    val overlayRunning: Boolean = false,
    val aiPlaying: Boolean = false,
    val recordingScreen: Boolean = false,
    val calibrating: Boolean = false,
    val trackedBallNorm: ControlPoint? = null,
    val trackedCarNorm: ControlPoint? = null,
    val statusLabelAr: String = "جاهز للتشغيل فوق اللعبة",
    val activeStyleAr: String = "ستال ريست x3"
)

object OverlayPrefs {
    private const val PREFS_NAME = "sidestyle_overlay_prefs"
    private const val KEY_JOY_X = "joy_x"
    private const val KEY_JOY_Y = "joy_y"
    private const val KEY_BOOST_X = "boost_x"
    private const val KEY_BOOST_Y = "boost_y"
    private const val KEY_JUMP_X = "jump_x"
    private const val KEY_JUMP_Y = "jump_y"
    private const val KEY_STALL_X = "stall_x"
    private const val KEY_STALL_Y = "stall_y"

    fun load(context: Context): OverlayCalibration {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return OverlayCalibration(
            joystick = ControlPoint(
                prefs.getFloat(KEY_JOY_X, 0.14f),
                prefs.getFloat(KEY_JOY_Y, 0.78f)
            ),
            boost = ControlPoint(
                prefs.getFloat(KEY_BOOST_X, 0.66f),
                prefs.getFloat(KEY_BOOST_Y, 0.85f)
            ),
            jump = ControlPoint(
                prefs.getFloat(KEY_JUMP_X, 0.78f),
                prefs.getFloat(KEY_JUMP_Y, 0.84f)
            ),
            stall = ControlPoint(
                prefs.getFloat(KEY_STALL_X, 0.90f),
                prefs.getFloat(KEY_STALL_Y, 0.82f)
            )
        )
    }

    fun save(context: Context, cal: OverlayCalibration) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putFloat(KEY_JOY_X, cal.joystick.xNorm.coerceIn(0.04f, 0.96f))
            .putFloat(KEY_JOY_Y, cal.joystick.yNorm.coerceIn(0.08f, 0.94f))
            .putFloat(KEY_BOOST_X, cal.boost.xNorm.coerceIn(0.04f, 0.96f))
            .putFloat(KEY_BOOST_Y, cal.boost.yNorm.coerceIn(0.08f, 0.94f))
            .putFloat(KEY_JUMP_X, cal.jump.xNorm.coerceIn(0.04f, 0.96f))
            .putFloat(KEY_JUMP_Y, cal.jump.yNorm.coerceIn(0.08f, 0.94f))
            .putFloat(KEY_STALL_X, cal.stall.xNorm.coerceIn(0.04f, 0.96f))
            .putFloat(KEY_STALL_Y, cal.stall.yNorm.coerceIn(0.08f, 0.94f))
            .apply()
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val expectedComponent = "${context.packageName}/${FreestyleAccessibilityService::class.java.name}"
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val component = splitter.next()
            if (component.equals(expectedComponent, ignoreCase = true)) {
                return true
            }
        }
        return false
    }
}

object OverlayStateBus {
    private val _status = MutableStateFlow(OverlayRuntimeStatus())
    val status: StateFlow<OverlayRuntimeStatus> = _status.asStateFlow()

    fun update(transform: (OverlayRuntimeStatus) -> OverlayRuntimeStatus) {
        _status.value = transform(_status.value)
    }
}
