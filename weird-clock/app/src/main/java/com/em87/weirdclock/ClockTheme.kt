package com.em87.weirdclock

/** Color scheme for the dial and hands. */
data class ClockTheme(
    val face: Int,
    val rim: Int,
    val tick: Int,
    val minorTick: Int,
    val numeral: Int,
    val hourHand: Int,
    val minuteHand: Int,
    val secondHand: Int,
    val decimal: Int,
    val centerDot: Int,
    /**
     * Three mark colours, because there are two ways to read a mark and
     * they must not be confused for one another.
     *
     * Reading by the dial's two turns, a mark is [amMark] green on the
     * first and [pmMark] blue on the second. Reading by the sun, it is
     * [sunMark] yellow while the sun is up and [pmMark] blue once it is
     * down. Blue is deliberately shared: in both readings it means the
     * far side, the dark one. Green versus yellow is what tells you which
     * question the dial is answering — and it should be legible at a
     * glance, without opening the settings to remember.
     *
     * Defaulted so every theme gets a sane set, and overridden by the ones
     * with a pale face, where the light versions simply vanish.
     */
    val amMark: Int = 0xFF43C463.toInt(),
    val pmMark: Int = 0xFF5C8DF6.toInt(),
    val sunMark: Int = 0xFFFFC93C.toInt(),
    /**
     * Whether this is a night-dimmed theme.
     *
     * Every colour in here has already been dropped to thirty per cent, so
     * nothing that reads them needs to know. What needs to know is anything
     * that draws in colours of its own — the planets, which are rust and
     * straw and blue because that is how you tell Mars from Venus, and
     * which sat over a dimmed dial at full strength like a row of lamps.
     */
    val dimmed: Boolean = false
)

object ClockThemes {

    val MIDNIGHT = ClockTheme(
        face = 0xFF1B1E28.toInt(),
        rim = 0xFF4A5163.toInt(),
        tick = 0xFFE8E8E8.toInt(),
        minorTick = 0xFF6B7284.toInt(),
        numeral = 0xFFE8E8E8.toInt(),
        hourHand = 0xFFF5F5F5.toInt(),
        minuteHand = 0xFFD8DCE8.toInt(),
        secondHand = 0xFFFF5252.toInt(),
        decimal = 0xFF00E5FF.toInt(),
        centerDot = 0xFFF5F5F5.toInt()
    )

    /**
     * Midnight's daylight twin: a white face with dark hands and a deep
     * teal accent, so nothing washes out against a bright background. The
     * default theme swaps to this one whenever the system is in light mode.
     */
    val DAYLIGHT = ClockTheme(
        face = 0xFFFFFFFF.toInt(),
        rim = 0xFF9AA2B4.toInt(),
        tick = 0xFF1B1E28.toInt(),
        minorTick = 0xFF8A93A8.toInt(),
        numeral = 0xFF1B1E28.toInt(),
        hourHand = 0xFF10121A.toInt(),
        minuteHand = 0xFF2E3444.toInt(),
        secondHand = 0xFFD32F2F.toInt(),
        decimal = 0xFF00796B.toInt(),
        centerDot = 0xFF10121A.toInt(),
        amMark = 0xFF1E8E4A.toInt(),
        pmMark = 0xFF2E5FD0.toInt(),
        sunMark = 0xFFD09000.toInt()
    )

    val IVORY = ClockTheme(
        face = 0xFFF5EFE0.toInt(),
        rim = 0xFF8A7B5C.toInt(),
        tick = 0xFF3A3226.toInt(),
        minorTick = 0xFFB0A488.toInt(),
        numeral = 0xFF3A3226.toInt(),
        hourHand = 0xFF2A2318.toInt(),
        minuteHand = 0xFF4A4030.toInt(),
        secondHand = 0xFFB03A2E.toInt(),
        decimal = 0xFF1F6FB2.toInt(),
        centerDot = 0xFF2A2318.toInt(),
        amMark = 0xFF1B7D42.toInt(),
        pmMark = 0xFF2A5EA8.toInt(),
        sunMark = 0xFFC08400.toInt()
    )

    val NEON = ClockTheme(
        face = 0xFF0D0221.toInt(),
        rim = 0xFFFF00E5.toInt(),
        tick = 0xFF00FFC8.toInt(),
        minorTick = 0xFF4D2B7A.toInt(),
        numeral = 0xFF00FFC8.toInt(),
        hourHand = 0xFFFF00E5.toInt(),
        minuteHand = 0xFF00FFC8.toInt(),
        secondHand = 0xFFFFEB3B.toInt(),
        decimal = 0xFF00B0FF.toInt(),
        centerDot = 0xFFFFFFFF.toInt()
    )

    val TERMINAL = ClockTheme(
        face = 0xFF041204.toInt(),
        rim = 0xFF1F7A1F.toInt(),
        tick = 0xFF33FF33.toInt(),
        minorTick = 0xFF146114.toInt(),
        numeral = 0xFF33FF33.toInt(),
        hourHand = 0xFF33FF33.toInt(),
        minuteHand = 0xFF66FF66.toInt(),
        secondHand = 0xFFCCFF00.toInt(),
        decimal = 0xFF00FFAA.toInt(),
        centerDot = 0xFF33FF33.toInt()
    )

    val SUNSET = ClockTheme(
        face = 0xFF2B1B3D.toInt(),
        rim = 0xFFFF8C42.toInt(),
        tick = 0xFFFFD8A8.toInt(),
        minorTick = 0xFF6E4A7E.toInt(),
        numeral = 0xFFFFD8A8.toInt(),
        hourHand = 0xFFFFEAD0.toInt(),
        minuteHand = 0xFFFFC58F.toInt(),
        secondHand = 0xFFFF5E5B.toInt(),
        decimal = 0xFF7FDBDA.toInt(),
        centerDot = 0xFFFFEAD0.toInt()
    )

    /**
     * One colour turned down for the night: thirty per cent of itself.
     *
     * Out on its own because the dial is not the only thing that has to
     * obey. The page the dial sits on has a colour too, and in light mode
     * it stayed white — a dimmed clock in the middle of a lit sheet of
     * paper, which is the opposite of a dark bedroom.
     */
    fun dimColour(c: Int): Int {
        val a = c ushr 24
        val r = ((c shr 16 and 0xFF) * NIGHT_SHARE).toInt()
        val g = ((c shr 8 and 0xFF) * NIGHT_SHARE).toInt()
        val b = ((c and 0xFF) * NIGHT_SHARE).toInt()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** What the night leaves of a colour: thirty per cent of each channel. */
    const val NIGHT_SHARE = 0.30

    /**
     * Night mode: the same theme with every colour at 30% brightness, so the
     * dial glows softly instead of lighting the bedroom.
     */
    fun dim(t: ClockTheme): ClockTheme {
        fun d(c: Int): Int = dimColour(c)
        return ClockTheme(
            face = d(t.face), rim = d(t.rim), tick = d(t.tick),
            minorTick = d(t.minorTick), numeral = d(t.numeral),
            hourHand = d(t.hourHand), minuteHand = d(t.minuteHand),
            secondHand = d(t.secondHand), decimal = d(t.decimal),
            amMark = d(t.amMark), pmMark = d(t.pmMark), sunMark = d(t.sunMark),
            centerDot = d(t.centerDot),
            dimmed = true
        )
    }

    /**
     * The ink the ring round a calendar mark is drawn in: the same one the
     * numerals use.
     *
     * It was a hardcoded white, chosen by measuring the face's brightness,
     * and it had two faults. It ignored night mode — every other colour on
     * the dial drops to thirty per cent after ten at night and this one did
     * not, so the rings sat on a dimmed dial like stars. And pure white is
     * brighter than anything else on the face, which made a quiet "today
     * only" marker the loudest thing on the clock.
     *
     * Taking the numeral colour fixes both at once and needs no brightness
     * test: it is already chosen to read against this face, on a pale theme
     * it is dark, and it is dimmed by whatever dims the rest.
     */
    fun contrastInk(theme: ClockTheme): Int = theme.numeral

    /**
     * The dial with the solar system on it.
     *
     * Space is black. It is black for everybody, in every theme, at every
     * hour — a white dial with planets on it is a diagram of the solar
     * system, and the whole point of this face is that it is a window
     * rather than a diagram. So the sky brings its own colours with it and
     * the dial fades to them as the planets arrive, instead of the theme
     * deciding what the void looks like.
     *
     * Only the face and the things drawn *on* the face change. The rim is
     * the case the thing is built into and stays whatever the clock is
     * made of.
     */
    val SKY = MIDNIGHT.copy(
        face = 0xFF05070D.toInt(),
        tick = 0xFFDDE3F0.toInt(),
        minorTick = 0xFF7A8398.toInt(),
        numeral = 0xFFDDE3F0.toInt()
    )

    /**
     * And the daylight sky, for a dial that is not made of night.
     *
     * Black is what space is, and on the midnight dial that is exactly
     * right. Dropped into a white clock it is a hole: the report from the
     * phone was that it "contrasts a great deal", which it does — a black
     * disc in a pale case reads as a piece missing rather than as a
     * window.
     *
     * So a pale theme gets the sky the way you actually see it, which is
     * blue. It is the honest version too: the naked-eye planets are
     * daytime objects as often as not — Venus at noon is a famous party
     * trick — and a diagram of the solar system on a blue ground is what
     * every orrery ever built stood in front of.
     *
     * The orbits are drawn nearly twice as strongly here as on the night
     * face, because a thin grey circle that reads on black disappears on
     * pale blue.
     */
    val DAY_SKY = ClockTheme(
        face = 0xFF9EC4E8.toInt(),
        rim = 0xFF9AA2B4.toInt(),
        tick = 0xFF16324B.toInt(),
        minorTick = 0xFF2E5F87.toInt(),
        numeral = 0xFF16324B.toInt(),
        hourHand = 0xFF10121A.toInt(),
        minuteHand = 0xFF2E3444.toInt(),
        secondHand = 0xFFD32F2F.toInt(),
        decimal = 0xFF00796B.toInt(),
        centerDot = 0xFF10121A.toInt(),
        amMark = 0xFF1E8E4A.toInt(),
        pmMark = 0xFF2E5FD0.toInt(),
        sunMark = 0xFFD09000.toInt()
    )

    fun byKey(key: String?): ClockTheme = when (key) {
        "ivory" -> IVORY
        "neon" -> NEON
        "terminal" -> TERMINAL
        "sunset" -> SUNSET
        "daylight" -> DAYLIGHT
        else -> MIDNIGHT
    }

    /**
     * Black with every pixel off.
     *
     * What the digits stand on wherever the face is meant to be black: the
     * night theme, and any dark theme once the night has dimmed it. It
     * was the night theme's own face, a blue-grey of 27, 30 and 40 that
     * filled 96.6 % of the screen, and 8, 9 and 12 when dimmed. On a
     * screen that lights each pixel itself that is the whole screen lit,
     * all night, behind four digits — and asked for as black, for a phone
     * left on beside the bed, it was black that was meant.
     *
     * The digits only. A dial is an object with a face of its own lying
     * on the page, and the faces of the coloured themes are what they
     * were chosen for, by day.
     */
    val PITCH: Int = 0xFF000000.toInt()

    /** Whether the digits on [theme] stand on [PITCH] — the night theme always, a dark one at [night]. */
    fun digitsOnBlack(theme: ClockTheme, night: Boolean): Boolean =
        theme == MIDNIGHT || (night && !isPaleFace(theme))

    /** [theme] on a black ground — see [PITCH]. */
    fun pitch(theme: ClockTheme): ClockTheme = theme.copy(face = PITCH)

    /** Whether a theme's face is light enough to need dark ink on it. */
    fun isPaleFace(theme: ClockTheme): Boolean = lightness(theme.face) > PALE

    /** And whether it is by day: turned down for the night — see [dim] — a pale face is a grey one, and what stands on it is ink all the same. */
    fun isPaleByDay(theme: ClockTheme): Boolean = isPaleByDay(theme.face, theme.dimmed)

    /** The same of any [ground], turned down for the night or not. */
    fun isPaleByDay(ground: Int, dimmed: Boolean): Boolean =
        lightness(ground) > PALE * (if (dimmed) NIGHT_SHARE.toFloat() else 1f)

    private fun lightness(c: Int): Float =
        0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)

    /** How light a face has to be to be a pale one, of 255. */
    private const val PALE = 140f

    private fun systemInDarkMode(context: android.content.Context): Boolean =
        (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    /**
     * Like [byKey] but resolving the "dynamic" key into Material You system
     * colors on Android 12+, so the clock dresses in the user's wallpaper
     * palette. Falls back to Midnight below API 31.
     */
    fun resolve(context: android.content.Context, key: String?): ClockTheme = when {
        key == "dynamic" ->
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                dynamic(context)
            } else {
                // No Material You here; follow the system's own light/dark.
                if (systemInDarkMode(context)) MIDNIGHT else DAYLIGHT
            }
        // The default theme follows the system: Midnight at night, its
        // white twin by day. Explicit picks are always honored.
        key == null || key == "midnight" ->
            if (systemInDarkMode(context)) MIDNIGHT else DAYLIGHT
        else -> byKey(key)
    }

    @androidx.annotation.RequiresApi(31)
    private fun dynamic(context: android.content.Context): ClockTheme = ClockTheme(
        face = context.getColor(android.R.color.system_neutral1_900),
        rim = context.getColor(android.R.color.system_accent2_400),
        tick = context.getColor(android.R.color.system_neutral1_50),
        minorTick = context.getColor(android.R.color.system_neutral2_500),
        numeral = context.getColor(android.R.color.system_neutral1_50),
        hourHand = context.getColor(android.R.color.system_accent1_100),
        minuteHand = context.getColor(android.R.color.system_accent1_200),
        secondHand = context.getColor(android.R.color.system_accent3_300),
        decimal = context.getColor(android.R.color.system_accent1_300),
        centerDot = context.getColor(android.R.color.system_accent1_100)
    )
}
