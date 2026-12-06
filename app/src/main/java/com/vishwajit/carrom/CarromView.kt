package com.vishwajit.carrom

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.DashPathEffect
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class CarromView(ctx: Context, private val vsAi: Boolean, private val onOver: (String) -> Unit) : View(ctx) {
    private val H = 1f / 240f
    private val striker = Disc(STRIKER, 500f, 850f, 24f, 2.5f)
    private val queen = Disc(QUEEN, 500f, 500f, 17f, 1f)
    private val discs = ArrayList<Disc>()
    private val pocketed = ArrayList<Disc>()
    private var turn = 0            // 0 = white (bottom), 1 = black (top)
    private var moving = false
    private var over = false
    private var queenPending = -1   // player who pocketed queen but has not covered it
    private var queenOwner = -1
    private var mode = 0            // touch: 0 none, 1 placing, 2 aiming
    private var aimX = 0f; private var aimY = 0f
    private var lastNs = 0L; private var acc = 0f; private var aiAt = 0L
    private var msg = ""
    private var sc = 1f; private var ox = 0f; private var oy = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    init { reset() }

    private fun baseY() = if (turn == 0) 850f else 150f
    private fun turnMsg() = if (vsAi) (if (turn == 0) "Your turn" else "Computer is thinking...") else name(turn) + " to play"
    private fun own() = turn + 1
    private fun name(pl: Int) = if (vsAi) (if (pl == 0) "You" else "Computer") else if (pl == 0) "White" else "Black"
    private fun score(pl: Int) = discs.count { !it.alive && it.type == pl + 1 } + if (queenOwner == pl) 3 else 0
    private fun left(type: Int) = discs.count { it.alive && it.type == type }

    private fun reset() {
        discs.clear(); pocketed.clear()
        queen.alive = true; queen.x = 500f; queen.y = 500f; queen.vx = 0f; queen.vy = 0f
        discs.add(queen)
        for (k in 0 until 6) addCoin(if (k % 2 == 0) WHITE else BLACK, 36f, k * 60f)
        for (k in 0 until 12) addCoin(if (k % 2 == 0) WHITE else BLACK, 72f, k * 30f)
        discs.add(striker)
        turn = 0; moving = false; over = false; queenPending = -1; queenOwner = -1; msg = turnMsg()
        placeStriker()
    }

    private fun addCoin(type: Int, rad: Float, deg: Float) {
        val a = Math.toRadians(deg.toDouble())
        discs.add(Disc(type, 500f + rad * cos(a).toFloat(), 500f + rad * sin(a).toFloat(), 17f, 1f))
    }

    private fun placeStriker() {
        striker.alive = true; striker.x = 500f; striker.y = baseY(); striker.vx = 0f; striker.vy = 0f
    }

    private fun respawn(d: Disc) {
        var rad = 0f
        while (true) {
            for (deg in 0 until 360 step 30) {
                val x = 500f + rad * cos(Math.toRadians(deg.toDouble())).toFloat()
                val y = 500f + rad * sin(Math.toRadians(deg.toDouble())).toFloat()
                if (discs.none { it.alive && it !== d && hypot(it.x - x, it.y - y) < it.r + d.r + 2 }) {
                    d.x = x; d.y = y; d.vx = 0f; d.vy = 0f; d.alive = true; return
                }
            }
            rad += 20f
        }
    }

    private fun fire(vx: Float, vy: Float) {
        striker.vx = vx; striker.vy = vy; moving = true; pocketed.clear()
    }

    private fun endShot() {
        moving = false
        val own = own()
        val ownCount = pocketed.count { it.type == own }
        val strikerIn = pocketed.any { it.type == STRIKER }
        val queenIn = pocketed.any { it.type == QUEEN }
        var keep = false
        msg = ""
        if (strikerIn) {
            msg = "Foul! Striker pocketed"
            discs.firstOrNull { !it.alive && it.type == own }?.let { respawn(it) }
            if (queenPending == turn) { respawn(queen); queenPending = -1 }
        } else {
            if (queenIn) {
                if (ownCount > 0) { queenOwner = turn; msg = "Queen covered +3" } else { queenPending = turn; msg = "Queen down - cover it!" }
                keep = true
            } else if (queenPending == turn) {
                if (ownCount > 0) { queenOwner = turn; queenPending = -1; msg = "Queen covered +3"; keep = true }
                else { respawn(queen); queenPending = -1; msg = "Queen not covered" }
            }
            if (ownCount > 0) keep = true
        }
        if (left(WHITE) == 0 || left(BLACK) == 0) {
            over = true
            val s0 = score(0); val s1 = score(1)
            val winner = if (s0 != s1) (if (s0 > s1) 0 else 1) else (if (left(WHITE) == 0) 0 else 1)
            msg = name(winner) + " wins  $s0 - $s1"
            post { onOver(msg) }
            return
        }
        if (!keep) turn = 1 - turn
        placeStriker()
        if (msg.isEmpty()) msg = turnMsg()
        aiAt = System.nanoTime() + 900_000_000L
    }

    private fun aiPlay() {
        val s = aiShot(discs, own(), baseY(), striker)
        striker.x = s.x
        fire(s.vx, s.vy)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (over || moving || (vsAi && turn == 1)) return true
        val bx = (e.x - ox) / sc; val by = (e.y - oy) / sc
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (hypot(bx - striker.x, by - striker.y) < 70f) { mode = 2; aimX = bx; aimY = by }
                else if (kotlin.math.abs(by - striker.y) < 80f) { mode = 1; striker.x = bx.coerceIn(190f, 810f) }
            }
            MotionEvent.ACTION_MOVE -> when (mode) {
                1 -> striker.x = bx.coerceIn(190f, 810f)
                2 -> { aimX = bx; aimY = by }
            }
            MotionEvent.ACTION_UP -> {
                if (mode == 2) {
                    val dx = striker.x - aimX; val dy = striker.y - aimY
                    val d = hypot(dx, dy)
                    if (d > 25f) { val v = 300f + 2100f * min(d, 260f) / 260f; fire(dx / d * v, dy / d * v) }
                }
                mode = 0
            }
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        if (lastNs == 0L) lastNs = now
        acc += min((now - lastNs) / 1e9f, 0.05f); lastNs = now
        while (acc >= H) {
            if (moving) step(discs, H, pocketed)
            acc -= H
        }
        if (moving && discs.none { it.moving }) endShot()
        if (!moving && !over && vsAi && turn == 1 && now >= aiAt) aiPlay()

        sc = min(width, height) / (B + 140f); ox = (width - B * sc) / 2; oy = (height - B * sc) / 2
        c.drawColor(0xFF1F1A16.toInt())
        drawHud(c)
        c.save(); c.translate(ox, oy); c.scale(sc, sc)
        drawBoard(c)
        p.style = Paint.Style.FILL; p.color = 0x48000000
        for (d in discs) if (d.alive) c.drawCircle(d.x + 3f, d.y + 5f, d.r, p)
        for (d in discs) if (d.alive) drawDisc(c, d)
        if (mode == 2 && !moving) drawAim(c)
        c.restore()
        postInvalidateOnAnimation()
    }

    private fun mix(c: Int, w: Float): Int {
        fun ch(v: Int) = (v + (255 - v) * w).toInt()
        return Color.rgb(ch(Color.red(c)), ch(Color.green(c)), ch(Color.blue(c)))
    }

    private fun drawHud(c: Canvas) {
        val m = width * 0.045f; val gap = width * 0.03f
        val cw = (width - 2 * m - gap) / 2; val ch = 200f * sc; val top = oy - 360f * sc
        for (pl in 0..1) {
            val active = turn == pl && !over
            val l = m + pl * (cw + gap)
            p.style = Paint.Style.FILL; p.color = if (active) 0xFF1FA3A0.toInt() else 0xFF2E2721.toInt()
            c.drawRoundRect(RectF(l, top, l + cw, top + ch), 40f * sc, 40f * sc, p)
            p.textAlign = Paint.Align.LEFT
            p.color = if (active) 0xFF0B1F1E.toInt() else 0xFFCDBE9F.toInt(); p.textSize = 36f * sc
            c.drawText(name(pl), l + 44f * sc, top + 56f * sc, p)
            p.color = if (active) 0xFF0B1F1E.toInt() else 0xFFF4E9D0.toInt(); p.textSize = 110f * sc; p.isFakeBoldText = true
            c.drawText("${score(pl)}", l + 44f * sc, top + 164f * sc, p); p.isFakeBoldText = false
        }
        p.textAlign = Paint.Align.CENTER; p.color = 0xFFF4E9D0.toInt(); p.textSize = 44f * sc
        c.drawText(msg, width / 2f, oy - 85f * sc, p)
        p.textSize = 32f * sc; p.color = 0xFFCDBE9F.toInt()
        c.drawText("Slide to place - drag back from striker to shoot", width / 2f, oy + B * sc + 130f * sc, p)
    }

    private fun drawBoard(c: Canvas) {
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, B, B, 0xFF7A4B2A.toInt(), 0xFF43281A.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(-45f, -45f, B + 45f, B + 45f), 56f, 56f, p)
        p.shader = LinearGradient(0f, 0f, B, B, 0xFFF1D9A4.toInt(), 0xFFE0C185.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, B, B, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = 0x1F7A4B26
        for (k in 1..7) c.drawLine(0f, k * 125f, B, k * 125f, p)
        p.strokeWidth = 8f; p.color = 0xFF3A2314.toInt(); c.drawRect(0f, 0f, B, B, p)
        p.strokeWidth = 5f; p.color = 0xFF7A4B26.toInt()
        for (y in floatArrayOf(150f, 850f)) c.drawLine(190f, y, 810f, y, p)
        c.drawCircle(500f, 500f, 110f, p); c.drawCircle(500f, 500f, 30f, p)
        p.strokeWidth = 6f; p.color = 0xFFB4413A.toInt()
        for (y in floatArrayOf(150f, 850f)) { c.drawCircle(190f, y, 22f, p); c.drawCircle(810f, y, 22f, p) }
        for (k in POCKETS) {
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(k[0], k[1], POCKET_R - 2f, intArrayOf(0xFF000000.toInt(), 0xFF14100D.toInt(), 0xFF2A1D14.toInt()), floatArrayOf(0f, 0.8f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(k[0], k[1], POCKET_R - 2f, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = 6f; p.color = 0xFF3A2314.toInt()
            c.drawCircle(k[0], k[1], POCKET_R - 2f, p)
        }
    }

    private fun fillOf(t: Int) = when (t) { WHITE -> 0xFFF4E9D0; BLACK -> 0xFF2A2623; QUEEN -> 0xFFC23B3B; else -> 0xFF1FA3A0 }.toInt()
    private fun edgeOf(t: Int) = when (t) { WHITE -> 0xFF9A8A68; BLACK -> 0xFF0D0B0A; QUEEN -> 0xFF7E1F1F; else -> 0xFF0E6F6D }.toInt()

    private fun drawDisc(c: Canvas, d: Disc) {
        p.style = Paint.Style.FILL
        val base = fillOf(d.type)
        p.shader = RadialGradient(d.x - d.r * 0.35f, d.y - d.r * 0.35f, d.r * 1.25f, mix(base, 0.22f), base, Shader.TileMode.CLAMP)
        c.drawCircle(d.x, d.y, d.r, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = edgeOf(d.type)
        c.drawCircle(d.x, d.y, d.r, p)
        p.strokeWidth = 2f
        if (d.type == STRIKER) p.color = 0x99FFFFFF.toInt() else p.color = (edgeOf(d.type) and 0x00FFFFFF) or 0x8C000000.toInt()
        c.drawCircle(d.x, d.y, d.r * (if (d.type == STRIKER) 0.55f else 0.62f), p)
    }

    private fun drawAim(c: Canvas) {
        val dx = striker.x - aimX; val dy = striker.y - aimY
        val d = hypot(dx, dy)
        if (d < 1f) return
        p.style = Paint.Style.STROKE; p.strokeWidth = 5f
        p.color = Color.argb(120, 0, 0, 0); c.drawLine(striker.x, striker.y, aimX, aimY, p)
        p.color = 0xFF1FA3A0.toInt(); p.strokeCap = Paint.Cap.ROUND; p.pathEffect = DashPathEffect(floatArrayOf(2f, 20f), 0f)
        val len = 120f + 400f * min(d, 260f) / 260f
        c.drawLine(striker.x, striker.y, striker.x + dx / d * len, striker.y + dy / d * len, p)
        p.pathEffect = null; p.strokeCap = Paint.Cap.BUTT
    }
}
