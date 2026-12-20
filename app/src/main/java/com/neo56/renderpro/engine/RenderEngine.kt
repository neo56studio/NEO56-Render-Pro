package com.neo56.renderpro.engine

import android.content.Context
import com.antonkarpenko.ffmpegkit.FFmpegKit
import com.antonkarpenko.ffmpegkit.FFprobeKit
import com.antonkarpenko.ffmpegkit.ReturnCode
import com.neo56.renderpro.core.CoreLogic
import com.neo56.renderpro.core.Effects
import com.neo56.renderpro.core.HistoryEntry
import com.neo56.renderpro.core.HistoryStore
import com.neo56.renderpro.core.Job
import com.neo56.renderpro.core.RenderConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlin.random.Random

class RenderCancelled : Exception("Dibatalkan pengguna")

object RenderEngine {

    private fun q(path: String): String = "\"" + path.replace("\"", "") + "\""

    /** Jalankan ffmpeg; return log. Lempar bila gagal/dibatalkan. */
    suspend fun runFfmpeg(
        command: String,
        job: Job,
        expectedDurationSec: Double = 0.0,
        onProgress: (Float) -> Unit = {}
    ): String = suspendCancellableCoroutine { cont ->
        val session = FFmpegKit.executeAsync(command, { s ->
            EngineControl.cancelAction = null
            if (!cont.isActive) return@executeAsync
            when {
                JobQueue.isCancelled(job) -> cont.resumeWith(Result.failure(RenderCancelled()))
                ReturnCode.isSuccess(s.returnCode) -> cont.resume(s.allLogsAsString ?: "")
                ReturnCode.isCancel(s.returnCode) ->
                    cont.resumeWith(Result.failure(RenderCancelled()))
                else -> cont.resumeWith(
                    Result.failure(
                        IllegalStateException(
                            "FFmpeg gagal (${s.returnCode}): " +
                                (s.allLogsAsString ?: "").takeLast(600)
                        )
                    )
                )
            }
        }, { }, { stats ->
            if (expectedDurationSec > 0) {
                val p = (stats.time / 1000.0 / expectedDurationSec).toFloat()
                onProgress(p.coerceIn(0f, 1f))
            }
        })
        EngineControl.cancelAction = { FFmpegKit.cancel(session.sessionId) }
        cont.invokeOnCancellation { FFmpegKit.cancel(session.sessionId) }
    }

    fun probeDuration(path: String): Double {
        val info = FFprobeKit.getMediaInformation(path).mediaInformation ?: return 0.0
        return info.duration?.toDoubleOrNull() ?: 0.0
    }

    private fun isCompatibleAac(path: String): Boolean {
        val info = FFprobeKit.getMediaInformation(path).mediaInformation ?: return false
        val stream = info.streams?.firstOrNull { it.type == "audio" } ?: return false
        val bitrate = stream.bitrate?.toLongOrNull()
        return stream.codec == "aac" &&
            stream.sampleRate?.toIntOrNull() == 44100 &&
            bitrate != null && bitrate >= 128_000
    }

    private suspend fun loudnormFilter(path: String, job: Job): String {
        val base = "loudnorm=I=-14:TP=-1.5:LRA=11"
        return try {
            val log = runFfmpeg(
                "-hide_banner -i ${q(path)} -vn -af \"$base:print_format=json\" -f null -", job
            )
            val json = Regex("\\{[^{}]*\"input_i\"[^{}]*\\}").find(log)?.value
                ?: return base
            fun field(name: String): String? =
                Regex("\"$name\"\\s*:\\s*\"([^\"]+)\"").find(json)?.groupValues?.get(1)
            val i = field("input_i"); val tp = field("input_tp")
            val lra = field("input_lra"); val th = field("input_thresh")
            val off = field("target_offset") ?: "0"
            if (i == null || tp == null || lra == null || th == null) base
            else "$base:measured_I=$i:measured_TP=$tp:measured_LRA=$lra:measured_thresh=$th:offset=$off:linear=true"
        } catch (e: RenderCancelled) {
            throw e
        } catch (e: Exception) {
            base
        }
    }

    private suspend fun standardize(
        src: String, outDir: File, loudnorm: Boolean, job: Job
    ): File {
        val name = "std_" + CoreLogic.sanitizeFileName(File(src).nameWithoutExtension) + ".m4a"
        val out = File(outDir, name)
        if (out.exists() && out.length() > 0 && !loudnorm) return out
        if (!loudnorm && isCompatibleAac(src)) {
            if (src.lowercase().endsWith(".m4a")) {
                File(src).copyTo(out, overwrite = true)
            } else {
                runFfmpeg("-y -i ${q(src)} -vn -c:a copy ${q(out.absolutePath)}", job)
            }
            return out
        }
        val af = if (loudnorm) " -af \"${loudnormFilter(src, job)}\"" else ""
        runFfmpeg(
            "-y -i ${q(src)} -vn$af -ar 44100 -ac 2 -c:a aac -b:a 192k ${q(out.absolutePath)}",
            job
        )
        return out
    }

    private suspend fun detectBpm(path: String, job: Job): Double {
        return try {
            val log = runFfmpeg(
                "-hide_banner -t 60 -i ${q(path)} -vn -ac 1 -ar 22050 " +
                    "-af \"asetnsamples=n=1024:p=0,astats=metadata=1:reset=1," +
                    "ametadata=print:key=lavfi.astats.Overall.RMS_level\" -f null -",
                job
            )
            CoreLogic.estimateBpmFromRms(CoreLogic.parseRmsLevels(log), 22050.0 / 1024) ?: 120.0
        } catch (e: RenderCancelled) {
            throw e
        } catch (e: Exception) {
            120.0
        }
    }

    private val devices = listOf(
        "Apple" to "iPhone 14 Pro", "Apple" to "iPhone 13",
        "Samsung" to "Galaxy S23 Ultra", "Samsung" to "Galaxy S22",
        "Xiaomi" to "Xiaomi 13 Pro", "OPPO" to "Find X5 Pro",
        "vivo" to "Vivo V27 Pro", "Sony" to "Xperia 1 V",
        "GoPro" to "HERO11 Black", "DJI" to "Osmo Action 4"
    )
    private val encoders = listOf(
        "Lavf60.3.100", "Lavf59.27.100", "Lavf58.76.100", "HandBrake 1.7.2", "Lavf61.1.100"
    )

    private suspend fun injectMetadata(file: File, comment: String, job: Job) {
        val rnd = Random.Default
        val (make, model) = devices.random(rnd)
        val encoder = encoders.random(rnd) + " (${rnd.nextInt(100, 1000)})"
        val date = Date(
            System.currentTimeMillis() -
                (rnd.nextDouble(0.0, 60.0) * 86_400_000).toLong()
        )
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.000000'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        val tmp = File(file.parentFile, file.name + ".meta.mp4")
        try {
            runFfmpeg(
                "-y -i ${q(file.absolutePath)} -map 0 -map_metadata -1 -map_chapters -1 -c copy " +
                    "-metadata creation_time=${fmt.format(date)} " +
                    "-metadata encoder=${q(encoder)} -metadata encoding_tool=${q(encoder)} " +
                    "-metadata make=${q(make)} -metadata model=${q(model)} " +
                    "-metadata comment=${q(comment.ifBlank { "neo56_render_pro" })} " +
                    "-movflags +faststart+use_metadata_tags ${q(tmp.absolutePath)}",
                job
            )
            if (tmp.exists() && tmp.length() > 0) {
                file.delete(); tmp.renameTo(file)
            }
        } catch (e: RenderCancelled) {
            tmp.delete(); throw e
        } catch (e: Exception) {
            tmp.delete() // file asli dipertahankan
        }
    }

    /** Render satu batch penuh. Return jumlah video berhasil. */
    suspend fun renderBatch(context: Context, job: Job.Render): Int {
        val cfg: RenderConfig = job.config
        val work = File(context.cacheDir, "render_${job.id}").apply { mkdirs() }
        fun report(progress: Float, detail: String) {
            job.progress = progress.coerceIn(0f, 1f); job.detail = detail
            JobQueue.refresh()
        }
        try {
            // 1) Standardisasi semua lagu unik (berurutan: hemat RAM HP)
            val stdByPath = LinkedHashMap<String, File>()
            val durByPath = HashMap<String, Double>()
            cfg.audioPaths.forEachIndexed { i, path ->
                if (JobQueue.isCancelled(job)) throw RenderCancelled()
                report(
                    0.15f * i / cfg.audioPaths.size,
                    "Menyiapkan audio ${i + 1}/${cfg.audioPaths.size}"
                )
                val std = standardize(path, work, cfg.loudnorm, job)
                stdByPath[path] = std
                durByPath[path] = probeDuration(std.absolutePath)
            }

            // 2) BPM + bake background sekali untuk semua video
            val bpm = if (cfg.effects.bpmAuto && cfg.effects.zoomPulse) {
                report(0.16f, "Mendeteksi BPM…")
                detectBpm(cfg.audioPaths.first(), job)
            } else cfg.effects.bpmManual.toDouble()

            report(0.18f, "Membuat background + efek…")
            val bake = File(work, "bake.mp4")
            val bgInput = if (cfg.bgIsVideo) "-stream_loop -1 -i ${q(cfg.bgPath)}"
            else "-loop 1 -framerate ${Effects.FPS} -i ${q(cfg.bgPath)}"
            val ovInput = when {
                cfg.overlayPath == null -> ""
                cfg.overlayIsVideo -> " -stream_loop -1 -i ${q(cfg.overlayPath)}"
                else -> " -loop 1 -framerate ${Effects.FPS} -i ${q(cfg.overlayPath)}"
            }
            val fc = Effects.bakeFilterComplex(
                cfg.effects, bpm, cfg.overlayPath != null,
                cfg.overlayOpacity, cfg.overlayScreen
            )
            runFfmpeg(
                "-y $bgInput$ovInput -filter_complex ${q(fc)} -map \"[vout]\" -an " +
                    "-t ${Effects.BAKE_SECONDS} -c:v libx264 -preset medium -crf 18 " +
                    "-r ${Effects.FPS} -g ${Effects.FPS} -pix_fmt yuv420p ${q(bake.absolutePath)}",
                job, Effects.BAKE_SECONDS.toDouble()
            ) { p -> report(0.18f + 0.12f * p, "Membuat background + efek…") }

            // 3) Kelompok lagu per video, render satu per satu
            val titleByPath = cfg.audioPaths.zip(cfg.audioTitles).toMap()
            val groups = CoreLogic.makeGroups(
                cfg.audioPaths, cfg.songsPerVideo, cfg.totalOutput
            )
            var success = 0
            groups.forEachIndexed { gi, group ->
                if (JobQueue.isCancelled(job)) throw RenderCancelled()
                val base = 0.30f + 0.70f * gi / groups.size
                val span = 0.70f / groups.size
                val titles = group.map { titleByPath[it] ?: CoreLogic.titleFromFileName(File(it).name) }
                val durations = group.map { durByPath[it] ?: 0.0 }
                val totalDur = durations.sum()
                val outName = CoreLogic.sanitizeFileName(cfg.batchName) +
                    "_%02d".format(gi + 1)

                report(base, "Video ${gi + 1}/${groups.size}: menggabungkan audio…")
                val listFile = File(work, "concat_$gi.txt")
                listFile.writeText(group.joinToString("\n") {
                    "file '${stdByPath[it]!!.absolutePath.replace("'", "'\\''")}'"
                })
                val concat = File(work, "concat_$gi.m4a")
                runFfmpeg(
                    "-y -f concat -safe 0 -i ${q(listFile.absolutePath)} -c copy ${q(concat.absolutePath)}",
                    job
                )

                report(base + span * 0.2f, "Video ${gi + 1}/${groups.size}: rendering…")
                val out = File(work, "$outName.mp4")
                try {
                    runFfmpeg(
                        "-y -stream_loop -1 -i ${q(bake.absolutePath)} -i ${q(concat.absolutePath)} " +
                            "-map 0:v:0 -map 1:a:0 -t ${"%.3f".format(Locale.US, totalDur)} " +
                            "-c copy -movflags +faststart ${q(out.absolutePath)}",
                        job, totalDur
                    ) { p -> report(base + span * (0.2f + 0.6f * p), "Video ${gi + 1}/${groups.size}: rendering…") }
                } catch (e: RenderCancelled) {
                    throw e
                } catch (e: Exception) {
                    runFfmpeg(
                        "-y -stream_loop -1 -i ${q(bake.absolutePath)} -i ${q(concat.absolutePath)} " +
                            "-map 0:v:0 -map 1:a:0 -t ${"%.3f".format(Locale.US, totalDur)} " +
                            "-c:v libx264 -preset ultrafast -crf 20 -pix_fmt yuv420p -c:a copy " +
                            "-movflags +faststart ${q(out.absolutePath)}",
                        job, totalDur
                    )
                }

                report(base + span * 0.85f, "Video ${gi + 1}/${groups.size}: finalisasi…")
                injectMetadata(out, cfg.metadataComment, job)

                val uri = MediaSaver.saveToPublic(
                    context, out, "$outName.mp4", "video/mp4", "video"
                )
                val trackFile = File(work, "${outName}_tracklist.txt")
                trackFile.writeText(CoreLogic.buildTracklist(titles, durations))
                try {
                    MediaSaver.saveToPublic(
                        context, trackFile, "${outName}_tracklist.txt", "text/plain", "download"
                    )
                } catch (e: Exception) { /* tracklist gagal simpan tidak menggagalkan video */ }

                HistoryStore.add(
                    context, HistoryEntry(
                        id = job.id + "_$gi", kind = "render",
                        title = "$outName.mp4",
                        detail = "${group.size} lagu · ${CoreLogic.formatTimestamp(totalDur)} · Movies/NEO56",
                        uri = uri.toString(), sizeBytes = out.length(),
                        finishedAt = System.currentTimeMillis()
                    )
                )
                success++
                report(base + span, "Video ${gi + 1}/${groups.size} selesai")
            }
            return success
        } finally {
            work.deleteRecursively()
        }
    }
}
