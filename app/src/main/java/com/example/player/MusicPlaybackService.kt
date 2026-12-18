package com.example.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.R
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Android System Media Playback & Background Keep-Alive Service.
 * - Exposes a Media3 [MediaSession] to Android System Media Controls (Notification Shade, Lock Screen,
 *   Quick Settings, Bluetooth AVRCP headset buttons, Android Auto / Wear).
 * - Runs as a `foregroundServiceType="mediaPlayback"` service automatically managed by Media3 so audio
 *   streams survive backgrounding and screen-off without getting killed by the OS.
 */
@OptIn(UnstableApi::class)
class MusicPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var forwardingPlayer: SessionForwardingPlayer? = null

    override fun onCreate() {
        super.onCreate()
        val controller = PlaybackRuntimeHolder.getOrCreateController(this)
        val wrapped = SessionForwardingPlayer(controller)
        forwardingPlayer = wrapped
        controller.onSessionCommandsInvalidated = {
            wrapped.notifyAvailableCommandsChanged()
        }

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(NOTIFICATION_CHANNEL_ID)
            .setChannelName(R.string.media_notification_channel_name)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_music_notification)
            }
        setMediaNotificationProvider(notificationProvider)

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_MUSIC_STAGE, true)
        }
        val sessionActivityPi = PendingIntent.getActivity(
            this,
            1001,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, wrapped)
            .setId(SESSION_ID)
            .setSessionActivity(sessionActivityPi)
            .build()

        KtvDiagnosticsLog.info(
            DiagCategory.PLAYER,
            "MusicPlaybackService 已启动：系统媒体控制中心与后台保活服务已激活"
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
        // If actively playing music, keep the foreground service alive in background!
    }

    override fun onDestroy() {
        val controller = PlaybackRuntimeHolder.getOrCreateController(this)
        controller.onSessionCommandsInvalidated = null
        mediaSession?.run {
            release()
        }
        mediaSession = null
        forwardingPlayer = null
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_CHANNEL_ID = "neonktv_music_playback"
        const val SESSION_ID = "neonktv_media_session"
        const val EXTRA_OPEN_MUSIC_STAGE = "extra_open_music_stage"
    }
}

/**
 * Bridges Media3 system transport commands (Prev / Next from Lock Screen, Notification, Bluetooth headset)
 * into our ViewModel-managed Jellyfin / KTV queue while forwarding playback state & seek directly to ExoPlayer.
 */
@OptIn(UnstableApi::class)
internal class SessionForwardingPlayer(
    private val controller: KtvPlayerController
) : ForwardingPlayer(controller.exoPlayer) {

    private val observedListeners = CopyOnWriteArraySet<Player.Listener>()

    override fun addListener(listener: Player.Listener) {
        observedListeners.add(listener)
        super.addListener(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        observedListeners.remove(listener)
        super.removeListener(listener)
    }

    fun notifyAvailableCommandsChanged() {
        val cmds = availableCommands
        observedListeners.forEach { listener ->
            runCatching { listener.onAvailableCommandsChanged(cmds) }
        }
    }

    override fun getAvailableCommands(): Player.Commands {
        val builder = super.getAvailableCommands().buildUpon()
        if (controller.canSystemSkipNext()) {
            builder.add(COMMAND_SEEK_TO_NEXT)
            builder.add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
        }
        if (controller.canSystemSkipPrevious()) {
            builder.add(COMMAND_SEEK_TO_PREVIOUS)
            builder.add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
        }
        return builder.build()
    }

    override fun isCommandAvailable(command: Int): Boolean {
        return when (command) {
            COMMAND_SEEK_TO_NEXT, COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ->
                controller.canSystemSkipNext() || super.isCommandAvailable(command)
            COMMAND_SEEK_TO_PREVIOUS, COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ->
                controller.canSystemSkipPrevious() || super.isCommandAvailable(command)
            else -> super.isCommandAvailable(command)
        }
    }

    override fun hasNextMediaItem(): Boolean =
        controller.canSystemSkipNext() || super.hasNextMediaItem()

    override fun hasPreviousMediaItem(): Boolean =
        controller.canSystemSkipPrevious() || super.hasPreviousMediaItem()

    override fun seekToNext() {
        val handler = controller.onSystemSkipNext
        if (handler != null) {
            KtvDiagnosticsLog.info(DiagCategory.PLAYER, "响应系统媒体控制：切到下一首")
            handler.invoke()
        } else {
            super.seekToNext()
        }
    }

    override fun seekToNextMediaItem() = seekToNext()

    override fun seekToPrevious() {
        val handler = controller.onSystemSkipPrevious
        if (handler != null) {
            KtvDiagnosticsLog.info(DiagCategory.PLAYER, "响应系统媒体控制：切到上一首")
            handler.invoke()
        } else {
            super.seekToPrevious()
        }
    }

    override fun seekToPreviousMediaItem() = seekToPrevious()
}
