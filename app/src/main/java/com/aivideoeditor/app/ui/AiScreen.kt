package com.aivideoeditor.app.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.aivideoeditor.agent.ActivitySummary
import com.aivideoeditor.agent.AgentAction
import com.aivideoeditor.agent.AgentPlan
import com.aivideoeditor.agent.AgentPrompt
import com.aivideoeditor.agent.FakePlanner
import com.aivideoeditor.agent.MiniJson
import com.aivideoeditor.agent.PlanParser
import com.aivideoeditor.agent.ProviderModel
import com.aivideoeditor.agent.ProviderModels
import com.aivideoeditor.agent.ProviderPresets
import com.aivideoeditor.agent.RuleCritic
import com.aivideoeditor.agent.SilenceRange
import com.aivideoeditor.app.agent.AiClient
import com.aivideoeditor.app.agent.ProviderStore
import com.aivideoeditor.app.analysis.FootageIndex
import com.aivideoeditor.app.data.ProjectJson
import com.aivideoeditor.app.data.ProjectRepository
import com.aivideoeditor.timeline.AiProviderConfig
import com.aivideoeditor.timeline.BuiltInStylePacks
import com.aivideoeditor.timeline.StylePackSupport
import com.aivideoeditor.timeline.AiVisibilityMode
import com.aivideoeditor.timeline.CommandResult
import com.aivideoeditor.timeline.DefaultTimelineEngine
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.timeline.TimelineEvent
import java.io.File
import java.util.concurrent.Executors

/**
 * Step 11 AI tab + step 12: chat, plan card with per-action
 * include/exclude, Accept/Reject, visibility modes
 * (step-by-step with Pause/Stop, automatic, direct result),
 * AI Activity feed, round history with snapshot undo/redo and
 * before/after compare. Provider settings and offline mode from
 * step 11 keep working.
 */

/** Mutable runner state for step-by-step applying (Handler-driven). */
private class StepState {
    var queue: List<AgentAction> = emptyList()
    var index: Int = 0
    var roundId: String = ""
    var beforeJson: String = ""
    var instruction: String = ""
    var paused: Boolean = false
    var stopped: Boolean = false
    var project: Project? = null
    val events: MutableList<TimelineEvent> = mutableListOf()
}
@Composable
fun AiScreen() {
    val context = LocalContext.current
    val repository = remember { ProjectRepository(context) }
    val store = remember { ProviderStore(context) }
    val engine = remember { DefaultTimelineEngine() }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val activityStore = remember { AiActivityStore(context) }
    val stepState = remember { StepState() }

    var project by remember { mutableStateOf<Project?>(null) }
    var status by remember { mutableStateOf("Project লোড হচ্ছে…") }
    var stage by remember { mutableStateOf("Analyze") }

    val saved = remember { store.load() }
    // Provider redesign: only OpenRouter + Custom. An old preset
    // (Gemini/OpenAI/...) keeps its saved URL/model/key as Custom.
    var providerId by remember {
        mutableStateOf(
            if (ProviderPresets.all.any { it.id == saved.id }) saved.id else "custom",
        )
    }
    var providerName by remember { mutableStateOf(saved.displayName) }
    var baseUrl by remember {
        mutableStateOf(
            saved.baseUrl.ifBlank { ProviderPresets.OPENROUTER_BASE_URL },
        )
    }
    var model by remember {
        mutableStateOf(
            saved.model,
        )
    }
    var apiKeyInput by remember { mutableStateOf("") }
    var headersText by remember {
        mutableStateOf(saved.extraHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" })
    }
    var hasKey by remember { mutableStateOf(store.hasKey()) }
    var providerModels by remember { mutableStateOf<List<ProviderModel>>(emptyList()) }
    var modelSearch by remember { mutableStateOf("") }
    var onlyFree by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testOk by remember { mutableStateOf(false) }
    // Custom API wizard: 0 = closed, 1..4 = steps.
    var customStep by remember { mutableStateOf(0) }

    var stylePack by remember { mutableStateOf(BuiltInStylePacks.youtube) }
    var instruction by remember { mutableStateOf("") }
    var offline by remember { mutableStateOf(!store.hasKey()) }
    var plan by remember { mutableStateOf<AgentPlan?>(null) }
    var planRaw by remember { mutableStateOf("") }
    var criticIssues by remember { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var showConsent by remember { mutableStateOf(false) }
    var applied by remember { mutableStateOf(false) }

    // Step 12 state.
    var chat by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var activity by remember { mutableStateOf<List<ActivityEntry>>(emptyList()) }
    var rounds by remember { mutableStateOf<List<RoundRecord>>(emptyList()) }
    var excluded by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var visibilityMode by remember { mutableStateOf(AiVisibilityMode.STEP_BY_STEP) }
    var running by remember { mutableStateOf(false) }
    var pausedUi by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("") }
    var compareText by remember { mutableStateOf("") }
    var lastBeforeJson by remember { mutableStateOf<String?>(null) }

    fun config(): AiProviderConfig = AiProviderConfig(
        id = providerId,
        displayName = providerName.ifBlank { providerId },
        baseUrl = baseUrl.trim(),
        model = model.trim(),
        isCustom = providerId == "custom",
        extraHeaders = headersText.lines().mapNotNull { line ->
            val idx = line.indexOf(':')
            if (idx <= 0) null else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
        }.toMap(),
    )

    /** Save current config+key, then GET /models (test + list). */
    fun fetchModels() {
        store.save(config(), apiKeyInput.ifBlank { null })
        hasKey = store.hasKey()
        apiKeyInput = ""
        val key = store.apiKey()
        if (key.isNullOrBlank()) {
            testOk = false
            testResult = "আগে API key দাও।"
            return
        }
        busy = true
        testResult = null
        status = "Model তালিকা আনা হচ্ছে…"
        val cfg = config()
        executor.execute {
            val result = AiClient(cfg, key).listProviderModels()
            mainHandler.post {
                busy = false
                val list = result.getOrNull()
                if (list != null) {
                    providerModels = list
                    testOk = true
                    val freeCount = list.count { it.isFree }
                    testResult = "✓ Connection সফল — " + list.size +
                        "টি model" +
                        (if (freeCount > 0) " (" + freeCount + "টি Free)" else "")
                    status = "Model বেছে নাও, tap করলেই save হবে।"
                } else {
                    testOk = false
                    testResult = "✕ Connection ব্যর্থ: " +
                        (result.exceptionOrNull()?.message ?: "অজানা সমস্যা")
                }
            }
        }
    }

    // OpenRouter: auto-show the model list when a key is saved.
    LaunchedEffect(providerId) {
        if (providerId == "openrouter" && store.hasKey() &&
            providerModels.isEmpty() && !busy
        ) {
            fetchModels()
        }
    }

    fun loadSilence(current: Project): Pair<List<SilenceRange>, List<Long>> {
        val file = File(context.filesDir, "footage-index-${current.id}.json")
        if (!file.exists()) return emptyList<SilenceRange>() to emptyList()
        val index = FootageIndex.fromJson(file.readText()) ?: return emptyList<SilenceRange>() to emptyList()
        return index.silenceRanges.map { SilenceRange(it.startMs, it.endMs) } to index.shotTimesMs
    }

    LaunchedEffect(Unit) {
        repository.loadLatest { loaded, _ ->
            project = loaded
            // Step 13: AI uses the project's chosen Style Pack.
            StylePackSupport.byId(loaded?.stylePackId)?.let { stylePack = it }
            if (loaded != null) {
                chat = activityStore.loadChat(loaded.id)
                activity = activityStore.loadActivity(loaded.id)
                rounds = activityStore.loadRounds(loaded.id)
            }
            status = if (loaded != null) {
                "Project: ${loaded.name}, ${loaded.durationMs / 1000} সেকেন্ড। নির্দেশ লিখে Plan বানাও।"
            } else {
                "কোনো project নেই। আগে Project tab-এ video import করো।"
            }
        }
    }

    fun addChat(role: String, text: String) {
        val current = project ?: return
        chat = chat + ChatMessage(role, text, System.currentTimeMillis())
        activityStore.saveChat(current.id, chat)
    }

    fun addActivity(entries: List<ActivityEntry>) {
        val current = project ?: return
        if (entries.isEmpty()) return
        activity = activity + entries
        activityStore.saveActivity(current.id, activity)
    }

    fun recordRound(roundId: String, instr: String, beforeJson: String, after: Project, events: List<TimelineEvent>, note: String) {
        val record = RoundRecord(
            roundId = roundId,
            instruction = instr,
            summary = note,
            beforeJson = beforeJson,
            afterJson = ProjectJson.encode(after),
            eventCount = events.size,
            atEpochMs = System.currentTimeMillis(),
        )
        rounds = rounds + record
        activityStore.saveRounds(after.id, rounds)
        repository.recordHistory(after.id, roundId, events.map { AiActivityStore.eventJson(it) })
        lastBeforeJson = beforeJson
        runCatching {
            compareText = ActivitySummary.diffSummary(ProjectJson.decode(beforeJson), after)
        }
        addChat("system", note)
    }

    fun noteEvents(events: List<TimelineEvent>) {
        addActivity(events.map { AiActivityStore.entryFor(it) })
        val last = events.lastOrNull { it.clipId != null }
        if (last != null) {
            AiSharedState.lastChangedClipId = last.clipId
            AiSharedState.playheadMs = (last.after ?: last.before)?.startMs ?: 0L
        }
    }

    fun finishStepRound(note: String) {
        val after = stepState.project ?: project ?: return
        running = false
        pausedUi = false
        progressText = ""
        applied = stepState.events.isNotEmpty()
        stage = "Review"
        status = note
        recordRound(
            stepState.roundId, stepState.instruction, stepState.beforeJson,
            after, stepState.events.toList(), note,
        )
    }

    fun stepNext() {
        if (stepState.stopped) {
            finishStepRound(
                "থামানো হয়েছে: ${stepState.index}/${stepState.queue.size}টি কাজ প্রয়োগ হয়েছে, " +
                    "বাকিগুলো বাতিল। Undo round দিয়ে ফেরত নেওয়া যাবে।",
            )
            return
        }
        if (stepState.paused) return
        if (stepState.index >= stepState.queue.size) {
            finishStepRound(
                "AI edit শেষ (${stepState.events.size}টি বদল)। Timeline/Preview-তে দেখো; " +
                    "পছন্দ না হলে Undo round করো।",
            )
            return
        }
        val current = stepState.project ?: project ?: return
        val action = stepState.queue[stepState.index]
        val command = action.command
        if (command == null) {
            stepState.index++
            stepNext()
            return
        }
        when (val result = engine.apply(current, command, stepState.roundId)) {
            is CommandResult.Applied -> {
                stepState.project = result.project
                project = result.project
                repository.save(result.project)
                stepState.events += result.events
                noteEvents(result.events)
                stepState.index++
                progressText = "কাজ ${stepState.index}/${stepState.queue.size}: ${action.description}"
                status = progressText
                mainHandler.postDelayed({ stepNext() }, 900L)
            }
            is CommandResult.Rejected -> {
                finishStepRound(
                    "মাঝপথে বাতিল: " + result.errors.joinToString { it.message } +
                        " আগের ${stepState.index}টি কাজ রয়ে গেছে; Undo round দিয়ে ফেরত নাও।",
                )
            }
        }
    }

    /** Accept: validate the included actions as one round first. */
    fun acceptPlan() {
        val current = project ?: return
        val currentPlan = plan ?: return
        val included = currentPlan.actions.filterIndexed { index, action ->
            index !in excluded && action.command != null
        }
        val cancelled = currentPlan.actions.filterIndexed { index, _ -> index in excluded }
        if (included.isEmpty()) {
            status = "কোনো কাজ বাছাই করা নেই।"
            return
        }
        val commands = included.mapNotNull { it.command }
        val roundId = "ai-${System.currentTimeMillis()}"
        // Dry-run on a fresh engine: invalid rounds apply nothing.
        val dryRun = DefaultTimelineEngine().applyRound(current, commands, roundId)
        if (dryRun is CommandResult.Rejected) {
            status = "Plan বাতিল, কিছুই বদলায়নি: " + dryRun.errors.joinToString { it.message }
            addActivity(
                listOf(
                    ActivityEntry(
                        roundId, "REJECTED: " + dryRun.errors.joinToString { it.message },
                        null, "REJECTED", System.currentTimeMillis(),
                    ),
                ),
            )
            addChat("system", status)
            return
        }
        if (cancelled.isNotEmpty()) {
            addActivity(
                cancelled.map {
                    ActivityEntry(
                        roundId, "CANCELLED (তুমি বাদ দিয়েছ): ${it.description}",
                        null, "CANCELLED", System.currentTimeMillis(),
                    )
                },
            )
        }
        val beforeJson = ProjectJson.encode(current)
        stage = "Apply"
        if (visibilityMode == AiVisibilityMode.STEP_BY_STEP) {
            stepState.queue = included
            stepState.index = 0
            stepState.roundId = roundId
            stepState.beforeJson = beforeJson
            stepState.instruction = instruction
            stepState.paused = false
            stepState.stopped = false
            stepState.project = current
            stepState.events.clear()
            running = true
            pausedUi = false
            status = "একটা একটা করে প্রয়োগ হচ্ছে… Pause/Stop করা যাবে।"
            stepNext()
        } else {
            when (val result = engine.applyRound(current, commands, roundId)) {
                is CommandResult.Applied -> {
                    project = result.project
                    applied = true
                    stage = "Review"
                    repository.save(result.project)
                    noteEvents(result.events)
                    val note = "AI edit প্রয়োগ হয়েছে (${result.events.size}টি বদল)। " +
                        "Preview-তে দেখো; পছন্দ না হলে Undo round করো।"
                    status = note
                    recordRound(roundId, instruction, beforeJson, result.project, result.events, note)
                }
                is CommandResult.Rejected -> {
                    status = "Plan বাতিল, কিছুই বদলায়নি: " +
                        result.errors.joinToString { it.message }
                }
            }
        }
    }

    fun restoreSnapshot(json: String, note: String) {
        val restored = runCatching { ProjectJson.decode(json) }.getOrNull()
        if (restored == null) {
            status = "Snapshot পড়া যায়নি।"
            return
        }
        project = restored
        repository.save(restored)
        status = note
        addChat("system", note)
    }

    fun finishPlan(newPlan: AgentPlan, raw: String, extraIssues: List<String>) {
        val current = project ?: return
        plan = newPlan
        planRaw = raw
        applied = false
        excluded = emptySet()
        stage = "Validate"
        criticIssues = RuleCritic.review(newPlan, current, stylePack) + extraIssues
        status = when {
            newPlan.parseErrors.isNotEmpty() ->
                "Plan-এ ভুল আছে, প্রয়োগ হবে না: ${newPlan.parseErrors.joinToString()}"
            newPlan.questions.isNotEmpty() && newPlan.actions.isEmpty() ->
                "AI-এর প্রশ্ন আছে, নিচে দেখো।"
            else -> "Plan তৈরি (${newPlan.stage})। যাচাই করে Apply বা Reject করো।"
        }
        busy = false
        addChat(
            "ai",
            "Plan (${newPlan.stage}): ${newPlan.summary}" +
                if (newPlan.questions.isNotEmpty()) {
                    "\nপ্রশ্ন: " + newPlan.questions.joinToString("; ")
                } else {
                    ""
                },
        )
    }

    fun makePlan() {
        val current = project ?: return
        if (instruction.isBlank()) {
            status = "আগে নির্দেশ লেখো।"
            return
        }
        busy = true
        stage = "Plan"
        addChat("user", instruction)
        val (silence, shots) = loadSilence(current)
        if (offline) {
            val offlinePlan = FakePlanner.plan(instruction, current, silence)
            finishPlan(offlinePlan, "(offline test planner)", emptyList())
            return
        }
        val cfg = config()
        val key = store.apiKey()
        if (key.isNullOrBlank() || cfg.baseUrl.isBlank() || cfg.model.isBlank()) {
            busy = false
            status = "Provider, model আর API key ঠিক করে Save করো, অথবা Offline test mode চালু করো।"
            return
        }
        val prompt = AgentPrompt.build(instruction, current, stylePack, silence, shots)
        executor.execute {
            val client = AiClient(cfg, key)
            val result = client.chat(prompt)
            mainHandler.post {
                result.fold(
                    onSuccess = { text ->
                        try {
                            val parsed = PlanParser.parse(text)
                            // Critic pass: second model call, best effort.
                            executor.execute {
                                val criticText = client.chat(
                                    AgentPrompt.criticPrompt(instruction, PlanParser.extractJson(text), stylePack),
                                ).getOrNull()
                                val issues = mutableListOf<String>()
                                if (criticText != null) {
                                    try {
                                        val root = MiniJson.parse(PlanParser.extractJson(criticText)) as? Map<*, *>
                                        val list = root?.get("issues") as? List<*>
                                        list?.mapNotNull { it as? String }?.let { issues += it }
                                    } catch (e: Exception) {
                                        issues += "Critic উত্তর বোঝা যায়নি।"
                                    }
                                } else {
                                    issues += "Critic call ব্যর্থ, শুধু local যাচাই হয়েছে।"
                                }
                                mainHandler.post { finishPlan(parsed, text, issues) }
                            }
                        } catch (e: Exception) {
                            busy = false
                            status = "মডেলের plan বোঝা যায়নি: ${e.message}"
                        }
                    },
                    onFailure = { error ->
                        busy = false
                        status = "API ব্যর্থ: ${error.message}"
                    },
                )
            }
        }
    }

    if (showConsent) {
        AlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text("সম্মতি") },
            text = {
                Text(
                    "Project-এর সারাংশ (clip-এর সময়, subtitle লেখা, নীরব অংশ) " +
                        "$providerName-এর কাছে যাবে। Video ফাইল যাবে না। রাজি?",
                )
            },
            confirmButton = {
                Button(onClick = {
                    showConsent = false
                    makePlan()
                }) { Text("রাজি, পাঠাও") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showConsent = false }) { Text("না") }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("AI ✧", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(
                stage,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF94A3B8),
            )
        }
        Text(status, style = MaterialTheme.typography.bodySmall, color = Color(0xFFCBD5E1))

        Text("Chat (ধাপ ১২)", style = MaterialTheme.typography.titleSmall)
        if (chat.isEmpty()) {
            Text(
                "নিচে নির্দেশ লিখে পাঠাও। AI plan বানালে এখানে দেখা যাবে; " +
                    "প্রতিটা কাজ বাদ দেওয়া, Accept/Reject, Pause/Stop করা যাবে।",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        for (message in chat.takeLast(20)) {
            val label = when (message.role) {
                "user" -> "তুমি"
                "ai" -> "AI"
                else -> "System"
            }
            Text("$label: ${message.text}", style = MaterialTheme.typography.bodyMedium)
        }

        // ---- Provider redesign: Offline / OpenRouter / Custom ----
        // Offline toggle, prominent.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (offline) {
                        Brush.linearGradient(listOf(Color(0xFF065F46), Color(0xFF059669)))
                    } else {
                        Brush.linearGradient(listOf(Color(0xFF192134), Color(0xFF192134)))
                    },
                )
                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Offline mode",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Key ছাড়াই চলবে (সীমিত নির্দেশ)",
                        color = Color(0xFFCBD5E1),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(checked = offline, onCheckedChange = { offline = it })
            }
        }

        if (!offline) {
            // Two provider option cards only.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((id, title, subtitle) in listOf(
                    Triple("openrouter", "OpenRouter", "শুধু key দাও, model বেছে নাও"),
                    Triple("custom", "Custom API", "নিজের model তৈরি করো"),
                )) {
                    val selected = providerId == id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (selected) {
                                    Brush.linearGradient(
                                        listOf(Color(0xFF2563EB), Color(0xFF1D4ED8)),
                                    )
                                } else {
                                    Brush.linearGradient(
                                        listOf(Color(0xFF192134), Color(0xFF192134)),
                                    )
                                },
                            )
                            .border(
                                if (selected) 2.dp else 1.dp,
                                if (selected) Color(0xFF60A5FA) else Color(0x22FFFFFF),
                                RoundedCornerShape(16.dp),
                            )
                            .clickable {
                                providerId = id
                                testResult = null
                                if (id == "openrouter") {
                                    providerName = "OpenRouter"
                                    baseUrl = ProviderPresets.OPENROUTER_BASE_URL
                                    headersText = ""
                                }
                            }
                            .padding(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                (if (selected) "✓ " else "") + title,
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                subtitle,
                                color = Color(0xFFCBD5E1),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            if (providerId == "openrouter") {
                // Key only -> live model list.
                OutlinedTextField(
                    value = apiKeyInput, onValueChange = { apiKeyInput = it },
                    label = {
                        Text(
                            if (hasKey) {
                                "OpenRouter API key (save আছে, বদলাতে নতুন লেখো)"
                            } else {
                                "OpenRouter API key বসাও"
                            },
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = !busy,
                    onClick = { fetchModels() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(if (busy) "আনা হচ্ছে…" else "Model তালিকা আনো / Test করো")
                }
                if (model.isNotBlank()) {
                    Text(
                        "বাছাই করা model: $model",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF93C5FD),
                    )
                }
                if (providerModels.isNotEmpty()) {
                    OutlinedTextField(
                        value = modelSearch, onValueChange = { modelSearch = it },
                        label = { Text("Model খোঁজো") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = onlyFree,
                            onClick = { onlyFree = !onlyFree },
                            label = { Text("শুধু Free") },
                        )
                        FilterChip(
                            selected = !onlyFree,
                            onClick = { onlyFree = false },
                            label = { Text("সব model") },
                        )
                    }
                    val visible = ProviderModels.filter(
                        providerModels, modelSearch, onlyFree,
                    )
                    Text(
                        "${visible.size}টি model (Free আগে)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                    )
                    for (item in visible.take(60)) {
                        val selected = model == item.id
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) Color(0xFF1E3A8A) else Color(0xFF192134),
                                )
                                .border(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) Color(0xFF60A5FA) else Color(0x1AFFFFFF),
                                    RoundedCornerShape(14.dp),
                                )
                                .clickable {
                                    model = item.id
                                    store.save(config(), null)
                                    status = "Model save হয়েছে: ${item.name}"
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        (if (selected) "✓ " else "") + item.name,
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                    )
                                    Text(
                                        item.id,
                                        color = Color(0xFF94A3B8),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                    )
                                }
                                if (item.isFree) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0xFF059669))
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            "Free",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                } else {
                                    Text(
                                        item.priceLabel(),
                                        color = Color(0xFF94A3B8),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Custom API: summary card + step-by-step wizard.
                if (customStep == 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF192134))
                            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(16.dp))
                            .padding(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                providerName.ifBlank { "Custom model" },
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                listOf(model, baseUrl).filter { it.isNotBlank() }
                                    .joinToString(" • ")
                                    .ifBlank { "এখনো তৈরি হয়নি" },
                                color = Color(0xFF94A3B8),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                if (hasKey) "Key save আছে 🔒" else "Key নেই",
                                color = Color(0xFF94A3B8),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Button(
                        onClick = { customStep = 1 },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("＋ নতুন Model তৈরি করো")
                    }
                    if (model.isNotBlank() && baseUrl.isNotBlank()) {
                        OutlinedButton(
                            enabled = !busy,
                            onClick = { fetchModels() },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Test connection") }
                    }
                } else {
                    // Wizard card with step indicator.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF192134))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(18.dp))
                            .padding(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                for (step in 1..4) {
                                    Box(
                                        modifier = Modifier
                                            .height(6.dp)
                                            .weight(1f)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(
                                                if (step <= customStep) {
                                                    Color(0xFF2563EB)
                                                } else {
                                                    Color(0xFF334155)
                                                },
                                            ),
                                    )
                                }
                            }
                            Text(
                                "ধাপ $customStep/৪ — " + when (customStep) {
                                    1 -> "Model-এর নাম"
                                    2 -> "Model ID"
                                    3 -> "API base URL"
                                    else -> "API key"
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            when (customStep) {
                                1 -> OutlinedTextField(
                                    value = providerName,
                                    onValueChange = { providerName = it },
                                    label = { Text("নাম (যেমন: আমার Model)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                2 -> OutlinedTextField(
                                    value = model, onValueChange = { model = it },
                                    label = { Text("Model ID (provider যেটা দেয়)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                3 -> OutlinedTextField(
                                    value = baseUrl, onValueChange = { baseUrl = it },
                                    label = { Text("Base URL (https://…)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                else -> {
                                    OutlinedTextField(
                                        value = apiKeyInput,
                                        onValueChange = { apiKeyInput = it },
                                        label = {
                                            Text(
                                                if (hasKey) {
                                                    "API key (save আছে, বদলাতে নতুন)"
                                                } else {
                                                    "API key"
                                                },
                                            )
                                        },
                                        visualTransformation =
                                            PasswordVisualTransformation(),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    OutlinedTextField(
                                        value = headersText,
                                        onValueChange = { headersText = it },
                                        label = {
                                            Text("Extra headers (ঐচ্ছিক, Name: value)")
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Text(
                                        "Key ফোনে encrypted থাকে, কোথাও log হয় না।",
                                        color = Color(0xFF94A3B8),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                            val stepValid = when (customStep) {
                                1 -> providerName.isNotBlank()
                                2 -> model.isNotBlank()
                                3 -> baseUrl.trim().startsWith("http")
                                else -> apiKeyInput.isNotBlank() || hasKey
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    if (customStep > 1) customStep-- else customStep = 0
                                }) { Text("← পেছনে") }
                                if (customStep < 4) {
                                    Button(
                                        enabled = stepValid,
                                        onClick = { customStep++ },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                    ) { Text("পরের ধাপ →") }
                                } else {
                                    Button(
                                        enabled = stepValid && !busy,
                                        onClick = {
                                            fetchModels()
                                            customStep = 0
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                    ) { Text("Save + Test ✓") }
                                }
                            }
                        }
                    }
                }
            }

            // Test result card.
            testResult?.let { result ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (testOk) Color(0xFF064E3B) else Color(0xFF7F1D1D),
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        result,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        Text("Video-র ধরন (Style Pack)", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (pack in BuiltInStylePacks.allWithVariants) {
                FilterChip(
                    selected = stylePack.id == pack.id,
                    enabled = true,
                    onClick = { stylePack = pack },
                    label = {
                        Text(
                            pack.id.removeSuffix("-v1") + " ${pack.aspectWidth}:${pack.aspectHeight}",
                        )
                    },
                )
            }
        }

        OutlinedTextField(
            value = instruction, onValueChange = { instruction = it },
            label = { Text("Chat-এ নির্দেশ লেখো (যেমন: title দাও: আমার ভিডিও)") },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            enabled = !busy && project != null,
            onClick = { if (offline) makePlan() else showConsent = true },
        ) { Text(if (busy) "কাজ চলছে…" else "পাঠাও / Plan বানাও") }

        plan?.let { currentPlan ->
            Text(
                "Plan card (${currentPlan.stage}): ${currentPlan.summary}",
                style = MaterialTheme.typography.titleSmall,
            )
            for (question in currentPlan.questions) {
                Text("প্রশ্ন: $question", style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                "যে কাজটা চাও না, তার tick তুলে দাও—বাকিগুলো আবার যাচাই হয়ে প্রয়োগ হবে।",
                style = MaterialTheme.typography.bodySmall,
            )
            currentPlan.actions.forEachIndexed { index, action ->
                val confidence = action.confidence?.let { " (${(it * 100).toInt()}%)" } ?: ""
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Checkbox(
                        checked = index !in excluded,
                        enabled = !running && action.command != null,
                        onCheckedChange = { checked ->
                            excluded = if (checked) excluded - index else excluded + index
                        },
                    )
                    Text(
                        "${action.description}$confidence" +
                            (action.reason?.let { "\nকারণ: $it" } ?: "") +
                            (action.parseError?.let { "\nভুল: $it" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (criticIssues.isNotEmpty()) {
                Text("Critic / যাচাই:", style = MaterialTheme.typography.titleSmall)
                for (issue in criticIssues) {
                    Text("⚠ $issue", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text("কীভাবে প্রয়োগ হবে:", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = visibilityMode == AiVisibilityMode.STEP_BY_STEP,
                    onClick = { visibilityMode = AiVisibilityMode.STEP_BY_STEP },
                    label = { Text("একটা একটা করে") },
                )
                FilterChip(
                    selected = visibilityMode == AiVisibilityMode.AUTOMATIC,
                    onClick = { visibilityMode = AiVisibilityMode.AUTOMATIC },
                    label = { Text("একসঙ্গে (Automatic)") },
                )
                FilterChip(
                    selected = visibilityMode == AiVisibilityMode.DIRECT_RESULT,
                    onClick = { visibilityMode = AiVisibilityMode.DIRECT_RESULT },
                    label = { Text("সরাসরি ফল") },
                )
            }
            if (progressText.isNotBlank()) {
                Text(progressText, style = MaterialTheme.typography.bodyMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !running && !applied &&
                        currentPlan.actions.any { it.command != null } &&
                        currentPlan.parseErrors.isEmpty(),
                    onClick = { acceptPlan() },
                ) { Text("Accept") }
                OutlinedButton(
                    enabled = !running,
                    onClick = {
                        plan = null
                        criticIssues = emptyList()
                        stage = "Analyze"
                        status = "Plan বাতিল করা হয়েছে।"
                        addChat("system", status)
                    },
                ) { Text("Reject") }
                if (running) {
                    OutlinedButton(onClick = {
                        if (pausedUi) {
                            stepState.paused = false
                            pausedUi = false
                            status = "আবার চলছে…"
                            stepNext()
                        } else {
                            stepState.paused = true
                            pausedUi = true
                            status = "থামিয়ে রাখা হয়েছে (Pause)। Resume বা Stop করো।"
                        }
                    }) { Text(if (pausedUi) "Resume" else "Pause") }
                    OutlinedButton(onClick = {
                        stepState.stopped = true
                        if (pausedUi) {
                            stepState.paused = false
                            pausedUi = false
                            stepNext()
                        } else {
                            status = "থামানো হচ্ছে…"
                        }
                    }) { Text("Stop") }
                }
            }
        }

        if (compareText.isNotBlank()) {
            Text("আগে / পরে তুলনা:", style = MaterialTheme.typography.titleSmall)
            Text(compareText, style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(
                enabled = lastBeforeJson != null,
                onClick = {
                    AiSharedState.compareBeforeJson = lastBeforeJson
                    AiSharedState.compareLabel = "শেষ AI round"
                    status = "Preview tab-এ যাও: সেখানে \"আগে\" / \"পরে\" বোতামে দুটোই দেখা যাবে।"
                },
            ) { Text("Preview-তে আগে/পরে দেখো") }
        }

        Text("AI Activity (কী কী বদলেছে)", style = MaterialTheme.typography.titleSmall)
        if (activity.isEmpty()) {
            Text("এখনো কোনো AI বদল হয়নি।", style = MaterialTheme.typography.bodySmall)
        }
        for (entry in activity.takeLast(30).reversed()) {
            Text("• ${entry.summary}", style = MaterialTheme.typography.bodySmall)
        }

        Text("History (AI round)", style = MaterialTheme.typography.titleSmall)
        if (rounds.isEmpty()) {
            Text("এখনো কোনো round নেই।", style = MaterialTheme.typography.bodySmall)
        }
        for (round in rounds.takeLast(10).reversed()) {
            Text(
                "• ${round.instruction.ifBlank { round.summary }} " +
                    "(${round.eventCount}টি বদল)",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    restoreSnapshot(round.beforeJson, "Round ফেরত নেওয়া হয়েছে (Undo round)।")
                }) { Text("Undo round") }
                OutlinedButton(onClick = {
                    restoreSnapshot(round.afterJson, "Round আবার প্রয়োগ করা হয়েছে (Redo)।")
                }) { Text("Redo") }
                OutlinedButton(onClick = {
                    AiSharedState.compareBeforeJson = round.beforeJson
                    AiSharedState.compareLabel = round.instruction
                    lastBeforeJson = round.beforeJson
                    runCatching {
                        compareText = ActivitySummary.diffSummary(
                            ProjectJson.decode(round.beforeJson),
                            ProjectJson.decode(round.afterJson),
                        )
                    }
                    status = "Preview tab-এ \"আগে\" / \"পরে\" বোতামে তুলনা দেখো।"
                }) { Text("তুলনা") }
            }
        }
    }
}
