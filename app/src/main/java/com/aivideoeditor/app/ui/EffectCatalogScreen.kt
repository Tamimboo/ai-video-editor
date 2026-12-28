package com.aivideoeditor.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aivideoeditor.app.data.ProjectRepository
import com.aivideoeditor.timeline.Clip
import com.aivideoeditor.timeline.CommandResult
import com.aivideoeditor.timeline.CreatedBy
import com.aivideoeditor.timeline.DefaultTimelineEngine
import com.aivideoeditor.timeline.Effect
import com.aivideoeditor.timeline.EffectCatalog
import com.aivideoeditor.timeline.EffectCategory
import com.aivideoeditor.timeline.EffectSpec
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.timeline.SetEffects
import com.aivideoeditor.timeline.TrackType
import java.util.UUID

/**
 * AbsentMotion-inspired Declarative Effect Browser & Parameter Inspector.
 * Displays categorized effects from [EffectCatalog], dynamic typed sliders
 * (min/max/step/unit), and applies them to the active video clip.
 */
@Composable
fun EffectCatalogScreen() {
    val context = LocalContext.current
    val repository = remember { ProjectRepository(context) }
    val engine = remember { DefaultTimelineEngine() }

    var project by remember { mutableStateOf<Project?>(null) }
    var selectedCategory by remember { mutableStateOf(EffectCategory.MOVE) }
    var selectedSpec by remember { mutableStateOf(EffectCatalog.all.first()) }
    val paramValues = remember { mutableStateMapOf<String, Double>() }
    var status by remember { mutableStateOf("ক্যাটাগরি ও ইফেক্ট বেছে প্যারামিটার সেট করো।") }

    fun loadSpecDefaults(spec: EffectSpec) {
        selectedSpec = spec
        paramValues.clear()
        spec.params.forEach { p -> paramValues[p.id] = p.defaultValue }
    }

    LaunchedEffect(Unit) {
        loadSpecDefaults(EffectCatalog.all.first())
        repository.loadLatest { loaded, _ ->
            project = loaded
        }
    }

    val targetClip: Clip? = remember(project) {
        project?.tracks
            ?.firstOrNull { it.type == TrackType.VIDEO }
            ?.clips
            ?.firstOrNull()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "Effects Inspector (AbsentMotion Style)",
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            status,
            color = Color(0xFF93C5FD),
            style = MaterialTheme.typography.bodySmall,
        )

        // Category filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (cat in EffectCategory.entries) {
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = {
                        selectedCategory = cat
                        EffectCatalog.byCategory(cat).firstOrNull()?.let { loadSpecDefaults(it) }
                    },
                    label = { Text(cat.labelBn) },
                )
            }
        }

        // Effects list in selected category
        val specsInCategory = EffectCatalog.byCategory(selectedCategory)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (spec in specsInCategory) {
                val active = spec.id == selectedSpec.id
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) Color(0xFF1D4ED8) else Color(0xFF1E293B))
                        .border(
                            1.dp,
                            if (active) Color(0xFF60A5FA) else Color(0x22FFFFFF),
                            RoundedCornerShape(10.dp),
                        )
                        .clickable { loadSpecDefaults(spec) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(spec.nameBn, color = Color.White, style = MaterialTheme.typography.labelLarge)
                            if (spec.beatReactive) {
                                Text(
                                    "BEAT",
                                    color = Color(0xFFFACC15),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                        Text(spec.name, color = Color(0xFF94A3B8), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Dynamic parameter sliders for selectedSpec
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0F172A))
                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                selectedSpec.descriptionBn,
                color = Color(0xFFCBD5E1),
                style = MaterialTheme.typography.bodySmall,
            )
            for (p in selectedSpec.params) {
                val currentVal = (paramValues[p.id] ?: p.defaultValue).coerceIn(p.min, p.max)
                val formatted = if (p.asPercent) {
                    "${(currentVal * 100).toInt()}%"
                } else {
                    "${"%.2f".format(currentVal)}${if (p.unit.isNotEmpty()) " ${p.unit}" else ""}"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(p.label, color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Text(formatted, color = Color(0xFF60A5FA), style = MaterialTheme.typography.labelMedium)
                }
                Slider(
                    value = currentVal.toFloat(),
                    onValueChange = { paramValues[p.id] = it.toDouble() },
                    valueRange = p.min.toFloat()..p.max.toFloat(),
                )
            }
        }

        // Apply / Clear actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    val current = project
                    val clip = targetClip
                    if (current == null || clip == null) {
                        status = "প্রজেক্টে কোনো ভিডিও ক্লিপ নেই।"
                        return@OutlinedButton
                    }
                    val cmd = SetEffects(
                        clipId = clip.id,
                        effects = emptyList(),
                        actor = CreatedBy.USER,
                        reason = "clear effects",
                    )
                    when (val res = engine.apply(current, cmd, null)) {
                        is CommandResult.Applied -> {
                            project = res.project
                            repository.save(res.project) {
                                status = "ক্লিপ থেকে সব ইফেক্ট সরানো হয়েছে।"
                            }
                        }
                        is CommandResult.Rejected -> {
                            status = res.errors.firstOrNull()?.message ?: "ব্যর্থ হয়েছে।"
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("Clear Effects")
            }

            Button(
                onClick = {
                    val current = project
                    val clip = targetClip
                    if (current == null || clip == null) {
                        status = "আগে প্রজেক্টে একটা ভিডিও ক্লিপ ইম্পোর্ট করো।"
                        return@Button
                    }
                    val newEffect = Effect(
                        id = "fx-${selectedSpec.id}-${UUID.randomUUID().toString().take(6)}",
                        type = selectedSpec.id,
                        params = selectedSpec.params.associate { p ->
                            p.id to (paramValues[p.id] ?: p.defaultValue).toString()
                        },
                    )
                    val updatedEffects = clip.effects.filterNot { it.type == selectedSpec.id } + newEffect
                    val cmd = SetEffects(
                        clipId = clip.id,
                        effects = updatedEffects,
                        actor = CreatedBy.USER,
                        reason = "apply ${selectedSpec.id}",
                    )
                    when (val res = engine.apply(current, cmd, null)) {
                        is CommandResult.Applied -> {
                            project = res.project
                            repository.save(res.project) {
                                status = "'${selectedSpec.nameBn}' ক্লিপে যুক্ত হয়েছে! (মোট ইফেক্ট: ${updatedEffects.size})"
                            }
                        }
                        is CommandResult.Rejected -> {
                            status = res.errors.firstOrNull()?.message ?: "যুক্ত করা যায়নি।"
                        }
                    }
                },
                modifier = Modifier.weight(1.3f),
            ) {
                Text("ক্লিপে Apply করো")
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}
