package com.aivideoeditor.agent

import com.aivideoeditor.timeline.AddCaptions
import com.aivideoeditor.timeline.AddClip
import com.aivideoeditor.timeline.AddMusic
import com.aivideoeditor.timeline.AddTransition
import com.aivideoeditor.timeline.ApplyLook
import com.aivideoeditor.timeline.AudioSettings
import com.aivideoeditor.timeline.Clip
import com.aivideoeditor.timeline.ColorSettings
import com.aivideoeditor.timeline.CreatedBy
import com.aivideoeditor.timeline.CutRange
import com.aivideoeditor.timeline.EffectPresets
import com.aivideoeditor.timeline.LookPresets
import com.aivideoeditor.timeline.PackRules
import com.aivideoeditor.timeline.SetEffects
import com.aivideoeditor.timeline.SetStylePack
import com.aivideoeditor.timeline.DeleteClip
import com.aivideoeditor.timeline.MgParams
import com.aivideoeditor.timeline.MgSceneJson
import com.aivideoeditor.timeline.MgTemplates
import com.aivideoeditor.timeline.MoveClip
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.timeline.SetAudio
import com.aivideoeditor.timeline.SetCaptionText
import com.aivideoeditor.timeline.SetSpeed
import com.aivideoeditor.timeline.SetTransform
import com.aivideoeditor.timeline.SplitClip
import com.aivideoeditor.timeline.StylePack
import com.aivideoeditor.timeline.TrackType
import com.aivideoeditor.timeline.Transform
import com.aivideoeditor.timeline.Transition
import com.aivideoeditor.timeline.TrimClip
import com.aivideoeditor.timeline.TimelineCommand

/**
 * Step 11 AI agent core (pure Kotlin, unit-tested).
 *
 * The model only proposes a JSON plan. Code parses it into the same
 * TimelineCommands manual mode uses, then the timeline engine
 * validates the whole round atomically: invalid, locked-clip or
 * low-confidence actions reject the round, nothing is partially
 * applied. The AI never touches video files.
 */

data class AgentAction(
    val tool: String,
    val description: String,
    val reason: String?,
    val confidence: Double?,
    val command: TimelineCommand?,
    val parseError: String? = null,
)

data class AgentPlan(
    val stage: String,
    val summary: String,
    val actions: List<AgentAction>,
    val questions: List<String>,
) {
    val commands: List<TimelineCommand> get() = actions.mapNotNull { it.command }
    val parseErrors: List<String> get() = actions.mapNotNull { it.parseError }
}

data class SilenceRange(val startMs: Long, val endMs: Long)

object ProviderPresets {
    data class Preset(val id: String, val name: String, val baseUrl: String, val modelHint: String)

    // Base URLs re-verified by web search on 2026-12-28. All speak
    // OpenAI-compatible POST {base}/chat/completions with a Bearer
    // key. Model names change often, so the user can always edit.
    val all: List<Preset> = listOf(
        Preset("gemini", "Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash"),
        Preset("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
        Preset("openai", "OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
        Preset("groq", "Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
        Preset("together", "Together", "https://api.together.xyz/v1", "meta-llama/Llama-3.3-70B-Instruct-Turbo"),
        Preset("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
        Preset("custom", "Custom API", "", ""),
    )
}

object AgentPrompt {
    const val TOOL_SCHEMA: String = """
Tools (use ONLY these; times are milliseconds on the timeline):
- cut_range {trackId, fromMs, toMs} remove a range, later clips shift left
- split_clip {clipId, atMs}
- move_clip {clipId, toTrackId, toStartMs}
- trim_clip {clipId, newSourceInMs, newSourceOutMs, newStartMs}
- delete_clip {clipId}
- set_speed {clipId, speed} speed 0.25..4
- add_transition {clipId, type, durationMs} type: fade, dissolve, slide, zoom, wipe, dip-to-black
- set_style_pack {stylePackId} one of youtube-v1, shorts-v1, documentary-v1, cinematic-v1, cinematic-169-v1, advertisement-v1, advertisement-square-v1, advertisement-vertical-v1
- set_effects {clipId, effects:[{type, value}]} type: ken-burns (zoom 1..1.6), zoom-out (0..0.6), pan-left, pan-right, shake, bounce, spin-slow, blur-approx, glow, vignette, grain, mono-fx, warm-fx, cool-fx, vivid-fx, faded-fx, invert, letterbox, border-frame, flash, fade-in, fade-out (value 0..1 unless noted); several effects can stack; empty list removes effects
- add_music {trackId, sourceId, startMs, sourceInMs, sourceOutMs} sourceId must be an imported media id
- add_captions {trackId, captions:[{text, startMs, endMs}]}
- apply_look {clipId (optional, omit for all video), lookId, saturation, temperature, exposure, contrast} lookId: natural, warm, cool, mono, teal-orange, vivid, faded-film; values -1..1
- set_transform {clipId, scale, rotationDegrees, opacity, cropLeftFraction, cropTopFraction, cropRightFraction, cropBottomFraction}
- set_audio {clipId, volume (0..1.5), fadeInMs, fadeOutMs, duckUnderVoice}
- set_caption_text {clipId, text}
- add_mg_title {trackId, text, subtext, startMs, durationMs} motion-graphics title on overlay track
- add_lower_third {trackId, text (name), subtext (role), startMs, durationMs}
- add_shape {trackId, shape (rect|circle|line|triangle|star), text, startMs, durationMs}
- add_chart {trackId, text (title), chartData (comma numbers from user only), startMs, durationMs}
Never touch locked clips. Never invent clip ids, track ids, prices or claims.
"""

    fun projectSummary(
        project: Project,
        silence: List<SilenceRange> = emptyList(),
        shotTimesMs: List<Long> = emptyList(),
    ): String = buildString {
        appendLine("Project: ${project.name}, ${project.widthPx}x${project.heightPx}, duration ${project.durationMs}ms")
        for (track in project.tracks) {
            appendLine("Track ${track.id} type=${track.type} locked=${track.locked} clips=${track.clips.size}")
            for (clip in track.clips.sortedBy { it.startMs }) {
                appendLine(
                    "  clip ${clip.id} source=${clip.sourceId} start=${clip.startMs} end=${clip.endMs} " +
                        "sourceIn=${clip.sourceInMs} sourceOut=${clip.sourceOutMs} speed=${clip.speed} " +
                        "locked=${clip.locked}" + (clip.text?.let { " text=\"${it.take(80)}\"" } ?: ""),
                )
            }
        }
        if (silence.isNotEmpty()) {
            appendLine("Silence ranges (ms): " + silence.joinToString { "[${it.startMs},${it.endMs}]" })
        }
        if (shotTimesMs.isNotEmpty()) {
            appendLine("Shot change candidates (ms): " + shotTimesMs.joinToString())
        }
    }

    fun build(
        instruction: String,
        project: Project,
        stylePack: StylePack,
        silence: List<SilenceRange> = emptyList(),
        shotTimesMs: List<Long> = emptyList(),
    ): String = """
You are the editing agent inside a mobile video editor. You edit ONLY by
proposing timeline commands; you never modify video files.
Stage flow: Log -> Story -> Rough -> Fine -> Polish -> QC. Pick the stage
that fits the instruction.
Style pack ${stylePack.id}: pace=${stylePack.pace}, structure=${stylePack.structure},
music: ${stylePack.musicRule}; graphics: ${stylePack.graphicsRule};
QC: ${stylePack.qcChecks}; hard rules: ${stylePack.hardRules}.
$TOOL_SCHEMA
Reply with ONLY one JSON object, no markdown, in this shape:
{"stage":"Rough","summary":"one line","actions":[{"tool":"cut_range","args":{},"reason":"why","confidence":0.9}],"questions":[]}
If unsure or confidence is low, put a question in "questions" and keep actions empty.
Use clip/track ids exactly as given below.

PROJECT
${projectSummary(project, silence, shotTimesMs)}
USER INSTRUCTION
$instruction
""".trimIndent()

    fun criticPrompt(instruction: String, planJson: String, stylePack: StylePack): String = """
You are a QC critic for a video edit plan. Check it against the user
instruction and style pack ${stylePack.id} (hard rules: ${stylePack.hardRules};
QC: ${stylePack.qcChecks}). Reply ONLY JSON:
{"issues":["..."],"ok":true}
Instruction: $instruction
Plan: $planJson
""".trimIndent()
}

object PlanParser {
    /** Tolerant: strips code fences and surrounding prose. */
    fun extractJson(text: String): String {
        var t = text.trim()
        t = t.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val start = t.indexOf('{')
        val end = t.lastIndexOf('}')
        require(start >= 0 && end > start) { "মডেলের উত্তরে JSON পাওয়া যায়নি" }
        return t.substring(start, end + 1)
    }

    fun parse(text: String, idGen: () -> String = { "ai-${System.nanoTime()}" }): AgentPlan {
        val root = MiniJson.parse(extractJson(text)) as? Map<*, *>
            ?: throw IllegalArgumentException("Plan JSON object নয়")
        val stage = root["stage"] as? String ?: "Rough"
        val summary = root["summary"] as? String ?: ""
        val questions = (root["questions"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val rawActions = root["actions"] as? List<*> ?: emptyList<Any?>()
        val actions = rawActions.map { raw ->
            val a = raw as? Map<*, *>
            if (a == null) {
                AgentAction("?", "ভুল action", null, null, null, "action object নয়")
            } else {
                val tool = a["tool"] as? String ?: "?"
                val reason = a["reason"] as? String
                val confidence = (a["confidence"] as? Number)?.toDouble()
                @Suppress("UNCHECKED_CAST")
                val args = (a["args"] as? Map<String, Any?>) ?: emptyMap()
                try {
                    val command = toCommand(tool, args, reason, confidence, idGen)
                    AgentAction(tool, describe(tool, args), reason, confidence, command)
                } catch (e: Exception) {
                    AgentAction(tool, describe(tool, args), reason, confidence, null, e.message ?: "ভুল args")
                }
            }
        }
        return AgentPlan(stage, summary, actions, questions)
    }

    private fun describe(tool: String, args: Map<String, Any?>): String =
        tool + " " + args.entries.joinToString(", ") { "${it.key}=${it.value}" }.take(120)

    private fun str(args: Map<String, Any?>, key: String): String =
        args[key] as? String ?: throw IllegalArgumentException("$key (string) দরকার")

    private fun long(args: Map<String, Any?>, key: String): Long =
        (args[key] as? Number)?.toLong() ?: throw IllegalArgumentException("$key (number) দরকার")

    private fun dbl(args: Map<String, Any?>, key: String, default: Double? = null): Double =
        (args[key] as? Number)?.toDouble() ?: default
            ?: throw IllegalArgumentException("$key (number) দরকার")

    private fun toCommand(
        tool: String,
        args: Map<String, Any?>,
        reason: String?,
        confidence: Double?,
        idGen: () -> String,
    ): TimelineCommand {
        val actor = CreatedBy.AI
        return when (tool) {
            "cut_range" -> CutRange(str(args, "trackId"), long(args, "fromMs"), long(args, "toMs"), actor, reason, confidence)
            "split_clip" -> SplitClip(str(args, "clipId"), long(args, "atMs"), actor, reason, confidence)
            "move_clip" -> MoveClip(str(args, "clipId"), str(args, "toTrackId"), long(args, "toStartMs"), actor, reason, confidence)
            "trim_clip" -> TrimClip(
                str(args, "clipId"), long(args, "newSourceInMs"),
                long(args, "newSourceOutMs"), long(args, "newStartMs"), actor, reason, confidence,
            )
            "delete_clip" -> DeleteClip(str(args, "clipId"), actor, reason, confidence)
            "set_speed" -> SetSpeed(str(args, "clipId"), dbl(args, "speed"), actor, reason, confidence)
            "add_transition" -> AddTransition(
                str(args, "clipId"),
                Transition(args["type"] as? String ?: "fade", long(args, "durationMs")),
                actor, reason, confidence,
            )
            "add_music" -> AddMusic(
                str(args, "trackId"),
                Clip(
                    id = idGen(), sourceId = str(args, "sourceId"),
                    sourceInMs = (args["sourceInMs"] as? Number)?.toLong() ?: 0L,
                    sourceOutMs = long(args, "sourceOutMs"),
                    startMs = long(args, "startMs"), createdBy = actor,
                ),
                actor, reason, confidence,
            )
            "add_captions" -> {
                val captions = args["captions"] as? List<*>
                    ?: throw IllegalArgumentException("captions list দরকার")
                val clips = captions.map { raw ->
                    val c = raw as? Map<*, *> ?: throw IllegalArgumentException("caption object নয়")
                    val start = (c["startMs"] as? Number)?.toLong()
                        ?: throw IllegalArgumentException("caption startMs দরকার")
                    val end = (c["endMs"] as? Number)?.toLong()
                        ?: throw IllegalArgumentException("caption endMs দরকার")
                    require(end > start) { "caption endMs startMs-এর পরে হতে হবে" }
                    Clip(
                        id = idGen(), sourceId = "caption",
                        sourceInMs = 0L, sourceOutMs = end - start, startMs = start,
                        createdBy = actor, text = c["text"] as? String ?: "",
                    )
                }
                AddCaptions(str(args, "trackId"), clips, actor, reason, confidence)
            }
            "apply_look" -> {
                // Step 14: a named look fills preset values; explicit
                // numbers in args override the preset.
                val preset = LookPresets.byId(args["lookId"] as? String)?.color
                ApplyLook(
                    args["clipId"] as? String,
                    ColorSettings(
                        lookId = args["lookId"] as? String,
                        exposure = dbl(args, "exposure", preset?.exposure ?: 0.0),
                        contrast = dbl(args, "contrast", preset?.contrast ?: 0.0),
                        saturation = dbl(args, "saturation", preset?.saturation ?: 0.0),
                        temperature = dbl(args, "temperature", preset?.temperature ?: 0.0),
                    ),
                    actor, reason, confidence,
                )
            }
            "set_style_pack" -> SetStylePack(str(args, "stylePackId"), actor, reason, confidence)
            "set_effects" -> {
                val raw = args["effects"] as? List<*>
                    ?: throw IllegalArgumentException("effects list দরকার")
                val effects = raw.map { item ->
                    val e = item as? Map<*, *>
                        ?: throw IllegalArgumentException("effect object নয়")
                    val type = e["type"] as? String
                        ?: throw IllegalArgumentException("effect type দরকার")
                    EffectPresets.make(type, idGen(), (e["value"] as? Number)?.toDouble())
                        ?: throw IllegalArgumentException("অজানা effect: $type")
                }
                SetEffects(str(args, "clipId"), effects, actor, reason, confidence)
            }
            "set_transform" -> SetTransform(
                str(args, "clipId"),
                Transform(
                    scale = dbl(args, "scale", 1.0),
                    rotationDegrees = dbl(args, "rotationDegrees", 0.0),
                    opacity = dbl(args, "opacity", 1.0),
                    cropLeftFraction = dbl(args, "cropLeftFraction", 0.0),
                    cropTopFraction = dbl(args, "cropTopFraction", 0.0),
                    cropRightFraction = dbl(args, "cropRightFraction", 0.0),
                    cropBottomFraction = dbl(args, "cropBottomFraction", 0.0),
                ),
                actor, reason, confidence,
            )
            "set_audio" -> SetAudio(
                str(args, "clipId"),
                AudioSettings(
                    volume = dbl(args, "volume", 1.0),
                    fadeInMs = (args["fadeInMs"] as? Number)?.toLong() ?: 0L,
                    fadeOutMs = (args["fadeOutMs"] as? Number)?.toLong() ?: 0L,
                    duckUnderVoice = args["duckUnderVoice"] as? Boolean ?: false,
                ),
                actor, reason, confidence,
            )
            "set_caption_text" -> SetCaptionText(str(args, "clipId"), str(args, "text"), actor, reason, confidence)
            "add_mg_title", "add_lower_third", "add_shape", "add_chart" -> {
                val isLower = tool == "add_lower_third"
                val duration = (args["durationMs"] as? Number)?.toLong()
                    ?: if (isLower) 4_000L else 3_000L
                require(duration in 500L..30_000L) { "durationMs 500..30000 হতে হবে" }
                val text = args["text"] as? String ?: ""
                require(text.isNotBlank() || tool == "add_shape") {
                    "text ফাঁকা হতে পারবে না"
                }
                val chartData = args["chartData"] as? String ?: ""
                if (tool == "add_chart") {
                    require(
                        com.aivideoeditor.timeline.Mg2.parseChartData(chartData)
                            .isNotEmpty(),
                    ) { "chartData-তে সংখ্যা লাগবে (ব্যবহারকারীর দেওয়া)" }
                }
                val shapeKind = args["shape"] as? String ?: "rect"
                require(
                    shapeKind in com.aivideoeditor.timeline.Mg2.shapeKinds,
                ) { "অজানা shape: $shapeKind" }
                val params = MgParams(
                    templateId = when (tool) {
                        "add_lower_third" -> MgTemplates.LOWER_THIRD
                        "add_shape" -> MgTemplates.SHAPE
                        "add_chart" -> MgTemplates.CHART
                        else -> MgTemplates.TITLE
                    },
                    text = text,
                    subtext = args["subtext"] as? String ?: "",
                    position = if (isLower) "lower" else "center",
                    durationMs = duration,
                    shapeKind = shapeKind,
                    chartData = chartData,
                )
                val clipId = idGen()
                val scene = MgTemplates.buildScene("scene-$clipId", params)
                AddClip(
                    str(args, "trackId"),
                    Clip(
                        id = clipId, sourceId = "mg",
                        sourceInMs = 0L, sourceOutMs = duration,
                        startMs = (args["startMs"] as? Number)?.toLong() ?: 0L,
                        createdBy = actor, text = text,
                        motionGraphicsSceneId = scene.id,
                        mgSceneJson = MgSceneJson.encode(scene, params),
                    ),
                    actor, reason, confidence,
                )
            }
            else -> throw IllegalArgumentException("অজানা tool: $tool")
        }
    }
}

/** Local rule critic; also used when no API key is set. */
object RuleCritic {
    fun review(plan: AgentPlan, project: Project, stylePack: StylePack): List<String> {
        val issues = mutableListOf<String>()
        if (plan.actions.isEmpty() && plan.questions.isEmpty()) {
            issues += "Plan-এ কোনো কাজ নেই।"
        }
        for (action in plan.actions) {
            val confidence = action.confidence
            if (confidence != null && confidence < 0.5) {
                issues += "${action.tool}: আত্মবিশ্বাস কম (${(confidence * 100).toInt()}%), তোমার সিদ্ধান্ত দরকার।"
            }
            when (val command = action.command) {
                is DeleteClip -> {
                    val clip = project.clipById(command.clipId)
                    if (clip != null && clip.durationMs > project.durationMs / 2 && project.durationMs > 0) {
                        issues += "একটা বড় clip (অর্ধেকের বেশি) মোছা হচ্ছে—নিশ্চিত তো?"
                    }
                }
                is SetSpeed -> if (command.speed > 2.5 || command.speed < 0.4) {
                    issues += "Speed ${command.speed}x অনেক বেশি/কম, কথা বোঝা কঠিন হতে পারে।"
                }
                is CutRange -> {
                    if (stylePack.type.name == "DOCUMENTARY") {
                        issues += "Documentary: কাটায় বক্তব্যের অর্থ বদলাচ্ছে কি না নিজে যাচাই করো।"
                    }
                    if (command.toMs - command.fromMs > 30_000L) {
                        issues += "একবারে ৩০ সেকেন্ডের বেশি কাটা হচ্ছে।"
                    }
                }
                else -> Unit
            }
        }
        val target = stylePack.targetDurationMs
        if (target != null && project.durationMs > target.last) {
            issues += "${stylePack.id}: এখন ${project.durationMs / 1000}s, লক্ষ্য সর্বোচ্চ ${target.last / 1000}s।"
        }
        // Step 14 pack rules: ad length/CTA, documentary meaning,
        // cinematic colour consistency (hasCallToAction approximated
        // by an ad-cta graphics clip already on the timeline).
        val hasCta = project.tracks.flatMap { it.clips }.any { clip ->
            clip.mgSceneJson?.contains("mg1-ad-cta") == true
        } || plan.actions.any { it.tool == "add_mg_title" }
        issues += PackRules.warnings(stylePack, project.durationMs, hasCta)
            .filter { warning -> issues.none { it == warning } }
        return issues
    }
}

/**
 * Offline test planner: understands a few plain instructions so the
 * whole pipeline (plan -> validate -> apply -> undo) can be tested
 * without any API key. It is not a replacement for a real model.
 */
object FakePlanner {
    /** Offline keyword -> effect type (English + Bengali). */
    private fun effectTypeFor(text: String): String? = when {
        "zoom out" in text || "zoom-out" in text -> EffectPresets.ZOOM_OUT
        "pan left" in text || "বামে pan" in text -> EffectPresets.PAN_LEFT
        "pan right" in text || "ডানে pan" in text || "pan" in text -> EffectPresets.PAN_RIGHT
        "blur" in text || "ঝাপসা" in text -> EffectPresets.BLUR
        "glow" in text || "আলোর ঝলক" in text -> EffectPresets.GLOW
        "invert" in text || "রঙ উল্টো" in text -> EffectPresets.INVERT
        "letterbox" in text || "কালো বার" in text -> EffectPresets.LETTERBOX
        "bounce" in text || "লাফ" in text -> EffectPresets.BOUNCE
        "spin" in text || "ধীরে ঘোর" in text -> EffectPresets.SPIN_SLOW
        "shake" in text || "কাঁপ" in text -> EffectPresets.SHAKE
        "grain" in text -> EffectPresets.GRAIN
        "flash" in text || "ঝলক" in text -> EffectPresets.FLASH
        "border" in text || "ফ্রেম দাও" in text -> EffectPresets.BORDER_FRAME
        "fade in" in text || "fade-in" in text -> EffectPresets.FADE_IN
        "fade out" in text || "fade-out" in text -> EffectPresets.FADE_OUT
        "mono effect" in text -> EffectPresets.MONO_FX
        "warm effect" in text -> EffectPresets.WARM_FX
        "cool effect" in text -> EffectPresets.COOL_FX
        "vivid effect" in text -> EffectPresets.VIVID_FX
        "faded" in text -> EffectPresets.FADED_FX
        else -> null
    }

    fun plan(
        instruction: String,
        project: Project,
        silence: List<SilenceRange> = emptyList(),
        idGen: () -> String = { "ai-${System.nanoTime()}" },
    ): AgentPlan {
        val text = instruction.lowercase()
        val videoTrack = project.tracks.firstOrNull { it.type == TrackType.VIDEO }
        val firstVideo = videoTrack?.clips?.minByOrNull { it.startMs }
        val actions = mutableListOf<AgentAction>()
        val questions = mutableListOf<String>()

        fun add(tool: String, description: String, command: TimelineCommand) {
            actions += AgentAction(tool, description, "offline test planner", 0.9, command)
        }

        when {
            ("নীরব" in text || "silence" in text || "চুপ" in text) -> {
                if (videoTrack == null || silence.isEmpty()) {
                    questions += "নীরব অংশের তথ্য নেই। আগে Subtitle tab-এ বিশ্লেষণ চালাও।"
                } else {
                    // Cut from the end so earlier ranges keep their times.
                    for (range in silence.sortedByDescending { it.startMs }) {
                        add(
                            "cut_range", "নীরব অংশ কাটো ${range.startMs}-${range.endMs}ms",
                            CutRange(videoTrack.id, range.startMs, range.endMs, CreatedBy.AI, "silence", 0.9),
                        )
                    }
                }
            }
            "speed" in text || "গতি" in text -> {
                val speed = Regex("(\\d+(\\.\\d+)?)").find(text)?.groupValues?.get(1)?.toDoubleOrNull() ?: 1.5
                if (firstVideo == null) questions += "Video clip নেই।"
                else add("set_speed", "Speed ${speed}x", SetSpeed(firstVideo.id, speed, CreatedBy.AI, "speed", 0.9))
            }
            "lower third" in text || "নাম দাও" in text || "পরিচিতি" in text -> {
                val overlay = project.tracks.firstOrNull { it.type == TrackType.OVERLAY }
                val name = instruction.substringAfter(":", "").trim()
                    .ifEmpty { "নাম" }
                if (overlay == null) questions += "Overlay track নেই।"
                else {
                    val params = MgParams(
                        templateId = MgTemplates.LOWER_THIRD, text = name,
                        position = "lower", durationMs = 4_000L,
                    )
                    val clipId = idGen()
                    val scene = MgTemplates.buildScene("scene-$clipId", params)
                    add(
                        "add_lower_third", "Lower third: $name",
                        AddClip(
                            overlay.id,
                            Clip(
                                id = clipId, sourceId = "mg", sourceInMs = 0L,
                                sourceOutMs = 4_000L, startMs = 0L,
                                createdBy = CreatedBy.AI, text = name,
                                motionGraphicsSceneId = scene.id,
                                mgSceneJson = MgSceneJson.encode(scene, params),
                            ),
                            CreatedBy.AI, "lower third", 0.9,
                        ),
                    )
                }
            }
            "chart" in text || "গ্রাফ" in text -> {
                val overlay = project.tracks.firstOrNull { it.type == TrackType.OVERLAY }
                val data = instruction.substringAfter(":", "").trim()
                if (overlay == null) questions += "Overlay track নেই।"
                else if (com.aivideoeditor.timeline.Mg2.parseChartData(data).isEmpty()) {
                    questions += "Chart-এর সংখ্যা দাও, যেমন: chart: 10,25,18"
                } else {
                    val params = MgParams(
                        templateId = MgTemplates.CHART, text = "Chart",
                        chartData = data, durationMs = 4_000L,
                    )
                    val clipId = idGen()
                    val scene = MgTemplates.buildScene("scene-$clipId", params)
                    add(
                        "add_chart", "Bar chart: $data",
                        AddClip(
                            overlay.id,
                            Clip(
                                id = clipId, sourceId = "mg", sourceInMs = 0L,
                                sourceOutMs = 4_000L, startMs = 0L,
                                createdBy = CreatedBy.AI, text = "Chart",
                                motionGraphicsSceneId = scene.id,
                                mgSceneJson = MgSceneJson.encode(scene, params),
                            ),
                            CreatedBy.AI, "chart", 0.9,
                        ),
                    )
                }
            }
            "shape" in text || "তারা" in text || "বৃত্ত" in text -> {
                val overlay = project.tracks.firstOrNull { it.type == TrackType.OVERLAY }
                if (overlay == null) questions += "Overlay track নেই।"
                else {
                    val kind = when {
                        "তারা" in text || "star" in text -> "star"
                        "বৃত্ত" in text || "circle" in text -> "circle"
                        "ত্রিভুজ" in text || "triangle" in text -> "triangle"
                        else -> "rect"
                    }
                    val params = MgParams(
                        templateId = MgTemplates.SHAPE, shapeKind = kind,
                        durationMs = 3_000L,
                    )
                    val clipId = idGen()
                    val scene = MgTemplates.buildScene("scene-$clipId", params)
                    add(
                        "add_shape", "Shape: $kind",
                        AddClip(
                            overlay.id,
                            Clip(
                                id = clipId, sourceId = "mg", sourceInMs = 0L,
                                sourceOutMs = 3_000L, startMs = 0L,
                                createdBy = CreatedBy.AI, text = kind,
                                motionGraphicsSceneId = scene.id,
                                mgSceneJson = MgSceneJson.encode(scene, params),
                            ),
                            CreatedBy.AI, "shape", 0.9,
                        ),
                    )
                }
            }
            "title" in text || "শিরোনাম" in text -> {
                val overlay = project.tracks.firstOrNull { it.type == TrackType.OVERLAY }
                val title = instruction.substringAfter(":", "").trim()
                    .ifEmpty { project.name }
                if (overlay == null) questions += "Overlay track নেই।"
                else {
                    val params = MgParams(
                        templateId = MgTemplates.TITLE, text = title,
                        position = "center", durationMs = 3_000L,
                    )
                    val clipId = idGen()
                    val scene = MgTemplates.buildScene("scene-$clipId", params)
                    add(
                        "add_mg_title", "Title: $title",
                        AddClip(
                            overlay.id,
                            Clip(
                                id = clipId, sourceId = "mg", sourceInMs = 0L,
                                sourceOutMs = 3_000L, startMs = 0L,
                                createdBy = CreatedBy.AI, text = title,
                                motionGraphicsSceneId = scene.id,
                                mgSceneJson = MgSceneJson.encode(scene, params),
                            ),
                            CreatedBy.AI, "title", 0.9,
                        ),
                    )
                }
            }
            "cinematic" in text || "সিনেমাটিক" in text -> {
                add("set_style_pack", "Cinematic pack", SetStylePack("cinematic-v1", CreatedBy.AI, "pack", 0.9))
                add("apply_look", "Teal-Orange look", ApplyLook(null, LookPresets.byId("teal-orange")!!.color, CreatedBy.AI, "look", 0.9))
            }
            "documentary" in text || "ডকুমেন্টারি" in text ->
                add("set_style_pack", "Documentary pack", SetStylePack("documentary-v1", CreatedBy.AI, "pack", 0.9))
            "advertisement" in text || "বিজ্ঞাপন" in text || " ad " in " $text " ->
                add("set_style_pack", "Advertisement pack", SetStylePack("advertisement-v1", CreatedBy.AI, "pack", 0.9))
            effectTypeFor(text) != null -> {
                val type = effectTypeFor(text)!!
                if (firstVideo == null) questions += "Video clip নেই।"
                else add(
                    "set_effects",
                    "Effect: " + (EffectPresets.byType(type)?.nameBn ?: type),
                    SetEffects(
                        firstVideo.id,
                        firstVideo.effects.filter { it.type != type } +
                            EffectPresets.make(type, idGen())!!,
                        CreatedBy.AI, "effect $type", 0.9,
                    ),
                )
            }
            "zoom" in text || "ken burns" in text -> {
                if (firstVideo == null) questions += "Video clip নেই।"
                else add(
                    "set_effects", "Slow zoom (Ken Burns)",
                    SetEffects(
                        firstVideo.id,
                        listOf(EffectPresets.make(EffectPresets.KEN_BURNS, idGen())!!),
                        CreatedBy.AI, "ken burns", 0.9,
                    ),
                )
            }
            "vignette" in text -> {
                if (firstVideo == null) questions += "Video clip নেই।"
                else add(
                    "set_effects", "Vignette",
                    SetEffects(
                        firstVideo.id,
                        listOf(EffectPresets.make(EffectPresets.VIGNETTE, idGen())!!),
                        CreatedBy.AI, "vignette", 0.9,
                    ),
                )
            }
            "vivid" in text || "ঝকঝকে" in text -> add(
                "apply_look", "Vivid look",
                ApplyLook(null, LookPresets.byId("vivid")!!.color, CreatedBy.AI, "vivid", 0.9),
            )
            "mono" in text || "সাদা-কালো" in text || "black" in text -> add(
                "apply_look", "Mono look",
                ApplyLook(null, ColorSettings(lookId = "mono", saturation = -1.0), CreatedBy.AI, "mono", 0.9),
            )
            "warm" in text || "উষ্ণ" in text -> add(
                "apply_look", "Warm look",
                ApplyLook(null, ColorSettings(lookId = "warm", temperature = 0.3, saturation = 0.1), CreatedBy.AI, "warm", 0.9),
            )
            "cool" in text || "ঠান্ডা" in text -> add(
                "apply_look", "Cool look",
                ApplyLook(null, ColorSettings(lookId = "cool", temperature = -0.3), CreatedBy.AI, "cool", 0.9),
            )
            "fade" in text || "ফেড" in text -> {
                if (firstVideo == null) questions += "Video clip নেই।"
                else add(
                    "add_transition", "Fade transition",
                    AddTransition(firstVideo.id, Transition("fade", 500L), CreatedBy.AI, "fade", 0.9),
                )
            }
            "volume" in text || "শব্দ" in text || "আওয়াজ" in text -> {
                val percent = Regex("(\\d+)\\s*%").find(text)?.groupValues?.get(1)?.toDoubleOrNull()
                val volume = (percent ?: 80.0) / 100.0
                if (firstVideo == null) questions += "Video clip নেই।"
                else add(
                    "set_audio", "Volume ${(volume * 100).toInt()}%",
                    SetAudio(firstVideo.id, firstVideo.audio.copy(volume = volume), CreatedBy.AI, "volume", 0.9),
                )
            }
            "rotate" in text || "ঘোরাও" in text -> {
                if (firstVideo == null) questions += "Video clip নেই।"
                else add(
                    "set_transform", "৯০° ঘোরাও",
                    SetTransform(
                        firstVideo.id,
                        firstVideo.transform.copy(rotationDegrees = firstVideo.transform.rotationDegrees + 90.0),
                        CreatedBy.AI, "rotate", 0.9,
                    ),
                )
            }
            else -> questions += "Offline test mode এই নির্দেশ বোঝে না। API key দিয়ে আসল মডেল ব্যবহার করো, " +
                "অথবা লেখো: নীরব অংশ কাটো / speed 1.5 / mono / warm / fade / volume 80% / ঘোরাও / title দাও: আমার ভিডিও / lower third: নাম / cinematic / documentary / বিজ্ঞাপন / zoom / vignette / vivid / blur / glow / invert / letterbox / bounce / spin / shake / flash।"
        }
        return AgentPlan("Rough", "Offline test plan", actions, questions)
    }
}
