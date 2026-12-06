package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.ArenaFrame
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.HyperMagenta
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ResetEmerald
import kotlin.math.hypot

@Composable
fun VirtualControlsHud(
    frame: ArenaFrame,
    onJoystickChange: (active: Boolean, joyX: Float, joyY: Float) -> Unit,
    onBoostChange: (Boolean) -> Unit,
    onJumpPress: () -> Unit,
    onStallPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        // Bottom-left Virtual Joystick (mirrors Sideswipe video HUD)
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .size(92.dp)
                .testTag("virtual_joystick")
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = (offset.x - cx) / (cx * 0.85f)
                            val dy = (offset.y - cy) / (cy * 0.85f)
                            val mag = hypot(dx, dy).coerceAtLeast(1f)
                            onJoystickChange(true, (dx / mag).coerceIn(-1f, 1f), (dy / mag).coerceIn(-1f, 1f))
                        },
                        onDrag = { change, _ ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = (change.position.x - cx) / (cx * 0.85f)
                            val dy = (change.position.y - cy) / (cy * 0.85f)
                            val mag = hypot(dx, dy).coerceAtLeast(1f)
                            onJoystickChange(true, (dx / mag).coerceIn(-1f, 1f), (dy / mag).coerceIn(-1f, 1f))
                        },
                        onDragEnd = { onJoystickChange(false, 0f, 0f) },
                        onDragCancel = { onJoystickChange(false, 0f, 0f) }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = r - 2f,
                    center = center
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.28f),
                    radius = r - 2f,
                    center = center,
                    style = Stroke(width = 2.5f)
                )
                val knobX = center.x + frame.joyX.coerceIn(-1f, 1f) * (r * 0.45f)
                val knobY = center.y + frame.joyY.coerceIn(-1f, 1f) * (r * 0.45f)
                drawCircle(
                    color = NeonCyan.copy(alpha = 0.65f),
                    radius = r * 0.36f,
                    center = Offset(knobX, knobY)
                )
            }
        }

        // Bottom-right 3 Action Buttons: Boost, Jump, Stall/180
        Row(
            modifier = Modifier.align(Alignment.BottomEnd),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            ActionHudCircle(
                label = "دفع",
                icon = Icons.Rounded.Bolt,
                active = frame.isBoosting,
                accentColor = GoldAmber,
                modifier = Modifier
                    .testTag("hud_boost_button")
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                onBoostChange(true)
                                tryAwaitRelease()
                                onBoostChange(false)
                            }
                        )
                    }
            )
            ActionHudCircle(
                label = "قفز",
                icon = Icons.Rounded.FlightTakeoff,
                active = frame.isJumping,
                accentColor = NeonCyan,
                modifier = Modifier
                    .testTag("hud_jump_button")
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { onJumpPress() })
                    }
            )
            ActionHudCircle(
                label = "ستال",
                icon = Icons.Rounded.Sync,
                active = frame.isStalling || frame.resetFlashTimer > 0f,
                accentColor = HyperMagenta,
                modifier = Modifier
                    .testTag("hud_stall_button")
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { onStallPress() })
                    }
            )
        }
    }
}

@Composable
private fun ActionHudCircle(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val bgColor = if (active) accentColor.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f)
    val borderColor = if (active) accentColor else Color.White.copy(alpha = 0.28f)
    val iconTint = if (active) Color.White else ResetEmerald.copy(alpha = 0.85f)

    Box(
        modifier = modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(bgColor)
            .border(1.5.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier
                .size(22.dp)
                .padding(bottom = 2.dp)
        )
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp)
        )
    }
}
