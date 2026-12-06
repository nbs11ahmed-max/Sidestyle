package com.example.overlay

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.FreestyleAiRepository
import com.example.data.AppDatabase
import com.example.data.ClipRepository
import com.example.data.RecordedClipEntity
import com.example.engine.PresetRoutines
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

class OverlayProjectionService : Service() {

    companion object {
        private const val TAG = "OverlayProjService"
        private const val CHANNEL_ID = "sidestyle_overlay_channel"
        private const val NOTIFICATION_ID = 4102

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val ACTION_STOP = "com.example.overlay.STOP"

        fun createStartIntent(context: Context, resultCode: Int, data: Intent): Intent {
            return Intent(context, OverlayProjectionService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private lateinit var clipRepository: ClipRepository
    private val aiRepository = FreestyleAiRepository()

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var visionThread: HandlerThread? = null
    private var visionHandler: Handler? = null

    private var screenWidth = 1080
    private var screenHeight = 2400
    private var screenDensity = 320

    private var captureWidth = 960
    private var captureHeight = 540

    @Volatile
    private var latestBitmap: Bitmap? = null

    @Volatile
    private var lastObservation = VisionFrameObservation(null, null)

    @Volatile
    private var isAiPlaying = false

    @Volatile
    private var isRecording = false

    private var activeRecorder: LiveScreenMp4Recorder? = null
    private var activeRecordingFile: File? = null
    private var aiLoopJob: Job? = null

    private var calibration = OverlayCalibration()
    private var currentPresetIndex = 0

    // Floating UI Views
    private var floatingPillView: View? = null
    private var statusTitleText: TextView? = null
    private var playPauseBtn: Button? = null
    private var recordBtn: Button? = null
    private var calibrateBtn: Button? = null
    private var styleBtn: Button? = null
    private val calibrationMarkers = mutableListOf<View>()
    private var isCalibrating = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by system/user")
            Handler(Looper.getMainLooper()).post {
                stopSelfSafely()
            }
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width > 0 && height > 0) {
                screenWidth = width
                screenHeight = height
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        clipRepository = ClipRepository(this, AppDatabase.getInstance(this).clipDao())
        calibration = OverlayPrefs.load(this)
        updateDisplayMetrics()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfSafely()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            Log.e(TAG, "Invalid MediaProjection permission result")
            stopSelfSafely()
            return START_NOT_STICKY
        }

        startMediaProjection(resultCode, resultData)
        showFloatingPill()
        OverlayStateBus.update {
            it.copy(
                overlayRunning = true,
                statusLabelAr = "التراكب جاهز فوق لعبتك!"
            )
        }
        return START_NOT_STICKY
    }

    private fun updateDisplayMetrics() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            screenWidth = bounds.width().coerceAtLeast(320)
            screenHeight = bounds.height().coerceAtLeast(320)
            screenDensity = resources.displayMetrics.densityDpi
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(dm)
            screenWidth = dm.widthPixels.coerceAtLeast(320)
            screenHeight = dm.heightPixels.coerceAtLeast(320)
            screenDensity = dm.densityDpi
        }

        // Keep capture aspect ratio matching device orientation at ~540p for smooth CV + MP4
        val scale = 960f / maxOf(screenWidth, screenHeight).toFloat()
        captureWidth = ((screenWidth * scale).toInt() and 0xFFFE).coerceAtLeast(320)
        captureHeight = ((screenHeight * scale).toInt() and 0xFFFE).coerceAtLeast(320)
    }

    private fun startMediaProjection(resultCode: Int, data: Intent) {
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = mpm.getMediaProjection(resultCode, data)
        if (mp == null) {
            Log.e(TAG, "getMediaProjection returned null")
            stopSelfSafely()
            return
        }
        mediaProjection = mp
        mp.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

        val thread = HandlerThread("SideStyleVisionThread").apply { start() }
        visionThread = thread
        val handler = Handler(thread.looper)
        visionHandler = handler

        val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        reader.setOnImageAvailableListener({ r ->
            val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val plane = img.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * captureWidth
                val bmp = Bitmap.createBitmap(
                    captureWidth + rowPadding / pixelStride,
                    captureHeight,
                    Bitmap.Config.ARGB_8888
                )
                bmp.copyPixelsFromBuffer(buffer)
                val cropped = if (rowPadding > 0) {
                    Bitmap.createBitmap(bmp, 0, 0, captureWidth, captureHeight).also { bmp.recycle() }
                } else {
                    bmp
                }

                latestBitmap?.recycle()
                latestBitmap = cropped

                if (isAiPlaying) {
                    val obs = ScreenVisionTracker.analyzeFrame(cropped)
                    lastObservation = obs
                }
                if (isRecording) {
                    activeRecorder?.writeFrame(cropped)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Frame processing error", e)
            } finally {
                img.close()
            }
        }, handler)

        virtualDisplay = mp.createVirtualDisplay(
            "SideStyleOverlayCapture",
            captureWidth,
            captureHeight,
            screenDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showFloatingPill() {
        if (floatingPillView != null) return

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 16, 22, 16)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6090E1A"))
                cornerRadius = 36f
                setStroke(3, Color.parseColor("#00E5FF"))
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleTv = TextView(this).apply {
            text = "SideStyle AI • جاهز"
            setTextColor(Color.parseColor("#00E5FF"))
            textSize = 12f
            setPadding(0, 0, 16, 0)
        }
        statusTitleText = titleTv

        val closeBtn = Button(this).apply {
            text = "✕"
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            minimumWidth = 70
            minimumHeight = 70
            setOnClickListener { stopSelfSafely() }
        }

        headerRow.addView(titleTv)
        headerRow.addView(closeBtn)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val playBtn = createOverlayButton("▶ تشغيل AI", "#00E5FF", "#090E1A") {
            toggleAiPlay()
        }
        playPauseBtn = playBtn

        val recBtn = createOverlayButton("● تسجيل", "#FF2E93", "#FFFFFF") {
            toggleScreenRecording()
        }
        recordBtn = recBtn

        val calBtn = createOverlayButton("معايرة", "#192338", "#F1F5F9") {
            toggleCalibrationMarkers()
        }
        calibrateBtn = calBtn

        val aiCalBtn = createOverlayButton("ذكاء AI", "#192338", "#00F5A0") {
            runGeminiAutoDetect()
        }

        val stBtn = createOverlayButton(PresetRoutines.allPresets[currentPresetIndex].titleAr, "#192338", "#FFB800") {
            currentPresetIndex = (currentPresetIndex + 1) % PresetRoutines.allPresets.size
            val preset = PresetRoutines.allPresets[currentPresetIndex]
            styleBtn?.text = preset.titleAr
            OverlayStateBus.update { it.copy(activeStyleAr = preset.titleAr) }
        }
        styleBtn = stBtn

        btnRow.addView(playBtn)
        btnRow.addView(recBtn)
        btnRow.addView(calBtn)
        btnRow.addView(aiCalBtn)
        btnRow.addView(stBtn)

        container.addView(headerRow)
        container.addView(btnRow)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 90
        }

        // Make pill draggable via header
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        headerRow.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initX + (event.rawX - touchX).toInt()
                    params.y = initY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(container, params)
                    true
                }
                else -> false
            }
        }

        windowManager.addView(container, params)
        floatingPillView = container
    }

    private fun createOverlayButton(
        label: String,
        bgHex: String,
        textHex: String,
        onClick: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            textSize = 11f
            setTextColor(Color.parseColor(textHex))
            setPadding(18, 8, 18, 8)
            minWidth = 0
            minHeight = 0
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = 22f
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(6, 6, 6, 0)
            }
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun toggleAiPlay() {
        val accService = FreestyleAccessibilityService.getInstance()
        if (!isAiPlaying && accService == null) {
            statusTitleText?.text = "فعّل إذن إمكانية الوصول أولاً!"
            OverlayStateBus.update { it.copy(statusLabelAr = "يرجى تفعيل Accessibility Service") }
            return
        }

        isAiPlaying = !isAiPlaying
        if (isAiPlaying) {
            playPauseBtn?.text = "⏸ إيقاف"
            statusTitleText?.text = "AI يستعرض الآن (جمب ريست)"
            OverlayStateBus.update { it.copy(aiPlaying = true, statusLabelAr = "البوت يستعرض فوق اللعبة الآن") }
            startAiFreestyleGestureLoop()
        } else {
            playPauseBtn?.text = "▶ تشغيل AI"
            statusTitleText?.text = "SideStyle AI • متوقف"
            aiLoopJob?.cancel()
            accService?.resetJoystickStroke()
            OverlayStateBus.update { it.copy(aiPlaying = false, statusLabelAr = "تم إيقاف البوت") }
        }
    }

    private fun startAiFreestyleGestureLoop() {
        aiLoopJob?.cancel()
        aiLoopJob = serviceScope.launch {
            var tick = 0
            var stallStep = 0
            var lastJumpTick = -10
            var lastStallTick = -10

            while (isActive && isAiPlaying) {
                val acc = FreestyleAccessibilityService.getInstance()
                if (acc == null) {
                    isAiPlaying = false
                    break
                }

                updateDisplayMetrics()
                val obs = lastObservation
                val car = obs.carNorm
                val ball = obs.ballNorm
                val preset = PresetRoutines.allPresets[currentPresetIndex]

                var joyX = 0.65f
                var joyY = -0.35f
                var holdBoost = true
                var tapJump = false
                var tapStall = false

                if (car != null && ball != null) {
                    val dx = ball.xNorm - car.xNorm
                    val dy = ball.yNorm - car.yNorm
                    val ballAboveCar = dy < -0.04f

                    if (ballAboveCar && abs(dx) < 0.16f) {
                        // Ball is in the air right above car -> align wheels upward for Flip Reset & Stall!
                        joyX = (dx * 4.5f).coerceIn(-1f, 1f)
                        joyY = -0.85f // Aim upward/inverted under ball
                        holdBoost = dy < -0.09f

                        if (tick - lastStallTick >= 7 && stallStep < preset.targetResets) {
                            tapStall = true
                            lastStallTick = tick
                            stallStep++
                            statusTitleText?.text = "جمب ريست + ستال x$stallStep!"
                        } else if (stallStep >= preset.targetResets && tick - lastJumpTick >= 8) {
                            // Execute finisher flip (Gold/Purple/Double Tap)
                            tapJump = true
                            joyX = if (preset.finisherType.name == "GOLD_SHOT") -0.95f else 0.95f
                            joyY = -0.3f
                            lastJumpTick = tick
                            stallStep = 0
                            statusTitleText?.text = "إنهاء ${preset.finisherType.labelAr}!"
                        }
                    } else {
                        // Drive under or behind the ball and pop it up!
                        val targetX = ball.xNorm - 0.06f
                        val errX = targetX - car.xNorm
                        joyX = (errX * 5.5f).coerceIn(-1f, 1f)
                        joyY = if (ball.yNorm < 0.68f) -0.65f else 0f
                        holdBoost = abs(errX) > 0.08f || ball.yNorm < 0.65f
                        if (abs(errX) < 0.09f && car.yNorm > 0.66f && tick - lastJumpTick >= 10) {
                            tapJump = true
                            lastJumpTick = tick
                            stallStep = 0
                            statusTitleText?.text = "رفع الكرة للاستعراض..."
                        }
                    }
                    OverlayStateBus.update {
                        it.copy(trackedCarNorm = car, trackedBallNorm = ball)
                    }
                } else {
                    // Predictive freestyle sweep while scanning for ball/car lock
                    val cycle = tick % 24
                    joyX = if (cycle < 12) 0.85f else -0.45f
                    joyY = if (cycle in 6..16) -0.8f else 0.1f
                    holdBoost = cycle in 4..18
                    if (cycle == 6) tapJump = true
                    if (cycle == 12) tapStall = true
                    statusTitleText?.text = "تتبع الشاشة وتجهيز الاستعراض..."
                }

                acc.dispatchFreestyleControls(
                    screenWidth = screenWidth,
                    screenHeight = screenHeight,
                    calibration = calibration,
                    joyDirX = joyX,
                    joyDirY = joyY,
                    holdBoost = holdBoost,
                    tapJump = tapJump,
                    tapStall = tapStall,
                    durationMs = 85L
                )

                tick++
                delay(90L)
            }
        }
    }

    private fun toggleScreenRecording() {
        if (!isRecording) {
            val outFile = File(File(filesDir, "clips").apply { mkdirs() }, "screen_${System.currentTimeMillis()}.mp4")
            val recorder = LiveScreenMp4Recorder(outFile, captureWidth, captureHeight)
            try {
                recorder.start()
                activeRecorder = recorder
                activeRecordingFile = outFile
                isRecording = true
                recordBtn?.text = "■ حفظ"
                statusTitleText?.text = "جاري تسجيل الشاشة MP4..."
                OverlayStateBus.update { it.copy(recordingScreen = true, statusLabelAr = "يسجل شاشة اللعبة الآن") }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start screen recorder", e)
                statusTitleText?.text = "تعذر بدء التسجيل"
            }
        } else {
            isRecording = false
            val recorder = activeRecorder
            val outFile = activeRecordingFile
            activeRecorder = null
            activeRecordingFile = null
            recordBtn?.text = "● تسجيل"

            serviceScope.launch(Dispatchers.IO) {
                val durationMs = recorder?.stop() ?: 0L
                if (outFile != null && outFile.exists() && outFile.length() > 1024L) {
                    val preset = PresetRoutines.allPresets[currentPresetIndex]
                    val entity = RecordedClipEntity(
                        title = "لقطة اللعبة: ${preset.titleAr}",
                        styleTag = "SCREEN_MP4",
                        score = 1500,
                        resetsCount = preset.targetResets,
                        stallsCount = preset.targetResets,
                        durationSec = (durationMs / 1000f).coerceAtLeast(1f),
                        tricksSummary = "تسجيل شاشة مباشر • ${preset.titleAr}",
                        framesFilePath = "SCREEN_MP4",
                        mp4FilePath = outFile.absolutePath
                    )
                    AppDatabase.getInstance(applicationContext).clipDao().insertClip(entity)
                }
                OverlayStateBus.update {
                    it.copy(
                        recordingScreen = false,
                        statusLabelAr = "تم حفظ تسجيل اللعبة في المعرض!"
                    )
                }
            }
            statusTitleText?.text = "تم حفظ الفيديو في المعرض!"
        }
    }

    private fun runGeminiAutoDetect() {
        val bmp = latestBitmap
        if (bmp == null) {
            statusTitleText?.text = "انتظر ثانية لالتقاط الشاشة..."
            return
        }
        val copyBmp = bmp.copy(Bitmap.Config.ARGB_8888, false)
        statusTitleText?.text = "Gemini يحلل أزرار اللعبة..."
        serviceScope.launch {
            try {
                val (detectedCal, tipAr) = aiRepository.detectControlsFromScreen(copyBmp)
                calibration = detectedCal
                OverlayPrefs.save(this@OverlayProjectionService, detectedCal)
                if (isCalibrating) {
                    removeCalibrationMarkers()
                    showCalibrationMarkers()
                }
                statusTitleText?.text = "تم الضبط بـ AI!"
                OverlayStateBus.update { it.copy(statusLabelAr = tipAr) }
            } catch (e: Exception) {
                Log.e(TAG, "Gemini auto-detect failed", e)
                statusTitleText?.text = "تعذر التحليل: استخدم المعايرة اليدوية"
            } finally {
                copyBmp.recycle()
            }
        }
    }

    private fun toggleCalibrationMarkers() {
        isCalibrating = !isCalibrating
        if (isCalibrating) {
            calibrateBtn?.text = "حفظ المواقع"
            showCalibrationMarkers()
            statusTitleText?.text = "اسحب الدوائر فوق أزرار اللعبة"
        } else {
            calibrateBtn?.text = "معايرة"
            removeCalibrationMarkers()
            OverlayPrefs.save(this, calibration)
            statusTitleText?.text = "تم حفظ مواقع الأزرار!"
        }
        OverlayStateBus.update { it.copy(calibrating = isCalibrating) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showCalibrationMarkers() {
        removeCalibrationMarkers()
        updateDisplayMetrics()
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        fun addMarker(
            label: String,
            colorHex: String,
            initial: ControlPoint,
            onMoved: (ControlPoint) -> Unit
        ) {
            val sizePx = 116
            val marker = TextView(this).apply {
                text = label
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#88090E1A"))
                    setStroke(5, Color.parseColor(colorHex))
                }
            }
            val params = WindowManager.LayoutParams(
                sizePx,
                sizePx,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (initial.xNorm * screenWidth - sizePx / 2f).toInt()
                y = (initial.yNorm * screenHeight - sizePx / 2f).toInt()
            }

            var initX = 0
            var initY = 0
            var touchX = 0f
            var touchY = 0f
            marker.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initX = params.x
                        initY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initX + (event.rawX - touchX).toInt()
                        params.y = initY + (event.rawY - touchY).toInt()
                        windowManager.updateViewLayout(marker, params)
                        val cx = (params.x + sizePx / 2f) / screenWidth
                        val cy = (params.y + sizePx / 2f) / screenHeight
                        onMoved(ControlPoint(cx.coerceIn(0.04f, 0.96f), cy.coerceIn(0.08f, 0.94f)))
                        true
                    }
                    else -> false
                }
            }

            windowManager.addView(marker, params)
            calibrationMarkers.add(marker)
        }

        addMarker("عصا", "#00E5FF", calibration.joystick) {
            calibration = calibration.copy(joystick = it)
        }
        addMarker("دفع", "#FFB800", calibration.boost) {
            calibration = calibration.copy(boost = it)
        }
        addMarker("قفز", "#00F5A0", calibration.jump) {
            calibration = calibration.copy(jump = it)
        }
        addMarker("ستال", "#FF2E93", calibration.stall) {
            calibration = calibration.copy(stall = it)
        }
    }

    private fun removeCalibrationMarkers() {
        calibrationMarkers.forEach { view ->
            runCatching { windowManager.removeView(view) }
        }
        calibrationMarkers.clear()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SideStyle AI Floating Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayProjectionService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SideStyle AI يعمل فوق التطبيقات")
            .setContentText("جاهز لتنفيذ الجمب ريست وتسجيل اللقطات داخل لعبتك")
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentIntent(openAppIntent)
            .addAction(0, "إيقاف", stopIntent)
            .setOngoing(true)
            .build()
    }

    private fun stopSelfSafely() {
        isAiPlaying = false
        aiLoopJob?.cancel()
        if (isRecording) {
            isRecording = false
            runCatching { activeRecorder?.stop() }
            activeRecorder = null
        }
        removeCalibrationMarkers()
        floatingPillView?.let { runCatching { windowManager.removeView(it) } }
        floatingPillView = null
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        visionThread?.quitSafely()
        OverlayStateBus.update {
            OverlayRuntimeStatus(
                overlayRunning = false,
                statusLabelAr = "تم إيقاف التراكب"
            )
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
