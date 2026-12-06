package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.FreestyleAiRepository
import com.example.data.AppDatabase
import com.example.data.ClipRepository
import com.example.data.LoadedClipPlayback
import com.example.data.RecordedClipEntity
import com.example.engine.ArenaFrame
import com.example.engine.ArenaPhysicsEngine
import com.example.engine.PresetRoutines
import com.example.engine.TrickEvent
import com.example.engine.TrickRoutine
import com.example.media.Mp4VideoExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "MainViewModel"

sealed interface AiDirectorState {
    data object Idle : AiDirectorState
    data object Loading : AiDirectorState
    data class Success(val routine: TrickRoutine, val detailAr: String) : AiDirectorState
    data class Error(val message: String) : AiDirectorState
}

sealed interface ExportState {
    data object Idle : ExportState
    data class Exporting(val progress: Float) : ExportState
    data class Ready(val mp4File: File) : ExportState
    data class Error(val message: String) : ExportState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val engine = ArenaPhysicsEngine()
    private val aiRepository = FreestyleAiRepository()
    private val clipRepository = ClipRepository(
        context = application,
        clipDao = AppDatabase.getInstance(application).clipDao()
    )

    val savedClips: StateFlow<List<RecordedClipEntity>> = clipRepository.allClips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _arenaFrame = MutableStateFlow(engine.getFrame())
    val arenaFrame: StateFlow<ArenaFrame> = _arenaFrame.asStateFlow()

    private val _activeRoutine = MutableStateFlow(PresetRoutines.MultiResetStall)
    val activeRoutine: StateFlow<TrickRoutine> = _activeRoutine.asStateFlow()

    private val _aiAutopilot = MutableStateFlow(true)
    val aiAutopilot: StateFlow<Boolean> = _aiAutopilot.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingDurationSec = MutableStateFlow(0f)
    val recordingDurationSec: StateFlow<Float> = _recordingDurationSec.asStateFlow()

    private val _recentTricks = MutableStateFlow<List<TrickEvent>>(emptyList())
    val recentTricks: StateFlow<List<TrickEvent>> = _recentTricks.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _aiDirectorState = MutableStateFlow<AiDirectorState>(AiDirectorState.Idle)
    val aiDirectorState: StateFlow<AiDirectorState> = _aiDirectorState.asStateFlow()

    private val _activePlayback = MutableStateFlow<LoadedClipPlayback?>(null)
    val activePlayback: StateFlow<LoadedClipPlayback?> = _activePlayback.asStateFlow()

    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

    private var manualInputs = ArenaPhysicsEngine.ManualInputs()
    private var pendingJump = false
    private var pendingStall = false

    private val recordedFramesBuffer = mutableListOf<ArenaFrame>()
    private val recordedTricksBuffer = mutableListOf<TrickEvent>()
    private var simulationJob: Job? = null

    init {
        startSimulationLoop()
    }

    private fun startSimulationLoop() {
        simulationJob?.cancel()
        simulationJob = viewModelScope.launch {
            var lastNs = System.nanoTime()
            while (isActive) {
                val nowNs = System.nanoTime()
                val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.008f, 0.032f)
                lastNs = nowNs

                val currentInputs = manualInputs.copy(
                    jumpPressed = pendingJump,
                    stallPressed = pendingStall
                )
                pendingJump = false
                pendingStall = false

                val (nextFrame, newTrick) = engine.step(
                    dt = dt,
                    aiAutopilot = _aiAutopilot.value,
                    manualInputs = currentInputs
                )
                _arenaFrame.value = nextFrame

                if (newTrick != null) {
                    _recentTricks.value = (listOf(newTrick) + _recentTricks.value).take(6)
                    if (_isRecording.value) {
                        recordedTricksBuffer.add(newTrick)
                    }
                }

                if (_isRecording.value) {
                    recordedFramesBuffer.add(nextFrame)
                    _recordingDurationSec.value = recordedFramesBuffer.size / 60f
                    // Auto-save after 20 seconds to keep clips punchy
                    if (recordedFramesBuffer.size >= 1200) {
                        stopAndSaveRecording()
                    }
                }

                delay(16L)
            }
        }
    }

    fun selectRoutine(routine: TrickRoutine) {
        _activeRoutine.value = routine
        engine.setRoutine(routine)
        _recentTricks.value = emptyList()
        _aiAutopilot.value = true
    }

    fun toggleAutopilot(enabled: Boolean) {
        _aiAutopilot.value = enabled
    }

    fun resetArena() {
        engine.resetArena()
        _recentTricks.value = emptyList()
    }

    fun updateManualJoystick(active: Boolean, joyX: Float, joyY: Float) {
        manualInputs = manualInputs.copy(active = active, joyX = joyX, joyY = joyY)
    }

    fun updateManualBoost(boosting: Boolean) {
        manualInputs = manualInputs.copy(
            active = boosting || manualInputs.active,
            boost = boosting
        )
    }

    fun triggerManualJump() {
        pendingJump = true
    }

    fun triggerManualStall() {
        pendingStall = true
    }

    fun toggleRecording() {
        if (_isRecording.value) {
            stopAndSaveRecording()
        } else {
            recordedFramesBuffer.clear()
            recordedTricksBuffer.clear()
            _recordingDurationSec.value = 0f
            _isRecording.value = true
            _statusToast.value = "بدأ تسجيل اللقطة الاستعراضية..."
        }
    }

    fun stopAndSaveRecording() {
        if (!_isRecording.value) return
        _isRecording.value = false
        val framesSnapshot = recordedFramesBuffer.toList()
        val tricksSnapshot = recordedTricksBuffer.toList()
        recordedFramesBuffer.clear()
        recordedTricksBuffer.clear()
        _recordingDurationSec.value = 0f

        if (framesSnapshot.size < 20) {
            _statusToast.value = "اللقطة قصيرة جداً — سجل ثانيتين على الأقل."
            return
        }

        val routine = _activeRoutine.value
        val resets = tricksSnapshot.count { it.type.name == "FLIP_RESET" }
        val clipTitle = if (resets > 0) {
            "${routine.titleAr} (${resets}x ريست)"
        } else {
            routine.titleAr
        }

        viewModelScope.launch {
            try {
                clipRepository.saveClip(
                    title = clipTitle,
                    styleTag = routine.titleEn,
                    frames = framesSnapshot,
                    tricks = tricksSnapshot
                )
                _statusToast.value = "تم حفظ اللقطة في المعرض بنجاح!"
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save recorded clip", e)
                _statusToast.value = "تعذر حفظ اللقطة: ${e.localizedMessage}"
            }
        }
    }

    fun generateAiRoutine(prompt: String) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _aiDirectorState.value = AiDirectorState.Loading
            try {
                val routine = aiRepository.generateTrickRoutine(prompt.trim())
                _aiDirectorState.value = AiDirectorState.Success(
                    routine = routine,
                    detailAr = routine.aiCommentAr.ifBlank { routine.styleDescriptionAr }
                )
                selectRoutine(routine)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI routine generation failed", e)
                val raw = e.localizedMessage.orEmpty()
                val friendly = if ("app check" in raw.lowercase() || "403" in raw) {
                    "تعذر الاتصال بخدمة Gemini السحابية على هذا الجهاز (App Check 403). يمكنك استخدام القوالب الاستعراضية بالأسفل أو تشغيل وضع فوق اللعبة مباشرة بدون إنترنت.\n($raw)"
                } else {
                    raw.ifBlank { "تعذر إنشاء الكومبو بالذكاء الاصطناعي. حاول مرة أخرى." }
                }
                _aiDirectorState.value = AiDirectorState.Error(friendly)
            }
        }
    }

    fun analyzeGameplayUri(uri: Uri, userNote: String) {
        viewModelScope.launch {
            _aiDirectorState.value = AiDirectorState.Loading
            try {
                val bitmap = loadBitmapFromUri(getApplication(), uri)
                val (routine, analysisAr) = aiRepository.analyzeGameplayScreenshot(bitmap, userNote)
                _aiDirectorState.value = AiDirectorState.Success(
                    routine = routine,
                    detailAr = analysisAr
                )
                selectRoutine(routine)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI screenshot analysis failed", e)
                val raw = e.localizedMessage.orEmpty()
                val friendly = if ("app check" in raw.lowercase() || "403" in raw) {
                    "تعذر تحليل الصورة عبر Gemini السحابي على هذا الجهاز (App Check 403). يمكنك الاستمرار بوضع التراكب فوق اللعبة مباشرة.\n($raw)"
                } else {
                    raw.ifBlank { "تعذر تحليل الصورة بالذكاء الاصطناعي." }
                }
                _aiDirectorState.value = AiDirectorState.Error(friendly)
            }
        }
    }

    fun openClipPlayback(clip: RecordedClipEntity) {
        viewModelScope.launch {
            _exportState.value = ExportState.Idle
            if (clip.framesFilePath == "SCREEN_MP4" && clip.mp4FilePath != null) {
                _activePlayback.value = LoadedClipPlayback(clip, emptyList(), emptyList())
                return@launch
            }
            val loaded = clipRepository.loadClipPlayback(clip)
            if (loaded == null) {
                _statusToast.value = "ملف اللقطة غير موجود."
            } else {
                _activePlayback.value = loaded
            }
        }
    }

    fun closeClipPlayback() {
        _activePlayback.value = null
        _exportState.value = ExportState.Idle
    }

    fun exportCurrentClipToMp4() {
        val playback = _activePlayback.value ?: return
        viewModelScope.launch {
            _exportState.value = ExportState.Exporting(0f)
            try {
                val mp4 = Mp4VideoExporter.exportFramesToMp4(
                    context = getApplication(),
                    clipId = playback.clip.id,
                    frames = playback.frames,
                    onProgress = { p -> _exportState.value = ExportState.Exporting(p) }
                )
                clipRepository.updateMp4Path(playback.clip.id, mp4.absolutePath)
                _exportState.value = ExportState.Ready(mp4)
                _statusToast.value = "تم تصدير الفيديو MP4 وجاهز للمشاركة!"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "MP4 export failed", e)
                _exportState.value = ExportState.Error(
                    e.localizedMessage ?: "تعذر تصدير ملف الفيديو."
                )
            }
        }
    }

    fun deleteClip(clip: RecordedClipEntity) {
        viewModelScope.launch {
            clipRepository.deleteClip(clip)
            if (_activePlayback.value?.clip?.id == clip.id) {
                _activePlayback.value = null
            }
        }
    }

    fun clearStatusToast() {
        _statusToast.value = null
    }

    private suspend fun loadBitmapFromUri(context: Context, uri: Uri): Bitmap =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
        }
}
