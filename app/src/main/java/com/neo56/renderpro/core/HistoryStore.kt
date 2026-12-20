package com.neo56.renderpro.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

object HistoryStore {
    private val _entries = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val entries: StateFlow<List<HistoryEntry>> = _entries
    private var loaded = false

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val raw = prefs(context).getString("history", "[]") ?: "[]"
        val list = mutableListOf<HistoryEntry>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    HistoryEntry(
                        o.optString("id"), o.optString("kind"), o.optString("title"),
                        o.optString("detail"), o.optString("uri"),
                        o.optLong("size"), o.optLong("at")
                    )
                )
            }
        } catch (e: Exception) { /* riwayat rusak -> mulai kosong */ }
        _entries.value = list.sortedByDescending { it.finishedAt }
    }

    @Synchronized
    fun add(context: Context, entry: HistoryEntry) {
        load(context)
        val list = (listOf(entry) + _entries.value).take(200)
        _entries.value = list
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id); put("kind", e.kind); put("title", e.title)
                put("detail", e.detail); put("uri", e.uri)
                put("size", e.sizeBytes); put("at", e.finishedAt)
            })
        }
        prefs(context).edit().putString("history", arr.toString()).apply()
    }

    fun downloadedUrls(context: Context): Set<String> =
        prefs(context).getStringSet("yt_urls", emptySet()) ?: emptySet()

    fun markDownloaded(context: Context, url: String) {
        val set = downloadedUrls(context).toMutableSet(); set.add(url)
        prefs(context).edit().putStringSet("yt_urls", set).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences("neo56", Context.MODE_PRIVATE)
}
