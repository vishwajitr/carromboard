package com.vishwajit.carrom

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class Shot(val x: Float, val vx: Float, val vy: Float)

/** Computer strength: aim error (rad), power error (fraction), and how often it takes a weaker shot than its best. */
enum class Level(val label: String, val aimErr: Float, val powErr: Float, val sloppy: Float) {
    EASY("Easy", 0.16f, 0.30f, 0.6f),
    MEDIUM("Medium", 0.06f, 0.12f, 0.25f),
    HARD("Hard", 0.012f, 0.03f, 0f)
}

private fun blocked(discs: List<Disc>, x1: Float, y1: Float, x2: Float, y2: Float, rad: Float, ignore: Disc): Boolean {
    val sx = x2 - x1; val sy = y2 - y1; val len2 = sx * sx + sy * sy
    return discs.any {
        if (!it.alive || it === ignore || it.type == STRIKER) return@any false
        val t = (((it.x - x1) * sx + (it.y - y1) * sy) / len2).coerceIn(0f, 1f)
        hypot(it.x - (x1 + t * sx), it.y - (y1 + t * sy)) < rad + it.r
    }
}

private class Cand(val score: Float, val x: Float, val ux: Float, val uy: Float, val v: Float)

/** Pick a clear cut shot for [own] from the baseline at [baseY]; falls back to a straight shot at a coin. */
fun aiShot(discs: List<Disc>, own: Int, baseY: Float, striker: Disc, level: Level = Level.HARD, rnd: Random = Random.Default): Shot {
    val cands = ArrayList<Cand>()
    val targets = discs.filter { it.alive && (it.type == own || it.type == QUEEN) }
    var sx = BASE_MIN
    while (sx <= BASE_MAX) {
        val x = sx; sx += 30f
        if (discs.any { it.alive && it.type != STRIKER && hypot(it.x - x, it.y - baseY) < it.r + striker.r }) continue
        for (c in targets) for (p in POCKETS) {
            var cx = p[0] - c.x; var cy = p[1] - c.y
            val d2 = hypot(cx, cy); cx /= d2; cy /= d2
            val gx = c.x - cx * (c.r + striker.r); val gy = c.y - cy * (c.r + striker.r)
            if (gx < striker.r || gx > B - striker.r || gy < striker.r || gy > B - striker.r) continue
            val d1 = hypot(gx - x, gy - baseY)
            val ux = (gx - x) / d1; val uy = (gy - baseY) / d1
            val cut = ux * cx + uy * cy
            if (cut < 0.35f) continue
            if (blocked(discs, x, baseY, gx, gy, striker.r, c)) continue
            if (blocked(discs, c.x, c.y, p[0], p[1], c.r, c)) continue
            val score = cut * 100 - (d1 + d2) * 0.05f - if (c.type == QUEEN) 10 else 0
            cands.add(Cand(score, x, ux, uy, min(2400f, 500f + 1.8f * (d1 + d2))))
        }
    }
    if (cands.isNotEmpty()) {
        cands.sortByDescending { it.score }
        // weaker levels often settle for a random lesser option
        val pick = if (rnd.nextFloat() < level.sloppy) cands[rnd.nextInt(min(cands.size, 6))] else cands[0]
        val a = (rnd.nextFloat() * 2 - 1) * level.aimErr
        val v = pick.v * (1 + (rnd.nextFloat() * 2 - 1) * level.powErr)
        val dx = pick.ux * cos(a) - pick.uy * sin(a); val dy = pick.ux * sin(a) + pick.uy * cos(a)
        return Shot(pick.x, dx * v, dy * v)
    }
    val c = targets.minByOrNull { abs(it.x - 500f) + abs(it.y - baseY) } ?: return Shot(500f, 0f, 0f)
    val d = hypot(c.x - 500f, c.y - baseY)
    return Shot(500f, (c.x - 500f) / d * 1500f, (c.y - baseY) / d * 1500f)
}
