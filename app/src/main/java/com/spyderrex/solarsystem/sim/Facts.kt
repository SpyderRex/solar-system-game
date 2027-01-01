package com.spyderrex.solarsystem.sim

import java.util.Locale
import kotlin.math.*

/** Numbers, the way the player likes to read them. */
object Fmt {
    @Volatile var miles = true; private const val MI = 0.621371192
    fun n(x: Double, d: Int = 0) = String.format(Locale.US, "%,.${d}f", x)
    /** Three figures, and no more than it deserves. */
    fun g(x: Double): String { val a = abs(x); return when { a == 0.0 -> "0"; a >= 1e15 -> sci(x); a >= 1e12 -> g(x / 1e12) + " trillion"; a >= 1e9 -> g(x / 1e9) + " billion"; a >= 1e6 -> g(x / 1e6) + " million"; a >= 1000 -> { val p = 10.0.pow(floor(log10(a)) - 2); n(round(x / p) * p) }; a >= 100 -> n(x); a >= 10 -> n(x, 1).removeSuffix(".0"); a >= 1 -> n(x, 2).trimEnd('0').removeSuffix("."); a >= 1e-4 -> n(x, (2 - floor(log10(a)).toInt()).coerceIn(2, 7)).trimEnd('0'); else -> sci(x) } }
    private fun sci(x: Double): String { val e = floor(log10(abs(x))).toInt(); return n(x / 10.0.pow(e), 1) + " × 10" + e.toString().map { "⁰¹²³⁴⁵⁶⁷⁸⁹".getOrNull(it - '0') ?: '⁻' }.joinToString("") }
    fun far(km: Double): String { val d = max(0.0, km); if (d >= 3e7) return n(d / AU, if (d < 10 * AU) 2 else 1) + " AU"; val u = if (miles) "mi" else "km"; val x = if (miles) d * MI else d
        return when { miles && d < .3 -> "${n(d * 3280.84)} ft"; !miles && d < 1 -> "${n(d * 1000)} m"; x < 100 -> "${n(x, 1)} $u"; x < 1e6 -> "${n(x)} $u"; else -> "${n(x / 1e6, 1)} million $u" } }
    fun size(km: Double): String { val x = if (miles) km * MI else km; return if (miles && km < .8) "${g(km * 3280.84)} feet" else if (!miles && km < 1) "${g(km * 1000)} meters" else "${g(x)} ${if (miles) "miles" else "km"}" }
    fun length(km: Double): String { val x = if (miles) km * MI else km; return "${g(x)} ${if (miles) "miles" else "km"}" }
    fun speed(kms: Double): String { val x = if (miles) kms * MI else kms; val u = if (miles) "mi" else "km"; return when { kms > LIGHT * .1 -> "${g(kms / LIGHT)} × light speed"; x * 3600 < 20000 -> "${n(x * 3600)} ${if (miles) "mph" else "km/h"}"; else -> "${g(x)} $u/s" } }
    fun temp(c: Double) = if (miles) "${n(c * 1.8 + 32)} °F" else "${n(c)} °C"
    fun time(s: Double): String { val a = abs(s); return when { a < 90 -> "${g(a)} seconds"; a < 5400 -> "${g(a / 60)} minutes"; a < 172800 -> "${g(a / 3600)} hours"; a < 86400 * 800 -> "${g(a / 86400)} days"; else -> "${g(a / 86400 / 365.25)} years" } }
    private val num = "-?\\d[\\d,]*(?:\\.\\d+)?"
    private fun v(s: String) = s.replace(",", "").toDouble()
    private fun two(x: Double, like: String): String { if (x == 0.0) return "0"; val digits = like.filter { it.isDigit() }.trimStart('0').trimEnd('0').length.coerceIn(2, 4); val p = 10.0.pow(floor(log10(abs(x))) - digits + 1); val r = round(x / p) * p; val dec = max(0, -floor(log10(p) + 1e-9).toInt()); return n(r, dec).let { if ('.' in it) it.trimEnd('0').removeSuffix(".") else it } }
    private val rT2 = Regex("($num) to ($num) °C"); private val rT = Regex("($num) °C"); private val rK2 = Regex("($num) to ($num)( million| billion)? kilometers"); private val rK = Regex("($num)( million| billion)? (kilometers|kilometer|km)\\b"); private val rH = Regex("($num)-kilometer"); private val rM = Regex("($num) meters\\b"); private val rMh = Regex("($num)-meter\\b")
    /** Puts miles and Fahrenheit into the writing for those who think in them. */
    fun words(s: String): String {
        if (!miles) return s; fun f(x: String): String { val c = v(x); val t = c * 1.8 + 32; val p = if (abs(c) >= 1000) 100.0 else if (abs(c) >= 90 && c % 10 == 0.0) 10.0 else 1.0; return n(round(t / p) * p) }
        return s.replace(rT2) { "${f(it.groupValues[1])} to ${f(it.groupValues[2])} °F" }.replace(rT) { f(it.groupValues[1]) + " °F" }.replace(rK2) { "${two(v(it.groupValues[1]) * MI, it.groupValues[1])} to ${two(v(it.groupValues[2]) * MI, it.groupValues[2])}${it.groupValues[3]} miles" }.replace(rK) { two(v(it.groupValues[1]) * MI, it.groupValues[1]) + it.groupValues[2] + " miles" }.replace(rH) { two(v(it.groupValues[1]) * MI, it.groupValues[1]) + "-mile" }.replace(rM) { two(v(it.groupValues[1]) * 3.28084, it.groupValues[1]) + " feet" }.replace(rMh) { two(v(it.groupValues[1]) * 3.28084, it.groupValues[1]) + "-foot" }
    }
    /** A date, by the clock, from days since noon on January 1, 2000. */
    fun date(utc: Double, offH: Double = 0.0): String { val (y, m, d, h, mi) = civil(utc + offH / 24); return "${MONTHS[m - 1]} $d, $y  ${(h + 11) % 12 + 1}:${mi.toString().padStart(2, '0')} ${if (h < 12) "am" else "pm"}" }
    val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    fun civil(t: Double): IntArray { val j = t + 2451545.0 + .5 + 1e-9; var z = floor(j).toLong(); val f = j - z; val a = z + 32044; val b = (4 * a + 3) / 146097; val c = a - 146097 * b / 4; val d = (4 * c + 3) / 1461; val e = c - 1461 * d / 4; val m = (5 * e + 2) / 153; val s = floor(f * 86400).toInt(); return intArrayOf((100 * b + d - 4800 + m / 10).toInt(), (m + 3 - 12 * (m / 10)).toInt(), (e - (153 * m + 2) / 5 + 1).toInt(), s / 3600, s / 60 % 60) }
    fun days(y: Int, m: Int, d: Int, h: Double = 12.0): Double { val a = (14 - m) / 12; val q = y + 4800 - a; val n = m + 12 * a - 3; return d + (153 * n + 2) / 5 + 365L * q + q / 4 - q / 100 + q / 400 - 32045 - 2451545.0 + (h - 12) / 24 }
}

class Fact(val name: String, val value: String)
object Facts {
    private val YEARS = mapOf("mercury" to 87.969, "venus" to 224.701, "earth" to 365.256, "moon" to 27.3217, "mars" to 686.98, "jupiter" to 4332.59, "saturn" to 10759.22, "uranus" to 30688.5, "neptune" to 60182.0, "pluto" to 90560.0)
    fun of(w: World, b: Body, t: Double): List<Fact> {
        val o = ArrayList<Fact>(); fun f(n: String, v: String?) { if (!v.isNullOrEmpty()) o.add(Fact(n, v)) }; val i = b.info; val p = w.at(b, t); val sun = p?.len() ?: 0.0; val par = b.parent
        if (b.craft) { if (b.id.startsWith("t")) { f("Belongs to", i["owner"]); f("Launched", i["launch"]?.let { d -> val q = d.split('-'); "${Fmt.MONTHS[q[1].toInt() - 1]} ${q[2].toInt()}, ${q[0]}" }) } else f("Across", Fmt.size(b.big * 2)) }
        else { val r = b.radii; f("Across", (if (r[0] / r[2] > 1.06) r.joinToString(" × ") { Fmt.size(it * 2).substringBefore(' ') } + " " + Fmt.size(r[2] * 2).substringAfter(' ') else Fmt.size(b.mean * 2)) + (if (b.guess) ", at a guess" else "")); val e = b.mean / 6371; if (b.mean > 900 && b.id != "earth") f("Next to Earth", if (e > 1) "${Fmt.g(e)} times as wide; ${Fmt.g(e * e * e)} would fit inside" else "${Fmt.g(e * 100)}% as wide") }
        val gm = if (b.gm > 0) b.gm else if (b.rho > 0) b.rho * 1e12 * 4 / 3 * PI * b.mean.pow(3) * 6.6743e-20 else 0.0
        if (gm > 0 && !b.craft) { val m = gm / 398600.44; f("Mass", if (m > .01) "${Fmt.g(m)} Earths" else if (gm > 4) "${Fmt.g(gm / 4902.8 * 100)}% of the Moon's" else "${Fmt.g(gm / 6.6743e-20 / 1000)} metric tons"); val rho = gm / 6.6743e-20 / (4.0 / 3 * PI * b.mean.pow(3)) / 1e12; f("Density", "${Fmt.g(rho)} times water"); val g = gm / b.mean.pow(2) * 1000 / 9.80665; f("Gravity", if (g > .001) "${Fmt.g(g * 100)}% of Earth's. " + (if (Fmt.miles) "150 pounds would weigh ${Fmt.g(150 * g)}" else "70 kg would feel like ${Fmt.g(70 * g)}") else "Almost none: you could jump off"); val ve = sqrt(2 * gm / b.mean); f("Speed to escape", if (ve < .005) "a slow walk" else Fmt.speed(ve)) }
        f("Temperature", i["temp"]?.let { Fmt.words(it) } ?: if (!b.craft && p != null && b.kind != Kind.STAR) "About " + Fmt.temp(278.3 * (1 - (if (b.albedo > 0) b.albedo else .1) * .5).pow(.25) / sqrt(sun / AU) - 273.15) + ", worked out from its distance" else null)
        f("Made of", i["made"]?.let { Fmt.words(it) }); f("Air", i["air"]?.let { Fmt.words(it) })
        if (b.sync && par != null && !b.craft) f("One day", "${Fmt.time(per(w, b) * DAY)}, the same as its orbit: it always shows ${par.name} the same side") else if (b.spin != 0.0 && !b.craft) f("One turn", Fmt.time(abs(b.spin) * 3600) + if (b.spin < 0) ", backward" else "")
        if (par != null) { val y = per(w, b); if (y > 0) f(if (par === w.sun) "One year" else "Goes around ${par.name}", (if (par === w.sun) "" else "every ") + Fmt.time(y * DAY)) }
        if (p != null) { if (par != null && par !== w.sun) w.at(par, t)?.let { f("From ${par.name}", Fmt.far((p - it).len() - (if (b.craft) par.mean else 0.0)) + if (b.craft) " up" else "") }; if (b.kind != Kind.STAR) { f("From the Sun", "${Fmt.far(sun)}; its light takes ${Fmt.time(sun / LIGHT)}"); f("Sunlight", (AU / sun).pow(2).let { if (it > .9 && it < 1.1) "As bright as on Earth" else if (it > 1) "${Fmt.g(it)} times as bright as on Earth" else "${Fmt.g(it * 100)}% as bright as on Earth" }) }
            if (b.id != "earth") { val e = (p - w.at(w.earth, t)!!).len(); f("From Earth now", Fmt.far(e - if (b.parent === w.earth && b.craft) 6371.0 else 0.0)); if (e > 2e5) f("How long to get there", "${Fmt.time(e / 900 * 3600)} in a jetliner, or ${Fmt.time(e / LIGHT)} at the speed of light") } }
        val k = b.kids.filter { !it.craft }; if (k.isNotEmpty() && b.kind != Kind.STAR) f("Known moons", if (k.size == 1) "1: ${k[0].name}" else if (b.id == "saturn") "293, more than any other planet" else "${k.size}") else if (b.id == "mercury" || b.id == "venus") f("Known moons", "None")
        f("Found", i["by"] ?: i["first"]?.let { "First seen in $it" }); f("Visited by", i["visit"]?.let { Fmt.words(it) }); f("Also called", i["des"]); return o
    }
    fun per(w: World, b: Body): Double = when (val r = b.orbit) { is Table -> YEARS[b.id] ?: 0.0; is Ring -> r.per; is MoonRow -> b.period; is SmallRow -> { val e = w.small.e(r.i); if (e >= 1) 0.0 else 365.25 * (w.small.q(r.i) / (1 - e)).pow(1.5) }; is Sat -> 1 / r.tle.n; is Flown -> if (b.small >= 0) w.small.e(b.small).let { e -> if (e >= 1) 0.0 else 365.25 * (w.small.q(b.small) / (1 - e)).pow(1.5) } else 0.0; else -> 0.0 }
}
