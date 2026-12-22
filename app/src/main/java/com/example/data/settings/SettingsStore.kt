package com.example.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AiConfig
import com.example.data.model.AiProtocol
import com.example.data.model.AppMode
import com.example.data.model.AppSettings
import com.example.data.model.ChartBridgeConfig
import com.example.data.model.JellyfinConfig
import com.example.data.model.MusicPlaybackSchedule
import com.example.data.model.SidebarDisplayMode
import com.example.data.model.VideoSubMode
import com.example.ui.theme.StylePackManager
import com.example.ui.theme.ThemeAppearanceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.ktvDataStore by preferencesDataStore(name = "neon_ktv_settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val APP_MODE = stringPreferencesKey("app_mode")
        val VIDEO_SUB_MODE = stringPreferencesKey("video_sub_mode")
        val VIDEO_DEFAULT_SPEED = floatPreferencesKey("video_default_speed")
        val VIDEO_AUTO_RESUME = booleanPreferencesKey("video_auto_resume")

        val JF_SERVER_URL = stringPreferencesKey("jf_server_url")
        val JF_USERNAME = stringPreferencesKey("jf_username")
        val JF_PASSWORD = stringPreferencesKey("jf_password")
        val JF_API_KEY = stringPreferencesKey("jf_api_key")
        val JF_USER_ID = stringPreferencesKey("jf_user_id")
        val JF_SERVER_NAME = stringPreferencesKey("jf_server_name")
        val JF_DISPLAY_NAME = stringPreferencesKey("jf_display_name")

        val CHART_BASE_URL = stringPreferencesKey("chart_bridge_base_url")
        val CHART_TOKEN = stringPreferencesKey("chart_bridge_token")
        val CHART_SERVICE_NAME = stringPreferencesKey("chart_bridge_service_name")

        val AI_PROTOCOL = stringPreferencesKey("ai_protocol")
        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val AI_API_KEY = stringPreferencesKey("ai_api_key")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val AI_SYSTEM_PROMPT = stringPreferencesKey("ai_system_prompt")
        val AI_TTS_ENABLED = booleanPreferencesKey("ai_tts_enabled")
        val AI_CONTINUOUS_BARGE_IN = booleanPreferencesKey("ai_continuous_barge_in")
        val AI_WAKE_WORD = stringPreferencesKey("ai_wake_word")
        val AI_WAKE_WORD_GUARD = booleanPreferencesKey("ai_wake_word_guard")
        val AI_LOCAL_FAST_PATH = booleanPreferencesKey("ai_local_fast_path")

        val DEFAULT_USERNAME = stringPreferencesKey("default_username")
        val FAIR_ROUND_ROBIN = booleanPreferencesKey("fair_round_robin")
        val LAN_SERVER_PORT = intPreferencesKey("lan_server_port")
        val LAN_ROOM_PASSCODE = stringPreferencesKey("lan_room_passcode")
        val LAN_AUTO_START = booleanPreferencesKey("lan_auto_start")
        val SUBTITLE_FONT_SIZE = floatPreferencesKey("subtitle_font_size")
        val HD_FORCE_MODE = booleanPreferencesKey("hd_force_mode")
        val UI_SCALE = floatPreferencesKey("ui_scale")
        val THEME_APPEARANCE = stringPreferencesKey("theme_appearance")
        val STYLE_PACK_ID = stringPreferencesKey("style_pack_id")
        val CUSTOM_STYLE_PACKS_JSON = stringPreferencesKey("custom_style_packs_json")
        val STYLE_VISUAL_TUNING_JSON = stringPreferencesKey("style_visual_tuning_json")

        val MUSIC_SCHED_ENABLED = booleanPreferencesKey("music_sched_enabled")
        val MUSIC_SCHED_START_ENABLED = booleanPreferencesKey("music_sched_start_enabled")
        val MUSIC_SCHED_START_HOUR = intPreferencesKey("music_sched_start_hour")
        val MUSIC_SCHED_START_MIN = intPreferencesKey("music_sched_start_min")
        val MUSIC_SCHED_STOP_ENABLED = booleanPreferencesKey("music_sched_stop_enabled")
        val MUSIC_SCHED_STOP_HOUR = intPreferencesKey("music_sched_stop_hour")
        val MUSIC_SCHED_STOP_MIN = intPreferencesKey("music_sched_stop_min")
        val MUSIC_SCHED_REPEAT_DAILY = booleanPreferencesKey("music_sched_repeat_daily")
        val GITHUB_RELEASE_REPO = stringPreferencesKey("github_release_repo")
        val SIDEBAR_DISPLAY_MODE = stringPreferencesKey("sidebar_display_mode")
        val VIDEO_GRID_LAYOUT = booleanPreferencesKey("video_grid_layout")
        val SEARCH_HISTORY_JSON = stringPreferencesKey("search_history_json")
        val DYNAMIC_ISLAND_ENABLED = booleanPreferencesKey("dynamic_island_enabled")
        val STATUS_BAR_LYRIC_ENABLED = booleanPreferencesKey("status_bar_lyric_enabled")
        val LOCAL_FAVORITES_JSON = stringPreferencesKey("local_favorites_json")
        val APP_SESSION_STATE_JSON = stringPreferencesKey("app_session_state_json")
        val LAST_SEEN_WHATS_NEW_VERSION = stringPreferencesKey("last_seen_whats_new_version")
        val DISMISSED_UPDATE_TAG = stringPreferencesKey("dismissed_update_tag")
        val CHART_IMPORT_TASKS_JSON = stringPreferencesKey("chart_import_tasks_json")
        val AUDIO_CACHE_MAX_MB = intPreferencesKey("audio_cache_max_mb")
    }

    val settingsFlow: Flow<AppSettings> = context.ktvDataStore.data.map { prefs ->
        val appMode = AppMode.fromStorage(prefs[Keys.APP_MODE])
        val videoSubMode = VideoSubMode.fromStorage(prefs[Keys.VIDEO_SUB_MODE])

        val protocolName = prefs[Keys.AI_PROTOCOL] ?: AiProtocol.OPENAI_COMPATIBLE.name
        val protocol = runCatching { AiProtocol.valueOf(protocolName) }
            .getOrDefault(AiProtocol.OPENAI_COMPATIBLE)
        val defaultAi = AiConfig()
        AppSettings(
            appMode = appMode,
            videoSubMode = videoSubMode,
            videoDefaultSpeed = (prefs[Keys.VIDEO_DEFAULT_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
            videoAutoResume = prefs[Keys.VIDEO_AUTO_RESUME] ?: true,
            jellyfinConfig = JellyfinConfig(
                serverUrl = prefs[Keys.JF_SERVER_URL].orEmpty(),
                username = prefs[Keys.JF_USERNAME].orEmpty(),
                password = prefs[Keys.JF_PASSWORD].orEmpty(),
                apiKey = prefs[Keys.JF_API_KEY].orEmpty(),
                userId = prefs[Keys.JF_USER_ID].orEmpty(),
                serverName = prefs[Keys.JF_SERVER_NAME]?.ifBlank { "Jellyfin 媒体库" } ?: "Jellyfin 媒体库",
                displayName = prefs[Keys.JF_DISPLAY_NAME].orEmpty()
            ),
            chartBridgeConfig = ChartBridgeConfig(
                baseUrl = prefs[Keys.CHART_BASE_URL].orEmpty(),
                token = prefs[Keys.CHART_TOKEN].orEmpty(),
                serviceName = prefs[Keys.CHART_SERVICE_NAME]?.ifBlank { "热门榜单服务" } ?: "热门榜单服务"
            ),
            aiConfig = AiConfig(
                protocol = protocol,
                baseUrl = prefs[Keys.AI_BASE_URL] ?: defaultAi.baseUrl,
                apiKey = prefs[Keys.AI_API_KEY] ?: "",
                model = prefs[Keys.AI_MODEL] ?: defaultAi.model,
                systemPrompt = prefs[Keys.AI_SYSTEM_PROMPT] ?: defaultAi.systemPrompt,
                ttsEnabled = prefs[Keys.AI_TTS_ENABLED] ?: true,
                continuousBargeIn = prefs[Keys.AI_CONTINUOUS_BARGE_IN] ?: false,
                wakeWord = prefs[Keys.AI_WAKE_WORD]?.ifBlank { "星幕" } ?: "星幕",
                wakeWordGuardEnabled = prefs[Keys.AI_WAKE_WORD_GUARD] ?: true,
                localFastPathEnabled = prefs[Keys.AI_LOCAL_FAST_PATH] ?: true
            ),
            defaultUsername = prefs[Keys.DEFAULT_USERNAME]?.ifBlank { "房主" } ?: "房主",
            fairRoundRobinEnabled = prefs[Keys.FAIR_ROUND_ROBIN] ?: true,
            lanServerPort = prefs[Keys.LAN_SERVER_PORT] ?: 8899,
            lanRoomPasscode = prefs[Keys.LAN_ROOM_PASSCODE] ?: "",
            lanAutoStart = prefs[Keys.LAN_AUTO_START] ?: true,
            subtitleFontSizeSp = prefs[Keys.SUBTITLE_FONT_SIZE] ?: 24f,
            hdForceMode = prefs[Keys.HD_FORCE_MODE] ?: false,
            uiScale = (prefs[Keys.UI_SCALE] ?: 0.92f).coerceIn(0.70f, 1.10f),
            themeAppearanceMode = runCatching {
                ThemeAppearanceMode.valueOf(prefs[Keys.THEME_APPEARANCE] ?: ThemeAppearanceMode.DARK.name)
            }.getOrDefault(ThemeAppearanceMode.DARK),
            activeStylePackId = prefs[Keys.STYLE_PACK_ID]?.ifBlank { StylePackManager.DEFAULT_PACK_ID }
                ?: StylePackManager.DEFAULT_PACK_ID,
            customStylePacksJson = prefs[Keys.CUSTOM_STYLE_PACKS_JSON].orEmpty(),
            styleVisualTuningJson = prefs[Keys.STYLE_VISUAL_TUNING_JSON].orEmpty(),
            musicPlaybackSchedule = MusicPlaybackSchedule(
                enabled = prefs[Keys.MUSIC_SCHED_ENABLED] ?: false,
                startEnabled = prefs[Keys.MUSIC_SCHED_START_ENABLED] ?: true,
                startHour = (prefs[Keys.MUSIC_SCHED_START_HOUR] ?: 8).coerceIn(0, 23),
                startMinute = (prefs[Keys.MUSIC_SCHED_START_MIN] ?: 0).coerceIn(0, 59),
                stopEnabled = prefs[Keys.MUSIC_SCHED_STOP_ENABLED] ?: true,
                stopHour = (prefs[Keys.MUSIC_SCHED_STOP_HOUR] ?: 9).coerceIn(0, 23),
                stopMinute = (prefs[Keys.MUSIC_SCHED_STOP_MIN] ?: 0).coerceIn(0, 59),
                repeatDaily = prefs[Keys.MUSIC_SCHED_REPEAT_DAILY] ?: true
            ),
            githubReleaseRepo = prefs[Keys.GITHUB_RELEASE_REPO].orEmpty().trim()
                .ifBlank { AppSettings.DEFAULT_GITHUB_RELEASE_REPO },
            sidebarDisplayMode = SidebarDisplayMode.fromStorage(prefs[Keys.SIDEBAR_DISPLAY_MODE]),
            videoGridLayout = prefs[Keys.VIDEO_GRID_LAYOUT] ?: true,
            searchHistoryJson = prefs[Keys.SEARCH_HISTORY_JSON] ?: "[]",
            dynamicIslandEnabled = prefs[Keys.DYNAMIC_ISLAND_ENABLED] ?: true,
            statusBarLyricEnabled = prefs[Keys.STATUS_BAR_LYRIC_ENABLED] ?: true,
            audioCacheMaxMb = (prefs[Keys.AUDIO_CACHE_MAX_MB] ?: 2048).coerceIn(256, 16384)
        )
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun updateAppMode(mode: AppMode) {
        context.ktvDataStore.edit { it[Keys.APP_MODE] = mode.name }
    }

    suspend fun updateVideoSubMode(subMode: VideoSubMode) {
        context.ktvDataStore.edit { it[Keys.VIDEO_SUB_MODE] = subMode.name }
    }

    suspend fun updateVideoDefaultSpeed(speed: Float) {
        context.ktvDataStore.edit { it[Keys.VIDEO_DEFAULT_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun updateVideoAutoResume(enabled: Boolean) {
        context.ktvDataStore.edit { it[Keys.VIDEO_AUTO_RESUME] = enabled }
    }

    suspend fun updateAudioCacheMaxMb(maxMb: Int) {
        context.ktvDataStore.edit { it[Keys.AUDIO_CACHE_MAX_MB] = maxMb.coerceIn(256, 16384) }
    }

    suspend fun updateJellyfinConfig(config: JellyfinConfig) {
        context.ktvDataStore.edit { prefs ->
            prefs[Keys.JF_SERVER_URL] = config.serverUrl.trim().trimEnd('/')
            prefs[Keys.JF_USERNAME] = config.username.trim()
            prefs[Keys.JF_PASSWORD] = config.password
            prefs[Keys.JF_API_KEY] = config.apiKey.trim()
            prefs[Keys.JF_USER_ID] = config.userId.trim()
            prefs[Keys.JF_SERVER_NAME] = config.serverName.trim().ifEmpty { "Jellyfin 音乐库" }
            prefs[Keys.JF_DISPLAY_NAME] = config.displayName.trim()
        }
    }

    suspend fun updateChartBridgeConfig(config: ChartBridgeConfig) {
        context.ktvDataStore.edit { prefs ->
            prefs[Keys.CHART_BASE_URL] = config.baseUrl.trim().trimEnd('/')
            prefs[Keys.CHART_TOKEN] = config.token.trim()
            prefs[Keys.CHART_SERVICE_NAME] = config.serviceName.trim().ifEmpty { "热门榜单服务" }
        }
    }

    suspend fun updateAiConfig(config: AiConfig) {
        context.ktvDataStore.edit { prefs ->
            prefs[Keys.AI_PROTOCOL] = config.protocol.name
            prefs[Keys.AI_BASE_URL] = config.baseUrl.trim()
            prefs[Keys.AI_API_KEY] = config.apiKey.trim()
            prefs[Keys.AI_MODEL] = config.model.trim()
            prefs[Keys.AI_SYSTEM_PROMPT] = config.systemPrompt
            prefs[Keys.AI_TTS_ENABLED] = config.ttsEnabled
            prefs[Keys.AI_CONTINUOUS_BARGE_IN] = config.continuousBargeIn
            prefs[Keys.AI_WAKE_WORD] = config.wakeWord.trim().ifEmpty { "星幕" }
            prefs[Keys.AI_WAKE_WORD_GUARD] = config.wakeWordGuardEnabled
            prefs[Keys.AI_LOCAL_FAST_PATH] = config.localFastPathEnabled
        }
    }

    suspend fun updateDefaultUsername(username: String) {
        val cleaned = username.trim().take(24).ifEmpty { "房主" }
        context.ktvDataStore.edit { it[Keys.DEFAULT_USERNAME] = cleaned }
    }

    suspend fun setFairRoundRobin(enabled: Boolean) {
        context.ktvDataStore.edit { it[Keys.FAIR_ROUND_ROBIN] = enabled }
    }

    suspend fun updateLanSettings(port: Int, passcode: String, autoStart: Boolean) {
        val safePort = port.coerceIn(1024, 65535)
        val safeCode = passcode.trim().take(12)
        context.ktvDataStore.edit {
            it[Keys.LAN_SERVER_PORT] = safePort
            it[Keys.LAN_ROOM_PASSCODE] = safeCode
            it[Keys.LAN_AUTO_START] = autoStart
        }
    }

    suspend fun updateSubtitleFontSize(sizeSp: Float) {
        context.ktvDataStore.edit { it[Keys.SUBTITLE_FONT_SIZE] = sizeSp.coerceIn(16f, 44f) }
    }

    suspend fun setHdForceMode(enabled: Boolean) {
        context.ktvDataStore.edit { it[Keys.HD_FORCE_MODE] = enabled }
    }

    suspend fun updateUiScale(scale: Float) {
        context.ktvDataStore.edit { it[Keys.UI_SCALE] = scale.coerceIn(0.70f, 1.10f) }
    }

    suspend fun updateThemeAppearance(mode: ThemeAppearanceMode) {
        context.ktvDataStore.edit { it[Keys.THEME_APPEARANCE] = mode.name }
    }

    suspend fun updateActiveStylePack(packId: String) {
        context.ktvDataStore.edit { it[Keys.STYLE_PACK_ID] = packId.ifBlank { StylePackManager.DEFAULT_PACK_ID } }
    }

    suspend fun updateCustomStylePacksJson(json: String) {
        context.ktvDataStore.edit { it[Keys.CUSTOM_STYLE_PACKS_JSON] = json }
    }

    suspend fun updateStyleVisualTuningJson(json: String) {
        context.ktvDataStore.edit { it[Keys.STYLE_VISUAL_TUNING_JSON] = json }
    }

    suspend fun updateMusicPlaybackSchedule(schedule: MusicPlaybackSchedule) {
        context.ktvDataStore.edit { prefs ->
            prefs[Keys.MUSIC_SCHED_ENABLED] = schedule.enabled
            prefs[Keys.MUSIC_SCHED_START_ENABLED] = schedule.startEnabled
            prefs[Keys.MUSIC_SCHED_START_HOUR] = schedule.startHour.coerceIn(0, 23)
            prefs[Keys.MUSIC_SCHED_START_MIN] = schedule.startMinute.coerceIn(0, 59)
            prefs[Keys.MUSIC_SCHED_STOP_ENABLED] = schedule.stopEnabled
            prefs[Keys.MUSIC_SCHED_STOP_HOUR] = schedule.stopHour.coerceIn(0, 23)
            prefs[Keys.MUSIC_SCHED_STOP_MIN] = schedule.stopMinute.coerceIn(0, 59)
            prefs[Keys.MUSIC_SCHED_REPEAT_DAILY] = schedule.repeatDaily
        }
    }

    suspend fun updateGithubReleaseRepo(repoSlug: String) {
        context.ktvDataStore.edit { it[Keys.GITHUB_RELEASE_REPO] = repoSlug.trim() }
    }

    suspend fun updateSidebarDisplayMode(mode: SidebarDisplayMode) {
        context.ktvDataStore.edit { it[Keys.SIDEBAR_DISPLAY_MODE] = mode.name }
    }

    suspend fun updateVideoGridLayout(isGrid: Boolean) {
        context.ktvDataStore.edit { it[Keys.VIDEO_GRID_LAYOUT] = isGrid }
    }

    suspend fun updateSearchHistoryJson(json: String) {
        context.ktvDataStore.edit { it[Keys.SEARCH_HISTORY_JSON] = json }
    }

    suspend fun updateDynamicIslandEnabled(enabled: Boolean) {
        context.ktvDataStore.edit { it[Keys.DYNAMIC_ISLAND_ENABLED] = enabled }
    }

    suspend fun updateStatusBarLyricEnabled(enabled: Boolean) {
        context.ktvDataStore.edit { it[Keys.STATUS_BAR_LYRIC_ENABLED] = enabled }
    }

    suspend fun getLocalFavoritesJson(): String {
        return context.ktvDataStore.data.first()[Keys.LOCAL_FAVORITES_JSON].orEmpty()
    }

    suspend fun updateLocalFavoritesJson(json: String) {
        context.ktvDataStore.edit { it[Keys.LOCAL_FAVORITES_JSON] = json }
    }

    suspend fun getAppSessionStateJson(): String {
        return context.ktvDataStore.data.first()[Keys.APP_SESSION_STATE_JSON].orEmpty()
    }

    suspend fun updateAppSessionStateJson(json: String) {
        context.ktvDataStore.edit { it[Keys.APP_SESSION_STATE_JSON] = json }
    }

    suspend fun getLastSeenWhatsNewVersion(): String {
        return context.ktvDataStore.data.first()[Keys.LAST_SEEN_WHATS_NEW_VERSION].orEmpty()
    }

    suspend fun updateLastSeenWhatsNewVersion(versionName: String) {
        context.ktvDataStore.edit { it[Keys.LAST_SEEN_WHATS_NEW_VERSION] = versionName.trim() }
    }

    suspend fun getDismissedUpdateTag(): String {
        return context.ktvDataStore.data.first()[Keys.DISMISSED_UPDATE_TAG].orEmpty()
    }

    suspend fun updateDismissedUpdateTag(tagName: String) {
        context.ktvDataStore.edit { it[Keys.DISMISSED_UPDATE_TAG] = tagName.trim() }
    }

    suspend fun getChartImportTasksJson(): String {
        return context.ktvDataStore.data.first()[Keys.CHART_IMPORT_TASKS_JSON].orEmpty()
    }

    suspend fun updateChartImportTasksJson(json: String) {
        context.ktvDataStore.edit { it[Keys.CHART_IMPORT_TASKS_JSON] = json }
    }

    suspend fun applyAllSettings(settings: AppSettings) {
        val jf = settings.jellyfinConfig
        val chart = settings.chartBridgeConfig
        val ai = settings.aiConfig
        val sched = settings.musicPlaybackSchedule
        context.ktvDataStore.edit { prefs ->
            prefs[Keys.APP_MODE] = settings.appMode.name
            prefs[Keys.VIDEO_SUB_MODE] = settings.videoSubMode.name
            prefs[Keys.VIDEO_DEFAULT_SPEED] = settings.videoDefaultSpeed.coerceIn(0.5f, 2.0f)
            prefs[Keys.VIDEO_AUTO_RESUME] = settings.videoAutoResume

            prefs[Keys.JF_SERVER_URL] = jf.serverUrl.trim().trimEnd('/')
            prefs[Keys.JF_USERNAME] = jf.username.trim()
            prefs[Keys.JF_PASSWORD] = jf.password
            prefs[Keys.JF_API_KEY] = jf.apiKey.trim()
            prefs[Keys.JF_USER_ID] = jf.userId.trim()
            prefs[Keys.JF_SERVER_NAME] = jf.serverName.trim().ifEmpty { "Jellyfin 媒体库" }
            prefs[Keys.JF_DISPLAY_NAME] = jf.displayName.trim()

            prefs[Keys.CHART_BASE_URL] = chart.baseUrl.trim().trimEnd('/')
            prefs[Keys.CHART_TOKEN] = chart.token.trim()
            prefs[Keys.CHART_SERVICE_NAME] = chart.serviceName.trim().ifEmpty { "热门榜单服务" }

            prefs[Keys.AI_PROTOCOL] = ai.protocol.name
            prefs[Keys.AI_BASE_URL] = ai.baseUrl.trim()
            prefs[Keys.AI_API_KEY] = ai.apiKey.trim()
            prefs[Keys.AI_MODEL] = ai.model.trim()
            prefs[Keys.AI_SYSTEM_PROMPT] = ai.systemPrompt
            prefs[Keys.AI_TTS_ENABLED] = ai.ttsEnabled
            prefs[Keys.AI_CONTINUOUS_BARGE_IN] = ai.continuousBargeIn
            prefs[Keys.AI_WAKE_WORD] = ai.wakeWord.trim().ifEmpty { "星幕" }
            prefs[Keys.AI_WAKE_WORD_GUARD] = ai.wakeWordGuardEnabled
            prefs[Keys.AI_LOCAL_FAST_PATH] = ai.localFastPathEnabled

            prefs[Keys.DEFAULT_USERNAME] = settings.defaultUsername.trim().take(24).ifEmpty { "房主" }
            prefs[Keys.FAIR_ROUND_ROBIN] = settings.fairRoundRobinEnabled
            prefs[Keys.LAN_SERVER_PORT] = settings.lanServerPort.coerceIn(1024, 65535)
            prefs[Keys.LAN_ROOM_PASSCODE] = settings.lanRoomPasscode.trim().take(12)
            prefs[Keys.LAN_AUTO_START] = settings.lanAutoStart
            prefs[Keys.SUBTITLE_FONT_SIZE] = settings.subtitleFontSizeSp.coerceIn(16f, 44f)
            prefs[Keys.HD_FORCE_MODE] = settings.hdForceMode
            prefs[Keys.UI_SCALE] = settings.uiScale.coerceIn(0.70f, 1.10f)
            prefs[Keys.THEME_APPEARANCE] = settings.themeAppearanceMode.name
            prefs[Keys.STYLE_PACK_ID] = settings.activeStylePackId.ifBlank { StylePackManager.DEFAULT_PACK_ID }
            prefs[Keys.CUSTOM_STYLE_PACKS_JSON] = settings.customStylePacksJson
            prefs[Keys.STYLE_VISUAL_TUNING_JSON] = settings.styleVisualTuningJson

            prefs[Keys.MUSIC_SCHED_ENABLED] = sched.enabled
            prefs[Keys.MUSIC_SCHED_START_ENABLED] = sched.startEnabled
            prefs[Keys.MUSIC_SCHED_START_HOUR] = sched.startHour.coerceIn(0, 23)
            prefs[Keys.MUSIC_SCHED_START_MIN] = sched.startMinute.coerceIn(0, 59)
            prefs[Keys.MUSIC_SCHED_STOP_ENABLED] = sched.stopEnabled
            prefs[Keys.MUSIC_SCHED_STOP_HOUR] = sched.stopHour.coerceIn(0, 23)
            prefs[Keys.MUSIC_SCHED_STOP_MIN] = sched.stopMinute.coerceIn(0, 59)
            prefs[Keys.MUSIC_SCHED_REPEAT_DAILY] = sched.repeatDaily
            prefs[Keys.GITHUB_RELEASE_REPO] = settings.githubReleaseRepo.trim()
                .ifBlank { AppSettings.DEFAULT_GITHUB_RELEASE_REPO }
            prefs[Keys.SIDEBAR_DISPLAY_MODE] = settings.sidebarDisplayMode.name
            prefs[Keys.VIDEO_GRID_LAYOUT] = settings.videoGridLayout
            prefs[Keys.SEARCH_HISTORY_JSON] = settings.searchHistoryJson
            prefs[Keys.DYNAMIC_ISLAND_ENABLED] = settings.dynamicIslandEnabled
            prefs[Keys.STATUS_BAR_LYRIC_ENABLED] = settings.statusBarLyricEnabled
        }
    }
}
