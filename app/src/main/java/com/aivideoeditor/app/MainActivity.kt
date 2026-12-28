package com.aivideoeditor.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.aivideoeditor.app.spikes.SpikeLogStore
import com.aivideoeditor.app.ui.AiScreen
import com.aivideoeditor.app.ui.AnalysisScreen
import com.aivideoeditor.app.ui.ProjectExportScreen
import com.aivideoeditor.app.ui.ProjectPreviewScreen
import com.aivideoeditor.app.ui.ProjectScreen
import com.aivideoeditor.app.ui.TimelineScreen

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                val context = LocalContext.current
                var selectedTab by remember { mutableIntStateOf(0) }
                val tabs = listOf("Project", "Timeline", "Preview", "Export", "Subtitle", "AI")

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    topBar = {
                        TopAppBar(
                            title = {
                                Text("${stringResource(R.string.app_name)} v${BuildConfig.VERSION_NAME}")
                            },
                            actions = {
                                TextButton(onClick = { SpikeLogStore.shareReport(context) }) {
                                    Text("Log Share")
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        ScrollableTabRow(selectedTabIndex = selectedTab) {
                            tabs.forEachIndexed { index, title ->
                                Tab(
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    text = { Text(title) }
                                )
                            }
                        }
                        when (selectedTab) {
                            0 -> ProjectScreen()
                            1 -> TimelineScreen()
                            2 -> ProjectPreviewScreen()
                            3 -> ProjectExportScreen()
                            4 -> AnalysisScreen()
                            5 -> AiScreen()
                        }
                    }
                }
            }
        }
    }
}
