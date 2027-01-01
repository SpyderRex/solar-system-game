package com.spyderrex.solarsystem.sim

import kotlin.math.*

enum class Mode { FREE, ORBIT, TRIP }

/** The ship: where it is, where it's going, and how fast. Places are kept next to the nearest world, so nothing drifts. */
class Flight(val w: World) {
    var mode = Mode.ORBIT; var anchor = w.earth; var p = V3.O; var q = Quat.I
    var focus: Body = w.earth; var az = 0.0; var el = 0.0; var far = 3.0 // orbiting: around what, from which side, how many radii out
    private var farTo = 3.0; private var vAz = 0.0; private var vEl = 0.0
    var target: Body? = null
    var throttle = 0.0; var boost = false; var stickX = 0.0; var stickY = 0.0; var speed = 0.0; var bank = 0.0; var thrust = 0.0
    var lookYaw = 0.0; var lookPitch = 0.0; var looking = false
    /** Sim seconds that go by in each real one. */
    var rate = 1.0; var paused = false
    var near: Body = w.earth; var nearKm = 0.0; var nearRatio = 0.0
    val extra = ArrayList<Body>() // small things nearby, woken up
    var trip: Trip? = null; var onArrive: ((Trip) -> Unit)? = null
    class Trip(val to: Body, val from: Body?, val p0: V3, val q0: Quat, val off: V3, val dist: Double, val l0: Double, val l1: Double, val back: Double) { var s = 0.0; val k0 = ln(1 + dist / 2 / l0); val k1 = ln(1 + dist / 2 / l1); val t0 = max(1.6, .42 * k0); val t1 = max(1.6, .42 * k1); val total get() = t0 + t1; var bend = V3.O; var bl0 = 1.0; var bl1 = 1.0 }

    /** How far the picture is magnified, like a telescope. */ var zoom = 1.0
    val abs: V3 get() = (w.pos(anchor) ?: V3.O) + p
    val fwd get() = q.rot(V3.X); val up get() = q.rot(V3.Z); val left get() = q.rot(V3.Y)

    /** From the middle of a body to its surface, this way out. */
    fun surface(b: Body, d: V3): Double { val r = b.radii; if (r[0] == r[2]) return r[0]; val v = w.frame(b).into(d); return if (b.craft) b.big else 1 / sqrt((v.x / r[0]).pow(2) + (v.y / r[1]).pow(2) + (v.z / r[2]).pow(2)) }
    fun floor(b: Body): Double = when { b.kind == Kind.STAR -> b.big * .35; b.id in AIR -> b.big * .016; b.craft -> b.big * .5 + .004; b.mean < 200 -> b.mean * .08 + .01; else -> b.mean * .004 }
    fun viewFrom(b: Body) = when { b.id == "saturn" -> 6.2; b.kind == Kind.STAR -> 5.0; b.craft -> 3.4; else -> 3.3 }

    fun start() { put(w.earth) }
    /** Straight there, no trip. */
    fun put(b: Body) { zoom = 1.0; trip = null; val o = aim(b, null); mode = Mode.ORBIT; focus = b; setOff(b, o); anchor = b; p = o; near = b; q = face(b, o) }
    private fun setOff(b: Body, o: V3) { val u = o.unit(); az = atan2(u.y, u.x); el = asin(u.z.coerceIn(-1.0, 1.0)); far = o.len() / b.big; farTo = far; vAz = 0.0; vEl = 0.0 }
    /** A good place to look from: sunlight over one shoulder. */
    fun aim(b: Body, from: V3?): V3 {
        val at = w.pos(b) ?: return V3.X; val s = if (b.kind == Kind.STAR) ((from ?: V3(1.0, .3, .1)) - at).unit() else (-at).unit()
        if (b.kind == Kind.STAR) return s * (b.big * viewFrom(b))
        if (b.craft || b.small >= 0 && b.big < 20) w.bodies.filter { it.kind == Kind.PLANET || it.id == "moon" }.mapNotNull { c -> w.pos(c)?.let { c to (at - it).len() / c.big } }.minByOrNull { it.second }?.takeIf { it.second < 60 }?.let { (c, _) -> val o = (at - w.pos(c)!!).unit(); val x = (V3.Z cross o).unit(); return (o * .88 + s * .3 + x * .22 + V3.Z * .12).unit() * (b.big * viewFrom(b)) } // with the world it's visiting behind it
        val side = (V3.Z cross s).unit(); val sg = if (from != null && ((from - at) dot side) < 0) -1.0 else 1.0
        return (s * .74 + side * (.62 * sg) + V3.Z * .26).unit() * (b.big * viewFrom(b))
    }
    private fun face(b: Body, o: V3): Quat { // at the middle from far off; lifting toward the horizon as you come down close
        val d = o.len(); val u = o * (1 / d); val s = surface(b, u); val alt = d - s; val t = (1 - alt / (s * .45)).coerceIn(0.0, 1.0); val tilt = t * t * (3 - 2 * t) * (acos((s / d).coerceIn(-1.0, 1.0)).let { PI / 2 - it } - .05).coerceAtLeast(0.0) * .86
        val n = poleUp(u); val side = (u cross n).unit(); val f = Quat.axis(side, -tilt).rot(-u).let { if (it dot n < 0) Quat.axis(side, tilt).rot(-u) else it }; return Quat.look(f, if (tilt > .01) u + n * (1 - t) else n)
    }
    private fun poleUp(u: V3): V3 { val n = V3.Z - u * u.z; return if (n.len() < 1e-4) V3.Y else n.unit() }

    fun canGo(b: Body) = w.pos(b) != null
    fun go(b: Body) {
        zoom = 1.0
        val at = w.pos(b) ?: return; target = b; val from = abs; val o = aim(b, from); val e = at + o; val dist = (e - from).len(); if (dist < b.big * .02) { put(b); return }
        val t = Trip(b, near, p, q, o, dist, max((from - (w.pos(near) ?: from)).len() * .35, .02).coerceAtMost(dist), (o.len() * .35).coerceAtMost(dist), rate); val dir = (e - from) * (1 / dist)
        for (c in listOfNotNull(near, b.parent, w.sun, b)) { val cp = w.pos(c) ?: continue; val r = cp - from; val k = (r dot dir).coerceIn(0.0, dist); val miss = (r - dir * k).len(); if (c.big * 1.25 > miss && k > 0) { var out = dir * k - r; if (out.len() < c.big * .05) out = dir cross V3.Z; t.bend = out.unit() * (c.big * 1.9); t.bl0 = max(c.big * .7, if (k > dist * .5) dist * .2 else 0.0); t.bl1 = if (k > dist * .5) c.big * .7 else max(c.big, dist * .2); break } }
        anchor = near.takeIf { w.pos(it) != null } ?: w.sun; val t2 = Trip(b, anchor, from - w.pos(anchor)!!, q, o, dist, t.l0, t.l1, rate); t2.bend = t.bend; t2.bl0 = t.bl0; t2.bl1 = t.bl1; trip = t2; mode = Mode.TRIP; if (abs(rate) > 60) rate = 1.0; lookYaw = 0.0; lookPitch = 0.0
    }
    fun skip() { trip?.let { it.s = it.total } }
    fun free() { if (mode == Mode.TRIP) { trip = null }; mode = Mode.FREE; speed = 0.0; throttle = 0.0 }
    fun orbit(b: Body) { zoom = 1.0; val a = w.pos(b) ?: return; val o = abs - a; focus = b; mode = Mode.ORBIT; target = b; setOff(b, o); anchor = b; p = o; trip = null }

    fun drag(dx: Double, dy: Double) { when (mode) { // in parts of the screen's height
        Mode.ORBIT -> { val s = surface(focus, p.unit()); val k = ((p.len() - s) / s).coerceIn(.006, 1.0).pow(.7) * 2.6; vAz = -dx * k / max(.2, cos(el)) * 60; vEl = dy * k * 60; az -= dx * k / max(.2, cos(el)); el = (el + dy * k).coerceIn(-1.5, 1.5) }
        else -> { lookYaw -= dx * 2.6; lookPitch = (lookPitch - dy * 2.2).coerceIn(-1.4, 1.4); looking = true } } }
    fun letGo() { looking = false }
    fun pinch(k: Double) { if (mode != Mode.ORBIT) { zoom = (zoom * k).coerceIn(1.0, 60.0) } else { val s = surface(focus, p.unit()) / focus.big; val a = (farTo - s).coerceAtLeast(1e-9) / k; farTo = (s + a).coerceIn(s + floor(focus) / focus.big, max(if (focus.kind == Kind.COMET) 4e5 else 400.0, farTo)) } }

    fun step(dt: Double) {
        if (!paused) { val t = w.t + dt * rate / DAY; if (t < T0 || t > T1) rate = 1.0; w.set(t.coerceIn(T0, T1)) }
        if (w.pos(anchor) == null) { val a = w.sun; anchor = a; if (mode == Mode.ORBIT) { mode = Mode.FREE } } // it isn't there at this date
        when (mode) { Mode.ORBIT -> orbitStep(dt); Mode.TRIP -> tripStep(dt); Mode.FREE -> freeStep(dt) }
        if (!looking && mode != Mode.ORBIT) { val k = exp(-dt * 2.2); lookYaw = (lookYaw + PI).mod(2 * PI) - PI; lookYaw *= k; lookPitch *= k }
        nearest()
    }
    private fun orbitStep(dt: Double) {
        if (focus !== anchor) { anchor = focus }; az += vAz * dt; el = (el + vEl * dt).coerceIn(-1.5, 1.5); val k = exp(-dt * 3.5); vAz *= k; vEl *= k
        val u = V3(cos(el) * cos(az), cos(el) * sin(az), sin(el)); val s = surface(focus, u) / focus.big; val lo = s + floor(focus) / focus.big; farTo = max(farTo, lo); val a0 = max(far - s, 1e-9); val a1 = farTo - s; val a = a0 * (a1 / a0).pow(1 - exp(-dt * 6)); val was = p
        far = max(s + a, lo); p = u * (far * focus.big); q = q.to(face(focus, p), 1 - exp(-dt * 9)); speed = (p - was).len() / max(dt, 1e-4); thrust += ((abs(vAz) + abs(vEl)).coerceAtMost(1.0) - thrust) * min(1.0, dt * 4); bank += ((-vAz * .8).coerceIn(-.7, .7) - bank) * min(1.0, dt * 4)
    }
    private fun tripStep(dt: Double) {
        val t = trip ?: run { mode = Mode.FREE; return }; val at = w.pos(t.to) ?: run { free(); return }; t.s = min(t.s + dt, t.total); val s0 = w.pos(t.from!!)?.plus(t.p0) ?: abs; val e = at + t.off; val d = e - s0; val dist = d.len(); val dir = d * (1 / max(dist, 1e-9))
        fun ease(x: Double) = x * x * (3 - x) / 2
        val s = if (t.s < t.t0) min(dist, t.l0 * (exp(t.k0 * ease(t.s / t.t0)) - 1)) else max(0.0, dist - t.l1 * (exp(t.k1 * ease(1 - (t.s - t.t0) / t.t1)) - 1))
        var x = s0 + dir * s + t.bend * ((1 - exp(-s / t.bl0)) * (1 - exp(-(dist - s) / t.bl1))); for (b in listOfNotNull(t.from, t.to, t.to.parent, w.sun)) { val c = w.pos(b) ?: continue; val r = x - c; val m = surface(b, r.unit()) + floor(b); if (r.len() < m) x = c + r.unit() * m }
        val was = last ?: x; speed = (x - was).len() / max(dt, 1e-4); last = x; thrust += (1 - thrust) * min(1.0, dt * 3); bank *= exp(-dt * 2)
        val k = 1 - exp(-dt * 4.0); val rest = t.total - t.s; q = if (rest < 1.7) q.to(face(t.to, x - at), 1 - exp(-dt * 5)) else q.to(Quat.look(dir, (q.rot(V3.Z) + V3.Z * .5)), k); anchor = if (s > dist / 2) t.to else t.from; p = x - w.pos(anchor)!!
        if (t.s >= t.total) { trip = null; last = null; rate = t.back; mode = Mode.ORBIT; focus = t.to; target = t.to; anchor = t.to; p = t.off; setOff(t.to, t.off); speed = 0.0; onArrive?.invoke(t) }
    }
    private var last: V3? = null
    var top = 0.0
    private fun freeStep(dt: Double) {
        last = null; val x = abs; var d = 1e15
        for (b in w.bodies) { val c = b.pos ?: continue; if (b.stamp < 0) continue; if (b.craft && b !== target) continue; val r = (x - c).len(); if (r < b.big * 3000 || b === target || b.kind == Kind.PLANET) d = min(d, r - b.big * .97) }; for (b in extra) { val c = w.pos(b) ?: continue; val r = (x - c).len(); if (r < b.big * 3000) d = min(d, r - b.big * .97) }
        top = max(d, .004) * .75 * (if (boost) 2.2 else 1.0); val want = top * throttle.pow(2.2) * sign(throttle); speed += (want - speed) * (1 - exp(-dt * (if (abs(want) < abs(speed)) 5.0 else 2.2))); thrust += (abs(throttle).coerceAtMost(1.0) - thrust) * min(1.0, dt * 3)
        val yaw = -stickX * dt * 1.1; val pit = stickY * dt * .9; q = (Quat.axis(q.rot(V3.Z), yaw) * Quat.axis(q.rot(V3.Y), pit) * q).unit(); bank += (stickX * .7 - bank) * min(1.0, dt * 3.5)
        // ease the horizon back to level
        val u = near.let { b -> val c = w.pos(b); if (c != null && nearRatio < 3) (x - c).unit() else V3.Z }; val f = fwd; val want2 = u - f * (u dot f); if (want2.len() > .15 && abs(stickX) < .2) q = q.to(Quat.look(f, want2), 1 - exp(-dt * .8))
        var n = x + fwd * (speed * dt); for (b in listOf(near) + extra) { val c = w.pos(b) ?: continue; val r = n - c; val m = surface(b, r.unit()) + floor(b); if (r.len() < m) n = c + r.unit() * m }
        // belong to whichever neighborhood this is
        var best = w.sun; var br = 1e18; for (b in w.bodies) { val c = b.pos ?: continue; if (b.stamp < 0 || b.kind == Kind.STAR) continue; val k = w.reach(b); if (k < br && (n - c).len() < k) { best = b; br = k } }; for (b in extra) { val c = w.pos(b) ?: continue; val k = w.reach(b); if (k < br && (n - c).len() < k) { best = b; br = k } }
        anchor = best; p = n - (w.pos(best) ?: V3.O)
    }
    private fun nearest() {
        val x = abs; var b0 = w.sun; var s = 1e18; var km = 0.0; fun see(b: Body) { val c = b.pos ?: return; if (b.stamp < 0) return; val r = (x - c).len(); val k = r / b.big * (if (b.craft) 30.0 else 1.0); if (k < s) { s = k; b0 = b; km = r } }
        for (b in w.bodies) see(b); for (b in extra) see(b); if (mode == Mode.ORBIT) { b0 = focus; km = p.len() }; near = b0; nearRatio = km / b0.big; nearKm = km - surface(b0, (x - (w.pos(b0) ?: V3.O)).unit())
    }
    companion object { val AIR = setOf("venus", "earth", "mars", "jupiter", "saturn", "uranus", "neptune", "m606"); const val T0 = -14600.0; const val T1 = 36480.0 }
}
