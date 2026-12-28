package com.aivideoeditor.timeline

/**
 * One editable rule file per video type. The AI reads a StylePack;
 * it does not invent rules per video. Users can edit packs later.
 */
enum class VideoType { YOUTUBE, SHORTS, DOCUMENTARY, CINEMATIC, ADVERTISEMENT }

data class StylePack(
    val id: String,
    val type: VideoType,
    val aspectWidth: Int,
    val aspectHeight: Int,
    val targetDurationMs: LongRange?,
    val pace: String,
    val structure: List<String>,
    val subtitleStyleId: String,
    val musicRule: String,
    val graphicsRule: String,
    val qcChecks: List<String>,
    val hardRules: List<String> = emptyList(),
)

object BuiltInStylePacks {
    val youtube = StylePack(
        id = "youtube-v1",
        type = VideoType.YOUTUBE,
        aspectWidth = 16,
        aspectHeight = 9,
        targetDurationMs = null,
        pace = "medium",
        structure = listOf("hook", "chapters", "ending"),
        subtitleStyleId = "subtitle-clean",
        musicRule = "user music or clearly licensed (CC0) only, duck under voice",
        graphicsRule = "chapter titles, lower thirds",
        qcChecks = listOf("hook in first 30s", "speech clear", "no black frames"),
    )

    val shorts = StylePack(
        id = "shorts-v1",
        type = VideoType.SHORTS,
        aspectWidth = 9,
        aspectHeight = 16,
        targetDurationMs = 5_000L..60_000L,
        pace = "fast",
        structure = listOf("hook-2s", "payoff", "loop-ending"),
        subtitleStyleId = "subtitle-large-word-highlight",
        musicRule = "user music or clearly licensed (CC0) only",
        graphicsRule = "face-aware reframe, large subtitles",
        qcChecks = listOf("hook in first 2s", "safe area respected", "captions readable"),
    )

    val documentary = StylePack(
        id = "documentary-v1",
        type = VideoType.DOCUMENTARY,
        aspectWidth = 16,
        aspectHeight = 9,
        targetDurationMs = null,
        pace = "slow",
        structure = listOf("topic", "evidence", "interview", "conclusion"),
        subtitleStyleId = "subtitle-clean",
        musicRule = "low under speech, user music or clearly licensed (CC0) only",
        graphicsRule = "name/title lower thirds, no flashy effects",
        qcChecks = listOf("meaning preserved", "names spelled from user text"),
        hardRules = listOf("never cut in a way that changes the meaning of a statement"),
    )

    val cinematic = StylePack(
        id = "cinematic-v1",
        type = VideoType.CINEMATIC,
        aspectWidth = 239,
        aspectHeight = 100,
        targetDurationMs = null,
        pace = "moment-driven",
        structure = listOf("moments", "emotion", "ending"),
        subtitleStyleId = "subtitle-minimal",
        musicRule = "beat-matched, user music or clearly licensed (CC0) only",
        graphicsRule = "minimal titles",
        qcChecks = listOf("color consistent", "cuts on beat or emotion"),
    )

    val advertisement = StylePack(
        id = "advertisement-v1",
        type = VideoType.ADVERTISEMENT,
        aspectWidth = 16,
        aspectHeight = 9,
        targetDurationMs = 15_000L..60_000L,
        pace = "fast",
        structure = listOf("problem", "solution", "call-to-action"),
        subtitleStyleId = "subtitle-large",
        musicRule = "user music or clearly licensed (CC0) only",
        graphicsRule = "product name, price and call to action from user text",
        qcChecks = listOf("call to action present", "claims match user text"),
        hardRules = listOf("claims and prices come only from the user, never invented"),
    )

    val all: List<StylePack> = listOf(youtube, shorts, documentary, cinematic, advertisement)
}
