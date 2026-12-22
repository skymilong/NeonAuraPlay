package com.example.player

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.example.data.model.AudioTrackOption
import com.example.data.model.SubtitleTrackOption
import com.example.data.model.VideoResizeMode
import com.example.data.model.VocalChannelMode
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlayerUiState(
    val loadedLocalPath: String? = null,
    val loadedStreamUrl: String? = null,
    val loadedContentUri: String? = null,
    val isAudioOnlyStream: Boolean = false,
    val isPlaying: Boolean = false,
    val playbackState: Int = Player.STATE_IDLE,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 1.0f,
    val isDucked: Boolean = false,
    val isRepeatOne: Boolean = false,
    val videoResizeMode: VideoResizeMode = VideoResizeMode.FIT,
    val vocalChannelMode: VocalChannelMode = VocalChannelMode.STEREO,
    val audioTracks: List<AudioTrackOption> = emptyList(),
    val subtitleTracks: List<SubtitleTrackOption> = emptyList(),
    val activeAudioLabel: String = "立体声",
    val playbackSpeed: Float = 1.0f,
    val audioWarning: String? = null,
    val playbackError: String? = null
)

@OptIn(UnstableApi::class)
class KtvPlayerController(context: Context) {

    private val appContext = context.applicationContext
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val vocalChannelProcessor = KtvVocalChannelAudioProcessor()

    val exoPlayer: ExoPlayer = buildExoPlayer()

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _songEndedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val songEndedEvents: SharedFlow<Unit> = _songEndedEvents.asSharedFlow()

    private val _audioRouteEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val audioRouteEvents: SharedFlow<String> = _audioRouteEvents.asSharedFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var positionTickerJob: Job? = null
    private var btRouteJob: Job? = null
    private var audioRecoveryJob: Job? = null
    private var lastTracks: Tracks = Tracks.EMPTY
    private var baseVolume: Float = 1.0f
    private var lastAutoFixedPath: String? = null
    private var activeAudioDecoderName: String = "未启动"
    private var lastStreamDisplayTitle: String = "音频"
    private var lastStreamTitle: String = "音频"
    private var lastStreamArtist: String = ""
    private var lastStreamAlbum: String = ""
    private var lastStreamArtworkUrl: String? = null
    private var lastStreamAuthHeader: String? = null
    private var lastKnownPositionMs: Long = 0L
    private var audioRouteRetryCount: Int = 0
    private var lastBtRouteChangeAtMs: Long = 0L
    private val activeBluetoothDeviceIds = mutableSetOf<Int>()
    private val activeWiredHeadsetIds = mutableSetOf<Int>()

    /** Hooks invoked when user taps Prev/Next on system lock screen, notification, or Bluetooth headset. */
    var onSystemSkipNext: (() -> Unit)? = null
    var onSystemSkipPrevious: (() -> Unit)? = null
    var canSystemSkipNext: () -> Boolean = { false }
    var canSystemSkipPrevious: () -> Boolean = { false }
    var onCacheStatusMayHaveChanged: (() -> Unit)? = null
    internal var onSessionCommandsInvalidated: (() -> Unit)? = null

    fun notifyQueueCapabilitiesChanged() {
        mainHandler.post { onSessionCommandsInvalidated?.invoke() }
    }

    private fun buildExoPlayer(): ExoPlayer {
        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                // Force 16-bit PCM output for universal Android/TV AudioTrack compatibility
                // and seamless zero-pause KtvVocalChannelAudioProcessor stereo routing.
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(vocalChannelProcessor))
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }.setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        return ExoPlayer.Builder(appContext, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus= */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                audioRouteRetryCount = 0
            }
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (pos > 0L) lastKnownPositionMs = pos
            _state.value = _state.value.copy(
                isPlaying = isPlaying,
                durationMs = exoPlayer.duration.coerceAtLeast(0L),
                positionMs = pos
            )
            KtvDiagnosticsLog.info(
                DiagCategory.PLAYER,
                "播放状态变更: isPlaying=$isPlaying, state=${playbackStateName(exoPlayer.playbackState)}, pos=${pos}ms"
            )
            if (isPlaying) startPositionTicker() else stopPositionTicker()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.value = _state.value.copy(
                playbackState = playbackState,
                durationMs = exoPlayer.duration.coerceAtLeast(0L),
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            )
            KtvDiagnosticsLog.info(
                DiagCategory.PLAYER,
                "播放器状态机: ${playbackStateName(playbackState)} (playWhenReady=${exoPlayer.playWhenReady}, repeatOne=${_state.value.isRepeatOne})"
            )
            if (playbackState == Player.STATE_ENDED && !_state.value.isRepeatOne) {
                _songEndedEvents.tryEmit(Unit)
            }
            if ((playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) &&
                _state.value.isAudioOnlyStream
            ) {
                onCacheStatusMayHaveChanged?.invoke()
            }
        }

        override fun onIsLoadingChanged(isLoading: Boolean) {
            if (!isLoading && _state.value.isAudioOnlyStream) {
                onCacheStatusMayHaveChanged?.invoke()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            lastTracks = tracks
            val options = mutableListOf<AudioTrackOption>()
            val textOptions = mutableListOf<SubtitleTrackOption>()
            var selectedOption: AudioTrackOption? = null

            tracks.groups.forEachIndexed { groupIdx, group ->
                if (group.type == C.TRACK_TYPE_AUDIO) {
                    for (trackIdx in 0 until group.length) {
                        val format = group.getTrackFormat(trackIdx)
                        val isSelected = group.isTrackSelected(trackIdx)
                        val isSupported = group.isTrackSupported(trackIdx)
                        val trackNum = options.size + 1
                        val hint = when {
                            !format.label.isNullOrBlank() -> format.label!!
                            options.size == 0 -> "音轨1(原唱)"
                            options.size == 1 -> "音轨2(伴奏)"
                            else -> "音轨$trackNum"
                        }
                        val langSuffix = format.language?.takeIf { it.isNotBlank() && it != "und" }?.let { "[$it]" }.orEmpty()
                        val fullLabel = "$hint$langSuffix"
                        val opt = AudioTrackOption(
                            groupIndex = groupIdx,
                            trackIndex = trackIdx,
                            label = fullLabel,
                            language = format.language,
                            isSelected = isSelected,
                            isSupported = isSupported,
                            mimeType = format.sampleMimeType,
                            channelCount = format.channelCount,
                            sampleRate = format.sampleRate
                        )
                        if (isSelected) selectedOption = opt
                        options.add(opt)
                    }
                } else if (group.type == C.TRACK_TYPE_TEXT) {
                    for (trackIdx in 0 until group.length) {
                        val format = group.getTrackFormat(trackIdx)
                        val isSelected = group.isTrackSelected(trackIdx)
                        val subNum = textOptions.size + 1
                        val label = format.label?.takeIf { it.isNotBlank() }
                            ?: format.language?.takeIf { it.isNotBlank() && it != "und" }?.let { "内嵌字幕 [$it]" }
                            ?: "内嵌字幕 #$subNum"
                        textOptions.add(
                            SubtitleTrackOption(
                                groupIndex = groupIdx,
                                trackIndex = trackIdx,
                                label = label,
                                language = format.language,
                                isSelected = isSelected,
                                mimeType = format.sampleMimeType
                            )
                        )
                    }
                }
            }

            val supportedOptions = options.filter { it.isSupported }
            val audioWarn = when {
                options.isEmpty() -> "该视频未检测到音频流"
                supportedOptions.isEmpty() -> {
                    val codecs = options.mapNotNull { it.mimeType }.distinct().joinToString("/")
                    "设备缺少该音频编码解码器 ($codecs)，可能导致无声"
                }
                else -> null
            }

            val displayLabel = computeActiveAudioLabel(selectedOption, options.size, _state.value.vocalChannelMode)
            _state.value = _state.value.copy(
                audioTracks = options,
                subtitleTracks = textOptions,
                activeAudioLabel = displayLabel,
                audioWarning = audioWarn
            )

            KtvDiagnosticsLog.info(
                DiagCategory.AUDIO,
                "检测到 ${options.size} 条音轨 (支持=${supportedOptions.size}): " +
                    options.joinToString("; ") {
                        "${it.label}[mime=${it.mimeType},ch=${it.channelCount},sr=${it.sampleRate},ok=${it.isSupported},sel=${it.isSelected}]"
                    }
            )

            // Auto-recover if current selection is missing/unsupported but another supported track exists
            val currentPath = _state.value.loadedLocalPath
            if (supportedOptions.isNotEmpty() &&
                (selectedOption == null || !selectedOption!!.isSupported) &&
                lastAutoFixedPath != currentPath
            ) {
                lastAutoFixedPath = currentPath
                KtvDiagnosticsLog.warn(
                    DiagCategory.AUDIO,
                    "自动修复音频轨：切换到首条可用音轨 ${supportedOptions.first().label}"
                )
                selectAudioTrack(supportedOptions.first())
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val detail = error.cause?.localizedMessage ?: error.localizedMessage ?: "解码异常"
            val msg = "播放失败：${error.errorCodeName} ($detail)"
            KtvDiagnosticsLog.error(DiagCategory.PLAYER, msg)

            val isAudioTrackError = error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_WRITE_FAILED
            val recentBtChange = System.currentTimeMillis() - lastBtRouteChangeAtMs < 4_500L

            if ((isAudioTrackError || recentBtChange) && audioRouteRetryCount < 2 && hasLoadedMedia()) {
                audioRouteRetryCount++
                val resumePos = exoPlayer.currentPosition
                    .coerceAtLeast(_state.value.positionMs)
                    .coerceAtLeast(lastKnownPositionMs)
                KtvDiagnosticsLog.warn(
                    DiagCategory.AUDIO,
                    "检测到音频路由/输出异常 (${error.errorCodeName})，将在 600ms 后重置蓝牙音频通道并自动续播（第 $audioRouteRetryCount 次，进度=${resumePos}ms）"
                )
                _state.value = _state.value.copy(
                    playbackError = null,
                    isPlaying = false
                )
                scheduleMediaRouteRecovery(resumePos, autoPlay = true)
                return
            }

            _state.value = _state.value.copy(
                playbackError = msg,
                isPlaying = false
            )
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            val newlyConnectedBt = addedDevices.filter { isBluetoothMediaOutput(it) && activeBluetoothDeviceIds.add(it.id) }
            val newlyConnectedWired = addedDevices.filter { isWiredOrUsbHeadsetOutput(it) && activeWiredHeadsetIds.add(it.id) }

            if (newlyConnectedWired.isNotEmpty()) {
                lastBtRouteChangeAtMs = System.currentTimeMillis()
                KtvDiagnosticsLog.info(
                    DiagCategory.AUDIO,
                    "检测到有线/USB 耳机接入: ${newlyConnectedWired.joinToString { describeAudioDevice(it) }}"
                )
                ensureNormalMediaAudioRouting(preferBluetooth = false)
            }

            if (newlyConnectedBt.isEmpty()) return
            lastBtRouteChangeAtMs = System.currentTimeMillis()
            val targetBt = newlyConnectedBt.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
                ?: newlyConnectedBt.first()
            val btName = describeAudioDevice(targetBt)
            KtvDiagnosticsLog.info(
                DiagCategory.AUDIO,
                "检测到蓝牙音频设备已连接：$btName，等待通道就绪后切换蓝牙输出并自动播放"
            )

            btRouteJob?.cancel()
            btRouteJob = mainScope.launch {
                // Allow A2DP / BLE Audio codec handshake to complete so AudioTrack doesn't fail or leak to speaker
                delay(500L)
                val activeBt = findActiveBluetoothMediaDevice() ?: targetBt
                ensureNormalMediaAudioRouting(preferBluetooth = true, explicitBtDevice = activeBt)

                if (!hasLoadedMedia()) return@launch

                val resumePos = exoPlayer.currentPosition
                    .coerceAtLeast(_state.value.positionMs)
                    .coerceAtLeast(lastKnownPositionMs)

                if (_state.value.playbackError != null || exoPlayer.playbackState == Player.STATE_IDLE) {
                    reloadCurrentMediaAt(resumePos, autoPlay = true)
                } else {
                    if (exoPlayer.playbackState == Player.STATE_ENDED) {
                        exoPlayer.seekTo(0L)
                    }
                    exoPlayer.playWhenReady = true
                    exoPlayer.play()
                }
                _audioRouteEvents.tryEmit("已连接蓝牙「${activeBt.productName?.toString()?.ifBlank { "蓝牙耳机" } ?: "蓝牙耳机"}」，自动播放")
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            val removedBt = removedDevices.filter { isBluetoothMediaOutput(it) && activeBluetoothDeviceIds.remove(it.id) }
            val removedWired = removedDevices.filter { isWiredOrUsbHeadsetOutput(it) && activeWiredHeadsetIds.remove(it.id) }
            if (removedBt.isEmpty() && removedWired.isEmpty()) return

            lastBtRouteChangeAtMs = System.currentTimeMillis()
            btRouteJob?.cancel()
            audioRecoveryJob?.cancel()

            val remainingBt = findActiveBluetoothMediaDevice()
            val remainingWired = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                ?.any { isWiredOrUsbHeadsetOutput(it) } == true

            if (remainingBt != null && !remainingWired) {
                ensureNormalMediaAudioRouting(preferBluetooth = true, explicitBtDevice = remainingBt)
                KtvDiagnosticsLog.info(
                    DiagCategory.AUDIO,
                    "原蓝牙设备已断开，平滑切换至剩余蓝牙输出: ${describeAudioDevice(remainingBt)}"
                )
                return
            }

            // Clear preferred device immediately so ExoPlayer never tries writing to a disconnected BT sink
            exoPlayer.setPreferredAudioDevice(null)
            if (exoPlayer.isPlaying || exoPlayer.playWhenReady) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (pos > 0L) lastKnownPositionMs = pos
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
                val label = if (removedBt.isNotEmpty()) "蓝牙已断开，已自动暂停播放" else "耳机已拔出，已自动暂停播放"
                KtvDiagnosticsLog.info(
                    DiagCategory.AUDIO,
                    "$label (${(removedBt + removedWired).joinToString { describeAudioDevice(it) }})"
                )
                _audioRouteEvents.tryEmit(label)
            } else {
                KtvDiagnosticsLog.info(
                    DiagCategory.AUDIO,
                    "蓝牙/耳机已断开，已重置音频输出路由"
                )
            }
        }
    }

    private val analyticsListener = object : AnalyticsListener {
        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            activeAudioDecoderName = decoderName
            KtvDiagnosticsLog.info(
                DiagCategory.AUDIO,
                "音频解码器已激活: $decoderName (耗时 ${initializationDurationMs}ms)"
            )
        }

        override fun onAudioSinkError(eventTime: AnalyticsListener.EventTime, audioSinkError: Exception) {
            KtvDiagnosticsLog.error(
                DiagCategory.AUDIO,
                "AudioSink 输出错误: ${audioSinkError.javaClass.simpleName}: ${audioSinkError.message}"
            )
        }

        override fun onAudioCodecError(eventTime: AnalyticsListener.EventTime, audioCodecError: Exception) {
            KtvDiagnosticsLog.error(
                DiagCategory.AUDIO,
                "音频解码异常: ${audioCodecError.javaClass.simpleName}: ${audioCodecError.message}"
            )
        }
    }

    init {
        exoPlayer.addListener(listener)
        exoPlayer.addAnalyticsListener(analyticsListener)
        exoPlayer.volume = baseVolume
        // Snapshot already-connected devices BEFORE registering callback so startup doesn't false-trigger auto-play
        runCatching {
            audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.forEach { dev ->
                if (isBluetoothMediaOutput(dev)) activeBluetoothDeviceIds.add(dev.id)
                if (isWiredOrUsbHeadsetOutput(dev)) activeWiredHeadsetIds.add(dev.id)
            }
            audioManager?.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
            ensureNormalMediaAudioRouting(preferBluetooth = true)
        }
        val ffmpegOk = runCatching { FfmpegLibrary.isAvailable() }.getOrDefault(false)
        val ffmpegVer = if (ffmpegOk) runCatching { FfmpegLibrary.getVersion() }.getOrNull().orEmpty() else "unavailable"
        KtvDiagnosticsLog.info(
            DiagCategory.PLAYER,
            "ExoPlayer 初始化完成 (FFmpeg软解=$ffmpegOk [$ffmpegVer], ExtensionMode=PREFER, PCM16=ON, AudioFocus=ON, BT路由监听=ON)"
        )
    }

    /**
     * Strictly plays a verified local cached video file.
     * Always clears stale audio track overrides so the new song picks its best supported audio track.
     */
    fun playLocalFile(
        localPath: String,
        forceReload: Boolean = false,
        title: String? = null,
        artist: String? = null,
        resumePositionMs: Long = 0L,
        playbackSpeed: Float = 1.0f
    ) {
        val file = File(localPath)
        if (!file.exists() || !file.canRead() || file.length() <= 0L) {
            val err = "本地缓存文件不存在或大小为 0：$localPath"
            KtvDiagnosticsLog.error(DiagCategory.PLAYER, err)
            _state.value = _state.value.copy(playbackError = err)
            return
        }
        if (!forceReload &&
            _state.value.loadedLocalPath == localPath &&
            exoPlayer.playbackState != Player.STATE_IDLE &&
            exoPlayer.playbackState != Player.STATE_ENDED
        ) {
            if (!exoPlayer.isPlaying) {
                ensureNormalMediaAudioRouting()
                PlaybackRuntimeHolder.ensureMediaSessionBound(appContext)
                exoPlayer.play()
            }
            return
        }

        ensureNormalMediaAudioRouting()
        PlaybackRuntimeHolder.ensureMediaSessionBound(appContext)
        lastAutoFixedPath = null
        val safeResume = resumePositionMs.coerceAtLeast(0L)
        val safeSpeed = playbackSpeed.coerceIn(0.5f, 2.0f)
        lastKnownPositionMs = safeResume
        vocalChannelProcessor.channelMode = VocalChannelMode.STEREO

        // Clear any previous item's manual track overrides
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()

        exoPlayer.volume = if (_state.value.isDucked) (baseVolume * 0.18f) else baseVolume
        runCatching { exoPlayer.setPlaybackSpeed(safeSpeed) }
        _state.value = _state.value.copy(
            loadedLocalPath = localPath,
            loadedStreamUrl = null,
            loadedContentUri = null,
            isAudioOnlyStream = false,
            playbackError = null,
            audioWarning = null,
            vocalChannelMode = VocalChannelMode.STEREO,
            activeAudioLabel = "立体声",
            playbackSpeed = safeSpeed,
            positionMs = safeResume
        )
        val metadata = MediaMetadata.Builder()
            .setTitle(title?.takeIf { it.isNotBlank() } ?: file.nameWithoutExtension)
            .setArtist(artist?.takeIf { it.isNotBlank() } ?: "NeonAuraPlay")
            .setIsPlayable(true)
            .build()
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(file))
            .setMediaMetadata(metadata)
            .build()
        KtvDiagnosticsLog.info(
            DiagCategory.PLAYER,
            "加载本地视频: ${file.name} (${file.length() / 1024} KB), resume=${safeResume}ms, speed=${safeSpeed}x"
        )
        exoPlayer.setMediaItem(mediaItem, safeResume)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        notifyQueueCapabilitiesChanged()
    }

    /**
     * Streams a video directly over HTTP/HTTPS (OpenList direct URL, WebDAV Basic Auth, or Jellyfin Video stream).
     */
    fun playVideoStream(
        streamUrl: String,
        displayTitle: String,
        authHeader: String? = null,
        forceReload: Boolean = false,
        resumePositionMs: Long = 0L,
        title: String? = null,
        subtitle: String? = null,
        artworkUrl: String? = null,
        playbackSpeed: Float = 1.0f
    ) {
        if (streamUrl.isBlank()) return
        if (!forceReload &&
            _state.value.loadedStreamUrl == streamUrl &&
            !_state.value.isAudioOnlyStream &&
            exoPlayer.playbackState != Player.STATE_IDLE &&
            exoPlayer.playbackState != Player.STATE_ENDED
        ) {
            if (!exoPlayer.isPlaying) {
                ensureNormalMediaAudioRouting(preferBluetooth = true)
                PlaybackRuntimeHolder.ensureMediaSessionBound(appContext)
                exoPlayer.play()
            }
            return
        }

        audioRecoveryJob?.cancel()
        ensureNormalMediaAudioRouting(preferBluetooth = true)
        PlaybackRuntimeHolder.ensureMediaSessionBound(appContext)
        lastAutoFixedPath = null
        val safeResume = resumePositionMs.coerceAtLeast(0L)
        val safeSpeed = playbackSpeed.coerceIn(0.5f, 2.0f)
        lastStreamDisplayTitle = displayTitle
        lastStreamTitle = title?.takeIf { it.isNotBlank() } ?: displayTitle
        lastStreamArtist = subtitle.orEmpty()
        lastStreamAlbum = ""
        lastStreamArtworkUrl = artworkUrl?.takeIf { it.isNotBlank() }
        lastStreamAuthHeader = authHeader
        lastKnownPositionMs = safeResume
        vocalChannelProcessor.channelMode = VocalChannelMode.STEREO
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()

        exoPlayer.volume = if (_state.value.isDucked) (baseVolume * 0.18f) else baseVolume
        runCatching { exoPlayer.setPlaybackSpeed(safeSpeed) }
        _state.value = _state.value.copy(
            loadedLocalPath = null,
            loadedStreamUrl = streamUrl,
            loadedContentUri = null,
            isAudioOnlyStream = false,
            playbackError = null,
            audioWarning = null,
            vocalChannelMode = VocalChannelMode.STEREO,
            activeAudioLabel = "立体声",
            playbackSpeed = safeSpeed,
            positionMs = safeResume
        )

        val headers = buildMap {
            if (!authHeader.isNullOrBlank()) {
                put("Authorization", authHeader)
                if (authHeader.startsWith("MediaBrowser", ignoreCase = true)) {
                    put("X-Emby-Authorization", authHeader)
                }
            }
        }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(18_000)
            .setReadTimeoutMs(30_000)
            .apply {
                if (headers.isNotEmpty()) setDefaultRequestProperties(headers)
            }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(lastStreamTitle)
            .setArtist(lastStreamArtist.ifBlank { "在线视频" })
            .setIsPlayable(true)
        lastStreamArtworkUrl?.let { art ->
            runCatching { metadataBuilder.setArtworkUri(Uri.parse(art)) }
        }
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(streamUrl))
            .setMediaMetadata(metadataBuilder.build())
            .build()
        val mediaSource = ProgressiveMediaSource.Factory(httpFactory)
            .createMediaSource(mediaItem)

        KtvDiagnosticsLog.info(
            DiagCategory.PLAYER,
            "在线直连播放视频: $displayTitle (resume=${safeResume}ms, speed=${safeSpeed}x)"
        )
        exoPlayer.setMediaSource(mediaSource, safeResume)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        notifyQueueCapabilitiesChanged()
    }

    /**
     * Plays a zero-permission Android SAF content:// local video URI directly with resume & speed.
     */
    fun playContentUri(
        uriString: String,
        displayTitle: String,
        forceReload: Boolean = false,
        resumePositionMs: Long = 0L,
        playbackSpeed: Float = 1.0f
    ) {
        if (uriString.isBlank()) return
        if (!forceReload &&
            _state.value.loadedContentUri == uriString &&
            exoPlayer.playbackState != Player.STATE_IDLE &&
            exoPlayer.playbackState != Player.STATE_ENDED
        ) {
            if (!exoPlayer.isPlaying) {
                ensureNormalMediaAudioRouting(preferBluetooth = true)
                PlaybackRuntimeHolder.ensureMediaSessionBound(appContext)
                exoPlayer.play()
            }
            return
        }

        audioRecoveryJob?.cancel()
        ensureNormalMediaAudioRouting(preferBluetooth = true)
        PlaybackRuntimeHolder.ensureMediaSessionBound(appContext)
        lastAutoFixedPath = null
        val safeResume = resumePositionMs.coerceAtLeast(0L)
        val safeSpeed = playbackSpeed.coerceIn(0.5f, 2.0f)
        lastStreamDisplayTitle = displayTitle
        lastStreamTitle = displayTitle
        lastStreamArtist = "本地视频"
        lastKnownPositionMs = safeResume
        vocalChannelProcessor.channelMode = VocalChannelMode.STEREO
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()

        exoPlayer.volume = if (_state.value.isDucked) (baseVolume * 0.18f) else baseVolume
        runCatching { exoPlayer.setPlaybackSpeed(safeSpeed) }
        _state.value = _state.value.copy(
            loadedLocalPath = null,
            loadedStreamUrl = null,
            loadedContentUri = uriString,
            isAudioOnlyStream = false,
            playbackError = null,
            audioWarning = null,
            vocalChannelMode = VocalChannelMode.STEREO,
            activeAudioLabel = "立体声",
            playbackSpeed = safeSpeed,
            positionMs = safeResume
        )
        val metadata = MediaMetadata.Builder()
            .setTitle(displayTitle)
            .setArtist("本地视频")
            .setIsPlayable(true)
            .build()
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(uriString))
            .setMediaMetadata(metadata)
            .build()
        KtvDiagnosticsLog.info(
            DiagCategory.PLAYER,
            "播放本地 SAF 视频: $displayTitle (resume=${safeResume}ms, speed=${safeSpeed}x)"
        )
        exoPlayer.setMediaItem(mediaItem, safeResume)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        notifyQueueCapabilitiesChanged()
    }

    /**
     * Streams online music directly (e.g. Jellyfin Music Mode) via Media3 ExoPlayer + FFmpeg software audio decoder.
     * Forces pure stereo output so KTV vocal/accompaniment channel isolation never affects Hi-Fi music playback.
     */
    fun playStreamUrl(
        streamUrl: String,
        displayTitle: String,
        authHeader: String? = null,
        forceReload: Boolean = false,
        resumePositionMs: Long = 0L,
        title: String? = null,
        artist: String? = null,
        album: String? = null,
        artworkUrl: String? = null,
        cacheKey: String? = null
    ) {
        if (streamUrl.isBlank()) return
        if (!forceReload &&
            _state.value.loadedStreamUrl == streamUrl &&
            exoPlayer.playbackState != Player.STATE_IDLE &&
            exoPlayer.playbackState != Player.STATE_ENDED
        ) {
            if (!exoPlayer.isPlaying) {
                ensureNormalMediaAudioRouting(preferBluetooth = true)
                PlaybackRuntimeHolder.ensureMediaSessionBound(appContext)
                exoPlayer.play()
            }
            return
        }

        audioRecoveryJob?.cancel()
        ensureNormalMediaAudioRouting(preferBluetooth = true)
        PlaybackRuntimeHolder.ensureMediaSessionBound(appContext)
        lastAutoFixedPath = null
        lastStreamDisplayTitle = displayTitle
        lastStreamTitle = title?.takeIf { it.isNotBlank() } ?: displayTitle
        lastStreamArtist = artist.orEmpty()
        lastStreamAlbum = album.orEmpty()
        lastStreamArtworkUrl = artworkUrl?.takeIf { it.isNotBlank() }
        lastStreamAuthHeader = authHeader
        lastKnownPositionMs = resumePositionMs.coerceAtLeast(0L)
        vocalChannelProcessor.channelMode = VocalChannelMode.STEREO
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .build()

        exoPlayer.volume = if (_state.value.isDucked) (baseVolume * 0.18f) else baseVolume
        _state.value = _state.value.copy(
            loadedLocalPath = null,
            loadedStreamUrl = streamUrl,
            isAudioOnlyStream = true,
            playbackError = null,
            audioWarning = null,
            vocalChannelMode = VocalChannelMode.STEREO,
            activeAudioLabel = "立体声",
            positionMs = resumePositionMs.coerceAtLeast(0L)
        )

        val headers = buildMap {
            if (!authHeader.isNullOrBlank()) {
                put("X-Emby-Authorization", authHeader)
                put("Authorization", authHeader)
            }
        }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)
            .apply {
                if (headers.isNotEmpty()) setDefaultRequestProperties(headers)
            }
        val cleanCacheKey = cacheKey?.trim()?.takeIf { it.isNotEmpty() }
        val dataSourceFactory = if (cleanCacheKey != null) {
            AudioStreamCacheManager.getInstance(appContext).createCacheDataSourceFactory(httpFactory)
        } else {
            httpFactory
        }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(lastStreamTitle)
            .setArtist(lastStreamArtist.ifBlank { "未知歌手" })
            .setAlbumTitle(lastStreamAlbum.ifBlank { null })
            .setIsPlayable(true)
        lastStreamArtworkUrl?.let { art ->
            runCatching { metadataBuilder.setArtworkUri(Uri.parse(art)) }
        }
        val mediaItemBuilder = MediaItem.Builder()
            .setUri(Uri.parse(streamUrl))
            .setMediaMetadata(metadataBuilder.build())
        if (cleanCacheKey != null) {
            mediaItemBuilder.setCustomCacheKey(cleanCacheKey)
        }
        val mediaSource = ProgressiveMediaSource.Factory(dataSourceFactory)
            .createMediaSource(mediaItemBuilder.build())

        KtvDiagnosticsLog.info(
            DiagCategory.PLAYER,
            "播放 Jellyfin 音频${if (cleanCacheKey != null) "(边听边存)" else ""}: $displayTitle (sysVol=${getSystemMusicVolumePercent()}%, 输出=${describeActiveOutputs()})"
        )
        exoPlayer.setMediaSource(mediaSource, resumePositionMs.coerceAtLeast(0L))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        notifyQueueCapabilitiesChanged()
    }

    fun stopAndClear() {
        stopPositionTicker()
        btRouteJob?.cancel()
        audioRecoveryJob?.cancel()
        lastKnownPositionMs = 0L
        audioRouteRetryCount = 0
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        vocalChannelProcessor.channelMode = VocalChannelMode.STEREO
        _state.value = _state.value.copy(
            loadedLocalPath = null,
            loadedStreamUrl = null,
            loadedContentUri = null,
            isAudioOnlyStream = false,
            isPlaying = false,
            playbackState = Player.STATE_IDLE,
            positionMs = 0L,
            durationMs = 0L,
            vocalChannelMode = VocalChannelMode.STEREO,
            audioTracks = emptyList(),
            subtitleTracks = emptyList(),
            activeAudioLabel = "立体声",
            audioWarning = null,
            playbackError = null
        )
    }

    /**
     * Displays a previously saved paused position/duration for a restored library queue
     * without loading or auto-playing ExoPlayer until the user manually taps Play.
     */
    fun setPausedSnapshotPosition(positionMs: Long, durationMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        val safeDur = durationMs.coerceAtLeast(safePos)
        lastKnownPositionMs = safePos
        _state.value = _state.value.copy(
            isPlaying = false,
            positionMs = safePos,
            durationMs = safeDur,
            playbackError = null
        )
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            play()
        }
    }

    fun pause() {
        exoPlayer.pause()
    }

    fun play() {
        ensureNormalMediaAudioRouting(preferBluetooth = true)
        PlaybackRuntimeHolder.ensureMediaSessionBound(appContext)
        if (exoPlayer.playbackState == Player.STATE_ENDED) {
            exoPlayer.seekTo(0L)
        } else if (exoPlayer.playbackState == Player.STATE_IDLE || _state.value.playbackError != null) {
            val resumePos = exoPlayer.currentPosition
                .coerceAtLeast(_state.value.positionMs)
                .coerceAtLeast(lastKnownPositionMs)
            reloadCurrentMediaAt(resumePos, autoPlay = true)
            return
        }
        exoPlayer.playWhenReady = true
        exoPlayer.play()
    }

    fun replay() {
        ensureNormalMediaAudioRouting(preferBluetooth = true)
        lastKnownPositionMs = 0L
        KtvDiagnosticsLog.info(DiagCategory.PLAYER, "执行重播/重唱 (state=${playbackStateName(exoPlayer.playbackState)})")
        if (exoPlayer.mediaItemCount == 0 || exoPlayer.playbackState == Player.STATE_IDLE || _state.value.playbackError != null) {
            reloadCurrentMediaAt(0L, autoPlay = true)
            return
        }
        exoPlayer.seekTo(0L)
        exoPlayer.playWhenReady = true
        exoPlayer.play()
        _state.value = _state.value.copy(positionMs = 0L, playbackError = null)
    }

    fun toggleRepeatOne(): Boolean {
        val next = !_state.value.isRepeatOne
        setRepeatOne(next)
        return next
    }

    fun setRepeatOne(enabled: Boolean) {
        exoPlayer.repeatMode = if (enabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        _state.value = _state.value.copy(isRepeatOne = enabled)
        KtvDiagnosticsLog.info(DiagCategory.PLAYER, "单曲循环模式: ${if (enabled) "开启" else "关闭"}")
    }

    fun cycleVideoResizeMode(): VideoResizeMode {
        val all = VideoResizeMode.entries
        val next = all[(all.indexOf(_state.value.videoResizeMode) + 1) % all.size]
        setVideoResizeMode(next)
        return next
    }

    fun setVideoResizeMode(mode: VideoResizeMode) {
        _state.value = _state.value.copy(videoResizeMode = mode)
        KtvDiagnosticsLog.info(DiagCategory.UI, "视频画面缩放模式切换为: ${mode.label}")
    }

    fun seekTo(positionMs: Long) {
        val maxDur = exoPlayer.duration.coerceAtLeast(0L)
        val clamped = if (maxDur > 0L) positionMs.coerceIn(0L, maxDur) else positionMs.coerceAtLeast(0L)
        exoPlayer.seekTo(clamped)
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun setVolume(volume: Float) {
        baseVolume = volume.coerceIn(0f, 1f)
        exoPlayer.volume = if (_state.value.isDucked) (baseVolume * 0.18f) else baseVolume
        _state.value = _state.value.copy(volume = baseVolume)
        KtvDiagnosticsLog.info(DiagCategory.AUDIO, "调整播放器音量: ${(baseVolume * 100).toInt()}% (系统媒体音量=${getSystemMusicVolumePercent()}%)")
    }

    fun adjustVolume(delta: Float) {
        setVolume(baseVolume + delta)
    }

    fun setAudioDucking(ducked: Boolean) {
        exoPlayer.volume = if (ducked) (baseVolume * 0.18f) else baseVolume
        _state.value = _state.value.copy(isDucked = ducked)
        KtvDiagnosticsLog.info(DiagCategory.AUDIO, "音频闪避 Ducking=${ducked}, 当前实际音量=${exoPlayer.volume}")
    }

    fun restoreNormalAudioModeAndUnmute(): String {
        ensureNormalMediaAudioRouting()
        setAudioDucking(false)
        setVolume(1.0f)
        runCatching {
            audioManager?.let { am ->
                val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                if (cur == 0 && max > 0) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, (max * 0.7f).toInt().coerceAtLeast(1), 0)
                }
            }
        }
        val msg = "已恢复正常媒体音频通道与 100% 播放器音量（系统媒体音量 ${getSystemMusicVolumePercent()}%）"
        KtvDiagnosticsLog.info(DiagCategory.AUDIO, msg)
        return msg
    }

    fun selectAudioTrack(option: AudioTrackOption): Boolean {
        if (!option.isSupported) {
            KtvDiagnosticsLog.warn(
                DiagCategory.AUDIO,
                "拒绝切换到不支持的音轨 ${option.label} (mime=${option.mimeType})，避免播放器暂停"
            )
            return false
        }
        val group = lastTracks.groups.getOrNull(option.groupIndex) ?: return false
        val wasPlaying = exoPlayer.playWhenReady || exoPlayer.isPlaying

        // Reset channel mode to STEREO when switching physical audio track
        vocalChannelProcessor.channelMode = VocalChannelMode.STEREO
        val override = TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex))
        val params = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .addOverride(override)
            .build()
        exoPlayer.trackSelectionParameters = params

        // Explicitly preserve uninterrupted playback across renderer reconfiguration
        if (wasPlaying) {
            exoPlayer.playWhenReady = true
            exoPlayer.play()
            mainScope.launch {
                delay(120L)
                if (wasPlaying && !exoPlayer.isPlaying && exoPlayer.playbackState != Player.STATE_ENDED && _state.value.playbackError == null) {
                    exoPlayer.playWhenReady = true
                    exoPlayer.play()
                }
            }
        }

        _state.value = _state.value.copy(
            vocalChannelMode = VocalChannelMode.STEREO,
            activeAudioLabel = option.label
        )
        KtvDiagnosticsLog.info(
            DiagCategory.AUDIO,
            "音轨切换成功 → ${option.label} (mime=${option.mimeType}, 保持播放=$wasPlaying)"
        )
        return true
    }

    fun selectSubtitleTrack(option: SubtitleTrackOption?): String {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        if (option == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            exoPlayer.trackSelectionParameters = builder.build()
            KtvDiagnosticsLog.info(DiagCategory.UI, "已关闭视频内嵌字幕轨")
            return "已关闭内嵌字幕"
        }
        val group = lastTracks.groups.getOrNull(option.groupIndex) ?: return "未找到目标字幕轨"
        builder
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex)))
        exoPlayer.trackSelectionParameters = builder.build()
        KtvDiagnosticsLog.info(DiagCategory.UI, "已切换内嵌字幕轨 → ${option.label}")
        return "已切换字幕：${option.label}"
    }

    fun setVocalChannelMode(mode: VocalChannelMode): String {
        vocalChannelProcessor.channelMode = mode
        val selectedTrack = _state.value.audioTracks.firstOrNull { it.isSelected }
        val newLabel = computeActiveAudioLabel(selectedTrack, _state.value.audioTracks.size, mode)
        _state.value = _state.value.copy(
            vocalChannelMode = mode,
            activeAudioLabel = newLabel
        )
        KtvDiagnosticsLog.info(DiagCategory.AUDIO, "零暂停声道切换 → ${mode.label}")
        return "已切换声道：${mode.label}"
    }

    fun setPlaybackSpeed(speed: Float): Float {
        val safe = speed.coerceIn(0.5f, 2.0f)
        runCatching {
            exoPlayer.setPlaybackSpeed(safe)
        }.onFailure { err ->
            KtvDiagnosticsLog.warn(DiagCategory.AUDIO, "设置倍速失败(${safe}x)：${err.message}")
        }
        _state.value = _state.value.copy(playbackSpeed = safe)
        KtvDiagnosticsLog.info(DiagCategory.AUDIO, "播放倍速已调整为 ${safe}x")
        return safe
    }

    /**
     * Cycles audio tracks (原唱 <-> 伴奏) for multi-track KTV MVs WITHOUT pausing,
     * OR seamlessly switches stereo Left/Right channel routing for single-track KTV MVs!
     */
    fun toggleVocalAccompaniment(): String {
        val supportedTracks = _state.value.audioTracks.filter { it.isSupported }
        if (supportedTracks.size >= 2) {
            val currentIdx = supportedTracks.indexOfFirst { it.isSelected }.coerceAtLeast(0)
            val nextTrack = supportedTracks[(currentIdx + 1) % supportedTracks.size]
            selectAudioTrack(nextTrack)
            return "已无缝切换至 ${nextTrack.label}"
        }
        // Single-track (or stereo split) KTV MV: switch Left / Right / Stereo in real time without pausing!
        val allModes = VocalChannelMode.entries
        val nextMode = allModes[(allModes.indexOf(_state.value.vocalChannelMode) + 1) % allModes.size]
        return setVocalChannelMode(nextMode)
    }

    fun buildDiagnosticsReport(): String {
        val st = _state.value
        val file = st.loadedLocalPath?.let { File(it) }
        val sysVol = getSystemMusicVolumePercent()
        val sysMode = when (audioManager?.mode) {
            AudioManager.MODE_NORMAL -> "MODE_NORMAL"
            AudioManager.MODE_IN_COMMUNICATION -> "MODE_IN_COMMUNICATION(警告:可能压低媒体音量)"
            AudioManager.MODE_IN_CALL -> "MODE_IN_CALL"
            AudioManager.MODE_RINGTONE -> "MODE_RINGTONE"
            else -> "UNKNOWN(${audioManager?.mode})"
        }
        val tracksDesc = if (st.audioTracks.isEmpty()) {
            "无检测到音轨"
        } else {
            st.audioTracks.joinToString(" | ") {
                "${it.label}(mime=${it.mimeType},ch=${it.channelCount},sr=${it.sampleRate},supported=${it.isSupported},selected=${it.isSelected})"
            }
        }
        val videoTracksDesc = lastTracks.groups
            .filter { it.type == C.TRACK_TYPE_VIDEO }
            .flatMap { g ->
                (0 until g.length).map { i ->
                    val f = g.getTrackFormat(i)
                    "${f.sampleMimeType} ${f.width}x${f.height} ok=${g.isTrackSupported(i)} sel=${g.isTrackSelected(i)}"
                }
            }.joinToString(" | ").ifBlank { "无视频轨信息" }

        val ffmpegOk = runCatching { FfmpegLibrary.isAvailable() }.getOrDefault(false)
        val ffmpegVer = if (ffmpegOk) runCatching { FfmpegLibrary.getVersion() }.getOrNull().orEmpty() else "未加载"

        val mediaSourceDesc = when {
            !st.loadedStreamUrl.isNullOrBlank() -> "在线音频流 (${st.loadedStreamUrl.take(72)}...)"
            file != null -> "本地文件 ${file.name} (存在=${file.exists()}, 大小=${file.length() / 1024}KB)"
            else -> "未加载"
        }

        return """
[音视频实时诊断报告]
- FFmpeg 音频软解引擎: 可用=$ffmpegOk (版本=$ffmpegVer), 当前激活音频解码器=$activeAudioDecoderName
- 播放源: $mediaSourceDesc (纯音频流=${st.isAudioOnlyStream})
- 播放器状态: ${playbackStateName(exoPlayer.playbackState)}, isPlaying=${exoPlayer.isPlaying}, playWhenReady=${exoPlayer.playWhenReady}
- 进度/时长: ${st.positionMs}ms / ${st.durationMs}ms, 单曲循环=${st.isRepeatOne}, 画面缩放=${st.videoResizeMode.label}
- 系统媒体音量: $sysVol%, AudioManager.mode=$sysMode
- 音频输出设备: ${describeActiveOutputs()}
- ExoPlayer音量: ${(exoPlayer.volume * 100).toInt()}% (base=${(baseVolume * 100).toInt()}%, ducked=${st.isDucked})
- 声道模式: ${st.vocalChannelMode.label}, 显示标签=${st.activeAudioLabel}
- 音频轨列表: $tracksDesc
- 视频轨列表: $videoTracksDesc
- 音频告警: ${st.audioWarning ?: "无"}
- 播放错误: ${st.playbackError ?: "无"}
        """.trimIndent()
    }

    private fun hasLoadedMedia(): Boolean =
        !_state.value.loadedLocalPath.isNullOrBlank() ||
            !_state.value.loadedStreamUrl.isNullOrBlank() ||
            !_state.value.loadedContentUri.isNullOrBlank()

    private fun scheduleMediaRouteRecovery(resumePosMs: Long, autoPlay: Boolean) {
        audioRecoveryJob?.cancel()
        audioRecoveryJob = mainScope.launch {
            delay(600L)
            ensureNormalMediaAudioRouting(preferBluetooth = true)
            reloadCurrentMediaAt(resumePosMs, autoPlay)
        }
    }

    private fun reloadCurrentMediaAt(resumePosMs: Long, autoPlay: Boolean) {
        val path = _state.value.loadedLocalPath
        val stream = _state.value.loadedStreamUrl
        val contentUri = _state.value.loadedContentUri
        val safePos = resumePosMs.coerceAtLeast(0L)
        val curSpeed = _state.value.playbackSpeed
        if (!path.isNullOrBlank()) {
            playLocalFile(path, forceReload = true, resumePositionMs = safePos, playbackSpeed = curSpeed)
            exoPlayer.playWhenReady = autoPlay
        } else if (!contentUri.isNullOrBlank()) {
            playContentUri(contentUri, lastStreamDisplayTitle, forceReload = true, resumePositionMs = safePos, playbackSpeed = curSpeed)
            exoPlayer.playWhenReady = autoPlay
        } else if (!stream.isNullOrBlank()) {
            if (_state.value.isAudioOnlyStream) {
                playStreamUrl(
                    streamUrl = stream,
                    displayTitle = lastStreamDisplayTitle,
                    authHeader = lastStreamAuthHeader,
                    forceReload = true,
                    resumePositionMs = safePos,
                    title = lastStreamTitle,
                    artist = lastStreamArtist,
                    album = lastStreamAlbum,
                    artworkUrl = lastStreamArtworkUrl
                )
            } else {
                playVideoStream(
                    streamUrl = stream,
                    displayTitle = lastStreamDisplayTitle,
                    authHeader = lastStreamAuthHeader,
                    forceReload = true,
                    resumePositionMs = safePos,
                    title = lastStreamTitle,
                    subtitle = lastStreamArtist,
                    artworkUrl = lastStreamArtworkUrl,
                    playbackSpeed = curSpeed
                )
            }
            exoPlayer.playWhenReady = autoPlay
        }
    }

    private fun isBluetoothMediaOutput(device: AudioDeviceInfo): Boolean {
        if (!device.isSink) return false
        if (device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                device.type == AudioDeviceInfo.TYPE_BLE_BROADCAST
            ) return true
        }
        return false
    }

    private fun isWiredOrUsbHeadsetOutput(device: AudioDeviceInfo): Boolean {
        if (!device.isSink) return false
        if (device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
        ) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            (device.type == AudioDeviceInfo.TYPE_USB_HEADSET || device.type == AudioDeviceInfo.TYPE_USB_DEVICE)
        ) return true
        return false
    }

    private fun findActiveBluetoothMediaDevice(): AudioDeviceInfo? {
        val outputs = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: return null
        val btDevices = outputs.filter { isBluetoothMediaOutput(it) }
        return btDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
            ?: btDevices.firstOrNull()
    }

    private fun describeAudioDevice(device: AudioDeviceInfo): String {
        val typeName = when (device.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "BT_A2DP"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "BT_SCO"
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "SPEAKER"
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "WIRED_HEADSET"
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "WIRED_HEADPHONES"
            else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && device.type == AudioDeviceInfo.TYPE_BLE_HEADSET) {
                "BLE_HEADSET"
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER) {
                "BLE_SPEAKER"
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && device.type == AudioDeviceInfo.TYPE_USB_HEADSET) {
                "USB_HEADSET"
            } else {
                "TYPE_${device.type}"
            }
        }
        val name = device.productName?.toString()?.trim().orEmpty()
        return if (name.isNotEmpty()) "$name[$typeName]" else typeName
    }

    private fun describeActiveOutputs(): String {
        val outputs = runCatching { audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()
            ?: return "未知"
        val relevant = outputs.filter {
            isBluetoothMediaOutput(it) || isWiredOrUsbHeadsetOutput(it) || it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        }
        return relevant.joinToString(", ") { describeAudioDevice(it) }.ifBlank { "默认扬声器" }
    }

    private fun computeActiveAudioLabel(
        selectedTrack: AudioTrackOption?,
        totalAudioTracks: Int,
        channelMode: VocalChannelMode
    ): String {
        return when {
            channelMode != VocalChannelMode.STEREO -> channelMode.label
            totalAudioTracks >= 2 && selectedTrack != null -> selectedTrack.label
            else -> "立体声"
        }
    }

    @Suppress("DEPRECATION")
    private fun ensureNormalMediaAudioRouting(
        preferBluetooth: Boolean = true,
        explicitBtDevice: AudioDeviceInfo? = null
    ) {
        runCatching {
            val am = audioManager ?: return
            if (am.mode != AudioManager.MODE_NORMAL) {
                am.mode = AudioManager.MODE_NORMAL
                KtvDiagnosticsLog.info(DiagCategory.AUDIO, "已将 AudioManager 从非媒体模式恢复为 MODE_NORMAL")
            }
            if (am.isBluetoothScoOn) {
                am.stopBluetoothSco()
                am.isBluetoothScoOn = false
                KtvDiagnosticsLog.info(DiagCategory.AUDIO, "已关闭 Bluetooth SCO，恢复高质量蓝牙媒体通道")
            }
            if (am.isSpeakerphoneOn) {
                am.isSpeakerphoneOn = false
                KtvDiagnosticsLog.info(DiagCategory.AUDIO, "已取消强制扬声器外放，允许走蓝牙/耳机输出")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            }
            if (preferBluetooth) {
                val hasWired = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { isWiredOrUsbHeadsetOutput(it) }
                val targetBt = if (hasWired) null else (explicitBtDevice ?: findActiveBluetoothMediaDevice())
                exoPlayer.setPreferredAudioDevice(targetBt)
                if (targetBt != null) {
                    KtvDiagnosticsLog.info(
                        DiagCategory.AUDIO,
                        "已指定优先蓝牙媒体输出: ${describeAudioDevice(targetBt)}"
                    )
                }
            } else {
                exoPlayer.setPreferredAudioDevice(null)
            }
        }
    }

    private fun getSystemMusicVolumePercent(): Int {
        return runCatching {
            val am = audioManager ?: return -1
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            (cur * 100) / max
        }.getOrDefault(-1)
    }

    private fun playbackStateName(state: Int): String = when (state) {
        Player.STATE_IDLE -> "IDLE"
        Player.STATE_BUFFERING -> "BUFFERING"
        Player.STATE_READY -> "READY"
        Player.STATE_ENDED -> "ENDED"
        else -> "STATE_$state"
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = mainScope.launch {
            while (isActive) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (pos > 0L) lastKnownPositionMs = pos
                _state.value = _state.value.copy(
                    positionMs = pos,
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                )
                delay(120L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
    }

    fun release() {
        stopPositionTicker()
        btRouteJob?.cancel()
        audioRecoveryJob?.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        mainScope.cancel()
        runCatching { audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback) }
        exoPlayer.removeListener(listener)
        exoPlayer.removeAnalyticsListener(analyticsListener)
        exoPlayer.release()
    }
}
