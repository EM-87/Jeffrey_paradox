package com.em87.weirdclock

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Everything on this clock that answers a finger, and the finger that shows it.
 *
 * "Procede también con la ayuda para los gestos, que me da que va a ser un
 * trabajo considerable, son muchas opciones." They are: some fifty, on ten
 * clocks and cards, and nothing on the screen says so of most of them. A list
 * of them in words is a thing nobody reads and that goes on saying what used
 * to be so. This one is a list of what a finger does — see [GestureScript] —
 * to the clock itself — see [GestureStage] — with a line to say what for.
 *
 * Each part is made as the clock's own screen makes it, with the theme, the
 * numerals and the mechanism chosen in the settings, and with nothing on it
 * that is anybody's: what is wound, thrown or marked here stays here.
 */
internal object GestureHelp {

    /** One of them: its name, what it is for, how the clock is to be before it, and how it is made. */
    class Gesture(
        val key: String,
        @StringRes val name: Int,
        @StringRes val words: Int,
        val before: () -> Unit = {},
        val script: GestureScript.() -> Unit
    )

    /** A clock on the stage, how it is put back, and all that can be done to it. */
    class Stand(val view: View, val gestures: List<Gesture>, private val fresh: () -> Unit = {}) {

        /** The clock as it is to be found by [gesture]: nothing left on it of the one before. */
        fun ready(gesture: Gesture) {
            fresh()
            gesture.before()
        }
    }

    /** The parts, as they are named over the stage. */
    enum class Part(@StringRes val title: Int, @DrawableRes val icon: Int) {
        DIAL(R.string.help_part_dial, R.drawable.ic_clock_face),
        DIGITS(R.string.help_part_digits, R.drawable.ic_face_digital),
        SUNDIAL(R.string.help_part_sundial, R.drawable.ic_face_sundial),
        WORLD(R.string.help_part_world, R.drawable.ic_face_globe),
        SKY(R.string.help_part_sky, R.drawable.ic_help_sky),
        WATCHES(R.string.help_part_watches, R.drawable.ic_stopwatch),
        MONTH(R.string.help_part_month, R.drawable.ic_calendar_card),
        ALARMS(R.string.help_part_alarms, R.drawable.ic_alarm_clock),
        SAND(R.string.help_part_sand, R.drawable.ic_hourglass),
        CARDS(R.string.help_part_cards, R.drawable.ic_help_cards);

        /** Made anew, as [prefs] have it, for the clock that has [face] on: one that a widget has lent, or its own. */
        fun stand(context: Context, prefs: SharedPreferences, face: Face = Face.of(prefs)): Stand = when (this) {
            DIAL -> dial(context, prefs)
            DIGITS -> digits(context, prefs)
            SUNDIAL -> sundial(context, prefs)
            WORLD -> world(context, prefs)
            SKY -> sky(context, prefs)
            WATCHES -> HelpWatches(context, prefs).stand()
            MONTH -> month(context, prefs, face)
            ALARMS -> HelpAlarms(context, prefs).stand()
            SAND -> sand(context, prefs)
            CARDS -> HelpCards(context, face).stand()
        }
    }

    /** The parts in the order [face] has them: its own first, for that is the clock being asked about; then how to get about it. */
    fun partsFor(face: Face): List<Part> {
        val own = when (face) {
            Face.ANALOG -> listOf(Part.DIAL, Part.CARDS, Part.WATCHES, Part.ALARMS, Part.MONTH)
            Face.DIGITAL -> listOf(Part.DIGITS, Part.CARDS, Part.WATCHES, Part.ALARMS, Part.MONTH)
            Face.SUNDIAL -> listOf(Part.SUNDIAL, Part.CARDS, Part.SAND, Part.MONTH)
            Face.HEMISPHERE -> listOf(Part.WORLD, Part.SKY, Part.CARDS, Part.WATCHES, Part.ALARMS)
        }
        return own + Part.entries.filter { it !in own }
    }

    fun themeOf(context: Context, prefs: SharedPreferences): ClockTheme =
        ClockThemes.resolve(context, prefs.getString(Prefs.THEME, "midnight"))

    // ------------------------------------------------------------- the dial

    /** A dial dressed as the clock's own is. */
    fun dressed(context: Context, prefs: SharedPreferences): ClockView = ClockView(context).apply {
        theme = themeOf(context, prefs)
        numeralStyle = DialSettings.numerals(prefs)
        dialShape = DialSettings.dialShape(prefs)
        mirrored = prefs.getBoolean(Prefs.MIRROR, false)
        secondMotion = DialSettings.secondMotion(prefs)
        showDigitalReadout = false
    }

    private fun mark(context: Context, @StringRes label: Int, hour: Int, minute: Int, once: Boolean) = DialMark(
        (hour % 12 + minute / 60f) / 12f * 360f, pm = hour >= 12, fromCalendar = once, label = context.getString(label)
    )

    private fun dial(context: Context, prefs: SharedPreferences): Stand {
        val dial = dressed(context, prefs)
        // A gesture on the numerals wants numerals.
        if (dial.numeralStyle == ClockView.NumeralStyle.NONE) dial.numeralStyle = ClockView.NumeralStyle.ARABIC
        val table = HelpCities(context, prefs, dial)
        val dentist = mark(context, R.string.help_example_dentist, 16, 30, once = true)
        dial.alarmMarkers = listOf(mark(context, R.string.help_example_wake, 7, 30, once = false), dentist)
        fun home(hand: ClockView.Hand): () -> (Float) -> Spot = {
            GestureScript.along(dial.spotOfFallen(hand) ?: dial.middle(), dial.middle())
        }
        return Stand(
            table,
            listOf(
                Gesture("hand", R.string.help_hand, R.string.help_hand_words) {
                    drag(1900) { GestureScript.round(dial.middle(), dial.spotOn(dial.handAcross(), 0.68f), 130f) }
                    rest(3300)
                },
                Gesture("mark", R.string.help_mark, R.string.help_mark_words) {
                    tap { dial.spotOf(dentist) }
                    rest(2600)
                },
                Gesture("numeral", R.string.help_numeral, R.string.help_numeral_words) {
                    tap { dial.spotOfNumeral(5) }
                    rest(900)
                    tap { dial.spotOfNumeral(8) }
                    rest(1600)
                    tap { dial.spotOfNumeral(5) }
                    rest(400)
                    tap { dial.spotOfNumeral(8) }
                    rest(900)
                },
                Gesture("size", R.string.help_size, R.string.help_size_words) {
                    pinch(1300, far(dial), near(dial)) { dial.middle() }
                    rest(600)
                    taps(2) { Spot(dial.width * 0.5f, dial.height * 0.62f) }
                    rest(1300)
                },
                Gesture("knock", R.string.help_knock, R.string.help_knock_words) {
                    once(500, GestureScript.Sign.KNOCK) { dial.knockHandsOff() }
                    rest(2300)
                    for (hand in ClockView.Hand.entries) drag(900, home(hand))
                    rest(1200)
                },
                Gesture("cities", R.string.help_cities, R.string.help_cities_words, before = table::come) {
                    // One of them carried to where it is wanted, beside the clock; and the other thrown along over it, that runs into it.
                    drag(1300) { GestureScript.along(table.spotOf(0), Spot(table.width * 0.16f, table.height * 0.43f)) }
                    rest(700)
                    drag(280) {
                        val at = table.spotOf(1)
                        GestureScript.thrown(at, Spot(at.x - table.width * 0.24f, at.y))
                    }
                    rest(3200)
                }
            )
        ) {
            table.go()
            // Its size with it.
            dial.reassembleAll()
            dial.setSelectedHours(emptySet())
        }
    }

    // ----------------------------------------------------------- the digits

    private fun digits(context: Context, prefs: SharedPreferences): Stand {
        val face = DigitalClockView(context)
        val theme = themeOf(context, prefs)
        face.theme = theme
        face.tint = DigitLook.colour(prefs.getString(Prefs.DIGIT_COLOUR, null), theme)
        face.printFace = DigitLook.print(prefs.getString(Prefs.DIGIT_FONT, null))
        face.hour24 = prefs.getBoolean(Prefs.HOUR_24, true)
        face.leadingZero = prefs.getBoolean(Prefs.LEADING_ZERO, true)
        face.ghosts = prefs.getBoolean(Prefs.SEGMENT_GHOSTS, true)
        return Stand(
            face,
            listOf(
                Gesture("roll", R.string.help_roll, R.string.help_roll_words, before = { face.settingMs = HALF_PAST_SEVEN }) {
                    drag(1500) {
                        val at = face.spotOfDrum(1)
                        GestureScript.along(at, Spot(at.x, at.y - face.height * 0.34f))
                    }
                    rest(400)
                    drag(260) {
                        val at = face.spotOfDrum(60)
                        GestureScript.thrown(Spot(at.x, at.y + face.height * 0.1f), Spot(at.x, at.y - face.height * 0.2f))
                    }
                    rest(2000)
                },
                Gesture("bar", R.string.help_bar, R.string.help_bar_words, before = {
                    face.style = DigitStyle.SEGMENT
                    face.pokeable = true
                }) {
                    tap { face.spotOfBar(0) }
                    rest(500)
                    tap { face.spotOfBar(1) }
                    rest(1500)
                    tap { face.spotOfBar(0) }
                    rest(300)
                    tap { face.spotOfBar(1) }
                    rest(900)
                },
                Gesture("bedside", R.string.help_bedside, R.string.help_bedside_words, before = { face.fullScreen = true }) {
                    val middle = { Spot(face.width / 2f, face.height / 2f) }
                    pinch(1100, far(face), near(face), middle)
                    rest(700)
                    pinch(1100, near(face), far(face), middle)
                    rest(900)
                }
            )
        ) {
            face.settingMs = null
            face.fullScreen = false
            face.bedsideZoom = 1f
            face.style = DigitStyle.of(prefs)
            // Which mends the bars put out, too.
            face.pokeable = false
        }
    }

    // ---------------------------------------------------------- the sundial

    private fun sundial(context: Context, prefs: SharedPreferences): Stand {
        val dial = SundialView(context)
        dial.theme = themeOf(context, prefs)
        dial.plate = Sundial.Plate.entries.firstOrNull { it.key == prefs.getString(Prefs.SUNDIAL_PLATE, null) } ?: Sundial.Plate.ROUND
        DayNight.configure(context)
        dial.latitude = if (DayNight.hasFix()) DayNight.latitudeNow() else prefs.getInt(Prefs.SUNDIAL_LATITUDE, 40).toDouble()
        dial.longitude = if (DayNight.hasFix()) DayNight.longitudeNow() else 0.0
        dial.roman = prefs.getBoolean(Prefs.SUNDIAL_ROMAN, true)
        dial.compass = true
        fun sun(ms: Long) = SolarTime.position(dial.latitude, dial.longitude, ms).altitudeDeg
        fun first(so: (Double) -> Boolean): Long {
            val now = TimeKeeper.nowMs()
            return (0..48).map { now + it * 1_800_000L }.firstOrNull { so(sun(it)) } ?: now
        }
        val night = first { it < -14.0 }
        val day = first { it > 20.0 }
        // Which way the pole that is up is, and how high.
        val pole = if (dial.latitude >= 0.0) 0.0 else 180.0
        val high = abs(dial.latitude)
        val middle = { Spot(dial.width / 2f, dial.height / 2f) }
        fun lie(bearing: Double) {
            dial.phoneBearing = bearing
            dial.phoneOrientation = Sighting.lying(bearing)
        }
        return Stand(
            dial,
            listOf(
                Gesture("star", R.string.help_star, R.string.help_star_words, before = {
                    dial.atMs = night
                    dial.phoneOrientation = Sighting.heldTo(pole + ASIDE, READ_AT)
                }) {
                    // Held to be read, then up to the sky, and across to the star.
                    act(4600, GestureScript.Sign.TURNED) {
                        val up = GestureScript.eased((it / 0.55f).coerceAtMost(1f))
                        val over = GestureScript.eased(((it - 0.35f) / 0.65f).coerceIn(0f, 1f))
                        dial.phoneOrientation = Sighting.heldTo(pole + ASIDE * (1.0 - over), READ_AT + (high - READ_AT) * up)
                    }
                    act(3600) { dial.phoneOrientation = Sighting.heldTo(pole, high) }
                },
                Gesture("window", R.string.help_window, R.string.help_window_words, before = { dial.atMs = night }) {
                    pinch(1400, near(dial), far(dial), middle)
                    rest(1000)
                    taps(2) { Spot(dial.width * 0.5f, dial.height * 0.62f) }
                    rest(1300)
                },
                Gesture("turn", R.string.help_turn_stone, R.string.help_turn_stone_words, before = {
                    dial.atMs = day
                    lie(ASIDE)
                }) {
                    act(3600, GestureScript.Sign.TURNED) { lie(ASIDE * (1.0 - GestureScript.eased(it))) }
                    act(2200) { lie(0.0) }
                }
            )
        ) {
            dial.phoneOrientation = null
            dial.phoneBearing = null
            dial.zoom = 1f
        }
    }

    // ------------------------------------------------------------ the world

    private fun world(context: Context, prefs: SharedPreferences): Stand {
        val world = HemisphereView(context)
        world.theme = themeOf(context, prefs)
        world.hourRing = prefs.getBoolean(Prefs.HEMISPHERE_RING, true)
        world.hourNumbers = prefs.getBoolean(Prefs.HEMISPHERE_NUMBERS, true)
        world.stars = prefs.getBoolean(Prefs.HEMISPHERE_STARS, true)
        world.lookUp = HemisphereView.ELSEWHERE
        DayNight.configure(context)
        world.latitude = if (DayNight.hasFix()) DayNight.latitudeNow() else 40.0
        world.longitude = if (DayNight.hasFix()) DayNight.longitudeNow() else 0.0
        world.located = true
        // Down on a pole, where the moon goes round the rim; and from over a place, where the sun does.
        val polar = if (world.latitude >= 0.0) Hemisphere.View.NORTH else Hemisphere.View.SOUTH
        val middle = { Spot(world.width / 2f, world.height / 2f) }
        val inside = { Spot(world.width * 0.64f, world.height * 0.46f) }
        return Stand(
            world,
            listOf(
                Gesture("turn", R.string.help_turn_world, R.string.help_turn_world_words) {
                    drag(1900) { GestureScript.round(middle(), inside(), 140f) }
                    rest(HOME_MS)
                },
                Gesture("spin", R.string.help_spin, R.string.help_spin_words) {
                    drag(340) { GestureScript.round(middle(), inside(), -110f) { it * it } }
                    rest(5600)
                },
                Gesture("moon", R.string.help_moon, R.string.help_moon_words) {
                    drag(2200) { GestureScript.round(middle(), world.spotOfMoon(), -120f) }
                    rest(HOME_MS)
                },
                Gesture("sun", R.string.help_sun, R.string.help_sun_words, before = { world.view = Hemisphere.View.HERE }) {
                    drag(2200) { GestureScript.round(middle(), world.spotOfSun(), 100f) }
                    rest(HOME_MS)
                },
                Gesture("size", R.string.help_world_size, R.string.help_world_size_words) {
                    pinch(1200, near(world), far(world), middle)
                    rest(700)
                    pinch(1200, far(world), near(world), middle)
                    rest(900)
                }
            )
        ) {
            world.view = polar
            world.zoom = Hemisphere.ZOOM_MIN
        }
    }

    // -------------------------------------------------------------- the sky

    /** Nobody to be heard: the sky goes to a chord only where there is somebody to sing it. */
    private object Unheard : SkySong.Singers {
        override fun ready() = Unit
        override fun sing(part: SkySong.Part) = Unit
        override fun rest(holdMs: Long) = Unit
        override fun hush() = Unit
    }

    private fun sky(context: Context, prefs: SharedPreferences): Stand {
        val sky = dressed(context, prefs)
        sky.skyOnly = true
        sky.orreryEnabled = true
        sky.shakeDropEnabled = false
        sky.cometsEnabled = prefs.getBoolean(Prefs.COMETS, false)
        sky.zodiacShown = prefs.getBoolean(Prefs.ZODIAC, false)
        sky.singers = Unheard
        val now = TimeKeeper.nowMs()
        val today = CivilDays.dayOf(now, TimeZone.getDefault().getOffset(now))
        val dentist = context.getString(R.string.help_example_dentist)
        // One of them is on the rim whichever side of the solstice it is.
        sky.orreryBusyDays = mapOf(today + 25 to dentist, today - 25 to dentist)
        val open = { Spot(sky.width * 0.5f, sky.height * 0.5f - sky.currentDialRadius() * 0.93f) }
        return Stand(
            sky,
            listOf(
                Gesture("carry", R.string.help_carry, R.string.help_carry_words) {
                    drag(2600) { GestureScript.round(sky.middle(), sky.spotOf(Orrery.Body.EARTH), -130f) }
                    rest(1600)
                },
                Gesture("throw", R.string.help_throw, R.string.help_throw_words) {
                    drag(380) { GestureScript.round(sky.middle(), sky.spotOf(Orrery.Body.MARS), -75f) { it * it } }
                    rest(1500)
                    tap(open)
                    rest(1400)
                },
                Gesture("name", R.string.help_name, R.string.help_name_words) {
                    tap { sky.spotOf(Orrery.Body.JUPITER) }
                    rest(2000)
                    tap { sky.spotOf(Orrery.Body.SATURN) }
                    rest(2000)
                },
                Gesture("home", R.string.help_home, R.string.help_home_words, before = { sky.standOff(-9_000L * CivilDays.DAY_MS) }) {
                    tap { sky.middle() }
                    rest(3200)
                },
                Gesture("chord", R.string.help_chord, R.string.help_chord_words) {
                    hold(900) { sky.middle() }
                    rest(ChordRoad.LASTS_MS + 1800)
                },
                Gesture("line", R.string.help_line, R.string.help_line_words) {
                    hold(900, open)
                    rest(3800)
                },
                Gesture("far", R.string.help_far, R.string.help_far_words) {
                    repeat(2) { pinch(1000, near(sky), far(sky)) { sky.middle() } }
                    rest(900)
                    tap { sky.spotOfBusyDay() ?: open() }
                    rest(2400)
                },
                Gesture("arrows", R.string.help_arrows, R.string.help_arrows_words) {
                    tap { sky.spotOfArrow(on = true) }
                    rest(1900)
                    hold(2600) { sky.spotOfArrow(on = false) }
                    rest(1400)
                },
                Gesture("ages", R.string.help_ages, R.string.help_ages_words, before = { sky.standInDeepTime(CRATER - 1) }) {
                    rest(600)
                    tap { sky.spotOfArrow(on = true) }
                    rest(6600)
                    tap { sky.spotOnTheRing(GIANT_SUN) }
                    rest(6200)
                },
                Gesture("date", R.string.help_date, R.string.help_date_words) {
                    tap { sky.spotOfDate() }
                    rest(3600)
                }
            )
        ) { sky.standOff(0L) }
    }

    // ------------------------------------------------------------ the month

    private fun month(context: Context, prefs: SharedPreferences, face: Face): Stand {
        val page = CalendarPageView(context)
        page.theme = themeOf(context, prefs)
        page.numeralStyle = DialSettings.numerals(prefs, Prefs.calendarNumeralsKey(face), Prefs.calendarNumeralsDefault(face))
        val monday = prefs.getBoolean(Prefs.WEEK_START_MONDAY, false)
        fun title(x: Float) = Spot(page.width * x, page.height * 0.06f)
        fun week(x: Float) = Spot(page.width * x, page.height * 0.145f)
        val stage = FrameLayout(context).apply { addView(page) }
        val sheet = HelpSheet(context).apply {
            on(stage)
            row.addView(TextView(context).apply {
                setText(R.string.reminder_add)
                textSize = 16f
                setTextColor(context.getColor(R.color.accent))
            })
        }
        page.onDayTap = { day ->
            val date = Calendar.getInstance().apply { set(page.shownYear, page.shownMonth1 - 1, day) }
            sheet.open(SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), Locale.getDefault()).format(date.time))
        }
        return Stand(
            stage,
            listOf(
                Gesture("page", R.string.help_page, R.string.help_page_words) {
                    repeat(2) {
                        drag(420) { GestureScript.along(title(0.72f), title(0.30f)) }
                        rest(900)
                    }
                    tap { title(0.5f) }
                    rest(1400)
                },
                Gesture("year", R.string.help_year, R.string.help_year_words) {
                    pinch(800, far(page) * 0.9f, near(page)) { Spot(page.width * 0.5f, page.height * 0.55f) }
                    rest(1500)
                    tap { page.spotOfMonth(6) }
                    rest(1600)
                },
                Gesture("week", R.string.help_week, R.string.help_week_words) {
                    drag(420) { GestureScript.along(week(0.30f), week(0.72f)) }
                    rest(1500)
                    drag(420) { GestureScript.along(week(0.72f), week(0.30f)) }
                    rest(1400)
                },
                Gesture("day", R.string.help_day, R.string.help_day_words) {
                    // One that is not gone by: a day that is opens nothing,
                    // and from the 29th on the 28th was one of those.
                    tap { page.spotOfDay(maxOf(LAST_DAY_THERE_ALWAYS_IS, Calendar.getInstance().get(Calendar.DAY_OF_MONTH))) }
                    rest(1700)
                }
            )
        ) {
            sheet.shut()
            page.weekStartsMonday = monday
            page.showThisMonth()
        }
    }

    // ------------------------------------------------------------- the sand

    private fun sand(context: Context, prefs: SharedPreferences): Stand {
        val glass = SandHourglassView(context)
        glass.theme = themeOf(context, prefs)
        // The phone is only drawn: which way is down is said by it, and not by the one in the hand.
        glass.watched = false
        var began = 0L
        fun runs() = glass.setTime(SAND_MS, SAND_MS * 6 / 10 - (SystemClock.uptimeMillis() - began))
        return Stand(
            glass,
            listOf(
                Gesture("lean", R.string.help_lean, R.string.help_lean_words) {
                    act(900) { runs() }
                    act(5400, GestureScript.Sign.TURNED) {
                        val a = Math.toRadians(80.0 * sin(it * 2.0 * Math.PI))
                        glass.lean(sin(a).toFloat(), cos(a).toFloat())
                    }
                    act(1500) {
                        glass.lean(0f, 1f)
                        runs()
                    }
                },
                Gesture("stir", R.string.help_stir, R.string.help_stir_words) {
                    fun at(x: Float, y: Float) = Spot(glass.width * x, glass.height * y)
                    act(700) { runs() }
                    drag(1500) { GestureScript.along(at(0.36f, 0.72f), at(0.64f, 0.72f)) }
                    drag(1500) { GestureScript.along(at(0.64f, 0.76f), at(0.38f, 0.70f)) }
                    act(1500) { runs() }
                }
            )
        ) {
            began = SystemClock.uptimeMillis()
            // Turned over first, whatever was left of it: a longer time than it had is a glass filled again.
            glass.setTime(SAND_MS, SAND_MS)
            glass.setTime(SAND_MS, SAND_MS * 6 / 10)
            glass.lean(0f, 1f)
        }
    }

    /**
     * How near two fingers are to each other when they are pinched on [view]:
     * no nearer than Android still takes for a pinch, which is a thing of the
     * hand and is said in millimetres.
     */
    internal fun near(view: View): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_MM, 27f, view.resources.displayMetrics) * 1.06f

    /** And how far when they are parted, on the slant they are held at: just inside the glass. */
    internal fun far(view: View): Float =
        maxOf(0.9f * min(view.width / GestureScript.SLANT_X, view.height / GestureScript.SLANT_Y), near(view) * 1.5f)

    /** The world let go of is back where it was in this. */
    private const val HOME_MS = 4600L

    private const val HALF_PAST_SEVEN = (7 * 60 + 30) * 60_000L

    /** Two minutes and a half of sand, six tenths of it still to fall. */
    private const val SAND_MS = 150_000L

    /** Where the phone is held to before the star is looked for: this far to one side of the north, and with its back this high, as one is held to be read. */
    private const val ASIDE = 46.0
    private const val READ_AT = -42.0

    /** Every month has it, and it is the last to be behind us. */
    private const val LAST_DAY_THERE_ALWAYS_IS = 28

    /** What of all of time is shown to be got to: the rock of the dinosaurs, by an arrow, and the giant Sun, by the ring. */
    private val CRATER = DeepTime.Station.CHICXULUB.place
    private val GIANT_SUN = DeepTime.Station.GIANT.place
}
