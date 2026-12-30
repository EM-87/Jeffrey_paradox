package com.em87.weirdclock

import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import com.em87.weirdclock.TrailerStudio.Companion.NEAR_THE_SUN
import com.em87.weirdclock.TrailerStudio.Companion.at
import com.em87.weirdclock.TrailerStudio.Companion.eased
import com.em87.weirdclock.TrailerStudio.Companion.inYear
import com.em87.weirdclock.TrailerStudio.Companion.through
import com.em87.weirdclock.TrailerStudio.Companion.yearAt
import org.json.JSONArray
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
 * The takes of a second film, in which a voice asks and the clock answers, by
 * their numbers in its script. How they are filmed is [TrailerStudio]'s, as
 * the trailer's are. Asked for, and not otherwise:
 *
 *     ANSWERS=2A,5,8A TRAILER_MAP=takes.json TRAILER_INTO=takes ./gradlew :app:testDebugUnitTest --tests '*AnswersTest'
 *
 * There is no song here and it is the voice that leads: a second is a second,
 * and a hand goes at a clock's pace. It has been recorded, and what happens
 * when is by its words, counted from where a take begins. Each has two seconds
 * more before that and after its end, to be cut by, and in those it goes on as
 * it was: still, if it was still.
 *
 * The voice is a Spanish one, and so is the phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "es-rES-w412dp-h732dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnswersTest {

    private val wanted: List<String> =
        System.getenv(WANTED).orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

    private lateinit var studio: TrailerStudio

    @Before
    fun light() {
        assumeTrue("no take is asked for", wanted.isNotEmpty())
        PhoneZone.move("Europe/Madrid")
        SpringsForTest.fresh()
        TrailerStudio.byHand()
        studio = TrailerStudio(File(System.getenv(TrailerStudio.INTO)).apply { mkdirs() }, tongue = "es-rES-")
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
        val all = JSONArray(File(System.getenv(TrailerStudio.MAP)).readText()).let { of -> (0 until of.length()).map { of.getJSONObject(it) } }
        for (one in wanted) {
            val take = all.first { it.getString("n") == one }
            val scene = take.getString("scene")
            // It begins at nought, and the two seconds before it are before nought.
            val shot = TrailerStudio.Shot(
                0, scene, 0.0, take.getDouble("seconds"), lead = LEAD, called = "guion_${one.padStart(2, '0')}_$scene"
            )
            when (scene) {
                "reloj" -> ticking(shot, at(2027, 1, 15, 10, 10), dark = false)
                "sol_sombra" -> shadow(shot)
                "sol_brujula" -> brought(shot)
                "atardecer" -> nightfall(shot)
                "aurora" -> aurora(shot)
                // Its card comes on when it has been spoken of for half a second.
                "tiempo" -> studio.weather(shot, ticks(at(2026, 12, 24, 10, 10)), begins = 0.5)
                "planetas" -> planets(shot)
                "1582" -> october(shot)
                "tutankamon" -> egypt(shot)
                "404" -> glowing(shot)
                "dyson" -> swarm(shot)
                "noche" -> ticking(shot, at(2027, 1, 15, 22, 10), dark = true)
                "alarmas" -> alarms(shot)
                "huevo" -> egg(shot)
                "final" -> breaking(shot, at(2027, 1, 15, 22, 10, 10))
                else -> error("no such take: $scene")
            }
        }
    }

    // ------------------------------------------------------------- the clock

    /** The clock from [hour] on, a tick to the second. */
    private fun ticks(hour: Long): (Double) -> Long = { t -> hour + Math.floor(t * 1000.0 + A_HAIR_MS).toLong() }

    /** The dial there is on a new phone, by day or by night, and its second hand going round. */
    private fun ticking(shot: TrailerStudio.Shot, hour: Long, dark: Boolean) {
        val clock = ticks(hour)
        val stage = studio.open(Face.ANALOG, clock(-LEAD / TrailerStudio.FPS), dark)
        studio.film(shot, stage, clock = clock)
        studio.strike(stage)
    }

    /**
     * The hands off their axle, and what is left of them for as long as it
     * takes to say goodbye. They fall another way every time and lie still
     * after one second or after two, and there is one and a half: it is
     * filmed until they have been quick. The hour is not said under it.
     */
    private fun breaking(shot: TrailerStudio.Shot, hour: Long) {
        val clock = ticks(hour)
        for (go in 1..FALLS) {
            val stage = studio.open(Face.ANALOG, clock(-LEAD / TrailerStudio.FPS), dark = true)
            val dial = stage.app.clockForTest()
            dial.showDigitalReadout = false
            val pieces = studio.hidden(dial, "debris") as DialDebris
            var gone = false
            val good = studio.film(shot, stage, clock = clock, spoilt = { t -> t > LIE_STILL && pieces.astir }) { t ->
                if (!gone && on(t, LET_GO)) {
                    gone = true
                    dial.knockHandsOff()
                }
            }
            studio.strike(stage)
            if (good) return println("SHOT ${shot.file} was the fall number $go")
        }
        error("the hands were never quick")
    }

    // ----------------------------------------------------------- the sundial

    /**
     * The sundial held in a hand, level, at Madrid on [SAYS_IT]; and filmed
     * with its arrow as far from its place as [off] says, in degrees. On a
     * table its shadow is as long as a drawing of one, and with the sun high
     * it is no longer than what casts it, which hides it just there: in a
     * hand it is as long as the sun makes it, and gets to the numerals.
     */
    private fun inHand(shot: TrailerStudio.Shot, clock: (Double) -> Long, off: (Double) -> Double) {
        val stage = studio.open(Face.SUNDIAL, clock(0.0)) { putBoolean(Prefs.SUNDIAL_COMPASS, true) }
        val dial = checkNotNull(stage.app.sundialForTest())
        studio.film(shot, stage, clock = clock) { t -> dial.phoneBearing = -off(t) }
        studio.strike(stage)
    }

    /**
     * Its shadow, from ten in the morning to two in the afternoon, as evenly
     * as a clock goes. It is by the sun: by the clock it is twenty-six
     * minutes past one when it lies on the XII.
     */
    private fun shadow(shot: TrailerStudio.Shot) = inHand(shot, { t ->
        SAYS_IT + 10 * HOUR_MS + Math.round((t / shot.to).coerceIn(0.0, 1.0) * 4 * HOUR_MS)
    }) { 0.0 }

    /** And what it is held to: a third of a turn away, in red; turned, without haste, until its arrow is on its place and it goes green. */
    private fun brought(shot: TrailerStudio.Shot) = inHand(shot, { SAYS_IT + 12 * HOUR_MS }) { t -> through(TURN, t) }

    // ------------------------------------------------------------- the world

    /**
     * The world on Christmas Eve, with its own clouds, half an hour of it to
     * the second: the night coming in over Spain, which is under whoever is
     * looking, and the towns lit behind it as they were photographed.
     */
    private fun nightfall(shot: TrailerStudio.Shot) =
        world(shot, { t -> OVER_MADRID + Math.round((t - COMES_OVER) * HOUR_MS / 2) }, NightLights.Mode.CLEAN) { }

    /**
     * That evening from over Sweden, from six o'clock on, and round the pole
     * the light there was. The moon was full, and of what a photograph has of
     * the aurora by a full moon the app believes nothing: the oval is worked
     * out, off the index NOAA measured, and that is of two days, for it is
     * let go of in the last hours of what is known.
     */
    private fun aurora(shot: TrailerStudio.Shot) =
        world(shot, { t -> at(2026, 12, 24, 18, 0) + Math.round(t * SLOWLY_MS) }, NightLights.Mode.BOTH) {
            putFloat(Prefs.LAST_LATITUDE, 64f).putFloat(Prefs.LAST_LONGITUDE, 20f)
        }

    /** Puts where the app looks for them the photographs there are of that night and of the one before it, and the index of how stirred up the earth's field was. */
    private fun nights() {
        val cache = ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir
        val from = File(System.getenv(TrailerStudio.NIGHTS))
        for (day in listOf("2026-12-23", "2026-12-24")) for (kind in listOf("raw", "clean")) {
            File(from, "$kind-$day.png").copyTo(File(cache, "lights-$kind-$day.png"), overwrite = true)
        }
        val first = TrailerStudio.CHRISTMAS_EVE_UTC
        val index = KpSeries.EMPTY.with(
            KP_FROM_THE_24TH.withIndex().associate { (i, kp) -> KpSeries.blockOf(first) + i to Math.round(kp * 3).toInt() },
            first + KP_FROM_THE_24TH.size * 3 * HOUR_MS
        )
        File(cache, "kp.txt").writeText(index.text())
    }

    /**
     * The globe from over where it is told it is, as near as it can be with
     * all of it in the picture, with the clouds of that day on it and as much
     * as it is told of its [lights].
     */
    private fun world(
        shot: TrailerStudio.Shot, clock: (Double) -> Long, lights: NightLights.Mode, dress: SharedPreferences.Editor.() -> Unit
    ) {
        studio.clouds(12..22)
        nights()
        val stage = studio.open(Face.HEMISPHERE, clock(0.0)) {
            putString(Prefs.HEMISPHERE_VIEW, "here")
            putBoolean(Prefs.WEATHER, true).putString(Prefs.HEMISPHERE_CLOUDS_KIND, SatelliteClouds.Kind.LIVE.key)
            putString(Prefs.HEMISPHERE_LIGHTS, lights.key)
            dress()
        }
        val world = checkNotNull(stage.app.hemisphereForTest())
        // What it asks for is read behind its back, and is there a moment later.
        repeat(3) {
            studio.inFocus(world)
            studio.pass(500)
        }
        studio.film(shot, stage, forgets = true, clock = clock) {
            world.zoom = ALL_OF_IT
            studio.inFocus(world)
        }
        studio.strike(stage)
    }

    // ------------------------------------------------------- the planetarium

    /**
     * All the planets as they are now, for as long as it takes to say what
     * they are; and back through the years to where 1700 begins, which is
     * where an arrow of the sky's own would stop. On the way there Neptune
     * goes, and then Uranus: nobody had seen them yet.
     *
     * Now is [NOW]. In the last days of the year before, three planets are in
     * line, with a red one drawn through them and a word on it under the
     * date, and it is the voice that is to be listened to; two weeks later
     * that is gone by too fast to be drawn.
     */
    private fun planets(shot: TrailerStudio.Shot) =
        studio.planetarium(shot, clock = { NOW }, travels = true) { t -> inYear(through(BACK, t)) - NOW }

    /**
     * On from where that left them, back to the day the calendar was put
     * right, the 15th of October of 1582. The day before it was the 4th; and
     * there it goes, and comes back.
     */
    private fun october(shot: TrailerStudio.Shot) =
        studio.planetarium(shot, clock = { NOW }, travels = true) { t ->
            when {
                t < THE_FIFTEENTH -> IN_1700 + Math.round((PUT_RIGHT - IN_1700) * eased(t / THE_FIFTEENTH))
                on(t, THE_FOURTH) && !on(t, THE_FIFTEENTH_AGAIN) -> PUT_RIGHT - CivilDays.DAY_MS
                else -> PUT_RIGHT
            } - NOW
        }

    /**
     * And on from there, back into the reign of Tutankhamun: away from a
     * stand, so fast that a century is gone in the time of a word, and to a
     * stand again. What the date comes to is written under it.
     */
    private fun egypt(shot: TrailerStudio.Shot) =
        studio.planetarium(shot, clock = { NOW }, travels = true) { t ->
            PUT_RIGHT + Math.round((IN_EGYPT - PUT_RIGHT) * flung(t, THREE_THOUSAND_YEARS_S)) - NOW
        }

    /** From nought to one in [over] seconds, away from a stand and faster and faster, and from the middle on the same way backwards. */
    private fun flung(t: Double, over: Double): Double {
        fun gone(s: Double) = Math.expm1(HASTE * s) - HASTE * s
        val at = t.coerceIn(0.0, over)
        val half = gone(minOf(at, over - at)) / (2 * gone(over / 2))
        return if (at < over / 2) half else 1 - half
    }

    /** Whether a frame at [t] is of [moment] or later. */
    private fun on(t: Double, moment: Double): Boolean = t > moment - 0.5 / TrailerStudio.FPS

    /**
     * On from now to where the Sun is shut in by a swarm, and in towards it;
     * see [SWARM] for what there is to be seen when. By then the date is in a
     * writing nobody reads, which is what is wanted of it: the swarm has been
     * told of already, so that the app does not say in ours where it is.
     */
    private fun swarm(shot: TrailerStudio.Shot) = studio.planetarium(
        shot, clock = { NOW }, travels = true,
        zoom = { t -> 1f + (NEAR_THE_SUN - 1f) * eased((t - SWARM.first()[0]) / IN_TO_THE_SUN_S).toFloat() },
        told = Future.Stage.MERCURY_TO_SWARM
    ) { t -> inYear(through(SWARM, t)) - NOW }

    // ------------------------------------------------- what is on its way

    /** By night, or by day if it is done the other way — see [TrailerStudio.OTHERWISE]. */
    private val byNight get() = System.getenv(TrailerStudio.OTHERWISE) == null

    /**
     * A list of alarms, and nobody's, their hours in figures. How long there
     * is to go to each the card counts from what the machine has for an hour,
     * whatever the clock has been stood at: here it is told again, in the
     * card's own words, from the hour of the take.
     */
    private fun alarms(shot: TrailerStudio.Shot) {
        val night = at(2027, 1, 15, 22, 10)
        val weekend = Alarm.ALL_DAYS and Alarm.WEEKDAYS.inv()
        val alarms = listOf(
            Alarm(1, 4, 20, true, Prefs.ALARM_SOUND_BELLS, label = "Tren"),
            Alarm(2, 7, 30, true, Prefs.ALARM_SOUND_DIGITAL, daysMask = Alarm.WEEKDAYS, label = "Trabajo"),
            Alarm(3, 10, 0, true, Prefs.ALARM_SOUND_BELLS, daysMask = weekend, label = "Mercado"),
            Alarm(4, 14, 30, false, Prefs.ALARM_SOUND_RING_BELL, label = "Comida"),
            Alarm(5, 18, 0, true, Prefs.ALARM_SOUND_DIGITAL, daysMask = Alarm.WEEKDAYS, label = "Gimnasio"),
            Alarm(6, 22, 45, true, Prefs.ALARM_SOUND_BELLS, label = "Dormir")
        )
        val stage = studio.open(Face.ANALOG, night, dark = byNight, alarms = alarms) {
            putString(Prefs.ALARM_STYLE, Prefs.ALARM_STYLE_DIGITAL)
        }
        stage.app.goToForTest(Card.ALARM)
        studio.pass(1500)
        val cards = studio.hidden(stage.app, "alarmCards") as AlarmCards
        val inWords = AlarmCards::class.java.getDeclaredMethod("describeWait", Long::class.java).apply { isAccessible = true }
        val list = stage.app.findViewById<RecyclerView>(R.id.alarms_recycler)
        for (i in 0 until list.childCount) {
            val row = list.getChildViewHolder(list.getChildAt(i)) as AlarmCards.AlarmHolder
            val wait = AlarmScheduler.nextOccurrence(alarms[row.bindingAdapterPosition], night) - night
            row.next.text = stage.app.getString(R.string.alarm_rings_in, inWords.invoke(cards, wait))
        }
        studio.pass(500)
        studio.film(shot, stage, clock = { night })
        studio.strike(stage)
    }

    /** An egg on the boil, and forty-three seconds and a half of its ten minutes left. */
    private fun egg(shot: TrailerStudio.Shot) {
        val clock = ticks(at(2027, 1, 15, 22, 10))
        val stage = studio.open(Face.ANALOG, clock(-LEAD / TrailerStudio.FPS), dark = byNight)
        stage.app.goToForTest(Card.REVERSE)
        studio.pass(1500)
        stage.app.windCountdownForTest(EGG_LEFT_MS)
        studio.pass(1500)
        val egg = studio.hidden(stage.app, "countdown") as Countdown
        // The first picture of the take is a frame and two seconds after it is set going.
        egg.setTo(EGG_LEFT_MS + Math.floor((LEAD + 1) * 1000.0 / TrailerStudio.FPS).toLong())
        checkNotNull(stage.app.countdownForTest()).onChronoStartStop?.invoke()
        egg.totalMs = EGG_MS
        studio.film(shot, stage, clock = clock)
        studio.strike(stage)
    }

    /**
     * The dial by its own paint, in the dark, at four minutes past four, and
     * nothing else to say what time it is. By then the paint has little left
     * of what the day put in it; but somebody has had the light on, until
     * [LIGHT_OUT_MS] ago, and it has taken from that what the app says it
     * takes — see [LumeCharge].
     */
    private fun glowing(shot: TrailerStudio.Shot) {
        val four = at(2026, 12, 30, 4, 4)
        val clock = ticks(four)
        val stage = studio.open(Face.ANALOG, clock(-LEAD / TrailerStudio.FPS), dark = true) { putBoolean(Prefs.LUME, true) }
        LumeCharge.tonight.lit(Lume.TEST_LUX, four - LIGHT_OUT_MS - Math.round(Lume.TEST_S * 1000))
        LumeCharge.tonight.lit(0.0, four - LIGHT_OUT_MS)
        studio.film(shot, stage, clock = clock)
        studio.strike(stage)
    }

    private companion object {
        /** Asks for the takes: see above. Where their list is and where they go is said as it is for the trailer's. */
        const val WANTED = "ANSWERS"

        /** Two seconds before a take, and after it. */
        const val LEAD = 120

        const val HOUR_MS = 3_600_000L

        /** When the hands are let go of and by when they are to lie still, in seconds; and how many times it is tried. */
        const val LET_GO = 3.3
        const val LIE_STILL = 4.85
        const val FALLS = 20

        /** The day of the sundial, from its midnight: there is a motto to a day on it, and this is one of those that have the one that is spoken of. */
        val SAYS_IT = at(2027, 1, 22, 0, 0)

        /**
         * How far the arrow has to go, in seconds and degrees, and how many of
         * them to the second there. It goes green by its own rule, which is
         * [Sundial.ALIGNED_DEGREES] from its place and not on it, and has the
         * rest of the way to stop in.
         */
        val TURN = arrayOf(doubleArrayOf(4.0, 120.0), doubleArrayOf(6.6, Sundial.ALIGNED_DEGREES - 1e-4, -33.0), doubleArrayOf(7.2, 0.0))

        /** How near the globe is brought. */
        const val ALL_OF_IT = 1.5f

        /** When Madrid is half in the dark, as the picture has it, and when in the take that is, in seconds. */
        val OVER_MADRID = at(2026, 12, 24, 17, 43)
        const val COMES_OVER = 5.8

        /** How much of the evening goes by to the second over Sweden: a third of an hour. */
        const val SLOWLY_MS = 20 * 60_000.0

        /** The planetary index for each three hours from the start of the 24th of December of 2026, as NOAA gives it out. */
        val KP_FROM_THE_24TH = doubleArrayOf(
            4.33, 5.67, 4.67, 4.0, 4.67, 5.33, 5.67, 3.67, 3.33, 2.67, 3.33, 2.33, 3.0, 2.67, 2.33, 3.0
        )

        /** Noon at Thebes in the sixth year of Tutankhamun, how long it takes to get there, in seconds, and how much sooner every second. */
        val IN_EGYPT: Long = java.time.Instant.parse("-1331-12-24T10:00:00Z").toEpochMilli()
        const val THREE_THOUSAND_YEARS_S = 4.5
        const val HASTE = 3.0

        /** An egg, and what is left of it as its take begins. */
        const val EGG_MS = 600_000L
        const val EGG_LEFT_MS = 43_500L

        /** Noon at Madrid today, where 1700 begins, on the first day of the calendar there is, and when the swarm has been there for two weeks. */
        val NOW = at(2027, 1, 15, 12, 0)
        val IN_1700 = at(1700, 1, 1, 12, 0)
        val PUT_RIGHT = at(1582, 10, 15, 12, 0)
        val SHUT_IN = at(3800, 1, 15, 12, 0)

        /**
         * The planets' way back, in seconds and years, and how many of them
         * to the second there: a second to get going and one to stop, and
         * between them as even as it can be with Neptune gone at eleven
         * seconds and Uranus at twelve and six tenths.
         */
        val BACK = arrayOf(
            doubleArrayOf(6.2, yearAt(NOW)), doubleArrayOf(7.2, 2005.94, -42.2), doubleArrayOf(10.9917, 1846.0, -41.4),
            doubleArrayOf(12.5917, 1781.0, -41.4), doubleArrayOf(14.0, 1721.2, -42.4), doubleArrayOf(15.0, yearAt(IN_1700))
        )

        /** When the calendar gets to its first day, when it goes back over the edge of it, and when it is there again. */
        const val THE_FIFTEENTH = 4.0
        const val THE_FOURTH = 13.9
        const val THE_FIFTEENTH_AGAIN = 15.9

        /**
         * The way to the swarm, as the way back is. It is begun in 3700 and
         * done in 3800, a ring in every seventh part of that, and each takes
         * its share of the light: so there is no swarm with the Sun as it
         * was, to be put out afterwards. Four of the rings are up by ten
         * seconds; and the three that are left go up, and take what light
         * they leave, while the voice says that it goes out.
         */
        val SWARM = arrayOf(
            doubleArrayOf(3.6, yearAt(NOW)), doubleArrayOf(3.9, 2030.0), doubleArrayOf(4.2, 2200.0), doubleArrayOf(4.5, 2750.0),
            doubleArrayOf(4.8, 3350.0), doubleArrayOf(5.0, 3640.0), doubleArrayOf(5.2, 3700.0, 14.0),
            doubleArrayOf(9.6, 3754.3, 11.0), doubleArrayOf(10.1, 3757.2, 1.5), doubleArrayOf(10.8, 3758.25, 1.5),
            doubleArrayOf(11.2, 3760.9, 11.5), doubleArrayOf(13.9, 3794.2, 11.0), doubleArrayOf(14.4, 3799.0, 2.5), doubleArrayOf(15.6, yearAt(SHUT_IN))
        )
        const val IN_TO_THE_SUN_S = 1.8

        /** How long before four minutes past four the light went out. */
        const val LIGHT_OUT_MS = 5 * 60_000L

        /** For the picture that falls on a second not to be of the one before it. */
        const val A_HAIR_MS = 0.5
    }
}
