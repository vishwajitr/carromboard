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
fun aiShot(discs: List<Disc>, own: Int, baseY: Float, striker: Disc, rnd: Random = Random.Default, level: Int = 2): Shot {
    val err = floatArrayOf(0.12f, 0.05f, 0.012f)[level]        // aim error (rad, +/-)
    val pwr = floatArrayOf(0.5f, 0.25f, 0.06f)[level]           // power error (fraction)
    val cands = ArrayList<Pair<Float, Shot>>()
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
            val a = (rnd.nextFloat() - 0.5f) * 2 * err
            val dx = ux * cos(a) - uy * sin(a); val dy = ux * sin(a) + uy * cos(a)
            val v = min(1900f, 450f + 1.3f * (d1 + d2)) * (1 + (rnd.nextFloat() - 0.5f) * 2 * pwr)
            cands.add(score to Shot(sx.toFloat(), dx * v, dy * v))
        }
    }
    if (cands.isNotEmpty()) {
        cands.sortByDescending { it.first }
        // easy picks from anything legal, medium from the best few, hard takes the best
        return cands[rnd.nextInt(if (level == 0) cands.size else if (level == 1) min(4, cands.size) else 1)].second
    }
    val c = targets.minByOrNull { abs(it.x - 500f) + abs(it.y - baseY) } ?: return Shot(500f, 0f, 0f)
    val d = hypot(c.x - 500f, c.y - baseY); val a = (rnd.nextFloat() - 0.5f) * 2 * err
    val ux = (c.x - 500f) / d; val uy = (c.y - baseY) / d
    return Shot(500f, (ux * cos(a) - uy * sin(a)) * 1400f, (ux * sin(a) + uy * cos(a)) * 1400f)
}
