package com.vishwajit.carrom

import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sqrt

const val B = 1000f            // board is B x B units
const val STRIKER = 0
const val WHITE = 1
const val BLACK = 2
const val QUEEN = 3
// Sizes follow a real 74 cm board: pocket 4.45 cm, coin 3.18 cm, striker 4.13 cm
const val COIN_R = 21f
const val STRIKER_R = 28f
const val POCKET_R = 31f
const val POCKET_IN = 33f      // pocket centre distance from each wall
const val BASE_IN = 158f       // striker centre distance from its wall (between the two baselines)
const val BASE_MIN = 192f      // striker x range along the baseline (the red end circles)
const val BASE_MAX = B - 192f
const val FRICTION = 1.3f      // velocity decay per second (exp)
val POCKETS = arrayOf(
    floatArrayOf(POCKET_IN, POCKET_IN), floatArrayOf(B - POCKET_IN, POCKET_IN),
    floatArrayOf(POCKET_IN, B - POCKET_IN), floatArrayOf(B - POCKET_IN, B - POCKET_IN)
)

class Disc(val type: Int, var x: Float, var y: Float, val r: Float, val m: Float) {
    var vx = 0f
    var vy = 0f
    var alive = true
    val moving get() = alive && (vx != 0f || vy != 0f)
}

/** Advance one fixed step; discs falling in a pocket are marked dead and appended to [out]. */
fun step(discs: List<Disc>, dt: Float, out: MutableList<Disc>) {
    val f = exp(-FRICTION * dt)
    for (d in discs) {
        if (!d.alive) continue
        d.x += d.vx * dt; d.y += d.vy * dt
        d.vx *= f; d.vy *= f
        if (hypot(d.vx, d.vy) < 6f) { d.vx = 0f; d.vy = 0f }
        if (POCKETS.any { hypot(d.x - it[0], d.y - it[1]) < POCKET_R }) {
            d.alive = false; d.vx = 0f; d.vy = 0f; out.add(d); continue
        }
        if (d.x < d.r) { d.x = d.r; d.vx = -d.vx * 0.8f }
        if (d.x > B - d.r) { d.x = B - d.r; d.vx = -d.vx * 0.8f }
        if (d.y < d.r) { d.y = d.r; d.vy = -d.vy * 0.8f }
        if (d.y > B - d.r) { d.y = B - d.r; d.vy = -d.vy * 0.8f }
    }
    for (i in discs.indices) for (j in i + 1 until discs.size) {
        val a = discs[i]; val b = discs[j]
        if (!a.alive || !b.alive) continue
        val dx = b.x - a.x; val dy = b.y - a.y
        val dist = sqrt(dx * dx + dy * dy)
        val min = a.r + b.r
        if (dist >= min || dist == 0f) continue
        val nx = dx / dist; val ny = dy / dist
        val push = (min - dist) / (a.m + b.m)
        a.x -= nx * push * b.m; a.y -= ny * push * b.m
        b.x += nx * push * a.m; b.y += ny * push * a.m
        val vn = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny
        if (vn >= 0) continue
        val j2 = -(1 + 0.95f) * vn / (1 / a.m + 1 / b.m)
        a.vx -= j2 / a.m * nx; a.vy -= j2 / a.m * ny
        b.vx += j2 / b.m * nx; b.vy += j2 / b.m * ny
    }
}
