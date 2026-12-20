package com.neo56.renderpro.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neo56.renderpro.core.HistoryStore
import com.neo56.renderpro.core.JobStatus
import com.neo56.renderpro.core.humanSize
import com.neo56.renderpro.engine.JobQueue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun QueueScreen(state: AppState) {
    val jobs by JobQueue.jobs.collectAsState()
    val active = jobs.count {
        it.status == JobStatus.MENUNGGU || it.status == JobStatus.BERJALAN
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        BrandHeader()
        ScreenTitle(
            "Antrian Render",
            if (active == 0) "Tidak ada proses berjalan" else "$active proses dalam antrian"
        )
        Spacer(Modifier.height(18.dp))

        if (jobs.isEmpty()) {
            NeoCard {
                Column {
                    Text("Antrian kosong", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Text(
                        "Mulai render atau download, prosesnya akan tampil di sini dan tetap jalan di latar belakang.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        jobs.asReversed().forEach { job ->
            NeoCard(Modifier.padding(bottom = 12.dp)) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            Column {
                                Text(job.title, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1)
                                Text(job.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                        }
                        val (label, color) = when (job.status) {
                            JobStatus.MENUNGGU -> "Menunggu" to Muted
                            JobStatus.BERJALAN ->
                                (if (job.progress >= 0) "${(job.progress * 100).toInt()}%" else "Berjalan") to Violet
                            JobStatus.SELESAI -> "Selesai ✓" to Color(0xFF1FA97A)
                            JobStatus.GAGAL -> "Gagal" to Color(0xFFC93B84)
                            JobStatus.DIBATALKAN -> "Dibatalkan" to Muted
                        }
                        Text(label, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    if (job.status == JobStatus.BERJALAN) {
                        Spacer(Modifier.height(12.dp))
                        if (job.progress >= 0) {
                            Box(
                                Modifier.fillMaxWidth().height(7.dp)
                                    .clip(RoundedCornerShape(50)).background(ChipBg)
                            ) {
                                Box(
                                    Modifier.fillMaxWidth(job.progress.coerceIn(0f, 1f))
                                        .height(7.dp).clip(RoundedCornerShape(50))
                                        .background(NeoGradient)
                                )
                            }
                        } else {
                            LinearProgressIndicator(
                                color = Violet, trackColor = ChipBg,
                                modifier = Modifier.fillMaxWidth().height(7.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        }
                    }
                    if (job.detail.isNotBlank()) {
                        Text(
                            job.detail, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                    if (job.status == JobStatus.MENUNGGU || job.status == JobStatus.BERJALAN) {
                        Spacer(Modifier.height(12.dp))
                        Box(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFFCE7F1))
                                .clickable { JobQueue.cancel(job) }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Batalkan proses ini", color = Color(0xFFC93B84),
                                fontWeight = FontWeight.Bold, fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        GhostButton("＋  Tambah Batch") { state.tab = 0 }
        if (jobs.any { it.status != JobStatus.MENUNGGU && it.status != JobStatus.BERJALAN }) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Bersihkan yang selesai") { JobQueue.removeFinished() }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
fun HistoryScreen(state: AppState) {
    val context = LocalContext.current
    val entries by HistoryStore.entries.collectAsState()
    val fmt = SimpleDateFormat("d MMM yyyy · HH:mm", Locale("id", "ID"))
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        BrandHeader()
        ScreenTitle("Riwayat", "Hasil render & download yang selesai")
        Spacer(Modifier.height(18.dp))

        if (entries.isEmpty()) {
            NeoCard {
                Column {
                    Text("Belum ada hasil", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Text(
                        "Video hasil render tersimpan di Movies/NEO56, MP3 di Music/NEO56.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        } else {
            NeoCard {
                Column {
                    entries.forEachIndexed { i, e ->
                        if (i > 0) HorizontalDivider(
                            color = Line, modifier = Modifier.padding(vertical = 12.dp)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                Column {
                                    Text(e.title, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1)
                                    Text(
                                        "${e.detail} · ${humanSize(e.sizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall, maxLines = 1
                                    )
                                    Text(
                                        fmt.format(Date(e.finishedAt)),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            NeoChip("Buka", false) {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(
                                            Uri.parse(e.uri),
                                            when {
                                                e.title.endsWith(".mp4") -> "video/mp4"
                                                e.title.endsWith(".mp3") -> "audio/mpeg"
                                                else -> "text/plain"
                                            }
                                        )
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(intent)
                                } catch (ex: Exception) {
                                    state.message = "Tidak ada aplikasi untuk membuka file ini"
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}
