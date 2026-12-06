package com.example.data

import android.content.Context
import com.example.engine.ArenaFrame
import com.example.engine.TrickEvent
import com.example.engine.TrickType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class LoadedClipPlayback(
    val clip: RecordedClipEntity,
    val frames: List<ArenaFrame>,
    val tricks: List<TrickEvent>
)

class ClipRepository(
    private val context: Context,
    private val clipDao: ClipDao
) {
    val allClips: Flow<List<RecordedClipEntity>> = clipDao.getAllClips()

    private val clipsDir: File
        get() = File(context.filesDir, "clips").apply { mkdirs() }

    suspend fun saveClip(
        title: String,
        styleTag: String,
        frames: List<ArenaFrame>,
        tricks: List<TrickEvent>
    ): RecordedClipEntity = withContext(Dispatchers.IO) {
        val fileName = "clip_${System.currentTimeMillis()}.json"
        val targetFile = File(clipsDir, fileName)

        val root = JSONObject()
        val framesArray = JSONArray()
        for (f in frames) {
            framesArray.put(
                JSONObject().apply {
                    put("t", f.timeSec.toDouble())
                    put("cx", f.carX.toDouble())
                    put("cy", f.carY.toDouble())
                    put("ca", f.carAngle.toDouble())
                    put("bx", f.ballX.toDouble())
                    put("by", f.ballY.toDouble())
                    put("bs", f.ballSpin.toDouble())
                    put("hf", f.hasFlip)
                    put("boost", f.isBoosting)
                    put("stall", f.isStalling)
                    put("rf", f.resetFlashTimer.toDouble())
                    put("rfx", f.resetFlashX.toDouble())
                    put("rfy", f.resetFlashY.toDouble())
                    put("sf", f.shotFlashTimer.toDouble())
                    put("sc", f.shotFlashColor)
                    put("ge", f.goalExplosionTimer.toDouble())
                    put("rc", f.resetChainCount)
                    put("score", f.styleScore)
                    put("banAr", f.activeBannerAr)
                    put("banEn", f.activeBannerEn)
                    put("banT", f.bannerTimer.toDouble())
                    put("jx", f.joyX.toDouble())
                    put("jy", f.joyY.toDouble())
                }
            )
        }
        val tricksArray = JSONArray()
        for (t in tricks) {
            tricksArray.put(
                JSONObject().apply {
                    put("t", t.timestampSec.toDouble())
                    put("type", t.type.name)
                    put("chain", t.chainCount)
                    put("pts", t.points)
                }
            )
        }
        root.put("frames", framesArray)
        root.put("tricks", tricksArray)
        targetFile.writeText(root.toString())

        val resetsCount = tricks.count { it.type == TrickType.FLIP_RESET }
        val stallsCount = tricks.count { it.type == TrickType.STALL }
        val maxScore = frames.lastOrNull()?.styleScore ?: 0
        val duration = if (frames.size >= 2) {
            (frames.last().timeSec - frames.first().timeSec).coerceAtLeast(0.5f)
        } else {
            frames.size / 30f
        }
        val summary = tricks.distinctBy { it.type }.joinToString(" • ") { it.type.labelAr }
            .ifBlank { "استعراض حر" }

        val entity = RecordedClipEntity(
            title = title,
            styleTag = styleTag,
            score = maxScore,
            resetsCount = resetsCount,
            stallsCount = stallsCount,
            durationSec = duration,
            tricksSummary = summary,
            framesFilePath = targetFile.absolutePath
        )
        val id = clipDao.insertClip(entity)
        entity.copy(id = id)
    }

    suspend fun loadClipPlayback(clip: RecordedClipEntity): LoadedClipPlayback? =
        withContext(Dispatchers.IO) {
            val file = File(clip.framesFilePath)
            if (!file.exists()) return@withContext null
            val root = JSONObject(file.readText())
            val framesJson = root.getJSONArray("frames")
            val frames = ArrayList<ArenaFrame>(framesJson.length())
            for (i in 0 until framesJson.length()) {
                val obj = framesJson.getJSONObject(i)
                frames.add(
                    ArenaFrame(
                        timeSec = obj.optDouble("t", 0.0).toFloat(),
                        carX = obj.optDouble("cx", 360.0).toFloat(),
                        carY = obj.optDouble("cy", 784.0).toFloat(),
                        carAngle = obj.optDouble("ca", 0.0).toFloat(),
                        ballX = obj.optDouble("bx", 560.0).toFloat(),
                        ballY = obj.optDouble("by", 774.0).toFloat(),
                        ballSpin = obj.optDouble("bs", 0.0).toFloat(),
                        hasFlip = obj.optBoolean("hf", true),
                        isBoosting = obj.optBoolean("boost", false),
                        isStalling = obj.optBoolean("stall", false),
                        resetFlashTimer = obj.optDouble("rf", 0.0).toFloat(),
                        resetFlashX = obj.optDouble("rfx", 0.0).toFloat(),
                        resetFlashY = obj.optDouble("rfy", 0.0).toFloat(),
                        shotFlashTimer = obj.optDouble("sf", 0.0).toFloat(),
                        shotFlashColor = obj.optInt("sc", 0),
                        goalExplosionTimer = obj.optDouble("ge", 0.0).toFloat(),
                        resetChainCount = obj.optInt("rc", 0),
                        styleScore = obj.optInt("score", 0),
                        activeBannerAr = obj.optString("banAr", ""),
                        activeBannerEn = obj.optString("banEn", ""),
                        bannerTimer = obj.optDouble("banT", 0.0).toFloat(),
                        joyX = obj.optDouble("jx", 0.0).toFloat(),
                        joyY = obj.optDouble("jy", 0.0).toFloat()
                    )
                )
            }
            val tricksJson = root.getJSONArray("tricks")
            val tricks = ArrayList<TrickEvent>(tricksJson.length())
            for (i in 0 until tricksJson.length()) {
                val obj = tricksJson.getJSONObject(i)
                val type = runCatching {
                    TrickType.valueOf(obj.optString("type", TrickType.FLIP_RESET.name))
                }.getOrDefault(TrickType.FLIP_RESET)
                tricks.add(
                    TrickEvent(
                        timestampSec = obj.optDouble("t", 0.0).toFloat(),
                        type = type,
                        chainCount = obj.optInt("chain", 1),
                        points = obj.optInt("pts", type.points)
                    )
                )
            }
            LoadedClipPlayback(clip, frames, tricks)
        }

    suspend fun updateMp4Path(clipId: Long, mp4Path: String) {
        clipDao.updateMp4Path(clipId, mp4Path)
    }

    suspend fun deleteClip(clip: RecordedClipEntity) = withContext(Dispatchers.IO) {
        runCatching { File(clip.framesFilePath).delete() }
        clip.mp4FilePath?.let { path -> runCatching { File(path).delete() } }
        clipDao.deleteClipById(clip.id)
    }
}
