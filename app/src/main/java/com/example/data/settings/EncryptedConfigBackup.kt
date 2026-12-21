package com.example.data.settings

import android.util.Base64
import com.example.data.local.MediaServerEntity
import com.example.data.model.AiConfig
import com.example.data.model.AiProtocol
import com.example.data.model.AppMode
import com.example.data.model.AppSettings
import com.example.data.model.ChartBridgeConfig
import com.example.data.model.JellyfinConfig
import com.example.data.model.MusicPlaybackSchedule
import com.example.data.model.ProtocolMode
import com.example.data.model.VideoSubMode
import com.example.ui.theme.StylePackManager
import com.example.ui.theme.ThemeAppearanceMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class ConfigBackupBundle(
    val settings: AppSettings,
    val servers: List<MediaServerEntity>,
    val exportedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = SCHEMA_VERSION
) {
    companion object {
        const val SCHEMA_VERSION = 1
    }

    fun buildSummary(): String {
        val parts = mutableListOf<String>()
        if (settings.jellyfinConfig.isConfigured) {
            parts += "Jellyfin(${settings.jellyfinConfig.serverName.ifBlank { "已配置" }})"
        }
        if (settings.chartBridgeConfig.isConfigured) {
            parts += "榜单(${settings.chartBridgeConfig.serviceName.ifBlank { "music-bridge" }})"
        }
        if (servers.isNotEmpty()) {
            parts += "OpenList/WebDAV ${servers.size} 个"
        }
        if (settings.aiConfig.baseUrl.isNotBlank() && settings.aiConfig.model.isNotBlank()) {
            parts += "AI(${settings.aiConfig.model})"
        }
        parts += "外观与全部参数"
        return parts.joinToString("、")
    }
}

/**
 * App-private password-encrypted configuration backup codec.
 *
 * Format: `NKCFG1:<base64url(versionByte[1] + salt[16] + iv[12] + aes256GcmCiphertext)>`
 *
 * Security details:
 * - Key derivation: PBKDF2-HMAC-SHA256 (65,536 iterations, 256-bit key) with an app-bound domain salt.
 * - Authenticated encryption: AES-256-GCM (128-bit tag) with app-bound AAD (`NEONKTV_PRIVATE_CONFIG_V1`),
 *   so backups can only be decrypted inside this app with the matching password.
 * - Payload is GZIP-compressed before encryption so copy-paste sharing stays compact.
 */
object EncryptedConfigBackup {

    const val PREFIX = "NKCFG1:"
    private const val FORMAT_VERSION: Byte = 1
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val KEY_BYTES = 32
    private const val PBKDF2_ITERATIONS = 65_536
    private val APP_DOMAIN_AAD = "NEONKTV_PRIVATE_CONFIG_V1::com.aistudio.neonktv.vqmrxz".toByteArray(Charsets.UTF_8)
    private val APP_SALT_PEPPER = "NKTV-KDF-PEPPER-V1".toByteArray(Charsets.UTF_8)

    fun encrypt(bundle: ConfigBackupBundle, password: String): Result<String> = runCatching {
        val cleanPwd = password.trim()
        require(cleanPwd.length >= 4) { "请设置至少 4 位分享密码" }

        val plaintextJson = serializeBundle(bundle).toString().toByteArray(Charsets.UTF_8)
        val compressed = gzipCompress(plaintextJson)

        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }

        val derivedKey = deriveAppKey(cleanPwd, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(derivedKey, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        cipher.updateAAD(APP_DOMAIN_AAD)
        val ciphertext = cipher.doFinal(compressed)

        val packet = ByteArray(1 + SALT_BYTES + IV_BYTES + ciphertext.size)
        packet[0] = FORMAT_VERSION
        System.arraycopy(salt, 0, packet, 1, SALT_BYTES)
        System.arraycopy(iv, 0, packet, 1 + SALT_BYTES, IV_BYTES)
        System.arraycopy(ciphertext, 0, packet, 1 + SALT_BYTES + IV_BYTES, ciphertext.size)

        val encoded = Base64.encodeToString(packet, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        PREFIX + encoded
    }

    fun decrypt(rawPayload: String, password: String): Result<ConfigBackupBundle> = runCatching {
        val cleanPwd = password.trim()
        require(cleanPwd.isNotEmpty()) { "请输入解密密码" }

        // Strip spaces/newlines introduced when copying from chat apps
        val normalized = rawPayload.replace(Regex("\\s+"), "")
        require(normalized.startsWith(PREFIX)) { "不是本应用的加密配置包（需以 $PREFIX 开头）" }

        val encodedBody = normalized.removePrefix(PREFIX)
        require(encodedBody.isNotEmpty()) { "配置内容为空" }

        val packet = try {
            Base64.decode(encodedBody, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("配置包编码无效或已被截断")
        }

        val minLength = 1 + SALT_BYTES + IV_BYTES + 16
        require(packet.size >= minLength) { "配置包数据不完整" }
        require(packet[0] == FORMAT_VERSION) { "不支持的配置包版本（v${packet[0]}）" }

        val salt = packet.copyOfRange(1, 1 + SALT_BYTES)
        val iv = packet.copyOfRange(1 + SALT_BYTES, 1 + SALT_BYTES + IV_BYTES)
        val ciphertext = packet.copyOfRange(1 + SALT_BYTES + IV_BYTES, packet.size)

        val derivedKey = deriveAppKey(cleanPwd, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(derivedKey, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        cipher.updateAAD(APP_DOMAIN_AAD)

        val compressed = try {
            cipher.doFinal(ciphertext)
        } catch (_: AEADBadTagException) {
            throw IllegalArgumentException("密码错误或配置包已被修改，请核对后重试")
        } catch (_: Exception) {
            throw IllegalArgumentException("解密失败，请确认密码与配置包完整无误")
        }

        val jsonStr = gzipDecompress(compressed).toString(Charsets.UTF_8)
        deserializeBundle(JSONObject(jsonStr))
    }

    internal fun serializeBundle(bundle: ConfigBackupBundle): JSONObject {
        val s = bundle.settings
        val jf = s.jellyfinConfig
        val chart = s.chartBridgeConfig
        val ai = s.aiConfig

        val jfJson = JSONObject().apply {
            put("serverUrl", jf.serverUrl)
            put("username", jf.username)
            put("password", jf.password)
            put("apiKey", jf.apiKey)
            put("userId", jf.userId)
            put("serverName", jf.serverName)
            put("displayName", jf.displayName)
        }

        val chartJson = JSONObject().apply {
            put("baseUrl", chart.baseUrl)
            put("token", chart.token)
            put("serviceName", chart.serviceName)
        }

        val aiJson = JSONObject().apply {
            put("protocol", ai.protocol.name)
            put("baseUrl", ai.baseUrl)
            put("apiKey", ai.apiKey)
            put("model", ai.model)
            put("systemPrompt", ai.systemPrompt)
            put("ttsEnabled", ai.ttsEnabled)
            put("continuousBargeIn", ai.continuousBargeIn)
            put("wakeWord", ai.wakeWord)
            put("wakeWordGuardEnabled", ai.wakeWordGuardEnabled)
            put("localFastPathEnabled", ai.localFastPathEnabled)
        }

        val sched = s.musicPlaybackSchedule
        val schedJson = JSONObject().apply {
            put("enabled", sched.enabled)
            put("startEnabled", sched.startEnabled)
            put("startHour", sched.startHour)
            put("startMinute", sched.startMinute)
            put("stopEnabled", sched.stopEnabled)
            put("stopHour", sched.stopHour)
            put("stopMinute", sched.stopMinute)
            put("repeatDaily", sched.repeatDaily)
        }

        val settingsJson = JSONObject().apply {
            put("appMode", s.appMode.name)
            put("videoSubMode", s.videoSubMode.name)
            put("videoDefaultSpeed", s.videoDefaultSpeed.toDouble())
            put("videoAutoResume", s.videoAutoResume)
            put("jellyfinConfig", jfJson)
            put("chartBridgeConfig", chartJson)
            put("aiConfig", aiJson)
            put("defaultUsername", s.defaultUsername)
            put("fairRoundRobinEnabled", s.fairRoundRobinEnabled)
            put("lanServerPort", s.lanServerPort)
            put("lanRoomPasscode", s.lanRoomPasscode)
            put("lanAutoStart", s.lanAutoStart)
            put("subtitleFontSizeSp", s.subtitleFontSizeSp.toDouble())
            put("hdForceMode", s.hdForceMode)
            put("uiScale", s.uiScale.toDouble())
            put("themeAppearanceMode", s.themeAppearanceMode.name)
            put("activeStylePackId", s.activeStylePackId)
            put("customStylePacksJson", s.customStylePacksJson)
            put("styleVisualTuningJson", s.styleVisualTuningJson)
            put("musicPlaybackSchedule", schedJson)
            put("githubReleaseRepo", s.githubReleaseRepo)
        }

        val serversArray = JSONArray()
        bundle.servers.forEach { srv ->
            serversArray.put(
                JSONObject().apply {
                    put("name", srv.name)
                    put("baseUrl", srv.baseUrl)
                    put("webDavPath", srv.webDavPath)
                    put("rootFolder", srv.rootFolder)
                    put("username", srv.username)
                    put("password", srv.password)
                    put("token", srv.token)
                    put("protocolMode", srv.protocolMode)
                    put("isActive", srv.isActive)
                }
            )
        }

        return JSONObject().apply {
            put("schemaVersion", bundle.schemaVersion)
            put("exportedAt", bundle.exportedAt)
            put("settings", settingsJson)
            put("servers", serversArray)
        }
    }

    internal fun deserializeBundle(root: JSONObject): ConfigBackupBundle {
        val defaultSettings = AppSettings()
        val defaultAi = AiConfig()
        val settingsObj = root.optJSONObject("settings") ?: JSONObject()

        val jfObj = settingsObj.optJSONObject("jellyfinConfig") ?: JSONObject()
        val jellyfinConfig = JellyfinConfig(
            serverUrl = jfObj.optString("serverUrl", "").trim().trimEnd('/'),
            username = jfObj.optString("username", "").trim(),
            password = jfObj.optString("password", ""),
            apiKey = jfObj.optString("apiKey", "").trim(),
            userId = jfObj.optString("userId", "").trim(),
            serverName = jfObj.optString("serverName", "Jellyfin 音乐库").ifBlank { "Jellyfin 音乐库" },
            displayName = jfObj.optString("displayName", "").trim()
        )

        val chartObj = settingsObj.optJSONObject("chartBridgeConfig") ?: JSONObject()
        val chartBridgeConfig = ChartBridgeConfig(
            baseUrl = chartObj.optString("baseUrl", "").trim().trimEnd('/'),
            token = chartObj.optString("token", "").trim(),
            serviceName = chartObj.optString("serviceName", "热门榜单服务").ifBlank { "热门榜单服务" }
        )

        val aiObj = settingsObj.optJSONObject("aiConfig") ?: JSONObject()
        val aiProtocol = runCatching {
            AiProtocol.valueOf(aiObj.optString("protocol", defaultAi.protocol.name))
        }.getOrDefault(defaultAi.protocol)
        val aiConfig = AiConfig(
            protocol = aiProtocol,
            baseUrl = aiObj.optString("baseUrl", defaultAi.baseUrl).trim(),
            apiKey = aiObj.optString("apiKey", "").trim(),
            model = aiObj.optString("model", defaultAi.model).trim(),
            systemPrompt = aiObj.optString("systemPrompt", defaultAi.systemPrompt),
            ttsEnabled = aiObj.optBoolean("ttsEnabled", defaultAi.ttsEnabled),
            continuousBargeIn = aiObj.optBoolean("continuousBargeIn", defaultAi.continuousBargeIn),
            wakeWord = aiObj.optString("wakeWord", defaultAi.wakeWord).trim().ifEmpty { "星幕" },
            wakeWordGuardEnabled = aiObj.optBoolean("wakeWordGuardEnabled", defaultAi.wakeWordGuardEnabled),
            localFastPathEnabled = aiObj.optBoolean("localFastPathEnabled", defaultAi.localFastPathEnabled)
        )

        val appMode = AppMode.fromStorage(settingsObj.optString("appMode", defaultSettings.appMode.name))
        val videoSubMode = VideoSubMode.fromStorage(
            settingsObj.optString("videoSubMode", defaultSettings.videoSubMode.name)
        )

        val appearance = runCatching {
            ThemeAppearanceMode.valueOf(
                settingsObj.optString("themeAppearanceMode", defaultSettings.themeAppearanceMode.name)
            )
        }.getOrDefault(defaultSettings.themeAppearanceMode)

        val schedObj = settingsObj.optJSONObject("musicPlaybackSchedule")
        val musicSchedule = if (schedObj != null) {
            MusicPlaybackSchedule(
                enabled = schedObj.optBoolean("enabled", false),
                startEnabled = schedObj.optBoolean("startEnabled", true),
                startHour = schedObj.optInt("startHour", 8).coerceIn(0, 23),
                startMinute = schedObj.optInt("startMinute", 0).coerceIn(0, 59),
                stopEnabled = schedObj.optBoolean("stopEnabled", true),
                stopHour = schedObj.optInt("stopHour", 9).coerceIn(0, 23),
                stopMinute = schedObj.optInt("stopMinute", 0).coerceIn(0, 59),
                repeatDaily = schedObj.optBoolean("repeatDaily", true)
            )
        } else {
            MusicPlaybackSchedule()
        }

        val settings = AppSettings(
            appMode = appMode,
            videoSubMode = videoSubMode,
            videoDefaultSpeed = settingsObj.optDouble("videoDefaultSpeed", defaultSettings.videoDefaultSpeed.toDouble())
                .toFloat().coerceIn(0.5f, 2.0f),
            videoAutoResume = settingsObj.optBoolean("videoAutoResume", defaultSettings.videoAutoResume),
            jellyfinConfig = jellyfinConfig,
            chartBridgeConfig = chartBridgeConfig,
            aiConfig = aiConfig,
            defaultUsername = settingsObj.optString("defaultUsername", defaultSettings.defaultUsername)
                .trim().take(24).ifEmpty { "房主" },
            fairRoundRobinEnabled = settingsObj.optBoolean("fairRoundRobinEnabled", defaultSettings.fairRoundRobinEnabled),
            lanServerPort = settingsObj.optInt("lanServerPort", defaultSettings.lanServerPort).coerceIn(1024, 65535),
            lanRoomPasscode = settingsObj.optString("lanRoomPasscode", "").trim().take(12),
            lanAutoStart = settingsObj.optBoolean("lanAutoStart", defaultSettings.lanAutoStart),
            subtitleFontSizeSp = settingsObj.optDouble("subtitleFontSizeSp", defaultSettings.subtitleFontSizeSp.toDouble())
                .toFloat().coerceIn(16f, 44f),
            hdForceMode = settingsObj.optBoolean("hdForceMode", defaultSettings.hdForceMode),
            uiScale = settingsObj.optDouble("uiScale", defaultSettings.uiScale.toDouble())
                .toFloat().coerceIn(0.70f, 1.10f),
            themeAppearanceMode = appearance,
            activeStylePackId = settingsObj.optString("activeStylePackId", StylePackManager.DEFAULT_PACK_ID)
                .ifBlank { StylePackManager.DEFAULT_PACK_ID },
            customStylePacksJson = settingsObj.optString("customStylePacksJson", ""),
            styleVisualTuningJson = settingsObj.optString("styleVisualTuningJson", ""),
            musicPlaybackSchedule = musicSchedule,
            githubReleaseRepo = settingsObj.optString("githubReleaseRepo", "").trim()
                .ifBlank { AppSettings.DEFAULT_GITHUB_RELEASE_REPO }
        )

        val servers = mutableListOf<MediaServerEntity>()
        val serversArr = root.optJSONArray("servers")
        if (serversArr != null) {
            for (i in 0 until serversArr.length()) {
                val obj = serversArr.optJSONObject(i) ?: continue
                val baseUrl = obj.optString("baseUrl", "").trim()
                if (baseUrl.isBlank()) continue
                val proto = runCatching {
                    ProtocolMode.valueOf(obj.optString("protocolMode", ProtocolMode.OPENLIST_AUTO.name)).name
                }.getOrDefault(ProtocolMode.OPENLIST_AUTO.name)
                servers += MediaServerEntity(
                    id = 0L,
                    name = obj.optString("name", "OpenList 曲库").ifBlank { "OpenList 曲库" },
                    baseUrl = baseUrl,
                    webDavPath = obj.optString("webDavPath", "/dav").trim().ifEmpty { "/dav" },
                    rootFolder = obj.optString("rootFolder", "/").trim().ifEmpty { "/" },
                    username = obj.optString("username", "").trim(),
                    password = obj.optString("password", ""),
                    token = obj.optString("token", "").trim(),
                    protocolMode = proto,
                    isActive = obj.optBoolean("isActive", i == 0)
                )
            }
        }

        return ConfigBackupBundle(
            settings = settings,
            servers = servers,
            exportedAt = root.optLong("exportedAt", System.currentTimeMillis()),
            schemaVersion = root.optInt("schemaVersion", ConfigBackupBundle.SCHEMA_VERSION)
        )
    }

    private fun deriveAppKey(password: String, salt: ByteArray): ByteArray {
        val combinedSalt = ByteArray(APP_SALT_PEPPER.size + salt.size)
        System.arraycopy(APP_SALT_PEPPER, 0, combinedSalt, 0, APP_SALT_PEPPER.size)
        System.arraycopy(salt, 0, combinedSalt, APP_SALT_PEPPER.size, salt.size)
        return pbkdf2HmacSha256(
            password = password.toByteArray(Charsets.UTF_8),
            salt = combinedSalt,
            iterations = PBKDF2_ITERATIONS,
            keyLengthBytes = KEY_BYTES
        )
    }

    /**
     * Pure RFC 2898 PBKDF2-HMAC-SHA256 using `HmacSHA256` so it works identically on Android API 24+ and JVM.
     */
    private fun pbkdf2HmacSha256(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val hashLen = mac.macLength
        val blockCount = (keyLengthBytes + hashLen - 1) / hashLen
        val output = ByteArray(blockCount * hashLen)
        val intBuf = ByteBuffer.allocate(4)

        for (block in 1..blockCount) {
            intBuf.clear()
            intBuf.putInt(block)
            mac.reset()
            mac.update(salt)
            mac.update(intBuf.array())
            var u = mac.doFinal()
            val t = u.copyOf()
            for (i in 2..iterations) {
                mac.reset()
                u = mac.doFinal(u)
                for (j in t.indices) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            System.arraycopy(t, 0, output, (block - 1) * hashLen, hashLen)
        }
        return output.copyOf(keyLengthBytes)
    }

    private fun gzipCompress(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(data) }
        return out.toByteArray()
    }

    private fun gzipDecompress(data: ByteArray): ByteArray {
        GZIPInputStream(ByteArrayInputStream(data)).use { return it.readBytes() }
    }
}
