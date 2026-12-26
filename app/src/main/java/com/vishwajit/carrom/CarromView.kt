package com.vishwajit.carrom

import android.content.Context
import android.graphics.Bitmap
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

val LEVELS = arrayOf("Easy", "Medium", "Hard")

/** A colour theme for the app chrome (the board itself keeps its wood and black). */
class Theme(val name: String, bgTop: Long, bgBot: Long, acc1: Long, acc2: Long, line: Long, muted: Long) {
    val bgTop = bgTop.toInt(); val bgBot = bgBot.toInt(); val acc1 = acc1.toInt(); val acc2 = acc2.toInt(); val line = line.toInt(); val muted = muted.toInt()
}
val THEMES = arrayOf(
    Theme("Blue", 0xFF081634, 0xFF17458F, 0xFF4FB3FF, 0xFF1E5FD8, 0xFF8EC5FF, 0xFFA9C4EA),
    Theme("Purple", 0xFF170A30, 0xFF4A1F8C, 0xFFC07CFF, 0xFF7B3FE4, 0xFFCDA8FF, 0xFFC9B5EA),
    Theme("Teal", 0xFF05211D, 0xFF0E5A50, 0xFF4FE0C8, 0xFF139E8C, 0xFF8EEADB, 0xFFA6D9CF),
    Theme("Sunset", 0xFF2A0F1A, 0xFF8A2E3B, 0xFFFFB25C, 0xFFE8533B, 0xFFFFC48E, 0xFFEAB9A9),
    Theme("Green", 0xFF0A2410, 0xFF1F6B2E, 0xFF8BE36A, 0xFF2E9E43, 0xFFB2EE9C, 0xFFB6D9B0),
    Theme("Classic", 0xFF1F1A16, 0xFF2E251E, 0xFF3FC1BC, 0xFF1FA3A0, 0xFFE9CE96, 0xFFCDBE9F))

/** Current app colours; [t] is picked in Settings. */
object Ui {
    var t = THEMES[0]
    val BG_TOP get() = t.bgTop; val BG_BOT get() = t.bgBot
    val ACC1 get() = t.acc1; val ACC2 get() = t.acc2     // accent gradient
    val LINE get() = t.line; val MUTED get() = t.muted
    const val CARD = 0x33FFFFFF; const val TEXT = 0xFFF2F7FF.toInt(); const val ON_ACC = 0xFFFFFFFF.toInt()
}
const val CLASSIC = 0; const val PRACTICE = 1; const val TRIAL = 2; const val CHALLENGE = 3
const val CHALLENGE_LEVELS = 80
const val TRIAL_SECONDS = 240f
/** Striker looks: fill, rim. Picked in Settings. */
val SKINS = arrayOf(
    0xFF2F80ED to 0xFF174EA6, 0xFFE0A21B to 0xFF8A5E06, 0xFF8E5BD9 to 0xFF4B2A8A, 0xFFE0568A to 0xFF8A2350, 0xFF1FA3A0 to 0xFF0E6F6D,
    0xFFE8E8E8 to 0xFF6E6E6E, 0xFF55B04A to 0xFF2A6B22, 0xFFE07A33 to 0xFF8A4310, 0xFF2B2B2B to 0xFF000000, 0xFFD94040 to 0xFF7A1717)
var skin = 0

/** [onOver] gets (message, won, score). Single-player kinds: PRACTICE, TRIAL (4 min, combo multiplier), CHALLENGE (black only). */
class CarromView(ctx: Context, private val kind: Int, private val vsAi: Boolean, private val level: Int, private val chLevel: Int, private val onOver: (String, Boolean, Int) -> Unit) : View(ctx) {
    private val single = kind != CLASSIC
    private var tScore = 0; private var combo = 0; private var timeLeft = TRIAL_SECONDS; private var shotsLeft = 0
    private var lastPocketCount = 0
    /** True when the game ended in a way a rewarded ad can undo (Time Trial out of time, Challenge out of shots). */
    var extendable = false; private set
    /** The Challenge ended because a white coin was pocketed (the ad offer then undoes it). */
    var whiteFail = false; private set

    /** Rewarded-ad bonus: +30 s in Time Trial, +3 shots in Challenge; play resumes where it stopped. */
    fun extend() {
        if (!extendable) return
        extendable = false; over = false
        if (kind == TRIAL) { timeLeft += 30f; msg = "+30 seconds!" }
        else if (whiteFail) {
            for (d in discs) if (!d.alive && d.type == WHITE) respawn(d)
            if (shotsLeft <= 0) shotsLeft = 1
            whiteFail = false; msg = "White coin put back"
        } else { shotsLeft += 3; msg = "+3 shots!" }
        moving = discs.any { it.moving }
        if (!moving) placeStriker()
    }
    private val H = 1f / 240f
    private val striker = Disc(STRIKER, 500f, 870f, 24f, 2.5f)
    private val queen = Disc(QUEEN, 500f, 500f, 18f, 1f)
    private val discs = ArrayList<Disc>()
    private val pocketed = ArrayList<Disc>()
    private var turn = 0            // 0 = white (bottom), 1 = black (top)
    private var moving = false
    private var over = false
    private var queenPending = -1   // player who pocketed queen but has not covered it
    private var queenOwner = -1
    private var mode = 0            // touch: 0 none, 1 placing, 2 aiming
    private var aimX = 0f; private var aimY = 0f
    private var tNs = System.nanoTime(); private var lastNs = 0L; private var acc = 0f; private var aiAt = 0L
    private var msg = ""
    private var sc = 1f; private var ox = 0f; private var oy = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val CANCEL_R = 80f      // release the aim inside this ring to cancel the shot
    private var shotMsg = ""

    init { reset(); onImpact = { v, wall -> if (v > 60f) Sfx.play(if (wall) 1 else 0, v / 900f) } }

    override fun onDetachedFromWindow() { onImpact = null; super.onDetachedFromWindow() }

    private fun baseY() = if (turn == 0) 870f else 130f
    private fun turnMsg() = if (single) "" else if (vsAi) (if (turn == 0) "Your turn" else "Computer is thinking...") else name(turn) + " to play"
    private fun own() = turn + 1
    private fun name(pl: Int) = if (vsAi) (if (pl == 0) "You" else "Computer \u00b7 " + LEVELS[level]) else if (pl == 0) "White" else "Black"
    private fun score(pl: Int) = discs.count { !it.alive && it.type == pl + 1 } + if (queenOwner == pl) 3 else 0
    private fun left(type: Int) = discs.count { it.alive && it.type == type }

    private fun reset() {
        discs.clear(); pocketed.clear()
        queen.alive = true; queen.x = 500f; queen.y = 500f; queen.vx = 0f; queen.vy = 0f
        discs.add(queen)
        if (kind == CHALLENGE) {
            queen.alive = false; discs.remove(queen); layoutChallenge()
        } else rack()
        discs.add(striker)
        tScore = 0; combo = 0; timeLeft = TRIAL_SECONDS
        turn = 0; moving = false; over = false; queenPending = -1; queenOwner = -1
        msg = if (kind == CHALLENGE) msg else when (kind) { PRACTICE -> "Practice: no rules, no fouls"; TRIAL -> "Pocket fast - combos add score and time"; else -> turnMsg() }
        placeStriker()
    }

    private fun rack() {
        for (k in 0 until 6) addCoin(if (k % 2 == 0) WHITE else BLACK, 38f, k * 60f)
        for (k in 0 until 12) addCoin(if (k % 2 == 0) WHITE else BLACK, 76f, k * 30f)
    }

    /** Level n: more black coins, some white decoys (touch one and you fail), a shot limit. Same layout every time. */
    private fun layoutChallenge() {
        val rnd = kotlin.random.Random(chLevel * 7919)
        val nb = minOf(2 + chLevel / 6, 9); val nw = minOf(chLevel / 5, 9)
        shotsLeft = nb * 2 + 3
        val placed = ArrayList<Disc>()
        for (i in 0 until nb + nw) {
            val type = if (i < nb) BLACK else WHITE
            for (tries in 0 until 200) {
                val x = 200f + rnd.nextFloat() * 600f; val y = 200f + rnd.nextFloat() * 520f
                if (placed.none { hypot(it.x - x, it.y - y) < 44f }) { placed.add(Disc(type, x, y, 18f, 1f)); break }
            }
        }
        discs.addAll(placed)
        msg = "Level $chLevel: pocket only the black coins"
    }

    private fun addCoin(type: Int, rad: Float, deg: Float) {
        val a = Math.toRadians(deg.toDouble())
        discs.add(Disc(type, 500f + rad * cos(a).toFloat(), 500f + rad * sin(a).toFloat(), 18f, 1f))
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

    private fun power(d: Float) = ((min(d, 300f) - CANCEL_R) / (300f - CANCEL_R)).coerceIn(0f, 1f)

    private fun fire(vx: Float, vy: Float) {
        striker.vx = vx; striker.vy = vy; moving = true; pocketed.clear()
    }

    private fun endSingle() {
        moving = false
        val got = pocketed.filter { it.type != STRIKER }
        var keepMsg = ""
        if (kind == TRIAL) {
            if (got.isNotEmpty()) { combo++; val m = minOf(combo, 5); tScore += got.sumOf { if (it.type == QUEEN) 30 else 10 } * m; timeLeft += 5f; keepMsg = "x$m combo  +5s" }
            else combo = 0
            if (discs.none { it.alive && it.type != STRIKER }) { discs.removeAll { it.type != STRIKER }; rack(); queen.alive = true; keepMsg = "Re-rack!" }
        }
        if (kind == CHALLENGE) {
            shotsLeft--
            val whiteIn = got.any { it.type == WHITE }
            if (whiteIn || left(BLACK) == 0 || shotsLeft <= 0) {
                over = true
                val won = !whiteIn && left(BLACK) == 0
                extendable = !won; whiteFail = whiteIn
                msg = if (won) "Level $chLevel cleared!" else if (whiteIn) "Failed: you pocketed a white coin" else "Out of shots"
                val m = msg; post { onOver(m, won, chLevel) }
                return
            }
        }
        if (kind == PRACTICE && discs.none { it.alive && it.type != STRIKER }) {
            over = true; msg = "Board cleared!"; post { onOver(msg, true, pocketed.size) }; return
        }
        if (pocketed.any { it.type == STRIKER }) keepMsg = "Foul! Striker pocketed"
        msg = keepMsg
        placeStriker(); lastPocketCount = 0
    }

    private fun endShot() {
        if (single) { endSingle(); return }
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
            post { onOver(msg, true, 0) }
            return
        }
        if (!keep) turn = 1 - turn
        placeStriker()
        if (msg.isEmpty()) msg = turnMsg()
        aiAt = System.nanoTime() + 900_000_000L
    }

    private fun aiPlay() {
        val s = aiShot(discs, own(), baseY(), striker, level = level)
        striker.x = s.x
        fire(s.vx, s.vy)
    }

    private val SLIDE_Y = B + 130f   // slider under the board; its knob is always straight below (or above) the striker
    private fun canPlay() = !over && !moving && !(vsAi && turn == 1)

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!canPlay()) { mode = 0; return true }
        val bx = (e.x - ox) / sc; val by = (e.y - oy) / sc
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (hypot(bx - striker.x, by - striker.y) < 70f) { mode = 2; aimX = bx; aimY = by }
                else if (kotlin.math.abs(by - striker.y) < 80f || kotlin.math.abs(by - SLIDE_Y) < 75f) { mode = 1; striker.x = bx.coerceIn(190f, 810f) }
            }
            MotionEvent.ACTION_MOVE -> when (mode) {
                1 -> striker.x = bx.coerceIn(190f, 810f)
                2 -> { aimX = bx; aimY = by }
            }
            MotionEvent.ACTION_UP -> {
                if (mode == 2) {
                    val dx = striker.x - aimX; val dy = striker.y - aimY
                    val d = hypot(dx, dy)
                    if (d > CANCEL_R) { val v = 300f + 2100f * power(d); fire(dx / d * v, dy / d * v) }
                    else { shotMsg = "Shot cancelled"; postDelayed({ shotMsg = "" }, 1500) }
                }
                mode = 0
            }
            MotionEvent.ACTION_CANCEL -> mode = 0
        }
        return true
    }

    // The board and coin looks never change during a game: draw them once into bitmaps at screen scale
    // and blit those each frame, instead of re-drawing grain, nets and gradients 60 times a second.
    private var boardBm: Bitmap? = null; private var cacheScale = 0f
    private val sprites = HashMap<Int, Bitmap>()
    private val bmPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val dst = RectF()

    private fun ensureCache() {
        if (boardBm != null && cacheScale == sc) return
        cacheScale = sc
        val n = ((B + 90f) * sc).toInt().coerceAtLeast(1)
        boardBm = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { val bc = Canvas(it); bc.scale(sc, sc); bc.translate(45f, 45f); drawBoard(bc) }
        sprites.clear()
        for (t in intArrayOf(WHITE, BLACK, QUEEN, STRIKER)) {
            val r = if (t == STRIKER) striker.r else queen.r
            val m = ((2 * r + 6f) * sc).toInt().coerceAtLeast(1)
            sprites[t] = Bitmap.createBitmap(m, m, Bitmap.Config.ARGB_8888).also { val bc = Canvas(it); bc.scale(sc, sc); drawDisc(bc, Disc(t, r + 3f, r + 3f, r, 1f)) }
        }
    }

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        if (lastNs == 0L) lastNs = now
        acc += min((now - lastNs) / 1e9f, 0.1f); lastNs = now
        val before = pocketed.size
        while (acc >= H) {
            if (moving) step(discs, H, pocketed)
            acc -= H
        }
        if (pocketed.size > before) Sfx.play(2)
        if (kind == TRIAL && !over) {
            timeLeft -= min((now - tNs) / 1e9f, 0.1f)
            if (timeLeft <= 0f) { timeLeft = 0f; over = true; moving = false; extendable = true; msg = "Time's up!"; val sc2 = tScore; post { onOver("Time's up! Score $sc2", true, sc2) } }
        }
        tNs = now
        if (moving && discs.none { it.moving }) endShot()
        if (!moving && !over && !single && vsAi && turn == 1 && now >= aiAt) aiPlay()

        sc = min(width, height) / (B + 140f); ox = (width - B * sc) / 2; oy = (height - B * sc) / 2
        drawHud(c)
        c.save(); c.translate(ox, oy); c.scale(sc, sc)
        ensureCache()
        dst.set(-45f, -45f, B + 45f, B + 45f); c.drawBitmap(boardBm!!, null, dst, bmPaint)
        p.style = Paint.Style.FILL; p.color = 0x48000000
        for (d in discs) if (d.alive) c.drawCircle(d.x + 3f, d.y + 5f, d.r, p)
        for (d in discs) if (d.alive) {
            val pad = d.r + 3f
            dst.set(d.x - pad, d.y - pad, d.x + pad, d.y + pad); c.drawBitmap(sprites.getValue(d.type), null, dst, bmPaint)
        }
        drawSlider(c)
        if (mode == 2 && !moving) drawAim(c)
        c.restore()
        postInvalidateOnAnimation()
    }

    private fun mix(c: Int, w: Float): Int {
        fun ch(v: Int) = (v + (255 - v) * w).toInt()
        return Color.rgb(ch(Color.red(c)), ch(Color.green(c)), ch(Color.blue(c)))
    }

    private fun cardTitle(pl: Int) = when (kind) {
        PRACTICE -> if (pl == 0) "Pocketed" else "Left"
        TRIAL -> if (pl == 0) "Score" else if (combo > 1) "Time \u00b7 x${minOf(combo, 5)}" else "Time"
        CHALLENGE -> if (pl == 0) "Black left" else "Shots left"
        else -> name(pl)
    }
    private fun cardValue(pl: Int) = when (kind) {
        PRACTICE -> "${if (pl == 0) discs.count { !it.alive && it.type != STRIKER } else discs.count { it.alive && it.type != STRIKER }}"
        TRIAL -> if (pl == 0) "$tScore" else "%d:%02d".format(timeLeft.toInt() / 60, timeLeft.toInt() % 60)
        CHALLENGE -> if (pl == 0) "${left(BLACK)}" else "$shotsLeft"
        else -> "${score(pl)}"
    }

    private fun drawHud(c: Canvas) {
        val m = width * 0.045f; val gap = width * 0.03f
        val cw = (width - 2 * m - gap) / 2; val ch = 200f * sc; val top = oy - 360f * sc
        for (pl in 0..1) {
            val active = if (single) pl == 0 else turn == pl && !over
            val l = m + pl * (cw + gap)
            p.style = Paint.Style.FILL; p.color = if (active) Color.BLACK else Ui.CARD
            if (active) p.shader = LinearGradient(l, top, l + cw, top + ch, Ui.ACC1, Ui.ACC2, Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(l, top, l + cw, top + ch), 40f * sc, 40f * sc, p); p.shader = null
            p.textAlign = Paint.Align.LEFT
            p.color = if (active) Ui.ON_ACC else Ui.MUTED; p.textSize = 36f * sc
            c.drawText(cardTitle(pl), l + 44f * sc, top + 56f * sc, p)
            p.color = if (active) Ui.ON_ACC else Ui.TEXT; p.textSize = 110f * sc; p.isFakeBoldText = true
            c.drawText(cardValue(pl), l + 44f * sc, top + 164f * sc, p); p.isFakeBoldText = false
            if (single) continue
            val got = discs.count { !it.alive && it.type == pl + 1 }
            for (k in 0 until 9) {          // 9 coins each: filled = pocketed
                val cx = l + cw - 44f * sc - (2 - k % 3) * 34f * sc - 12f * sc; val cy = top + (96f + (k / 3) * 34f) * sc
                p.style = Paint.Style.FILL; p.color = if (k < got) (if (pl == 0) 0xFFFFF6DE else 0xFF2A2623).toInt() else 0x33000000
                c.drawCircle(cx, cy, 12f * sc, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2f * sc; p.color = if (active) Ui.ON_ACC else Ui.LINE; c.drawCircle(cx, cy, 12f * sc, p)
            }
        }
        p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.color = Ui.TEXT; p.textSize = 44f * sc
        c.drawText(msg, width / 2f, oy - 85f * sc, p)
        p.textSize = 28f * sc; p.color = Ui.MUTED
        val hint = when {
            mode == 2 && hypot(striker.x - aimX, striker.y - aimY) <= CANCEL_R -> "Release here = cancel  \u00b7  drag further back to aim"
            mode == 2 -> "Power ${(power(hypot(striker.x - aimX, striker.y - aimY)) * 100).toInt()}%  \u00b7  release to shoot, or drag back into the ring to cancel"
            shotMsg.isNotEmpty() -> shotMsg
            else -> "Slide the bar to move  \u00b7  drag back from the striker to aim"
        }
        c.drawText(hint, width / 2f, oy + B * sc + 235f * sc, p)
    }

    private val INK = 0xFF1B1410.toInt()
    private val RED = 0xFFC0332C.toInt()
    private fun line(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) = c.drawLine(x1, y1, x2, y2, p)

    private fun arrowHead(c: Canvas, x: Float, y: Float, dx: Float, dy: Float) {   // (dx,dy) unit direction the arrow points
        val l = 20f; val a = 0.45f
        for (sgn in floatArrayOf(-1f, 1f)) {
            val ca = cos(a * sgn); val sa = sin(a * sgn)
            line(c, x, y, x - l * (dx * ca - dy * sa), y - l * (dx * sa + dy * ca))
        }
    }

    /** One baseline (drawn for the top side, rotated for the others): thick outer line, thin inner line, red-ringed end circles. */
    private fun drawBaseline(c: Canvas) {
        p.style = Paint.Style.STROKE; p.color = INK; p.strokeWidth = 8f
        line(c, 185f, 102f, 815f, 102f)
        c.drawArc(RectF(157f, 102f, 213f, 158f), 90f, 180f, false, p)
        c.drawArc(RectF(787f, 102f, 843f, 158f), 270f, 180f, false, p)
        for (ex in floatArrayOf(185f, 815f)) {
            p.style = Paint.Style.FILL; p.color = INK; c.drawCircle(ex, 130f, 26f, p)
            p.color = RED; c.drawCircle(ex, 130f, 18f, p)
        }
    }

    /** Corner arrow (top-left, rotated for the others): double-headed diagonal, two curved arrows around it, small junction circle. */
    private fun drawCorner(c: Canvas) {
        p.style = Paint.Style.STROKE; p.color = INK; p.strokeWidth = 3f; p.strokeCap = Paint.Cap.ROUND
        line(c, 66f, 66f, 330f, 330f)
        val d = 0.7071f
        arrowHead(c, 330f, 330f, d, d); arrowHead(c, 66f, 66f, -d, -d)
        // circle centred on the diagonal, split by it: both arcs start on the centre side and run toward the pocket,
        // the long one (150 deg) ends at the diagonal, the short one (130 deg) stops before it; each ends in an arrowhead
        val cx = 278f; val cy = 278f; val r = 50f
        for ((start, sweep) in listOf(60f to 150f, 30f to -130f)) {
            c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), start, sweep, false, p)
            val e = Math.toRadians((start + sweep).toDouble()); val dir = if (sweep > 0) 1f else -1f
            arrowHead(c, cx + r * cos(e).toFloat(), cy + r * sin(e).toFloat(), -sin(e).toFloat() * dir, cos(e).toFloat() * dir)
        }
        p.style = Paint.Style.FILL; p.color = 0xFFF3E3C6.toInt(); c.drawCircle(158f, 158f, 11f, p)
        p.style = Paint.Style.STROKE; p.color = INK; c.drawCircle(158f, 158f, 11f, p)
        p.strokeCap = Paint.Cap.BUTT
    }

    /** Star point from the hub outwards; two-tone: [left] on one side of the axis, [right] on the other. */
    private fun spike(c: Canvas, ang: Float, len: Float, w: Float, left: Int, right: Int) {
        c.save(); c.rotate(ang, 500f, 500f)
        for ((side, col) in listOf(-1f to left, 1f to right)) {
            val path = android.graphics.Path().apply { moveTo(500f + len, 500f); lineTo(500f + 18f, 500f + side * w); lineTo(500f + 18f, 500f); close() }
            p.style = Paint.Style.FILL; p.color = col; c.drawPath(path, p)
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f; p.color = INK
        c.drawPath(android.graphics.Path().apply { moveTo(500f + len, 500f); lineTo(500f + 18f, 500f - w); lineTo(500f + 18f, 500f + w); close() }, p)
        c.restore()
    }

    /** Birch plywood grain: wavy, mostly vertical streaks (built once, reused every frame). */
    private val grain: List<Pair<android.graphics.Path, Int>> by lazy {
        val rnd = kotlin.random.Random(11)
        List(46) {
            val x0 = rnd.nextFloat() * B; val a1 = 6f + rnd.nextFloat() * 22f; val f1 = 0.004f + rnd.nextFloat() * 0.01f; val ph = rnd.nextFloat() * 6f
            val path = android.graphics.Path(); path.moveTo(x0, 0f)
            var y = 0f
            while (y <= B) { path.lineTo(x0 + a1 * sin(y * f1 + ph) + 5f * sin(y * 0.031f + ph * 2), y); y += 10f }
            path to (if (rnd.nextInt(3) == 0) 0x18A0703A else 0x0EB07A40)
        }
    }

    /** Pocket: a hole with a red net bag seen inside it. */
    private fun drawPocket(c: Canvas, x: Float, y: Float) {
        val r = POCKET_R
        val hole = android.graphics.Path().apply { addCircle(x, y, r, android.graphics.Path.Direction.CW) }
        c.save(); c.clipPath(hole)
        // net bag: bright red, deeper (darker) toward the middle where it sags
        p.style = Paint.Style.FILL; p.color = Color.BLACK      // opaque: paint alpha also scales shaders
        p.shader = RadialGradient(x + 3f, y + 3f, r, intArrayOf(0xFF6E0E13.toInt(), 0xFFA81E25.toInt(), 0xFFCF333A.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(x - r, y - r, x + r, y + r, p); p.shader = null
        // knotted mesh
        p.style = Paint.Style.STROKE; p.strokeWidth = 1f; p.color = 0x55FF9A9A
        var k = -2 * r
        while (k <= 2 * r) { line(c, x + k - r, y - r, x + k + r, y + r); line(c, x + k + r, y - r, x + k - r, y + r); k += 5f }
        // the board's lip shades the upper-left inside of the hole
        p.style = Paint.Style.FILL; p.color = Color.BLACK
        p.shader = RadialGradient(x + 7f, y + 7f, r * 1.15f, intArrayOf(0x00000000, 0x00000000, 0xB0000000.toInt()), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(x - r, y - r, x + r, y + r, p); p.shader = null
        c.restore()
        // cut edge
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = 0xFF2A0D0D.toInt(); c.drawCircle(x, y, r, p)
    }

    private fun drawBoard(c: Canvas) {
        // black lacquered frame
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, -45f, 0f, B + 45f, 0xFF262322.toInt(), 0xFF0A0908.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(-45f, -45f, B + 45f, B + 45f), 14f, 14f, p)
        // birch plywood
        p.shader = LinearGradient(0f, 0f, B, B, 0xFFF1DDBB.toInt(), 0xFFE2C79B.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, B, B, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        c.save(); c.clipRect(0f, 0f, B, B)
        for ((path, col) in grain) { p.color = col; p.strokeWidth = 2.5f; c.drawPath(path, p) }
        c.restore()
        p.strokeCap = Paint.Cap.BUTT
        p.strokeWidth = 6f; p.color = 0xFF000000.toInt(); c.drawRect(0f, 0f, B, B, p)
        p.strokeWidth = 3f; p.color = INK; c.drawRect(158f, 158f, B - 158f, B - 158f, p)   // thin inner square
        for (k in 0 until 4) { c.save(); c.rotate(90f * k, 500f, 500f); drawBaseline(c); drawCorner(c); c.restore() }
        // centre: thin double circle, eight-point two-tone star, red hub
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = INK
        c.drawCircle(500f, 500f, 126f, p); c.drawCircle(500f, 500f, 118f, p)
        for (k in 0 until 4) {
            spike(c, 45f + 90f * k, 108f, 15f, RED, INK)
            spike(c, 90f * k, 118f, 15f, INK, 0xFFF3E3C6.toInt())
        }
        p.style = Paint.Style.FILL; p.color = INK; c.drawCircle(500f, 500f, 26f, p); p.color = RED; c.drawCircle(500f, 500f, 19f, p)
        for (k in POCKETS) drawPocket(c, k[0], k[1])
    }

    private fun fillOf(t: Int) = when (t) { WHITE -> 0xFFFFF6DE; BLACK -> 0xFF2A2623; QUEEN -> 0xFFC23B3B; else -> SKINS[skin].first }.toInt()
    private fun edgeOf(t: Int) = when (t) { WHITE -> 0xFF7A5C34; BLACK -> 0xFF0D0B0A; QUEEN -> 0xFF7E1F1F; else -> SKINS[skin].second }.toInt()

    private fun drawDisc(c: Canvas, d: Disc) {
        p.style = Paint.Style.FILL; p.color = Color.BLACK      // opaque: paint alpha also scales the gradient
        val base = fillOf(d.type)
        p.shader = RadialGradient(d.x - d.r * 0.35f, d.y - d.r * 0.35f, d.r * 1.25f, mix(base, 0.22f), base, Shader.TileMode.CLAMP)
        c.drawCircle(d.x, d.y, d.r, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = edgeOf(d.type)
        c.drawCircle(d.x, d.y, d.r, p)
        p.strokeWidth = 2f
        if (d.type == STRIKER) p.color = 0x99FFFFFF.toInt() else p.color = (edgeOf(d.type) and 0x00FFFFFF) or 0x8C000000.toInt()
        c.drawCircle(d.x, d.y, d.r * (if (d.type == STRIKER) 0.55f else 0.62f), p)
    }

    /** Bar with a big knob for moving the striker; the knob is hidden while it can't be moved. */
    private fun drawSlider(c: Canvas) {
        p.style = Paint.Style.FILL; p.color = Ui.CARD
        c.drawRoundRect(RectF(140f, SLIDE_Y - 26f, 860f, SLIDE_Y + 26f), 26f, 26f, p)
        if (canPlay()) drawDisc(c, Disc(STRIKER, striker.x, SLIDE_Y, 44f, 1f))
    }

    private fun drawAim(c: Canvas) {
        val dx = striker.x - aimX; val dy = striker.y - aimY
        val d = hypot(dx, dy)
        val cancel = d <= CANCEL_R
        // cancel ring: always shown while aiming, red and filled while the finger is inside it
        p.style = Paint.Style.FILL; p.color = if (cancel) 0x55C0392B else 0x22C0392B; c.drawCircle(striker.x, striker.y, CANCEL_R, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = if (cancel) 0xFFC0392B.toInt() else 0x99C0392B.toInt()
        p.pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f); c.drawCircle(striker.x, striker.y, CANCEL_R, p); p.pathEffect = null
        p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.textSize = 30f; p.color = if (cancel) 0xFFC0392B.toInt() else 0xAA6B3E1E.toInt()
        val ty = if (striker.y > B / 2) striker.y - CANCEL_R - 16f else striker.y + CANCEL_R + 34f
        c.drawText(if (cancel) "CANCEL" else "\u2715 cancel zone", striker.x, ty, p)
        if (cancel) return
        p.style = Paint.Style.STROKE; p.strokeWidth = 5f
        p.color = Color.argb(120, 0, 0, 0); c.drawLine(striker.x, striker.y, aimX, aimY, p)
        p.color = Ui.ACC2; p.strokeCap = Paint.Cap.ROUND; p.pathEffect = DashPathEffect(floatArrayOf(2f, 20f), 0f)
        val len = 120f + 400f * power(d)
        c.drawLine(striker.x, striker.y, striker.x + dx / d * len, striker.y + dy / d * len, p)
        p.pathEffect = null; p.strokeCap = Paint.Cap.BUTT
    }
}
