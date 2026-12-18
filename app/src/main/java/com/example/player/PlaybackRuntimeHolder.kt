package com.example.player

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

/**
 * Process-scoped holder bridging [KtvPlayerController] (shared ExoPlayer) and [MusicPlaybackService]
 * (Media3 MediaSessionService). Ensures seamless background keep-alive and zero duplicate audio players
 * across Activity/ViewModel recreation.
 */
@OptIn(UnstableApi::class)
object PlaybackRuntimeHolder {

    @Volatile
    private var controllerInstance: KtvPlayerController? = null

    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun getOrCreateController(context: Context): KtvPlayerController {
        return controllerInstance ?: synchronized(this) {
            controllerInstance ?: KtvPlayerController(context.applicationContext).also {
                controllerInstance = it
            }
        }
    }

    /**
     * Connects a lightweight MediaController to [MusicPlaybackService] so Android binds and starts
     * the mediaPlayback foreground service automatically whenever playback begins.
     */
    fun ensureMediaSessionBound(context: Context) {
        val appCtx = context.applicationContext
        val connectAction = Runnable {
            if (mediaControllerFuture != null) return@Runnable
            runCatching {
                val token = SessionToken(appCtx, ComponentName(appCtx, MusicPlaybackService::class.java))
                val future = MediaController.Builder(appCtx, token).buildAsync()
                mediaControllerFuture = future
                future.addListener(
                    {
                        runCatching {
                            future.get()
                            KtvDiagnosticsLog.info(
                                DiagCategory.PLAYER,
                                "系统媒体播放服务已接入 (MediaSessionService + 前台保活已就绪)"
                            )
                        }.onFailure { err ->
                            mediaControllerFuture = null
                            KtvDiagnosticsLog.warn(
                                DiagCategory.PLAYER,
                                "系统媒体会话连接未就绪（将在下次播放时重试）：${err.message}"
                            )
                        }
                    },
                    MoreExecutors.directExecutor()
                )
            }.onFailure { err ->
                mediaControllerFuture = null
                KtvDiagnosticsLog.warn(DiagCategory.PLAYER, "启动系统媒体会话跳过：${err.message}")
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            connectAction.run()
        } else {
            mainHandler.post(connectAction)
        }
    }

    fun releaseSessionConnectionIfIdle() {
        val ctrl = controllerInstance ?: return
        if (!ctrl.exoPlayer.isPlaying && !ctrl.exoPlayer.playWhenReady) {
            mediaControllerFuture?.let { future ->
                runCatching { MediaController.releaseFuture(future) }
            }
            mediaControllerFuture = null
        }
    }
}
