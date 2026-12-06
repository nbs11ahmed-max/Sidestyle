package com.example.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import kotlin.math.abs

data class VisionFrameObservation(
    val carNorm: ControlPoint?,
    val ballNorm: ControlPoint?
)

/**
 * Grid-clustered computer vision tracker tuned specifically for Rocket League Sideswipe:
 * - Locates the neon green indicator arrow/circle above the player's car.
 * - Locates the dense metallic-silver sphere of the soccer ball while rejecting thin white field lines and HUD corners.
 */
object ScreenVisionTracker {

    private const val GRID_COLS = 20
    private const val GRID_ROWS = 12
    private var pixelBuffer = IntArray(0)
    private val carGridCounts = IntArray(GRID_COLS * GRID_ROWS)
    private val carGridSumX = FloatArray(GRID_COLS * GRID_ROWS)
    private val carGridSumY = FloatArray(GRID_COLS * GRID_ROWS)

    private val ballGridCounts = IntArray(GRID_COLS * GRID_ROWS)
    private val ballGridSumX = FloatArray(GRID_COLS * GRID_ROWS)
    private val ballGridSumY = FloatArray(GRID_COLS * GRID_ROWS)

    fun analyzeFrame(bitmap: Bitmap): VisionFrameObservation {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return VisionFrameObservation(null, null)

        val total = w * h
        if (pixelBuffer.size < total) {
            pixelBuffer = IntArray(total)
        }
        bitmap.getPixels(pixelBuffer, 0, w, 0, 0, w, h)

        carGridCounts.fill(0)
        carGridSumX.fill(0f)
        carGridSumY.fill(0f)
        ballGridCounts.fill(0)
        ballGridSumX.fill(0f)
        ballGridSumY.fill(0f)

        // Focus strictly on the stadium playfield, skipping top pill & bottom HUD controls
        val minY = (h * 0.14f).toInt()
        val maxY = (h * 0.80f).toInt()
        val minX = (w * 0.06f).toInt()
        val maxX = (w * 0.94f).toInt()

        val stride = 2
        var y = minY
        while (y < maxY) {
            val rowOffset = y * w
            val yNorm = y.toFloat() / h
            val rowIdx = (yNorm * GRID_ROWS).toInt().coerceIn(0, GRID_ROWS - 1)
            var x = minX
            while (x < maxX) {
                val px = pixelBuffer[rowOffset + x]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF

                val xNorm = x.toFloat() / w
                val colIdx = (xNorm * GRID_COLS).toInt().coerceIn(0, GRID_COLS - 1)
                val cell = rowIdx * GRID_COLS + colIdx

                // 1. Sideswipe neon green car indicator arrow / ring (bright green dominant over R & B)
                if (g > 155 && (g - r) > 55 && (g - b) > 50) {
                    carGridCounts[cell]++
                    carGridSumX[cell] += xNorm
                    carGridSumY[cell] += yNorm
                }
                // 2. Metallic ball highlights (neutral bright gray/white inside playfield, away from HUD)
                else if (r in 140..248 && g in 140..248 && b in 135..248 &&
                    abs(r - g) < 26 && abs(g - b) < 28
                ) {
                    val inHudCorner = yNorm > 0.65f && (xNorm < 0.24f || xNorm > 0.62f)
                    val inGoalPostEdge = xNorm < 0.09f || xNorm > 0.91f
                    if (!inHudCorner && !inGoalPostEdge) {
                        ballGridCounts[cell]++
                        ballGridSumX[cell] += xNorm
                        ballGridSumY[cell] += yNorm
                    }
                }
                x += stride
            }
            y += stride
        }

        // Find densest cluster cell for Car indicator
        var bestCarCell = -1
        var bestCarCount = 4
        for (i in carGridCounts.indices) {
            if (carGridCounts[i] > bestCarCount) {
                bestCarCount = carGridCounts[i]
                bestCarCell = i
            }
        }

        val carPos = if (bestCarCell >= 0) {
            val c = carGridCounts[bestCarCell].toFloat()
            ControlPoint(
                xNorm = (carGridSumX[bestCarCell] / c).coerceIn(0.05f, 0.95f),
                yNorm = ((carGridSumY[bestCarCell] / c) + 0.065f).coerceIn(0.12f, 0.88f)
            )
        } else {
            null
        }

        // Find densest cluster cell for Ball (prefer cells not identical to car cell and with strong density)
        var bestBallCell = -1
        var bestBallScore = 22
        for (i in ballGridCounts.indices) {
            val count = ballGridCounts[i]
            if (count > bestBallScore) {
                bestBallScore = count
                bestBallCell = i
            }
        }

        val ballPos = if (bestBallCell >= 0) {
            val c = ballGridCounts[bestBallCell].toFloat()
            ControlPoint(
                xNorm = (ballGridSumX[bestBallCell] / c).coerceIn(0.06f, 0.94f),
                yNorm = (ballGridSumY[bestBallCell] / c).coerceIn(0.12f, 0.84f)
            )
        } else {
            null
        }

        return VisionFrameObservation(carNorm = carPos, ballNorm = ballPos)
    }
}

/**
 * Real-time H.264 MP4 recorder that encodes live MediaProjection Bitmaps directly
 * into a playable MP4 clip via MediaCodec + MediaMuxer.
 */
class LiveScreenMp4Recorder(
    private val outFile: File,
    private val width: Int = 1280,
    private val height: Int = 720
) {
    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var inputSurface: android.view.Surface? = null
    private var muxerStarted = false
    private var trackIndex = -1
    private val bufferInfo = MediaCodec.BufferInfo()
    private val lock = Any()
    private var active = false
    private var startNs = 0L

    fun start() {
        synchronized(lock) {
            if (active) return
            outFile.parentFile?.mkdirs()
            if (outFile.exists()) outFile.delete()

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, 4_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            enc.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = enc.createInputSurface()
            enc.start()
            codec = enc
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxerStarted = false
            trackIndex = -1
            startNs = System.nanoTime()
            active = true
        }
    }

    fun writeFrame(bitmap: Bitmap) {
        synchronized(lock) {
            if (!active) return
            val surf = inputSurface ?: return
            val enc = codec ?: return
            val mx = muxer ?: return

            val canvas: Canvas = surf.lockCanvas(null)
            try {
                canvas.drawColor(Color.BLACK)
                canvas.drawBitmap(
                    bitmap,
                    null,
                    Rect(0, 0, width, height),
                    null
                )
            } finally {
                surf.unlockCanvasAndPost(canvas)
            }

            drain(enc, mx, endOfStream = false)
        }
    }

    fun stop(): Long {
        synchronized(lock) {
            if (!active) return 0L
            active = false
            val durationMs = (System.nanoTime() - startNs) / 1_000_000L
            val enc = codec
            val mx = muxer
            try {
                if (enc != null && mx != null) {
                    enc.signalEndOfInputStream()
                    drain(enc, mx, endOfStream = true)
                }
            } finally {
                runCatching { enc?.stop() }
                runCatching { enc?.release() }
                if (muxerStarted) {
                    runCatching { mx?.stop() }
                }
                runCatching { mx?.release() }
                runCatching { inputSurface?.release() }
                codec = null
                muxer = null
                inputSurface = null
            }
            return durationMs
        }
    }

    private fun drain(enc: MediaCodec, mx: MediaMuxer, endOfStream: Boolean) {
        val timeoutUs = if (endOfStream) 10_000L else 0L
        while (true) {
            val outIdx = enc.dequeueOutputBuffer(bufferInfo, timeoutUs)
            if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (!muxerStarted) {
                    trackIndex = mx.addTrack(enc.outputFormat)
                    mx.start()
                    muxerStarted = true
                }
            } else if (outIdx >= 0) {
                val data = enc.getOutputBuffer(outIdx)
                if (data != null && bufferInfo.size > 0 && muxerStarted) {
                    data.position(bufferInfo.offset)
                    data.limit(bufferInfo.offset + bufferInfo.size)
                    mx.writeSampleData(trackIndex, data, bufferInfo)
                }
                enc.releaseOutputBuffer(outIdx, false)
                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
    }
}
