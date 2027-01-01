package com.spyderrex.solarsystem.sim

/** A place on a tour: where, when (if it matters), what to say, and how fast time should run while you look. */
class Stop(val body: String, val text: String, val day: Double? = null, val rate: Double = 1.0, val far: Double = 0.0, val side: Double? = null)
class Tour(val name: String, val about: String, val stops: List<Stop>)

object Tours {
    private fun d(y: Int, m: Int, d: Int, h: Double = 12.0) = Fmt.days(y, m, d, h)
    val all = listOf(
        Tour("The grand tour", "From the Sun to Pluto, one stop at each world.", listOf(
            Stop("sun", "Begin where all the light comes from. A hundred and nine Earths would fit in a row across it."),
            Stop("mercury", "The smallest planet, and the quickest. By day it's hot enough here to melt lead. By night, nothing holds the heat in."),
            Stop("venus", "Nearly Earth's twin, under clouds of acid. Turn off Clouds in Settings to see the ground that radar found beneath them."),
            Stop("earth", "Home. The specks around it are real satellites, each where it really is."),
            Stop("moon", "As far as anyone has ever gone. Come down low and look for the places where people landed."),
            Stop("mars", "A cold desert with dry river beds, and the tallest volcano anybody knows of."),
            Stop("ceres", "The largest thing in the asteroid belt. The belt is mostly empty: you could fly through it all day and never see a rock."),
            Stop("jupiter", "More than twice as heavy as all the other planets together. Look for its four big moons. Galileo saw them in 1610, and worked out that not everything goes around the Earth."),
            Stop("saturn", "The rings are wider than twenty Earths, and in most places about as thick as a house."),
            Stop("uranus", "It rolls around the Sun on its side. Only one spacecraft has ever been here, for a few hours, in 1986."),
            Stop("neptune", "It was found with a pencil: somebody did the arithmetic, and pointed at the sky."),
            Stop("pluto", "A small world with a heart of frozen nitrogen. The Sun is only a bright star from here. Its light left it more than five hours ago."))),
        Tour("Where life might be", "Worlds with water underneath.", listOf(
            Stop("earth", "The only place we're sure of. Wherever there's water here, something lives in it."),
            Stop("mars", "Three billion years ago there were lakes here. Perseverance is collecting pieces of an old river delta."),
            Stop("m502", "Europa: under that cracked ice is an ocean with twice as much water as all of ours. Europa Clipper arrives in 2030."),
            Stop("m503", "Ganymede, the largest moon of all, also hides an ocean, far down between two layers of ice."),
            Stop("m602", "Enceladus sprays its ocean out into space through cracks at the south pole. Cassini flew through the spray, and tasted salt."),
            Stop("m606", "Titan has rain, rivers and seas, but they're made of something like lighter fluid. If anything lives there, it isn't like us."),
            Stop("ceres", "Even here, salty water seeped up not long ago. It left those bright spots."))),
        Tour("With Voyager 2", "Four planets in twelve years, on the days it was really there.", listOf(
            Stop("cvoyager2", "July 9, 1979. It left Earth two years ago, and that's Jupiter ahead. The planets won't be lined up like this again until about 2150.", d(1979, 7, 9, 22.5), 60.0),
            Stop("cvoyager2", "August 26, 1981, just past Saturn. Its camera platform is about to jam.", d(1981, 8, 26, 4.0), 60.0),
            Stop("cvoyager2", "January 24, 1986. The only visit Uranus has ever had.", d(1986, 1, 24, 18.0), 60.0),
            Stop("cvoyager2", "August 25, 1989, over the north pole of Neptune. Triton, in a few hours, is the last thing it will ever see up close.", d(1989, 8, 25, 4.0), 60.0),
            Stop("cvoyager2", "And now. It's out between the stars, still calling home with a transmitter about as strong as a refrigerator light.", NOW))),
        Tour("Small and strange", "The oddest shapes in the sky.", listOf(
            Stop("arrokoth", "The farthest thing anyone has visited: two lumps that bumped together, slowly, four billion years ago, and stuck."),
            Stop("haumea", "An egg the width of a continent, spinning so fast that it's nearly coming apart. It has a ring."),
            Stop("m607", "Hyperion, a giant sponge that tumbles so wildly that nobody can say which way it'll face next month."),
            Stop("m618", "Pan lives in a gap in Saturn's rings, and has swept up enough of them to look like a ravioli."),
            Stop("kleopatra", "An iron dog bone, as long as New Jersey, with two small moons."),
            Stop("67p", "A comet shaped like a rubber duck. We've landed on it. It smells terrible."),
            Stop("itokawa", "A heap of gravel as long as five football fields. A Japanese spacecraft brought some of it home."),
            Stop("oumuamua", "It came from another star, went around the Sun once, and left. This shape is our best guess. Nobody will ever get a better look."))),
        Tour("Things people sent", "What we've put up here, at its real size and in its real place.", listOf(
            Stop("iss", "About as big as a football field, and somebody has been living in it since November 2000."),
            Stop("hubble", "It's been looking farther than anything before it since 1990."),
            Stop("cjameswebb", "A mirror of gold, kept in the shade by five sheets of plastic, four times as far away as the Moon."),
            Stop("clunarreconnaissanceorbiter", "It photographs the Moon so sharply that you can see the astronauts' footpaths."),
            Stop("cteslaroadster", "Yes, really."),
            Stop("cparkersolarprobe", "The fastest thing we've ever made, and the closest to the Sun."),
            Stop("cvoyager1", "The farthest thing we've ever made. Turn around: that one bright star is everybody you know."))),
        Tour("Days to remember", "The clock moves for these. They're worked out from the real orbits.", listOf(
            Stop("earth", "August 2, 2027. The Moon's shadow crosses Egypt, and day turns to night for more than six minutes near Luxor.", d(2027, 8, 2, 8.6), 600.0, 3.0, 8.0),
            Stop("moon", "December 31, 2028: the Moon goes into Earth's shadow on New Year's Eve. That red is the light of every sunrise and sunset on Earth at once.", d(2028, 12, 31, 15.2), 600.0, 3.0, 8.0),
            Stop("apophis", "April 13, 2029. Apophis, as wide as four football fields, goes by lower than some satellites. It won't hit. About two billion people could see it with their own eyes.", d(2029, 4, 13, 21.3), 60.0),
            Stop("atlas3i", "October 29, 2025. A comet from another star, as near to the Sun as it will ever be.", d(2025, 10, 29), 3600.0, 60000.0),
            Stop("halley", "July 2061. Halley's Comet is back. Some of the people who see it will have seen it in 1986, and a few may remember 1910 being talked about.", d(2061, 7, 26), 3600.0, 60000.0),
            Stop("saturn", "And back to the present, and a good place to end.", NOW))))
    /** Means: whatever today is. */
    const val NOW = -999999.0
}
