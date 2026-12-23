package com.em87.weirdclock

/**
 * The clock put up to be looked at: its card, on a phone lying on its side.
 *
 * "Son modos de exposición, buscan más dar buena presencia que ser útiles."
 * Turning a clock on its side and standing it on the bedside table is most
 * of what a clock on a phone is for, and rotated it used to be the same
 * card, with the same gear, the same row of buttons and the same clock, in
 * a window half as tall. Everything in that sentence is the card rather
 * than the clock. So the card gets out of the way, and the clock has the
 * screen, with beside it what fills one that is twice as wide as it is
 * tall:
 *
 *  - the digits, nothing: they grow into it;
 *  - the dial, a circle with a margin either side as wide as itself, the
 *    month it is in: "calendario a la izquierda, esfera a la derecha";
 *  - the world, the solar system, at one size — see [Desk];
 *  - the sundial, the month, and the dial cut for a wall — see [Wall].
 *
 * Half the screen each, as the cards lie, and the clock no smaller for it:
 * a phone's half on its side is still as wide as it is tall, or nearly, and
 * a round thing was always as large as the shorter side. The dial and the
 * digits are a stage besides, which a swipe moves things across — see
 * [Stage].
 *
 * Two things have to agree before it is put up, and which clock it is is
 * not one of them. It is deliberately not a setting: a setting for this
 * would be a setting for "do what I obviously meant". What puts it up and
 * takes it down is [ExhibitRoom].
 */
object Exhibit {

    /**
     * Whether the clock is put up: the card showing has to be the clock —
     * somebody who turns the phone over on another card wants that card,
     * or is given the clock with it on, see [OnItsSide] — and the phone has
     * to be on its side.
     */
    fun wanted(card: Card?, onItsSide: Boolean): Boolean = card == Card.CLOCK && onItsSide

    /** Whether [width] and [height] describe a screen on its side. */
    fun onItsSide(width: Int, height: Int): Boolean = width > height

    /**
     * How long the buttons stay after a tap beside the world brings them
     * back. Long enough to reach one, short enough that the desk is a desk
     * again by the time you have looked away and back. The other clocks
     * bring nothing back: "si hago tap una vez sale del modo expo … esto no
     * debería pasar". The way to their buttons is to stand the phone up.
     */
    const val CHROME_MS = 4000L
}
