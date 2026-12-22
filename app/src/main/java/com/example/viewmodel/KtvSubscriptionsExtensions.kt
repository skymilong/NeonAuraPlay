package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinConfig
import com.example.data.model.SubscriptionHubUiState
import com.example.data.model.SubscriptionUpdateItem
import com.example.data.network.JellyfinApiClient
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val SUBSCRIPTION_FOREGROUND_MIN_INTERVAL_MS = 8_000L

/**
 * Resolves the Jellyfin user identifier accepted by `music-bridge` subscription routes
 * (`user` query/body accepts either Jellyfin username or UserId).
 */
internal fun KtvViewModel.resolveSubscriptionUser(config: JellyfinConfig): String? {
    val username = config.username.trim()
    if (username.isNotEmpty()) return username
    val userId = config.userId.trim()
    if (userId.isNotEmpty()) return userId
    return null
}

/**
 * Observes `chartBridgeConfig` + `jellyfinConfig` so album subscriptions & update reminders
 * auto-sync on app launch and immediately reset whenever `music-bridge` is unconfigured
 * (preserving clean open-source Jellyfin behavior with zero extra network calls).
 */
internal fun KtvViewModel.observeSubscriptionsAutoLoad() {
    viewModelScope.launch {
        settings
            .map { st ->
                listOf(
                    st.chartBridgeConfig.baseUrl.trim(),
                    st.chartBridgeConfig.token.trim(),
                    st.jellyfinConfig.serverUrl.trim(),
                    st.jellyfinConfig.username.trim(),
                    st.jellyfinConfig.userId.trim()
                ).joinToString("|")
            }
            .distinctUntilChanged()
            .collect { key ->
                val bridgeCfg = settings.value.chartBridgeConfig
                val jfCfg = settings.value.jellyfinConfig
                if (!bridgeCfg.isConfigured || !jfCfg.isConfigured) {
                    subscriptionAutoKey = null
                    lastSubscriptionForegroundSyncMs = 0L
                    _subscriptionHubState.value = SubscriptionHubUiState()
                    return@collect
                }
                if (subscriptionAutoKey != key) {
                    subscriptionAutoKey = key
                    refreshSubscriptionUpdates(silent = true)
                }
            }
    }
}

/**
 * Triggered when the app launches or returns to the foreground (`ON_RESUME`).
 * Debounced so quick dialog/picker transitions do not spam `music-bridge`.
 */
fun KtvViewModel.refreshSubscriptionsOnForeground() {
    val bridgeCfg = settings.value.chartBridgeConfig
    val jfCfg = settings.value.jellyfinConfig
    if (!bridgeCfg.isConfigured || !jfCfg.isConfigured) return
    val now = System.currentTimeMillis()
    if (now - lastSubscriptionForegroundSyncMs < SUBSCRIPTION_FOREGROUND_MIN_INTERVAL_MS) return
    refreshSubscriptionUpdates(silent = true)
}

/**
 * Fetches both subscribed album IDs (`GET /api/v1/subscriptions`) and recent update reminders
 * (`GET /api/v1/subscriptions/updates?user=...&days=7&limit=30`) from `music-bridge`.
 */
fun KtvViewModel.refreshSubscriptionUpdates(
    silent: Boolean = false,
    days: Int = 7,
    limit: Int = 30
) {
    val bridgeCfg = settings.value.chartBridgeConfig
    val jfCfg = settings.value.jellyfinConfig
    if (!bridgeCfg.isConfigured || !jfCfg.isConfigured) {
        _subscriptionHubState.value = SubscriptionHubUiState()
        return
    }
    val user = resolveSubscriptionUser(jfCfg) ?: return
    if (_subscriptionHubState.value.isLoading && silent) return

    lastSubscriptionForegroundSyncMs = System.currentTimeMillis()
    _subscriptionHubState.value = _subscriptionHubState.value.copy(
        isLoading = true,
        error = if (silent) _subscriptionHubState.value.error else null
    )

    viewModelScope.launch {
        val (idsRes, updatesRes) = coroutineScope {
            val idsDeferred = async { chartBridgeClient.fetchSubscribedAlbumIds(bridgeCfg, user) }
            val updatesDeferred = async {
                chartBridgeClient.fetchSubscriptionUpdates(
                    config = bridgeCfg,
                    user = user,
                    days = days,
                    limit = limit
                )
            }
            idsDeferred.await() to updatesDeferred.await()
        }

        val current = _subscriptionHubState.value
        val resolvedIds = idsRes.getOrElse { current.subscribedAlbumIds }
        updatesRes.fold(
            onSuccess = { payload ->
                val effectiveSubscribedCount = payload.subscribedCount
                    .coerceAtLeast(resolvedIds.size)
                _subscriptionHubState.value = current.copy(
                    subscribedAlbumIds = resolvedIds,
                    subscribedCount = effectiveSubscribedCount,
                    unreadCount = payload.unreadCount,
                    ackAt = payload.ackAt,
                    updates = payload.updates,
                    isLoading = false,
                    error = null,
                    lastSyncedAtMs = System.currentTimeMillis()
                )
                KtvDiagnosticsLog.info(
                    DiagCategory.NETWORK,
                    "订阅更新同步完成: subscribed=$effectiveSubscribedCount unread=${payload.unreadCount} items=${payload.updates.size}"
                )
            },
            onFailure = { err ->
                _subscriptionHubState.value = current.copy(
                    subscribedAlbumIds = resolvedIds,
                    subscribedCount = current.subscribedCount.coerceAtLeast(resolvedIds.size),
                    isLoading = false,
                    error = if (silent) current.error else (err.message ?: "订阅更新同步失败")
                )
                KtvDiagnosticsLog.warn(
                    DiagCategory.NETWORK,
                    "订阅更新拉取失败: ${err.message}"
                )
                if (!silent) {
                    showToast(err.message ?: "刷新订阅更新失败")
                }
            }
        )
    }
}

/**
 * Toggles album subscription via `music-bridge` (which reuses Jellyfin's native favorite status).
 * Only active when `chartBridgeConfig.isConfigured` is true.
 */
fun KtvViewModel.toggleAlbumSubscription(album: JellyfinAlbum) {
    val bridgeCfg = settings.value.chartBridgeConfig
    val jfCfg = settings.value.jellyfinConfig
    if (!bridgeCfg.isConfigured || !jfCfg.isConfigured) return
    val user = resolveSubscriptionUser(jfCfg)
    if (user.isNullOrBlank()) {
        showToast("请先登录 Jellyfin 账号后再订阅专辑")
        return
    }
    val albumId = album.id.trim()
    if (albumId.isEmpty()) return

    val prevState = _subscriptionHubState.value
    if (albumId in prevState.togglingAlbumIds) return

    val currentlySubscribed = prevState.isAlbumSubscribed(albumId)
    val nextSubscribed = !currentlySubscribed
    val optimisticIds = if (nextSubscribed) {
        prevState.subscribedAlbumIds + albumId
    } else {
        prevState.subscribedAlbumIds - albumId
    }
    val optimisticUpdates = if (nextSubscribed) {
        prevState.updates
    } else {
        prevState.updates.filterNot { it.albumId.equals(albumId, ignoreCase = true) }
    }
    val optimisticUnread = if (nextSubscribed) {
        prevState.unreadCount
    } else {
        optimisticUpdates.count { it.isUnread }
    }

    _subscriptionHubState.value = prevState.copy(
        subscribedAlbumIds = optimisticIds,
        subscribedCount = optimisticIds.size,
        updates = optimisticUpdates,
        unreadCount = optimisticUnread,
        togglingAlbumIds = prevState.togglingAlbumIds + albumId
    )

    viewModelScope.launch {
        val result = if (nextSubscribed) {
            chartBridgeClient.subscribeAlbum(bridgeCfg, albumId, user)
        } else {
            chartBridgeClient.unsubscribeAlbum(bridgeCfg, albumId, user)
        }
        result.fold(
            onSuccess = {
                val cur = _subscriptionHubState.value
                _subscriptionHubState.value = cur.copy(
                    togglingAlbumIds = cur.togglingAlbumIds - albumId,
                    error = null
                )
                showToast(
                    if (nextSubscribed) {
                        "已订阅《${album.name}》，有更新时打开 App 将提醒"
                    } else {
                        "已取消订阅《${album.name}》"
                    }
                )
                // Re-sync updates so newly subscribed album's recent episodes appear immediately
                refreshSubscriptionUpdates(silent = true)
            },
            onFailure = { err ->
                val cur = _subscriptionHubState.value
                _subscriptionHubState.value = prevState.copy(
                    togglingAlbumIds = cur.togglingAlbumIds - albumId
                )
                showToast(err.message ?: if (nextSubscribed) "订阅失败" else "取消订阅失败")
            }
        )
    }
}

/**
 * Marks a single episode update as read on `music-bridge` (`POST /api/v1/subscriptions/ack`).
 */
fun KtvViewModel.markSubscriptionUpdateRead(itemId: String) {
    val cleanId = itemId.trim()
    if (cleanId.isEmpty()) return
    val bridgeCfg = settings.value.chartBridgeConfig
    val jfCfg = settings.value.jellyfinConfig
    if (!bridgeCfg.isConfigured || !jfCfg.isConfigured) return
    val user = resolveSubscriptionUser(jfCfg) ?: return

    val cur = _subscriptionHubState.value
    val target = cur.updates.firstOrNull { it.itemId == cleanId }
    if (target != null && target.isUnread) {
        val nextUpdates = cur.updates.map { item ->
            if (item.itemId == cleanId) item.copy(isUnread = false) else item
        }
        val nextUnread = (cur.unreadCount - 1).coerceAtLeast(nextUpdates.count { it.isUnread })
            .coerceAtMost(nextUpdates.count { it.isUnread })
        _subscriptionHubState.value = cur.copy(
            updates = nextUpdates,
            unreadCount = nextUnread
        )
    }

    viewModelScope.launch {
        chartBridgeClient.ackSubscriptionUpdates(
            config = bridgeCfg,
            user = user,
            itemIds = listOf(cleanId),
            all = false
        ).onFailure { err ->
            KtvDiagnosticsLog.warn(DiagCategory.NETWORK, "单集订阅已读上报失败: ${err.message}")
        }
    }
}

/**
 * Clears all unread subscription update red dots across devices (`POST /api/v1/subscriptions/ack` with `all: true`).
 */
fun KtvViewModel.markAllSubscriptionUpdatesRead() {
    val bridgeCfg = settings.value.chartBridgeConfig
    val jfCfg = settings.value.jellyfinConfig
    if (!bridgeCfg.isConfigured || !jfCfg.isConfigured) return
    val user = resolveSubscriptionUser(jfCfg) ?: return

    val prev = _subscriptionHubState.value
    if (prev.unreadCount == 0 && prev.updates.none { it.isUnread }) return
    if (prev.isSyncingAck) return

    _subscriptionHubState.value = prev.copy(
        unreadCount = 0,
        updates = prev.updates.map { it.copy(isUnread = false) },
        isSyncingAck = true
    )

    viewModelScope.launch {
        chartBridgeClient.ackSubscriptionUpdates(
            config = bridgeCfg,
            user = user,
            all = true
        ).fold(
            onSuccess = {
                _subscriptionHubState.value = _subscriptionHubState.value.copy(
                    isSyncingAck = false,
                    error = null
                )
                showToast("已清空订阅未读提醒")
            },
            onFailure = { err ->
                _subscriptionHubState.value = prev.copy(isSyncingAck = false)
                showToast(err.message ?: "标记已读失败")
            }
        )
    }
}

/**
 * Plays a subscription update episode directly in fullscreen sequential audiobook mode
 * and marks that episode as read (`ack`).
 */
fun KtvViewModel.playSubscriptionUpdate(update: SubscriptionUpdateItem) {
    val jfCfg = settings.value.jellyfinConfig
    if (!jfCfg.isConfigured) {
        showToast("请先配置 Jellyfin 媒体服务器")
        return
    }
    if (update.isUnread) {
        markSubscriptionUpdateRead(update.itemId)
    }
    viewModelScope.launch {
        val existingAlbumCover = _musicState.value.albums
            .firstOrNull { it.id == update.albumId }
            ?.imageUrl
            ?.takeIf { it.isNotBlank() }
        val coverUrl = if (jfCfg.apiKey.isNotBlank()) {
            JellyfinApiClient.buildPrimaryImageUrl(
                config = jfCfg,
                itemId = update.itemId,
                imageTag = update.primaryImageTag,
                maxWidth = 480
            ) ?: existingAlbumCover ?: update.albumId.takeIf { it.isNotBlank() }?.let { aid ->
                JellyfinApiClient.buildPrimaryImageUrl(config = jfCfg, itemId = aid, maxWidth = 480)
            }
        } else {
            existingAlbumCover
        }
        val track = jellyfinClient.buildDirectTrackResolved(
            config = jfCfg,
            itemId = update.itemId,
            title = update.title,
            artist = update.artist.ifBlank { update.albumName.ifBlank { "有声书" } },
            album = update.albumName,
            durationMs = update.durationMs,
            fallbackImageUrl = coverUrl,
            isFavorite = _musicState.value.favoriteTracks.any { it.id == update.itemId },
            albumId = update.albumId.takeIf { it.isNotBlank() },
            hasLyrics = update.hasLyrics,
            itemType = "AudioBook"
        )
        if (track == null) {
            showToast("无法构建播放地址，请检查 Jellyfin 连接状态")
            return@launch
        }
        playAudiobookEpisode(
            track = track,
            albumIdOverride = update.albumId.takeIf { it.isNotBlank() },
            albumNameOverride = update.albumName.takeIf { it.isNotBlank() },
            openFullscreen = true
        )
    }
}

/**
 * Navigates directly from a subscription update item into its parent audiobook album detail screen.
 */
fun KtvViewModel.openSubscriptionUpdateAlbum(update: SubscriptionUpdateItem) {
    val albumId = update.albumId.trim()
    if (albumId.isEmpty()) return
    val jfCfg = settings.value.jellyfinConfig
    val existingAlbum = _musicState.value.albums.firstOrNull { it.id == albumId }
        ?: _musicState.value.latestAlbums.firstOrNull { it.id == albumId }
    val targetAlbum = existingAlbum ?: JellyfinAlbum(
        id = albumId,
        name = update.albumName.ifBlank { "订阅专辑" },
        artist = update.artist.ifBlank { "有声书" },
        imageUrl = JellyfinApiClient.buildPrimaryImageUrl(
            config = jfCfg,
            itemId = albumId,
            maxWidth = 480
        ) ?: JellyfinApiClient.buildPrimaryImageUrl(
            config = jfCfg,
            itemId = update.itemId,
            imageTag = update.primaryImageTag,
            maxWidth = 480
        ),
        itemType = "AudioBook"
    )
    openAudiobookDetail(targetAlbum)
}
