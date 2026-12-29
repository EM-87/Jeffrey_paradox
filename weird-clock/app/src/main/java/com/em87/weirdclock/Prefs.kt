package com.em87.weirdclock

object Prefs {
    /**
     * Which kind of clock this is — see [Face].
     *
     * The first question the app asks and, for most people, the last: it
     * decides what the other fifty settings are *about*. Not a switch but
     * an axis, because two more faces are already wanted.
     */
    const val FACE = "pref_face"

    /**
     * Whether the face has been chosen at all.
     *
     * Separate from [FACE] rather than read as "is it unset", because a
     * face that defaults to the dial is not the same fact as a face
     * somebody has picked. The first run has one question to ask and has
     * to know whether it has been answered.
     */
    const val FACE_ASKED = "pref_face_asked"

    /**
     * Whether the visit a widget asked for has ended.
     *
     * A widget pinned to one clock opens the app wearing that clock for
     * the visit — see [MainActivity.EXTRA_SHOW_FACE] — and the request
     * stays with the screen for as long as the system keeps it, through
     * every rebuild and through the app being thrown away and brought
     * back. So that the visit is over has to be kept somewhere that
     * outlives all of those, which is here. Not a setting: nothing shows
     * it and a backup does not carry it.
     */
    const val VISIT_OVER = "pref_visit_over"

    /** By how much the hidden clock's size was put right, for a phone that does not know its own — see [ElectronActivity]. */
    const val ELECTRON_FIT = "pref_electron_fit"

    /**
     * How many times the volume keys have been shown working a watch, and
     * whether they have been used on one — see [VolumeKeysHint]. Not
     * settings: what somebody has been shown, and what they know.
     */
    const val VOLUME_HINTS = "pref_volume_hints"
    const val VOLUME_KEYS_KNOWN = "pref_volume_keys_known"

    /**
     * How the digits are made: lit segments, flip cards, or rollers.
     *
     * A digital clock has no hands to grab, and two of these three are
     * mechanisms you can put a finger on — a stack of cards is flicked and
     * a wheel is turned. That is where the gesture for setting a time
     * comes from; see [Prefs.DIGIT_STYLE]'s use in the setting rows.
     */
    const val DIGIT_STYLE = "pref_digit_style"
    const val DIGITS_SEGMENT = "segment"

    /**
     * The colour the digits are lit in, or the theme's own; and the face
     * the mechanisms made of type are printed in. See [DigitLook], which
     * holds the lists and what each name means on a dark face and a pale
     * one.
     */
    const val DIGIT_COLOUR = "pref_digit_colour"
    const val DIGIT_FONT = "pref_digit_font"

    /**
     * How large two fingers have made the clock that has the screen to
     * itself, as a share of the size it would lay itself out at. Not a
     * row anywhere: it is set on the glass. See
     * [DigitalClockView.bedsideZoom].
     */
    const val BEDSIDE_ZOOM = "pref_bedside_zoom"

    /**
     * How far the world is opened out beside the solar system, on a
     * phone lying on its side: the one size the two of them share. See
     * [Desk]. Kept, where the world's own zoom is not: that is leaning
     * in to look, and this is how a clock on a desk has been set up.
     */
    const val DESK_ZOOM = "pref_desk_zoom"

    /**
     * And what that is now kept as: how large the world is, as a share of
     * the shorter side of its half — see [Desk]. The zoom it replaces
     * meant the world without its ring; one written down before is read
     * that way once, and kept as this.
     */
    const val DESK_SHARE = "pref_desk_share"

    /**
     * Which of the dial's three stands its stage was left at on a phone on
     * its side — see [Stage] — the month beside it, the dial alone, or the
     * alarms beside it: where it stands next time.
     */
    const val EXHIBIT_STAND = "pref_exhibit_stand"

    /**
     * The plainest one: the phone's own type, at whatever size fits.
     *
     * Everything else on this face is an object — bars behind a mask, a
     * card on a hinge, a drum in a window — and every one of them is a
     * machine somebody has to look at twice. This is the clock for
     * somebody who wants to know what time it is, and it belonged here
     * from the start.
     */
    const val DIGITS_PLAIN = "plain"
    const val DIGITS_CARD = "card"
    const val DIGITS_ROLLER = "roller"

    /** Rome and the calculator, on one panel — see [CometPanel]. */
    const val DIGITS_COMET = "comet"
    const val DIGITS_LUMITIME = "lumitime"

    /**
     * The alphabet the numbers were written in, which is not a setting any
     * more — see [DigitScript].
     *
     * The key is still read, and only read: somebody who chose Rome has
     * the panel stored here rather than on the mechanism's own key, and
     * [DigitStyle.of] is what turns that back into the clock they had.
     */
    const val DIGIT_SCRIPT = "pref_digit_script"
    const val SCRIPT_ARABIC = "arabic"
    const val SCRIPT_ROMAN = "roman"
    const val SCRIPT_YAUTJA = "yautja"
    const val SCRIPT_COMET = "comet"

    /**
     * The two above, merged — see [DigitScript.ROMAN_COMET].
     *
     * The old two keys are kept rather than deleted, because they are
     * still written down in the settings of every phone that had either
     * of them chosen. [DigitScript.of] reads them and lands on this.
     */
    const val SCRIPT_ROMAN_COMET = "roman_comet"

    /** Twenty-four hours, or twelve with the sun and the moon beside them. */
    const val HOUR_24 = "pref_hour_24"

    /** Whether a single-figure hour is written with a nought in front. */
    const val LEADING_ZERO = "pref_leading_zero"

    /** Whether the colon blinks with the seconds, as a cheap clock's does. */
    const val BLINK_COLON = "pref_blink_colon"

    /**
     * How thick a bar is on the lit displays.
     *
     * A real display's segments are a stamped shape and the pen that
     * stamps them is a decision somebody made once. Three of them here,
     * because the difference between a hairline readout and a heavy one is
     * the difference between a laboratory instrument and an alarm clock.
     */
    const val SEGMENT_WEIGHT = "pref_segment_weight"
    const val WEIGHT_HAIRLINE = "hairline"
    const val WEIGHT_NORMAL = "normal"
    const val WEIGHT_HEAVY = "heavy"

    /**
     * Whether the unlit bars are drawn faintly behind the lit ones.
     *
     * On, because that ghost is the thing that says there is a mechanism
     * here rather than a picture of a number — and off for anybody who
     * wants the time and not the machine.
     */
    const val SEGMENT_GHOSTS = "pref_segment_ghosts"

    /**
     * Whether a bar can be poked out with a finger.
     *
     * Off. This app has always let you knock the hands off a dial and a
     * display with a dead segment is the same joke on the same object, but
     * somebody who chose digits chose them for clarity and a clock that
     * starts lying because a sleeve brushed it is not that.
     */
    const val POKE_SEGMENTS = "pref_poke_segments"

    const val HOURS_PRESET = "pref_hours_preset"
    const val HOURS_CUSTOM = "pref_hours_custom"
    const val NUMERALS = "pref_numerals"
    const val MIRROR = "pref_mirror"
    const val THEME = "pref_theme"
    const val SHOW_DATE = "pref_show_date"

    /**
     * The day of the week, beside the date.
     *
     * The one thing about today a number cannot tell you: 27/08 says
     * nothing until you have counted. Every digital clock ever built has
     * it and this one did not — see [Weekday], which also decides what
     * language it is in, because the three scripts are three different
     * claims about what kind of clock this is.
     */
    const val SHOW_WEEKDAY = "pref_show_weekday"

    /**
     * Whether a face made of digits counts seconds.
     *
     * Its own answer, and not the dial's. The two shared one for five
     * versions on the argument that the question was never about a hand —
     * it was about whether this clock counts that far — and that argument
     * is good until somebody owns both faces. Turning the seconds off on
     * a digital clock then took the second hand off the dial as well, and
     * the only row that did it was two screens deep on the *other* face,
     * called "Second hand". That is not one question asked twice, it is
     * two questions with one answer between them.
     */
    const val DIGITAL_SECONDS = "pref_digital_seconds"

    /** And whether they are half as tall as the rest — see [DigitalClockView.smallSeconds]. */
    const val SECONDS_SMALL = "pref_seconds_small"

    /**
     * Whether the digits beep as each second goes by.
     *
     * The dial has its tick, which is the sound of a mechanism and was
     * taken off this face for that reason: a screenful of digits ticking
     * like an escapement is a costume. What a clock made of digits does
     * make, when it makes anything, is a beep — short, soft, and off
     * unless somebody asks for it, because a sound every second is
     * company to the person who wanted it and a tap dripping to everybody
     * else in the room.
     */
    const val DIGITAL_BEEP = "pref_digital_beep"

    /**
     * How loud the digits' beep is, and the dial's tick: a slider each,
     * nought to a hundred, in decibels — see [Ticker.volume]. Two, and
     * apart: the beep was sometimes too quiet, and turning it up is no
     * business of the dial's.
     */
    const val BEEP_VOLUME = "pref_beep_volume"
    const val TICK_VOLUME = "pref_tick_volume"

    /**
     * And how often the beep is, once every one to ten seconds, and
     * whether it is one note or two — see [Ticker.beepsAt].
     */
    const val BEEP_EVERY = "pref_beep_every"
    const val BEEP_TWICE = "pref_beep_twice"

    /**
     * Whether the flip cards are heard as they turn, and how loud — see
     * [FlipSound]. On by itself, unlike the beep and the tick: it is not a
     * sound added to the clock but the sound its mechanism makes, once a
     * minute, and only on the mechanism that is cards. Its own slider, as
     * the other two have theirs.
     */
    const val FLIP_SOUND = "pref_flip_sound"
    const val FLIP_VOLUME = "pref_flip_volume"

    /**
     * Whether the blinking colon breathes instead of blinking.
     *
     * The same second, spent differently: a blink is a square wave and
     * this is a swell. It hangs off the blink rather than standing beside
     * it because it is not a third thing — it is how the blink is done.
     */
    const val COLON_BREATHES = "pref_colon_breathes"

    /**
     * How long one blink, or one breath, took when it was a list: half a
     * second, one or two, as milliseconds in a string. Kept only to carry
     * whoever chose from it over to [COLON_TENTHS] — see
     * [DigitalReadout.carryBlink].
     */
    const val COLON_PERIOD = "pref_colon_period"

    /**
     * How long one blink, or one breath, takes, in tenths of a second: a
     * slider from half a second to ten, as wide as the one for the
     * seconds between beeps — "igual que hay un slider absurdamente amplio
     * para seconds between beeps, haz otro igual". A second is what a
     * cheap clock does and is the default; two is a slow pulse that reads
     * as breathing rather than as a fault.
     */
    const val COLON_TENTHS = "pref_colon_tenths"

    /**
     * The next alarm, on the face.
     *
     * Standard equipment: a watch has a flag, a lock screen has the time
     * itself. What it answers is not "when is my alarm" — that is what the
     * alarm list is for — it is "did I actually set one", which is the
     * question somebody asks at midnight with the light off.
     */
    const val SHOW_NEXT_ALARM = "pref_next_alarm"

    /**
     * What survives when the clock takes the whole screen.
     *
     * A bedside clock is a clock and nothing else — that is what makes it
     * worth standing a phone on its side for — and a screen with the
     * seconds counting and a date under them is the card again, only
     * bigger. Both default to off, because "full screen" was asked for as
     * a way of getting rid of things.
     */
    const val BEDSIDE_SECONDS = "pref_bedside_seconds"
    const val BEDSIDE_DATE = "pref_bedside_date"

    /**
     * Whether this clock is allowed to ask what the weather is doing.
     *
     * Off, and one of only two settings in this app that turn a network on;
     * the other is [IFTTT], which pushes rather than asks. Everything else
     * here works with the phone in a drawer; this one asks three public
     * forecast services about a location rounded to about a kilometre,
     * thirty minutes apart, and reads nothing back but numbers.
     *
     * A switch rather than a permission prompt because there is no prompt
     * to have — the internet is granted at install without asking — so the
     * only honest place to put the question is here, with the answer
     * defaulting to no. See [WeatherStore].
     */
    const val WEATHER = "pref_weather"

    /**
     * Whether the clock may look at the phone's own calendar — see
     * [AgendaStore].
     *
     * Off, and the only setting in this app behind a *permission* rather
     * than behind a switch alone. What is on the other side of it is a
     * list of where somebody will be and who with, so the rules are narrow
     * and stated: read only, never written down, never in a backup, and
     * nothing anywhere that could send one of these anywhere.
     */
    const val AGENDA = "pref_agenda"

    /**
     * Whether this clock is allowed to tell the rest of the house what it
     * is doing — see [Ifttt].
     *
     * Off, and the second setting here that turns a network on. Different
     * from the weather in the direction that matters: the weather *asks*
     * and this one *pushes*, so a mistake here happens in somebody's
     * living room rather than on their screen.
     */
    const val IFTTT = "pref_ifttt"

    /**
     * The webhook key, which is a secret and is kept out of every backup.
     *
     * A backup is a plain file in a folder somebody chose, and a key in it
     * is a key anybody who reads that file can fire the house with. So it
     * is not stored with the other settings: it is kept in the
     * preferences file that stays on this phone, [PhoneOnly.FILE], which
     * Android's backup and transfer to a new phone are both told to leave
     * out, and it is on [Backup]'s skip list as well. The settings row says
     * out loud that it will need typing again on a new phone — a silent gap
     * being the one outcome worse than either.
     */
    const val IFTTT_KEY = "pref_ifttt_key"

    /** How many minutes before an alarm the house is told it is coming. */
    const val IFTTT_LEAD = "pref_ifttt_lead"

    /** Whether the home-screen clock widget carries the date. */
    const val WIDGET_DATE = "pref_widget_date"

    /** Whether the countdown widget writes its time in the phone's type. */
    const val WIDGET_SAND_PLAIN = "pref_widget_sand_plain"

    /**
     * Whether the hourglass widget is a bar of digits rather than sand.
     *
     * Its own answer and not the app's. It used to follow the face, so an
     * hourglass on the home screen turned into a progress bar because
     * somebody had changed the clock inside the app — a widget changing
     * shape for a reason nobody can see from the home screen.
     */
    val widgetHourglassDigits: String get() = WidgetKind.HOURGLASS.pref("digits")

    // ------------------------------------------------------- the sundial

    /**
     * Which of the three instruments the sundial is.
     *
     * Not a skin: a plate on the ground, a plate on a wall and a plate
     * parallel to the equator are three different objects with three
     * different formulae, and the one thing they have in common is the
     * style being parallel to the earth's axis. See [Sundial].
     */
    const val SUNDIAL_KIND = "pref_sundial_kind"

    /** And the shape of the stone, which is the only cosmetic choice. */
    const val SUNDIAL_PLATE = "pref_sundial_plate"

    /**
     * Whether the latitude comes from the phone or from the slider.
     *
     * It has to be settable by hand. A sundial without a latitude is a
     * fan of lines that means nothing, and a face that says "no fix" is a
     * face that does not work indoors, on a plane, or for anybody who
     * will not give a clock their location.
     */
    const val SUNDIAL_LATITUDE_FIXED = "pref_sundial_latitude_fixed"
    const val SUNDIAL_LATITUDE = "pref_sundial_latitude"

    /** Whether the phone is the dial, with an arrow to point it by. */
    const val SUNDIAL_COMPASS = "pref_sundial_compass"

    /** How large two fingers left it — see [SundialView.zoom]. */
    const val SUNDIAL_ZOOM = "pref_sundial_zoom"

    /** The Latin motto round the rim, and the half-hour marks. */
    const val SUNDIAL_MOTTO = "pref_sundial_motto"
    const val SUNDIAL_HALVES = "pref_sundial_halves"

    /** And whether the hours are cut in Roman numerals, as they were. */
    const val SUNDIAL_ROMAN = "pref_sundial_roman"



    /**
     * Whether the weather glass and the thermometer stand under the plate.
     *
     * A garden dial was rarely on its own: the pedestal carried these two
     * as well, because between them the three answered the three questions
     * somebody stepping outside actually had. Off unless asked for, and
     * dead anyway until the weather switch is on, since there is nothing
     * for a needle to point at until then — see [WeatherGlass].
     *
     * It was on by default for as long as there has been a pedestal, and
     * the owner of the plate asked for it not to be: a sundial is a plate
     * and a shadow, and two brass dials under it are a thing to be added
     * by somebody who wants them.
     */
    const val SUNDIAL_GLASS = "pref_sundial_glass"

    /**
     * Whether the plate carries a second shadow, for the clock's time.
     *
     * A sundial tells the sun's time and the phone in your pocket tells
     * the zone's, and the two are seldom the same: the equation of time
     * is a quarter of an hour either way, the width of a zone is an hour
     * across, and summer time is another whole hour on top. The second
     * shadow, a blue one, lies where the first would if the sun kept the
     * clock's time, so the gap between the two is all of that at a
     * glance. Off unless asked for: one shadow is what a dial has.
     */
    const val SUNDIAL_CIVIL_SHADOW = "pref_sundial_civil_shadow"

    /**
     * Whether the home-screen sundial hangs on a wall or lies on the
     * ground.
     *
     * The two projections, and only those: a widget is a picture and the
     * dial you point at the sun is a thing you hold. Its own key rather
     * than the app's, because the plate in the garden and the plate on
     * the home screen are two different objects and there is no reason
     * they should be the same one.
     */
    const val WIDGET_SUNDIAL_WALL = "pref_widget_sundial_wall"

    // ---------------------------------------------------- the hemisphere

    /** Which pole the world is being looked at over, or whether it is a ball. */
    const val HEMISPHERE_VIEW = "pref_hemisphere_view"

    /**
     * Where the sun is pinned, in degrees anticlockwise from the right.
     *
     * The right is where it belongs and is the default: the world is read
     * left to right, so a sun on the right is the afternoon side and the
     * dot climbs towards it all morning. It is a preference because
     * somebody who wants noon at the top is not wrong, they are just
     * thinking of a clock.
     */
    const val HEMISPHERE_SUN_AT = "pref_hemisphere_sun_at"

    /**
     * Whether the phone points at the sun instead of the setting above.
     *
     * The other way of using this face. Nailed down, the sun sits where
     * the row above puts it and the dot is read against it. Pointed, the
     * phone is held flat and turned until the picture agrees with the sky
     * — and then the lit half of the world is the half the light is
     * really coming from, and the dot is standing where you are standing,
     * facing the way you are facing. See [Hemisphere.sunAtFrom].
     */
    const val HEMISPHERE_COMPASS = "pref_hemisphere_compass"

    /** The ring of hours round the world, and the numbers on it. */
    const val HEMISPHERE_RING = "pref_hemisphere_ring"
    const val HEMISPHERE_NUMBERS = "pref_hemisphere_numbers"

    /**
     * The two lights on the rim, and what is armed.
     *
     * The sun's switch is not a cosmetic one: it is the only thing drawn
     * outside the world, so turning it off is what lets the world open to
     * the edge of the screen.
     */
    const val HEMISPHERE_SUN = "pref_hemisphere_sun"
    const val HEMISPHERE_MOON = "pref_hemisphere_moon"

    /**
     * Whether the dark side wears the moon's light — see [Moonlight]. Its
     * own switch, on by default, and not behind the weather or the night
     * lights: it costs no data, it comes from the ephemeris alone.
     */
    const val HEMISPHERE_MOONLIGHT = "pref_hemisphere_moonlight"

    /** Whether the stars that are behind the world are seen there, and the moon when it goes by — see [SkyBehind]. */
    const val HEMISPHERE_STARS = "pref_hemisphere_stars"
    const val HEMISPHERE_ALARMS = "pref_hemisphere_alarms"

    /**
     * Whether the globe wears the satellite's clouds.
     *
     * NASA publish one complete true-colour photograph of the earth a day,
     * free and keyless, and this is the switch that puts it on the world.
     * On by default and dead until the weather switch is on, because it is
     * the largest thing this app ever downloads — see [CloudStore].
     */
    const val HEMISPHERE_CLOUDS = "pref_hemisphere_clouds"

    /**
     * Which clouds those are: the daily photograph's, a day or two old,
     * the hour's, read off the weather satellites, or a day's photograph
     * itself in place of the map — see [SatelliteClouds.Kind]. A second row and not a third position of
     * the switch, so that a phone that had the clouds on has them on,
     * and the ones it had.
     */
    const val HEMISPHERE_CLOUDS_KIND = "pref_hemisphere_clouds_kind"

    /**
     * Which of last night's lights the globe wears: none, the clean
     * Black Marble, the raw night as the sensor saw it, or both with the
     * difference picked out — see [NightLights.Mode].
     */
    const val HEMISPHERE_LIGHTS = "pref_hemisphere_lights"
    const val DATE_FORMAT = "pref_date_format"

    /**
     * Day first or month first — see [DateShape].
     *
     * A different question from the one above, and the one people actually
     * come looking for: "date format" is how it is *spelled* (digits, words
     * or Roman numerals), and this is which of the two numbers means what.
     * They were one row, which is why the wrong one kept being opened.
     */
    const val DATE_ORDER = "pref_date_order"

    /**
     * Whether the sky token tracks the moon's phase.
     *
     * The token is on the dial for this or for the weather, which is
     * drawn round it and is what is behind it — see [WEATHER]. With this
     * on it is the sun by day and the moon with its phase by night; with
     * only the weather on, the moon is a plain disc.
     */
    const val MOON_PHASE = "pref_moon_phase"

    /**
     * The solar system behind the dial's sky token, when there was one.
     *
     * Not read any more and not on any menu. The token is the weather's
     * door now, and the solar system is a card of its own on the face
     * that is a picture of the earth, where it needs no switch. The name
     * stays because phones and restore points have it written down.
     */
    const val ORRERY = "pref_orrery"

    /**
     * The twelve signs, written round the year ring beside the months.
     *
     * A sub-setting of [ORRERY], and one that knows what century it is in:
     * the signs are a Babylonian invention and the ring can be wound back
     * past them, where drawing them would be the dial claiming something
     * about the sky that nobody had thought of yet.
     */
    const val ZODIAC = "pref_zodiac"

    /**
     * Whether the planets sing while they are turned — see [SkySong] — and
     * how loud. On until it is switched off, as the cards are: it is only
     * heard under a finger, and nobody finds a thing that is off.
     */
    const val SKY_SONG = "pref_sky_song"
    const val SKY_SONG_VOLUME = "pref_planets_volume"

    /** What that was called while it started twenty higher, and where. */
    const val SKY_SONG_VOLUME_WAS = "pref_sky_song_volume"
    private const val SKY_SONG_STARTED_AT = 85

    /**
     * "Me lo bajas un poco, que es un sonido algo estridente": it starts
     * lower than it did. A slider writes down where it is as soon as it is
     * looked at, so where it used to start is nobody's choice and is left
     * behind; anywhere else is where somebody put it, and it stays there.
     */
    fun songVolumeCarriedOver(prefs: android.content.SharedPreferences) {
        if (!prefs.contains(SKY_SONG_VOLUME_WAS)) return
        val was = prefs.getInt(SKY_SONG_VOLUME_WAS, SKY_SONG_STARTED_AT)
        val next = prefs.edit().remove(SKY_SONG_VOLUME_WAS)
        if (was != SKY_SONG_STARTED_AT && !prefs.contains(SKY_SONG_VOLUME)) next.putInt(SKY_SONG_VOLUME, was)
        next.apply()
    }

    /**
     * The imagined future past the year three thousand — see [Future]. On
     * unless turned off: the game only starts for somebody who winds the
     * sky that far, and whoever does is looking for something.
     */
    const val ORRERY_FUTURE = "pref_orrery_future"

    /** The row that takes the sky to the beginning of everything — see [DeepTime]. Nothing is kept under it. */
    const val ALL_OF_TIME = "pref_all_of_time"

    /** Which of its works have been told of, a bit each — see [FutureLog]. Not a setting. */
    const val FUTURE_SEEN = "pref_future_seen"

    /** The row that opens the page with all of those together — see [FutureCatalogue]. */
    const val FUTURE_WORKS = "pref_future_works"

    /**
     * How the month page writes its days.
     *
     * Its own answer rather than the dial's. They were one setting, which
     * is two different questions sharing a row: Roman numerals are a fine
     * thing to have on a clock face, and a grid of thirty-one of them is a
     * puzzle rather than a calendar.
     */
    const val CALENDAR_NUMERALS = "pref_calendar_numerals"

    /**
     * The same question on the two other faces that have a month page,
     * each with an answer of its own.
     *
     * It was one answer for all three, and its owner wanted the page
     * under the sundial in Roman numerals without the dial's turning
     * Roman with it. Three clocks on one phone are three objects: what
     * is cut under a stone plate has no say in what is printed behind a
     * watch. [CALENDAR_NUMERALS] itself is the dial's now, since that is
     * whose it has been on every phone that ever set it.
     *
     * The digits' starts as whatever the one answer was — see
     * [calendarNumeralsCarriedOver] — and the sundial's starts Roman,
     * which is what a page under a sundial would have been written in.
     */
    const val CALENDAR_NUMERALS_DIGITAL = "pref_calendar_numerals_digital"
    const val CALENDAR_NUMERALS_SUNDIAL = "pref_calendar_numerals_sundial"

    /** Which of the three a face's month page reads. */
    fun calendarNumeralsKey(face: Face): String = when (face) {
        Face.DIGITAL -> CALENDAR_NUMERALS_DIGITAL
        Face.SUNDIAL -> CALENDAR_NUMERALS_SUNDIAL
        else -> CALENDAR_NUMERALS
    }

    /** And how each starts, on a phone that has never been asked. */
    fun calendarNumeralsDefault(face: Face): String =
        if (face == Face.SUNDIAL) NUMERALS_ROMAN else NUMERALS_ARABIC

    /**
     * Puts the pedestal's switch back to where it starts, once.
     *
     * The two instruments started on, and a switch on a settings screen
     * writes down where it starts the first time the screen is opened —
     * so on every phone that had opened the second screen they were
     * written down as wanted, by nobody. Starting them off changed
     * nothing on those phones. Whoever really wants them asks once more.
     */
    fun pedestalAskedAgain(prefs: android.content.SharedPreferences) {
        if (prefs.getBoolean(PEDESTAL_ASKED_AGAIN, false)) return
        prefs.edit().remove(SUNDIAL_GLASS).putBoolean(PEDESTAL_ASKED_AGAIN, true).apply()
    }

    /**
     * Whether the pedestal's switch has been put back once — see
     * [pedestalAskedAgain].
     */
    const val PEDESTAL_ASKED_AGAIN = "pref_pedestal_asked_again"

    /**
     * Hands the digits' month page the answer all three used to share,
     * once, on a phone that had given one: somebody who chose Roman days
     * for the page behind the digits still has them. Not the sundial's,
     * which starts Roman whatever was chosen for the other two — that it
     * should is what the split was asked for.
     *
     * And a page left with no numerals, which was on its list as it is on
     * the dial's and was drawn in ordinary ones, is given those: with
     * nothing on the list to match it, its row would say nothing.
     */
    fun calendarNumeralsCarriedOver(prefs: android.content.SharedPreferences) {
        for (key in listOf(CALENDAR_NUMERALS, CALENDAR_NUMERALS_DIGITAL, CALENDAR_NUMERALS_SUNDIAL)) {
            if (prefs.getString(key, null) == NUMERALS_NONE) prefs.edit().putString(key, NUMERALS_ARABIC).apply()
        }
        if (prefs.contains(CALENDAR_NUMERALS_DIGITAL)) return
        val shared = prefs.getString(CALENDAR_NUMERALS, null) ?: return
        prefs.edit().putString(CALENDAR_NUMERALS_DIGITAL, shared).apply()
    }

    /**
     * The comets, drawn on the solar system.
     *
     * A sub-setting of [ORRERY] and off by default, because four long thin
     * ellipses cross every ring on the dial and somebody who turned the
     * planets on wanted planets. On, they are the only thing on this dial
     * drawn to a shape rather than to a diagram — see [Comets].
     */
    const val COMETS = "pref_comets"

    /**
     * Shadows under the hands, cast by the real sun — see [HandShadow].
     *
     * Off by default. It is a joke about the clock being an object lying
     * flat in the sun with twelve pointing north, and how long the shadows
     * get depends on how far up the sun climbs where you are, which is why
     * it wants the same coarse location fix the sunrise arithmetic uses.
     */
    const val HAND_SHADOWS = "pref_hand_shadows"

    /** The lamp overhead seen in the watch glass, moving as the phone is tilted — see [Glint]. Off by default. */
    const val GLASS_GLINT = "pref_glass_glint"

    /** The dial gone soft, as Dalí's watches are, on the day he died and in the heat — see [SoftWatch]. On by default. */
    const val SOFT_WATCH = "pref_soft_watch"

    /** The row under it that says what the light sensor is and reads — see [LightSensor]; nothing is kept under it. */
    const val LIGHT_SENSOR = "pref_light_sensor"

    /** When the light sensor last saw light, wall-clock milliseconds — see [LightSensor]. */
    const val LIGHT_SEEN_AT = "pref_light_seen_at"

    /**
     * Set when the phone refused an exact alarm and the app had to fall
     * back to a one-minute window.
     *
     * Not a setting — a finding. Nothing writes it but [AlarmScheduler].
     */
    const val EXACT_DENIED = "pref_exact_denied"

    /** Whether the warning above has already been shown once. */
    const val EXACT_WARNED = "pref_exact_warned"
    const val ALARM_MARKERS = "pref_alarm_markers"
    const val MINUTE_HAND = "pref_minute_hand"
    const val SECOND_HAND = "pref_second_hand"
    /** The switch [SECOND_MOTION] replaced: on was the sweep. Read only to carry it over. */
    const val SMOOTH_SECONDS = "pref_smooth_seconds"

    /**
     * How the second hand moves: a jump on each second, as a quartz
     * movement's does; eight short steps a second, as a mechanical
     * calibre's does at 28 800 vibrations an hour; or a sweep.
     */
    const val SECOND_MOTION = "pref_second_motion"
    const val SECOND_MOTION_TICK = "tick"
    const val SECOND_MOTION_CALIBRE = "calibre"
    const val SECOND_MOTION_SMOOTH = "smooth"

    /**
     * Writes the old sweep switch's answer as [SECOND_MOTION], once, and
     * drops the switch: somebody who had the sweep on has the sweep in the
     * list that replaced it, and the list shows it.
     */
    fun secondMotionCarriedOver(prefs: android.content.SharedPreferences) {
        if (prefs.contains(SECOND_MOTION) || !prefs.contains(SMOOTH_SECONDS)) return
        val smooth = prefs.getBoolean(SMOOTH_SECONDS, false)
        prefs.edit()
            .putString(SECOND_MOTION, if (smooth) SECOND_MOTION_SMOOTH else SECOND_MOTION_TICK)
            .remove(SMOOTH_SECONDS)
            .apply()
    }
    const val FAST_HAND = "pref_fast_hand"
    const val TOUCH_HANDS = "pref_touch_hands"
    const val PINCH_ZOOM = "pref_pinch_zoom"
    const val SHAKE_DROP = "pref_shake_drop"
    const val DIAL_SCALE = "pref_dial_scale"
    const val BELLS = "pref_bells"
    const val BELL_STYLE = "pref_bell_style"
    const val BELLS_BACKGROUND = "pref_bells_background"
    const val BELL_PRIORITY = "pref_bell_priority"

    /**
     * Whether the background bells are registered as an alarm clock.
     *
     * The one kind of alarm nothing on the phone may defer — and the one
     * the lock screen announces as the next alarm, which on a phone whose
     * alarm clock this app is would show every passing hour in place of
     * tomorrow morning. Off by default for that reason, and offered for
     * the phones whose makers' battery policies defer everything else.
     */
    const val BELLS_AS_ALARM = "pref_bells_as_alarm"

    /**
     * The instant the last background strike was armed for, in wall-clock
     * milliseconds, and how late the phone delivered it — this one and
     * the worst so far.
     *
     * Findings, not settings, like [EXACT_DENIED]: nothing writes them but
     * [BellService], and the settings row reads them out so a strike
     * heard two minutes late is a number and not an argument.
     */
    const val BELL_LAST_DUE = "pref_bell_last_due"
    const val BELL_LAST_LATE_MS = "pref_bell_last_late_ms"
    const val BELL_WORST_LATE_MS = "pref_bell_worst_late_ms"
    /**
     * The old half-hour switch. Read only to work out what somebody
     * updating from a build that had it was already using; nothing writes
     * it any more.
     */
    const val HALF_HOUR = "pref_half_hour"

    /** How much of the hour the bells mark: the hour, the half, or quarters. */
    const val BELL_MARKS = "pref_bell_marks"
    const val TICKING = "pref_ticking"

    /**
     * Which surface the clock's shadow falls on.
     *
     * The whole engine rests on a conceit about where the clock is, and
     * until now there was only one: lying flat on the ground with twelve
     * pointing north. A wall clock is the other half of the world's
     * clocks and casts a quite different shadow — the light comes at the
     * face rather than across it, and the sun going behind the wall puts
     * the shadow out altogether.
     */
    const val SHADOW_SURFACE = "pref_shadow_surface"
    const val SHADOW_GROUND = "ground"
    const val SHADOW_WALL = "wall"

    /**
     * How many marks the dial carries, and whether the minute ticks are
     * among them.
     *
     * Twelve, six, four, none. The middle rung was asked for as eight and
     * is six, because eight marks do not fall on the hours of a twelve-hour
     * dial: twelve over eight is one and a half, so a mark would have to
     * land halfway between two numerals, and the mark would then be
     * pointing at nothing. Six is the next count down that still divides
     * twelve — and it divides twenty-four as well, so the ladder is exact
     * on both faces the app draws.
     */
    const val DIAL_MARKS = "pref_dial_marks"
    const val MARKS_12 = "12"
    const val MARKS_6 = "6"
    const val MARKS_4 = "4"
    const val MARKS_NONE = "none"
    const val MINUTE_MARKS = "pref_minute_marks"

    /** Whether the little world clocks carry second hands of their own. */
    const val WORLD_SECONDS = "pref_world_seconds"

    /**
     * How opaque the clock widget is drawn, as a percentage.
     *
     * On the home screen and not in the app's settings, because it is a
     * decision you make while looking at the wallpaper behind it.
     */
    const val WIDGET_ALPHA = "pref_widget_alpha"

    /**
     * And one for each of the other two widgets.
     *
     * Their own keys rather than the clock's, so that the solar system can
     * be a ghost on the home screen while the clock beside it is solid.
     * Three sliders moving one number would be three lies.
     */
    const val WIDGET_ALPHA_ORRERY = "pref_widget_alpha_orrery"
    const val WIDGET_ALPHA_HOURGLASS = "pref_widget_alpha_hourglass"

    /**
     * The folder the user has given the app to keep restore points in, as
     * a persisted tree URI, or blank if nobody has been asked yet.
     */
    const val BACKUP_FOLDER = "pref_backup_folder"

    /** When the last restore point was written. */
    const val BACKUP_AT = "pref_backup_at"
    const val TEST_BELLS = "pref_test_bells"

    /** The last night of the year: snow, grapes and the bells of the Puerta del Sol — see [NewYear]. On by default. And the row that has it rehearsed; nothing is kept under it. */
    const val NEW_YEAR = "pref_new_year"
    const val NEW_YEAR_REHEARSE = "pref_new_year_rehearse"
    // Legacy single-alarm keys, kept only for migration to AlarmStore.
    const val ALARM_ENABLED = "pref_alarm_enabled"
    const val ALARM_TIME = "pref_alarm_time"
    const val ADVANCED = "pref_advanced"
    // The "put everything back" row and its two flags are gone: it is a
    // button on the dial now, opposite the gear, and a button on the dial
    // needs nothing written down to know whether to be there.
    const val TIME_SPEED = "pref_time_speed"
    const val SOLAR_TIME = "pref_solar_time"

    /**
     * Where the clock works from, which is most days home: in the file that
     * stays on this phone — see [Whereabouts.remember] — and not with the
     * rest of these.
     */
    const val LAST_LONGITUDE = "pref_last_longitude"
    const val LAST_LATITUDE = "pref_last_latitude"

    /**
     * How alarm and event marks are coloured: [DayNight.MARKS_CLOCK] by the
     * dial's two turns, [DayNight.MARKS_SUN] by the real sun. A new key,
     * not the old boolean one — reading a stored boolean as a string throws.
     */
    const val MARK_COLORS = "pref_mark_colors"

    /** Whether the location prompt has already been shown once. */
    const val LOCATION_ASKED = "pref_location_asked"

    /**
     * Whether the app learns where it lives — see [Residence]. On unless
     * turned off, and turning it off forgets what it had learnt.
     */
    const val RESIDENCE = "pref_residence"

    /**
     * The bedside clock — see [Nightstand]: whether the phone comes up as
     * the clock on its side when it is put on its charger. Off unless
     * turned on; and, refining it, only in the night's hours and only at
     * home, both on unless turned off.
     */
    const val NIGHTSTAND = "pref_nightstand"
    const val NIGHTSTAND_NIGHT = "pref_nightstand_night"
    const val NIGHTSTAND_HOME = "pref_nightstand_home"

    /**
     * Findings, not settings, like [EXACT_DENIED]: whether the next time
     * on the charger may bring the clock up — see [Nightstand.armedAfter]
     * — and when it last tried to, and when the screen last said it came,
     * wall-clock milliseconds. Nothing writes them but [Nightstand].
     */
    const val NIGHTSTAND_ARMED = "pref_nightstand_armed"
    const val NIGHTSTAND_TRIED = "pref_nightstand_tried"
    const val NIGHTSTAND_CAME = "pref_nightstand_came"

    /**
     * The way in to the cycle sheet. Not a value — nothing is stored under
     * it; the record itself lives in [CycleStore] under its own key.
     */
    const val CYCLE = "pref_cycle"

    /** The user's own birthday as month * 100 + day; 0 for none. */
    const val BIRTHDAY = "pref_birthday"
    const val ALARM_RAMP = "pref_alarm_ramp"

    // The plain torch was briefly the app's answer and is each alarm's
    // again — see Alarm.flash. Only the wording of its row lives here now;
    // pref_alarm_flash itself is no longer read or written.

    /**
     * The torch that takes over when a gradual sunrise has failed.
     *
     * The app's answer and not each alarm's, which is the opposite way
     * round from the plain torch above — and deliberately. Whether *this*
     * morning should light the room is a thing about the morning; whether
     * a sleeper the light cannot reach wants the light turned up is a
     * thing about the sleeper, and the answer is the same every time.
     */
    const val GENTLE_FLASH = "pref_gentle_flash"

    /**
     * How many minutes an unattended alarm rings before giving up, or 0 for
     * never. Stored as a string because it comes from a ListPreference.
     */
    const val RING_TIMEOUT_MIN = "pref_ring_timeout"

    /** The hours the alarms card dims itself over. Whole hours, wrapping. */
    const val NIGHT_FROM = "pref_night_from"
    const val NIGHT_TO = "pref_night_to"

    /** The row those two hours are set on, one bar with a pin at each end. */
    const val NIGHT_WINDOW = "pref_night_window"

    // The mission and the gradual sunrise were app-wide settings for one
    // version, under pref_mission and pref_gentle_wake. They belong to an
    // alarm now, and the migration that would have carried the old values
    // across was taken out again: it turned every alarm anybody had into
    // one with a mission on it, which is not a thing to do to somebody's
    // alarms without being asked. The three keys are gone with it — a
    // constant nothing reads is a claim that something does.

    /**
     * When an unpassed mission is coming back, and how many times it
     * already has. Both cleared the moment it is dealt with.
     */
    const val NAG_AT = "pref_nag_at"
    const val NAG_ROUNDS = "pref_nag_rounds"

    /**
     * How many times one alarm may be snoozed, from the versions it was one
     * answer for the whole app. It belongs to an alarm now — the one that
     * has to be got up for and the one about the bread want different
     * answers — and this is read once, when an alarm from before the move
     * is loaded, so that a limit somebody had set does not quietly vanish.
     */
    const val SNOOZE_LIMIT = "pref_snooze_limit"

    const val WORLD_CLOCK = "pref_world_clock"
    /** The row that opens the city picker. */
    const val WORLD_CITIES = "pref_world_cities"
    // Legacy single-city key, kept only for migration to WORLD_TZS.
    const val WORLD_TZ = "pref_world_tz"
    const val WORLD_TZS = "pref_world_tzs"

    const val DIAL_SHAPE = "pref_dial_shape"
    const val ALARM_STYLE = "pref_alarm_style"

    const val ALARM_STYLE_ANALOG = "analog"
    const val ALARM_STYLE_DIGITAL = "digital"

    const val HOURS_CUSTOM_VALUE = "custom"

    const val SHAPE_CIRCLE = "circle"
    const val SHAPE_TRIANGLE = "triangle"
    const val SHAPE_SQUARE = "square"
    const val SHAPE_HEXAGON = "hexagon"
    const val SHAPE_OCTAGON = "octagon"

    const val NUMERALS_NONE = "none"
    const val NUMERALS_ARABIC = "arabic"
    const val NUMERALS_ROMAN = "roman"

    const val DATE_FORMAT_NUMBER = "number"
    const val DATE_FORMAT_TEXT = "text"
    const val DATE_FORMAT_ROMAN = "roman"

    const val FAST_HAND_NONE = "none"
    const val FAST_HAND_TENTHS = "tenths"
    const val FAST_HAND_DECIMAL_MINUTE = "decimal_minute"

    const val BELL_STYLE_COUNT = "count"
    const val BELL_STYLE_SHIPS = "ships"
    const val BELL_STYLE_SINGLE = "single"

    /** The hourly signal off a cheap digital watch, counting the hour. */
    const val BELL_STYLE_BEEP = "beep"

    /** A herdsman's horn, blown once for every hour — see [Bells.Voice.HORN]. */
    const val BELL_STYLE_HORN = "horn"

    /**
     * What the sundial marks the hours with, kept apart from what the
     * other faces do.
     *
     * Asked for from a phone: a plate of stone with a shadow on it ought
     * not to strike like a grandfather clock, which is a sound from some
     * centuries after anybody stopped telling the time that way — a horn
     * is nearer what an hour sounded like then. So the sundial has its
     * own answer and it starts as the horn. Its own and not a rule,
     * because somebody may want bells from their sundial all the same,
     * and the same person's dial should go on striking as it did.
     */
    const val BELL_STYLE_SUNDIAL = "pref_bell_style_sundial"

    /** Which of the two a face strikes by. */
    fun bellStyleKey(face: Face): String =
        if (face == Face.SUNDIAL) BELL_STYLE_SUNDIAL else BELL_STYLE

    /** And how each starts, on a phone that has never been asked. */
    fun bellStyleDefault(face: Face): String =
        if (face == Face.SUNDIAL) BELL_STYLE_HORN else BELL_STYLE_COUNT

    /**
     * What the hours are struck on, for [face] — the one the phone is
     * showing, unless another is named.
     */
    fun bellStyle(prefs: android.content.SharedPreferences, face: Face = Face.of(prefs)): String =
        prefs.getString(bellStyleKey(face), null) ?: bellStyleDefault(face)

    const val ALARM_SOUND_BELLS = "bells"
    const val ALARM_SOUND_DIGITAL = "digital"
    const val ALARM_SOUND_BABY = "baby"

    /**
     * The zoo.
     *
     * Impressions rather than recordings, to begin with and deliberately:
     * a recording carries a licence and arithmetic does not. The rattle
     * is the nearest to the real animal and the dog the furthest — see
     * [ChimePlayer] for which is which and why.
     *
     * The wolf has since been joined by the real thing, and is it: a
     * pack recorded in Yellowstone, in the public domain. See
     * [Recordings], and the two that came with it below.
     */
    const val ALARM_SOUND_ROOSTER = "rooster"
    const val ALARM_SOUND_SNAKE = "snake"
    const val ALARM_SOUND_WOLF = "wolf"
    const val ALARM_SOUND_DOG = "dog"

    /** A pack of coyotes and a red fox: recordings both, from the same park. */
    const val ALARM_SOUND_COYOTE = "coyote"
    const val ALARM_SOUND_FOX = "fox"

    /** The bell at the end of a round, which is what a timer running out is. */
    const val ALARM_SOUND_RING_BELL = "ringbell"

    /**
     * No sound at all: the torch and the vibration on their own.
     *
     * An alarm is not only a noise. Somebody who cannot hear one, or who
     * shares a room with somebody who should not have to, still wants the
     * light and the buzz — and until this the only way to get them was to
     * pick a sound and then turn the volume down, which is a different
     * thing from an alarm that is deliberately quiet.
     */
    const val ALARM_SOUND_SILENT = "silent"

    const val ALARM_SOUND_CUSTOM = "custom"

    /**
     * One of the phone's own ringtones, alarms or notification sounds.
     *
     * Different from [ALARM_SOUND_CUSTOM] only in where the URI came from:
     * a file you went and found, or one the phone already had. Both play
     * the same way, and [playsFromUri] is the question anything downstream
     * actually wants to ask.
     */
    const val ALARM_SOUND_SYSTEM = "system"

    /**
     * Whether this voice is a file somewhere rather than something the app
     * synthesises.
     *
     * Asked wherever a sound is played or judged. It was written out as
     * "== custom" in each of those places, which is exactly the shape of
     * thing that gets missed when a second one is added.
     */
    fun playsFromUri(sound: String?): Boolean =
        sound == ALARM_SOUND_CUSTOM || sound == ALARM_SOUND_SYSTEM

    /** Every sound an alarm can be given, in the order the picker shows them. */
    val ALARM_SOUNDS = listOf(
        ALARM_SOUND_BELLS, ALARM_SOUND_DIGITAL, ALARM_SOUND_RING_BELL,
        ALARM_SOUND_BABY, ALARM_SOUND_ROOSTER, ALARM_SOUND_SNAKE,
        ALARM_SOUND_WOLF, ALARM_SOUND_COYOTE, ALARM_SOUND_FOX,
        ALARM_SOUND_DOG, ALARM_SOUND_SILENT
    )

    // Legacy repeat keywords, still read when migrating old alarm stores.
    const val ALARM_REPEAT_DAILY = "daily"
    const val ALARM_REPEAT_WEEKDAYS = "weekdays"
    const val ALARM_REPEAT_WEEKENDS = "weekends"


    /** Written by CountdownService for MainActivity to consume on resume. */
    const val COUNTDOWN_RESULT = "pref_countdown_result"

    /** Where a countdown extended from the shade left off. */
    const val COUNTDOWN_ENDS_AT = "pref_countdown_ends_at"
    const val COUNTDOWN_TOTAL = "pref_countdown_total"

    /** Which start of the phone that was, since it is the clock that counts from there — see [Boots]. */
    const val COUNTDOWN_BOOTS = "pref_countdown_boots"
    const val COUNTDOWN_PERSISTENT = "pref_countdown_persistent"
    const val COUNTDOWN_BUBBLE = "pref_countdown_bubble"

    /** How a running countdown floats: not at all, or our own overlay. */
    const val COUNTDOWN_FLOAT = "pref_countdown_float"
    const val FLOAT_NONE = "none"
    const val FLOAT_OVERLAY = "overlay"

    /** Where the user last dragged the floating hourglass. */
    const val BUBBLE_X = "pref_bubble_x"
    const val BUBBLE_Y = "pref_bubble_y"
    /** One-time rewrite of day-less alarms when they stopped meaning "daily". */
    const val ONCE_MIGRATED = "pref_once_migrated"

    /** Set once a new clock has been given its example alarms — see [AlarmExamples]. */
    const val ALARM_EXAMPLES = "pref_alarm_examples"

    const val NIGHT_DIM = "pref_night_dim"

    /** Luminous paint on the dial while it is dimmed for the night — see [Lume]. Off by default. */
    const val LUME = "pref_lume"

    /** Which paint it is: the green one that light charges, or another of those watches have worn — see [LumePaint]. */
    const val LUME_PAINT = "pref_lume_paint"
    const val WEEK_START_MONDAY = "pref_week_start_monday"
    const val PAST_DAYS = "pref_past_days"

    const val PAST_NONE = "none"
    const val PAST_DIM = "dim"
    const val PAST_CROSS = "cross"
    const val PAST_RING = "ring"

    /** True when the countdown was last driven from the dial (S1), not S0. */
    const val TIMER_ON_DIAL = "pref_timer_on_dial"

    /** Hours highlighted in the accent color, mirrored by the widget. */
    const val SELECTED_HOURS = "pref_selected_hours"
    const val OVERLAY_ASKED = "pref_overlay_asked"
}
