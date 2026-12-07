package com.vishwajit.carrom

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class CarromView(ctx: Context, private val vsAi: Boolean, private val level: Level, private val onOver: (String) -> Unit) : View(ctx) {
    private val H = 1f / 240f
    private val FR = 72f            // wooden frame width (board units)
    private val CANCEL_R = 70f      // release inside this ring around the striker = no shot
    private val PULL_MAX = 260f     // pull distance beyond the ring for full power
    private val striker = Disc(STRIKER, 500f, B - BASE_IN, STRIKER_R, 2.5f)
    private val queen = Disc(QUEEN, 500f, 500f, COIN_R, 1f)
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
    private var boardBmp: Bitmap? = null

    init { reset() }

    private fun baseY() = if (turn == 0) B - BASE_IN else BASE_IN
    private fun turnMsg() = if (vsAi) (if (turn == 0) "Your turn" else "Computer is thinking...") else name(turn) + " to play"
    private fun own() = turn + 1
    private fun name(pl: Int) = if (vsAi) (if (pl == 0) "You" else "Computer · ${level.label}") else if (pl == 0) "White" else "Black"
    private fun score(pl: Int) = discs.count { !it.alive && it.type == pl + 1 } + if (queenOwner == pl) 3 else 0
    private fun left(type: Int) = discs.count { it.alive && it.type == type }
    private fun strikerBlocked() = discs.any { it.alive && it !== striker && hypot(it.x - striker.x, it.y - striker.y) < it.r + striker.r }
    private fun pull() = hypot(striker.x - aimX, striker.y - aimY)
    private fun power() = ((pull() - CANCEL_R) / PULL_MAX).coerceIn(0f, 1f)

    private fun reset() {
        discs.clear(); pocketed.clear()
        queen.alive = true; queen.x = 500f; queen.y = 500f; queen.vx = 0f; queen.vy = 0f
        discs.add(queen)
        val r1 = 2 * COIN_R + 1f; val r2 = 2 * r1
        for (k in 0 until 6) addCoin(if (k % 2 == 0) WHITE else BLACK, r1, k * 60f + 30f)
        for (k in 0 until 12) addCoin(if (k % 2 == 0) WHITE else BLACK, r2, k * 30f + 15f)
        discs.add(striker)
        turn = 0; moving = false; over = false; queenPending = -1; queenOwner = -1; msg = turnMsg()
        placeStriker()
    }

    private fun addCoin(type: Int, rad: Float, deg: Float) {
        val a = Math.toRadians(deg.toDouble())
        discs.add(Disc(type, 500f + rad * cos(a).toFloat(), 500f + rad * sin(a).toFloat(), COIN_R, 1f))
    }

    /** Put the striker on the current baseline, at the centre or the nearest free spot. */
    private fun placeStriker() {
        striker.alive = true; striker.y = baseY(); striker.vx = 0f; striker.vy = 0f
        for (off in 0..320 step 8) for (sgn in intArrayOf(1, -1)) {
            striker.x = (500f + sgn * off).coerceIn(BASE_MIN, BASE_MAX)
            if (!strikerBlocked()) return
        }
        striker.x = 500f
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
        striker.vx = vx; striker.vy = vy; moving = true; pocketed.clear(); msg = ""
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
        val s = aiShot(discs, own(), baseY(), striker, level)
        striker.x = s.x
        fire(s.vx, s.vy)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (over || moving || (vsAi && turn == 1)) return true
        val bx = (e.x - ox) / sc; val by = (e.y - oy) / sc
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (hypot(bx - striker.x, by - striker.y) < CANCEL_R) { mode = 2; aimX = bx; aimY = by }
                else if (abs(by - striker.y) < 90f) { mode = 1; striker.x = bx.coerceIn(BASE_MIN, BASE_MAX) }
            }
            MotionEvent.ACTION_MOVE -> when (mode) {
                1 -> striker.x = bx.coerceIn(BASE_MIN, BASE_MAX)
                2 -> { aimX = bx; aimY = by }
            }
            MotionEvent.ACTION_UP -> {
                if (mode == 1 && strikerBlocked()) msg = "Striker is on a coin - move it"
                else if (mode == 1) msg = turnMsg()
                if (mode == 2) {
                    val d = pull()
                    if (d < CANCEL_R) msg = "Shot cancelled"
                    else if (strikerBlocked()) msg = "Striker is on a coin - move it"
                    else {
                        val v = 300f + 2100f * power()
                        fire((striker.x - aimX) / d * v, (striker.y - aimY) / d * v)
                    }
                }
                mode = 0
            }
            MotionEvent.ACTION_CANCEL -> mode = 0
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

        val nsc = min(width, height) / (B + 2 * FR + 30f)
        if (nsc != sc || boardBmp == null) { sc = nsc; buildBoard() }
        ox = (width - B * sc) / 2; oy = (height - B * sc) / 2
        c.drawColor(0xFF1F1A16.toInt())
        drawHud(c)
        boardBmp?.let { c.drawBitmap(it, ox - FR * sc, oy - FR * sc, null) }
        c.save(); c.translate(ox, oy); c.scale(sc, sc)
        if (!moving && !over && !(vsAi && turn == 1)) drawStrikerHint(c)
        p.style = Paint.Style.FILL; p.color = 0x55000000
        for (d in discs) if (d.alive) c.drawCircle(d.x + 2.5f, d.y + 4f, d.r, p)
        for (d in discs) if (d.alive) drawDisc(c, d)
        if (mode == 2 && !moving) drawAim(c)
        c.restore()
        postInvalidateOnAnimation()
    }

    private fun mix(c: Int, w: Float): Int {
        fun ch(v: Int) = (v + (255 - v) * w).toInt().coerceIn(0, 255)
        return Color.rgb(ch(Color.red(c)), ch(Color.green(c)), ch(Color.blue(c)))
    }

    private fun drawHud(c: Canvas) {
        val m = width * 0.045f; val gap = width * 0.03f
        val cw = (width - 2 * m - gap) / 2; val ch = 200f * sc; val top = oy - FR * sc - 340f * sc
        for (pl in 0..1) {
            val active = turn == pl && !over
            val l = m + pl * (cw + gap)
            p.style = Paint.Style.FILL; p.color = if (active) 0xFF1FA3A0.toInt() else 0xFF2E2721.toInt()
            c.drawRoundRect(RectF(l, top, l + cw, top + ch), 40f * sc, 40f * sc, p)
            p.textAlign = Paint.Align.LEFT
            p.color = if (active) 0xFF0B1F1E.toInt() else 0xFFCDBE9F.toInt(); p.textSize = 36f * sc
            c.drawText(name(pl), l + 44f * sc, top + 56f * sc, p)
            // the coin colour this player pockets
            p.color = if (pl == 0) 0xFFF3E6C8.toInt() else 0xFF231F1C.toInt()
            c.drawCircle(l + cw - 60f * sc, top + ch / 2, 30f * sc, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 3f * sc; p.color = 0x88000000.toInt()
            c.drawCircle(l + cw - 60f * sc, top + ch / 2, 30f * sc, p); p.style = Paint.Style.FILL
            p.color = if (active) 0xFF0B1F1E.toInt() else 0xFFF4E9D0.toInt(); p.textSize = 110f * sc; p.isFakeBoldText = true
            c.drawText("${score(pl)}", l + 44f * sc, top + 164f * sc, p); p.isFakeBoldText = false
        }
        p.textAlign = Paint.Align.CENTER; p.textSize = 44f * sc
        var line = msg; p.color = 0xFFF4E9D0.toInt()
        if (mode == 2) {
            if (pull() < CANCEL_R) { line = "Release now to CANCEL"; p.color = 0xFFFF8A80.toInt() }
            else { line = "Release to SHOOT  ·  Power ${(power() * 100).toInt()}%"; p.color = 0xFF7FE3DF.toInt() }
        }
        c.drawText(line, width / 2f, oy - FR * sc - 70f * sc, p)
        p.textSize = 32f * sc; p.color = 0xFFCDBE9F.toInt()
        val hy = oy + (B + FR) * sc + 70f * sc
        if (mode == 2) {
            c.drawText("Drag back into the striker circle to cancel", width / 2f, hy, p)
        } else {
            c.drawText("Touch the baseline to move the striker", width / 2f, hy, p)
            c.drawText("Pull back from the striker to aim, release to shoot", width / 2f, hy + 44f * sc, p)
        }
    }

    // ---------- board art (drawn once into a bitmap) ----------

    private fun buildBoard() {
        val size = ((B + 2 * FR) * sc).toInt().coerceAtLeast(1)
        boardBmp?.recycle()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(sc, sc); c.translate(FR, FR)
        drawBoard(c)
        boardBmp = bmp
    }

    private fun grain(c: Canvas, l: Float, t: Float, r: Float, b: Float, horizontal: Boolean, color: Int, n: Int, seed: Int) {
        val rnd = Random(seed)
        p.style = Paint.Style.STROKE; p.color = color
        val path = Path()
        repeat(n) {
            path.reset()
            val base = if (horizontal) t + rnd.nextFloat() * (b - t) else l + rnd.nextFloat() * (r - l)
            val amp = 2f + rnd.nextFloat() * 7f; val wl = 90f + rnd.nextFloat() * 220f; val ph = rnd.nextFloat() * 6.28f
            p.strokeWidth = 0.8f + rnd.nextFloat() * 2.2f
            val from = if (horizontal) l else t; val to = if (horizontal) r else b
            var s = from
            while (s <= to) {
                val o = base + amp * sin(s / wl * 6.283f + ph)
                if (s == from) { if (horizontal) path.moveTo(s, o) else path.moveTo(o, s) }
                else { if (horizontal) path.lineTo(s, o) else path.lineTo(o, s) }
                s += 12f
            }
            c.drawPath(path, p)
        }
    }

    private fun drawBoard(c: Canvas) {
        // frame: four mitred rosewood strips with a lighter inner bevel
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(-FR, -FR, B + FR, B + FR, 0xFF5A2E18.toInt(), 0xFF2C140A.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(-FR, -FR, B + FR, B + FR), 26f, 26f, p); p.shader = null
        c.save(); c.clipRect(-FR, -FR, B + FR, 0f); grain(c, -FR, -FR, B + FR, 0f, true, 0x22000000, 14, 11); c.restore()
        c.save(); c.clipRect(-FR, B, B + FR, B + FR); grain(c, -FR, B, B + FR, B + FR, true, 0x22000000, 14, 12); c.restore()
        c.save(); c.clipRect(-FR, 0f, 0f, B); grain(c, -FR, 0f, 0f, B, false, 0x22000000, 14, 13); c.restore()
        c.save(); c.clipRect(B, 0f, B + FR, B); grain(c, B, 0f, B + FR, B, false, 0x22000000, 14, 14); c.restore()
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = 0x44000000
        for ((x, y) in listOf(-FR to -FR, B + FR to -FR, -FR to B + FR, B + FR to B + FR)) c.drawLine(x, y, if (x < 0) 0f else B, if (y < 0) 0f else B, p)
        p.strokeWidth = 4f; p.color = 0x30FFFFFF; c.drawRoundRect(RectF(-FR + 4, -FR + 4, B + FR - 4, B + FR - 4), 24f, 24f, p)
        p.strokeWidth = 10f; p.color = 0xFF8A4A26.toInt(); c.drawRect(-5f, -5f, B + 5f, B + 5f, p)

        // playing surface: light birch plywood
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(B * 0.45f, B * 0.4f, B * 0.85f, 0xFFF6E2B8.toInt(), 0xFFE2BF83.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, B, B, p); p.shader = null
        grain(c, 0f, 0f, B, B, true, 0x18915A20, 70, 7)
        grain(c, 0f, 0f, B, B, true, 0x10FFFFFF, 30, 8)
        // inner shadow cast by the frame
        val sh = 18f
        for ((r, g) in listOf(
            RectF(0f, 0f, B, sh) to LinearGradient(0f, 0f, 0f, sh, 0x55000000, 0, Shader.TileMode.CLAMP),
            RectF(0f, 0f, sh, B) to LinearGradient(0f, 0f, sh, 0f, 0x55000000, 0, Shader.TileMode.CLAMP),
            RectF(0f, B - sh, B, B) to LinearGradient(0f, B, 0f, B - sh, 0x30000000, 0, Shader.TileMode.CLAMP),
            RectF(B - sh, 0f, B, B) to LinearGradient(B, 0f, B - sh, 0f, 0x30000000, 0, Shader.TileMode.CLAMP))) {
            p.shader = g; c.drawRect(r, p)
        }
        p.shader = null

        val ink = 0xFF2A1A12.toInt(); val red = 0xFFC0332B.toInt()
        // baselines on all four sides, rotating the bottom one around the centre
        for (k in 0 until 4) {
            c.save(); c.rotate(90f * k, B / 2, B / 2)
            val y = B - BASE_IN; val h = COIN_R + 1f
            p.style = Paint.Style.STROKE; p.color = ink
            p.strokeWidth = 4f; c.drawLine(BASE_MIN, y - h, BASE_MAX, y - h, p)
            p.strokeWidth = 2.5f; c.drawLine(BASE_MIN, y + h, BASE_MAX, y + h, p)
            for (x in floatArrayOf(BASE_MIN, BASE_MAX)) {
                p.style = Paint.Style.FILL; p.color = red; c.drawCircle(x, y, h, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = ink; c.drawCircle(x, y, h, p)
                p.strokeWidth = 1.5f; c.drawCircle(x, y, h * 0.62f, p)
            }
            c.restore()
        }
        // diagonal arrows: arrowhead toward the pocket, cup arc at the inner end
        val s2 = sqrt(2f)
        for (k in 0 until 4) {
            c.save(); c.rotate(90f * k, B / 2, B / 2)
            val t0 = POCKET_IN + (POCKET_R + 62f) / s2; val t1 = t0 + 345f / s2
            p.style = Paint.Style.STROKE; p.color = ink; p.strokeWidth = 3f
            c.drawLine(t0, t0, t1, t1, p)
            val head = Path().apply { moveTo(t0, t0); lineTo(t0 + 26f, t0 + 9f); lineTo(t0 + 9f, t0 + 26f); close() }
            p.style = Paint.Style.FILL; c.drawPath(head, p)
            val cr = 30f; val cc = t1 + cr / s2
            p.style = Paint.Style.STROKE; p.strokeWidth = 3f
            c.drawArc(RectF(cc - cr, cc - cr, cc + cr, cc + cr), 225f - 125f, 250f, false, p)
            c.restore()
        }
        // centre: outer ring, red star design, queen circle
        p.style = Paint.Style.STROKE; p.color = ink
        p.strokeWidth = 4f; c.drawCircle(500f, 500f, 116f, p)
        p.strokeWidth = 2f; c.drawCircle(500f, 500f, 108f, p)
        val star = Path()
        for (i in 0 until 16) {
            val a = Math.toRadians(i * 22.5 - 90).toFloat(); val r = if (i % 2 == 0) 100f else 42f
            val x = 500f + r * cos(a); val y = 500f + r * sin(a)
            if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        p.style = Paint.Style.FILL; p.color = red; c.drawPath(star, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = ink; c.drawPath(star, p)
        p.style = Paint.Style.FILL; p.color = 0xFFF1DBAE.toInt(); c.drawCircle(500f, 500f, COIN_R + 6f, p)
        p.style = Paint.Style.STROKE; p.color = red; p.strokeWidth = 4f; c.drawCircle(500f, 500f, COIN_R + 6f, p)
        p.color = ink; p.strokeWidth = 2f; c.drawCircle(500f, 500f, COIN_R + 11f, p)

        // pockets: dark holes with a rim
        for (k in POCKETS) {
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(k[0] + 4f, k[1] + 4f, POCKET_R, intArrayOf(0xFF000000.toInt(), 0xFF0B0806.toInt(), 0xFF2A1A10.toInt()), floatArrayOf(0f, 0.75f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(k[0], k[1], POCKET_R, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = 0xFF3B2313.toInt()
            c.drawCircle(k[0], k[1], POCKET_R + 1f, p)
        }
    }

    // ---------- pieces ----------

    private fun fillOf(t: Int) = when (t) { WHITE -> 0xFFF3E6C8; BLACK -> 0xFF231F1C; QUEEN -> 0xFFC8282E; else -> 0xFFFAF5EA }.toInt()
    private fun edgeOf(t: Int) = when (t) { WHITE -> 0xFFA8946A; BLACK -> 0xFF000000; QUEEN -> 0xFF6E1215; else -> 0xFF8C7F68 }.toInt()

    private fun drawDisc(c: Canvas, d: Disc) {
        p.style = Paint.Style.FILL
        val base = fillOf(d.type)
        p.shader = RadialGradient(d.x - d.r * 0.4f, d.y - d.r * 0.4f, d.r * 1.4f, mix(base, if (d.type == BLACK) 0.18f else 0.35f), base, Shader.TileMode.CLAMP)
        c.drawCircle(d.x, d.y, d.r, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = edgeOf(d.type)
        c.drawCircle(d.x, d.y, d.r - 1f, p)
        if (d.type == STRIKER) {
            // printed striker: red and blue rings with a centre dot
            p.strokeWidth = 4f; p.color = 0xFFC0332B.toInt(); c.drawCircle(d.x, d.y, d.r * 0.74f, p)
            p.strokeWidth = 3f; p.color = 0xFF2B4C9B.toInt(); c.drawCircle(d.x, d.y, d.r * 0.5f, p)
            p.style = Paint.Style.FILL; p.color = 0xFFC0332B.toInt(); c.drawCircle(d.x, d.y, d.r * 0.18f, p)
        } else {
            // turned grooves like a real wooden coin
            val groove = if (d.type == BLACK) 0x40FFFFFF else (edgeOf(d.type) and 0x00FFFFFF) or 0xAA000000.toInt()
            p.strokeWidth = 1.8f; p.color = groove
            c.drawCircle(d.x, d.y, d.r * 0.78f, p)
            c.drawCircle(d.x, d.y, d.r * 0.5f, p)
            p.style = Paint.Style.FILL; c.drawCircle(d.x, d.y, d.r * 0.12f, p)
        }
    }

    /** Glow around the striker while waiting, so it is clear what to touch. */
    private fun drawStrikerHint(c: Canvas) {
        if (mode == 2) return
        p.style = Paint.Style.STROKE; p.strokeWidth = 4f
        p.color = if (strikerBlocked()) 0xCCD84315.toInt() else 0x991FA3A0.toInt()
        c.drawCircle(striker.x, striker.y, striker.r + 9f, p)
    }

    private fun drawAim(c: Canvas) {
        val dx = striker.x - aimX; val dy = striker.y - aimY
        val d = hypot(dx, dy)
        val cancel = d < CANCEL_R
        // the cancel ring: releasing inside it does not shoot
        p.style = Paint.Style.FILL; p.color = if (cancel) 0x40D32F2F else 0x18000000
        c.drawCircle(striker.x, striker.y, CANCEL_R, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.pathEffect = DashPathEffect(floatArrayOf(12f, 9f), 0f)
        p.color = if (cancel) 0xFFD32F2F.toInt() else 0x99000000.toInt()
        c.drawCircle(striker.x, striker.y, CANCEL_R, p); p.pathEffect = null
        if (cancel) {
            p.strokeWidth = 6f; p.strokeCap = Paint.Cap.ROUND; p.color = 0xFFD32F2F.toInt()
            val o = 12f; val cx = striker.x; val cy = striker.y - CANCEL_R - 22f
            c.drawLine(cx - o, cy - o, cx + o, cy + o, p); c.drawLine(cx - o, cy + o, cx + o, cy - o, p)
            p.strokeCap = Paint.Cap.BUTT
            return
        }
        val ux = dx / d; val uy = dy / d; val pw = power()
        // pull band back to the finger
        p.strokeWidth = 4f; p.color = Color.argb(110, 0, 0, 0); c.drawLine(striker.x, striker.y, aimX, aimY, p)
        // shot direction, longer and warmer with power
        val col = Color.rgb((30 + 200 * pw).toInt(), (163 - 90 * pw).toInt(), (160 - 120 * pw).toInt())
        val len = 140f + 420f * pw
        p.color = col; p.strokeWidth = 6f; p.strokeCap = Paint.Cap.ROUND; p.pathEffect = DashPathEffect(floatArrayOf(2f, 18f), 0f)
        val ex = striker.x + ux * len; val ey = striker.y + uy * len
        c.drawLine(striker.x + ux * striker.r, striker.y + uy * striker.r, ex, ey, p)
        p.pathEffect = null; p.strokeCap = Paint.Cap.BUTT
        val head = Path().apply {
            moveTo(ex + ux * 22f, ey + uy * 22f); lineTo(ex - uy * 12f, ey + ux * 12f); lineTo(ex + uy * 12f, ey - ux * 12f); close()
        }
        p.style = Paint.Style.FILL; c.drawPath(head, p)
        // power bar beside the striker
        val bw = 160f; val bh = 16f
        val bx = (striker.x - bw / 2).coerceIn(10f, B - bw - 10f)
        val by = if (striker.y > B / 2) striker.y + striker.r + 30f else striker.y - striker.r - 30f - bh
        p.color = 0x99000000.toInt(); c.drawRoundRect(RectF(bx - 3, by - 3, bx + bw + 3, by + bh + 3), 10f, 10f, p)
        p.color = col; c.drawRoundRect(RectF(bx, by, bx + bw * pw.coerceAtLeast(0.04f), by + bh), 8f, 8f, p)
    }
}
