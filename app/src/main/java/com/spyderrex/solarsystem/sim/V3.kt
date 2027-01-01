package com.spyderrex.solarsystem.sim

import kotlin.math.*

/** A place or a direction, in kilometers, with the Sun at the middle and the plane of Earth's orbit flat. */
class V3(@JvmField val x: Double, @JvmField val y: Double, @JvmField val z: Double) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = V3(x * k, y * k, z * k)
    operator fun unaryMinus() = V3(-x, -y, -z)
    infix fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun len() = sqrt(x * x + y * y + z * z)
    fun unit(): V3 { val l = len(); return if (l > 0) V3(x / l, y / l, z / l) else Z }
    fun ok() = x.isFinite() && y.isFinite() && z.isFinite()
    companion object { val O = V3(0.0, 0.0, 0.0); val X = V3(1.0, 0.0, 0.0); val Y = V3(0.0, 1.0, 0.0); val Z = V3(0.0, 0.0, 1.0) }
}

/** Three axes at right angles. For a turning world: x through longitude 0, z through the north pole. */
class M3(@JvmField val x: V3, @JvmField val y: V3, @JvmField val z: V3) {
    /** From the body's own frame out to the sky's. */
    fun out(v: V3) = x * v.x + y * v.y + z * v.z
    fun into(v: V3) = V3(v dot x, v dot y, v dot z)
    companion object { val I = M3(V3.X, V3.Y, V3.Z) }
}

/** Which way something faces. */
class Quat(val w: Double, val x: Double, val y: Double, val z: Double) {
    operator fun times(o: Quat) = Quat(w * o.w - x * o.x - y * o.y - z * o.z, w * o.x + x * o.w + y * o.z - z * o.y, w * o.y - x * o.z + y * o.w + z * o.x, w * o.z + x * o.y - y * o.x + z * o.w)
    fun unit(): Quat { val l = sqrt(w * w + x * x + y * y + z * z); return Quat(w / l, x / l, y / l, z / l) }
    fun rot(v: V3): V3 { val u = V3(x, y, z); val t = (u cross v) * 2.0; return v + t * w + (u cross t) }
    fun to(o: Quat, k: Double): Quat { val s = if (w * o.w + x * o.x + y * o.y + z * o.z < 0) -1.0 else 1.0; return Quat(w + (o.w * s - w) * k, x + (o.x * s - x) * k, y + (o.y * s - y) * k, z + (o.z * s - z) * k).unit() }
    companion object {
        val I = Quat(1.0, 0.0, 0.0, 0.0)
        fun axis(a: V3, r: Double): Quat { val s = sin(r / 2); return Quat(cos(r / 2), a.x * s, a.y * s, a.z * s) }
        /** Facing forward (x), with this way up (z). */
        fun look(f: V3, up: V3): Quat {
            val a = f.unit(); var l = up cross a; if (l.len() < 1e-6) l = (if (abs(a.z) < 0.9) V3.Z else V3.X) cross a; val b = l.unit(); val c = a cross b
            val m00 = a.x; val m01 = b.x; val m02 = c.x; val m10 = a.y; val m11 = b.y; val m12 = c.y; val m20 = a.z; val m21 = b.z; val m22 = c.z; val t = m00 + m11 + m22
            return (if (t > 0) { val s = sqrt(t + 1) * 2; Quat(s / 4, (m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s) }
            else if (m00 > m11 && m00 > m22) { val s = sqrt(1 + m00 - m11 - m22) * 2; Quat((m21 - m12) / s, s / 4, (m01 + m10) / s, (m02 + m20) / s) }
            else if (m11 > m22) { val s = sqrt(1 + m11 - m00 - m22) * 2; Quat((m02 - m20) / s, (m01 + m10) / s, s / 4, (m12 + m21) / s) }
            else { val s = sqrt(1 + m22 - m00 - m11) * 2; Quat((m10 - m01) / s, (m02 + m20) / s, (m12 + m21) / s, s / 4) }).unit()
        }
    }
}
