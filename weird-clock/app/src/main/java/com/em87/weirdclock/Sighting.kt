package com.em87.weirdclock

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The nocturnal in the hand: which part of the sky it is held up to, and
 * whether the pole star is in its hole.
 *
 * "Habría que animar el noctulabio de alguna manera, ¿a lo skymaps es mucho
 * fliparse? Que tuvieras que buscar tú la estrella como con el reloj solar
 * el norte. Un modo así interactivo como el reloj solar, y en horizontal
 * desactivado."
 *
 * It is how one is used. On a table a nocturnal is no good: it is held up
 * at arm's length, moved about until the pole star is seen through the hole
 * in its middle, and only then is its arm laid along the Pointers and the
 * hour read off the ring. So with the dial in the hand — the compass of its
 * settings — the window of the instrument is one: the stars in it are those
 * the phone is held up to, wherever that is, with the ground under them, and
 * most of it ground with the phone held to be read. The ring hangs by its own weight, upright
 * however the phone is turned, and so does the arm, loose. The hole stays
 * where it is, in the middle, and a ring of its own size goes with the
 * pole; an arrow at the edge of the window says which way that is while it
 * is out of it. One brought onto the other is the star found: the sky takes
 * hold, the phone ticks, and the arm swings up to the Pointers.
 *
 * "Y si el seguimiento a lo skymaps se activaba con hold it in your hands,
 * pues no me funciona": it did nothing until the back of the phone was held
 * well over the horizon, and nothing said so. It is in the hand as soon as it
 * is tilted to be looked at, and the arrow says which way to go.
 *
 * Put down it is what it was, the instrument set and standing, telling the
 * hour to whoever is not going to stand up for it: the sky swings back to
 * the pole, and the arm with it. That is laid on a table, or leaning on
 * something: a hand never keeps quite still, and a thing on a stand does.
 *
 * Directions here are in the world's own axes, east, north and up.
 */
internal class Sighting {

    /**
     * What there is to draw: which way is right on the glass, up it and
     * away through it, one after another; how far round the ring hangs, and
     * where the arm points, clockwise from up the glass; how much of a
     * window it is, from nought, standing, to one; and how much the star
     * has been taken hold of.
     */
    class Shown(val axes: DoubleArray, val ring: Double, val arm: Double, val live: Float, val held: Float)

    /** Whether it is in a hand; how it was leaning when it last moved, as which way up is on it; and for how long it has not. */
    private var raised = false
    private val leaning = DoubleArray(3)
    private var stillS = 0.0

    /** Whether the star is in the hole. */
    var found = false
        private set

    private var live = 0.0
    private var held = 0.0
    private var ring = 0.0
    private var ringTurns = 0.0

    /** The arm, from the ring's own up, and how fast it is swinging. */
    private var arm = 0.0
    private var armSwings = 0.0
    private var arrived = true
    private var steppedAt = 0L

    /** Told when the star is found, and when the arm has got to where it is read. */
    var onFound: () -> Unit = {}
    var onRead: () -> Unit = {}

    /** Whether there is anything still moving in it. */
    var moving = false
        private set

    /** Standing, at once. */
    fun putDown() {
        raised = false
        found = false
        live = 0.0
        held = 0.0
        moving = false
        steppedAt = 0L
        stillS = 0.0
    }

    /**
     * Carried on to [nanos] with the phone held as [phone] says — its
     * rotation matrix, as [SundialView.phoneOrientation] has it, or null
     * for a phone that does not say — at [latitudeDeg], where the arm of a
     * nocturnal standing points [armStands] clockwise from up. Null while
     * it stands, and is drawn as it is.
     */
    fun step(phone: FloatArray?, latitudeDeg: Double, armStands: Double, nanos: Long): Shown? {
        val seconds = if (steppedAt == 0L) 0.0 else ((nanos - steppedAt) / 1e9).coerceIn(0.0, MOST_STEP_S)
        steppedAt = nanos
        raised = phone != null && inHand(phone, seconds)
        if (!raised && live == 0.0) {
            putDown()
            steppedAt = nanos
            arm = armStands
            armSwings = 0.0
            ring = 0.0
            ringTurns = 0.0
            return null
        }
        live = towards(live, if (raised) 1.0 else 0.0, seconds / LIFTS_S)

        val standing = Steady.fromMatrix(standing(latitudeDeg))
        val pole = pole(latitudeDeg)
        var through = standing
        if (phone != null) {
            val ahead = doubleArrayOf(-phone[2].toDouble(), -phone[5].toDouble(), -phone[8].toDouble())
            val off = Math.toDegrees(acos(dot(ahead, pole).coerceIn(-1.0, 1.0)))
            val was = found
            found = raised && if (found) off < LOST_DEG else off < FOUND_DEG && live > 0.5
            if (found && !was) {
                arrived = false
                onFound()
            }
            held = towards(held, if (found) 1.0 else 0.0, seconds / HOLDS_S)
            val q = Steady.fromMatrix(phone)
            val taken = if (held > 0.0) Steady.slerp(q, Steady.times(Steady.between(ahead, pole), q), smooth(held)) else q
            through = Steady.slerp(standing, taken, smooth(live))
        } else {
            found = false
            held = 0.0
        }
        val m = Steady.toMatrix(through)
        val axes = doubleArrayOf(
            m[0].toDouble(), m[3].toDouble(), m[6].toDouble(),
            m[1].toDouble(), m[4].toDouble(), m[7].toDouble(),
            -m[2].toDouble(), -m[5].toDouble(), -m[8].toDouble()
        )
        // The ring hangs from the hand: upright, wherever up is on the
        // glass — which straight overhead, or underfoot, is nowhere, and
        // there it stays as it hung.
        if (hypot(axes[2], axes[5]) > HANGS) {
            val up = atan2(axes[2], axes[5])
            val gap = wrap(ring - up)
            val b = ringTurns + RING_STIFF * gap
            val left = exp(-RING_STIFF * seconds)
            ring = up + (gap + b * seconds) * left
            ringTurns = (ringTurns - RING_STIFF * b * seconds) * left
        }
        // The arm falls, or is laid along the Pointers, with a swing: a
        // little past and back, as a thing on a rivet does.
        val wanted = if (found || !raised) armStands else Math.PI
        var rest = seconds
        while (rest > 0.0) {
            val h = minOf(rest, 0.004)
            armSwings += (-ARM_SPRING * wrap(arm - wanted) - ARM_DRAG * armSwings) * h
            arm += armSwings * h
            rest -= h
        }
        if (found && !arrived && abs(wrap(arm - armStands)) < READ && abs(armSwings) < 0.5) {
            arrived = true
            onRead()
        }
        moving = (live != 0.0 && live != 1.0) || (held != 0.0 && held != 1.0) ||
            abs(armSwings) > 0.01 || abs(wrap(arm - wanted)) > 0.002 || abs(ringTurns) > 0.01
        return Shown(axes, ring, ring + arm, smooth(live).toFloat(), smooth(held).toFloat())
    }

    /**
     * Whether [phone] is in somebody's hand, [seconds] after it was last
     * asked: tilted up off its back, and not as still as only a table or a
     * stand keeps it — unless it is up at the sky, where nothing leans and
     * somebody is holding his breath. How it leans is asked, and not which
     * way it faces: the compass wanders by itself.
     */
    private fun inHand(phone: FloatArray, seconds: Double): Boolean {
        val up = doubleArrayOf(phone[6].toDouble(), phone[7].toDouble(), phone[8].toDouble())
        val lifted = Math.toDegrees(asin((-up[2]).coerceIn(-1.0, 1.0)))
        // From the first look at it, how it lies is how it lay.
        if (seconds == 0.0 && !raised) up.copyInto(leaning)
        val moved = Math.toDegrees(acos(dot(up, leaning).coerceIn(-1.0, 1.0)))
        val stirred = moved > (if (raised) TREMBLES_DEG else TAKEN_UP_DEG)
        stillS = if (stirred) 0.0 else stillS + seconds
        if (stirred) up.copyInto(leaning)
        return when {
            lifted > AT_THE_SKY_DEG -> true
            raised -> lifted > LAID_DEG && stillS < STILL_S
            else -> lifted > TILTED_DEG && stirred
        }
    }

    companion object {

        /** How far off flat on its back the phone has to be tilted to be in a hand, as how high its back is held, and how flat to be laid down; and from how high it is held up to the sky. */
        const val TILTED_DEG = -60.0
        const val LAID_DEG = -70.0
        const val AT_THE_SKY_DEG = 8.0

        /** How little a hand moves at the least in so many seconds; and how much a phone that has been standing has to be moved to have been taken up. */
        const val TREMBLES_DEG = 0.5
        const val STILL_S = 6.0
        const val TAKEN_UP_DEG = 1.5

        /** How near the middle the pole has to come to be in the hole, which is two degrees across, and how far to be out of it again. */
        const val FOUND_DEG = 3.0
        const val LOST_DEG = 5.5

        /** How long the sky takes to go from the pole to where the phone is held, and to be taken hold of. */
        private const val LIFTS_S = 0.7
        private const val HOLDS_S = 0.3

        /** How stiffly the ring hangs, and the arm's spring and what slows it. */
        private const val RING_STIFF = 12.0
        private const val ARM_SPRING = 60.0
        private const val ARM_DRAG = 8.0

        /** How near the Pointers the arm can be read. */
        private const val READ = 0.02

        /** How much of up has to be along the glass for there to be an up on it. */
        private const val HANGS = 0.2

        private const val MOST_STEP_S = 0.1

        /** Which way the pole that is up is, from [latitudeDeg]. */
        fun pole(latitudeDeg: Double): DoubleArray {
            val phi = Math.toRadians(latitudeDeg)
            val up = if (latitudeDeg >= 0.0) 1.0 else -1.0
            return doubleArrayOf(0.0, up * cos(phi), up * sin(phi))
        }

        /** A phone held facing that pole, upright: as the nocturnal stands — the matrix a sensor would give. */
        fun standing(latitudeDeg: Double): FloatArray {
            val phi = Math.toRadians(latitudeDeg)
            val s = if (latitudeDeg >= 0.0) 1.0 else -1.0
            // Columns: right, up the glass, and out of it towards the eye.
            return floatArrayOf(
                s.toFloat(), 0f, 0f,
                0f, (-sin(phi)).toFloat(), (-s * cos(phi)).toFloat(),
                0f, cos(phi).toFloat(), (-s * sin(phi)).toFloat()
            )
        }

        /**
         * What a phone's sensor says of it with its back to the azimuth
         * [azDeg] and the altitude [altDeg], its top up: for the help to hold
         * one — see [GestureHelp].
         */
        fun heldTo(azDeg: Double, altDeg: Double): FloatArray {
            val az = Math.toRadians(azDeg)
            val alt = Math.toRadians(altDeg)
            return floatArrayOf(
                cos(az).toFloat(), (-sin(az) * sin(alt)).toFloat(), (-sin(az) * cos(alt)).toFloat(),
                (-sin(az)).toFloat(), (-cos(az) * sin(alt)).toFloat(), (-cos(az) * cos(alt)).toFloat(),
                0f, cos(alt).toFloat(), (-sin(alt)).toFloat()
            )
        }

        /** And of one lying on its back, its top to [bearing] degrees from the north. */
        fun lying(bearing: Double): FloatArray = heldTo(bearing, -90.0)

        /** The same as [Shown.axes] are. */
        fun standingAxes(latitudeDeg: Double): DoubleArray {
            val phi = Math.toRadians(latitudeDeg)
            val s = if (latitudeDeg >= 0.0) 1.0 else -1.0
            return doubleArrayOf(s, 0.0, 0.0, 0.0, -sin(phi), cos(phi), 0.0, s * cos(phi), s * sin(phi))
        }

        private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

        private fun towards(from: Double, to: Double, by: Double): Double =
            if (from < to) minOf(to, from + by) else maxOf(to, from - by)

        private fun smooth(t: Double): Double = t * t * (3.0 - 2.0 * t)

        /** An angle brought between half a turn back and half a turn on. */
        private fun wrap(a: Double): Double = a - 2.0 * Math.PI * Math.rint(a / (2.0 * Math.PI))
    }
}
