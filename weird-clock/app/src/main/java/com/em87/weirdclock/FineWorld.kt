package com.em87.weirdclock

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * The world as fine as the glass it is on, for as long as it stands still.
 *
 * "Nitidez: con mapas del doble de tamaño se vería mejor." The ball is
 * painted afresh every few degrees of its turn — see [BallTurn] for what
 * is done between — with a finger on it that does not wait, and what there
 * is time for in a frame is a world half as fine each way as the screen of
 * a phone. Nobody can see that of a
 * thing that is moving; and nearly always it is not. So once it has stood
 * for a moment it is painted again, somewhere else, off maps twice the size
 * and a point of it to a point of the glass, and comes into focus; and one
 * that is taken hold of again is, there and then, the one that keeps up
 * with the finger.
 *
 * Its ground by day with the sun on its mountains, and the lights on it by
 * night: what has an edge. The
 * clouds are as they were, for there is no more in their picture than is
 * seen already; and so is the ground by night, which three times as bright
 * as it is could not be told from a finer one.
 */
class FineWorld(private val resources: Resources) {

    /** What a painting is of: everything that, if it changes, makes it a picture of something else. */
    class Of(
        val view: Hemisphere.View,
        val turn: Double,
        val hereLat: Double,
        val month: Int,
        val photo: SatellitePhoto.Ground?,
        val lights: NightLightStore.Sky?,
        /** How far the one photograph has given way to the next — see [PhotoDays]. */
        val step: Long = 0L,
        /** How high the ground stands, and the way to the sun that is on it — see [GroundLight] — or null for as flat as the map. */
        val hills: ByteArray? = null,
        val sun: DoubleArray? = null
    ) {
        fun same(other: Of?): Boolean = nearly(other) && turn == other?.turn && step == other.step &&
            hills === other.hills && sun.contentEquals(other.sun)

        /**
         * Whether it is the same but for a little of the ball's turn, which
         * can be made up for — see [BallTurn] — or a step of the day going
         * round it, or where the sun is, which only its mountains know.
         */
        fun nearly(other: Of?): Boolean = other != null && view == other.view && hereLat == other.hereLat &&
            month == other.month && photo === other.photo && lights === other.lights &&
            kotlin.math.abs(Hemisphere.wrap(turn - other.turn)) <= BallTurn.MOST_DEG
    }

    /** The pictures a world is drawn from, [SIZE] points across each: see [HemisphereView]'s own, which these are for. */
    class Discs(
        val of: Of, val day: Bitmap, val lamps: Bitmap, val land: Bitmap?, val lights: Bitmap?, val relief: Bitmap?
    ) {
        fun recycle() {
            for (one in listOfNotNull(day, lamps, land, lights, relief)) one.recycle()
        }
    }

    /** The maps, twice the size of the ones the turning world is painted from: read when they are first wanted and let go with the view. */
    private var dayMap: IntArray? = null
    private var dayMonth = 0
    private var lampMap: IntArray? = null

    /** How high the ground is at each point of the last disc there was, written over for the next. */
    private var metresHeld: ShortArray? = null

    /** Where each point of the disc is on the earth, which on the ball does not change with its turn. */
    private var projection: DiscProjection? = null

    /**
     * [of], painted; blocking, and not for the thread that draws. The
     * ground by day off this month's map, or off [laid] where the day's
     * photograph is laid over it, which is no finer than it was but is read
     * between its points; and the lamps by night off a map of their own. Or
     * null, if [wanted] says on the way that it is not any more.
     */
    fun paint(of: Of, laid: IntArray?, wanted: () -> Boolean): Discs? {
        val ground = laid ?: day(of.month)
        val groundWidth = if (laid != null) MAP_WIDTH / 2 else MAP_WIDTH
        val groundHeight = groundWidth / 2
        val lampsOnMap = lampMap ?: read(R.drawable.earth_lamps).also { lampMap = it }
        val disc = projection?.takeIf { it.view == of.view && it.hereLat == of.hereLat }
            ?: DiscProjection(of.view, SIZE, of.hereLat).also { projection = it }
        val sky = of.lights
        val steadyLights = sky?.clean
        val hills = of.hills?.takeIf { laid == null && of.sun != null }
        val made = Discs(
            of, picture(), picture(),
            if (laid == null) Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ALPHA_8) else null,
            if (sky != null) picture() else null,
            if (hills != null) picture() else null
        )
        val metres = if (hills != null) metresHeld ?: ShortArray(SIZE * SIZE).also { metresHeld = it } else null
        val day = IntArray(SIZE * ROWS)
        val lamps = IntArray(SIZE * ROWS)
        val lights = if (sky != null) IntArray(SIZE * ROWS) else null
        val land = if (laid == null) ByteArray(SIZE * SIZE) else null
        for (top in 0 until SIZE step ROWS) {
            if (!wanted()) {
                made.recycle()
                return null
            }
            Strips.over(SIZE * ROWS) { from, until ->
                for (to in from until until) {
                    val at = top * SIZE + to
                    if (!disc.onWorld(at)) {
                        day[to] = 0
                        lamps[to] = 0
                        lights?.set(to, 0)
                        continue
                    }
                    val u = disc.u(at, of.turn)
                    val v = disc.v[at].toDouble()
                    val here = Hemisphere.between(ground, groundWidth, groundHeight, u, v)
                    day[to] = here
                    if (land != null && !SeaGlint.water(here)) land[at] = -1
                    if (metres != null && hills != null) metres[at] = EarthHeights.over(hills, u, v).toInt().toShort()
                    lamps[to] = Hemisphere.between(lampsOnMap, MAP_WIDTH, MAP_WIDTH / 2, u, v)
                    if (lights != null && sky != null) {
                        val steady = steadyLights?.at(u, v) ?: 0
                        lights[to] = NightLights.pixel(
                            sky.mode, steady, sky.rawAt(u, v, steady), disc.rho[at].toDouble(), sky.residueFloor, rawFloor = sky.rawFloor
                        )
                    }
                }
            }
            made.day.setPixels(day, 0, SIZE, 0, top, SIZE, ROWS)
            made.lamps.setPixels(lamps, 0, SIZE, 0, top, SIZE, ROWS)
            if (lights != null) made.lights?.setPixels(lights, 0, SIZE, 0, top, SIZE, ROWS)
        }
        if (land != null) made.land?.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(land))
        // The sun on the mountains when they are all there, for a slope is
        // told by the points round it.
        if (metres != null && of.sun != null) for (top in 0 until SIZE step ROWS) {
            if (!wanted()) {
                made.recycle()
                return null
            }
            made.day.getPixels(day, 0, SIZE, 0, top, SIZE, ROWS)
            GroundLight.paint(disc, metres, day, of.sun, lamps, 1, top, ROWS)
            made.relief?.setPixels(lamps, 0, SIZE, 0, top, SIZE, ROWS)
        }
        // Handed to whoever draws it now, and not at the frame it is first in.
        for (one in listOfNotNull(made.day, made.lamps, made.lights, made.relief)) one.prepareToDraw()
        return made
    }

    private fun picture(): Bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)

    private fun day(month: Int): IntArray {
        dayMap?.let { if (dayMonth == month) return it }
        // The one that is going first, so that there are never two.
        dayMap = null
        return read(MAPS[month - 1]).also {
            dayMap = it
            dayMonth = month
        }
    }

    private fun read(map: Int): IntArray {
        val bitmap = BitmapFactory.decodeResource(resources, map, BitmapFactory.Options().apply { inScaled = false })
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        bitmap.recycle()
        return pixels
    }

    companion object {

        /** How many points across a fine world is: a phone's width, near enough, and more on none than it is worth the memory for. */
        const val SIZE = 1024

        /** How much memory a phone gives an app for there to be room for one: it is some forty-five megabytes. */
        const val ROOM_MB = 192

        /** How wide the maps are. */
        const val MAP_WIDTH = 2048

        /** The Blue Marble by months, January first: what [HemisphereView]'s own are half of. */
        internal val MAPS = intArrayOf(
            R.drawable.earth_fine_01, R.drawable.earth_fine_02, R.drawable.earth_fine_03,
            R.drawable.earth_fine_04, R.drawable.earth_fine_05, R.drawable.earth_fine_06,
            R.drawable.earth_fine_07, R.drawable.earth_fine_08, R.drawable.earth_fine_09,
            R.drawable.earth_fine_10, R.drawable.earth_fine_11, R.drawable.earth_fine_12
        )

        /** How much of it is painted at a go: enough for the processors to share out and little to hold. */
        private const val ROWS = 64

        /** A thread of its own for painting it on: it is no hurry, and the weather is not to wait for it. */
        val ELSEWHERE: java.util.concurrent.Executor by lazy {
            java.util.concurrent.Executors.newSingleThreadExecutor { work ->
                Thread(work, "world-fine").apply { isDaemon = true }
            }
        }
    }
}
