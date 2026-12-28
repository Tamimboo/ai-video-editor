package com.aivideoeditor.agent

import com.aivideoeditor.timeline.BuiltInStylePacks
import com.aivideoeditor.timeline.Clip
import com.aivideoeditor.timeline.CommandResult
import com.aivideoeditor.timeline.CreatedBy
import com.aivideoeditor.timeline.DefaultTimelineEngine
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.timeline.Track
import com.aivideoeditor.timeline.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentCoreTest {
    private fun project(locked: Boolean = false): Project {
        val clip = Clip(
            id = "c1", sourceId = "m1", sourceInMs = 0L, sourceOutMs = 60_000L,
            startMs = 0L, locked = locked,
        )
        return Project(
            id = "p1", name = "Test",
            tracks = listOf(
                Track("v1", TrackType.VIDEO, clips = listOf(clip)),
                Track("s1", TrackType.SUBTITLE),
                Track("mu1", TrackType.MUSIC),
                Track("o1", TrackType.OVERLAY),
            ),
        )
    }

    @Test
    fun parserStripsFencesAndMapsTools() {
        val plan = PlanParser.parse(
            """
            এখানে plan:
            ```json
            {"stage":"Fine","summary":"speed","actions":[
              {"tool":"set_speed","args":{"clipId":"c1","speed":1.5},"reason":"fast","confidence":0.9},
              {"tool":"add_captions","args":{"trackId":"s1","captions":[{"text":"হ্যালো","startMs":0,"endMs":2000}]},"confidence":0.8}
            ],"questions":[]}
            ```
            """.trimIndent(),
        ) { "id1" }
        assertEquals(2, plan.commands.size)
        assertTrue(plan.parseErrors.isEmpty())
    }

    @Test
    fun unknownToolAndBadArgsAreParseErrorsNotCommands() {
        val plan = PlanParser.parse(
            """{"stage":"Rough","summary":"","actions":[
              {"tool":"hack_everything","args":{},"confidence":0.99},
              {"tool":"set_speed","args":{"clipId":"c1"},"confidence":0.9}
            ],"questions":[]}""",
        )
        assertEquals(0, plan.commands.size)
        assertEquals(2, plan.parseErrors.size)
    }

    @Test
    fun invalidRoundAppliesNothing() {
        val engine = DefaultTimelineEngine()
        val plan = PlanParser.parse(
            """{"stage":"Rough","summary":"","actions":[
              {"tool":"set_speed","args":{"clipId":"c1","speed":1.5},"confidence":0.9},
              {"tool":"delete_clip","args":{"clipId":"missing"},"confidence":0.9}
            ],"questions":[]}""",
        )
        val result = engine.applyRound(project(), plan.commands, "round1")
        assertTrue(result is CommandResult.Rejected)
    }

    @Test
    fun lockedClipAndLowConfidenceAreRejected() {
        val engine = DefaultTimelineEngine()
        val lockedPlan = PlanParser.parse(
            """{"actions":[{"tool":"set_speed","args":{"clipId":"c1","speed":2},"confidence":0.9}]}""",
        )
        assertTrue(engine.applyRound(project(locked = true), lockedPlan.commands, "r") is CommandResult.Rejected)

        val lowPlan = PlanParser.parse(
            """{"actions":[{"tool":"set_speed","args":{"clipId":"c1","speed":2},"confidence":0.3}]}""",
        )
        assertTrue(engine.applyRound(project(), lowPlan.commands, "r") is CommandResult.Rejected)
    }

    @Test
    fun fakePlannerCutsSilenceFromTheEnd() {
        val plan = FakePlanner.plan(
            "নীরব অংশ কাটো", project(),
            silence = listOf(SilenceRange(1_000L, 2_000L), SilenceRange(5_000L, 7_000L)),
        )
        assertEquals(2, plan.commands.size)
        val engine = DefaultTimelineEngine()
        val result = engine.applyRound(project(), plan.commands, "round-silence")
        assertTrue(result is CommandResult.Applied)
        val applied = (result as CommandResult.Applied).project
        assertEquals(57_000L, applied.durationMs)
        // One undo reverts the whole AI round.
        assertEquals(60_000L, engine.undo(applied)?.durationMs)
    }

    @Test
    fun fakePlannerSpeedAndUnknownInstruction() {
        val speed = FakePlanner.plan("speed 1.5 করো", project())
        assertEquals(1, speed.commands.size)
        val unknown = FakePlanner.plan("সিনেমার মতো বানাও", project())
        assertTrue(unknown.commands.isEmpty())
        assertTrue(unknown.questions.isNotEmpty())
    }

    @Test
    fun criticFlagsLowConfidenceAndDocumentaryCuts() {
        val plan = PlanParser.parse(
            """{"actions":[{"tool":"cut_range","args":{"trackId":"v1","fromMs":0,"toMs":5000},"confidence":0.4}]}""",
        )
        val issues = RuleCritic.review(plan, project(), BuiltInStylePacks.documentary)
        assertTrue(issues.size >= 2)
    }

    @Test
    fun mgToolsParseAndApply() {
        val plan = PlanParser.parse(
            """{"actions":[
              {"tool":"add_mg_title","args":{"trackId":"o1","text":"আমার ভিডিও","startMs":0,"durationMs":3000},"confidence":0.9},
              {"tool":"add_lower_third","args":{"trackId":"o1","text":"তামিম","subtext":"Editor","startMs":4000},"confidence":0.9}
            ]}""",
        )
        assertTrue(plan.parseErrors.isEmpty())
        assertEquals(2, plan.commands.size)
        val engine = DefaultTimelineEngine()
        val result = engine.applyRound(project(), plan.commands, "round-mg")
        assertTrue(result is CommandResult.Applied)
        val overlay = (result as CommandResult.Applied).project.tracks
            .first { it.type == TrackType.OVERLAY }
        assertEquals(2, overlay.clips.size)
        assertTrue(overlay.clips.all { it.mgSceneJson != null })

        val bad = PlanParser.parse(
            """{"actions":[{"tool":"add_mg_title","args":{"trackId":"o1","text":""},"confidence":0.9}]}""",
        )
        assertTrue(bad.commands.isEmpty())
        assertTrue(bad.parseErrors.isNotEmpty())
    }

    @Test
    fun fakePlannerTitleAndLowerThird() {
        val title = FakePlanner.plan("title দাও: আমার নতুন ভিডিও", project())
        assertEquals(1, title.commands.size)
        val lower = FakePlanner.plan("lower third: তামিম", project())
        assertEquals(1, lower.commands.size)
        val engine = DefaultTimelineEngine()
        assertTrue(
            engine.applyRound(project(), title.commands, "r-title") is CommandResult.Applied,
        )
    }

    @Test
    fun step14ToolsParseAndOfflinePhrases() {
        val plan = PlanParser.parse(
            """{"stage":"Polish","summary":"x","actions":[
              {"tool":"set_style_pack","args":{"stylePackId":"cinematic-v1"},"reason":"r","confidence":0.9},
              {"tool":"apply_look","args":{"lookId":"teal-orange"},"reason":"r","confidence":0.9},
              {"tool":"set_effects","args":{"clipId":"c1","effects":[{"type":"ken-burns","value":1.3}]},"reason":"r","confidence":0.9},
              {"tool":"add_transition","args":{"clipId":"c1","type":"wipe","durationMs":500},"reason":"r","confidence":0.9}
            ],"questions":[]}""",
        )
        assertEquals(4, plan.commands.size)
        assertTrue(plan.parseErrors.isEmpty())
        val engine = DefaultTimelineEngine()
        val applied = engine.applyRound(project(), plan.commands, "r14")
        assertTrue(applied is CommandResult.Applied)
        val next = (applied as CommandResult.Applied).project
        assertEquals("cinematic-v1", next.stylePackId)
        assertEquals(1920, next.widthPx)
        assertEquals("teal-orange", next.clipById("c1")?.color?.lookId)
        assertEquals(1, next.clipById("c1")?.effects?.size)

        val cinematic = FakePlanner.plan("cinematic করো", project())
        assertEquals(2, cinematic.commands.size)
        val zoom = FakePlanner.plan("zoom effect দাও", project())
        assertEquals(1, zoom.commands.size)
        val ad = FakePlanner.plan("বিজ্ঞাপন বানাও", project())
        assertEquals(1, ad.commands.size)
    }

    @Test
    fun criticWarnsAdWithoutCta() {
        val plan = FakePlanner.plan("বিজ্ঞাপন বানাও", project())
        val issues = RuleCritic.review(plan, project(), BuiltInStylePacks.advertisement)
        assertTrue(issues.any { it.contains("call to action") })
    }

    @Test
    fun promptContainsIdsToolsAndHardRules() {
        val prompt = AgentPrompt.build("ছোট করো", project(), BuiltInStylePacks.documentary)
        assertTrue(prompt.contains("c1"))
        assertTrue(prompt.contains("cut_range"))
        assertTrue(prompt.contains("add_mg_title"))
        assertTrue(prompt.contains("meaning"))
        assertTrue(CreatedBy.AI.name == "AI")
    }

    @Test
    fun step15ShapeChartToolsAndOffline() {
        val plan = PlanParser.parse(
            """{"actions":[
              {"tool":"add_shape","args":{"trackId":"o1","shape":"star","startMs":0,"durationMs":3000},"confidence":0.9},
              {"tool":"add_chart","args":{"trackId":"o1","text":"বিক্রি","chartData":"10,25,18","startMs":4000,"durationMs":4000},"confidence":0.9},
              {"tool":"add_chart","args":{"trackId":"o1","text":"x","chartData":"abc","startMs":9000},"confidence":0.9}
            ]}""",
        )
        assertEquals(2, plan.commands.size)
        assertTrue(plan.parseErrors.isNotEmpty())
        val engine = DefaultTimelineEngine()
        assertTrue(
            engine.applyRound(project(), plan.commands, "r15") is CommandResult.Applied,
        )
        val chart = FakePlanner.plan("chart: 5,10,15", project())
        assertEquals(1, chart.commands.size)
        val star = FakePlanner.plan("তারা shape দাও", project())
        assertEquals(1, star.commands.size)
        val noData = FakePlanner.plan("chart বানাও", project())
        assertTrue(noData.commands.isEmpty())
        assertTrue(noData.questions.isNotEmpty())
    }

    @Test
    fun effectsRoundToolsAndOfflinePhrases() {
        // set_effects accepts the new types and stacks them.
        val plan = PlanParser.parse(
            """{"actions":[{"tool":"set_effects","args":{"clipId":"c1","effects":[
              {"type":"blur-approx","value":0.5},{"type":"letterbox"},
              {"type":"bounce"},{"type":"invert"}]},"confidence":0.9}]}""",
        )
        assertEquals(1, plan.commands.size)
        assertTrue(plan.parseErrors.isEmpty())
        val engine = DefaultTimelineEngine()
        val applied = engine.applyRound(project(), plan.commands, "r-fx")
        assertTrue(applied is CommandResult.Applied)
        assertEquals(
            4,
            (applied as CommandResult.Applied).project.clipById("c1")?.effects?.size,
        )
        // Offline phrases for the new effects.
        for (phrase in listOf(
            "blur দাও", "glow effect", "invert করো", "letterbox দাও",
            "bounce effect", "spin ধীরে", "ঝাপসা করো", "flash দাও",
        )) {
            val offline = FakePlanner.plan(phrase, project())
            assertEquals(phrase, 1, offline.commands.size)
        }
        assertTrue(AgentPrompt.TOOL_SCHEMA.contains("blur-approx"))
        assertTrue(AgentPrompt.TOOL_SCHEMA.contains("letterbox"))
    }
}
