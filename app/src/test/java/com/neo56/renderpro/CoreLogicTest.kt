package com.neo56.renderpro

import com.neo56.renderpro.core.CoreLogic
import com.neo56.renderpro.core.Effects
import com.neo56.renderpro.core.EffectsConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class CoreLogicTest {

    @Test fun tracklistKumulatif() {
        val tl = CoreLogic.buildTracklist(
            listOf("Lagu A", "Lagu B", "Lagu C"), listOf(65.0, 125.0, 30.0)
        )
        assertEquals("[00:00] Lagu A\n[01:05] Lagu B\n[03:10] Lagu C\n", tl)
    }

    @Test fun timestampJam() {
        assertEquals("1:02:03", CoreLogic.formatTimestamp(3723.0))
        assertEquals("00:09", CoreLogic.formatTimestamp(9.0))
    }

    @Test fun bagiLaguPerVideo() {
        val songs = (1..10).map { "lagu$it" }
        val groups = CoreLogic.makeGroups(songs, 5, 3, Random(42))
        assertEquals(3, groups.size)
        groups.forEach { assertEquals(5, it.size) }
        // dua video pertama memakai 10 lagu unik (pool habis tepat)
        assertEquals(10, (groups[0] + groups[1]).toSet().size)
    }

    @Test fun bagiLaguKosong() {
        assertTrue(CoreLogic.makeGroups(emptyList(), 5, 3).isEmpty())
        assertTrue(CoreLogic.makeGroups(listOf("a"), 0, 3).isEmpty())
    }

    @Test fun validasiUrlYoutube() {
        assertTrue(CoreLogic.isYouTubeUrl("https://www.youtube.com/watch?v=abc"))
        assertTrue(CoreLogic.isYouTubeUrl("https://youtu.be/abc"))
        assertTrue(CoreLogic.isYouTubeUrl("https://music.youtube.com/watch?v=abc"))
        assertFalse(CoreLogic.isYouTubeUrl("https://vimeo.com/123"))
        assertFalse(CoreLogic.isYouTubeUrl("youtube.com/watch?v=abc"))
        assertFalse(CoreLogic.isYouTubeUrl("https://youtube.com.evil.com/watch"))
    }

    @Test fun ekstrakDanNormalisasi() {
        val urls = CoreLogic.extractUrls(
            "cek https://youtu.be/a dan\nhttps://www.youtube.com/@channel/about selesai"
        )
        assertEquals(2, urls.size)
        assertEquals(
            "https://www.youtube.com/@channel/videos",
            CoreLogic.normalizeChannelUrl("https://www.youtube.com/@channel/about")
        )
        assertEquals(
            "https://www.youtube.com/@channel/videos",
            CoreLogic.normalizeChannelUrl("https://www.youtube.com/@channel")
        )
        assertEquals(
            "https://www.youtube.com/watch?v=abc",
            CoreLogic.stripPlaylistParam("https://www.youtube.com/watch?v=abc&list=PL1")
        )
    }

    @Test fun namaFileAman() {
        assertEquals("a_b_c", CoreLogic.sanitizeFileName("a/b:c"))
        assertEquals("output", CoreLogic.sanitizeFileName("///"))
        assertEquals("Lagu Enak", CoreLogic.titleFromFileName("Lagu_Enak.mp3"))
        assertEquals("Judul", CoreLogic.cleanChapterTitle("Judul (Official Music Video)"))
    }

    @Test fun estimasiBpm() {
        // Envelope RMS sintetis: denyut tiap 0.5 dtk = 120 BPM, fps envelope 21.533
        val fps = 22050.0 / 1024
        val rms = (0 until (fps * 30).toInt()).map { i ->
            val t = i / fps
            -20.0 + 8.0 * maxOf(0.0, sin(2 * PI * 2.0 * t))
        }
        val bpm = CoreLogic.estimateBpmFromRms(rms, fps)
        assertTrue("bpm=$bpm", bpm != null && bpm in 105.0..135.0)
    }

    @Test fun parseRms() {
        val log = "RMS_level=-23.5\nRMS_level=-inf\nRMS_level=-10.0"
        assertEquals(listOf(-23.5, -90.0, -10.0), CoreLogic.parseRmsLevels(log))
    }

    @Test fun filterEfek() {
        val cfg = EffectsConfig(
            snow = true, zoomPulse = true, vignette = true,
            grade = "Cinematic (Orange-Teal)", particleBokeh = true
        )
        val fc = Effects.bakeFilterComplex(cfg, 120.0, true, 0.8f, false)
        assertTrue(fc.contains("scale=1280:720"))
        assertTrue(fc.contains("colorbalance"))
        assertTrue(fc.contains("vignette=angle="))
        assertTrue(fc.contains("overlay=0:0"))
        assertTrue(fc.contains("blend=all_mode=screen"))
        assertTrue(fc.endsWith("format=yuv420p[vout]"))
        assertEquals("Snow · Zoom Pulse · Vignette · Bokeh · Cinematic", cfg.summary())
    }
}
