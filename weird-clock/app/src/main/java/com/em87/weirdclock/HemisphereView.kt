package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The earth, turning under a nailed-down sun, with you on it.
 *
 * The clock is the planet. The sun is fixed to one side of the screen, the
 * world turns beneath it once a day, and the red dot where you are standing
 * is the hand — which is not a metaphor. Reading it is reading your own
 * longitude against the sun, and that is what noon has always meant.
 *
 * The arithmetic is [Hemisphere]. What is here is the painting: the earth
 * itself, the line where the sun is setting, the ring of hours and the dot.
 *
 * The maps are NASA's — the Blue Marble by day, a month at a time, and the
 * city lights by night, all public domain — projected into the disc pixel
 * by pixel. That is expensive and is done once and kept: the projection
 * does not change when the time does, only the turn does, and a turn is a
 * rotation of something already drawn.
 *
 * Twelve days, not one. The Blue Marble Next Generation is a composite of
 * each month of 2004, and the one month the globe used to wear all year
 * put August's snow line on January's world; the day map is the month of
 * the instant shown now, so the snow and the sea ice come and go with the
 * season, and go back with the world when it is wound.
 */
class HemisphereView @JvmOverloads constructor(
    context: Context,
    attrs: android.util.AttributeSet? = null
) : View(context, attrs) {

    var theme: ClockTheme = ClockThemes.MIDNIGHT
        set(value) { field = value; invalidate() }

    /**
     * Whether the black of space is painted behind the world.
     *
     * On everywhere in the app, where the globe fills a card and the sky
     * is the card. Turnable off for the home screen, where what is behind
     * the world is somebody's wallpaper and whether they want to see it is
     * their business rather than this app's — see [WidgetKind].
     */
    var ground: Boolean = true
        set(value) { field = value; invalidate() }

    /** Which way the world is being looked at. */
    var view: Hemisphere.View = Hemisphere.View.NORTH
        set(value) {
            if (field == value) return
            field = value
            discard()
            invalidate()
        }

    /** Where the sun is pinned, in degrees anticlockwise from the right. */
    var sunAt: Double = 0.0
        set(value) { field = value; invalidate() }

    /**
     * Where the sun is pinned for the frame being drawn: [sunAt] on the
     * three views drawn from the sun, which keep it there; and from over
     * you, how far east of you it is overhead, which goes round once a
     * day — see [Hemisphere.hereSunAt]. Worked out once a frame, because
     * the pictures of the night and the light ask it a pixel at a time.
     */
    private var pin = 0.0

    /** The latitude the camera is over, from over you, and nought on the other views. */
    private fun hereLat(): Double = if (view == Hemisphere.View.HERE) latitude else 0.0

    /**
     * Where the sun's mark stands round the world, in degrees
     * anticlockwise from the right: where it was pinned, or, from over
     * you, the way to the place it is overhead — round the world once a
     * day, rising in the east of the picture and setting in its west.
     */
    private fun sunBearing(): Double = sunBearingAt(nowMs())

    /** The same, at [ms]. */
    private fun sunBearingAt(ms: Long): Double {
        if (view != Hemisphere.View.HERE) return sunAt
        val sub = Hemisphere.subsolar(ms)
        val at = Hemisphere.project(view, sub[0], sub[1], sub[1], Hemisphere.hereSunAt(sub[1], longitude), hereLat())
        return Math.toDegrees(Math.atan2(-at[1], at[0]))
    }

    /** For the tests: where the sun's mark stands round the world, in degrees anticlockwise from the right. */
    internal fun sunBearingForTest(): Double = sunBearing()

    /**
     * How far the painted discs are turned in the painting when that does
     * not change with the time: nought on the two views down a pole,
     * which turn the finished picture instead, and the place's own
     * longitude from over it, where nothing turns. Null on the ball,
     * which is painted turned — see [turnFor].
     */
    private fun steadyTurn(): Double? = when (view) {
        Hemisphere.View.NORTH, Hemisphere.View.SOUTH -> 0.0
        Hemisphere.View.HERE -> Hemisphere.wrap(-longitude)
        Hemisphere.View.GLOBE -> null
    }

    /** Where you are, which is the hand. */
    var latitude: Double = 40.0
        set(value) { field = value; invalidate() }

    var longitude: Double = 0.0
        set(value) { field = value; invalidate() }

    /** Whether the app has any business drawing that dot at all. */
    var located: Boolean = false
        set(value) {
            field = value
            keepPinging()
            invalidate()
        }

    /**
     * The clouds, seen from orbit.
     *
     * How much cloud there is over each place of the whole earth at the
     * instant it shows — see [Sky] — handed in the same way as everything
     * else this view draws from: see [CloudLayers], which puts it together
     * of what the satellites saw, and [SatelliteClouds], which is the rule
     * that turns a photograph into a veil.
     *
     * Null is the ordinary state: nobody has switched the weather on, or
     * the picture has not arrived yet, and the globe is the globe it has
     * always been.
     */
    var clouds: Sky? = null
        set(value) {
            if (field === value) return
            field = value
            // Its own disc is painted again at the next frame and nothing
            // else is — see [bake].
            invalidate()
        }

    /**
     * The day's photograph, or one day's after another's — see [PhotoDays]
     * — laid over the month's map where it has anything to lay — see
     * [SatellitePhoto] — or null, which is the map by itself. Not a layer drawn over the globe, as the clouds
     * are: it is the ground the globe is made of, so everything that is
     * done to the map is done to it — the turning, the night, the limb.
     */
    var photo: SatellitePhoto.Ground? = null
        set(value) {
            if (field === value) return
            field = value
            invalidate()
        }

    /** And where to ask for the photographs of the days about the instant the world is wound to — see [cloudsOn]. */
    var photoOn: ((Long) -> SatellitePhoto.Ground?)? = null
        set(value) {
            field = value
            cloudsAskedHour = Long.MIN_VALUE
            invalidate()
        }

    /**
     * Where to ask for the clouds of a particular day, when the world is
     * being wound.
     *
     * The globe can be turned back through the week now, and the weather
     * has to go back with it or the winding is a lie: yesterday's earth
     * with today's cyclone on it. Handed in as a question rather than as
     * a picture because the answer depends on where the world has been
     * turned to, which this view is the only thing that knows — see
     * [CloudLayers.at], which hands back a sky that is good for that hour
     * and goes on as the world does.
     *
     * Null on the widget and in the tests, and then [clouds] is whatever
     * was last set, which is what this did for everybody.
     */
    var cloudsOn: ((Long) -> Sky?)? = null
        set(value) {
            field = value
            cloudsAskedHour = Long.MIN_VALUE
            invalidate()
        }

    /**
     * And which day's picture that was, asked alongside — see
     * [CloudStore.worn]. The clouds are a photograph of one day, and a
     * globe wound to a day the phone has no photograph of wears the
     * nearest it has; this is how it knows to say so on its face.
     */
    var cloudsDayOn: ((Long) -> DailyImageStore.Worn?)? = null
        set(value) {
            field = value
            cloudsAskedHour = Long.MIN_VALUE
            invalidate()
        }

    /** The day the clouds are of, and how many days off the day asked for. */
    private var cloudsWorn: String? = null
    private var cloudsOff = 0

    /** How many times a frame has been asked for to catch the weather up with the moon. */
    private var catchUps = 0

    /** For the tests: that count. */
    internal fun catchUpsForTest(): Int = catchUps

    /** For the tests: which day's picture the clouds are, as the store names it. */
    internal fun cloudsWornForTest(): String? = cloudsWorn

    /** When the clouds were last asked for, and for which hour. */
    private var cloudsAskedHour = Long.MIN_VALUE
    private var cloudsAskedAt = 0L

    /**
     * Last night's lights, on the dark side — see [NightLightStore],
     * which hands them in as brightness, and [NightLights], which is the
     * rule that turns brightness into amber and cyan.
     *
     * Null is the ordinary state: nobody has switched them on, or they
     * have not arrived, and the night side wears the fixed Black Marble
     * of 2016 it always has.
     */
    var lights: NightLightStore.Sky? = null
        set(value) {
            if (sameLights(field, value)) return
            field = value
            invalidate()
        }

    /** Whether two skies are the same pictures in the same mode, by identity. */
    private fun sameLights(a: NightLightStore.Sky?, b: NightLightStore.Sky?): Boolean {
        if (a === b) return true
        if (a == null || b == null) return false
        return a.mode == b.mode && a.clean?.lum === b.clean?.lum && a.raw?.lum === b.raw?.lum &&
            a.clean?.lagDays == b.clean?.lagDays && a.raw?.lagDays == b.raw?.lagDays &&
            a.residueFloor == b.residueFloor && a.activity === b.activity
    }

    /**
     * Whether the dark side wears the moon's light — see [Moonlight]. No
     * data behind it, only the ephemeris, so it does not wait on the
     * weather switch the way the clouds and the lights do.
     */
    var moonlight: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** Where to ask for the lights of a particular night, asked with the clouds. */
    var lightsOn: ((Long) -> NightLightStore.Sky?)? = null
        set(value) {
            field = value
            cloudsAskedHour = Long.MIN_VALUE
            invalidate()
        }

    /** The ring of hours round the world, and what is on it. */
    var hourRing: Boolean = true
        set(value) { field = value; invalidate() }

    /**
     * Whether the ring of hours is there to be drawn and to leave room for.
     *
     * Everywhere, the desk too — see [Desk]: it went from there for a
     * while, the world drawn without its dial beside the solar system, and
     * came back as the two are made small, where a world and a sky alone
     * in their halves were a waste of the room round them. Opened out,
     * it fades as it always did — see [Hemisphere.ringFade].
     */
    private fun ringed(): Boolean = hourRing && Hemisphere.hasRimScale(view)

    var hourNumbers: Boolean = true
        set(value) { field = value; invalidate() }

    /**
     * Whether the sun is drawn outside the world.
     *
     * On by default and now able to be turned off, which is not a
     * cosmetic switch: the sun is the only thing standing outside the
     * disc, so with it gone the world can open all the way to the edge of
     * the screen — see [Hemisphere.WORLD_EDGE].
     */
    var showSun: Boolean = true
        set(value) { field = value; invalidate() }

    /**
     * And the moon, which was not drawn at all.
     *
     * It goes on the same rim as the sun, at the hour its own meridian is
     * keeping — see [Hemisphere.moonHour] — so the gap between the two
     * marks is the phase, drawn rather than stated. On a full moon they
     * are opposite each other, which is why a full moon rises as the sun
     * sets, and this face is the only place in the app where you can see
     * that being true rather than be told it.
     */
    var showMoon: Boolean = true
        set(value) { field = value; invalidate() }

    /**
     * Whether the sky that is behind the world is seen there — see
     * [SkyBehind]. Not unless it is asked for, and not on a widget, which
     * has the wallpaper behind it. Nor with the solar system beside it,
     * which has none: one half of the glass with stars and the other
     * without is a line down the middle of what is one piece of space.
     */
    var stars: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private fun starry(): Boolean = ground && stars && dayBeside == null

    private val behind by lazy { Nocturnal.Paints() }

    /**
     * What rings in the day that starts at an instant, as instants, or
     * null for nobody to ask.
     *
     * Marked on the ring of hours, where the hour they will ring at
     * falls. The dial has had them on its rim for a long time; this face
     * has a rim of its own and the same claim to make on it.
     *
     * A question and not a list, because the day is whichever the world
     * has been turned to, and the day ahead is not the same one for long.
     * The list was of times of day, one for each alarm and the same every
     * day: an alarm with two hours had one mark, and one for weekdays was
     * marked on a Saturday.
     */
    var alarmsOn: ((Long) -> List<Long>)? = null
        set(value) { field = value; alarmsChanged() }

    /** What was answered, and the minute of the shown day it was asked about. */
    private var rings: List<Long> = emptyList()
    private var ringsAsked = Long.MIN_VALUE

    /** An alarm has been set, changed or switched: ask again. */
    fun alarmsChanged() {
        ringsAsked = Long.MIN_VALUE
        invalidate()
    }

    /** For the tests: what the ring is marked with. */
    internal fun ringsForTest(): List<Long> = rings

    /**
     * How far the world has been opened out, from one to
     * [Hemisphere.ZOOM_MAX].
     *
     * Not stored anywhere. A zoom is a thing you do while looking, like
     * leaning in, and a clock that comes back tomorrow still leaning in
     * is a clock that has been left in a state rather than set to one.
     */
    var zoom: Float = Hemisphere.ZOOM_MIN
        set(value) {
            val next = value.coerceIn(Hemisphere.ZOOM_MIN, zoomMost)
            if (next == field) return
            field = next
            invalidate()
        }

    /**
     * As far as it may be opened out here, where that is short of all
     * the way: beside the solar system on a phone lying on its side,
     * where the two are one size and the world stops where the other
     * does — see [Desk].
     */
    var zoomMost: Float = Hemisphere.ZOOM_MAX
        set(value) {
            field = value.coerceIn(Hemisphere.ZOOM_MIN, Hemisphere.ZOOM_MAX)
            if (zoom > field) zoom = field
        }

    /** Told each time a pinch has opened the world out or closed it, and how far it stands. */
    var onZoomed: ((Float) -> Unit)? = null

    /**
     * Another city of the world clock: where it is, the zone its clocks
     * keep, its colour, and what it is called — see [drawPlaces].
     */
    class Place(val lat: Double, val lon: Double, val zone: java.util.TimeZone, val colour: Int, val name: String = "") {
        /** Which side of its dot its word was last put, so that it stays there while it can. */
        internal var side = 0

        /** Its word, and the minute it was made for: the world is drawn twenty times a second and its cities' hours turn over once a minute. */
        internal var said = ""
        internal var saidFor = Long.MIN_VALUE
    }

    /** The world clock's cities, each a dot of its own colour on the world. */
    var places: List<Place> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    /**
     * Whether the world comes in over its dial each time it comes on the
     * screen — see [enter]. The app's own globe does; one on a desk, whose
     * size is the desk's and the sky's beside it, does not, and being told
     * so stops one that is on its way.
     */
    var entersOpened = false
        set(value) {
            field = value
            if (!value) holdStill()
        }

    /** The world on its way in, while it is. */
    private var entrance: HandClocked? = null

    /**
     * Shows the dial and the sun for a moment and then opens the world out
     * over them, to as far as it may go.
     *
     * "Aumentando la tierra para ocultar los números del dial y del sol…
     * que ambos modos quedasen intuidos al usuario pero que principalmente
     * se mostrase la tierra con zoom para facilitar lectura." The pinch
     * that does this was there all along and nobody was told: the face
     * makes it once in front of them, every time it comes on, and the
     * ring of hours and the sun go the way they go under a pinch — see
     * [Hemisphere.ringFade]. Held for [ENTRANCE_HOLD_MS] first, or it is
     * only a world that grows; then over [ENTRANCE_MS], evenly as a ratio
     * and without a jerk at either end — see [Entrance]. It came in on
     * the curve the material guidelines call emphasised, away briskly and
     * a long time arriving, and away briskly was a jump. A finger on the
     * glass stops it where it is: whoever touches it has taken it over.
     */
    fun enter() {
        holdStill()
        entrances++
        zoom = Hemisphere.ZOOM_MIN
        val most = zoomMost
        entrance = HandClocked(ENTRANCE_MS, afterMs = ENTRANCE_HOLD_MS) {
            zoom = Entrance.scale(Hemisphere.ZOOM_MIN, most, it)
        }.also { it.start() }
    }

    private var entrances = 0

    /** For the tests: how many times the world has come in. */
    internal fun entrancesForTest(): Int = entrances

    /** Stops the world coming in, where it has got to. */
    private fun holdStill() {
        entrance?.cancel()
        entrance = null
    }

    /** Told of a tap that was on nothing: beside the world, and not on it. */
    var onMarginTapped: (() -> Unit)? = null

    /**
     * How large the world is drawn, as a share of the shorter side of
     * this view. What draws it asks here, so that whoever stands a
     * thing of the same size beside it is told what is on the glass.
     */
    fun worldShare(): Float = worldShareAt(zoom)

    /**
     * And how large it would be, opened out to [zoom].
     *
     * The world only takes the last twentieth when there is genuinely
     * nothing standing in it. The moon lives out there, and a moon half
     * off the top of the screen is a worse trade than a slightly
     * smaller earth. The sun did too, and is gone by the time the world
     * gets there.
     */
    private fun worldShareAt(zoom: Float): Float = Hemisphere.worldRadius(
        zoom, ringed(), moonOutside = moonOnRim(), bare = bareShare
    )

    /** How large a world with no ring of hours is before it is opened out: less on the desk — see [Desk]. */
    var bareShare = Hemisphere.WORLD_BARE

    /** For the tests: that. */
    internal fun worldShareAtForTest(zoom: Float): Float = worldShareAt(zoom)

    /**
     * How far it has to be opened out to be drawn at [share] of the
     * shorter side, or as near as it can come. The world grows all the
     * way as it is opened, so the place is found by halving.
     */
    fun zoomFor(share: Float): Float {
        var low = Hemisphere.ZOOM_MIN
        var high = Hemisphere.ZOOM_MAX
        if (share <= worldShareAt(low)) return low
        if (share >= worldShareAt(high)) return high
        repeat(24) {
            val mid = (low + high) / 2f
            if (worldShareAt(mid) < share) low = mid else high = mid
        }
        return (low + high) / 2f
    }

    /**
     * How far the world has been wound off the time it is, in
     * milliseconds.
     *
     * The earth turns once a day, so turning it *is* winding a clock: the
     * terminator goes round with it, the dot goes round with it, and
     * letting go springs back to now. That is the same gesture the dial
     * has and it is the same idea — this face simply has one hand, and it
     * is the planet.
     */
    private var wound = 0L
        set(value) {
            if (field == value) return
            field = value
            onTurned?.invoke(value)
        }

    /** Told how far off now the world has been turned, each time it is: for the sky beside it to go with it — see [Geared]. */
    var onTurned: ((Long) -> Unit)? = null

    /**
     * How this world goes after the sky that stands beside it, on a phone
     * on its side, and how far off now that is wound: null, and nought, for
     * a world by itself. What the world is turned by a finger is on top of
     * it, and what it comes home to is the sky's instant.
     */
    private var geared: Geared? = null
    private var skyMs = 0L
    private var skyHoldsMoon = false

    /** Goes after a sky wound [ms] from now, whose own moon it has let go of or not — see [Geared]. */
    fun goAfter(ms: Long, moonHeld: Boolean) {
        if (geared != null && ms == skyMs && moonHeld == skyHoldsMoon) return
        if (geared == null) geared = Geared()
        skyMs = ms
        skyHoldsMoon = moonHeld
        invalidate()
    }

    /** By itself again, and at now. */
    fun goAlone() {
        if (geared == null) return
        geared = null
        skyMs = 0L
        skyHoldsMoon = false
        invalidate()
    }

    /** What the sky beside this world calls the day the two are at, or null for one that says so itself: see [woundDay]. */
    var dayBeside: (() -> String?)? = null
        set(value) { field = value; invalidate() }

    /** For the tests and the widget: pretend it is this instant. */
    internal var atMs: Long? = null
        set(value) { field = value; invalidate() }

    /** How far off now the instant shown is. */
    private fun offNow(): Long = wound + skyMs

    private fun nowMs(): Long = (atMs ?: TimeKeeper.nowMs()) + offNow()

    /**
     * Where the sun is overhead on the world at [ms], which is now's
     * instant — see [nowMs] — or, going after a sky that is on the move,
     * where the edge of the night and the earth under it have got to.
     */
    private fun underSun(ms: Long): DoubleArray {
        val after = geared ?: return Hemisphere.subsolar(ms)
        val alone = ms - after.offMs
        return doubleArrayOf(SolarTime.declinationDeg(alone + after.sunAt), Hemisphere.subsolar(alone + after.earthAt)[1])
    }

    /** The instant whose moon is shown at [ms], the same way. */
    private fun moonMs(ms: Long): Long = geared?.let { ms - it.offMs + it.moonAt } ?: ms

    /** For the tests: how far the world has been turned off now by itself; how far off now it is; and where the sun is overhead on it and the moon's mark stands, as it was last drawn — the sky beside it, which is drawn after it, may have gone on since. */
    internal fun woundForTest(): Long = wound
    internal fun offNowForTest(): Long = offNow()
    internal fun underSunForTest(): DoubleArray = underSun(drawnMs())
    internal fun moonBearingForTest(): Double = Hemisphere.moonBearing(view, moonMs(drawnMs()))
    private fun drawnMs(): Long = nowMs() - skyMs + (geared?.offMs ?: 0L)

    /** For the tests: turned this far off now, without a finger to do it. */
    internal fun windForTest(ms: Long) {
        wound = ms
        invalidate()
    }

    // ------------------------------------------------------------- touch

    private var lastBearing = 0.0
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L

    /**
     * Whether the touch that is going on has been one finger from the
     * start. A tap is; two fingers are a pinch, or the beginning of
     * one, wherever the first of them came down and however still it
     * was kept.
     */
    private var oneFinger = true
    private var turning = false

    /** Where the finger was last, and when, so a fling has a speed. */
    private var lastMoveAt = 0L
    private var flungAt = 0.0

    /** What the world is doing on its own — see [WorldSpin]. */
    private var spin = WorldSpin.State()
    private var spinning = false
    private var spunAt = 0L

    /**
     * Whether it is the moon's mark that is in the hand, and how far off
     * its middle the finger took hold of it, in degrees round the rim.
     *
     * The moon is this face's slow hand — see [Hemisphere.windMoonTo].
     * Held, it goes where the finger goes and the clock is wound to
     * wherever that puts it, so the world turns once under it for every
     * day it is carried: the only way there is here to go back a week
     * without turning the planet seven times.
     */
    private var moonHeld = false
    private var moonGrip = 0.0

    /**
     * The days falling away, after the moon has been let go of.
     *
     * Let go a fortnight off, the world would come home the way it comes
     * home from anything: by turning, fourteen times, as fast as it is
     * allowed to, which is four turns a second and a strobe. So the whole
     * days go first, a day at a step — the world standing still under a
     * terminator that walks back through the fortnight while the moon's
     * mark slides home along the rim — and only what is left, which is
     * less than a turn, is handed to the spring.
     */
    private var gliding = false
    private var glideDays = 0L
    private var glideRest = 0L
    private var glideAt = 0L
    private var glideFor = 0L

    private val scaleDetector = android.view.ScaleGestureDetector(
        context,
        object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                zoom *= detector.scaleFactor
                onZoomed?.invoke(zoom)
                return true
            }
        }
    )

    /** Which way round the middle a point is, in degrees. */
    private fun bearingAt(x: Float, y: Float): Double =
        Math.toDegrees(kotlin.math.atan2((y - height / 2f).toDouble(), (x - width / 2f).toDouble()))

    /** How far from the middle, as a share of the world's own radius, as it is drawn: opened out with no moon beside it, that is to the edge. */
    private fun intoWorld(x: Float, y: Float): Float {
        val r = worldR()
        if (r <= 0f) return Float.MAX_VALUE
        return kotlin.math.hypot(x - width / 2f, y - height / 2f) / r
    }

    /** Whether the moon's mark is on the rim at all: asked for, and on a view with a rim. */
    private fun moonOnRim(): Boolean = showMoon && Hemisphere.hasRimScale(view)

    /** How far from the middle the sun's mark and the moon's stand, round a world [r] across. */
    private fun marksAt(r: Float): Float {
        val side = min(width, height).toFloat()
        if (side <= 0f) return 0f
        return side * Hemisphere.markRadius(
            r / side, ringed()
        )
    }

    /** The world's radius as it is drawn now, in pixels. */
    private fun worldR(): Float = min(width, height) * worldShare()

    /** For the tests: that radius. */
    internal fun worldRadiusForTest(): Float = worldR()

    /** Which way round the middle a point is, in the rim's own sense: anticlockwise from the right. */
    private fun rimAngleAt(x: Float, y: Float): Double =
        Math.toDegrees(kotlin.math.atan2((height / 2f - y).toDouble(), (x - width / 2f).toDouble()))

    /** Where the moon's mark is on the glass now. */
    private fun moonMark(): android.graphics.PointF {
        val a = Math.toRadians(Hemisphere.moonBearing(view, moonMs(nowMs())) + sunAt)
        val at = marksAt(worldR())
        return android.graphics.PointF(
            width / 2f + (cos(a) * at).toFloat(), height / 2f - (sin(a) * at).toFloat()
        )
    }

    /**
     * Whether a finger at [x], [y] has come down on the moon.
     *
     * A good deal wider than the mark is drawn, which is two millimetres
     * across: a target that size answers about half the fingers aimed at
     * it. Wide enough to reach a little way in over the edge of the
     * world, and the moon wins there — the rest of the world is a
     * finger's width away and the moon is nowhere else.
     */
    private fun moonUnder(x: Float, y: Float): Boolean {
        if (!moonOnRim()) return false
        val mark = moonMark()
        return kotlin.math.hypot(x - mark.x, y - mark.y) <= min(width, height) * MOON_REACH
    }

    /** The two marks on the rim, for the help's finger to take — see [GestureHelp]. */
    internal fun spotOfMoon(): Spot = moonMark().let { Spot(it.x, it.y) }

    internal fun spotOfSun(): Spot = sunMark().let { Spot(it.x, it.y) }

    /** For the tests: where the moon's mark is, so that it can be taken hold of. */
    internal fun moonMarkForTest(): android.graphics.PointF = moonMark()

    /** Where the sun's mark is on the glass now. */
    private fun sunMark(): android.graphics.PointF {
        val a = Math.toRadians(sunBearing())
        val at = marksAt(worldR())
        return android.graphics.PointF(
            width / 2f + (cos(a) * at).toFloat(), height / 2f - (sin(a) * at).toFloat()
        )
    }

    /**
     * Whether a finger at [x], [y] has come down on the sun, from over you.
     *
     * "Espero que se pueda girar el sol alrededor de la tierra a modo
     * interactivo." From over you the ground stands still and the sun goes
     * round it once a day, so its mark is the thing to take hold of — as
     * the moon's is on the views down a pole, as widely, and only there:
     * on those the sun is nailed and the world turns under it.
     */
    private fun sunUnder(x: Float, y: Float): Boolean {
        if (view != Hemisphere.View.HERE || !showSun) return false
        val mark = sunMark()
        return kotlin.math.hypot(x - mark.x, y - mark.y) <= min(width, height) * MOON_REACH
    }

    /**
     * How far the clock has to be wound for the sun's mark to stand at
     * [bearingDeg], from over you: to the nearest time it does, before or
     * after, in milliseconds.
     *
     * There is no pace to step by. The sun's way round you is a closed
     * curve, gone round once a day, but not evenly — quickest about noon,
     * and the faster the nearer it passes overhead — and it does not
     * always go round you: when its parallel does not lie between you
     * and the far side of the world, as from Dakar in June, it swings out
     * to the east-north-east in the morning, back to the north at noon
     * and out to the west-north-west in the afternoon, turning back at
     * the two farthest points. So the day either side of now is walked
     * outward a stride at a time, both ways at once, until a stride holds
     * the bearing — the sun going through it, not round the back of the
     * world from it — and Brent's method narrows that stride to the
     * millisecond; where the sun passes so near overhead that it swings
     * from east to west at once, that is the moment it is carried over
     * the top. And where the bearing is never reached in the whole day —
     * the finger carried on past where the sun turns — the clock goes to
     * the moment it turns, found by golden section, and the sun waits
     * there for the finger. Where two strides the same way out both hold
     * it, the nearer time wins — except for a sun waiting at its turn,
     * which goes back the way it came when the finger comes back to it:
     * nearest is not always that way, because the sun is not as quick
     * either side of its turn.
     */
    private fun windSunTo(bearingDeg: Double): Long {
        val from = nowMs()
        val miss = { ms: Long -> Hemisphere.wrap(sunBearingAt(ms) - bearingDeg) }
        val here = miss(from)
        var ahead = here
        var behind = here
        var after: Long? = null
        var before: Long? = null
        var nearest = from
        var nearestMiss = abs(here)
        var stride = 1L
        while (stride * SUN_STRIDE_MS <= SUN_WALK_MS) {
            val out = stride * SUN_STRIDE_MS
            val aheadNext = miss(from + out)
            val behindNext = miss(from - out)
            if (after == null) after = sunCrossing(from + out - SUN_STRIDE_MS, ahead, from + out, aheadNext, miss)
            if (before == null) before = sunCrossing(from - out, behindNext, from - out + SUN_STRIDE_MS, behind, miss)
            val at = when (sunCameFrom) {
                1 -> after
                -1 -> before
                else -> when {
                    after == null -> before
                    before == null -> after
                    after - from <= from - before -> after
                    else -> before
                }
            }
            if (at != null) {
                sunCameFrom = 0
                return at - from
            }
            if (abs(aheadNext) < nearestMiss) { nearest = from + out; nearestMiss = abs(aheadNext) }
            if (abs(behindNext) < nearestMiss) { nearest = from - out; nearestMiss = abs(behindNext) }
            ahead = aheadNext
            behind = behindNext
            stride++
        }
        (after ?: before)?.let {
            sunCameFrom = 0
            return it - from
        }
        val turn = sunTurning(nearest - SUN_STRIDE_MS, nearest + SUN_STRIDE_MS) { abs(miss(it)) }
        if (sunCameFrom == 0) sunCameFrom = java.lang.Long.signum(from - turn)
        return turn - from
    }

    /**
     * Which side of its turn a sun carried past it came from: later (1),
     * earlier (−1), or neither (0) while it is not waiting at one.
     */
    private var sunCameFrom = 0

    /**
     * Where between [a] and [b] the sun stands at the bearing it [miss]es
     * by [missA] and [missB] at either end, or null if it does not: the
     * misses of opposite signs, and small enough between them that the
     * sun went through the bearing rather than round the back of the
     * world from it.
     */
    private fun sunCrossing(a: Long, missA: Double, b: Long, missB: Double, miss: (Long) -> Double): Long? {
        val opposite = (missA <= 0.0 && missB >= 0.0) || (missA >= 0.0 && missB <= 0.0)
        if (!opposite || abs(missA) + abs(missB) >= 180.0) return null
        return sunBrent(a, missA, b, missB, miss)
    }

    /**
     * Where between [a] and [b], whose misses [missA] and [missB] are of
     * opposite signs, the miss is nought: Brent's method — inverse
     * quadratic interpolation where it can be trusted, the secant where
     * not, and halving where neither closes in — to half a millisecond.
     */
    private fun sunBrent(a: Long, missA: Double, b: Long, missB: Double, miss: (Long) -> Double): Long {
        // Measured from a, to keep the arithmetic small.
        var xa = 0.0
        var fa = missA
        var xb = (b - a).toDouble()
        var fb = missB
        var xc = xb
        var fc = fb
        var d = xb - xa
        var e = d
        for (look in 0 until SUN_BRENT_LOOKS) {
            if ((fb > 0.0 && fc > 0.0) || (fb < 0.0 && fc < 0.0)) {
                xc = xa; fc = fa; d = xb - xa; e = d
            }
            if (abs(fc) < abs(fb)) {
                xa = xb; xb = xc; xc = xa
                fa = fb; fb = fc; fc = fa
            }
            val half = 0.5 * (xc - xb)
            if (abs(half) <= SUN_BRENT_MS || fb == 0.0) break
            if (abs(e) >= SUN_BRENT_MS && abs(fa) > abs(fb)) {
                val s = fb / fa
                var p: Double
                var q: Double
                if (xa == xc) {
                    p = 2.0 * half * s
                    q = 1.0 - s
                } else {
                    val qa = fa / fc
                    val r = fb / fc
                    p = s * (2.0 * half * qa * (qa - r) - (xb - xa) * (r - 1.0))
                    q = (qa - 1.0) * (r - 1.0) * (s - 1.0)
                }
                if (p > 0.0) q = -q
                p = abs(p)
                if (2.0 * p < min(3.0 * half * q - abs(SUN_BRENT_MS * q), abs(e * q))) {
                    e = d
                    d = p / q
                } else {
                    d = half
                    e = d
                }
            } else {
                d = half
                e = d
            }
            xa = xb
            fa = fb
            xb += if (abs(d) > SUN_BRENT_MS) d else if (half > 0.0) SUN_BRENT_MS else -SUN_BRENT_MS
            fb = miss(a + Math.round(xb))
        }
        return a + Math.round(xb)
    }

    /** Where between [a] and [b] the [miss] is least: golden section, to the millisecond. */
    private fun sunTurning(a: Long, b: Long, miss: (Long) -> Double): Long {
        val golden = (Math.sqrt(5.0) - 1.0) / 2.0
        var lo = a.toDouble()
        var hi = b.toDouble()
        var x1 = hi - golden * (hi - lo)
        var x2 = lo + golden * (hi - lo)
        var f1 = miss(Math.round(x1))
        var f2 = miss(Math.round(x2))
        while (hi - lo > 1.0) {
            if (f1 < f2) {
                hi = x2; x2 = x1; f2 = f1
                x1 = hi - golden * (hi - lo); f1 = miss(Math.round(x1))
            } else {
                lo = x1; x1 = x2; f1 = f2
                x2 = lo + golden * (hi - lo); f2 = miss(Math.round(x2))
            }
        }
        return Math.round((lo + hi) / 2.0)
    }

    /** Whether a finger has the sun, and how far off its middle it took hold. */
    private var sunHeld = false
    private var sunGrip = 0.0

    /** For the tests: where the sun's mark is, and whether a finger has it. */
    internal fun sunMarkForTest(): android.graphics.PointF = sunMark()

    internal fun sunHeldForTest(): Boolean = sunHeld

    /** For the tests: whether the days are still falling away. */
    internal fun glidingForTest(): Boolean = gliding

    /**
     * The world is put back when nobody is looking at it.
     *
     * Both of these are things you do while looking — leaning in, and
     * pushing the planet round — and neither is a setting. Coming back to
     * a clock still zoomed in on a world wound to three hours ago is
     * coming back to a clock that has stopped.
     */
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) {
            keepPinging()
            if (entersOpened) enter()
            return
        }
        holdStill()
        letFineGo()
        fineWorld = null
        pinging = false
        removeCallbacks(pinger)
        spinning = false
        spin = WorldSpin.State()
        moonHeld = false
        sunHeld = false
        gliding = false
        wound = 0L
        zoom = Hemisphere.ZOOM_MIN
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        keepPinging()
    }

    /**
     * The frames the ping needs, and only those.
     *
     * Twenty a second while there is a dot to draw a ring round and the
     * window is up, and none at all otherwise — which is most of the time,
     * since three of the four faces are not this one. A loop that runs
     * whether or not anything is moving is the one thing in this app that
     * has already been found costing a battery for nothing.
     */
    private var pinging = false

    private val pinger = object : Runnable {
        override fun run() {
            if (!pinging) return
            invalidate()
            postDelayed(this, PING_FRAME_MS)
        }
    }

    private fun keepPinging() {
        val wanted = located && isAttachedToWindow && windowVisibility == VISIBLE
        if (wanted == pinging) return
        pinging = wanted
        removeCallbacks(pinger)
        if (wanted) postDelayed(pinger, PING_FRAME_MS)
    }

    /** For the tests: whether the ping is asking for frames. */
    internal fun pingingForTest(): Boolean = pinging

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            oneFinger = true
            holdStill()
        }
        if (event.pointerCount > 1) oneFinger = false
        scaleDetector.onTouchEvent(event)
        if (scaleDetector.isInProgress) {
            turning = false
            return true
        }
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                spinning = false
                spin = WorldSpin.State()
                gliding = false
                // Where and when this finger came down, whatever it
                // came down on: what is asked when it is lifted is
                // asked about this touch and not the one before it.
                downX = event.x
                downY = event.y
                downAt = android.os.SystemClock.uptimeMillis()
                // The sun, from over you, where it is the thing that goes
                // round; then the moon, on the views down a pole, before
                // the world — it is the smaller thing, and where its
                // reach laps over the edge of the world it is the moon
                // that was meant.
                sunHeld = sunUnder(event.x, event.y)
                if (sunHeld) {
                    sunGrip = Hemisphere.wrap(rimAngleAt(event.x, event.y) - sunBearing())
                    sunCameFrom = 0
                    turning = false
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                moonHeld = moonUnder(event.x, event.y)
                if (moonHeld) {
                    moonGrip = Hemisphere.wrap(
                        rimAngleAt(event.x, event.y) -
                            (Hemisphere.moonBearing(view, nowMs()) + sunAt)
                    )
                    turning = false
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                lastBearing = bearingAt(event.x, event.y)
                lastMoveAt = android.os.SystemClock.uptimeMillis()
                flungAt = 0.0
                // A finger on the world is turning the world, and that is
                // the whole of the rule — the same one the dial has, where
                // a finger on a hand is holding a hand. It used to have to
                // prove itself first by dragging in a curve, so a straight
                // sideways push on the equator turned the page instead,
                // and the world could only be turned up and down. Outside
                // the world there is nothing to hold and the swipe goes
                // through to the pager, which is what a margin is for.
                turning = intoWorld(event.x, event.y) <= 1f
                if (turning) parent?.requestDisallowInterceptTouchEvent(true)
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (sunHeld) {
                    // The mark goes where the finger is, less however far
                    // off its middle it was taken, and the clock with it.
                    wound += windSunTo(rimAngleAt(event.x, event.y) - sunGrip)
                    invalidate()
                    return true
                }
                if (moonHeld) {
                    // The mark goes where the finger is, less however far
                    // off its middle it was taken, and the clock is wound
                    // to wherever that puts the moon.
                    val wanted = rimAngleAt(event.x, event.y) - moonGrip - sunAt
                    wound += Hemisphere.windMoonTo(view, nowMs(), wanted)
                    invalidate()
                    return true
                }
                if (!turning) return true
                val now = bearingAt(event.x, event.y)
                var moved = now - lastBearing
                while (moved > 180.0) moved -= 360.0
                while (moved < -180.0) moved += 360.0
                lastBearing = now
                val at = android.os.SystemClock.uptimeMillis()
                val dt = (at - lastMoveAt).coerceAtLeast(1L) / 1000.0
                lastMoveAt = at
                // Smoothed, because one frame of a finger is a noisy
                // measurement and the last one before it is lifted is the
                // noisiest of all — that is the frame a fling is read
                // from, and unsmoothed it is as often a stop as a throw.
                flungAt = flungAt * 0.6 + (moved / dt) * 0.4
                wound += Hemisphere.windBy(view, moved)
                invalidate()
            }
            android.view.MotionEvent.ACTION_UP,
            android.view.MotionEvent.ACTION_CANCEL -> {
                if (moonHeld || !turning) {
                    // A finger put down beside the world and taken up
                    // where it was is a tap on nothing, and somebody may
                    // want to know: see [onMarginTapped]. One finger,
                    // which with the world not in hand and the moon not
                    // either is one that came down beside them: two are
                    // a pinch, and a pinch takes the world out of the
                    // hand as well.
                    if (!moonHeld && !sunHeld && oneFinger &&
                        event.actionMasked == android.view.MotionEvent.ACTION_UP &&
                        kotlin.math.hypot(event.x - downX, event.y - downY) <=
                        android.view.ViewConfiguration.get(context).scaledTouchSlop &&
                        android.os.SystemClock.uptimeMillis() - downAt <= TAP_MS
                    ) {
                        onMarginTapped?.invoke()
                    }
                    // The moon let go of — or a pinch, which takes the
                    // world out of the hand that was turning it, and when
                    // the last finger came off nothing was letting it go:
                    // it stayed wound to whenever the pinch began, until
                    // the next touch.
                    moonHeld = false
                    sunHeld = false
                    if (wound != 0L && !spinning) comeHome()
                    return true
                }
                turning = false
                // A finger that has stopped is not a throw, however fast
                // it was going a moment ago.
                val still = android.os.SystemClock.uptimeMillis() - lastMoveAt > STALE_MS
                letGo(if (still) 0.0 else flungAt)
            }
        }
        return true
    }

    /**
     * Lets the world go from however far it has been wound.
     *
     * Less than a day off it is the world's own business — see [letGo].
     * Further than that the days go first: see [gliding].
     */
    private fun comeHome() {
        if (kotlin.math.abs(wound) < Hemisphere.DAY_MS) {
            letGo(0.0)
            return
        }
        // Towards nought, so that what is left is on the same side of
        // now as the whole of it was and the spring does not have to
        // take the world past home to bring it back.
        glideDays = wound / Hemisphere.DAY_MS
        glideRest = wound - glideDays * Hemisphere.DAY_MS
        glideAt = android.os.SystemClock.uptimeMillis()
        glideFor = (GLIDE_MS + GLIDE_MS_A_DAY * kotlin.math.abs(glideDays))
            .coerceAtMost(GLIDE_MS_MOST)
        gliding = true
        postOnAnimation(glider)
    }

    private val glider = object : Runnable {
        override fun run() {
            if (glideStep()) postOnAnimation(this)
        }
    }

    /** One frame of the days falling away; false once they have all gone. */
    private fun glideStep(): Boolean {
        if (!gliding) return false
        val t = ((android.os.SystemClock.uptimeMillis() - glideAt).toFloat() / glideFor)
            .coerceIn(0f, 1f)
        // Eased at both ends, and in whole days: a world that is a whole
        // number of days from now is turned exactly as it is now, so it
        // does not move at all while they go.
        val eased = t * t * (3f - 2f * t)
        val left = Math.round(glideDays * (1.0 - eased))
        wound = glideRest + left * Hemisphere.DAY_MS
        invalidate()
        if (t < 1f) return true
        gliding = false
        letGo(0.0)
        return false
    }

    /** For the tests: one frame of that, without a frame to wait for. */
    internal fun stepGlideForTest(): Boolean = glideStep()

    /**
     * Lets the world go, and it finds its own way back.
     *
     * A clock that stays where it was pushed is a clock that has been
     * broken rather than played with, so it does come home — but it is a
     * planet and not a hand, and it takes its time about it. The
     * arithmetic is [WorldSpin]; this is the frame loop that runs it and
     * the conversion between a degree of turn and four minutes of clock.
     */
    private fun letGo(rateDegPerSec: Double) {
        val off = wound.toDouble() / Hemisphere.MS_PER_DEGREE * windSense()
        // [off] is in the finger's degrees and the physics counts the
        // other way — see the spinner below, which reads it back with a
        // minus — so the finger's speed has to go in the other way too.
        // It went in as it was, and a world thrown clockwise set off
        // anticlockwise at the speed it had been thrown, which was
        // reported as the world bouncing off something as it was let go.
        spin = WorldSpin.let(-off, -rateDegPerSec)
        if (WorldSpin.resting(spin)) {
            wound = 0L
            spinning = false
            invalidate()
            return
        }
        spinning = true
        spunAt = android.os.SystemClock.uptimeMillis()
        postOnAnimation(spinner)
    }

    /**
     * Which way a degree of finger is a millisecond of clock.
     *
     * [Hemisphere.windBy] knows it and hands back milliseconds; this is
     * the same fact the other way round, so that a wind measured in
     * milliseconds can be handed to a physics that thinks in degrees.
     */
    private fun windSense(): Double =
        Hemisphere.windBy(view, 1.0).toDouble() / Hemisphere.MS_PER_DEGREE

    private val spinner = object : Runnable {
        override fun run() {
            if (!spinning) return
            val at = android.os.SystemClock.uptimeMillis()
            spin = WorldSpin.step(spin, (at - spunAt) / 1000.0)
            spunAt = at
            if (WorldSpin.resting(spin)) {
                spinning = false
                wound = 0L
            } else {
                wound = (-spin.degrees * windSense() * Hemisphere.MS_PER_DEGREE).toLong()
                postOnAnimation(this)
            }
            invalidate()
        }
    }

    /** For the tests: whether the world is still going round on its own. */
    internal fun spinningForTest(): Boolean = spinning

    /** For the tests: one frame of the physics, without a clock to wait for. */
    internal fun stepSpinForTest(seconds: Double) {
        spin = WorldSpin.step(spin, seconds)
        wound =
            if (WorldSpin.resting(spin)) 0L
            else (-spin.degrees * windSense() * Hemisphere.MS_PER_DEGREE).toLong()
        spinning = !WorldSpin.resting(spin)
        invalidate()
    }

    /** For the tests: let it go from here, at this many degrees a second. */
    internal fun letGoForTest(rateDegPerSec: Double) = letGo(rateDegPerSec)

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val blit = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /** The same for the day's weather, as much of it as is on the world — see [weatherShown]. */
    private val partly = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rim = RectF()
    private val dst = RectF()

    // ------------------------------------------------------- the two maps

    /**
     * The world, twice: lit and unlit.
     *
     * Held as one pair for the whole class rather than per view, because
     * they are the same two pictures whichever way the world is being
     * looked at — what changes is where each pixel of them goes.
     */
    private var dayMap: Bitmap? = null
    private var nightMap: Bitmap? = null

    /** Which month the day map is of, one to twelve, or nought for none. */
    private var dayMapMonth = 0

    /** For the tests: the month of the day map on the glass, and the map itself. */
    internal fun dayMapMonthForTest(): Int = dayMapMonth
    internal fun dayMapForTest(): Bitmap {
        maps()
        return dayMap!!
    }

    private val utc = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))

    /** The month of an instant, one to twelve, by the clock the maps are kept by. */
    private fun monthOf(ms: Long): Int {
        utc.timeInMillis = ms
        return utc.get(java.util.Calendar.MONTH) + 1
    }

    /**
     * The maps for the instant shown, decoded if they are not the ones
     * held. The night map is the night map; the day map is the month's,
     * and a month that has turned under the world — by waiting or by
     * winding — throws the baked discs away with the old one, because
     * they were projected from it. Not while the sky beside the world is
     * on its way, which goes through the months of a year in a second: the
     * map is of the month it stops in.
     */
    private fun maps(): Boolean {
        val month = monthOf(nowMs())
        if (dayMap == null || (dayMapMonth != month && geared?.going != true)) {
            val options = BitmapFactory.Options().apply { inScaled = false }
            val was = dayMap
            dayMap = BitmapFactory.decodeResource(resources, DAY_MAPS[month - 1], options)
            dayMapMonth = month
            if (was != null) {
                was.recycle()
                discard()
            }
        }
        if (nightMap == null) {
            val options = BitmapFactory.Options().apply { inScaled = false }
            nightMap = BitmapFactory.decodeResource(resources, R.drawable.earth_night, options)
        }
        return dayMap != null && nightMap != null
    }

    /**
     * The two discs, projected, and what they were projected for.
     *
     * Kept because projecting a quarter of a million pixels is not
     * something to do sixty times a second, and does not need to be: the
     * map does not change when the time does. On the flat views the turn
     * is a rotation of the finished disc; on the globe it is not, so
     * those are painted again when the world has moved a degree and a half,
     * which is six minutes, and for a finger that moves it faster every
     * four and a half: what it has gone on since is made up for as it is
     * drawn — see [BallTurn].
     */
    private var dayDisc: Bitmap? = null
    private var nightDisc: Bitmap? = null
    private var nightLampDisc: Bitmap? = null
    private var cloudDisc: Bitmap? = null
    private var bakedFor: String? = null

    /** The month's map by itself, for a photograph that is not all there — see [weatherShown]. */
    private var bareDisc: Bitmap? = null

    /** Where there is no sea on the map as it falls on the disc, to be cut out of the sun in it — see [glint]. */
    private var landDisc: Bitmap? = null
    private var glint: Bitmap? = null
    private var glintFor: String? = null

    private fun discard() {
        dayDisc?.recycle()
        nightDisc?.recycle()
        nightLampDisc?.recycle()
        nightLampDisc = null
        bareDisc?.recycle()
        bareDisc = null
        landDisc?.recycle()
        landDisc = null
        glint?.recycle()
        glint = null
        cloudDisc?.recycle()
        lightDisc?.recycle()
        auroraDisc?.recycle()
        ovalGlow?.recycle()
        shadow?.recycle()
        veil?.recycle()
        tops?.recycle()
        shading?.recycle()
        air?.recycle()
        reliefDisc?.recycle()
        reliefDisc = null
        groundLitFor = null
        shading = null
        air = null
        dayDisc = null
        nightDisc = null
        cloudDisc = null
        turnedInto()
        groundTurned()
        lightDisc = null
        auroraDisc = null
        ovalGlow = null
        ovalFor = null
        shadow = null
        veil = null
        tops = null
        bakedFor = null
        maskedFor = null
        veiledFor = null
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        pinging = false
        removeCallbacks(pinger)
        discard()
        // And the things kept between bakes, which are several megabytes
        // a face that is not on screen has no use for.
        disc = null
        for (i in mapPixelsHeld.indices) {
            mapPixelsHeld[i] = null
            mapPixelsFor[i] = null
        }
        for (i in scratch.indices) scratch[i] = null
        letFineGo()
        fineWorld = null
        coverHeld = null
        metresHeld = null
        mapSeen = null
        groundHeld = null
        groundMap = null
        groundPhoto = null
        groundsLaid = emptyList()
    }

    /**
     * Has the projection for the world as it is looked at worked out
     * somewhere else, unless it is there or on its way. Whether it is there.
     *
     * It is seven trigonometric functions for each of a quarter of a
     * million points, and was the most of what the app did before its
     * first frame: a window with nothing on it for as long as that takes
     * on a phone that has just been given a new version of the app, whose
     * code it has not got ready yet. Until it comes the world is painted
     * a quarter as fine each way, which is a sixteenth of the work — see
     * [bake] — and then comes sharp.
     */
    private fun projected(): Boolean {
        val elsewhere = lookUp ?: return true
        val way = view
        val over = hereLat()
        // This view's own, or the one kept for all of them, which a widget
        // looking another way has the use of too.
        if (disc?.takeIf { it.view == way && it.size == BAKE && it.hereLat == over } != null) return true
        if (DiscProjection.ready(way, BAKE, over) != null) return true
        val wanted = "$way/$over"
        if (projecting == wanted) return false
        projecting = wanted
        elsewhere.execute {
            val made = try {
                DiscProjection.of(way, BAKE, over)
            } catch (e: Throwable) {
                // With no room for it the world stays as coarse as it is.
                android.util.Log.w("HemisphereView", "the world could not be projected", e)
                null
            }
            if (made != null) android.os.Handler(android.os.Looper.getMainLooper()).post {
                projecting = null
                invalidate()
            }
        }
        return false
    }

    /** The view and the place under it whose projection is on its way. */
    private var projecting: String? = null

    /**
     * Projects the two maps into two discs.
     *
     * The inverse projection, once per pixel: where on the earth is this
     * point of the disc, and what colour is the map there. Done in
     * geographic longitude rather than in longitude from the sun, so that
     * on the flat views the turning of the world is a rotation of a
     * finished picture and not a reason to do this again.
     */
    private fun bake(spinDeg: Double, ms: Long) {
        // The maps first, before the key is looked at: a month that has
        // turned swaps the day map and empties the discs, and the key
        // knows nothing about months.
        if (!maps()) return
        // Waiting for its projection a world already painted stays as it
        // is, since a place that has moved down the road is no reason for
        // the earth to go out of focus; and one that is not is painted
        // coarse meanwhile — see [projected].
        val sharp = projected()
        if (!sharp && dayDisc?.width == BAKE) return
        val size = if (sharp) BAKE else FIRST_BAKE
        // On the ball the turn is baked in, a step at a time, and what it
        // has gone on since is made up for when it is drawn — see
        // [turnFor]; from over you it is too, and it is your own longitude,
        // which does not move; on the two views down a pole it is not, and
        // the disc is turned when it is drawn.
        val turn = turnFor(spinDeg)
        val key = "$view/$size/$turn/${hereLat()}"
        val day = dayMap ?: return
        val night = nightMap ?: return
        val sky = clouds
        val lamps = lights
        val picture = photo
        // Which discs are due: all four for a world turned or looked at
        // another way, and otherwise only the ones whose picture is not
        // the one they were painted from. A new hour's cloud was all four
        // and the light and the air besides, every hour a turning world
        // went through — see [clouds].
        val whole = key != bakedFor || dayDisc == null || nightDisc == null
        val groundDue = whole || paintedPhoto !== picture || (picture != null && picture.stepAt(ms) != groundStep)
        val moved = whole || skyMoved(sky, ms)
        val skyDue = moved || paintedSky !== sky || (coverRough && !hurried())
        val lampsDue = whole || !sameLights(paintedLamps, lamps)
        // The map under a photograph that is going, or coming: see
        // [weatherShown]. Its own disc, and only while there is one.
        val bareDue = picture != null && weatherShown() < 1f && (whole || bareDisc == null)
        // How high the ground stands, for the sun to be put on it: see
        // [lightGround]. Not on a world still to come sharp.
        val hills = if (sharp && lit) heights() else null
        val hillsDue = hills != null && (whole || metresHeld == null)
        if (!groundDue && !skyDue && !lampsDue && !bareDue && !hillsDue) return
        val disc = projection(size)
        val count = size * size
        // The discs' pixels, written over each bake rather than
        // allocated for it: a megabyte each, sixty times a second, was a
        // garbage collection every few frames of spin. Pixels off the
        // world are never written and so stay the nothing they started
        // as.
        val lit = if (groundDue) scratch(0, count) else null
        val metres = if (hillsDue) metresHeld?.takeIf { it.size == count } ?: ShortArray(count) else null
        val plain = if (bareDue) scratch(5, count) else null
        val plainPixels = if (bareDue) mapPixels(day, 0) else null
        val dark = if (whole) scratch(1, count) else null
        val dayPixels = if (groundDue) ground(mapPixels(day, 0), day, ms) else null
        // The night map as its ground and its lights apart — see
        // [NightGround] — each a disc of its own. Until they have been
        // taken apart, somewhere else, the map as it is.
        val parts = if (whole) nightParts(night) else null
        val nightPixels = parts?.first
        val lampPixels = parts?.second
        val mapLamps = if (lampPixels != null) scratch(4, count) else null
        // And the cloud there is at that instant, if there is any, through
        // the same inverse projection — a third disc rather than a second
        // pass, because working out which place a point of the disc is takes
        // longer than reading three maps at it. Half as fine each way in a
        // hurry: it is two pictures read at each place, and the wind.
        val veil = if (sky == null || !skyDue) null else coverHeld?.takeIf { it.size == count } ?: ByteArray(count)
        val reading = if (veil == null) null else sky?.at(ms)
        val rough = moved && hurried()
        // Another sky than the one it wears: a world that stands turns into
        // it, and one on the move only from what would be seen to be another.
        if (skyDue && !whole && paintedSky !== sky && (!hurried() || another(disc, turn, sky?.at(ms)))) turnInto()
        // Where there is no sea for the sun to be in, off the map as it
        // falls on the disc: the photograph has it in its own already —
        // see [SeaGlint].
        val mapped = plain ?: lit?.takeIf { !photographed() }
        val land = if (mapped == null) null else ByteArray(count)
        // And last night's lights, through the same projection again: a
        // fourth disc, drawn on the dark side only — see [drawWorld]. And
        // the glow of its sky in a fifth, which goes over the cloud and
        // not under it.
        val glow = if (lamps == null || !lampsDue) null else scratch(3, count)
        val aurora = if (lamps?.haze == null || !lampsDue) null else scratch(6, count)
        val cleanLights = lamps?.clean
        val smooth = Hemisphere.smoothMaps(view)
        // The maps' sizes, asked for here and not at every point: a
        // bitmap answers through a check that it has not been thrown
        // away, up to eight times for each of a quarter of a million, and
        // that was a third of the time all of this took on a phone that
        // had just been given a new version of the app.
        val dayW = day.width
        val dayH = day.height
        val nightW = night.width
        val nightH = night.height
        val projecting = lit != null || plain != null || dark != null || (veil != null && !rough) || glow != null || metres != null
        if (veil != null && reading != null && rough) roughly(disc, turn, reading, veil)
        if (projecting) Strips.over(count) { from, until ->
            for (at in from until until) {
                if (!disc.onWorld(at)) continue
                val u = disc.u(at, turn)
                val v = disc.v[at].toDouble()
                if (lit != null && dayPixels != null) {
                    lit[at] = if (smooth) {
                        Hemisphere.between(dayPixels, dayW, dayH, u, v)
                    } else {
                        sample(dayPixels, dayW, dayH, u, v)
                    }
                }
                if (plain != null && plainPixels != null) {
                    plain[at] = if (smooth) {
                        Hemisphere.between(plainPixels, dayW, dayH, u, v)
                    } else {
                        sample(plainPixels, dayW, dayH, u, v)
                    }
                }
                if (land != null && mapped != null && !SeaGlint.water(mapped[at])) land[at] = -1
                if (metres != null && hills != null) metres[at] = EarthHeights.over(hills, u, v).toInt().toShort()
                if (dark != null && nightPixels != null) {
                    dark[at] = if (smooth) {
                        Hemisphere.between(nightPixels, nightW, nightH, u, v)
                    } else {
                        sample(nightPixels, nightW, nightH, u, v)
                    }
                }
                if (mapLamps != null && lampPixels != null) {
                    mapLamps[at] = if (smooth) {
                        Hemisphere.between(lampPixels, nightW, nightH, u, v)
                    } else {
                        sample(lampPixels, nightW, nightH, u, v)
                    }
                }
                if (veil != null && reading != null && !rough) veil[at] = reading.over(u, v).toByte()
                if (glow != null && lamps != null) {
                    val steady = cleanLights?.at(u, v) ?: 0
                    glow[at] = NightLights.pixel(
                        lamps.mode, steady, lamps.rawAt(u, v, steady), disc.rho[at].toDouble(),
                        lamps.residueFloor, rawFloor = lamps.rawFloor
                    )
                    if (aurora != null) aurora[at] =
                        NightLights.wash(lamps.hazeAt(u, v), lamps.hazeFloor, disc.rho[at].toDouble(), lamps.believedAt(v))
                }
            }
        }
        if (lit != null) {
            if (!whole && paintedPhoto != null && picture != null && paintedPhoto !== picture) turnGround()
            dayDisc = into(dayDisc, lit, size)
            painted[0]++
        }
        if (plain != null) bareDisc = into(bareDisc, plain, size)
        if (land != null) {
            landDisc = masked(landDisc, land, size)
            painted[4]++
        }
        if (whole && metres == null) metresHeld = null
        if (metres != null) metresHeld = metres
        if (mapped != null) mapSeen = mapped
        if (metres != null || mapped != null) groundLitFor = null
        if (dark != null) {
            nightDisc = into(nightDisc, dark, size)
            painted[1]++
        }
        if (mapLamps != null) {
            nightLampDisc = into(nightLampDisc, mapLamps, size)
        } else if (whole) {
            nightLampDisc?.recycle()
            nightLampDisc = null
        }
        if (skyDue) {
            coverHeld = veil
            coverRough = rough && veil != null
            if (coverRough) postInvalidateDelayed(STILL_MS)
            skyPaintedMs = ms
            cloudsLitFor = null
            if (coverHeld != null) {
                painted[2]++
            } else {
                cloudDisc?.recycle()
                cloudDisc = null
            }
        }
        if (lampsDue) {
            lightDisc = if (glow == null) {
                lightDisc?.recycle()
                null
            } else {
                painted[3]++
                into(lightDisc, glow, size)
            }
            auroraDisc = if (aurora == null) {
                auroraDisc?.recycle()
                null
            } else {
                into(auroraDisc, aurora, size)
            }
        }
        if (whole) {
            turnedInto()
            groundTurned()
        }
        paintedTurn = turn
        bakedFor = key
        paintedPhoto = picture
        paintedSky = sky
        paintedLamps = lamps
        bakes++
    }

    /** What the discs were last painted from, by identity — see [bake]. */
    private var paintedPhoto: SatellitePhoto.Ground? = null
    private var paintedSky: Sky? = null
    private var paintedLamps: NightLightStore.Sky? = null

    /** The instant the sky was last painted at. */
    private var skyPaintedMs = 0L

    /**
     * Whether [sky] is another at [ms] than it was when it was painted: it
     * goes on by itself, and is painted again as often as the ball is, which
     * is every six minutes of the sun's way round; and on the move at every
     * one of the longer steps the ball is painted at then.
     */
    private fun skyMoved(sky: Sky?, ms: Long): Boolean =
        sky != null && sky.moves && abs(ms - skyPaintedMs) >= if (hurried()) SKY_STRIDE_MS else SKY_STEP_MS

    /** Whether [reading] is far from the cloud there is on the disc: told by a point in every sixty-one of it. */
    private fun another(disc: DiscProjection, turn: Double, reading: Sky.Reading?): Boolean {
        val was = coverHeld?.takeIf { it.size == disc.size * disc.size } ?: return true
        var sum = 0L
        var n = 0
        for (at in was.indices step 61) {
            if (!disc.onWorld(at)) continue
            sum += abs((reading?.over(disc.u(at, turn), disc.v[at].toDouble()) ?: 0) - (was[at].toInt() and 0xFF))
            n++
        }
        return sum > ANOTHER_SKY * n
    }

    /** Whether it was last painted half as fine each way as it is. */
    private var coverRough = false

    /** For the tests: whether it is. */
    internal fun coverRoughForTest(): Boolean = coverRough

    // -------------------------------------------------- on the move

    /**
     * The instant and the turn the world was last seen at, and when: what
     * its pace is told by — see [follow]; when it was last seen to be going;
     * and which way.
     */
    private var seenMs = 0L
    private var seenTurn = 0.0
    private var seenAt = Long.MIN_VALUE
    private var wentAt = Long.MIN_VALUE / 2
    private var goesEast = false

    /**
     * Looks how fast the world goes by: [ms] shown, and turned [spinDeg].
     *
     * It is on the move when it goes at more than [PACE] times the pace of
     * the clock, which is a degree of turn a second, told over a quarter of
     * a degree, which is about as little as can be seen to have moved.
     */
    private fun follow(ms: Long, spinDeg: Double) {
        val now = android.os.SystemClock.uptimeMillis()
        val turned = Hemisphere.wrap(spinDeg - seenTurn)
        val far = maxOf(abs(ms - seenMs), (abs(turned) * Hemisphere.DAY_MS / 360.0).toLong())
        val took = if (seenAt == Long.MIN_VALUE) Long.MAX_VALUE else now - seenAt
        if (far >= SEEN_MS && took < far / PACE) {
            wentAt = now
            if (turned != 0.0) goesEast = turned > 0.0
            // And is looked at again when it has stopped, or it would stay as it went by.
            if (finer != null) postInvalidateDelayed(STILL_MS)
        }
        if (far >= SEEN_MS || took >= SEEN_MS / PACE) {
            seenMs = ms
            seenTurn = spinDeg
            seenAt = now
        }
    }

    /** Whether the world is going by too fast to be looked at. On a screen, that is, and with something to paint it fine when it stops. */
    private fun hurried(): Boolean =
        finer != null && android.os.SystemClock.uptimeMillis() - wentAt < STILL_MS

    /** How far the ball is turned in its discs, in degrees. */
    private var paintedTurn = 0.0

    /**
     * How far the ball is to be turned in its discs for a world turned
     * [spinDeg]: to the nearest step, for one that stands or goes with the
     * hour. One that is being turned keeps the ones it has for as long as
     * they can be made to do — see [BallTurn] — and then has others as far
     * ahead of where it has got to as those had fallen behind.
     */
    private fun turnFor(spinDeg: Double): Double {
        steadyTurn()?.let { return it }
        if (!hurried() || dayDisc == null) return quantise(spinDeg)
        if (abs(Hemisphere.wrap(spinDeg - paintedTurn)) <= BallTurn.MOST_DEG) return paintedTurn
        val ahead = BallTurn.MOST_DEG - STEP_DEG
        return quantise(spinDeg + if (goesEast) ahead else -ahead)
    }

    /** The nets the ball's discs are drawn over this frame, the quick ones and the fine — see [BallTurn] — or null for as they are. */
    private var net: FloatArray? = null
    private var fineNet: FloatArray? = null
    private val knots by lazy { FloatArray(BallTurn.NUMBERS) }
    private val fineKnots by lazy { FloatArray(BallTurn.NUMBERS) }

    /** The net for a disc painted turned [turn], with the world turned [spinDeg] now. */
    private fun netFrom(turn: Double, spinDeg: Double, into: () -> FloatArray): FloatArray? {
        if (steadyTurn() != null) return null
        val goneOn = Hemisphere.wrap(spinDeg - turn)
        return if (abs(goneOn) < AS_PAINTED_DEG) null else BallTurn.net(goneOn, dst.left, dst.top, dst.width(), into())
    }

    /**
     * One of the world's discs, where the ground is now: on a ball that has
     * gone on since it was painted, [over] a net.
     *
     * A picture over a net takes no notice of how much of it the paint is
     * for, and does of the colours of its knots, which the picture is
     * multiplied by: so it is given as white of that much.
     */
    private fun drawDisc(canvas: Canvas, picture: Bitmap, paint: Paint, over: FloatArray? = net) {
        if (over == null) {
            canvas.drawBitmap(picture, null, dst, paint)
            return
        }
        val most = paint.alpha
        val share = if (most == 255) null else knotShares.also { if (it[0] ushr 24 != most) it.fill((most shl 24) or 0xFFFFFF) }
        paint.alpha = 255
        canvas.drawBitmapMesh(picture, BallTurn.CELLS, BallTurn.CELLS, over, 0, share, 0, paint)
        paint.alpha = most
    }

    private val knotShares by lazy { IntArray(BallTurn.NUMBERS / 2) }

    /**
     * One that hides all there is under it, the same way. The edge a ball
     * turns away from is a strip of nothing, a part of a pixel wide, and by
     * night the day would be seen through it: so the picture goes under
     * itself, as it is.
     */
    private fun drawGround(canvas: Canvas, picture: Bitmap, paint: Paint, over: FloatArray? = net) {
        if (over != null) canvas.drawBitmap(picture, null, dst, paint)
        drawDisc(canvas, picture, paint, over)
    }

    /** How much cloud there is over a disc, read at one point of every four, which the other three are the same as. */
    private fun roughly(disc: DiscProjection, turn: Double, reading: Sky.Reading, into: ByteArray) {
        val size = disc.size
        Strips.over(size / 2) { from, until ->
            for (line in from until until) for (n in 0 until size / 2) {
                val at = 2 * (line * size + n)
                // The first of the four that is on the world, and none that is
                // not: those are nothing, and are not written over after.
                var cover = 0
                var read = false
                for (k in 0..3) {
                    val on = at + (k and 1) + (k shr 1) * size
                    if (!disc.onWorld(on)) continue
                    if (!read) cover = reading.over(disc.u(on, turn), disc.v[on].toDouble())
                    read = true
                    into[on] = cover.toByte()
                }
            }
        }
    }

    /**
     * How much cloud there is at each point of the disc as it was last
     * painted, out of 255, for the sun to be put on — see [lightClouds] —
     * and which sun was, or nothing with it still to do.
     */
    private var coverHeld: ByteArray? = null
    private var cloudsLitFor: String? = null

    // ---------------------------------------------- one sky into another

    /**
     * The clouds the world was wearing when others came for it to wear, and
     * since when they have been turning into them.
     *
     * Turned through the hours the one sky goes on into the next by itself,
     * and there is nothing to be done. But a world that stands is brought a
     * new one once an hour, and in the morning another day's, and they were
     * changed at once under the eye: "sin salto". Two pictures laid one over
     * the other do it, for a second, and nothing has to be worked out again.
     */
    private var cloudWas: Bitmap? = null
    private var cloudWasAt = 0L

    /** Begins to: from what is seen now, which may be half way from others. */
    private fun turnInto() {
        val old = cloudDisc
        // A globe that is not on a screen is one picture, and wants it finished.
        if (lookUp == null || (old == null && cloudWas == null)) return
        val was = cloudWas
        // Half way already, on a world on the move: on from the same ones.
        if (was != null && hurried()) return
        val from = if (was == null) old else Bitmap.createBitmap(BAKE, BAKE, Bitmap.Config.ARGB_8888).also {
            val here = Canvas(it)
            val all = RectF(0f, 0f, BAKE.toFloat(), BAKE.toFloat())
            val t = turning()
            intoFocus.alpha = 255 - (255f * t).toInt()
            here.drawBitmap(was, null, all, intoFocus)
            asLight.alpha = (255f * t).toInt()
            old?.let { new -> here.drawBitmap(new, null, all, asLight) }
            was.recycle()
            old?.recycle()
        }
        cloudWas = from
        cloudWasAt = android.os.SystemClock.uptimeMillis()
        cloudDisc = null
    }

    /** How much of the new clouds there is over the old: all of them, with no old ones. */
    private fun turning(): Float = if (cloudWas == null) 1f else turned(cloudWasAt)

    private fun turned(since: Long): Float {
        val t = ((android.os.SystemClock.uptimeMillis() - since) / TURNING_MS).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** For the tests: that share. */
    internal fun turningForTest(): Float = turning()

    /** Lets the old ones go: they are gone, or the ball has turned and they are where they were. */
    private fun turnedInto() {
        cloudWas?.recycle()
        cloudWas = null
    }

    /** The clouds laid by [paint]: some of the old and some of the new, added up, while the ones turn into the others. */
    private fun layClouds(canvas: Canvas, paint: Paint) {
        val new = cloudDisc
        val was = cloudWas
        if (was == null) {
            new?.let { drawDisc(canvas, it, paint) }
            return
        }
        val t = turning()
        val both = canvas.saveLayer(dst, paint)
        intoFocus.alpha = 255 - (255f * t).toInt()
        drawDisc(canvas, was, intoFocus)
        asLight.alpha = (255f * t).toInt()
        new?.let { drawDisc(canvas, it, asLight) }
        canvas.restoreToCount(both)
    }

    /**
     * The clouds' disc in the light there is on it — see [CloudLight] — made
     * again when the sun has gone round it as far as a step of the turning
     * ball is: [spinDeg] is how far the disc is turned when it is drawn, so
     * the sun has gone as far the other way round it.
     *
     * Apart from [bake], for on the two views down a pole the world is
     * painted once and turned, and the sun stands still: what changes there
     * is which side of each cloud it is on. It is a tenth of the work of
     * finding where each point of the disc is on the earth.
     */
    private fun lightClouds(subLat: Double, spinDeg: Double) {
        val cover = coverHeld ?: return
        val disc = projection(Math.round(Math.sqrt(cover.size.toDouble())).toInt())
        val turned = quantise(spinDeg)
        val way = "$lit/${Math.round(subLat * 4.0)}/$turned/${quantise(pin)}"
        // Under a sun that goes round as fast as a finger can take it they
        // are lit again at every frame: half as fine each way, then, and
        // as fine as they are when it has stopped.
        // On the ball it is the clouds that go round, and the sun stands.
        val now = android.os.SystemClock.uptimeMillis()
        if (way != cloudsWay || cloudsLitFor == null) {
            cloudsHurried = finer != null && cloudsWay != null && now - cloudsTurnedAt < STILL_MS
            cloudsWay = way
            cloudsTurnedAt = now
        } else if (now - cloudsTurnedAt >= STILL_MS) {
            cloudsHurried = false
        }
        val step = if ((cloudsHurried || coverRough) && lit) 2 else 1
        if (step > 1) postInvalidateDelayed(STILL_MS)
        val key = "$way/$step"
        if (key == cloudsLitFor && cloudDisc != null) return
        val pixels = if (step > 1) scratch(7, cover.size / (step * step)) else scratch(2, cover.size)
        if (lit) {
            CloudLight.paint(disc, cover, sunOnDisc(subLat, turned), pixels, step)
        } else {
            for (at in pixels.indices) pixels[at] = SatelliteClouds.shade(cover[at].toInt() and 0xFF, disc.rho[at].toDouble())
        }
        cloudDisc = into(cloudDisc, pixels, disc.size / step)
        cloudsLitFor = key
        cloudLightings++
    }

    // ------------------------------------------------- the lie of the land

    /**
     * How high the ground is at each point of the disc as it was last
     * painted; the map's own colours there; and the light on it, with which
     * sun that was.
     */
    private var metresHeld: ShortArray? = null
    private var mapSeen: IntArray? = null
    private var reliefDisc: Bitmap? = null
    private var groundLitFor: String? = null

    /** For the tests: how many times the ground has been lit, and the picture of it. */
    private var groundLightings = 0

    internal fun groundLightingsForTest(): Int = groundLightings
    internal fun reliefForTest(): Bitmap? = reliefDisc

    /**
     * How high the ground stands all over the world — see [EarthHeights] —
     * or null until it is known, which a world on a screen has found out
     * somewhere else and does not wait for.
     */
    private fun heights(): ByteArray? {
        EarthHeights.ready()?.let { return it }
        val elsewhere = lookUp ?: return EarthHeights.read(resources)
        if (surveying) return null
        surveying = true
        elsewhere.execute {
            try {
                EarthHeights.read(resources)
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    surveying = false
                    invalidate()
                }
            } catch (e: Throwable) {
                // And is not tried again: with no room for it the world stays flat.
                android.util.Log.w("HemisphereView", "the heights could not be read", e)
            }
        }
        return null
    }

    private var surveying = false

    /**
     * The way to the sun in the frame of the ground's disc, by the step: on
     * the ball it stands still but for the seasons, since it is the disc that
     * is painted turned; and round a disc that is turned, or from over you,
     * it goes as the hour does.
     */
    private fun sunOnGround(spinDeg: Double): DoubleArray {
        val sun = Hemisphere.project(view, Math.round(sunLat * 2.0) / 2.0, 0.0, 0.0, quantise(pin), hereLat())
        return turnedBy(sun, quantise(Hemisphere.discTurn(view, pin - spinDeg, pin)))
    }

    /** How far north of the equator the sun is, in the frame that is being drawn. */
    private var sunLat = 0.0

    /**
     * The light on the mountains — see [GroundLight] — made again when the
     * ground has been painted, or the sun has gone a step round it. Half as
     * fine each way on the move.
     */
    private fun lightGround(sun: DoubleArray): Bitmap? {
        val metres = metresHeld ?: return null
        val colours = mapSeen?.takeIf { it.size == metres.size } ?: return null
        val step = if (hurried()) 2 else 1
        val key = "${sun[0]}/${sun[1]}/${sun[2]}/$step"
        if (key == groundLitFor && reliefDisc != null) return reliefDisc
        val disc = projection(BAKE)
        val pixels = if (step > 1) scratch(7, metres.size / (step * step)) else scratch(2, metres.size)
        GroundLight.paint(disc, metres, colours, sun, pixels, step)
        groundLitFor = key
        groundLightings++
        return into(reliefDisc, pixels, disc.size / step).also { reliefDisc = it }
    }

    /**
     * Lays it over the ground, where the ground is: the one that is as fine
     * as the glass, if there is one and the sun is still about where it was
     * for it, and until then and as it comes the quick one.
     */
    private fun layRelief(canvas: Canvas, sun: DoubleArray, spin: Float, cx: Float, cy: Float, sharp: FineWorld.Discs?) {
        val crisp = sharp?.relief?.takeIf { near(sun, sharp.of.sun) }
        val now = android.os.SystemClock.uptimeMillis()
        // It comes in with the ground it was painted with, and by itself when
        // the sun has come back to where it was for it.
        if (crisp == null) reliefAt = 0L
        else if (reliefWith != fineAt) reliefAt = fineAt
        else if (reliefAt == 0L) reliefAt = now
        if (sharp != null) reliefWith = fineAt
        val t = if (crisp == null) 0f else ((now - reliefAt) / FOCUS_MS.toFloat()).coerceAtMost(1f)
        val share = t * t * (3f - 2f * t)
        if (crisp != null && t < 1f) postInvalidateOnAnimation()
        canvas.save()
        canvas.rotate(-spin, cx, cy)
        if (share < 1f) lightGround(sun)?.let {
            intoFocus.alpha = 255 - (255f * share).toInt()
            drawDisc(canvas, it, intoFocus)
        }
        if (crisp != null) {
            intoFocus.alpha = (255f * share).toInt()
            drawDisc(canvas, crisp, intoFocus, fineNet)
        }
        canvas.restore()
    }

    private var reliefAt = 0L

    /** And when the ground had come that it was last seen with. */
    private var reliefWith = -1L

    /** Whether two suns are as near to one another as the ends of what [BallTurn] makes up for. */
    private fun near(a: DoubleArray, b: DoubleArray?): Boolean =
        b != null && a[0] * b[0] + a[1] * b[1] + a[2] * b[2] > NEAR_SUN

    /** The way to the sun in the frame of a disc that is drawn turned by [turnedDeg]: across it, down it and towards the eye. */
    private fun sunOnDisc(subLat: Double, turnedDeg: Double): DoubleArray {
        return turnedBy(Hemisphere.project(view, subLat, 0.0, 0.0, pin, hereLat()), turnedDeg)
    }

    private fun turnedBy(sun: DoubleArray, degrees: Double): DoubleArray {
        val a = Math.toRadians(degrees)
        return doubleArrayOf(sun[0] * cos(a) - sun[1] * sin(a), sun[0] * sin(a) + sun[1] * cos(a), sun[2])
    }

    /** What the clouds were last lit for, when that changed, and whether it had only just changed before. */
    private var cloudsWay: String? = null
    private var cloudsTurnedAt = 0L
    private var cloudsHurried = false

    /** For the tests: how many times the clouds have been lit. */
    private var cloudLightings = 0

    internal fun cloudLightingsForTest(): Int = cloudLightings

    /** For the tests: how many times each disc has been painted — the ground, the night, the cloud, the lights and the land. */
    private val painted = IntArray(5)

    internal fun paintedForTest(): List<Int> = painted.toList()

    /** For the tests: how many points across the world is painted, nought before it is. */
    internal fun grainForTest(): Int = dayDisc?.width ?: 0

    /** The lights of last night, projected, for the dark side. */
    private var lightDisc: Bitmap? = null

    /** And the aurora there was over them, as it was photographed. */
    private var auroraDisc: Bitmap? = null

    /**
     * The pixels written into [existing] if it is a disc of this size, or
     * into a new one. The discs used to be created afresh from their
     * pixels each bake, which is another three megabytes a frame.
     */
    private fun into(existing: Bitmap?, pixels: IntArray, size: Int): Bitmap {
        val disc = existing?.takeIf {
            !it.isRecycled && it.isMutable && it.width == size && it.height == size
        } ?: Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        disc.setPixels(pixels, 0, size, 0, 0, size, size)
        return disc
    }

    /**
     * The same for a disc that is only how much there is of something, a
     * byte a point. To be cut out of what is under it, and not to be what is
     * let through: a picture of bytes is drawn as a mask here and as a
     * picture there, and as a mask what is nought in it is left alone.
     */
    private fun masked(existing: Bitmap?, share: ByteArray, size: Int): Bitmap {
        val disc = existing?.takeIf { !it.isRecycled && it.width == size } ?: Bitmap.createBitmap(size, size, Bitmap.Config.ALPHA_8)
        disc.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(share))
        return disc
    }

    /** The scratch pixels for one disc, kept between bakes. */
    private val scratch = arrayOfNulls<IntArray>(8)

    private fun scratch(slot: Int, count: Int): IntArray {
        scratch[slot]?.let { if (it.size == count) return it }
        return IntArray(count).also { scratch[slot] = it }
    }

    /**
     * The inverse projection, kept — see [DiscProjection], which says why.
     * One per view and size, which is one, since neither changes while
     * anybody is looking.
     */
    private var disc: DiscProjection? = null

    private fun projection(size: Int): DiscProjection {
        val over = hereLat()
        disc?.let { if (it.view == view && it.size == size && it.hereLat == over) return it }
        return DiscProjection.of(view, size, over).also {
            disc = it
            projections++
        }
    }

    /**
     * A map's pixels, read out once rather than once per bake.
     *
     * Two maps, half a million pixels each, that were copied out of their
     * bitmaps every time the ball was painted. Kept by identity:
     * the day map is a different bitmap when the month has turned. The
     * night map's are kept for the whole process, taken apart — see
     * [nightParts].
     */
    private val mapPixelsFor = arrayOfNulls<Bitmap>(1)
    private val mapPixelsHeld = arrayOfNulls<IntArray>(1)

    private fun mapPixels(map: Bitmap, slot: Int): IntArray {
        mapPixelsHeld[slot]?.let { if (mapPixelsFor[slot] === map) return it }
        return IntArray(map.width * map.height).also {
            map.getPixels(it, 0, map.width, 0, 0, map.width, map.height)
            mapPixelsFor[slot] = map
            mapPixelsHeld[slot] = it
        }
    }

    /**
     * The night map's ground and lights — see [NightGround] — worked out
     * once for every view there is: it is the same map, and taking it
     * apart is a blur of half a million pixels.
     *
     * Which a world on a screen does not wait for: it is done where the
     * weather is looked up — see [lookUp] — and until it has been, the
     * lights are left on the ground they came with, and there are none
     * apart. The discs are painted again when it is ready.
     */
    private fun nightParts(night: Bitmap): Pair<IntArray, IntArray?> {
        synchronized(nightPartsLock) {
            nightPartsHeld?.takeIf { nightPartsWidth == night.width && nightPartsHeight == night.height }?.let { return it }
        }
        val pixels = IntArray(night.width * night.height)
        night.getPixels(pixels, 0, night.width, 0, 0, night.width, night.height)
        val elsewhere = lookUp ?: return splitNight(pixels, night.width, night.height)
        if (!splitting) {
            splitting = true
            val width = night.width
            val height = night.height
            elsewhere.execute {
                try {
                    splitNight(pixels, width, height)
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        splitting = false
                        bakedFor = null
                        invalidate()
                    }
                } catch (e: Throwable) {
                    // And is not tried again: it would be at every frame.
                    android.util.Log.w("HemisphereView", "the night map could not be taken apart", e)
                }
            }
        }
        return pixels to null
    }

    /** Whether the night map is being taken apart somewhere else. */
    private var splitting = false

    private fun splitNight(pixels: IntArray, width: Int, height: Int): Pair<IntArray, IntArray> = synchronized(NightGround) {
        nightPartsHeld?.takeIf { nightPartsWidth == width && nightPartsHeight == height }
            ?: NightGround.split(pixels, width, height).also {
                synchronized(nightPartsLock) {
                    nightPartsHeld = it
                    nightPartsWidth = width
                    nightPartsHeight = height
                    nightSplits++
                }
            }
    }

    /**
     * The day map's pixels with the day's photograph laid over them —
     * see [SatellitePhoto.over] — or the map's own where there is no
     * photograph, or none its size. Kept for as long as it is the same
     * photograph over the same map: laying one is half a million pixels,
     * and a ball that is turning is painted again every few degrees.
     */
    private var groundHeld: IntArray? = null
    private var groundMap: Bitmap? = null
    private var groundPhoto: SatellitePhoto.Ground? = null

    /** And at which step of the one giving way to the next — see [PhotoDays] — with each of them as it was laid, to be put together again at the one after. */
    private var groundStep = 0L
    private var groundsLaid = emptyList<Pair<SatellitePhoto.Picture, IntArray>>()

    private fun ground(map: IntArray, day: Bitmap, ms: Long): IntArray {
        val wearing = photo ?: return map
        val step = wearing.stepAt(ms)
        groundHeld?.let { if (groundMap === day && groundPhoto === wearing && groundStep == step) return it }
        val before = if (groundMap === day) groundsLaid else emptyList()
        val worn = ArrayList<Pair<SatellitePhoto.Picture, IntArray>>(2)
        val laid = wearing.laid(step, day.width) { picture ->
            if (picture == null) return@laid map
            val (_, pixels) = before.firstOrNull { it.first === picture }
                ?: SatellitePhoto.over(map, day.width, day.height, picture)?.let { grounds++; picture to it }
                ?: return@laid null
            worn += picture to pixels
            pixels
        } ?: return map
        groundHeld = laid
        groundMap = day
        groundPhoto = wearing
        groundStep = step
        groundsLaid = worn
        return laid
    }

    /**
     * The ground as it was when another photograph came to be laid on it, and
     * since when it has been turning into this one: once a day, on a clock
     * that is looked at when it comes — see [turnInto]. A world that is wound
     * goes from the one to the next by night.
     */
    private var groundWas: Bitmap? = null
    private var groundWasAt = 0L

    private fun turnGround() {
        if (lookUp == null || offNow() != 0L) return
        groundWas?.recycle()
        groundWas = dayDisc
        groundWasAt = android.os.SystemClock.uptimeMillis()
        dayDisc = null
    }

    private fun groundTurned() {
        groundWas?.recycle()
        groundWas = null
    }

    /** Whether the ground as it was last painted is the day's photograph: one that is not the map's size is not laid. */
    private fun photographed(): Boolean = photo != null && groundPhoto === photo

    /** For the tests: how many times a photograph has been laid over a map. */
    private var grounds = 0

    internal fun groundsForTest(): Int = grounds

    /** For the tests: how many times the world has been painted into the disc. */
    private var bakes = 0

    internal fun bakesForTest(): Int = bakes

    /** For the tests: how many times the projection itself was worked out. */
    private var projections = 0

    internal fun projectionsForTest(): Int = projections

    /**
     * What the ball is painted turned by: a step of a degree and a half,
     * which is six minutes.
     *
     * It was six degrees while the world was moving, because a projection
     * of a quarter of a million points cost more than a frame: the world
     * stuttered exactly while it was being moved, and came home through a
     * series of stills. The projection was kept then — see
     * [DiscProjection] — which left a subtraction per pixel, and it went at
     * a degree and a half like the still one: a dozen points of the glass
     * at a time. What it goes by now is in between — see [turnFor] — for
     * where it is painted is no longer where it has to be drawn.
     */
    private fun quantise(spinDeg: Double): Double = Math.round(spinDeg / STEP_DEG).toDouble() * STEP_DEG

    private fun sample(pixels: IntArray, w: Int, h: Int, u: Double, v: Double): Int {
        val x = (u * w).toInt().coerceIn(0, w - 1)
        val y = (v * h).toInt().coerceIn(0, h - 1)
        return pixels[y * w + x] or (0xFF shl 24)
    }

    // ------------------------------------------------------------ drawing

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        // Space is black on this face whatever the theme, for the same
        // reason it is on the solar system: a white ground behind the
        // earth is a diagram of a planet and the point of this one is
        // that it is a window.
        if (ground) canvas.drawColor(SPACE)

        geared?.let { if (it.follow(skyMs, android.os.SystemClock.uptimeMillis(), skyHoldsMoon)) postInvalidateOnAnimation() }
        val ms = nowMs()
        val sub = underSun(ms)
        val subLat = sub[0]
        val subLon = sub[1]
        // Where the sun is pinned for this frame: where it was put, or,
        // from over you, wherever it has got to — see [pin].
        pin = if (view == Hemisphere.View.HERE) Hemisphere.hereSunAt(subLon, longitude) else sunAt
        // Nothing is drawn round the rim where the rim is not a bearing
        // — see [Hemisphere.hasRimScale]. On the ball the ring was out by
        // an hour and a half and labelled longitudes on the far side of
        // the world, and the notches were fifteen-degree meridians drawn
        // fifteen degrees apart on a projection where they are not.
        val rimScale = Hemisphere.hasRimScale(view)
        // And the world takes the room the ring is not using — but only
        // as much as leaves the sun somewhere to stand. At 0.47 the sun
        // mark was off the side of the view entirely, which is what
        // turning the ring off has quietly done on every view since the
        // switch existed.
        //
        // Opened out with a pinch, and the ring gives way as it goes: it
        // is furniture and the earth is the instrument. Its own radius
        // does not move — a scale that slides about is not a scale — it
        // simply fades, and is gone before the world reaches it.
        val fade = if (rimScale) Hemisphere.ringFade(zoom) else 0f
        val ring = ringed() && fade > 0.01f
        val ringR = min(w, h) * Hemisphere.WORLD_RINGED
        val r = min(w, h) * worldShare()
        val cx = w / 2f
        val cy = h / 2f
        // Where the two marks stand: one distance for both, so the gap
        // between them is only ever an angle.
        val marksAt = marksAt(r)
        val sunLeft = Hemisphere.sunFade(zoom)

        // The weather of the day the world is wound to, which on a globe
        // standing at now is simply today's. Asked once a second rather
        // than once a frame: the answer is a lookup on disk, and sixty of
        // those a second on the thread that draws is sixty too many. And
        // at once for another hour, which is what the hourly clouds come
        // by: asked only for another day, a world turned through the
        // hours wore one of them for a second and then jumped to wherever
        // the finger had got to.
        // The world itself is asked for first: what is looked up somewhere
        // else is looked up in the order it is asked.
        projected()
        if (cloudsOn != null || lightsOn != null || photoOn != null) {
            val hour = Math.floorDiv(ms, LiveClouds.HOUR_MS)
            val at = android.os.SystemClock.uptimeMillis()
            val another = hour != cloudsAskedHour
            // While the moon is carrying the days past — in the hand, or
            // on its way home — or the sky beside the world is, another
            // day's weather is not sent for at every one of them: see
            // [CLOUDS_DAY_MS]. A frame is asked for when that has passed,
            // so the day the moon is left on has its own weather whether or
            // not anything else moves.
            val hurried = (moonHeld || gliding || geared?.going == true) && at - cloudsAskedAt < CLOUDS_DAY_MS
            if (another && hurried) {
                catchUps++
                postInvalidateDelayed(CLOUDS_DAY_MS)
            }
            if ((another && !hurried) || at - cloudsAskedAt >= CLOUDS_ASK_MS) {
                cloudsAskedHour = hour
                cloudsAskedAt = at
                // Somewhere else, for a world on a screen — see
                // [wearLater]. For one standing at now it was looked up
                // here, on the thread that draws, since the answer is
                // nearly always the one already held; the first time it
                // is not, and nothing was drawn until every picture on
                // the phone had been made into a sky.
                val elsewhere = lookUp
                if (elsewhere != null) wearLater(elsewhere, ms) else for (ask in asking()) ask(ms)()
            }
        }
        sunLat = subLat
        follow(ms, -subLon + pin)
        bake(-subLon + pin, ms)
        refine(-subLon + pin)
        if (starry()) {
            Hemisphere.amongStars(view, Ephemeris.sunRightAscensionDeg(ms), pin, hereLat(), behind.turn)
            SkyBehind.draw(canvas, w, h, r, ms, if (moonOnRim()) null else moonMs(ms), behind)
        }
        drawWorld(canvas, cx, cy, r, subLat, subLon, ms)
        if (showSun && sunLeft > 0.01f) drawSunMark(canvas, cx, cy, r, marksAt, sunLeft)
        if (moonOnRim()) drawMoonMark(canvas, cx, cy, r, marksAt, moonMs(ms))
        if (ring) drawAlarms(canvas, cx, cy, ringR, fade)
        drawPlaces(canvas, cx, cy, r, subLon)
        if (located) drawYou(canvas, cx, cy, r, subLat, subLon, ring)
        if (ring) drawHours(canvas, cx, cy, ringR, fade)
        drawLegend(canvas, cx, cy, r)
    }

    /**
     * Where another day's weather is looked up while the world is being
     * turned, or null for on the thread that draws.
     *
     * Looking it up is reading photographs off the disc and making a
     * sky of them: two for the veil, one for the ground, two for the
     * lights. On the thread that draws that is a frame that takes as
     * long as all of that takes, at every midnight a finger carries the
     * world past — reported from a phone as the world "stuttering
     * between one day and the next, to load images, I suppose", which is
     * exactly what it was doing.
     *
     * Null is how it always was and how a globe that is not on a screen
     * still is: the widget draws one picture and wants it finished. The
     * app hands over [ELSEWHERE].
     */
    internal var lookUp: java.util.concurrent.Executor? = null

    /**
     * How much of the cloud and of the day's photograph is on the world
     * this frame: less and less of it ahead of now — see [WeatherAhead] —
     * and the first of it, looked up somewhere else, coming on over
     * [WEATHER_IN_MS].
     */
    private fun weatherShown(): Float {
        val left = WeatherAhead.left(offNow())
        if (weatherSince == 0L) return left
        val t = ((android.os.SystemClock.uptimeMillis() - weatherSince) / WEATHER_IN_MS).coerceIn(0f, 1f)
        if (t >= 1f) weatherSince = 0L else postInvalidateOnAnimation()
        return left * t * t * (3f - 2f * t)
    }

    /** When the first of the weather began to come on, or nought. */
    private var weatherSince = 0L

    /** For the tests: that share. */
    internal fun weatherShownForTest(): Float = weatherShown()

    /** The instant last asked about, and whether an answer is still on its way. */
    private var wantedMs = 0L
    private var lookingUp = false

    /** For the tests: whether an answer about another day is on its way. */
    internal fun lookingUpForTest(): Boolean = lookingUp || projecting != null

    /**
     * Everything this globe asks the stores, as one question that can be
     * put on any thread, and whose answer is a thing to be done on this
     * one: wear it.
     *
     * Taken hold of here, where the globe's own fields can be read, and
     * not where the question is put.
     *
     * The day's weather, and then the night's lights: two questions, so
     * that the clouds are on as soon as there are clouds, and do not wait
     * for the lights to be worked out as well.
     */
    private fun asking(): List<(Long) -> (() -> Unit)> {
        val sky = cloudsOn
        val ground = photoOn
        val named = cloudsDayOn
        val lamps = lightsOn
        val weather = { ms: Long ->
            val veil = sky?.invoke(ms)
            val picture = ground?.invoke(ms)
            val day = named?.invoke(ms)
            val wear: () -> Unit = {
                val another = (sky != null && veil !== clouds) || (ground != null && picture !== photo)
                // The first of it comes on over a moment and not all at once.
                if (lookUp != null && clouds == null && photo == null && (veil != null || picture != null)) {
                    weatherSince = android.os.SystemClock.uptimeMillis().coerceAtLeast(1L)
                }
                if (sky != null) clouds = veil
                if (ground != null) photo = picture
                if (named != null) {
                    cloudsWorn = day?.day
                    cloudsOff = day?.offDays ?: 0
                }
                if (another) onDressed?.invoke()
            }
            wear
        }
        if (lamps == null) return listOf(weather)
        return listOf(weather, { ms: Long ->
            val lit = lamps(ms)
            val wear: () -> Unit = { lights = lit }
            wear
        })
    }

    /** Told each time the world has put on another day's weather, or another hour's. */
    var onDressed: (() -> Unit)? = null

    /**
     * The weather of [ms], looked up somewhere else and worn when it
     * comes back. Until then the world goes on wearing what it has,
     * which is the day before's or the day after's and is on the glass
     * already.
     *
     * One question at a time. A world thrown hard goes through a day in
     * a few frames, and a question put for every one of them is a queue
     * of days nobody is looking at any more: the one asked last is the
     * one that is asked next.
     *
     * And the first of all, as the app opens. The hour's two pictures, the
     * day's two and the night's four are a second or more of work on a
     * phone, and it was done before the first frame, twice over: a white
     * window for as long as it took — and with a new picture landing every
     * second while a year of them came down, one that did not end. The
     * world is drawn at once in its map, and the weather comes on when it
     * is ready.
     */
    private fun wearLater(elsewhere: java.util.concurrent.Executor, ms: Long) {
        wantedMs = ms
        if (lookingUp) return
        lookingUp = true
        val asks = asking()
        for ((n, ask) in asks.withIndex()) elsewhere.execute {
            // A store that cannot answer leaves the world as it is, and
            // leaves it able to ask again: the same store asked on the
            // thread that draws would have taken the app down with it.
            // Whatever it is, running out of memory too.
            val wear = try {
                ask(ms)
            } catch (e: Throwable) {
                android.util.Log.w("HemisphereView", "the weather of another day could not be looked up", e)
                null
            }
            // By the looper and not by the view: a view that is not on a
            // screen keeps what it is posted until it is on one.
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                // Not if the world has been let go and is back at now: an
                // answer about the day it was turned to would be laid over
                // it, until the next.
                if (offNow() != 0L || abs(ms - nowMs()) < LiveClouds.HOUR_MS) {
                    wear?.invoke()
                    invalidate()
                }
                if (n < asks.size - 1) return@post
                lookingUp = false
                // And then whatever was asked while this was on its way,
                // if it is about another hour.
                val now = wantedMs
                if (Math.floorDiv(now, LiveClouds.HOUR_MS) != Math.floorDiv(ms, LiveClouds.HOUR_MS)) lookUp?.let { wearLater(it, now) }
            }
        }
    }

    /**
     * A word on the face when what it wears is not what it seems: last
     * night's lights further behind than is ordinary — see
     * [NightLights.overdue] — or clouds of another day than the one the
     * world is wound to, because the phone has no picture of that one.
     *
     * Only then. The settings say which night the lights are of and which
     * days of clouds the phone has every time; the globe says so only when
     * the honest answer is "not the day you think", because a date on a
     * clock face is a thing that is read, and a date that is always there
     * stops being read.
     */
    private fun drawLegend(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val text = legendText() ?: return
        val side = min(width, height).toFloat()
        ink.typeface = PRINT
        ink.textAlign = Paint.Align.CENTER
        // Under the world, where a legend goes: below the ring of hours
        // and the sun and the moon, which between them reach as far as
        // [LEGEND_CLEAR] of the shorter side from the middle. It was laid
        // across the world itself, four fifths of the way down it — a
        // date printed over the southern ocean while a finger was turning
        // the planet to look at that ocean.
        //
        // Only where there is an under. A face as wide as it is tall has
        // the world from edge to edge, and there the word stays on it,
        // small, as it was: a legend off the bottom of the picture is no
        // legend.
        val below = cy + side * LEGEND_CLEAR + side * LEGEND_SIZE * 1.4f
        val fits = below + side * LEGEND_SIZE * 0.6f <= height
        ink.textSize = if (fits) side * LEGEND_SIZE else r * 0.062f
        val y = if (fits) below else cy + r * 0.80f
        legendAt = y
        val half = ink.measureText(text) / 2f + ink.textSize * 0.6f
        fill.color = 0xB0000000.toInt()
        rim.set(cx - half, y - ink.textSize * 0.95f, cx + half, y + ink.textSize * 0.40f)
        canvas.drawRoundRect(rim, ink.textSize * 0.6f, ink.textSize * 0.6f, fill)
        ink.color = theme.numeral
        ink.alpha = 220
        canvas.drawText(text, cx, y, ink)
        ink.alpha = 255
    }

    /** For the tests: the word on the face, if there is one this frame. */
    internal fun legendForTest(): String? = legendText()

    /** For the tests: how far down the face the legend's line of text was last drawn, in pixels. */
    private var legendAt = Float.NaN

    internal fun legendAtForTest(): Float = legendAt

    /** What the legend says, or null for a face with nothing to own up to. */
    private fun legendText(): String? {
        val phrases = ArrayList<String>(3)
        // Which day the world has been wound to, whenever that is not
        // today. Turning the planet goes through hours and the moon goes
        // through days, and neither says which day it has got to: the
        // terminator looks the same on any of them.
        woundDay()?.let { phrases += it }
        // Within the year the phone keeps pictures of: further off nobody
        // takes them for that night's.
        lights?.takeIf { abs(offNow()) <= DailyImageStore.YEAR_DAYS * Hemisphere.DAY_MS }?.let { sky ->
            val parts = ArrayList<String>(2)
            sky.clean?.let {
                if (NightLights.overdue(raw = false, lagDays = it.lagDays)) {
                    parts += context.getString(R.string.lights_clean_short, dayText(it.day))
                }
            }
            sky.raw?.let {
                if (NightLights.overdue(raw = true, lagDays = it.lagDays)) {
                    parts += context.getString(R.string.lights_raw_short, dayText(it.day))
                }
            }
            if (parts.isNotEmpty()) {
                phrases += context.getString(R.string.hemisphere_lights_legend, parts.joinToString(" · "))
            }
        }
        // The clouds, whenever they are not the day's own: a globe wound
        // to a day the phone has no photograph of is wearing another
        // day's weather, and says which. The same when it is the
        // photograph itself that is worn and not a veil made of one.
        if (cloudsOff != 0) {
            val said = when {
                photo != null -> R.string.hemisphere_photo_legend
                clouds != null -> R.string.hemisphere_clouds_legend
                else -> 0
            }
            if (said != 0) cloudsWorn?.let { phrases += context.getString(said, dayText(it)) }
        }
        return if (phrases.isEmpty()) null else phrases.joinToString(" · ")
    }

    /**
     * The day the world is wound to, as the phone's own calendar names
     * it, or nothing while that is still today; beside the sky, which goes
     * through centuries and has a date of its own to say them with, what
     * that says, where it does not say it itself.
     */
    private fun woundDay(): String? {
        if (offNow() == 0L) return null
        val today = java.util.Calendar.getInstance()
        today.timeInMillis = nowMs() - offNow()
        val shown = java.util.Calendar.getInstance()
        shown.timeInMillis = nowMs()
        val sameYear = today.get(java.util.Calendar.YEAR) == shown.get(java.util.Calendar.YEAR)
        if (sameYear &&
            today.get(java.util.Calendar.DAY_OF_YEAR) == shown.get(java.util.Calendar.DAY_OF_YEAR)
        ) {
            return null
        }
        if (geared != null) return dayBeside?.invoke()
        // The year as well once it is another one: the moon goes round
        // twelve times in one and nothing stops a finger going on.
        return android.text.format.DateFormat
            .format(if (sameYear) "EEE d MMM" else "EEE d MMM yyyy", shown).toString()
    }

    /** A day of the lights as a person reads it: the day and the month. */
    private fun dayText(day: String): String {
        val ms = NightLights.dayMs(day) ?: return day
        val utc = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        utc.timeInMillis = ms
        return android.text.format.DateFormat.format("d MMM", utc).toString()
    }

    /**
     * The earth, lit on one side.
     *
     * The day disc, then the night disc clipped to the shadow. The line
     * between them is the terminator — where the sun is on the horizon —
     * and it is drawn as a real curve rather than a straight edge because
     * on any of these projections it is not one, except twice a year.
     */
    private fun drawWorld(
        canvas: Canvas, cx: Float, cy: Float, r: Float, subLat: Double, subLon: Double, ms: Long
    ) {
        val day = dayDisc
        val night = nightDisc
        dst.set(cx - r, cy - r, cx + r, cy + r)
        if (day == null || night == null) {
            // No maps: a plain ball rather than nothing, so the clock is
            // still a clock on a device that would not decode them.
            fill.color = 0xFF1B3A5C.toInt()
            canvas.drawCircle(cx, cy, r, fill)
            return
        }
        // As fine as the glass, when it has stood still for long enough to
        // have been painted so: over the other as it comes into focus.
        val sharp = fine
        val focus = focus()
        // The flat views turn; the globe was baked already turned, and is
        // turned on from there — see [BallTurn]. Each its own way — see
        // [Hemisphere.discTurn], which is where the south view's was the
        // north's for as long as there was one.
        val spin = Hemisphere.discTurn(view, subLon, pin).toFloat()
        net = netFrom(paintedTurn, pin - subLon) { knots }
        fineNet = sharp?.let { netFrom(it.of.turn, pin - subLon) { fineKnots } }
        canvas.save()
        path.reset()
        path.addCircle(cx, cy, r, Path.Direction.CW)
        canvas.clipPath(path)

        // How much of the day's weather is on the world: all of it, but
        // ahead of now, and as the first of it comes on.
        val shown = weatherShown()
        partly.alpha = (255f * shown).toInt()
        // And what is under it while it comes: the map, or the photograph
        // there was before it.
        val map = bareDisc?.takeIf { shown < 1f && photo != null }
        val going = if (groundWas == null) 1f else turned(groundWasAt)
        if (going < 1f) postInvalidateOnAnimation() else groundTurned()
        val bare = map ?: groundWas
        val laid = photographed()
        canvas.save()
        canvas.rotate(-spin, cx, cy)
        lay(canvas, bare ?: day, sharp?.day, focus)
        canvas.restore()
        // The mountains, on the map: a photograph has its own light on it.
        if (lit && !level && (map != null || !laid)) layRelief(canvas, sunOnGround(pin - subLon), spin, cx, cy, sharp)
        // The sun in the sea lies on the map, and under the photograph
        // where there is one going or coming, which has its own: the
        // patch, which stands still under the sun, less the land there is
        // there now.
        val land = landNow(focus)
        if (lit && land != null && (map != null || !laid)) {
            val patch = sunInSea(subLat)
            val layer = canvas.saveLayer(dst, null)
            maskSrc.set(0, 0, patch.width, patch.height)
            canvas.drawBitmap(patch, maskSrc, dst, blit)
            canvas.rotate(-spin, cx, cy)
            drawDisc(canvas, land, cutOut, if (land === sharp?.land) fineNet else net)
            canvas.restoreToCount(layer)
        }
        if (bare != null) {
            canvas.save()
            canvas.rotate(-spin, cx, cy)
            if (map == null) partly.alpha = (255f * going).toInt()
            drawDisc(canvas, day, partly)
            partly.alpha = (255f * shown).toInt()
            canvas.restore()
        }
        // The clouds go on the daylit map, white, as the sun lights them;
        // the night layer goes over them, where by night they are seen
        // only by the cities they put out and the moon on their tops —
        // see below.
        if (shown > 0f) lightClouds(subLat, spin.toDouble())
        if (cloudWas != null) {
            if (turning() < 1f) postInvalidateOnAnimation() else turnedInto()
        }
        val clouded = shown > 0f && (cloudDisc != null || cloudWas != null)
        putOut.alpha = Math.round(Moonlight.CLOUD_HIDES * 255.0 * shown).toInt()
        onlyCloud.alpha = (255f * shown).toInt()
        // The sun's light over the ground: all of it under the sun, and
        // less and warmer towards the edge of the night — see
        // [GlobeLight.colour]. In the frame of the glass, like the night's
        // mask, so it needs no turning. The clouds have had theirs, and
        // have their shadows with them — see [CloudLight].
        if (lit) {
            sunShade(subLat, if (laid) shown else 0f)?.let {
                maskSrc.set(0, 0, it.width, it.height)
                canvas.drawBitmap(it, maskSrc, dst, sunOn)
            }
        }
        if (clouded) {
            canvas.save()
            canvas.rotate(-spin, cx, cy)
            layClouds(canvas, partly)
            canvas.restore()
        }

        // The night side, over the day one, through a mask of where the
        // sun has set.
        //
        // A mask rather than a path, which is what this was. The
        // terminator is a closed curve on the flat views, and it encloses
        // the *lit* half in summer and the *dark* half in winter — so a
        // path that always subtracted it drew midwinter inside out, with
        // Europe dark at noon. At the equinox it is worse: the curve
        // collapses onto a straight line through both poles, encloses
        // nothing at all, and the whole world went dark. None of that can
        // happen to an answer worked out per pixel.
        val mask = nightMask(subLat) ?: run { canvas.restore(); return }
        val layer = canvas.saveLayer(dst, null)
        canvas.save()
        canvas.rotate(-spin, cx, cy)
        drawGround(canvas, night, blit)
        canvas.restore()
        // And a scrim, so the unlit half reads as unlit rather than as a
        // differently coloured map.
        fill.color = 0xFF000000.toInt()
        fill.alpha = 0xFF - SCRIM_LEAVES
        canvas.drawCircle(cx, cy, r, fill)
        fill.alpha = 255
        // The map's own lights, which [NightGround] took off the ground
        // under them, added back as much as the scrim leaves of a light:
        // the map as it was, to the grey, where there is no cloud; and
        // where there is, [Moonlight.CLOUD_HIDES] of the thickest's put
        // out, and the ground under it left as it is.
        val lampsLit = NightLights.lampsBy(SkyAge.yearOf(ms))
        nightLampDisc?.takeIf { mapLights && lampsLit > 0f }?.let { lamps ->
            val own = if (clouded) canvas.saveLayer(dst, added) else -1
            canvas.save()
            canvas.rotate(-spin, cx, cy)
            layLight(canvas, lamps, sharp?.lamps, focus, addedLamps, (SCRIM_LEAVES * lampsLit).toInt())
            if (clouded) layClouds(canvas, putOut)
            canvas.restore()
            if (own >= 0) canvas.restoreToCount(own)
        }
        // The moon's light over the half of the dark side the moon is
        // above — see [Moonlight]. Over the night map and its scrim, and
        // under the lights, so the cities stand on the moonlit ground
        // rather than being washed by it. In the same frame as the night
        // mask, so it needs no turning, and inside the layer, so the
        // mask cuts it to the solar night as it cuts everything else.
        moonVeil(ms)?.let {
            maskSrc.set(0, 0, it.width, it.height)
            canvas.drawBitmap(it, maskSrc, dst, blit)
        }
        // Last night's lights go on over the scrim, not under it: they
        // are light, and a scrim over a light is a dimmer. Inside the
        // layer, so the same mask that cuts the night map to where the
        // sun has set cuts them too — a city lit in daylight is a photo
        // of a city, not a city.
        // A city under a storm is not lit from space: the hour's cloud,
        // which the infrared sees as well by night as by day, puts out
        // [Moonlight.CLOUD_HIDES] of the lights under the thickest of it,
        // and as much less as it is thinner — cut from the lights alone,
        // in a layer of their own, and nothing else of the ground.
        // The raw night by itself is of last night whole, lamps and all, and
        // goes ahead of now with the rest of it — see [WeatherAhead].
        lightDisc?.let { lamps ->
            val own = if (clouded) canvas.saveLayer(dst, null) else -1
            canvas.save()
            canvas.rotate(-spin, cx, cy)
            val left = (255f * lampsLit * if (lights?.mode?.clean == true) 1f else WeatherAhead.left(offNow())).toInt()
            layLight(canvas, lamps, sharp?.lights, focus, lastNights, left)
            if (clouded) layClouds(canvas, putOut)
            canvas.restore()
            if (own >= 0) canvas.restoreToCount(own)
        }
        // And the clouds' tops lit by the moon, as much more than the
        // ground as the cloud throws back more of its light — see
        // [Moonlight.topPixel] — cut to the cloud. Inside the layer, so
        // the night's mask cuts them to the solar night; on the day side,
        // and into the dusk, the cloud stays as the sun lights it.
        if (clouded) {
            moonTops(ms)?.let { tops ->
                val layer2 = canvas.saveLayer(dst, null)
                maskSrc.set(0, 0, tops.width, tops.height)
                canvas.drawBitmap(tops, maskSrc, dst, blit)
                canvas.save()
                canvas.rotate(-spin, cx, cy)
                layClouds(canvas, onlyCloud)
                canvas.restore()
                canvas.restoreToCount(layer2)
            }
        }
        // The aurora over all of it, a hundred kilometres up, as light and
        // nothing else: what was photographed, turned with the ground it
        // was photographed over, and what is worked out, which stands still
        // under the sun as the oval does — see [Aurora].
        lights?.takeIf { it.mode.raw }?.let { sky ->
            val worn = Aurora.worn(sky.raw?.day, sky.activity, ms, offNow())
            auroraDisc?.let { taken ->
                asLight.alpha = (255f * worn.photographed * worn.left).toInt()
                canvas.save()
                canvas.rotate(-spin, cx, cy)
                drawDisc(canvas, taken, asLight)
                canvas.restore()
            }
            oval(sky, worn, subLat, subLon)?.let {
                asLight.alpha = (255f * worn.left).toInt()
                maskSrc.set(0, 0, it.width, it.height)
                canvas.drawBitmap(it, maskSrc, dst, asLight)
            }
        }
        maskSrc.set(0, 0, mask.width, mask.height)
        canvas.drawBitmap(mask, maskSrc, dst, cut)
        canvas.restoreToCount(layer)
        canvas.restore()

        // The edge of the world, which is what makes it a ball: its air's
        // by day and by night, on space. On a widget, which has a picture
        // of anything at all behind it, a line round it.
        if (lit && ground) {
            drawEdge(canvas, cx, cy, r, subLat)
        } else {
            line.color = theme.rim
            line.alpha = 190
            line.strokeWidth = r * 0.012f
            canvas.drawCircle(cx, cy, r, line)
            line.alpha = 255
        }

        // And the air over the edge, where the sun is on it: inside the
        // world and a little way outside, so it is drawn last and not
        // cut to the disc — see [GlobeLight.air].
        if (lit) {
            airGlow(subLat)?.let {
                val reach = r * (1f + GlobeLight.AIR_REACH.toFloat())
                airDst.set(cx - reach, cy - reach, cx + reach, cy + reach)
                maskSrc.set(0, 0, it.width, it.height)
                canvas.drawBitmap(it, maskSrc, airDst, blit)
            }
        }
    }

    /**
     * One of the world's pictures that hides what is under it: the [quick]
     * one, and over it the [sharp] one if there is one, as much of it as
     * the world is in focus.
     */
    private fun lay(canvas: Canvas, quick: Bitmap, sharp: Bitmap?, focus: Float) {
        if (sharp == null || focus < 1f) drawGround(canvas, quick, blit)
        if (sharp == null) return
        intoFocus.alpha = (255f * focus).toInt()
        if (focus < 1f) drawDisc(canvas, sharp, intoFocus, fineNet) else drawGround(canvas, sharp, intoFocus, fineNet)
    }

    /**
     * And one that is light, [most] of it out of 255. On the way from the
     * one to the other it is some of each, added up and then laid: the one
     * over the other would hide a part of it, and the cities dimmed by a
     * quarter as they came into focus and were bright again once they had.
     */
    private fun layLight(canvas: Canvas, quick: Bitmap, sharp: Bitmap?, focus: Float, paint: Paint, most: Int) {
        paint.alpha = most
        if (sharp == null || focus >= 1f) {
            if (sharp == null) drawDisc(canvas, quick, paint) else drawDisc(canvas, sharp, paint, fineNet)
            return
        }
        val both = canvas.saveLayer(dst, paint)
        intoFocus.alpha = 255 - (255f * focus).toInt()
        drawDisc(canvas, quick, intoFocus)
        asLight.alpha = (255f * focus).toInt()
        drawDisc(canvas, sharp, asLight, fineNet)
        canvas.restoreToCount(both)
    }

    /** The land the sun in the sea stops at: that of whichever ground is seen the more of. */
    private fun landNow(focus: Float): Bitmap? = fine?.land?.takeIf { focus > 0.5f } ?: landDisc

    private val intoFocus = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    // ------------------------------------------------------ as fine as the glass

    /**
     * Where the world is painted as fine as the glass it is on, once it
     * stands still — see [FineWorld] — or null for never, as for a widget,
     * which is a small picture and wants it now.
     */
    internal var finer: java.util.concurrent.Executor? = null

    private var fineWorld: FineWorld? = null

    /** The world so painted, while it is still what is looked at; when it came; what is wanted, and since when; and whether one is on its way. */
    private var fine: FineWorld.Discs? = null
    private var fineAt = 0L

    /** Asked too by whoever is painting it, whether it is still wanted. */
    @Volatile
    private var fineWanted: FineWorld.Of? = null

    private var fineWantedAt = 0L
    private var refining = false

    /**
     * Lets go of a fine world that is of something else than what is looked
     * at now, turned [spinDeg], and sends for one of this as soon as it has
     * been looked at for [STILL_MS] without a change: a ball on the turn is
     * another one every few degrees, and keeps the one it has until it is.
     *
     * Not while the day's photograph is coming or going, which is over in
     * a moment and has the map under it.
     */
    private fun refine(spinDeg: Double) {
        val elsewhere = finer ?: return
        val shown = weatherShown()
        if (dayDisc?.width != BAKE || groundWas != null || (photo != null && shown > 0f && shown < 1f)) {
            letFineGo()
            return
        }
        val ground = photo?.takeIf { shown > 0f && photographed() }
        val hills = if (lit && ground == null) heights() else null
        val of = FineWorld.Of(
            view, turnFor(spinDeg), hereLat(), dayMapMonth, ground, lights, if (ground != null) groundStep else 0L,
            hills, if (hills != null) sunOnGround(spinDeg) else null
        )
        val now = android.os.SystemClock.uptimeMillis()
        if (!of.same(fineWanted)) {
            // One of a ball turned a little less does until there is the
            // next: it can be turned on from there — see [BallTurn].
            if (!of.nearly(fine?.of ?: fineWanted)) letFineGo()
            fineWanted = of
            // One that has just stopped has stood for as long as it has
            // taken to be seen to.
            fineWantedAt = if (now - wentAt < 2 * STILL_MS) wentAt else now
        }
        // On the move none is sent for: it would be of where the ball no
        // longer is by the time it came.
        if (fine?.of?.same(of) == true || refining || hurried()) return
        val wait = fineWantedAt + STILL_MS - now
        if (wait > 0) {
            postInvalidateDelayed(wait)
            return
        }
        refining = true
        val laid = if (of.photo != null) groundHeld else null
        val world = fineWorld ?: FineWorld(resources).also { fineWorld = it }
        elsewhere.execute {
            var made: FineWorld.Discs? = null
            var failed = false
            try {
                made = world.paint(of, laid) { of.same(fineWanted) }
            } catch (e: Throwable) {
                // With no room for it, which is how it will be the next time too, the world stays as it is.
                android.util.Log.w("HemisphereView", "the world could not be painted fine", e)
                failed = true
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                refining = false
                if (failed) finer = null
                if (made != null && fineWanted?.same(made.of) == true) {
                    fineAt = if (fine != null) 0L else android.os.SystemClock.uptimeMillis()
                    fine?.recycle()
                    fine = made
                } else {
                    made?.recycle()
                }
                invalidate()
            }
        }
    }

    private fun letFineGo() {
        fine?.recycle()
        fine = null
        fineWanted = null
    }

    /** How far the world has come into focus, from nought to one: over [FOCUS_MS], for a world that jumped into it would have been seen to be out of it. */
    private fun focus(): Float {
        if (fine == null) return 0f
        val done = (android.os.SystemClock.uptimeMillis() - fineAt) / FOCUS_MS.toFloat()
        if (done >= 1f) return 1f
        postInvalidateOnAnimation()
        return done * done * (3f - 2f * done)
    }

    /** For the tests: how far the world has come into focus, and how many points across are the land in it and the clouds. */
    internal fun focusForTest(): Float = focus()

    internal fun landWideForTest(): Int = landNow(focus())?.width ?: 0

    internal fun cloudsWideForTest(): Int = cloudDisc?.width ?: 0

    /**
     * Whether the world is drawn as a ball the sun lights — shaded by the
     * sun's height, with air at its edge and shadows under its cloud — or
     * as the flat photograph it was. For the tests, which measure the one
     * against the other; nothing in the app turns it off.
     */
    internal var lit = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /**
     * Whether the night map's own lights are drawn — see [NightGround].
     * For the tests, which look at the ground by night without them;
     * nothing in the app turns them off.
     */
    internal var mapLights = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /**
     * The sun's light on the daylit side, as what to multiply the ground by:
     * all of it under the sun, less towards the terminator, by
     * [GlobeLight.lit]. Kept until the sun has moved, like [nightMask], and
     * in the same frame.
     *
     * How high the sun stands over a point of the disc is asked of the
     * picture and not of the map: the point's own direction on the ball
     * against the sun's, which [Hemisphere.project] gives for the place
     * it is overhead. That is one multiplication a pixel where going by
     * way of latitude and longitude is five trigonometric functions.
     *
     * The day's photograph is lit as cloud is: cloud is most of what there
     * is to see in it, and it is one picture with the ground. With only
     * [clouded] of it on the world the light is between the two.
     */
    private fun sunShade(subLat: Double, clouded: Float): Bitmap? {
        val tops = Math.round(clouded * 32f)
        val key = "$view/${Math.round(subLat * 4.0)}/${Math.round(pin * 2.0)}/${hereLat()}/$tops"
        if (key == shadedFor && shading != null) return shading
        val sun = Hemisphere.project(view, subLat, 0.0, 0.0, pin, hereLat())
        val size = MASK
        val pixels = IntArray(size * size)
        val half = size / 2.0
        for (py in 0 until size) {
            val y = (py + 0.5 - half) / half
            for (px in 0 until size) {
                val x = (px + 0.5 - half) / half
                val within = 1.0 - x * x - y * y
                // Off the world: as dark as the edge beside it, so that the
                // picture stretched over the disc has no bright fringe.
                val z = Math.sqrt(within.coerceAtLeast(0.0))
                val cosZ = x * sun[0] + y * sun[1] + z * sun[2]
                pixels[py * size + px] = when (tops) {
                    0 -> GlobeLight.lit(cosZ, tops = false)
                    32 -> GlobeLight.lit(cosZ, tops = true)
                    else -> SatellitePhoto.mixed(GlobeLight.lit(cosZ, tops = false), GlobeLight.lit(cosZ, tops = true), tops * 255 / 32)
                }
            }
        }
        shading?.recycle()
        shading = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        shadedFor = key
        lightings++
        return shading
    }

    /** The sun in the sea, if it were all sea — see [SeaGlint] — kept until the sun has moved, like [nightMask] and in the same frame. */
    private fun sunInSea(subLat: Double): Bitmap {
        val key = "$view/${Math.round(subLat * 4.0)}/${Math.round(pin * 2.0)}/${hereLat()}"
        glint?.let { if (key == glintFor) return it }
        glintFor = key
        lightings++
        return into(glint, SeaGlint.paint(GLINT, Hemisphere.project(view, subLat, 0.0, 0.0, pin, hereLat())), GLINT).also { glint = it }
    }

    /** What is drawn taken out of what is under it. */
    private val cutOut = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
    }

    /** What is under it multiplied by what is drawn: the sun's light on the ground. */
    private val sunOn = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.MULTIPLY)
    }

    /** For the tests: how many times the sun's light, the sun in the sea or the air has been worked out. */
    private var lightings = 0

    internal fun lightingsForTest(): Int = lightings

    private var shading: Bitmap? = null
    private var shadedFor: String? = null

    /**
     * How high a light stands over a point of the picture, as the cosine
     * of its angle from straight up — over the point of the edge nearest,
     * for one off the world: [far] is its distance from the middle,
     * squared, and [toward] the way to the light in the picture's own
     * frame, which is [Hemisphere.project] of the place it is overhead.
     *
     * The point's own direction on the ball against the light's. It is
     * what [Hemisphere.unproject] and [Hemisphere.cosZenith] come to
     * between them, without the eight trigonometric functions they come
     * to it by; and from over you all of these pictures are made again at
     * every step of a turn, since there it is the sun that goes round.
     */
    private fun heightOver(x: Double, y: Double, far: Double, toward: DoubleArray): Double {
        val across = x * toward[0] + y * toward[1]
        return if (far < 1.0) across + Math.sqrt(1.0 - far) * toward[2] else across / Math.sqrt(far)
    }

    /**
     * The air at the edge of the world, as a picture a little larger
     * than the world: see [GlobeLight.limb]. Kept until the sun has
     * moved. On a widget there is only what the sun lights of it, for the
     * other has the black of space to be seen against and not a wallpaper.
     */
    private fun airGlow(subLat: Double): Bitmap? {
        val key = "$view/${Math.round(subLat * 4.0)}/${Math.round(pin * 2.0)}/${hereLat()}/$ground"
        if (key == airedFor && air != null) return air
        val sun = Hemisphere.project(view, subLat, 0.0, 0.0, pin, hereLat())
        val size = AIR_SIZE
        val pixels = IntArray(size * size)
        val half = size / 2.0
        val reach = 1.0 + GlobeLight.AIR_REACH
        for (py in 0 until size) {
            val y = (py + 0.5 - half) / half * reach
            for (px in 0 until size) {
                val x = (px + 0.5 - half) / half * reach
                val far = x * x + y * y
                if (far > reach * reach) continue
                val rho = Math.sqrt(far)
                val up = heightOver(x, y, far, sun)
                pixels[py * size + px] = if (ground) GlobeLight.limb(rho, up) else GlobeLight.air(rho, up)
            }
        }
        air?.recycle()
        air = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        airedFor = key
        lightings++
        return air
    }

    private var air: Bitmap? = null
    private var airedFor: String? = null
    private val airDst = RectF()

    /**
     * What is too thin to be in that picture: the edge the ground has against
     * the air by day, and the shell of light that is over it by night — see
     * [GlobeLight.edge] and [GlobeLight.shell]. Two rings, whose colour goes
     * round them as the sun's height does.
     */
    private fun drawEdge(canvas: Canvas, cx: Float, cy: Float, r: Float, subLat: Double) {
        val key = "$view/${Math.round(subLat * 4.0)}/${Math.round(pin * 2.0)}/${hereLat()}"
        if (key != edgedFor || edges == null) {
            val sun = Hemisphere.project(view, subLat, 0.0, 0.0, pin, hereLat())
            val heights = DoubleArray(EDGE_STEPS + 1) {
                val a = 2.0 * Math.PI * it / EDGE_STEPS
                cos(a) * sun[0] + sin(a) * sun[1]
            }
            edges = Pair(
                SweepGradient(0f, 0f, IntArray(EDGE_STEPS + 1) { GlobeLight.edge(heights[it]) }, null),
                SweepGradient(0f, 0f, IntArray(EDGE_STEPS + 1) { GlobeLight.shell(heights[it]) }, null)
            )
            edgedFor = key
        }
        val (day, night) = edges ?: return
        edgeAt.setTranslate(cx, cy)
        day.setLocalMatrix(edgeAt)
        night.setLocalMatrix(edgeAt)
        line.color = 0xFFFFFFFF.toInt()
        line.shader = day
        line.strokeWidth = r * 0.006f
        canvas.drawCircle(cx, cy, r, line)
        line.shader = night
        line.strokeWidth = maxOf(r * 0.0034f, 1f)
        canvas.drawCircle(cx, cy, r * GlobeLight.GLOW_AT.toFloat(), line)
        line.shader = null
    }

    private var edges: Pair<SweepGradient, SweepGradient>? = null
    private var edgedFor: String? = null
    private val edgeAt = android.graphics.Matrix()

    /** The night map's lights, added to what is under them as much as the scrim leaves. */
    private val addedLamps = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.ADD)
    }

    /** A layer added to what is under it. */
    private val added = Paint().apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.ADD)
    }

    /** The lights drawn, put out by [Moonlight.CLOUD_HIDES] of how much cloud there is over them. */
    private val putOut = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
        alpha = Math.round(Moonlight.CLOUD_HIDES * 255.0).toInt()
    }

    /** The aurora: light added to what is under it, and hiding none of it. */
    private val asLight = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.ADD)
    }

    /** Last night's lamps, as much of them as there still is. */
    private val lastNights = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /** What has been drawn, kept only where there is cloud, and as much as there is. */
    private val onlyCloud = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
    }

    /**
     * Where the sun has set, as an alpha mask over the disc.
     *
     * Worked out per pixel and kept until the sun has moved.
     *
     * Soft on purpose. The terminator on the real earth is not a line —
     * the sun is half a degree wide and the air carries the light some way
     * past the horizon — so the mask fades over seven or eight degrees of
     * the sun's height, from [DAWN] to [DUSK], which is also what stops
     * it looking like a shape laid on a photograph. ("A couple of
     * degrees", this said, for as long as nobody worked it out.)
     *
     * It is a small picture stretched over the disc, and its corners are
     * off the world: they are as dark as the point of the edge nearest.
     * They were left empty, and stretched, the emptiness ran into the
     * last pixel of the world all the way round, so the night was thinner
     * along its own edge and the daylit map under it showed there as a
     * pale fringe. Found by asking whether lighting the day had left the
     * night alone, which it had everywhere but there.
     */
    private fun nightMask(subLat: Double): Bitmap? {
        val key = "$view/${Math.round(subLat * 4.0)}/${Math.round(pin * 2.0)}/${hereLat()}"
        if (key == maskedFor && shadow != null) return shadow
        val sun = Hemisphere.project(view, subLat, 0.0, 0.0, pin, hereLat())
        val size = MASK
        val pixels = IntArray(size * size)
        val half = size / 2.0
        for (py in 0 until size) {
            val y = (py + 0.5 - half) / half
            for (px in 0 until size) {
                val x = (px + 0.5 - half) / half
                val cosZ = heightOver(x, y, x * x + y * y, sun)
                // One where the sun is well down and nought where it is
                // up, with the fade between. Written the other way round
                // first, which made the whole world dark at noon and lit
                // at midnight — a mistake that looks like a working
                // clock until you notice Africa is asleep at lunchtime.
                val dark = ((DAWN - cosZ) / (DAWN - DUSK)).coerceIn(0.0, 1.0)
                pixels[py * size + px] = ((dark * 255).toInt() shl 24)
            }
        }
        shadow?.recycle()
        shadow = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        maskedFor = key
        return shadow
    }

    /**
     * Where the moon is up, as a tinted veil over the disc, kept until the
     * moon or the sun has moved — the same size and the same arithmetic
     * as [nightMask], asked about the other light. Its corners, off the
     * world, are empty where the night's are not: a veil that thins at
     * the edge is the moonlight thinning, and hides nothing.
     */
    private fun moonVeil(ms: Long): Bitmap? {
        if (!moonlight) return null
        val its = moonMs(ms)
        val lit = SolarTime.moonIllumination(its)
        val light = Moonlight.phase(lit)
        if (Moonlight.alpha(light) * 255 < 1.0) return null
        val lat = SolarTime.moonDeclinationDeg(its)
        // The mask's frame is longitude from the sun, so the moon goes
        // into it the same way: how far east of the sun it stands.
        val lonFromSun = Hemisphere.wrap(Hemisphere.moonEastOfSunDeg(its))
        val key = "$view/${Math.round(lat * 4.0)}/${Math.round(lonFromSun * 2.0)}" +
            "/${Math.round(pin * 2.0)}/${Math.round(lit * 100.0)}/${hereLat()}"
        if (key == veiledFor && veil != null) return veil
        val toMoon = Hemisphere.project(view, lat, lonFromSun, 0.0, pin, hereLat())
        val size = MASK
        val pixels = IntArray(size * size)
        val topPixels = IntArray(size * size)
        val half = size / 2.0
        for (py in 0 until size) {
            val y = (py + 0.5 - half) / half
            for (px in 0 until size) {
                val x = (px + 0.5 - half) / half
                val far = x * x + y * y
                if (far > 1.0) continue
                val cosZ = heightOver(x, y, far, toMoon)
                pixels[py * size + px] = Moonlight.veil(light, cosZ)
                topPixels[py * size + px] = Moonlight.tops(light, cosZ)
            }
        }
        veil?.recycle()
        veil = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        tops?.recycle()
        tops = Bitmap.createBitmap(topPixels, size, size, Bitmap.Config.ARGB_8888)
        veiledFor = key
        return veil
    }

    /**
     * The aurora worked out for this instant, as a picture over the disc in
     * the frame of the glass, like the night's mask and for the same
     * reason: towards the sun it stands still, and what turns under it is
     * the ground. Only the magnetic pole goes round with the ground, nine
     * degrees from the other in the north and sixteen in the south, so it
     * is made again at every step the ball is painted at — see [quantise] —
     * or at every fourth of a world on the move, and when the activity has
     * changed by a twentieth of a unit.
     *
     * Null for nothing to show: no index for the instant, a photograph
     * that says all there is, or an instant too far ahead of now to have an
     * aurora.
     */
    private fun oval(sky: NightLightStore.Sky, worn: Aurora.Worn, subLat: Double, subLon: Double): Bitmap? {
        if (worn.worked <= 0f || worn.left <= 0f) return null
        val sunLon = if (hurried()) quantise(subLon / 4.0) * 4.0 else quantise(subLon)
        val turn = when (view) {
            Hemisphere.View.GLOBE -> pin - sunLon
            Hemisphere.View.HERE -> Hemisphere.wrap(-longitude)
            else -> Hemisphere.discTurn(view, sunLon, pin)
        }
        val key = "$view/${hereLat()}/$turn/$sunLon/${Math.round(subLat * 2.0)}/${Math.round(worn.kp * 20.0)}" +
            "/${Math.round(worn.worked * 64f)}/${Math.round(worn.photographed * 64f)}"
        if (key == ovalFor && ovalOver === sky.believed) return ovalGlow
        val size = OVAL_SIZE
        val disc = DiscProjection.of(view, size, hereLat())
        val light = AuroraOval.field(worn.kp, subLat, sunLon, disc.rows.start, disc.rows.endInclusive)
        val pixels = scratchOval
        Strips.over(size * size) { from, until ->
            for (at in from until until) {
                if (!disc.onWorld(at)) continue
                val v = disc.v[at].toDouble()
                val there = Aurora.painted(light.at(disc.u(at, turn), v))
                pixels[at] = if (there <= 0f) 0 else {
                    NightLights.tint(NightLights.CYAN, Math.round(there * worn.workedWhere(sky.believedAt(v))), disc.rho[at].toDouble())
                }
            }
        }
        ovalGlow = into(ovalGlow, pixels, size)
        ovalFor = key
        ovalOver = sky.believed
        ovals++
        return ovalGlow
    }

    /** For the tests: how many times the aurora has been worked out. */
    private var ovals = 0

    internal fun ovalsForTest(): Int = ovals

    private var ovalGlow: Bitmap? = null
    private var ovalFor: String? = null
    private var ovalOver: FloatArray? = null
    private val scratchOval by lazy { IntArray(OVAL_SIZE * OVAL_SIZE) }

    /** The moonlight on cloud tops over the veil — see [Moonlight.topPixel] — made with the veil and kept with it. */
    private fun moonTops(ms: Long): Bitmap? = if (moonVeil(ms) == null) null else tops

    private var veil: Bitmap? = null
    private var tops: Bitmap? = null
    private var veiledFor: String? = null

    private var shadow: Bitmap? = null
    private var maskedFor: String? = null

    /** For the tests: the pictures laid over the disc as they were last worked out — the night, the moon's veil, the cloud tops', the air. */
    internal fun lightsForTest(): List<Bitmap?> = listOf(shadow, veil, tops, air)
    private val maskSrc = Rect()
    private val cut = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
    }

    /**
     * The sun, outside the world, where it has been pinned.
     *
     * It stands in the ring where the twelve would be, and the twelve is
     * not drawn — because they are the same thing. Noon *is* under the
     * sun; that is the definition the whole face is built on, and drawing
     * both was two marks fighting over one bearing.
     */
    private fun drawSunMark(
        canvas: Canvas, cx: Float, cy: Float, r: Float, at: Float, left: Float
    ) {
        val a = Math.toRadians(sunBearing())
        // Outside the ring when there is one, and just off the world when
        // there is not — see [Hemisphere.markRadius]. And fainter as the
        // world is opened out, until it is not there: see
        // [Hemisphere.sunFade].
        val x = cx + (cos(a) * at).toFloat()
        val y = cy - (sin(a) * at).toFloat()
        fill.color = SUN
        fill.alpha = (255 * left).toInt()
        canvas.drawCircle(x, y, r * 0.055f, fill)
        fill.alpha = 255
        line.color = SUN
        line.alpha = (150 * left).toInt()
        line.strokeWidth = r * 0.010f
        for (i in 0 until 8) {
            val ray = Math.toRadians(i * 45.0)
            canvas.drawLine(
                x + (cos(ray) * r * 0.075f).toFloat(), y + (sin(ray) * r * 0.075f).toFloat(),
                x + (cos(ray) * r * 0.105f).toFloat(), y + (sin(ray) * r * 0.105f).toFloat(),
                line
            )
        }
        line.alpha = 255
    }

    /**
     * The moon, on the same rim, at the hour its own meridian keeps.
     *
     * Smaller than the sun and grey, and it carries its phase: the disc is
     * drawn as the lit fraction actually is tonight, so a new moon is a
     * ring with nothing in it and a full one is a full circle. The mark's
     * *position* already says the same thing — it is the angle between the
     * two marks — and having it said twice is what makes it read as an
     * instrument rather than as a decoration.
     */
    private fun drawMoonMark(
        canvas: Canvas, cx: Float, cy: Float, r: Float, at: Float, ms: Long
    ) {
        val a = Math.toRadians(Hemisphere.moonBearing(view, ms) + sunAt)
        val x = cx + (cos(a) * at).toFloat()
        val y = cy - (sin(a) * at).toFloat()
        val lit = SolarTime.moonIllumination(ms).toFloat()
        line.color = MOON
        line.alpha = 200
        line.strokeWidth = r * 0.008f
        canvas.drawCircle(x, y, r * 0.042f, line)
        if (lit > 0.02f) {
            fill.color = MOON
            fill.alpha = (255 * lit).toInt().coerceIn(0, 255)
            canvas.drawCircle(x, y, r * 0.042f, fill)
            fill.alpha = 255
        }
        // In the hand it wears a ring, so that taking hold of it is seen
        // to have happened before anything has moved.
        if (moonHeld) {
            line.alpha = 110
            line.strokeWidth = r * 0.006f
            canvas.drawCircle(x, y, r * 0.085f, line)
        }
        line.alpha = 255
    }

    /**
     * What is armed, marked on the ring where it will ring.
     *
     * The same claim the dial makes on its own rim, on the one face that
     * has a rim of hours rather than of half-days: an alarm at seven in
     * the morning and one at seven at night are two different places
     * here, which on a twelve-hour dial they are not.
     */
    private fun drawAlarms(canvas: Canvas, cx: Float, cy: Float, r: Float, fade: Float) {
        val now = nowMs()
        val minute = Math.floorDiv(now, 60_000L)
        if (minute != ringsAsked && geared?.going != true) {
            ringsAsked = minute
            rings = alarmsOn?.invoke(now).orEmpty()
        }
        line.color = ALARM
        line.strokeWidth = r * 0.014f
        line.alpha = (230 * fade).toInt().coerceIn(0, 255)
        val ringAt = r * 1.06f
        // Each where the sun will be over your own head as it rings, which
        // is what the numbers round this rim count: seven o'clock on a
        // phone is not seven o'clock by the sun anywhere except on your
        // zone's own meridian at two moments in the year. Half an hour of
        // Spain is most of a numeral.
        for (ring in rings) {
            val hours = 12.0 + SolarTime.hourAngleDeg(longitude, ring) / 15.0
            val a = Math.toRadians(Hemisphere.bearingOfTime(view, hours) + sunAt)
            val dx = cos(a).toFloat()
            val dy = -sin(a).toFloat()
            canvas.drawLine(
                cx + dx * ringAt, cy + dy * ringAt,
                cx + dx * (ringAt + r * 0.055f), cy + dy * (ringAt + r * 0.055f), line
            )
        }
        line.alpha = 255
    }

    /**
     * You, which is the hand.
     *
     * A dot and a ring round it, because a dot alone on a photograph of
     * the earth is a dust mark. Not drawn at all when the app has never
     * had a fix: a clock whose hand is at nought because it does not know
     * is a clock that is confidently wrong.
     */
    private fun drawYou(
        canvas: Canvas, cx: Float, cy: Float, r: Float, subLat: Double, subLon: Double,
        ring: Boolean
    ) {
        val on = Hemisphere.project(view, latitude, longitude, subLon, pin, hereLat())
        // Behind the world — over the other pole, or round the back of
        // the ball — and drawn all the same, the way a thing seen through
        // the world would be: faint, and without the ping, which says
        // "here" and would be saying it about the wrong side. It used
        // not to be drawn at all, and a hand that vanishes when the world
        // is turned over is a clock with no hand.
        val behind = on[2] < 0.0
        val seen = if (behind) BEHIND else 1f
        val x = cx + (on[0] * r).toFloat()
        val y = cy + (on[1] * r).toFloat()
        if (!behind) drawPing(canvas, x, y, r)
        fill.color = YOU
        fill.alpha = (255 * seen).toInt()
        canvas.drawCircle(x, y, r * 0.024f, fill)
        fill.alpha = 255
        line.color = YOU
        line.strokeWidth = r * 0.010f
        line.alpha = (255 * seen).toInt()
        canvas.drawCircle(x, y, r * 0.055f, line)
        line.alpha = 255
        // The two meridians are hands on a rim of hours, and the ball has
        // no rim of hours — see [Hemisphere.hasRimScale]. A meridian seen
        // from the side is a curve, and these are straight strings from
        // the middle of the picture, which on the ball is not the pole or
        // anything else: they swung about as the world turned and pointed
        // at nothing.
        if (!Hemisphere.hasRimScale(view)) return
        // And the two meridians: yours, out to the rim, and the one your
        // clock is actually keeping.
        //
        // Drawn at every zoom now. They used to go with the ring of
        // hours, on the argument that a line reaching for a scale that is
        // not there is worse than no line — which is true of a line and
        // false of these two, because they are not pointing at the scale.
        // They are the hands. Somebody opening the world out watched both
        // of them disappear a fifth of the way into the pinch and quite
        // reasonably reported it as a bug.
        val len = kotlin.math.hypot(on[0], on[1])
        if (len > 0.02) {
            beads(
                canvas, cx, cy, r,
                (on[0] / len).toFloat(), (on[1] / len).toFloat(),
                YOU, YOURS_FROM, (kotlin.math.hypot(x - cx, y - cy) / r), seen
            )
        }
        drawOfficial(canvas, cx, cy, r, subLon, seen)
    }

    /**
     * The world clock's cities: a dot of its own colour on each, and a
     * string of beads in that colour from it to the hour its clocks say.
     *
     * "Varios puntos como el de la coordenada GPS, de distintos colores…
     * sobre la ciudad a la que se le quiere ver la hora, de modo que
     * podamos tener varios puntos con varias líneas discontinuas indicando
     * la hora de varias ciudades simultáneamente." The beads end on the
     * meridian the city's zone keeps — its offset from Greenwich, summer
     * time included, at fifteen degrees an hour — and not the city's own,
     * and start at the city — see [beadsFrom]:
     * the hour on a clock in Madrid is the sun's hour some way east of
     * Madrid, and it is the clock's hour a world clock is for. Yours has
     * both, the red through your dot and the blue your clock keeps, and
     * that gap is drawn for you; for another city it would be two strings
     * of beads where one was asked for.
     *
     * Under your own dot, and smaller, so you stay the one with the ring
     * that pings. On the ball, which has no ring of hours, only the dots.
     * A city round the back of the world is faint, as you are.
     */
    private fun drawPlaces(canvas: Canvas, cx: Float, cy: Float, r: Float, subLon: Double) {
        if (places.isEmpty()) return
        val now = nowMs()
        val dots = FloatArray(places.size * 3)
        for ((i, place) in places.withIndex()) {
            val on = Hemisphere.project(view, place.lat, place.lon, subLon, pin, hereLat())
            val seen = if (on[2] < 0.0) BEHIND else 1f
            val x = cx + (on[0] * r).toFloat()
            val y = cy + (on[1] * r).toFloat()
            if (Hemisphere.hasRimScale(view)) {
                val keeps = Hemisphere.project(
                    view, place.lat, Hemisphere.zoneMeridian(place.zone.getOffset(now)), subLon, pin, hereLat()
                )
                val len = kotlin.math.hypot(keeps[0], keeps[1])
                if (len > 1e-6) {
                    beadsFrom(
                        canvas, x, y, cx + (keeps[0] / len * r).toFloat(), cy + (keeps[1] / len * r).toFloat(),
                        r, place.colour, seen
                    )
                }
            }
            fill.color = place.colour
            fill.alpha = (255 * seen).toInt()
            canvas.drawCircle(x, y, r * PLACE_DOT, fill)
            fill.alpha = 255
            line.color = place.colour
            line.strokeWidth = r * 0.008f
            line.alpha = (255 * seen).toInt()
            canvas.drawCircle(x, y, r * PLACE_RING, line)
            line.alpha = 255
            dots[i * 3] = x
            dots[i * 3 + 1] = y
            dots[i * 3 + 2] = seen
        }
        drawPlaceNames(canvas, cx, cy, r, subLon, dots, now)
    }

    /**
     * What each city is and what its clocks say, beside its dot.
     *
     * The dots had their colour and their beads, and the beads run to an
     * hour of the ring: with the world opened out over its ring, which is
     * how it stands once it has come in, they ran to nothing, on the ball
     * there never were any, and nowhere did it say which dot was which
     * city. "Ni el reloj mundial funciona": there was no telling that it
     * did.
     *
     * Each on whichever side of its dot there is room — see [sideFor] —
     * and on the side it was, while there still is.
     */
    private fun drawPlaceNames(canvas: Canvas, cx: Float, cy: Float, r: Float, subLon: Double, dots: FloatArray, now: Long) {
        if (places.none { it.name.isNotEmpty() }) return
        ink.typeface = PRINT
        ink.textAlign = Paint.Align.LEFT
        ink.textSize = min(width, height) * PLACE_TEXT
        val pad = ink.textSize * 0.35f
        val high = ink.textSize * 1.35f
        // What the words are to keep off: every dot, and you; and one
        // another.
        val taken = ArrayList<RectF>()
        val ring = r * PLACE_RING
        for (i in places.indices) taken += RectF(dots[i * 3] - ring, dots[i * 3 + 1] - ring, dots[i * 3] + ring, dots[i * 3 + 1] + ring)
        if (located) {
            val on = Hemisphere.project(view, latitude, longitude, subLon, pin, hereLat())
            val x = cx + (on[0] * r).toFloat()
            val y = cy + (on[1] * r).toFloat()
            taken += RectF(x - ring, y - ring, x + ring, y + ring)
        }
        val minute = Math.floorDiv(now, 60_000L)
        for (place in places) if (place.saidFor != minute) {
            place.said = placeSays(place, now)
            place.saidFor = minute
        }
        val words = arrayOfNulls<RectF>(places.size)
        // Twice round: the first put down did not know where the last
        // would have to go.
        repeat(2) {
            for ((i, place) in places.withIndex()) {
                val wide = ink.measureText(place.said) + 2 * pad
                val others = taken + words.filterIndexed { j, _ -> j != i }.filterNotNull()
                place.side = sideFor(dots[i * 3], dots[i * 3 + 1], wide, high, ring + pad, place.side, others)
                words[i] = wordAt(place.side, dots[i * 3], dots[i * 3 + 1], wide, high, ring + pad)
            }
        }
        for ((i, place) in places.withIndex()) {
            val at = words[i] ?: continue
            // A place round the back of the world is as faint as its dot,
            // but its hour is to be read.
            val seen = if (dots[i * 3 + 2] < 1f) PLACE_BEHIND else 1f
            fill.color = 0xFF000000.toInt()
            fill.alpha = (150 * seen).toInt()
            canvas.drawRoundRect(at, high * 0.4f, high * 0.4f, fill)
            fill.alpha = 255
            ink.color = place.colour
            ink.alpha = (255 * seen).toInt()
            canvas.drawText(place.said, at.left + pad, at.centerY() + ink.textSize * 0.36f, ink)
            ink.alpha = 255
        }
        ink.textAlign = Paint.Align.CENTER
        placeWords = words.filterNotNull()
    }

    /** For the tests: where each city's word was last put. */
    private var placeWords: List<RectF> = emptyList()

    internal fun placeWordsForTest(): List<RectF> = placeWords

    /**
     * Whether the cities' hours are told out of twenty-four: the clock's
     * own setting, the first row of the world's advanced options, and not
     * the phone's, which said 8:41 PM under a row that said twenty-four.
     */
    var hour24 = true
        set(value) {
            if (field == value) return
            field = value
            for (place in places) place.saidFor = Long.MIN_VALUE
            invalidate()
        }

    /** A city and its hour at [now], with the day after or before said as one: Tokio 02:45 +1. */
    internal fun placeSays(place: Place, now: Long): String {
        val there = WorldClocks.hours(hour24)
        there.timeZone = place.zone
        val here = java.util.TimeZone.getDefault().getOffset(now)
        val days = Math.floorDiv(now + place.zone.getOffset(now), Hemisphere.DAY_MS) - Math.floorDiv(now + here, Hemisphere.DAY_MS)
        val other = when {
            days > 0 -> " +$days"
            days < 0 -> " \u2212${-days}"
            else -> ""
        }
        return place.name + " " + there.format(java.util.Date(now)) + other
    }

    /** Where a word [wide] by [high] is, on [side] of a dot, [clear] of its middle: right, left, under, over, and the four corners between. */
    private fun wordAt(side: Int, x: Float, y: Float, wide: Float, high: Float, clear: Float): RectF {
        val across = when (side) { 0, 4, 6 -> 1; 1, 5, 7 -> -1; else -> 0 }
        val down = when (side) { 2, 4, 5 -> 1; 3, 6, 7 -> -1; else -> 0 }
        // Off a corner it is as far as off a side, along the slant.
        val reach = if (across != 0 && down != 0) clear * 0.7f else clear
        val left = when (across) { 1 -> x + reach; -1 -> x - reach - wide; else -> x - wide / 2f }
        val top = when (down) { 1 -> y + reach; -1 -> y - reach - high; else -> y - high / 2f }
        // Never off the glass: slid along until all of it is on.
        val onLeft = left.coerceIn(0f, maxOf(0f, width - wide))
        val onTop = top.coerceIn(0f, maxOf(0f, height - high))
        return RectF(onLeft, onTop, onLeft + wide, onTop + high)
    }

    /**
     * The side of a dot where a word covers least of what is [taken]; the
     * one it was on, [was], unless another is better by more than a
     * sliver.
     */
    private fun sideFor(x: Float, y: Float, wide: Float, high: Float, clear: Float, was: Int, taken: List<RectF>): Int {
        var best = was
        var least = Float.MAX_VALUE
        for (side in 0 until PLACE_SIDES) {
            val at = wordAt(side, x, y, wide, high, clear)
            var cost = 0f
            for (other in taken) {
                val w = min(at.right, other.right) - maxOf(at.left, other.left)
                val h = min(at.bottom, other.bottom) - maxOf(at.top, other.top)
                if (w > 0f && h > 0f) cost += w * h
            }
            if (side == was) cost -= high * high * 0.2f
            // Beside a dot before over or under it, all else being equal.
            cost += side * 0.01f
            if (cost < least) {
                least = cost
                best = side
            }
        }
        return best
    }

    /**
     * A meridian, as a string of beads from the middle out to the rim.
     *
     * Dashes before, and a dash is a piece of a line: two dashed lines a
     * few degrees apart read as one broken line rather than as two
     * claims. Round beads read as marks laid along a bearing, which is
     * what these are — and they are what somebody asked for by name.
     *
     * [from] is where the string starts, as a share of the radius, so a
     * bead is never drawn under the dot at the middle of it.
     */
    private fun beads(
        canvas: Canvas, cx: Float, cy: Float, r: Float,
        ux: Float, uy: Float, colour: Int, from: Float, skipTo: Float = 0f, seen: Float = 1f
    ) {
        fill.color = colour
        var t = from
        while (t < 1f) {
            // Nothing under the ring round the dot: a bead there is a
            // bead on top of the one mark this face cannot spare.
            if (skipTo <= 0f || kotlin.math.abs(t - skipTo) > BEAD_CLEAR) {
                fill.alpha = (210 * seen).toInt()
                canvas.drawCircle(cx + ux * r * t, cy + uy * r * t, r * BEAD, fill)
            }
            t += BEAD_STEP
        }
        fill.alpha = 255
    }

    /**
     * A city's string of beads: from its dot, clear of the ring round it,
     * straight to ([x1], [y1]) — the hour its clocks keep, on the rim.
     *
     * They ran from the middle out along the meridian of the city's zone,
     * and that meridian is not the city's: Sydney in summer keeps the hour
     * of 165° east and stands at 151°, so its string passed fourteen
     * degrees from its own dot and read as somebody else's. "La ristra
     * sale del punto de la ciudad y va en línea recta hasta su hora en el
     * anillo": tied to its city, and pointing at the same hour.
     */
    private fun beadsFrom(
        canvas: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, r: Float, colour: Int, seen: Float
    ) {
        val length = kotlin.math.hypot(x1 - x0, y1 - y0)
        val step = r * BEAD_STEP
        fill.color = colour
        fill.alpha = (210 * seen).toInt()
        // A step out: clear of the ring round the dot, which is a little
        // over half a step across.
        var along = step
        while (along <= length) {
            canvas.drawCircle(x0 + (x1 - x0) * along / length, y0 + (y1 - y0) * along / length, r * BEAD, fill)
            along += step
        }
        fill.alpha = 255
    }

    /**
     * The radar ping under the dot.
     *
     * One ring a second, growing out and fading as it goes, because the
     * red dot is four pixels of red on a photograph of the earth and the
     * eye does not find it. It is the oldest trick there is for saying
     * "here" on a map of the world and it costs nothing to be honest
     * about: this is not a measurement of anything, it is a thing that
     * moves so that a thing that does not gets looked at.
     */
    private fun drawPing(canvas: Canvas, x: Float, y: Float, r: Float) {
        val into = ((android.os.SystemClock.uptimeMillis() % PING_MS).toFloat() / PING_MS)
        line.color = YOU
        line.strokeWidth = r * 0.006f
        for (ring in 0 until PINGS) {
            val at = (into + ring.toFloat() / PINGS) % 1f
            line.alpha = (150 * (1f - at) * (1f - at)).toInt().coerceIn(0, 255)
            canvas.drawCircle(x, y, r * (0.055f + at * PING_REACH), line)
        }
        line.alpha = 255
    }

    /**
     * And the meridian your clock is actually keeping.
     *
     * The red line is your longitude, so the hour it points at is your
     * *solar* time — the sun over your own head. Nobody's clock says that.
     * A time zone is a promise that everybody inside it will use the sun
     * of one line of longitude, and the blue line is that line: where the
     * hour on your phone is genuinely noon. The gap between the two is the
     * whole of what is strange about official time, drawn rather than
     * explained, and on this face it is a few degrees or most of an hour
     * depending on which side of a zone you live on.
     *
     * Dotted by drawing the dots, not by a path effect: a dash is one of
     * the things a hardware canvas quietly declines, and a line that is
     * dotted on one phone and solid on another is two different drawings.
     */
    private fun drawOfficial(
        canvas: Canvas, cx: Float, cy: Float, r: Float, subLon: Double, seen: Float
    ) {
        val at = Hemisphere.project(
            view, latitude, Hemisphere.zoneMeridian(zoneOffsetMs()), subLon, pin, hereLat()
        )
        val len = kotlin.math.hypot(at[0], at[1])
        if (len < 1e-6) return
        beads(
            canvas, cx, cy, r,
            (at[0] / len).toFloat(), (at[1] / len).toFloat(), OFFICIAL, OFFICIAL_FROM, seen = seen
        )
    }

    /**
     * The phone's offset from Greenwich now, summer time included.
     *
     * Read here rather than passed in because it is a fact about the
     * phone and not a setting; overridable so a test can stand somewhere
     * other than wherever it is running.
     */
    private fun zoneOffsetMs(): Int =
        zoneOffset ?: java.util.TimeZone.getDefault().getOffset(nowMs())

    /** For the tests: pretend to be in this zone. */
    internal var zoneOffset: Int? = null
        set(value) {
            field = value
            invalidate()
        }

    /**
     * The twenty-four hours round the outside.
     *
     * Solar hours: what the sun says where the dot is, not what a
     * government says. Noon is under the sun by construction, which is
     * the whole of the arithmetic — see [Hemisphere.hourAt].
     */
    private fun drawHours(canvas: Canvas, cx: Float, cy: Float, r: Float, fade: Float) {
        val ring = r * 1.06f
        line.color = theme.minorTick
        line.strokeWidth = r * 0.008f
        ink.typeface = PRINT
        ink.textAlign = Paint.Align.CENTER
        ink.textSize = r * 0.088f * fade
        for (hour in 0..23) {
            val a = Math.toRadians(Hemisphere.bearingOfHour(view, hour) + sunAt)
            val dx = cos(a).toFloat()
            val dy = -sin(a).toFloat()
            val major = hour % 6 == 0
            line.alpha = ((if (major) 235 else 120) * fade).toInt().coerceIn(0, 255)
            canvas.drawLine(
                cx + dx * ring, cy + dy * ring,
                cx + dx * (ring + r * (if (major) 0.055f else 0.030f)),
                cy + dy * (ring + r * (if (major) 0.055f else 0.030f)),
                line
            )
            // Every third hour, and never the twelve: the sun is drawn
            // there and the sun is what noon means.
            if (!hourNumbers || hour % 3 != 0 || hour == 12) continue
            ink.color = theme.numeral
            ink.alpha = (255 * fade).toInt().coerceIn(0, 255)
            val at = r * 1.22f
            canvas.drawText(
                "$hour",
                cx + dx * at, cy + dy * at + ink.textSize * 0.35f, ink
            )
        }
        line.alpha = 255
        ink.alpha = 255
        rim.set(cx - ring, cy - ring, cx + ring, cy + ring)
    }

    internal companion object {
        /** Space, whatever the theme says. */
        const val SPACE = 0xFF05070D.toInt()

        /**
         * Where the shadow starts and where it is complete, as cosines of
         * the sun's angle from straight up.
         *
         * A degree or so above the horizon to a few below it, which is
         * roughly what twilight is and what stops the edge of the night
         * looking like a shape laid over a photograph.
         */
        const val DAWN = 0.03
        const val DUSK = -0.10

        /** How fine the mask is. Sixteen thousand answers, not a quarter
         * of a million. */
        const val MASK = 128

        /** And the sun in the sea, which is a thin bright line where it sets. */
        const val GLINT = 256

        /**
         * How fine the picture of the air is. Finer than the mask: the air
         * outside the world is a ring a thirtieth of the radius wide, and
         * at the mask's size that is two pixels of it.
         */
        const val AIR_SIZE = 256

        /** How many colours there are round the edge of the world — see [drawEdge]: a height of the sun for every five degrees. */
        private const val EDGE_STEPS = 72

        /** And the picture of the aurora that is worked out: a degree and a half of the earth is two of its pixels, and it is worked out by the degree. */
        const val OVAL_SIZE = 160

        /** The sun, and you. */
        const val SUN = 0xFFFFC93C.toInt()
        const val YOU = 0xFFFF4B4B.toInt()

        /**
         * The world clock's cities, in order: hues clear of your red, your
         * clock's blue, the alarms' green and the sun's yellow — orange,
         * violet, turquoise, magenta, chartreuse — and then white.
         */
        val PLACE_COLOURS = intArrayOf(
            0xFFFF8C2B.toInt(), 0xFFA97BFF.toInt(), 0xFF2DE2C4.toInt(),
            0xFFFF5CC8.toInt(), 0xFFB8F02E.toInt(), 0xFFF2F2F2.toInt()
        )

        /** A city's dot and its ring, as shares of the world's radius: smaller than yours. */
        const val PLACE_DOT = 0.018f
        const val PLACE_RING = 0.040f

        /** How large a city's word is, as a share of the view's shorter side, and how much of it is left for one behind the world. */
        const val PLACE_TEXT = 0.034f
        const val PLACE_BEHIND = 0.65f

        /** The sides of a dot a word can be on. */
        private const val PLACE_SIDES = 8


        /**
         * And the meridian your clock keeps, which is a different colour
         * because it is a different claim: the red one is where you are
         * and the blue one is where your hour comes from.
         */
        const val OFFICIAL = 0xFF5AA9FF.toInt()

        /**
         * How long a finger may have been still before letting go stops
         * counting as a throw.
         *
         * Somebody who drags the world round and then holds it there for
         * a moment before lifting has not thrown it, whatever the last
         * measured speed says.
         */
        const val STALE_MS = 90L

        /** How long a finger may stay down and still have tapped. */
        const val TAP_MS = 400L

        /**
         * How far from the moon's mark a finger still has hold of it, as
         * a share of the shorter side: a centimetre across on a phone.
         */
        const val MOON_REACH = 0.07f

        /**
         * The walk for the sun's bearing: a stride of five minutes, half a
         * day either way, and Brent's method to half a millisecond — in
         * never more looks than twice what halving alone would take.
         */
        const val SUN_STRIDE_MS = 300_000L
        const val SUN_WALK_MS = 43_200_000L
        const val SUN_BRENT_MS = 0.5
        const val SUN_BRENT_LOOKS = 40

        /**
         * How long the days take to fall away once the moon is let go:
         * this long, and this much longer for each of them, and never
         * longer than the last however many there are.
         */
        const val GLIDE_MS = 350L
        const val GLIDE_MS_A_DAY = 25L
        const val GLIDE_MS_MOST = 1500L

        /**
         * How often the clouds of another day are sent for while the moon
         * is being carried.
         *
         * A day's clouds are a photograph, decoded off disk, and the moon
         * goes through a day in a thumb's width: carried across the rim
         * it would have the thread that draws decoding a dozen of them a
         * second, each for a frame.
         */
        const val CLOUDS_DAY_MS = 250L

        /** How long the first of the weather takes to come on, in milliseconds. */
        const val WEATHER_IN_MS = 700f

        /** How often the weather is looked up again while the view is drawn. */
        const val CLOUDS_ASK_MS = 1000L

        /** How long the dial and the sun are shown before the world comes in over them — see [enter]. */
        const val ENTRANCE_HOLD_MS = 900L

        /** And how long it takes to come in. */
        const val ENTRANCE_MS = 1300L

        /** How far apart two of the ball's pictures are, in degrees of its turn. */
        const val STEP_DEG = 1.5

        /** And how long the sun takes to go so far, which is as often as the clouds of a world that does not turn in its picture are moved on. */
        const val SKY_STEP_MS = 6L * 60_000L

        /** And on the move, when the ball is painted at every other end of what [BallTurn] makes up for. */
        const val SKY_STRIDE_MS = 24L * 60_000L

        /** How many times the clock's own pace the world goes at when it is on the move, and how far it has to have gone to be seen to: a degree a second, and a quarter of one — see [follow]. */
        const val PACE = 240L
        const val SEEN_MS = 60_000L

        /** The cosine of how far the sun may have gone round the ground since it was lit for that to do: three degrees and a bit. */
        const val NEAR_SUN = 0.9984

        /** How little the ball has gone on from where it was painted to be drawn as it is: a fiftieth of a pixel. */
        const val AS_PAINTED_DEG = 0.002

        /** How far apart two skies have to be, out of 255 and on average, for the one not to be put in the other's place in passing. */
        const val ANOTHER_SKY = 10

        /** How long the clouds of a world that stands take to turn into others, in milliseconds — see [turnInto]. */
        const val TURNING_MS = 1200f

        /** How long a world is to stand as it is before it is painted as fine as the glass, and how long it takes to come into focus. */
        const val STILL_MS = 180L
        const val FOCUS_MS = 260L

        /** How many points across the projected discs are, whatever size the view is, and until the projection for that is there. */
        const val BAKE = 512
        const val FIRST_BAKE = 128

        /**
         * A thread for looking things up for a world that is being
         * turned — see [lookUp]. One for every globe there is: they ask
         * the same stores, which answer one question at a time.
         */
        val ELSEWHERE: java.util.concurrent.Executor by lazy {
            java.util.concurrent.Executors.newSingleThreadExecutor { work ->
                Thread(work, "world-weather").apply { isDaemon = true }
            }
        }

        /**
         * The Blue Marble, month by month, January first.
         *
         * NASA's Blue Marble Next Generation of 2004, each month's
         * composite at 1024 by 512, lifted to the brightness the globe
         * has always worn by one luminance curve that leaves white white,
         * so the snow is snow and not sand. The same as [FineWorld]'s,
         * brought down to half: those take four times as long to read,
         * which is a frame or two at every month a finger goes by.
         */
        private val DAY_MAPS = intArrayOf(
            R.drawable.earth_day_01, R.drawable.earth_day_02, R.drawable.earth_day_03,
            R.drawable.earth_day_04, R.drawable.earth_day_05, R.drawable.earth_day_06,
            R.drawable.earth_day_07, R.drawable.earth_day_08, R.drawable.earth_day_09,
            R.drawable.earth_day_10, R.drawable.earth_day_11, R.drawable.earth_day_12
        )

        /** The night map taken apart, for every view — see [nightParts] — and how many times it has been. */
        private val nightPartsLock = Any()
        private var nightPartsHeld: Pair<IntArray, IntArray>? = null
        private var nightPartsWidth = 0
        private var nightPartsHeight = 0
        @Volatile internal var nightSplits = 0

        /** For the tests, which look at the world without its mountains beside the one with them. Nothing in the app takes them down. */
        internal var level = false

        /** As much of a light on the night map as the scrim over the night leaves: 255 less its 0x8A. */
        const val SCRIM_LEAVES = 0xFF - 0x8A

        /** The moon on the rim, and an armed alarm on it. */
        const val MOON = 0xFFD8DEEA.toInt()
        const val ALARM = 0xFF7CE08A.toInt()

        /** How far out each string of beads starts. */
        const val OFFICIAL_FROM = 0.10f
        const val YOURS_FROM = 0.16f

        /**
         * How much of the dot and its two meridians is left when the
         * place is on the side of the world turned away: a third, which
         * on the night side is still found and on the day side is not
         * mistaken for a place on this side.
         */
        const val BEHIND = 0.35f

        /**
         * How far from the middle the legend keeps clear of, and how
         * tall its letters are, as shares of the shorter side. The ring's
         * numerals end at 0.455 of it and the sun and the moon at 0.47.
         */
        const val LEGEND_CLEAR = 0.49f
        const val LEGEND_SIZE = 0.030f

        /** And how big a bead is, and how far apart they sit. */
        const val BEAD = 0.011f
        const val BEAD_STEP = 0.062f

        /** How close to the dot's own ring a bead may come. */
        const val BEAD_CLEAR = 0.05f

        /**
         * The ping: how long one ring takes to go out, how many are on
         * their way at once, and how far they get.
         */
        const val PING_MS = 2200L
        const val PINGS = 2
        const val PING_REACH = 0.13f

        /** Twenty a second, which is plenty for a ring growing slowly. */
        const val PING_FRAME_MS = 50L

        val PRINT: Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
}
