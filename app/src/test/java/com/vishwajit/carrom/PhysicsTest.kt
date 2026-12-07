package com.vishwajit.carrom

import org.junit.Assert.*
import org.junit.Test

class PhysicsTest {
    @Test fun headOnCollisionTransfersMomentum() {
        val a = Disc(WHITE, 400f, 500f, 17f, 1f).apply { vx = 500f }
        val b = Disc(BLACK, 430f, 500f, 17f, 1f)
        val before = a.vx * a.m
        step(listOf(a, b), 1f / 240f, ArrayList())
        assertEquals(before, a.vx * a.m + b.vx * b.m, 5f) // friction removes ~0.5%
        assertTrue(b.vx > 0)
    }

    @Test fun discNearCornerIsPocketed() {
        val d = Disc(WHITE, 50f, 50f, COIN_R, 1f).apply { vx = -300f; vy = -300f }
        val out = ArrayList<Disc>()
        step(listOf(d), 1f / 60f, out)
        assertFalse(d.alive); assertEquals(1, out.size)
    }

    @Test fun aiFindsShotOnOpeningLayout() {
        val s = Disc(STRIKER, 500f, BASE_IN, STRIKER_R, 2.5f)
        val discs = ArrayList<Disc>()
        for (k in 0 until 6) discs.add(Disc(if (k % 2 == 0) WHITE else BLACK, 500f + 43f * Math.cos(k * Math.PI / 3).toFloat(), 500f + 43f * Math.sin(k * Math.PI / 3).toFloat(), COIN_R, 1f))
        for (lv in Level.values()) {
            val shot = aiShot(discs, BLACK, BASE_IN, s, lv)
            assertTrue(shot.vy > 0)
            assertTrue(shot.x in BASE_MIN..BASE_MAX)
        }
    }

    @Test fun coinOverPocketEdgeStaysOnBoard() {
        // a coin resting beside, not over, the pocket must not fall in
        val d = Disc(WHITE, POCKET_IN + POCKET_R + 5f, COIN_R, COIN_R, 1f)
        step(listOf(d), 1f / 60f, ArrayList())
        assertTrue(d.alive)
    }
}
