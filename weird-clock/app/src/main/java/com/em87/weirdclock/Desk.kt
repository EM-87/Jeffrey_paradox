package com.em87.weirdclock

/**
 * The turning world and the solar system side by side, on a phone lying
 * on its side.
 *
 * Asked for from a phone: on the screen of the clock that is a
 * hemisphere, with the phone put on its side, the orrery and the globe
 * together, half the screen each and at one radius, a pinch setting the
 * radius of both and held to a least — something like a desk mode.
 *
 * Whether a face is worth turning a phone over for was asked once
 * before — see [Face.fills] — and the globe's answer was no: it is as
 * round as a dial and gains nothing from the width. One round thing
 * does not. Two of them side by side are twice as wide as they are
 * tall, which is a phone on its side almost exactly, and the two this
 * face has are the same idea at two distances: where the earth is in
 * its day, and where it is in its year.
 *
 * Like the clock that takes the screen — see [Bedside] — it is not a
 * setting. The same three things have to agree: the face, the card,
 * and the screen being wider than it is tall.
 */
object Desk {

    /** Whether the two stand side by side, given all three. */
    fun wanted(face: Face, card: Card?, landscape: Boolean): Boolean =
        face == Face.HEMISPHERE && card == Card.CLOCK && landscape

    /**
     * The largest the world is drawn here, as a share of the shorter
     * side of its half: as large as the solar system beside it can be
     * drawn, which is what its own dial comes to.
     */
    const val WORLD_MOST = 0.5f * ClockView.DIAL_FILL

    /**
     * How large the solar system's dial is to be told to be, for it to
     * have the radius of a world drawn at [worldShare] of the shorter
     * side of a half the same size.
     */
    fun skyScale(worldShare: Float): Float =
        (worldShare / (0.5f * ClockView.DIAL_FILL)).coerceIn(ClockView.MIN_SCALE, ClockView.MAX_SCALE)

    /**
     * "Haz que si reduces el tamaño aparezcan fecha y dial, no tiene
     * demasiado sentido hacer un globo y orrery pequeños… si reduces
     * mucho el radio de ambos pierde el sentido y ahí cuadra meter dial
     * para el globo y fecha para el orrery." The world keeps its ring of
     * hours here as it does on its own: gone once it is opened out — see
     * [Hemisphere.ringFade] — so that the two come in large and bare as
     * they always did, and back as they are made small, the ring faded in
     * as the world draws away from where it stands. The sky's date comes
     * and goes with it, by as much.
     */
    fun dated(worldZoom: Float): Float = Hemisphere.ringFade(worldZoom)

    /**
     * The smallest the two are made, whichever way the world is seen: what
     * a world is inside its ring of hours, ring or no ring. On the ball and
     * from over you there is none, and with it switched off there is none
     * from anywhere; and such a world stopped at [Hemisphere.WORLD_BARE],
     * where the solar system beside it leaves no room for its date, which
     * came and stood on its rim.
     */
    const val WORLD_LEAST = Hemisphere.WORLD_RINGED

    /**
     * The size the two were left at, as a share of the shorter side of a
     * half: written down as that, or, from before it was, the zoom of the
     * world without its ring read as the size it gave; and the bare
     * world's size, as they always came, with neither.
     */
    fun keptShare(prefs: android.content.SharedPreferences): Float = when {
        prefs.contains(Prefs.DESK_SHARE) -> prefs.getFloat(Prefs.DESK_SHARE, Hemisphere.WORLD_BARE)
        prefs.contains(Prefs.DESK_ZOOM) -> prefs.getFloat(Prefs.DESK_ZOOM, Hemisphere.ZOOM_MIN).let { zoom ->
            if (zoom.isFinite()) Hemisphere.worldRadius(zoom, ringed = false) else Hemisphere.WORLD_BARE
        }
        else -> Hemisphere.WORLD_BARE
    }
}
