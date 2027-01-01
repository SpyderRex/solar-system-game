package com.spyderrex.solarsystem.gl

import android.opengl.GLES30 as G
import com.spyderrex.solarsystem.sim.*
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executor

class Prog(vs: String, fs: String) {
    val id: Int; private val loc = HashMap<String, Int>()
    init {
        fun sh(t: Int, s: String): Int { val i = G.glCreateShader(t); G.glShaderSource(i, s); G.glCompileShader(i); val ok = IntArray(1); G.glGetShaderiv(i, G.GL_COMPILE_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("shader: " + G.glGetShaderInfoLog(i)); return i }
        id = G.glCreateProgram(); G.glAttachShader(id, sh(G.GL_VERTEX_SHADER, vs)); G.glAttachShader(id, sh(G.GL_FRAGMENT_SHADER, fs)); G.glLinkProgram(id); val ok = IntArray(1); G.glGetProgramiv(id, G.GL_LINK_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("link: " + G.glGetProgramInfoLog(id))
    }
    fun use() = G.glUseProgram(id)
    private fun l(n: String) = loc.getOrPut(n) { G.glGetUniformLocation(id, n) }
    fun f(n: String, x: Float) = G.glUniform1f(l(n), x)
    fun f(n: String, x: Double) = G.glUniform1f(l(n), x.toFloat())
    fun i(n: String, x: Int) = G.glUniform1i(l(n), x)
    fun f2(n: String, x: Double, y: Double) = G.glUniform2f(l(n), x.toFloat(), y.toFloat())
    fun v(n: String, a: V3) = G.glUniform3f(l(n), a.x.toFloat(), a.y.toFloat(), a.z.toFloat())
    fun c(n: String, a: FloatArray, k: Float = 1f) = G.glUniform3f(l(n), a[0] * k, a[1] * k, a[2] * k)
    fun f4(n: String, a: Float, b: Float, c: Float, d: Float) = G.glUniform4f(l(n), a, b, c, d)
    fun v4(n: String, a: FloatArray, c: Int) { if (c > 0) G.glUniform4fv(l(n), c, a, 0) }
    fun v3(n: String, a: FloatArray, c: Int) = G.glUniform3fv(l(n), c, a, 0)
    fun m3(n: String, a: FloatArray) = G.glUniformMatrix3fv(l(n), 1, false, a, 0)
    fun m4(n: String, a: FloatArray) = G.glUniformMatrix4fv(l(n), 1, false, a, 0)
}

/** A picture, ready to hand to the screen: four bytes a dot, top row first. */
class Pix(val w: Int, val h: Int, val data: ByteBuffer)

/** Maps come in as they're needed, in the background, small ones first; the big ones you're finished with are let go. */
class Maps(private val load: (String, Int) -> Pix?, private val bg: Executor, var most: Int) {
    private class T(var id: Int, var bytes: Long, var used: Long)
    private val got = HashMap<String, T>(); private val asked = HashSet<String>(); private val ready = ConcurrentLinkedQueue<Pair<String, Pix?>>(); private var tick = 0L; private var blank = 0
    fun reset() { got.clear(); asked.clear(); ready.clear(); blank = make(Pix(1, 1, ByteBuffer.allocateDirect(4).put(byteArrayOf(120, 115, 110, -1)).apply { position(0) }), false) }
    fun frame() { tick++; var n = 0; while (n < 2) { val (k, p) = ready.poll() ?: break; if (p != null) { got[k] = T(make(p, !k.contains("rings")), p.w * p.h * 16L / 3, tick); n++ } }
        var sum = got.values.sumOf { it.bytes }; while (sum > LIMIT) { val o = got.entries.filter { it.value.used < tick - 200 && !it.key.startsWith("s/") }.minByOrNull { it.value.used } ?: break; G.glDeleteTextures(1, intArrayOf(o.value.id), 0); sum -= o.value.bytes; got.remove(o.key); asked.remove(o.key) } }
    fun get(k: String): Int? { val t = got[k]; if (t != null) { t.used = tick; return t.id }; if (asked.add(k)) bg.execute { val p = try { load(k, most) } catch (e: Throwable) { null }; ready.add(k to p) }; return null }
    fun has(k: String) = got[k] != null
    /** The best there is right now. */
    fun world(n: String, big: Boolean): Int { val s = get("s/$n.jpg"); return (if (big) get("$n.jpg") else got["$n.jpg"]?.also { it.used = tick }?.id) ?: s ?: blank }
    fun or(k: String) = get(k) ?: blank
    private fun make(p: Pix, mips: Boolean): Int {
        val a = IntArray(1); G.glGenTextures(1, a, 0); G.glBindTexture(G.GL_TEXTURE_2D, a[0]); G.glTexImage2D(G.GL_TEXTURE_2D, 0, G.GL_RGBA8, p.w, p.h, 0, G.GL_RGBA, G.GL_UNSIGNED_BYTE, p.data); G.glGenerateMipmap(G.GL_TEXTURE_2D)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MIN_FILTER, G.GL_LINEAR_MIPMAP_LINEAR); G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MAG_FILTER, G.GL_LINEAR); G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_S, if (mips) G.GL_REPEAT else G.GL_CLAMP_TO_EDGE); G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_T, G.GL_CLAMP_TO_EDGE); if (mips && p.w >= 1024) G.glTexParameterf(G.GL_TEXTURE_2D, 0x84FE, 4f); G.glGetError(); return a[0]
    }
    companion object { var LIMIT = 260_000_000L }
}

class Shape(val vao: Int, val n: Int, val big: Boolean)
class Shapes(private val open: (String) -> InputStream, private val bg: Executor) {
    private val got = HashMap<String, Shape>(); private val asked = HashSet<String>(); private val ready = ConcurrentLinkedQueue<Pair<String, ByteBuffer>>()
    fun reset() { got.clear(); asked.clear(); ready.clear() }
    fun get(k: String): Shape? { val s = got[k]; if (s != null) return s; if (asked.add(k)) bg.execute { try { val b = open("mesh/$k.msh").use { it.readBytes() }; ready.add(k to ByteBuffer.allocateDirect(b.size).order(ByteOrder.nativeOrder()).put(b).apply { position(0) }) } catch (e: java.io.IOException) { } }; return null }
    fun frame() { while (true) { val (k, b) = ready.poll() ?: break; got[k] = make(b) } }
    private fun make(b: ByteBuffer): Shape {
        val nv = b.getInt(4); val ni = b.getInt(8); val big = b.getInt(12) == 1; val a = IntArray(1); G.glGenVertexArrays(1, a, 0); G.glBindVertexArray(a[0]); val v = IntArray(2); G.glGenBuffers(2, v, 0)
        b.position(20); G.glBindBuffer(G.GL_ARRAY_BUFFER, v[0]); G.glBufferData(G.GL_ARRAY_BUFFER, nv * 16, b, G.GL_STATIC_DRAW); b.position(20 + nv * 16); G.glBindBuffer(G.GL_ELEMENT_ARRAY_BUFFER, v[1]); G.glBufferData(G.GL_ELEMENT_ARRAY_BUFFER, ni * (if (big) 4 else 2), b, G.GL_STATIC_DRAW)
        G.glEnableVertexAttribArray(0); G.glVertexAttribPointer(0, 3, G.GL_SHORT, true, 16, 0); G.glEnableVertexAttribArray(1); G.glVertexAttribPointer(1, 3, G.GL_BYTE, true, 16, 8); G.glEnableVertexAttribArray(2); G.glVertexAttribPointer(2, 4, G.GL_UNSIGNED_BYTE, true, 16, 12); G.glBindVertexArray(0); return Shape(a[0], ni, big)
    }
    fun draw(s: Shape) { G.glBindVertexArray(s.vao); G.glDrawElements(G.GL_TRIANGLES, s.n, if (s.big) G.GL_UNSIGNED_INT else G.GL_UNSIGNED_SHORT, 0) }
}

/** A pile of numbers the screen can draw from: points or lines. */
class Pile(private val stride: Int, private vararg val parts: Triple<Int, Int, Int>) { // place, how many, offset (in floats)
    private var vao = 0; private var vbo = 0; var n = 0; private var buf: FloatBuffer? = null
    fun reset() { vao = 0; n = 0 }
    fun set(a: FloatArray, count: Int) {
        if (vao == 0) { val x = IntArray(1); G.glGenVertexArrays(1, x, 0); vao = x[0]; G.glGenBuffers(1, x, 0); vbo = x[0]; G.glBindVertexArray(vao); G.glBindBuffer(G.GL_ARRAY_BUFFER, vbo); for ((l, c, o) in parts) { G.glEnableVertexAttribArray(l); G.glVertexAttribPointer(l, c, G.GL_FLOAT, false, stride * 4, o * 4) }; G.glBindVertexArray(0) }
        val need = count * stride; var b = buf; if (b == null || b.capacity() < need) { b = ByteBuffer.allocateDirect(need * 4 + 64).order(ByteOrder.nativeOrder()).asFloatBuffer(); buf = b }; b!!.position(0); b.put(a, 0, need); b.position(0); G.glBindBuffer(G.GL_ARRAY_BUFFER, vbo); G.glBufferData(G.GL_ARRAY_BUFFER, need * 4, b, G.GL_DYNAMIC_DRAW); n = count
    }
    fun draw(mode: Int) { if (n > 0) { G.glBindVertexArray(vao); G.glDrawArrays(mode, 0, n) } }
}
