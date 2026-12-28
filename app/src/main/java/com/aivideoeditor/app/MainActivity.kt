package com.aivideoeditor.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aivideoeditor.app.ui.AiScreen
import com.aivideoeditor.app.ui.AppSettings
import com.aivideoeditor.app.ui.EditorScreen
import com.aivideoeditor.app.ui.HELP_TEXT
import com.aivideoeditor.app.ui.ProjectScreen
import com.aivideoeditor.app.ui.SettingsScreen

/**
 * Redesign round: dark editor shell. Home has bottom navigation
 * (Projects | Templates | AI | Tools); editing happens on one
 * Editor screen with preview + timeline + tool bar, like a real
 * video editor. Layout ideas only; original code and design.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF3B82F6),
                    background = Color(0xFF0F172A),
                    surface = Color(0xFF192134),
                    onBackground = Color.White,
                    onSurface = Color.White,
                ),
            ) {
                val context = LocalContext.current
                var screen by remember { mutableStateOf("Projects") }
                var inEditor by remember { mutableStateOf(false) }
                var showHelp by remember { mutableStateOf(!AppSettings.helpSeen(context)) }

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .background(Color(0xFF0F172A)),
                    ) {
                        if (inEditor) {
                            EditorScreen(onBack = { inEditor = false })
                        } else {
                            Column(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f)) {
                                    when (screen) {
                                        "Projects" -> ProjectScreen(
                                            onOpenEditor = { inEditor = true },
                                        )
                                        "Templates" -> TemplatesScreen(
                                            onOpenEditor = { inEditor = true },
                                        )
                                        "AI" -> AiScreen()
                                        else -> SettingsScreen()
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF192134))
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                ) {
                                    for ((label, icon) in listOf(
                                        "Projects" to "▣",
                                        "Templates" to "▦",
                                        "AI" to "✧",
                                        "Tools" to "⚙",
                                    )) {
                                        val selected = screen == label
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (selected) {
                                                Color(0xFF2563EB)
                                            } else {
                                                Color.Transparent
                                            },
                                            onClick = { screen = label },
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(
                                                    horizontal = 16.dp,
                                                    vertical = 6.dp,
                                                ),
                                                horizontalAlignment =
                                                    Alignment.CenterHorizontally,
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
                        if (showHelp) {
                            AlertDialog(
                                onDismissRequest = {
                                    showHelp = false
                                    AppSettings.markHelpSeen(context)
                                },
                                title = { Text("স্বাগতম! কীভাবে শুরু করবে") },
                                text = { Text(HELP_TEXT) },
                                confirmButton = {
                                    TextButton(onClick = {
                                        showHelp = false
                                        AppSettings.markHelpSeen(context)
                                    }) { Text("বুঝেছি") }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplatesScreen(onOpenEditor: () -> Unit) {
    val templates = listOf(
        "YouTube 16:9" to "Hook, chapter title, subtitle",
        "Shorts 9:16" to "প্রথম ২ সেকেন্ডে hook, বড় subtitle",
        "Documentary" to "ধীর গতি, সাক্ষাৎকার lower third",
        "Cinematic 2.39:1" to "Letterbox, teal-orange look",
        "Advertisement" to "সমস্যা → সমাধান → CTA",
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Templates", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Style Pack বেছে Editor-এ Timeline থেকে pack চালু করো।",
            style = MaterialTheme.typography.bodySmall,
        )
        for ((title, subtitle) in templates) {
            Card(modifier = Modifier.fillMaxWidth(), onClick = onOpenEditor) {
                Column(Modifier.padding(16.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
