package com.neo56.renderpro.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neo56.renderpro.core.CoreLogic
import com.neo56.renderpro.core.HistoryStore
import com.neo56.renderpro.core.Job
import com.neo56.renderpro.core.YoutubeConfig
import com.neo56.renderpro.engine.JobQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun YoutubeScreen(state: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val txtPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.readText() ?: ""
                }
                val urls = CoreLogic.extractUrls(text)
                if (urls.isEmpty()) state.message = "Tidak ada link di file TXT itu"
                else {
                    state.ytLinks = (state.ytLinks.trim() + "\n" + urls.joinToString("\n")).trim()
                    state.message = "${urls.size} link diimpor dari TXT"
                }
            }
        }
    }
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (e: Exception) { }
            state.ytOutputTree = uri.toString()
            state.ytOutputLabel = "Folder pilihan: " +
                (uri.lastPathSegment?.substringAfterLast(':') ?: "folder")
        }
    }

    val links = CoreLogic.extractUrls(state.ytLinks)
    val validLinks = links.filter { CoreLogic.isYouTubeUrl(it) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        BrandHeader()
        ScreenTitle("YouTube Tool", "Ambil audio untuk bahan render")

        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(ChipBg)
                .padding(4.dp)
        ) {
            listOf("video" to "Video", "channel" to "Channel", "playlist" to "Playlist")
                .forEach { (mode, label) ->
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(50))
                            .background(if (state.ytMode == mode) Color.White else Color.Transparent)
                            .clickable { state.ytMode = mode }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = if (state.ytMode == mode) Ink else Muted
                        )
                    }
                }
        }

        SectionLabel(
            when (state.ytMode) {
                "channel" -> "Link channel"
                "playlist" -> "Link playlist / video ber-chapter"
                else -> "Link video"
            }
        )
        OutlinedTextField(
            value = state.ytLinks,
            onValueChange = { state.ytLinks = it },
            placeholder = {
                Text(
                    when (state.ytMode) {
                        "channel" -> "https://www.youtube.com/@namachannel"
                        "playlist" -> "Tempel link playlist, satu per baris"
                        else -> "Tempel link video, satu per baris"
                    }
                )
            },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(11.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeoChip("${validLinks.size} link valid", validLinks.isNotEmpty()) { }
            NeoChip("Tempel", false) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                if (clip.isNullOrBlank()) state.message = "Clipboard kosong"
                else state.ytLinks = (state.ytLinks.trim() + "\n" + clip.trim()).trim()
            }
            NeoChip("Impor TXT", false) { txtPicker.launch(arrayOf("text/plain")) }
            if (state.ytLinks.isNotBlank()) NeoChip("Bersihkan", false) { state.ytLinks = "" }
        }
        if (links.size > validLinks.size) {
            Text(
                "${links.size - validLinks.size} link bukan YouTube akan dilewati.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (state.ytMode == "channel") {
            SectionLabel("Jumlah video yang diambil")
            Row {
                Box(Modifier.weight(1f)) {
                    Stepper("Video", state.ytLimit, 1, 500) { state.ytLimit = it }
                }
                Spacer(Modifier.weight(2f))
            }
        } else {
            SectionLabel("Kualitas MP3")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(128, 192, 320).forEach { q ->
                    NeoChip("$q kbps", state.ytQuality == q) { state.ytQuality = q }
                }
            }
        }

        SectionLabel("Simpan ke")
        NeoCard {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { folderPicker.launch(null) }
                ) {
                    Box(Modifier.weight(1f)) {
                        Column {
                            Text(state.ytOutputLabel, style = MaterialTheme.typography.titleMedium, color = Ink)
                            Text(
                                if (state.ytMode == "channel") "File TXT hasil scraping"
                                else "Folder output MP3",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Text("›", color = Color(0xFFC4C9D1), fontSize = 20.sp)
                }
                if (state.ytOutputTree != null) {
                    HorizontalDivider(color = Line, modifier = Modifier.padding(vertical = 10.dp))
                    Text(
                        "Pakai folder bawaan lagi", color = Violet,
                        fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                        modifier = Modifier.clickable {
                            state.ytOutputTree = null
                            state.ytOutputLabel = "Download / NEO56 (bawaan)"
                        }
                    )
                }
            }
        }

        if (state.ytMode == "video") {
            Spacer(Modifier.height(12.dp))
            NeoCard {
                ToggleRow(
                    "Lewati yang sudah didownload",
                    "${HistoryStore.downloadedUrls(context).size} URL di histori",
                    state.ytSkip
                ) { state.ytSkip = it }
            }
        }

        Spacer(Modifier.height(22.dp))
        GradientButton(
            when (state.ytMode) {
                "channel" -> "Scrape Link Channel"
                "playlist" -> "Proses Playlist"
                else -> "Download MP3"
            },
            enabled = validLinks.isNotEmpty()
        ) {
            val config = YoutubeConfig(
                mode = state.ytMode,
                links = if (state.ytMode == "channel") listOf(validLinks.first()) else validLinks,
                qualityKbps = state.ytQuality,
                channelLimit = state.ytLimit,
                skipDownloaded = state.ytSkip,
                outputTreeUri = state.ytOutputTree
            )
            JobQueue.enqueue(context, Job.Youtube(JobQueue.newId(), config))
            state.message = "Masuk antrian YouTube Tool"
            state.tab = 2
        }
        Spacer(Modifier.height(28.dp))
    }
}
