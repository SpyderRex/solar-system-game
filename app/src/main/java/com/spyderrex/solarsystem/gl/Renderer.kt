package com.spyderrex.solarsystem.gl

import android.opengl.GLES30 as G
import com.spyderrex.solarsystem.sim.*
import java.io.InputStream
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.*

/** What to write on the picture, and where (0 to 1 across and down). */
class Tag(val text: String, val sub: String, val x: Float, val y: Float, val kind: Int, val body: Body?, val place: Place?, val weight: Float)
class Options { @Volatile var names = true; @Volatile var orbits = true; @Volatile var dots = true; @Volatile var figures = false; @Volatile var ship = true; @Volatile var clouds = true; @Volatile var places = true; @Volatile var satellites = true; @Volatile var map = 2048; @Volatile var starNames = false }

/** Draws the sky and everything in it, at its true size and distance, farthest first. */
class Renderer(val f: Flight, open: (String) -> InputStream, load: (String, Int) -> Pix?, private val bg: Executor, val opt: Options) {
    private val w = f.w; val maps = Maps(load, bg, opt.map); private val shapes = Shapes(open, bg)
    private lateinit var body: Prog; private lateinit var sunP: Prog; private lateinit var mesh: Prog; private lateinit var ring: Prog; private lateinit var dot: Prog; private lateinit var glow: Prog; private lateinit var line: Prog; private lateinit var skyP: Prog
    private val quad = Pile(2, Triple(0, 2, 0)); private val annulus = Pile(2, Triple(0, 2, 0)); private val D = arrayOf(Triple(0, 3, 0), Triple(1, 3, 3), Triple(2, 4, 6), Triple(3, 1, 10))
    private val stars = Pile(11, *D); private val points = Pile(11, *D); private val smalls = Pile(11, *D); private val satPile = Pile(11, *D); private val figs = Pile(4, Triple(0, 4, 0)); private val orbits = HashMap<Body, Pair<Pile, DoubleArray>>()
    private var frameT = 0.016
    private var W = 1; private var H = 1; private var time = 0.0; private val P = FloatArray(16); var fov = Math.toRadians(50.0); var zoom = 1.0; private var tanV = 1.0; private var asp = 1.0
    private var R = V3.X; private var U = V3.Z; private var B = V3.Y; private var eye = V3.O
    @Volatile var tags: List<Tag> = emptyList(); @Volatile var error: String? = null
    private val busySmall = AtomicBoolean(false); private var smallT = Double.NaN; private var freshSmall: Triple<FloatArray, Double, IntArray>? = null; private var nearT = 0.0
    private val busySat = AtomicBoolean(false); private var satT = Double.NaN; private var freshSat: Pair<FloatArray, Double>? = null
    /** For the map: where every small world is, and where you are. */
    @Volatile var cloud: FloatArray? = null; @Volatile var cloudT = 0.0; @Volatile var eyeAt = V3.O
    /** How many layers of fine ground to work out. Slower phones get fewer. */
    @Volatile var oct = 4f
    val post = java.util.concurrent.ConcurrentLinkedQueue<() -> Unit>()

    fun created() {
        body = Prog(Shaders.BODY_VS, Shaders.BODY_FS); sunP = Prog(Shaders.BODY_VS, Shaders.SUN_FS); mesh = Prog(Shaders.MESH_VS, Shaders.MESH_FS); ring = Prog(Shaders.RING_VS, Shaders.RING_FS); dot = Prog(Shaders.DOT_VS, Shaders.DOT_FS); glow = Prog(Shaders.GLOW_VS, Shaders.GLOW_FS); line = Prog(Shaders.LINE_VS, Shaders.LINE_FS); skyP = Prog(Shaders.BODY_VS, Shaders.SKY_FS)
        maps.reset(); shapes.reset(); for (p in listOf(quad, annulus, stars, points, smalls, satPile, figs, dustPile)) p.reset(); orbits.clear(); smallT = Double.NaN; satT = Double.NaN
        quad.set(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f), 4); val a = FloatArray(2 * 2 * 361); for (i in 0..360) { val t = (i * PI / 180).toFloat(); a[i * 4] = t; a[i * 4 + 1] = 0f; a[i * 4 + 2] = t; a[i * 4 + 3] = 1f }; annulus.set(a, 722)
        val s = w.sky; val b = FloatArray(s.n * 11); for (i in 0 until s.n) { val m = s.mag[i]; val br = 10f.pow(-.16f * m); val c = tint(s.ci[i]); b[i * 11] = s.dir[i * 3]; b[i * 11 + 1] = s.dir[i * 3 + 1]; b[i * 11 + 2] = s.dir[i * 3 + 2]; for (k in 0..2) b[i * 11 + 6 + k] = c[k]; b[i * 11 + 9] = min(1f, .13f + br * 1.6f); b[i * 11 + 10] = (1.75f + 3.9f * br).coerceAtMost(8f) }; stars.set(b, s.n)
        val fg = w.figures.flatMap { q -> (0 until q.seg.size / 3).flatMap { i -> listOf(q.seg[i * 3], q.seg[i * 3 + 1], q.seg[i * 3 + 2], 1f) } }.toFloatArray(); figs.set(fg, fg.size / 4)
    }
    private fun tint(ci: Float): FloatArray { val t = (ci + .3f).coerceIn(0f, 2.1f) / 2.1f; return if (t < .28f) floatArrayOf(.62f + t * 1.3f, .74f + t * .9f, 1f) else floatArrayOf(1f, .99f - (t - .28f) * .62f, 1f - (t - .28f) * 1.15f) }
    fun size(x: Int, y: Int) { W = x; H = max(1, y); G.glViewport(0, 0, W, H) }

    private fun view(v: V3) = V3(v dot R, v dot U, v dot B)
    private fun screen(v: V3): FloatArray? { val q = view(v); if (q.z >= -1e-12) return null; return floatArrayOf((.5 + .5 * q.x / (-q.z * tanV * asp)).toFloat(), (.5 - .5 * q.y / (-q.z * tanV)).toFloat()) }

    fun draw(dt: Double) {
        time += dt; frameT = dt; while (true) (post.poll() ?: break)()
        maps.most = opt.map; maps.frame(); shapes.frame()
        for (b in w.bodies) if (b.kind != Kind.MOON) w.pos(b); val at = f.abs
        for (b in w.bodies) if (b.kind == Kind.MOON) { val c = b.parent?.let { w.pos(it) }; if (c != null && ((c - at).len() < (if (b.parent!!.big > 20000) 9e7 else if (b.parent.big > 1000) 6e6 else 1e6) || b === f.target || b === f.focus)) w.pos(b) else b.stamp = -1 }
        f.step(dt); zoom += (f.zoom - zoom) * min(1.0, dt * 8); camera(); if (!eye.ok()) { f.start(); return }
        G.glClearColor(0f, 0f, 0f, 1f); G.glClear(G.GL_COLOR_BUFFER_BIT or G.GL_DEPTH_BUFFER_BIT); G.glDisable(G.GL_DEPTH_TEST); G.glDisable(G.GL_CULL_FACE); G.glEnable(G.GL_BLEND)
        for (b in w.bodies + f.extra) w.pos(b)
        sky(); lines(); val list = gather(); dots(); for (s in list) one(s); if (opt.ship) ship(); label(list)
        G.glBindVertexArray(0)
    }

    private fun camera() {
        eye = f.abs; eyeAt = eye; val lk = Quat.axis(f.camQ.rot(V3.Z), f.lookYaw); val q1 = lk * f.camQ; val q = Quat.axis(q1.rot(V3.Y), f.lookPitch) * q1; val fw = q.rot(V3.X); U = q.rot(V3.Z); R = -q.rot(V3.Y); B = -fw
        asp = W.toDouble() / H; tanV = tan(fov / 2) / zoom; java.util.Arrays.fill(P, 0f); P[0] = (1 / (tanV * asp)).toFloat(); P[5] = (1 / tanV).toFloat(); P[10] = -1f; P[11] = -1f; P[14] = 0f
    }
    private fun pv(k: Double = 1.0): FloatArray { val a = R; val b = U; val c = B; val px = P[0]; val py = P[5]; return floatArrayOf((a.x * px).toFloat(), (b.x * py).toFloat(), 0f, (-c.x).toFloat(), (a.y * px).toFloat(), (b.y * py).toFloat(), 0f, (-c.y).toFloat(), (a.z * px).toFloat(), (b.z * py).toFloat(), 0f, (-c.z).toFloat(), 0f, 0f, 0f, 0f) }
    private val dim: Float get() { val b = f.near; val c = w.pos(b) ?: return 1f; val r = (eye - c).len(); if (b.kind == Kind.STAR) return (r / b.big / 60).coerceIn(.12, 1.0).toFloat(); if (b.craft) return 1f; val lit = .5 + .5 * ((eye - c).unit() dot (-c).unit()); return (1 - (b.big / r).pow(1.3) * lit * 1.6).coerceIn(.16, 1.0).toFloat() }

    private fun full(p: Prog) { p.use(); p.m4("uP", P); p.f("uFull", 1f) }
    private fun tex(p: Prog, n: String, u: Int, id: Int) { G.glActiveTexture(G.GL_TEXTURE0 + u); G.glBindTexture(G.GL_TEXTURE_2D, id); p.i(n, u) }
    private fun sky() {
        val k = dim; full(skyP); val e = { v: V3 -> val c = cos(OB); val s = sin(OB); V3(v.x, c * v.y - s * v.z, s * v.y + c * v.z) }; val a = e(R); val b = e(U); val c = e(B); skyP.m3("uB", floatArrayOf(a.x.toFloat(), a.y.toFloat(), a.z.toFloat(), b.x.toFloat(), b.y.toFloat(), b.z.toFloat(), c.x.toFloat(), c.y.toFloat(), c.z.toFloat())); skyP.f("uBright", .85f * k); tex(skyP, "uT", 0, maps.or("milkyway.jpg")); G.glDisable(G.GL_BLEND); if (maps.has("milkyway.jpg")) quad.draw(G.GL_TRIANGLE_STRIP); G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_ONE, G.GL_ONE)
        if (opt.figures) { line.use(); line.m4("uPV", pv()); line.v("uOff", V3.O); line.f("uW", 0f); line.f4("uCol", .2f * k + .05f, .34f * k + .05f, .6f * k + .06f, .55f); figs.draw(G.GL_LINES) }
        dot.use(); dot.m4("uPV", pv()); dot.f("uMode", 0f); dot.v("uOff", V3.O); dot.f("uDt", 0f); dot.f("uPx", (H / 1080f * (1 + .25f * ln(zoom).toFloat())) * 1.45f); dot.f("uMax", 1f); dot.f("uNear", 0f); stars.draw(G.GL_POINTS) // the brighter the thing beside you, the fewer stars a camera sees
    }

    private fun lines() {
        if (!opt.orbits) return; line.use(); line.m4("uPV", pv()); val sys = system(); val top = f.near.let { if (it.parent === w.sun || it.parent == null) it else it.parent }
        for (b in w.bodies) { if (b.craft && b !== f.target) continue; if (b.orbit is Fixed) continue; val p = b.parent ?: continue; val pp = p.pos ?: continue; val x = b.pos ?: continue; val sunny = p === w.sun
            if (sunny && b.kind != Kind.PLANET && b.kind != Kind.DWARF && b !== f.target) continue; if (!sunny && (p !== sys || b.mean < 60 && b !== f.target && p.big > 1500)) continue; val d = (eye - x).len(); if (d < b.big * 40) continue
            val per = period(b); if (per <= 0 || per > 2e6) continue; val tk = if (sunny) per / 400 else per / 90
            val o = orbits.getOrPut(b) { Pile(4, Triple(0, 4, 0)) to doubleArrayOf(Double.NaN, 1.0) }; if (o.second[0].isNaN() || abs(w.t - o.second[0]) > tk) { val n = 320; val a = FloatArray((n + 1) * 4); val s = (x - pp).len(); val t0 = w.t; var ok = true; val e = if (b.small >= 0) w.small.e(b.small) else 0.0; val sma = if (e > .3) w.small.q(b.small) * AU / (1 - e) else 1.0; var tt = t0
                for (i in 0..n) { val t = if (e > .3) tt else t0 - per * i / n; val q = w.at(b, t); val c = if (sunny) V3.O else w.at(p, t); if (q == null || c == null) { ok = false; break }; tt -= per * q.len() / (sma * n) * (if (i < 30) (i * i + .2) / 900.0 else 1.0); val r = (q - c) * (1 / s); a[i * 4] = r.x.toFloat(); a[i * 4 + 1] = r.y.toFloat(); a[i * 4 + 2] = r.z.toFloat(); a[i * 4 + 3] = (1 - .88f * i / n) }; if (!ok) continue; o.first.set(a, n + 1); o.second[0] = t0; o.second[1] = s }
            val s = o.second[1]; line.v("uOff", (eye - pp) * (1 / s)); line.f("uW", 1f); val c = if (b === f.target) floatArrayOf(.95f, .75f, .35f) else if (b.kind == Kind.DWARF) floatArrayOf(.55f, .42f, .7f) else if (sunny) floatArrayOf(.35f, .55f, .85f) else floatArrayOf(.45f, .6f, .6f); val fd = if (sunny) { val k = (eye - pp).len() / s; (if (top === b) .5 else 1.0) * (if (k < .02) .25 else 1.0) } else if (b.mean < 60) .28 else .8; val q = if (f.nearRatio < 30) .45 else 1.0; line.f4("uCol", c[0], c[1], c[2], (fd * q * .55 * (if (b === f.target) 1.5 else 1.0)).toFloat()); o.first.draw(G.GL_LINE_STRIP) }
        if (orbits.size > 220) orbits.clear()
    }
    private fun system(): Body { val n = f.near; return if (n.parent == null || n.parent === w.sun) n else n.parent }
    fun period(b: Body): Double = Facts.per(w, b)

    private class See(val b: Body, val rel: V3, val d: Double, val px: Double)
    private fun gather(): List<See> {
        val out = ArrayList<See>(); val a = FloatArray(900 * 11); var n = 0; val k = H / (2 * tanV)
        for (b in w.bodies + f.extra + listOfNotNull(f.target?.takeIf { it !in w.byId.values && it !in f.extra })) {
            if (b.stamp < 0 && b !== f.target && b !== f.focus) continue; val p = w.pos(b) ?: continue; val rel = p - eye; val d = rel.len(); val px = b.big / d * k; val ringed = RINGS[b.id]
            if (px > (if (ringed != null) .6 else .9)) { out.add(See(b, rel, d, px)); if (px > 2.2) continue }
            if (b.kind == Kind.STAR || n >= 899) continue // a point of light: how bright would it look?
            val au = max(p.len() / AU, .01); val al = if (b.albedo > 0) b.albedo else if (b.craft) .4 else .1; val ph = .5 + .5 * ((-rel).unit() dot (-p).unit()); val m = -26.74 - 2.5 * log10(al * (b.big / d).pow(2) / (au * au) * max(ph, .02) * 1.2 + 1e-40); val always = b.kind == Kind.PLANET || b === f.target || b.craft && d < 5e5; if (m > 7.5 && !always) continue
            val br = ((7.5 - m) / 9.5).coerceIn(if (always) .3 else .1, 1.0); val sz = (1.6 + 5.2 * br) * (1 - ((px - .9) / 1.3).coerceIn(0.0, 1.0)); val c = COLORS[b.id] ?: if (b.craft) floatArrayOf(.8f, .95f, 1f) else floatArrayOf(.9f, .86f, .8f); val u = rel * (1 / d); val i = n * 11; a[i] = u.x.toFloat(); a[i + 1] = u.y.toFloat(); a[i + 2] = u.z.toFloat(); a[i + 6] = c[0]; a[i + 7] = c[1]; a[i + 8] = c[2]; a[i + 9] = br.toFloat(); a[i + 10] = sz.toFloat(); n++
        }
        points.set(a, n); out.sortByDescending { it.d }; return out
    }

    private fun dots() {
        // the thousands of small worlds
        freshSmall?.let { (a, t, near) -> freshSmall = null; smalls.set(a, a.size / 11); smallT = t; cloud = a; cloudT = t; f.extra.clear(); for (i in near) if (i !in w.smallNamed || w.smallNamed[i]!!.id.startsWith("s")) f.extra.add(w.wake(i)); val g = f.target; if (g != null && g.small >= 0 && g.id.startsWith("s") && g !in f.extra) f.extra.add(g); if (f.focus.id.startsWith("s") && f.focus !in f.extra) f.extra.add(f.focus) }
        nearT -= 1 / 60.0; val stale = smallT.isNaN() || abs(w.t - smallT) > 2.5 || nearT <= 0
        if (stale && busySmall.compareAndSet(false, true)) { nearT = 4.0; val t = w.t + f.rate / DAY * .4; val at = f.abs; bg.execute { try { val r = swarm(t, at); post.add { freshSmall = r } } finally { busySmall.set(false) } } }
        G.glBlendFunc(G.GL_ONE, G.GL_ONE); dot.use(); dot.m4("uPV", pv()); val s = H / 1080f
        if (opt.dots && !smallT.isNaN()) { dot.f("uMode", 1f); dot.v("uOff", eye * (1 / AU)); dot.f("uDt", w.t - smallT); dot.f("uPx", s); dot.f("uMax", 90f); dot.f("uNear", .05f); smalls.draw(G.GL_POINTS) }
        val e = w.pos(w.earth)!!; val de = (eye - e).len()
        if (opt.satellites && de < 9e5 && w.utc - w.sats.newest in -900.0..1200.0 && abs(f.rate) < 20000) {
            freshSat?.let { (a, t) -> freshSat = null; satPile.set(a, a.size / 11); satT = t }
            if ((satT.isNaN() || abs(w.t - satT) * DAY > 25) && busySat.compareAndSet(false, true)) { val t = w.t + f.rate / DAY * .15; bg.execute { try { val r = satellites(t); post.add { freshSat = r } } finally { busySat.set(false) } } }
            if (!satT.isNaN() && abs(w.t - satT) * DAY < 6000) { dot.f("uMode", 1f); dot.v("uOff", (eye - e) * 1e-3); dot.f("uDt", (w.t - satT) * DAY); dot.f("uPx", s); dot.f("uMax", 900f); dot.f("uNear", 3f); satPile.draw(G.GL_POINTS) }
        }
        dot.f("uMode", 0f); dot.v("uOff", V3.O); dot.f("uPx", s * 1.35f); points.draw(G.GL_POINTS)
    }
    private fun swarm(t: Double, at: V3): Triple<FloatArray, Double, IntArray> {
        val s = w.small; val a = FloatArray(s.n * 11); val near = ArrayList<Pair<Double, Int>>()
        for (i in 0 until s.n) { val p = s.at(i, t); val q = s.at(i, t + .5); val o = i * 11; a[o] = (p.x / AU).toFloat(); a[o + 1] = (p.y / AU).toFloat(); a[o + 2] = (p.z / AU).toFloat(); a[o + 3] = ((q.x - p.x) * 2 / AU).toFloat(); a[o + 4] = ((q.y - p.y) * 2 / AU).toFloat(); a[o + 5] = ((q.z - p.z) * 2 / AU).toFloat()
            val c = s.cls(i); val k = if (s.comet(i)) CD[4] else if (c in 4..7) CD[1] else if (c == 8) CD[2] else if (c in 9..10) CD[3] else CD[0]; a[o + 6] = k[0]; a[o + 7] = k[1]; a[o + 8] = k[2]; a[o + 9] = (.16 + .5 * ((11.5 - s.h(i)) / 9).coerceIn(0.0, 1.0)).toFloat(); a[o + 10] = (1.25 + 1.8 * ((11.5 - s.h(i)) / 9).coerceIn(0.0, 1.0)).toFloat(); val d = (p - at).len(); if (d < 2.5e6) near.add(d / max(.5, s.size(i)).pow(.4) to i) }
        return Triple(a, t, near.sortedBy { it.first }.take(8).map { it.second }.toIntArray())
    }
    private fun satellites(t: Double): Pair<FloatArray, Double> {
        val s = w.sats; val l = s.tle; val a = FloatArray(l.size * 11); for (i in l.indices) { val p = l[i].at(t - DT); val q = l[i].at(t - DT + 10 / DAY); val o = i * 11; if (!p.ok() || p.len() < 6300) { continue }; a[o] = (p.x * 1e-3).toFloat(); a[o + 1] = (p.y * 1e-3).toFloat(); a[o + 2] = (p.z * 1e-3).toFloat(); a[o + 3] = ((q.x - p.x) * 1e-4).toFloat(); a[o + 4] = ((q.y - p.y) * 1e-4).toFloat(); a[o + 5] = ((q.z - p.z) * 1e-4).toFloat(); val k = if (s.name[i].startsWith("STARLINK")) 0 else if (l[i].a > 30000) 2 else 1; a[o + 6] = if (k == 0) .55f else if (k == 1) .6f else 1f; a[o + 7] = if (k == 0) .75f else if (k == 1) 1f else .85f; a[o + 8] = if (k == 0) 1f else if (k == 1) .75f else .5f; a[o + 9] = .62f; a[o + 10] = 1.9f }
        return a to t
    }

    private fun occluders(b: Body, p: V3, m: M3, L: V3, pr: Prog) {
        val s = p.len(); val sa = 695700.0 / s; val out = FloatArray(16); var n = 0; val c = ArrayList<Body>(); b.parent?.let { if (it !== w.sun) { c.add(it); c.addAll(it.kids) } }; c.addAll(b.kids)
        if (b.parent != null || b.kids.isNotEmpty()) for (x in c.sortedByDescending { it.big }) { if (n >= 4) break; if (x === b || x.craft || x.stamp < 0 && x.parent !== w.sun || x.big < b.big * .01) continue; val q = (w.pos(x) ?: continue) - p; val al = q dot L; if (al <= 0) continue; if ((q - L * al).len() > x.big + b.big + al * sa) continue; val v = m.into(q) * (1 / b.big); out[n * 4] = v.x.toFloat(); out[n * 4 + 1] = v.y.toFloat(); out[n * 4 + 2] = v.z.toFloat(); out[n * 4 + 3] = (x.mean / b.big).toFloat(); n++ }
        pr.i("uNOcc", n); pr.v4("uOcc", out, n); pr.f("uSunA", sa); pr.v("uShTint", if (b.parent === w.earth) V3(.07, .018, .008) else V3.O)
    }
    private fun cover(p: Prog, rel: V3, d: Double, r: Double) { // the smallest square of the picture that holds this ball
        p.m4("uP", P); val s = (r / d).coerceAtMost(.999999); if (s > .55) { p.f("uFull", 1f); return }; p.f("uFull", 0f); val c = view(rel * (1 / d)); val t = s / sqrt(1 - s * s) * 1.01 + 2.0 / H * tanV; var x = (if (abs(c.y) < .9) V3.Y else V3.X) cross c; x = x.unit(); val y = c cross x; val a = FloatArray(9); val l = listOf(c, x * t, y * t); for (i in 0..2) { a[i * 3] = l[i].x.toFloat(); a[i * 3 + 1] = l[i].y.toFloat(); a[i * 3 + 2] = l[i].z.toFloat() }; p.v3("uQ", a, 3)
    }

    private fun one(s: See) {
        val b = s.b; val p = w.pos(b)!!; val m = w.frame(b); val L = if (b.kind == Kind.STAR) V3.X else (-p).unit(); val lb = m.into(L)
        if (b.kind == Kind.COMET || b.kind == Kind.STAR) fuzz(b, s)
        if (b.mesh != null || b.craft || b.tex == null && b.mean < 260) { solid(b, s, m, lb); return }
        val r = V3(1.0, b.radii[1] / b.big, b.radii[2] / b.big); val o = m.into(-s.rel) * (1 / b.big); val u = V3(o.x, o.y / r.y, o.z / r.z); fun q(v: V3): V3 { val t = m.into(v); return V3(t.x, t.y / r.y, t.z / r.z) }; val a = q(R); val e = q(U); val c = q(B); val mb = floatArrayOf(a.x.toFloat(), a.y.toFloat(), a.z.toFloat(), e.x.toFloat(), e.y.toFloat(), e.z.toFloat(), c.x.toFloat(), c.y.toFloat(), c.z.toFloat())
        G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA)
        if (b.kind == Kind.STAR) { sunP.use(); cover(sunP, s.rel, s.d, b.big * 4.5); sunP.m3("uB", mb); sunP.v("uO", u); tex(sunP, "uT", 0, maps.world("sun", s.px > 200)); sunP.f("uTime", time); quad.draw(G.GL_TRIANGLE_STRIP); return }
        val big = s.px > 130; val air = AIRS[b.id]; val air2 = if (!opt.clouds && (b.id == "venus" || b.id == "m606")) AIRS["mars"] else air; val bp = body; bp.use(); cover(bp, s.rel, s.d, b.big * (1 + (air2?.get(3) ?: 0f) * 7.0)); bp.m3("uB", mb); bp.v("uO", u); bp.v("uL", lb); bp.v("uR", r); occluders(b, p, m, L, bp)
        val veil = opt.clouds && (b.id == "venus" || b.id == "m606"); val tn = if (veil) (if (b.id == "venus") "venus_air" else "titan_air") else b.tex ?: "asteroid"; tex(bp, "uT", 0, maps.world(tn, big)); if (air2 != null) bp.f4("uAir", air2[0], air2[1], air2[2], air2[3]) else bp.f4("uAir", 0f, 0f, 0f, 0f)
        val gen = tn == "asteroid" || tn == "icy" || tn == "rocky" || b.id == "makemake"; bp.c("uTint", if (gen) floatArrayOf(b.color[0] * 1.3f, b.color[1] * 1.3f, b.color[2] * 1.3f) else floatArrayOf(1f, 1f, 1f)); val nm = !veil && tn in NORMALS && big; val ni = if (nm) maps.get("${tn}_n.jpg") else null; bp.f("uHasN", if (ni != null) 1f else 0f); if (ni != null) tex(bp, "uN", 1, ni)
        val gas = b.id in GAS || veil; bp.f("uStyle", if (b.id == "earth") 4f else if (gas) 3f else if (tn in ICY) 2f else 1f); bp.f("uTexel", if (maps.has("$tn.jpg") && big) (if (maps.most >= 4096) .0016 else .0031) else .0123); bp.f("uDetail", if (b.id == "earth") .9f else if (gas) 1f else .8f); bp.f("uOct", oct); bp.f("uLun", if (air == null) .55f else 0f); bp.f("uTime", time); bp.f("uBright", if (b.id == "earth") 1.25f else if (gas) 1.12f else 1.1f)
        bp.f("uCl", 0f); bp.f("uCx", 0f); if (b.id == "earth") { val cl = if (big) maps.get("earth_clouds.jpg") else null; if (cl != null && opt.clouds) { bp.f("uCl", 1f); tex(bp, "uC", 2, cl) }; tex(bp, "uE", 3, maps.or("earth_night.jpg")); tex(bp, "uS", 4, maps.or("earth_sea.jpg")); if (!maps.has("earth_night.jpg") || !maps.has("earth_sea.jpg")) bp.f("uStyle", 0f); bp.f("uCx", ((w.t * .02) % 1.0).toFloat() * 1f) }
        val rg = RINGS[b.id]; val rt = rg?.let { maps.or("${it.tex}_rings.png") }; if (rg != null && rt != null && maps.has("${rg.tex}_rings.png")) { bp.f("uRing", if (rg.gain > .5) 1f else 0f); bp.f2("uRr", rg.a / b.big, rg.z / b.big); tex(bp, "uRg", 5, rt) } else bp.f("uRing", 0f)
        quad.draw(G.GL_TRIANGLE_STRIP)
        if (rg != null && rt != null && maps.has("${rg.tex}_rings.png")) { ring.use(); val mm = mat(m, s.rel, b.big); ring.m4("uM", mm); ring.f2("uRr", rg.a / b.big, rg.z / b.big); ring.v("uO", o); ring.v("uL", lb); ring.v("uR", r); ring.i("uNOcc", 0); ring.f("uSunA", 0f); ring.v("uShTint", V3.O); ring.f("uGain", rg.gain); ring.f("uKm", b.big); ring.f("uSat", if (b.id == "saturn") 1f else .3f); tex(ring, "uT", 0, rt); G.glBlendFunc(G.GL_SRC_ALPHA, G.GL_ONE_MINUS_SRC_ALPHA); annulus.draw(G.GL_TRIANGLE_STRIP) }
    }
    /** From a body's own axes, in units of its radius, to the screen. */
    private fun mat(m: M3, rel: V3, k: Double, near: Double = 0.0, far: Double = 1.0): FloatArray {
        val a = view(m.x); val b = view(m.y); val c = view(m.z); val t = view(rel) * (1 / k); val px = P[0].toDouble(); val py = P[5].toDouble(); val A = if (near > 0) -(far + near) / (far - near) else 0.0; val Z = if (near > 0) -2 * far * near / (far - near) else 0.0
        fun col(v: V3, w: Double) = doubleArrayOf(px * v.x, py * v.y, A * v.z + Z * w, -v.z)
        val o = FloatArray(16); listOf(col(a, 0.0), col(b, 0.0), col(c, 0.0), col(t, 1.0)).forEachIndexed { i, q -> for (j in 0..3) o[i * 4 + j] = q[j].toFloat() }; return o
    }
    private fun solid(b: Body, s: See, m: M3, lb: V3) {
        val gen = b.mesh == null && !b.craft; val sh = shapes.get(if (gen) World.ROCKS[(b.id.hashCode() and 0x7fffffff) % World.ROCKS.size] else b.mesh ?: "sat") ?: return; val d = s.d / b.big; G.glEnable(G.GL_DEPTH_TEST); G.glDepthMask(true); G.glClear(G.GL_DEPTH_BUFFER_BIT); G.glDisable(G.GL_BLEND); mesh.use(); val n = max(d - 1.8, d * .004).coerceAtLeast(1e-5); mesh.m4("uM", mat(m, s.rel, b.big, n, d + 1.8)); mesh.v("uS", V3(1.0, 1.0, 1.0)); mesh.v("uL", lb); mesh.v("uEye", m.into(-s.rel) * (1 / b.big)); occluders(b, w.pos(b)!!, m, (-w.pos(b)!!).unit(), mesh)
        val t = b.tex?.takeIf { it != "asteroid" && it != "icy" && it != "rocky" }; mesh.f("uTex", if (t != null) 1f else 0f); if (t != null) tex(mesh, "uT", 0, maps.world(t, s.px > 100)); mesh.f("uRock", if (b.craft) 0f else 1f); mesh.f("uOct", oct + 1); mesh.f("uK", if (b.mean > 60) 5f else if (b.mean > 1) 3.5f else 2.6f); mesh.c("uTint", if (b.craft) floatArrayOf(1f, 1f, 1f) else b.color, if (b.craft) 1f else .66f); mesh.f("uAmb", if (b.craft) .11f else .004f); mesh.f("uShiny", .7f); mesh.v("uGlowC", if (b.craft && b.parent != null && b.parent !== w.sun) V3(.1, .13, .18) else V3.O); shapes.draw(sh); G.glDisable(G.GL_DEPTH_TEST); G.glEnable(G.GL_BLEND)
    }
    private fun fuzz(b: Body, s: See) { // the glow around the Sun and the heads and tails of comets
        G.glBlendFunc(G.GL_ONE, G.GL_ONE); glow.use(); glow.m4("uP", P); glow.f("uTime", time); val c = view(s.rel * (1 / s.d)); val x = ((if (abs(c.y) < .9) V3.Y else V3.X) cross c).unit(); val y = c cross x
        if (b.kind == Kind.STAR) { val a = b.big / s.d; val k = max(a * 7, tanV * .09 * (1 + .6 * exp(-s.d / AU)) + tanV * .05 * exp(-s.d / AU / 20)); glow.f("uKind", 0f); glow.v("uC", c); glow.v("uX", x * k); glow.v("uY", y * k); glow.f4("uCol", 1f, .86f, .62f, if (a > .05) .35f else .9f); quad.draw(G.GL_TRIANGLE_STRIP); if (a * H / tanV < 12) { glow.v("uX", x * (k * .16)); glow.v("uY", y * (k * .16)); glow.f4("uCol", 1f, .98f, .92f, 2f); quad.draw(G.GL_TRIANGLE_STRIP) }; return }
    }
    /** Comets wake up as they near the Sun: a head bigger than a planet, and tails blown straight away from it. */
    private fun comet(b: Body) {
        val p = b.pos ?: return; val au = p.len() / AU; val act = ((3.2 / au).pow(2.2) * .5).coerceIn(0.0, 2.5) * (b.big / 3).pow(.35).coerceIn(.35, 2.2); if (act < .05) return; val rel = p - eye; val d = rel.len(); val c = view(rel * (1 / d)); if (c.z > -.02 && d > 3e6) return; val head = 6e4 * act; val k = head / d; val x = ((if (abs(c.y) < .9) V3.Y else V3.X) cross c).unit(); val y = c cross x; G.glBlendFunc(G.GL_ONE, G.GL_ONE); glow.use(); glow.m4("uP", P); glow.f("uTime", time); val inside = (d / head).coerceIn(.0, 1.0); glow.f("uKind", 0f); glow.v("uC", c); glow.v("uX", x * k); glow.v("uY", y * k); glow.f4("uCol", .5f, .82f, .72f, (.42 * min(1.0, act) * (.4 + .6 * inside)).toFloat()); if (k < 60) quad.draw(G.GL_TRIANGLE_STRIP)
        val away = p.unit(); val v = w.speed(b); val back = (away - v.unit() * .28).unit(); for ((dir, len, wd, col) in listOf(Tail(away, 1.6e7 * act, .035, floatArrayOf(.35f, .6f, 1f, .3f)), Tail(back, 1.0e7 * act, .08, floatArrayOf(1f, .88f, .66f, .25f)))) { val a = view(rel); val u = view(dir) * (len / 2); var sd = (a + u) cross u; if (sd.len() < 1e-6) continue; sd = sd.unit() * (len * wd); val sc = 1 / max(d, len * .01); glow.f("uKind", 1f); glow.v("uC", (a + u) * sc); glow.v("uX", sd * sc); glow.v("uY", u * sc); glow.f4("uCol", col[0], col[1], col[2], (col[3] * min(1.0, act) * (.2 + .8 * (d / head).coerceIn(0.0, 1.0))).toFloat()); quad.draw(G.GL_TRIANGLE_STRIP) }
    }
    private data class Tail(val dir: V3, val len: Double, val wd: Double, val col: FloatArray)

    private var shipQ = Quat.I
    private val dust = Array(64) { DoubleArray(4) }; private val dustPile = Pile(4, Triple(0, 4, 0)); private val dustA = FloatArray(64 * 8); private val rnd = java.util.Random(5)
    /** Flecks that fly past, so that you can feel how fast you're going. */
    private fun streaks() {
        val fw = f.fwd; val v = 14 + 330 * f.thrust * f.thrust; val len = .25 + v * .035; val sd = f.side; val u = f.up
        for (i in dust.indices) { val d = dust[i]; if (d[3] <= 0) { val a = rnd.nextDouble() * 2 * PI; val r = 9 + rnd.nextDouble() * 48; val k = 40 + rnd.nextDouble() * 230; val p = fw * k + sd * (cos(a) * r) + u * (sin(a) * r); d[0] = p.x; d[1] = p.y; d[2] = p.z; d[3] = .3 + rnd.nextDouble() } else { val m = v * frameT; d[0] -= fw.x * m; d[1] -= fw.y * m; d[2] -= fw.z * m; if (d[0] * fw.x + d[1] * fw.y + d[2] * fw.z < -6) d[3] = 0.0 }
            val o = i * 8; val b = (d[3] * (.18 + f.thrust * .5)).toFloat(); dustA[o] = d[0].toFloat(); dustA[o + 1] = d[1].toFloat(); dustA[o + 2] = d[2].toFloat(); dustA[o + 3] = b; dustA[o + 4] = (d[0] + fw.x * len).toFloat(); dustA[o + 5] = (d[1] + fw.y * len).toFloat(); dustA[o + 6] = (d[2] + fw.z * len).toFloat(); dustA[o + 7] = b * .15f }
        dustPile.set(dustA, 128); G.glBlendFunc(G.GL_ONE, G.GL_ONE); line.use(); line.m4("uPV", pv()); line.v("uOff", V3.O); line.f("uW", 1f); line.f4("uCol", .75f, .86f, 1f, .8f); dustPile.draw(G.GL_LINES)
    }
    private fun ship() {
        for (b in w.bodies) if (b.kind == Kind.COMET) comet(b); for (b in f.extra) if (b.kind == Kind.COMET) comet(b)
        val sh = shapes.get("rocket") ?: return; val orb = f.mode == Mode.ORBIT; val bob = sin(time * .7) * .12
        val want = if (orb) Quat.look(-B * .30 + R * .92 + U * .12, U) else f.q; shipQ = if (orb) shipQ.to(want, .08) else if (f.mode == Mode.TRIP) shipQ.to(want, .2) else shipQ.to(want, .35); var q = shipQ; q = (Quat.axis(q.rot(V3.X), f.bank) * q).unit(); val dist = if (orb) 64.0 else 46.0; val at = -B * dist - U * (dist * tan(fov / 2) * (if (orb) .56 else .42) + bob) + R * (if (orb) dist * .0 else 0.0)
        if (!orb) streaks(); if (zoom > 1.6) return; val m = M3(q.rot(V3.X), q.rot(V3.Y), q.rot(V3.Z)); val L = (-eye).unit(); var lit = 1.0; for (b in listOf(f.near, system())) { if (b.kind == Kind.STAR) continue; val c = (w.pos(b) ?: continue) - eye; val a = c dot L; if (a > 0 && (c - L * a).len() < b.mean) lit = 0.0 }
        val near = f.near; val c = w.pos(near)!! - eye; val fill = ((near.big / c.len()).pow(2) * .8).coerceAtMost(.6) * (if (near.kind == Kind.STAR) 0.0 else max(0.0, (-c).unit() dot L) + .05); val S = 6.4
        val z0 = P[0]; val z5 = P[5]; P[0] *= (1 / zoom).toFloat(); P[5] *= (1 / zoom).toFloat()
        G.glEnable(G.GL_DEPTH_TEST); G.glClear(G.GL_DEPTH_BUFFER_BIT); G.glDisable(G.GL_BLEND); mesh.use(); mesh.m4("uM", mat(m, at, S, 2.0, 20.0)); mesh.v("uS", V3(1.0, 1.0, 1.0)); mesh.v("uL", m.into(L)); mesh.v("uEye", m.into(-at) * (1 / S)); mesh.i("uNOcc", 0); mesh.f("uTex", 0f); mesh.f("uRock", 0f); mesh.f("uOct", 0f); mesh.f("uK", 1f); mesh.f("uShiny", .9f); val cb = (if (lit > 0) 1.2f else .05f); mesh.c("uTint", floatArrayOf(cb, cb, cb)); mesh.f("uAmb", (.10 + fill * .5).toFloat() / max(cb, .2f)); mesh.v("uGlowC", V3.O); mesh.f("uSunA", 0f); mesh.v("uShTint", V3.O); shapes.draw(sh); G.glDisable(G.GL_DEPTH_TEST); G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_ONE, G.GL_ONE)
        val th = f.thrust + .12; glow.use(); glow.m4("uP", P); glow.f("uTime", time); for (sd in intArrayOf(-1, 1)) { val e = at + m.out(V3(-4.3, sd * .95, 0.0)); val b = m.x * -1.0; val len = .8 + 5.5 * th * (if (f.boost || f.mode == Mode.TRIP) 1.7 else 1.0); val a = view(e + b * (len / 2)); val u = view(b) * (len / 2); var x = a cross u; if (x.len() < 1e-4) continue; x = x.unit() * .62; glow.f("uKind", 2f); glow.v("uC", a); glow.v("uX", x); glow.v("uY", u); glow.f4("uCol", .55f, .85f, 1f, (.35 + .9 * th).toFloat()); quad.draw(G.GL_TRIANGLE_STRIP); val c0 = view(e); glow.f("uKind", 0f); glow.v("uC", c0); val g = .55 + .9 * th; glow.v("uX", V3.X * g); glow.v("uY", V3.Y * g); glow.f4("uCol", .6f, .9f, 1f, (.25 + .5 * th).toFloat()); quad.draw(G.GL_TRIANGLE_STRIP) }
        P[0] = z0; P[5] = z5
    }

    private fun label(l: List<See>) {
        val out = ArrayList<Tag>(); val block = l.filter { it.px > 14 }; fun hid(p: V3, me: Body?): Boolean { val d = p.len(); val u = p * (1 / d); for (s in block) { if (s.b === me || s.d > d) continue; val a = s.rel dot u; if (a > 0 && (s.rel - u * a).len() < s.b.mean * .98) return true }; return false }
        val sys = system(); val sysD = (eye - (w.pos(sys) ?: V3.O)).len()
        if (opt.names) for (b in w.bodies + f.extra + listOfNotNull(f.target?.takeIf { it !in w.byId.values && it !in f.extra })) {
            val p = if (b.stamp < 0 && b !== f.target) continue else b.pos ?: continue; val rel = p - eye; val d = rel.len(); val tgt = b === f.target
            val wt = when { tgt -> 100f; b.kind == Kind.STAR -> 90f; b.kind == Kind.PLANET -> 80f; b.kind == Kind.MOON -> { val q = b.parent!!; if (q !== sys && q !== f.near) continue; val o = (p - q.pos!!).len(); if (o / sysD < .02 && d > o * 3) continue; if (b.mean < 100 && d > max(b.big * 60000, 3e5)) continue; if (b.mean < 6 && d > 3e6) continue; 30f + ln(b.mean + 1).toFloat() * 4 }; b.kind == Kind.DWARF -> 50f; b.craft -> { if (d > (if (b.parent === w.sun) 3e7 else 2e5) && !(b.parent === w.sun && b.group != "Missions of the past" && eye.len() > 12 * AU && d < 9e9)) continue; 45f }; b.kind == Kind.COMET || b.kind == Kind.ASTEROID -> { if (d > (if (b.small >= 0 && b.id.startsWith("s")) 2.5e6 else 2.2e7)) continue; 35f }; else -> 10f }
            if (d < b.big * 2.2) continue; val s = screen(rel) ?: continue; if (s[0] !in -.02f..1.02f || s[1] !in -.02f..1.02f) continue; if (hid(rel, b)) continue; val r = (b.big / d * H / (2 * tanV) / H).toFloat(); if (r > .42f && !tgt) continue; out.add(Tag(b.name, far(d - b.mean), s[0], s[1] + min(r, .4f) * .0f - r.coerceAtMost(.38f), if (tgt) 1 else if (b.craft) 2 else 0, b, null, wt - (ln(d) * .2).toFloat())) }
        val n = f.near; if (opt.places && f.nearRatio < 5 && !n.craft) w.places[n.id]?.let { ps -> val c = w.pos(n)!! - eye; val m = w.frame(n); val r = V3(n.radii[0], n.radii[1], n.radii[2]); val alt = max(f.nearKm, 1.0); val cand = ArrayList<Tag>(); val veil = opt.clouds && (n.id == "venus" || n.id == "m606")
            for (q in ps) { val land = q.type == "landing"; if (veil) break; val sz = when { land -> 250.0; q.type == "land" || q.type == "ocean" -> 3000.0; q.type == "city" -> 220.0; q.size <= 0 -> n.mean * .05; else -> q.size }; if (sz < alt * .035) continue; val v = m.out(V3(q.dir.x * r.x, q.dir.y * r.y, q.dir.z * r.z)); val rel = c + v; if ((v.unit() dot (-rel).unit()) < .12) continue; val s = screen(rel) ?: continue; if (s[0] !in .01f..0.99f || s[1] !in .01f..0.97f) continue; val ang = sz / rel.len(); if (ang > 1.5 && q.type != "land" && q.type != "ocean") continue; cand.add(Tag(q.name, if (land) "landed here" else if (q.type in PLAIN) "" else q.type, s[0], s[1], if (land) 4 else 3, null, q, (if (land) 22f else 8f) + min(9.0, ang * 14).toFloat())) }
            cand.sortByDescending { it.weight }; out.addAll(cand.take(16)) }
        if (opt.figures) for (g in w.figures) { val s = screen(g.mid) ?: continue; if (s[0] in 0f..1f && s[1] in 0f..1f && !hid(g.mid * 1e14, null)) out.add(Tag(g.name, "", s[0], s[1], 5, null, null, 3f)) }
        if (opt.starNames) for (g in w.stars) { val s = screen(g.dir) ?: continue; if (s[0] in 0f..1f && s[1] in 0f..1f && !hid(g.dir * 1e14, null)) out.add(Tag(g.name, "${g.far} light-years", s[0], s[1], 6, null, null, 4f - g.mag.toFloat())) }
        out.sortByDescending { it.weight }; tags = out
    }

    class RingInfo(val tex: String, val a: Double, val z: Double, val gain: Float)
    companion object {
        fun far(km: Double) = Fmt.far(km)
        val PLAIN = setOf("land", "ocean", "city", "region", "storm")
        val NORMALS = setOf("moon", "mars", "mercury", "ceres", "dione", "tethys", "venus")
        val ICY = setOf("europa", "enceladus", "tethys", "dione", "rhea", "mimas", "icy", "triton", "pluto", "charon", "eris", "haumea", "titan", "iapetus", "ganymede", "venus", "io", "mars")
        val GAS = setOf("jupiter", "saturn", "uranus", "neptune")
        /** Color of the air, and how thick it looks as a part of the radius. */
        val AIRS = mapOf("earth" to floatArrayOf(.34f, .58f, 1f, .0042f), "venus" to floatArrayOf(1f, .9f, .68f, .004f), "mars" to floatArrayOf(.82f, .62f, .46f, .0045f), "jupiter" to floatArrayOf(.85f, .74f, .6f, .0022f), "saturn" to floatArrayOf(.95f, .85f, .62f, .0025f), "uranus" to floatArrayOf(.6f, .88f, .95f, .003f), "neptune" to floatArrayOf(.5f, .74f, 1f, .003f), "m606" to floatArrayOf(.9f, .62f, .32f, .022f), "pluto" to floatArrayOf(.25f, .4f, .7f, .009f))
        val COLORS = mapOf("mercury" to floatArrayOf(.85f, .8f, .74f), "venus" to floatArrayOf(1f, .95f, .8f), "earth" to floatArrayOf(.55f, .75f, 1f), "mars" to floatArrayOf(1f, .58f, .36f), "jupiter" to floatArrayOf(1f, .9f, .75f), "saturn" to floatArrayOf(1f, .9f, .62f), "uranus" to floatArrayOf(.65f, .95f, 1f), "neptune" to floatArrayOf(.5f, .7f, 1f), "pluto" to floatArrayOf(.95f, .82f, .68f))
        /** Main belt, near Earth, Trojans, beyond Neptune, comets. */
        val CD = arrayOf(floatArrayOf(.85f, .72f, .52f), floatArrayOf(1f, .42f, .3f), floatArrayOf(.55f, .85f, .45f), floatArrayOf(.5f, .6f, 1f), floatArrayOf(.45f, 1f, .95f))
        val RINGS = mapOf("saturn" to RingInfo("saturn", 74510.0, 140245.0, 1f), "uranus" to RingInfo("uranus", 41660.0, 51800.0, .5f), "neptune" to RingInfo("neptune", 40900.0, 62947.0, .35f), "jupiter" to RingInfo("jupiter", 92000.0, 130000.0, .1f), "haumea" to RingInfo("haumea", 2240.0, 2335.0, .5f), "chariklo" to RingInfo("chariklo", 385.0, 412.0, .5f), "quaoar" to RingInfo("quaoar", 2515.0, 4098.0, .5f))
    }
}
