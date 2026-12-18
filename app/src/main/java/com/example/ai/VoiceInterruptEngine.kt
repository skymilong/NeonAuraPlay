package com.example.ai

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class VoiceEngineState {
    IDLE,
    STANDBY_WAKE,
    LISTENING,
    THINKING,
    EXECUTING,
    SPEAKING,
    ERROR
}

data class VoiceUiStatus(
    val state: VoiceEngineState = VoiceEngineState.IDLE,
    val partialTranscript: String = "",
    val rmsDb: Float = 0f,
    val statusHint: String = "点击说话，随时可打断",
    val speechAvailable: Boolean = true,
    val lastFastIntercept: String? = null
)

class VoiceInterruptEngine(
    context: Context,
    private val onFastCommand: (FastKtvCommand) -> Unit,
    private val onFinalTranscript: (String) -> Unit,
    private val onInterruptActiveWork: () -> Unit,
    private val onAudioDuckChanged: (Boolean) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _status = MutableStateFlow(
        VoiceUiStatus(
            speechAvailable = SpeechRecognizer.isRecognitionAvailable(appContext)
        )
    )
    val status: StateFlow<VoiceUiStatus> = _status.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var continuousStandby = false
    private var wakeWord = "星幕"
    private var wakeWordGuardEnabled = true
    private var localFastPathEnabled = true
    private var isStandbySession = false
    private var fastInterceptedInCurrentTurn = false

    init {
        initTts()
    }

    private fun initTts() {
        runCatching {
            tts = TextToSpeech(appContext) { initStatus ->
                if (initStatus == TextToSpeech.SUCCESS) {
                    val res = tts?.setLanguage(Locale.SIMPLIFIED_CHINESE)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.setLanguage(Locale.getDefault())
                    }
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _status.value = _status.value.copy(
                                state = VoiceEngineState.SPEAKING,
                                statusHint = "AI 播报中（随时点击或喊唤醒词打断）"
                            )
                        }

                        override fun onDone(utteranceId: String?) {
                            onAudioDuckChanged(false)
                            restoreNormalAudioMode()
                            if (continuousStandby) {
                                scheduleWakeStandbyRestart(350L)
                            } else {
                                _status.value = _status.value.copy(
                                    state = VoiceEngineState.IDLE,
                                    statusHint = "点击说话，随时可打断"
                                )
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            onAudioDuckChanged(false)
                            restoreNormalAudioMode()
                            _status.value = _status.value.copy(
                                state = VoiceEngineState.IDLE,
                                statusHint = "点击说话，随时可打断"
                            )
                        }
                    })
                    ttsReady = true
                }
            }
        }
    }

    fun updateBehaviorConfig(
        continuousStandby: Boolean,
        wakeWord: String,
        wakeWordGuardEnabled: Boolean,
        localFastPathEnabled: Boolean
    ) {
        this.continuousStandby = continuousStandby
        this.wakeWord = wakeWord.trim().ifEmpty { "星幕" }
        this.wakeWordGuardEnabled = wakeWordGuardEnabled
        this.localFastPathEnabled = localFastPathEnabled
    }

    /**
     * Direct user-triggered barge-in (orb tap or TV remote voice key):
     * Immediately aborts active AI request & TTS, ducks MV audio to 18%, and listens directly
     * without requiring the wake word.
     */
    fun interruptAndStartListening() {
        mainHandler.post {
            startRecognitionInternal(standbyMode = false)
        }
    }

    /**
     * Hands-free wake-word standby mode while MV is playing:
     * Keeps MV at full volume until the wake word ("星幕") is heard, preventing lyrics
     * from triggering false pauses/skips. Once wake word hits, ducks MV and executes fast or AI command.
     */
    fun startWakeWordStandby() {
        mainHandler.post {
            startRecognitionInternal(standbyMode = true)
        }
    }

    private fun startRecognitionInternal(standbyMode: Boolean) {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { tts?.stop() }
        onInterruptActiveWork()
        destroyRecognizer()

        isStandbySession = standbyMode
        fastInterceptedInCurrentTurn = false

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _status.value = _status.value.copy(
                state = VoiceEngineState.ERROR,
                speechAvailable = false,
                statusHint = "当前设备无系统语音识别服务，可在控制台直接输入指令"
            )
            onAudioDuckChanged(false)
            return
        }

        // Direct barge-in ducks MV audio immediately; standby keeps MV loud until wake word hits
        if (!standbyMode) {
            enableVoiceCommunicationAudioMode()
            onAudioDuckChanged(true)
        } else {
            onAudioDuckChanged(false)
        }

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _status.value = _status.value.copy(
                        state = if (standbyMode) VoiceEngineState.STANDBY_WAKE else VoiceEngineState.LISTENING,
                        partialTranscript = "",
                        statusHint = if (standbyMode) "待命中：喊「$wakeWord 切歌 / 暂停 / 换伴奏」" else "正在聆听... 直接说切歌/暂停/点歌"
                    )
                }

                override fun onBeginningOfSpeech() {
                    if (!standbyMode) {
                        _status.value = _status.value.copy(statusHint = "已检测到说话...")
                    }
                }

                override fun onRmsChanged(rmsdB: Float) {
                    _status.value = _status.value.copy(rmsDb = rmsdB.coerceIn(0f, 12f))
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    if (!standbyMode && !fastInterceptedInCurrentTurn) {
                        _status.value = _status.value.copy(statusHint = "识别结束，正在解析...")
                    }
                }

                override fun onError(error: Int) {
                    if (fastInterceptedInCurrentTurn) return
                    onAudioDuckChanged(false)
                    restoreNormalAudioMode()
                    if (standbyMode && continuousStandby &&
                        error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                    ) {
                        scheduleWakeStandbyRestart(600L)
                        return
                    }
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "麦克风音频采集错误"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "请先授予麦克风录音权限"
                        SpeechRecognizer.ERROR_NO_MATCH -> "未听清指令，请再说一次"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "说话超时，点击重新聆听"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "语音识别网络超时"
                        else -> "语音识别已取消"
                    }
                    _status.value = _status.value.copy(
                        state = VoiceEngineState.IDLE,
                        rmsDb = 0f,
                        statusHint = msg
                    )
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (fastInterceptedInCurrentTurn) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isEmpty()) return

                    // In standby mode with wake-word guard, duck MV immediately once wake word is heard
                    if (standbyMode && wakeWordGuardEnabled) {
                        val afterWake = LocalFastCommandMatcher.extractAfterWakeWord(partial, wakeWord)
                        if (afterWake != null) {
                            onAudioDuckChanged(true)
                            _status.value = _status.value.copy(
                                state = VoiceEngineState.LISTENING,
                                partialTranscript = partial,
                                statusHint = "已唤醒！正在聆听指令..."
                            )
                            if (localFastPathEnabled) {
                                val fastCmd = LocalFastCommandMatcher.matchInstantPlaybackCommand(afterWake, wakeWord)
                                if (fastCmd != null) {
                                    executeFastIntercept(fastCmd, partial)
                                    return
                                }
                            }
                        }
                        return
                    }

                    _status.value = _status.value.copy(partialTranscript = partial)

                    // Direct barge-in: sub-100ms local fast-path interception on partial speech!
                    if (localFastPathEnabled) {
                        val fastCmd = LocalFastCommandMatcher.matchInstantPlaybackCommand(partial, wakeWord)
                        if (fastCmd != null) {
                            executeFastIntercept(fastCmd, partial)
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    if (fastInterceptedInCurrentTurn) return
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()

                    if (text.isEmpty()) {
                        finishTurnToIdleOrStandby("未识别到内容")
                        return
                    }

                    // Enforce wake-word guard in continuous standby mode to avoid MV lyrics triggering actions
                    val effectiveCommand = if (standbyMode && wakeWordGuardEnabled) {
                        val afterWake = LocalFastCommandMatcher.extractAfterWakeWord(text, wakeWord)
                        if (afterWake == null) {
                            finishTurnToIdleOrStandby("待命中（已忽略非唤醒词环境音）")
                            return
                        }
                        if (afterWake.isBlank()) {
                            // User only said the wake word ("星幕") -> immediately open active listening!
                            startRecognitionInternal(standbyMode = false)
                            return
                        }
                        afterWake
                    } else {
                        LocalFastCommandMatcher.extractAfterWakeWord(text, wakeWord)?.ifBlank { text } ?: text
                    }

                    if (localFastPathEnabled) {
                        val fastCmd = LocalFastCommandMatcher.matchInstantPlaybackCommand(effectiveCommand, wakeWord)
                        if (fastCmd != null) {
                            executeFastIntercept(fastCmd, effectiveCommand)
                            return
                        }
                    }

                    _status.value = _status.value.copy(
                        state = VoiceEngineState.THINKING,
                        partialTranscript = effectiveCommand,
                        rmsDb = 0f,
                        statusHint = "AI 正在调度（点击可随时打断）..."
                    )
                    onFinalTranscript(effectiveCommand)
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            _status.value = _status.value.copy(
                state = if (standbyMode) VoiceEngineState.STANDBY_WAKE else VoiceEngineState.LISTENING,
                partialTranscript = "",
                statusHint = if (standbyMode) "唤醒待命已开启（喊「$wakeWord」触发）" else "正在唤醒麦克风..."
            )
            recognizer.startListening(intent)
        } catch (e: Exception) {
            onAudioDuckChanged(false)
            restoreNormalAudioMode()
            _status.value = _status.value.copy(
                state = VoiceEngineState.ERROR,
                statusHint = "语音启动失败：${e.message}"
            )
        }
    }

    private fun executeFastIntercept(command: FastKtvCommand, heardText: String) {
        fastInterceptedInCurrentTurn = true
        destroyRecognizer()
        onAudioDuckChanged(false)
        restoreNormalAudioMode()
        _status.value = _status.value.copy(
            state = VoiceEngineState.IDLE,
            partialTranscript = heardText,
            rmsDb = 0f,
            lastFastIntercept = "⚡ 极速响应：${command.label}",
            statusHint = "⚡ 已极速执行：${command.label}"
        )
        onFastCommand(command)
        if (continuousStandby) {
            scheduleWakeStandbyRestart(700L)
        }
    }

    private fun finishTurnToIdleOrStandby(hint: String) {
        onAudioDuckChanged(false)
        restoreNormalAudioMode()
        if (continuousStandby && isStandbySession) {
            scheduleWakeStandbyRestart(450L)
        } else {
            _status.value = _status.value.copy(
                state = VoiceEngineState.IDLE,
                rmsDb = 0f,
                statusHint = hint
            )
        }
    }

    private fun scheduleWakeStandbyRestart(delayMs: Long) {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (continuousStandby) {
                startRecognitionInternal(standbyMode = true)
            }
        }, delayMs)
    }

    /**
     * Immediately halts all voice activity (listening, standby, AI request, TTS) and restores MV volume.
     */
    fun interruptAndStop() {
        mainHandler.post {
            mainHandler.removeCallbacksAndMessages(null)
            runCatching { tts?.stop() }
            destroyRecognizer()
            onInterruptActiveWork()
            onAudioDuckChanged(false)
            restoreNormalAudioMode()
            _status.value = _status.value.copy(
                state = VoiceEngineState.IDLE,
                rmsDb = 0f,
                statusHint = "已打断，随时点击重新说话"
            )
        }
    }

    fun setStateThinking(transcript: String) {
        _status.value = _status.value.copy(
            state = VoiceEngineState.THINKING,
            partialTranscript = transcript,
            statusHint = "AI 正在调度（点击随时打断）..."
        )
    }

    fun setStateExecuting(hint: String) {
        _status.value = _status.value.copy(
            state = VoiceEngineState.EXECUTING,
            statusHint = hint
        )
    }

    fun speakReply(text: String, ttsEnabled: Boolean) {
        if (!ttsEnabled || !ttsReady || text.isBlank()) {
            onAudioDuckChanged(false)
            restoreNormalAudioMode()
            if (continuousStandby) {
                scheduleWakeStandbyRestart(400L)
            } else {
                _status.value = _status.value.copy(
                    state = VoiceEngineState.IDLE,
                    statusHint = "已完成，点击继续说话"
                )
            }
            return
        }
        onAudioDuckChanged(true)
        _status.value = _status.value.copy(
            state = VoiceEngineState.SPEAKING,
            statusHint = "AI 回复中（点击语音球立即打断）"
        )
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "neon_ktv_${System.currentTimeMillis()}")
    }

    private fun enableVoiceCommunicationAudioMode() {
        runCatching {
            audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
        }
    }

    @Suppress("DEPRECATION")
    private fun restoreNormalAudioMode() {
        runCatching {
            val am = audioManager ?: return
            if (am.mode != AudioManager.MODE_NORMAL) {
                am.mode = AudioManager.MODE_NORMAL
            }
            if (am.isBluetoothScoOn) {
                am.stopBluetoothSco()
                am.isBluetoothScoOn = false
            }
            if (am.isSpeakerphoneOn) {
                am.isSpeakerphoneOn = false
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            }
        }
    }

    private fun destroyRecognizer() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        restoreNormalAudioMode()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }
}
