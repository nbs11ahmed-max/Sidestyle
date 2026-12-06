package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.engine.ApproachMode
import com.example.engine.FinisherType
import com.example.engine.TrickRoutine
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "FreestyleAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class FreestyleAiRepository {

    private val routineSchema = Schema.obj(
        properties = mapOf(
            "titleAr" to Schema.string(description = "Short catchy Arabic title for the freestyle combo"),
            "titleEn" to Schema.string(description = "Short uppercase English HUD badge title"),
            "styleDescriptionAr" to Schema.string(description = "Arabic description of the freestyle tricks sequence"),
            "targetResets" to Schema.integer(description = "Number of flip resets / jump resets to chain (1 to 4)"),
            "approachMode" to Schema.enumeration(
                values = listOf("GROUND_POP", "WALL_CLIMB", "CEILING_DROP"),
                description = "How the AI bot initiates the aerial setup"
            ),
            "finisherType" to Schema.enumeration(
                values = listOf("GOLD_SHOT", "PURPLE_SHOT", "DOUBLE_TAP", "CEILING_PINCH"),
                description = "Signature finishing shot into the goal"
            ),
            "aggression" to Schema.double(description = "Boost and aerial speed multiplier between 0.7 and 1.0"),
            "aiCommentAr" to Schema.string(description = "Exciting Arabic commentary explaining the mechanics used")
        )
    )

    private val visionAnalysisSchema = Schema.obj(
        properties = mapOf(
            "analysisAr" to Schema.string(description = "Detailed Arabic breakdown of car angle, ball height, flip reset timing, and mechanics in the screenshot"),
            "titleAr" to Schema.string(description = "Short Arabic title for the recreated freestyle routine"),
            "titleEn" to Schema.string(description = "Short uppercase English HUD badge title"),
            "styleDescriptionAr" to Schema.string(description = "Arabic summary of the routine to execute"),
            "targetResets" to Schema.integer(description = "Number of flip resets to chain (1 to 4)"),
            "approachMode" to Schema.enumeration(
                values = listOf("GROUND_POP", "WALL_CLIMB", "CEILING_DROP"),
                description = "Setup approach mode"
            ),
            "finisherType" to Schema.enumeration(
                values = listOf("GOLD_SHOT", "PURPLE_SHOT", "DOUBLE_TAP", "CEILING_PINCH"),
                description = "Finishing shot type"
            ),
            "aiCommentAr" to Schema.string(description = "Arabic pro tip for perfecting this mechanic")
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are an expert Rocket League Sideswipe freestyle coach and AI choreography director.
            You understand mobile 2D car soccer mechanics deeply: Flip Resets (Jump Resets by touching wheels to the ball mid-air),
            180-degree Air Stalls, Gold Shots (back-wheel power flip), Purple Shots (under-car pop), Ceiling Pinches, Wall Air Dribbles, and Double Taps.
            Always return accurate, natural Arabic descriptions and authentic Sideswipe freestyle terminology.
            """.trimIndent()
        )
    }

    private fun routineGenConfig(level: ThinkingLevel, schema: Schema) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryRoutineModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = routineGenConfig(ThinkingLevel.LOW, routineSchema),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackRoutineModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = routineGenConfig(ThinkingLevel.MINIMAL, routineSchema),
            systemInstruction = systemPrompt
        )
    }

    private val primaryVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = routineGenConfig(ThinkingLevel.LOW, visionAnalysisSchema),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = routineGenConfig(ThinkingLevel.MINIMAL, visionAnalysisSchema),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateTrickRoutine(userPrompt: String): TrickRoutine {
        val promptText = "Design a Rocket League Sideswipe freestyle routine for this request: $userPrompt"
        val jsonStr = runWithFallback(primaryRoutineModel, fallbackRoutineModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonStr.isBlank()) {
            throw IllegalStateException("أعاد الذكاء الاصطناعي استجابة فارغة.")
        }

        val json = JSONObject(jsonStr)
        val approach = runCatching {
            ApproachMode.valueOf(json.optString("approachMode", "GROUND_POP"))
        }.getOrDefault(ApproachMode.GROUND_POP)

        val finisher = runCatching {
            FinisherType.valueOf(json.optString("finisherType", "GOLD_SHOT"))
        }.getOrDefault(FinisherType.GOLD_SHOT)

        return TrickRoutine(
            id = "ai_${System.currentTimeMillis()}",
            titleAr = json.optString("titleAr", "كومبو استعراضي AI"),
            titleEn = json.optString("titleEn", "AI FREESTYLE"),
            styleDescriptionAr = json.optString("styleDescriptionAr", userPrompt),
            targetResets = json.optInt("targetResets", 2).coerceIn(1, 4),
            approachMode = approach,
            finisherType = finisher,
            aggression = json.optDouble("aggression", 0.9).toFloat().coerceIn(0.7f, 1.0f),
            aiCommentAr = json.optString("aiCommentAr", "")
        )
    }

    suspend fun analyzeGameplayScreenshot(
        bitmap: Bitmap,
        userNote: String
    ): Pair<TrickRoutine, String> {
        val scaledBitmap = scaleDownIfNeeded(bitmap, maxDim = 1024)
        val prompt = content {
            image(scaledBitmap)
            text(
                "Analyze this Rocket League Sideswipe gameplay frame. Identify the aerial/flip-reset/shot mechanics shown " +
                    "(and note: ${userNote.ifBlank { "no extra note" }}), explain how to style it in Arabic, and build a matching TrickRoutine."
            )
        }

        val jsonStr = runWithFallback(primaryVisionModel, fallbackVisionModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonStr.isBlank()) {
            throw IllegalStateException("أعاد نموذج الرؤية استجابة فارغة.")
        }

        val json = JSONObject(jsonStr)
        val analysisAr = json.optString("analysisAr", "تم تحليل اللقطة بنجاح.")
        val approach = runCatching {
            ApproachMode.valueOf(json.optString("approachMode", "GROUND_POP"))
        }.getOrDefault(ApproachMode.GROUND_POP)
        val finisher = runCatching {
            FinisherType.valueOf(json.optString("finisherType", "PURPLE_SHOT"))
        }.getOrDefault(FinisherType.PURPLE_SHOT)

        val routine = TrickRoutine(
            id = "vision_${System.currentTimeMillis()}",
            titleAr = json.optString("titleAr", "محاكاة اللقطة AI"),
            titleEn = json.optString("titleEn", "AI RECREATION"),
            styleDescriptionAr = json.optString("styleDescriptionAr", analysisAr),
            targetResets = json.optInt("targetResets", 2).coerceIn(1, 4),
            approachMode = approach,
            finisherType = finisher,
            aggression = 0.92f,
            aiCommentAr = json.optString("aiCommentAr", "")
        )
        return routine to analysisAr
    }

    private val hudCalibrationSchema = Schema.obj(
        properties = mapOf(
            "joyX" to Schema.double(description = "Normalized X (0.0 to 1.0) of virtual joystick center"),
            "joyY" to Schema.double(description = "Normalized Y (0.0 to 1.0) of virtual joystick center"),
            "boostX" to Schema.double(description = "Normalized X (0.0 to 1.0) of Boost button"),
            "boostY" to Schema.double(description = "Normalized Y (0.0 to 1.0) of Boost button"),
            "jumpX" to Schema.double(description = "Normalized X (0.0 to 1.0) of Jump button"),
            "jumpY" to Schema.double(description = "Normalized Y (0.0 to 1.0) of Jump button"),
            "stallX" to Schema.double(description = "Normalized X (0.0 to 1.0) of Air Roll / 180 Stall button"),
            "stallY" to Schema.double(description = "Normalized Y (0.0 to 1.0) of Air Roll / 180 Stall button"),
            "tipAr" to Schema.string(description = "Short Arabic note on detected screen layout and next trick")
        )
    )

    private val primaryHudModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = routineGenConfig(ThinkingLevel.LOW, hudCalibrationSchema),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackHudModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = routineGenConfig(ThinkingLevel.MINIMAL, hudCalibrationSchema),
            systemInstruction = systemPrompt
        )
    }

    suspend fun detectControlsFromScreen(bitmap: Bitmap): Pair<com.example.overlay.OverlayCalibration, String> {
        val scaled = scaleDownIfNeeded(bitmap, maxDim = 960)
        val prompt = content {
            image(scaled)
            text(
                "Locate the Rocket League Sideswipe HUD controls in this screenshot as normalized coordinates (0.0..1.0): " +
                    "bottom-left virtual joystick center (joyX, joyY), Boost button (boostX, boostY), Jump button (jumpX, jumpY), " +
                    "and Air-Roll / 180 Stall button (stallX, stallY). Return a brief Arabic tipAr."
            )
        }
        val jsonStr = runWithFallback(primaryHudModel, fallbackHudModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonStr.isBlank()) {
            throw IllegalStateException("لم يرجع الذكاء الاصطناعي إحداثيات الأزرار.")
        }
        val json = JSONObject(jsonStr)
        val cal = com.example.overlay.OverlayCalibration(
            joystick = com.example.overlay.ControlPoint(
                json.optDouble("joyX", 0.14).toFloat().coerceIn(0.05f, 0.45f),
                json.optDouble("joyY", 0.78).toFloat().coerceIn(0.45f, 0.94f)
            ),
            boost = com.example.overlay.ControlPoint(
                json.optDouble("boostX", 0.66).toFloat().coerceIn(0.5f, 0.95f),
                json.optDouble("boostY", 0.85).toFloat().coerceIn(0.45f, 0.94f)
            ),
            jump = com.example.overlay.ControlPoint(
                json.optDouble("jumpX", 0.78).toFloat().coerceIn(0.5f, 0.95f),
                json.optDouble("jumpY", 0.84).toFloat().coerceIn(0.45f, 0.94f)
            ),
            stall = com.example.overlay.ControlPoint(
                json.optDouble("stallX", 0.90).toFloat().coerceIn(0.5f, 0.96f),
                json.optDouble("stallY", 0.82).toFloat().coerceIn(0.45f, 0.94f)
            )
        )
        val tip = json.optString("tipAr", "تم تحديد أزرار التحكم بالذكاء الاصطناعي بنجاح!")
        return cal to tip
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}
