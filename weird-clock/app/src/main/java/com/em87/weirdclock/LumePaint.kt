package com.em87.weirdclock

/**
 * The luminous paints a dial can wear, as watches have worn them.
 *
 * "Podríamos dar opción a usar glow in the dark típico, o incluso tritio
 * (aunque condiciona la estética a pequeños cilindros), y si se usa alguno
 * más en relojería pues no estaría de más." Two that light charges, and two
 * that shone by themselves: those are never charged, and do not fade in a
 * night — see [glow].
 */
enum class LumePaint(
    val key: String,
    /** The light it gives. */
    val light: Light,
    /** Whether light charges it — see [LumeCharge] — and it fades. */
    val charged: Boolean = false,
    /** Whether it is glass tubes laid on the dial, and not paint. */
    val tubes: Boolean = false,
    /** The light at twelve, where it is another. */
    val atTwelve: Light = light
) {
    /** Strontium aluminate with europium and dysprosium, at 515 nm: Super-LumiNova's C3, the brightest there is as the light goes. */
    GREEN("green", Light(0xFF8CFF7A.toInt(), rods = 3.1, gives = 1.0), charged = true),

    /** Its blue sister, with more alumina in it, at 485 nm: BGW9. A twentieth less light, and a light the eye makes more of in the dark. */
    BLUE("blue", Light(0xFF6CD7FF.toInt(), rods = 6.4, gives = 0.95), charged = true),

    /**
     * Glass tubes the size of a grain of rice, with zinc sulphide on the
     * inside and tritium in them, whose electrons light it; and an orange
     * one at twelve, to know which way up it is. What a tube gives is
     * reckoned from what is in it, for a watch may have twenty-five
     * thousandths of a curie and no more: among fifteen tubes, at 5.7
     * thousand electronvolts to an electron, a fifth of it made light and
     * half of that lost on the way. It halves in twelve years and a third.
     */
    TRITIUM(
        "tritium", Light(0xFF95FF61.toInt(), rods = 2.45, gives = 0.17), tubes = true,
        atTwelve = Light(0xFFFF9A3C.toInt(), rods = 0.53, gives = 0.10)
    ),

    /**
     * Zinc sulphide with a trace of radium, on dials from 1910 to the
     * sixties: as it was the month it was painted, with twenty-five
     * millionths of a gram of radium to a gram of it, at nine and a half
     * microlamberts ("Radium luminous materials", 1926). None of it shines
     * now. The radium is good for sixteen hundred years; the sulphide it
     * was hitting was worn out in a few.
     */
    RADIUM("radium", Light(0xFF9DFF8A.toInt(), rods = 2.65, gives = 0.030));

    /**
     * A light: its [colour] as near as a screen has to it; how many times
     * as strong the eye's [rods] see it as its cones do, from its spectrum;
     * and what it [gives] — against the green's, for a paint that is
     * charged, or always, in candelas a square metre.
     */
    class Light(val colour: Int, val rods: Double, val gives: Double)

    /** How bright one of its lights looks at [ms], by the dial's clock, with what light has left in the paint — see [Lume.glow]. */
    fun glow(light: Light, charge: LumeCharge, ms: Long): Float =
        Lume.glow(if (charged) light.gives * charge.candelas(ms) else light.gives, light.rods)

    companion object {
        fun of(key: String?): LumePaint = entries.firstOrNull { it.key == key } ?: GREEN
    }
}
