package com.vishwajit.carrom

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Tiny synthesized sound effects (no asset files): coin hit, wall bump, pocket drop. */
object Sfx {
    var on = true
    private var pool: SoundPool? = null
    private val ids = IntArray(3)   // 0 hit, 1 wall, 2 pocket
    private var last = 0L

    private fun wav(f0: Float, f1: Float, ms: Int, decay: Float): ByteArray {
        val rate = 22050; val n = rate * ms / 1000
        val b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + n * 2).put("WAVEfmt ".toByteArray()).putInt(16)
        b.putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        b.put("data".toByteArray()).putInt(n * 2)
        var ph = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / n
            ph += 2 * PI * (f0 + (f1 - f0) * t) / rate
            b.putShort((sin(ph) * exp(-decay * t) * 30000).toInt().toShort())
        }
        return b.array()
    }

    fun init(c: Context) {
        if (pool != null) return
        val sp = SoundPool.Builder().setMaxStreams(6)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build()).build()
        sp.setOnLoadCompleteListener { p, id, ok -> if (ok == 0) p.play(id, 0f, 0f, 0, 0, 1f) }   // silent first play: opens the audio path before the first real hit
        val specs = listOf(floatArrayOf(1500f, 900f, 70f, 9f), floatArrayOf(380f, 260f, 80f, 8f), floatArrayOf(700f, 160f, 260f, 5f))
        for ((i, s) in specs.withIndex()) {
            val f = File(c.cacheDir, "sfx$i.wav"); f.writeBytes(wav(s[0], s[1], s[2].toInt(), s[3]))
            ids[i] = sp.load(f.path, 1)
        }
        pool = sp
    }

    fun play(i: Int, vol: Float = 1f) {
        if (!on) return
        val now = System.nanoTime()
        if (i != 2 && now - last < 35_000_000L) return     // don't machine-gun hits
        if (i != 2) last = now
        pool?.play(ids[i], vol.coerceIn(0.1f, 1f), vol.coerceIn(0.1f, 1f), 1, 0, 1f)
    }
}
