package com.neo56.renderpro

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neo56.renderpro.core.HistoryStore
import com.neo56.renderpro.core.JobStatus
import com.neo56.renderpro.engine.JobQueue
import com.neo56.renderpro.ui.AppState
import com.neo56.renderpro.ui.HistoryScreen
import com.neo56.renderpro.ui.Ink
import com.neo56.renderpro.ui.Line
import com.neo56.renderpro.ui.Muted
import com.neo56.renderpro.ui.NeoTheme
import com.neo56.renderpro.ui.Paper
import com.neo56.renderpro.ui.Pink
import com.neo56.renderpro.ui.QueueScreen
import com.neo56.renderpro.ui.RenderScreen
import com.neo56.renderpro.ui.YoutubeScreen

class MainActivity : ComponentActivity() {
    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        HistoryStore.load(this)
        if (Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            NeoTheme { NeoApp() }
        }
    }
}

@Composable
private fun NeoApp() {
    val state = remember { AppState() }
    val snackbar = remember { SnackbarHostState() }
    val jobs by JobQueue.jobs.collectAsState()
    val activeCount = jobs.count {
        it.status == JobStatus.MENUNGGU || it.status == JobStatus.BERJALAN
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            state.message = null
        }
    }

    Scaffold(
        containerColor = Paper,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column(
                Modifier.fillMaxWidth().background(Color.White)
                    .navigationBarsPadding()
            ) {
                Box(Modifier.fillMaxWidth().size(1.dp).background(Line))
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    val tabs = listOf(
                        "▶" to "Render", "⬇" to "YouTube",
                        "☰" to "Antrian", "◷" to "Riwayat"
                    )
                    tabs.forEachIndexed { i, (icon, label) ->
                        val selected = state.tab == i
                        Box(
                            Modifier.weight(1f).clickable { state.tab = i }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(contentAlignment = Alignment.TopEnd) {
                                    Text(
                                        icon, fontSize = 19.sp,
                                        color = if (selected) Ink else Muted
                                    )
                                    if (i == 2 && activeCount > 0) {
                                        Box(
                                            Modifier.clip(CircleShape).background(Pink)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                "$activeCount", color = Color.White,
                                                fontSize = 9.sp, fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                Text(
                                    label, fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Ink else Muted
                                )
                                if (selected) {
                                    Box(
                                        Modifier.padding(top = 3.dp).size(4.dp)
                                            .clip(CircleShape)
                                            .background(com.neo56.renderpro.ui.NeoGradient)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).statusBarsPadding()
                .background(Paper)
        ) {
            when (state.tab) {
                0 -> RenderScreen(state)
                1 -> YoutubeScreen(state)
                2 -> QueueScreen(state)
                else -> HistoryScreen(state)
            }
        }
    }
}
