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
        val d = Disc(WHITE, 45f, 45f, 17f, 1f).apply { vx = -300f; vy = -300f }
        val out = ArrayList<Disc>()
        step(listOf(d), 1f / 60f, out)
        assertFalse(d.alive); assertEquals(1, out.size)
    }

    @Test fun aiFindsShotOnOpeningLayout() {
        val s = Disc(STRIKER, 500f, 150f, 24f, 2.5f)
        val discs = ArrayList<Disc>()
        for (k in 0 until 6) discs.add(Disc(if (k % 2 == 0) WHITE else BLACK, 500f + 36f * Math.cos(k * Math.PI / 3).toFloat(), 500f + 36f * Math.sin(k * Math.PI / 3).toFloat(), 17f, 1f))
        val shot = aiShot(discs, BLACK, 150f, s)
        assertTrue(shot.vy > 0)
    }
}

class LevelTest {
    @Test fun everyLevelReturnsAShot() {
        val s = Disc(STRIKER, 500f, 150f, 24f, 2.5f)
        val discs = ArrayList<Disc>()
        for (k in 0 until 6) discs.add(Disc(if (k % 2 == 0) WHITE else BLACK, 500f + 38f * Math.cos(k * Math.PI / 3).toFloat(), 500f + 38f * Math.sin(k * Math.PI / 3).toFloat(), 18f, 1f))
        for (lv in 0..2) assertTrue(aiShot(discs, BLACK, 150f, s, level = lv).vy > 0)
    }
}
