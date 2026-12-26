package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar
import java.util.TimeZone

/**
 * Cloud by night: "De noche siguen sin dibujarse nubes. Para velo lunar
 * debiera no?"
 *
 * The hour's infrared sees cloud as well by night as by day, and the globe
 * drew it on the daylit side only. Now the night has it too: putting out
 * the cities under it, and its tops lit by the moon — four times as
 * strongly as the ground the moon's veil lies on, which is what the
 * satellite's picture of the full moon of 26 October says of thick cloud
 * against clear sea; see [Moonlight.CLOUD_ALBEDO]. And nothing else of the
 * ground under it changed: by the new moon a cloud is as dark as the dark
 * under it — see [NightGround].
 *
 * Two in the morning UTC, so the night faces the glass: the Atlantic,
 * Europe and Africa. A block of the thickest cloud over the Atlantic and
 * one over western Europe, and the same globe without them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CloudsByNightTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val outDir = File("build/screenshots").apply { mkdirs() }

    private fun utc(year: Int, month: Int, day: Int, hour: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day, hour, 0, 0)
        }.timeInMillis

    private class Box(val south: Double, val north: Double, val west: Double, val east: Double) {
        fun has(latitude: Double, longitude: Double) = latitude in south..north && longitude in west..east
    }

    private val atlantic = Box(5.0, 30.0, -45.0, -20.0)
    private val europe = Box(43.0, 54.0, -4.0, 12.0)

    /** The thickest cloud there is over the two boxes, and none anywhere else. */
    private fun field(): SatelliteClouds.Field {
        val w = 720
        val h = 360
        val cover = ByteArray(w * h) { i ->
            val latitude = 90.0 - (i / w + 0.5) * 180.0 / h
            val longitude = -180.0 + (i % w + 0.5) * 360.0 / w
            if (atlantic.has(latitude, longitude) || europe.has(latitude, longitude)) SatelliteClouds.THICKEST.toByte() else 0
        }
        return SatelliteClouds.Field(w, h, cover)
    }

    private fun globe(at: Long, clouds: SatelliteClouds.Field?): HemisphereView = HemisphereView(context).apply {
        theme = ClockThemes.MIDNIGHT
        view = Hemisphere.View.GLOBE
        atMs = at
        hourRing = false
        showSun = false
        showMoon = false
        moonlight = true
        this.clouds = clouds
        measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY)
        )
        layout(0, 0, 1000, 1000)
    }

    private fun shoot(v: View, name: String): Bitmap {
        val bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    private fun light(p: Int) = Color.red(p) + Color.green(p) + Color.blue(p)

    /** The pixels of a box on the glass that are in the solar night, well past the dusk. */
    private fun inside(box: Box, at: Long, size: Int): List<Pair<Int, Int>> {
        val r = size * Hemisphere.worldRadius(1f, false, false)
        val sun = Hemisphere.subsolar(at)
        val out = ArrayList<Pair<Int, Int>>()
        for (y in 0 until size step 2) for (x in 0 until size step 2) {
            val place = Hemisphere.unproject(
                Hemisphere.View.GLOBE, (x + 0.5 - size / 2.0) / r, (y + 0.5 - size / 2.0) / r, 0.0
            ) ?: continue
            // The globe is turned so that the sun is over the meridian it
            // is drawn from; unproject answers in longitude from the sun.
            val longitude = Hemisphere.wrap(place[1] + sun[1])
            if (!box.has(place[0], longitude)) continue
            if (Hemisphere.cosZenith(place[0], place[1], sun[0]) > -0.2) continue
            out += x to y
        }
        return out
    }

    /**
     * The full moon of 26 October over the Atlantic: the cloud there is
     * brighter than the moonlit sea beside it would be without it, and
     * cool, as the veil is; and none of it is drawn by the new moon of
     * the 12th, when there is nothing to light it.
     */
    @Test
    fun `by the full moon the cloud's tops are lit, by the new moon they are not`() {
        val full = utc(2026, 10, 26, 2)
        val new = utc(2026, 10, 12, 2)
        val clouded = field()
        val fullOn = shoot(globe(full, clouded), "clouds-by-night-full-moon")
        val fullOff = shoot(globe(full, null), "clouds-by-night-full-moon-none")
        val newOn = shoot(globe(new, clouded), "clouds-by-night-new-moon")
        val newOff = shoot(globe(new, null), "clouds-by-night-new-moon-none")
        val sea = inside(atlantic, full, 1000)
        assertTrue("the Atlantic is not in the night on the glass: ${sea.size}", sea.size > 500)
        val litOn = sea.map { (x, y) -> light(fullOn.getPixel(x, y)) }.average()
        val litOff = sea.map { (x, y) -> light(fullOff.getPixel(x, y)) }.average()
        val cool = sea.count { (x, y) -> fullOn.getPixel(x, y).let { Color.blue(it) > Color.red(it) } }
        val darkSea = inside(atlantic, new, 1000)
        val newCloud = darkSea.map { (x, y) -> light(newOn.getPixel(x, y)) }.average()
        val newBare = darkSea.map { (x, y) -> light(newOff.getPixel(x, y)) }.average()
        println("MEASURE the Atlantic by night, %d pixels: full moon %.0f with cloud, %.0f without, %d of them cool; new moon %.0f with cloud, %.0f without".format(
            sea.size, litOn, litOff, cool, newCloud, newBare
        ))
        assertTrue("the full moon does not light the cloud: $litOn against $litOff", litOn > litOff + 60)
        assertTrue("moonlit cloud is not the moon's colour", cool > sea.size * 9 / 10)
        assertTrue("cloud seen with no moon: $newCloud against $newBare", Math.abs(newCloud - newBare) < 0.5)
        // And the moon's light on cloud is on the cloud: the clear night
        // east of the box, sea and the coast of Africa, is the same with
        // the cloud as without it.
        val clear = inside(Box(5.0, 30.0, -17.0, -8.0), full, 1000)
        val apart = clear.count { (x, y) ->
            val a = fullOn.getPixel(x, y)
            val b = fullOff.getPixel(x, y)
            maxOf(Math.abs(Color.red(a) - Color.red(b)), Math.abs(Color.green(a) - Color.green(b)), Math.abs(Color.blue(a) - Color.blue(b))) > 1
        }
        assertTrue("too little clear night to look at: ${clear.size}", clear.size > 300)
        assertEquals("clear night lit as though it were cloud", 0, apart)
        // How much brighter than the moonlit sea the moonlit cloud is, over
        // what the same sea is by the new moon: the satellite's picture of
        // the full moon of 26 October says four times, for the thickest
        // cloud there is — 167 over 54 — which on the glass, where the
        // thickest is drawn as solid as the place of the disc lets it be,
        // is one and three times that share. Pixel by pixel.
        val r = 1000 * Hemisphere.worldRadius(1f, false, false)
        val off = sea.mapNotNull { (x, y) ->
            val ground = light(newOff.getPixel(x, y))
            val clear = light(fullOff.getPixel(x, y)) - ground
            if (clear < 20) return@mapNotNull null
            val rho = Math.hypot(x + 0.5 - 500.0, y + 0.5 - 500.0) / r
            val cloud = (SatelliteClouds.shade(SatelliteClouds.THICKEST, rho) ushr 24) / 255.0
            (light(fullOn.getPixel(x, y)) - ground).toDouble() / clear - (1.0 + 3.0 * cloud)
        }
        println("MEASURE the moonlit cloud against four times the moonlit sea, %d pixels: %.3f apart on average".format(off.size, off.average()))
        assertTrue("too few moonlit pixels to weigh: ${off.size}", off.size > 500)
        assertTrue("the moonlit cloud is not four times the sea: ${off.average()}", Math.abs(off.average()) < 0.1)
    }

    /**
     * The moon on a cloud's top, laid over its veil on the ground: a veil
     * of a and a layer of b over it make a + b(1 − a), which for every
     * moon and every height of it is [Moonlight.CLOUD_ALBEDO] times the
     * veil, to the grey the two are stored to.
     */
    @Test
    fun `the moon on the thickest cloud is four times its veil`() {
        var worst = 0.0
        var tried = 0
        for (l in 0..20) for (z in -4..20) {
            val lit = l / 20.0
            val cosZ = z / 20.0
            val a = (Moonlight.pixel(lit, cosZ) ushr 24) / 255.0
            val b = (Moonlight.topPixel(lit, cosZ) ushr 24) / 255.0
            val wanted = minOf(1.0, Moonlight.CLOUD_ALBEDO * Moonlight.alpha(Moonlight.phase(lit) * Moonlight.up(cosZ)))
            worst = maxOf(worst, Math.abs(a + b * (1 - a) - wanted))
            tried++
        }
        println("MEASURE the moon on cloud against four times its veil, $tried moons and heights: %.4f apart at worst".format(worst))
        assertTrue("the moon on cloud is not four times its veil: %.4f".format(worst), worst <= 2.5 / 255)
    }

    /**
     * How much of a city's light the thickest cloud leaves: 1 − 0.9 of
     * the cloud's own strength on the glass, which is
     * [SatelliteClouds.THICKEST] thinned towards the world's edge — see
     * [SatelliteClouds.shade] — measured on the glass pixel by pixel, for
     * the night map's own lights and for last night's alike, as what each
     * adds to the bare ground with the cloud against without it. A light
     * that is not under the cloud — Madrid's — is left as it is.
     */
    @Test
    fun `the thickest cloud leaves a tenth of a light and the cloud's thinness`() {
        val new = utc(2026, 10, 12, 2)
        val w = 720
        val h = 360
        val dots = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val latitude = 90.0 - (y + 0.5) * 180.0 / h
            val longitude = -180.0 + (x + 0.5) * 360.0 / w
            for ((la, lo) in listOf(48.85 to 2.35, 40.4 to -3.7)) {
                if (Math.hypot(latitude - la, (longitude - lo) * Math.cos(Math.toRadians(la))) < 1.2) dots[y * w + x] = 255.toByte()
            }
        }
        val layer = NightLightStore.Layer(w, h, dots, NightLights.dayFor(new - DailyImageStore.DAY_MS), 1)
        val sky = NightLightStore.Sky(NightLights.Mode.CLEAN, layer, null, NightLights.RESIDUE_FLOOR_LEAST)
        fun draw(clouds: SatelliteClouds.Field?, map: Boolean, live: Boolean): Bitmap = globe(new, clouds).apply {
            mapLights = map
            if (live) lights = sky
        }.let { v -> Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) } }
        val ground = draw(null, map = false, live = false)
        val mapOff = draw(null, map = true, live = false)
        val mapOn = draw(field(), map = true, live = false)
        val liveOff = draw(null, map = false, live = true)
        val liveOn = draw(field(), map = false, live = true)
        val r = 1000 * Hemisphere.worldRadius(1f, false, false)
        // Well inside the cloud over Europe, where it is all the thickest.
        val deep = inside(Box(44.5, 52.5, -2.0, 10.0), new, 1000)
        fun kept(x: Int, y: Int): Double {
            val rho = Math.hypot(x + 0.5 - 500.0, y + 0.5 - 500.0) / r
            // Nine parts in ten of a light gone under the thickest cloud,
            // as thick as the cloud is drawn there.
            return 1.0 - 0.9 * ((SatelliteClouds.shade(SatelliteClouds.THICKEST, rho) ushr 24) / 255.0)
        }
        fun ratios(off: Bitmap, on: Bitmap): List<Double> = deep.mapNotNull { (x, y) ->
            val g = light(ground.getPixel(x, y))
            val was = light(off.getPixel(x, y)) - g
            if (was < 90) null else (light(on.getPixel(x, y)) - g).toDouble() / was - kept(x, y)
        }
        val map = ratios(mapOff, mapOn)
        val live = ratios(liveOff, liveOn)
        val madrid = inside(Box(39.4, 41.4, -5.0, -2.4), new, 1000)
        val madridApart = madrid.count { (x, y) -> Math.abs(light(liveOn.getPixel(x, y)) - light(liveOff.getPixel(x, y))) > 3 }
        val madridLit = madrid.count { (x, y) -> light(liveOff.getPixel(x, y)) > light(ground.getPixel(x, y)) + 90 }
        println("MEASURE what the thickest cloud leaves of a light, against what it should: the map's, %d pixels, %.3f apart on average; last night's, %d pixels, %.3f; Madrid's, %d lit pixels, %d changed".format(
            map.size, map.average(), live.size, live.average(), madridLit, madridApart
        ))
        assertTrue("too few of the map's lights under the cloud: ${map.size}", map.size > 40)
        assertTrue("too few of last night's lights under the cloud: ${live.size}", live.size > 40)
        assertTrue("the cloud leaves the wrong share of the map's lights: ${map.average()}", Math.abs(map.average()) < 0.03)
        assertTrue("the cloud leaves the wrong share of last night's lights: ${live.average()}", Math.abs(live.average()) < 0.03)
        assertTrue("Madrid's lights are not lit: $madridLit", madridLit > 20)
        assertEquals("a light not under the cloud changed", 0, madridApart)
        // And the map's lights are the map's with last night's beside them:
        // away from the two towns, the globe with both is the globe with
        // the map's alone.
        val both = draw(null, map = true, live = true)
        val wide = inside(Box(36.0, 60.0, -10.0, 20.0), new, 1000)
        val clearOfTowns = wide.filter { (x, y) -> light(liveOff.getPixel(x, y)) <= light(ground.getPixel(x, y)) + 1 }
        val lost = clearOfTowns.count { (x, y) -> Math.abs(light(both.getPixel(x, y)) - light(mapOff.getPixel(x, y))) > 3 }
        println("MEASURE the map's lights with last night's beside them, %d pixels away from the towns: %d changed".format(clearOfTowns.size, lost))
        assertTrue("too little of Europe away from the towns: ${clearOfTowns.size}", clearOfTowns.size > 1000)
        assertEquals("the map's lights changed by last night's", 0, lost)
    }

    /**
     * The real hour: the frame of five o'clock on 24 November, which was
     * a full moon, on the globe at that hour — the Americas and the
     * Atlantic in the night, their cloud by the infrared, lit by the moon
     * — for the eye; and the night with cloud is brighter for it than
     * the same night bare.
     */
    @Test
    fun `the hour's cloud by the full moon of the twenty-fourth`() {
        fun pixels(name: String): Triple<Int, Int, IntArray> {
            val raw = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }
            val picture = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.size)!!
            val out = IntArray(picture.width * picture.height)
            picture.getPixels(out, 0, picture.width, 0, 0, picture.width, picture.height)
            return Triple(picture.width, picture.height, out)
        }
        val at = utc(2026, 11, 24, 5)
        val (w, h, infrared) = pixels("nowcoast-ir-2026-11-24T05.jpg")
        val visible = pixels("nowcoast-vis-2026-11-24T05.jpg").third
        val sun = Hemisphere.subsolar(at)
        val field = SatelliteClouds.Field(w, h, LiveClouds.field(infrared, visible, w, h, sun[0], sun[1]))
        val on = shoot(globe(at, field), "clouds-by-night-24-nov-0500utc")
        val off = shoot(globe(at, null), "clouds-by-night-24-nov-0500utc-bare")
        val night = inside(Box(-50.0, 50.0, -100.0, -20.0), at, 1000)
        val clouded = night.map { (x, y) -> light(on.getPixel(x, y)) }.average()
        val bare = night.map { (x, y) -> light(off.getPixel(x, y)) }.average()
        println("MEASURE the Americas and the Atlantic by the full moon of 24 Nov, %d pixels: %.0f with the hour's cloud, %.0f bare".format(night.size, clouded, bare))
        assertTrue("the night has no cloud in it: $clouded against $bare", clouded > bare + 8)
    }

    /**
     * And the cities under a storm are not lit from space: by the new
     * moon, the bright pixels of western Europe under the thickest cloud
     * are a fifth of what they are under a clear sky, or fewer. And the
     * land under them is as it was: with the night map's lights left off,
     * no pixel of it is changed by the cloud by more than a grey.
     */
    @Test
    fun `the cities under a cloud are hidden`() {
        val new = utc(2026, 10, 12, 2)
        val on = shoot(globe(new, field()), "clouds-by-night-over-europe")
        val off = globe(new, null).let { v ->
            Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        }
        val land = inside(europe, new, 1000)
        val lampsOff = land.count { (x, y) -> light(off.getPixel(x, y)) > 240 }
        val lampsOn = land.count { (x, y) -> light(on.getPixel(x, y)) > 240 }
        // The land, the night map's lights left off: nothing to put out,
        // and nothing else changed.
        val bareOn = globe(new, field()).apply { mapLights = false }.let { v ->
            Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        }
        val bareOff = globe(new, null).apply { mapLights = false }.let { v ->
            Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        }
        val bare = land.size
        var changed = 0
        for ((x, y) in land) {
            val a = bareOff.getPixel(x, y)
            val b = bareOn.getPixel(x, y)
            val most = maxOf(Math.abs(Color.red(a) - Color.red(b)), Math.abs(Color.green(a) - Color.green(b)), Math.abs(Color.blue(a) - Color.blue(b)))
            if (most > 1) changed++
        }
        println("MEASURE western Europe by the new moon, %d pixels: %d bright under a clear sky, %d under the thickest cloud; with the map's lights left off, of %d, %d changed by more than a grey".format(land.size, lampsOff, lampsOn, bare, changed))
        assertTrue("no cities to hide: $lampsOff", lampsOff > 30)
        assertTrue("the cities shine through the cloud: $lampsOn of $lampsOff", lampsOn * 5 <= lampsOff)
        assertEquals("land darkened by the cloud", 0, changed)
    }
}
