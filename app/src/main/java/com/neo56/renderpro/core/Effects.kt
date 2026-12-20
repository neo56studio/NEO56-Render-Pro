package com.neo56.renderpro.core

import java.util.Locale

data class EffectsConfig(
    val bpmAuto: Boolean = true,
    val bpmManual: Float = 120f,
    val snow: Boolean = false,
    val zoomPulse: Boolean = false,
    val vignette: Boolean = false,
    val kenBurns: Boolean = false,
    val grade: String = "Tidak ada",
    val particleSnow: Boolean = false,
    val particleRain: Boolean = false,
    val particleBokeh: Boolean = false,
    val particleOpacity: Float = 0.6f
) {
    fun summary(): String {
        val parts = mutableListOf<String>()
        if (snow || particleSnow) parts.add("Snow")
        if (zoomPulse) parts.add("Zoom Pulse")
        if (vignette) parts.add("Vignette")
        if (kenBurns) parts.add("Ken Burns")
        if (particleRain) parts.add("Rain")
        if (particleBokeh) parts.add("Bokeh")
        if (grade != "Tidak ada") parts.add(grade.substringBefore(" ("))
        return if (parts.isEmpty()) "Tanpa efek" else parts.joinToString(" · ")
    }
}

/** Bangun filter_complex FFmpeg — porting effects.py desktop v2.0. */
object Effects {
    const val W = 1280
    const val H = 720
    const val FPS = 25
    const val BAKE_SECONDS = 10

    val GRADE_PRESETS: Map<String, String?> = linkedMapOf(
        "Tidak ada" to null,
        "Cinematic (Orange-Teal)" to "eq=contrast=1.08:saturation=1.12,colorbalance=rs=.12:gs=-.04:bs=-.12:rh=-.06:gh=.02:bh=.12",
        "Warm (Sunset)" to "eq=contrast=1.05:saturation=1.18:brightness=0.02,colorbalance=rs=.18:gs=.04:bs=-.16",
        "Cool (Dreamy)" to "eq=contrast=0.96:saturation=0.92:brightness=0.03,colorbalance=rs=-.10:gs=.02:bs=.16",
        "B&W Dramatic" to "hue=s=0,eq=contrast=1.22:brightness=-0.02",
        "Golden Hour" to "eq=contrast=1.06:saturation=1.25:brightness=0.03,colorbalance=rs=.22:gs=.08:bs=-.20"
    )

    private fun f(v: Double, dec: Int = 3): String =
        String.format(Locale.US, "%.${dec}f", v)

    /** Rantai -vf untuk background: base → grade → ken burns → zoom pulse → vignette. */
    fun buildVf(cfg: EffectsConfig, bpm: Double): String {
        val parts = mutableListOf(
            "scale=$W:$H:force_original_aspect_ratio=increase,crop=$W:$H,fps=$FPS,format=yuv420p,setsar=1"
        )
        GRADE_PRESETS[cfg.grade]?.let { parts.add(it) }
        if (cfg.kenBurns) {
            parts.add("scale=1344:756,crop=$W:$H:x='32+24*sin(2*PI*t/10)':y='18+12*cos(2*PI*t/10)'")
        }
        if (cfg.zoomPulse) {
            val beatHz = maxOf(bpm, 30.0) / 60.0
            val z = "(1.055+0.03*sin(2*PI*${f(beatHz, 4)}*t))"
            parts.add("scale=w='$W*$z':h='$H*$z':eval=frame,crop=$W:$H")
        }
        if (cfg.vignette) {
            parts.add("vignette=angle=${f(0.35 + 0.75 * 0.5)}")
        }
        return parts.joinToString(",")
    }

    private fun particleSource(kind: String, opacity: Float, label: String): String {
        val bright = f(-(1 - opacity.coerceIn(0f, 1f)) * 0.85)
        val chain: String
        val size: String
        when (kind) {
            "snow" -> {
                size = "480x270"
                chain = "geq=lum='255*lt(random(1+floor(X/2)+floor(mod(Y+T*42,270))),0.004)':cb=128:cr=128,format=gray,gblur=sigma=1.2"
            }
            "rain" -> {
                size = "480x270"
                chain = "geq=lum='200*lt(random(floor((X+Y*2)/3)+floor(T*12)),0.012)*lt(mod(Y+T*320,90),42)':cb=128:cr=128,format=gray,gblur=sigma=0.8"
            }
            else -> { // bokeh
                size = "320x180"
                val seeds = listOf(
                    doubleArrayOf(0.18, 0.30, 24.0, 0.21), doubleArrayOf(0.42, 0.68, 34.0, 0.16),
                    doubleArrayOf(0.66, 0.26, 20.0, 0.27), doubleArrayOf(0.84, 0.62, 30.0, 0.19),
                    doubleArrayOf(0.30, 0.85, 18.0, 0.24), doubleArrayOf(0.55, 0.45, 15.0, 0.31)
                )
                val circles = seeds.joinToString("+") { (fx, fy, r, sp) ->
                    "150*exp(-(pow(X-(320*$fx+14*sin(T*$sp*6.28)),2)+pow(Y-(180*$fy+10*cos(T*$sp*6.28)),2))/${r * r})"
                }
                chain = "geq=lum='min(255,$circles)':cb=128:cr=128,format=gray,gblur=sigma=6"
            }
        }
        return "nullsrc=size=$size:rate=$FPS:duration=$BAKE_SECONDS,$chain,scale=$W:$H,format=yuv420p,eq=brightness=$bright[$label]"
    }

    /**
     * Filter complex bake: [0:v] background, [1:v] overlay opsional.
     * Output label [vout].
     */
    fun bakeFilterComplex(
        cfg: EffectsConfig,
        bpm: Double,
        hasOverlay: Boolean,
        overlayOpacity: Float,
        overlayScreen: Boolean
    ): String {
        val sb = StringBuilder()
        sb.append("[0:v]").append(buildVf(cfg, bpm)).append("[bg];")
        var current = "bg"
        if (hasOverlay) {
            if (overlayScreen) {
                val bright = f(-(1 - overlayOpacity.coerceIn(0f, 1f)) * 0.85)
                sb.append("[1:v]scale=$W:$H,fps=$FPS,format=yuv420p,eq=brightness=$bright[ov];")
                sb.append("[$current][ov]blend=all_mode=screen[bgov];")
            } else {
                sb.append("[1:v]scale=$W:$H,fps=$FPS,format=yuva420p,colorchannelmixer=aa=${f(overlayOpacity.toDouble())}[ov];")
                sb.append("[$current][ov]overlay=0:0:format=auto[bgov];")
            }
            current = "bgov"
        }
        val particles = mutableListOf<Pair<String, Float>>()
        if (cfg.snow) particles.add("snow" to 0.8f)
        if (cfg.particleSnow) particles.add("snow" to cfg.particleOpacity)
        if (cfg.particleRain) particles.add("rain" to cfg.particleOpacity)
        if (cfg.particleBokeh) particles.add("bokeh" to cfg.particleOpacity)
        particles.forEachIndexed { i, (kind, opacity) ->
            sb.append(particleSource(kind, opacity, "fx$i")).append(';')
            sb.append("[$current][fx$i]blend=all_mode=screen[pfx$i];")
            current = "pfx$i"
        }
        sb.append("[$current]format=yuv420p[vout]")
        return sb.toString()
    }
}
