package com.em87.weirdclock

/**
 * The month beside a sundial on a wall, on a phone lying on its side — see
 * [Exhibit].
 *
 * "Aquí el modo exposición será como en el hemisférico: desde esfera o
 * desde calendario genera una card horizontal de calendario|hora sin swipe
 * ni zoom, pero durante este modo cambiará de reloj en el suelo a reloj en
 * pared" — of the sundial.
 *
 * Turned over, the sundial was the plate drawn in the middle of a screen
 * twice as wide as itself, and its month a page stretched across one. The
 * dial's family puts the month beside the dial — see [Exhibit] — and the
 * world puts its two round things side by side and leaves them there —
 * see [Desk]. This is both: the month on the left half as the cards lie,
 * the dial on the right, and nothing to swipe across to and nothing to
 * pinch.
 *
 * And the dial is the one cut for a wall — see [Sundial.Kind.VERTICAL] —
 * whichever one stands on the plate upright: a phone on its side is
 * stood up like a picture, and the dial that belongs on something standing
 * up is the wall's. Stood up again, the dial chosen.
 */
object Wall {

    /** The dial drawn: the wall's while they stand, and the one [chosen] otherwise. */
    fun kind(chosen: Sundial.Kind, standing: Boolean): Sundial.Kind =
        if (standing) Sundial.Kind.VERTICAL else chosen
}
