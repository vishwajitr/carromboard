package com.vishwajit.carrom

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/**
 * Camera looking at the table from the player's side. Board (x, y) maps to world (x, 0, y).
 * The GL renderer and the 2D overlay (aim line, touch) both build this from the same view size, so they agree.
 */
class Cam(val w: Int, val h: Int) {
    val view = FloatArray(16); val proj = FloatArray(16); val vp = FloatArray(16)
    val corners = FloatArray(8)     // screen px of board corners (0,0) (B,0) (B,B) (0,B)
    private val tmp = FloatArray(4)

    private fun set(tz: Float, dist: Float) {
        val el = Math.toRadians(EL.toDouble())
        Matrix.setLookAtM(view, 0, 500f, dist * sin(el).toFloat(), tz + dist * cos(el).toFloat(), 500f, 0f, tz, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
    }

    fun project(x: Float, y: Float, z: Float, out: FloatArray, o: Int) {
        Matrix.multiplyMV(tmp, 0, vp, 0, floatArrayOf(x, y, z, 1f), 0)
        out[o] = (tmp[0] / tmp[3] + 1f) / 2f * w; out[o + 1] = (1f - tmp[1] / tmp[3]) / 2f * h
    }

    private fun px(x: Float, z: Float): Float { val o = FloatArray(2); project(x, 0f, z, o, 0); return o[0] }
    private fun py(x: Float, z: Float): Float { val o = FloatArray(2); project(x, 0f, z, o, 0); return o[1] }

    init {
        Matrix.perspectiveM(proj, 0, FOV, w.toFloat() / h, 50f, 8000f)
        var tz = 520f; var dist = 1800f
        repeat(3) {
            var lo = 400f; var hi = 7000f                               // nearest distance where the whole table fits the width
            repeat(30) {
                dist = (lo + hi) / 2; set(tz, dist)
                val l = minOf(px(-70f, 1070f), px(-70f, -70f)); val r = maxOf(px(1070f, 1070f), px(1070f, -70f))
                if ((r - l) / w > 0.97f) lo = dist else hi = dist
            }
            dist = hi
            var a = -900f; var b = 1200f                                 // slide the look-at point so the table sits at 52% of the height
            repeat(30) {
                tz = (a + b) / 2; set(tz, dist)
                if ((py(500f, -70f) + py(500f, 1070f)) / 2 > h * 0.52f) a = tz else b = tz
            }
        }
        set(tz, dist)
        project(0f, 0f, 0f, corners, 0); project(B, 0f, 0f, corners, 2); project(B, 0f, B, corners, 4); project(0f, 0f, B, corners, 6)
    }

    companion object { const val FOV = 38f; const val EL = 58f }
}

class Table3DView(ctx: Context, game: CarromView) : GLSurfaceView(ctx) {
    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser { egl, display ->   // 4x anti-aliasing when the GPU offers it
            fun pick(samples: Int): EGLConfig? {
                val a = intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, 4,
                    EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL10.EGL_SAMPLES, samples, EGL10.EGL_NONE)
                val n = IntArray(1); val out = arrayOfNulls<EGLConfig>(1)
                return if (egl.eglChooseConfig(display, a, out, 1, n) && n[0] > 0) out[0] else null
            }
            pick(4) ?: pick(0)!!
        }
        setRenderer(Table3D(game, game.boardBitmap(), wood()))
    }

    /** Procedural wood grain: wavy streaks along the texture's u axis. */
    private fun wood(): Bitmap {
        val n = 512; val bm = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(bm)
        c.drawColor(0xFF6B3F22.toInt())
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE }
        val rnd = kotlin.random.Random(7)
        repeat(140) {
            val y0 = rnd.nextFloat() * n; val amp = 2f + rnd.nextFloat() * 6f; val f = 1 + rnd.nextInt(3)
            p.strokeWidth = 1f + rnd.nextFloat() * 3f
            p.color = if (rnd.nextBoolean()) 0x30200C04 else 0x26C98A55
            val path = android.graphics.Path(); path.moveTo(0f, y0)
            for (x in 0..n step 8) path.lineTo(x.toFloat(), y0 + amp * sin(x * f * 2 * Math.PI.toFloat() / n + y0))   // periodic in x so it tiles
            for (dy in intArrayOf(-n, 0, n)) { c.save(); c.translate(0f, dy.toFloat()); c.drawPath(path, p); c.restore() }
        }
        return bm
    }
}

private class Mesh(v: FloatArray) {     // interleaved: pos3 normal3 uv2
    val buf = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(v); position(0) }
    val count = v.size / 8
}

private open class MeshBuilder {
    val v = ArrayList<Float>()
    open fun vert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float = 0f, t: Float = 0f) { v.add(x); v.add(y); v.add(z); v.add(nx); v.add(ny); v.add(nz); v.add(u); v.add(t) }
    fun quad(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, n: FloatArray) {
        for (p in listOf(a, b, c, a, c, d)) vert(p[0], p[1], p[2], n[0], n[1], n[2], p.getOrElse(3) { 0f }, p.getOrElse(4) { 0f })
    }
    fun build() = Mesh(v.toFloatArray())
}

private fun cylinder(r: Float, h: Float, seg: Int = 36): Mesh {
    val m = MeshBuilder()
    for (i in 0 until seg) {
        val a0 = 2 * Math.PI * i / seg; val a1 = 2 * Math.PI * (i + 1) / seg
        val c0 = cos(a0).toFloat(); val s0 = sin(a0).toFloat(); val c1 = cos(a1).toFloat(); val s1 = sin(a1).toFloat()
        m.vert(r * c0, 0f, r * s0, c0, 0f, s0); m.vert(r * c1, 0f, r * s1, c1, 0f, s1); m.vert(r * c1, h, r * s1, c1, 0f, s1)
        m.vert(r * c0, 0f, r * s0, c0, 0f, s0); m.vert(r * c1, h, r * s1, c1, 0f, s1); m.vert(r * c0, h, r * s0, c0, 0f, s0)
        m.vert(0f, h, 0f, 0f, 1f, 0f); m.vert(r * c1, h, r * s1, 0f, 1f, 0f); m.vert(r * c0, h, r * s0, 0f, 1f, 0f)
    }
    return m.build()
}

private fun box(x0: Float, z0: Float, x1: Float, z1: Float, h: Float, y0: Float = 0f): Mesh {
    val alongX = x1 - x0 >= z1 - z0
    val m = object : MeshBuilder() {
        override fun vert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, t: Float) =
            super.vert(x, y + y0, z, nx, ny, nz, (if (alongX) x else z) / 500f, ((if (alongX) z else x) + y) / 500f)
    }
    m.quad(floatArrayOf(x0, h, z0), floatArrayOf(x0, h, z1), floatArrayOf(x1, h, z1), floatArrayOf(x1, h, z0), floatArrayOf(0f, 1f, 0f))
    m.quad(floatArrayOf(x0, 0f, z1), floatArrayOf(x1, 0f, z1), floatArrayOf(x1, h, z1), floatArrayOf(x0, h, z1), floatArrayOf(0f, 0f, 1f))
    m.quad(floatArrayOf(x1, 0f, z0), floatArrayOf(x0, 0f, z0), floatArrayOf(x0, h, z0), floatArrayOf(x1, h, z0), floatArrayOf(0f, 0f, -1f))
    m.quad(floatArrayOf(x0, 0f, z0), floatArrayOf(x0, 0f, z1), floatArrayOf(x0, h, z1), floatArrayOf(x0, h, z0), floatArrayOf(-1f, 0f, 0f))
    m.quad(floatArrayOf(x1, 0f, z1), floatArrayOf(x1, 0f, z0), floatArrayOf(x1, h, z0), floatArrayOf(x1, h, z1), floatArrayOf(1f, 0f, 0f))
    return m.build()
}

private class Table3D(private val game: CarromView, private val art: Bitmap, private val woodArt: Bitmap) : GLSurfaceView.Renderer {
    private var prog = 0; private var tex = 0; private var woodTex = 0; private lateinit var apron: Mesh
    private lateinit var coin: Mesh; private lateinit var coinTop: Mesh; private lateinit var strk: Mesh; private lateinit var strkTop: Mesh
    private lateinit var flatC: Mesh; private lateinit var flatS: Mesh; private lateinit var board: Mesh; private lateinit var frame: List<Mesh>
    private var cam: Cam? = null
    private val model = FloatArray(16); private val mvp = FloatArray(16)
    private val light = floatArrayOf(0.35f, -1f, 0.5f)

    private val VS = "attribute vec3 aPos;attribute vec3 aN;attribute vec2 aUv;uniform mat4 uVp;uniform mat4 uM;varying vec3 vN;varying vec2 vUv;varying vec3 vP;" +
        "void main(){vec4 w=uM*vec4(aPos,1.0);vP=w.xyz;vN=mat3(uM)*aN;vUv=aUv;gl_Position=uVp*w;}"
    private val FS = "precision mediump float;varying vec3 vN;varying vec2 vUv;varying vec3 vP;uniform sampler2D uTex;uniform vec4 uCol;uniform float uUseTex;uniform vec3 uL;uniform vec3 uEye;uniform float uSpec;" +
        "void main(){vec4 base=mix(uCol,texture2D(uTex,vUv)*uCol,uUseTex);float lamp=1.08-0.4*smoothstep(250.0,1000.0,distance(vP.xz,vec2(500.0,500.0)));vec3 n=normalize(vN);float d=max(dot(n,-normalize(uL)),0.0);" +
        "vec3 r=reflect(normalize(uL),n);float s=pow(max(dot(r,normalize(uEye-vP)),0.0),32.0)*uSpec;" +
        "gl_FragColor=vec4(base.rgb*(0.5+0.6*d)*lamp+vec3(s),base.a);}"

    private fun shader(type: Int, src: String) = glCreateShader(type).also { glShaderSource(it, src); glCompileShader(it) }

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) {
        prog = glCreateProgram().also { glAttachShader(it, shader(GL_VERTEX_SHADER, VS)); glAttachShader(it, shader(GL_FRAGMENT_SHADER, FS)); glLinkProgram(it) }
        val aniso = glGetString(GL_EXTENSIONS)?.contains("texture_filter_anisotropic") == true
        fun upload(bm: Bitmap, repeat: Boolean): Int {
            val t = IntArray(1); glGenTextures(1, t, 0); glBindTexture(GL_TEXTURE_2D, t[0])
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
            val wrap = if (repeat) GL_REPEAT else GL_CLAMP_TO_EDGE
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrap); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, wrap)
            if (aniso) glTexParameterf(GL_TEXTURE_2D, 0x84FE, 8f)       // sharper board at a grazing angle
            GLUtils.texImage2D(GL_TEXTURE_2D, 0, bm, 0); glGenerateMipmap(GL_TEXTURE_2D)
            return t[0]
        }
        tex = upload(art, false); woodTex = upload(woodArt, true)
        apron = box(-55f, -55f, B + 55f, B + 55f, 100f, -110f)   // top 10 below the board: no z-fighting
        coin = cylinder(18f, 9f); coinTop = cylinder(11.5f, 9.8f); strk = cylinder(24f, 11f); strkTop = cylinder(13.5f, 11.9f)
        flatC = cylinder(18f, 0.4f); flatS = cylinder(24f, 0.4f)
        val m = MeshBuilder()
        m.quad(floatArrayOf(0f, 0f, 0f, 0f, 0f), floatArrayOf(0f, 0f, B, 0f, 1f), floatArrayOf(B, 0f, B, 1f, 1f), floatArrayOf(B, 0f, 0f, 1f, 0f), floatArrayOf(0f, 1f, 0f))
        board = m.build()
        frame = listOf(box(-70f, -70f, B + 70f, 0f, 30f), box(-70f, B, B + 70f, B + 70f, 30f), box(-70f, 0f, 0f, B, 30f), box(B, 0f, B + 70f, B, 30f))
        glEnable(GL_DEPTH_TEST); glEnable(GL_BLEND); glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { glViewport(0, 0, w, h); cam = Cam(w, h) }

    private fun draw(m: Mesh, x: Float, y: Float, z: Float, col: Int, a: Float = 1f, spec: Float = 0f, texId: Int = 0) {
        val useTex = texId != 0
        if (useTex) glBindTexture(GL_TEXTURE_2D, texId)
        Matrix.setIdentityM(model, 0); Matrix.translateM(model, 0, x, y, z)
        glUniformMatrix4fv(glGetUniformLocation(prog, "uM"), 1, false, model, 0)
        glUniform4f(glGetUniformLocation(prog, "uCol"), (col shr 16 and 255) / 255f, (col shr 8 and 255) / 255f, (col and 255) / 255f, a)
        glUniform1f(glGetUniformLocation(prog, "uUseTex"), if (useTex) 1f else 0f); glUniform1f(glGetUniformLocation(prog, "uSpec"), spec)
        for ((n, sz) in listOf("aPos" to 3, "aN" to 3, "aUv" to 2)) {
            val loc = glGetAttribLocation(prog, n); m.buf.position(when (n) { "aPos" -> 0; "aN" -> 3; else -> 6 })
            glEnableVertexAttribArray(loc); glVertexAttribPointer(loc, sz, GL_FLOAT, false, 32, m.buf)
        }
        glDrawArrays(GL_TRIANGLES, 0, m.count)
    }

    override fun onDrawFrame(gl: GL10?) {
        val c = cam ?: return
        glClearColor(0.12f, 0.10f, 0.086f, 1f); glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        glUseProgram(prog)
        glUniformMatrix4fv(glGetUniformLocation(prog, "uVp"), 1, false, c.vp, 0)
        glUniform3f(glGetUniformLocation(prog, "uL"), light[0], light[1], light[2])
        val inv = FloatArray(16); Matrix.invertM(inv, 0, c.view, 0)
        glUniform3f(glGetUniformLocation(prog, "uEye"), inv[12], inv[13], inv[14])
        glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, tex); glUniform1i(glGetUniformLocation(prog, "uTex"), 0)
        draw(apron, 0f, 0f, 0f, 0xFF7A6050.toInt(), spec = 0.1f, texId = woodTex)
        for (f in frame) draw(f, 0f, 0f, 0f, 0xFFFFFFFF.toInt(), spec = 0.35f, texId = woodTex)
        draw(board, 0f, 0f, 0f, 0xFFFFFFFF.toInt(), spec = 0.12f, texId = tex)
        // snapshot once: physics runs on the UI thread, so shadow and coin passes must use the same positions
        val list = game.discs
        val snap = ArrayList<Triple<Int, Float, Float>>(list.size)
        for (i in 0 until list.size) { val d = list.getOrNull(i) ?: continue; if (d.alive) snap.add(Triple(d.type, d.x, d.y)) }
        glDepthMask(false)
        for ((t, x, y) in snap) draw(if (t == STRIKER) flatS else flatC, x + 5f, 0.6f, y + 8f, 0xFF000000.toInt(), 0.38f)
        glDepthMask(true)
        for ((t, x, y) in snap) {
            val fill = game.fillOf(t)
            draw(if (t == STRIKER) strk else coin, x, 0.5f, y, fill, spec = 0.55f)
            draw(if (t == STRIKER) strkTop else coinTop, x, 0.5f, y, game.mix(fill, if (t == BLACK) 0.12f else -0.1f), spec = 0.7f)
        }
    }
}
