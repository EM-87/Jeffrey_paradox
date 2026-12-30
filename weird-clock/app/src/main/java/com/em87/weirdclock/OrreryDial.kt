package com.em87.weirdclock

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The solar system, drawn on the dial.
 *
 * [Orrery] knows where everything is; this knows where everything goes.
 * They are apart because the arithmetic is worth testing without a canvas
 * and the drawing is worth looking at without arithmetic — and because the
 * one thing both halves need to agree about, which body a finger has landed
 * on, is answered here from the same geometry that drew it. A hit test
 * written separately from the drawing is a hit test that will one day point
 * at the wrong planet.
 *
 * Angles go the way the sky goes: longitude zero to the right, and round
 * anticlockwise. The hands on this dial go the other way, which is the
 * point — nothing here is a clock hand, and it should not read as one.
 */
object OrreryDial {

    /**
     * The planets' own colours, which do not follow the theme.
     *
     * Everything else on this dial is themed, and these are not, for the
     * same reason the mark colours are not: they are not decoration, they
     * are how you tell Mars from Mercury without a label. Rust, straw,
     * blue, pale green — a person who has ever seen a diagram of the solar
     * system already knows this alphabet.
     */
    private val colours = mapOf(
        Orrery.Body.MERCURY to 0xFF9E9689.toInt(),
        Orrery.Body.VENUS to 0xFFE8C87A.toInt(),
        Orrery.Body.EARTH to 0xFF4E8FD6.toInt(),
        Orrery.Body.MARS to 0xFFC1553A.toInt(),
        Orrery.Body.JUPITER to 0xFFCBA37A.toInt(),
        Orrery.Body.SATURN to 0xFFDCC58C.toInt(),
        Orrery.Body.URANUS to 0xFF8FD3D8.toInt(),
        Orrery.Body.NEPTUNE to 0xFF4C63C4.toInt(),
        Orrery.Body.MOON to 0xFFCFD3DA.toInt()
    )

    private const val SUN = 0xFFFFC93C.toInt()

    /**
     * The smallest a planet's touch target may be, as a fraction of the
     * dial — about twenty-two density-independent pixels on a phone.
     */
    private const val REACH_FLOOR = 0.115f

    /**
     * How much of the gap between two rings counts as "on this one",
     * when deciding which of several planets in reach was meant.
     *
     * The reach has to be wider than the space between two rings — a finger
     * is, and shrinking the target back below it is what made the planets
     * impossible to take hold of in the first place. So on a crowded part
     * of the dial two or three planets are within reach at once, and
     * something has to choose. It used to be whichever was nearest in plain
     * pixels, which is why grabbing worked perfectly with the planets
     * spread out and went wrong when they bunched up: a touch aimed at
     * Venus, a few pixels off towards Mercury, took Mercury and wound the
     * whole system by Mercury's year.
     *
     * Distance across an orbit counts for much more than distance along it,
     * because along an orbit there is nothing else to be confused with. So
     * the ring your finger is on decides, which is how anybody points at a
     * planet on a diagram — and being sloppy round the ring costs nothing.
     */
    private const val ACROSS_OF_GAP = 0.45f

    /**
     * The same colours, dropped in tone on a pale dial.
     *
     * Half of the planets are naturally light — Venus is straw, Saturn is
     * straw, Uranus is a pale green — and on the white face they came out
     * as faint smudges that had to be hunted for. Darkening them keeps the
     * alphabet (straw is still straw next to Mars's rust) while giving each
     * one an edge against the face it sits on.
     */
    internal fun colourOf(body: Orrery.Body, theme: ClockTheme): Int = onSky(colours.getValue(body), theme)

    /** A colour of a planet's, as this sky has it. */
    internal fun onSky(raw: Int, theme: ClockTheme): Int {
        // Night first, and by the same thirty per cent the whole dial drops
        // to. These colours do not follow the theme — that is the point of
        // them — but "not themed" was being read as "not dimmed", and eight
        // bright planets over a dial turned down for the bedroom is worse
        // than no dial at all.
        if (theme.dimmed) return byNight(raw, theme)
        if (!isPale(theme.face)) return raw
        return darkened(raw, 0.42f)
    }

    /** A colour that is the same by day on any sky, and goes down with the dial at night. */
    internal fun byNight(colour: Int, theme: ClockTheme): Int =
        if (theme.dimmed) darkened(colour, 0.70f) else colour

    /** Whether a ground is a light one, for what is drawn on it to be dark. */
    internal fun isPale(colour: Int): Boolean {
        val r = (colour shr 16) and 0xFF
        val g = (colour shr 8) and 0xFF
        val b = colour and 0xFF
        return 0.299f * r + 0.587f * g + 0.114f * b > 140f
    }

    /** A colour with a share of its light taken off it. */
    internal fun darkened(colour: Int, by: Float): Int {
        val k = 1f - by
        val r = (((colour shr 16) and 0xFF) * k).toInt()
        val g = (((colour shr 8) and 0xFF) * k).toInt()
        val b = ((colour and 0xFF) * k).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /**
     * How big each planet is drawn, against the biggest.
     *
     * Compressed hard — Jupiter is eleven Earths across and drawing it so
     * would leave the Earth a speck nobody could put a finger on. What
     * survives the compression is the order and the grouping: four small
     * rocky ones, two big ones, two middling ones, which is the shape of
     * the thing.
     */
    private val sizes = mapOf(
        Orrery.Body.MERCURY to 0.31f,
        Orrery.Body.VENUS to 0.43f,
        Orrery.Body.EARTH to 0.44f,
        Orrery.Body.MARS to 0.35f,
        Orrery.Body.JUPITER to 1.00f,
        Orrery.Body.SATURN to 0.94f,
        Orrery.Body.URANUS to 0.70f,
        Orrery.Body.NEPTUNE to 0.69f,
        Orrery.Body.MOON to 0.34f
    )

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val oval = RectF()

    // ------------------------------------------------------------ geometry

    /**
     * How far out a body's ring is, in pixels.
     *
     * [zoom] pushes the whole system outwards. At 1 the eight rings fill the
     * dial; at [Orrery.MAX_ZOOM] the Earth's is the one on the rim and the
     * four outer planets have gone off the edge of it.
     */
    fun ringRadius(body: Orrery.Body, r: Float, zoom: Float = 1f, atMs: Long = 0L, future: Boolean = false): Float {
        // The Earth moved out, past the year three thousand — see
        // [Future.earthOut] — and back where it was with the year of days
        // on the rim, so that the calendar there stays exact.
        val out = if (body == Orrery.Body.EARTH && future) Future.earthOut(atMs) * (1f - Orrery.dayMarkFade(zoom)) else 0f
        return (Orrery.ringFraction(body) + out) * r * zoom
    }

    /**
     * How big a body is drawn, in pixels.
     *
     * The planets grow with the zoom, which is the point of zooming: the
     * Earth is a dozen pixels across at rest and the Moon half that, and
     * two things that small are not things a finger can choose between.
     * Not the full factor, or Jupiter would fill a quarter of the face —
     * enough to make the small ones reachable.
     */
    fun dotRadius(body: Orrery.Body, r: Float, zoom: Float = 1f): Float =
        r * 0.052f * (sizes[body] ?: 0.4f) * (1f + (zoom - 1f) * 0.75f)

    /**
     * Where a body sits on the dial.
     *
     * The Moon is the one that is not simply an angle on a ring: it goes
     * round the Earth, so it is found by finding the Earth first. Its
     * longitude comes in from outside rather than being read from the clock
     * because it is not always on the clock — while another planet is being
     * carried the Moon has let go, and it stays where it was.
     */
    fun positionOf(
        body: Orrery.Body,
        cx: Float,
        cy: Float,
        r: Float,
        atMs: Long,
        moonLongitude: Double,
        zoom: Float = 1f,
        future: Boolean = false
    ): PointF {
        if (body == Orrery.Body.MOON) {
            val earth = positionOf(Orrery.Body.EARTH, cx, cy, r, atMs, moonLongitude, zoom, future)
            val ring = Orrery.MOON_RING * r * (1f + (zoom - 1f) * 0.75f)
            return pointOn(earth.x, earth.y, ring, moonLongitude)
        }
        return pointOn(cx, cy, ringRadius(body, r, zoom, atMs, future), Orrery.longitude(body, atMs))
    }

    private fun pointOn(cx: Float, cy: Float, radius: Float, longitudeDeg: Double): PointF {
        val a = Math.toRadians(longitudeDeg)
        return PointF(
            cx + (radius * cos(a)).toFloat(),
            cy - (radius * sin(a)).toFloat()
        )
    }

    /** Which way a touch lies from a centre, as a longitude. */
    fun longitudeOf(cx: Float, cy: Float, x: Float, y: Float): Double =
        Orrery.wrap(Math.toDegrees(kotlin.math.atan2((cy - y).toDouble(), (x - cx).toDouble())))

    /**
     * How far apart two neighbouring rings are, in pixels.
     *
     * Taken from the rings themselves rather than written down, so that
     * moving [Orrery.ringFraction] moves the targets with it.
     */
    private fun ringGap(r: Float, zoom: Float): Float {
        val planets = Orrery.planets
        return (Orrery.ringFraction(planets.last()) - Orrery.ringFraction(planets.first())) /
            (planets.size - 1) * r * zoom
    }

    /**
     * Which body a finger has landed on, or null.
     *
     * Nearest wins rather than first found, which is what makes the Moon
     * reachable at all: it stands on top of the Earth, and a search that
     * stopped at the first body within reach would answer "Earth" for every
     * touch aimed at the Moon on the near side of its orbit. The order the
     * list is walked in does not matter, and an earlier version of this
     * comment claimed it did.
     *
     * Reach and choice are two different questions and are answered
     * separately. Whether a body is in reach at all is a plain circle,
     * wide enough for a finger. Which of the ones in reach was meant is
     * decided by a distance that counts across an orbit far more heavily
     * than along it — see [ACROSS_OF_GAP].
     *
     * [skip] is whatever is not in the sky to be taken hold of. A planet
     * lying on the floor of the case still has a place in the arithmetic
     * and none on the glass, and hit testing that did not know the
     * difference handed out grabs of planets that were not there.
     */
    fun bodyAt(
        x: Float,
        y: Float,
        cx: Float,
        cy: Float,
        r: Float,
        atMs: Long,
        moonLongitude: Double,
        zoom: Float = 1f,
        skip: Set<Orrery.Body> = emptySet(),
        future: Boolean = false
    ): Orrery.Body? {
        var best: Orrery.Body? = null
        var bestScore = Float.MAX_VALUE
        val across = maxOf(ringGap(r, zoom) * ACROSS_OF_GAP, 1f)
        val along = r * REACH_FLOOR
        val fingerR = hypot(x - cx, y - cy)
        // A planet nobody had found yet is not on the glass to be taken
        // hold of. Worked out here rather than passed in, so that what can
        // be grabbed and what is drawn can never disagree.
        val unknown = SkyAge.unknownAt(atMs)
        // And one taken apart, past the year three thousand — see [Future.goneAt].
        val gone = goneAt(atMs, future)
        for (body in Orrery.planets + Orrery.Body.MOON) {
            if (body in skip || body in unknown || body in gone) continue
            val p = positionOf(body, cx, cy, r, atMs, moonLongitude, zoom, future)
            val dot = dotRadius(body, r, zoom)
            // A planet the zoom has pushed clear off the edge is not there
            // to be taken hold of. One with half of it still showing is:
            // the clip cuts it at the rim and what is left is a thing on
            // the glass, so a finger on it should find it.
            if (hypot(p.x - cx, p.y - cy) > r + dot) continue
            // Room around the smallest ones: Mercury is four pixels across
            // on a phone, and a target has to be bigger than the thing it
            // is a target for. The floor was once a twentieth of the dial —
            // nine density-independent pixels, about a third of what a
            // finger can be expected to hit, and the reason taking hold of
            // a planet was "very difficult".
            val reach = maxOf(dot * 2.4f, r * REACH_FLOOR)
            val gap = hypot(x - p.x, y - p.y)
            if (gap >= reach) continue
            val score = if (body == Orrery.Body.MOON) {
                // The Moon is the one body not on a ring about the middle,
                // and it sits inside the Earth's own reach. Plain distance
                // for it, as a fraction of its reach so it can be set
                // against the others: on the Moon it wins, a little off it
                // the Earth does.
                gap / reach
            } else {
                val ring = ringRadius(body, r, zoom, atMs, future)
                val outward = kotlin.math.abs(fingerR - ring)
                val alongArc = ring * Math.toRadians(
                    Orrery.separation(
                        Orrery.longitude(body, atMs),
                        longitudeOf(cx, cy, x, y)
                    )
                ).toFloat()
                hypot(outward / across, alongArc / along)
            }
            if (score < bestScore) {
                best = body
                bestScore = score
            }
        }
        return best
    }

    /** The bodies taken apart by [atMs], with the [future] shown — see [Future.goneAt]. */
    fun goneAt(atMs: Long, future: Boolean): Set<Orrery.Body> = if (future) Future.goneAt(atMs) else emptySet()

    // ------------------------------------------------------------ drawing

    /**
     * How a body is seen that the sky carries this fast: [past], how far
     * past its own width it goes between one frame and the next, in degrees
     * of its ring and the way it goes, and [light], how bright it is left
     * along the way it went — all of it for one that has not passed itself.
     */
    private class Pace(val past: Double, val light: Float) {

        /** How much is left of what stands on it: nothing by the time half its brightness is gone. */
        val clear: Float get() = (2f * light - 1f).coerceAtLeast(0f)
    }

    /**
     * The pace of [body], its dot [dot] across on a ring [ring] out, with
     * [sweptMs] of the sky's time gone by since the frame before.
     *
     * At a century a second the Earth goes round twice between two frames.
     * Drawn as a dot wherever each frame found it, it was a dot in sixty
     * different places a second, and so was every planet out to Jupiter:
     * a sky of flickers in which nothing could be seen to turn. An eye, or
     * a camera whose shutter is open from one frame to the next, sees such
     * a body as a streak along what it went through, its light spread over
     * it: the width it has over the width it covers. On a screen that is
     * the share to the power of 1/2.2, a screen's own.
     *
     * Slower than that, going no further than its own width in a frame,
     * the eye follows it as it follows a hand, and it is a dot.
     */
    private fun paceOf(body: Orrery.Body, sweptMs: Long, dot: Float, ring: Float): Pace {
        val swept = 360.0 * sweptMs / (Orrery.periodDays(body) * CivilDays.DAY_MS)
        val width = Math.toDegrees(2.0 * dot / ring)
        val past = (kotlin.math.abs(swept) - width).coerceIn(0.0, 360.0)
        if (past == 0.0) return Pace(0.0, 1f)
        return Pace(if (swept < 0) -past else past, Math.pow(width / (width + past), 1.0 / 2.2).toFloat())
    }

    /** A body as the streak it leaves on its ring, from where it is back along the way it came. */
    private fun drawStreak(
        canvas: Canvas, cx: Float, cy: Float, ring: Float, longitude: Double, dot: Float, pace: Pace, colour: Int, a: Float
    ) {
        stroke.color = colour
        stroke.alpha = (255 * a * pace.light).toInt()
        stroke.strokeWidth = dot * 2f
        if (kotlin.math.abs(pace.past) >= 360.0) {
            canvas.drawCircle(cx, cy, ring, stroke)
            return
        }
        oval.set(cx - ring, cy - ring, cx + ring, cy + ring)
        stroke.strokeCap = Paint.Cap.ROUND
        // Android's arcs run clockwise from the right, and longitude the
        // other way: back along the way it came is the way it goes, here.
        canvas.drawArc(oval, -longitude.toFloat(), pace.past.toFloat(), false, stroke)
        stroke.strokeCap = Paint.Cap.BUTT
    }

    /**
     * The whole system, at [alpha] — 0 while the hands still have the dial,
     * 1 once they are gone.
     *
     * [moonLongitude] is passed rather than worked out for the reason given
     * on [positionOf]. [detachedMoon] says whether it is currently let go,
     * and it is drawn hollow while it is: a Moon that has stopped obeying
     * the mechanism and does not say so is just a Moon that looks broken.
     *
     * [sweptMs] is how much of the sky's time went by since the frame
     * before, for what goes too fast to be seen as a dot — see [paceOf].
     *
     * [lit] is how brightly the rings are lit, and the Sun, of planets that
     * are in tune with one another — see [RingLight].
     */
    fun draw(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        theme: ClockTheme,
        atMs: Long,
        alpha: Float,
        moonLongitude: Double,
        aligned: List<Orrery.Body> = emptyList(),
        detachedMoon: Boolean = false,
        grabbed: Orrery.Body? = null,
        zoom: Float = 1f,
        busyDays: Set<Int> = emptySet(),
        fallen: Set<Orrery.Body> = emptySet(),
        sunIsDown: Boolean = false,
        comets: Boolean = true,
        face: android.graphics.Path? = null,
        zodiac: Boolean = false,
        res: android.content.res.Resources? = null,
        future: Boolean = false,
        unseen: Int = 0,
        restedMs: Long = 0L,
        sweptMs: Long = 0L,
        lit: FloatArray? = null
    ) {
        if (alpha <= 0.01f) return
        val a = alpha.coerceIn(0f, 1f)
        // Past the year three thousand, what has been imagined — see
        // [Future]. Turned off, it is the sky as it always was.
        val gone = goneAt(atMs, future)

        // Wound back far enough the sky thins out: Neptune goes in 1846,
        // Uranus in 1781, and the five that can be seen with an eye go
        // where the records do, leaving the Earth, the Moon and the Sun —
        // see [SkyAge].
        val unknown = SkyAge.unknownAt(atMs)
        // The year of days is the one thing that belongs *outside* the
        // face: a ring of ticks on the rim with a dot beyond it for every
        // busy day. It is drawn before the clip goes on, and everything
        // else is drawn under it.
        val days = Orrery.dayMarkFade(zoom)
        if (days > 0f) {
            drawYearOfDays(canvas, cx, cy, r, theme, atMs, a * days, busyDays, zodiac, res)
        }

        // Everything in the sky is cut off at the edge of the face, which
        // is what an edge is for. Zoomed out far enough the outer planets
        // ride over the rim and onto the case, and used to hang there
        // whole until their centre crossed the line and they vanished all
        // at once — a planet leaving by the door rather than over the
        // horizon. Now they slide under it.
        canvas.save()
        if (face != null) {
            canvas.clipPath(face)
        } else {
            clip.reset()
            clip.addCircle(cx, cy, r, android.graphics.Path.Direction.CW)
            canvas.clipPath(clip)
        }

        drawRings(canvas, cx, cy, r, theme, a, zoom, unknown, atMs, future, lit)
        if (comets) drawComets(canvas, cx, cy, r, theme, atMs, a, zoom, sweptMs)
        if (aligned.size >= 3) drawAlignment(canvas, cx, cy, r, theme, atMs, aligned, a, zoom)
        if (future) FutureDial.drawUnder(canvas, cx, cy, r, theme, atMs, a, zoom)
        if (!sunIsDown) drawSun(canvas, cx, cy, r, theme, a, atMs, future, lit?.last() ?: 0f)

        for (body in Orrery.planets) {
            // A planet that has been knocked off its orbit is lying in the
            // case, and the case draws it.
            if (body in fallen) continue
            // One that has not been discovered yet is not lying anywhere,
            // and one taken apart is nowhere either.
            if (body in unknown || body in gone) continue
            val p = positionOf(body, cx, cy, r, atMs, moonLongitude, zoom, future)
            val dot = dotRadius(body, r, zoom) *
                (if (body == Orrery.Body.MERCURY && future) FutureDial.mercuryShare(atMs) else 1f)
            // Pushed clear off the edge by the zoom: not drawn at all,
            // which saves the work. Anything still touching the face is
            // drawn and the clip takes the half that is over the rim —
            // that used to be this same test on the centre alone, so a
            // planet stayed whole until its middle crossed the line and
            // then disappeared in one frame.
            if (hypot(p.x - cx, p.y - cy) > r + dot * 2f) continue
            val ring = ringRadius(body, r, zoom, atMs, future)
            val pace = paceOf(body, sweptMs, dot, ring)
            // What stands on it and round it goes with the dot: on a body
            // that is a streak there is nowhere for it to be.
            val on = a * pace.clear
            if (body == Orrery.Body.SATURN) drawSaturnsRing(canvas, p.x, p.y, r, theme, on, zoom)
            val colour = when {
                !future -> colourOf(body, theme)
                body == Orrery.Body.VENUS -> FutureDial.venusColour(theme, atMs)
                body == Orrery.Body.MARS -> FutureDial.marsColour(theme, atMs)
                else -> colourOf(body, theme)
            }
            if (pace.past == 0.0) {
                drawBody(canvas, p.x, p.y, dot, colour, a)
            } else {
                drawStreak(canvas, cx, cy, ring, Orrery.longitude(body, atMs), dot, pace, colour, a)
            }
            if (on <= 0f) continue
            if (future) FutureDial.drawOn(canvas, body, p.x, p.y, dot, cx, cy, r, theme, atMs, on)
            if (body == grabbed) drawHeld(canvas, p.x, p.y, dot, theme, on)
            if (body == Orrery.Body.EARTH && Orrery.Body.MOON !in fallen) {
                drawMoon(canvas, cx, cy, r, theme, atMs, moonLongitude, detachedMoon, on, grabbed, zoom, future, sweptMs)
            }
        }
        // And a ring breathing round each work begun and not yet told of,
        // in a sky that stands still enough to put a finger on one.
        if (future && unseen != 0 && kotlin.math.abs(sweptMs) < CivilDays.DAY_MS) {
            FutureDial.drawPulses(canvas, r, theme, a, futureSpots(cx, cy, r, atMs, moonLongitude, zoom), unseen, restedMs)
        }
        canvas.restore()
    }

    /** Where the future's pieces are to be found on the glass — see [FutureDial.spots]. */
    fun futureSpots(cx: Float, cy: Float, r: Float, atMs: Long, moonLongitude: Double, zoom: Float): List<FutureDial.Spot> {
        val earth = positionOf(Orrery.Body.EARTH, cx, cy, r, atMs, moonLongitude, zoom, future = true)
        return FutureDial.spots(
            cx, cy, r, atMs, zoom,
            place = { body -> positionOf(body, cx, cy, r, atMs, moonLongitude, zoom, future = true).let { it.x to it.y } },
            reachOf = { body -> maxOf(dotRadius(body, r, zoom) * 2.4f, r * REACH_FLOOR) },
            earth = earth.x to earth.y,
            moonRing = Orrery.MOON_RING * r * (1f + (zoom - 1f) * 0.75f),
            moonLongitude = moonLongitude
        )
    }

    /** Which of the future's pieces a finger at ([x], [y]) is on — see [FutureDial.stagesAt]. */
    fun futureAt(
        x: Float, y: Float, cx: Float, cy: Float, r: Float, atMs: Long, moonLongitude: Double, zoom: Float, future: Boolean
    ): List<Future.Stage> =
        if (!future) emptyList()
        else FutureDial.stagesAt(x, y, cx, cy, futureSpots(cx, cy, r, atMs, moonLongitude, zoom))

    /** Scratch, for the round face that has no path of its own. */
    private val clip = android.graphics.Path()

    private val quarterCache = HashMap<Int, Set<Int>>()

    /**
     * The four days a year the Earth crosses into a new quarter of the
     * ecliptic: the solstices and the equinoxes.
     *
     * These are the answer to the question the ring kept raising — why the
     * first of January is not at the top. Twelve on this dial is ecliptic
     * longitude ninety, which is the December solstice by definition, and
     * the calendar's New Year is ten days after that, because Caesar put it
     * where the consuls took office rather than where the sun turns.
     *
     * The ring used to run January to December and start ten days late.
     * Now it runs solstice to solstice — see [yearStart] — so the four are
     * the year's own corners rather than four dates scattered through
     * somebody's calendar, and the first of them is the top of the dial.
     *
     * Found by walking the year and watching for the crossing rather than
     * by a formula, because the crossing is what is being drawn: the mark
     * has to land on a day the ring actually has a tick for, and the
     * nearest tick to an exact instant is not always the day the almanac
     * prints. Cached, because the answer only changes once a year and the
     * ring is redrawn many times a second — and by year rather than one at
     * a time, because a ring that spans a New Year needs two of them.
     */
    fun quarterDays(year: Int): Set<Int> {
        quarterCache[year]?.let { return it }
        // A dial being wound through the centuries would otherwise keep
        // every year it passed through.
        if (quarterCache.size > 8) quarterCache.clear()
        val first = AstroCalendar.epochDayOf(year, 1, 1)
        val found = mutableSetOf<Int>()
        var wasQuadrant = -1
        for (i in 0 until Orrery.daysInYear(year)) {
            val day = first + i
            // The Sun's longitude from the equinox of the date — see
            // [Ephemeris] — and not the Earth's in the orrery's fixed
            // frame, which slides a day of season every seventy-two
            // years and had the equinox a fortnight out by the year 1000.
            val quadrant =
                (Ephemeris.sunLongitudeOfDate(day * CivilDays.DAY_MS) / 90.0).toInt()
            // The day before, not this one. Each day is sampled at its own
            // midnight, so finding the Earth past the boundary at the start
            // of a day means it crossed at some point during the day
            // before — and the day it crossed on is the date the almanac
            // prints. Marked as found it, the ring put every solstice and
            // equinox one tick late, which is invisible on the ring and
            // wrong in the only place it can be checked.
            if (wasQuadrant >= 0 && quadrant != wasQuadrant && i > 0) found += day - 1
            wasQuadrant = quadrant
        }
        quarterCache[year] = found
        return found
    }

    /**
     * The day the astronomical year containing [day] began.
     *
     * The December solstice on or before it. Asked for what a year is, the
     * answer chosen here is the sky's rather than the calendar's: the year
     * begins when the sun turns. It is the older answer by several
     * thousand years, it is the one every megalith in Europe is pointed
     * at, and it is the only one that puts the start of the year at the
     * top of a dial whose top is longitude ninety by construction.
     *
     * The cost is that a ring now spans two calendar years, which is the
     * honest shape of the thing: the ten days between the solstice and New
     * Year are ten days of the old year on a ring that has already turned.
     *
     * Found by the Sun and not in the calendar's year, where before 1300 BC
     * the last corner is the September equinox: the December solstice is in
     * January there, and the ring was cut at the beginning of autumn.
     */
    fun yearStart(day: Int): Int = yearOf(day).first

    /** How many days that year runs for: one solstice to the next. */
    fun yearLength(startDay: Int): Int = yearOf(startDay).let { it.last - it.first + 1 }

    /** The days of it: kept, for a dial standing still asks on every frame. */
    private fun yearOf(day: Int): IntRange {
        ringYear.let { if (day in it) return it }
        val first = Ephemeris.sunReached(270.0, day)
        return (first until Ephemeris.sunReached(270.0, first + 370)).also { ringYear = it }
    }

    @Volatile
    private var ringYear = IntRange.EMPTY

    /**
     * The year the dial is standing in, marked out in days.
     *
     * Each mark sits where the Earth actually stands on that day, not at an
     * even three hundred and sixty-fifth of the circle. That costs a Kepler
     * solve per day and buys two things: the Earth is always exactly on
     * today's mark, and the leap year needs no special case at all — a leap
     * year simply has one more mark on it, in its own place.
     *
     * The first of each month is drawn longer, because a ring of identical
     * ticks is a texture rather than a calendar.
     *
     * It runs from one December solstice to the next rather than from
     * January to January — see [yearStart] — so the year begins at the top
     * of the dial, where the sun turns.
     */
    private fun drawYearOfDays(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        theme: ClockTheme,
        atMs: Long,
        alpha: Float,
        busyDays: Set<Int>,
        zodiac: Boolean,
        res: android.content.res.Resources?
    ) {
        val shown = CivilDays.dayOf(atMs, 0)
        val first = yearStart(shown)
        // In the calendar of the date under the dial: of the day the sky is
        // standing on, and not of the solstice before it.
        val script = OrreryYear.scriptFor(SkyAge.yearOf(atMs))
        val months = MonthRing.months(script, first, first + yearLength(first))
        val starts = IntArray(months.size) { months[it].from }
        val today = CivilDays.dayOf(TimeKeeper.nowMs(), 0)
        val rim = r * 0.94f
        val startYear = AstroCalendar.dateOfEpochDay(first).first
        val quarters = quarterDays(startYear) + quarterDays(startYear + 1)
        for (i in 0 until yearLength(first)) {
            val day = first + i
            val angle = Orrery.longitude(Orrery.Body.EARTH, day * CivilDays.DAY_MS)
            val quarterDay = day in quarters
            val monthStart = day in starts
            val length = when {
                quarterDay -> 0.075f
                monthStart -> 0.045f
                else -> 0.022f
            }
            val inner = rim - r * length
            val from = pointOn(cx, cy, inner, angle)
            val to = pointOn(cx, cy, rim, angle)
            stroke.color = theme.numeral
            stroke.alpha = ((if (quarterDay) 220 else if (monthStart) 150 else 70) * alpha).toInt()
            stroke.strokeWidth = r * (if (quarterDay) 0.009f else if (monthStart) 0.006f else 0.003f)
            canvas.drawLine(from.x, from.y, to.x, to.y, stroke)

            if (day in busyDays) {
                // Outside the rim, where nothing else is: how full the year
                // has been, and how full it is about to get, read round the
                // dial at a glance. Past days grey, days to come bright.
                val dot = pointOn(cx, cy, rim + r * 0.035f, angle)
                fill.color = theme.numeral
                fill.alpha = ((if (day < today) 90 else 230) * alpha).toInt()
                canvas.drawCircle(dot.x, dot.y, r * 0.011f, fill)
            }
        }
        drawMonthNames(canvas, cx, cy, r, theme, first, months, script, SkyAge.yearOf(atMs), alpha, res)
        if (zodiac) drawZodiac(canvas, cx, cy, r, theme, first, alpha)
    }

    /**
     * What the months are called on a ring wound back to [year], or null
     * if they had no names yet.
     *
     * The date under the dial changes script with the century — figures
     * back to 1600, Roman letters behind that, hieroglyphs and clay
     * further back — and the months round the ring went on saying
     * "Aug" through all of it, which is half a display in one alphabet and
     * half in another. The same rule applies to both now.
     *
     * Before the year one there is no word to write: the months are Egypt's
     * and Uruk's, see [MonthRing], and those are signs, which are drawn —
     * see [drawMonthNames]. Not ours, which nobody had invented.
     *
     * Past three thousand the phone's own names stay. The far-future date
     * is written in star glyphs that are drawn rather than typed, and a
     * drawn glyph cannot be bent along an arc by the text engine — so the
     * months there are the one place this rule is not yet carried through.
     */
    internal fun monthNamesFor(
        res: android.content.res.Resources?,
        year: Int
    ): Array<String>? = when {
        year < 1 -> null
        year < OrreryYear.ARABIC_FROM && res != null -> res.getStringArray(R.array.lat_months)
        else -> java.text.DateFormatSymbols.getInstance().shortMonths
    }

    private val monthPath = android.graphics.Path()
    private val monthOval = android.graphics.RectF()
    private val capBounds = android.graphics.Rect()

    /**
     * The months, written round the ring in the arc each one occupies.
     *
     * A ring of ticks with a longer tick every so often is a calendar only
     * to somebody who already knows it is one. The names make it readable,
     * and they are set along the curve rather than laid flat at the
     * midpoint because a flat word on a circle this size either crosses
     * the ticks or points at nothing: the arc a month occupies *is* the
     * label's shape, and a word bent into it says "this stretch of the
     * ring is October" without a leader line.
     *
     * Only with the day marks. The names ride the same fade the ticks do,
     * so they appear when the ring is zoomed far enough in to be a
     * calendar and are not there at all when it is a solar system.
     *
     * The arc is walked in whichever direction leaves the text the right
     * way up: over the top of the dial that is clockwise on the screen,
     * underneath it is the other way, and a version that picks one for the
     * whole ring has half its months upside down.
     *
     * And the two directions hang a word off opposite sides of its line:
     * over the top its capitals stand outwards from the baseline, under
     * the bottom inwards. So for both to stand in one band the baseline
     * goes on that band's inner edge over the top and on its outer edge
     * under the bottom — a capital's height further out. "Jun y jul están
     * más separados del perímetro que dic y nov": the underside had been
     * set a text height and a half in instead, and the months from April
     * to September stood five hundredths of the radius nearer the middle
     * than the rest, measured on the glass — see OrreryMonthsTest.
     *
     * The months of Egypt and of the clay are signs, as they are in the
     * date, and stand upright in the middle of their arcs, their heads
     * outwards over the top and inwards under the bottom like everybody
     * else's.
     */
    private fun drawMonthNames(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        theme: ClockTheme,
        first: Int,
        months: List<MonthRing.Month>,
        script: OrreryYear.Script,
        year: Int,
        alpha: Float,
        res: android.content.res.Resources?
    ) {
        val names = monthNamesFor(res, year)
        text.color = theme.numeral
        text.alpha = (150 * alpha).toInt()
        text.textSize = r * 0.045f
        text.textAlign = Paint.Align.CENTER
        val radius = r * 0.94f - r * 0.075f
        // Where the baseline goes off the line, over the top — inwards by
        // nearly a text height, the capitals standing out from it to the
        // ticks — and under the bottom, the same band from its other edge.
        text.getTextBounds("H", 0, 1, capBounds)
        val over = text.textSize * 0.95f
        val under = -capBounds.top - over
        monthOval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        val end = first + yearLength(first)
        // The ring is cut at the solstice, and the month it falls in with
        // it. Where the two halves make up one month — as our December's
        // do, and any of Egypt's — it is named once, in the middle of it;
        // two of the Moon's are two, that were a year apart.
        val cut = months.size > 1 && months[0].number == months.last().number &&
            months[0].until - first + end - months.last().from <= LONGEST_MONTH
        for ((n, month) in months.withIndex()) {
            if (cut && n == 0) continue
            // This month's run on the ring, clipped to the year the ring is
            // showing: the first and last months are part months.
            val until = if (cut && n == months.lastIndex) months[0].until else minOf(month.until, end)
            val from = Orrery.longitude(Orrery.Body.EARTH, maxOf(month.from, first) * CivilDays.DAY_MS)
            val to = Orrery.longitude(Orrery.Body.EARTH, (until - 1) * CivilDays.DAY_MS)
            // Screen angles run the other way round from ecliptic ones,
            // because the sky's longitude climbs anticlockwise and a canvas
            // measures clockwise.
            val a0 = Orrery.wrap(-from).toFloat()
            val a1 = Orrery.wrap(-to).toFloat()
            val sweep = Orrery.wrap((a0 - a1).toDouble()).toFloat()
            val middle = Orrery.wrap((a1 + sweep / 2f).toDouble())
            // Above the middle of the dial, where the screen's y is less
            // than the centre's: sin of a canvas angle is positive going
            // down, so this is the negative half.
            val overTheTop = kotlin.math.sin(Math.toRadians(middle)) < 0.0
            if (names == null) {
                drawMonthSign(canvas, cx, cy, r, month.number, script, year, middle.toFloat(), sweep, overTheTop)
                continue
            }
            // Only where there is room for a word.
            if (sweep <= 12f) continue
            monthPath.reset()
            if (overTheTop) {
                monthPath.addArc(monthOval, a1, sweep)
            } else {
                monthPath.addArc(monthOval, a0, -sweep)
            }
            val label = names.getOrNull(month.number - 1).orEmpty()
            if (label.isNotEmpty()) {
                canvas.drawTextOnPath(label, monthPath, 0f, if (overTheTop) over else under, text)
            }
        }
        text.alpha = 255
    }

    /** One of the months that are written in signs, upright at an angle of the ring and no wider than its [sweep] of it, in the colour the names are. */
    private fun drawMonthSign(
        canvas: Canvas, cx: Float, cy: Float, r: Float,
        month: Int, script: OrreryYear.Script, year: Int, angle: Float, sweep: Float, overTheTop: Boolean
    ) {
        canvas.save()
        canvas.translate(cx, cy)
        // The way the sign stands up, which is away from the middle over
        // the top and towards it under the bottom.
        canvas.rotate(angle + if (overTheTop) 90f else -90f)
        val up = if (overTheTop) -r else r
        if (script == OrreryYear.Script.EGYPTIAN) {
            hand.drawEgyptianMonth(canvas, month, 0f, up * CARVED_RADIUS, r * CARVED_TALL, text.color, text.alpha)
        } else {
            val room = Math.toRadians(sweep.toDouble()).toFloat() * r * PRESSED_RADIUS
            hand.drawClayMonth(canvas, month, year >= ProtoCuneiform.SIGNS_FROM, 0f, up * PRESSED_RADIUS, r * PRESSED_TALL, text.color, text.alpha, room)
        }
        canvas.restore()
    }

    /** Who draws them: the same that writes the dates, with clay and stone of its own. */
    private val hand by lazy { DateScripts() }

    /**
     * How far out the middle of a month's signs is, and how tall they are,
     * in radii of the dial: all of them clear of the days outside them.
     * Egypt's are clear of the zodiac inside them too, which it had for its
     * last five hundred years. In clay there is a number to be read inside
     * a sun, and nothing inside that but the sky.
     */
    internal const val CARVED_RADIUS = 0.823f
    internal const val CARVED_TALL = 0.072f
    internal const val PRESSED_RADIUS = 0.802f
    internal const val PRESSED_TALL = 0.105f

    /** As many days as a month can have, in any of the calendars. */
    private const val LONGEST_MONTH = 31

    /**
     * The twelve signs, in order from Aries.
     *
     * Unicode has them, which saves drawing twelve little pictures and
     * costs a dependency on the phone's font having them — every Android
     * font shipped this decade does.
     */
    private val SIGNS = listOf(
        "♈", "♉", "♊", "♋", "♌", "♍",
        "♎", "♏", "♐", "♑", "♒", "♓"
    ).map { it + TEXT_PRESENTATION }

    /**
     * The character that says "draw this as a letter, not as a sticker".
     *
     * The zodiac signs live in a block Android hands to the colour emoji
     * font by default, so without this each one arrives as a little
     * coloured disc with a picture in it — twelve stickers stuck round an
     * instrument. The variation selector asks for the text presentation,
     * which is the line drawing that has been the printer's sign for these
     * for four hundred years and looks like part of the dial.
     */
    private const val TEXT_PRESENTATION = '\uFE0E'.toString()

    /**
     * The first year the ring is willing to draw a sign in.
     *
     * The twelve equal signs are Babylonian and roughly fifth century BC —
     * before that the ecliptic had constellations along it but had not been
     * cut into twelve equal thirty-degree houses, which is what a sign is.
     * Wound back past this the ring simply stops drawing them, in the same
     * way it stops writing dates before there were calendars: the dial does
     * not claim a thing about the sky that nobody had thought of yet.
     */
    const val ZODIAC_FROM_YEAR = -500

    /**
     * Which sign the Sun stands in, with the Earth at [earthLongitudeDeg].
     *
     * Half a turn, and that is the whole of it: a sign is where the Sun is,
     * this dial plots the Earth, and the two are always exactly opposite.
     * Zero is Aries, which starts at the March equinox by definition — so
     * no epoch and no table are needed, and the signs fall out of the same
     * longitude the day marks are already drawn at. The equinox of the
     * *date*: the orrery's longitudes are measured from where it stood in
     * 2000, and [precessionDeg] is how far it has slid since — see
     * [Ephemeris.precessionDeg] — so that the signs keep to the seasons
     * in every century and not only this one.
     */
    internal fun signAt(earthLongitudeDeg: Double, precessionDeg: Double = 0.0): Int =
        (Orrery.wrap(earthLongitudeDeg - HALF_TURN + precessionDeg) / 30.0).toInt().coerceIn(0, 11)

    /**
     * And back the other way: where on this ring a sign's thirty degrees
     * begin, as an Earth longitude.
     *
     * The inverse of [signAt], written as its inverse rather than as the
     * same half turn typed a second time. Two copies of one relationship
     * is how a hit test comes to point at a different planet from the one
     * that was drawn, and a drawing can drift from its own rule the same
     * way: a sabotage that turned this round left every sign over the
     * dates of the one across the year from it, and the rule the tests
     * were asking about went on giving the right answer.
     */
    internal fun signStart(sign: Int, precessionDeg: Double = 0.0): Double =
        Orrery.wrap(HALF_TURN + sign * 30.0 - precessionDeg)

    /** The Earth is always exactly opposite the Sun, which is the whole trick. */
    private const val HALF_TURN = 180.0

    /**
     * The signs, each written along the thirty degrees of ecliptic it names.
     *
     * Placed by the Sun rather than by the Earth. A sign is where the *Sun*
     * stands — that is what "the Sun is in Leo" means — and this dial plots
     * the Earth, which is always exactly opposite. So the arc a sign labels
     * on this ring is the one a hundred and eighty degrees round from its
     * own, and drawn without that half turn every sign would sit over the
     * dates of the one across the year from it.
     *
     * Aries starts at the March equinox by definition, so no epoch or table
     * is needed: the signs fall out of the same longitude the day marks are
     * already drawn at.
     */
    private fun drawZodiac(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        theme: ClockTheme,
        first: Int,
        alpha: Float
    ) {
        if (AstroCalendar.dateOfEpochDay(first).first < ZODIAC_FROM_YEAR) return
        text.color = theme.numeral
        text.alpha = (120 * alpha).toInt()
        text.textSize = r * 0.052f
        text.textAlign = Paint.Align.CENTER
        val radius = r * 0.94f - r * 0.155f
        monthOval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        // From the equinox of the year on the ring, not of 2000.
        val precession = Ephemeris.precessionDeg(Ephemeris.centuries(first * CivilDays.DAY_MS))
        for (sign in SIGNS.indices) {
            // The Sun's thirty degrees, turned round to the Earth's side.
            val from = signStart(sign, precession)
            val a0 = Orrery.wrap(-from).toFloat()
            val a1 = Orrery.wrap(-(from + 30.0)).toFloat()
            val sweep = 30f
            val middle = Orrery.wrap((a1 + sweep / 2f).toDouble())
            val overTheTop = kotlin.math.sin(Math.toRadians(middle)) < 0.0
            monthPath.reset()
            if (overTheTop) {
                monthPath.addArc(monthOval, a1, sweep)
            } else {
                monthPath.addArc(monthOval, a0, -sweep)
            }
            canvas.drawTextOnPath(
                SIGNS[sign], monthPath, 0f,
                if (overTheTop) text.textSize * 0.95f else -text.textSize * 1.4f,
                text
            )
        }
        text.alpha = 255
    }

    /** Where one of the [busy] days of the year on the rim is, as [dayAt] is asked: the first of them on it. */
    fun busySpot(busy: Collection<Int>, cx: Float, cy: Float, r: Float, atMs: Long, zoom: Float): PointF? {
        if (Orrery.dayMarkFade(zoom) <= 0f) return null
        val first = yearStart(CivilDays.dayOf(atMs, 0))
        val day = busy.filter { it in first until first + yearLength(first) }.minOrNull() ?: return null
        val a = Math.toRadians(Orrery.longitude(Orrery.Body.EARTH, day * CivilDays.DAY_MS))
        val out = r * 0.94f + r * 0.035f
        return PointF(cx + (cos(a) * out).toFloat(), cy - (sin(a) * out).toFloat())
    }

    /**
     * Which day of the year a touch outside the rim is pointing at, or null
     * if it is nowhere near the ring of dots.
     */
    fun dayAt(
        x: Float,
        y: Float,
        cx: Float,
        cy: Float,
        r: Float,
        atMs: Long,
        zoom: Float
    ): Int? {
        if (Orrery.dayMarkFade(zoom) <= 0f) return null
        val out = hypot(x - cx, y - cy)
        val ring = r * 0.94f + r * 0.035f
        if (kotlin.math.abs(out - ring) > r * 0.06f) return null
        val angle = longitudeOf(cx, cy, x, y)
        // The same span the ring drew, or a touch would land on a day that
        // has no mark under the finger.
        val first = yearStart(CivilDays.dayOf(atMs, 0))
        var best: Int? = null
        var bestGap = 360.0
        for (i in 0 until yearLength(first)) {
            val day = first + i
            val gap = Orrery.separation(
                angle, Orrery.longitude(Orrery.Body.EARTH, day * CivilDays.DAY_MS)
            )
            if (gap < bestGap) { bestGap = gap; best = day }
        }
        // Within a day and a half of a mark, or it was a touch on the case.
        return if (bestGap < 1.5) best else null
    }

    private fun drawRings(
        canvas: Canvas, cx: Float, cy: Float, r: Float,
        theme: ClockTheme, a: Float, zoom: Float,
        unknown: Set<Orrery.Body> = emptySet(),
        atMs: Long = 0L,
        future: Boolean = false,
        lit: FloatArray? = null
    ) {
        // Stronger on a daylit sky. A thin grey circle that reads against
        // black disappears against pale blue, and the orbits are the thing
        // that makes this a solar system rather than nine dots. And on the
        // black stronger than they were, which was twenty to forty greys
        // over it: there on a drawing, and not on a phone.
        val lift = if (isPale(theme.face)) 1.9f else 1.5f
        for (body in Orrery.planets) {
            // No orbit for a planet nobody knew was there. The ring is the
            // loudest part of a planet on this dial — a circle across the
            // whole face against a dot four pixels wide — so leaving them
            // in would say "eight planets" in the one year Herschel had
            // not looked yet.
            if (body in unknown) continue
            // The outer rings fainter than the inner ones, which is what
            // stops eight concentric circles reading as a target.
            val depth = Orrery.planets.indexOf(body) / (Orrery.planets.size - 1f)
            // Mercury's fading as Mercury is taken apart — see [Future].
            val left = if (body == Orrery.Body.MERCURY && future) FutureDial.mercuryRing(atMs) else 1f
            if (left <= 0f) continue
            stroke.color = theme.minorTick
            stroke.strokeWidth = r * 0.004f
            stroke.alpha = ((90 - 40 * depth) * a * lift * left).toInt().coerceAtMost(255)
            val radius = ringRadius(body, r, zoom, atMs, future)
            // A ring wider than the face has no part of it inside the face,
            // so there is nothing to draw. The whole sky is clipped to the
            // face now — see [draw] — which is what lets a ring that is
            // only *partly* outside be drawn as an arc rather than skipped
            // whole. On a polygonal dial that arc is what the corners were
            // always missing.
            if (radius > r * 1.45f) continue
            canvas.drawCircle(cx, cy, radius, stroke)
            // In tune with others: a string that sounds, in its planet's own
            // colour, and what light there is round one.
            val glow = lit?.getOrNull(SkySong.voiceOf(body)) ?: 0f
            if (glow <= 0f) continue
            stroke.color = colourOf(body, theme)
            for ((wide, strong) in LIT_RING) {
                stroke.strokeWidth = r * wide
                stroke.alpha = (strong * glow * a * left).toInt()
                canvas.drawCircle(cx, cy, radius, stroke)
            }
        }
    }

    /** How a lit ring is drawn: how wide, of the face, and how strong, from its light in to itself. */
    private val LIT_RING = listOf(0.034f to 26f, 0.018f to 58f, 0.0065f to 225f)

    /**
     * The visitors' orbits, and the visitors on them.
     *
     * Drawn under the planets rather than over them, because a comet's
     * orbit crosses every ring on the dial and a wire laid over Jupiter
     * would read as a thing attached to Jupiter.
     *
     * The Sun is not at the middle of the ellipse. That offset is the whole
     * picture: it sits at one focus, well off to one side, and it is why the
     * comet spends a moment at the near end and a lifetime at the far one.
     * And the near end goes round it — see [roundTheSun].
     */
    private fun drawComets(
        canvas: Canvas, cx: Float, cy: Float, r: Float,
        theme: ClockTheme, atMs: Long, a: Float, zoom: Float, sweptMs: Long
    ) {
        for (comet in Comets.all) {
            // Wound far enough out, a comet stops being a position and
            // becomes a decoration: the period is not a constant, and
            // counting whole orbits from a known passage drifts by a
            // return's worth of wander each time round — see
            // [Comets.trust]. So they fade out with the drift rather than
            // being drawn to five decimal places in 2000 BC.
            val sure = Comets.trust(comet, atMs)
            if (sure <= 0.02f) continue
            val fade = a * sure
            val o = Comets.orbitOf(comet)
            if (!fits(comet, zoom)) continue

            val near = Comets.nearness(comet, atMs)
            stroke.color = theme.minorTick
            stroke.strokeWidth = r * 0.003f
            stroke.alpha = ((34 + 46 * near) * fade).toInt()
            canvas.save()
            canvas.translate(cx, cy)
            canvas.drawPath(wayOf(comet, r, zoom), stroke)
            canvas.restore()

            // Going round in less than a second it is nowhere to be seen,
            // only its way: a visitor is not a streak, it is at the far end
            // of its orbit nearly all the time.
            if (kotlin.math.abs(sweptMs) * 60.0 > o.periodYears * Centuries.YEAR_MS) continue
            val p = placeOf(comet, cx, cy, r, atMs, zoom) ?: continue

            // The tail points away from the Sun, never along the orbit —
            // it is the Sun blowing the thing apart, not a wake. It grows
            // as the visit comes on and is not there at all the rest of
            // the time, which is also true.
            if (near > 0f) {
                val out = pointOn(p.x, p.y, r * 0.11f * near, longitudeOf(cx, cy, p.x, p.y))
                stroke.color = theme.minorTick
                stroke.strokeWidth = r * 0.008f
                stroke.alpha = (150 * near * fade).toInt()
                stroke.strokeCap = Paint.Cap.ROUND
                canvas.drawLine(p.x, p.y, out.x, out.y, stroke)
                // Put back, because this paint is shared with the day
                // marks and a round cap on a tick makes it a lozenge.
                stroke.strokeCap = Paint.Cap.BUTT
            }

            fill.color = theme.minorTick
            fill.alpha = ((120 + 135 * near) * fade).toInt()
            canvas.drawCircle(p.x, p.y, r * 0.011f * (1f + near), fill)
        }
    }

    /** Where a comet is drawn, or null where it is not: off the edge of the dial, or on a way that leaves it — see [fits]. */
    fun placeOf(comet: Comets.Comet, cx: Float, cy: Float, r: Float, atMs: Long, zoom: Float = 1f): PointF? {
        if (!fits(comet, zoom)) return null
        val at = Comets.positionAt(comet, atMs)
        val d = roundTheSun(at.radius * r * zoom, r)
        return if (d > r) null else pointOn(cx, cy, d, at.longitude)
    }

    /** Whether enough of a comet's way is on the dial, with the sky opened out so far, for it to be told for one. */
    private fun fits(comet: Comets.Comet, zoom: Float): Boolean = Comets.orbitOf(comet).aphelionRing * zoom <= 1.35f

    /**
     * How far from the middle a comet is drawn that its orbit has at [d].
     *
     * All four go closer to the Sun than the Sun is large here: the orbits
     * are drawn to where their far ends come, and the Sun to be seen. At
     * the near end, on the one day a comet is for, it was behind the Sun
     * with its tail sticking out. So the way in is bent out to go round:
     * past the edge by a head, at the closest, and no further out than it
     * was where it is well clear — five parts in a hundred at Mercury's
     * ring, and none that can be seen past the Earth's.
     */
    private fun roundTheSun(d: Float, r: Float): Float = hypot(d, r * CLEAR_OF_THE_SUN)

    /** The Sun's edge, the widest a head is, and a sliver of dark between them, as shares of the dial. */
    private const val SUN_SIZE = 0.055f
    private const val CLEAR_OF_THE_SUN = SUN_SIZE + 0.022f + 0.008f

    /**
     * The way a comet goes, about the Sun. Kept, for it is the same from one
     * frame to the next but while the sky is being opened out.
     */
    private fun wayOf(comet: Comets.Comet, r: Float, zoom: Float): android.graphics.Path {
        val way = ways.getOrPut(comet) { Way() }
        if (way.r == r && way.zoom == zoom) return way.path
        way.r = r
        way.zoom = zoom
        way.path.reset()
        for (i in 0 until WAY_POINTS) {
            // Even steps round the ellipse and not round the Sun, which
            // would be a hundred of them at the near end and three at the far.
            val at = Comets.onTheWay(comet, 2.0 * Math.PI * i / WAY_POINTS)
            val p = pointOn(0f, 0f, roundTheSun(at.radius * r * zoom, r), at.longitude)
            if (i == 0) way.path.moveTo(p.x, p.y) else way.path.lineTo(p.x, p.y)
        }
        way.path.close()
        return way.path
    }

    private class Way {
        var r = 0f
        var zoom = 0f
        val path = android.graphics.Path()
    }

    private val ways = HashMap<Comets.Comet, Way>()
    private const val WAY_POINTS = 240

    /** The Sun's colour, night included — the case needs it when it falls. */
    internal fun sunColour(theme: ClockTheme): Int = byNight(SUN, theme)

    private fun drawSun(
        canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, a: Float,
        atMs: Long = 0L, future: Boolean = false, lit: Float = 0f
    ) {
        // Past the year three thousand it is lightened, and covered by the
        // swarm as far as the swarm is built — see [FutureDial.sunShows].
        val shows = if (future) FutureDial.sunShows(atMs) else 1f
        val sr = r * SUN_SIZE * (if (future) FutureDial.sunSize(atMs) else 1f)
        val colour = if (future) FutureDial.sunColour(theme, atMs) else sunColour(theme)
        fill.color = if (future) FutureDial.haloColour(theme, atMs) else colour
        // With the six in one chord, a wider light: it is from there that
        // they are heard as one.
        if (lit > 0f) {
            fill.alpha = (34 * a * lit).toInt()
            canvas.drawCircle(cx, cy, sr * (1.75f + 1.5f * lit), fill)
            canvas.drawCircle(cx, cy, sr * (1.75f + 0.75f * lit), fill)
        }
        fill.alpha = (60 * a).toInt()
        canvas.drawCircle(cx, cy, sr * 1.75f, fill)
        fill.color = colour
        fill.alpha = (255 * a * shows).toInt()
        canvas.drawCircle(cx, cy, sr, fill)
    }

    private fun drawBody(canvas: Canvas, x: Float, y: Float, radius: Float, colour: Int, a: Float) {
        fill.color = colour
        fill.alpha = (255 * a).toInt()
        canvas.drawCircle(x, y, radius, fill)
    }

    /**
     * Saturn's ring, which is the only reason anybody can tell Saturn from
     * Jupiter at four pixels across.
     */
    private fun drawSaturnsRing(
        canvas: Canvas, x: Float, y: Float, r: Float,
        theme: ClockTheme, a: Float, zoom: Float
    ) {
        val rad = dotRadius(Orrery.Body.SATURN, r, zoom)
        oval.set(x - rad * 2.1f, y - rad * 0.55f, x + rad * 2.1f, y + rad * 0.55f)
        stroke.color = colourOf(Orrery.Body.SATURN, theme)
        stroke.alpha = (210 * a).toInt()
        stroke.strokeWidth = rad * 0.34f
        canvas.drawOval(oval, stroke)
    }

    /**
     * The Moon, and its phase, on its little ring around the Earth.
     *
     * Drawn as a half-lit disc facing away from the Sun rather than as a
     * dot, because the phase is the whole reason for winding the Earth in
     * the first place: the lit side always points at the middle of the
     * dial, so a full moon is the one on the far side of the Earth from the
     * Sun and it can be read without counting anything.
     */
    private fun drawMoon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        theme: ClockTheme,
        atMs: Long,
        moonLongitude: Double,
        detached: Boolean,
        a: Float,
        grabbed: Orrery.Body?,
        zoom: Float,
        future: Boolean,
        sweptMs: Long
    ) {
        val earth = positionOf(Orrery.Body.EARTH, cx, cy, r, atMs, moonLongitude, zoom, future)
        stroke.color = theme.minorTick
        stroke.alpha = ((if (detached) 40 else 70) * a).toInt()
        stroke.strokeWidth = r * 0.003f
        val moonRing = Orrery.MOON_RING * r * (1f + (zoom - 1f) * 0.75f)
        canvas.drawCircle(earth.x, earth.y, moonRing, stroke)

        val p = positionOf(Orrery.Body.MOON, cx, cy, r, atMs, moonLongitude, zoom, future)
        val rad = dotRadius(Orrery.Body.MOON, r, zoom)
        val pace = paceOf(Orrery.Body.MOON, sweptMs, rad, moonRing)
        // O'Neill's habitats, on the Moon's ring either side of it.
        if (future) FutureDial.drawLagrange(canvas, earth.x, earth.y, moonRing, rad, theme, moonLongitude, atMs, a * pace.clear)
        if (detached) {
            // Let go of the mechanism: an outline, so it is plainly not
            // being driven rather than plainly broken.
            stroke.color = colourOf(Orrery.Body.MOON, theme)
            stroke.alpha = (150 * a).toInt()
            stroke.strokeWidth = rad * 0.5f
            canvas.drawCircle(p.x, p.y, rad, stroke)
            return
        }
        if (pace.past != 0.0) {
            drawStreak(canvas, earth.x, earth.y, moonRing, moonLongitude, rad, pace, colourOf(Orrery.Body.MOON, theme), a)
            return
        }
        drawBody(canvas, p.x, p.y, rad, colourOf(Orrery.Body.MOON, theme), a)
        // The dark half, on the side away from the Sun — which is the side
        // away from the middle of the dial.
        val away = longitudeOf(cx, cy, p.x, p.y)
        val shade = pointOn(p.x, p.y, rad * 0.62f, away)
        fill.color = theme.face
        fill.alpha = (210 * a).toInt()
        canvas.drawCircle(shade.x, shade.y, rad * 0.86f, fill)
        if (grabbed == Orrery.Body.MOON) drawHeld(canvas, p.x, p.y, rad, theme, a)
    }

    /** A ring round whatever is under the finger. */
    private fun drawHeld(canvas: Canvas, x: Float, y: Float, radius: Float, theme: ClockTheme, a: Float) {
        stroke.color = theme.numeral
        stroke.alpha = (180 * a).toInt()
        stroke.strokeWidth = radius * 0.22f
        canvas.drawCircle(x, y, radius * 2.1f, stroke)
    }

    /**
     * The line through an alignment, from the Sun out past the furthest
     * body in it.
     *
     * Drawn down the middle of the run rather than through any one planet:
     * an alignment is a fact about all of them, and a line pinned to one
     * would swing about as that one wandered inside the group.
     */
    private fun drawAlignment(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        theme: ClockTheme,
        atMs: Long,
        bodies: List<Orrery.Body>,
        a: Float,
        zoom: Float
    ) {
        val first = Orrery.longitude(bodies.first(), atMs)
        val middle = Orrery.wrap(
            first + bodies.sumOf { Orrery.shortWay(first, Orrery.longitude(it, atMs)) } / bodies.size
        )
        val out = (bodies.maxOf { ringRadius(it, r, zoom) } * 1.06f).coerceAtMost(r * 0.98f)
        val end = pointOn(cx, cy, out, middle)
        stroke.color = theme.secondHand
        stroke.alpha = (120 * a).toInt()
        stroke.strokeWidth = r * 0.006f
        canvas.drawLine(cx, cy, end.x, end.y, stroke)
    }

    // --------------------------------------------------------- the readout

    /**
     * The line under the date: what is worth going outside for on the day
     * being shown, or what is standing in line, or nothing.
     *
     * Returns null when there is nothing to say, which is most days — a
     * readout that always says something is a readout nobody reads.
     */
    fun caption(
        resources: android.content.res.Resources,
        atMs: Long,
        zoneOffsetMs: Int,
        aligned: List<Orrery.Body>,
        comets: Boolean = false,
        latin: Boolean = false
    ): String? {
        // Rarer than anything else that can be said of a day: the six in
        // one chord, twenty times in six thousand years.
        KeplerVoices.chordOn(SkySong.dayOf(atMs))?.let { return chordName(resources, it, latin) }
        // Or the day a comet fell on Jupiter.
        Blow.on(CivilDays.dayOf(atMs, zoneOffsetMs))?.let { return resources.getString(it.nameKey) }
        // Before the sky events, because a comet at its closest is rarer
        // than anything on that list — which includes the full moon, and
        // a full moon would shut the comet up one time in four.
        if (comets) Comets.visiting(atMs)?.let {
            return resources.getString(
                R.string.comet_visit,
                resources.getString(Comets.nameKeyOf(it)),
                java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
                    .format(java.util.Date(Comets.nearestPerihelion(it, atMs)))
            )
        }
        val day = CivilDays.dayOf(atMs, zoneOffsetMs)
        SkyEvents.on(day).firstOrNull()?.let {
            return if (latin) latinNameOf(resources, it) else nameOf(resources, it)
        }
        if (aligned.size >= 3) {
            val names = aligned.joinToString(", ") {
                resources.getString(if (latin) latinNameOf(it) else nameKeyOf(it))
            }
            return resources.getString(
                if (latin) R.string.lat_aligned else R.string.orrery_aligned, names
            )
        }
        return null
    }

    /** What a chord of the six is called: by its note, or in Latin by its kind, as Kepler has them. */
    fun chordName(resources: android.content.res.Resources, chord: KeplerVoices.Chord, latin: Boolean = false): String {
        if (latin) return resources.getString(if (chord.minor) R.string.lat_chord_minor else R.string.lat_chord_major)
        val note = resources.getStringArray(R.array.chord_notes)[chord.note]
        return resources.getString(
            R.string.orrery_chord, resources.getString(if (chord.minor) R.string.chord_minor else R.string.chord_major, note)
        )
    }

    /** What one event is called. */
    fun nameOf(resources: android.content.res.Resources, event: SkyEvents.Event): String =
        when (event.kind) {
            SkyEvents.Kind.SOLAR_ECLIPSE -> resources.getString(
                when (event.grade) {
                    SkyEvents.Grade.TOTAL -> R.string.sky_solar_total
                    SkyEvents.Grade.ANNULAR -> R.string.sky_solar_annular
                    else -> R.string.sky_solar_partial
                }
            )
            SkyEvents.Kind.LUNAR_ECLIPSE -> resources.getString(
                when (event.grade) {
                    SkyEvents.Grade.TOTAL -> R.string.sky_lunar_total
                    else -> R.string.sky_lunar_partial
                }
            )
            SkyEvents.Kind.METEORS -> resources.getString(
                R.string.sky_meteors,
                resources.getString(showerName(event.shower))
            )
            SkyEvents.Kind.COMET -> resources.getString(R.string.sky_comet)
            SkyEvents.Kind.FULL_MOON -> resources.getString(R.string.sky_full_moon)
            SkyEvents.Kind.NEW_MOON -> resources.getString(R.string.sky_new_moon)
            SkyEvents.Kind.IMPACT -> resources.getString((event.blow ?: Blow.SHOEMAKER_LEVY).nameKey)
            SkyEvents.Kind.OPPOSITION -> resources.getString(
                R.string.sky_opposition,
                resources.getString(nameKeyOf(event.body ?: Orrery.Body.MARS))
            )
        }

    private fun showerName(shower: SkyEvents.Shower?): Int = when (shower) {
        SkyEvents.Shower.QUADRANTIDS -> R.string.shower_quadrantids
        SkyEvents.Shower.LYRIDS -> R.string.shower_lyrids
        SkyEvents.Shower.ETA_AQUARIIDS -> R.string.shower_eta_aquariids
        SkyEvents.Shower.ORIONIDS -> R.string.shower_orionids
        SkyEvents.Shower.LEONIDS -> R.string.shower_leonids
        SkyEvents.Shower.GEMINIDS -> R.string.shower_geminids
        SkyEvents.Shower.URSIDS -> R.string.shower_ursids
        else -> R.string.shower_perseids
    }

    /**
     * What a body is called, in Latin.
     *
     * The dial writes its Roman years in Roman, and a caption in English
     * under a date in Roman numerals is the same mistake the date itself
     * used to make: half of it in one voice and half in another. So the
     * whole caption goes with the script — the planets, the alignments,
     * the eclipses, all of them — and Latin needs no translating because
     * being Latin is the entire point of it.
     */
    private fun latinNameOf(body: Orrery.Body): Int = when (body) {
        Orrery.Body.MERCURY -> R.string.lat_mercury
        Orrery.Body.VENUS -> R.string.lat_venus
        Orrery.Body.EARTH -> R.string.lat_earth
        Orrery.Body.MARS -> R.string.lat_mars
        Orrery.Body.JUPITER -> R.string.lat_jupiter
        Orrery.Body.SATURN -> R.string.lat_saturn
        Orrery.Body.URANUS -> R.string.lat_uranus
        Orrery.Body.NEPTUNE -> R.string.lat_neptune
        Orrery.Body.MOON -> R.string.lat_moon
    }

    private fun latinShowerName(shower: SkyEvents.Shower?): Int = when (shower) {
        SkyEvents.Shower.QUADRANTIDS -> R.string.lat_quadrantids
        SkyEvents.Shower.LYRIDS -> R.string.lat_lyrids
        SkyEvents.Shower.ETA_AQUARIIDS -> R.string.lat_eta_aquariids
        SkyEvents.Shower.ORIONIDS -> R.string.lat_orionids
        SkyEvents.Shower.LEONIDS -> R.string.lat_leonids
        SkyEvents.Shower.GEMINIDS -> R.string.lat_geminids
        SkyEvents.Shower.URSIDS -> R.string.lat_ursids
        else -> R.string.lat_perseids
    }

    /** One event, said in Latin. */
    private fun latinNameOf(
        resources: android.content.res.Resources,
        event: SkyEvents.Event
    ): String = when (event.kind) {
        SkyEvents.Kind.SOLAR_ECLIPSE -> resources.getString(
            when (event.grade) {
                SkyEvents.Grade.TOTAL -> R.string.lat_solar_total
                SkyEvents.Grade.ANNULAR -> R.string.lat_solar_annular
                else -> R.string.lat_solar_partial
            }
        )
        SkyEvents.Kind.LUNAR_ECLIPSE -> resources.getString(
            when (event.grade) {
                SkyEvents.Grade.TOTAL -> R.string.lat_lunar_total
                else -> R.string.lat_lunar_partial
            }
        )
        SkyEvents.Kind.METEORS -> resources.getString(
            R.string.lat_meteors, resources.getString(latinShowerName(event.shower))
        )
        SkyEvents.Kind.COMET -> resources.getString(R.string.lat_comet)
        SkyEvents.Kind.FULL_MOON -> resources.getString(R.string.lat_full_moon)
        SkyEvents.Kind.NEW_MOON -> resources.getString(R.string.lat_new_moon)
        // All of them since the last date there is in Latin.
        SkyEvents.Kind.IMPACT -> nameOf(resources, event)
        SkyEvents.Kind.OPPOSITION -> resources.getString(
            R.string.lat_opposition,
            resources.getString(latinNameOf(event.body ?: Orrery.Body.MARS))
        )
    }

    /**
     * What a body was called in a given year — see [SkyAge].
     *
     * The names on this dial are the third or fourth set anybody has used.
     * Wound back far enough Neptune is not there to be named at all, and
     * the five that are there answer to Gu-utu and Dilbat rather than to
     * Mercury and Venus. Uranus and Neptune have no older names for the
     * plain reason that they had not been found yet — they keep the ones
     * they were given, which are the only ones they have ever had.
     */
    fun nameKeyOf(body: Orrery.Body, year: Int): Int = when (SkyAge.eraFor(year)) {
        SkyAge.Era.BABYLONIAN -> when (body) {
            Orrery.Body.MERCURY -> R.string.bab_mercury
            Orrery.Body.VENUS -> R.string.bab_venus
            Orrery.Body.EARTH -> R.string.bab_earth
            Orrery.Body.MARS -> R.string.bab_mars
            Orrery.Body.JUPITER -> R.string.bab_jupiter
            Orrery.Body.SATURN -> R.string.bab_saturn
            Orrery.Body.MOON -> R.string.bab_moon
            else -> nameKeyOf(body)
        }
        SkyAge.Era.GREEK -> when (body) {
            Orrery.Body.MERCURY -> R.string.grk_mercury
            Orrery.Body.VENUS -> R.string.grk_venus
            Orrery.Body.EARTH -> R.string.grk_earth
            Orrery.Body.MARS -> R.string.grk_mars
            Orrery.Body.JUPITER -> R.string.grk_jupiter
            Orrery.Body.SATURN -> R.string.grk_saturn
            Orrery.Body.MOON -> R.string.grk_moon
            else -> nameKeyOf(body)
        }
        SkyAge.Era.LATIN -> latinNameOf(body)
        SkyAge.Era.MODERN -> nameKeyOf(body)
    }

    /**
     * What a comet was called in a given year.
     *
     * All four are named for men who worked out that the thing in the sky
     * was the *same* thing that had been there before — which is what a
     * periodic comet's name commemorates, and which happened long after
     * anybody first saw them. Before that a comet had no name at all: it
     * was the comet, the one in the sky that year, and every language on
     * this dial has a word for that and nothing more. Halley's own returns
     * were watched and written down for two thousand years under no name
     * but that one.
     */
    fun cometNameKeyOf(comet: Comets.Comet, year: Int): Int {
        if (Comets.wasNamedIn(comet, year)) return Comets.nameKeyOf(comet)
        return when (SkyAge.eraFor(year)) {
            SkyAge.Era.BABYLONIAN -> R.string.bab_comet
            SkyAge.Era.GREEK -> R.string.grk_comet
            SkyAge.Era.LATIN -> R.string.lat_comet
            SkyAge.Era.MODERN -> R.string.sky_comet
        }
    }

    /**
     * Which comet a finger has landed on, if any.
     *
     * Answered from the same arithmetic that drew it, for the reason given
     * at the top of this file. A comet the dial has stopped believing in —
     * wound far enough out that a fixed period is no longer a position — is
     * not on the glass and is not there to be tapped either.
     */
    fun cometAt(
        x: Float,
        y: Float,
        cx: Float,
        cy: Float,
        r: Float,
        atMs: Long,
        zoom: Float = 1f
    ): Comets.Comet? {
        var best: Comets.Comet? = null
        var bestGap = Float.MAX_VALUE
        val reach = r * REACH_FLOOR
        for (comet in Comets.all) {
            if (Comets.trust(comet, atMs) <= 0.02f) continue
            val p = placeOf(comet, cx, cy, r, atMs, zoom) ?: continue
            val gap = hypot(x - p.x, y - p.y)
            if (gap >= reach || gap >= bestGap) continue
            best = comet
            bestGap = gap
        }
        return best
    }

    /** What a body is called now. */
    fun nameKeyOf(body: Orrery.Body): Int = when (body) {
        Orrery.Body.MERCURY -> R.string.body_mercury
        Orrery.Body.VENUS -> R.string.body_venus
        Orrery.Body.EARTH -> R.string.body_earth
        Orrery.Body.MARS -> R.string.body_mars
        Orrery.Body.JUPITER -> R.string.body_jupiter
        Orrery.Body.SATURN -> R.string.body_saturn
        Orrery.Body.URANUS -> R.string.body_uranus
        Orrery.Body.NEPTUNE -> R.string.body_neptune
        Orrery.Body.MOON -> R.string.body_moon
    }

    /** Draws the caption under the date, in the dial's own voice. */
    fun drawCaption(
        canvas: Canvas,
        cx: Float,
        baselineY: Float,
        r: Float,
        theme: ClockTheme,
        caption: String,
        alpha: Float,
        face: android.graphics.Typeface? = null
    ) {
        text.color = theme.numeral
        text.alpha = (170 * alpha.coerceIn(0f, 1f)).toInt()
        text.textSize = r * CAPTION_SIZE
        // In the voice of the century the sky is wound to. The date under
        // the dial has changed alphabet with the year for a long time and
        // the words beside it did not, which is half a display in one
        // script and half in another — the same thing the months on the
        // ring were doing.
        text.typeface = face
        canvas.drawText(caption, cx, baselineY, text)
        text.typeface = null
    }

    /** How wide a caption is, set as [drawCaption] sets it when it has no face of its own. */
    fun captionWidth(caption: String, r: Float): Float {
        text.textSize = r * CAPTION_SIZE
        return text.measureText(caption)
    }

    /** How tall what is said under the date is set, in radii of the dial. */
    const val CAPTION_SIZE = 0.062f
}
