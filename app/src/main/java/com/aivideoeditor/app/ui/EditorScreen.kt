package com.aivideoeditor.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Editor screen: preview canvas on top, collapsible tool panel in
 * the middle, compact tool bar at the bottom (layout idea from
 * reference editors, original code and design). Tapping the active
 * tool again hides the panel so the preview gets the full space.
 */
@Composable
fun EditorScreen(onBack: () -> Unit, startTool: String = "Media") {
    var tool by remember { mutableStateOf(startTool) }
    var panelOpen by remember { mutableStateOf(true) }
    val tools = listOf(
        "Timeline" to "▦",
        "Media" to "▣",
        "Audio" to "♪",
        "Text" to "T",
        "Graphics" to "◆",
        "Code" to "</>",
        "Effects" to "✦",
        "Transition" to "⇄",
        "Colour" to "◐",
        "Subtitle" to "CC",
        "AI" to "✧",
        "Export" to "⬆",
        "More" to "…",
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A)),
    ) {
        // Top bar: back, name, export.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF192134))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onBack) {
                Text("← Projects", color = Color.White)
            }
            Text(
                "Editor",
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
            )
            Button(
                onClick = {
                    tool = "Export"
                    panelOpen = true
                },
                shape = RoundedCornerShape(999.dp),
            ) { Text("Export ⬆") }
        }

        // Preview canvas; grows when the panel is hidden.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (panelOpen) 0.42f else 1f)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF020617), Color.Black),
                    ),
                ),
        ) {
            ProjectPreviewScreen(compact = true)
        }

        // Drag-handle visual; tap toggles the panel.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF141E33))
                .clickable { panelOpen = !panelOpen }
                .padding(vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF475569)),
            )
        }

        // Tool panel: every tool opens ONLY its own menu/panel.
        AnimatedVisibility(
            visible = panelOpen,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = if (panelOpen) Modifier.weight(0.58f) else Modifier,
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFF141E33),
            ) {
                when (tool) {
                    "Code" -> CodeCompositionScreen()
                    "Effects" -> EffectCatalogScreen()
                    "Subtitle" -> AnalysisScreen()
                    "AI" -> AiScreen()
                    "Export" -> ProjectExportScreen()
                    "More" -> SettingsScreen()
                    else -> TimelineScreen(panel = tool)
                }
            }
        }

        // Bottom tool bar (compact icon + label).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF192134))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for ((label, icon) in tools) {
                val selected = tool == label && panelOpen
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) {
                                Brush.linearGradient(
                                    listOf(Color(0xFF2563EB), Color(0xFF1D4ED8)),
                                )
                            } else {
                                Brush.linearGradient(
                                    listOf(Color(0xFF1E293B), Color(0xFF1E293B)),
                                )
                            },
                        )
                        .border(
                            1.dp,
                            if (selected) Color(0xFF60A5FA) else Color(0x14FFFFFF),
                            RoundedCornerShape(12.dp),
                        )
                        .clickable {
                            if (tool == label) {
                                panelOpen = !panelOpen
                            } else {
                                tool = label
                                panelOpen = true
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            icon,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            label,
                            color = if (selected) {
                                Color.White
                            } else {
                                Color(0xFF94A3B8)
                            },
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}
