package com.example.engine

import androidx.compose.runtime.Immutable

enum class TrickType(
    val labelAr: String,
    val labelEn: String,
    val points: Int
) {
    FLIP_RESET("جمب ريست!", "FLIP RESET", 350),
    STALL("ستال هوائي!", "AIR STALL", 250),
    WALL_AIR_DRIBBLE("دربل من الجدار", "WALL AIR DRIBBLE", 200),
    GOLD_SHOT("قولد شوت!", "GOLD SHOT", 500),
    PURPLE_SHOT("بربل شوت!", "PURPLE SHOT", 500),
    CEILING_PINCH("سيلينق بينش!", "CEILING PINCH", 600),
    DOUBLE_TAP("دبل تاب!", "DOUBLE TAP", 650),
    GOAL("هدف استعراضي!", "FREESTYLE GOAL", 1000)
}

enum class FinisherType(val labelAr: String) {
    GOLD_SHOT("قولد شوت"),
    PURPLE_SHOT("بربل شوت"),
    DOUBLE_TAP("دبل تاب"),
    CEILING_PINCH("سيلينق بينش")
}

enum class ApproachMode {
    GROUND_POP,
    WALL_CLIMB,
    CEILING_DROP
}

@Immutable
data class TrickEvent(
    val timestampSec: Float,
    val type: TrickType,
    val chainCount: Int = 1,
    val points: Int = type.points
)

@Immutable
data class TrailPoint(
    val x: Float,
    val y: Float,
    val alpha: Float
)

@Immutable
data class Particle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val life: Float,
    val maxLife: Float,
    val colorType: Int // 0 = cyan, 1 = magenta, 2 = gold, 3 = white
)

@Immutable
data class ArenaFrame(
    val timeSec: Float = 0f,
    val carX: Float = 360f,
    val carY: Float = 784f,
    val carVx: Float = 0f,
    val carVy: Float = 0f,
    val carAngle: Float = 0f,
    val carGrounded: Boolean = true,
    val ballX: Float = 560f,
    val ballY: Float = 774f,
    val ballVx: Float = 0f,
    val ballVy: Float = 0f,
    val ballSpin: Float = 0f,
    val hasFlip: Boolean = true,
    val boostAmount: Float = 100f,
    val joyX: Float = 0f,
    val joyY: Float = 0f,
    val isBoosting: Boolean = false,
    val isJumping: Boolean = false,
    val isStalling: Boolean = false,
    val resetFlashTimer: Float = 0f,
    val resetFlashX: Float = 0f,
    val resetFlashY: Float = 0f,
    val shotFlashTimer: Float = 0f,
    val shotFlashColor: Int = 0, // 0 = none, 1 = gold, 2 = purple
    val goalExplosionTimer: Float = 0f,
    val resetChainCount: Int = 0,
    val stallCount: Int = 0,
    val styleScore: Int = 0,
    val activeBannerAr: String = "",
    val activeBannerEn: String = "",
    val bannerTimer: Float = 0f,
    val aiPhaseLabelAr: String = "تجهيز الكرة",
    val ballTrail: List<TrailPoint> = emptyList(),
    val boostTrail: List<TrailPoint> = emptyList(),
    val particles: List<Particle> = emptyList()
)

@Immutable
data class TrickRoutine(
    val id: String,
    val titleAr: String,
    val titleEn: String,
    val styleDescriptionAr: String,
    val targetResets: Int,
    val approachMode: ApproachMode,
    val finisherType: FinisherType,
    val aggression: Float = 0.85f,
    val aiCommentAr: String = ""
)

object PresetRoutines {
    val MultiResetStall = TrickRoutine(
        id = "preset_multi_reset",
        titleAr = "ستال ريست x3",
        titleEn = "TRIPLE STALL RESET",
        styleDescriptionAr = "سلسلة جمب ريست متتالية في الهواء مع ستال 180 درجة وإنهاء قولد شوت",
        targetResets = 3,
        approachMode = ApproachMode.GROUND_POP,
        finisherType = FinisherType.GOLD_SHOT,
        aggression = 0.9f,
        aiCommentAr = "البوت يرفع الكرة ثم يقلب السيارة تحتها لتجديد القفزة 3 مرات متتالية!"
    )

    val WallGoldShot = TrickRoutine(
        id = "preset_wall_gold",
        titleAr = "قولد شوت من الجدار",
        titleEn = "WALL TO GOLD SHOT",
        styleDescriptionAr = "صعود على منحنى الجدار مع دربل هوائي ثم جمب ريست وإنهاء قولد شوت صاروخي",
        targetResets = 2,
        approachMode = ApproachMode.WALL_CLIMB,
        finisherType = FinisherType.GOLD_SHOT,
        aggression = 0.95f,
        aiCommentAr = "تسديد قولد شوت بظهر السيارة بعد أخذ ريست نظيف من الجدار."
    )

    val PurplePopChain = TrickRoutine(
        id = "preset_purple_pop",
        titleAr = "بربل شوت مع ريست",
        titleEn = "PURPLE POP RESET",
        styleDescriptionAr = "حمل الكرة تحتها وتنفيذ جمب ريست ثم ضربة بربل شوت في الزاوية العليا",
        targetResets = 2,
        approachMode = ApproachMode.GROUND_POP,
        finisherType = FinisherType.PURPLE_SHOT,
        aggression = 0.85f,
        aiCommentAr = "توجيه العجلات أسفل الكرة لإطلاق بربل شوت عالية الدقة."
    )

    val CeilingPinchDouble = TrickRoutine(
        id = "preset_ceiling_double",
        titleAr = "سقف + دبل تاب",
        titleEn = "CEILING PINCH & DOUBLE",
        styleDescriptionAr = "سيلينق بينش من السقف ثم متابعة هوائية لدبل تاب في المرمى",
        targetResets = 1,
        approachMode = ApproachMode.CEILING_DROP,
        finisherType = FinisherType.DOUBLE_TAP,
        aggression = 0.92f,
        aiCommentAr = "استخدام السقف لكسب السرعة مع متابعة الارتداد فوق العارضة."
    )

    val allPresets = listOf(
        MultiResetStall,
        WallGoldShot,
        PurplePopChain,
        CeilingPinchDouble
    )
}
