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

    // Step 14 aspect variants (same rules, different frame).
    val advertisementSquare = advertisement.copy(id = "advertisement-square-v1", aspectWidth = 1, aspectHeight = 1)
    val advertisementVertical = advertisement.copy(id = "advertisement-vertical-v1", aspectWidth = 9, aspectHeight = 16)
    val cinematic169 = cinematic.copy(id = "cinematic-169-v1", aspectWidth = 16, aspectHeight = 9)

    val all: List<StylePack> = listOf(youtube, shorts, documentary, cinematic, advertisement)
    val variants: List<StylePack> = listOf(advertisementSquare, advertisementVertical, cinematic169)
    val allWithVariants: List<StylePack> = all + variants
}

/** Step 14: all five packs usable, plus aspect variants. */
object StylePackSupport {
    fun isEnabled(pack: StylePack): Boolean = true

    /** Kept for step 13 callers/tests; now every pack is enabled. */
    fun isEnabledInStep13(pack: StylePack): Boolean = isEnabled(pack)

    fun byId(id: String?): StylePack? =
        BuiltInStylePacks.allWithVariants.firstOrNull { it.id == id }

    private fun even(value: Int): Int = if (value % 2 == 0) value else value + 1

    /** Project frame size for a pack (1920 long side, even for codecs). */
    fun projectSize(pack: StylePack): Pair<Int, Int> {
        val longSide = 1920
        val shortSide = even(longSide * minOf(pack.aspectWidth, pack.aspectHeight) /
            maxOf(pack.aspectWidth, pack.aspectHeight))
        return if (pack.aspectWidth >= pack.aspectHeight) {
            longSide to shortSide
        } else {
            shortSide to longSide
        }
    }

    /** Export size: 720 or 1080 on the short side, pack aspect kept. */
    fun exportSize(pack: StylePack, shortSidePx: Int): Pair<Int, Int> {
        val longSide = even(shortSidePx * maxOf(pack.aspectWidth, pack.aspectHeight) /
            minOf(pack.aspectWidth, pack.aspectHeight))
        return if (pack.aspectWidth >= pack.aspectHeight) {
            longSide to shortSidePx
        } else {
            shortSidePx to longSide
        }
    }

    /** Default caption text size as a fraction of frame height. */
    fun captionSizeFraction(pack: StylePack): Double = when (pack.type) {
        VideoType.SHORTS -> 0.055
        VideoType.ADVERTISEMENT -> 0.05
        VideoType.CINEMATIC -> 0.035
        else -> 0.042
    }

    /** Short Bengali guidance shown when the pack is chosen. */
    fun hintBn(pack: StylePack): String = when (pack.type) {
        VideoType.YOUTUBE ->
            "YouTube 16:9। শুরুতে hook, মাঝে chapter title (Graphics থেকে Title যোগ করো), শেষে ending।"
        VideoType.SHORTS ->
            "Shorts 9:16। প্রথম ২ সেকেন্ডেই hook রাখো, বড় subtitle দাও, নিচের ডানদিকের বোতামের জায়গা ফাঁকা রাখো।"
        VideoType.DOCUMENTARY ->
            "Documentary 16:9, ধীর গতি। বিষয় → প্রমাণ → সাক্ষাৎকার → শেষ। " +
                "কাটায় বক্তব্যের অর্থ বদলানো যাবে না; নাম lower third-এ দাও।"
        VideoType.CINEMATIC ->
            "Cinematic ${pack.aspectWidth}:${pack.aspectHeight}। মুহূর্ত আর আবেগ, " +
                "music-এর beat-এ cut, সব clip-এ একই রঙের look।"
        VideoType.ADVERTISEMENT ->
            "Advertisement ${pack.aspectWidth}:${pack.aspectHeight}, ১৫–৬০ সেকেন্ড। " +
                "সমস্যা → সমাধান → call to action। দাম/দাবি শুধু তোমার লেখা থেকে।"
    }
}
