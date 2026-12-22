package com.example.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TrackSourcePreviewState(
    val activeCandidateKey: String? = null,
    val isBuffering: Boolean = false,
    val isPlaying: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Lightweight, isolated ExoPlayer used exclusively for auditioning replacement audio candidates
 * inside the "换源" bottom sheet without disturbing the main playback queue, position, or lyrics.
 * Lazily created on first audition and immediately released when stopped or when the sheet closes.
 */
@OptIn(UnstableApi::class)
class TrackSourcePreviewPlayer(
    private val appContext: Context
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var exoPlayer: ExoPlayer? = null

    private val _state = MutableStateFlow(TrackSourcePreviewState())
    val state: StateFlow<TrackSourcePreviewState> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val cur = _state.value
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _state.value = cur.copy(isBuffering = true, errorMessage = null)
                }
                Player.STATE_READY -> {
                    _state.value = cur.copy(
                        isBuffering = false,
                        isPlaying = exoPlayer?.isPlaying == true,
                        errorMessage = null
                    )
                }
                Player.STATE_ENDED, Player.STATE_IDLE -> {
                    _state.value = TrackSourcePreviewState()
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val cur = _state.value
            if (cur.activeCandidateKey != null) {
                _state.value = cur.copy(isPlaying = isPlaying, isBuffering = if (isPlaying) false else cur.isBuffering)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.value = TrackSourcePreviewState(
                activeCandidateKey = null,
                isBuffering = false,
                isPlaying = false,
                errorMessage = "试听流加载失败，可直接尝试其他候选源"
            )
            releasePlayerOnMain()
        }
    }

    fun togglePreview(
        candidateKey: String,
        streamUrl: String,
        authHeader: String? = null
    ) {
        runOnMain {
            if (_state.value.activeCandidateKey == candidateKey && exoPlayer != null) {
                releasePlayerOnMain()
                _state.value = TrackSourcePreviewState()
                return@runOnMain
            }
            releasePlayerOnMain()

            val headers = buildMap {
                authHeader?.trim()?.takeIf { it.isNotEmpty() }?.let { put("Authorization", it) }
            }
            val httpFactory = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(10_000)
                .setReadTimeoutMs(15_000)
                .apply {
                    if (headers.isNotEmpty()) setDefaultRequestProperties(headers)
                }

            val player = ExoPlayer.Builder(appContext)
                .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
                .build().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(C.USAGE_MEDIA)
                            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                            .build(),
                        false
                    )
                    addListener(listener)
                    setMediaItem(MediaItem.fromUri(Uri.parse(streamUrl)))
                    prepare()
                    playWhenReady = true
                }
            exoPlayer = player
            _state.value = TrackSourcePreviewState(
                activeCandidateKey = candidateKey,
                isBuffering = true,
                isPlaying = false,
                errorMessage = null
            )
        }
    }

    fun stopAndRelease() {
        runOnMain {
            releasePlayerOnMain()
            _state.value = TrackSourcePreviewState()
        }
    }

    private fun releasePlayerOnMain() {
        val player = exoPlayer ?: return
        exoPlayer = null
        runCatching {
            player.removeListener(listener)
            player.stop()
            player.release()
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
