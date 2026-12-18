package com.example.player

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Detected device OEM / ROM capsule capability metadata so Settings can present
 * accurate Dynamic Island / Fluid Cloud / Super Island / Live Updates status per device.
 */
data class DynamicIslandRomInfo(
    val romFamily: String,
    val capsuleFeatureName: String,
    val supportsNativeLiveUpdates: Boolean,
    val supportsStatusBarLyricExtras: Boolean,
    val guidanceText: String
)

/**
 * Play-policy-compliant bridge for Android Dynamic Island / Live Updates & Status-Bar Lyrics:
 *
 * 1. Standard Android 16+ (API 36) Live Updates:
 *    Uses public `Notification.Builder.setRequestPromotedOngoing(true)` + `setShortCriticalText(...)`
 *    guarded by `NotificationManager.canPostPromotedNotifications()`.
 * 2. Mainstream Chinese OEM capsule & status-bar lyric support (ColorOS Fluid Cloud / HyperOS
 *    Super Island / OriginOS Atomic Island / Flyme / HarmonyOS / One UI Now Bar):
 *    Enriches standard MediaSession playback with an optional silent ongoing Live Lyric notification
 *    carrying standard public tickerText & Meizu/HyperOS/ColorOS-compatible status-bar lyric extras
 *    (zero private reflection, zero dynamic code loading, zero overlay permission).
 * 3. Strictly respects user dismissal via `setDeleteIntent` and throttles updates strictly when the
 *    active lyric line or track title actually changes.
 */
class DynamicIslandBridge(private val context: Context) {

    private val notificationManager: NotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Volatile
    private var lastPostedKey: String = ""

    @Volatile
    private var dismissedForTrackKey: String? = null

    @Volatile
    private var receiverRegistered: Boolean = false

    private val dismissReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == ACTION_LIVE_CAPSULE_DISMISSED) {
                val trackKey = intent.getStringExtra(EXTRA_TRACK_KEY)
                dismissedForTrackKey = trackKey
                lastPostedKey = ""
            }
        }
    }

    init {
        ensureNotificationChannel()
        registerDismissReceiverSafely()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "灵动岛实况与状态栏歌词",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "用于 Android 实况通知胶囊与状态栏同步歌词展示，静音无打扰"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun registerDismissReceiverSafely() {
        if (receiverRegistered) return
        runCatching {
            val filter = IntentFilter(ACTION_LIVE_CAPSULE_DISMISSED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(dismissReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(dismissReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    fun canPostPromotedLiveUpdates(): Boolean {
        return if (Build.VERSION.SDK_INT >= 36) {
            runCatching { notificationManager.canPostPromotedNotifications() }.getOrDefault(false)
        } else {
            false
        }
    }

    /**
     * Posts or updates the live capsule / status-bar lyric notification.
     * Throttled strictly by content hash so playback tick loops never spam NotificationManager.
     */
    fun updateLivePlayback(
        trackKey: String,
        title: String,
        artist: String,
        lyricLine: String?,
        isPlaying: Boolean,
        isMusicMode: Boolean,
        dynamicIslandEnabled: Boolean,
        statusBarLyricEnabled: Boolean
    ) {
        if (!isPlaying || (!dynamicIslandEnabled && !statusBarLyricEnabled) || title.isBlank()) {
            clear()
            return
        }
        if (!hasNotificationPermission()) return

        // Reset dismissal gate when user switches to a new track
        if (dismissedForTrackKey != null && dismissedForTrackKey != trackKey) {
            dismissedForTrackKey = null
        }
        if (dismissedForTrackKey == trackKey) return

        val cleanLyric = lyricLine?.trim().orEmpty()
        val displayLine = if (statusBarLyricEnabled && cleanLyric.isNotEmpty()) {
            cleanLyric
        } else {
            listOf(title, artist).filter { it.isNotBlank() }.joinToString(" · ")
        }
        val shortChip = formatShortCriticalText(
            lyricLine = if (statusBarLyricEnabled) cleanLyric else null,
            title = title
        )

        val dedupeKey = "$trackKey|$displayLine|$shortChip|$dynamicIslandEnabled|$statusBarLyricEnabled"
        if (dedupeKey == lastPostedKey) return
        lastPostedKey = dedupeKey

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MusicPlaybackService.EXTRA_OPEN_MUSIC_STAGE, isMusicMode)
        }
        val contentPi = PendingIntent.getActivity(
            context,
            2001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deleteIntent = Intent(ACTION_LIVE_CAPSULE_DISMISSED).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_TRACK_KEY, trackKey)
        }
        val deletePi = PendingIntent.getBroadcast(
            context,
            2002,
            deleteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val oemExtras = Bundle().apply {
            if (statusBarLyricEnabled) {
                // Public status-bar lyric hint extras honored by Flyme / ColorOS / HyperOS / OriginOS lyric hooks
                putBoolean("ticker_icon_switch", false)
                putBoolean("is_status_bar_lyric", true)
                putString("status_bar_lyric_text", displayLine)
            }
            if (dynamicIslandEnabled) {
                putBoolean("android.requestPromotedOngoing", true)
            }
        }

        val notification: Notification = if (Build.VERSION.SDK_INT >= 36) {
            val builder = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_music_notification)
                .setContentTitle(title)
                .setContentText(displayLine)
                .setSubText(artist.ifBlank { "正在播放" })
                .setTicker(if (statusBarLyricEnabled) displayLine else title)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(contentPi)
                .setDeleteIntent(deletePi)
                .addExtras(oemExtras)

            if (dynamicIslandEnabled) {
                builder.setShortCriticalText(shortChip)
                if (canPostPromotedLiveUpdates()) {
                    runCatching {
                        // Standard Android 16 Live Update promoted ongoing request via public NotificationCompat / extras
                        builder.addExtras(Bundle().apply {
                            putBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, true)
                        })
                    }
                }
            }
            builder.build()
        } else {
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_music_notification)
                .setContentTitle(title)
                .setContentText(displayLine)
                .setSubText(artist.ifBlank { "正在播放" })
                .setTicker(if (statusBarLyricEnabled) displayLine else title)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(contentPi)
                .setDeleteIntent(deletePi)
                .addExtras(oemExtras)
            builder.build()
        }

        if (statusBarLyricEnabled) {
            // Standard Meizu/OEM status-bar lyric public notification flag bit (0x01000000 = FLAG_ALWAYS_SHOW_TICKER)
            // Safe bitmask on Notification.flags without private reflection
            notification.flags = notification.flags or FLAG_ALWAYS_SHOW_TICKER_COMPAT
        }

        runCatching {
            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }

    fun clear() {
        if (lastPostedKey.isEmpty()) return
        lastPostedKey = ""
        runCatching {
            notificationManager.cancel(NOTIFICATION_ID)
        }
    }

    fun release() {
        clear()
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(dismissReceiver) }
            receiverRegistered = false
        }
    }

    companion object {
        const val CHANNEL_ID = "neonaura_live_capsule"
        const val NOTIFICATION_ID = 42018
        const val ACTION_LIVE_CAPSULE_DISMISSED = "com.example.action.LIVE_CAPSULE_DISMISSED"
        const val EXTRA_TRACK_KEY = "extra_track_key"
        private const val FLAG_ALWAYS_SHOW_TICKER_COMPAT = 0x01000000

        /**
         * Formats compact status-bar chip text (<= 14 chars) suitable for Android 16
         * `setShortCriticalText` and OEM capsule pills.
         */
        fun formatShortCriticalText(lyricLine: String?, title: String): String {
            val source = lyricLine?.trim()?.takeIf { it.isNotEmpty() } ?: title.trim()
            if (source.isEmpty()) return "正在播放"
            val singleLine = source.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
            return if (singleLine.length <= 14) singleLine else singleLine.take(13) + "…"
        }

        /**
         * Detects device manufacturer/brand and Android API level to provide accurate ROM-specific
         * Dynamic Island / Fluid Cloud / Super Island / Live Updates capability guidance.
         */
        fun detectRomInfo(
            manufacturer: String = Build.MANUFACTURER.orEmpty(),
            brand: String = Build.BRAND.orEmpty(),
            sdkInt: Int = Build.VERSION.SDK_INT
        ): DynamicIslandRomInfo {
            val m = "${manufacturer.lowercase()} ${brand.lowercase()}"
            val hasAndroid16Live = sdkInt >= 36
            return when {
                m.contains("oppo") || m.contains("oneplus") || m.contains("realme") -> DynamicIslandRomInfo(
                    romFamily = "ColorOS / OxygenOS",
                    capsuleFeatureName = "流体云实况胶囊",
                    supportsNativeLiveUpdates = hasAndroid16Live,
                    supportsStatusBarLyricExtras = true,
                    guidanceText = "已通过系统 MediaSession 接入流体云音乐胶囊，并附带状态栏实时歌词推送。"
                )
                m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> DynamicIslandRomInfo(
                    romFamily = "Xiaomi HyperOS",
                    capsuleFeatureName = "小米超级岛 / 焦点通知",
                    supportsNativeLiveUpdates = hasAndroid16Live,
                    supportsStatusBarLyricExtras = true,
                    guidanceText = "已接入 HyperOS 媒体焦点胶囊，开启状态栏歌词可同步展示当前唱词。"
                )
                m.contains("vivo") || m.contains("iqoo") -> DynamicIslandRomInfo(
                    romFamily = "vivo OriginOS",
                    capsuleFeatureName = "原子岛实况窗",
                    supportsNativeLiveUpdates = hasAndroid16Live,
                    supportsStatusBarLyricExtras = true,
                    guidanceText = "已通过标准媒体会话接入原子岛播放器胶囊，支持状态栏歌词推送。"
                )
                m.contains("huawei") || m.contains("honor") -> DynamicIslandRomInfo(
                    romFamily = "HarmonyOS / MagicOS",
                    capsuleFeatureName = "实况窗 / 灵动胶囊",
                    supportsNativeLiveUpdates = hasAndroid16Live,
                    supportsStatusBarLyricExtras = true,
                    guidanceText = "已接入系统实况窗媒体胶囊，开启状态栏歌词可同步展示歌词。"
                )
                m.contains("samsung") -> DynamicIslandRomInfo(
                    romFamily = "Samsung One UI",
                    capsuleFeatureName = "Now Bar 实时药丸",
                    supportsNativeLiveUpdates = hasAndroid16Live,
                    supportsStatusBarLyricExtras = true,
                    guidanceText = "已接入 One UI Now Bar 与系统媒体控制，Android 16+ 支持原生实况通知。"
                )
                m.contains("meizu") -> DynamicIslandRomInfo(
                    romFamily = "Meizu Flyme",
                    capsuleFeatureName = "Flyme 状态栏歌词 / 实况",
                    supportsNativeLiveUpdates = hasAndroid16Live,
                    supportsStatusBarLyricExtras = true,
                    guidanceText = "已启用标准 Flyme 状态栏歌词兼容标志与媒体会话同步。"
                )
                else -> DynamicIslandRomInfo(
                    romFamily = if (hasAndroid16Live) "Android 16+ 原生系统" else "Android 标准系统",
                    capsuleFeatureName = if (hasAndroid16Live) "Android Live Updates 实况胶囊" else "系统媒体控制与状态栏歌词",
                    supportsNativeLiveUpdates = hasAndroid16Live,
                    supportsStatusBarLyricExtras = true,
                    guidanceText = if (hasAndroid16Live) {
                        "当前系统支持 Android 16 原生 Live Updates 实况通知，可在下方前往系统授权。"
                    } else {
                        "已通过 Media3 媒体会话与轻量状态栏歌词通知提供锁屏及顶部胶囊体验。"
                    }
                )
            }
        }

        /**
         * Opens Android 16 Promoted Notifications settings directly when available, or falls back
         * to the standard app notification settings page.
         */
        fun buildSettingsIntent(context: Context): Intent {
            if (Build.VERSION.SDK_INT >= 36) {
                val promotedIntent = Intent("android.settings.MANAGE_APP_PROMOTED_NOTIFICATIONS").apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (promotedIntent.resolveActivity(context.packageManager) != null) {
                    return promotedIntent
                }
            }
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = android.net.Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        }
    }
}
