package com.vishwajit.carrom

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class Shot(val x: Float, val vx: Float, val vy: Float)

private fun blocked(discs: List<Disc>, x1: Float, y1: Float, x2: Float, y2: Float, rad: Float, ignore: Disc): Boolean {
    val sx = x2 - x1; val sy = y2 - y1; val len2 = sx * sx + sy * sy
    return discs.any {
        if (!it.alive || it === ignore || it.type == STRIKER) return@any false
        val t = (((it.x - x1) * sx + (it.y - y1) * sy) / len2).coerceIn(0f, 1f)
        hypot(it.x - (x1 + t * sx), it.y - (y1 + t * sy)) < rad + it.r
    }
}

/** Pick the best clear cut shot for [own] from the baseline at [baseY]; falls back to a straight shot at a coin. */
fun aiShot(discs: List<Disc>, own: Int, baseY: Float, striker: Disc, rnd: Random = Random.Default): Shot {
    var best: Shot? = null
    var bestScore = -1e9f
    val targets = discs.filter { it.alive && (it.type == own || it.type == QUEEN) }
    for (sx in 200..800 step 40) {
        if (discs.any { it.alive && it.type != STRIKER && hypot(it.x - sx, it.y - baseY) < it.r + striker.r }) continue
        for (c in targets) for (p in POCKETS) {
            var cx = p[0] - c.x; var cy = p[1] - c.y
            val d2 = hypot(cx, cy); cx /= d2; cy /= d2
            val gx = c.x - cx * (c.r + striker.r); val gy = c.y - cy * (c.r + striker.r)
            if (gx < 30 || gx > B - 30 || gy < 30 || gy > B - 30) continue
            val d1 = hypot(gx - sx, gy - baseY)
            val ux = (gx - sx) / d1; val uy = (gy - baseY) / d1
            val cut = ux * cx + uy * cy
            if (cut < 0.35f) continue
            if (blocked(discs, sx.toFloat(), baseY, gx, gy, striker.r, c)) continue
            if (blocked(discs, c.x, c.y, p[0], p[1], c.r, c)) continue
            val score = cut * 100 - (d1 + d2) * 0.05f - if (c.type == QUEEN) 10 else 0
            if (score > bestScore) {
                bestScore = score
                val a = (rnd.nextFloat() - 0.5f) * 0.04f   // aim error (rad)
                val dx = ux * cos(a) - uy * sin(a); val dy = ux * sin(a) + uy * cos(a)
                val v = min(2400f, 500f + 1.8f * (d1 + d2))
                best = Shot(sx.toFloat(), dx * v, dy * v)
            }
        }
    }
    best?.let { return it }
    val c = targets.minByOrNull { abs(it.x - 500f) + abs(it.y - baseY) } ?: return Shot(500f, 0f, 0f)
    val d = hypot(c.x - 500f, c.y - baseY)
    return Shot(500f, (c.x - 500f) / d * 1500f, (c.y - baseY) / d * 1500f)
}
