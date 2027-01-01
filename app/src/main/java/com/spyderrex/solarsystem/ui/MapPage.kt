package com.spyderrex.solarsystem.ui

import android.graphics.Paint
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.spyderrex.solarsystem.sim.*
import kotlin.math.*

/** The whole system from above, at one true scale. Pinch from the edge of everything down to a single moon. */
@Composable internal fun BoxScope.MapPage(vm: GameVM) {
    val w = vm.w; var mid by remember { mutableStateOf(w.sun) }; var span by remember { mutableStateOf(3.2 * AU) }; var yaw by remember { mutableStateOf(0.4) }; var tilt by remember { mutableStateOf(0.9) }; var pick by remember { mutableStateOf<Body?>(null) }; var rocks by remember { mutableStateOf(true) }
    val tm = rememberTextMeasurer(200); var tick by remember { mutableStateOf(0L) }; LaunchedEffect(Unit) { while (true) withFrameNanos { tick = it } }; val spots = remember { ArrayList<Pair<Offset, Body>>() }; val ways = remember { HashMap<Body, Pair<Double, List<V3>>>() }
    val paint = remember { Paint().apply { strokeCap = Paint.Cap.ROUND; isAntiAlias = true } }; val buf = remember { Array(5) { FloatArray(0) } }
    Box(Modifier.fillMaxSize().background(Color(0xFF04060C)).pointerInput(Unit) { detectTransformGestures { _, p, z, _ -> span = (span / z).coerceIn(3e3, 900 * AU); yaw += p.x * .004; tilt = (tilt - p.y * .004).coerceIn(.05, PI / 2) } }.pointerInput(Unit) { detectTapGestures { p -> pick = spots.minByOrNull { (it.first - p).getDistance() }?.takeIf { (it.first - p).getDistance() < 40.dp.toPx() }?.second ?: pick } }) {
        Canvas(Modifier.fillMaxSize()) { tick; val t = vm.hud.t + DT; val d = density; val k = size.height / 2 / span; val cy = cos(yaw); val sy = sin(yaw); val st = sin(tilt); val c0 = w.at(mid, t) ?: V3.O; spots.clear()
            fun at(v: V3): Offset { val x = (v.x - c0.x); val y = (v.y - c0.y); val z = (v.z - c0.z); val a = x * cy - y * sy; val b = x * sy + y * cy; return Offset((size.width / 2 + a * k).toFloat().coerceIn(-1e6f, 1e6f), (size.height / 2 - (b * st + z * cos(tilt)) * k).toFloat().coerceIn(-1e6f, 1e6f)) }
            if (rocks && span > .3 * AU) { val a = vm.r.cloud; val dt = (t - vm.r.cloudT).toFloat(); if (a != null) { val n = a.size / 11; for (j in 0..4) if (buf[j].size < n * 2) buf[j] = FloatArray(n * 2); val cn = IntArray(5); val kk = (k * AU).toFloat(); val cx = (c0.x / AU).toFloat(); val cyy = (c0.y / AU).toFloat(); val cz = (c0.z / AU).toFloat(); val q1 = cy.toFloat(); val q2 = sy.toFloat(); val q3 = st.toFloat(); val q4 = cos(tilt).toFloat(); val W = size.width; val H = size.height
                for (i in 0 until n) { val o = i * 11; val x = a[o] + a[o + 3] * dt - cx; val y = a[o + 1] + a[o + 4] * dt - cyy; val z = a[o + 2] + a[o + 5] * dt - cz; val sx = W / 2 + (x * q1 - y * q2) * kk; val syy = H / 2 - ((x * q2 + y * q1) * q3 + z * q4) * kk; if (sx < 0 || sx > W || syy < 0 || syy > H) continue; val g = if (a[o + 8] > .94f) (if (a[o + 6] < .47f) 4 else 3) else if (a[o + 6] > .95f) 1 else if (a[o + 7] > .8f) 2 else 0; val b = buf[g]; b[cn[g]] = sx; b[cn[g] + 1] = syy; cn[g] += 2 }
                paint.strokeWidth = 1.5f * d * .7f; val cs = intArrayOf(0x66D9B884, 0x77FF6B4D.toInt(), 0x778CD973, 0x887F99FF.toInt(), 0x9973FFF2.toInt()); drawIntoCanvas { c -> for (g in 0..4) { paint.color = cs[g]; c.nativeCanvas.drawPoints(buf[g], 0, cn[g], paint) } } } }
            fun way(b: Body, c: Color) { val p = b.parent ?: return; val per = Facts.per(w, b); if (per <= 0 || per > 2e6) return; val o = ways[b]; val l = if (o == null || abs(o.first - t) > per / 40) { val s = (0..180).mapNotNull { i -> val q = t - per * i / 180; w.at(b, q)?.minus(if (p === w.sun) V3.O else w.at(p, q)!!) }; (t to s).also { ways[b] = it }.second } else o.second; val pp = w.at(p, t)!!; val path = Path(); var f = true; for (v in l) { val s = at(v + pp); if (f) path.moveTo(s.x, s.y) else path.lineTo(s.x, s.y); f = false }; drawPath(path, c, style = Stroke(1.1f * d)) }
            val taken = ArrayList<Rect>(); fun mark(b: Body, c: Color, r: Float, name: Boolean) { val p = w.at(b, t) ?: return; val s = at(p); if (s.x < 0 || s.y < 0 || s.x > size.width || s.y > size.height) return; val real = (b.big * k).toFloat(); drawCircle(c, max(r * d, real), s); spots.add(s to b); if (!name && b !== pick) return; val l = tm.measure(b.name, st(12, if (b === pick) Amber else Dim)); val o = Offset(s.x + max(r * d, real) + 4 * d, s.y - l.size.height / 2); val bx = Rect(o, Size(l.size)); if (b !== pick && taken.any { it.overlaps(bx) }) return; taken.add(bx); drawText(l, topLeft = o) }
            mark(w.sun, Color(0xFFFFE2A0), 5f, true); for (b in w.bodies) { if (b.parent == null || b.parent !== w.sun && b.parent !== mid && b.parent !== mid.parent) continue; val planet = b.kind == Kind.PLANET; val sunny = b.parent === w.sun; if (sunny) { if (planet) way(b, Color(0x553F7FBF)) else if (b.kind == Kind.DWARF && span > 20 * AU) way(b, Color(0x336F5FA0)) else if (b === pick) way(b, Color(0x99F2BC57)); val rgb = com.spyderrex.solarsystem.gl.Renderer.COLORS[b.id]; val col = if (rgb != null) Color(rgb[0], rgb[1], rgb[2]) else if (b.craft) Color(0xFF9FE8D0) else Color(0xFFCBB79A); if (planet || b === pick || b.kind == Kind.DWARF && span > 1.5 * AU || b.craft && (span < 4 * AU || span > 60 * AU) && b.group != "Missions of the past" || b.kind.ordinal in 4..5 && span < 6 * AU) mark(b, col, if (planet) 3.6f else 2f, planet || b === pick || b.craft && (span < 1.6 * AU || span > 60 * AU) || b.kind == Kind.DWARF || span < 1.6 * AU) }
                else { val q = b.parent!!; val a = (w.at(b, t) ?: continue).minus(w.at(q, t)!!).len() * k; if (a < 14 * d) continue; if (b.kind == Kind.MOON && (b.mean > 50 || b === pick || q.big < 1500)) way(b, Color(0x446FA8A0)); if (b === pick && b.craft) way(b, Color(0x66F2BC57)); mark(b, if (b.craft) Color(0xFF9FE8D0) else Color(0xFFDDE3EA), if (b.mean > 400) 3f else 1.8f, b.mean > 50 || b.craft || b === pick || span < 2e5) } }
            val me = at(vm.r.eyeAt); drawCircle(Amber, 7 * d, me, style = Stroke(1.6f * d)); drawLine(Amber, me + Offset(0f, -12 * d), me + Offset(0f, -7 * d), 1.6f * d); drawText(tm.measure("You", st(11, Amber)), topLeft = me + Offset(-10 * d, -28 * d))
        }
        Column(Modifier.align(Alignment.TopStart).padding(18.dp)) { T("Map", 24); T("Centered on ${mid.name}. Height of view: ${Fmt.far(span * 2)}", 13, Dim); Spacer(Modifier.height(10.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Inner planets") { mid = w.sun; span = 1.8 * AU }; Btn("All planets") { mid = w.sun; span = 34 * AU }; Btn("Earth") { mid = w.earth; span = 5e5 }; Btn("Everything") { mid = w.sun; span = 190 * AU } } }
        Row(Modifier.align(Alignment.TopEnd).padding(18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn(if (rocks) "Hide asteroids" else "Show asteroids") { rocks = !rocks }; Btn("Close", main = true) { vm.page = Page.NONE } }
        pick?.let { b -> Row(Modifier.align(Alignment.BottomCenter).padding(16.dp).glass().solid().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Column(Modifier.padding(horizontal = 8.dp).widthIn(max = 220.dp)) { T(b.name, 16, Amber, lines = 1); T(b.info["kind"] ?: "", 12, Dim, lines = 1) }; Btn("Center here") { mid = b; span = max(b.big * 6, (b.kids.filter { !it.craft && it.mean > 100 }.mapNotNull { m -> w.at(m, vm.hud.t)?.minus(w.at(b, vm.hud.t)!!)?.len() }.maxOrNull() ?: if (b.parent === w.sun) span else b.big * 60) * 1.25) }; Btn("About") { vm.profile(b) }; Btn("Fly there", main = true) { vm.go(b) } } }
    }
}
private fun Size(s: IntSize) = androidx.compose.ui.geometry.Size(s.width.toFloat(), s.height.toFloat())
