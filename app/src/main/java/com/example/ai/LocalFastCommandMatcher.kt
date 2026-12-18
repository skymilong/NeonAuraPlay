package com.example.ai

enum class FastKtvCommand(val label: String) {
    NEXT_SONG("切歌"),
    PAUSE("暂停播放"),
    RESUME("继续播放"),
    REPLAY("重唱本首"),
    TOGGLE_VOCAL("切换原唱/伴奏"),
    VOLUME_UP("调高音量"),
    VOLUME_DOWN("调低音量"),
    MUTE("静音"),
    FULLSCREEN("全屏舞台"),
    EXIT_FULLSCREEN("退出全屏")
}

object LocalFastCommandMatcher {

    private val punctuationRegex = Regex("[\\s,，。！？!?、·~]+")

    /**
     * Checks if the utterance contains the configured wake word (e.g. "星幕" / "小幕").
     * Returns the remaining command text after the wake word, or null if not matched.
     */
    fun extractAfterWakeWord(rawText: String, wakeWord: String): String? {
        val cleaned = rawText.trim()
        val kw = wakeWord.trim().ifEmpty { "星幕" }
        val aliases = buildList {
            add(kw)
            if (kw == "星幕") {
                add("小幕")
                add("新幕")
                add("星木")
            }
        }
        for (alias in aliases) {
            val idx = cleaned.indexOf(alias, ignoreCase = true)
            if (idx >= 0) {
                return cleaned.substring(idx + alias.length)
                    .trimStart(' ', ',', '，', '。', '！', '!', '、', ':', '：')
                    .trim()
            }
        }
        return null
    }

    /**
     * Matches ultra-low-latency local KTV playback control commands directly on partial
     * or final speech transcripts without waiting for cloud LLM round-trips.
     *
     * Guarded against false triggers inside song search requests (e.g. "点一首叫暂停的歌").
     */
    fun matchInstantPlaybackCommand(rawText: String, wakeWord: String = "星幕"): FastKtvCommand? {
        val afterWake = extractAfterWakeWord(rawText, wakeWord)
        val candidate = (afterWake ?: rawText)
            .replace(punctuationRegex, "")
            .lowercase()

        if (candidate.isEmpty() || candidate.length > 10) return null

        // Do not intercept if user is clearly searching or ordering a song
        val searchOrderGuard = listOf("点歌", "点一首", "搜", "找", "查", "歌单", "常唱", "字幕", "歌词")
        if (searchOrderGuard.any { candidate.contains(it) }) return null

        return when {
            candidate in setOf("切歌", "下一首", "换一首", "跳过", "切下一首", "帮我切歌", "我要切歌", "下一集", "下集", "切下一集", "换下一集") ||
                candidate.endsWith("切歌") || candidate.endsWith("下一首") || candidate.endsWith("下一集") -> FastKtvCommand.NEXT_SONG

            candidate in setOf("暂停", "暂停播放", "先停一下", "停一下", "别放了", "停止播放") ||
                candidate == "停" -> FastKtvCommand.PAUSE

            candidate in setOf("继续", "继续播放", "开始播放", "恢复播放", "继续唱", "播放") -> FastKtvCommand.RESUME

            candidate in setOf("重唱", "重新唱", "重播", "从头唱", "再来一遍", "重头开始") -> FastKtvCommand.REPLAY

            candidate in setOf("伴奏", "原唱", "切换伴奏", "切伴奏", "换伴奏", "切原唱", "开伴奏", "关原唱", "开原唱", "切换原伴唱", "原唱伴奏") ->
                FastKtvCommand.TOGGLE_VOCAL

            candidate in setOf("大声点", "声音大点", "音量大点", "调大音量", "加音量", "声音大一点") ->
                FastKtvCommand.VOLUME_UP

            candidate in setOf("小声点", "声音小点", "音量小点", "调小音量", "减音量", "声音小一点") ->
                FastKtvCommand.VOLUME_DOWN

            candidate in setOf("静音", "闭麦", "关声音") -> FastKtvCommand.MUTE

            candidate in setOf("全屏", "全屏播放", "放大画面") -> FastKtvCommand.FULLSCREEN

            candidate in setOf("退出全屏", "缩小画面", "小窗") -> FastKtvCommand.EXIT_FULLSCREEN

            else -> null
        }
    }
}
