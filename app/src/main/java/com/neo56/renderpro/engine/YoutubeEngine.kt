package com.neo56.renderpro.engine

import android.content.Context
import android.net.Uri
import com.neo56.renderpro.core.CoreLogic
import com.neo56.renderpro.core.HistoryEntry
import com.neo56.renderpro.core.HistoryStore
import com.neo56.renderpro.core.Job
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object YoutubeEngine {
    @Volatile private var initialized = false

    @Synchronized
    fun ensureInit(context: Context) {
        if (initialized) return
        YoutubeDL.getInstance().init(context)
        try { FFmpeg.getInstance().init(context) } catch (e: Exception) { }
        initialized = true
    }

    private fun report(job: Job, progress: Float, detail: String) {
        job.progress = progress.coerceIn(-1f, 1f); job.detail = detail
        JobQueue.refresh()
    }

    private suspend fun exec(
        job: Job, request: YoutubeDLRequest, base: Float, span: Float, label: String
    ): String = withContext(Dispatchers.IO) {
        val pid = "neo56_${job.id}_${System.nanoTime()}"
        EngineControl.cancelAction = { YoutubeDL.getInstance().destroyProcessById(pid) }
        try {
            val response = YoutubeDL.getInstance().execute(request, pid) { progress, _, _ ->
                if (progress >= 0) report(job, base + span * (progress / 100f), label)
            }
            response.out ?: ""
        } finally {
            EngineControl.cancelAction = null
        }
    }

    private fun saveResult(
        context: Context, file: File, treeUri: String?, kind: String, mime: String
    ): Uri = if (treeUri != null) {
        MediaSaver.saveToTree(context, file, file.name, mime, Uri.parse(treeUri))
    } else {
        MediaSaver.saveToPublic(context, file, file.name, mime, kind)
    }

    suspend fun run(context: Context, job: Job.Youtube): Int {
        val cfg = job.config
        report(job, -1f, "Menyiapkan yt-dlp…")
        withContext(Dispatchers.IO) { ensureInit(context) }
        val work = File(context.cacheDir, "yt_${job.id}").apply { mkdirs() }
        try {
            return when (cfg.mode) {
                "channel" -> scrapeChannel(context, job, work)
                "playlist" -> playlistCut(context, job, work)
                else -> downloadVideos(context, job, work)
            }
        } finally {
            work.deleteRecursively()
        }
    }

    private suspend fun downloadVideos(context: Context, job: Job.Youtube, work: File): Int {
        val cfg = job.config
        val known = HistoryStore.downloadedUrls(context)
        var done = 0
        cfg.links.forEachIndexed { i, link ->
            if (JobQueue.isCancelled(job)) throw RenderCancelled()
            val url = CoreLogic.stripPlaylistParam(link)
            if (cfg.skipDownloaded && url in known) {
                report(job, (i + 1f) / cfg.links.size, "Dilewati (sudah pernah): $url")
                return@forEachIndexed
            }
            val before = work.listFiles()?.map { it.name }?.toSet() ?: emptySet()
            val req = YoutubeDLRequest(url).apply {
                addOption("-x")
                addOption("--audio-format", "mp3")
                addOption("--audio-quality", "${cfg.qualityKbps}K")
                addOption("--no-playlist")
                addOption("-o", File(work, "%(title)s.%(ext)s").absolutePath)
            }
            exec(
                job, req, i.toFloat() / cfg.links.size, 1f / cfg.links.size,
                "Mengunduh ${i + 1}/${cfg.links.size}…"
            )
            val produced = (work.listFiles()?.filter { it.name !in before && it.extension == "mp3" }
                ?: emptyList())
            produced.forEach { file ->
                val uri = saveResult(context, file, cfg.outputTreeUri, "audio", "audio/mpeg")
                HistoryStore.add(
                    context, HistoryEntry(
                        job.id + "_$i", "youtube", file.name,
                        "MP3 · ${cfg.qualityKbps} kbps", uri.toString(),
                        file.length(), System.currentTimeMillis()
                    )
                )
                done++
            }
            if (produced.isNotEmpty()) HistoryStore.markDownloaded(context, url)
        }
        return done
    }

    private suspend fun scrapeChannel(context: Context, job: Job.Youtube, work: File): Int {
        val cfg = job.config
        val url = CoreLogic.normalizeChannelUrl(cfg.links.first())
        report(job, -1f, "Mengambil daftar video channel…")
        val req = YoutubeDLRequest(url).apply {
            addOption("--flat-playlist")
            addOption("--dump-json")
            addOption("--no-warnings")
            addOption("--playlist-end", cfg.channelLimit.toString())
        }
        val out = exec(job, req, 0f, 0.9f, "Mengambil daftar video channel…")
        val links = mutableListOf<String>()
        var channelName = "channel"
        out.lineSequence().forEach { line ->
            val t = line.trim()
            if (!t.startsWith("{")) return@forEach
            try {
                val o = JSONObject(t)
                val id = o.optString("id")
                val uploader = o.optString("uploader").ifBlank { o.optString("channel") }
                if (uploader.isNotBlank()) channelName = uploader
                val link = o.optString("webpage_url").ifBlank { o.optString("url") }
                links.add(
                    when {
                        link.startsWith("http") && link.contains("watch") -> link
                        id.isNotBlank() -> "https://www.youtube.com/watch?v=$id"
                        else -> return@forEach
                    }
                )
            } catch (e: Exception) { }
        }
        if (links.isEmpty()) throw IllegalStateException("Tidak ada link ditemukan dari channel ini")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(work, "${CoreLogic.sanitizeFileName(channelName)}_$stamp.txt")
        file.writeText(links.joinToString("\n"))
        val uri = saveResult(context, file, cfg.outputTreeUri, "download", "text/plain")
        HistoryStore.add(
            context, HistoryEntry(
                job.id, "youtube", file.name, "${links.size} link channel",
                uri.toString(), file.length(), System.currentTimeMillis()
            )
        )
        report(job, 1f, "Berhasil: ${links.size} link tersimpan")
        return links.size
    }

    private suspend fun playlistCut(context: Context, job: Job.Youtube, work: File): Int {
        val cfg = job.config
        var done = 0
        cfg.links.forEachIndexed { li, link ->
            if (JobQueue.isCancelled(job)) throw RenderCancelled()
            val base = li.toFloat() / cfg.links.size
            val span = 1f / cfg.links.size
            report(job, base, "Mengambil info chapter…")
            val infoOut = exec(
                job, YoutubeDLRequest(link).apply {
                    addOption("--dump-single-json"); addOption("--no-warnings")
                }, base, span * 0.1f, "Mengambil info chapter…"
            )
            val info = JSONObject(infoOut.substring(infoOut.indexOf('{')))
            val chapters = info.optJSONArray("chapters")
            if (chapters == null || chapters.length() == 0) {
                // Fallback: satu MP3 utuh
                val before = work.listFiles()?.map { it.name }?.toSet() ?: emptySet()
                exec(
                    job, YoutubeDLRequest(link).apply {
                        addOption("-x"); addOption("--audio-format", "mp3")
                        addOption("--audio-quality", "${cfg.qualityKbps}K")
                        addOption("-o", File(work, "%(title)s.%(ext)s").absolutePath)
                    }, base + span * 0.1f, span * 0.9f, "Tidak ada chapter, unduh MP3 utuh…"
                )
                (work.listFiles()?.filter { it.name !in before && it.extension == "mp3" }
                    ?: emptyList()).forEach { file ->
                    val uri = saveResult(context, file, cfg.outputTreeUri, "audio", "audio/mpeg")
                    HistoryStore.add(
                        context, HistoryEntry(
                            job.id + "_$li", "youtube", file.name,
                            "MP3 utuh · ${cfg.qualityKbps} kbps", uri.toString(),
                            file.length(), System.currentTimeMillis()
                        )
                    )
                    done++
                }
                return@forEachIndexed
            }
            // Unduh audio mentah sekali, lalu potong per chapter dengan FFmpeg
            val rawTemplate = File(work, "raw_$li.%(ext)s").absolutePath
            exec(
                job, YoutubeDLRequest(link).apply {
                    addOption("-f", "bestaudio")
                    addOption("-o", rawTemplate)
                }, base + span * 0.1f, span * 0.5f, "Mengunduh audio…"
            )
            val raw = work.listFiles()?.firstOrNull { it.name.startsWith("raw_$li.") }
                ?: throw IllegalStateException("Audio mentah tidak ditemukan setelah download")
            for (ci in 0 until chapters.length()) {
                if (JobQueue.isCancelled(job)) throw RenderCancelled()
                val ch = chapters.getJSONObject(ci)
                val start = ch.optDouble("start_time", 0.0)
                val end = ch.optDouble("end_time", 0.0)
                val title = CoreLogic.cleanChapterTitle(ch.optString("title", "Track ${ci + 1}"))
                val outFile = File(
                    work, "%02d - %s.mp3".format(ci + 1, CoreLogic.sanitizeFileName(title))
                )
                val durArg = if (end > start) " -t ${"%.3f".format(Locale.US, end - start)}" else ""
                report(
                    job, base + span * (0.6f + 0.4f * ci / chapters.length()),
                    "Memotong ${ci + 1}/${chapters.length()}: $title"
                )
                RenderEngine.runFfmpeg(
                    "-y -ss ${"%.3f".format(Locale.US, start)} -i \"${raw.absolutePath}\"$durArg " +
                        "-vn -c:a libmp3lame -b:a ${cfg.qualityKbps}k \"${outFile.absolutePath}\"",
                    job
                )
                val uri = saveResult(context, outFile, cfg.outputTreeUri, "audio", "audio/mpeg")
                HistoryStore.add(
                    context, HistoryEntry(
                        job.id + "_${li}_$ci", "youtube", outFile.name,
                        "Chapter MP3 · ${cfg.qualityKbps} kbps", uri.toString(),
                        outFile.length(), System.currentTimeMillis()
                    )
                )
                done++
            }
            raw.delete()
        }
        return done
    }
}
