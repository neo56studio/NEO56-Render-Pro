package com.neo56.renderpro.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neo56.renderpro.core.CoreLogic
import com.neo56.renderpro.core.Effects
import com.neo56.renderpro.core.Job
import com.neo56.renderpro.core.RenderConfig
import com.neo56.renderpro.engine.JobQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RenderScreen(state: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showEffects by remember { mutableStateOf(false) }

    fun persist(uri: android.net.Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (e: Exception) { }
    }

    val audioPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { persist(it) }
            state.audios = uris.map { PickedFile(it, FileStaging.displayName(context, it)) }
            state.audioSourceLabel = "${uris.size} file dipilih"
        }
    }
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            persist(uri)
            scope.launch {
                val files = withContext(Dispatchers.IO) {
                    FileStaging.listAudioInTree(context, uri)
                }
                if (files.isEmpty()) {
                    state.message = "Tidak ada file audio di folder itu"
                } else {
                    state.audios = files
                    state.audioSourceLabel = "Folder · ${files.size} lagu"
                }
            }
        }
    }
    val bgPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            persist(uri)
            val mime = FileStaging.mimeOf(context, uri)
            val picked = PickedFile(
                uri, FileStaging.displayName(context, uri), mime.startsWith("video/")
            )
            state.background = picked
            scope.launch {
                state.bgPreview = withContext(Dispatchers.IO) {
                    FileStaging.loadPreview(context, picked)
                }
            }
        }
    }
    val overlayPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            persist(uri)
            val mime = FileStaging.mimeOf(context, uri)
            state.overlay = PickedFile(
                uri, FileStaging.displayName(context, uri), mime.startsWith("video/")
            )
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        BrandHeader()
        ScreenTitle("Render Studio", "Buat video musik kompilasi 720p")

        SectionLabel("Audio")
        NeoCard {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Column {
                            Text(state.audioSourceLabel, style = MaterialTheme.typography.titleMedium, color = Ink)
                            Text(
                                if (state.audios.isEmpty()) "Pilih file lagu atau satu folder"
                                else state.audios.take(2).joinToString(", ") { it.name } +
                                    if (state.audios.size > 2) " …" else "",
                                style = MaterialTheme.typography.bodySmall, maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeoChip("Pilih File Lagu", false) { audioPicker.launch(arrayOf("audio/*")) }
                    NeoChip("Pilih Folder", false) { folderPicker.launch(null) }
                    if (state.audios.isNotEmpty()) NeoChip("Bersihkan", false) {
                        state.audios = emptyList(); state.audioSourceLabel = "Belum dipilih"
                    }
                }
            }
        }

        SectionLabel("Background")
        val bg = state.background
        if (bg != null && state.bgPreview != null) {
            Box(
                Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(20.dp))
                    .background(ChipBg)
            ) {
                Image(
                    state.bgPreview!!.asImageBitmap(), contentDescription = "Background",
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                )
                Box(
                    Modifier.align(Alignment.BottomStart).padding(12.dp)
                        .clip(RoundedCornerShape(50)).background(Color(0x8C10141B))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        (if (bg.isVideo) "Video · " else "Gambar · ") + bg.name,
                        color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(12.dp)
                        .clip(RoundedCornerShape(50)).background(Color.White)
                        .clickable { bgPicker.launch(arrayOf("image/*", "video/*")) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) { Text("Ganti", color = Ink, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
            }
        } else {
            NeoCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { bgPicker.launch(arrayOf("image/*", "video/*")) }
                ) {
                    Box(Modifier.weight(1f)) {
                        Column {
                            Text(bg?.name ?: "Pilih background", style = MaterialTheme.typography.titleMedium, color = Ink)
                            Text("Gambar atau video, akan di-loop", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text("›", color = Color(0xFFC4C9D1), fontSize = 20.sp)
                }
            }
        }

        SectionLabel("Overlay (opsional)")
        NeoCard {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Column {
                            Text(state.overlay?.name ?: "Tanpa overlay", style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1)
                            Text("Logo / teks transparan di atas video", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    NeoChip(if (state.overlay == null) "Pilih" else "Ganti", false) {
                        overlayPicker.launch(arrayOf("image/*", "video/*"))
                    }
                    if (state.overlay != null) {
                        Spacer(Modifier.padding(horizontal = 4.dp))
                        NeoChip("Hapus", false) { state.overlay = null }
                    }
                }
                if (state.overlay != null) {
                    HorizontalDivider(color = Line, modifier = Modifier.padding(vertical = 12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Opacity", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = state.overlayOpacity,
                            onValueChange = { state.overlayOpacity = it },
                            valueRange = 0.1f..1f,
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            colors = SliderDefaults.colors(thumbColor = Violet, activeTrackColor = Violet)
                        )
                        Text("${(state.overlayOpacity * 100).toInt()}%", fontWeight = FontWeight.SemiBold, color = Ink)
                    }
                    ToggleRow(
                        "Screen Mode", "Hapus latar hitam overlay",
                        state.overlayScreen
                    ) { state.overlayScreen = it }
                }
            }
        }

        SectionLabel("Pengaturan")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                Stepper("Lagu / video", state.songsPerVideo, 1, 50) { state.songsPerVideo = it }
            }
            Box(Modifier.weight(1f)) {
                Stepper("Output", state.totalOutput, 1, 20) { state.totalOutput = it }
            }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White)
                    .border(1.dp, Line, RoundedCornerShape(16.dp)).padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("720p", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
                    Text("25 FPS", fontSize = 9.5.sp, color = Faint, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        NeoCard {
            ToggleRow(
                "Normalize Loudnorm", "Samakan volume semua lagu (-14 LUFS)",
                state.loudnorm
            ) { state.loudnorm = it }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = state.batchName,
            onValueChange = { state.batchName = it },
            label = { Text("Nama batch (opsional)") },
            placeholder = { Text("Mis. Lofi 2026") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        SectionLabel("Efek")
        NeoCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { showEffects = true }
            ) {
                Box(Modifier.weight(1f)) {
                    Column {
                        Text("Efek visual", style = MaterialTheme.typography.titleMedium, color = Ink)
                        Text(state.effects.summary(), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("›", color = Color(0xFFC4C9D1), fontSize = 20.sp)
            }
        }

        Spacer(Modifier.height(22.dp))
        val ready = state.audios.isNotEmpty() && state.background != null && !state.preparing
        GradientButton(
            if (state.preparing) "Menyiapkan file…" else "Mulai Render",
            enabled = ready
        ) {
            state.preparing = true
            scope.launch {
                try {
                    val jobId = JobQueue.newId()
                    val config = withContext(Dispatchers.IO) {
                        val audioFiles = state.audios.map {
                            FileStaging.copyToStaging(context, it, "job_$jobId")
                        }
                        val bgFile = FileStaging.copyToStaging(context, state.background!!, "job_$jobId")
                        val ovFile = state.overlay?.let {
                            FileStaging.copyToStaging(context, it, "job_$jobId")
                        }
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        RenderConfig(
                            batchName = state.batchName.ifBlank { "NEO56_$stamp" },
                            audioPaths = audioFiles.map { it.absolutePath },
                            audioTitles = state.audios.map { CoreLogic.titleFromFileName(it.name) },
                            bgPath = bgFile.absolutePath,
                            bgIsVideo = state.background!!.isVideo,
                            overlayPath = ovFile?.absolutePath,
                            overlayIsVideo = state.overlay?.isVideo ?: false,
                            overlayOpacity = state.overlayOpacity,
                            overlayScreen = state.overlayScreen,
                            songsPerVideo = state.songsPerVideo,
                            totalOutput = state.totalOutput,
                            loudnorm = state.loudnorm,
                            effects = state.effects
                        )
                    }
                    JobQueue.enqueue(context, Job.Render(jobId, config))
                    state.message = "Batch masuk antrian render"
                    state.tab = 2
                } catch (e: Exception) {
                    state.message = "Gagal menyiapkan: ${e.message}"
                } finally {
                    state.preparing = false
                }
            }
        }
        if (state.audios.isEmpty() || state.background == null) {
            Text(
                "Pilih audio dan background dulu untuk mulai.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
        Spacer(Modifier.height(28.dp))
    }

    if (showEffects) {
        ModalBottomSheet(
            onDismissRequest = { showEffects = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Paper
        ) {
            EffectsSheet(state) { showEffects = false }
        }
    }
}

@Composable
private fun EffectsSheet(state: AppState, onDone: () -> Unit) {
    val cfg = state.effects
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 8.dp)
    ) {
        Text("Efek Visual", style = MaterialTheme.typography.titleLarge, color = Ink)
        Text("Mengikuti ketukan lagu", style = MaterialTheme.typography.bodySmall)

        SectionLabel("BPM")
        NeoCard {
            Column {
                ToggleRow(
                    "BPM otomatis", "Terdeteksi dari lagu pertama",
                    cfg.bpmAuto
                ) { state.effects = cfg.copy(bpmAuto = it) }
                if (!cfg.bpmAuto) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Manual", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = cfg.bpmManual,
                            onValueChange = { state.effects = cfg.copy(bpmManual = it) },
                            valueRange = 60f..180f,
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            colors = SliderDefaults.colors(thumbColor = Violet, activeTrackColor = Violet)
                        )
                        Text("${cfg.bpmManual.toInt()} BPM", fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
            }
        }

        SectionLabel("Gerakan & suasana")
        NeoCard {
            Column {
                ToggleRow("❄  Snow", "Salju jatuh halus", cfg.snow) {
                    state.effects = cfg.copy(snow = it)
                }
                HorizontalDivider(color = Line, modifier = Modifier.padding(vertical = 10.dp))
                ToggleRow("◎  Zoom Pulse", "Zoom mengikuti beat", cfg.zoomPulse) {
                    state.effects = cfg.copy(zoomPulse = it)
                }
                HorizontalDivider(color = Line, modifier = Modifier.padding(vertical = 10.dp))
                ToggleRow("◐  Vignette", "Tepian gelap lembut", cfg.vignette) {
                    state.effects = cfg.copy(vignette = it)
                }
                HorizontalDivider(color = Line, modifier = Modifier.padding(vertical = 10.dp))
                ToggleRow("▦  Ken Burns", "Pan + zoom sinematik perlahan", cfg.kenBurns) {
                    state.effects = cfg.copy(kenBurns = it)
                }
            }
        }

        SectionLabel("Warna")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Effects.GRADE_PRESETS.keys.take(3).forEach { grade ->
                NeoChip(grade.substringBefore(" ("), cfg.grade == grade) {
                    state.effects = cfg.copy(grade = grade)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Effects.GRADE_PRESETS.keys.drop(3).forEach { grade ->
                NeoChip(grade.substringBefore(" ("), cfg.grade == grade) {
                    state.effects = cfg.copy(grade = grade)
                }
            }
        }

        SectionLabel("Particle FX")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeoChip("Snow", cfg.particleSnow) { state.effects = cfg.copy(particleSnow = !cfg.particleSnow) }
            NeoChip("Rain", cfg.particleRain) { state.effects = cfg.copy(particleRain = !cfg.particleRain) }
            NeoChip("Bokeh", cfg.particleBokeh) { state.effects = cfg.copy(particleBokeh = !cfg.particleBokeh) }
        }
        if (cfg.particleSnow || cfg.particleRain || cfg.particleBokeh) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Text("Opacity", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = cfg.particleOpacity,
                    onValueChange = { state.effects = cfg.copy(particleOpacity = it) },
                    valueRange = 0.1f..1f,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    colors = SliderDefaults.colors(thumbColor = Violet, activeTrackColor = Violet)
                )
                Text("${(cfg.particleOpacity * 100).toInt()}%", fontWeight = FontWeight.SemiBold, color = Ink)
            }
        }

        Spacer(Modifier.height(22.dp))
        GradientButton("Terapkan Efek") { onDone() }
        Spacer(Modifier.height(30.dp))
    }
}
