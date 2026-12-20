package com.neo56.renderpro

import android.app.Application
import com.neo56.renderpro.core.HistoryStore

class NeoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        HistoryStore.load(this)
        // yt-dlp/FFmpegKit diinisialisasi malas saat pertama dipakai
        // agar aplikasi terbuka cepat.
    }
}
