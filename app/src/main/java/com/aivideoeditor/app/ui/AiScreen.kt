package com.aivideoeditor.app.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.aivideoeditor.agent.AgentPlan
import com.aivideoeditor.agent.AgentPrompt
import com.aivideoeditor.agent.FakePlanner
import com.aivideoeditor.agent.MiniJson
import com.aivideoeditor.agent.PlanParser
import com.aivideoeditor.agent.ProviderPresets
import com.aivideoeditor.agent.RuleCritic
import com.aivideoeditor.agent.SilenceRange
import com.aivideoeditor.app.agent.AiClient
import com.aivideoeditor.app.agent.ProviderStore
import com.aivideoeditor.app.analysis.FootageIndex
import com.aivideoeditor.app.data.ProjectRepository
import com.aivideoeditor.timeline.AiProviderConfig
import com.aivideoeditor.timeline.BuiltInStylePacks
import com.aivideoeditor.timeline.CommandResult
import com.aivideoeditor.timeline.DefaultTimelineEngine
import com.aivideoeditor.timeline.Project
import java.io.File
import java.util.concurrent.Executors

/**
 * Step 11 AI tab: provider settings (presets + Custom API, key
 * encrypted on phone), staged agent flow
 * Analyze -> Plan -> Propose -> Validate -> Apply -> Review,
 * plan preview with Apply/Reject, critic issues, offline test mode.
 * Chat/AI Activity polish is step 12.
 */
@Composable
fun AiScreen() {
    val context = LocalContext.current
    val repository = remember { ProjectRepository(context) }
    val store = remember { ProviderStore(context) }
    val engine = remember { DefaultTimelineEngine() }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var project by remember { mutableStateOf<Project?>(null) }
    var status by remember { mutableStateOf("Project লোড হচ্ছে…") }
    var stage by remember { mutableStateOf("Analyze") }

    val saved = remember { store.load() }
    var providerId by remember { mutableStateOf(saved.id) }
    var providerName by remember { mutableStateOf(saved.displayName) }
    var baseUrl by remember {
        mutableStateOf(
            saved.baseUrl.ifBlank {
                ProviderPresets.all.firstOrNull { it.id == saved.id }?.baseUrl ?: ""
            },
        )
    }
    var model by remember {
        mutableStateOf(
            saved.model.ifBlank {
                ProviderPresets.all.firstOrNull { it.id == saved.id }?.modelHint ?: ""
            },
        )
    }
    var apiKeyInput by remember { mutableStateOf("") }
    var headersText by remember {
        mutableStateOf(saved.extraHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" })
    }
    var hasKey by remember { mutableStateOf(store.hasKey()) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }

    var stylePack by remember { mutableStateOf(BuiltInStylePacks.youtube) }
    var instruction by remember { mutableStateOf("") }
    var offline by remember { mutableStateOf(!store.hasKey()) }
    var plan by remember { mutableStateOf<AgentPlan?>(null) }
    var planRaw by remember { mutableStateOf("") }
    var criticIssues by remember { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var showConsent by remember { mutableStateOf(false) }
    var applied by remember { mutableStateOf(false) }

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

    fun loadSilence(current: Project): Pair<List<SilenceRange>, List<Long>> {
        val file = File(context.filesDir, "footage-index-${current.id}.json")
        if (!file.exists()) return emptyList<SilenceRange>() to emptyList()
        val index = FootageIndex.fromJson(file.readText()) ?: return emptyList<SilenceRange>() to emptyList()
        return index.silenceRanges.map { SilenceRange(it.startMs, it.endMs) } to index.shotTimesMs
    }

    LaunchedEffect(Unit) {
        repository.loadLatest { loaded, _ ->
            project = loaded
            status = if (loaded != null) {
                "Project: ${loaded.name}, ${loaded.durationMs / 1000} সেকেন্ড। নির্দেশ লিখে Plan বানাও।"
            } else {
                "কোনো project নেই। আগে Project tab-এ video import করো।"
            }
        }
    }

    fun finishPlan(newPlan: AgentPlan, raw: String, extraIssues: List<String>) {
        val current = project ?: return
        plan = newPlan
        planRaw = raw
        applied = false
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
    }

    fun makePlan() {
        val current = project ?: return
        if (instruction.isBlank()) {
            status = "আগে নির্দেশ লেখো।"
            return
        }
        busy = true
        stage = "Plan"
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("AI Agent (ধাপ ১১)", style = MaterialTheme.typography.titleMedium)
        Text("ধাপ: Analyze → Plan → Propose → Validate → Apply → Review", style = MaterialTheme.typography.bodySmall)
        Text("এখন: $stage", style = MaterialTheme.typography.bodySmall)
        Text(status, style = MaterialTheme.typography.bodyMedium)

        Text("Provider", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (preset in ProviderPresets.all) {
                FilterChip(
                    selected = providerId == preset.id,
                    onClick = {
                        providerId = preset.id
                        providerName = preset.name
                        if (preset.baseUrl.isNotBlank()) baseUrl = preset.baseUrl
                        if (preset.modelHint.isNotBlank() && providerId != "custom") model = preset.modelHint
                    },
                    label = { Text(preset.name) },
                )
            }
        }
        if (providerId == "custom") {
            OutlinedTextField(
                value = providerName, onValueChange = { providerName = it },
                label = { Text("Provider-এর নাম") }, modifier = Modifier.fillMaxWidth(),
            )
        }
        OutlinedTextField(
            value = baseUrl, onValueChange = { baseUrl = it },
            label = { Text("Base URL") }, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = model, onValueChange = { model = it },
            label = { Text("Model") }, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = apiKeyInput, onValueChange = { apiKeyInput = it },
            label = { Text(if (hasKey) "API key (সংরক্ষিত আছে, বদলাতে নতুন লেখো)" else "API key") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = headersText, onValueChange = { headersText = it },
            label = { Text("Extra headers (প্রতি লাইনে Name: value)") },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                store.save(config(), apiKeyInput.ifBlank { null })
                hasKey = store.hasKey()
                apiKeyInput = ""
                status = "Provider save হয়েছে। Key ফোনে encrypted থাকে।"
            }) { Text("Save") }
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    store.save(config(), apiKeyInput.ifBlank { null })
                    hasKey = store.hasKey()
                    apiKeyInput = ""
                    val key = store.apiKey()
                    if (key.isNullOrBlank()) {
                        status = "আগে API key দাও।"
                        return@OutlinedButton
                    }
                    busy = true
                    status = "Connection পরীক্ষা হচ্ছে…"
                    val cfg = config()
                    executor.execute {
                        val result = AiClient(cfg, key).listModels()
                        mainHandler.post {
                            busy = false
                            result.fold(
                                onSuccess = { list ->
                                    models = list
                                    status = if (list.isEmpty()) {
                                        "Connection হয়েছে, কিন্তু model তালিকা পাওয়া যায়নি; model নিজে লেখো।"
                                    } else {
                                        "Connection সফল। ${list.size}টি model পাওয়া গেছে।"
                                    }
                                },
                                onFailure = { status = "Connection ব্যর্থ: ${it.message}" },
                            )
                        }
                    }
                },
            ) { Text("Test connection") }
        }
        if (models.isNotEmpty()) {
            Text("Model বেছে নাও:", style = MaterialTheme.typography.bodySmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (name in models.take(30)) {
                    FilterChip(
                        selected = model == name,
                        onClick = { model = name },
                        label = { Text(name) },
                    )
                }
            }
        }

        Text("Video-র ধরন (Style Pack)", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (pack in BuiltInStylePacks.all) {
                FilterChip(
                    selected = stylePack.id == pack.id,
                    onClick = { stylePack = pack },
                    label = { Text(pack.type.name) },
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Offline test mode (key ছাড়া)", modifier = Modifier.weight(1f))
            Switch(checked = offline, onCheckedChange = { offline = it })
        }
        OutlinedTextField(
            value = instruction, onValueChange = { instruction = it },
            label = { Text("নির্দেশ (যেমন: নীরব অংশ কাটো)") },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            enabled = !busy && project != null,
            onClick = { if (offline) makePlan() else showConsent = true },
        ) { Text(if (busy) "কাজ চলছে…" else "Plan বানাও") }

        plan?.let { currentPlan ->
            Text("Plan (${currentPlan.stage}): ${currentPlan.summary}", style = MaterialTheme.typography.titleSmall)
            for (question in currentPlan.questions) {
                Text("প্রশ্ন: $question", style = MaterialTheme.typography.bodyMedium)
            }
            for (action in currentPlan.actions) {
                val confidence = action.confidence?.let { " (${(it * 100).toInt()}%)" } ?: ""
                Text(
                    "• ${action.description}$confidence" +
                        (action.reason?.let { "\n  কারণ: $it" } ?: "") +
                        (action.parseError?.let { "\n  ভুল: $it" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (criticIssues.isNotEmpty()) {
                Text("Critic / যাচাই:", style = MaterialTheme.typography.titleSmall)
                for (issue in criticIssues) {
                    Text("⚠ $issue", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !applied && currentPlan.commands.isNotEmpty() && currentPlan.parseErrors.isEmpty(),
                    onClick = {
                        val current = project ?: return@Button
                        stage = "Apply"
                        when (val result = engine.applyRound(
                            current, currentPlan.commands,
                            "ai-${System.currentTimeMillis()}",
                        )) {
                            is CommandResult.Applied -> {
                                project = result.project
                                applied = true
                                stage = "Review"
                                repository.save(result.project)
                                status = "AI edit প্রয়োগ হয়েছে (${result.events.size}টি বদল)। " +
                                    "Preview-তে দেখো; পছন্দ না হলে Undo করো।"
                            }
                            is CommandResult.Rejected -> {
                                status = "Plan বাতিল, কিছুই বদলায়নি: " +
                                    result.errors.joinToString { it.message }
                            }
                        }
                    },
                ) { Text("Apply") }
                OutlinedButton(onClick = {
                    plan = null
                    criticIssues = emptyList()
                    stage = "Analyze"
                    status = "Plan বাতিল করা হয়েছে।"
                }) { Text("Reject") }
                if (applied) {
                    OutlinedButton(onClick = {
                        val current = project ?: return@OutlinedButton
                        val undone = engine.undo(current)
                        if (undone != null) {
                            project = undone
                            applied = false
                            repository.save(undone)
                            status = "AI edit একবারে ফেরত নেওয়া হয়েছে।"
                        }
                    }) { Text("Undo") }
                }
            }
        }
    }
}
