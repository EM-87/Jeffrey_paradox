package com.em87.weirdclock

import androidx.preference.PreferenceManager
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
                "sol_sombra" -> shadow(shot)
                "planetas" -> planets(shot)
                "1582" -> october(shot)
                "dyson" -> swarm(shot)
                "404" -> glowing(shot)
                else -> error("no such take: $scene")
            }
        }
    }

    /**
     * The shadow on the sundial at Madrid, from ten in the morning to two in
     * the afternoon, as evenly as a clock goes. It is by the sun: by the
     * clock it is twenty-four minutes past one when it lies on the XII.
     *
     * On a table the shadow is as long as a drawing of one, and with the sun
     * that high it is no longer than what casts it, which hides it just
     * there. Done the other way — see [TrailerStudio.OTHERWISE] — the dial
     * is in a hand, level and turned to the north already, where it is as
     * long as the sun makes it and gets to the numeral.
     */
    private fun shadow(shot: TrailerStudio.Shot) {
        val inHand = System.getenv(TrailerStudio.OTHERWISE) != null
        val clock = { t: Double -> at(2027, 1, 15, 10, 0) + Math.round((t / shot.to).coerceIn(0.0, 1.0) * 4 * 3_600_000.0) }
        val stage = studio.open(Face.SUNDIAL, clock(0.0)) { putBoolean(Prefs.SUNDIAL_COMPASS, inHand) }
        val dial = checkNotNull(stage.app.sundialForTest())
        studio.film(shot, stage, shot.file + if (inHand) "_b" else "", clock = clock) { if (inHand) dial.phoneBearing = 0.0 }
        studio.strike(stage)
    }

    /**
     * All the planets as they are now, for as long as it takes to say what
     * they are; and back through the years to where 1700 begins, which is
     * where an arrow of the sky's own would stop. On the way there Neptune
     * goes, and then Uranus: nobody had seen them yet.
     *
     * Now is [NOW], the day of the sundial. In the last days of the year
     * before three planets are in line, with a red one drawn through them and
     * a word on it under the date, and it is the voice that is to be listened
     * to; and two weeks later that is gone by too fast to be drawn.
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

    /** Whether a frame at [t] is of [moment] or later. */
    private fun on(t: Double, moment: Double): Boolean = t > moment - 0.5 / TrailerStudio.FPS

    /**
     * On from now to where the Sun is shut in by a swarm, and in towards it;
     * see [SWARM] for what there is to be seen when. There it says where it
     * is, as it does in a hand: in our figures, for by then the date is in a
     * writing nobody reads. That is over it for four seconds, and is left out
     * if it is done the other way — see [TrailerStudio.OTHERWISE].
     */
    private fun swarm(shot: TrailerStudio.Shot) {
        val quiet = System.getenv(TrailerStudio.OTHERWISE) != null
        studio.planetarium(
            shot, shot.file + if (quiet) "_b" else "", clock = { NOW }, travels = true,
            zoom = { t -> 1f + (NEAR_THE_SUN - 1f) * eased((t - SWARM.first()[0]) / IN_TO_THE_SUN_S).toFloat() },
            told = if (quiet) Future.Stage.MERCURY_TO_SWARM else null
        ) { t -> inYear(through(SWARM, t)) - NOW }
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
        val clock = { t: Double -> four + Math.floor(t * 1000.0 + A_HAIR_MS).toLong() }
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
