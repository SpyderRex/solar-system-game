package com.spyderrex.solarsystem.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.spyderrex.solarsystem.sim.*
import kotlin.math.*

private const val STAR = 4.2465 * 9.4607304725808e12
@Composable private fun Head(s: String) { Spacer(Modifier.height(22.dp)); T(s, 19, w = FontWeight.Light); Spacer(Modifier.height(6.dp)) }
@Composable private fun Para(s: String) { T(s, 14, Color(0xFFC6D2DE)); Spacer(Modifier.height(8.dp)) }
@Composable private fun Line2(a: String, sub: String, v: String, hot: Boolean = false) { Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(end = 10.dp)) { T(a, 14, if (hot) Amber else Ink); if (sub.isNotEmpty()) T(sub, 12, Faint) }; T(v, 15, if (hot) Amber else Ice, FontWeight.Medium, align = TextAlign.End) }; Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14A9C4DC))) }

/** What this game gets wrong on purpose, and what the universe does instead. */
@Composable internal fun BoxScope.LightPage(vm: GameVM) = Side(vm, "The speed of light", 560.dp) {
    val w = vm.w; val h = vm.hud; val picks = remember { listOfNotNull(h.target?.takeIf { it !== h.near }, w.moon, w.byId["mars"], w.byId["jupiter"], w.byId["saturn"], w.byId["neptune"], w.pluto, w.byId["cvoyager1"]).distinct().filter { it !== h.near } }
    var to by remember { mutableStateOf<Body?>(picks.firstOrNull { it === h.target } ?: w.byId["neptune"]?.takeIf { it in picks } ?: picks[0]) }; var sp by remember { mutableStateOf(7) }
    val km = to?.let { b -> w.at(b, h.t + DT)?.let { max(0.0, (it - vm.r.eyeAt).len() - b.mean) } } ?: STAR; val name = to?.name ?: "the nearest star"
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 22.dp)) {
        Para("In this game you cross the solar system in seconds. Nobody can really do that, and as far as anyone knows, nobody ever will. Here's how long you'd really be sitting there.")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (b in picks) Btn(b.name, main = b === to) { to = b }; Btn("The nearest star", main = to == null) { to = null } }
        Head("From here to $name"); T(if (to == null) "Proxima Centauri, 4.25 light-years. That's ${Fmt.length(STAR)}." else Fmt.far(km) + (if (km > 3e7) ", or ${Fmt.length(km)}" else ""), 14, Dim); Spacer(Modifier.height(4.dp))
        for (r in Light.rides) Line2(r.name, "${Fmt.speed(r.kms).replace(" × light speed", "× light speed")}, ${r.note}".replace("1× light speed, ", "${Fmt.n(if (Fmt.miles) 186282.0 else 299792.0)} ${if (Fmt.miles) "miles" else "km"} a second, ").replace("0.1× light speed, ", ""), Light.wait(km / r.kms), r.kms == LIGHT)
        Line2("This game", "about ${Fmt.g(km / 14 / LIGHT)}× light speed, which isn't allowed", if (to == null) "can't go there" else "under 20 seconds")
        to?.let { b -> val off = java.util.TimeZone.getDefault().getOffset(((h.t + 10957.5) * 86400000).toLong()) / 3600000.0; Spacer(Modifier.height(10.dp)); val v = km / 16.9 / DAY; Para("Leave now at Voyager's speed, and you'd get there " + (if (v < 36525) "in ${Fmt.civil(h.t + v).let { "${MONTH[it[1] - 1]} ${it[0]}" }}" else "in the year ${Fmt.civil(h.t + v)[0]}") + ". Leave now as a beam of light, and you'd get there ${Fmt.date(h.t + km / LIGHT / DAY, off).replace("  ", " at ")}.")
            T("Try it for real", 15, Ice); T("The ship will go at exactly this speed. You can speed up the clock while you wait, or skip ahead.", 12, Faint); Spacer(Modifier.height(8.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Ride with the light", main = true) { vm.ride(b, LIGHT) }; Btn("Go as fast as Voyager") { vm.ride(b, 16.9) } } }

        Head("Your clock and ours"); Para("The faster you go, the slower your time runs. You wouldn't feel it. You'd just get home and find that everyone else had gotten older than you had. It's been measured, with clocks on airplanes and in orbit. Try it on the trip to $name:")
        val b = Light.speeds[sp]; val g = Light.gamma(b); T(Light.percent(b), 20, Amber)
        BoxWithConstraints(Modifier.fillMaxWidth().height(44.dp).pointerInputSlide(Light.speeds.size) { sp = it }, contentAlignment = Alignment.CenterStart) { val step = (maxWidth - 22.dp) / (Light.speeds.size - 1); Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Line)); Box(Modifier.width(step * sp + 11.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Amber)); Box(Modifier.offset(x = step * sp).size(22.dp).clip(RoundedCornerShape(11.dp)).background(Amber)) }
        val far = km / (b * LIGHT); Line2("On Earth's clock", "", Light.wait(far)); Line2("On your clock", "", Light.wait(far / g), true); Line2("Your clock runs", "", if (g < 1.001) "almost the same" else "${Fmt.g(g)} times slower"); Line2("The distance, as you'd measure it", "It shrinks in front of you by the same amount", if (to == null) "${Fmt.g(4.2465 / g)} light-years" else Fmt.far(km / g)); val e = Light.worldYears(b); Line2("Energy to get this ship going that fast", "Say it weighs 100 tons. Stopping takes as much again", when { e < .0005 -> "a few power plants"; e < 1 -> "${Fmt.g(e * 365)} days of all the energy people use"; else -> "${Fmt.g(e)} years of all the energy people use" })

        Head("Why nothing goes faster"); Para("The speed of light isn't really about light. It's the fastest that anything can make a difference to anything else, and light happens to go that fast because it weighs nothing."); Para("Push on something with weight, and some of your push goes into speed. The closer you get to light, the less it does. Going from 99% to 99.9% takes more energy than all the rest of the way put together. Getting to 100% would take more than there is. That's what E = mc² is part of: energy and weight are two forms of the same thing.")
        Para("Going faster would do worse than break a record. For somebody, somewhere, moving the right way, you'd arrive before you left, and you could send yourself a message about it. So the rule seems to be there to keep causes in front of effects.")
        Head("Everything you see is old"); val sun = vm.r.eyeAt.len() / LIGHT; Para("Light takes time to get to you. From where you are now, you see the Sun as it was ${Light.wait(sun)} ago" + (if (to != null) ", and $name as it was ${Light.wait(km / LIGHT)} ago." else ", and the nearest star as it was more than four years ago.") + " If the Sun went out, you wouldn't know yet, and the planets wouldn't either: gravity travels at the speed of light too."); Para("Voyager 1 is so far off that a radio message takes about a day to reach it, and the answer takes another. This game leaves the delay out, and shows you where things are right now.")
        Head("Gravity slows time, too"); val n = h.near; val hv = n?.let { Light.heavy(it) } ?: 0.0; Para((if (n != null && hv > 1e-6) "You're near ${n.name}. On its surface, a clock falls behind one out in empty space by ${if (hv > 1) "${Fmt.g(hv)} seconds" else if (hv > .001) "${Fmt.g(hv * 1000)} thousandths of a second" else "${Fmt.g(hv * 1e6)} millionths of a second"} every year. " else "") + "On the surface of the Sun it would lose about 67 seconds a year. Next to a black hole, it would almost stop."); Para("Your phone depends on this. GPS satellites move fast, which slows their clocks, and they're high up, where gravity is weaker, which speeds them up. It comes to 38 millionths of a second a day. If nobody corrected for it, the map would be off by miles by tomorrow."); Para("People on the Space Station age a little slower than you do: about a hundredth of a second less for every year up there.")
        Head("What you'd really see"); Para("If you could fly at nearly the speed of light, it wouldn't look like streaks. The stars would crowd together in front of you and turn blue, and then too blue to see. Behind you they'd turn red and go dark. This game leaves that out as well, so that you can look around.")
        if (vm.fastest > LIGHT) { Spacer(Modifier.height(6.dp)); T("The fastest you've gone since you opened the game: ${Fmt.g(vm.fastest / LIGHT)} times the speed of light. Don't tell Einstein.", 13, Amber) }
    }
}
private val MONTH = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
private fun Modifier.pointerInputSlide(n: Int, set: (Int) -> Unit) = this.pointerInput(n) { awaitEachGesture { val d = awaitFirstDown(); fun at(x: Float) = set((x / size.width * (n - 1)).roundToInt().coerceIn(0, n - 1))
    d.consume(); at(d.position.x); while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; c.consume(); at(c.position.x) } } }
