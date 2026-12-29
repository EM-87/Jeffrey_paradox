package com.em87.weirdclock

import android.content.SharedPreferences
import android.view.MotionEvent
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.em87.weirdclock.TrailerStudio.Companion.at
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The trailer's shots, by their numbers in the song's beat map or by what
 * they are of: what is on the stage, how it is dressed, and what its clock
 * says when. How they are filmed is [TrailerStudio]'s. Asked for, and not
 * otherwise:
 *
 *     TRAILER=13,14,3 TRAILER_MAP=beats.json TRAILER_INTO=takes ./gradlew :app:testDebugUnitTest --tests '*TrailerTest'
 *
 * The screen is one of 1080 by 1920 with the dots of the phone the app is
 * tried on: 412 by 732 of Android's points come to a dot more each way, and
 * the last of each is off the picture — see [TrailerStudio.open].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TrailerTest {

    private val wanted: List<String> =
        System.getenv(TrailerStudio.WANTED).orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

    private lateinit var studio: TrailerStudio
    private lateinit var shots: List<TrailerStudio.Shot>

    @Before
    fun light() {
        assumeTrue("no take is asked for", wanted.isNotEmpty())
        PhoneZone.move("Europe/Madrid")
        SpringsForTest.fresh()
        TrailerStudio.byHand()
        shots = TrailerStudio.shots(File(System.getenv(TrailerStudio.MAP)))
        studio = TrailerStudio(File(System.getenv(TrailerStudio.INTO)).apply { mkdirs() })
        // Nothing is fetched on this stage. What there is of the weather was brought.
        LiveCloudStore.fetch = LiveCloudStore.Fetch { null }
        val none = DailyImageStore.Fetch { null }
        CloudStore.fetch = CloudStore.Fetch { null }
        PhotoStore.fetch = none
        NightLightStore.fetch = none
        WeatherStore.fetch = WeatherStore.Fetch { null }
        KpStore.fetch = WeatherStore.Fetch { null }
    }

    @After
    fun dark() {
        TimeKeeper.standingAtForTest = null
        PhoneZone.goHome()
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext()).edit().clear().commit()
    }

    @Test
    fun film() {
        for (one in wanted) take(shots.first { it.scene == one || (it.number > 0 && "${it.number}" == one) })
    }

    private fun take(shot: TrailerStudio.Shot) {
        when (shot.scene) {
            "day_to_night_same_time" -> dayToNight(shot)
            "earth_zoom_in" -> zoomIn(shot)
            "earth_polar_aurora" -> aurora(shot, fromThePole = true)
            "orrery_rewind" -> rewind(shot)
            "sundial" -> sundial(shot)
            "hourglass_running" -> sand(shot)
            "digital_flip_cards" -> flips(shot)
            "countdown_running" -> countdown(shot)
            "stopwatch_hemispheric_running" -> stopwatch(shot)
            "weather_card" -> weather(shot)
            "orrery_alignment" -> inLine(shot)
            "hands_fall" -> breaking(shot)
            "name_card" -> burst(shot, "classic", night = true)
            "globe_drag_with_finger" -> byHand(shot)
            "earth_aurora_from_sweden" -> aurora(shot, fromThePole = false)
            else -> burst(shot, shot.scene, shot.night)
        }
    }

    // ------------------------------------------------------------- the beat

    /**
     * A clock that ticks on the snare: a second of it goes by in fifteen
     * sixteenths of one, which is from one stroke to the next, and it says
     * [hour] from the last stroke there is before the shot, or as it begins.
     */
    private fun onTheSnare(shot: TrailerStudio.Shot, hour: Long): (Double) -> Long {
        val stroke = FIRST_STROKE + Math.floor((shot.from - FIRST_STROKE) / STROKE + 0.01) * STROKE
        return { song -> hour + ticked(song - stroke) }
    }

    /** What the clock that ticks on the snare has gone on by, [song] seconds after a stroke. */
    private fun ticked(song: Double): Long = Math.floor(song * PACE * 1000.0 + STROKE_SLACK_MS).toLong()

    // ------------------------------------------------------------- the burst

    /**
     * One look of the dial for each stroke of the snare, all of them the same
     * dial at the same size with something else on: and a clock that goes
     * from one to the next without starting again, so that its hand jumps as
     * the picture does.
     */
    private fun burst(shot: TrailerStudio.Shot, look: String, night: Boolean) {
        val dress = LOOKS[look] ?: error("no such look: $look")
        val soft = look == "soft_dali"
        val stage = studio.open(Face.ANALOG, if (soft) DALI + burstClock(shot.from) - CHRISTMAS_EVE else burstClock(shot.from), night, dress = dress)
        // The dial that has gone soft goes soft by degrees, from when it is looked at.
        if (soft) repeat(160) { studio.pass(96); studio.draw(stage.app) }
        studio.film(shot, stage, clock = { song -> burstClock(song) + if (soft) DALI - CHRISTMAS_EVE else 0L }) {
            // Soft, it is drawn off a sheet it takes afresh now and then: for a film, every time.
            if (soft) studio.put(stage.app.clockForTest(), "dialStale", true)
            if (soft) studio.put(stage.app.clockForTest(), "sheetWholeAt", 0L)
        }
        studio.strike(stage)
    }

    /** The hour there is at [song] seconds into the song, from the burst on: ten past ten on its first stroke. */
    private fun burstClock(song: Double): Long = at(2026, 12, 24, 10, 10) + ticked(song - FIRST_STROKE)

    // --------------------------------------------------------- one by one

    /**
     * The same dial at ten past ten in the morning and at ten past ten at
     * night. The hands stand, and it is the light that goes: a second of
     * day, the day's picture going down to the night's as light does, and
     * the paint on the hands coming up out of the dark as an eye gets used
     * to it.
     */
    private fun dayToNight(shot: TrailerStudio.Shot) {
        fun picture(hour: Int, dark: Boolean, lume: Boolean): IntArray {
            val stage = studio.open(Face.ANALOG, at(2026, 12, 24, hour, 10), dark) { putBoolean(Prefs.LUME, lume) }
            return studio.pixels(studio.draw(stage.app)).also { studio.strike(stage) }
        }
        val day = picture(10, dark = false, lume = false)
        val dark = picture(22, dark = true, lume = false)
        val glowing = picture(22, dark = true, lume = true)
        studio.blend(shot, day, dark, glowing) { song -> eased((song - shot.from - 1.0) / 1.4) to eased((song - shot.from - 1.9) / 1.2) }
    }

    private fun sundial(shot: TrailerStudio.Shot) {
        // Half an hour to the second: a shadow is not seen to go otherwise.
        val noon = at(2026, 12, 24, 12, 0)
        val stage = studio.open(Face.SUNDIAL, noon, shot.night)
        studio.film(shot, stage, clock = { song -> noon + hurried(song - shot.from) })
        studio.strike(stage)
    }

    private fun sand(shot: TrailerStudio.Shot) {
        val clock = onTheSnare(shot, at(2026, 12, 24, 10, 10))
        val stage = studio.open(Face.SUNDIAL, clock(shot.from), shot.night)
        stage.app.goToForTest(Card.HOURGLASS)
        stage.app.startCountdownForTest(60_000L)
        for (step in 0 until 240) { studio.pass(96); studio.draw(stage.app) }
        studio.film(shot, stage, clock = clock)
        studio.strike(stage)
    }

    /** Every card of it but one turns on the cut, from a second before ten past ten, and then one to a stroke. */
    private fun flips(shot: TrailerStudio.Shot) {
        val clock = onTheSnare(shot, at(2026, 12, 24, 10, 10))
        val stage = studio.open(Face.DIGITAL, clock(shot.from - 0.5), shot.night) {
            putString(Prefs.DIGIT_STYLE, Prefs.DIGITS_CARD).putBoolean(Prefs.DIGITAL_SECONDS, true)
        }
        studio.film(shot, stage, clock = clock)
        studio.strike(stage)
    }

    /** Counting down on the stroke, with ten seconds to go as the shot begins: a dial with hands, between two screens. */
    private fun countdown(shot: TrailerStudio.Shot) {
        val clock = onTheSnare(shot, at(2026, 12, 24, 10, 10))
        val stage = studio.open(Face.ANALOG, clock(shot.from), shot.night)
        stage.app.goToForTest(Card.REVERSE)
        studio.pass(1500)
        stage.app.windCountdownForTest(COUNT_FROM_MS)
        studio.pass(1500)
        // Wound by hand it stands at what it was wound to; the lead is run in on top of that.
        (hidden(stage.app, "countdown") as Countdown).setTo(COUNT_FROM_MS + LEAD_MS)
        checkNotNull(stage.app.countdownForTest()).onChronoStartStop?.invoke()
        studio.film(shot, stage, pace = PACE, clock = clock)
        studio.strike(stage)
    }

    /** The globe's own stopwatch, three rings and a bar, some way into whatever it is timing. */
    private fun stopwatch(shot: TrailerStudio.Shot) {
        val clock = onTheSnare(shot, at(2026, 12, 24, 10, 10))
        val stage = studio.open(Face.HEMISPHERE, clock(shot.from))
        stage.app.goToForTest(Card.STOPWATCH)
        studio.pass(1500)
        (hidden(stage.app, "stopwatch") as Chronograph).restore(TIMED_MS - LEAD_MS, 0L, false)
        (hidden(stage.app, "stopwatchClockView") as ClockView).onChronoStartStop?.invoke()
        studio.film(shot, stage, pace = PACE, clock = clock)
        studio.strike(stage)
    }

    private fun hidden(app: MainActivity, name: String): Any? =
        MainActivity::class.java.getDeclaredField(name).run { isAccessible = true; get(app) }

    /** A Christmas Eve made up for it, as the card is opened: four degrees, rain by the evening, snow in the night and sun after. */
    private fun weather(shot: TrailerStudio.Shot) {
        val clock = onTheSnare(shot, at(2026, 12, 24, 10, 10))
        val stage = studio.open(Face.ANALOG, clock(shot.from), shot.night) { putBoolean(Prefs.WEATHER, true) }
        fun agreed(value: Double) = Weather.Agreed(value, Weather.Trust.AGREED)
        val now = at(2026, 12, 24, 10, 10)
        val sky = Weather.Sky(agreed(4.0), agreed(1009.0), agreed(55.0), agreed(0.0), agreed(17.0), false, 3, now)
        val hours = (1..WeatherStore.FORECAST_HOURS).map { h ->
            val warmth = 4.5 + 3.5 * Math.cos((10 + h - 15) / 24.0 * 2 * Math.PI) + 0.9 * Math.sin(h / 24.0)
            val wet = if (h in 6..15) 0.5 + 1.8 * Math.sin((h - 5) / 11.0 * Math.PI) else if (h in 62..69) 0.6 else 0.0
            val cloud = if (h < 18) 55.0 + 4.0 * h else if (h in 58..72) 90.0 else 18.0
            Weather.AgreedHour(at(2026, 12, 24, 10, 0) + h * 3_600_000L, agreed(warmth), agreed(cloud.coerceAtMost(100.0)), agreed(wet), false)
        }
        fun dress() = checkNotNull(stage.app.weatherCardForTest()).let {
            it.sky = sky
            it.hours = hours
            it.missing = WeatherCardView.Missing.NOTHING
        }
        dress()
        var open = false
        studio.film(shot, stage, clock = clock) { song ->
            if (!open && song >= shot.from - WEATHER_OPENS_BEFORE) {
                open = true
                stage.app.goToForTest(Card.WEATHER)
            }
            dress()
        }
        studio.strike(stage)
    }

    /** From nought to one with no jerk at either end. */
    private fun eased(t: Double): Double = t.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }

    // ------------------------------------------------------- the planetarium

    /**
     * The planetarium, wound off now by as much as [off] says as the song
     * goes, and as close as [zoom] says: at one there are all its planets,
     * and as near as it goes the year is on its rim.
     */
    private fun sky(shot: TrailerStudio.Shot, zoom: (Double) -> Float = { 1f }, off: (Double) -> Long) {
        val clock = onTheSnare(shot, at(2026, 12, 24, 10, 10))
        val stage = studio.open(Face.HEMISPHERE, clock(shot.from))
        stage.app.goToForTest(Card.CALENDAR)
        // It comes in whole and closes in on the year by itself: that is let go by.
        studio.pass(8000)
        val sky = checkNotNull(stage.app.orreryCardForTest())
        val near = ClockView::class.java.getDeclaredField("orreryZoom").apply { isAccessible = true }
        studio.film(shot, stage, clock = clock) { song ->
            near.setFloat(sky, zoom(song))
            sky.turnedBeside = off(song)
        }
        studio.strike(stage)
    }

    /**
     * Back through the years, slowly and then not: from today to a noon in
     * the Egypt of the pyramids, as the song climbs to where it falls — which
     * is where the shadow on the sundial comes in.
     */
    private fun rewind(shot: TrailerStudio.Shot) = sky(shot, { song ->
        1f + (Orrery.MAX_ZOOM - 1f) * (1 - eased((song - shot.from) / 1.4)).toFloat()
    }) { song ->
        val t = ((song - shot.from) / (shot.to - shot.from)).coerceAtLeast(0.0)
        -(REWOUND_YEARS * YEAR_MS * (Math.exp(REWIND_HASTE * t) - 1) / (Math.exp(REWIND_HASTE) - 1)).toLong()
    }

    /**
     * The six planets that were always known, coming into line: the
     * narrowest there is from the year 1000 to the year 3000 by the app's
     * own sums, twenty-two degrees of the sky, on the 27th of December of
     * 1503.
     */
    private fun inLine(shot: TrailerStudio.Shot) = sky(shot) { song ->
        val t = ((song - shot.from) / (shot.to - shot.from)).coerceIn(-0.3, 1.0)
        val left = (1 - t) * (1 - t)
        IN_LINE - at(2026, 12, 24, 10, 10) - (left * IN_LINE_DAYS * 86_400_000.0).toLong()
    }

    // ------------------------------------------------------------- the world

    /**
     * What the globe's clock says: Christmas Eve from seven in the evening
     * as the first of its shots begins, and on into the next without a
     * stop, at half an hour to the second. At the pace of a clock nothing
     * on it moves in four seconds. Or from another hour that evening, asked
     * for in [TrailerStudio.EVENING].
     */
    private fun evening(song: Double): Long = eveningFrom + hurried(song - shots.first { it.scene == "earth_zoom_in" }.from)

    private val eveningFrom: Long by lazy {
        val (h, m, s) = (System.getenv(TrailerStudio.EVENING) ?: "19:00:00").split(':').map { it.toInt() }
        at(2026, 12, 24, h, m, s)
    }

    private fun hurried(seconds: Double): Long = Math.round(seconds * 1800.0 * 1000.0)

    /** The world that evening, with its own clouds and its own aurora, seen as [view] has it. */
    private fun world(hour: Long, view: String, dress: SharedPreferences.Editor.() -> Unit = { }): Pair<TrailerStudio.Stage, HemisphereView> {
        cloudsOfTheDay()
        val stage = studio.open(Face.HEMISPHERE, hour) {
            putString(Prefs.HEMISPHERE_VIEW, view)
            putBoolean(Prefs.WEATHER, true).putString(Prefs.HEMISPHERE_CLOUDS_KIND, SatelliteClouds.Kind.LIVE.key)
            dress()
        }
        val world = checkNotNull(stage.app.hemisphereForTest())
        val night = christmasEve()
        world.lightsOn = { night }
        world.lights = night
        world.sunAt = 0.0
        return stage to world
    }

    /**
     * The aurora, from over the pole; or from the side, over the Baltic. The
     * oval is the app's own, off the index of how stirred up the earth's
     * field was that NOAA measured that day.
     */
    private fun aurora(shot: TrailerStudio.Shot, fromThePole: Boolean) {
        val clock = if (fromThePole) ::evening else { song -> at(2026, 12, 24, 19, 0) + hurried(song) }
        val (stage, world) = world(clock(shot.from), if (fromThePole) "north" else "here") {
            if (!fromThePole) putFloat(Prefs.LAST_LATITUDE, 64f).putFloat(Prefs.LAST_LONGITUDE, 20f)
        }
        studio.film(shot, stage, forgets = true, clock = clock) {
            world.zoom = 2f
            studio.inFocus(world)
        }
        studio.strike(stage)
    }

    /**
     * The clouds there were, hour by hour: the same mosaics of the weather
     * satellites the app wears when it is asked for them as they come,
     * which NOAA keeps for good in an open archive, laid as its map service
     * lays them. Put where the app looks for the hours it has fetched.
     */
    private fun cloudsOfTheDay() {
        val from = File(System.getenv(TrailerStudio.SKIES))
        val cache = ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir
        for (hour in 15..23) {
            val minute = CHRISTMAS_EVE_UTC / 60_000L + hour * 60
            File(from, "lw-2026-12-24-%02d.jpg".format(hour)).copyTo(File(cache, "live-$minute.jpg"), overwrite = true)
            File(from, "vis-2026-12-24-%02d.jpg".format(hour)).copyTo(File(cache, "live-$minute-v.jpg"), overwrite = true)
        }
    }

    /** Closing in on Spain by night, with the day going down over the ocean beside it. */
    private fun zoomIn(shot: TrailerStudio.Shot) {
        val (stage, world) = world(evening(shot.from), "here")
        studio.film(shot, stage, forgets = true, clock = ::evening) { song ->
            world.zoom = 1f + eased((song - shot.from + 0.5) / (shot.to - shot.from + 1.0)).toFloat()
            studio.inFocus(world)
        }
        studio.strike(stage)
    }

    /**
     * The world from over the pole taken by a finger and thrown, and what it
     * does by itself: it goes on, slows and comes home to now, a little past
     * and back. Then the other way, slower. The finger is drawn as a phone
     * draws one for whoever asks to see their touches.
     */
    private fun byHand(shot: TrailerStudio.Shot) {
        val evening = at(2026, 12, 24, 18, 0)
        val clock = { song: Double -> evening + ((song - shot.from) * 1000).toLong() }
        val (stage, world) = world(clock(shot.from), "north")
        val middleX = world.width / 2f
        val middleY = world.height / 2f
        val r = world.worldRadiusForTest()
        val place = IntArray(2).also { world.getLocationInWindow(it) }
        fun at(one: Touch, song: Double): Pair<Float, Float> {
            val a = Math.toRadians(one.degrees + one.over * eased((song - one.down) / (one.up - one.down) * 0.5) * 2.0)
            return middleX + (one.reach * r * Math.cos(a)).toFloat() to middleY + (one.reach * r * Math.sin(a)).toFloat()
        }
        var held: Touch? = null
        var downAt = 0L
        fun touch(what: Int, x: Float, y: Float) {
            val now = android.os.SystemClock.uptimeMillis()
            if (what == MotionEvent.ACTION_DOWN) downAt = now
            val event = MotionEvent.obtain(downAt, now, what, x, y, 0)
            world.dispatchTouchEvent(event)
            event.recycle()
        }
        val ink = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        studio.film(shot, stage, clock = clock, over = { song, canvas ->
            TOUCHES.firstOrNull { song in it.down - TOUCH_SHOWN..it.up + TOUCH_SHOWN }?.let { one ->
                val (x, y) = at(one, song.coerceIn(one.down, one.up))
                val seen = minOf(1.0, (song - one.down + TOUCH_SHOWN) / TOUCH_SHOWN, (one.up + TOUCH_SHOWN - song) / TOUCH_SHOWN)
                ink.color = android.graphics.Color.WHITE
                ink.alpha = (150 * seen).toInt()
                canvas.drawCircle(place[0] + x, place[1] + y, 46f, ink)
                ink.alpha = (70 * seen).toInt()
                canvas.drawCircle(place[0] + x, place[1] + y, 62f, ink)
            }
        }) { song ->
            val now = TOUCHES.firstOrNull { song >= it.down && song < it.up }
            if (now != null) at(now, song).let { (x, y) ->
                touch(if (held == null) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_MOVE, x, y)
            } else held?.let { one -> at(one, one.up).let { (x, y) -> touch(MotionEvent.ACTION_UP, x, y) } }
            held = now
            studio.inFocus(world)
        }
        studio.strike(stage)
    }

    /** A finger down at [down] and up at [up], in seconds: from [degrees] round the world's middle, clockwise from the right, over [over] more of them, [reach] of its radius out. */
    private class Touch(val down: Double, val up: Double, val degrees: Double, val over: Double, val reach: Double)

    /** The hands knocked off their axle, and what is left of them. */
    private fun breaking(shot: TrailerStudio.Shot) {
        val clock = onTheSnare(shot, at(2026, 12, 24, 10, 10))
        val stage = studio.open(Face.ANALOG, clock(shot.from), shot.night)
        var gone = false
        studio.film(shot, stage, clock = clock) { song ->
            if (!gone && song >= shot.from) {
                gone = true
                stage.app.clockForTest().knockHandsOff()
            }
        }
        studio.strike(stage)
    }

    /** What lit the night of the 24th of December of 2026: the towns, and the aurora there was. */
    private fun christmasEve(): NightLightStore.Sky {
        val first = CHRISTMAS_EVE_UTC
        val index = KpSeries.EMPTY.with(
            KP_OF_THE_24TH.withIndex().associate { (i, kp) -> KpSeries.blockOf(first) + i to Math.round(kp * 3).toInt() },
            first + 24 * 3_600_000L
        )
        return NightLightStore.Sky(NightLights.Mode.BOTH, null, null, NightLights.RESIDUE_FLOOR_LEAST, activity = index)
    }

    private companion object {
        /** When in the song the burst's first stroke falls, in seconds: its clock says ten past ten there. */
        const val FIRST_STROKE = 30.5897

        /** From a stroke of the snare to the next, in seconds; and how much faster than a clock one that ticks on it goes. */
        const val STROKE = 0.9375
        const val PACE = 64.0 / 60.0

        /** Ten seconds to go. */
        const val COUNT_FROM_MS = 10_000L

        /** What the stopwatch has been running for as its shot begins. */
        const val TIMED_MS = 754_000L

        /** What goes by on them in the half second there is before a shot. */
        val LEAD_MS = Math.round(TrailerStudio.LEAD_FRAMES / TrailerStudio.FPS * PACE * 1000.0)

        /** The card comes in as the shot does. */
        const val WEATHER_OPENS_BEFORE = 0.5

        /** Taken from the right and pulled down and round to the left, and thrown; and afterwards back, by less. */
        val TOUCHES = listOf(
            Touch(0.5, 1.25, 20.0, 120.0, 0.62),
            Touch(3.9, 4.6, 150.0, -95.0, 0.62)
        )

        /** How long a touch takes to be there and to be gone, in seconds. */
        const val TOUCH_SHOWN = 0.12

        const val YEAR_MS = 31_556_952_000.0

        /** How far back the planetarium is wound, and how much more of it at the end than at the start. */
        const val REWOUND_YEARS = 3276.0
        const val REWIND_HASTE = 9.0

        val IN_LINE: Long = java.time.Instant.parse("1503-12-27T12:00:00Z").toEpochMilli()
        const val IN_LINE_DAYS = 420.0

        val CHRISTMAS_EVE = at(2026, 12, 24, 10, 10)

        /** The anniversary of Dalí's death, on which the dial goes soft. */
        val DALI = at(2027, 1, 23, 10, 10)

        /** The map's times are to the millisecond, and a frame that lands on a stroke is not to be a hair before it. */
        const val STROKE_SLACK_MS = 0.7

        /** The first instant of the 24th of December of 2026, by the world's clock. */
        val CHRISTMAS_EVE_UTC: Long = java.time.Instant.parse("2026-12-24T00:00:00Z").toEpochMilli()

        /** The planetary index for each three hours of that day, as NOAA gives it out. */
        val KP_OF_THE_24TH = doubleArrayOf(4.33, 5.67, 4.67, 4.0, 4.67, 5.33, 5.67, 3.67)

        /** What each look has on, over a dial with its shadows and its glass. */
        val LOOKS: Map<String, SharedPreferences.Editor.() -> Unit> = mapOf(
            "classic" to { },
            "roman" to { putString(Prefs.NUMERALS, "roman") },
            "quarters_only" to { putString(Prefs.DIAL_MARKS, Prefs.MARKS_4) },
            "no_numbers" to { putString(Prefs.NUMERALS, "none") },
            "flat" to { putBoolean(Prefs.HAND_SHADOWS, false).putBoolean(Prefs.GLASS_GLINT, false).putBoolean(Prefs.MINUTE_MARKS, false) },
            "anticlockwise" to { putBoolean(Prefs.MIRROR, true) },
            "24_hour" to { putString(Prefs.HOURS_PRESET, "24") },
            "triangular" to { putString(Prefs.DIAL_SHAPE, "triangle") },
            "neon" to { putString(Prefs.THEME, "neon") },
            "ten_hours_per_turn" to { putString(Prefs.HOURS_PRESET, "10").putString(Prefs.THEME, "sunset") },
            "octagonal" to { putString(Prefs.DIAL_SHAPE, "octagon") },
            "square_terminal" to { putString(Prefs.DIAL_SHAPE, "square").putString(Prefs.THEME, "terminal") },
            "hexagonal_ivory" to { putString(Prefs.THEME, "ivory").putString(Prefs.NUMERALS, "roman").putString(Prefs.DIAL_SHAPE, "hexagon") },
            "soft_dali" to { }
        )
    }
}
