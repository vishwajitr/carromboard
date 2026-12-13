package com.vishwajit.carrom

import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sqrt

const val B = 1000f            // board is B x B units
const val STRIKER = 0
const val WHITE = 1
const val BLACK = 2
const val QUEEN = 3
const val POCKET_R = 30f
const val FRICTION = 1.3f      // velocity decay per second (exp)
/** Optional sound hook: (impact speed, hitWall). */
var onImpact: ((Float, Boolean) -> Unit)? = null
val POCKETS = arrayOf(
    floatArrayOf(30f, 30f), floatArrayOf(B - 30f, 30f),
    floatArrayOf(30f, B - 30f), floatArrayOf(B - 30f, B - 30f)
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
        if (d.x < d.r) { d.x = d.r; d.vx = -d.vx * 0.8f; onImpact?.invoke(kotlin.math.abs(d.vx), true) }
        if (d.x > B - d.r) { d.x = B - d.r; d.vx = -d.vx * 0.8f; onImpact?.invoke(kotlin.math.abs(d.vx), true) }
        if (d.y < d.r) { d.y = d.r; d.vy = -d.vy * 0.8f; onImpact?.invoke(kotlin.math.abs(d.vy), true) }
        if (d.y > B - d.r) { d.y = B - d.r; d.vy = -d.vy * 0.8f; onImpact?.invoke(kotlin.math.abs(d.vy), true) }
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
        onImpact?.invoke(-vn, false)
        val j2 = -(1 + 0.95f) * vn / (1 / a.m + 1 / b.m)
        a.vx -= j2 / a.m * nx; a.vy -= j2 / a.m * ny
        b.vx += j2 / b.m * nx; b.vy += j2 / b.m * ny
    }
}

/** Run a few throwaway breaks off the UI thread so ART compiles [step] before the player's first real break
 *  (cold, the first break cost up to ~29 ms of physics per frame vs ~1.6 ms once warm). */
fun warmUpPhysics() = Thread {
    // ponytail: onImpact is still null here (set when the first game opens); a game started mid-warm-up could hear a stray click
    repeat(3) {
        val ds = arrayListOf(Disc(STRIKER, 500f, 870f, 24f, 2.5f).apply { vy = -2600f }, Disc(QUEEN, 500f, 500f, 19f, 1f))
        for (k in 0 until 18) {
            val r = if (k < 6) 38f else 76f; val a = Math.toRadians(if (k < 6) k * 60.0 else (k - 6) * 30.0)
            ds.add(Disc(if (k % 2 == 0) WHITE else BLACK, 500f + r * kotlin.math.cos(a).toFloat(), 500f + r * kotlin.math.sin(a).toFloat(), 18f, 1f))
        }
        val out = ArrayList<Disc>()
        for (i in 0 until 240 * 6) { if (ds.none { it.moving }) break; step(ds, 1f / 240f, out) }
    }
}.apply { priority = Thread.MIN_PRIORITY }.start()
