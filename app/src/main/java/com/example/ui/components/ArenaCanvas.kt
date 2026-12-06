package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.engine.ArenaFrame
import com.example.engine.ArenaPhysicsEngine
import com.example.ui.theme.ArenaMidnight
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.HyperMagenta
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.PurpleShotViolet
import com.example.ui.theme.ResetEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ArenaCanvas(
    frame: ArenaFrame,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val sx = size.width / ArenaPhysicsEngine.ARENA_WIDTH
        val sy = size.height / ArenaPhysicsEngine.ARENA_HEIGHT

        // 1. Stadium Background Gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    ArenaMidnight,
                    Color(0xFF0E172A),
                    Color(0xFF132238)
                )
            )
        )

        withTransform({
            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero)
        }) {
            drawStadiumBackdrop()
            drawArenaFieldAndGoals()
            drawTrails(frame)
            drawFlipResetShockwave(frame)
            drawParticles(frame)
            drawBall(frame)
            drawCar(frame)
        }
    }
}

private fun DrawScope.drawStadiumBackdrop() {
    // Glowing Hexagonal Ceiling Grid (inspired by Sideswipe arena)
    val hexRadius = 46f
    val startX = 240f
    val endX = 1360f
    var x = startX
    var col = 0
    while (x <= endX) {
        val rowCount = if (col % 2 == 0) 2 else 1
        for (r in 0..rowCount) {
            val cy = 38f + r * 58f + (if (col % 2 == 1) 28f else 0f)
            val glowColor = when {
                col % 4 == 0 -> NeonCyan.copy(alpha = 0.22f)
                col % 3 == 0 -> HyperMagenta.copy(alpha = 0.18f)
                else -> Color.White.copy(alpha = 0.08f)
            }
            drawHexagon(Offset(x, cy), hexRadius * 0.58f, glowColor)
        }
        x += hexRadius * 1.45f
        col++
    }

    // Stadium spotlight beams
    drawLine(
        brush = Brush.linearGradient(
            listOf(NeonCyan.copy(alpha = 0.14f), Color.Transparent),
            start = Offset(400f, 0f),
            end = Offset(720f, 760f)
        ),
        start = Offset(400f, 0f),
        end = Offset(720f, 760f),
        strokeWidth = 110f
    )
    drawLine(
        brush = Brush.linearGradient(
            listOf(HyperMagenta.copy(alpha = 0.12f), Color.Transparent),
            start = Offset(1200f, 0f),
            end = Offset(920f, 760f)
        ),
        start = Offset(1200f, 0f),
        end = Offset(920f, 760f),
        strokeWidth = 110f
    )
}

private fun DrawScope.drawHexagon(center: Offset, radius: Float, color: Color) {
    val path = Path()
    for (i in 0 until 6) {
        val angle = (PI / 3.0) * i
        val px = center.x + radius * cos(angle).toFloat()
        val py = center.y + radius * sin(angle).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path, color = color, style = Stroke(width = 2.5f))
}

private fun DrawScope.drawArenaFieldAndGoals() {
    val left = ArenaPhysicsEngine.LEFT_WALL
    val right = ArenaPhysicsEngine.RIGHT_WALL
    val top = ArenaPhysicsEngine.CEILING_Y
    val bottom = ArenaPhysicsEngine.FLOOR_Y
    val corner = ArenaPhysicsEngine.CORNER_RADIUS

    // Turf floor glow
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF132A2E), Color(0xFF0C1A24)),
            startY = bottom - 32f,
            endY = ArenaPhysicsEngine.ARENA_HEIGHT
        ),
        topLeft = Offset(left, bottom),
        size = Size(right - left, ArenaPhysicsEngine.ARENA_HEIGHT - bottom)
    )

    // Midfield line & center circle
    drawLine(
        color = Color.White.copy(alpha = 0.15f),
        start = Offset(800f, top + 20f),
        end = Offset(800f, bottom),
        strokeWidth = 3f
    )
    drawCircle(
        color = NeonCyan.copy(alpha = 0.14f),
        radius = 120f,
        center = Offset(800f, 450f),
        style = Stroke(width = 3f)
    )

    // Left Goal (Cyan)
    drawRect(
        brush = Brush.horizontalGradient(
            listOf(NeonCyan.copy(alpha = 0.42f), NeonCyan.copy(alpha = 0.08f)),
            startX = left - 60f,
            endX = left
        ),
        topLeft = Offset(left - 60f, ArenaPhysicsEngine.GOAL_TOP_Y),
        size = Size(60f, ArenaPhysicsEngine.GOAL_BOTTOM_Y - ArenaPhysicsEngine.GOAL_TOP_Y)
    )
    drawRect(
        color = NeonCyan,
        topLeft = Offset(left - 60f, ArenaPhysicsEngine.GOAL_TOP_Y),
        size = Size(60f, ArenaPhysicsEngine.GOAL_BOTTOM_Y - ArenaPhysicsEngine.GOAL_TOP_Y),
        style = Stroke(width = 4f)
    )

    // Right Goal (Target Showcase Goal - Magenta/White)
    drawRect(
        brush = Brush.horizontalGradient(
            listOf(HyperMagenta.copy(alpha = 0.12f), HyperMagenta.copy(alpha = 0.5f)),
            startX = right,
            endX = right + 60f
        ),
        topLeft = Offset(right, ArenaPhysicsEngine.GOAL_TOP_Y),
        size = Size(60f, ArenaPhysicsEngine.GOAL_BOTTOM_Y - ArenaPhysicsEngine.GOAL_TOP_Y)
    )
    drawRect(
        color = HyperMagenta,
        topLeft = Offset(right, ArenaPhysicsEngine.GOAL_TOP_Y),
        size = Size(60f, ArenaPhysicsEngine.GOAL_BOTTOM_Y - ArenaPhysicsEngine.GOAL_TOP_Y),
        style = Stroke(width = 4f)
    )

    // Main curved arena border
    drawRoundRect(
        brush = Brush.horizontalGradient(listOf(NeonCyan, Color(0xFF7B61FF), HyperMagenta)),
        topLeft = Offset(left, top),
        size = Size(right - left, bottom - top),
        cornerRadius = CornerRadius(corner, corner),
        style = Stroke(width = 5.5f)
    )
}

private fun DrawScope.drawTrails(frame: ArenaFrame) {
    // Boost trail
    for (i in 0 until frame.boostTrail.size - 1) {
        val p1 = frame.boostTrail[i]
        val p2 = frame.boostTrail[i + 1]
        drawLine(
            color = GoldAmber.copy(alpha = p1.alpha * 0.55f),
            start = Offset(p1.x, p1.y),
            end = Offset(p2.x, p2.y),
            strokeWidth = 14f * p1.alpha,
            cap = StrokeCap.Round
        )
    }

    // Ball trail
    val trailColor = when (frame.shotFlashColor) {
        1 -> GoldAmber
        2 -> PurpleShotViolet
        else -> NeonCyan
    }
    for (i in 0 until frame.ballTrail.size - 1) {
        val p1 = frame.ballTrail[i]
        val p2 = frame.ballTrail[i + 1]
        drawLine(
            color = trailColor.copy(alpha = p1.alpha * 0.42f),
            start = Offset(p1.x, p1.y),
            end = Offset(p2.x, p2.y),
            strokeWidth = ArenaPhysicsEngine.BALL_RADIUS * 1.15f * p1.alpha,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawFlipResetShockwave(frame: ArenaFrame) {
    if (frame.resetFlashTimer > 0f) {
        val progress = 1f - (frame.resetFlashTimer / 0.45f).coerceIn(0f, 1f)
        val alpha = (1f - progress).coerceIn(0f, 1f)
        drawCircle(
            color = Color.White.copy(alpha = alpha * 0.9f),
            radius = 44f + progress * 95f,
            center = Offset(frame.resetFlashX, frame.resetFlashY),
            style = Stroke(width = 8f * (1f - progress * 0.5f))
        )
        drawCircle(
            color = HyperMagenta.copy(alpha = alpha * 0.7f),
            radius = 30f + progress * 65f,
            center = Offset(frame.resetFlashX, frame.resetFlashY),
            style = Stroke(width = 5f)
        )
    }
}

private fun DrawScope.drawParticles(frame: ArenaFrame) {
    frame.particles.forEach { p ->
        val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
        val col = when (p.colorType) {
            0 -> NeonCyan
            1 -> HyperMagenta
            2 -> GoldAmber
            else -> Color.White
        }
        drawCircle(
            color = col.copy(alpha = alpha),
            radius = 4f + alpha * 6f,
            center = Offset(p.x, p.y)
        )
    }
}

private fun DrawScope.drawBall(frame: ArenaFrame) {
    val center = Offset(frame.ballX, frame.ballY)
    val r = ArenaPhysicsEngine.BALL_RADIUS

    // Outer energy aura on Gold / Purple shot
    if (frame.shotFlashTimer > 0f) {
        val auraColor = if (frame.shotFlashColor == 1) GoldAmber else PurpleShotViolet
        drawCircle(
            color = auraColor.copy(alpha = (frame.shotFlashTimer / 0.55f).coerceIn(0f, 1f) * 0.55f),
            radius = r + 18f,
            center = center
        )
    }

    // Metallic sphere gradient
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFF8FAFC), Color(0xFF94A3B8), Color(0xFF334155)),
            center = Offset(center.x - r * 0.3f, center.y - r * 0.3f),
            radius = r * 1.4f
        ),
        radius = r,
        center = center
    )

    // Rotating pentagon-style seams
    rotate(degrees = Math.toDegrees(frame.ballSpin.toDouble()).toFloat(), pivot = center) {
        drawCircle(
            color = Color(0xFF1E293B),
            radius = r * 0.36f,
            center = center,
            style = Stroke(width = 3.5f)
        )
        for (i in 0 until 5) {
            val ang = (2 * PI / 5.0) * i
            val px = center.x + cos(ang).toFloat() * r * 0.36f
            val py = center.y + sin(ang).toFloat() * r * 0.36f
            val ox = center.x + cos(ang).toFloat() * r * 0.96f
            val oy = center.y + sin(ang).toFloat() * r * 0.96f
            drawLine(
                color = Color(0xFF1E293B),
                start = Offset(px, py),
                end = Offset(ox, oy),
                strokeWidth = 3f
            )
        }
    }

    // Neon rim
    val rimColor = when (frame.shotFlashColor) {
        1 -> GoldAmber
        2 -> PurpleShotViolet
        else -> NeonCyan
    }
    drawCircle(
        color = rimColor,
        radius = r,
        center = center,
        style = Stroke(width = 3.5f)
    )
}

private fun DrawScope.drawCar(frame: ArenaFrame) {
    val pivot = Offset(frame.carX, frame.carY)
    val deg = Math.toDegrees(frame.carAngle.toDouble()).toFloat()

    rotate(degrees = deg, pivot = pivot) {
        // Boost flame
        if (frame.isBoosting) {
            val flamePath = Path().apply {
                moveTo(pivot.x - 36f, pivot.y - 8f)
                lineTo(pivot.x - 86f, pivot.y + 2f)
                lineTo(pivot.x - 36f, pivot.y + 12f)
                close()
            }
            drawPath(
                path = flamePath,
                brush = Brush.horizontalGradient(
                    listOf(HyperMagenta, GoldAmber, Color.White),
                    startX = pivot.x - 86f,
                    endX = pivot.x - 36f
                )
            )
        }

        // Spoiler
        val spoiler = Path().apply {
            moveTo(pivot.x - 36f, pivot.y - 12f)
            lineTo(pivot.x - 46f, pivot.y - 26f)
            lineTo(pivot.x - 30f, pivot.y - 24f)
            lineTo(pivot.x - 24f, pivot.y - 12f)
            close()
        }
        drawPath(spoiler, color = HyperMagenta)

        // Car chassis (Octane-inspired silhouette)
        val chassis = Path().apply {
            moveTo(pivot.x - 40f, pivot.y + 10f)
            lineTo(pivot.x - 40f, pivot.y - 8f)
            lineTo(pivot.x - 16f, pivot.y - 22f)
            lineTo(pivot.x + 14f, pivot.y - 20f)
            lineTo(pivot.x + 42f, pivot.y - 4f)
            lineTo(pivot.x + 42f, pivot.y + 10f)
            close()
        }
        drawPath(
            path = chassis,
            brush = Brush.linearGradient(
                listOf(Color(0xFF0EA5E9), NeonCyan),
                start = Offset(pivot.x - 40f, pivot.y - 22f),
                end = Offset(pivot.x + 42f, pivot.y + 10f)
            )
        )
        drawPath(
            path = chassis,
            color = Color.White.copy(alpha = 0.7f),
            style = Stroke(width = 2.5f)
        )

        // Windshield
        val glass = Path().apply {
            moveTo(pivot.x - 12f, pivot.y - 18f)
            lineTo(pivot.x + 12f, pivot.y - 16f)
            lineTo(pivot.x + 22f, pivot.y - 6f)
            lineTo(pivot.x - 16f, pivot.y - 6f)
            close()
        }
        drawPath(glass, color = Color(0xFF090E1A))

        // Wheels (glow emerald when Flip Reset / Air Dodge is available!)
        val wheelRim = if (frame.hasFlip) ResetEmerald else Color(0xFF64748B)
        listOf(-23f, 23f).forEach { wx ->
            val wheelCenter = Offset(pivot.x + wx, pivot.y + 14f)
            drawCircle(color = Color(0xFF0F172A), radius = 12f, center = wheelCenter)
            drawCircle(
                color = wheelRim,
                radius = 11f,
                center = wheelCenter,
                style = Stroke(width = 3.5f)
            )
        }

        // Flip available indicator ring under car
        if (frame.hasFlip && !frame.carGrounded) {
            drawCircle(
                color = ResetEmerald.copy(alpha = 0.65f),
                radius = 42f,
                center = pivot,
                style = Stroke(width = 2f)
            )
        }
    }
}
