package com.spyderrex.solarsystem.sim

import io.github.cosinekitty.astronomy.Body as AB
import io.github.cosinekitty.astronomy.Time
import io.github.cosinekitty.astronomy.geoMoon
import io.github.cosinekitty.astronomy.rotationAxis
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import kotlin.math.*

enum class Kind { STAR, PLANET, DWARF, MOON, ASTEROID, COMET, CRAFT, SATELLITE }

class Body(val id: String, val name: String, val kind: Kind, val group: String, val parent: Body?, val radii: DoubleArray) {
    var orbit: Orbit = Fixed; var gm = 0.0; var rho = 0.0; var spin = 0.0; var sync = false; var tex: String? = null; var mesh: String? = null; var albedo = 0.0; var guess = false; var period = 0.0
    var color = floatArrayOf(.6f, .58f, .55f); val info = HashMap<String, String>(); var small = -1; var sat = -1; val kids = ArrayList<Body>()
    val big = radii.max(); val mean = Math.cbrt(radii[0] * radii[1] * radii[2]); val craft get() = kind == Kind.CRAFT || kind == Kind.SATELLITE
    /** Where it is now, around the Sun, in km. Null when it didn't exist, or nobody knows. */
    @Volatile var pos: V3? = null; var stamp = -1L; internal val dirs = arrayOf(V3.X, V3.Z)
    var axisRa = Double.NaN; var axisDec = 0.0; var w0 = 0.0
    val sun: Body get() = parent?.sun ?: this
    override fun toString() = name
}

sealed interface Orbit
object Fixed : Orbit
class Table(val key: String) : Orbit
class MoonRow(val i: Int, val bary: Boolean) : Orbit
class SmallRow(val i: Int) : Orbit
class Ring(val q: Double, val e: Double, val inc: Double, val node: Double, val w: Double, val per: Double, val tp: Double, val eq: Boolean) : Orbit
class Flown(val s: Int, val l: Int, val center: String, val end: String, val then: Int, val thenAt: String, val hover: String, val hoverKm: Double, val small: Boolean = false) : Orbit { var stays = emptyList<Stay>() }
class Stay(val at: String, val from: Double, val to: Double, val km: Double)
class Sat(val tle: Tle) : Orbit

/** Everything smaller than a dwarf planet, by the tens of thousands. */
class Small(s: InputStream) {
    private val b = s.buf(); val n = b.getInt(0); private val nm = 8 + n * 80
    private fun o(i: Int) = 8 + i * 80
    fun q(i: Int) = b.getDouble(o(i)); fun e(i: Int) = b.getDouble(o(i) + 8); fun inc(i: Int) = b.getDouble(o(i) + 16); fun node(i: Int) = b.getDouble(o(i) + 24); fun w(i: Int) = b.getDouble(o(i) + 32); fun tp(i: Int) = b.getDouble(o(i) + 40) - 2451545.0
    fun h(i: Int) = b.getFloat(o(i) + 48).toDouble(); fun albedo(i: Int) = b.getFloat(o(i) + 56).toDouble(); fun spin(i: Int) = b.getFloat(o(i) + 60).toDouble(); fun gm(i: Int) = b.getFloat(o(i) + 64).toDouble()
    fun cls(i: Int) = b.get(o(i) + 74).toInt(); fun flags(i: Int) = b.get(o(i) + 75).toInt(); fun spec(i: Int) = "${b.get(o(i) + 76).toInt().toChar()}${b.get(o(i) + 77).toInt().toChar()}".trim(); fun year(i: Int) = b.getShort(o(i) + 78).toInt()
    fun name(i: Int): String { val a = ByteArray(b.getShort(o(i) + 72).toInt() and 0xFFFF); val p = nm + b.getInt(o(i) + 68); for (k in a.indices) a[k] = b.get(p + k); return String(a) }
    fun measured(i: Int) = b.getFloat(o(i) + 52) > 0
    /** Across, in km: measured if anyone has, or worked out from how bright it is. */
    fun size(i: Int): Double { val d = b.getFloat(o(i) + 52).toDouble(); if (d > 0) return d; val h = h(i); if (h > 50) return 2.0; val c = cls(i); return 1329 / sqrt(if (c in 9..10) .08 else if (c == 8) .06 else .14) * 10.0.pow(-h / 5) }
    fun at(i: Int, d: Double) = kepler(q(i) * AU, e(i), inc(i), node(i), w(i), GM_SUN, (d - tp(i)) * DAY)
    fun comet(i: Int) = flags(i) and 1 != 0
}

class Place(val body: String, val name: String, val lat: Double, val lon: Double, val size: Double, val type: String, val note: String) { val dir: V3 = run { val a = Math.toRadians(lat); val o = Math.toRadians(lon); V3(cos(a) * cos(o), cos(a) * sin(o), sin(a)) } }
class Sky(val n: Int, val dir: FloatArray, val mag: FloatArray, val ci: FloatArray)
class NamedStar(val name: String, val dir: V3, val mag: Double, val far: Int)
class Figure(val name: String, val mid: V3, val seg: FloatArray)

class World(private val open: (String) -> InputStream) {
    val tracks = loadPlanets(open("planets.bin")); val moons = MoonTable(open("moons.bin")); val craft = CraftTable(open("craft.bin")); val small = Small(open("small.bin"))
    private val byStart = HashMap<Int, Int>()
    val bodies = ArrayList<Body>(); val byId = HashMap<String, Body>(); val smallNamed = HashMap<Int, Body>()
    val places: Map<String, List<Place>>
    val sky: Sky; val stars: List<NamedStar>; val figures: List<Figure>
    lateinit var sun: Body; lateinit var earth: Body; lateinit var moon: Body; lateinit var pluto: Body; private var charon: Body? = null
    /** Days since noon on January 1, 2000, in the even time orbits keep. */
    @Volatile var t = 0.0; private var stamp = 0L
    val utc get() = t - DT
    val sats = Sats()

    init {
        val ja = JSONArray(open("bodies.json").use { it.readBytes().toString(Charsets.UTF_8) })
        for (k in 0 until ja.length()) add(ja.getJSONObject(k))
        sun = byId["sun"]!!; earth = byId["earth"]!!; moon = byId["moon"]!!; pluto = byId["pluto"]!!; charon = byId["m901"]
        for (b in bodies) b.parent?.kids?.add(b)
        places = open("places.txt").bufferedReader().useLines { l -> l.mapNotNull { val c = it.split('|'); if (c.size < 7) null else { val fl = c[0] in FLIP; Place(c[0], c[1], c[2].toDouble() * (if (fl) -1 else 1), c[3].toDouble() * (if (fl) -1 else 1), c[4].toDoubleOrNull() ?: 0.0, c[5], c[6]) } }.toList() }.groupBy { it.body }
        val b = open("stars.bin").buf(); val n = b.int; val d = FloatArray(n * 3); val m = FloatArray(n); val c = FloatArray(n); for (i in 0 until n) { for (j in 0..2) d[i * 3 + j] = b.short / 32000f; m[i] = b.get() / 12f; c[i] = (b.get().toInt() and 255) / 100f - .4f }; sky = Sky(n, d, m, c)
        stars = open("starnames.txt").bufferedReader().useLines { l -> l.map { val q = it.split('|'); NamedStar(q[0], V3(q[1].toDouble(), q[2].toDouble(), q[3].toDouble()), q[4].toDouble(), q[5].toInt()) }.toList() }
        figures = open("constellations.txt").bufferedReader().useLines { l -> l.map { val q = it.split('|'); val v = q[1].split(','); Figure(q[0], V3(v[0].toDouble(), v[1].toDouble(), v[2].toDouble()), q[2].split(',').map { x -> x.toFloat() }.toFloatArray()) }.toList() }
        sats.load(open("sats.txt"))
    }

    private fun JSONArray.dbl() = DoubleArray(length()) { getDouble(it) }
    private fun add(o: JSONObject) {
        val b = Body(o.getString("id"), o.getString("n"), Kind.entries[o.getInt("k")], o.getString("g"), byId[o.optString("p")], o.getJSONArray("r").dbl())
        b.gm = o.optDouble("gm", 0.0); b.rho = o.optDouble("rho", 0.0); b.spin = o.optDouble("rot", 0.0); b.sync = o.optInt("sync") == 1; b.tex = o.optString("tex").ifEmpty { null }; b.mesh = o.optString("mesh").ifEmpty { null }; b.albedo = o.optDouble("alb", 0.0); b.guess = o.optInt("est") == 1; b.period = abs(o.optDouble("per", 0.0))
        o.optJSONArray("col")?.let { c -> b.color = FloatArray(3) { c.getDouble(it).toFloat() } }
        o.optJSONObject("i")?.let { i -> for (k in i.keys()) i.getString(k).let { v -> if (v.isNotEmpty()) b.info[k] = v } }
        val r = o.getJSONObject("o")
        b.orbit = when (r.getString("t")) {
            "ast" -> Table(b.id); "moon" -> MoonRow(r.getInt("i"), r.optInt("bary") == 1); "small" -> { b.small = r.getInt("i"); smallNamed[b.small] = b; SmallRow(b.small) }
            "kep" -> { val a = r.getDouble("a"); val e = r.getDouble("e"); val per = abs(r.getDouble("per")); Ring(a * (1 - e), e, Math.toRadians(r.getDouble("inc")), Math.toRadians(r.getDouble("om")), Math.toRadians(r.getDouble("w")), per, r.getDouble("ep") - 2451545.0 - r.getDouble("ma") / 360 * per, r.optInt("eq") == 1) }
            "vec" -> { if (r.has("small")) { b.small = r.getInt("small"); smallNamed[b.small] = b }; Flown(r.getInt("s"), r.getInt("l"), r.getString("c"), r.getString("end"), r.optInt("then", -1), r.optString("tc"), r.optString("hover"), r.optDouble("hd", 0.0), r.has("small")).also { f -> if (f.small) byStart[f.s] = b.small; r.optJSONArray("hov")?.let { h -> f.stays = (0 until h.length()).map { k -> val x = h.getJSONArray(k); Stay(x.getString(0), x.getDouble(1), x.getDouble(2), x.getDouble(3)) } } } }
            else -> Sat(tle(r.getJSONArray("e").dbl()))
        }
        AXES[b.id]?.let { b.axisRa = it[0]; b.axisDec = it[1]; b.w0 = it[2]; if (it.size > 3) b.spin = 360 / it[3] * 24 }
        bodies.add(b); byId[b.id] = b
    }

    fun set(d: Double) { if (d != t) { t = d; stamp++ } }
    fun pos(b: Body): V3? { if (b.stamp == stamp) return b.pos; val p = at(b, t, true); b.pos = p; b.stamp = stamp; return p }
    /** How it moves, in km/s. */
    fun speed(b: Body): V3 { val h = if (b.craft) 2.0 / DAY else 30.0 / DAY; val p = at(b, t - h) ?: return V3.O; val q = at(b, t + h) ?: return V3.O; return (q - p) * (1 / (2 * h * DAY)) }

    fun at(b: Body, d: Double, now: Boolean = false): V3? = when (val o = b.orbit) {
        is Fixed -> V3.O
        is Table -> when (b.id) {
            "sun" -> V3.O; "earth" -> tracks["emb"]!!.at(d) - moonAt(d) * (1 / 82.30057); "moon" -> (if (now) pos(earth)!! else at(earth, d)!!) + moonAt(d)
            "pluto" -> tracks["pluto"]!!.at(d) - (charon?.let { moons.at((it.orbit as MoonRow).i, d) } ?: V3.O) * .10877
            else -> tracks[b.id]!!.at(d)
        }
        is MoonRow -> (if (o.bary) tracks["pluto"]!!.at(d) else if (now) pos(b.parent!!) else at(b.parent!!, d))?.plus(moons.at(o.i, d, if (now) b.dirs else null))
        is SmallRow -> small.at(o.i, d)
        is Ring -> (if (now) pos(b.parent!!) else at(b.parent!!, d))?.plus(ring(o, d))
        is Sat -> if (LIFE[b.id]?.let { d < it[0] || d > it[1] } == true) null else (if (now) pos(earth) else at(earth, d))?.plus(o.tle.at(d - DT))
        is Flown -> flown(o, d, now)
    }
    private fun kin(i: Int, d: Double) = small.at(i, d)
    private fun moonAt(d: Double): V3 { val m = geoMoon(Time.fromTerrestrialTime(d)); return eq2ecl(V3(m.x, m.y, m.z)) * AU }
    private fun ring(o: Ring, d: Double): V3 { val n = 2 * PI / (o.per * DAY); val a = o.q / (1 - o.e); val v = kepler(o.q, o.e, o.inc, o.node, o.w, n * n * a * a * a, (d - o.tp) * DAY); return if (o.eq) eq2ecl(v) else v }
    private fun flown(o: Flown, d: Double, now: Boolean): V3? {
        val c = byId[o.center]!!; fun base(x: Body) = if (now) pos(x) else at(x, d)
        val a = craft.t(o.s); val z = craft.t(o.s + o.l - 1)
        fun coast(i: Int, x: Body): V3 { val e = path(craft.p(i), craft.v(i), x.gm); return kepler(e[0], e[1], e[2], e[3], e[4], x.gm, e[5] + (d - craft.t(i)) * DAY) }
        if (o.end == "osc") return if (d < a - 1500) null else base(c)?.plus(coast(o.s, c))
        if (d < a) return if (o.small) kin(byStart[o.s]!!, d) else null
        for (h in o.stays) if (d >= h.from && d < h.to) { val g = byId[h.at]!!; val n = sqrt(max(g.gm, 1e-7) / h.km.pow(3)) * DAY; val x = (d * n) % (2 * PI); return base(g)?.plus(V3(cos(x) * .5, sin(x) * .5, cos(x + 1) * .86).unit() * h.km) }
        if (d <= z) return base(c)?.plus(craft.at(o.s, o.l, d))
        if (o.then >= 0) return byId[o.thenAt]!!.let { base(it)?.plus(coast(o.then, it)) }
        if (o.hover.isNotEmpty()) { val g = byId[o.hover]!!; val x = d * 2 * PI / 9.0; return base(g)?.plus(V3(cos(x), sin(x), .3).unit() * o.hoverKm) }
        return when (o.end) { "gone" -> null; "halo" -> { var x = d; while (x > z) x -= 365.25; base(c)?.plus(craft.at(o.s, o.l, max(a, x))) }; else -> base(c)?.plus(coast(o.s + o.l - 1, c)) }
    }

    /** How it's turned. */
    fun frame(b: Body): M3 {
        val p = pos(b) ?: return M3.I
        AST[b.id]?.let { a ->
            val x = rotationAxis(a, Time.fromTerrestrialTime(t)); var w = x.spin; if (b.id == "jupiter") w = 43.3 + 870.270 * t - 25.0 - .0575 * (t - 9862)
            return turned(Math.toRadians(x.ra * 15), Math.toRadians(x.dec), Math.toRadians(w % 360))
        }
        if (b.sync && b.parent != null) {
            val o = b.orbit; val z: V3; val x: V3
            if (o is MoonRow) { z = b.dirs[1]; x = -b.dirs[0] } else { val q = pos(b.parent)!!; x = (q - p).unit(); val r = at(b, t + b.period / 4)!! - at(b.parent, t + b.period / 4)!!; z = ((p - q) cross r).unit() }
            val y = (z cross x).unit(); return M3(y cross z, y, z)
        }
        if (b.craft) return attitude(b, p)
        val h = b.id.hashCode(); val ra = if (b.axisRa.isNaN()) (h and 1023) / 1023.0 * 2 * PI else Math.toRadians(b.axisRa); val de = if (b.axisRa.isNaN()) asin(((h shr 10) and 1023) / 511.5 - 1) * .8 else Math.toRadians(b.axisDec)
        val per = if (b.spin != 0.0) b.spin else 6.0 + (h ushr 20) % 12; return turned(ra, de, Math.toRadians((b.w0 + 360.0 * ((t * 24 / per) % 1.0)) % 360))
    }
    private fun turned(ra: Double, de: Double, w: Double): M3 { val z = eq2ecl(V3(cos(ra) * cos(de), sin(ra) * cos(de), sin(de))); val n = eq2ecl(V3(-sin(ra), cos(ra), 0.0)); val m = z cross n; val x = n * cos(w) + m * sin(w); return M3(x, z cross x, z) }
    private fun attitude(b: Body, p: V3): M3 {
        val near = b.parent?.takeIf { it.id != "sun" }
        if (near != null && (pos(near)!! - p).len() < near.big * 40) { val up = (p - pos(near)!!).unit(); val v = (at(b, t + 20 / DAY)!! - at(near, t + 20 / DAY)!!) - (p - pos(near)!!); val y = (up cross v).unit(); return M3(y cross up, y, up) }
        val s = (-p).unit(); val y = (V3.Z cross s).unit(); return M3(s, y, s cross y)
    }

    /** What's at the middle of this one's neighborhood, and how far that neighborhood reaches, in km. */
    fun reach(b: Body): Double = when {
        b.kind == Kind.STAR -> 1e15
        b.craft -> max(b.big * 400, 2.0)
        b.gm > 0 && b.parent != null && b.parent.gm > 0 -> { val a = (pos(b)!! - pos(b.parent)!!).len(); max(a * (b.gm / b.parent.gm).pow(.4), b.big * 3) * (if (b.id == "moon" || b.parent === sun) 1.0 else .8) }
        else -> b.big * 40
    }

    /** Turns one of the many into something you can visit. */
    fun wake(i: Int): Body = smallNamed.getOrPut(i) {
        val s = small; val d = s.size(i); val c = s.cls(i); val f = s.flags(i); val com = s.comet(i); val h = i * 2654435761L.toInt(); val a = 1.0 + ((h ushr 4) and 15) / 40.0; val k = 1.0 - ((h ushr 9) and 15) / 60.0
        val r = if (d > 400) doubleArrayOf(d / 2, d / 2, d / 2 * .97) else doubleArrayOf(d / 2 * a, d / 2 * k, d / 2 * k * .9)
        Body("s$i", s.name(i), if (com) Kind.COMET else Kind.ASTEROID, if (com) "Comets" else "Small worlds", sun, r).apply {
            small = i; orbit = SmallRow(i); albedo = s.albedo(i); gm = s.gm(i); spin = s.spin(i); guess = !s.measured(i); mesh = if (d > 400) null else ROCKS[(h ushr 14) % ROCKS.size]; tex = if (d > 400) "asteroid" else null
            val sp = s.spec(i); val red = c in 9..10 || c == 8 || sp.startsWith("D"); val dark = com || sp.startsWith("C") || sp.startsWith("B") || sp.startsWith("P") || (sp.isEmpty() && c == 2); color = if (com) floatArrayOf(.33f, .3f, .28f) else if (red) floatArrayOf(.55f, .4f, .32f) else if (dark) floatArrayOf(.4f, .39f, .38f) else if (sp.startsWith("M") || sp.startsWith("X")) floatArrayOf(.58f, .56f, .54f) else floatArrayOf(.68f, .59f, .5f)
            info["kind"] = if (com) "Comet" else CLS[c]
            if (s.year(i) > 0) info["first"] = "${s.year(i)}"
            info["made"] = if (com) "Water ice, frozen gases and dark dust" else when (sp.take(1)) { "C", "B", "G", "F" -> "Dark, carbon-rich rock (type $sp)"; "S", "Q", "K", "L" -> "Stony rock with some metal (type $sp)"; "M", "X" -> "Rock and metal (type $sp)"; "V" -> "Volcanic basalt, probably a chip off Vesta (type $sp)"; "E" -> "Bright, iron-poor rock (type $sp)"; "D", "P", "T" -> "Very dark, reddish rock and organic material (type $sp)"; "A" -> "Olivine, the green mineral of planets' insides (type $sp)"; "" -> if (c in 9..10) "Ices and rock, most likely" else "Nobody has measured it"; else -> "Rock (type $sp)" }
            info["about"] = (if (com) "One of about 4,000 known comets." else if (c == 10) "One of thousands of icy worlds out past Neptune." else if (c == 8) "One of the Trojans, which share Jupiter's orbit." else if (c == 9) "A centaur, wandering among the giant planets on a path that won't last." else if (f and 2 != 0) "Its path brings it close to Earth's." else "One of more than a million known asteroids.") + (if (f and 4 != 0) " It's big enough, and comes close enough, that astronomers keep a careful eye on it." else "") + (if (!com) " Nobody has seen its shape up close, so the one you see here is made up." else " What you see of its shape is made up.")
        }
    }
    fun wakeSat(i: Int): Body = byId.getOrPut("t${sats.num[i]}") {
        val n = sats.name[i]; val m = satLook(n); Body("t${sats.num[i]}", n, Kind.SATELLITE, "Satellites", earth, DoubleArray(3) { m.second / 2000 }).apply {
            orbit = Sat(sats.tle[i]); sat = i; mesh = m.first; info["kind"] = "Satellite of Earth"; info["about"] = sats.about[i].ifEmpty { satStory(n) }; info["span"] = ""; sats.owner[i].let { o -> info["owner"] = OWNERS[o] ?: o }; if (sats.launch[i].length >= 10) info["launch"] = sats.launch[i]
        }
    }
    /** Search every name there is. */
    fun find(q: String, most: Int = 60): List<Body> {
        val k = q.trim().lowercase(); if (k.length < 2) return emptyList(); val a = bodies.filter { it.name.lowercase().contains(k) || it.info["des"]?.lowercase()?.contains(k) == true }.sortedBy { (if (it.info["des"]?.lowercase() == k) 0 else if (it.name.lowercase().startsWith(k)) 1 else 2) * 1000 + it.name.length }
        val out = LinkedHashSet(a); val s1 = ArrayList<Int>(); for (i in 0 until small.n) { if (small.name(i).lowercase().contains(k)) { s1.add(i); if (s1.size > 400) break } }; s1.sortedBy { small.name(it).length }.forEach { if (out.size < most) out.add(wake(it)) }
        for (i in sats.name.indices) { if (out.size >= most + 30) break; if (sats.name[i].lowercase().contains(k)) out.add(wakeSat(i)) }; return out.toList()
    }

    inner class Sats { var num = IntArray(0); var name = emptyArray<String>(); var tle = emptyArray<Tle>(); var owner = emptyArray<String>(); var launch = emptyArray<String>(); var about = emptyArray<String>(); var newest = 0.0; val n get() = num.size
        fun load(s: InputStream) {
            val l = s.bufferedReader().readLines(); num = IntArray(l.size); name = Array(l.size) { "" }; owner = Array(l.size) { "" }; launch = Array(l.size) { "" }; about = Array(l.size) { "" }
            tle = Array(l.size) { i -> val c = l[i].split('|'); num[i] = c[0].toInt(); name[i] = c[1]; owner[i] = c.getOrElse(10) { "" }; launch[i] = c.getOrElse(11) { "" }; about[i] = c.getOrElse(13) { "" }; tle(DoubleArray(8) { c[2 + it].toDouble() }) }; newest = tle.maxOfOrNull { it.ep } ?: 0.0
        }
        /** Newer orbits from CelesTrak, in its own three-line form. Returns how many it could use. */
        fun refresh(text: String): Int {
            val l = text.lines(); val at = HashMap<Int, Int>(); num.forEachIndexed { i, v -> at[v] = i }; var k = 0; var j = 0; val t2 = tle.copyOf()
            while (j + 2 < l.size) { val a = l[j + 1]; val b = l[j + 2]; if (!a.startsWith("1 ") || !b.startsWith("2 ") || a.length < 60 || b.length < 63) { j++; continue }
                val id = a.substring(2, 7).trim().toIntOrNull(); j += 3; if (id == null) continue; val y = a.substring(18, 20).trim().toInt().let { if (it < 57) 2000 + it else 1900 + it }; val ep = 2451544.5 + 365 * (y - 2000) + ceil((y - 2000) / 4.0) + a.substring(20, 32).trim().toDouble() - 1
                val t = try { tle(doubleArrayOf(ep, b.substring(8, 16).trim().toDouble(), b.substring(17, 25).trim().toDouble(), ("." + b.substring(26, 33).trim()).toDouble(), b.substring(34, 42).trim().toDouble(), b.substring(43, 51).trim().toDouble(), b.substring(52, 63).trim().toDouble(), a.substring(33, 43).trim().toDouble())) } catch (e: NumberFormatException) { continue }
                when (id) { 25544 -> byId["iss"]!!.orbit = Sat(t); 48274 -> byId["tiangong"]!!.orbit = Sat(t); 20580 -> byId["hubble"]!!.orbit = Sat(t); else -> { val i = at[id] ?: continue; t2[i] = t; byId["t$id"]?.orbit = Sat(t) } }; k++ }
            if (k > 0) { tle = t2; newest = t2.maxOf { it.ep }; stamp++ }; return k
        }
    }

    companion object {
        fun tle(e: DoubleArray) = Tle(e[0] - 2451545.0, Math.toRadians(e[1]), Math.toRadians(e[2]), e[3], Math.toRadians(e[4]), Math.toRadians(e[5]), e[6], e[7])
        val AST = mapOf("sun" to AB.Sun, "mercury" to AB.Mercury, "venus" to AB.Venus, "earth" to AB.Earth, "moon" to AB.Moon, "mars" to AB.Mars, "jupiter" to AB.Jupiter, "saturn" to AB.Saturn, "uranus" to AB.Uranus, "neptune" to AB.Neptune, "pluto" to AB.Pluto)
        /** When each one was launched, and roughly when it's expected to come down. */
        private val LIFE = mapOf("iss" to doubleArrayOf(-406.0, 11323.0), "tiangong" to doubleArrayOf(7788.0, 14000.0), "hubble" to doubleArrayOf(-3539.0, 13500.0))
        val FLIP = setOf("m701", "m702", "m703", "m704", "m705", "m715", "m801")
        /** Poles and starting angles that somebody has measured: RA, Dec, W0, and degrees a day. */
        val AXES = mapOf("ceres" to doubleArrayOf(291.42, 66.76, 170.65, 952.1532), "vesta" to doubleArrayOf(309.03, 42.23, 285.39, 1617.3329), "eros" to doubleArrayOf(11.35, 17.22, 326.07, 1639.38865), "itokawa" to doubleArrayOf(90.53, -66.3, 0.0, 712.143), "ida" to doubleArrayOf(168.76, -87.12, 274.05, 1864.628), "gaspra" to doubleArrayOf(9.47, 26.7, 83.67, 1226.9114), "lutetia" to doubleArrayOf(52.0, 12.0, 94.0, 1057.7515), "steins" to doubleArrayOf(91.0, -62.0, 321.76, 1428.09917), "pallas" to doubleArrayOf(33.0, -3.0, 38.0, 1105.8036), "bennu" to doubleArrayOf(85.65, -60.17, 0.0, 2011.0), "ryugu" to doubleArrayOf(96.4, -66.4, 0.0, 1132.0), "67p" to doubleArrayOf(69.54, 64.11, 114.69, 696.543884), "haumea" to doubleArrayOf(285.1, -10.6, 0.0), "quaoar" to doubleArrayOf(259.8, 53.5, 0.0), "chariklo" to doubleArrayOf(151.03, 41.81, 0.0), "psyche" to doubleArrayOf(34.0, -8.0, 0.0), "didymos" to doubleArrayOf(78.0, -71.6, 0.0))
        val ROCKS = arrayOf("r_castalia", "r_golevka", "r_bacchus", "r_steins", "r_gaspra", "r_lutetia", "r_mathilde", "r_geographos", "r_iris", "r_elektra", "r_eugenia", "r_interamnia", "r_juno", "r_halley", "r_apophis", "r_pallas")
        val CLS = arrayOf("Main belt asteroid", "Inner belt asteroid", "Outer belt asteroid", "Mars-crossing asteroid", "Near-Earth asteroid (Apollo)", "Near-Earth asteroid (Aten)", "Near-Earth asteroid (Amor)", "Asteroid inside Earth's orbit", "Trojan asteroid of Jupiter", "Centaur", "Kuiper Belt object", "Asteroid", "Asteroid on an open path", "Comet", "Comet", "Comet", "Comet", "Comet", "Comet", "Comet", "Comet", "Visitor from another star")
        val OWNERS = mapOf("US" to "United States", "PRC" to "China", "CIS" to "Russia", "UK" to "United Kingdom", "JPN" to "Japan", "IND" to "India", "ESA" to "European Space Agency", "FR" to "France", "GER" to "Germany", "CA" to "Canada", "IT" to "Italy", "SES" to "SES (Luxembourg)", "ITSO" to "Intelsat", "EUTE" to "Eutelsat", "SPN" to "Spain", "SKOR" to "South Korea", "ISRA" to "Israel", "ARGN" to "Argentina", "BRAZ" to "Brazil", "AUS" to "Australia", "TURK" to "Turkey", "UAE" to "United Arab Emirates", "FIN" to "Finland", "GLOB" to "Globalstar", "IRID" to "Iridium", "ORB" to "ORBCOMM", "O3B" to "O3b Networks", "EUME" to "EUMETSAT", "NETH" to "Netherlands", "NOR" to "Norway", "SWED" to "Sweden", "INDO" to "Indonesia", "SAUD" to "Saudi Arabia", "THAI" to "Thailand", "MEX" to "Mexico", "TBD" to "Not stated")
        /** Which model, and how many meters across. */
        fun satLook(n: String): Pair<String, Double> = when { n.startsWith("STARLINK") -> "starlink" to 11.0; n.startsWith("LANDSAT") -> "landsat" to 9.7; n.startsWith("TERRA") -> "terra" to 6.8; n.startsWith("AQUA") -> "aqua" to 16.7; n.startsWith("GOES") -> "goes" to 15.0; n.startsWith("TDRS") -> "tdrs" to 21.0; n.startsWith("FGRST") || n.startsWith("FERMI") -> "fermi" to 15.0; n.startsWith("CXO") -> "chandra" to 19.5; n == "TESS" -> "tess" to 3.7; n.contains("FLOCK") || n.contains("LEMUR") || n.contains("SAT-") && n.length < 10 -> "cubesat" to .5; else -> "sat" to 9.0 }
        fun satStory(n: String): String = when { n.startsWith("STARLINK") -> "One of thousands of Starlink satellites that carry the internet. They fly about 550 km up and last around five years."; n.startsWith("ONEWEB") -> "One of more than 600 OneWeb satellites that carry the internet, about 1,200 km up, passing near the poles."; n.startsWith("NAVSTAR") || n.startsWith("GPS") -> "One of the GPS satellites. Your phone listens to at least four of them at once, and works out where it is from how late each one sounds."; n.startsWith("COSMOS") -> "One of a long line of Russian satellites that all share this name, whatever they're for."; n.startsWith("GALILEO") || n.startsWith("GSAT0") -> "One of Europe's Galileo satellites, which tell phones and ships where they are."; n.startsWith("BEIDOU") -> "One of China's BeiDou satellites, which tell phones and ships where they are."; n.startsWith("IRIDIUM") -> "One of the Iridium satellites, which let a telephone work anywhere on Earth, even at the poles."; n.startsWith("NOAA") || n.startsWith("GOES") || n.startsWith("METEOSAT") || n.startsWith("METEOR") || n.startsWith("HIMAWARI") || n.startsWith("FENGYUN") -> "A weather satellite. Much of what you hear in a forecast starts up here."; n.startsWith("INTELSAT") || n.startsWith("EUTELSAT") || n.startsWith("SES") || n.startsWith("ASTRA") || n.startsWith("GALAXY") -> "A television and telephone satellite. At this height it keeps exact pace with the turning Earth, so it seems to hang still in the sky."; n.startsWith("FLOCK") -> "One of a flock of shoebox-sized cameras that photograph nearly all the land on Earth every day."; n.contains("KUIPER") || n.startsWith("LEO-") -> "One of Amazon's satellites for carrying the internet."; else -> "One of more than 15,000 working satellites going around Earth." }
    }
}
