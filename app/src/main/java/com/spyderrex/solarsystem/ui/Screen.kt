package com.spyderrex.solarsystem.ui

import android.content.Context
import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import com.spyderrex.solarsystem.gl.Tag
import com.spyderrex.solarsystem.sim.*
import kotlin.math.*

internal val Ink = Color(0xFFEAF0F6); internal val Dim = Color(0xFF9FB0C2); internal val Faint = Color(0xFF6C7D90); internal val Amber = Color(0xFFF2BC57); internal val Ice = Color(0xFFA9D6F5); internal val Glass = Color(0xD90A0F1A); internal val Line = Color(0x33A9C4DC); internal val Lift = Color(0x1FA9C4DC)
internal fun st(s: Int, c: Color = Ink, w: FontWeight = FontWeight.Normal, lh: Float = 1.35f) = TextStyle(color = c, fontSize = s.sp, fontWeight = w, lineHeight = (s * lh).sp)
@Composable internal fun T(s: String, size: Int = 14, c: Color = Ink, w: FontWeight = FontWeight.Normal, m: Modifier = Modifier, lines: Int = Int.MAX_VALUE, align: TextAlign = TextAlign.Start) = BasicText(s, m, st(size, c, w).copy(textAlign = align), maxLines = lines, overflow = TextOverflow.Ellipsis)
@Composable internal fun Btn(s: String, m: Modifier = Modifier, main: Boolean = false, on: Boolean = true, go: () -> Unit) = Box(m.defaultMinSize(minHeight = 44.dp).clip(RoundedCornerShape(10.dp)).background(if (main) Amber else Lift).alpha(if (on) 1f else .4f).clickable(enabled = on) { go() }.padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) { T(s, 15, if (main) Color(0xFF1B1405) else Ink, FontWeight.Medium, lines = 1) }
internal fun Modifier.glass(r: Int = 14) = this.clip(RoundedCornerShape(r.dp)).background(Glass).border(1.dp, Line, RoundedCornerShape(r.dp))
internal fun Modifier.solid() = this.pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent().changes.forEach { if (!it.isConsumed) it.consume() } } } }

@Composable fun Screen(vm: GameVM, gl: (Context) -> GLSurfaceView) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        vm.failed?.let { Column(Modifier.align(Alignment.Center).padding(40.dp)) { T("The game stopped.", 20); Spacer(Modifier.height(8.dp)); T("Send this to whoever made it:\n$it", 12, Dim) }; return@Box }
        if (!vm.ready) { Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) { T("Solar System", 30, w = FontWeight.Light); Spacer(Modifier.height(10.dp)); T("Putting 72,000 worlds where they belong…", 15, Dim) }; return@Box }
        AndroidView(gl, Modifier.fillMaxSize()); Labels(vm); Touch(vm)
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) { if (vm.page != Page.MAP) Glass(vm)
            when (vm.page) { Page.PROFILE -> vm.shown?.let { Profile(vm, it) }; Page.ATLAS -> AtlasPage(vm); Page.MAP -> MapPage(vm); Page.TOURS -> ToursPage(vm); Page.TIME -> TimePage(vm); Page.LOG -> LogPage(vm); Page.SETTINGS -> SettingsPage(vm); Page.NONE -> {} } }
        BackHandler(vm.page != Page.NONE) { vm.page = Page.NONE }
    }
}

@Composable private fun Labels(vm: GameVM) {
    val tm = rememberTextMeasurer(400); var tick by remember { mutableStateOf(0L) }; LaunchedEffect(Unit) { while (true) withFrameNanos { tick = it } }; val hide = vm.page != Page.NONE && vm.page != Page.PROFILE
    Canvas(Modifier.fillMaxSize()) { tick; if (hide) return@Canvas; val d = density; val taken = ArrayList<Rect>(); taken.add(Rect(size.width * .34f, 0f, size.width, 60 * d)); taken.add(Rect(0f, 0f, 290 * d, if (vm.card != null && vm.hud.mode == Mode.ORBIT && vm.tour == null || vm.place != null) 270 * d else 76 * d)); taken.add(Rect(size.width * .36f, size.height - 74 * d, size.width * .64f, size.height))
        for (g in vm.r.tags) { val x = g.x * size.width; val y = g.y * size.height; val c = when (g.kind) { 1 -> Amber; 2 -> Color(0xFF9FE8D0); 3 -> Color(0xFFE6DCC8); 4 -> Color(0xFFF7B6A0); 5 -> Color(0x997FA4D8); 6 -> Color(0xFF93A7BE); else -> Color(0xFFC9DCEC) }; val l = tm.measure(g.text, st(if (g.kind == 1) 14 else if (g.kind in 3..6) 11 else 12, c, if (g.kind == 1) FontWeight.Medium else FontWeight.Normal)); val s = if (g.sub.isNotEmpty() && g.kind != 3) tm.measure(g.sub, st(10, c.copy(alpha = .7f))) else null
            val w = max(l.size.width, s?.size?.width ?: 0).toFloat(); val h = l.size.height + (s?.size?.height ?: 0) * .9f; val mid = g.kind in 3..6; val px = if (mid) x - w / 2 else x + 8 * d; val py = if (g.kind == 4) y + 5 * d else if (mid) y - h / 2 else y - h - 4 * d; val box = Rect(px - 3 * d, py - d, px + w + 3 * d, py + h); if (px < 0 && g.kind != 1 || px + w > size.width || taken.any { it.overlaps(box) }) { if (g.kind != 1 || taken.take(3).any { it.overlaps(box) }) continue }; taken.add(box)
            val sh = Shadow(Color.Black, Offset(0f, 0f), 4 * d); drawText(l, topLeft = Offset(px, py), shadow = sh); if (s != null) drawText(s, topLeft = Offset(px, py + l.size.height * .92f), shadow = sh); if (g.kind == 4) drawCircle(c, 2.5f * d, Offset(x, y)); if (!mid) drawLine(c.copy(alpha = .5f), Offset(x + 1.5f * d, y - 1.5f * d), Offset(x + 7 * d, y - 6 * d), d) }
        val tg = vm.r.tags.firstOrNull { it.kind == 1 }; if (tg != null && (tg.body !== vm.hud.near || vm.hud.ratio > 40)) drawCircle(Amber.copy(alpha = .6f), 13 * d, Offset(tg.x * size.width, tg.y * size.height + 0f), style = Stroke(1.2f * d)) }
}

@Composable private fun Touch(vm: GameVM) {
    var sz by remember { mutableStateOf(IntSize(1, 1)) }
    Box(Modifier.fillMaxSize().onSizeChanged { sz = it }.semantics { contentDescription = "Space. Drag to look around, pinch to come closer." }
        .pointerInput(Unit) { detectTransformGestures { _, pan, zoom, _ -> val h = sz.height.toDouble(); vm.run { if (zoom != 1f) vm.f.pinch(zoom.toDouble().pow(1.6)); vm.f.drag(pan.x / h, pan.y / h) } } }
        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed }); vm.run { vm.f.letGo() } } }
        .pointerInput(Unit) { detectTapGestures { p -> val r = 44.dp.toPx(); val t = vm.r.tags.filter { it.body != null || it.place != null }.minByOrNull { hypot(it.x * sz.width - p.x + (if (it.kind < 3) -18 * density else 0f), it.y * sz.height - p.y) * (if (it.kind == 3) 1.5f else 1f) }; if (t != null && hypot(t.x * sz.width - p.x + (if (t.kind < 3) -18 * density else 0f), t.y * sz.height - p.y) < r) { if (t.body != null) { vm.aim(t.body); vm.place = null } else vm.place = t.place } else { vm.place = null; val n = vm.hud.near; if (n != null && vm.hud.ratio < 8 && vm.card == null) vm.card = n } } })
}

@Composable private fun BoxScope.Glass(vm: GameVM) {
    val h = vm.hud; val n = h.near ?: return
    Column(Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 12.dp).width(262.dp)) {
        Column(Modifier.glass().padding(horizontal = 14.dp, vertical = 8.dp)) { T(if (h.trip != null) "On the way" else n.name, if (h.trip == null && n.name.length > 16) 18 else 24, w = FontWeight.Light, lines = 1)
        T(if (h.trip != null) "to ${h.trip.name}" else if (h.ratio > 60) "${Fmt.far(h.km)} away" else "${Fmt.far(h.km)} " + (if (n.craft) "away" else if (n.kind == Kind.STAR) "above the surface" else "up"), 14, Dim)
        if (h.mode != Mode.ORBIT || h.speed > .5) T(Fmt.speed(abs(h.speed)) + (if (abs(h.speed) > LIGHT) "  (faster than light)" else ""), 14, if (abs(h.speed) > LIGHT) Amber else Ice); if (h.zoom > 1.05) T("Zoom ${Fmt.g(h.zoom)}×", 13, Ice) }
        Spacer(Modifier.height(8.dp)); val c = vm.card; val pl = vm.place
        if (pl != null) Column(Modifier.glass().solid().padding(14.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { T(pl.name, 17, m = Modifier.weight(1f)); Close { vm.place = null } }; val k = if (pl.type == "landing") "Landing site" else pl.type.replaceFirstChar { it.uppercase() }; T(k + (if (pl.size > 1) ", ${Fmt.length(pl.size)} across" else ""), 13, Amber); if (pl.note.isNotEmpty()) { Spacer(Modifier.height(6.dp)); T((if (pl.type != "landing" && pl.body != "earth" && pl.type != "storm") "Name: " else "") + Fmt.words(pl.note), 13, Dim) } }
        else if (c != null && vm.page == Page.NONE && vm.tour == null && h.trip == null && h.mode == Mode.ORBIT) Column(Modifier.glass().clickable { vm.profile(c) }.padding(14.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { T(c.info["kind"] ?: "", 13, Amber, m = Modifier.weight(1f)); Close { vm.hideCard() } }; if (!c.craft) { c.info["temp"]?.let { T(Fmt.words(it), 13, Ice, lines = 2) }; c.info["made"]?.let { T(Fmt.words(it), 13, Ink, lines = 2) } }; Spacer(Modifier.height(4.dp)); T(Fmt.words(c.info["about"] ?: ""), 13, Dim, lines = 4); Spacer(Modifier.height(6.dp)); T("Read more", 14, Amber, FontWeight.Medium) }
    }
    Row(Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.glass()) { for ((s, p) in listOf("Atlas" to Page.ATLAS, "Map" to Page.MAP, "Tours" to Page.TOURS, "Log" to Page.LOG, "Settings" to Page.SETTINGS)) Box(Modifier.heightIn(min = 44.dp).clickable { vm.page = if (vm.page == p) Page.NONE else p }.padding(horizontal = 12.dp, vertical = 11.dp), contentAlignment = Alignment.Center) { T(s, 14, if (vm.page == p) Amber else Ink, lines = 1) } }
        val off = java.util.TimeZone.getDefault().getOffset(((h.t + 10957.5) * 86400000).toLong()) / 3600000.0
        Column(Modifier.glass().clickable { vm.page = if (vm.page == Page.TIME) Page.NONE else Page.TIME }.heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 5.dp), horizontalAlignment = Alignment.End) { T(Fmt.date(h.t, off), 13, lines = 1); T(if (h.paused) "Paused" else GameVM.rateName(h.rate), 11, if (h.paused || h.rate != 1.0) Amber else Dim, lines = 1) }
    }
    if (vm.page != Page.NONE) return
    vm.note?.let { s -> Box(Modifier.align(Alignment.TopEnd).padding(top = 68.dp, end = 14.dp).widthIn(max = 420.dp).glass().padding(horizontal = 16.dp, vertical = 10.dp)) { T(s, 14, align = TextAlign.Center) } }
    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).widthIn(max = 540.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val tour = vm.tour; if (tour != null && h.trip == null) Column(Modifier.glass().solid().padding(14.dp)) { val s = tour.stops[vm.stop]; T("${tour.name}, ${vm.stop + 1} of ${tour.stops.size}", 12, Amber); Spacer(Modifier.height(4.dp)); T(Fmt.words(s.text), 15); Spacer(Modifier.height(10.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("End") { vm.tour = null; vm.run { vm.f.rate = 1.0 } }; if (vm.stop > 0) Btn("Back") { vm.next(-1) }; vm.w.byId[s.body]?.let { b -> Btn("About it") { vm.profile(b) } }; Btn(if (vm.stop + 1 < tour.stops.size) "Next" else "Finish", main = true) { vm.next(1) } } }
        val t = h.target
        if (h.trip != null) Row(Modifier.glass().padding(8.dp), verticalAlignment = Alignment.CenterVertically) { T("${h.trip.name} in ${ceil(h.left).toInt()} s", 15, m = Modifier.padding(horizontal = 10.dp)); Btn("Skip") { vm.run { vm.f.skip() } } }
        else if (tour == null) Row(Modifier.glass().solid().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (t != null && !(t === n && (h.mode == Mode.ORBIT || h.ratio < 12))) { Column(Modifier.padding(start = 8.dp, end = 4.dp).widthIn(max = 150.dp)) { T(t.name, 15, Amber, lines = 1); T(Fmt.far(h.targetKm), 12, Dim, lines = 1) }; Btn("Fly there", main = true) { vm.go(t) }; Btn("About") { vm.profile(t) } }
            if (h.mode == Mode.ORBIT) Btn("Take the controls") { vm.run { vm.f.free() } } else if (h.ratio < 200 && (t == null || t === n)) Btn("Circle ${n.name}", Modifier.widthIn(max = 220.dp)) { vm.run { vm.f.orbit(n) } } } }
    if (h.mode == Mode.FREE && vm.tour == null) { Stick(vm, Modifier.align(Alignment.BottomStart).padding(start = 26.dp, bottom = 22.dp)); Throttle(vm, Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 18.dp)) }
    if (h.mode == Mode.ORBIT && vm.tour == null) Column(Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Hold(vm, "Closer") { dt -> vm.f.pinch(exp(1.5 * dt)) }; Hold(vm, "Farther") { dt -> vm.f.pinch(exp(-1.5 * dt)) } }
}
@Composable internal fun Close(go: () -> Unit) = Box(Modifier.size(32.dp).clip(CircleShape).clickable { go() }.semantics { contentDescription = "Close" }, contentAlignment = Alignment.Center) { Canvas(Modifier.size(11.dp)) { drawLine(Dim, Offset(0f, 0f), Offset(size.width, size.height), 4f); drawLine(Dim, Offset(0f, size.height), Offset(size.width, 0f), 4f) } }
@Composable private fun Hold(vm: GameVM, s: String, step: (Double) -> Unit) { var down by remember { mutableStateOf(false) }; LaunchedEffect(down) { var last = 0L; while (down) withFrameNanos { n -> if (last != 0L) { val dt = (n - last) / 1e9; vm.run { step(dt) } }; last = n } }; Box(Modifier.size(84.dp, 50.dp).glass(12).background(if (down) Color(0x33F2BC57) else Color.Transparent).pointerInput(Unit) { detectTapGestures(onPress = { down = true; tryAwaitRelease(); down = false }) }, contentAlignment = Alignment.Center) { T(s, 14) } }

@Composable private fun Stick(vm: GameVM, m: Modifier) {
    var p by remember { mutableStateOf(Offset.Zero) }; val R = 62.dp
    Canvas(m.size(R * 2).semantics { contentDescription = "Steering stick" }.pointerInput(Unit) { val r = R.toPx(); awaitEachGesture { var c = awaitFirstDown(); do { c.consume(); var o = (c.position - Offset(r, r)) / (r * .8f); val l = o.getDistance(); if (l > 1) o = o / l; p = o; vm.run { vm.f.stickX = o.x.toDouble() * abs(o.x); vm.f.stickY = o.y.toDouble() * abs(o.y) }; val e = awaitPointerEvent(); c = e.changes.firstOrNull { it.id == c.id } ?: break } while (c.pressed); p = Offset.Zero; vm.run { vm.f.stickX = 0.0; vm.f.stickY = 0.0 } } }) { val r = size.width / 2; drawCircle(Glass, r); drawCircle(Line, r, style = Stroke(2f)); drawCircle(Color(0x66A9D6F5), r * .36f, center + p * (r * .6f)); drawCircle(Ice, r * .36f, center + p * (r * .6f), style = Stroke(2.5f)) }
}
@Composable private fun Throttle(vm: GameVM, m: Modifier) {
    var v by remember { mutableStateOf(0f) }; var boost by remember { mutableStateOf(false) }
    Row(m, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.glass().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Btn(if (boost) "Boost is on" else "Boost", main = boost) { boost = !boost; vm.run { vm.f.boost = boost } }; Btn("Stop") { v = 0f; vm.run { vm.f.throttle = 0.0 } } }
        Canvas(Modifier.size(58.dp, 190.dp).semantics { contentDescription = "Throttle. Slide up to go." }.pointerInput(Unit) { fun set(y: Float) { val q = ((size.height - y) / size.height * 1.12f - .12f).coerceIn(-.12f, 1f); v = if (abs(q) < .05f) 0f else if (q < 0) -.3f else q; vm.run { vm.f.throttle = v.toDouble() } }; awaitEachGesture { var c = awaitFirstDown(); do { c.consume(); set(c.position.y); val e = awaitPointerEvent(); c = e.changes.firstOrNull { it.id == c.id } ?: break } while (c.pressed) } }) { val r = androidx.compose.ui.geometry.CornerRadius(size.width * .28f); drawRoundRect(Glass, cornerRadius = r); val z = size.height * (1 - .12f / 1.12f); val y = z - z * v.coerceIn(-.12f, 1f); drawRoundRect(Brush.verticalGradient(listOf(Amber, Color(0xFF6FC3F2)), 0f, size.height), Offset(8f, min(y, z)), Size(size.width - 16f, abs(z - y)), cornerRadius = r, alpha = .75f); drawRoundRect(Line, cornerRadius = r, style = Stroke(2f)); drawLine(Dim, Offset(6f, z), Offset(size.width - 6f, z), 2f); drawLine(Ink, Offset(3f, y), Offset(size.width - 3f, y), 6f, StrokeCap.Round) } }
}
