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

data class VisionFrameObservation(
    val carNorm: ControlPoint?,
    val ballNorm: ControlPoint?
)

/**
 * Ultra-fast on-device computer vision tracker tuned for 2D Rocket League Sideswipe frames:
 * - Tracks the bright green car indicator ring above the player car.
 * - Tracks the bright metallic soccer ball sphere inside the arena playfield.
 */
object ScreenVisionTracker {

    private var pixelBuffer = IntArray(0)

    fun analyzeFrame(bitmap: Bitmap): VisionFrameObservation {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return VisionFrameObservation(null, null)

        val total = w * h
        if (pixelBuffer.size < total) {
            pixelBuffer = IntArray(total)
        }
        bitmap.getPixels(pixelBuffer, 0, w, 0, 0, w, h)

        var carSumX = 0L
        var carSumY = 0L
        var carCount = 0

        var ballSumX = 0L
        var ballSumY = 0L
        var ballCount = 0

        // Focus on arena playfield (skip top settings strip and bottom HUD button zones)
        val minY = (h * 0.11f).toInt()
        val maxY = (h * 0.84f).toInt()
        val minX = (w * 0.04f).toInt()
        val maxX = (w * 0.96f).toInt()

        val stride = 4
        var y = minY
        while (y < maxY) {
            val rowOffset = y * w
            var x = minX
            while (x < maxX) {
                val px = pixelBuffer[rowOffset + x]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF

                // 1. Bright neon green player indicator ring above car (visible in Sideswipe)
                if (g > 185 && r < 110 && b < 115 && (g - r) > 90) {
                    carSumX += x
                    carSumY += y
                    carCount++
                }
                // 2. Bright neutral-silver/white ball sphere pixels (avoid HUD at bottom corners)
                else if (r > 195 && g > 195 && b > 190 &&
                    kotlin.math.abs(r - g) < 28 && kotlin.math.abs(g - b) < 28
                ) {
                    val xNorm = x.toFloat() / w
                    val yNorm = y.toFloat() / h
                    // Exclude bottom-left joystick & bottom-right action button corners
                    val inHudCorner = yNorm > 0.68f && (xNorm < 0.25f || xNorm > 0.60f)
                    if (!inHudCorner) {
                        ballSumX += x
                        ballSumY += y
                        ballCount++
                    }
                }
                x += stride
            }
            y += stride
        }

        val carPos = if (carCount >= 4) {
            ControlPoint(
                xNorm = (carSumX.toFloat() / carCount) / w,
                yNorm = ((carSumY.toFloat() / carCount) / h + 0.055f).coerceAtMost(0.92f)
            )
        } else {
            null
        }

        val ballPos = if (ballCount >= 10) {
            ControlPoint(
                xNorm = (ballSumX.toFloat() / ballCount) / w,
                yNorm = (ballSumY.toFloat() / ballCount) / h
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
