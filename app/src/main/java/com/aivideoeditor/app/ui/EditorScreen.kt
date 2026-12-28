package com.aivideoeditor.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Redesign round: one real editor screen — preview canvas on top,
 * timeline/tool panel in the middle, tool bar at the bottom
 * (layout idea from reference editors, original code and design).
 * Existing feature screens are reused as panels so nothing is lost.
 */
@Composable
fun EditorScreen(onBack: () -> Unit, startTool: String = "Media") {
    var tool by remember { mutableStateOf(startTool) }
    val tools = listOf(
        "Timeline" to "▦",
        "Media" to "▣",
        "Audio" to "♪",
        "Text" to "T",
        "Graphics" to "◆",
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
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onBack) { Text("← Projects", color = Color.White) }
            Text(
                "Editor",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
            )
            Button(onClick = { tool = "Export" }) { Text("Export") }
        }

        // Preview canvas (~38% of the editor).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.38f)
                .background(Color.Black),
        ) {
            ProjectPreviewScreen(compact = true)
        }

        // Tool panel: timeline by default; other tools open their
        // existing panels here instead of switching tabs.
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.62f),
            color = Color(0xFF141E33),
        ) {
            // UI fix round: every tool opens ONLY its own menu/panel.
            when (tool) {
                "Subtitle" -> AnalysisScreen()
                "AI" -> AiScreen()
                "Export" -> ProjectExportScreen()
                "More" -> SettingsScreen()
                else -> TimelineScreen(panel = tool)
            }
        }

        // Bottom tool bar.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF192134))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for ((label, icon) in tools) {
                val selected = tool == label
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (selected) Color(0xFF3B82F6) else Color(0x14FFFFFF),
                    ),
                    color = if (selected) Color(0xFF2563EB) else Color(0xFF1E293B),
                    onClick = { tool = label },
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(icon, color = Color.White)
                        Text(
                            label,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}
