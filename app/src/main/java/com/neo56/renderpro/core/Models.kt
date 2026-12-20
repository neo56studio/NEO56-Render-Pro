package com.neo56.renderpro.core

import java.io.File

enum class JobStatus { MENUNGGU, BERJALAN, SELESAI, GAGAL, DIBATALKAN }

data class RenderConfig(
    val batchName: String,
    val audioPaths: List<String>,          // path file staging internal
    val audioTitles: List<String>,
    val bgPath: String,
    val bgIsVideo: Boolean,
    val overlayPath: String? = null,
    val overlayIsVideo: Boolean = false,
    val overlayOpacity: Float = 1f,
    val overlayScreen: Boolean = false,
    val songsPerVideo: Int = 5,
    val totalOutput: Int = 3,
    val loudnorm: Boolean = false,
    val metadataComment: String = "neo56_render_pro",
    val effects: EffectsConfig = EffectsConfig()
)

data class YoutubeConfig(
    val mode: String,                      // video | channel | playlist
    val links: List<String>,
    val qualityKbps: Int = 192,
    val channelLimit: Int = 20,
    val skipDownloaded: Boolean = true,
    val outputTreeUri: String? = null      // SAF tree; null = Music/NEO56
)

sealed class Job {
    abstract val id: String
    abstract val title: String
    abstract val subtitle: String
    var status: JobStatus = JobStatus.MENUNGGU
    var progress: Float = 0f               // 0..1, -1 = tak tentu
    var detail: String = ""
    var createdAt: Long = System.currentTimeMillis()

    data class Render(
        override val id: String,
        val config: RenderConfig
    ) : Job() {
        override val title get() = config.batchName
        override val subtitle
            get() = "${config.totalOutput} video · ${config.songsPerVideo} lagu/video · ${config.effects.summary()}"
    }

    data class Youtube(
        override val id: String,
        val config: YoutubeConfig
    ) : Job() {
        override val title
            get() = when (config.mode) {
                "channel" -> "Scraping Channel"
                "playlist" -> "Playlist Auto-Cut"
                else -> "Download MP3"
            }
        override val subtitle
            get() = "${config.links.size} link · ${config.qualityKbps} kbps"
    }
}

data class HistoryEntry(
    val id: String,
    val kind: String,          // render | youtube
    val title: String,
    val detail: String,
    val uri: String,           // content uri / path hasil
    val sizeBytes: Long,
    val finishedAt: Long
)

fun humanSize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1_000 -> "%.0f KB".format(bytes / 1e3)
    else -> "$bytes B"
}

fun fileSizeOrZero(path: String): Long = try { File(path).length() } catch (e: Exception) { 0 }
