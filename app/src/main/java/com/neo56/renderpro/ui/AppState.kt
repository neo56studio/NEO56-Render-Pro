package com.neo56.renderpro.ui

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.neo56.renderpro.core.EffectsConfig

class AppState {
    var tab by mutableIntStateOf(0) // 0 Render, 1 YouTube, 2 Antrian, 3 Riwayat
    var message by mutableStateOf<String?>(null)

    // Render
    var audios by mutableStateOf<List<PickedFile>>(emptyList())
    var audioSourceLabel by mutableStateOf("Belum dipilih")
    var background by mutableStateOf<PickedFile?>(null)
    var bgPreview by mutableStateOf<Bitmap?>(null)
    var overlay by mutableStateOf<PickedFile?>(null)
    var overlayOpacity by mutableFloatStateOf(1f)
    var overlayScreen by mutableStateOf(false)
    var songsPerVideo by mutableIntStateOf(5)
    var totalOutput by mutableIntStateOf(3)
    var loudnorm by mutableStateOf(false)
    var batchName by mutableStateOf("")
    var effects by mutableStateOf(EffectsConfig())
    var preparing by mutableStateOf(false)

    // YouTube
    var ytMode by mutableStateOf("video")
    var ytLinks by mutableStateOf("")
    var ytQuality by mutableIntStateOf(192)
    var ytLimit by mutableIntStateOf(20)
    var ytSkip by mutableStateOf(true)
    var ytOutputTree by mutableStateOf<String?>(null)
    var ytOutputLabel by mutableStateOf("Download / NEO56 (bawaan)")
}
