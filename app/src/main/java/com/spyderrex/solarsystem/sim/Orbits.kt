package com.spyderrex.solarsystem.sim

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

const val AU = 149597870.7
const val LIGHT = 299792.458
const val GM_SUN = 132712440041.93938
const val DAY = 86400.0
/** Days between the clock on the wall and the even time that orbits keep. */
const val DT = 69.184 / 86400.0
const val OB = 0.40909262920459006

internal fun InputStream.buf(): ByteBuffer { val b = use { it.readBytes() }; return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN) }
fun eq2ecl(v: V3): V3 { val c = cos(OB); val s = sin(OB); return V3(v.x, c * v.y + s * v.z, -s * v.y + c * v.z) }

/** Where something is on a path of any shape, this many seconds after its closest pass. q in km. */
fun kepler(q: Double, e: Double, inc: Double, node: Double, w: Double, mu: Double, since: Double): V3 {
    val al = (1 - e) / q; var t = since
    if (e < 1) { val p = 2 * PI / sqrt(mu * al * al * al); t -= p * Math.rint(t / p) }
    val X: Double; val Y: Double
    if (e < 0.98) { // the ordinary kind
        val a = 1 / al; val m = t * sqrt(mu * al * al * al); var E = if (e < 0.8) m + e * sin(m) else PI * (if (m < 0) -1 else 1); for (k in 0 until 30) { val d = (E - e * sin(E) - m) / (1 - e * cos(E)); E -= d; if (abs(d) < 1e-13) break }
        X = a * (cos(E) - e); Y = a * sqrt(1 - e * e) * sin(E)
    } else {
        val s = sqrt(mu) * abs(t); var lo = 0.0; var hi = s / q; var x = min(hi, Math.cbrt(6 * s)); var c = 0.5; var sn = 1.0 / 6
        for (k in 0 until 90) {
            val z = al * x * x
            if (z > 1e-5) { val r = sqrt(z); c = (1 - cos(r)) / z; sn = (r - sin(r)) / (z * r) } else if (z < -1e-5) { val r = sqrt(-z); if (r > 300) { hi = x; x = (lo + hi) / 2; continue }; c = (1 - cosh(r)) / z; sn = (sinh(r) - r) / (-z * r) } else { c = 0.5 - z / 24; sn = 1.0 / 6 - z / 120 }
            val f = e * x * x * x * sn + q * x - s; if (f > 0) hi = x else lo = x; val g = e * x * x * c + q; var n = x - f / g; if (n <= lo || n >= hi) n = (lo + hi) / 2; val d = abs(n - x); x = n; if (d < 1e-12 * (1 + x)) break
        }
        val z = al * x * x; if (z > 1e-5) { val r = sqrt(z); c = (1 - cos(r)) / z; sn = (r - sin(r)) / (z * r) } else if (z < -1e-5) { val r = sqrt(-z); c = (1 - cosh(r)) / z; sn = (sinh(r) - r) / (-z * r) } else { c = 0.5 - z / 24; sn = 1.0 / 6 - z / 120 }
        X = q - x * x * c; Y = (abs(t) - x * x * x * sn / sqrt(mu)) * sqrt(mu * (1 + e) / q) * (if (t < 0) -1 else 1)
    }
    val cw = cos(w); val sw = sin(w); val cn = cos(node); val sn = sin(node); val ci = cos(inc); val si = sin(inc)
    return V3(X * (cw * cn - sw * ci * sn) + Y * (-sw * cn - cw * ci * sn), X * (cw * sn + sw * ci * cn) + Y * (-sw * sn + cw * ci * cn), X * sw * si + Y * cw * si)
}

/** From a place and a speed to the path they belong to: q, e, i, node, w, seconds since closest pass. */
fun path(r: V3, v: V3, mu: Double): DoubleArray {
    val R = r.len(); val h = r cross v; val H = h.len(); val ev = (v cross h) * (1 / mu) - r * (1 / R); val e = ev.len(); val q = H * H / mu / (1 + e); val n = V3(-h.y, h.x, 0.0); val N = n.len()
    val i = acos((h.z / H).coerceIn(-1.0, 1.0)); val node = if (N > 1e-9 * H) atan2(n.y, n.x) else 0.0; val nu = if (N > 1e-9 * H) n * (1 / N) else V3.X; val m = (h * (1 / H)) cross nu
    val w = if (e > 1e-9) atan2(ev dot m, ev dot nu) else 0.0; val p = ev * (1 / max(e, 1e-12)); val k = (h * (1 / H)) cross p; val f = atan2(r dot k, r dot p)
    val t = if (abs(e - 1) < 1e-7) { val d = tan(f / 2); sqrt(2 * q * q * q / mu) * (d + d * d * d / 3) } else if (e < 1) { val E = 2 * atan2(sqrt(1 - e) * sin(f / 2), sqrt(1 + e) * cos(f / 2)); (E - e * sin(E)) / sqrt(mu * ((1 - e) / q).pow(3)) } else { val F = 2 * atanh((sqrt((e - 1) / (e + 1)) * tan(f / 2)).coerceIn(-0.999999999, 0.999999999)); (e * sinh(F) - F) / sqrt(mu * ((e - 1) / q).pow(3)) }
    return doubleArrayOf(q, e, i, node, w, t)
}

/** Exact places at even steps, joined by smooth curves that also match the speeds. */
class Track(val n: Int, val t0: Double, val step: Double, val p: DoubleArray, val v: FloatArray) {
    val t1 get() = t0 + step * (n - 1)
    fun at(d: Double): V3 {
        val x = ((d - t0) / step).coerceIn(0.0, n - 1.000001); val i = x.toInt(); val f = x - i; val h = step * DAY; val a = 1 + f * f * (2 * f - 3); val b = f * f * (3 - 2 * f); val c = f * (1 + f * (f - 2)) * h; val e = f * f * (f - 1) * h; val k = i * 3
        return V3(a * p[k] + b * p[k + 3] + c * v[k] + e * v[k + 3], a * p[k + 1] + b * p[k + 4] + c * v[k + 1] + e * v[k + 4], a * p[k + 2] + b * p[k + 5] + c * v[k + 2] + e * v[k + 5])
    }
}
fun loadPlanets(s: InputStream): Map<String, Track> {
    val b = s.buf(); val out = HashMap<String, Track>()
    while (b.remaining() > 28) { val nm = ByteArray(8); b.get(nm); val n = b.int; val t = b.double - 2451545.0; val st = b.double; val p = DoubleArray(n * 3) { b.double }; val v = FloatArray(n * 3) { b.float }; out[String(nm).trimEnd('\u0000')] = Track(n, t, st, p, v) }
    return out
}

/** Slowly changing orbits for every moon, a row each fifty days from 1990 to 2060. */
class MoonTable(s: InputStream) {
    val b: ByteBuffer = s.buf(); val n = b.getInt(0); val rows = b.getInt(4); val t0 = b.getDouble(8) - 2451545.0; val step = b.getDouble(16); private val sz = 24 + rows * 24
    // used from several threads at once, so nothing is shared
    fun a(i: Int) = b.getDouble(24 + i * sz)
    /** out: the direction of the mean place (for moons that keep one face to their planet) and the way the orbit's axis points. */
    fun at(i: Int, d: Double, out: Array<V3>? = null): V3 {
        val w = DoubleArray(6)
        val o = 24 + i * sz; val a0 = b.getDouble(o); val l0 = b.getDouble(o + 8); val rate = b.getDouble(o + 16); val x = ((d - t0) / step).coerceIn(0.0, rows - 1.000001); val k = x.toInt(); val f = x - k
        val c0 = -.5 * f + f * f - .5 * f * f * f; val c1 = 1 - 2.5 * f * f + 1.5 * f * f * f; val c2 = .5 * f + 2 * f * f - 1.5 * f * f * f; val c3 = -.5 * f * f + .5 * f * f * f; val r = o + 24
        fun g(j: Int, c: Int) = b.getFloat(r + (j.coerceIn(0, rows - 1)) * 24 + c * 4).toDouble()
        for (c in 0..5) w[c] = c0 * g(k - 1, c) + c1 * g(k, c) + c2 * g(k + 1, c) + c3 * g(k + 2, c)
        val a = w[0] * a0; val h = w[1]; val q = w[2]; val p = w[3]; val u = w[4]; val lam = l0 + rate * d + w[5]
        var F = lam; for (z in 0 until 20) { val dd = (F + h * cos(F) - q * sin(F) - lam) / (1 - h * sin(F) - q * cos(F)); F -= dd; if (abs(dd) < 1e-12) break }
        val be = 1 / (1 + sqrt(max(0.0, 1 - h * h - q * q))); val X = a * ((1 - h * h * be) * cos(F) + h * q * be * sin(F) - q); val Y = a * ((1 - q * q * be) * sin(F) + h * q * be * cos(F) - h); val s = 1 / (1 + p * p + u * u)
        val fx = (1 + p * p - u * u) * s; val fy = 2 * p * u * s; val fz = -2 * u * s; val gx = 2 * p * u * s; val gy = (1 - p * p + u * u) * s; val gz = 2 * p * s
        if (out != null) { val c = cos(lam); val n = sin(lam); out[0] = V3(c * fx + n * gx, c * fy + n * gy, c * fz + n * gz); out[1] = V3(2 * u * s, -2 * p * s, (1 - p * p - u * u) * s) }
        return V3(X * fx + Y * gx, X * fy + Y * gy, X * fz + Y * gz)
    }
}

/** Every spacecraft path JPL keeps, in one file. */
class CraftTable(s: InputStream) {
    private val b = s.buf()
    fun t(i: Int) = b.getDouble(i * 56) - 2451545.0
    fun p(i: Int) = V3(b.getDouble(i * 56 + 8), b.getDouble(i * 56 + 16), b.getDouble(i * 56 + 24))
    fun v(i: Int) = V3(b.getDouble(i * 56 + 32), b.getDouble(i * 56 + 40), b.getDouble(i * 56 + 48))
    fun at(s: Int, l: Int, d: Double): V3 {
        var a = s; var z = s + l - 1; while (z - a > 1) { val m = (a + z) ushr 1; if (t(m) <= d) a = m else z = m }
        val t0 = t(a); val h = (t(z) - t0) * DAY; val f = (d - t0) * DAY / h; return p(a) * (1 + f * f * (2 * f - 3)) + p(z) * (f * f * (3 - 2 * f)) + v(a) * (f * (1 + f * (f - 2)) * h) + v(z) * (f * f * (f - 1) * h)
    }
}

/** An Earth satellite's published orbit, carried forward with the pull of Earth's bulge and a little drag. Good to a few tens of km for a few days. */
class Tle(val ep: Double, val inc: Double, val raan: Double, val e: Double, val w: Double, val m: Double, val n: Double, val nd: Double) {
    val a: Double; private val dn: Double; private val dw: Double; private val dm: Double
    init {
        val n0 = n * 2 * PI / DAY; val mu = 398600.8; val re = 6378.135; val j2 = 1.082616e-3; val ci = cos(inc); val b2 = 1 - e * e; var aa = (mu / (n0 * n0)).pow(1.0 / 3); val k = 0.75 * j2 * re * re * (3 * ci * ci - 1) / b2.pow(1.5)
        var d = k / (aa * aa); aa *= 1 - d / 3 - d * d - 134.0 / 81 * d * d * d; d = k / (aa * aa); val nb = n0 / (1 + d); a = (mu / (nb * nb)).pow(1.0 / 3); val q = 1.5 * j2 * (re / (a * b2)).pow(2) * nb
        dn = -q * ci * DAY; dw = q * (2 - 2.5 * sin(inc) * sin(inc)) * DAY; dm = (nb + q * sqrt(b2) * (1 - 1.5 * sin(inc) * sin(inc))) * DAY
    }
    /** utc: days since noon, January 1, 2000, by the clock. */
    fun at(utc: Double): V3 {
        val t = utc - ep; val M = m + dm * t + 2 * PI * nd * t * t; val q = a * (1 - e); val v = eq2ecl(kepler(q, e, inc, raan + dn * t, w + dw * t, 398600.8, (M - 2 * PI * floor(M / (2 * PI))) / sqrt(398600.8 / (a * a * a))))
        val p = -2.438e-4 * utc / 365.25; val c = cos(p); val s = sin(p); return V3(v.x * c - v.y * s, v.x * s + v.y * c, v.z) // the sky's own slow turning since 2000
    }
}
