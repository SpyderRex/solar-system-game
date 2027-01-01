package com.spyderrex.solarsystem.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import com.spyderrex.solarsystem.gl.Options
import com.spyderrex.solarsystem.gl.Pix
import com.spyderrex.solarsystem.gl.Renderer
import com.spyderrex.solarsystem.sim.*
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.math.*

/** What the player sees on the glass, copied out of the game a dozen times a second. */
class Hud(val mode: Mode = Mode.ORBIT, val near: Body? = null, val km: Double = 0.0, val ratio: Double = 0.0, val speed: Double = 0.0, val t: Double = 0.0, val rate: Double = 1.0, val paused: Boolean = false, val target: Body? = null, val targetKm: Double = 0.0, val trip: Body? = null, val left: Double = 0.0, val zoom: Double = 1.0, val fps: Int = 0, val pace: Double = 0.0)
enum class Page { NONE, PROFILE, ATLAS, MAP, TOURS, LIGHT, TIME, LOG, SETTINGS }

class GameVM(private val app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("solar", 0); private val bg = Executors.newFixedThreadPool(2) { r -> Thread(r).apply { priority = Thread.MIN_PRIORITY + 1 } }
    var ready by mutableStateOf(false); private set; var failed by mutableStateOf<String?>(null)
    lateinit var w: World; lateinit var f: Flight; lateinit var r: Renderer; val opt = Options()
    var hud by mutableStateOf(Hud()); var page by mutableStateOf(Page.NONE); var shown by mutableStateOf<Body?>(null); var card by mutableStateOf<Body?>(null); private var closed: Body? = null
    var note by mutableStateOf<String?>(null); private var noteAt = 0L
    val seen = mutableStateListOf<String>(); var tour by mutableStateOf<Tour?>(null); var stop by mutableStateOf(0); var place by mutableStateOf<Place?>(null)
    var atlasGroup: String? = null
    var options by mutableStateOf(0); var satNews by mutableStateOf<String?>(null); val sound = Sound(app)

    init {
        Fmt.miles = prefs.getBoolean("miles", java.util.Locale.getDefault().country.let { it == "US" || it == "LR" || it == "MM" || it == "" }); opt.names = prefs.getBoolean("names", true); opt.orbits = prefs.getBoolean("orbits", true); opt.dots = prefs.getBoolean("dots", true); opt.figures = prefs.getBoolean("figures", false); opt.ship = prefs.getBoolean("ship", true); opt.clouds = prefs.getBoolean("clouds", true); opt.places = prefs.getBoolean("places", true); opt.satellites = prefs.getBoolean("satellites", true); opt.starNames = prefs.getBoolean("starNames", false)
        val mem = android.app.ActivityManager.MemoryInfo().also { (app.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(it) }; opt.map = prefs.getInt("map", if (mem.totalMem > 5.5e9) 4096 else if (mem.totalMem > 2.5e9) 2048 else 1024); sound.on = prefs.getBoolean("sound", true); seen.addAll(prefs.getStringSet("seen", emptySet())!!)
        thread(name = "load", priority = 7) { try {
            val a = app.assets; w = World { a.open(it) }; w.set((System.currentTimeMillis() / 86400000.0) - 10957.5 + DT); f = Flight(w); for (b in w.bodies) w.pos(b); f.start(); r = Renderer(f, { a.open(it) }, ::load, bg, opt); java.io.File(app.filesDir, "sats.tle").let { if (it.exists()) try { w.sats.refresh(it.readText()) } catch (_: Exception) { } }
            f.onArrive = { t -> arrived(t) }; f.onWheel = { say("You take the wheel.") }; ready = true; if (seen.size < 2) say("Drag to go around, pinch to come closer. Tap a name, then Fly there. Or push the stick and fly it yourself.") } catch (e: Throwable) { failed = e.toString() } }
    }
    private fun load(n: String, most: Int): Pix? {
        val o = BitmapFactory.Options(); o.inJustDecodeBounds = true; app.assets.open("tex/$n").use { BitmapFactory.decodeStream(it, null, o) }; var k = 1; while (o.outWidth / k > most) k *= 2; val q = BitmapFactory.Options().apply { inSampleSize = k; inPreferredConfig = Bitmap.Config.ARGB_8888; inPremultiplied = false }
        val b = app.assets.open("tex/$n").use { BitmapFactory.decodeStream(it, null, q) } ?: return null; val d = ByteBuffer.allocateDirect(b.byteCount); b.copyPixelsToBuffer(d); d.position(0); return Pix(b.width, b.height, d).also { b.recycle() }
    }
    fun run(k: () -> Unit) { if (ready) r.post.add(k) }

    private var frame = 0; private var fps = 60.0
    /** From the drawing thread, after each picture. */
    fun after(dt: Double) {
        fps += (1 / max(dt, .001) - fps) * .05; sound.engine(if (f.mode == Mode.TRIP) 1.0 else f.thrust); if (frame++ % 5 != 0) return
        tune(); val n = f.near; val tg = f.target; val at = f.abs; val tp = f.trip; hud = Hud(f.mode, n, f.nearKm, f.nearRatio, f.speed, w.utc, f.rate, f.paused, tg, tg?.let { b -> w.pos(b)?.let { (it - at).len() - b.mean } } ?: 0.0, tp?.to, if (tp != null) f.left else 0.0, r.zoom, fps.roundToInt(), tp?.pace ?: 0.0); fastest = f.fastest
        val close = f.nearRatio < (if (n.craft) 60.0 else if (n.kind == Kind.STAR) 40.0 else 30.0); if (close && f.mode != Mode.TRIP) { if (card !== n && closed !== n) card = n; if (f.nearRatio < 14 || n.craft) visit(n) } else if (f.mode != Mode.ORBIT || !close) { if (f.mode == Mode.TRIP || !close) { card = null; closed = null } }
        if (note != null && System.currentTimeMillis() - noteAt > 9000) note = null
    }
    /** The size of the picture, as a share of the screen. It shrinks by itself when a phone can't keep up. */
    @Volatile var share = 1f; var resize: ((Float) -> Unit)? = null; private var slow = 0; private var calm = 0
    private fun tune() { if (calm > 0) { calm--; return }; if (fps < 38) slow++ else slow = max(0, slow - 2); if (slow > 24) { slow = 0; calm = 36; if (r.oct > 2f) r.oct -= 1f else if (share > .5f) { share = (share * .82f).coerceAtLeast(.5f); resize?.invoke(share) } } }
    private fun visit(b: Body) { if (b.id !in seen) { seen.add(b.id); prefs.edit().putStringSet("seen", seen.toSet()).apply(); if (seen.size > 1 && tour == null) say("New in your log: ${b.name}") } }
    fun say(s: String) { note = s; noteAt = System.currentTimeMillis() }
    private fun arrived(t: Flight.Trip) { val d = t.dist; noTrip = null; if (t.pace > 0) say("You've arrived. That was ${Light.wait(d / t.pace)} at ${if (t.pace == LIGHT) "the speed of light" else "Voyager's speed"}.") else if (d > 3e6) say("That trip took you ${Fmt.time(t.total)}. Light takes ${Light.wait(d / LIGHT)}. Voyager 1 would take ${Light.wait(d / 16.9)}.") }

    fun go(b: Body) { page = Page.NONE; place = null; tour = null; if (b.small >= 0 || b.sat >= 0 || true) run { if (!f.canGo(b)) say("${b.name} isn't there on this date. Turn the clock to when it was flying.") else f.go(b) } }
    @Volatile var fastest = 0.0
    /** Everything off the glass but the view. A tap brings it back. */
    var clean by mutableStateOf(false); var noCircle by mutableStateOf<Body?>(null); var noTrip by mutableStateOf<Body?>(null)
    fun ride(b: Body, kms: Double) { page = Page.NONE; tour = null; noTrip = null; run { if (f.canGo(b)) f.go(b, kms) } }
    fun drop() { run { f.target = null } }
    fun aim(b: Body) { run { f.target = b } }
    fun profile(b: Body) { shown = b; page = Page.PROFILE }
    fun hideCard() { closed = card; card = null }
    fun save(k: String, v: Boolean) { prefs.edit().putBoolean(k, v).apply(); options++ }
    fun quality(n: Int) { opt.map = n; prefs.edit().putInt("map", n).apply(); options++; say("New maps load as you move. Close and reopen the app to see every world that way.") }
    fun setTime(utc: Double) { run { w.set((utc + DT).coerceIn(Flight.T0, Flight.T1)) } }
    fun now() { setTime(System.currentTimeMillis() / 86400000.0 - 10957.5); run { f.rate = 1.0; f.paused = false } }
    fun faster(d: Int) { run { val i = RATES.indexOfFirst { it >= abs(f.rate) * .99 }.coerceAtLeast(0); val sg = if (f.rate < 0) -1 else 1; f.rate = sg * RATES[(i + d).coerceIn(0, RATES.size - 1)]; f.paused = false } }

    fun startTour(t: Tour) { if (t.stops[0].day == null) now(); tour = t; stop = 0; page = Page.NONE; play() }
    fun next(d: Int) { val t = tour ?: return; val n = stop + d; if (n >= t.stops.size) { tour = null; run { f.rate = 1.0 }; return }; stop = max(0, n); play() }
    private fun play() { val s = tour!!.stops[stop]; run { f.rate = 1.0; f.paused = false; if (s.day != null) { val u = if (s.day == Tours.NOW) System.currentTimeMillis() / 86400000.0 - 10957.5 else s.day; w.set(u + DT); for (b in w.bodies) w.pos(b) }; val b = w.byId[s.body]!!; if (s.day != null && s.day != Tours.NOW || (f.target === b && f.mode == Mode.ORBIT)) { f.put(b); f.target = b; if (s.far > 0) { val a = f.surface(b, f.p.unit()) / b.big; f.pinch((f.far - a) / max(1e-9, s.far - a)) }; if (s.side != null) { val u = -(w.pos(b)!!); f.az = atan2(u.y, u.x) + Math.toRadians(s.side) ; f.el = .12 } } else f.go(b); f.rate = s.rate; f.trip?.let { } } }

    fun refreshSatellites() { if (satNews == "…") return; val last = prefs.getLong("satAt", 0); if (System.currentTimeMillis() - last < 2 * 3600_000L) { satNews = "They were updated less than two hours ago. CelesTrak asks us to wait."; return }; satNews = "…"; thread { satNews = try { val c = URL("https://celestrak.org/NORAD/elements/gp.php?GROUP=active&FORMAT=tle").openConnection() as HttpURLConnection; c.connectTimeout = 15000; c.readTimeout = 60000; c.setRequestProperty("User-Agent", "SolarExploration/0.2"); val s = c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }; if (!s.contains("\n1 ")) "CelesTrak has nothing newer yet. Try again later." else { prefs.edit().putLong("satAt", System.currentTimeMillis()).apply(); java.io.File(app.filesDir, "sats.tle").writeText(s); run { val n = w.sats.refresh(s); satNews = "Updated ${Fmt.n(n.toDouble())} satellites." }; "Almost done…" } } catch (e: Exception) { "Couldn't reach CelesTrak. Check your connection and try again." } } }
    override fun onCleared() { sound.stop(); bg.shutdownNow() }
    companion object { val RATES = listOf(1.0, 60.0, 600.0, 3600.0, 21600.0, 86400.0, 604800.0, 2592000.0); fun rateName(r: Double): String { val a = abs(r); val s = when { a < 2 -> "Real time"; a < 61 -> "1 minute a second"; a < 601 -> "10 minutes a second"; a < 3601 -> "1 hour a second"; a < 21601 -> "6 hours a second"; a < 86401 -> "1 day a second"; a < 604801 -> "1 week a second"; else -> "1 month a second" }; return if (r < 0) "$s, backward" else s } }
}

/** A quiet hum, and the engines. */
class Sound(private val app: Application) {
    private var music: android.media.MediaPlayer? = null; private var eng: android.media.MediaPlayer? = null; @Volatile var on = true; @Volatile private var playing = false; private var vol = 0f
    private fun make(id: Int) = android.media.MediaPlayer.create(app, id)?.apply { isLooping = true; setVolume(0f, 0f) }
    fun play() { if (!on || playing) return; try { if (music == null) music = make(com.spyderrex.solarsystem.R.raw.space); if (eng == null) eng = make(com.spyderrex.solarsystem.R.raw.engine); music?.setVolume(.5f, .5f); music?.start(); eng?.start(); playing = true } catch (_: Exception) { } }
    fun pause() { playing = false; try { music?.pause(); eng?.pause() } catch (_: Exception) { } }
    fun engine(k: Double) { if (!playing) return; val v = (.03f + .34f * k.toFloat()).coerceIn(0f, .4f); if (abs(v - vol) > .012f) { vol += (v - vol) * .3f; try { eng?.setVolume(vol, vol) } catch (_: Exception) { } } }
    fun stop() { playing = false; music?.release(); eng?.release(); music = null; eng = null }
}
