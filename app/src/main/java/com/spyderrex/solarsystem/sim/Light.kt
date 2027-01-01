package com.spyderrex.solarsystem.sim

import kotlin.math.*

/** The truth about speed: what real ships do, what light does, and what happens to clocks in between. */
object Light {
    class Ride(val name: String, val note: String, val kms: Double)
    val rides = listOf(
        Ride("A car on the highway", "with no stops", 0.026822), Ride("A jetliner", "at cruising speed", 0.25),
        Ride("Apollo", "the fastest people have ever gone", 11.08), Ride("Voyager 1", "leaving the solar system right now", 16.9),
        Ride("Parker Solar Probe", "the fastest thing ever made, falling past the Sun", 192.2), Ride("A tenth of light speed", "nobody knows how to build this yet", LIGHT / 10), Ride("Light", "the fastest anything can go", LIGHT))
    /** How much slower a moving clock runs. */
    fun gamma(beta: Double) = 1 / sqrt(1 - beta * beta)
    /** Energy to get a 100-ton ship up to this speed, next to all the energy people use in a year (about 6.2e20 joules). */
    fun worldYears(beta: Double): Double { val g = gamma(beta); val k = if (beta < .01) beta * beta / 2 else g - 1; return k * 1e5 * 299792458.0 * 299792458.0 / 6.2e20 }
    /** Seconds a year that gravity holds back a clock on the surface, next to one far out in space. */
    fun heavy(b: Body) = if (b.gm > 0) b.gm / (b.mean * LIGHT * LIGHT) * 365.25 * DAY else 0.0
    /** A wait, said the way people say it. */
    fun wait(s: Double): String { fun p(n: Long, u: String) = "$n $u${if (n == 1L) "" else "s"}"
        val a = max(0.0, s); return when {
        a < 10 -> String.format(java.util.Locale.US, "%.1f seconds", a); a < 60 -> p(a.roundToLong(), "second"); a < 3600 -> { val t = a.roundToLong(); p(t / 60, "minute") + (if (t % 60 > 0) " " + p(t % 60, "second") else "") }
        a < DAY -> { val t = (a / 60).roundToLong(); p(t / 60, "hour") + (if (t % 60 > 0) " " + p(t % 60, "minute") else "") }; a < 365.25 * DAY -> { val t = (a / 3600).roundToLong(); p(t / 24, "day") + (if (t % 24 > 0 && t < 240) " " + p(t % 24, "hour") else "") }
        else -> { val y = a / DAY / 365.25; if (y < 20) { val m = (y * 12).roundToLong(); p(m / 12, "year") + (if (m % 12 > 0) " " + p(m % 12, "month") else "") } else Fmt.g(y) + " years" } } }
    val speeds = doubleArrayOf(.0001, .001, .01, .1, .25, .5, .75, .9, .99, .999, .9999, .999999)
    fun percent(b: Double) = when { b < .0099 -> Fmt.n(b * 100, if (b < .0009) 2 else 1); b < .9 -> Fmt.n(b * 100); else -> String.format(java.util.Locale.US, "%.4f", b * 100).trimEnd('0').trimEnd('.') } + "% of light speed"
}
