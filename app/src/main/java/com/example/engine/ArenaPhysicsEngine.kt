package com.example.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class ArenaPhysicsEngine {

    companion object {
        const val ARENA_WIDTH = 1600f
        const val ARENA_HEIGHT = 900f
        const val LEFT_WALL = 75f
        const val RIGHT_WALL = 1525f
        const val CEILING_Y = 75f
        const val FLOOR_Y = 825f
        const val CORNER_RADIUS = 165f
        const val GOAL_TOP_Y = 305f
        const val GOAL_BOTTOM_Y = 605f

        const val BALL_RADIUS = 44f
        const val CAR_RADIUS = 36f
        const val GRAVITY = 860f
        const val MAX_CAR_SPEED = 980f
        const val MAX_BALL_SPEED = 1480f
    }

    private enum class AiPhase(val labelAr: String) {
        SETUP_APPROACH("تجهيز الكرة للرفع"),
        POP_LAUNCH("رفع الكرة للهواء"),
        AERIAL_UNDER_BALL("التمركز أسفل الكرة"),
        STALL_CHAIN("تنفيذ ستال + جمب ريست"),
        FINISHER_ALIGN("توجيه ضربة الإنهاء"),
        FOLLOW_REBOUND("متابعة الدبل تاب"),
        CELEBRATE("احتفالية الهدف!")
    }

    data class ManualInputs(
        val active: Boolean = false,
        val joyX: Float = 0f,
        val joyY: Float = 0f,
        val boost: Boolean = false,
        val jumpPressed: Boolean = false,
        val stallPressed: Boolean = false
    )

    private var frame = ArenaFrame()
    private var aiPhase = AiPhase.SETUP_APPROACH
    private var phaseTimer = 0f
    private var resetCooldown = 0f
    private var jumpCooldown = 0f
    private var stallCooldown = 0f
    private var stallHoverTimer = 0f
    private var lastStallAngleFlip = false
    private var lastBannerType: TrickType? = null

    private var activeRoutine: TrickRoutine = PresetRoutines.MultiResetStall
    private val recordedTricks = mutableListOf<TrickEvent>()
    private val ballTrailBuffer = ArrayDeque<TrailPoint>(16)
    private val boostTrailBuffer = ArrayDeque<TrailPoint>(20)
    private val particlesBuffer = mutableListOf<Particle>()

    fun setRoutine(routine: TrickRoutine) {
        activeRoutine = routine
        resetArena()
    }

    fun getCurrentRoutine(): TrickRoutine = activeRoutine

    fun getFrame(): ArenaFrame = frame

    fun getRecordedTricks(): List<TrickEvent> = recordedTricks.toList()

    fun resetArena(keepScore: Boolean = false) {
        val prevScore = if (keepScore) frame.styleScore else 0
        ballTrailBuffer.clear()
        boostTrailBuffer.clear()
        particlesBuffer.clear()
        recordedTricks.clear()

        val startCarX = when (activeRoutine.approachMode) {
            ApproachMode.WALL_CLIMB -> 240f
            ApproachMode.CEILING_DROP -> 300f
            ApproachMode.GROUND_POP -> 290f
        }
        val startBallX = when (activeRoutine.approachMode) {
            ApproachMode.WALL_CLIMB -> 500f
            ApproachMode.CEILING_DROP -> 540f
            ApproachMode.GROUND_POP -> 560f
        }

        frame = ArenaFrame(
            timeSec = 0f,
            carX = startCarX,
            carY = FLOOR_Y - CAR_RADIUS,
            carVx = 0f,
            carVy = 0f,
            carAngle = 0f,
            carGrounded = true,
            ballX = startBallX,
            ballY = FLOOR_Y - BALL_RADIUS,
            ballVx = 0f,
            ballVy = 0f,
            ballSpin = 0f,
            hasFlip = true,
            boostAmount = 100f,
            styleScore = prevScore,
            aiPhaseLabelAr = AiPhase.SETUP_APPROACH.labelAr
        )
        aiPhase = AiPhase.SETUP_APPROACH
        phaseTimer = 0f
        resetCooldown = 0f
        jumpCooldown = 0f
        stallCooldown = 0f
        stallHoverTimer = 0f
        lastBannerType = null
    }

    fun step(
        dt: Float,
        aiAutopilot: Boolean,
        manualInputs: ManualInputs,
        unlimitedBoost: Boolean = true
    ): Pair<ArenaFrame, TrickEvent?> {
        val clampedDt = dt.coerceIn(0.005f, 0.033f)
        phaseTimer += clampedDt
        if (resetCooldown > 0f) resetCooldown -= clampedDt
        if (jumpCooldown > 0f) jumpCooldown -= clampedDt
        if (stallCooldown > 0f) stallCooldown -= clampedDt
        if (stallHoverTimer > 0f) stallHoverTimer -= clampedDt

        var newTrick: TrickEvent? = null

        var carX = frame.carX
        var carY = frame.carY
        var carVx = frame.carVx
        var carVy = frame.carVy
        var carAngle = frame.carAngle
        var carGrounded = frame.carGrounded
        var ballX = frame.ballX
        var ballY = frame.ballY
        var ballVx = frame.ballVx
        var ballVy = frame.ballVy
        var ballSpin = frame.ballSpin
        var hasFlip = frame.hasFlip
        var boostAmount = frame.boostAmount

        var resetFlashTimer = (frame.resetFlashTimer - clampedDt).coerceAtLeast(0f)
        var resetFlashX = frame.resetFlashX
        var resetFlashY = frame.resetFlashY
        var shotFlashTimer = (frame.shotFlashTimer - clampedDt).coerceAtLeast(0f)
        var shotFlashColor = if (shotFlashTimer > 0f) frame.shotFlashColor else 0
        var goalExplosionTimer = (frame.goalExplosionTimer - clampedDt).coerceAtLeast(0f)
        var resetChainCount = frame.resetChainCount
        var stallCount = frame.stallCount
        var styleScore = frame.styleScore
        var activeBannerAr = frame.activeBannerAr
        var activeBannerEn = frame.activeBannerEn
        var bannerTimer = (frame.bannerTimer - clampedDt).coerceAtLeast(0f)

        // 1. Determine control inputs (Manual overrides AI if touched)
        val (joyX, joyY, wantBoost, wantJump, wantStall) = if (manualInputs.active || !aiAutopilot) {
            ControlSignal(
                joyX = manualInputs.joyX,
                joyY = manualInputs.joyY,
                boost = manualInputs.boost,
                jump = manualInputs.jumpPressed,
                stall = manualInputs.stallPressed
            )
        } else {
            computeAiControlSignal(
                carX, carY, carVx, carVy, carAngle, carGrounded,
                ballX, ballY, ballVx, ballVy, hasFlip, resetChainCount, clampedDt
            )
        }

        // 2. Apply car steering & physics
        if (carGrounded) {
            val targetVx = joyX * 680f
            carVx += (targetVx - carVx) * (clampedDt * 9f).coerceAtMost(1f)
            if (wantBoost && boostAmount > 0f) {
                carVx += (if (joyX >= -0.1f) 1f else -1f) * 950f * clampedDt
                if (!unlimitedBoost) boostAmount = (boostAmount - 26f * clampedDt).coerceAtLeast(0f)
            }
            // Gently level angle on ground/curve
            val targetGroundAngle = if (carX < LEFT_WALL + CORNER_RADIUS && carY > FLOOR_Y - CORNER_RADIUS) {
                -0.45f
            } else if (carX > RIGHT_WALL - CORNER_RADIUS && carY > FLOOR_Y - CORNER_RADIUS) {
                0.45f
            } else {
                0f
            }
            carAngle = lerpAngle(carAngle, targetGroundAngle, clampedDt * 12f)

            if (wantJump && jumpCooldown <= 0f) {
                carVy = -530f
                carGrounded = false
                hasFlip = true
                jumpCooldown = 0.25f
                spawnSparks(carX, carY + 24f, 6, 3)
            }
        } else {
            // Aerial rotation from joystick
            if (abs(joyX) > 0.08f || abs(joyY) > 0.08f) {
                val targetAngle = atan2(joyY, joyX)
                carAngle = lerpAngle(carAngle, targetAngle, clampedDt * 11f)
            }

            // Aerial boost thrust along car forward vector
            if (wantBoost && boostAmount > 0f) {
                val thrust = 1320f * clampedDt
                carVx += cos(carAngle) * thrust
                carVy += sin(carAngle) * thrust
                if (!unlimitedBoost) boostAmount = (boostAmount - 22f * clampedDt).coerceAtLeast(0f)

                val tailX = carX - cos(carAngle) * 32f
                val tailY = carY - sin(carAngle) * 32f
                boostTrailBuffer.addFirst(TrailPoint(tailX, tailY, 1f))
                if (boostTrailBuffer.size > 18) boostTrailBuffer.removeLast()
            }

            // Gravity (suspended during stall hover!)
            if (stallHoverTimer > 0f) {
                carVy *= 0.88f
            } else {
                carVy += GRAVITY * clampedDt
            }

            // Stall (180 air-roll + neutral flip)
            if (wantStall && hasFlip && stallCooldown <= 0f) {
                hasFlip = false
                stallCooldown = 0.28f
                stallHoverTimer = 0.24f
                carVy = -110f
                carVx *= 0.85f
                lastStallAngleFlip = !lastStallAngleFlip
                stallCount++
                val ev = TrickEvent(frame.timeSec, TrickType.STALL, stallCount)
                recordedTricks.add(ev)
                newTrick = ev
                styleScore += ev.points
                activeBannerAr = ev.type.labelAr
                activeBannerEn = ev.type.labelEn
                bannerTimer = 1.25f
                spawnSparks(carX, carY, 10, 0)

                // If directly under ball, pop ball gently upward
                val dBall = hypot(ballX - carX, ballY - carY)
                if (dBall < BALL_RADIUS + CAR_RADIUS + 46f) {
                    ballVy = (ballVy * 0.25f) - 390f
                    ballVx = (ballVx * 0.7f) + (if (ballX < 1200f) 115f else 60f)
                }
            } else if (wantJump && hasFlip && jumpCooldown <= 0f) {
                // Air Dodge / Gold or Purple Finisher Flip
                hasFlip = false
                jumpCooldown = 0.3f
                val distToBall = hypot(ballX - carX, ballY - carY)
                val isGoldAlign = distToBall < 135f && activeRoutine.finisherType == FinisherType.GOLD_SHOT && aiPhase == AiPhase.FINISHER_ALIGN
                val isPurpleAlign = distToBall < 135f && activeRoutine.finisherType == FinisherType.PURPLE_SHOT && aiPhase == AiPhase.FINISHER_ALIGN

                if (isGoldAlign) {
                    // Gold Shot: back-wheel power flip burst
                    carVx = -320f
                    carVy = -180f
                    ballVx = 1140f
                    ballVy = ((GOAL_TOP_Y + GOAL_BOTTOM_Y) * 0.5f - ballY) * 1.15f - 120f
                    shotFlashTimer = 0.55f
                    shotFlashColor = 1
                    val ev = TrickEvent(frame.timeSec, TrickType.GOLD_SHOT, 1)
                    recordedTricks.add(ev)
                    newTrick = ev
                    styleScore += ev.points
                    activeBannerAr = ev.type.labelAr
                    activeBannerEn = ev.type.labelEn
                    bannerTimer = 1.5f
                    spawnSparks(ballX, ballY, 18, 2)
                } else if (isPurpleAlign) {
                    // Purple Shot: upward/forward purple pop
                    carVx = 160f
                    carVy = 120f
                    ballVx = 980f
                    ballVy = ((GOAL_TOP_Y + 95f) - ballY) * 1.3f - 180f
                    shotFlashTimer = 0.55f
                    shotFlashColor = 2
                    val ev = TrickEvent(frame.timeSec, TrickType.PURPLE_SHOT, 1)
                    recordedTricks.add(ev)
                    newTrick = ev
                    styleScore += ev.points
                    activeBannerAr = ev.type.labelAr
                    activeBannerEn = ev.type.labelEn
                    bannerTimer = 1.5f
                    spawnSparks(ballX, ballY, 18, 1)
                } else {
                    val flipDirX = if (abs(joyX) > 0.1f || abs(joyY) > 0.1f) joyX else cos(carAngle)
                    val flipDirY = if (abs(joyX) > 0.1f || abs(joyY) > 0.1f) joyY else sin(carAngle)
                    val len = hypot(flipDirX, flipDirY).coerceAtLeast(0.01f)
                    carVx += (flipDirX / len) * 520f
                    carVy = (carVy * 0.4f) + (flipDirY / len) * 420f
                }
            }
        }

        // Clamp car speed & integrate
        val carSpeed = hypot(carVx, carVy)
        if (carSpeed > MAX_CAR_SPEED) {
            carVx = (carVx / carSpeed) * MAX_CAR_SPEED
            carVy = (carVy / carSpeed) * MAX_CAR_SPEED
        }
        carX += carVx * clampedDt
        carY += carVy * clampedDt

        // Car Arena Collisions
        if (carY >= FLOOR_Y - CAR_RADIUS) {
            carY = FLOOR_Y - CAR_RADIUS
            if (carVy > 0f) carVy = 0f
            carGrounded = true
            hasFlip = true
            if (aiPhase != AiPhase.SETUP_APPROACH && aiPhase != AiPhase.CELEBRATE) {
                resetChainCount = 0
            }
            if (unlimitedBoost) boostAmount = 100f
        } else {
            carGrounded = false
        }
        if (carY <= CEILING_Y + CAR_RADIUS) {
            carY = CEILING_Y + CAR_RADIUS
            if (carVy < 0f) carVy = 60f
            hasFlip = true // Ceiling touch restores flip!
        }
        if (carX <= LEFT_WALL + CAR_RADIUS) {
            carX = LEFT_WALL + CAR_RADIUS
            if (carVx < 0f) carVx = -carVx * 0.35f
            hasFlip = true
        }
        if (carX >= RIGHT_WALL - CAR_RADIUS) {
            carX = RIGHT_WALL - CAR_RADIUS
            if (carVx > 0f) carVx = -carVx * 0.35f
            hasFlip = true
        }

        // 3. Ball Physics
        ballVy += GRAVITY * 0.86f * clampedDt
        ballVx *= 0.997f
        ballVy *= 0.997f
        val bSpeed = hypot(ballVx, ballVy)
        if (bSpeed > MAX_BALL_SPEED) {
            ballVx = (ballVx / bSpeed) * MAX_BALL_SPEED
            ballVy = (ballVy / bSpeed) * MAX_BALL_SPEED
        }
        ballX += ballVx * clampedDt
        ballY += ballVy * clampedDt
        ballSpin += (ballVx * 0.012f) * clampedDt

        ballTrailBuffer.addFirst(TrailPoint(ballX, ballY, 1f))
        if (ballTrailBuffer.size > 14) ballTrailBuffer.removeLast()

        // 4. Car <-> Ball Collision & FLIP RESET DETECTION
        val dx = ballX - carX
        val dy = ballY - carY
        val dist = hypot(dx, dy)
        val minDist = BALL_RADIUS + CAR_RADIUS
        if (dist < minDist && dist > 0.001f) {
            val nx = dx / dist
            val ny = dy / dist
            val overlap = minDist - dist

            // Separate cleanly
            ballX += nx * overlap * 0.72f
            ballY += ny * overlap * 0.72f
            carX -= nx * overlap * 0.28f
            carY -= ny * overlap * 0.28f

            // Check wheel normal for FLIP RESET!
            // Wheels point along (-sin(carAngle), cos(carAngle))
            val wheelNx = -sin(carAngle)
            val wheelNy = cos(carAngle)
            val wheelDot = nx * wheelNx + ny * wheelNy

            if (!carGrounded && wheelDot > 0.42f && resetCooldown <= 0f) {
                hasFlip = true
                resetCooldown = 0.26f
                resetChainCount++
                resetFlashTimer = 0.45f
                resetFlashX = (carX + ballX) * 0.5f
                resetFlashY = (carY + ballY) * 0.5f

                // Soft aerial touch so car stays near ball for chaining
                ballVx = (ballVx * 0.65f) + (carVx * 0.35f) + (nx * 90f)
                ballVy = -340f.coerceAtMost(ballVy * 0.35f - 280f)
                carVy = (carVy * 0.4f) + 60f

                val ev = TrickEvent(frame.timeSec, TrickType.FLIP_RESET, resetChainCount)
                recordedTricks.add(ev)
                newTrick = ev
                styleScore += ev.points * resetChainCount
                activeBannerAr = if (resetChainCount > 1) "جمب ريست x$resetChainCount!" else ev.type.labelAr
                activeBannerEn = if (resetChainCount > 1) "FLIP RESET x$resetChainCount" else ev.type.labelEn
                bannerTimer = 1.4f
                spawnSparks(resetFlashX, resetFlashY, 16, 1)
            } else {
                // Standard elastic impulse
                val relVx = ballVx - carVx
                val relVy = ballVy - carVy
                val sepVel = relVx * nx + relVy * ny
                if (sepVel < 0f) {
                    val bounce = 0.82f
                    val impulse = -(1f + bounce) * sepVel
                    ballVx += nx * impulse * 0.85f + carVx * 0.12f
                    ballVy += ny * impulse * 0.85f + carVy * 0.08f
                    carVx -= nx * impulse * 0.15f
                    carVy -= ny * impulse * 0.15f
                }

                // Ceiling pinch detection
                if (ballY < CEILING_Y + BALL_RADIUS + 42f && carY < CEILING_Y + CAR_RADIUS + 95f && activeRoutine.finisherType == FinisherType.CEILING_PINCH) {
                    ballVx = 1220f
                    ballVy = 260f
                    shotFlashTimer = 0.5f
                    shotFlashColor = 1
                    val ev = TrickEvent(frame.timeSec, TrickType.CEILING_PINCH, 1)
                    recordedTricks.add(ev)
                    newTrick = ev
                    styleScore += ev.points
                    activeBannerAr = ev.type.labelAr
                    activeBannerEn = ev.type.labelEn
                    bannerTimer = 1.45f
                    spawnSparks(ballX, ballY, 20, 0)
                }
            }
        }

        // 5. Ball Arena Walls & Goals
        val inRightGoalMouth = ballY in (GOAL_TOP_Y + 18f)..(GOAL_BOTTOM_Y - 18f)
        val inLeftGoalMouth = ballY in (GOAL_TOP_Y + 18f)..(GOAL_BOTTOM_Y - 18f)

        if (ballY >= FLOOR_Y - BALL_RADIUS) {
            ballY = FLOOR_Y - BALL_RADIUS
            ballVy = -abs(ballVy) * 0.76f
            if (abs(ballVy) < 40f) ballVy = 0f
        }
        if (ballY <= CEILING_Y + BALL_RADIUS) {
            ballY = CEILING_Y + BALL_RADIUS
            ballVy = abs(ballVy) * 0.78f
        }
        if (ballX <= LEFT_WALL + BALL_RADIUS && !inLeftGoalMouth) {
            ballX = LEFT_WALL + BALL_RADIUS
            ballVx = abs(ballVx) * 0.8f
        }
        if (ballX >= RIGHT_WALL - BALL_RADIUS && !inRightGoalMouth) {
            ballX = RIGHT_WALL - BALL_RADIUS
            ballVx = -abs(ballVx) * 0.8f
            // Backboard rebound for Double Tap!
            if (aiPhase == AiPhase.FINISHER_ALIGN && activeRoutine.finisherType == FinisherType.DOUBLE_TAP) {
                aiPhase = AiPhase.FOLLOW_REBOUND
            }
        }

        // Curved bottom corner ramps (just like Sideswipe!)
        applyCornerCurve(ballX, ballY, ballVx, ballVy, BALL_RADIUS)?.let { (nx, ny, nvx, nvy) ->
            ballX = nx; ballY = ny; ballVx = nvx; ballVy = nvy
        }

        // Goal scored check (right goal or left goal)
        if ((ballX > RIGHT_WALL + 14f && inRightGoalMouth) || (ballX < LEFT_WALL - 14f && inLeftGoalMouth)) {
            if (aiPhase != AiPhase.CELEBRATE) {
                aiPhase = AiPhase.CELEBRATE
                phaseTimer = 0f
                goalExplosionTimer = 1.6f
                val goalEv = TrickEvent(frame.timeSec, TrickType.GOAL, resetChainCount.coerceAtLeast(1))
                recordedTricks.add(goalEv)
                newTrick = goalEv
                styleScore += goalEv.points + (resetChainCount * 200)
                activeBannerAr = if (activeRoutine.finisherType == FinisherType.DOUBLE_TAP && resetChainCount >= 1) {
                    "دبل تاب + هدف!"
                } else {
                    goalEv.type.labelAr
                }
                activeBannerEn = goalEv.type.labelEn
                bannerTimer = 1.8f
                spawnSparks(ballX, ballY, 36, 2)
                spawnSparks(ballX, ballY, 24, 1)
            }
            // Keep ball inside goal net
            ballVx *= 0.9f
            ballVy *= 0.9f
            ballX = ballX.coerceIn(LEFT_WALL - 55f, RIGHT_WALL + 55f)
        }

        // Auto-reset after celebration
        if (aiAutopilot && aiPhase == AiPhase.CELEBRATE && phaseTimer > 1.75f) {
            resetArena(keepScore = true)
            return Pair(frame, newTrick)
        }

        // Update particles & trails
        updateParticles(clampedDt)
        val fadedBallTrail = ballTrailBuffer.mapIndexed { idx, p ->
            p.copy(alpha = (1f - idx / 14f).coerceIn(0f, 1f))
        }
        val fadedBoostTrail = boostTrailBuffer.mapIndexed { idx, p ->
            p.copy(alpha = (1f - idx / 18f).coerceIn(0f, 1f))
        }

        frame = ArenaFrame(
            timeSec = frame.timeSec + clampedDt,
            carX = carX,
            carY = carY,
            carVx = carVx,
            carVy = carVy,
            carAngle = carAngle,
            carGrounded = carGrounded,
            ballX = ballX,
            ballY = ballY,
            ballVx = ballVx,
            ballVy = ballVy,
            ballSpin = ballSpin,
            hasFlip = hasFlip,
            boostAmount = boostAmount,
            joyX = joyX,
            joyY = joyY,
            isBoosting = wantBoost,
            isJumping = wantJump,
            isStalling = wantStall,
            resetFlashTimer = resetFlashTimer,
            resetFlashX = resetFlashX,
            resetFlashY = resetFlashY,
            shotFlashTimer = shotFlashTimer,
            shotFlashColor = shotFlashColor,
            goalExplosionTimer = goalExplosionTimer,
            resetChainCount = resetChainCount,
            stallCount = stallCount,
            styleScore = styleScore,
            activeBannerAr = activeBannerAr,
            activeBannerEn = activeBannerEn,
            bannerTimer = bannerTimer,
            aiPhaseLabelAr = aiPhase.labelAr,
            ballTrail = fadedBallTrail,
            boostTrail = fadedBoostTrail,
            particles = particlesBuffer.toList()
        )

        return Pair(frame, newTrick)
    }

    private data class ControlSignal(
        val joyX: Float,
        val joyY: Float,
        val boost: Boolean,
        val jump: Boolean,
        val stall: Boolean
    )

    private fun computeAiControlSignal(
        carX: Float,
        carY: Float,
        carVx: Float,
        carVy: Float,
        carAngle: Float,
        carGrounded: Boolean,
        ballX: Float,
        ballY: Float,
        ballVx: Float,
        ballVy: Float,
        hasFlip: Boolean,
        resetChainCount: Int,
        dt: Float
    ): ControlSignal {
        val dist = hypot(ballX - carX, ballY - carY)

        if (aiPhase == AiPhase.CELEBRATE) {
            return ControlSignal(0.3f, -0.8f, boost = true, jump = carGrounded, stall = false)
        }

        // Fail-safe recovery if ball dropped flat on ground while in aerial phase
        if (ballY > FLOOR_Y - BALL_RADIUS - 14f && abs(ballVy) < 50f && aiPhase != AiPhase.SETUP_APPROACH && phaseTimer > 1.0f) {
            aiPhase = AiPhase.SETUP_APPROACH
            phaseTimer = 0f
        }

        return when (aiPhase) {
            AiPhase.SETUP_APPROACH -> {
                val targetX = (ballX - 95f).coerceAtLeast(LEFT_WALL + 40f)
                val diffX = targetX - carX
                val joyX = (diffX / 120f).coerceIn(-1f, 1f)
                val shouldBoost = abs(diffX) > 130f

                if (dist < 130f && carX < ballX) {
                    aiPhase = AiPhase.POP_LAUNCH
                    phaseTimer = 0f
                }
                ControlSignal(joyX, 0f, boost = shouldBoost, jump = false, stall = false)
            }

            AiPhase.POP_LAUNCH -> {
                if (dist < BALL_RADIUS + CAR_RADIUS + 26f) {
                    // Launch ball into aerial freestyle arc!
                    val popVy = when (activeRoutine.approachMode) {
                        ApproachMode.CEILING_DROP -> -760f
                        ApproachMode.WALL_CLIMB -> -650f
                        ApproachMode.GROUND_POP -> -610f
                    }
                    val popVx = when (activeRoutine.approachMode) {
                        ApproachMode.WALL_CLIMB -> 290f
                        ApproachMode.CEILING_DROP -> 260f
                        ApproachMode.GROUND_POP -> 240f
                    }
                    // Apply clean chip impulse via car nudge
                    frame = frame.copy(ballVy = popVy, ballVx = popVx)
                    aiPhase = AiPhase.AERIAL_UNDER_BALL
                    phaseTimer = 0f
                    ControlSignal(0.35f, -0.95f, boost = true, jump = true, stall = false)
                } else {
                    ControlSignal(1f, -0.25f, boost = true, jump = false, stall = false)
                }
            }

            AiPhase.AERIAL_UNDER_BALL -> {
                // Transition to finisher once target resets achieved or close to goal
                if (resetChainCount >= activeRoutine.targetResets || (ballX > 1210f && resetChainCount >= 1)) {
                    aiPhase = AiPhase.FINISHER_ALIGN
                    phaseTimer = 0f
                    return ControlSignal(0.8f, -0.2f, boost = true, jump = false, stall = false)
                }

                // Target right underneath the ball (predicted slightly ahead)
                val predBallX = ballX + ballVx * 0.14f
                val predBallY = ballY + ballVy * 0.14f
                val targetX = predBallX - 10f
                val targetY = (predBallY + 56f).coerceAtMost(FLOOR_Y - 60f)

                val errX = targetX - carX
                val errY = targetY - carY

                // If close under ball, rotate upside-down (angle = PI) so wheels hit the ball for Flip Reset!
                val nearUnderBall = dist < 135f && carY > ballY + 12f
                val desiredVecX: Float
                val desiredVecY: Float
                if (nearUnderBall) {
                    // Upside down (carAngle -> PI), slight tilt toward goal
                    desiredVecX = -1f
                    desiredVecY = if (errX > 15f) -0.22f else 0.12f
                } else {
                    val pdVx = errX * 3.8f - carVx * 0.55f
                    val pdVy = errY * 4.6f - carVy * 0.55f - 280f
                    val mag = hypot(pdVx, pdVy).coerceAtLeast(1f)
                    desiredVecX = (pdVx / mag).coerceIn(-1f, 1f)
                    desiredVecY = (pdVy / mag).coerceIn(-1f, 1f)
                }

                // If we just got a flip reset, transition to STALL_CHAIN!
                if (resetCooldown > 0.15f && resetChainCount > 0) {
                    aiPhase = AiPhase.STALL_CHAIN
                    phaseTimer = 0f
                }

                val needBoost = (carY > targetY - 12f || abs(errX) > 45f) && !nearUnderBall
                ControlSignal(
                    joyX = desiredVecX,
                    joyY = desiredVecY,
                    boost = needBoost || (nearUnderBall && carY > ballY + 62f),
                    jump = carGrounded,
                    stall = false
                )
            }

            AiPhase.STALL_CHAIN -> {
                if (resetChainCount >= activeRoutine.targetResets || ballX > 1230f) {
                    aiPhase = AiPhase.FINISHER_ALIGN
                    phaseTimer = 0f
                    return ControlSignal(0.8f, -0.2f, boost = true, jump = false, stall = false)
                }

                // Wait briefly under ball then trigger Stall!
                if (hasFlip && phaseTimer > 0.14f && dist < 115f) {
                    aiPhase = AiPhase.AERIAL_UNDER_BALL
                    phaseTimer = 0f
                    return ControlSignal(-1f, 0f, boost = false, jump = false, stall = true)
                }

                if (phaseTimer > 0.45f) {
                    aiPhase = AiPhase.AERIAL_UNDER_BALL
                    phaseTimer = 0f
                }
                ControlSignal(-1f, -0.2f, boost = carY > ballY + 75f, jump = false, stall = false)
            }

            AiPhase.FINISHER_ALIGN -> {
                val targetGoalX = RIGHT_WALL
                val targetGoalY = when (activeRoutine.finisherType) {
                    FinisherType.DOUBLE_TAP -> GOAL_TOP_Y - 85f // Aim at backboard above goal
                    FinisherType.PURPLE_SHOT -> GOAL_TOP_Y + 95f
                    FinisherType.CEILING_PINCH -> CEILING_Y + 50f
                    FinisherType.GOLD_SHOT -> (GOAL_TOP_Y + GOAL_BOTTOM_Y) * 0.5f
                }

                val approachX = ballX - 66f
                val approachY = ballY + 26f
                val errX = approachX - carX
                val errY = approachY - carY
                val mag = hypot(errX, errY).coerceAtLeast(1f)

                val shouldFlipNow = dist < 112f && hasFlip && phaseTimer > 0.12f
                val aimX = if (activeRoutine.finisherType == FinisherType.GOLD_SHOT && dist < 130f) {
                    -0.9f
                } else {
                    ((targetGoalX - ballX) / 600f).coerceIn(0.3f, 1f)
                }
                val aimY = ((targetGoalY - ballY) / 500f).coerceIn(-0.85f, 0.5f)

                ControlSignal(
                    joyX = if (dist < 140f) aimX else (errX / mag).coerceIn(-1f, 1f),
                    joyY = if (dist < 140f) aimY else ((errY - 120f) / mag).coerceIn(-1f, 1f),
                    boost = true,
                    jump = shouldFlipNow,
                    stall = false
                )
            }

            AiPhase.FOLLOW_REBOUND -> {
                val errX = (ballX - 55f) - carX
                val errY = (ballY + 20f) - carY
                val mag = hypot(errX, errY).coerceAtLeast(1f)
                val shouldTap = dist < 110f && hasFlip
                ControlSignal(
                    joyX = (errX / mag).coerceIn(-1f, 1f),
                    joyY = (errY / mag).coerceIn(-1f, 1f),
                    boost = true,
                    jump = shouldTap,
                    stall = false
                )
            }

            AiPhase.CELEBRATE -> ControlSignal(0.3f, -0.8f, boost = true, jump = carGrounded, stall = false)
        }
    }

    private fun applyCornerCurve(
        bx: Float,
        by: Float,
        bvx: Float,
        bvy: Float,
        radius: Float
    ): Quad? {
        // Bottom-left corner arc
        val blCx = LEFT_WALL + CORNER_RADIUS
        val blCy = FLOOR_Y - CORNER_RADIUS
        if (bx < blCx && by > blCy) {
            val dx = bx - blCx
            val dy = by - blCy
            val d = hypot(dx, dy)
            val maxD = CORNER_RADIUS - radius
            if (d > maxD && d > 0.01f) {
                val nx = dx / d
                val ny = dy / d
                val rx = blCx + nx * maxD
                val ry = blCy + ny * maxD
                val dot = bvx * nx + bvy * ny
                val nvx = if (dot > 0f) bvx - 1.75f * dot * nx else bvx
                val nvy = if (dot > 0f) bvy - 1.75f * dot * ny else bvy
                return Quad(rx, ry, nvx, nvy)
            }
        }
        // Bottom-right corner arc
        val brCx = RIGHT_WALL - CORNER_RADIUS
        val brCy = FLOOR_Y - CORNER_RADIUS
        if (bx > brCx && by > brCy) {
            val dx = bx - brCx
            val dy = by - brCy
            val d = hypot(dx, dy)
            val maxD = CORNER_RADIUS - radius
            if (d > maxD && d > 0.01f) {
                val nx = dx / d
                val ny = dy / d
                val rx = brCx + nx * maxD
                val ry = brCy + ny * maxD
                val dot = bvx * nx + bvy * ny
                val nvx = if (dot > 0f) bvx - 1.75f * dot * nx else bvx
                val nvy = if (dot > 0f) bvy - 1.75f * dot * ny else bvy
                return Quad(rx, ry, nvx, nvy)
            }
        }
        return null
    }

    private data class Quad(val x: Float, val y: Float, val vx: Float, val vy: Float)

    private fun spawnSparks(x: Float, y: Float, count: Int, colorType: Int) {
        repeat(count) {
            val ang = Random.nextFloat() * 2f * PI.toFloat()
            val spd = 120f + Random.nextFloat() * 440f
            particlesBuffer.add(
                Particle(
                    x = x,
                    y = y,
                    vx = cos(ang) * spd,
                    vy = sin(ang) * spd,
                    life = 0.6f + Random.nextFloat() * 0.45f,
                    maxLife = 1.0f,
                    colorType = colorType
                )
            )
        }
        if (particlesBuffer.size > 140) {
            particlesBuffer.subList(0, particlesBuffer.size - 140).clear()
        }
    }

    private fun updateParticles(dt: Float) {
        val iter = particlesBuffer.listIterator()
        while (iter.hasNext()) {
            val p = iter.next()
            val nextLife = p.life - dt
            if (nextLife <= 0f) {
                iter.remove()
            } else {
                iter.set(
                    p.copy(
                        x = p.x + p.vx * dt,
                        y = p.y + p.vy * dt,
                        vy = p.vy + 220f * dt,
                        life = nextLife
                    )
                )
            }
        }
    }

    private fun lerpAngle(current: Float, target: Float, factor: Float): Float {
        var diff = (target - current) % (2f * PI.toFloat())
        if (diff > PI) diff -= (2f * PI.toFloat())
        if (diff < -PI) diff += (2f * PI.toFloat())
        return current + diff * factor.coerceIn(0f, 1f)
    }
}
