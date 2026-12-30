package com.em87.weirdclock

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer
import java.time.Duration
import java.util.Calendar

/**
 * Where the trailer is filmed: the app's own screens, drawn by the app's
 * own code with Android's own painter, a sixtieth of a second at a time,
 * with every clock they read moved by hand in between.
 *
 * It has to fall on the beat of a song, to the frame, and a phone filmed
 * by hand did not. A phone has two clocks that matter to a picture. One is
 * the hour it shows, which the whole app reads at one place — see
 * [TimeKeeper] — and which stands here at whatever the take says it is.
 * The other is the one that everything on the move goes by, a hand let go
 * of, a card turning over, sand; and in the tests' Android that one only
 * goes on when it is told to. So nothing here is recorded as it happens:
 * an instant is asked for, drawn for as long as it takes, kept, and then
 * the next. And nothing had to be put in the app for it.
 *
 * The phone speaks English, or the [tongue] it is given as Android writes one,
 * `es-rES-`. And what is made in it goes [into] a folder.
 */
internal class TrailerStudio(private val into: File, private val tongue: String = "") {

    /**
     * One shot of the song's beat map: its number, what it is of, where in
     * the song it starts and ends, in seconds, and whether it is on the
     * page a phone has at night. A take that is not in the song has no
     * number. It is filmed with [lead] frames more before it and after than
     * there are in it, and goes by a name off all that, or by the one it is
     * [called].
     */
    class Shot(
        val number: Int, val scene: String, val from: Double, val to: Double, val night: Boolean = false, val version: Int = 1,
        val lead: Int = LEAD_FRAMES, private val called: String? = null
    ) {
        val file: String
            get() = called ?: ((if (number > 0) "%02d_%s".format(number, scene) else "extra_$scene") + if (version > 2) "_v$version" else "")
    }

    /** A screen of the app, set and dressed for a shot. */
    class Stage(val controller: ActivityController<MainActivity>) {
        val app: MainActivity = controller.get()
    }

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val looper get() = shadowOf(Looper.getMainLooper())

    /**
     * Opens the app at [hour], dressed by [dress] over what a new phone in
     * Madrid would have, on a phone in its light mode or its dark one, and
     * leaves it to settle: what it does on coming in is not in the shot. It
     * has no [alarms] but those it is given: none is to ring over a take, nor
     * to stand on a dial.
     */
    fun open(
        face: Face, hour: Long, dark: Boolean = false, settle: Long = 3000L, alarms: List<Alarm> = emptyList(),
        dress: SharedPreferences.Editor.() -> Unit = { }
    ): Stage {
        // The whole of it every time: with only the night added the screen
        // is made again out of whole points, and comes two dots short.
        RuntimeEnvironment.setQualifiers("${tongue}w412dp-h732dp-${if (dark) "night" else "notnight"}-420dpi")
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true).putBoolean(Prefs.LOCATION_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .putFloat(Prefs.LAST_LATITUDE, MADRID_LATITUDE).putFloat(Prefs.LAST_LONGITUDE, MADRID_LONGITUDE)
            .putBoolean(Prefs.HAND_SHADOWS, true).putBoolean(Prefs.GLASS_GLINT, true)
            // Nobody here to be told what the volume keys do.
            .putInt(Prefs.VOLUME_HINTS, 99).putBoolean(Prefs.VOLUME_KEYS_KNOWN, true)
            .apply(dress).commit()
        AlarmStore.forget()
        AlarmStore.all(context).clear()
        AlarmStore.all(context).addAll(alarms)
        AlarmStore.save(context)
        TimeKeeper.standingAtForTest = hour
        val stage = Stage(Robolectric.buildActivity(MainActivity::class.java).setup())
        pass(settle)
        return stage
    }

    /** Lets the phone's own clock go on for [ms], a frame at a time. */
    fun pass(ms: Long) {
        var left = ms
        while (left > 0) {
            val step = minOf(left, FRAME_MS)
            looper.idleFor(Duration.ofMillis(step))
            left -= step
        }
    }

    /**
     * Films [shot] on [stage] into [name]`.mp4`, with more of it before and
     * after than there is of it in the song, so that whoever cuts it has
     * something to cut: the shot itself begins at the frame of its
     * [Shot.lead].
     *
     * [clock] is the hour there is at each instant of the song, and [each]
     * what is done to the screen besides. The phone's own clock goes on by
     * whole milliseconds, sixteen, seventeen and seventeen, which is a
     * sixtieth of a second and no drift, or at [pace] times that.
     *
     * For stills every picture is drawn all the same, for what turns over or
     * falls goes on as it is drawn; but not of a scene that [forgets], where
     * each instant is all there is to it.
     *
     * Of what never goes twice the same way a take may be [spoilt] before it
     * is over: then it is given up there and then, and false is what is said.
     */
    fun film(
        shot: Shot, stage: Stage, name: String = shot.file, pace: Double = 1.0, forgets: Boolean = false,
        clock: (Double) -> Long, over: (Double, Canvas, Bitmap) -> Unit = { _, _, _ -> }, spoilt: (Double) -> Boolean = { false },
        each: (Double) -> Unit = { }
    ): Boolean {
        val file = File(into, "$name.mp4")
        val frames = framesOf(shot)
        val reel = if (stillsOnly) null else Reel(file)
        var gone = 0L
        // Once before it is wanted, for what is only itself the second time it is drawn.
        TimeKeeper.standingAtForTest = clock(shot.from - shot.lead / FPS)
        each(shot.from - shot.lead / FPS)
        draw(stage.app)
        val began = System.nanoTime()
        for (frame in 0 until frames) {
            val song = shot.from + (frame - shot.lead) / FPS
            val due = Math.floor((frame + 1) * 1000.0 / FPS * pace + 1e-6).toLong()
            TimeKeeper.standingAtForTest = clock(song)
            looper.idleFor(Duration.ofMillis(due - gone))
            gone = due
            val wanted = reel != null || stills.any { (it * (frames - 1)).toInt() == frame }
            if (forgets && !wanted) continue
            each(song)
            val picture = draw(stage.app)
            over(song, Canvas(picture), picture)
            reel?.add(picture)
            if (reel == null && wanted) keep(picture, "%s_%03d".format(name, frame))
            if (spoilt(song)) {
                reel?.close()
                return false
            }
        }
        reel?.close()
        println(
            "SHOT ${file.name} $frames frames, the shot from ${shot.lead} to ${frames - shot.lead}; " +
                "%.0f ms each to make".format((System.nanoTime() - began) / 1e6 / frames)
        )
        return true
    }

    /** The screen as it is now, without what is on it only to be pressed. */
    fun draw(app: MainActivity): Bitmap {
        val screen = app.window.decorView
        // There are two of some of them, one to a page.
        for (id in NOT_IN_THE_PICTURE) hide(screen, id)
        // A screen short of the picture leaves a black line down its side, which was not seen until it was laid over a phone's.
        check(screen.width in WIDTH..WIDTH + 2 && screen.height in HEIGHT..HEIGHT + 2) { "the screen is ${screen.width} by ${screen.height}" }
        page.eraseColor(0)
        screen.draw(Canvas(page))
        return page
    }

    private fun hide(view: View, id: Int) {
        if (view.id == id) view.visibility = View.INVISIBLE
        else if (view is android.view.ViewGroup) for (n in 0 until view.childCount) hide(view.getChildAt(n), id)
    }

    /** A picture's points, to be mixed with another's. */
    fun pixels(picture: Bitmap): IntArray = IntArray(WIDTH * HEIGHT).also { picture.getPixels(it, 0, WIDTH, 0, 0, WIDTH, HEIGHT) }

    /**
     * A shot of the light changing, from [day] to [dark] and then to
     * [glowing], as each is at that instant of the song, and each by as
     * much as [share] says: mixed as light is and not as the numbers that
     * stand for it are, which would have the middle of the evening too dark.
     */
    fun blend(
        shot: Shot, day: (Double) -> IntArray, dark: (Double) -> IntArray, glowing: (Double) -> IntArray,
        share: (Double) -> Pair<Double, Double>
    ) {
        val file = File(into, "${shot.file}.mp4")
        val frames = framesOf(shot)
        val reel = if (stillsOnly) null else Reel(file)
        val mixed = IntArray(WIDTH * HEIGHT)
        for (frame in 0 until frames) {
            if (reel == null && stills.none { (it * (frames - 1)).toInt() == frame }) continue
            val song = shot.from + (frame - shot.lead) / FPS
            val (night, glow) = share(song)
            val (light, dusk, lume) = Triple(day(song), dark(song), glowing(song))
            val a = (1 - night)
            val b = night * (1 - glow)
            val c = night * glow
            java.util.stream.IntStream.range(0, HEIGHT).parallel().forEach { y ->
                for (at in y * WIDTH until (y + 1) * WIDTH) {
                    var out = 0xFF shl 24
                    for (shift in intArrayOf(16, 8, 0)) {
                        val there = a * LIGHT[(light[at] ushr shift) and 0xFF] + b * LIGHT[(dusk[at] ushr shift) and 0xFF] +
                            c * LIGHT[(lume[at] ushr shift) and 0xFF]
                        out = out or (Math.round(Math.pow(there, 1 / 2.2) * 255.0).toInt() shl shift)
                    }
                    mixed[at] = out
                }
            }
            page.setPixels(mixed, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
            reel?.add(page)
            if (reel == null) keep(page, "%s_%03d".format(shot.file, frame))
        }
        reel?.close()
        println("SHOT ${file.name} $frames frames, the shot from ${shot.lead} to ${frames - shot.lead}")
    }

    private fun keep(picture: Bitmap, name: String) =
        File(into, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private val page = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)

    /** Where in each take a still is wanted of, from nought to one, to see a shot before it is filmed; or none, to film it. */
    private val stills: List<Double> = System.getenv(STILLS).orEmpty().split(',').mapNotNull { it.trim().toDoubleOrNull() }
    private val stillsOnly = stills.isNotEmpty()

    /**
     * The world painted for this very instant, and as fine as the glass.
     *
     * On a phone it is fine when it has stood still for a moment, and half
     * as fine while it goes round; and the edge of the night, the light on
     * the clouds and the oval are made again by the half degree and more,
     * for there is a sixtieth of a second for all of it, and nobody can see
     * that of a thing that is moving. On a film they can: half an hour to
     * the second is a half degree to every four pictures of it, and the
     * edge of the night went by jerks. Here there is all the time in the
     * world. So it is told that it stands still, and that all it has
     * painted was another day's, and is waited for.
     */
    fun inFocus(world: HemisphereView) {
        world.lookUp = null
        if (world.finer !== atOnce) world.finer = atOnce
        for (go in 0 until 2) {
            put(world, "wentAt", LONG_AGO)
            put(world, "seenAt", Long.MIN_VALUE)
            put(world, "fineWantedAt", LONG_AGO)
            if (go == 0) for (what in PAINTED_FOR) put(world, what, null)
            world.draw(Canvas(page))
            looper.idle()
        }
        put(world, "fineAt", 0L)
        put(world, "wentAt", LONG_AGO)
        put(world, "seenAt", Long.MIN_VALUE)
    }

    private val atOnce = java.util.concurrent.Executor { it.run() }

    /** Puts [value] in what a view keeps to itself under [name]. */
    fun put(thing: View, name: String, value: Any?) =
        thing.javaClass.getDeclaredField(name).run { isAccessible = true; set(thing, value) }

    /**
     * The planetarium, wound off now by as much as [off] says as the shot
     * goes, and as close as [zoom] says: at one there are all its planets,
     * and as near as it goes the year is on its rim.
     *
     * It is put at each of those as if it had always been there; or, if it
     * [travels], it gets to them as it does under an arrow. It knows then
     * how fast it goes, and draws what goes by too fast to be seen as a
     * thing that does: a planet as the streak it leaves, and no word on a
     * day that is over before it can be read. The song's own were filmed
     * the first way, and any made again has to match the others.
     *
     * Nor does it sing, for nobody would hear it, and its rings are lit by
     * those who do.
     *
     * Where it comes to rest among the works of the future it says which it
     * has got to, unless it has spoken of that one last: [told] is one it has.
     */
    fun planetarium(
        shot: Shot, name: String = shot.file, clock: (Double) -> Long, zoom: (Double) -> Float = { 1f }, travels: Boolean = false,
        told: Future.Stage? = null, over: (Double, Canvas, Bitmap) -> Unit = { _, _, _ -> }, off: (Double) -> Long
    ) {
        val stage = open(Face.HEMISPHERE, clock(shot.from)) { putBoolean(Prefs.SKY_SONG, false) }
        stage.app.goToForTest(Card.CALENDAR)
        // It comes in whole and closes in on the year by itself: that is let go by.
        pass(8000)
        val sky = checkNotNull(stage.app.orreryCardForTest())
        // All of the works told of: one that is not breathes, wherever the sky stands.
        FutureLog.see(PreferenceManager.getDefaultSharedPreferences(stage.app), Future.Stage.entries)
        val road = hidden(sky, "winding") as SkyWinding
        var stood = off(shot.from - shot.lead / FPS)
        film(shot, stage, name, clock = clock, over = over) { song ->
            put(sky, "orreryZoom", zoom(song))
            val there = off(song)
            when {
                !travels -> sky.turnedBeside = there
                there == stood -> road.standAt(there).also { if (told != null) put(sky, "toldOf", told) }
                else -> road.goBy(there, A_WHILE_MS) { there.toDouble() }
            }
            stood = there
        }
        strike(stage)
    }

    /**
     * The clouds there were on Christmas Eve, at each of those [hours] by the
     * world's clock: the same mosaics of the weather satellites the app wears
     * when it is asked for them as they come, which NOAA keeps for good in an
     * open archive, laid as its map service lays them. Put where the app
     * looks for the hours it has fetched.
     */
    fun clouds(hours: IntRange) {
        val from = File(System.getenv(SKIES))
        for (hour in hours) {
            val minute = CHRISTMAS_EVE_UTC / 60_000L + hour * 60
            File(from, "lw-2026-12-24-%02d.jpg".format(hour)).copyTo(File(context.cacheDir, "live-$minute.jpg"), overwrite = true)
            File(from, "vis-2026-12-24-%02d.jpg".format(hour)).copyTo(File(context.cacheDir, "live-$minute-v.jpg"), overwrite = true)
        }
    }

    /**
     * The card of the weather, by a [clock] of Christmas Eve, and a weather
     * made up for it: four degrees, rain by the evening, snow in the night
     * and sun after. It comes on at [begins], all of it at once, and not
     * before: until then it is about to.
     */
    fun weather(shot: Shot, clock: (Double) -> Long, begins: Double = shot.from) {
        val stage = open(Face.ANALOG, clock(shot.from), shot.night) { putBoolean(Prefs.WEATHER, true) }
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
        stage.app.goToForTest(Card.WEATHER)
        pass(2500)
        film(shot, stage, clock = clock) { song ->
            dress()
            if (song < begins - 1e-6) checkNotNull(stage.app.weatherCardForTest()).enter()
        }
        strike(stage)
    }

    /** What the app, or a view of it, keeps to itself under [name]. */
    fun hidden(thing: Any, name: String): Any? = thing.javaClass.getDeclaredField(name).run { isAccessible = true; get(thing) }

    /** Puts [stage] away: a phone's worth of maps and discs, which the next one wants the room of. */
    fun strike(stage: Stage) {
        stage.controller.pause().stop().destroy()
        looper.idle()
    }

    /** The film itself: frames in, one after another, and an MP4 out that any editor opens. */
    private class Reel(file: File) {
        private val row = ByteBuffer.allocate(WIDTH * HEIGHT * 4)
        private val says = File.createTempFile("reel", ".log")
        private val maker = ProcessBuilder(
            "ffmpeg", "-y", "-loglevel", "error",
            "-f", "rawvideo", "-pix_fmt", if (redFirst) "rgba" else "bgra", "-s", "${WIDTH}x$HEIGHT", "-r", "${FPS.toInt()}", "-i", "-",
            // The screen's own colours, said to be what they are: an editor
            // that has to guess guesses an older rule, and the reds go.
            "-vf", "scale=in_range=full:out_range=tv:out_color_matrix=bt709:flags=accurate_rnd+full_chroma_int,format=yuv420p",
            // And no saving on a picture that stays: what is saved is put back
            // twice a second, and the edge of a numeral blinks with it.
            "-c:v", "libx264", "-preset", "medium", "-crf", "10", "-g", "30", "-x264-params", "mbtree=0",
            "-color_range", "tv", "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709",
            "-movflags", "+faststart", "-an", file.absolutePath
        ).redirectErrorStream(true).redirectOutput(says).start()
        private val pipe: OutputStream = maker.outputStream

        fun add(picture: Bitmap) {
            row.rewind()
            picture.copyPixelsToBuffer(row)
            pipe.write(row.array())
        }

        fun close() {
            pipe.close()
            check(maker.waitFor() == 0) { says.readText() }
            says.delete()
        }
    }

    companion object {
        /** Asks for the takes, by number: `TRAILER=13,14,3`. Without it nothing is filmed, and the suite goes by. */
        const val WANTED = "TRAILER"

        /** Where the beat map is, and where the takes go. */
        const val MAP = "TRAILER_MAP"
        const val INTO = "TRAILER_INTO"

        /** And where the hourly clouds of the day are that is filmed. */
        const val SKIES = "TRAILER_SKIES"

        /** And where the photographs of the night are, of that day and of the one before it. */
        const val NIGHTS = "TRAILER_NIGHTS"

        /** When the evening of the globe's shots begins, `19:00:00`, by Madrid's clock. */
        const val EVENING = "TRAILER_EVENING"

        /** Set, for a shot that has two ways of being done, to do it the other. */
        const val OTHERWISE = "TRAILER_OTHERWISE"

        /** Stills and no film: how far into its take each is of, `0.2,0.5`. */
        const val STILLS = "TRAILER_STILLS"

        const val WIDTH = 1080
        const val HEIGHT = 1920
        const val FPS = 60.0

        /** Half a second before a shot of the song's, and after it. */
        const val LEAD_FRAMES = 30

        private const val FRAME_MS = 16L

        /** A journey that is not over by the next frame, which sets off on another. */
        private const val A_WHILE_MS = 1000L

        /** How much light each of a screen's two hundred and fifty-six steps is. */
        private val LIGHT = DoubleArray(256) { Math.pow(it / 255.0, 2.2) }
        private const val LONG_AGO = Long.MIN_VALUE / 2

        /** What each layer of the world was last painted for, by the names the world keeps them under. */
        private val PAINTED_FOR = arrayOf(
            "bakedFor", "maskedFor", "shadedFor", "glintFor", "airedFor", "edgedFor", "ovalFor", "groundLitFor", "cloudsLitFor"
        )

        /** The first instant of the 24th of December of 2026, by the world's clock. */
        val CHRISTMAS_EVE_UTC: Long = java.time.Instant.parse("2026-12-24T00:00:00Z").toEpochMilli()

        const val MADRID_LATITUDE = 40.4168f
        const val MADRID_LONGITUDE = -3.7038f

        /**
         * Whether a picture's bytes come out red first, as a phone's do, or
         * blue first, as they do where this is run: seen with a red dot, for
         * the other way round the second hand of the first take was blue.
         */
        private val redFirst: Boolean by lazy {
            val dot = ByteBuffer.allocate(4)
            Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { setPixel(0, 0, android.graphics.Color.RED) }.copyPixelsToBuffer(dot)
            dot.get(0) != 0.toByte()
        }

        private val NOT_IN_THE_PICTURE = intArrayOf(
            R.id.settings_button, R.id.home_button_row, R.id.stopwatch_back_button, R.id.countdown_back_button,
            R.id.weather_back_button, R.id.sand_back_button, R.id.reassemble_button,
            R.id.s3_duration_group, R.id.sand_start_stop, R.id.sand_freeze, R.id.add_alarm_fab
        )

        /** A year, in milliseconds; when a year is, with as much of it gone as there is after its point; and the other way about. */
        const val YEAR_MS = 31_556_952_000.0
        fun inYear(year: Double): Long = Math.round(Future.STARTS_MS + (year - Future.STARS_FROM) * YEAR_MS)
        fun yearAt(ms: Long): Double = Future.STARS_FROM + (ms - Future.STARTS_MS) / YEAR_MS

        /** As near the Sun as the sky goes before the year's calendar is on its rim. */
        val NEAR_THE_SUN = 1f + (Orrery.MAX_ZOOM - 1f) * 0.62f

        /** From nought to one with no jerk at either end. */
        fun eased(t: Double): Double = t.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }

        /**
         * Where a road through [points] has got to at [t]: with no corner in
         * it, and never past a point and back. Each is a time, how far along
         * it is, and, where it matters, how fast it goes there.
         */
        fun through(points: Array<DoubleArray>, t: Double): Double {
            if (t <= points.first()[0]) return points.first()[1]
            if (t >= points.last()[0]) return points.last()[1]
            val i = points.indexOfLast { it[0] <= t }
            fun slope(n: Int) = (points[n + 1][1] - points[n][1]) / (points[n + 1][0] - points[n][0])
            fun at(n: Int): Double {
                if (points[n].size > 2) return points[n][2]
                if (n == 0 || n == points.size - 1) return 0.0
                val before = slope(n - 1)
                val after = slope(n)
                return if (before * after <= 0) 0.0 else 2 * before * after / (before + after)
            }
            val h = points[i + 1][0] - points[i][0]
            val u = (t - points[i][0]) / h
            return points[i][1] * (1 + 2 * u) * (1 - u) * (1 - u) + at(i) * h * u * (1 - u) * (1 - u) +
                points[i + 1][1] * u * u * (3 - 2 * u) + at(i + 1) * h * u * u * (u - 1)
        }

        fun framesOf(shot: Shot): Int = Math.round((shot.to - shot.from) * FPS).toInt() + 2 * shot.lead

        /** The shots of the song, and the takes that are not in it, off its beat map, which is not kept here. */
        fun shots(map: File): List<Shot> {
            val all = JSONObject(map.readText())
            fun each(list: String) = all.optJSONArray(list)?.let { of -> (0 until of.length()).map { of.getJSONObject(it) } }.orEmpty()
            val version = all.optInt("version", 1)
            return each("shots").map {
                val from = it.getDouble("start_s")
                val to = if (it.has("end_s")) it.getDouble("end_s") else from + it.getDouble("duration_s")
                // The third of the maps says it in the note.
                val said = it.optString("note")
                val night = it.optString("theme") == "night" || "theme night" in said || "night theme" in said
                Shot(it.getInt("n"), it.getString("scene"), from, to, night, version)
            } + each("extra_takes").map { Shot(0, it.getString("scene"), 0.0, it.getDouble("seconds")) }
        }

        /** An instant of a day in Madrid. */
        fun at(year: Int, month1: Int, day: Int, hour: Int, minute: Int, second: Int = 0): Long =
            Calendar.getInstance(java.util.TimeZone.getTimeZone("Europe/Madrid")).apply {
                clear()
                set(year, month1 - 1, day, hour, minute, second)
            }.timeInMillis

        /** The frames of a phone's screen, one for each picture of the film: see [film]. */
        fun byHand() {
            ShadowChoreographer.setPaused(true)
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
        }
    }
}
