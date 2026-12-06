package com.example.media

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.engine.ArenaFrame
import com.example.engine.ArenaPhysicsEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

object Mp4VideoExporter {

    private const val MIME_TYPE = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val VIDEO_WIDTH = 1280
    private const val VIDEO_HEIGHT = 720
    private const val FRAME_RATE = 30
    private const val BIT_RATE = 4_000_000
    private const val I_FRAME_INTERVAL = 1

    suspend fun exportFramesToMp4(
        context: Context,
        clipId: Long,
        frames: List<ArenaFrame>,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "clips").apply { mkdirs() }
        val outFile = File(outDir, "sidestyle_clip_$clipId.mp4")
        if (outFile.exists()) outFile.delete()

        val format = MediaFormat.createVideoFormat(MIME_TYPE, VIDEO_WIDTH, VIDEO_HEIGHT).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
            )
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, FRAME_RATE)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL)
        }

        val codec = MediaCodec.createEncoderByType(MIME_TYPE)
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = codec.createInputSurface()
            codec.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()

            // Sample frames at 30fps
            val step = if (frames.size > 450) 2 else 1
            val renderFrames = frames.filterIndexed { index, _ -> index % step == 0 }
            val total = renderFrames.size.coerceAtLeast(1)

            renderFrames.forEachIndexed { idx, frame ->
                val canvas = inputSurface.lockCanvas(null)
                try {
                    drawFrameToAndroidCanvas(canvas, frame)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                // Drain encoder output
                drainEncoder(codec, muxer, bufferInfo, endOfStream = false, getTrackIndex = { trackIndex }, setTrackIndex = {
                    trackIndex = it
                }, isMuxerStarted = { muxerStarted }, setMuxerStarted = { muxerStarted = it })

                onProgress((idx + 1).toFloat() / total.toFloat())
            }

            codec.signalEndOfInputStream()
            drainEncoder(codec, muxer, bufferInfo, endOfStream = true, getTrackIndex = { trackIndex }, setTrackIndex = {
                trackIndex = it
            }, isMuxerStarted = { muxerStarted }, setMuxerStarted = { muxerStarted = it })

            outFile
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private inline fun drainEncoder(
        codec: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        getTrackIndex: () -> Int,
        setTrackIndex: (Int) -> Unit,
        isMuxerStarted: () -> Boolean,
        setMuxerStarted: (Boolean) -> Unit
    ) {
        val timeoutUs = if (endOfStream) 10_000L else 0L
        while (true) {
            val outputIndex = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
            if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (!isMuxerStarted()) {
                    setTrackIndex(muxer.addTrack(codec.outputFormat))
                    muxer.start()
                    setMuxerStarted(true)
                }
            } else if (outputIndex >= 0) {
                val encodedData = codec.getOutputBuffer(outputIndex)
                if (encodedData != null && bufferInfo.size > 0 && isMuxerStarted()) {
                    encodedData.position(bufferInfo.offset)
                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                    muxer.writeSampleData(getTrackIndex(), encodedData, bufferInfo)
                }
                codec.releaseOutputBuffer(outputIndex, false)
                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
    }

    private fun drawFrameToAndroidCanvas(canvas: Canvas, frame: ArenaFrame) {
        val sx = VIDEO_WIDTH / ArenaPhysicsEngine.ARENA_WIDTH
        val sy = VIDEO_HEIGHT / ArenaPhysicsEngine.ARENA_HEIGHT

        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, VIDEO_HEIGHT.toFloat(),
                Color.parseColor("#090E1A"),
                Color.parseColor("#111B33"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, VIDEO_WIDTH.toFloat(), VIDEO_HEIGHT.toFloat(), bgPaint)

        canvas.save()
        canvas.scale(sx, sy)

        // Arena boundary
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = Color.parseColor("#00E5FF")
        }
        canvas.drawRoundRect(
            RectF(
                ArenaPhysicsEngine.LEFT_WALL,
                ArenaPhysicsEngine.CEILING_Y,
                ArenaPhysicsEngine.RIGHT_WALL,
                ArenaPhysicsEngine.FLOOR_Y
            ),
            ArenaPhysicsEngine.CORNER_RADIUS,
            ArenaPhysicsEngine.CORNER_RADIUS,
            borderPaint
        )

        // Right Goal highlight
        val goalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(65, 255, 46, 147)
        }
        canvas.drawRect(
            ArenaPhysicsEngine.RIGHT_WALL,
            ArenaPhysicsEngine.GOAL_TOP_Y,
            ArenaPhysicsEngine.RIGHT_WALL + 52f,
            ArenaPhysicsEngine.GOAL_BOTTOM_Y,
            goalPaint
        )

        // Flip reset shockwave
        if (frame.resetFlashTimer > 0f) {
            val progress = 1f - (frame.resetFlashTimer / 0.45f).coerceIn(0f, 1f)
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 7f
                color = Color.argb(((1f - progress) * 240).toInt(), 255, 255, 255)
            }
            canvas.drawCircle(frame.resetFlashX, frame.resetFlashY, 45f + progress * 90f, ringPaint)
        }

        // Ball
        val ballPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when (frame.shotFlashColor) {
                1 -> Color.parseColor("#FFB800")
                2 -> Color.parseColor("#9D4EDD")
                else -> Color.parseColor("#DCE6F2")
            }
        }
        canvas.drawCircle(frame.ballX, frame.ballY, ArenaPhysicsEngine.BALL_RADIUS, ballPaint)
        val ballRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = Color.parseColor("#00E5FF")
        }
        canvas.drawCircle(frame.ballX, frame.ballY, ArenaPhysicsEngine.BALL_RADIUS, ballRimPaint)

        // Car
        canvas.save()
        canvas.translate(frame.carX, frame.carY)
        canvas.rotate(Math.toDegrees(frame.carAngle.toDouble()).toFloat())

        if (frame.isBoosting) {
            val flamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FFB800")
            }
            val flamePath = Path().apply {
                moveTo(-34f, -10f)
                lineTo(-76f, 0f)
                lineTo(-34f, 10f)
                close()
            }
            canvas.drawPath(flamePath, flamePaint)
        }

        val carBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
        }
        canvas.drawRoundRect(RectF(-38f, -16f, 38f, 14f), 10f, 10f, carBodyPaint)

        val wheelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (frame.hasFlip) Color.parseColor("#00F5A0") else Color.parseColor("#475569")
        }
        canvas.drawCircle(-22f, 16f, 10f, wheelPaint)
        canvas.drawCircle(22f, 16f, 10f, wheelPaint)
        canvas.restore()

        // Trick banner text
        if (frame.bannerTimer > 0f && frame.activeBannerEn.isNotBlank()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 48f
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            canvas.drawText(frame.activeBannerEn, 800f, 150f, textPaint)
        }

        canvas.restore()
    }
}
