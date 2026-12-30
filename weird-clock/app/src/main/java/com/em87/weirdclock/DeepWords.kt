package com.em87.weirdclock

import android.content.res.Resources
import com.em87.weirdclock.DeepTime.Count
import com.em87.weirdclock.DeepTime.Measure
import com.em87.weirdclock.DeepTime.Station
import java.text.NumberFormat

/**
 * What is said of [DeepTime]: how long ago or from now it is, as it is said
 * aloud and not in noughts, and what is told of at each [Station].
 *
 * In the phone's own language and figures, and not in the script of the
 * time, there having been nobody to have one.
 */
internal object DeepWords {

    /** When it is: "66 million years ago"; or null where nothing tells the time. */
    fun time(resources: Resources, s: Double): String? {
        val reading = DeepTime.reading(s) ?: return null
        val long = length(resources, DeepTime.amount(reading.years, reading.figures))
        return resources.getString(
            when (reading.counted) {
                Count.AGO -> R.string.deep_ago
                Count.AFTER -> R.string.deep_after
                Count.AHEAD -> R.string.deep_ahead
            }, long
        )
    }

    /** So long as that, in words. */
    fun length(resources: Resources, amount: DeepTime.Amount): String {
        val one = amount.number == 1.0
        val figure = figures(resources, amount.number)
        return when (amount.of) {
            Measure.YEARS -> if (one) resources.getString(R.string.deep_a_year) else resources.getString(R.string.deep_years, figure)
            Measure.MILLION -> if (one) resources.getString(R.string.deep_a_million) else resources.getString(R.string.deep_million, figure)
            Measure.BILLION ->
                if (one) resources.getString(R.string.deep_a_billion)
                else resources.getString(R.string.deep_billion, figures(resources, amount.number * resources.getInteger(R.integer.deep_billion_by)))
            Measure.TRILLION -> if (one) resources.getString(R.string.deep_a_trillion) else resources.getString(R.string.deep_trillion, figure)
            Measure.POWER -> resources.getString(R.string.deep_power, raised(amount.number.toInt()))
            Measure.DAYS -> resources.getString(R.string.deep_days, figure)
            Measure.HOURS -> resources.getString(R.string.deep_hours, figure)
            Measure.MINUTES -> resources.getString(R.string.deep_minutes, figure)
            Measure.SECONDS -> if (one) resources.getString(R.string.deep_a_second) else resources.getString(R.string.deep_seconds, figure)
            Measure.INSTANT -> resources.getString(R.string.deep_instant, raised(amount.number.toInt()))
        }
    }

    private fun figures(resources: Resources, number: Double): String =
        NumberFormat.getInstance(resources.configuration.locales[0]).apply { maximumFractionDigits = 2 }.format(number)

    /** A power of ten, as it is written: small, and up. */
    private fun raised(power: Int): String = power.toString().map { if (it == '-') '⁻' else UP[it - '0'] }.joinToString("")

    private const val UP = "⁰¹²³⁴⁵⁶⁷⁸⁹"

    /** What it is called. */
    fun name(station: Station): Int = when (station) {
        Station.BEGINNING -> R.string.deep_beginning
        Station.FIRST_LIGHT -> R.string.deep_first_light
        Station.FIRST_GALAXIES -> R.string.deep_first_galaxies
        Station.SWALLOWED -> R.string.deep_swallowed
        Station.SUN -> R.string.deep_sun
        Station.MOON -> R.string.deep_moon
        Station.URANUS -> R.string.deep_uranus
        Station.HELLAS -> R.string.deep_hellas
        Station.CALORIS -> R.string.deep_caloris
        Station.LIFE -> R.string.deep_life
        Station.OXYGEN -> R.string.deep_oxygen
        Station.VREDEFORT -> R.string.deep_vredefort
        Station.ANIMALS -> R.string.deep_animals
        Station.RINGS -> R.string.deep_rings
        Station.CHICXULUB -> R.string.deep_chicxulub
        Station.PEOPLE -> R.string.deep_people
        Station.ARIZONA -> R.string.deep_arizona
        Station.TEMPLE -> R.string.deep_temple
        Station.VEGA -> R.string.deep_vega
        Station.GLIESE -> R.string.deep_gliese
        Station.PHOBOS -> R.string.deep_phobos
        Station.ECLIPSE -> R.string.deep_eclipse
        Station.SEAS -> R.string.deep_seas
        Station.GIANT -> R.string.deep_giant
        Station.DWARF -> R.string.deep_dwarf
        Station.ANDROMEDA -> R.string.deep_andromeda
        Station.LAST_STAR -> R.string.deep_last_star
        Station.MATTER -> R.string.deep_matter
        Station.LAST_HOLE -> R.string.deep_last_hole
        Station.DARK -> R.string.deep_dark
    }

    /** And what is told of it. */
    fun story(station: Station): Int = when (station) {
        Station.BEGINNING -> R.string.deep_beginning_words
        Station.FIRST_LIGHT -> R.string.deep_first_light_words
        Station.FIRST_GALAXIES -> R.string.deep_first_galaxies_words
        Station.SWALLOWED -> R.string.deep_swallowed_words
        Station.SUN -> R.string.deep_sun_words
        Station.MOON -> R.string.deep_moon_words
        Station.URANUS -> R.string.deep_uranus_words
        Station.HELLAS -> R.string.deep_hellas_words
        Station.CALORIS -> R.string.deep_caloris_words
        Station.LIFE -> R.string.deep_life_words
        Station.OXYGEN -> R.string.deep_oxygen_words
        Station.VREDEFORT -> R.string.deep_vredefort_words
        Station.ANIMALS -> R.string.deep_animals_words
        Station.RINGS -> R.string.deep_rings_words
        Station.CHICXULUB -> R.string.deep_chicxulub_words
        Station.PEOPLE -> R.string.deep_people_words
        Station.ARIZONA -> R.string.deep_arizona_words
        Station.TEMPLE -> R.string.deep_temple_words
        Station.VEGA -> R.string.deep_vega_words
        Station.GLIESE -> R.string.deep_gliese_words
        Station.PHOBOS -> R.string.deep_phobos_words
        Station.ECLIPSE -> R.string.deep_eclipse_words
        Station.SEAS -> R.string.deep_seas_words
        Station.GIANT -> R.string.deep_giant_words
        Station.DWARF -> R.string.deep_dwarf_words
        Station.ANDROMEDA -> R.string.deep_andromeda_words
        Station.LAST_STAR -> R.string.deep_last_star_words
        Station.MATTER -> R.string.deep_matter_words
        Station.LAST_HOLE -> R.string.deep_last_hole_words
        Station.DARK -> R.string.deep_dark_words
    }

    /** Whose the coastlines are, of the two the Earth is drawn with as somebody has worked it out — see [DeepGlobe]. */
    fun credit(station: Station): Int? = if (station == Station.ANIMALS || station == Station.CHICXULUB) R.string.deep_coasts else null

    /** All of it, for whoever is having it read out. */
    fun aloud(resources: Resources, s: Double): String {
        val station = DeepTime.nearest(s)
        return listOfNotNull(
            time(resources, s), station?.let { resources.getString(name(it)) }, station?.let { resources.getString(story(it)) }
        ).joinToString(". ") { it.trimEnd('.') } + "."
    }
}
