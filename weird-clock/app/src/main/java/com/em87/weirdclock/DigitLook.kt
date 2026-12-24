package com.em87.weirdclock

import android.graphics.Typeface

/**
 * What the digits are lit in, and what they are printed in.
 *
 * Asked for from a phone: on the digital clock, to be able to change the
 * colour of the digits, and their typeface on the three mechanisms that
 * are made of type — the plain one, the flip cards and the rollers.
 *
 * Both are short lists and not a wheel of colour or a file to pick. A
 * display is one of a handful of colours because a display is made of
 * something: red and green and amber diodes, the blue-green of a vacuum
 * tube, the white of a lamp behind a mask. And each of these colours is
 * two colours, because the same clock is worn on a black face and on a
 * white one: a lamp on the dark, and an ink of the same name on the pale,
 * where the lamp's own tone would be a yellow number on a white card.
 */
object DigitLook {

    /**
     * A colour the digits can be: [lit] on a dark face, [ink] on a pale
     * one. Each holds its own against every face of its kind — a test
     * measures it against all of them.
     */
    enum class Colour(val key: String, val lit: Int, val ink: Int) {
        RED("red", 0xFFFF4A3D.toInt(), 0xFFC62828.toInt()),
        AMBER("amber", 0xFFFFB000.toInt(), 0xFFB85C00.toInt()),
        YELLOW("yellow", 0xFFFFE94A.toInt(), 0xFF736F00.toInt()),
        GREEN("green", 0xFF4DFF6A.toInt(), 0xFF1B7F3B.toInt()),
        CYAN("cyan", 0xFF3DEBFF.toInt(), 0xFF007C8A.toInt()),
        BLUE("blue", 0xFF6AAEFF.toInt(), 0xFF1556B0.toInt()),
        VIOLET("violet", 0xFFBE9BFF.toInt(), 0xFF5E35B1.toInt()),
        PINK("pink", 0xFFFF7ABB.toInt(), 0xFFC2185B.toInt()),

        /** White where there is a dark to be white on, and black where there is not. */
        WHITE("white", 0xFFF4F4F4.toInt(), 0xFF161616.toInt())
    }

    /** The stored answer for "whatever the theme says", which is where it starts. */
    const val THEME = "theme"

    /**
     * The colour stored as [key], on [theme]'s face — or null for the
     * theme's own, which is also what anything unrecognised means. At
     * night it goes down as the theme's own does: "el digital ha perdido
     * el modo nocturno", which it had for everybody who had chosen a
     * colour, whose digits were as bright in the dark as at noon beside a
     * month and alarms that were not.
     */
    fun colour(key: String?, theme: ClockTheme): Int? {
        val chosen = Colour.entries.firstOrNull { it.key == key } ?: return null
        val tone = if (ClockThemes.isPaleByDay(theme)) chosen.ink else chosen.lit
        return if (theme.dimmed) ClockThemes.dimColour(tone) else tone
    }

    /**
     * A face the digits can be printed in.
     *
     * The phone's own families and no files: these nine names are ones
     * every Android answers to, each with something of its own, and a
     * typeface carried in the app is a megabyte for a numeral and a
     * licence to keep. What a phone's maker has put behind a name may
     * not be what another's has; it is always something.
     */
    enum class Print(val key: String, val family: String, val style: Int) {
        /** What the digits have always been printed in. */
        BOLD("bold", "sans-serif-medium", Typeface.BOLD),
        THIN("thin", "sans-serif-thin", Typeface.NORMAL),
        LIGHT("light", "sans-serif-light", Typeface.NORMAL),
        CONDENSED("condensed", "sans-serif-condensed", Typeface.BOLD),
        BLACK("black", "sans-serif-black", Typeface.NORMAL),
        SERIF("serif", "serif", Typeface.BOLD),
        MONO("mono", "monospace", Typeface.BOLD),
        TYPEWRITER("typewriter", "serif-monospace", Typeface.NORMAL),
        HAND("hand", "casual", Typeface.NORMAL),
        SCRIPT("script", "cursive", Typeface.BOLD);

        /** Made once and kept: a typeface is not a thing to build every frame. */
        val typeface: Typeface by lazy { Typeface.create(family, style) }
    }

    /** The face stored as [key], or the one the digits have always had. */
    fun print(key: String?): Print = Print.entries.firstOrNull { it.key == key } ?: Print.BOLD

    /** Whether a mechanism is made of type, and so has a face to choose. */
    fun printed(style: DigitStyle): Boolean =
        style == DigitStyle.PLAIN || style == DigitStyle.CARD || style == DigitStyle.ROLLER
}
