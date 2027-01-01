package com.spyderrex.solarsystem.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.spyderrex.solarsystem.sim.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.*

@Composable internal fun BoxScope.Side(vm: GameVM, title: String, wide: Dp = 430.dp, body: @Composable ColumnScope.() -> Unit) = Column(Modifier.align(Alignment.TopEnd).padding(top = 68.dp, end = 14.dp, bottom = 14.dp).width(wide).fillMaxHeight().glass(16).solid().padding(start = 18.dp, end = 18.dp, top = 12.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { T(title, 22, w = FontWeight.Light, m = Modifier.weight(1f), lines = 1); Close { vm.page = Page.NONE } }; Spacer(Modifier.height(6.dp)); body() }

@Composable internal fun BoxScope.Profile(vm: GameVM, b: Body) = Side(vm, b.name) {
    val facts by produceState(emptyList<Fact>(), b) { while (true) { val t = vm.hud.t + DT; value = withContext(Dispatchers.Default) { try { Facts.of(vm.w, b, t) } catch (e: Exception) { emptyList() } }; delay(2000) } }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 18.dp)) {
        T(b.info["kind"] ?: "", 14, Amber); Spacer(Modifier.height(8.dp)); T(Fmt.words(b.info["about"] ?: ""), 15); b.info["know"]?.let { Spacer(Modifier.height(10.dp)); Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x1AF2BC57)).padding(12.dp)) { T(Fmt.words(it), 14, Color(0xFFF6DDA8)) } }
        Spacer(Modifier.height(12.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Fly there", main = true) { vm.go(b) }; if (b.parent != null && b.parent !== vm.w.sun) Btn(b.parent.name) { vm.profile(b.parent) } }; Spacer(Modifier.height(12.dp))
        for (f in facts) { Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) { T(f.name, 13, Faint, m = Modifier.width(128.dp)); T(f.value, 14, m = Modifier.weight(1f)) }; Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14A9C4DC))) }
        val k = b.kids.filter { !it.craft }.sortedByDescending { it.mean }; if (k.isNotEmpty() && b.kind != Kind.STAR) { Spacer(Modifier.height(14.dp)); T("Its moons", 16, Ice); for (m in k.take(24)) Item(vm, m); if (k.size > 24) { Spacer(Modifier.height(8.dp)); Btn("See all ${k.size}") { vm.atlasGroup = k[0].group; vm.page = Page.ATLAS } } }
        val c = b.kids.filter { it.craft && it.sat < 0 }; if (c.isNotEmpty() && b.kind != Kind.STAR) { Spacer(Modifier.height(14.dp)); T("Spacecraft here", 16, Ice); for (m in c) Item(vm, m) }
        if (b.guess) { Spacer(Modifier.height(10.dp)); T("Nobody has measured how big this is, so its size is worked out from how bright it looks.", 12, Faint) }
        if (b.id in setOf("m701", "m702", "m703", "m704", "m705", "m801", "pluto", "m901")) { Spacer(Modifier.height(10.dp)); T("The smooth, blank part has never been photographed. It was night there when the only spacecraft went by, in ${if (b.id == "pluto" || b.id == "m901") "2015" else if (b.id == "m801") "1989" else "1986"}. Turn the clock back to that year and come again, and the Sun will be on the side it saw.", 12, Faint) }
    }
}
@Composable private fun Item(vm: GameVM, b: Body, sub: String? = null) = Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable { vm.profile(b) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(9.dp).clip(RoundedCornerShape(5.dp)).background(if (b.id in vm.seen) Amber else Line)); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { T(b.name, 15, lines = 1); T(sub ?: ((b.info["kind"] ?: "") + (if (!b.craft) ", ${Fmt.size(b.mean * 2)}" else "")), 12, Dim, lines = 1) }; Btn("Go") { vm.go(b) } }

@Composable internal fun BoxScope.AtlasPage(vm: GameVM) = Side(vm, "Atlas", 620.dp) {
    val groups = remember { vm.w.bodies.map { it.group }.distinct() }; var g by remember { mutableStateOf(vm.atlasGroup ?: "Sun and planets") }; var q by remember { mutableStateOf("") }; var hits by remember { mutableStateOf<List<Body>>(emptyList()) }; LaunchedEffect(q) { delay(250); val k = q; vm.run { val r = vm.w.find(k); hits = r } }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Row(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Lift).padding(horizontal = 14.dp, vertical = 12.dp)) { Box(Modifier.weight(1f)) { if (q.isEmpty()) T("Search 88,000 names: a moon, a comet, a satellite, maybe yours".take(46) + "", 14, Faint, lines = 1); BasicTextField(q, { q = it }, Modifier.fillMaxWidth(), textStyle = st(15), singleLine = true, cursorBrush = SolidColor(Amber)) }; if (q.isNotEmpty()) T("Clear", 14, Amber, m = Modifier.clickable { q = "" }) }; Btn("Your log") { vm.page = Page.LOG } }
    Spacer(Modifier.height(10.dp))
    if (q.trim().length >= 2) LazyColumn(Modifier.weight(1f)) { if (hits.isEmpty()) item { T("Nothing by that name.", 14, Dim, m = Modifier.padding(12.dp)) }; items(hits, { it.id }) { Item(vm, it) } }
    else Row(Modifier.weight(1f)) { LazyColumn(Modifier.width(196.dp)) { items(groups) { x -> val n = vm.w.bodies.count { it.group == x }; Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (x == g) Lift else Color.Transparent).clickable { g = x }.padding(horizontal = 10.dp, vertical = 9.dp)) { T(x, 14, if (x == g) Amber else Ink); T("${vm.w.bodies.count { it.group == x && it.id in vm.seen }} of $n visited", 11, Faint) } } }
        Spacer(Modifier.width(12.dp)); val l = remember(g) { vm.w.bodies.filter { it.group == g }.let { s -> if (g.startsWith("Moon")) s.sortedByDescending { it.mean } else s } }; LazyColumn(Modifier.weight(1f)) { items(l, { it.id }) { Item(vm, it) } } }
}

@Composable internal fun BoxScope.ToursPage(vm: GameVM) = Side(vm, "Tours", 460.dp) { LazyColumn { items(Tours.all) { t -> Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(end = 10.dp)) { T(t.name, 17); T(t.about, 13, Dim); T("${t.stops.size} stops", 12, Faint) }; Btn("Start", main = true) { vm.startTour(t) } } } } }

@Composable internal fun BoxScope.TimePage(vm: GameVM) = Side(vm, "Time", 460.dp) {
    val h = vm.hud; Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        T(if (h.paused) "Time is stopped" else GameVM.rateName(h.rate), 16, Amber); Spacer(Modifier.height(8.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Slower") { vm.faster(-1) }; Btn(if (h.paused) "Start" else "Stop", main = true) { vm.run { vm.f.paused = !vm.f.paused } }; Btn("Faster") { vm.faster(1) }; Btn("Reverse") { vm.run { vm.f.rate = -vm.f.rate } } }
        Spacer(Modifier.height(8.dp)); Btn("Back to right now") { vm.now() }; Spacer(Modifier.height(16.dp)); T("Pick a day", 16, Ice); T("Any day from 1960 to 2099. Moons and spacecraft are most exact from 1990 to 2060.", 12, Faint); Spacer(Modifier.height(8.dp)); val c = Fmt.civil(h.t)
        fun move(y: Int, m: Int, d: Int) { var yy = c[0] + y; var mm = c[1] + m; if (mm > 12) { mm = 1; yy++ }; if (mm < 1) { mm = 12; yy-- }; vm.setTime(Fmt.days(yy, mm, min(c[2], 28.coerceAtLeast(if (m == 0 && y == 0) 31 else 28)), c[3] + c[4] / 60.0) + d) }
        for ((n, s, k) in listOf(Triple("Year", "${c[0]}", 0), Triple("Month", Fmt.MONTHS[c[1] - 1], 1), Triple("Day", "${c[2]}", 2), Triple("Hour (UTC)", "${c[3]}:00", 3))) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { T(n, 14, Dim, m = Modifier.width(96.dp)); fun go(d: Int) = when (k) { 0 -> move(d, 0, 0); 1 -> move(0, d, 0); 2 -> vm.setTime(h.t + d); else -> vm.setTime(h.t + d / 24.0) }
            if (k == 0) Btn("-10") { go(-10) }; Spacer(Modifier.width(6.dp)); Btn("-") { go(-1) }; T(s, 16, m = Modifier.width(66.dp), align = TextAlign.Center); Btn("+") { go(1) }; Spacer(Modifier.width(6.dp)); if (k == 0) Btn("+10") { go(10) } }
        Spacer(Modifier.height(12.dp)); T("For eclipses, comets and close passes, try the tour called Days to remember.", 13, Dim)
    } }

@Composable internal fun BoxScope.LogPage(vm: GameVM) = Side(vm, "Your log", 460.dp) { val s = vm.seen.mapNotNull { vm.w.byId[it] }.reversed(); val p = vm.w.bodies.count { it.kind == Kind.PLANET && it.id in vm.seen }; val m = vm.w.bodies.count { it.kind == Kind.MOON && it.id in vm.seen }; val c = vm.w.bodies.count { it.craft && it.id in vm.seen }
    T("$p of 8 planets, $m of ${vm.w.bodies.count { it.kind == Kind.MOON }} moons, $c of ${vm.w.bodies.count { it.craft && it.sat < 0 }} spacecraft, ${vm.seen.size} places in all", 14, Dim); Spacer(Modifier.height(8.dp)); LazyColumn { items(s, { it.id }) { Item(vm, it) } } }

@Composable internal fun BoxScope.SettingsPage(vm: GameVM) = Side(vm, "Settings", 460.dp) {
    vm.options; val o = vm.opt; Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 18.dp)) {
        @Composable fun sw(s: String, d: String, v: Boolean, go: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clickable { go(!v) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(end = 12.dp)) { T(s, 15); if (d.isNotEmpty()) T(d, 12, Faint) }; Box(Modifier.size(46.dp, 26.dp).clip(RoundedCornerShape(13.dp)).background(if (v) Amber else Line), contentAlignment = if (v) Alignment.CenterEnd else Alignment.CenterStart) { Box(Modifier.padding(3.dp).size(20.dp).clip(RoundedCornerShape(10.dp)).background(if (v) Color(0xFF1B1405) else Dim)) } }
        sw("Clouds", "Turn off to see the ground of Venus, Titan and Earth", o.clouds) { o.clouds = it; vm.save("clouds", it) }; sw("Names", "", o.names) { o.names = it; vm.save("names", it) }; sw("Craters, seas and landing sites", "Names on the ground when you're close", o.places) { o.places = it; vm.save("places", it) }; sw("Orbits", "Lines that show the way things go", o.orbits) { o.orbits = it; vm.save("orbits", it) }
        sw("Asteroids and comets", "72,000 dots: gold for the belt, red for those near Earth, green for Trojans, blue past Neptune", o.dots) { o.dots = it; vm.save("dots", it) }; sw("Satellites", "15,700 dots around Earth", o.satellites) { o.satellites = it; vm.save("satellites", it) }; sw("Constellations", "", o.figures) { o.figures = it; vm.save("figures", it) }; sw("Names of bright stars", "", o.starNames) { o.starNames = it; vm.save("starNames", it) }; sw("Show the ship", "", o.ship) { o.ship = it; vm.save("ship", it) }
        sw("Miles and Fahrenheit", "Off for kilometers and Celsius", Fmt.miles) { Fmt.miles = it; vm.save("miles", it) }; sw("Sound", "", vm.sound.on) { vm.sound.on = it; if (it) vm.sound.play() else vm.sound.pause(); vm.save("sound", it) }
        Spacer(Modifier.height(10.dp)); T("Maps", 15); T("Sharper maps use more memory.", 12, Faint); Spacer(Modifier.height(6.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((s, n) in listOf("Light" to 1024, "Good" to 2048, "Best" to 4096)) Btn(s, main = o.map == n) { vm.quality(n) } }; Spacer(Modifier.height(4.dp)); T("${vm.hud.fps} pictures a second right now", 12, Faint)
        Spacer(Modifier.height(16.dp)); T("Satellites move a little every day", 15); T("Their paths are from ${Fmt.date(vm.w.sats.newest).substringBefore("  ")}. They come from CelesTrak, and go stale in a week or two.", 12, Faint); Spacer(Modifier.height(6.dp)); Btn("Get today's satellites") { vm.refreshSatellites() }; vm.satNews?.let { Spacer(Modifier.height(4.dp)); T(if (it == "…") "Asking CelesTrak…" else it, 13, Amber) }
        Spacer(Modifier.height(18.dp)); T("What's real here", 15); Spacer(Modifier.height(4.dp)); T("Sizes, distances, positions, and the way everything turns are true. Planets, moons and spacecraft follow NASA's Jet Propulsion Laboratory. The maps are made from spacecraft pictures.\n\nThree things aren't. Your eyes would find it much darker out past Jupiter; the picture is brightened, as a camera would. Close to the ground, where the real maps run out, small craters and ridges are filled in. And nothing can go faster than light. You can, because otherwise this would take five hours a stop.", 13, Dim)
        Spacer(Modifier.height(14.dp)); T("Thanks to", 15); Spacer(Modifier.height(4.dp)); T("NASA/JPL Horizons and the Small-Body Database. NASA, ESA, JAXA, CNSA and USGS, for the pictures. NASA 3D Resources. CelesTrak. The Celestia project, with maps and shapes by Askaniy Anpilogov, ItzImcool, cubicApocalypse, Björn Jónsson, Paul Schenk, Phil Stooke and others. Stellarium. Astronomy Engine by Don Cross. The HYG star catalog by David Nash. d3-celestial by Olaf Frohn. The full list is with the game's source code.", 12, Faint)
    } }
