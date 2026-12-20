package com.neo56.renderpro.core

import kotlin.math.abs
import kotlin.math.log2
import kotlin.random.Random

/** Logika murni (tanpa Android) agar bisa di-unit-test di JVM. */
object CoreLogic {

    fun sanitizeFileName(name: String): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().trim('.')
        return if (cleaned.isBlank() || cleaned.all { it == '_' }) "output" else cleaned
    }

    fun titleFromFileName(fileName: String): String =
        fileName.substringBeforeLast('.', fileName).replace('_', ' ').trim()
            .ifBlank { fileName }

    fun formatTimestamp(totalSeconds: Double): String {
        val s = totalSeconds.toLong().coerceAtLeast(0)
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec)
        else "%02d:%02d".format(m, sec)
    }

    /** Tracklist: "[mm:ss] Judul" kumulatif dari 0. */
    fun buildTracklist(titles: List<String>, durationsSec: List<Double>): String {
        val sb = StringBuilder()
        var acc = 0.0
        titles.forEachIndexed { i, title ->
            sb.append('[').append(formatTimestamp(acc)).append("] ").append(title).append('\n')
            acc += durationsSec.getOrElse(i) { 0.0 }
        }
        return sb.toString()
    }

    /**
     * Bagi lagu ke [outputCount] video, masing-masing [perVideo] lagu.
     * Pool diacak tanpa pengulangan sampai habis, lalu diacak ulang.
     */
    fun makeGroups(
        songs: List<String>,
        perVideo: Int,
        outputCount: Int,
        random: Random = Random.Default
    ): List<List<String>> {
        if (songs.isEmpty() || perVideo <= 0 || outputCount <= 0) return emptyList()
        val groups = mutableListOf<List<String>>()
        var pool = songs.shuffled(random).toMutableList()
        repeat(outputCount) {
            val group = mutableListOf<String>()
            while (group.size < perVideo) {
                if (pool.isEmpty()) pool = songs.shuffled(random).toMutableList()
                group.add(pool.removeAt(0))
            }
            groups.add(group)
        }
        return groups
    }

    private val ytHosts = setOf(
        "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be"
    )

    fun isYouTubeUrl(url: String): Boolean {
        val u = url.trim().lowercase()
        if (!u.startsWith("http://") && !u.startsWith("https://")) return false
        val host = u.substringAfter("://").substringBefore('/').substringBefore('?')
            .substringBefore(':')
        return host in ytHosts
    }

    fun extractUrls(text: String): List<String> =
        text.split(Regex("\\s+")).map { it.trim().trim(',', ';') }
            .filter { it.startsWith("http://") || it.startsWith("https://") }

    /** Normalisasi URL channel ke tab /videos. */
    fun normalizeChannelUrl(url: String): String {
        var u = url.trim().trimEnd('/')
        val lower = u.lowercase()
        for (suffix in listOf("/about", "/shorts", "/community", "/playlists", "/featured", "/home")) {
            if (lower.endsWith(suffix)) {
                u = u.dropLast(suffix.length)
                break
            }
        }
        if (!u.lowercase().endsWith("/videos")) u += "/videos"
        return u
    }

    fun stripPlaylistParam(link: String): String {
        val base = link.substringBefore('&')
        return base
    }

    fun cleanChapterTitle(title: String): String {
        var t = title.trim()
        t = t.replace(Regex("(?i)\\b(official\\s*(music\\s*)?video|official\\s*audio|lyrics?\\s*video|audio\\s*only)\\b"), "")
        t = t.replace(Regex("\\(\\s*\\)|\\[\\s*\\]"), "")
        t = t.replace(Regex("\\s{2,}"), " ").trim(' ', '-', '|')
        return t.ifBlank { "Unknown Track" }
    }

    /**
     * Estimasi BPM dari envelope RMS (dB) — porting beat.py desktop:
     * onset = kenaikan dB, autokorelasi lag 60–180 BPM, bias anti-oktaf ke 120.
     * Return null bila data kurang/tidak meyakinkan.
     */
    fun estimateBpmFromRms(rms: List<Double>, envelopeFps: Double): Double? {
        if (rms.size < (envelopeFps * 8).toInt()) return null
        val onset = DoubleArray(rms.size)
        for (i in 1 until rms.size) onset[i] = maxOf(0.0, rms[i] - rms[i - 1])
        val mean = onset.average()
        if (mean <= 0.01) return null
        for (i in onset.indices) onset[i] -= mean
        val minLag = (envelopeFps * 60 / 180).toInt().coerceAtLeast(1)
        val maxLag = (envelopeFps * 60 / 60).toInt()
        var bestLag = -1; var bestScore = Double.NEGATIVE_INFINITY
        for (lag in minLag..maxLag) {
            var sum = 0.0
            for (i in lag until onset.size) sum += onset[i] * onset[i - lag]
            var score = sum / (onset.size - lag)
            val bpmLag = 60 * envelopeFps / lag
            score *= 1.0 - 0.12 * abs(log2(bpmLag / 120.0))
            if (score > bestScore) { bestScore = score; bestLag = lag }
        }
        if (bestLag <= 0) return null
        var bpm = 60 * envelopeFps / bestLag
        while (bpm < 70) bpm *= 2
        while (bpm > 180) bpm /= 2
        return Math.round(bpm * 10) / 10.0
    }

    fun parseRmsLevels(ffmpegStderr: String): List<Double> =
        Regex("RMS_level=(-?[\\d.]+|-inf)").findAll(ffmpegStderr).map {
            if (it.groupValues[1] == "-inf") -90.0 else it.groupValues[1].toDouble()
        }.toList()
}
